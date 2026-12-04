import hashlib
import json
import logging
import os
import re
import time
import uuid
from datetime import timedelta
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

from ..core.config import settings
from ..core.db import connect

logger = logging.getLogger(__name__)

try:
    import firebase_admin
    from firebase_admin import credentials, storage as fb_storage
    HAS_FIREBASE_STORAGE = True
except ImportError:
    firebase_admin = None
    credentials = None
    fb_storage = None
    HAS_FIREBASE_STORAGE = False


MAX_PRIVATE_FILE_BYTES = 15 * 1024 * 1024  # 15 MB

ALLOWED_PRIVATE_CATEGORIES = {
    "INVOICE": "private/invoices",
    "OPERATOR_KYC": "private/kyc",
    "SUPPORT_ATTACHMENT": "private/support_attachments",
    "OPERATIONAL_DOC": "private/operational_docs",
    "PRIVATE_DOCUMENT": "private/documents",
}

ALLOWED_CONTENT_TYPES: Dict[str, set] = {
    "application/pdf": {".pdf"},
    "image/jpeg": {".jpg", ".jpeg"},
    "image/png": {".png"},
    "image/webp": {".webp"},
    "text/plain": {".txt"},
    "text/csv": {".csv"},
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet": {".xlsx"},
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document": {".docx"},
}

FORBIDDEN_EXTENSIONS = {
    ".exe", ".sh", ".bat", ".cmd", ".ps1", ".apk", ".dex", ".jar", ".so",
    ".html", ".htm", ".svg", ".js", ".mjs", ".php", ".py", ".rb", ".jsp",
}

_SAFE_ID_RE = re.compile(r"^[A-Za-z0-9._-]{1,64}$")
_SAFE_FILENAME_CHAR_RE = re.compile(r"[^A-Za-z0-9._-]+")


class FirebaseStorageNotConfiguredError(RuntimeError):
    """Raised when Firebase Storage credentials/bucket are unavailable at runtime."""


class FirebaseStorageValidationError(ValueError):
    """Raised when an upload/download request fails path, type, size, or category validation."""


class FirebaseStoragePermissionError(PermissionError):
    """Raised when an authenticated actor is not authorized to access/modify a private object."""


def _validate_safe_identifier(value: Optional[str], field_name: str, required: bool = False) -> str:
    clean = (value or "").strip()
    if not clean:
        if required:
            raise FirebaseStorageValidationError(f"{field_name} is required.")
        return ""
    if ".." in clean or "/" in clean or "\\" in clean or "\x00" in clean:
        raise FirebaseStorageValidationError(f"Invalid characters in {field_name}.")
    if not _SAFE_ID_RE.match(clean):
        raise FirebaseStorageValidationError(f"Malformed {field_name}.")
    return clean


def _sanitize_filename(filename: Optional[str]) -> Tuple[str, str]:
    raw = (filename or "").strip()
    if not raw or "\x00" in raw or ".." in raw or "/" in raw or "\\" in raw:
        raise FirebaseStorageValidationError("Invalid filename: path traversal or control characters are not allowed.")
    base_name = Path(raw).name
    ext = Path(base_name).suffix.lower()
    if not ext or ext in FORBIDDEN_EXTENSIONS:
        raise FirebaseStorageValidationError(f"Unsupported or disallowed file extension '{ext or '(none)'}'.")
    stem = _SAFE_FILENAME_CHAR_RE.sub("_", Path(base_name).stem).strip("._-")[:80] or "document"
    return f"{stem}{ext}", ext


