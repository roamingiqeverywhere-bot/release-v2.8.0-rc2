import base64
import hmac
import hashlib
import json
import time
import uuid
import logging
import urllib.parse
import urllib.request
from typing import Dict, Any, Optional

try:
    from fastapi import APIRouter, Request, Header, Body, Depends
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    class Request: pass
    def Header(default=None): return default
    def Body(default=None): return default
    def Depends(dependency=None): return dependency

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__

from ...core.config import settings
from ...core.db import connect, connect_write_tx, lock_row_clause
from ...core.auth import (
    HTTPException,
    get_current_user,
    require_admin_key,
    check_owner_or_admin,
    log_security_event,
)
from ...services.firestore_sync import firestore_sync

router = APIRouter(prefix="/payments", tags=["Payments & Webhooks"])

# Subscription access is time-based; legacy trip-credit allowances are disabled.
MEMBERSHIP_PLANS: Dict[str, Dict[str, Any]] = {
    "plan_daily": {
        "plan_id": "plan_daily",
        "title": "Daily Itinerary Pass",
        "price_inr": 99,
        "duration_days": 1,
        "credits": 0,
        "description": "Unlock one selected destination for 24 hours.",
        "features": ["One destination", "Full guide", "Personalized itinerary"],
    },
    "plan_monthly": {
        "plan_id": "plan_monthly",
        "title": "Monthly Itinerary Pass",
        "price_inr": 999,
        "duration_days": 30,
        "credits": 0,
        "description": "Access RoamingIQ itinerary search for 30 days.",
        "features": ["Itinerary search"],
    },
    "plan_six_month": {
        "plan_id": "plan_six_month",
        "title": "6-Month Itinerary Pass",
        "price_inr": 4999,
        "duration_days": 180,
        "credits": 0,
        "description": "Access RoamingIQ itinerary search for 180 days.",
        "features": ["Itinerary search"],
    },
    "plan_yearly": {
        "plan_id": "plan_yearly",
        "title": "1-Year Itinerary Pass",
        "price_inr": 10999,
        "duration_days": 365,
        "credits": 0,
        "description": "Access RoamingIQ itinerary search for 365 days.",
        "features": ["Itinerary search"],
    },
}

class CreateOrderRequest(BaseModel):
    booking_id: str
    amount_inr: Optional[int] = None
    currency: Optional[str] = "INR"

class VerifyPaymentRequest(BaseModel):
    booking_id: str
    razorpay_order_id: str
    razorpay_payment_id: str
    razorpay_signature: str

class DirectUpiInitiateRequest(BaseModel):
    booking_id: str
    amount_inr: Optional[int] = None
    item_title: Optional[str] = None
    category: Optional[str] = None
    reference_number: Optional[str] = None
    plan_id: Optional[str] = None

class BankReconcileRequest(BaseModel):
    transaction_id: str
    utr_number: str
    credited_amount_inr: int
    merchant_upi_id: Optional[str] = None
    event_id: Optional[str] = None
    bank_source: Optional[str] = "BANK_RECONCILIATION_WEBHOOK"
    notes: Optional[str] = ""
    role: Optional[str] = None
    status: Optional[str] = None


class DirectUpiUtrSubmitRequest(BaseModel):
    utr_number: str
    notes: Optional[str] = ""


# ==============================================================================
# P1-1 / P1-2 / P1-4 AUTHORITATIVE STATE CONSTANTS & CONCURRENCY HELPERS
# ==============================================================================
# Booking states permitted to transition to PAID via payment settlement:
SETTLABLE_PAYMENT_STATES = frozenset({
    "REQUESTED",
    "PENDING_OPERATOR_CONFIRMATION",
    "ACCEPTED",
    "PAYMENT_PENDING",
    "PENDING_PAYMENT",
    "PAYMENT_FAILED",
    "PAYMENT_REJECTED",
})
# Booking states representing an already-settled booking (idempotent retry only):
ALREADY_PAID_STATES = frozenset({"PAID", "CONFIRMED"})
# Terminal / invalid booking states strictly rejected for payment settlement:
TERMINAL_NON_PAYABLE_STATES = frozenset({
    "CANCELLED",
    "REFUNDED",
    "REFUND_PENDING",
    "REJECTED",
})

# Durable webhook processing states persisted in `idempotency_log.status`:
WEBHOOK_STATUS_RECEIVED = "RECEIVED"
WEBHOOK_STATUS_PROCESSING = "PROCESSING"
WEBHOOK_STATUS_PROCESSED = "PROCESSED"
WEBHOOK_STATUS_FAILED = "FAILED"


def _is_unique_constraint_error(exc: Exception) -> bool:
    msg = str(exc).lower()
    return any(tok in msg for tok in ("unique constraint", "duplicate key", "uniqueviolation", "23505"))


def _validate_booking_payable_state(booking: Dict[str, Any], *, channel: str) -> str:
    """
    Validates booking payment state transitions.
    Returns normalized current booking status when settleable or already paid.
    Raises HTTPException(409) for CANCELLED, REFUNDED, REFUND_PENDING, REJECTED, or unknown states,
    and HTTPException(403) if Razorpay attempts to bypass Direct UPI reconciliation.
    """
    bk_status = str(booking.get("status") or "").strip().upper()
    payment_mode = str(booking.get("payment_mode") or "").strip().upper()

    if channel == "RAZORPAY" and (
        bk_status == "AWAITING_UPI_VERIFICATION"
        or payment_mode in ("DIRECT_UPI", "GOOGLE_PAY_DIRECT_UPI")
    ):
        raise HTTPException(
            status_code=403,
            detail="Direct UPI bookings cannot be confirmed via Razorpay settlement. Authoritative bank reconciliation is required.",
        )

    if bk_status == "CANCELLED":
        raise HTTPException(
            status_code=409,
            detail=f"Cannot settle payment for booking '{booking.get('id')}': booking is CANCELLED.",
        )
    if bk_status == "REFUNDED":
        raise HTTPException(
            status_code=409,
            detail=f"Cannot settle payment for booking '{booking.get('id')}': booking is already REFUNDED.",
        )
    if bk_status == "REFUND_PENDING":
        raise HTTPException(
            status_code=409,
            detail=f"Cannot settle payment for booking '{booking.get('id')}': booking has a pending refund (REFUND_PENDING).",
        )
    if bk_status == "REJECTED":
        raise HTTPException(
            status_code=409,
            detail=f"Cannot settle payment for booking '{booking.get('id')}': booking was REJECTED.",
        )

    allowed_extra = {"AWAITING_UPI_VERIFICATION"} if channel == "DIRECT_UPI" else set()
    if bk_status not in SETTLABLE_PAYMENT_STATES and bk_status not in ALREADY_PAID_STATES and bk_status not in allowed_extra:
        raise HTTPException(
            status_code=409,
            detail=f"Cannot settle payment for booking '{booking.get('id')}' in invalid state '{bk_status}'.",
        )
    return bk_status


from ...services.razorpay_settings import credentials as gateway_credentials, managed as managed_credentials

def _razorpay_credentials_configured() -> bool:
    creds = gateway_credentials()
    key_id_set = bool(creds["key_id"] and not creds["key_id"].startswith("mock_"))
    key_secret_set = bool(creds["key_secret"] and not creds["key_secret"].startswith("mock_"))
    return key_id_set and key_secret_set


def _fetch_razorpay_payment_details(payment_id: str) -> Dict[str, Any]:
    """
    Trusted server-side Razorpay Payment fetch (GET /v1/payments/{payment_id}).
    Verifies actual captured payment status, amount (in paise), currency, and bound order_id.
    """
    creds = gateway_credentials()
    if not _razorpay_credentials_configured():
        raise HTTPException(
            status_code=503,
            detail="Razorpay API credentials are not configured for server-side payment verification.",
        )
    safe_pid = urllib.parse.quote(payment_id.strip(), safe="")
    url = f"https://api.razorpay.com/v1/payments/{safe_pid}"
    auth_str = f"{creds['key_id']}:{creds['key_secret']}"
    b64_auth = base64.b64encode(auth_str.encode("utf-8")).decode("utf-8")
    req_obj = urllib.request.Request(
        url,
        headers={
            "Accept": "application/json",
            "Authorization": f"Basic {b64_auth}",
        },
        method="GET",
    )
    try:
        with urllib.request.urlopen(req_obj, timeout=15) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            if not isinstance(data, dict):
                raise ValueError("Unexpected Razorpay response payload")
            return data
    except HTTPException:
        raise
    except Exception as exc:
        logging.error(f"Razorpay payment fetch failed for '{payment_id}': {exc}")
        raise HTTPException(
            status_code=502,
            detail="Unable to verify payment status with Razorpay gateway.",
        )


def _fetch_razorpay_refund_details(gateway_refund_id: str) -> Dict[str, Any]:
    """
    Trusted server-side Razorpay Refund fetch (GET /v1/refunds/{refund_id}).
    Confirms whether an externally submitted Razorpay refund has actually reached status='processed'.
    """
    creds = gateway_credentials()
    if not _razorpay_credentials_configured():
        raise HTTPException(
            status_code=503,
            detail="Razorpay API credentials are not configured for server-side refund verification.",
        )
    safe_rid = urllib.parse.quote(gateway_refund_id.strip(), safe="")
    url = f"https://api.razorpay.com/v1/refunds/{safe_rid}"
    auth_str = f"{creds['key_id']}:{creds['key_secret']}"
    b64_auth = base64.b64encode(auth_str.encode("utf-8")).decode("utf-8")
    req_obj = urllib.request.Request(
        url,
        headers={
            "Accept": "application/json",
            "Authorization": f"Basic {b64_auth}",
        },
        method="GET",
    )
    try:
        with urllib.request.urlopen(req_obj, timeout=15) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            if not isinstance(data, dict):
                raise ValueError("Unexpected Razorpay refund response payload")
            return data
    except HTTPException:
        raise
    except Exception as exc:
        logging.error(f"Razorpay refund fetch failed for '{gateway_refund_id}': {exc}")
        raise HTTPException(
            status_code=502,
            detail="Unable to verify refund status with Razorpay gateway.",
        )


def _verify_active_db_admin(
    caller_id: Optional[str],
    caller_role: str,
    *,
    require_db_user: bool = True,
) -> Dict[str, Any]:
    """
    Verifies against the authoritative `users` table that `caller_id` exists,
    is ACTIVE, and holds ADMIN or SUPERADMIN role. Rejects deleted, suspended,
    demoted, and non-admin accounts with HTTP 403 and writes a security audit event.
    """
    norm_role = str(caller_role or "CUSTOMER").strip().upper()
    if norm_role not in ("ADMIN", "SUPERADMIN"):
        log_security_event(
            "ADMIN_PAYMENT_ROLE_FORBIDDEN",
            caller_id,
            norm_role,
            "FORBIDDEN",
            f"Non-admin caller '{caller_id}' ({norm_role}) attempted admin payment operation",
        )
        raise HTTPException(
            status_code=403,
            detail="Admin permission required.",
        )

    with connect() as c:
        user_row = c.execute("SELECT id, email, role, status FROM users WHERE id=?", (caller_id,)).fetchone()

    if not user_row:
        if require_db_user:
            log_security_event(
                "ADMIN_PAYMENT_ACCOUNT_NOT_FOUND",
                caller_id,
                norm_role,
                "FORBIDDEN",
                f"Admin account '{caller_id}' not found in users table",
            )
            raise HTTPException(
                status_code=403,
                detail="Admin account could not be verified in database.",
            )
        return {"user_id": caller_id, "role": norm_role, "status": "ACTIVE"}

    db_status = str(user_row["status"] or "").strip().upper()
    db_role = str(user_row["role"] or "").strip().upper()
    if db_status != "ACTIVE":
        log_security_event(
            "ADMIN_PAYMENT_ACCOUNT_INACTIVE",
            caller_id,
            norm_role,
            "FORBIDDEN",
            f"Inactive account '{caller_id}' ({db_status}) rejected on financial admin endpoint",
        )
        raise HTTPException(status_code=403, detail="Admin account is not active.")
    if db_role not in ("ADMIN", "SUPERADMIN"):
        log_security_event(
            "ADMIN_PAYMENT_DB_ROLE_MISMATCH",
            caller_id,
            db_role,
            "FORBIDDEN",
            f"Caller '{caller_id}' DB role '{db_role}' is not ADMIN/SUPERADMIN",
        )
        raise HTTPException(status_code=403, detail="Admin permission required.")

    return {
        "user_id": user_row["id"],
        "email": user_row["email"],
        "role": db_role,
        "status": db_status,
    }


async def _require_verified_admin_jwt(
    authorization: Optional[str],
    *,
    require_db_user: bool = True,
) -> Dict[str, Any]:
    """
    Strictly requires a valid, non-expired Bearer JWT belonging to an ACTIVE ADMIN or SUPERADMIN
    verified directly against the `users` table (require_db_user=True by default for all financial
    admin endpoints). Rejects missing/static-key auth (401), invalid/expired JWT (401), and
    non-admin/deleted/suspended/demoted DB accounts (403).
    """
    if not authorization or not isinstance(authorization, str) or not authorization.startswith("Bearer "):
        log_security_event(
            "ADMIN_PAYMENT_AUTH_MISSING",
            None,
            "ANONYMOUS",
            "UNAUTHORIZED",
            "Missing Bearer JWT on admin payment endpoint",
        )
        raise HTTPException(
            status_code=401,
            detail="Authentication required: Valid Admin Bearer JWT must be provided.",
        )

    caller = await get_current_user(authorization=authorization)
    caller_role = str(caller.get("role") or "CUSTOMER").strip().upper()
    caller_id = caller.get("user_id") or caller.get("sub")
    verified_db_admin = _verify_active_db_admin(caller_id, caller_role, require_db_user=require_db_user)
    merged = dict(caller)
    merged["user_id"] = verified_db_admin["user_id"]
    merged["role"] = verified_db_admin["role"]
    return merged


def _membership_expiry_timestamp(
    existing_status: Optional[str],
    existing_expires_at: Optional[float],
    duration_days: int,
    now: float,
) -> float:
    """Extend an active subscription, or start a fresh term when expired/cancelled."""
    duration_seconds = max(1, int(duration_days)) * 86400
    try:
        current_expiry = float(existing_expires_at or 0)
    except (TypeError, ValueError):
        current_expiry = 0.0
    renewal_base = current_expiry if str(existing_status or "").upper() == "ACTIVE" and current_expiry > now else now
    return renewal_base + duration_seconds


def has_active_itinerary_subscription(user_id: str, now: Optional[float] = None) -> bool:
    """Return whether a user has a currently valid itinerary pass.

    Prefer the expiry-aware subscription row. Fall back to legacy entitlements so
    existing customers keep only the remaining duration they originally purchased.
    """
    uid = str(user_id or "").strip()
    if not uid:
        return False
    current_time = float(now if now is not None else time.time())
    legacy_durations = {"plan_lifetime": 36500}
    with connect() as c:
        subscription = c.execute(
            "SELECT status, expires_at FROM user_subscriptions WHERE user_id=?",
            (uid,),
        ).fetchone()
        if subscription:
            sub = dict(subscription)
            try:
                # A saved expiry or cancellation outranks legacy grants and later price-plan edits.
                return str(sub.get("status") or "").upper() == "ACTIVE" and float(sub.get("expires_at") or 0) > current_time
            except (TypeError, ValueError):
                return False

        entitlements = c.execute(
            """
            SELECT e.plan_id, e.granted_at
            FROM membership_entitlements e LEFT JOIN bookings b ON b.id=e.booking_id
            WHERE e.user_id=? AND UPPER(e.status)='ACTIVE'
              AND NOT (e.plan_id='plan_daily' AND COALESCE(b.sub_item_id,'')<>'' )
            ORDER BY e.granted_at DESC
            """,
            (uid,),
        ).fetchall()
        for row in entitlements:
            entitlement = dict(row)
            plan_id = str(entitlement.get("plan_id") or "").strip()
            plan_row = c.execute(
                "SELECT duration_days FROM membership_plans WHERE plan_id=?",
                (plan_id,),
            ).fetchone()
            fallback_plan = MEMBERSHIP_PLANS.get(plan_id, {})
            duration_days = int(
                (plan_row["duration_days"] if plan_row else fallback_plan.get("duration_days"))
                or legacy_durations.get(plan_id, 0)
            )
            try:
                granted_at = float(entitlement.get("granted_at") or 0)
            except (TypeError, ValueError):
                granted_at = 0.0
            if duration_days > 0 and granted_at + duration_days * 86400 > current_time:
                return True
    return False


def has_destination_itinerary_access(user_id: str, destination_id: str, now: Optional[float] = None) -> bool:
    """A catalogue subscription or an unrefunded one-destination 24-hour grant."""
    if not user_id or not destination_id:
        return False
    current_time = float(now if now is not None else time.time())
    if has_active_itinerary_subscription(user_id, current_time):
        return True
    with connect() as c:
        row = c.execute("""
            SELECT 1 FROM membership_entitlements e JOIN bookings b ON b.id=e.booking_id
            WHERE e.user_id=? AND b.user_id=? AND e.plan_id='plan_daily'
              AND b.category='MEMBERSHIP' AND b.item_id='plan_daily'
              AND b.sub_item_id=? AND UPPER(e.status)='ACTIVE'
              AND e.granted_at<=? AND e.granted_at>?
            LIMIT 1
        """, (user_id, user_id, destination_id, current_time, current_time - 86400)).fetchone()
    return bool(row)


