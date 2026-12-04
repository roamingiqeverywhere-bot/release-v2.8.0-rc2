import hashlib
import json
import logging
import os
import time
import uuid
from typing import Any, Dict, List, Optional, Tuple

from ..core.config import settings
from ..core.db import connect

logger = logging.getLogger(__name__)

# Attempt Firebase Admin SDK import
try:
    import firebase_admin
    from firebase_admin import credentials, messaging
    from firebase_admin import exceptions as firebase_exceptions
    HAS_FIREBASE_ADMIN = True
except ImportError:
    firebase_admin = None
    credentials = None
    messaging = None
    firebase_exceptions = None
    HAS_FIREBASE_ADMIN = False

# Error class names and FCM error codes that prove a device token is permanently invalid
_INVALID_TOKEN_CLASS_NAMES = {
    "UnregisteredError",
    "SenderIdMismatchError",
    "InvalidArgumentError",
}
_INVALID_TOKEN_CODES = {
    "UNREGISTERED",
    "SENDER_ID_MISMATCH",
    "REGISTRATION_TOKEN_NOT_REGISTERED",
    "INVALID_REGISTRATION_TOKEN",
    "MISMATCHED_CREDENTIAL",
}

_CATEGORY_TO_NAV_TARGET = {
    "BOOKING": "BOOKINGS",
    "PAYMENT": "BOOKINGS",
    "REFUND": "BOOKINGS",
    "MESSAGE": "CHAT",
    "CHAT": "CHAT",
    "SUPPORT": "SUPPORT_CHAT",
    "COMMUNITY": "COMMUNITY",
    "SYSTEM": "NOTIFICATIONS",
}


def mask_fcm_token(token: Optional[str]) -> str:
    """Returns a non-reversible fingerprint for safe structured logging (never logs raw tokens)."""
    if not token:
        return "none"
    digest = hashlib.sha256(token.encode("utf-8")).hexdigest()[:10]
    return f"fcm_sha256:{digest}"


def _classify_fcm_error(exc: Exception) -> Tuple[str, str]:
    """
    Classifies an FCM delivery exception into ('INVALID_TOKEN' | 'TRANSIENT', reason_code).
    Never includes sensitive payloads or raw tokens in the returned reason code.
    """
    cls_name = type(exc).__name__
    err_code = str(getattr(exc, "code", "") or "").upper()
    detail_lower = str(exc).lower()

    if HAS_FIREBASE_ADMIN and messaging is not None:
        unreg_cls = getattr(messaging, "UnregisteredError", None)
        sender_cls = getattr(messaging, "SenderIdMismatchError", None)
        if unreg_cls and isinstance(exc, unreg_cls):
            return ("INVALID_TOKEN", "UNREGISTERED")
        if sender_cls and isinstance(exc, sender_cls):
            return ("INVALID_TOKEN", "SENDER_ID_MISMATCH")

    if HAS_FIREBASE_ADMIN and firebase_exceptions is not None:
        invalid_arg_cls = getattr(firebase_exceptions, "InvalidArgumentError", None)
        if invalid_arg_cls and isinstance(exc, invalid_arg_cls):
            if "token" in detail_lower or "registration" in detail_lower or "invalid" in detail_lower:
                return ("INVALID_TOKEN", "INVALID_ARGUMENT")

    if cls_name in _INVALID_TOKEN_CLASS_NAMES or err_code in _INVALID_TOKEN_CODES:
        return ("INVALID_TOKEN", err_code or cls_name.upper())

    if any(
        marker in detail_lower
        for marker in (
            "requested entity was not found",
            "registration token is not a valid fcm registration token",
            "not a valid fcm registration token",
            "mismatched credential",
            "unregistered",
        )
    ):
        return ("INVALID_TOKEN", "UNREGISTERED_OR_INVALID")

    return ("TRANSIENT", err_code or cls_name.upper())