def _validate_content_and_magic(content_bytes: bytes, content_type: str, ext: str) -> str:
    if not content_bytes:
        raise FirebaseStorageValidationError("Uploaded file is empty.")
    if len(content_bytes) > MAX_PRIVATE_FILE_BYTES:
        raise FirebaseStorageValidationError(
            f"File exceeds maximum allowed size of {MAX_PRIVATE_FILE_BYTES // (1024 * 1024)} MB."
        )
    mime = (content_type or "").split(";")[0].strip().lower()
    if mime not in ALLOWED_CONTENT_TYPES:
        raise FirebaseStorageValidationError(f"Unsupported MIME content type '{mime}'.")
    if ext not in ALLOWED_CONTENT_TYPES[mime]:
        raise FirebaseStorageValidationError(
            f"File extension '{ext}' does not match declared content type '{mime}'."
        )

    # Verify binary magic signatures for common document/image formats to prevent MIME spoofing
    head = content_bytes[:16]
    if mime == "application/pdf" and not head.startswith(b"%PDF-"):
        raise FirebaseStorageValidationError("File content does not match valid PDF signature.")
    if mime == "image/png" and not head.startswith(b"\x89PNG\r\n\x1a\n"):
        raise FirebaseStorageValidationError("File content does not match valid PNG signature.")
    if mime == "image/jpeg" and not head.startswith(b"\xff\xd8\xff"):
        raise FirebaseStorageValidationError("File content does not match valid JPEG signature.")
    if mime == "image/webp" and not (head.startswith(b"RIFF") and len(head) >= 12 and head[8:12] == b"WEBP"):
        raise FirebaseStorageValidationError("File content does not match valid WEBP signature.")
    if mime in (
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    ) and not head.startswith(b"PK\x03\x04"):
        raise FirebaseStorageValidationError("File content does not match valid Office OpenXML signature.")

    return mime


def _is_admin(user_ctx: Dict[str, Any]) -> bool:
    role = str(user_ctx.get("role") or "").upper()
    return bool(user_ctx.get("is_admin") or role in ("ADMIN", "SUPERADMIN"))