def _record_paid_settlement_in_tx(
    c,
    booking: Dict[str, Any],
    transaction_id: str,
    payment_method: str,
    reference_id: str,
    initiated_by: str,
    confirmed_by: str,
) -> Dict[str, Any]:
    booking_id = booking["id"]
    total = int(booking.get("amount_paid_inr") or 0)
    base = int(round(total / 1.05))
    tax = total - base
    now = time.time()

    inv_id = f"inv_{booking_id}"
    c.execute("""
        INSERT OR IGNORE INTO invoices (
            id, invoice_number, booking_id, user_id, customer_name, item_title,
            category, base_amount_inr, tax_amount_inr, fee_amount_inr, total_amount_inr,
            payment_status, issued_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 'PAID', ?)
    """, (
        inv_id,
        f"RIQ-INV-{booking_id}",
        booking_id,
        booking["user_id"],
        booking.get("guest_name") or "Traveler",
        booking["item_title"],
        booking.get("category") or "PACKAGE",
        base,
        tax,
        total,
        now,
    ))
    inv_row = c.execute("SELECT * FROM invoices WHERE booking_id=?", (booking_id,)).fetchone()
    invoice_dict = dict(inv_row) if inv_row else None

    ledger_id = f"ldg_{transaction_id}"
    existing_ledger = c.execute(
        "SELECT * FROM financial_ledger WHERE id=? OR (booking_id=? AND reference_id=?)",
        (ledger_id, booking_id, reference_id),
    ).fetchone()
    if not existing_ledger:
        c.execute("""
            INSERT OR IGNORE INTO financial_ledger (
                id, booking_id, transaction_id, payment_method, amount_inr,
                transaction_type, reference_id, initiated_by, confirmed_by, created_at
            ) VALUES (?, ?, ?, ?, ?, 'CREDIT', ?, ?, ?, ?)
        """, (
            ledger_id,
            booking_id,
            transaction_id,
            payment_method,
            total,
            reference_id,
            initiated_by,
            confirmed_by,
            now,
        ))
        existing_ledger = c.execute("SELECT * FROM financial_ledger WHERE id=?", (ledger_id,)).fetchone()
    ledger_dict = dict(existing_ledger) if existing_ledger else None

    entitlement_dict = None
    cat = (booking.get("category") or "").upper()
    if cat in ("MEMBERSHIP", "ITINERARY"):
        ent_id = f"ent_{booking_id}"
        existing_ent = c.execute(
            "SELECT * FROM membership_entitlements WHERE id=? OR booking_id=?",
            (ent_id, booking_id),
        ).fetchone()
        if not existing_ent:
            c.execute("""
                INSERT OR IGNORE INTO membership_entitlements (
                    id, user_id, plan_id, booking_id, status, granted_by, granted_at
                ) VALUES (?, ?, ?, ?, 'ACTIVE', ?, ?)
            """, (
                ent_id,
                booking["user_id"],
                booking.get("item_id") or booking_id,
                booking_id,
                confirmed_by,
                now,
            ))
            existing_ent = c.execute("SELECT * FROM membership_entitlements WHERE id=?", (ent_id,)).fetchone()
        entitlement_dict = dict(existing_ent) if existing_ent else None
        if cat == "MEMBERSHIP" and not (booking.get("item_id") == "plan_daily" and booking.get("sub_item_id")):
            plan_id = str(booking.get("item_id") or "").strip()
            plan_row = c.execute(
                "SELECT duration_days FROM membership_plans WHERE plan_id=? AND catalog_version>=2",
                (plan_id,),
            ).fetchone()
            fallback_plan = MEMBERSHIP_PLANS.get(plan_id, {})
            duration_days = int(
                (plan_row["duration_days"] if plan_row else fallback_plan.get("duration_days")) or 0
            )
            if duration_days < 1:
                raise ValueError(f"Membership plan '{plan_id}' has no valid subscription duration.")
            existing_subscription = c.execute(
                "SELECT status, expires_at FROM user_subscriptions WHERE user_id=?",
                (booking["user_id"],),
            ).fetchone()
            existing_subscription = dict(existing_subscription) if existing_subscription else {}
            expires_at = _membership_expiry_timestamp(
                existing_subscription.get("status"),
                existing_subscription.get("expires_at"),
                duration_days,
                now,
            )
            c.execute(
                """
                INSERT INTO user_subscriptions (user_id, plan_id, status, expires_at, created_at)
                VALUES (?, ?, 'ACTIVE', ?, ?)
                ON CONFLICT(user_id) DO UPDATE SET
                    plan_id=excluded.plan_id,
                    status='ACTIVE',
                    expires_at=excluded.expires_at,
                    created_at=excluded.created_at
                """,
                (booking["user_id"], plan_id, expires_at, now),
            )
        if cat == "ITINERARY" and booking.get("item_id"):
            c.execute(
                "INSERT OR IGNORE INTO user_unlocks (user_id, destination_id, unlocked_at) VALUES (?, ?, ?)",
                (booking["user_id"], booking["item_id"], now),
            )

    return {
        "invoice": invoice_dict,
        "ledger_entry": ledger_dict,
        "membership_entitlement": entitlement_dict,
    }

def sandbox_allowed(user):
    creds = gateway_credentials()
    import os
    uid = str(user.get("user_id") or "").strip()
    testers = {v.strip() for v in os.getenv("RAZORPAY_TEST_USER_IDS", "").split(",") if v.strip()}
    return bool(uid and uid in testers and not settings.is_production_environment()
                and creds["key_id"].startswith("rzp_test_")
                and not (os.getenv("DATABASE_URL") or settings.DATABASE_URL))


def require_checkout_identity(user):
    if not settings.is_production_environment() and not sandbox_allowed(user):
        raise HTTPException(status_code=403, detail="Test checkout is restricted to approved testers.")


def lifecycle_ready():
    creds = gateway_credentials()
    # Independent release interlock. Leave unset until signed delivery and reconciliation are validated.
    import os
    return ((settings.is_production_environment() or not (os.getenv("DATABASE_URL") or settings.DATABASE_URL))
            and os.getenv("RAZORPAY_LIFECYCLE_VERIFIED") == "true"
            and _razorpay_credentials_configured()
            and bool(creds["webhook_secret"])
            and creds["key_id"].startswith("rzp_live_" if settings.is_production_environment() else "rzp_test_"))


def checkout_active():
    if not lifecycle_ready() or not (settings.RAZORPAY_CHECKOUT_ENABLED or managed_credentials()):
        return False
    with connect() as c:
        row = c.execute("SELECT value_json FROM platform_settings WHERE key='razorpay_checkout'").fetchone()
    return bool(row and row["value_json"] == "true")


@router.get("/test-checkout")
async def test_checkout(current_user: Dict[str, Any] = Depends(get_current_user)):
    return {"mode": "TEST", "checkout_enabled": sandbox_allowed(current_user) and checkout_active()}


@router.get("/credentials-status")
async def credentials_status():
    """
    Report presence-only Razorpay configuration and the explicit production activation state.
    Credentials alone never activate checkout; all three secrets and the production
    activation flag must be present. Never return credential values from this endpoint.
    """
    creds = gateway_credentials()
    key_id_set = bool(creds["key_id"] and not creds["key_id"].startswith("mock_"))
    key_secret_set = bool(creds["key_secret"] and not creds["key_secret"].startswith("mock_"))
    webhook_secret_set = bool(creds["webhook_secret"])
    checkout_enabled = settings.is_production_environment() and checkout_active()
    return {
        "gateway": "RAZORPAY",
        "key_id_configured": key_id_set,
        "key_secret_configured": key_secret_set,
        "webhook_secret_configured": webhook_secret_set,
        "merchant_configured": key_id_set and key_secret_set and webhook_secret_set,
        "checkout_enabled": checkout_enabled,
        "mode": "ACTIVE" if checkout_enabled else ("TEST" if not settings.is_production_environment() and lifecycle_ready() else "STANDBY_DISABLED"),
        "notice": "Razorpay enabled" if checkout_enabled else "Checkout paused pending verified release and admin activation.",
    }


@router.get("/memberships/plans")
async def list_membership_plans():
    """Returns authoritative server-side RoamingIQ membership plans and pricing from the database."""
    plans_by_id = {plan_id: dict(plan) for plan_id, plan in MEMBERSHIP_PLANS.items()}
    try:
        with connect() as c:
            rows = c.execute("SELECT * FROM membership_plans ORDER BY price_inr ASC").fetchall()
            for r in rows:
                d = dict(r)
                if int(d.get("catalog_version") or 1) < 2:
                    continue  # legacy plans remain historical; only explicitly saved new-catalog rows override defaults
                try:
                    d["features"] = json.loads(d.pop("features_json", "[]") or "[]")
                except Exception:
                    d["features"] = []
                d["is_active"] = bool(d.get("is_active", 1))
                plans_by_id[str(d.get("plan_id") or "")] = d
    except Exception:
        pass
    active_plans = [plan for plan in plans_by_id.values() if plan.get("is_active", True)]
    active_plans.sort(key=lambda plan: int(plan.get("price_inr") or 0))
    return {
        "status": "SUCCESS",
        "catalog_version": 2,
        "plans": active_plans,
    }


@router.get("/memberships/me")
async def get_my_memberships(current_user: Dict[str, Any] = Depends(get_current_user)):
    """Returns authenticated user's active membership entitlements and pending Direct UPI membership checkouts."""
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")
    with connect() as c:
        ent_rows = c.execute(
            """SELECT e.*, CASE WHEN e.plan_id='plan_daily' AND b.category='MEMBERSHIP' THEN b.sub_item_id ELSE '' END AS destination_id
               FROM membership_entitlements e LEFT JOIN bookings b ON b.id=e.booking_id
               WHERE e.user_id=? ORDER BY e.granted_at DESC""",
            (user_id,),
        ).fetchall()
        subscription_row = c.execute(
            "SELECT * FROM user_subscriptions WHERE user_id=?",
            (user_id,),
        ).fetchone()
        pending_rows = c.execute(
            """
            SELECT b.id AS booking_id, b.item_id AS plan_id, b.item_title, b.amount_paid_inr,
                   b.status AS booking_status, t.id AS transaction_id, t.status AS transaction_status,
                   t.created_at
            FROM bookings b
            LEFT JOIN direct_upi_transactions t ON t.booking_id = b.id
            WHERE b.user_id=? AND b.category='MEMBERSHIP'
            ORDER BY b.created_at DESC
            """,
            (user_id,),
        ).fetchall()
    return {
        "status": "SUCCESS",
        "user_id": user_id,
        "active_entitlements": [dict(r) for r in ent_rows],
        "current_subscription": dict(subscription_row) if subscription_row else None,
        "membership_orders": [dict(r) for r in pending_rows],
    }