class FCMNotificationService:
    """
    Authoritative Firebase Cloud Messaging & In-App Notification Service (Phase 2).
    - Supports Cloud Run Application Default Credentials (ADC), FIREBASE_CREDENTIALS_JSON,
      and FIREBASE_CREDENTIALS_PATH with zero secret/token leaks in logs.
    - Multi-device token lifecycle backed by `fcm_device_tokens` (Migration 007) while
      maintaining backwards compatibility with legacy `fcm_tokens`.
    - Automatic stale/invalid token cleanup on UnregisteredError / SenderIdMismatchError /
      InvalidArgumentError while preserving tokens on transient delivery errors.
    """

    def __init__(self):
        self.firebase_initialized = False
        self.credential_source = "UNCONFIGURED"
        self._init_firebase_admin()

    def _init_firebase_admin(self) -> None:
        if not HAS_FIREBASE_ADMIN or firebase_admin is None:
            logger.info("Firebase Admin SDK package not installed; operating in in-app notification mode.")
            return

        if getattr(firebase_admin, "_apps", None):
            self.firebase_initialized = True
            self.credential_source = "EXISTING_APP"
            return

        options: Dict[str, Any] = {}
        if settings.FIREBASE_PROJECT_ID:
            options["projectId"] = settings.FIREBASE_PROJECT_ID
        if settings.FIREBASE_STORAGE_BUCKET:
            options["storageBucket"] = settings.FIREBASE_STORAGE_BUCKET

        try:
            cred = None
            source = "UNCONFIGURED"
            if settings.FIREBASE_CREDENTIALS_JSON and settings.FIREBASE_CREDENTIALS_JSON.strip():
                cred_dict = json.loads(settings.FIREBASE_CREDENTIALS_JSON)
                cred = credentials.Certificate(cred_dict)
                source = "FIREBASE_CREDENTIALS_JSON"
            elif settings.FIREBASE_CREDENTIALS_PATH and os.path.exists(settings.FIREBASE_CREDENTIALS_PATH):
                cred = credentials.Certificate(settings.FIREBASE_CREDENTIALS_PATH)
                source = "FIREBASE_CREDENTIALS_PATH"
            elif os.getenv("GOOGLE_APPLICATION_CREDENTIALS") or os.getenv("K_SERVICE") or os.getenv("CLOUD_RUN_JOB"):
                # Cloud Run / GCP Workload Identity Application Default Credentials (ADC)
                cred = credentials.ApplicationDefault()
                source = "APPLICATION_DEFAULT_CREDENTIALS"

            if cred is not None:
                firebase_admin.initialize_app(cred, options=options or None)
                self.firebase_initialized = True
                self.credential_source = source
                logger.info("Firebase Admin SDK initialized via %s (project=%s).", source, settings.FIREBASE_PROJECT_ID)
        except Exception as exc:
            self.firebase_initialized = False
            self.credential_source = "INIT_FAILED"
            logger.warning("Firebase Admin SDK initialization skipped (%s).", type(exc).__name__)

    def get_status(self) -> Dict[str, Any]:
        return {
            "firebase_admin_installed": HAS_FIREBASE_ADMIN,
            "firebase_initialized": self.firebase_initialized,
            "credential_source": self.credential_source,
            "project_id": settings.FIREBASE_PROJECT_ID,
        }

    def _validate_token(self, fcm_token: str) -> str:
        clean = (fcm_token or "").strip()
        if len(clean) < 10 or len(clean) > 4096:
            raise ValueError("Invalid FCM token length")
        if any(ch.isspace() or ord(ch) < 32 for ch in clean):
            raise ValueError("FCM token contains invalid whitespace or control characters")
        return clean

    def register_token(
        self,
        user_id: str,
        fcm_token: str,
        device_type: str = "ANDROID",
        device_id: Optional[str] = None,
    ) -> Dict[str, Any]:
        """Registers or refreshes an FCM device token for a user (supports multiple devices per user)."""
        clean_uid = (user_id or "").strip()
        if not clean_uid:
            raise ValueError("user_id and fcm_token are required")
        clean_token = self._validate_token(fcm_token)
        clean_type = (device_type or "ANDROID").strip().upper()[:32] or "ANDROID"
        clean_device_id = (device_id or "").strip()[:128]
        now = time.time()

        with connect() as c:
            # Multi-device table (Migration 007) — tolerate legacy SQLite before table exists
            has_multi = self._has_device_tokens_table(c)
            if has_multi:
                # If the same physical token was previously associated with another user on a shared
                # device, reassign it to the current authenticated user so push messages never leak.
                existing_by_tok = c.execute(
                    "SELECT id FROM fcm_device_tokens WHERE fcm_token=?",
                    (clean_token,),
                ).fetchone()
                if existing_by_tok:
                    c.execute(
                        """
                        UPDATE fcm_device_tokens
                        SET user_id=?, device_id=?, device_type=?, platform=?, is_active=1, updated_at=?
                        WHERE fcm_token=?
                        """,
                        (clean_uid, clean_device_id, clean_type, clean_type, now, clean_token),
                    )
                else:
                    if clean_device_id:
                        # Rotate token for the same (user_id, device_id) without creating stale duplicates
                        c.execute(
                            "DELETE FROM fcm_device_tokens WHERE user_id=? AND device_id=?",
                            (clean_uid, clean_device_id),
                        )
                    c.execute(
                        """
                        INSERT INTO fcm_device_tokens
                            (id, user_id, fcm_token, device_id, device_type, platform, is_active, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
                        """,
                        (f"fcm_{uuid.uuid4().hex[:14]}", clean_uid, clean_token, clean_device_id, clean_type, clean_type, now, now),
                    )

            # Keep legacy fcm_tokens updated for full backwards compatibility
            c.execute(
                """
                INSERT OR REPLACE INTO fcm_tokens (user_id, fcm_token, device_type, updated_at)
                VALUES (?, ?, ?, ?)
                """,
                (clean_uid, clean_token, clean_type, now),
            )

        logger.info(
            "FCM token registered for user=%s device_type=%s token=%s",
            clean_uid,
            clean_type,
            mask_fcm_token(clean_token),
        )
        return {
            "status": "SUCCESS",
            "user_id": clean_uid,
            "fcm_token_registered": True,
            "device_type": clean_type,
            "device_id": clean_device_id,
            "updated_at": now,
        }

    def unregister_token(
        self,
        user_id: str,
        fcm_token: Optional[str] = None,
        device_id: Optional[str] = None,
    ) -> Dict[str, Any]:
        """Removes a specific device token (if provided) or all device tokens for a user on logout."""
        clean_uid = (user_id or "").strip()
        clean_token = (fcm_token or "").strip()
        clean_device_id = (device_id or "").strip()
        removed_count = 0

        with connect() as c:
            has_multi = self._has_device_tokens_table(c)
            if has_multi:
                if clean_token:
                    cur = c.execute(
                        "DELETE FROM fcm_device_tokens WHERE user_id=? AND fcm_token=?",
                        (clean_uid, clean_token),
                    )
                    removed_count += max(0, cur.rowcount or 0)
                elif clean_device_id:
                    cur = c.execute(
                        "DELETE FROM fcm_device_tokens WHERE user_id=? AND device_id=?",
                        (clean_uid, clean_device_id),
                    )
                    removed_count += max(0, cur.rowcount or 0)
                else:
                    cur = c.execute("DELETE FROM fcm_device_tokens WHERE user_id=?", (clean_uid,))
                    removed_count += max(0, cur.rowcount or 0)

                # Sync legacy fcm_tokens table: if another active device remains, promote latest; else delete.
                remaining = c.execute(
                    """
                    SELECT fcm_token, device_type, updated_at FROM fcm_device_tokens
                    WHERE user_id=? AND is_active=1
                    ORDER BY updated_at DESC LIMIT 1
                    """,
                    (clean_uid,),
                ).fetchone()
                if remaining:
                    c.execute(
                        """
                        INSERT OR REPLACE INTO fcm_tokens (user_id, fcm_token, device_type, updated_at)
                        VALUES (?, ?, ?, ?)
                        """,
                        (clean_uid, remaining["fcm_token"], remaining["device_type"], remaining["updated_at"]),
                    )
                else:
                    c.execute("DELETE FROM fcm_tokens WHERE user_id=?", (clean_uid,))
            else:
                c.execute("DELETE FROM fcm_tokens WHERE user_id=?", (clean_uid,))
                removed_count = 1

        logger.info("FCM token unregistered for user=%s removed_count=%s", clean_uid, removed_count)
        return {
            "status": "SUCCESS",
            "user_id": clean_uid,
            "token_removed": True,
            "removed_count": removed_count,
        }

    def list_user_devices(self, user_id: str) -> List[Dict[str, Any]]:
        """Lists registered active devices for a user with masked token fingerprints only."""
        clean_uid = (user_id or "").strip()
        with connect() as c:
            if self._has_device_tokens_table(c):
                rows = c.execute(
                    """
                    SELECT id, device_id, device_type, platform, fcm_token, is_active, created_at, updated_at
                    FROM fcm_device_tokens
                    WHERE user_id=? AND is_active=1
                    ORDER BY updated_at DESC
                    """,
                    (clean_uid,),
                ).fetchall()
                return [
                    {
                        "id": r["id"],
                        "device_id": r["device_id"],
                        "device_type": r["device_type"],
                        "platform": r["platform"],
                        "token_fingerprint": mask_fcm_token(r["fcm_token"]),
                        "is_active": bool(r["is_active"]),
                        "created_at": r["created_at"],
                        "updated_at": r["updated_at"],
                    }
                    for r in rows
                ]
            row = c.execute(
                "SELECT fcm_token, device_type, updated_at FROM fcm_tokens WHERE user_id=?",
                (clean_uid,),
            ).fetchone()
            if not row:
                return []
            return [
                {
                    "id": f"legacy_{clean_uid}",
                    "device_id": "",
                    "device_type": row["device_type"],
                    "platform": row["device_type"],
                    "token_fingerprint": mask_fcm_token(row["fcm_token"]),
                    "is_active": True,
                    "created_at": row["updated_at"],
                    "updated_at": row["updated_at"],
                }
            ]

    def _has_device_tokens_table(self, conn) -> bool:
        try:
            dialect = getattr(conn, "dialect", "sqlite")
            if dialect == "postgresql":
                row = conn.execute(
                    "SELECT 1 FROM information_schema.tables WHERE table_schema = current_schema() AND table_name = 'fcm_device_tokens'"
                ).fetchone()
                return row is not None
            row = conn.execute(
                "SELECT name FROM sqlite_master WHERE type='table' AND name='fcm_device_tokens'"
            ).fetchone()
            return row is not None
        except Exception:
            return False

    def _collect_active_tokens(self, conn, user_id: str) -> List[str]:
        tokens: List[str] = []
        seen = set()
        if self._has_device_tokens_table(conn):
            rows = conn.execute(
                """
                SELECT fcm_token FROM fcm_device_tokens
                WHERE user_id=? AND is_active=1
                ORDER BY updated_at DESC
                """,
                (user_id,),
            ).fetchall()
            for r in rows:
                tok = (r["fcm_token"] or "").strip()
                if tok and tok not in seen:
                    seen.add(tok)
                    tokens.append(tok)
        legacy = conn.execute("SELECT fcm_token FROM fcm_tokens WHERE user_id=?", (user_id,)).fetchone()
        if legacy:
            tok = (legacy["fcm_token"] or "").strip()
            if tok and tok not in seen:
                seen.add(tok)
                tokens.append(tok)
        return tokens

    def _purge_invalid_token(self, user_id: str, invalid_token: str) -> None:
        """Removes a permanently invalid/unregistered FCM token across both tables."""
        with connect() as c:
            if self._has_device_tokens_table(c):
                c.execute(
                    "DELETE FROM fcm_device_tokens WHERE user_id=? AND fcm_token=?",
                    (user_id, invalid_token),
                )
            c.execute(
                "DELETE FROM fcm_tokens WHERE user_id=? AND fcm_token=?",
                (user_id, invalid_token),
            )
            # If legacy row was deleted but another valid device remains, keep legacy synced
            if self._has_device_tokens_table(c):
                remaining = c.execute(
                    """
                    SELECT fcm_token, device_type, updated_at FROM fcm_device_tokens
                    WHERE user_id=? AND is_active=1
                    ORDER BY updated_at DESC LIMIT 1
                    """,
                    (user_id,),
                ).fetchone()
                if remaining:
                    c.execute(
                        """
                        INSERT OR REPLACE INTO fcm_tokens (user_id, fcm_token, device_type, updated_at)
                        VALUES (?, ?, ?, ?)
                        """,
                        (user_id, remaining["fcm_token"], remaining["device_type"], remaining["updated_at"]),
                    )
        logger.info(
            "Purged invalid FCM token for user=%s token=%s",
            user_id,
            mask_fcm_token(invalid_token),
        )

    def send_notification(
        self,
        user_id: str,
        title: str,
        body: str,
        category: str = "SYSTEM",  # BOOKING, MESSAGE, SUPPORT, COMMUNITY, SYSTEM
        data: Optional[Dict[str, str]] = None,
    ) -> Dict[str, Any]:
        """
        Dispatches notification:
        1. Persists in-app notification in PostgreSQL/SQLite.
        2. Dispatches FCM push to all registered active devices for `user_id` if Firebase Admin is initialized.
        3. Automatically purges permanently invalid tokens while leaving transient failures intact.
        """
        notif_id = f"notif_{uuid.uuid4().hex[:12]}"
        now = time.time()
        clean_category = (category or "SYSTEM").strip().upper()
        payload_data: Dict[str, str] = {k: str(v) for k, v in (data or {}).items()}
        payload_data.setdefault("notification_id", notif_id)
        payload_data.setdefault("category", clean_category)
        payload_data.setdefault("nav_target", _CATEGORY_TO_NAV_TARGET.get(clean_category, "NOTIFICATIONS"))
        data_json = json.dumps(payload_data)

        # 1. Persist in-app notification and resolve active device tokens
        with connect() as c:
            c.execute(
                """
                INSERT INTO notifications (id, user_id, title, body, category, data_json, is_read, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 0, ?)
                """,
                (notif_id, user_id, title, body, clean_category, data_json, now),
            )
            tokens = self._collect_active_tokens(c, user_id)

        # 2. Dispatch FCM Push across active devices
        push_status = "NO_REGISTERED_DEVICE"
        devices_targeted = len(tokens)
        devices_succeeded = 0
        invalid_tokens_cleaned = 0
        transient_failures = 0
        message_ids: List[str] = []

        if tokens and self.firebase_initialized and messaging is not None:
            for tok in tokens:
                try:
                    android_cfg = None
                    if hasattr(messaging, "AndroidConfig") and hasattr(messaging, "AndroidNotification"):
                        channel_id = {
                            "BOOKING": "roamingiq_bookings",
                            "PAYMENT": "roamingiq_bookings",
                            "REFUND": "roamingiq_bookings",
                            "MESSAGE": "roamingiq_messages",
                            "CHAT": "roamingiq_messages",
                            "SUPPORT": "roamingiq_support",
                        }.get(clean_category, "roamingiq_general")
                        android_cfg = messaging.AndroidConfig(
                            priority="high",
                            notification=messaging.AndroidNotification(
                                channel_id=channel_id,
                                title=title,
                                body=body,
                            ),
                        )
                    msg_kwargs: Dict[str, Any] = {
                        "notification": messaging.Notification(title=title, body=body),
                        "data": payload_data,
                        "token": tok,
                    }
                    if android_cfg is not None:
                        msg_kwargs["android"] = android_cfg
                    message = messaging.Message(**msg_kwargs)
                    response = messaging.send(message)
                    devices_succeeded += 1
                    message_ids.append(str(response))
                    logger.info(
                        "FCM push delivered user=%s token=%s message_id=%s",
                        user_id,
                        mask_fcm_token(tok),
                        response,
                    )
                except Exception as exc:
                    kind, reason = _classify_fcm_error(exc)
                    if kind == "INVALID_TOKEN":
                        self._purge_invalid_token(user_id, tok)
                        invalid_tokens_cleaned += 1
                        logger.warning(
                            "FCM invalid token cleaned user=%s token=%s reason=%s",
                            user_id,
                            mask_fcm_token(tok),
                            reason,
                        )
                    else:
                        transient_failures += 1
                        logger.warning(
                            "FCM transient delivery failure user=%s token=%s reason=%s",
                            user_id,
                            mask_fcm_token(tok),
                            reason,
                        )

            if devices_succeeded > 0:
                push_status = f"SENT:{message_ids[0]}" if devices_succeeded == 1 else f"SENT:{devices_succeeded}/{devices_targeted}"
            elif invalid_tokens_cleaned > 0 and transient_failures == 0:
                push_status = "INVALID_TOKEN_CLEANED"
            elif transient_failures > 0:
                push_status = "TRANSIENT_ERROR"
            else:
                push_status = "FAILED"
        elif tokens:
            push_status = "IN_APP_SAVED_FCM_UNCONFIGURED"
        elif not self.firebase_initialized:
            push_status = "NOT_CONFIGURED"

        return {
            "status": "SUCCESS",
            "notification_id": notif_id,
            "user_id": user_id,
            "title": title,
            "body": body,
            "category": clean_category,
            "push_delivery_status": push_status,
            "devices_targeted": devices_targeted,
            "devices_succeeded": devices_succeeded,
            "invalid_tokens_cleaned": invalid_tokens_cleaned,
            "transient_failures": transient_failures,
            "in_app_saved": True,
            "created_at": now,
        }

    def get_user_notifications(self, user_id: str, limit: int = 50) -> List[Dict[str, Any]]:
        """Retrieves user's in-app notification history."""
        safe_limit = max(1, min(200, int(limit or 50)))
        with connect() as c:
            rows = c.execute(
                """
                SELECT id, user_id, title, body, category, data_json, is_read, created_at
                FROM notifications
                WHERE user_id=?
                ORDER BY created_at DESC
                LIMIT ?
                """,
                (user_id, safe_limit),
            ).fetchall()

            result = []
            for r in rows:
                item = dict(r)
                item["is_read"] = bool(item.get("is_read", 0))
                try:
                    item["data"] = json.loads(item.get("data_json", "{}"))
                except Exception:
                    item["data"] = {}
                result.append(item)
            return result

    def mark_as_read(self, notification_id: str, user_id: Optional[str] = None) -> bool:
        """Marks a notification as read."""
        with connect() as c:
            if user_id:
                c.execute("UPDATE notifications SET is_read=1 WHERE id=? AND user_id=?", (notification_id, user_id))
            else:
                c.execute("UPDATE notifications SET is_read=1 WHERE id=?", (notification_id,))
        return True


fcm_service = FCMNotificationService()