class FirebasePrivateStorageService:
    """
    Backend-Authorized Private Firebase Storage Service (Phase 2 STR-01).

    Storage Separation Policy:
    - Cloudinary (`storage_service.py` / `media_assets`): Public images, banners, avatars, stays,
      community media, and public CMS branding.
    - Firebase Storage (`firebase_storage_service.py` / `private_storage_objects`): Private
      operational documents — booking invoices, operator KYC documents, support attachments,
      and private operational records.
    - Zero duplication between Cloudinary and Firebase Storage; existing assets are preserved.
    - Private files are NEVER marked public and are accessed strictly after FastAPI JWT + RBAC
      authorization via short-lived V4 signed URLs or authenticated backend download streaming.
    """

    def __init__(self):
        self.bucket_name: str = settings.FIREBASE_STORAGE_BUCKET
        self.firebase_initialized: bool = False
        self.credential_source: str = "UNCONFIGURED"
        # Explicit opt-in memory backend strictly for isolated unit tests (never enabled implicitly)
        self._memory_store_for_testing: Optional[Dict[str, Tuple[bytes, str]]] = None
        self._init_firebase_app()

    def _init_firebase_app(self) -> None:
        if not HAS_FIREBASE_STORAGE or firebase_admin is None:
            return
        if getattr(firebase_admin, "_apps", None):
            self.firebase_initialized = True
            self.credential_source = "EXISTING_APP"
            return
        options: Dict[str, Any] = {}
        if settings.FIREBASE_PROJECT_ID:
            options["projectId"] = settings.FIREBASE_PROJECT_ID
        if self.bucket_name:
            options["storageBucket"] = self.bucket_name
        try:
            cred = None
            source = "UNCONFIGURED"
            if settings.FIREBASE_CREDENTIALS_JSON and settings.FIREBASE_CREDENTIALS_JSON.strip():
                cred = credentials.Certificate(json.loads(settings.FIREBASE_CREDENTIALS_JSON))
                source = "FIREBASE_CREDENTIALS_JSON"
            elif settings.FIREBASE_CREDENTIALS_PATH and os.path.exists(settings.FIREBASE_CREDENTIALS_PATH):
                cred = credentials.Certificate(settings.FIREBASE_CREDENTIALS_PATH)
                source = "FIREBASE_CREDENTIALS_PATH"
            elif os.getenv("GOOGLE_APPLICATION_CREDENTIALS") or os.getenv("K_SERVICE") or os.getenv("CLOUD_RUN_JOB"):
                cred = credentials.ApplicationDefault()
                source = "APPLICATION_DEFAULT_CREDENTIALS"
            if cred is not None:
                firebase_admin.initialize_app(cred, options=options or None)
                self.firebase_initialized = True
                self.credential_source = source
        except Exception as exc:
            self.firebase_initialized = False
            self.credential_source = "INIT_FAILED"
            logger.warning("Firebase Storage Admin init skipped (%s).", type(exc).__name__)

    def get_status(self) -> Dict[str, Any]:
        return {
            "provider": "FIREBASE_STORAGE",
            "bucket": self.bucket_name,
            "configured": bool(self.firebase_initialized and self.bucket_name),
            "credential_source": self.credential_source,
            "public_media_provider": "CLOUDINARY",
            "private_categories": sorted(ALLOWED_PRIVATE_CATEGORIES.keys()),
            "signed_url_ttl_seconds": settings.FIREBASE_SIGNED_URL_TTL_SECONDS,
            "max_file_bytes": MAX_PRIVATE_FILE_BYTES,
        }

    def _get_bucket(self):
        if not self.firebase_initialized:
            self._init_firebase_app()
        if not HAS_FIREBASE_STORAGE or not self.firebase_initialized or fb_storage is None:
            raise FirebaseStorageNotConfiguredError(
                "Firebase Storage is not configured in this environment. Configure Cloud Run ADC or FIREBASE_CREDENTIALS_JSON."
            )
        return fb_storage.bucket(self.bucket_name)

    def _authorize_upload_scope(
        self,
        user_ctx: Dict[str, Any],
        category: str,
        operator_id: str,
        booking_id: str,
        support_thread_id: str,
    ) -> Tuple[str, str]:
        """Validates RBAC and resource ownership before accepting a private upload."""
        uid = _validate_safe_identifier(user_ctx.get("user_id"), "user_id", required=True)
        role = str(user_ctx.get("role") or "CUSTOMER").upper()
        is_admin = _is_admin(user_ctx)
        resolved_operator_id = operator_id

        if category in ("OPERATOR_KYC", "OPERATIONAL_DOC"):
            if not is_admin:
                if role != "OPERATOR":
                    raise FirebaseStoragePermissionError(
                        f"Only authorized Operators or Admins may upload {category} documents."
                    )
                actor_op = _validate_safe_identifier(user_ctx.get("operator_id") or uid, "operator_id", required=True)
                if resolved_operator_id and resolved_operator_id != actor_op:
                    raise FirebaseStoragePermissionError("Operators may only upload documents for their own operator account.")
                resolved_operator_id = actor_op
            elif not resolved_operator_id:
                resolved_operator_id = uid

        if category == "INVOICE" and booking_id and not is_admin:
            with connect() as c:
                row = c.execute(
                    "SELECT user_id, operator_id FROM bookings WHERE id=?",
                    (booking_id,),
                ).fetchone()
                if not row:
                    raise FirebaseStoragePermissionError("Referenced booking not found or access denied.")
                owner_match = row["user_id"] == uid
                op_match = role == "OPERATOR" and row["operator_id"] and row["operator_id"] == (user_ctx.get("operator_id") or uid)
                if not (owner_match or op_match):
                    raise FirebaseStoragePermissionError("You are not authorized to attach an invoice to this booking.")

        if category == "SUPPORT_ATTACHMENT" and support_thread_id and not is_admin:
            with connect() as c:
                row = c.execute(
                    "SELECT user_id FROM support_threads WHERE id=?",
                    (support_thread_id,),
                ).fetchone()
                if row and row["user_id"] != uid:
                    raise FirebaseStoragePermissionError("You are not authorized to upload attachments to another user's support thread.")

        return uid, resolved_operator_id

    def _build_canonical_object_path(
        self,
        file_id: str,
        category: str,
        owner_user_id: str,
        operator_id: str,
        booking_id: str,
        support_thread_id: str,
        safe_filename: str,
    ) -> str:
        prefix = ALLOWED_PRIVATE_CATEGORIES[category]
        if category == "INVOICE":
            scope = booking_id or "general"
            path = f"{prefix}/{owner_user_id}/{scope}/{file_id}_{safe_filename}"
        elif category in ("OPERATOR_KYC", "OPERATIONAL_DOC"):
            scope = operator_id or owner_user_id
            path = f"{prefix}/{scope}/{file_id}_{safe_filename}"
        elif category == "SUPPORT_ATTACHMENT":
            scope = support_thread_id or "general"
            path = f"{prefix}/{owner_user_id}/{scope}/{file_id}_{safe_filename}"
        else:
            path = f"{prefix}/{owner_user_id}/{file_id}_{safe_filename}"

        if ".." in path or path.startswith("/") or "\\" in path or "\x00" in path:
            raise FirebaseStorageValidationError("Constructed object path failed canonical safety check.")
        return path

    def upload_private_file(
        self,
        user_ctx: Dict[str, Any],
        filename: str,
        content_type: str,
        content_bytes: bytes,
        category: str,
        booking_id: Optional[str] = None,
        support_thread_id: Optional[str] = None,
        operator_id: Optional[str] = None,
    ) -> Dict[str, Any]:
        """Validates, uploads a private file to Firebase Storage, and records metadata in PostgreSQL."""
        clean_category = (category or "").strip().upper()
        if clean_category not in ALLOWED_PRIVATE_CATEGORIES:
            raise FirebaseStorageValidationError(
                f"Invalid private storage category '{clean_category}'. Allowed: {sorted(ALLOWED_PRIVATE_CATEGORIES.keys())}."
            )

        safe_filename, ext = _sanitize_filename(filename)
        validated_mime = _validate_content_and_magic(content_bytes, content_type, ext)
        clean_booking = _validate_safe_identifier(booking_id, "booking_id", required=False)
        clean_thread = _validate_safe_identifier(support_thread_id, "support_thread_id", required=False)
        clean_operator = _validate_safe_identifier(operator_id, "operator_id", required=False)

        owner_uid, resolved_op_id = self._authorize_upload_scope(
            user_ctx=user_ctx,
            category=clean_category,
            operator_id=clean_operator,
            booking_id=clean_booking,
            support_thread_id=clean_thread,
        )

        file_id = f"fso_{uuid.uuid4().hex[:16]}"
        object_path = self._build_canonical_object_path(
            file_id=file_id,
            category=clean_category,
            owner_user_id=owner_uid,
            operator_id=resolved_op_id,
            booking_id=clean_booking,
            support_thread_id=clean_thread,
            safe_filename=safe_filename,
        )
        sha256_hex = hashlib.sha256(content_bytes).hexdigest()
        size_bytes = len(content_bytes)
        now = time.time()

        # Upload to Firebase Storage (private — NEVER make_public!)
        if self._memory_store_for_testing is not None:
            self._memory_store_for_testing[object_path] = (bytes(content_bytes), validated_mime)
        else:
            bucket = self._get_bucket()
            blob = bucket.blob(object_path)
            blob.metadata = {
                "roamingiq_file_id": file_id,
                "roamingiq_category": clean_category,
                "roamingiq_owner_user_id": owner_uid,
                "roamingiq_visibility": "PRIVATE",
                "roamingiq_sha256": sha256_hex,
            }
            blob.upload_from_string(content_bytes, content_type=validated_mime)

        # Persist authoritative metadata in PostgreSQL / SQLite
        with connect() as c:
            c.execute(
                """
                INSERT INTO private_storage_objects (
                    id, object_path, bucket, category, owner_user_id, operator_id,
                    booking_id, support_thread_id, filename, content_type,
                    size_bytes, sha256, storage_provider, visibility, created_at, deleted_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'FIREBASE_STORAGE', 'PRIVATE', ?, NULL)
                """,
                (
                    file_id,
                    object_path,
                    self.bucket_name,
                    clean_category,
                    owner_uid,
                    resolved_op_id,
                    clean_booking,
                    clean_thread,
                    safe_filename,
                    validated_mime,
                    size_bytes,
                    sha256_hex,
                    now,
                ),
            )

        logger.info(
            "Private file stored in Firebase Storage id=%s category=%s owner=%s size=%d",
            file_id,
            clean_category,
            owner_uid,
            size_bytes,
        )
        return {
            "id": file_id,
            "object_path": object_path,
            "bucket": self.bucket_name,
            "category": clean_category,
            "owner_user_id": owner_uid,
            "operator_id": resolved_op_id,
            "booking_id": clean_booking,
            "support_thread_id": clean_thread,
            "filename": safe_filename,
            "content_type": validated_mime,
            "size_bytes": size_bytes,
            "sha256": sha256_hex,
            "storage_provider": "FIREBASE_STORAGE",
            "visibility": "PRIVATE",
            "created_at": now,
        }

    def _check_record_access(self, record: Dict[str, Any], user_ctx: Dict[str, Any]) -> None:
        if _is_admin(user_ctx):
            return
        uid = str(user_ctx.get("user_id") or "").strip()
        role = str(user_ctx.get("role") or "CUSTOMER").upper()
        op_id = str(user_ctx.get("operator_id") or "").strip()
        if record.get("owner_user_id") == uid:
            return
        if role == "OPERATOR" and record.get("operator_id") and record.get("operator_id") in (op_id, uid):
            return
        raise FirebaseStoragePermissionError("Access denied to requested private document.")

    def _get_active_record(self, file_id: str) -> Optional[Dict[str, Any]]:
        clean_id = _validate_safe_identifier(file_id, "file_id", required=True)
        with connect() as c:
            row = c.execute(
                """
                SELECT id, object_path, bucket, category, owner_user_id, operator_id,
                       booking_id, support_thread_id, filename, content_type,
                       size_bytes, sha256, storage_provider, visibility, created_at
                FROM private_storage_objects
                WHERE id=? AND deleted_at IS NULL
                """,
                (clean_id,),
            ).fetchone()
        return dict(row) if row else None

    def get_file_metadata(self, file_id: str, user_ctx: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        record = self._get_active_record(file_id)
        if not record:
            return None
        self._check_record_access(record, user_ctx)
        return record

    def list_files(
        self,
        user_ctx: Dict[str, Any],
        category: Optional[str] = None,
        booking_id: Optional[str] = None,
        support_thread_id: Optional[str] = None,
        limit: int = 50,
    ) -> List[Dict[str, Any]]:
        safe_limit = max(1, min(200, int(limit or 50)))
        uid = str(user_ctx.get("user_id") or "").strip()
        role = str(user_ctx.get("role") or "CUSTOMER").upper()
        op_id = str(user_ctx.get("operator_id") or uid).strip()
        is_admin = _is_admin(user_ctx)

        clauses = ["deleted_at IS NULL"]
        params: List[Any] = []

        if not is_admin:
            if role == "OPERATOR":
                clauses.append("(owner_user_id=? OR operator_id=?)")
                params.extend([uid, op_id])
            else:
                clauses.append("owner_user_id=?")
                params.append(uid)

        if category:
            clean_cat = category.strip().upper()
            if clean_cat not in ALLOWED_PRIVATE_CATEGORIES:
                raise FirebaseStorageValidationError(f"Unknown category '{clean_cat}'.")
            clauses.append("category=?")
            params.append(clean_cat)
        if booking_id:
            clauses.append("booking_id=?")
            params.append(_validate_safe_identifier(booking_id, "booking_id"))
        if support_thread_id:
            clauses.append("support_thread_id=?")
            params.append(_validate_safe_identifier(support_thread_id, "support_thread_id"))

        params.append(safe_limit)
        sql = f"""
            SELECT id, object_path, bucket, category, owner_user_id, operator_id,
                   booking_id, support_thread_id, filename, content_type,
                   size_bytes, sha256, storage_provider, visibility, created_at
            FROM private_storage_objects
            WHERE {' AND '.join(clauses)}
            ORDER BY created_at DESC
            LIMIT ?
        """
        with connect() as c:
            rows = c.execute(sql, tuple(params)).fetchall()
        return [dict(r) for r in rows]

    def generate_download_url(
        self,
        file_id: str,
        user_ctx: Dict[str, Any],
        expires_in_seconds: Optional[int] = None,
    ) -> Optional[Dict[str, Any]]:
        """Authorizes the caller and issues a short-lived V4 signed URL (or backend stream fallback)."""
        record = self._get_active_record(file_id)
        if not record:
            return None
        self._check_record_access(record, user_ctx)

        ttl = max(60, min(900, int(expires_in_seconds or settings.FIREBASE_SIGNED_URL_TTL_SECONDS)))
        expires_at = time.time() + ttl
        signed_url: Optional[str] = None
        delivery_mode = "SIGNED_V4_URL"

        if self._memory_store_for_testing is not None:
            if record["object_path"] not in self._memory_store_for_testing:
                return None
            sig = hashlib.sha256(f"{record['object_path']}:{int(expires_at)}".encode("utf-8")).hexdigest()[:32]
            signed_url = (
                f"https://storage.googleapis.com/{self.bucket_name}/{record['object_path']}"
                f"?X-Goog-Algorithm=GOOG4-RSA-SHA256&X-Goog-Expires={ttl}&X-Goog-Signature={sig}"
            )
        else:
            bucket = self._get_bucket()
            blob = bucket.blob(record["object_path"])
            try:
                signed_url = blob.generate_signed_url(
                    version="v4",
                    expiration=timedelta(seconds=ttl),
                    method="GET",
                    response_disposition=f'attachment; filename="{record["filename"]}"',
                )
            except Exception as exc:
                # Some Cloud Run ADC environments lack private key bytes locally; fall back to
                # authenticated backend streaming endpoint without ever exposing public URLs.
                logger.warning(
                    "V4 signed URL generation unavailable (%s); returning authenticated backend download route.",
                    type(exc).__name__,
                )
                signed_url = f"/api/v1/storage/files/{record['id']}/download"
                delivery_mode = "AUTHENTICATED_BACKEND_STREAM"

        return {
            "status": "SUCCESS",
            "file_id": record["id"],
            "filename": record["filename"],
            "content_type": record["content_type"],
            "size_bytes": record["size_bytes"],
            "visibility": "PRIVATE",
            "delivery_mode": delivery_mode,
            "download_url": signed_url,
            "expires_in_seconds": ttl,
            "expires_at": expires_at,
        }

    def download_private_bytes(
        self,
        file_id: str,
        user_ctx: Dict[str, Any],
    ) -> Optional[Tuple[bytes, str, str]]:
        """Authorizes caller and returns `(content_bytes, content_type, filename)`."""
        record = self._get_active_record(file_id)
        if not record:
            return None
        self._check_record_access(record, user_ctx)

        if self._memory_store_for_testing is not None:
            item = self._memory_store_for_testing.get(record["object_path"])
            if item is None:
                return None
            return (item[0], record["content_type"], record["filename"])

        bucket = self._get_bucket()
        blob = bucket.blob(record["object_path"])
        if not blob.exists():
            return None
        return (blob.download_as_bytes(), record["content_type"], record["filename"])

    def delete_private_file(self, file_id: str, user_ctx: Dict[str, Any]) -> Optional[Dict[str, Any]]:
        """Authorizes caller, deletes private object from Firebase Storage, and soft-deletes DB metadata."""
        record = self._get_active_record(file_id)
        if not record:
            return None
        self._check_record_access(record, user_ctx)

        if self._memory_store_for_testing is not None:
            self._memory_store_for_testing.pop(record["object_path"], None)
        else:
            bucket = self._get_bucket()
            blob = bucket.blob(record["object_path"])
            if blob.exists():
                blob.delete()

        now = time.time()
        with connect() as c:
            c.execute(
                "UPDATE private_storage_objects SET deleted_at=? WHERE id=?",
                (now, record["id"]),
            )
        logger.info("Deleted private Firebase Storage object id=%s", record["id"])
        return {
            "status": "SUCCESS",
            "file_id": record["id"],
            "deleted": True,
            "deleted_at": now,
        }


firebase_storage_service = FirebasePrivateStorageService()