@router.post("/create-order")
async def create_payment_order(
    req: CreateOrderRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Create a Razorpay order using only the authoritative booking amount."""
    from .paypur import web_checkout_ready
    if settings.is_production_environment() and web_checkout_ready():
        raise HTTPException(status_code=409, detail="PayPur is the active checkout gateway.")
    creds = gateway_credentials()
    if not checkout_active():
        raise HTTPException(status_code=410, detail="Razorpay checkout is disabled.")
    require_checkout_identity(current_user)
    booking_id = str(req.booking_id or "").strip()
    currency = str(req.currency or "INR").strip().upper()
    if not booking_id:
        raise HTTPException(status_code=400, detail="booking_id is required.")
    if currency != "INR":
        raise HTTPException(status_code=400, detail="Only INR payments are supported.")

    with connect() as c:
        row = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Booking not found")
        booking = dict(row)

    if booking["user_id"] != current_user.get("user_id"):
        raise HTTPException(status_code=403, detail="Booking owner required.")
    if booking["category"] not in ("PACKAGE", "ACTIVITY", "MEMBERSHIP"):
        raise HTTPException(status_code=409, detail="Unsupported checkout category.")
    if booking["category"] == "MEMBERSHIP" and booking["item_id"] == "plan_daily" and not booking.get("sub_item_id"):
        raise HTTPException(status_code=409, detail="Select one destination and create a new daily pass order.")
    if float(booking.get("reservation_expires_at") or 0) <= time.time():
        raise HTTPException(status_code=409, detail="Reservation expired.")
    bk_status = str(booking.get("status") or "").strip().upper()
    if bk_status in ALREADY_PAID_STATES or bk_status in TERMINAL_NON_PAYABLE_STATES:
        raise HTTPException(status_code=409, detail=f"Booking cannot accept a new payment order in state '{bk_status}'.")
    if bk_status == "AWAITING_UPI_VERIFICATION" or str(booking.get("payment_mode") or "").upper() in ("DIRECT_UPI", "GOOGLE_PAY_DIRECT_UPI"):
        raise HTTPException(
            status_code=403,
            detail="Direct UPI bookings awaiting verification cannot create a Razorpay order.",
        )
    if bk_status not in SETTLABLE_PAYMENT_STATES:
        raise HTTPException(
            status_code=409,
            detail=f"Booking state '{bk_status}' is not eligible for payment order creation.",
        )

    # Strictly derive amount from server booking record — NEVER trust client req.amount_inr
    amount_inr = int(booking.get("amount_paid_inr") or 0)
    if amount_inr <= 0:
        raise HTTPException(status_code=400, detail="Booking amount must be greater than zero")
    amount_paise = amount_inr * 100

    key_id_set = bool(creds["key_id"] and not creds["key_id"].startswith("mock_"))
    key_secret_set = bool(creds["key_secret"] and not creds["key_secret"].startswith("mock_"))

    if settings.is_production_environment() and not (settings.RAZORPAY_CHECKOUT_ENABLED or managed_credentials()):
        raise HTTPException(status_code=503, detail="Razorpay production checkout is disabled pending final verification.")
    if key_id_set != key_secret_set:
        raise HTTPException(status_code=503, detail="Razorpay credentials are only partially configured.")
    if settings.is_production_environment() and not (key_id_set and key_secret_set):
        raise HTTPException(status_code=503, detail="Razorpay gateway credentials are not configured in production.")

    now = time.time()
    created_order_id: Optional[str] = None
    order_mode = "PRODUCTION" if settings.is_production_environment() else "TEST"
    notice = None
    with connect() as c:
        if c.execute("SELECT 1 FROM payment_orders WHERE booking_id=? AND gateway='PAYPUR' AND status IN ('CREATED','PENDING','AUTHORIZED','PAID')", (booking_id,)).fetchone():
            raise HTTPException(status_code=409, detail="An existing PayPur order requires reconciliation.")
        existing = c.execute("""
            SELECT * FROM payment_orders WHERE booking_id=? AND gateway='RAZORPAY'
            AND status='CREATED' ORDER BY created_at DESC LIMIT 1
        """, (booking_id,)).fetchone()
    if existing:
        if existing["mode"] != order_mode or existing["amount_paise"] != amount_paise or existing["user_id"] != booking["user_id"]:
            raise HTTPException(status_code=409, detail="Order requires reconciliation.")
        return {"status":"SUCCESS", "mode":order_mode, "order_id":existing["order_id"],
                "amount_inr":amount_inr, "amount_paise":amount_paise, "currency":"INR",
                "key_id":creds["key_id"], "booking_id":booking_id}

    if key_id_set and key_secret_set:
        try:
            url = "https://api.razorpay.com/v1/orders"
            payload = json.dumps({
                "amount": amount_paise,
                "currency": currency,
                "receipt": f"receipt_{booking_id}",
                "notes": {
                    "booking_id": booking_id,
                    "user_id": booking["user_id"],
                    "item_title": booking.get("item_title", "Travel Booking"),
                },
            }).encode("utf-8")

            auth_str = f"{creds['key_id']}:{creds['key_secret']}"
            b64_auth = base64.b64encode(auth_str.encode("utf-8")).decode("utf-8")

            request_obj = urllib.request.Request(
                url,
                data=payload,
                headers={
                    "Content-Type": "application/json",
                    "Authorization": f"Basic {b64_auth}",
                },
            )

            with urllib.request.urlopen(request_obj, timeout=15) as response:
                res_data = json.loads(response.read().decode("utf-8"))
                created_order_id = str(res_data.get("id") or "").strip()
                if (not created_order_id or res_data.get("amount") != amount_paise
                        or res_data.get("currency") != "INR" or res_data.get("status") != "created"):
                    raise ValueError("Gateway order mismatch")
        except Exception:
            raise HTTPException(status_code=502, detail="Payment gateway order creation failed.") from None
    if not created_order_id:
        raise HTTPException(status_code=503, detail="Checkout unavailable.")

    with connect_write_tx() as c:
        locked = c.execute(f"SELECT * FROM bookings WHERE id=?{lock_row_clause(c)}", (booking_id,)).fetchone()
        if (not locked or locked["status"] not in SETTLABLE_PAYMENT_STATES
                or locked["amount_paid_inr"] != amount_inr or float(locked["reservation_expires_at"] or 0) <= time.time()
                or c.execute("SELECT 1 FROM payment_orders WHERE booking_id=? AND status IN ('CREATED','PENDING','AUTHORIZED','PAID')", (booking_id,)).fetchone()):
            raise HTTPException(status_code=409, detail="Booking changed. Reload before continuing.")
        c.execute(
            """
            INSERT INTO payment_orders (
                order_id, booking_id, user_id, gateway, amount_inr, amount_paise,
                currency, status, payment_id, mode, created_at, verified_at
            ) VALUES (?, ?, ?, 'RAZORPAY', ?, ?, ?, 'CREATED', '', ?, ?, NULL)
            """,
            (
                created_order_id,
                booking_id,
                booking["user_id"],
                amount_inr,
                amount_paise,
                currency,
                order_mode,
                now,
            ),
        )

    log_security_event(
        "RAZORPAY_ORDER_CREATED",
        current_user.get("user_id"),
        str(current_user.get("role") or "CUSTOMER").upper(),
        "SUCCESS",
        f"Persisted Razorpay order {created_order_id} for booking {booking_id} (Rs.{amount_inr}, mode={order_mode})",
        target_resource_id=booking_id,
    )

    result = {
        "status": "SUCCESS",
        "mode": order_mode,
        "order_id": created_order_id,
        "amount_inr": amount_inr,
        "amount_paise": amount_paise,
        "currency": currency,
        "key_id": creds["key_id"] if key_id_set else "",
        "booking_id": booking_id,
    }
    if notice:
        result["notice"] = notice
    return result


@router.post("/verify")
async def verify_payment(
    req: VerifyPaymentRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Verify a captured Razorpay payment against the persisted order and booking."""
    creds = gateway_credentials()
    if not lifecycle_ready():
        raise HTTPException(status_code=410, detail="Payment verification disabled.")
    require_checkout_identity(current_user)
    caller_id = str(current_user.get("user_id") or "").strip()
    caller_role = str(current_user.get("role") or "CUSTOMER").strip().upper()

    booking_id = (req.booking_id or "").strip()
    order_id = (req.razorpay_order_id or "").strip()
    payment_id = (req.razorpay_payment_id or "").strip()
    signature = (req.razorpay_signature or "").strip()

    if not booking_id or not order_id or not payment_id or not signature:
        raise HTTPException(
            status_code=400,
            detail="booking_id, razorpay_order_id, razorpay_payment_id, and razorpay_signature are all required.",
        )

    is_production = settings.is_production_environment()
    key_secret_set = bool(creds["key_secret"] and not creds["key_secret"].startswith("mock_"))

    if is_production and not key_secret_set:
        raise HTTPException(status_code=503, detail="Payment gateway secret not configured in production")

    if is_production and (order_id.startswith("order_test_") or signature == "test_sig"):
        log_security_event(
            "RAZORPAY_TEST_BYPASS_REJECTED",
            caller_id,
            caller_role,
            "REJECTED",
            f"Test order/signature rejected in production for booking {booking_id}",
            target_resource_id=booking_id,
        )
        raise HTTPException(status_code=400, detail="Invalid payment signature")

    is_test_order = False

    if (is_production or key_secret_set) and not is_test_order:
        if signature == "test_sig" or order_id.startswith("order_test_"):
            raise HTTPException(status_code=400, detail="Invalid payment signature")
        msg = f"{order_id}|{payment_id}"
        expected = hmac.new(
            creds["key_secret"].encode("utf-8"),
            msg.encode("utf-8"),
            hashlib.sha256,
        ).hexdigest()
        if not hmac.compare_digest(expected, signature):
            log_security_event(
                "RAZORPAY_SIGNATURE_INVALID",
                caller_id,
                caller_role,
                "REJECTED",
                f"Invalid HMAC signature for booking {booking_id}, order {order_id}",
                target_resource_id=booking_id,
            )
            raise HTTPException(status_code=400, detail="Invalid payment signature")

    # Step 1: Pre-check booking state, persisted order binding, replay, and idempotency before calling external gateway
    pre_audit_event: Optional[tuple] = None
    with connect() as c:
        row = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Booking not found")
        existing_bk = dict(row)
        check_owner_or_admin(existing_bk["user_id"], current_user)

        try:
            bk_status_pre = _validate_booking_payable_state(existing_bk, channel="RAZORPAY")
        except HTTPException as state_exc:
            pre_audit_event = (
                "RAZORPAY_INVALID_BOOKING_STATE_REJECTED",
                caller_id,
                caller_role,
                "REJECTED",
                f"Verify rejected for booking '{booking_id}' in state '{existing_bk.get('status')}'",
                booking_id,
            )
            state_error = state_exc
        else:
            state_error = None

        if state_error is None:
            order_row = c.execute("SELECT * FROM payment_orders WHERE order_id=?", (order_id,)).fetchone()
            if not order_row:
                pre_audit_event = (
                    "RAZORPAY_ORDER_NOT_FOUND",
                    caller_id,
                    caller_role,
                    "REJECTED",
                    f"Unrecognized order_id '{order_id}' presented for booking '{booking_id}'",
                    booking_id,
                )
                state_error = HTTPException(
                    status_code=400,
                    detail="Payment order was not issued by this server or does not exist.",
                )
            else:
                order_rec = dict(order_row)
                if order_rec["gateway"] != "RAZORPAY" or order_rec["mode"] != ("PRODUCTION" if is_production else "TEST"):
                    raise HTTPException(status_code=400, detail="Invalid payment provider or mode.")
                if order_rec["booking_id"] != booking_id or order_rec["user_id"] != existing_bk["user_id"]:
                    pre_audit_event = (
                        "RAZORPAY_ORDER_BOOKING_MISMATCH",
                        caller_id,
                        caller_role,
                        "FORBIDDEN",
                        f"Order '{order_id}' belongs to booking '{order_rec['booking_id']}', not '{booking_id}'",
                        booking_id,
                    )
                    state_error = HTTPException(
                        status_code=403,
                        detail="Payment order does not belong to the requested booking.",
                    )

        if state_error is None:
            booking_amount_inr = int(existing_bk.get("amount_paid_inr") or 0)
            if booking_amount_inr <= 0:
                raise HTTPException(status_code=400, detail="Invalid server booking amount.")
            expected_amount_paise = booking_amount_inr * 100
            if str(order_rec.get("currency") or "").upper() != "INR":
                raise HTTPException(status_code=400, detail="Payment order currency mismatch (INR required).")
            if int(order_rec.get("amount_inr") or 0) != booking_amount_inr or int(order_rec.get("amount_paise") or 0) != expected_amount_paise:
                pre_audit_event = (
                    "RAZORPAY_ORDER_AMOUNT_MISMATCH",
                    caller_id,
                    caller_role,
                    "REJECTED",
                    f"Order '{order_id}' amount ({order_rec.get('amount_inr')}) != booking '{booking_id}' amount ({booking_amount_inr})",
                    booking_id,
                )
                state_error = HTTPException(status_code=400, detail="Payment order amount does not match booking amount.")

        if state_error is None:
            # Replay checks across payment_orders, bookings, and financial_ledger
            reused_order = c.execute(
                "SELECT order_id, booking_id FROM payment_orders WHERE payment_id=? AND order_id != ?",
                (payment_id, order_id),
            ).fetchone()
            reused_booking = c.execute(
                "SELECT id FROM bookings WHERE reference_number=? AND id != ?",
                (payment_id, booking_id),
            ).fetchone()
            reused_ledger = c.execute(
                "SELECT booking_id FROM financial_ledger WHERE (reference_id=? OR transaction_id=?) AND booking_id != ?",
                (payment_id, payment_id, booking_id),
            ).fetchone()
            if reused_order or reused_booking or reused_ledger:
                pre_audit_event = (
                    "RAZORPAY_PAYMENT_REPLAY_REJECTED",
                    caller_id,
                    caller_role,
                    "REJECTED",
                    f"Cross-booking payment replay blocked for payment_id '{payment_id}' on booking '{booking_id}'",
                    booking_id,
                )
                state_error = HTTPException(
                    status_code=409,
                    detail="Payment ID has already been used for another booking or transaction.",
                )

        if state_error is None:
            if order_rec.get("payment_id") and order_rec["payment_id"] != payment_id:
                raise HTTPException(
                    status_code=409,
                    detail="Payment order was already verified with a different payment ID.",
                )

            if bk_status_pre in ALREADY_PAID_STATES:
                if existing_bk.get("reference_number") == payment_id:
                    return {
                        "status": "success",
                        "booking_id": booking_id,
                        "order_id": order_id,
                        "payment_id": payment_id,
                        "booking_status": bk_status_pre,
                        "mode": order_rec.get("mode") or ("TEST_SIMULATION" if is_test_order else "PRODUCTION"),
                        "category": existing_bk.get("category", "PACKAGE"),
                        "duplicate_prevented": True,
                    }
                raise HTTPException(
                    status_code=409,
                    detail="Booking is already paid with a different payment transaction.",
                )

            order_mode = str(order_rec.get("mode") or "PRODUCTION").upper()

    if state_error is not None:
        if pre_audit_event is not None:
            log_security_event(
                pre_audit_event[0],
                pre_audit_event[1],
                pre_audit_event[2],
                pre_audit_event[3],
                pre_audit_event[4],
                target_resource_id=pre_audit_event[5],
            )
        raise state_error

    # Step 2: Trusted server-side Razorpay payment fetch whenever in production,
    # when live credentials are configured, or when order was created in PRODUCTION mode.
    require_gateway_fetch = is_production or key_secret_set or (order_mode != "TEST_SIMULATION") or (not is_test_order)
    if require_gateway_fetch:
        gw_payment = _fetch_razorpay_payment_details(payment_id)
        gw_id = str(gw_payment.get("id") or "").strip()
        gw_order_id = str(gw_payment.get("order_id") or "").strip()
        gw_status = str(gw_payment.get("status") or "").strip().lower()
        gw_currency = str(gw_payment.get("currency") or "").strip().upper()
        try:
            gw_amount_paise = int(gw_payment.get("amount"))
        except (TypeError, ValueError):
            gw_amount_paise = -1

        if gw_id != payment_id:
            log_security_event(
                "RAZORPAY_PAYMENT_ID_MISMATCH",
                caller_id,
                caller_role,
                "REJECTED",
                f"Gateway payment id '{gw_id}' != requested '{payment_id}'",
                target_resource_id=booking_id,
            )
            raise HTTPException(status_code=400, detail="Gateway payment ID mismatch.")

        if gw_order_id != order_id:
            log_security_event(
                "RAZORPAY_GATEWAY_ORDER_MISMATCH",
                caller_id,
                caller_role,
                "REJECTED",
                f"Gateway payment '{payment_id}' belongs to order '{gw_order_id}', not '{order_id}'",
                target_resource_id=booking_id,
            )
            raise HTTPException(status_code=400, detail="Gateway payment does not match the specified order.")

        if gw_status != "captured":
            log_security_event(
                "RAZORPAY_PAYMENT_NOT_CAPTURED",
                caller_id,
                caller_role,
                "REJECTED",
                f"Uncaptured payment '{payment_id}' (status={gw_status}) rejected for booking '{booking_id}'",
                target_resource_id=booking_id,
            )
            raise HTTPException(
                status_code=400,
                detail=f"Payment is not captured at gateway (status: {gw_status or 'unknown'}).",
            )

        if gw_currency != "INR":
            log_security_event(
                "RAZORPAY_CURRENCY_MISMATCH",
                caller_id,
                caller_role,
                "REJECTED",
                f"Currency mismatch ({gw_currency} != INR) for payment '{payment_id}' on booking '{booking_id}'",
                target_resource_id=booking_id,
            )
            raise HTTPException(
                status_code=400,
                detail=f"Payment currency mismatch: expected INR, received {gw_currency or 'unknown'}.",
            )

        if gw_amount_paise != expected_amount_paise:
            log_security_event(
                "RAZORPAY_AMOUNT_MISMATCH",
                caller_id,
                caller_role,
                "REJECTED",
                f"Amount mismatch ({gw_amount_paise} paise != {expected_amount_paise} paise) for booking '{booking_id}'",
                target_resource_id=booking_id,
            )
            raise HTTPException(
                status_code=400,
                detail="Verified payment amount does not match booking amount.",
            )

    # Step 3: Cross-instance atomic DB write transaction with row-level FOR UPDATE locking
    # (replaces process-local thread lock; serializes concurrent Cloud Run containers & cancellation races).
    now = time.time()
    duplicate_prevented = False
    try:
        with connect_write_tx() as c:
            row_lock = lock_row_clause(c)
            row = c.execute(f"SELECT * FROM bookings WHERE id=?{row_lock}", (booking_id,)).fetchone()
            if not row:
                raise HTTPException(status_code=404, detail="Booking not found")
            locked_bk = dict(row)

            # Re-validate booking state under exclusive row lock (blocks concurrent cancellation/refund races)
            locked_status = _validate_booking_payable_state(locked_bk, channel="RAZORPAY")

            order_row = c.execute(f"SELECT * FROM payment_orders WHERE order_id=?{row_lock}", (order_id,)).fetchone()
            if not order_row or order_row["booking_id"] != booking_id:
                raise HTTPException(status_code=403, detail="Payment order does not belong to the requested booking.")
            locked_order = dict(order_row)

            # Re-verify anti-replay atomically under DB transaction lock
            reused_order = c.execute(
                "SELECT order_id FROM payment_orders WHERE payment_id=? AND order_id != ?",
                (payment_id, order_id),
            ).fetchone()
            reused_booking = c.execute(
                "SELECT id FROM bookings WHERE reference_number=? AND id != ?",
                (payment_id, booking_id),
            ).fetchone()
            reused_ledger = c.execute(
                "SELECT booking_id FROM financial_ledger WHERE (reference_id=? OR transaction_id=?) AND booking_id != ?",
                (payment_id, payment_id, booking_id),
            ).fetchone()
            if reused_order or reused_booking or reused_ledger:
                raise HTTPException(
                    status_code=409,
                    detail="Payment ID has already been used for another booking or transaction.",
                )

            if locked_status in ALREADY_PAID_STATES:
                if locked_bk.get("reference_number") == payment_id:
                    duplicate_prevented = True
                    updated = locked_bk
                else:
                    raise HTTPException(
                        status_code=409,
                        detail="Booking is already paid with a different payment transaction.",
                    )
            else:
                if locked_order.get("payment_id") and locked_order["payment_id"] != payment_id:
                    raise HTTPException(
                        status_code=409,
                        detail="Payment order was already verified with a different payment ID.",
                    )

                c.execute(
                    """
                    UPDATE payment_orders
                    SET status='CAPTURED', payment_id=?, verified_at=?
                    WHERE order_id=? AND booking_id=?
                    """,
                    (payment_id, now, order_id, booking_id),
                )
                verify_event_key = f"razorpay_verify:{booking_id}:{payment_id}"
                c.execute(
                    """
                    INSERT OR IGNORE INTO idempotency_log (
                        event_id, event_type, processed_at, payload_json,
                        status, attempt_count, last_error, locked_at, updated_at
                    ) VALUES (?, 'RAZORPAY_VERIFY', ?, ?, 'PROCESSED', 1, '', NULL, ?)
                    """,
                    (
                        verify_event_key,
                        now,
                        json.dumps({"booking_id": booking_id, "order_id": order_id, "payment_id": payment_id}),
                        now,
                    ),
                )
                c.execute(
                    """
                    UPDATE bookings
                    SET status='PAID', payment_mode='RAZORPAY', reference_number=?
                    WHERE id=?
                    """,
                    (payment_id, booking_id),
                )
                updated = dict(c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone())
                _record_paid_settlement_in_tx(
                    c,
                    booking=updated,
                    transaction_id=payment_id,
                    payment_method="RAZORPAY",
                    reference_id=payment_id,
                    initiated_by=updated["user_id"],
                    confirmed_by="RAZORPAY_VERIFY_API",
                )
    except HTTPException:
        raise
    except Exception as exc:
        if _is_unique_constraint_error(exc):
            with connect() as c:
                bk_check = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()
            if bk_check and str(bk_check["status"]).upper() in ALREADY_PAID_STATES and bk_check["reference_number"] == payment_id:
                duplicate_prevented = True
                updated = dict(bk_check)
            else:
                raise HTTPException(
                    status_code=409,
                    detail="Concurrent payment conflict: booking or payment ID has already been settled.",
                )
        else:
            raise

    if duplicate_prevented:
        return {
            "status": "success",
            "booking_id": booking_id,
            "order_id": order_id,
            "payment_id": payment_id,
            "booking_status": str(updated.get("status") or "PAID").upper(),
            "mode": order_mode,
            "category": updated.get("category", "PACKAGE"),
            "duplicate_prevented": True,
        }

    log_security_event(
        "RAZORPAY_PAYMENT_VERIFIED",
        caller_id,
        caller_role,
        "SUCCESS",
        f"Verified Razorpay payment '{payment_id}' for order '{order_id}' on booking '{booking_id}' (Rs.{booking_amount_inr})",
        target_resource_id=booking_id,
    )

    if firestore_sync.enabled:
        try:
            await firestore_sync.sync_booking(updated)
        except Exception as e:
            logging.warning(f"Firestore sync skipped: {e}")

    return {
        "status": "success",
        "booking_id": booking_id,
        "order_id": order_id,
        "payment_id": payment_id,
        "booking_status": "PAID",
        "mode": order_mode,
        "category": updated.get("category", "PACKAGE"),
    }

@router.get("/history/{user_id}")
async def get_payment_history(
    user_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Retrieves payment history for a given user (strictly isolated to owner or admin).
    """
    if not current_user or not current_user.get("user_id"):
        raise HTTPException(status_code=401, detail="Authentication required")
    check_owner_or_admin(user_id, current_user)
    with connect() as c:
        rows = c.execute("""
            SELECT id, item_title, category, amount_paid_inr, status, date, reference_number, payment_mode, payment_gateway, created_at
            FROM bookings
            WHERE user_id=?
            ORDER BY created_at DESC
        """, (user_id,)).fetchall()
        return [dict(r) for r in rows]

@router.post("/webhook/razorpay")
async def razorpay_webhook(
    request: Request,
    x_razorpay_signature: Optional[str] = Header(None),
):
    """Verify the Razorpay webhook signature before accepting any event."""
    creds = gateway_credentials()
    if not lifecycle_ready():
        raise HTTPException(status_code=410, detail="Webhook intake disabled.")
    raw_body = await request.body()
    secret = str(creds["webhook_secret"] or "").strip()
    if not secret:
        raise HTTPException(status_code=503, detail="Razorpay webhook secret is not configured.")
    if not x_razorpay_signature:
        raise HTTPException(status_code=400, detail="Missing signature header.")

    expected_signature = hmac.new(
        secret.encode("utf-8"),
        raw_body,
        hashlib.sha256,
    ).hexdigest()
    if not hmac.compare_digest(expected_signature, x_razorpay_signature):
        logging.error("Razorpay Webhook: Invalid signature")
        raise HTTPException(status_code=400, detail="Invalid signature.")

    try:
        data = json.loads(raw_body.decode("utf-8")) if raw_body else {}
    except Exception:
        raise HTTPException(status_code=400, detail="Invalid JSON webhook payload")

    event = data.get("event")
    event_id = (
        data.get("event_id")
        or data.get("id")
        or f"evt_{hashlib.sha256(raw_body).hexdigest()[:24] if raw_body else uuid.uuid4().hex}"
    )
    payload = data.get("payload", {})
    now = time.time()
    stale_timeout = max(5, int(getattr(settings, "WEBHOOK_PROCESSING_TIMEOUT_SECONDS", 120)))
    recovered_from_crash = False
    payload_snippet = json.dumps({"event": event, "event_id": event_id})

    # Phase 1 (Tx 1): Durable intake (RECEIVED) + atomic lease claim (PROCESSING)
    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)
        c.execute(
            """
            INSERT OR IGNORE INTO idempotency_log (
                event_id, event_type, processed_at, payload_json,
                status, attempt_count, last_error, locked_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, 0, '', NULL, ?)
            """,
            (event_id, event, now, payload_snippet, WEBHOOK_STATUS_RECEIVED, now),
        )
        evt_row = c.execute(
            f"SELECT * FROM idempotency_log WHERE event_id=?{row_lock}",
            (event_id,),
        ).fetchone()
        evt_rec = dict(evt_row) if evt_row else {}
        evt_status = str(evt_rec.get("status") or WEBHOOK_STATUS_PROCESSED).strip().upper()
        locked_at = evt_rec.get("locked_at")

        if evt_status == WEBHOOK_STATUS_PROCESSED:
            logging.info(f"Razorpay Webhook: Duplicate processed event {event_id} skipped.")
            return {
                "status": "duplicate_skipped",
                "event_id": event_id,
                "processing_state": WEBHOOK_STATUS_PROCESSED,
                "notice": "Event was already processed idempotently.",
            }

        if evt_status == WEBHOOK_STATUS_PROCESSING:
            is_stale = locked_at is None or (now - float(locked_at)) >= stale_timeout
            if not is_stale:
                logging.info(f"Razorpay Webhook: Concurrent in-progress event {event_id} skipped.")
                return {
                    "status": "duplicate_skipped",
                    "event_id": event_id,
                    "processing_state": WEBHOOK_STATUS_PROCESSING,
                    "in_progress": True,
                    "notice": "Event is currently being processed by another worker.",
                }
            recovered_from_crash = True

        # Claim lease for RECEIVED, FAILED, or stale PROCESSING (crash recovery)
        c.execute(
            """
            UPDATE idempotency_log
            SET status=?, attempt_count=COALESCE(attempt_count, 0) + 1,
                locked_at=?, updated_at=?, last_error=''
            WHERE event_id=?
            """,
            (WEBHOOK_STATUS_PROCESSING, now, now, event_id),
        )

    if recovered_from_crash:
        log_security_event(
            "RAZORPAY_WEBHOOK_CRASH_RECOVERY",
            None,
            "WEBHOOK",
            "SUCCESS",
            f"Recovered stale PROCESSING webhook event '{event_id}' after timeout ({stale_timeout}s)",
            target_resource_id=event_id,
        )

    # Phase 2 (Tx 2): Execute settlement AND mark event PROCESSED in the SAME atomic transaction.
    # If anything raises, Tx 2 rolls back ALL financial mutations and Phase 3 marks status=FAILED.
    payment_entity = payload.get("payment", {}).get("entity", {})
    payment_id = payment_entity.get("id")
    order_id = payment_entity.get("order_id")
    booking_id = payment_entity.get("notes", {}).get("booking_id") or data.get("booking_id")

    post_commit_sync_booking: Optional[Dict[str, Any]] = None
    post_commit_audit_events = []

    try:
        with connect_write_tx() as c:
            row_lock = lock_row_clause(c)
            check_evt = c.execute(
                f"SELECT status FROM idempotency_log WHERE event_id=?{row_lock}",
                (event_id,),
            ).fetchone()
            if check_evt and str(check_evt["status"] or "").upper() == WEBHOOK_STATUS_PROCESSED:
                return {
                    "status": "duplicate_skipped",
                    "event_id": event_id,
                    "processing_state": WEBHOOK_STATUS_PROCESSED,
                    "notice": "Event was already processed idempotently.",
                }

            if event in ("payment.captured", "payment.failed"):
                bound = c.execute("SELECT * FROM payment_orders WHERE order_id=? AND gateway='RAZORPAY'", (order_id,)).fetchone()
                if (not bound or not payment_id or bound["mode"] != ("PRODUCTION" if settings.is_production_environment() else "TEST")
                        or (booking_id and booking_id != bound["booking_id"])
                        or payment_entity.get("currency") != "INR" or payment_entity.get("amount") != bound["amount_paise"]
                        or payment_entity.get("status") != event.split(".")[1]):
                    raise HTTPException(status_code=400, detail="Webhook does not match a recorded order.")
                booking_id = bound["booking_id"]
            if event == "payment.captured":
                if booking_id:
                    post_commit_sync_booking, audits = _settle_webhook_payment_in_tx(
                        c,
                        booking_id=booking_id,
                        payment_id=payment_id,
                        order_id=order_id,
                        amount_paise=payment_entity.get("amount"),
                        currency=payment_entity.get("currency"),
                        payment_status=payment_entity.get("status"),
                        now=time.time(),
                    )
                    post_commit_audit_events.extend(audits)
                else:
                    logging.warning(f"Razorpay Webhook: No booking_id in notes for payment {payment_id}")
            elif event == "payment.failed":
                if booking_id:
                    _fail_webhook_payment_in_tx(c, booking_id=booking_id, payment_id=payment_id)
            elif event == "refund.processed":
                refund_entity = payload.get("refund", {}).get("entity", {})
                gw_refund_id = refund_entity.get("id")
                bound = c.execute("SELECT * FROM payment_orders WHERE payment_id=? AND gateway='RAZORPAY' AND status='CAPTURED'",
                                  (refund_entity.get("payment_id"),)).fetchone()
                if (not bound or not gw_refund_id or refund_entity.get("amount") != bound["amount_paise"]
                        or refund_entity.get("currency") != "INR" or refund_entity.get("status") != "processed"):
                    raise HTTPException(status_code=409, detail="Refund requires reconciliation.")
                rf_booking_id = bound["booking_id"]
                rf_amount_inr = bound["amount_inr"]
                if rf_booking_id:
                    audits = _settle_webhook_refund_in_tx(
                        c,
                        booking_id=rf_booking_id,
                        gateway_refund_id=gw_refund_id,
                        amount_inr=rf_amount_inr,
                        now=time.time(),
                    )
                    post_commit_audit_events.extend(audits)

            finish_ts = time.time()
            c.execute(
                """
                UPDATE idempotency_log
                SET status=?, processed_at=?, updated_at=?, locked_at=NULL, last_error=''
                WHERE event_id=?
                """,
                (WEBHOOK_STATUS_PROCESSED, finish_ts, finish_ts, event_id),
            )
    except HTTPException as http_exc:
        # Tx 2 rolled back completely. Mark event FAILED so legitimate retries are NOT blocked.
        err_msg = f"HTTP {http_exc.status_code}: {http_exc.detail}"[:500]
        try:
            with connect_write_tx() as fc:
                fc.execute(
                    """
                    UPDATE idempotency_log
                    SET status=?, last_error=?, locked_at=NULL, updated_at=?
                    WHERE event_id=? AND status != ?
                    """,
                    (WEBHOOK_STATUS_FAILED, err_msg, time.time(), event_id, WEBHOOK_STATUS_PROCESSED),
                )
        except Exception as rec_exc:
            logging.error(f"Failed to record webhook FAILED status for {event_id}: {rec_exc}")
        log_security_event(
            "RAZORPAY_WEBHOOK_FAILED",
            None,
            "WEBHOOK",
            "REJECTED",
            f"Webhook event '{event_id}' ({event}) failed and remains retryable: {err_msg}",
            target_resource_id=booking_id or event_id,
        )
        raise
    except Exception as exc:
        err_msg = str(exc)[:500]
        try:
            with connect_write_tx() as fc:
                fc.execute(
                    """
                    UPDATE idempotency_log
                    SET status=?, last_error=?, locked_at=NULL, updated_at=?
                    WHERE event_id=? AND status != ?
                    """,
                    (WEBHOOK_STATUS_FAILED, err_msg, time.time(), event_id, WEBHOOK_STATUS_PROCESSED),
                )
        except Exception as rec_exc:
            logging.error(f"Failed to record webhook FAILED status for {event_id}: {rec_exc}")
        logging.error(f"Razorpay Webhook Error for {event_id}: {exc}")
        raise HTTPException(status_code=500, detail=f"Internal server error: {str(exc)}")

    for evt_type, uid, actor_role, st, detail, res_id in post_commit_audit_events:
        log_security_event(evt_type, uid, actor_role, st, detail, target_resource_id=res_id)

    if post_commit_sync_booking is not None:
        try:
            await firestore_sync.sync_booking(post_commit_sync_booking)
        except Exception as e:
            logging.warning(f"Firestore sync skipped: {e}")

    resp = {
        "status": "processed",
        "event": event,
        "event_id": event_id,
        "processing_state": WEBHOOK_STATUS_PROCESSED,
    }
    if recovered_from_crash:
        resp["recovered_from_crash"] = True
    return resp


def _settle_webhook_payment_in_tx(
    c,
    *,
    booking_id: str,
    payment_id: str,
    order_id: Optional[str] = None,
    amount_paise: Optional[int] = None,
    currency: Optional[str] = None,
    payment_status: Optional[str] = None,
    now: float,
):
    """
    Executes Razorpay `payment.captured` settlement inside the caller's active write transaction.
    Enforces row-level locking, anti-replay, amount/currency/order verification, and strict
    booking state transition validation (rejecting CANCELLED/REFUNDED/REFUND_PENDING/REJECTED).
    """
    audits = []
    row_lock = lock_row_clause(c)
    row = c.execute(f"SELECT * FROM bookings WHERE id=?{row_lock}", (booking_id,)).fetchone()
    if not row:
        logging.error(f"Payment Success: Booking {booking_id} not found")
        return None, audits
    booking = dict(row)

    # 1. Reject cross-booking payment replay first
    reused_bk = c.execute(
        "SELECT id FROM bookings WHERE reference_number=? AND id != ?",
        (payment_id, booking_id),
    ).fetchone()
    reused_ord = c.execute(
        "SELECT order_id FROM payment_orders WHERE payment_id=? AND booking_id != ?",
        (payment_id, booking_id),
    ).fetchone()
    reused_led = c.execute(
        "SELECT booking_id FROM financial_ledger WHERE (reference_id=? OR transaction_id=?) AND booking_id != ?",
        (payment_id, payment_id, booking_id),
    ).fetchone()
    if reused_bk or reused_ord or reused_led:
        raise HTTPException(status_code=409, detail="Payment ID already used for another booking.")

    # 2. Enforce booking payment state machine (reject CANCELLED, REFUNDED, REFUND_PENDING, REJECTED, DIRECT_UPI)
    bk_status = _validate_booking_payable_state(booking, channel="RAZORPAY")

    if payment_status is not None and str(payment_status).strip().lower() != "captured":
        raise HTTPException(status_code=400, detail=f"Webhook payment status is not captured ({payment_status}).")

    if currency is not None and str(currency).strip().upper() != "INR":
        raise HTTPException(status_code=400, detail=f"Webhook payment currency mismatch ({currency}).")

    expected_paise = int(booking.get("amount_paid_inr") or 0) * 100
    if amount_paise is not None and int(amount_paise) != expected_paise:
        raise HTTPException(status_code=400, detail="Webhook payment amount does not match booking amount.")

    if order_id:
        ord_row = c.execute(f"SELECT * FROM payment_orders WHERE order_id=?{row_lock}", (order_id,)).fetchone()
        if ord_row:
            if ord_row["booking_id"] != booking_id:
                raise HTTPException(status_code=403, detail="Webhook order_id does not belong to booking.")

    # 3. Safe idempotent handling for an already-PAID/CONFIRMED booking (no duplicate ledger/invoice or overwrite)
    if bk_status in ALREADY_PAID_STATES:
        if order_id and booking.get("reference_number") == payment_id:
            c.execute(
                "UPDATE payment_orders SET status='CAPTURED', payment_id=?, verified_at=? WHERE order_id=? AND booking_id=?",
                (payment_id, now, order_id, booking_id),
            )
        if booking.get("reference_number") != payment_id:
            audits.append((
                "RAZORPAY_WEBHOOK_ALREADY_PAID_IGNORED",
                booking.get("user_id"),
                "WEBHOOK",
                "SUCCESS",
                f"Booking '{booking_id}' already {bk_status} (ref={booking.get('reference_number')}); webhook payment '{payment_id}' ignored idempotently without duplicate ledger write",
                booking_id,
            ))
        return booking, audits

    if order_id:
        c.execute(
            "UPDATE payment_orders SET status='CAPTURED', payment_id=?, verified_at=? WHERE order_id=? AND booking_id=?",
            (payment_id, now, order_id, booking_id),
        )

    c.execute(
        """
        UPDATE bookings
        SET status='PAID', payment_mode='RAZORPAY', reference_number=?
        WHERE id=? AND status NOT IN ('PAID', 'CONFIRMED', 'CANCELLED', 'REFUNDED', 'REFUND_PENDING', 'REJECTED')
        """,
        (payment_id, booking_id),
    )

    updated_row = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()
    b = dict(updated_row)
    _record_paid_settlement_in_tx(
        c,
        booking=b,
        transaction_id=payment_id,
        payment_method="RAZORPAY_WEBHOOK",
        reference_id=payment_id,
        initiated_by=b["user_id"],
        confirmed_by="RAZORPAY_WEBHOOK",
    )
    audits.append((
        "RAZORPAY_WEBHOOK_SETTLED",
        b.get("user_id"),
        "WEBHOOK",
        "SUCCESS",
        f"Booking {booking_id} marked PAID via Razorpay webhook payment {payment_id}",
        booking_id,
    ))
    logging.info(f"Booking {booking_id} marked as PAID via Razorpay {payment_id}")
    return b, audits


def _fail_webhook_payment_in_tx(c, *, booking_id: str, payment_id: str) -> None:
    row_lock = lock_row_clause(c)
    row = c.execute(f"SELECT status FROM bookings WHERE id=?{row_lock}", (booking_id,)).fetchone()
    if not row:
        return
    cur_status = str(row["status"] or "").strip().upper()
    if cur_status in ALREADY_PAID_STATES or cur_status in TERMINAL_NON_PAYABLE_STATES:
        return
    c.execute(
        """
        UPDATE bookings
        SET status='PAYMENT_FAILED', reference_number=?
        WHERE id=? AND status NOT IN ('PAID', 'CONFIRMED', 'CANCELLED', 'REFUNDED', 'REFUND_PENDING', 'REJECTED')
        """,
        (payment_id, booking_id),
    )
    logging.info(f"Booking {booking_id} marked as PAYMENT_FAILED via Razorpay {payment_id}")


def _revoke_refunded_pass(c, booking_id, now):
    """Revoke once and remove the refunded term from the linked subscription."""
    grant = c.execute(
        f"SELECT * FROM membership_entitlements WHERE booking_id=? AND status='ACTIVE'{lock_row_clause(c)}",
        (booking_id,),
    ).fetchone()
    if not grant:
        return
    c.execute("UPDATE membership_entitlements SET status='REVOKED' WHERE booking_id=?", (booking_id,))
    # A scoped daily grant does not extend the catalogue subscription.
    booking = c.execute("SELECT item_id, sub_item_id FROM bookings WHERE id=?", (booking_id,)).fetchone()
    if booking and booking["item_id"] == "plan_daily" and booking["sub_item_id"]:
        return
    uid = grant["user_id"]
    sub = c.execute(
        f"SELECT * FROM user_subscriptions WHERE user_id=? AND status='ACTIVE'{lock_row_clause(c)}",
        (uid,),
    ).fetchone()
    if not sub or float(sub["expires_at"]) <= now:
        return
    # Rebuild only a verifiable chain of paid terms. Never overwrite a separate
    # promotional grant or an administrator-adjusted subscription.
    terms = c.execute("""
        SELECT e.booking_id, e.plan_id, e.granted_at, p.duration_days
        FROM membership_entitlements e JOIN bookings b ON b.id=e.booking_id
        LEFT JOIN membership_plans p ON p.plan_id=e.plan_id AND p.catalog_version>=2
        WHERE e.user_id=? AND b.category='MEMBERSHIP' AND (e.status='ACTIVE' OR e.booking_id=?)
          AND NOT (e.plan_id='plan_daily' AND COALESCE(b.sub_item_id,'')<>'')
        ORDER BY e.granted_at, e.booking_id
    """, (uid, booking_id)).fetchall()
    original = remaining = 0.0
    latest = None
    for term in terms:
        days = term["duration_days"] or MEMBERSHIP_PLANS.get(term["plan_id"], {}).get("duration_days")
        if not days:
            continue
        start = float(term["granted_at"])
        original = max(start, original) + int(days) * 86400
        if term["booking_id"] != booking_id:
            remaining = max(start, remaining) + int(days) * 86400
            latest = term
    if abs(original - float(sub["expires_at"])) > 0.001 or remaining == original:
        return
    if latest and remaining > now:
        c.execute("UPDATE user_subscriptions SET expires_at=?,plan_id=?,created_at=? WHERE user_id=?",
                  (remaining, latest["plan_id"], latest["granted_at"], uid))
    else:
        c.execute("UPDATE user_subscriptions SET status='CANCELLED',expires_at=? WHERE user_id=?", (now, uid))


def _settle_webhook_refund_in_tx(
    c,
    *,
    booking_id: str,
    gateway_refund_id: str,
    amount_inr: int,
    now: float,
):
    audits = []
    row_lock = lock_row_clause(c)
    row = c.execute(f"SELECT * FROM bookings WHERE id=?{row_lock}", (booking_id,)).fetchone()
    if not row:
        logging.warning(f"Refund Webhook: Booking {booking_id} not found")
        return audits
    booking = dict(row)
    final_amount = amount_inr if amount_inr > 0 else int(booking.get("amount_paid_inr") or 0)
    rf_row = c.execute(
        f"SELECT * FROM refunds WHERE booking_id=? ORDER BY created_at DESC LIMIT 1{row_lock}",
        (booking_id,),
    ).fetchone()
    if rf_row:
        rf_id = rf_row["id"]
        c.execute(
            """
            UPDATE refunds
            SET status='REFUNDED', gateway_refund_id=?, processed_by='RAZORPAY_WEBHOOK',
                confirmation_source='RAZORPAY_WEBHOOK', gateway_confirmed_at=?,
                updated_at=?, processed_at=?
            WHERE id=?
            """,
            (gateway_refund_id, now, now, now, rf_id),
        )
    else:
        rf_id = f"RFND-{uuid.uuid4().hex[:8].upper()}"
        c.execute(
            """
            INSERT INTO refunds (
                id, booking_id, user_id, payment_transaction_id, payment_method,
                amount_inr, reason, status, gateway_refund_id, requested_by,
                processed_by, admin_notes, confirmation_source, gateway_confirmed_at,
                created_at, updated_at, processed_at
            ) VALUES (?, ?, ?, ?, 'RAZORPAY', ?, 'Gateway refund webhook', 'REFUNDED', ?, 'RAZORPAY_WEBHOOK', 'RAZORPAY_WEBHOOK', 'Completed via Razorpay webhook', 'RAZORPAY_WEBHOOK', ?, ?, ?, ?)
            """,
            (rf_id, booking_id, booking["user_id"], booking.get("reference_number") or "", final_amount, gateway_refund_id, now, now, now, now),
        )
    c.execute("UPDATE bookings SET status='REFUNDED' WHERE id=?", (booking_id,))
    _revoke_refunded_pass(c, booking_id, now)
    existing_debit = c.execute(
        "SELECT id FROM financial_ledger WHERE booking_id=? AND transaction_id=? AND transaction_type='DEBIT'",
        (booking_id, rf_id),
    ).fetchone()
    if not existing_debit:
        c.execute(
            """
            INSERT INTO financial_ledger (
                id, booking_id, transaction_id, payment_method, amount_inr,
                transaction_type, reference_id, initiated_by, confirmed_by, created_at
            ) VALUES (?, ?, ?, 'RAZORPAY', ?, 'DEBIT', ?, ?, 'RAZORPAY_WEBHOOK', ?)
            """,
            (f"led_rf_{uuid.uuid4().hex[:10]}", booking_id, rf_id, final_amount, gateway_refund_id, booking["user_id"], now),
        )
    audits.append((
        "REFUND_GATEWAY_CONFIRMED",
        "RAZORPAY_WEBHOOK",
        "WEBHOOK",
        "SUCCESS",
        f"Razorpay webhook confirmed refund {rf_id} (Ref={gateway_refund_id}, Rs.{final_amount}) for booking {booking_id}",
        rf_id,
    ))
    return audits


async def handle_payment_success(
    booking_id: str,
    payment_id: str,
    *,
    order_id: Optional[str] = None,
    amount_paise: Optional[int] = None,
    currency: Optional[str] = None,
    payment_status: Optional[str] = None,
):
    """Backward-compatible wrapper executing atomic DB-locked payment settlement."""
    with connect_write_tx() as c:
        booking_after, audits = _settle_webhook_payment_in_tx(
            c,
            booking_id=booking_id,
            payment_id=payment_id,
            order_id=order_id,
            amount_paise=amount_paise,
            currency=currency,
            payment_status=payment_status,
            now=time.time(),
        )
    for evt_type, uid, actor_role, st, detail, res_id in audits:
        log_security_event(evt_type, uid, actor_role, st, detail, target_resource_id=res_id)
    if booking_after is not None:
        try:
            await firestore_sync.sync_booking(booking_after)
        except Exception as e:
            logging.warning(f"Firestore sync skipped: {e}")


async def handle_payment_failure(booking_id: str, payment_id: str):
    """Marks booking payment as failed inside a locked write transaction."""
    with connect_write_tx() as c:
        _fail_webhook_payment_in_tx(c, booking_id=booking_id, payment_id=payment_id)


async def handle_webhook_refund_processed(booking_id: str, gateway_refund_id: str, amount_inr: int):
    """Backward-compatible wrapper executing atomic DB-locked refund webhook completion."""
    with connect_write_tx() as c:
        audits = _settle_webhook_refund_in_tx(
            c,
            booking_id=booking_id,
            gateway_refund_id=gateway_refund_id,
            amount_inr=amount_inr,
            now=time.time(),
        )
    for evt_type, uid, actor_role, st, detail, res_id in audits:
        log_security_event(evt_type, uid, actor_role, st, detail, target_resource_id=res_id)


@router.post("/payu/create-order")
async def retired_payu_create_order():
    """Legacy PayU Hosted Checkout retired. Razorpay checkout remains disabled pending secure lifecycle verification."""
    raise HTTPException(status_code=410, detail="Legacy PayU Hosted Checkout has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.")


@router.post("/payu/verify")
async def retired_payu_verify():
    """Legacy PayU verification retired. Razorpay checkout remains disabled pending secure lifecycle verification."""
    raise HTTPException(status_code=410, detail="Legacy PayU verification has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.")


@router.post("/payu/callback")
@router.get("/payu/callback")
async def retired_payu_callback():
    """Legacy PayU callback retired. Razorpay checkout remains disabled pending secure lifecycle verification."""
    raise HTTPException(status_code=410, detail="Legacy PayU callback has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.")


@router.post("/upi/initiate")
async def retired_google_pay_upi_initiate():
    """Legacy Google Pay Direct UPI retired. Razorpay checkout remains disabled pending secure lifecycle verification."""
    raise HTTPException(status_code=410, detail="Legacy Google Pay Direct UPI has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.")


@router.post("/upi/response")
async def retired_google_pay_upi_response():
    """Legacy Google Pay Direct UPI callback retired. Razorpay checkout remains disabled pending secure lifecycle verification."""
    raise HTTPException(status_code=410, detail="Legacy Google Pay Direct UPI response processing has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.")


@router.post("/observer/credit")
async def retired_upi_observer_credit():
    """Legacy UPI notification observer retired. Razorpay checkout remains disabled pending secure lifecycle verification."""
    raise HTTPException(status_code=410, detail="Legacy UPI notification observer has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.")


@router.get("/upi/config")
async def get_upi_config_in_payments():
    """Read-only retired gateway status indicator."""
    return {
        "gateway_retired": True,
        "active_gateway": "NONE",
        "target_gateway": "RAZORPAY",
        "live_payments_enabled": False,
        "observer_enabled": False,
        "automatic_payment_approval": False,
        "detail": "No payment gateway is active. PayU, PayPur and Direct UPI are retired. Razorpay checkout remains disabled pending secure lifecycle verification.",
    }


@router.post("/direct-upi/initiate")
async def initiate_direct_upi_payment(
    req: DirectUpiInitiateRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Legacy Direct UPI payment retired. Razorpay checkout remains disabled pending secure lifecycle verification."""
    raise HTTPException(status_code=410, detail="Legacy Direct UPI payment has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.")

    now = time.time()
    txn_id = f"UPI-{uuid.uuid4().hex[:8].upper()}"

    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)
        row = c.execute(f"SELECT * FROM bookings WHERE id=?{row_lock}", (req.booking_id,)).fetchone()
        if row:
            booking = dict(row)
            check_owner_or_admin(booking["user_id"], current_user)
            bk_st = str(booking.get("status") or "").strip().upper()
            if bk_st in ALREADY_PAID_STATES:
                raise HTTPException(status_code=409, detail="Booking is already paid.")
            if bk_st in TERMINAL_NON_PAYABLE_STATES:
                raise HTTPException(status_code=409, detail=f"Cannot initiate Direct UPI payment for booking in state '{bk_st}'.")
            existing_pending = c.execute(
                """
                SELECT * FROM direct_upi_transactions
                WHERE booking_id=? AND status='AWAITING_UPI_VERIFICATION'
                ORDER BY created_at DESC LIMIT 1
                """,
                (req.booking_id,),
            ).fetchone()
            if existing_pending:
                ep = dict(existing_pending)
                upi_intent = (
                    f"upi://pay?pa={ep['upi_id']}&pn={urllib.parse.quote(ep['payee_name'])}"
                    f"&am={ep['amount_inr']}&cu=INR&tr={urllib.parse.quote(ep['reference_number'])}"
                    f"&tn={urllib.parse.quote('RoamingIQ Booking ' + req.booking_id)}"
                )
                return {
                    "status": "AWAITING_UPI_VERIFICATION",
                    "transaction_id": ep["id"],
                    "booking_id": req.booking_id,
                    "upi_id": ep["upi_id"],
                    "payee_name": ep["payee_name"],
                    "amount_inr": int(ep["amount_inr"]),
                    "reference_number": ep["reference_number"],
                    "upi_intent_url": upi_intent,
                    "booking_status": "AWAITING_UPI_VERIFICATION",
                    "duplicate_prevented": True,
                    "message": "An active Direct UPI payment request already exists for this booking.",
                }
            server_amount = int(booking.get("amount_paid_inr") or 0)
            amount_inr = server_amount if server_amount > 0 else int(req.amount_inr or 0)
            if amount_inr <= 0:
                raise HTTPException(status_code=400, detail="Payment amount must be greater than zero.")
            customer_name = booking.get("guest_name") or current_user.get("full_name") or "Traveler"
            ref_no = req.reference_number or booking.get("reference_number") or txn_id
            c.execute("""
                UPDATE bookings
                SET status='AWAITING_UPI_VERIFICATION', payment_mode='DIRECT_UPI'
                WHERE id=?
            """, (req.booking_id,))
        else:
            cat_upper = (req.category or "").strip().upper()
            resolved_title = (req.item_title or "").strip()
            resolved_item_id = (req.plan_id or req.booking_id or "").strip()

            if cat_upper == "MEMBERSHIP" or resolved_item_id in MEMBERSHIP_PLANS:
                plan = MEMBERSHIP_PLANS.get(resolved_item_id)
                if not plan:
                    raise HTTPException(status_code=422, detail="Invalid membership plan_id")
                if resolved_item_id == "plan_daily":
                    raise HTTPException(status_code=422, detail="Create a destination-specific pass booking first.")
                amount_inr = int(plan["price_inr"])
                resolved_title = plan["title"]
                cat_upper = "MEMBERSHIP"
            elif cat_upper == "PACKAGE" and resolved_item_id:
                pkg = c.execute("SELECT title, price_inr, discounted_price_inr FROM packages WHERE id=?", (resolved_item_id,)).fetchone()
                if pkg:
                    unit = pkg["discounted_price_inr"] if (pkg["discounted_price_inr"] or 0) > 0 else pkg["price_inr"]
                    amount_inr = int(unit)
                    resolved_title = pkg["title"]
                else:
                    if not resolved_title or not req.amount_inr or req.amount_inr <= 0:
                        raise HTTPException(status_code=404, detail="Booking not found")
                    amount_inr = int(req.amount_inr)
            elif cat_upper == "ACTIVITY" and resolved_item_id:
                act = c.execute("SELECT title, price_inr, discounted_price_inr FROM activities WHERE id=?", (resolved_item_id,)).fetchone()
                if act:
                    unit = act["discounted_price_inr"] if (act["discounted_price_inr"] or 0) > 0 else act["price_inr"]
                    amount_inr = int(unit)
                    resolved_title = act["title"]
                else:
                    if not resolved_title or not req.amount_inr or req.amount_inr <= 0:
                        raise HTTPException(status_code=404, detail="Booking not found")
                    amount_inr = int(req.amount_inr)
            else:
                if not resolved_title or not cat_upper or not req.amount_inr or req.amount_inr <= 0:
                    raise HTTPException(status_code=404, detail="Booking not found")
                amount_inr = int(req.amount_inr)

            customer_name = current_user.get("full_name") or current_user.get("email") or "Traveler"
            ref_no = req.reference_number or f"REF-{cat_upper[:3]}-{uuid.uuid4().hex[:6].upper()}"
            c.execute("""
                INSERT INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    sub_item_id, payment_mode, passenger_count, passenger_phone, notes, created_at
                ) VALUES (?, ?, 'op_roamingiq', ?, ?, ?, ?, 'AWAITING_UPI_VERIFICATION', ?, ?, ?, '', 'DIRECT_UPI', 1, '', '', ?)
            """, (
                req.booking_id,
                user_id,
                resolved_item_id,
                resolved_title,
                cat_upper,
                amount_inr,
                time.strftime("%Y-%m-%d"),
                ref_no,
                customer_name,
                now,
            ))

        c.execute("""
            INSERT INTO direct_upi_transactions (
                id, booking_id, user_id, customer_name, upi_id, payee_name,
                amount_inr, reference_number, status, initiated_by, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'AWAITING_UPI_VERIFICATION', ?, ?)
        """, (
            txn_id,
            req.booking_id,
            user_id,
            customer_name,
            settings.DIRECT_UPI_VPA,
            settings.DIRECT_UPI_PAYEE_NAME,
            amount_inr,
            ref_no,
            user_id,
            now,
        ))
        booking_after = dict(c.execute("SELECT * FROM bookings WHERE id=?", (req.booking_id,)).fetchone())

    log_security_event(
        "DIRECT_UPI_INITIATED",
        user_id,
        current_user.get("role", "CUSTOMER"),
        "SUCCESS",
        f"Direct UPI transaction {txn_id} initiated for booking {req.booking_id} (Rs.{amount_inr})",
        target_resource_id=req.booking_id,
    )
    if firestore_sync.enabled:
        try:
            await firestore_sync.sync_booking(booking_after)
        except Exception:
            pass

    return {
        "status": "AWAITING_UPI_VERIFICATION",
        "transaction_id": txn_id,
        "booking_id": req.booking_id,
        "upi_id": settings.DIRECT_UPI_VPA,
        "payee_name": settings.DIRECT_UPI_PAYEE_NAME,
        "amount_inr": amount_inr,
        "reference_number": ref_no,
        "message": "Direct UPI transfer recorded and awaiting authoritative bank reconciliation.",
    }


@router.get("/direct-upi/transactions")
async def list_direct_upi_transactions(
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Lists Direct UPI transactions. Admins view all platform transactions ONLY after active
    DB admin account verification (P1-3); customers view only their own. Operators are forbidden.
    """
    if not current_user or not current_user.get("user_id"):
        raise HTTPException(status_code=401, detail="Authentication required")
    role = str(current_user.get("role") or "CUSTOMER").strip().upper()
    user_id = current_user.get("user_id")
    if role == "OPERATOR":
        log_security_event(
            "DIRECT_UPI_QUEUE_ACCESS_DENIED",
            user_id,
            "OPERATOR",
            "FORBIDDEN",
            "Operator attempted to access platform Direct UPI transactions",
        )
        raise HTTPException(status_code=403, detail="Operators are not authorized to access platform payment transactions.")

    is_verified_admin = False
    if role in ("ADMIN", "SUPERADMIN"):
        verified_admin = _verify_active_db_admin(user_id, role, require_db_user=True)
        is_verified_admin = True
        log_security_event(
            "DIRECT_UPI_ADMIN_QUEUE_ACCESSED",
            verified_admin["user_id"],
            verified_admin["role"],
            "SUCCESS",
            "Verified active admin listed platform Direct UPI transactions",
        )

    with connect() as c:
        if is_verified_admin:
            rows = c.execute("SELECT * FROM direct_upi_transactions ORDER BY created_at DESC").fetchall()
        else:
            rows = c.execute(
                "SELECT * FROM direct_upi_transactions WHERE user_id=? ORDER BY created_at DESC",
                (user_id,),
            ).fetchall()
    return {
        "status": "SUCCESS",
        "reconciliation_configured": bool(settings.BANK_RECONCILIATION_SECRET),
        "transactions": [dict(r) for r in rows],
    }


@router.get("/direct-upi/{transaction_id}")
async def get_direct_upi_transaction_status(
    transaction_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Returns live verification status for a single Direct UPI transaction.
    Strictly isolated to the transaction owner or an active DB-verified administrator. Operators are forbidden.
    """
    if not current_user or not current_user.get("user_id"):
        raise HTTPException(status_code=401, detail="Authentication required")
    role = str(current_user.get("role") or "CUSTOMER").strip().upper()
    user_id = current_user.get("user_id")
    if role == "OPERATOR":
        raise HTTPException(status_code=403, detail="Operators are not authorized to access payment transactions.")

    with connect() as c:
        txn_row = c.execute("SELECT * FROM direct_upi_transactions WHERE id=?", (transaction_id.strip(),)).fetchone()
        if not txn_row:
            raise HTTPException(status_code=404, detail="Direct UPI transaction not found.")
        txn = dict(txn_row)
        if role in ("ADMIN", "SUPERADMIN") and txn["user_id"] != user_id:
            _verify_active_db_admin(user_id, role, require_db_user=True)
        else:
            check_owner_or_admin(txn["user_id"], current_user)
        bk_row = c.execute("SELECT status, reference_number FROM bookings WHERE id=?", (txn["booking_id"],)).fetchone()
        inv_row = c.execute("SELECT invoice_number FROM invoices WHERE booking_id=?", (txn["booking_id"],)).fetchone()

    return {
        "status": "SUCCESS",
        "transaction_id": txn["id"],
        "booking_id": txn["booking_id"],
        "transaction_status": txn["status"],
        "booking_status": bk_row["status"] if bk_row else "AWAITING_UPI_VERIFICATION",
        "utr_number": txn.get("utr_number") or "",
        "reference_number": txn.get("reference_number") or (bk_row["reference_number"] if bk_row else ""),
        "amount_inr": int(txn.get("amount_inr") or 0),
        "verified_by": txn.get("verified_by") or "",
        "verified_at": txn.get("verified_at"),
        "invoice_number": inv_row["invoice_number"] if inv_row else None,
        "reconciliation_configured": bool(settings.BANK_RECONCILIATION_SECRET),
    }


@router.post("/direct-upi/{transaction_id}/submit-utr")
async def submit_direct_upi_utr(
    transaction_id: str,
    req: DirectUpiUtrSubmitRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Legacy Direct UPI UTR submission retired. Razorpay checkout remains disabled pending secure lifecycle verification."""
    raise HTTPException(status_code=410, detail="Legacy Direct UPI UTR submission has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.")

    from ...core.config import normalize_environment
    if normalize_environment(settings.ENVIRONMENT) == "demo" or str(user_id).lower() in ("demo_explorer", "demo_customer_999"):
        raise HTTPException(status_code=403, detail="Demo Mode: Real UTR submission is disabled.")

    utr = (req.utr_number or "").strip().upper()
    if not re.match(r"^[A-Z0-9]{10,24}$", utr):
        raise HTTPException(
            status_code=422,
            detail="Invalid UTR reference: enter a 10 to 24 character alphanumeric UPI/bank reference number.",
        )

    txn_id = transaction_id.strip()
    if txn_id.upper().startswith("DEMO-"):
        raise HTTPException(status_code=400, detail="Simulated Demo transactions cannot submit real UTRs.")

    with connect() as c:
        txn_row = c.execute("SELECT * FROM direct_upi_transactions WHERE id=?", (txn_id,)).fetchone()
        if not txn_row:
            raise HTTPException(status_code=404, detail="Direct UPI transaction not found.")
        txn = dict(txn_row)
        check_owner_or_admin(txn["user_id"], current_user)

        if txn["status"] == "VERIFIED":
            raise HTTPException(status_code=409, detail="This Direct UPI transaction has already been verified and settled.")

        dup_verified = c.execute(
            "SELECT id FROM direct_upi_transactions WHERE utr_number=? AND id!=? AND status='VERIFIED'",
            (utr, txn_id),
        ).fetchone()
        if dup_verified:
            raise HTTPException(status_code=409, detail=f"UTR '{utr}' has already been reconciled on another order.")

        c.execute(
            "UPDATE direct_upi_transactions SET utr_number=?, admin_notes=? WHERE id=?",
            (utr, (req.notes or txn.get("admin_notes") or "").strip(), txn_id),
        )
        c.execute(
            "UPDATE bookings SET reference_number=? WHERE id=? AND status != 'PAID'",
            (utr, txn["booking_id"]),
        )
        updated_txn = dict(c.execute("SELECT * FROM direct_upi_transactions WHERE id=?", (txn_id,)).fetchone())

    log_security_event(
        "DIRECT_UPI_UTR_SUBMITTED",
        user_id,
        role,
        "SUCCESS",
        f"Customer submitted UTR {utr} for transaction {txn_id}; status remains AWAITING_UPI_VERIFICATION",
        target_resource_id=txn_id,
    )
    return {
        "status": "AWAITING_UPI_VERIFICATION",
        "transaction_id": updated_txn["id"],
        "booking_id": updated_txn["booking_id"],
        "utr_number": updated_txn["utr_number"],
        "booking_status": "AWAITING_UPI_VERIFICATION",
        "message": "UTR recorded. Payment remains AWAITING_UPI_VERIFICATION until bank credit is reconciled.",
    }


@router.get("/financial-ledger")
async def list_financial_ledger(
    authorization: Optional[str] = Header(default=None),
):
    """
    Lists authoritative financial ledger entries.
    Requires a valid, non-expired Bearer JWT backed by an ACTIVE ADMIN/SUPERADMIN row in `users`.
    """
    caller = await _require_verified_admin_jwt(authorization, require_db_user=True)
    with connect() as c:
        rows = c.execute("SELECT * FROM financial_ledger ORDER BY created_at DESC").fetchall()
    log_security_event(
        "FINANCIAL_LEDGER_ACCESSED",
        caller.get("user_id"),
        str(caller.get("role") or "ADMIN").upper(),
        "SUCCESS",
        f"Verified admin '{caller.get('user_id')}' retrieved financial ledger ({len(rows)} entries)",
    )
    return {
        "status": "SUCCESS",
        "reconciliation_configured": bool(settings.BANK_RECONCILIATION_SECRET),
        "entries": [dict(r) for r in rows],
    }


@router.post("/direct-upi/reconcile")
async def reconcile_direct_upi_payment(
    req: BankReconcileRequest,
    x_bank_signature: Optional[str] = Header(default=None),
    authorization: Optional[str] = Header(default=None),
):
    """Legacy Direct UPI reconciliation retired. Razorpay checkout remains disabled pending secure lifecycle verification."""
    raise HTTPException(status_code=410, detail="Legacy Direct UPI bank reconciliation has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.")
    if req.role or req.status:
        log_security_event(
            "DIRECT_UPI_CLIENT_OVERRIDE_ATTEMPT",
            None,
            "UNTRUSTED_PAYLOAD",
            "IGNORED",
            f"Ignored client-supplied role='{req.role}' / status='{req.status}' on reconciliation request for {req.transaction_id}",
            target_resource_id=req.transaction_id,
        )

    caller = await _require_verified_admin_jwt(authorization, require_db_user=True)
    admin_actor_id = caller.get("user_id")
    actor_role = str(caller.get("role") or "ADMIN").upper()

    from ...core.config import normalize_environment
    if normalize_environment(settings.ENVIRONMENT) == "demo":
        raise HTTPException(status_code=403, detail="Demo Mode cannot reconcile or settle payments.")

    secret = (settings.BANK_RECONCILIATION_SECRET or "").strip()
    if not secret:
        log_security_event(
            "DIRECT_UPI_RECONCILE_UNCONFIGURED",
            admin_actor_id,
            actor_role,
            "REJECTED",
            f"Attempted reconciliation for {req.transaction_id} while BANK_RECONCILIATION_SECRET is unconfigured",
            target_resource_id=req.transaction_id,
        )
        raise HTTPException(
            status_code=503,
            detail="BLOCKED: Authoritative bank reconciliation mechanism is not configured. Payment remains AWAITING_UPI_VERIFICATION.",
        )

    txn_id = (req.transaction_id or "").strip()
    utr = (req.utr_number or "").strip()
    if not txn_id or not utr:
        raise HTTPException(status_code=400, detail="Valid transaction_id and bank UTR reference are required.")
    if txn_id.upper().startswith("DEMO-"):
        raise HTTPException(status_code=400, detail="Simulated Demo transactions cannot be reconciled.")

    expected_vpa = (settings.DIRECT_UPI_VPA or "roamingiq@ptyes").strip()
    allowed_vpas = {expected_vpa.lower(), "wanve.akash.63-2@okhdfcbank"}
    if req.merchant_upi_id is not None and req.merchant_upi_id.strip().lower() not in allowed_vpas:
        log_security_event(
            "DIRECT_UPI_MERCHANT_VPA_MISMATCH",
            admin_actor_id,
            actor_role,
            "REJECTED",
            f"Rejected reconciliation for {txn_id}: incorrect merchant_upi_id '{req.merchant_upi_id}' (expected '{expected_vpa}')",
            target_resource_id=txn_id,
        )
        raise HTTPException(
            status_code=400,
            detail=f"Incorrect merchant UPI ID '{req.merchant_upi_id}'. Expected '{expected_vpa}'.",
        )

    canonical_v1 = f"{txn_id}|{utr}|{req.credited_amount_inr}".encode("utf-8")
    canonical_v2 = f"{txn_id}|{utr}|{req.credited_amount_inr}|{expected_vpa}".encode("utf-8")
    expected_sig_v1 = hmac.new(secret.encode("utf-8"), canonical_v1, hashlib.sha256).hexdigest()
    expected_sig_v2 = hmac.new(secret.encode("utf-8"), canonical_v2, hashlib.sha256).hexdigest()
    provided_sig = (x_bank_signature or "").strip() if isinstance(x_bank_signature, str) else ""
    sig_valid = bool(provided_sig) and (
        hmac.compare_digest(expected_sig_v1, provided_sig)
        or hmac.compare_digest(expected_sig_v2, provided_sig)
    )
    if not sig_valid:
        log_security_event(
            "DIRECT_UPI_RECONCILE_INVALID_SIGNATURE",
            admin_actor_id,
            actor_role,
            "UNAUTHORIZED",
            f"Invalid or missing bank signature for transaction {txn_id}",
            target_resource_id=txn_id,
        )
        raise HTTPException(status_code=401, detail="Invalid or missing bank reconciliation signature.")

    now = time.time()
    confirmed_by = admin_actor_id or "BANK_RECONCILIATION_WEBHOOK"
    event_key = (req.event_id or "").strip() or f"upi_reconcile:{txn_id}:{utr}"

    deferred_audit: Optional[tuple] = None
    deferred_exc: Optional[HTTPException] = None

    try:
        with connect_write_tx() as c:
            row_lock = lock_row_clause(c)
            existing_evt = c.execute(
                f"SELECT event_id, status FROM idempotency_log WHERE event_id=?{row_lock}",
                (event_key,),
            ).fetchone()

            txn_row = c.execute(f"SELECT * FROM direct_upi_transactions WHERE id=?{row_lock}", (txn_id,)).fetchone()
            if not txn_row:
                deferred_audit = (
                    "DIRECT_UPI_TXN_NOT_FOUND",
                    admin_actor_id,
                    actor_role,
                    "REJECTED",
                    f"Reconciliation attempted for unknown transaction_id '{txn_id}'",
                    txn_id,
                )
                deferred_exc = HTTPException(status_code=404, detail="Direct UPI transaction not found.")
            else:
                txn = dict(txn_row)
                txn_vpa = (txn.get("upi_id") or "").strip().lower()
                if txn_vpa not in allowed_vpas or (req.merchant_upi_id is not None and req.merchant_upi_id.strip().lower() != txn_vpa):
                    deferred_exc = HTTPException(
                        status_code=400,
                        detail=f"Transaction merchant UPI ID '{txn.get('upi_id')}' does not match authorized payee '{expected_vpa}'.",
                    )
                elif (existing_evt and str(existing_evt["status"] or "PROCESSED").upper() == "PROCESSED") or txn["status"] == "VERIFIED":
                    deferred_audit = (
                        "DIRECT_UPI_REPLAY_OR_DUPLICATE_REJECTED",
                        admin_actor_id,
                        actor_role,
                        "REJECTED",
                        f"Rejected duplicate or replayed settlement event '{event_key}' for transaction {txn['id']}",
                        txn["id"],
                    )
                    deferred_exc = HTTPException(
                        status_code=409,
                        detail=f"Duplicate or replayed settlement event rejected: Transaction '{txn['id']}' has already been reconciled.",
                    )
                else:
                    dup_utr = c.execute(
                        "SELECT id FROM direct_upi_transactions WHERE utr_number=? AND id!=? AND status='VERIFIED'",
                        (utr, txn["id"]),
                    ).fetchone()
                    if dup_utr:
                        deferred_audit = (
                            "DIRECT_UPI_DUPLICATE_UTR",
                            txn["user_id"],
                            "BANK_RECONCILIATION",
                            "REJECTED",
                            f"Duplicate UTR {utr} rejected for transaction {txn['id']}",
                            txn["id"],
                        )
                        deferred_exc = HTTPException(
                            status_code=409,
                            detail=f"Duplicate UTR Error: UTR '{utr}' has already been reconciled.",
                        )
                    else:
                        bk_row = c.execute(f"SELECT * FROM bookings WHERE id=?{row_lock}", (txn["booking_id"],)).fetchone()
                        if not bk_row:
                            deferred_exc = HTTPException(status_code=404, detail="Associated booking not found for Direct UPI transaction.")
                        else:
                            booking_before = dict(bk_row)
                            try:
                                bk_st = _validate_booking_payable_state(booking_before, channel="DIRECT_UPI")
                            except HTTPException as st_exc:
                                deferred_exc = st_exc
                            else:
                                if bk_st in ALREADY_PAID_STATES:
                                    deferred_exc = HTTPException(
                                        status_code=409,
                                        detail=f"Duplicate settlement rejected: Booking '{booking_before['id']}' is already marked {bk_st}.",
                                    )
                                else:
                                    expected_amount = int(txn["amount_inr"])
                                    booking_amount = int(booking_before["amount_paid_inr"])
                                    if int(req.credited_amount_inr) != expected_amount or int(req.credited_amount_inr) != booking_amount:
                                        deferred_audit = (
                                            "DIRECT_UPI_AMOUNT_MISMATCH",
                                            admin_actor_id,
                                            actor_role,
                                            "REJECTED",
                                            f"Rejected altered amount Rs.{req.credited_amount_inr} for transaction {txn['id']} (expected Rs.{expected_amount})",
                                            txn["id"],
                                        )
                                        deferred_exc = HTTPException(
                                            status_code=400,
                                            detail=f"Credited amount Rs.{req.credited_amount_inr} does not match server-side pending order amount Rs.{expected_amount}.",
                                        )
                                    else:
                                        c.execute(
                                            """
                                            INSERT INTO idempotency_log (
                                                event_id, event_type, processed_at, payload_json,
                                                status, attempt_count, last_error, locked_at, updated_at
                                            ) VALUES (?, 'DIRECT_UPI_RECONCILE', ?, ?, 'PROCESSED', 1, '', NULL, ?)
                                            """,
                                            (
                                                event_key,
                                                now,
                                                json.dumps({
                                                    "transaction_id": txn["id"],
                                                    "booking_id": txn["booking_id"],
                                                    "utr_number": utr,
                                                    "credited_amount_inr": int(req.credited_amount_inr),
                                                    "confirmed_by": confirmed_by,
                                                }),
                                                now,
                                            ),
                                        )
                                        c.execute(
                                            """
                                            UPDATE direct_upi_transactions
                                            SET status='VERIFIED', utr_number=?, verified_by=?, bank_reference=?, admin_notes=?, verified_at=?
                                            WHERE id=?
                                            """,
                                            (utr, confirmed_by, utr, req.notes or "", now, txn["id"]),
                                        )
                                        c.execute(
                                            """
                                            UPDATE bookings
                                            SET status='PAID', payment_mode='DIRECT_UPI', reference_number=?
                                            WHERE id=?
                                            """,
                                            (utr, txn["booking_id"]),
                                        )
                                        updated_booking = dict(c.execute("SELECT * FROM bookings WHERE id=?", (txn["booking_id"],)).fetchone())
                                        settlement = _record_paid_settlement_in_tx(
                                            c,
                                            booking=updated_booking,
                                            transaction_id=txn["id"],
                                            payment_method="DIRECT_UPI",
                                            reference_id=utr,
                                            initiated_by=txn["initiated_by"],
                                            confirmed_by=confirmed_by,
                                        )
    except Exception as exc:
        if _is_unique_constraint_error(exc):
            raise HTTPException(
                status_code=409,
                detail=f"Concurrent reconciliation conflict: Transaction '{txn_id}' or UTR '{utr}' has already been reconciled.",
            )
        raise

    if deferred_audit is not None:
        log_security_event(
            deferred_audit[0],
            deferred_audit[1],
            deferred_audit[2],
            deferred_audit[3],
            deferred_audit[4],
            target_resource_id=deferred_audit[5],
        )
    if deferred_exc is not None:
        raise deferred_exc

    log_security_event(
        "DIRECT_UPI_RECONCILED",
        admin_actor_id,
        actor_role,
        "SUCCESS",
        f"Transaction {txn['id']} reconciled for booking {txn['booking_id']} with UTR {utr} (initiated_by={txn['initiated_by']}, confirmed_by={confirmed_by})",
        target_resource_id=txn["booking_id"],
    )
    try:
        await firestore_sync.sync_booking(updated_booking)
    except Exception:
        pass

    return {
        "status": "VERIFIED",
        "transaction_id": txn["id"],
        "booking_id": txn["booking_id"],
        "utr_number": utr,
        "booking_status": "PAID",
        "initiated_by": txn["initiated_by"],
        "confirmed_by": confirmed_by,
        "message": "Direct UPI payment authoritatively verified and settled.",
        "booking": updated_booking,
        "invoice": settlement["invoice"],
        "ledger_entry": settlement["ledger_entry"],
        "membership_entitlement": settlement["membership_entitlement"],
    }


class AdminDirectUpiVerifyRequest(BaseModel):
    action: str = "APPROVE"  # APPROVE or REJECT
    utr_number: Optional[str] = None
    credited_amount_inr: Optional[int] = None
    notes: Optional[str] = ""


@router.post("/direct-upi/{transaction_id}/admin-verify")
async def admin_verify_direct_upi_payment(
    transaction_id: str,
    req: AdminDirectUpiVerifyRequest,
    authorization: Optional[str] = Header(default=None),
):
    """Legacy Direct UPI admin verification retired. Razorpay checkout remains disabled pending secure lifecycle verification."""
    raise HTTPException(status_code=410, detail="Legacy Direct UPI admin verification has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.")
    caller = await _require_verified_admin_jwt(authorization, require_db_user=True)
    admin_actor_id = caller.get("user_id") or caller.get("sub") or "admin"
    actor_role = (caller.get("role") or "ADMIN").upper()

    from ...core.config import normalize_environment
    if normalize_environment(settings.ENVIRONMENT) == "demo":
        raise HTTPException(status_code=403, detail="Demo Mode cannot verify or settle payments.")

    txn_id = (transaction_id or "").strip()
    action = (req.action or "APPROVE").strip().upper()
    if action not in ("APPROVE", "REJECT"):
        raise HTTPException(status_code=422, detail="action must be APPROVE or REJECT")
    if not txn_id or txn_id.upper().startswith("DEMO-"):
        raise HTTPException(status_code=400, detail="Valid production transaction_id is required.")

    now = time.time()
    notes = (req.notes or "").strip()
    rejected_response: Optional[Dict[str, Any]] = None

    try:
        with connect_write_tx() as c:
            row_lock = lock_row_clause(c)
            txn_row = c.execute(f"SELECT * FROM direct_upi_transactions WHERE id=?{row_lock}", (txn_id,)).fetchone()
            if not txn_row:
                raise HTTPException(status_code=404, detail="Direct UPI transaction not found.")
            txn = dict(txn_row)

            if txn["status"] == "VERIFIED":
                raise HTTPException(status_code=409, detail=f"Transaction '{txn_id}' is already VERIFIED.")

            if action == "REJECT":
                c.execute(
                    """
                    UPDATE direct_upi_transactions
                    SET status='REJECTED', verified_by=?, admin_notes=?, verified_at=?
                    WHERE id=?
                    """,
                    (admin_actor_id, notes or "Rejected by admin verification", now, txn_id),
                )
                c.execute(
                    "UPDATE bookings SET status='PAYMENT_REJECTED' WHERE id=? AND status NOT IN ('PAID', 'CONFIRMED', 'CANCELLED', 'REFUNDED', 'REFUND_PENDING')",
                    (txn["booking_id"],),
                )
                updated_bk = c.execute("SELECT * FROM bookings WHERE id=?", (txn["booking_id"],)).fetchone()
                rejected_response = {
                    "status": "REJECTED",
                    "transaction_id": txn_id,
                    "booking_id": txn["booking_id"],
                    "utr_number": txn.get("utr_number") or "",
                    "booking_status": dict(updated_bk)["status"] if updated_bk else "PAYMENT_REJECTED",
                    "initiated_by": txn["initiated_by"],
                    "confirmed_by": admin_actor_id,
                    "message": "Direct UPI transaction rejected by admin.",
                }
            else:
                # APPROVE path
                utr = (req.utr_number or txn.get("utr_number") or "").strip()
                if len(utr) < 6:
                    raise HTTPException(status_code=400, detail="A valid bank UTR reference (minimum 6 characters) is required for approval.")

                dup_utr = c.execute(
                    "SELECT id FROM direct_upi_transactions WHERE utr_number=? AND id!=? AND status='VERIFIED'",
                    (utr, txn_id),
                ).fetchone()
                if dup_utr:
                    raise HTTPException(status_code=409, detail=f"Duplicate UTR Error: UTR '{utr}' has already been reconciled.")

                bk_row = c.execute(f"SELECT * FROM bookings WHERE id=?{row_lock}", (txn["booking_id"],)).fetchone()
                if not bk_row:
                    raise HTTPException(status_code=404, detail="Associated booking not found.")
                booking_before = dict(bk_row)
                bk_st = _validate_booking_payable_state(booking_before, channel="DIRECT_UPI")
                if bk_st in ALREADY_PAID_STATES:
                    raise HTTPException(status_code=409, detail=f"Booking '{booking_before['id']}' is already {bk_st}.")

                expected_amount = int(txn["amount_inr"])
                credited = int(req.credited_amount_inr) if req.credited_amount_inr is not None else expected_amount
                if credited != expected_amount or credited != int(booking_before["amount_paid_inr"]):
                    raise HTTPException(
                        status_code=400,
                        detail=f"Credited amount Rs.{credited} does not match expected order amount Rs.{expected_amount}.",
                    )

                event_key = f"admin_upi_verify:{txn_id}:{utr}"
                existing_evt = c.execute("SELECT event_id, status FROM idempotency_log WHERE event_id=?", (event_key,)).fetchone()
                if existing_evt and str(existing_evt["status"] or "PROCESSED").upper() == "PROCESSED":
                    raise HTTPException(status_code=409, detail=f"Duplicate settlement event rejected for '{txn_id}'.")

                c.execute(
                    """
                    INSERT INTO idempotency_log (
                        event_id, event_type, processed_at, payload_json,
                        status, attempt_count, last_error, locked_at, updated_at
                    ) VALUES (?, 'DIRECT_UPI_ADMIN_VERIFY', ?, ?, 'PROCESSED', 1, '', NULL, ?)
                    """,
                    (
                        event_key,
                        now,
                        json.dumps({
                            "transaction_id": txn_id,
                            "booking_id": txn["booking_id"],
                            "utr_number": utr,
                            "credited_amount_inr": credited,
                            "confirmed_by": admin_actor_id,
                        }),
                        now,
                    ),
                )
                c.execute(
                    """
                    UPDATE direct_upi_transactions
                    SET status='VERIFIED', utr_number=?, verified_by=?, bank_reference=?, admin_notes=?, verified_at=?
                    WHERE id=?
                    """,
                    (utr, admin_actor_id, utr, notes or "Verified via Admin Portal", now, txn_id),
                )
                c.execute(
                    """
                    UPDATE bookings
                    SET status='PAID', payment_mode='DIRECT_UPI', reference_number=?
                    WHERE id=?
                    """,
                    (utr, txn["booking_id"]),
                )
                updated_booking = dict(c.execute("SELECT * FROM bookings WHERE id=?", (txn["booking_id"],)).fetchone())
                settlement = _record_paid_settlement_in_tx(
                    c,
                    booking=updated_booking,
                    transaction_id=txn_id,
                    payment_method="DIRECT_UPI",
                    reference_id=utr,
                    initiated_by=txn["initiated_by"],
                    confirmed_by=admin_actor_id,
                )
    except HTTPException:
        raise
    except Exception as exc:
        if _is_unique_constraint_error(exc):
            raise HTTPException(
                status_code=409,
                detail=f"Concurrent settlement conflict: transaction '{txn_id}' or UTR has already been verified.",
            )
        raise

    if rejected_response is not None:
        log_security_event(
            "DIRECT_UPI_ADMIN_REJECTED",
            admin_actor_id,
            actor_role,
            "SUCCESS",
            f"Admin {admin_actor_id} rejected Direct UPI transaction {txn_id}: {notes}",
            target_resource_id=rejected_response["booking_id"],
        )
        return rejected_response

    log_security_event(
        "DIRECT_UPI_ADMIN_VERIFIED",
        admin_actor_id,
        actor_role,
        "SUCCESS",
        f"Admin {admin_actor_id} verified Direct UPI transaction {txn_id} (UTR={utr}, Rs.{credited}) for booking {txn['booking_id']}",
        target_resource_id=txn["booking_id"],
    )
    try:
        await firestore_sync.sync_booking(updated_booking)
    except Exception:
        pass

    return {
        "status": "VERIFIED",
        "transaction_id": txn_id,
        "booking_id": txn["booking_id"],
        "utr_number": utr,
        "booking_status": "PAID",
        "initiated_by": txn["initiated_by"],
        "confirmed_by": admin_actor_id,
        "message": "Direct UPI payment verified and settled by admin.",
        "booking": updated_booking,
        "invoice": settlement["invoice"],
        "ledger_entry": settlement["ledger_entry"],
        "membership_entitlement": settlement["membership_entitlement"],
    }


# ==============================================================================
# AUTHORITATIVE REFUNDS LIFECYCLE (Customer Request -> Admin Approval/Completion)
# ==============================================================================

class RefundRequestPayload(BaseModel):
    booking_id: str
    reason: str
    amount_inr: Optional[int] = None


class RefundProcessPayload(BaseModel):
    decision: str  # APPROVE | SUBMIT_TO_GATEWAY | SUBMIT_EXTERNAL | CONFIRM_GATEWAY | COMPLETE | REFUNDED | REJECT
    gateway_refund_id: Optional[str] = None
    admin_notes: Optional[str] = None
    manual_settlement_confirmed: Optional[bool] = False


@router.post("/refunds/request")
async def request_refund(
    req: RefundRequestPayload,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Creates a refund request for a PAID/CONFIRMED booking owned by the caller (or any booking if admin).
    Never marks a refund completed directly; requires verified Admin processing or gateway webhook.
    """
    user_id = current_user.get("user_id")
    role = str(current_user.get("role") or "CUSTOMER").upper()
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")
    if role == "OPERATOR":
        raise HTTPException(status_code=403, detail="Operators cannot submit customer refund requests.")

    reason = (req.reason or "").strip()
    if len(reason) < 5:
        raise HTTPException(status_code=422, detail="Please provide a refund reason (minimum 5 characters).")

    now = time.time()
    refund_id = f"RFND-{uuid.uuid4().hex[:8].upper()}"

    try:
        with connect_write_tx() as c:
            row_lock = lock_row_clause(c)
            bk_row = c.execute(f"SELECT * FROM bookings WHERE id=?{row_lock}", (req.booking_id,)).fetchone()
            if not bk_row:
                raise HTTPException(status_code=404, detail="Booking not found")
            booking = dict(bk_row)
            check_owner_or_admin(booking["user_id"], current_user)

            bk_status = str(booking.get("status") or "").upper()
            if bk_status not in ("PAID", "CONFIRMED"):
                raise HTTPException(
                    status_code=400,
                    detail=f"Only PAID or CONFIRMED bookings are eligible for refund (current status: {bk_status}).",
                )

            existing_active = c.execute(
                """
                SELECT id, status FROM refunds
                WHERE booking_id=? AND status IN ('REQUESTED', 'APPROVED', 'SUBMITTED_TO_GATEWAY', 'PROCESSING', 'GATEWAY_CONFIRMED', 'REFUNDED')
                LIMIT 1
                """,
                (req.booking_id,),
            ).fetchone()
            if existing_active:
                raise HTTPException(
                    status_code=409,
                    detail=f"Refund '{existing_active['id']}' already exists for this booking with status {existing_active['status']}.",
                )

            max_refundable = int(booking.get("amount_paid_inr") or 0)
            requested_amount = int(req.amount_inr) if req.amount_inr is not None else max_refundable
            if requested_amount <= 0 or requested_amount > max_refundable:
                raise HTTPException(
                    status_code=422,
                    detail=f"Refund amount must be between Rs.1 and Rs.{max_refundable}.",
                )

            c.execute(
                """
                INSERT INTO refunds (
                    id, booking_id, user_id, payment_transaction_id, payment_method,
                    amount_inr, reason, status, gateway_refund_id, requested_by,
                    processed_by, admin_notes, created_at, updated_at, processed_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 'REQUESTED', '', ?, '', '', ?, ?, NULL)
                """,
                (
                    refund_id,
                    req.booking_id,
                    booking["user_id"],
                    booking.get("reference_number") or "",
                    booking.get("payment_mode") or "PAYPUR",
                    requested_amount,
                    reason,
                    user_id,
                    now,
                    now,
                ),
            )
            c.execute("UPDATE bookings SET status='REFUND_PENDING' WHERE id=?", (req.booking_id,))
            saved = dict(c.execute("SELECT * FROM refunds WHERE id=?", (refund_id,)).fetchone())
    except HTTPException:
        raise
    except Exception as exc:
        if _is_unique_constraint_error(exc):
            raise HTTPException(status_code=409, detail="An active refund request already exists for this booking.")
        raise

    log_security_event(
        "REFUND_REQUESTED",
        user_id,
        role,
        "SUCCESS",
        f"Refund {refund_id} requested for booking {req.booking_id} (Rs.{requested_amount})",
        target_resource_id=refund_id,
    )
    return {
        "status": "REQUESTED",
        "refund_id": refund_id,
        "booking_id": req.booking_id,
        "booking_status": "REFUND_PENDING",
        "refund": saved,
    }


@router.get("/refunds")
async def list_refunds(
    status: Optional[str] = None,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Lists refunds: Admin/Superadmin see all refunds; Customers see only their own; Operators forbidden."""
    user_id = current_user.get("user_id")
    role = str(current_user.get("role") or "CUSTOMER").upper()
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")
    if role == "OPERATOR":
        raise HTTPException(status_code=403, detail="Operators cannot access customer refund records.")

    is_admin = role in ("ADMIN", "SUPERADMIN")
    with connect() as c:
        if is_admin:
            if status:
                rows = c.execute(
                    "SELECT * FROM refunds WHERE status=? ORDER BY created_at DESC",
                    (status.strip().upper(),),
                ).fetchall()
            else:
                rows = c.execute("SELECT * FROM refunds ORDER BY created_at DESC").fetchall()
        else:
            if status:
                rows = c.execute(
                    "SELECT * FROM refunds WHERE user_id=? AND status=? ORDER BY created_at DESC",
                    (user_id, status.strip().upper()),
                ).fetchall()
            else:
                rows = c.execute(
                    "SELECT * FROM refunds WHERE user_id=? ORDER BY created_at DESC",
                    (user_id,),
                ).fetchall()
    return {
        "status": "SUCCESS",
        "refunds": [dict(r) for r in rows],
    }


@router.post("/refunds/{refund_id}/process")
async def process_refund(
    refund_id: str,
    req: RefundProcessPayload,
    authorization: Optional[str] = Header(default=None),
):
    """
    Verified Admin-JWT-only refund processor (standardizes auth with Direct UPI verification).
    - Requires a valid Admin Bearer JWT backed by an ACTIVE ADMIN/SUPERADMIN row in `users`.
      Static X-Admin-Key alone is strictly rejected (401).
    - Distinct lifecycle states:
        REQUESTED -> APPROVED -> SUBMITTED_TO_GATEWAY -> REFUNDED (GATEWAY_CONFIRMED / manual bank settlement) | REJECTED
    - For RAZORPAY refunds:
        * SUBMIT_TO_GATEWAY / SUBMIT_EXTERNAL records gateway_refund_id and sets SUBMITTED_TO_GATEWAY
          without writing a DEBIT ledger entry or revoking entitlements.
        * COMPLETE / REFUNDED / CONFIRM_GATEWAY verifies the refund against Razorpay's API
          (requiring status == 'processed' and matching amount) before marking REFUNDED and writing DEBIT.
          Unconfirmed/pending gateway refunds are rejected with 409.
    - For DIRECT_UPI / manual bank refunds (no automated gateway payout integration):
        * COMPLETE / REFUNDED with a valid payout reference (>= 6 chars) records manual settlement,
          writes DEBIT ledger entry, marks booking REFUNDED, and revokes membership entitlements.
    """
    admin_auth = await _require_verified_admin_jwt(authorization, require_db_user=True)
    admin_actor_id = admin_auth.get("user_id") or admin_auth.get("sub") or "admin"
    actor_role = str(admin_auth.get("role") or "ADMIN").upper()
    decision = (req.decision or "").strip().upper()
    valid_decisions = (
        "APPROVE",
        "SUBMIT_TO_GATEWAY",
        "SUBMIT_EXTERNAL",
        "CONFIRM_GATEWAY",
        "COMPLETE",
        "REFUNDED",
        "REJECT",
    )
    if decision not in valid_decisions:
        raise HTTPException(
            status_code=422,
            detail="decision must be APPROVE, SUBMIT_TO_GATEWAY, CONFIRM_GATEWAY, COMPLETE, REFUNDED, or REJECT",
        )

    notes = (req.admin_notes or "").strip()
    now = time.time()

    # Pre-load refund metadata to check if external Razorpay refund confirmation is needed before locking DB
    with connect() as c:
        pre_row = c.execute("SELECT * FROM refunds WHERE id=?", (refund_id,)).fetchone()
        if not pre_row:
            raise HTTPException(status_code=404, detail="Refund request not found")
        pre_rf = dict(pre_row)

    pre_status = str(pre_rf.get("status") or "").upper()
    if pre_status in ("REFUNDED", "GATEWAY_CONFIRMED", "REJECTED"):
        raise HTTPException(status_code=409, detail=f"Refund '{refund_id}' is already finalized ({pre_status}).")

    payment_method = str(pre_rf.get("payment_method") or "DIRECT_UPI").strip().upper()
    gw_ref = (req.gateway_refund_id or pre_rf.get("gateway_refund_id") or "").strip()
    confirmation_source = ""
    gateway_confirmed_at: Optional[float] = None

    if decision in ("COMPLETE", "REFUNDED", "CONFIRM_GATEWAY"):
        if len(gw_ref) < 6:
            raise HTTPException(
                status_code=422,
                detail="A valid bank/gateway refund reference ID (minimum 6 characters) is required to complete a refund.",
            )

        if payment_method == "RAZORPAY" or decision == "CONFIRM_GATEWAY":
            if _razorpay_credentials_configured() or decision == "CONFIRM_GATEWAY":
                gw_refund = _fetch_razorpay_refund_details(gw_ref)
                gw_status = str(gw_refund.get("status") or "").strip().lower()
                gw_amount_paise = gw_refund.get("amount")
                expected_paise = int(pre_rf["amount_inr"]) * 100
                if gw_status != "processed":
                    log_security_event(
                        "REFUND_GATEWAY_UNCONFIRMED",
                        admin_actor_id,
                        actor_role,
                        "REJECTED",
                        f"Razorpay refund '{gw_ref}' for '{refund_id}' is not processed (status={gw_status})",
                        target_resource_id=refund_id,
                    )
                    raise HTTPException(
                        status_code=409,
                        detail=(
                            f"Gateway refund '{gw_ref}' is not confirmed as processed "
                            f"(current gateway status: {gw_status or 'unknown'}). "
                            "Record it as SUBMITTED_TO_GATEWAY or await the refund.processed webhook."
                        ),
                    )
                if gw_amount_paise is not None and int(gw_amount_paise) != expected_paise:
                    raise HTTPException(
                        status_code=409,
                        detail="Gateway refund amount does not match requested refund amount.",
                    )
                confirmation_source = "RAZORPAY_API_VERIFIED"
                gateway_confirmed_at = now
            else:
                if not bool(getattr(req, "manual_settlement_confirmed", False)):
                    log_security_event(
                        "REFUND_GATEWAY_CONFIRMATION_REQUIRED",
                        admin_actor_id,
                        actor_role,
                        "REJECTED",
                        f"Attempt to mark Razorpay refund '{refund_id}' REFUNDED without gateway confirmation",
                        target_resource_id=refund_id,
                    )
                    raise HTTPException(
                        status_code=409,
                        detail=(
                            "Razorpay gateway confirmation is required before marking this refund REFUNDED. "
                            "Use decision='SUBMIT_TO_GATEWAY' to record external submission and await the "
                            "refund.processed webhook, or configure Razorpay API credentials for server-side verification."
                        ),
                    )
                confirmation_source = "ADMIN_MANUAL_SETTLEMENT"
        else:
            # DIRECT_UPI / manual bank payout path (no automated gateway payout API)
            confirmation_source = "ADMIN_MANUAL_SETTLEMENT"

    early_response: Optional[Dict[str, Any]] = None
    early_audit: Optional[tuple] = None

    # Cross-instance atomic DB write transaction with FOR UPDATE row locks on refunds + bookings
    try:
        with connect_write_tx() as c:
            row_lock = lock_row_clause(c)
            row = c.execute(f"SELECT * FROM refunds WHERE id=?{row_lock}", (refund_id,)).fetchone()
            if not row:
                raise HTTPException(status_code=404, detail="Refund request not found")
            rf = dict(row)
            c.execute(f"SELECT id FROM bookings WHERE id=?{row_lock}", (rf["booking_id"],)).fetchone()

            current_status = str(rf.get("status") or "").upper()
            if current_status in ("REFUNDED", "GATEWAY_CONFIRMED", "REJECTED"):
                raise HTTPException(status_code=409, detail=f"Refund '{refund_id}' is already finalized ({current_status}).")

            if decision == "REJECT":
                c.execute(
                    """
                    UPDATE refunds
                    SET status='REJECTED', processed_by=?, admin_notes=?, confirmation_source='ADMIN_REJECTED',
                        updated_at=?, processed_at=?
                    WHERE id=?
                    """,
                    (admin_actor_id, notes or "Rejected by admin", now, now, refund_id),
                )
                c.execute(
                    "UPDATE bookings SET status='PAID' WHERE id=? AND status='REFUND_PENDING'",
                    (rf["booking_id"],),
                )
                upi_tx = c.execute(
                    "SELECT id FROM direct_upi_transactions WHERE booking_id=? ORDER BY created_at DESC LIMIT 1",
                    (rf["booking_id"],),
                ).fetchone()
                if upi_tx:
                    c.execute(
                        """
                        INSERT INTO payment_audit_logs (
                            id, payment_id, booking_id, actor_id, actor_role,
                            event_type, previous_status, new_status, details_json, created_at
                        ) VALUES (?, ?, ?, ?, ?, 'REFUND_REJECTED', 'REFUND_PENDING', 'PAID', ?, ?)
                        """,
                        (
                            f"aud_{uuid.uuid4().hex[:12]}",
                            upi_tx["id"],
                            rf["booking_id"],
                            admin_actor_id,
                            actor_role,
                            json.dumps({"refund_id": refund_id, "notes": notes}),
                            now,
                        ),
                    )
                updated_rf = dict(c.execute("SELECT * FROM refunds WHERE id=?", (refund_id,)).fetchone())
                early_audit = (
                    "REFUND_REJECTED",
                    f"Admin rejected refund {refund_id} for booking {rf['booking_id']}",
                )
                early_response = {
                    "status": "REJECTED",
                    "refund_id": refund_id,
                    "booking_id": rf["booking_id"],
                    "booking_status": "PAID",
                    "refund": updated_rf,
                }
            elif decision == "APPROVE":
                c.execute(
                    """
                    UPDATE refunds
                    SET status='APPROVED', processed_by=?, admin_notes=?, updated_at=?
                    WHERE id=?
                    """,
                    (admin_actor_id, notes or "Approved for payout", now, refund_id),
                )
                upi_tx = c.execute(
                    "SELECT id FROM direct_upi_transactions WHERE booking_id=? ORDER BY created_at DESC LIMIT 1",
                    (rf["booking_id"],),
                ).fetchone()
                if upi_tx:
                    c.execute(
                        """
                        INSERT INTO payment_audit_logs (
                            id, payment_id, booking_id, actor_id, actor_role,
                            event_type, previous_status, new_status, details_json, created_at
                        ) VALUES (?, ?, ?, ?, ?, 'REFUND_APPROVED', 'REFUND_PENDING', 'REFUND_PENDING', ?, ?)
                        """,
                        (
                            f"aud_{uuid.uuid4().hex[:12]}",
                            upi_tx["id"],
                            rf["booking_id"],
                            admin_actor_id,
                            actor_role,
                            json.dumps({"refund_id": refund_id, "amount_inr": int(rf["amount_inr"]), "notes": notes}),
                            now,
                        ),
                    )
                updated_rf = dict(c.execute("SELECT * FROM refunds WHERE id=?", (refund_id,)).fetchone())
                early_audit = (
                    "REFUND_APPROVED",
                    f"Admin approved refund {refund_id} for booking {rf['booking_id']} (Rs.{rf['amount_inr']})",
                )
                early_response = {
                    "status": "APPROVED",
                    "refund_id": refund_id,
                    "booking_id": rf["booking_id"],
                    "booking_status": "REFUND_PENDING",
                    "refund": updated_rf,
                }
            elif decision in ("SUBMIT_TO_GATEWAY", "SUBMIT_EXTERNAL"):
                if len(gw_ref) < 6:
                    raise HTTPException(
                        status_code=422,
                        detail="A valid gateway refund reference ID (minimum 6 characters) is required to record gateway submission.",
                    )
                c.execute(
                    """
                    UPDATE refunds
                    SET status='SUBMITTED_TO_GATEWAY', gateway_refund_id=?, processed_by=?,
                        admin_notes=?, confirmation_source='ADMIN_EXTERNAL_SUBMISSION', updated_at=?
                    WHERE id=?
                    """,
                    (gw_ref, admin_actor_id, notes or "Submitted to payment gateway; awaiting confirmation", now, refund_id),
                )
                updated_rf = dict(c.execute("SELECT * FROM refunds WHERE id=?", (refund_id,)).fetchone())
                early_audit = (
                    "REFUND_SUBMITTED_TO_GATEWAY",
                    f"Admin recorded external gateway submission for refund {refund_id} (Ref={gw_ref}); awaiting gateway confirmation",
                )
                early_response = {
                    "status": "SUBMITTED_TO_GATEWAY",
                    "refund_id": refund_id,
                    "booking_id": rf["booking_id"],
                    "booking_status": "REFUND_PENDING",
                    "gateway_refund_id": gw_ref,
                    "gateway_confirmed": False,
                    "refund": updated_rf,
                }
            else:
                # COMPLETE / REFUNDED / CONFIRM_GATEWAY path (already validated gateway confirmation or manual bank settlement)
                event_key = f"refund_complete:{refund_id}:{gw_ref}"
                existing_evt = c.execute("SELECT event_id, status FROM idempotency_log WHERE event_id=?", (event_key,)).fetchone()
                if existing_evt and str(existing_evt["status"] or "PROCESSED").upper() == "PROCESSED":
                    raise HTTPException(status_code=409, detail=f"Duplicate refund completion rejected for '{refund_id}'.")

                existing_debit = c.execute(
                    "SELECT id FROM financial_ledger WHERE booking_id=? AND transaction_id=? AND transaction_type='DEBIT'",
                    (rf["booking_id"], refund_id),
                ).fetchone()
                if existing_debit:
                    raise HTTPException(status_code=409, detail=f"Duplicate DEBIT ledger entry prevented for refund '{refund_id}'.")

                c.execute(
                    """
                    INSERT INTO idempotency_log (
                        event_id, event_type, processed_at, payload_json,
                        status, attempt_count, last_error, locked_at, updated_at
                    ) VALUES (?, 'REFUND_COMPLETED', ?, ?, 'PROCESSED', 1, '', NULL, ?)
                    """,
                    (
                        event_key,
                        now,
                        json.dumps({
                            "refund_id": refund_id,
                            "booking_id": rf["booking_id"],
                            "amount_inr": int(rf["amount_inr"]),
                            "gateway_refund_id": gw_ref,
                            "confirmation_source": confirmation_source,
                            "processed_by": admin_actor_id,
                        }),
                        now,
                    ),
                )
                c.execute(
                    """
                    UPDATE refunds
                    SET status='REFUNDED', gateway_refund_id=?, processed_by=?, admin_notes=?,
                        confirmation_source=?, gateway_confirmed_at=?, updated_at=?, processed_at=?
                    WHERE id=?
                    """,
                    (
                        gw_ref,
                        admin_actor_id,
                        notes or "Refund settled and verified",
                        confirmation_source,
                        gateway_confirmed_at,
                        now,
                        now,
                        refund_id,
                    ),
                )
                c.execute("UPDATE bookings SET status='REFUNDED' WHERE id=?", (rf["booking_id"],))
                _revoke_refunded_pass(c, rf["booking_id"], now)
                upi_tx = c.execute(
                    "SELECT id FROM direct_upi_transactions WHERE booking_id=? ORDER BY created_at DESC LIMIT 1",
                    (rf["booking_id"],),
                ).fetchone()
                if upi_tx:
                    c.execute(
                        """
                        INSERT INTO payment_audit_logs (
                            id, payment_id, booking_id, actor_id, actor_role,
                            event_type, previous_status, new_status, details_json, created_at
                        ) VALUES (?, ?, ?, ?, ?, 'REFUND_COMPLETED', 'SUCCESS', 'REFUNDED', ?, ?)
                        """,
                        (
                            f"aud_{uuid.uuid4().hex[:12]}",
                            upi_tx["id"],
                            rf["booking_id"],
                            admin_actor_id,
                            actor_role,
                            json.dumps({
                                "refund_id": refund_id,
                                "gateway_refund_id": gw_ref,
                                "amount_inr": int(rf["amount_inr"]),
                                "confirmation_source": confirmation_source,
                            }),
                            now,
                        ),
                    )

                ledger_id = f"led_rf_{uuid.uuid4().hex[:10]}"
                c.execute(
                    """
                    INSERT INTO financial_ledger (
                        id, booking_id, transaction_id, payment_method, amount_inr,
                        transaction_type, reference_id, initiated_by, confirmed_by, created_at
                    ) VALUES (?, ?, ?, ?, ?, 'DEBIT', ?, ?, ?, ?)
                    """,
                    (
                        ledger_id,
                        rf["booking_id"],
                        refund_id,
                        rf.get("payment_method") or "DIRECT_UPI",
                        int(rf["amount_inr"]),
                        gw_ref,
                        rf["requested_by"],
                        admin_actor_id,
                        now,
                    ),
                )
                updated_rf = dict(c.execute("SELECT * FROM refunds WHERE id=?", (refund_id,)).fetchone())
                ledger_row = dict(c.execute("SELECT * FROM financial_ledger WHERE id=?", (ledger_id,)).fetchone())
    except HTTPException:
        raise
    except Exception as exc:
        if _is_unique_constraint_error(exc):
            raise HTTPException(
                status_code=409,
                detail=f"Concurrent refund completion conflict: refund '{refund_id}' has already been settled.",
            )
        raise

    if early_response is not None and early_audit is not None:
        log_security_event(
            early_audit[0],
            admin_actor_id,
            actor_role,
            "SUCCESS",
            early_audit[1],
            target_resource_id=refund_id,
        )
        return early_response

    log_security_event(
        "REFUND_COMPLETED",
        admin_actor_id,
        actor_role,
        "SUCCESS",
        f"Admin completed refund {refund_id} (Ref={gw_ref}, source={confirmation_source}, Rs.{rf['amount_inr']}) for booking {rf['booking_id']}",
        target_resource_id=refund_id,
    )
    return {
        "status": "REFUNDED",
        "refund_id": refund_id,
        "booking_id": rf["booking_id"],
        "booking_status": "REFUNDED",
        "gateway_refund_id": gw_ref,
        "confirmation_source": confirmation_source,
        "gateway_confirmed": confirmation_source == "RAZORPAY_API_VERIFIED",
        "refund": updated_rf,
        "ledger_entry": ledger_row,
    }


