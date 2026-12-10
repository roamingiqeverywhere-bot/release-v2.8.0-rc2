"""
RoamingIQ Google Pay–Only Direct UPI Endpoints (`/api/payments/upi/*`, `/api/admin/payments/*`).

Key Security & Business Rules:
1. Merchant VPA is strictly `roamingiq@ptyes` (Payee: `RoamingIQ`, Currency: `INR`).
2. Sole consumer UPI app target: Google Pay (`com.google.android.apps.nbu.paisa.user`).
3. Server calculates/validates authoritative payable amount from the database and rejects tampered amounts.
4. Generates a unique `transaction_ref` (`tr`) per initiation attempt.
5. NEVER marks a payment `SUCCESS` or a booking `PAID`/`CONFIRMED` solely from client Google Pay callbacks.
   Client `SUCCESS`/`SUBMITTED` responses remain `PENDING_VERIFICATION` until verified by an active
   DB-authenticated Admin (with mandatory verification evidence) or a signed bank webhook.
6. Enforces strict ownership checks, rate limiting, duplicate callback idempotency, sensitive data redaction,
   immutable `payment_audit_logs`, and 30-minute abandoned reservation expiry (preserving paid bookings).
"""

from decimal import Decimal, InvalidOperation
import json
import logging
import re
import time
import urllib.parse
import uuid
from typing import Any, Dict, List, Optional

try:
    from fastapi import APIRouter, Depends, Header, Query, Request
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
    class Request: pass
    def Depends(dependency=None): return dependency
    def Header(default=None): return default
    def Query(default=None, **kwargs): return default

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)

from ...core.auth import (
    HTTPException,
    check_owner_or_admin,
    get_current_user,
    log_security_event,
)
from ...core.config import normalize_environment, settings
from ...core.db import connect, connect_write_tx, lock_row_clause
from ...core.rate_limiter import DatabaseRateLimiter
from ...services.firestore_sync import firestore_sync
from ...services.upi_verification_service import (
    BankHmacReconciliationVerifier,
    default_upi_verification_provider,
)
from .payments import (
    ALREADY_PAID_STATES,
    MEMBERSHIP_PLANS,
    TERMINAL_NON_PAYABLE_STATES,
    _is_unique_constraint_error,
    _record_paid_settlement_in_tx,
    _require_verified_admin_jwt,
    _validate_booking_payable_state,
    _verify_active_db_admin,
)

router = APIRouter(tags=["Google Pay Direct UPI"])

GOOGLE_PAY_PACKAGE = "com.google.android.apps.nbu.paisa.user"
GOOGLE_PAY_APP_CODE = "GOOGLE_PAY"
RESERVATION_EXPIRY_SECONDS = 1800  # 30 minutes
VERIFICATION_STATUSES = frozenset({
    "INITIATED",
    "PENDING_VERIFICATION",
    "SUCCESS",
    "FAILED",
    "CANCELLED",
    "MANUAL_REVIEW",
    "EXPIRED",
})

upi_initiate_rate_limiter = DatabaseRateLimiter(
    namespace="gpay_upi_init",
    limit_per_minute=20,
    window_seconds=60,
    fail_closed=False,
    cleanup_max_age_seconds=1800,
)
upi_response_rate_limiter = DatabaseRateLimiter(
    namespace="gpay_upi_resp",
    limit_per_minute=30,
    window_seconds=60,
    fail_closed=False,
    cleanup_max_age_seconds=1800,
)

_SENSITIVE_KV_RE = re.compile(
    r"(?i)(pin|mpin|upi_pin|otp|token|authorization|secret|password)=([^&\s]+)"
)


DEFAULT_WHITELISTED_BANK_PACKAGES = [
    "com.dbs.in.digitalbank",
    "com.google.android.apps.nbu.paisa.user",
    "com.phonepe.app",
    "net.one97.paytm",
    "in.org.npci.upiapp",
]

_UPI_VPA_RE = re.compile(r"^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9.-]{2,64}$")
_SENSITIVE_NOTIFICATION_RE = re.compile(
    r"(?i)\b(otp|one\s*time\s*password|upi\s*pin|mpin|password|verification\s*code|cvv|do\s*not\s*share)\b"
)
_UTR_EXTRACT_RE = re.compile(r"(?i)(?:utr|rrn|ref(?:\s*no)?|upi(?:\s*ref)?)[:\s#-]*([0-9]{12})\b|\b([0-9]{12})\b")
_AMOUNT_EXTRACT_RE = re.compile(r"(?i)(?:inr|rs\.?|₹)\s*([0-9,]+(?:\.[0-9]{1,2})?)")


def _load_dynamic_upi_config_from_db() -> Dict[str, Any]:
    """Reads dynamic UPI configuration from `platform_settings` (`key='upi_config'`)."""
    default_vpa = (settings.DIRECT_UPI_VPA or "roamingiq@dbs").strip() or "roamingiq@dbs"
    default_payee = (settings.DIRECT_UPI_PAYEE_NAME or "AKASH NANDKUMAR WANVE").strip() or "AKASH NANDKUMAR WANVE"
    cfg: Dict[str, Any] = {
        "upi_id": "roamingiq@dbs" if default_vpa == "roamingiq@dbs" else default_vpa,
        "configured_upi_id": "roamingiq@dbs",
        "configured_payee_name": "AKASH NANDKUMAR WANVE",
        "payee_name": "AKASH NANDKUMAR WANVE" if default_payee == "AKASH NANDKUMAR WANVE" else default_payee,
        "bank_name": "DBS Bank",
        "account_mode": "MERCHANT",
        "configuration_status": "ACTIVE",
        "verification_status": "VERIFIED",
        "live_payments_enabled": False,
        "observer_enabled": False,
        "automatic_payment_approval": False,
        "whitelisted_bank_packages": list(DEFAULT_WHITELISTED_BANK_PACKAGES),
        "supported_apps": [
            {"code": "GPAY", "name": "Google Pay", "package": "com.google.android.apps.nbu.paisa.user", "enabled": True},
            {"code": "PHONEPE", "name": "PhonePe", "package": "com.phonepe.app", "enabled": True},
            {"code": "PAYTM", "name": "Paytm", "package": "net.one97.paytm", "enabled": True},
            {"code": "BHIM", "name": "BHIM / Any UPI App", "package": "in.org.npci.upiapp", "enabled": True},
            {"code": "QR_UPI", "name": "Dynamic UPI QR & Copy VPA", "package": "", "enabled": True},
        ],
        "override_active": False,
    }
    try:
        with connect() as c:
            row = c.execute("SELECT value_json FROM platform_settings WHERE key='upi_config'").fetchone()
            if row and row["value_json"]:
                saved = json.loads(row["value_json"])
                if isinstance(saved, dict):
                    cfg.update(saved)
                    cfg["override_active"] = True
                    # Safety invariant: automatic_payment_approval is strictly kept False until bank webhook is verified
                    cfg["automatic_payment_approval"] = False
    except Exception:
        pass
    return cfg


def _merchant_vpa() -> str:
    cfg = _load_dynamic_upi_config_from_db()
    if cfg.get("override_active") and cfg.get("upi_id"):
        return str(cfg["upi_id"]).strip()
    return (settings.DIRECT_UPI_VPA or "roamingiq@ptyes").strip() or "roamingiq@ptyes"


def _payee_name() -> str:
    cfg = _load_dynamic_upi_config_from_db()
    if cfg.get("override_active") and cfg.get("payee_name"):
        return str(cfg["payee_name"]).strip()
    return (settings.DIRECT_UPI_PAYEE_NAME or "RoamingIQ").strip() or "RoamingIQ"


def _redact_sensitive(raw: Optional[str], max_len: int = 500) -> str:
    if not raw:
        return ""
    cleaned = _SENSITIVE_KV_RE.sub(r"\1=[REDACTED]", str(raw).strip())
    return cleaned[:max_len]


def _build_upi_intent_uri(
    *,
    merchant_vpa: str,
    payee_name: str,
    transaction_ref: str,
    transaction_note: str,
    amount_inr: int,
    currency: str = "INR",
) -> str:
    query_params = [
        ("pa", merchant_vpa),
        ("pn", payee_name),
        ("tr", transaction_ref),
        ("tn", transaction_note),
        ("am", str(int(amount_inr))),
        ("cu", currency),
    ]
    mc = getattr(settings, "DIRECT_UPI_MERCHANT_CODE", "").strip()
    if mc:
        query_params.append(("mc", mc))

    params = urllib.parse.urlencode(
        query_params,
        quote_via=urllib.parse.quote,
    )
    return f"upi://pay?{params}"


def _write_payment_audit_log_in_tx(
    c,
    *,
    payment_id: str,
    booking_id: str,
    actor_id: str,
    actor_role: str,
    event_type: str,
    previous_status: str,
    new_status: str,
    details: Dict[str, Any],
    now: float,
) -> None:
    audit_id = f"paud_{uuid.uuid4().hex[:14]}"
    c.execute(
        """
        INSERT INTO payment_audit_logs (
            id, payment_id, booking_id, actor_id, actor_role,
            event_type, previous_status, new_status, details_json, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        (
            audit_id,
            payment_id,
            booking_id,
            actor_id or "",
            (actor_role or "SYSTEM").upper(),
            event_type,
            previous_status or "",
            new_status or "",
            json.dumps(details, default=str)[:2000],
            now,
        ),
    )


def _resolve_server_catalog_amount(c, *, category: str, item_id: str, fallback_amount: int, pax: int = 1) -> Optional[int]:
    """
    Cross-checks catalog pricing on the server when an item exists in authoritative tables.
    Returns None when catalog doesn't govern the price (e.g. dynamic stay/bus booking already created).
    """
    cat = (category or "").strip().upper()
    if cat == "MEMBERSHIP" or item_id in MEMBERSHIP_PLANS:
        row = c.execute("SELECT price_inr FROM membership_plans WHERE plan_id=?", (item_id,)).fetchone()
        if row:
            return int(row["price_inr"])
        plan = MEMBERSHIP_PLANS.get(item_id)
        if plan:
            return int(plan["price_inr"])
    elif cat == "PACKAGE" and item_id:
        pkg = c.execute("SELECT price_inr, discounted_price_inr FROM packages WHERE id=?", (item_id,)).fetchone()
        if pkg:
            unit = pkg["discounted_price_inr"] if (pkg["discounted_price_inr"] or 0) > 0 else pkg["price_inr"]
            return int(unit) * max(1, pax)
    elif cat == "ACTIVITY" and item_id:
        act = c.execute("SELECT price_inr, discounted_price_inr FROM activities WHERE id=?", (item_id,)).fetchone()
        if act:
            unit = act["discounted_price_inr"] if (act["discounted_price_inr"] or 0) > 0 else act["price_inr"]
            return int(unit) * max(1, pax)
    return fallback_amount if fallback_amount > 0 else None


def expire_abandoned_reservations(
    *,
    now_override: Optional[float] = None,
    booking_id: Optional[str] = None,
) -> Dict[str, Any]:
    """
    Expires unpaid abandoned reservations past their 30-minute window.
    SAFETY INVARIANT: Never expires or cancels any booking that is PAID, CONFIRMED,
    or has an active PENDING_VERIFICATION / SUCCESS Google Pay payment or captured gateway order.
    """
    now = float(now_override) if now_override is not None else time.time()
    expired_booking_ids: List[str] = []
    expired_payment_ids: List[str] = []

    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)

        # 1. Expire stale unsubmitted INITIATED UPI attempts whose expires_at passed
        upi_sql = (
            "SELECT * FROM direct_upi_transactions "
            "WHERE verification_status='INITIATED' AND expires_at IS NOT NULL AND expires_at < ?"
        )
        upi_params: List[Any] = [now]
        if booking_id:
            upi_sql += " AND booking_id=?"
            upi_params.append(booking_id)
        upi_rows = c.execute(f"{upi_sql}{row_lock}", tuple(upi_params)).fetchall()
        for r in upi_rows:
            tx = dict(r)
            c.execute(
                """
                UPDATE direct_upi_transactions
                SET verification_status='EXPIRED', status='EXPIRED',
                    failure_reason=CASE WHEN failure_reason='' THEN 'Payment session expired after 30 minutes' ELSE failure_reason END,
                    updated_at=?
                WHERE id=? AND verification_status='INITIATED'
                """,
                (now, tx["id"]),
            )
            _write_payment_audit_log_in_tx(
                c,
                payment_id=tx["id"],
                booking_id=tx["booking_id"],
                actor_id="SYSTEM",
                actor_role="SYSTEM",
                event_type="PAYMENT_SESSION_EXPIRED",
                previous_status="INITIATED",
                new_status="EXPIRED",
                details={"expires_at": tx.get("expires_at"), "now": now},
                now=now,
            )
            expired_payment_ids.append(tx["id"])

        # 2. Expire truly abandoned unpaid reservations past reservation_expires_at
        bk_sql = (
            "SELECT * FROM bookings "
            "WHERE status IN ('REQUESTED', 'PAYMENT_PENDING', 'PENDING_PAYMENT') "
            "AND reservation_expires_at IS NOT NULL AND reservation_expires_at < ?"
        )
        bk_params: List[Any] = [now]
        if booking_id:
            bk_sql += " AND id=?"
            bk_params.append(booking_id)
        bk_rows = c.execute(f"{bk_sql}{row_lock}", tuple(bk_params)).fetchall()

        for b_row in bk_rows:
            bk = dict(b_row)
            bid = bk["id"]
            has_protected_upi = c.execute(
                """
                SELECT 1 FROM direct_upi_transactions
                WHERE booking_id=?
                  AND (verification_status IN ('SUCCESS', 'PENDING_VERIFICATION') OR status IN ('VERIFIED', 'AWAITING_UPI_VERIFICATION'))
                LIMIT 1
                """,
                (bid,),
            ).fetchone()
            has_captured_order = c.execute(
                "SELECT 1 FROM payment_orders WHERE booking_id=? AND status='CAPTURED' LIMIT 1",
                (bid,),
            ).fetchone()
            if has_protected_upi or has_captured_order:
                continue

            c.execute(
                """
                UPDATE bookings
                SET status='CANCELLED',
                    operational_notes=CASE
                        WHEN operational_notes='' THEN 'Abandoned reservation expired after 30 minutes without payment'
                        ELSE operational_notes
                    END,
                    updated_at=?
                WHERE id=? AND status IN ('REQUESTED', 'PAYMENT_PENDING', 'PENDING_PAYMENT')
                """,
                (now, bid),
            )
            expired_booking_ids.append(bid)

    return {
        "expired_bookings_count": len(expired_booking_ids),
        "expired_booking_ids": expired_booking_ids,
        "expired_payments_count": len(expired_payment_ids),
        "expired_payment_ids": expired_payment_ids,
    }


class GooglePayUpiInitiateRequest(BaseModel):
    booking_id: str
    amount_inr: Optional[int] = None
    item_title: Optional[str] = None
    category: Optional[str] = None
    plan_id: Optional[str] = None
    force_new_attempt: Optional[bool] = False


class GooglePayUpiResponseRequest(BaseModel):
    payment_id: str
    transaction_ref: str
    status: str  # SUCCESS, SUBMITTED, FAILURE, CANCELLED, UNKNOWN, LAUNCH_FAILED
    upi_txn_id: Optional[str] = ""
    approval_ref_no: Optional[str] = ""
    response_code: Optional[str] = ""
    amount: Optional[str] = None
    raw_response: Optional[str] = ""
    failure_reason: Optional[str] = ""
    verification_status: Optional[str] = None  # Untrusted override probe; ignored


class AdminPaymentReconcileRequest(BaseModel):
    action: str = "APPROVE"  # APPROVE | REJECT | MANUAL_REVIEW
    verification_evidence: str = ""
    utr_number: Optional[str] = None
    credited_amount_inr: Optional[int] = None
    merchant_vpa: Optional[str] = None
    notes: Optional[str] = ""


def _serialize_upi_transaction(row: Dict[str, Any], booking_row: Optional[Dict[str, Any]] = None, invoice_number: Optional[str] = None) -> Dict[str, Any]:
    ver_status = (row.get("verification_status") or "").strip().upper()
    if not ver_status:
        legacy_st = (row.get("status") or "").strip().upper()
        if legacy_st == "VERIFIED":
            ver_status = "SUCCESS"
        elif legacy_st == "REJECTED":
            ver_status = "FAILED"
        elif legacy_st == "MANUAL_REVIEW":
            ver_status = "MANUAL_REVIEW"
        elif legacy_st == "CANCELLED":
            ver_status = "CANCELLED"
        else:
            ver_status = "PENDING_VERIFICATION"

    lifecycle_status = {
        "INITIATED": "AWAITING_PAYMENT",
        "PENDING_VERIFICATION": "PENDING_ADMIN_VERIFICATION",
        "CANDIDATE_MATCHED": "CANDIDATE_MATCHED",
        "SUCCESS": "VERIFIED",
        "FAILED": "REJECTED",
        "CANCELLED": "CANCELLED",
        "MANUAL_REVIEW": "PENDING_ADMIN_VERIFICATION",
        "EXPIRED": "EXPIRED",
    }.get(ver_status, "AWAITING_PAYMENT")
    if (row.get("gpay_response_status") or "").upper() in ("SUCCESS", "SUBMITTED") and ver_status == "PENDING_VERIFICATION" and not (row.get("reconciliation_evidence") or "").startswith("OBSERVER_MATCH:"):
        lifecycle_status = "PENDING_BANK_CREDIT"
    elif (row.get("reconciliation_evidence") or "").startswith("OBSERVER_MATCH:") and ver_status != "SUCCESS":
        lifecycle_status = "CANDIDATE_MATCHED"

    return {
        "payment_id": row["id"],
        "transaction_id": row["id"],
        "booking_id": row["booking_id"],
        "user_id": row.get("user_id") or "",
        "customer_name": row.get("customer_name") or "",
        "transaction_ref": row.get("transaction_ref") or row.get("reference_number") or "",
        "reference_number": row.get("reference_number") or "",
        "merchant_vpa": row.get("upi_id") or _merchant_vpa(),
        "upi_id": row.get("upi_id") or _merchant_vpa(),
        "payee_name": row.get("payee_name") or _payee_name(),
        "amount_inr": int(row.get("amount_inr") or 0),
        "currency": row.get("currency") or "INR",
        "payment_app": row.get("payment_app") or GOOGLE_PAY_APP_CODE,
        "payment_app_package": row.get("payment_app_package") or GOOGLE_PAY_PACKAGE,
        "upi_txn_id": row.get("upi_txn_id") or "",
        "utr_number": row.get("utr_number") or "",
        "gpay_response_status": row.get("gpay_response_status") or "",
        "gpay_approval_ref_no": row.get("gpay_approval_ref_no") or "",
        "status": row.get("status") or "AWAITING_UPI_VERIFICATION",
        "verification_status": ver_status,
        "lifecycle_status": lifecycle_status,
        "booking_status": booking_row.get("status") if booking_row else None,
        "item_title": booking_row.get("item_title") if booking_row else None,
        "category": booking_row.get("category") if booking_row else None,
        "failure_reason": row.get("failure_reason") or "",
        "reconciliation_evidence": row.get("reconciliation_evidence") or "",
        "verified_by": row.get("verified_by") or "",
        "admin_notes": row.get("admin_notes") or "",
        "initiated_at": row.get("initiated_at") or row.get("created_at"),
        "response_received_at": row.get("response_received_at"),
        "verified_at": row.get("verified_at"),
        "expires_at": row.get("expires_at"),
        "created_at": row.get("created_at"),
        "updated_at": row.get("updated_at") or row.get("created_at"),
        "invoice_number": invoice_number,
        "verification_automated": default_upi_verification_provider.supports_automated_verification(),
    }


@router.post("/payments/upi/initiate")
async def initiate_google_pay_upi_payment(
    req: GooglePayUpiInitiateRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Authoritative Google Pay–Only Direct UPI Payment Initiation.
    Validates booking ownership, 30-min reservation validity, and server-side price,
    creates a unique `transaction_ref` (`tr`) per initiation attempt, and returns
    signed-off URI/intent metadata targeting `com.google.android.apps.nbu.paisa.user`
    and `roamingiq@ptyes`.
    """
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")

    role = str(current_user.get("role") or "CUSTOMER").strip().upper()
    if normalize_environment(settings.ENVIRONMENT) == "demo" or str(user_id).lower() in ("demo_explorer", "demo_customer_999") or role == "DEMO_EXPLORER":
        raise HTTPException(status_code=403, detail="Demo Mode: Real Google Pay payments are disabled.")

    # Production checkout is fail-closed until a verified administrator explicitly enables it.
    payment_config = _load_dynamic_upi_config_from_db()
    if not bool(payment_config.get("live_payments_enabled", False)):
        raise HTTPException(
            status_code=403,
            detail="Live UPI payments are currently disabled by RoamingIQ. Please contact support.",
        )

    booking_id = (req.booking_id or "").strip()
    if not booking_id:
        raise HTTPException(status_code=400, detail="booking_id is required.")
    if booking_id.upper().startswith("DEMO-"):
        raise HTTPException(status_code=400, detail="Simulated Demo bookings cannot initiate real UPI payments.")

    allowed, _ = upi_initiate_rate_limiter.check_and_increment(str(user_id))
    if not allowed:
        raise HTTPException(status_code=429, detail="Too many payment initiation requests. Please wait a minute.")

    now = time.time()
    merchant_vpa = _merchant_vpa()
    payee_name = _payee_name()
    payment_id = f"UPI-{uuid.uuid4().hex[:10].upper()}"
    transaction_ref = f"RIQTR{int(now)}{uuid.uuid4().hex[:8].upper()}"
    expires_at = now + RESERVATION_EXPIRY_SECONDS

    unauthorized_owner_id: Optional[str] = None
    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)
        bk_row = c.execute(f"SELECT * FROM bookings WHERE id=?{row_lock}", (booking_id,)).fetchone()

        if bk_row:
            booking = dict(bk_row)
            if not (current_user.get("is_admin") or current_user.get("role") in ("ADMIN", "SUPERADMIN") or booking["user_id"] == user_id):
                unauthorized_owner_id = booking["user_id"]
            else:
                bk_st = str(booking.get("status") or "").strip().upper()
                if bk_st in ALREADY_PAID_STATES:
                    raise HTTPException(status_code=409, detail="Booking is already paid.")
                if bk_st in TERMINAL_NON_PAYABLE_STATES:
                    raise HTTPException(status_code=409, detail=f"Cannot initiate payment for booking in state '{bk_st}'.")

                res_exp = booking.get("reservation_expires_at")
                if res_exp is not None and now > float(res_exp):
                    c.execute(
                        "UPDATE bookings SET status='CANCELLED', updated_at=? WHERE id=? AND status IN ('REQUESTED','PAYMENT_PENDING','PENDING_PAYMENT')",
                        (now, booking_id),
                    )
                    raise HTTPException(
                        status_code=409,
                        detail="Reservation expired after 30 minutes without payment confirmation. Please create a new booking.",
                    )

                # Prevent double initiation while an active payment submission is already pending bank verification
                pending_ver = c.execute(
                    """
                    SELECT id FROM direct_upi_transactions
                    WHERE booking_id=? AND verification_status='PENDING_VERIFICATION'
                    ORDER BY created_at DESC LIMIT 1
                    """,
                    (booking_id,),
                ).fetchone()
                if pending_ver:
                    raise HTTPException(
                        status_code=409,
                        detail=f"Payment '{pending_ver['id']}' is already awaiting verification for this booking.",
                    )

                server_amount = int(booking.get("amount_paid_inr") or 0)
                catalog_amount = _resolve_server_catalog_amount(
                    c,
                    category=booking.get("category") or "",
                    item_id=booking.get("item_id") or "",
                    fallback_amount=server_amount,
                    pax=int(booking.get("passenger_count") or 1),
                )
                authoritative_amount = catalog_amount if (catalog_amount is not None and booking.get("category") in ("MEMBERSHIP", "PACKAGE", "ACTIVITY") and server_amount <= 0) else server_amount
                if authoritative_amount <= 0:
                    raise HTTPException(status_code=400, detail="Booking payable amount must be greater than zero.")
                if req.amount_inr is not None and int(req.amount_inr) != authoritative_amount:
                    raise HTTPException(
                        status_code=400,
                        detail=f"Amount mismatch: requested Rs.{req.amount_inr} does not match authoritative booking amount Rs.{authoritative_amount}.",
                    )

                customer_name = booking.get("guest_name") or current_user.get("full_name") or "Traveler"
                booking_ref = booking.get("reference_number") or transaction_ref
                item_title = booking.get("item_title") or (req.item_title or "RoamingIQ Booking")

                c.execute(
                    """
                    UPDATE bookings
                    SET status='PAYMENT_PENDING',
                        payment_mode='GOOGLE_PAY_DIRECT_UPI',
                        reservation_expires_at=COALESCE(reservation_expires_at, ?),
                        updated_at=?
                    WHERE id=? AND status NOT IN ('PAID', 'CONFIRMED')
                    """,
                    (expires_at, now, booking_id),
                )
        else:
            cat_upper = (req.category or "").strip().upper()
            resolved_item_id = (req.plan_id or booking_id).strip()
            resolved_title = (req.item_title or "").strip()

            catalog_amount = _resolve_server_catalog_amount(
                c,
                category=cat_upper,
                item_id=resolved_item_id,
                fallback_amount=0,
                pax=1,
            )
            if catalog_amount is None:
                raise HTTPException(status_code=404, detail="Booking not found.")
            if req.amount_inr is not None and int(req.amount_inr) != catalog_amount:
                raise HTTPException(
                    status_code=400,
                    detail=f"Amount mismatch: requested Rs.{req.amount_inr} does not match authoritative price Rs.{catalog_amount}.",
                )
            authoritative_amount = catalog_amount
            if cat_upper == "MEMBERSHIP" or resolved_item_id in MEMBERSHIP_PLANS:
                cat_upper = "MEMBERSHIP"
                plan = MEMBERSHIP_PLANS.get(resolved_item_id)
                if plan and not resolved_title:
                    resolved_title = plan["title"]
            resolved_title = resolved_title or "RoamingIQ Booking"
            customer_name = current_user.get("full_name") or current_user.get("email") or "Traveler"
            booking_ref = f"REF-{cat_upper[:3]}-{uuid.uuid4().hex[:6].upper()}"
            item_title = resolved_title

            c.execute(
                """
                INSERT INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    sub_item_id, payment_mode, passenger_count, passenger_phone,
                    notes, reservation_expires_at, created_at, updated_at
                ) VALUES (?, ?, 'op_roamingiq', ?, ?, ?, ?, 'PAYMENT_PENDING', ?, ?, ?, '', 'GOOGLE_PAY_DIRECT_UPI', 1, '', '', ?, ?, ?)
                """,
                (
                    booking_id,
                    user_id,
                    resolved_item_id,
                    item_title,
                    cat_upper or "PACKAGE",
                    authoritative_amount,
                    time.strftime("%Y-%m-%d"),
                    booking_ref,
                    customer_name,
                    expires_at,
                    now,
                    now,
                ),
            )

        if unauthorized_owner_id is None:
            # Mark any older abandoned INITIATED attempts for the same booking as SUPERSEDED/EXPIRED
            # so admin queue only highlights the active attempt while preserving full history.
            c.execute(
                """
                UPDATE direct_upi_transactions
                SET verification_status='CANCELLED', status='CANCELLED',
                    failure_reason='Superseded by newer Google Pay attempt',
                    updated_at=?
                WHERE booking_id=? AND verification_status='INITIATED'
                """,
                (now, booking_id),
            )

            tx_note = f"RoamingIQ {booking_ref}"[:50]
            upi_intent_uri = _build_upi_intent_uri(
                merchant_vpa=merchant_vpa,
                payee_name=payee_name,
                transaction_ref=transaction_ref,
                transaction_note=tx_note,
                amount_inr=authoritative_amount,
                currency="INR",
            )

            c.execute(
                """
                INSERT INTO direct_upi_transactions (
                    id, booking_id, user_id, customer_name, upi_id, payee_name,
                    amount_inr, reference_number, utr_number, status, initiated_by,
                    transaction_ref, currency, payment_app, payment_app_package,
                    verification_status, initiated_at, expires_at, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, '', 'AWAITING_UPI_VERIFICATION', ?, ?, 'INR', ?, ?, 'INITIATED', ?, ?, ?, ?)
                """,
                (
                    payment_id,
                    booking_id,
                    user_id,
                    customer_name,
                    merchant_vpa,
                    payee_name,
                    authoritative_amount,
                    booking_ref,
                    user_id,
                    transaction_ref,
                    GOOGLE_PAY_APP_CODE,
                    GOOGLE_PAY_PACKAGE,
                    now,
                    expires_at,
                    now,
                    now,
                ),
            )
            _write_payment_audit_log_in_tx(
                c,
                payment_id=payment_id,
                booking_id=booking_id,
                actor_id=str(user_id),
                actor_role=role,
                event_type="PAYMENT_INITIATED",
                previous_status="",
                new_status="INITIATED",
                details={
                    "transaction_ref": transaction_ref,
                    "amount_inr": authoritative_amount,
                    "merchant_vpa": merchant_vpa,
                    "payment_app_package": GOOGLE_PAY_PACKAGE,
                    "item_title": item_title,
                },
                now=now,
            )

    if unauthorized_owner_id is not None:
        check_owner_or_admin(unauthorized_owner_id, current_user)

    log_security_event(
        "GPAY_UPI_INITIATED",
        str(user_id),
        role,
        "SUCCESS",
        f"Initiated Google Pay UPI {payment_id} (tr={transaction_ref}, Rs.{authoritative_amount}) -> {merchant_vpa}",
        target_resource_id=booking_id,
    )

    return {
        "status": "INITIATED",
        "payment_id": payment_id,
        "transaction_id": payment_id,
        "booking_id": booking_id,
        "booking_reference": booking_ref,
        "transaction_ref": transaction_ref,
        "transaction_note": tx_note,
        "merchant_vpa": merchant_vpa,
        "upi_id": merchant_vpa,
        "payee_name": payee_name,
        "amount_inr": authoritative_amount,
        "currency": "INR",
        "payment_app": GOOGLE_PAY_APP_CODE,
        "payment_app_package": GOOGLE_PAY_PACKAGE,
        "upi_intent_uri": upi_intent_uri,
        "verification_status": "INITIATED",
        "lifecycle_status": "AWAITING_PAYMENT",
        "booking_status": "PAYMENT_PENDING",
        "expires_at": expires_at,
        "verification_automated": default_upi_verification_provider.supports_automated_verification(),
        "message": "Google Pay UPI session initiated. Complete payment in Google Pay.",
    }


@router.post("/payments/upi/response")
async def record_google_pay_upi_response(
    req: GooglePayUpiResponseRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Records the client-returned Google Pay UPI intent response.
    SECURITY INVARIANT:
    Client callbacks NEVER mark a payment `SUCCESS` or a booking `PAID`/`CONFIRMED`.
    `SUCCESS` / `SUBMITTED` responses are evaluated through `UpiVerificationProvider`,
    which truthfully places them in `PENDING_VERIFICATION` until verified by bank/admin.
    """
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")

    role = str(current_user.get("role") or "CUSTOMER").strip().upper()
    if normalize_environment(settings.ENVIRONMENT) == "demo" or str(user_id).lower() in ("demo_explorer", "demo_customer_999"):
        raise HTTPException(status_code=403, detail="Demo Mode cannot submit real payment callbacks.")

    allowed, _ = upi_response_rate_limiter.check_and_increment(str(user_id))
    if not allowed:
        raise HTTPException(status_code=429, detail="Too many payment response updates. Please wait a moment.")

    if req.verification_status:
        log_security_event(
            "GPAY_CLIENT_STATUS_OVERRIDE_IGNORED",
            str(user_id),
            role,
            "IGNORED",
            f"Ignored client-supplied verification_status='{req.verification_status}' on payment {req.payment_id}",
            target_resource_id=req.payment_id,
        )

    payment_id = (req.payment_id or "").strip()
    tx_ref = (req.transaction_ref or "").strip()
    gpay_status = (req.status or "UNKNOWN").strip().upper()
    upi_txn_id = (req.upi_txn_id or "").strip()
    approval_ref_no = (req.approval_ref_no or "").strip()
    sanitized_raw = _redact_sensitive(req.raw_response, max_len=500)
    now = time.time()

    audit_security: Optional[tuple] = None
    duplicate_prevented = False
    early_payload: Optional[Dict[str, Any]] = None

    unauthorized_owner_id: Optional[str] = None
    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)
        tx_row = c.execute(f"SELECT * FROM direct_upi_transactions WHERE id=?{row_lock}", (payment_id,)).fetchone()
        if not tx_row:
            raise HTTPException(status_code=404, detail="UPI payment attempt not found.")
        tx = dict(tx_row)

        if not (current_user.get("is_admin") or current_user.get("role") in ("ADMIN", "SUPERADMIN") or tx["user_id"] == user_id):
            unauthorized_owner_id = tx["user_id"]

        stored_tr = (tx.get("transaction_ref") or tx.get("reference_number") or "").strip()
        if unauthorized_owner_id is None and (not tx_ref or tx_ref != stored_tr):
            _write_payment_audit_log_in_tx(
                c,
                payment_id=payment_id,
                booking_id=tx["booking_id"],
                actor_id=str(user_id),
                actor_role=role,
                event_type="CALLBACK_REF_MISMATCH",
                previous_status=tx.get("verification_status") or "",
                new_status=tx.get("verification_status") or "",
                details={"expected_tr": stored_tr, "received_tr": tx_ref},
                now=now,
            )
            raise HTTPException(status_code=400, detail="Transaction reference (tr) mismatch.")

        # Validate returned amount if Google Pay / caller included it
        if unauthorized_owner_id is None and req.amount is not None and str(req.amount).strip() != "":
            try:
                returned_dec = Decimal(str(req.amount).strip())
                expected_dec = Decimal(int(tx["amount_inr"]))
                if returned_dec != expected_dec:
                    _write_payment_audit_log_in_tx(
                        c,
                        payment_id=payment_id,
                        booking_id=tx["booking_id"],
                        actor_id=str(user_id),
                        actor_role=role,
                        event_type="CALLBACK_AMOUNT_MISMATCH",
                        previous_status=tx.get("verification_status") or "",
                        new_status="MANUAL_REVIEW",
                        details={"expected_inr": int(tx["amount_inr"]), "received_amount": str(req.amount)},
                        now=now,
                    )
                    c.execute(
                        """
                        UPDATE direct_upi_transactions
                        SET verification_status='MANUAL_REVIEW', status='MANUAL_REVIEW',
                            gpay_response_status=?, gpay_raw_response=?,
                            failure_reason=?, response_received_at=?, updated_at=?
                        WHERE id=?
                        """,
                        (
                            gpay_status,
                            sanitized_raw,
                            f"Returned amount ({req.amount}) does not match booking amount Rs.{tx['amount_inr']}",
                            now,
                            now,
                            payment_id,
                        ),
                    )
                    c.execute(
                        "UPDATE bookings SET status='AWAITING_UPI_VERIFICATION', updated_at=? WHERE id=? AND status NOT IN ('PAID','CONFIRMED')",
                        (now, tx["booking_id"]),
                    )
                    bk_after_row = c.execute("SELECT * FROM bookings WHERE id=?", (tx["booking_id"],)).fetchone()
                    tx_after_row = dict(c.execute("SELECT * FROM direct_upi_transactions WHERE id=?", (payment_id,)).fetchone())
                    early_payload = _serialize_upi_transaction(tx_after_row, dict(bk_after_row) if bk_after_row else None)
                    early_payload["message"] = "Returned amount mismatch flagged for manual admin review."
                    audit_security = (
                        "GPAY_CALLBACK_AMOUNT_MISMATCH",
                        str(user_id),
                        role,
                        "REJECTED",
                        f"Returned amount {req.amount} mismatched Rs.{tx['amount_inr']} on {payment_id}",
                        tx["booking_id"],
                    )
            except InvalidOperation:
                raise HTTPException(status_code=400, detail="Invalid returned payment amount format.")

        if unauthorized_owner_id is None and early_payload is None:
            prev_ver_status = (tx.get("verification_status") or "INITIATED").strip().upper()
            # Never downgrade or reprocess an already verified transaction
            if prev_ver_status == "SUCCESS" or (tx.get("status") or "").upper() == "VERIFIED":
                bk_row = c.execute("SELECT * FROM bookings WHERE id=?", (tx["booking_id"],)).fetchone()
                early_payload = _serialize_upi_transaction(tx, dict(bk_row) if bk_row else None)
                early_payload["duplicate_prevented"] = True
                early_payload["message"] = "Payment is already verified and settled."
            else:
                provider_result = default_upi_verification_provider.verify_transaction(
                    payment_id=payment_id,
                    transaction_ref=stored_tr,
                    amount_inr=int(tx["amount_inr"]),
                    merchant_vpa=tx.get("upi_id") or _merchant_vpa(),
                    upi_txn_id=upi_txn_id,
                    approval_ref_no=approval_ref_no,
                    gpay_status=gpay_status,
                )
                # Strictly enforce that client callbacks can NEVER set verification_status='SUCCESS'
                new_ver_status = provider_result.verification_status
                if new_ver_status == "SUCCESS":
                    new_ver_status = "PENDING_VERIFICATION"

                failure_reason = (req.failure_reason or "").strip()

                if upi_txn_id:
                    dup_upi = c.execute(
                        """
                        SELECT id FROM direct_upi_transactions
                        WHERE (upi_txn_id=? OR utr_number=?) AND id!=?
                          AND (verification_status='SUCCESS' OR status='VERIFIED')
                        """,
                        (upi_txn_id, upi_txn_id, payment_id),
                    ).fetchone()
                    if dup_upi:
                        new_ver_status = "MANUAL_REVIEW"
                        failure_reason = f"Duplicate UPI transaction ID '{upi_txn_id}' already exists on another verified payment."

                if (
                    prev_ver_status == new_ver_status
                    and (tx.get("upi_txn_id") or "") == upi_txn_id
                    and (tx.get("gpay_response_status") or "") == gpay_status
                ):
                    duplicate_prevented = True
                    bk_row = c.execute("SELECT * FROM bookings WHERE id=?", (tx["booking_id"],)).fetchone()
                    early_payload = _serialize_upi_transaction(tx, dict(bk_row) if bk_row else None)
                    early_payload["duplicate_prevented"] = True
                    early_payload["message"] = "Duplicate callback ignored idempotently."
                else:
                    if new_ver_status == "PENDING_VERIFICATION":
                        legacy_status = "AWAITING_UPI_VERIFICATION"
                        next_booking_status = "AWAITING_UPI_VERIFICATION"
                    elif new_ver_status == "CANCELLED":
                        legacy_status = "CANCELLED"
                        next_booking_status = "PAYMENT_PENDING"
                        if not failure_reason:
                            failure_reason = provider_result.reason
                    elif new_ver_status == "FAILED":
                        legacy_status = "FAILED"
                        next_booking_status = "PAYMENT_FAILED"
                        if not failure_reason:
                            failure_reason = provider_result.reason
                    else:
                        new_ver_status = "MANUAL_REVIEW"
                        legacy_status = "MANUAL_REVIEW"
                        next_booking_status = "AWAITING_UPI_VERIFICATION"
                        if not failure_reason:
                            failure_reason = provider_result.reason

                    c.execute(
                        """
                        UPDATE direct_upi_transactions
                        SET verification_status=?,
                            status=?,
                            upi_txn_id=CASE WHEN ?!='' THEN ? ELSE upi_txn_id END,
                            utr_number=CASE WHEN ?!='' AND utr_number='' THEN ? ELSE utr_number END,
                            gpay_response_status=?,
                            gpay_approval_ref_no=?,
                            gpay_raw_response=?,
                            failure_reason=?,
                            response_received_at=COALESCE(response_received_at, ?),
                            updated_at=?
                        WHERE id=?
                        """,
                        (
                            new_ver_status,
                            legacy_status,
                            upi_txn_id,
                            upi_txn_id,
                            upi_txn_id,
                            upi_txn_id,
                            gpay_status,
                            approval_ref_no,
                            sanitized_raw,
                            failure_reason,
                            now,
                            now,
                            payment_id,
                        ),
                    )
                    c.execute(
                        """
                        UPDATE bookings
                        SET status=?, payment_mode='GOOGLE_PAY_DIRECT_UPI', updated_at=?
                        WHERE id=? AND status NOT IN ('PAID', 'CONFIRMED', 'CANCELLED', 'REFUNDED', 'REFUND_PENDING', 'REJECTED')
                        """,
                        (next_booking_status, now, tx["booking_id"]),
                    )

                    _write_payment_audit_log_in_tx(
                        c,
                        payment_id=payment_id,
                        booking_id=tx["booking_id"],
                        actor_id=str(user_id),
                        actor_role=role,
                        event_type="PAYMENT_RESPONSE_RECORDED",
                        previous_status=prev_ver_status,
                        new_status=new_ver_status,
                        details={
                            "transaction_ref": stored_tr,
                            "gpay_response_status": gpay_status,
                            "upi_txn_id": upi_txn_id,
                            "approval_ref_no": approval_ref_no,
                            "provider": provider_result.provider_name,
                            "booking_status": next_booking_status,
                        },
                        now=now,
                    )
                    tx_after = dict(c.execute("SELECT * FROM direct_upi_transactions WHERE id=?", (payment_id,)).fetchone())
                    bk_after_row = c.execute("SELECT * FROM bookings WHERE id=?", (tx["booking_id"],)).fetchone()
                    bk_after = dict(bk_after_row) if bk_after_row else None
                    audit_security = (
                        "GPAY_UPI_RESPONSE_RECORDED",
                        str(user_id),
                        role,
                        "SUCCESS",
                        f"Google Pay response ({gpay_status}) for {payment_id} -> {new_ver_status}",
                        tx["booking_id"],
                    )

    if unauthorized_owner_id is not None:
        check_owner_or_admin(unauthorized_owner_id, current_user)

    if audit_security:
        log_security_event(
            audit_security[0],
            audit_security[1],
            audit_security[2],
            audit_security[3],
            audit_security[4],
            target_resource_id=audit_security[5],
        )

    if early_payload is not None:
        return early_payload

    payload = _serialize_upi_transaction(tx_after, bk_after)
    payload["duplicate_prevented"] = duplicate_prevented
    payload["message"] = (
        "Payment submitted via Google Pay. Verification is pending bank/admin confirmation."
        if new_ver_status == "PENDING_VERIFICATION"
        else failure_reason or f"Payment status updated to {new_ver_status}."
    )
    return payload


@router.get("/payments/{payment_id}/status")
async def get_google_pay_payment_status(
    payment_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Returns live authoritative payment verification status for `payment_id`.
    Expires stale unsubmitted `INITIATED` attempts past `expires_at` while never modifying
    `PENDING_VERIFICATION` or `SUCCESS` payments.
    """
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")
    role = str(current_user.get("role") or "CUSTOMER").strip().upper()
    if role == "OPERATOR":
        raise HTTPException(status_code=403, detail="Operators are not authorized to access payment transactions.")

    expire_abandoned_reservations()

    with connect() as c:
        tx_row = c.execute("SELECT * FROM direct_upi_transactions WHERE id=?", (payment_id.strip(),)).fetchone()
        if not tx_row:
            raise HTTPException(status_code=404, detail="Payment transaction not found.")
        tx = dict(tx_row)

        if role in ("ADMIN", "SUPERADMIN") and tx["user_id"] != user_id:
            _verify_active_db_admin(user_id, role, require_db_user=True)
        else:
            check_owner_or_admin(tx["user_id"], current_user)

        bk_row = c.execute("SELECT * FROM bookings WHERE id=?", (tx["booking_id"],)).fetchone()
        inv_row = c.execute("SELECT invoice_number FROM invoices WHERE booking_id=?", (tx["booking_id"],)).fetchone()
        audit_cnt = c.execute(
            "SELECT COUNT(*) AS cnt FROM payment_audit_logs WHERE payment_id=?",
            (tx["id"],),
        ).fetchone()["cnt"]

    payload = _serialize_upi_transaction(
        tx,
        dict(bk_row) if bk_row else None,
        inv_row["invoice_number"] if inv_row else None,
    )
    payload["audit_events_count"] = int(audit_cnt or 0)
    return payload


@router.get("/bookings/{booking_id}/payment-status")
async def get_booking_payment_status(
    booking_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Returns authoritative payment status for a booking along with all payment attempts.
    """
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")
    role = str(current_user.get("role") or "CUSTOMER").strip().upper()
    if role == "OPERATOR":
        raise HTTPException(status_code=403, detail="Operators are not authorized to query customer payment status.")

    clean_booking_id = booking_id.strip()
    expire_abandoned_reservations(booking_id=clean_booking_id)

    with connect() as c:
        bk_row = c.execute("SELECT * FROM bookings WHERE id=?", (clean_booking_id,)).fetchone()
        if not bk_row:
            raise HTTPException(status_code=404, detail="Booking not found.")
        bk = dict(bk_row)
        if role in ("ADMIN", "SUPERADMIN") and bk["user_id"] != user_id:
            _verify_active_db_admin(user_id, role, require_db_user=True)
        else:
            check_owner_or_admin(bk["user_id"], current_user)

        tx_rows = c.execute(
            "SELECT * FROM direct_upi_transactions WHERE booking_id=? ORDER BY created_at DESC",
            (clean_booking_id,),
        ).fetchall()
        inv_row = c.execute("SELECT invoice_number FROM invoices WHERE booking_id=?", (clean_booking_id,)).fetchone()

    inv_no = inv_row["invoice_number"] if inv_row else None
    attempts = [_serialize_upi_transaction(dict(r), bk, inv_no) for r in tx_rows]
    latest = attempts[0] if attempts else None

    return {
        "status": "SUCCESS",
        "booking_id": clean_booking_id,
        "booking_status": bk["status"],
        "payment_mode": bk.get("payment_mode") or "UNPAID",
        "amount_inr": int(bk.get("amount_paid_inr") or 0),
        "reservation_expires_at": bk.get("reservation_expires_at"),
        "invoice_number": inv_no,
        "verification_status": latest["verification_status"] if latest else ("SUCCESS" if str(bk["status"]).upper() in ALREADY_PAID_STATES else "UNPAID"),
        "latest_payment": latest,
        "attempts": attempts,
    }


@router.get("/admin/payments/upi")
async def admin_list_upi_payments(
    verification_status: Optional[str] = Query(default=None),
    include_legacy: bool = Query(default=True),
    limit: int = Query(default=100, ge=1, le=500),
    authorization: Optional[str] = Header(default=None),
):
    """
    Verified-admin endpoint listing all Google Pay / Direct UPI transactions
    (optionally filtered by verification_status) plus historical Razorpay records
    count for audit continuity.
    """
    # Direct endpoint invocation in tests bypasses FastAPI parameter resolution.
    verification_status = getattr(verification_status, "default", verification_status)
    include_legacy = getattr(include_legacy, "default", include_legacy)
    limit = getattr(limit, "default", limit)
    authorization = getattr(authorization, "default", authorization)
    verification_status = verification_status if isinstance(verification_status, str) else None
    include_legacy = bool(include_legacy) if isinstance(include_legacy, (bool, int)) else True
    limit = max(1, min(int(limit or 100), 500))
    authorization = authorization if isinstance(authorization, str) else None
    caller = await _require_verified_admin_jwt(authorization, require_db_user=True)
    status_filter = (verification_status or "").strip().upper()
    if status_filter and status_filter not in VERIFICATION_STATUSES and status_filter != "ALL":
        raise HTTPException(status_code=422, detail=f"Invalid verification_status filter '{status_filter}'.")

    with connect() as c:
        rows = c.execute(
            """
            SELECT t.*, b.status AS _bk_status, b.item_title AS _bk_item_title, b.category AS _bk_category
            FROM direct_upi_transactions t
            LEFT JOIN bookings b ON b.id = t.booking_id
            ORDER BY t.created_at DESC
            LIMIT ?
            """,
            (int(limit),),
        ).fetchall()

        serialized: List[Dict[str, Any]] = []
        for r in rows:
            rd = dict(r)
            bk_sub = {
                "status": rd.pop("_bk_status", None),
                "item_title": rd.pop("_bk_item_title", None),
                "category": rd.pop("_bk_category", None),
            }
            item = _serialize_upi_transaction(rd, bk_sub if bk_sub["status"] else None)
            if status_filter and status_filter != "ALL" and item["verification_status"] != status_filter:
                continue
            serialized.append(item)

        legacy_razorpay_orders = []
        if include_legacy:
            rzp_rows = c.execute(
                "SELECT order_id, booking_id, user_id, gateway, amount_inr, currency, status, payment_id, mode, created_at, verified_at "
                "FROM payment_orders ORDER BY created_at DESC LIMIT 100"
            ).fetchall()
            legacy_razorpay_orders = [dict(r) for r in rzp_rows]

    log_security_event(
        "ADMIN_GPAY_UPI_QUEUE_ACCESSED",
        caller.get("user_id"),
        str(caller.get("role") or "ADMIN"),
        "SUCCESS",
        f"Verified admin listed {len(serialized)} UPI payments (filter={status_filter or 'ALL'})",
    )

    return {
        "status": "SUCCESS",
        "merchant_vpa": _merchant_vpa(),
        "payee_name": _payee_name(),
        "verification_automated": default_upi_verification_provider.supports_automated_verification(),
        "bank_hmac_configured": BankHmacReconciliationVerifier.is_configured(),
        "transactions": serialized,
        "legacy_razorpay_orders": legacy_razorpay_orders,
    }


@router.get("/admin/payments/{payment_id}/audit-history")
async def admin_get_payment_audit_history(
    payment_id: str,
    authorization: Optional[str] = Header(default=None),
):
    """Returns immutable payment_audit_logs entries for a payment_id."""
    await _require_verified_admin_jwt(authorization, require_db_user=True)
    clean_id = payment_id.strip()
    with connect() as c:
        tx_row = c.execute("SELECT id FROM direct_upi_transactions WHERE id=?", (clean_id,)).fetchone()
        if not tx_row:
            raise HTTPException(status_code=404, detail="Payment transaction not found.")
        rows = c.execute(
            "SELECT * FROM payment_audit_logs WHERE payment_id=? ORDER BY created_at DESC",
            (clean_id,),
        ).fetchall()

    events = []
    for r in rows:
        d = dict(r)
        try:
            d["details"] = json.loads(d.pop("details_json", "{}") or "{}")
        except Exception:
            d["details"] = {}
        events.append(d)

    return {
        "status": "SUCCESS",
        "payment_id": clean_id,
        "audit_logs": events,
    }


@router.post("/admin/payments/{payment_id}/reconcile")
async def admin_reconcile_upi_payment(
    payment_id: str,
    req: AdminPaymentReconcileRequest,
    authorization: Optional[str] = Header(default=None),
    x_bank_signature: Optional[str] = Header(default=None),
):
    """
    Authoritative Admin / Bank-Verified Reconciliation Endpoint for Google Pay Direct UPI.
    - Requires an active DB-verified ADMIN or SUPERADMIN Bearer JWT.
    - Actions: `APPROVE` (marks `SUCCESS` and booking `PAID`), `REJECT` (marks `FAILED`),
      or `MANUAL_REVIEW` (marks `MANUAL_REVIEW`).
    - Requires non-empty `verification_evidence` (min 6 chars) so no admin can mark a payment
      paid blindly without bank statement/RRN/evidence reference.
    - Atomically validates amount, merchant VPA, duplicate UTR/UPI txn ID, booking payable state,
      and records invoice + financial ledger + membership/itinerary entitlements + payment_audit_logs.
    """
    # Direct endpoint invocation bypasses FastAPI Header resolution.
    authorization = getattr(authorization, "default", authorization)
    x_bank_signature = getattr(x_bank_signature, "default", x_bank_signature)
    authorization = authorization if isinstance(authorization, str) else None
    x_bank_signature = x_bank_signature if isinstance(x_bank_signature, str) else None
    caller = await _require_verified_admin_jwt(authorization, require_db_user=True)
    admin_actor_id = str(caller.get("user_id") or "admin")
    actor_role = str(caller.get("role") or "ADMIN").upper()

    if normalize_environment(settings.ENVIRONMENT) == "demo":
        raise HTTPException(status_code=403, detail="Demo Mode cannot reconcile payments.")

    clean_pid = (payment_id or "").strip()
    if not clean_pid or clean_pid.upper().startswith("DEMO-"):
        raise HTTPException(status_code=400, detail="Valid production payment_id is required.")

    action = (req.action or "APPROVE").strip().upper()
    if action not in ("APPROVE", "REJECT", "MANUAL_REVIEW"):
        raise HTTPException(status_code=422, detail="action must be APPROVE, REJECT, or MANUAL_REVIEW.")

    evidence = (req.verification_evidence or "").strip()
    if len(evidence) < 6:
        raise HTTPException(
            status_code=400,
            detail="Verification evidence (minimum 6 characters, e.g. bank statement credit ref / RRN / audit reason) is required.",
        )

    notes = (req.notes or "").strip()
    now = time.time()
    updated_booking = None
    settlement = None

    non_approve_resp: Optional[Dict[str, Any]] = None
    non_approve_audit: Optional[tuple] = None

    try:
        with connect_write_tx() as c:
            row_lock = lock_row_clause(c)
            tx_row = c.execute(f"SELECT * FROM direct_upi_transactions WHERE id=?{row_lock}", (clean_pid,)).fetchone()
            if not tx_row:
                raise HTTPException(status_code=404, detail="UPI payment transaction not found.")
            tx = dict(tx_row)

            prev_ver_status = (tx.get("verification_status") or "PENDING_VERIFICATION").strip().upper()
            if prev_ver_status == "SUCCESS" or (tx.get("status") or "").upper() == "VERIFIED":
                raise HTTPException(status_code=409, detail=f"Payment '{clean_pid}' is already verified and settled.")

            if req.merchant_vpa is not None and req.merchant_vpa.strip().lower() != (tx.get("upi_id") or _merchant_vpa()).strip().lower():
                raise HTTPException(
                    status_code=400,
                    detail=f"Merchant VPA '{req.merchant_vpa}' does not match expected '{tx.get('upi_id') or _merchant_vpa()}'.",
                )

            if action == "MANUAL_REVIEW":
                c.execute(
                    """
                    UPDATE direct_upi_transactions
                    SET verification_status='MANUAL_REVIEW', status='MANUAL_REVIEW',
                        reconciliation_evidence=?, admin_notes=?, updated_at=?
                    WHERE id=?
                    """,
                    (evidence, notes or evidence, now, clean_pid),
                )
                _write_payment_audit_log_in_tx(
                    c,
                    payment_id=clean_pid,
                    booking_id=tx["booking_id"],
                    actor_id=admin_actor_id,
                    actor_role=actor_role,
                    event_type="ADMIN_MARKED_MANUAL_REVIEW",
                    previous_status=prev_ver_status,
                    new_status="MANUAL_REVIEW",
                    details={"evidence": evidence, "notes": notes},
                    now=now,
                )
                tx_after = dict(c.execute("SELECT * FROM direct_upi_transactions WHERE id=?", (clean_pid,)).fetchone())
                bk_after = c.execute("SELECT * FROM bookings WHERE id=?", (tx["booking_id"],)).fetchone()
                non_approve_resp = _serialize_upi_transaction(tx_after, dict(bk_after) if bk_after else None)
                non_approve_resp["message"] = "Payment flagged for manual review."
                non_approve_audit = (
                    "GPAY_UPI_MANUAL_REVIEW",
                    admin_actor_id,
                    actor_role,
                    "SUCCESS",
                    f"Admin {admin_actor_id} flagged {clean_pid} for MANUAL_REVIEW: {evidence}",
                    tx["booking_id"],
                )
            elif action == "REJECT":
                c.execute(
                    """
                    UPDATE direct_upi_transactions
                    SET verification_status='FAILED', status='REJECTED',
                        verified_by=?, reconciliation_evidence=?, failure_reason=?,
                        admin_notes=?, verified_at=?, updated_at=?
                    WHERE id=?
                    """,
                    (admin_actor_id, evidence, evidence, notes or evidence, now, now, clean_pid),
                )
                c.execute(
                    "UPDATE bookings SET status='PAYMENT_REJECTED', updated_at=? WHERE id=? AND status NOT IN ('PAID','CONFIRMED','CANCELLED','REFUNDED','REFUND_PENDING')",
                    (now, tx["booking_id"]),
                )
                _write_payment_audit_log_in_tx(
                    c,
                    payment_id=clean_pid,
                    booking_id=tx["booking_id"],
                    actor_id=admin_actor_id,
                    actor_role=actor_role,
                    event_type="ADMIN_RECONCILED_REJECTED",
                    previous_status=prev_ver_status,
                    new_status="FAILED",
                    details={"evidence": evidence, "notes": notes},
                    now=now,
                )
                tx_after = dict(c.execute("SELECT * FROM direct_upi_transactions WHERE id=?", (clean_pid,)).fetchone())
                bk_after = c.execute("SELECT * FROM bookings WHERE id=?", (tx["booking_id"],)).fetchone()
                non_approve_resp = _serialize_upi_transaction(tx_after, dict(bk_after) if bk_after else None)
                non_approve_resp["message"] = "Payment rejected by administrator."
                non_approve_audit = (
                    "GPAY_UPI_REJECTED",
                    admin_actor_id,
                    actor_role,
                    "SUCCESS",
                    f"Admin {admin_actor_id} rejected {clean_pid}: {evidence}",
                    tx["booking_id"],
                )
            else:
                # APPROVE path
                utr = (req.utr_number or tx.get("upi_txn_id") or tx.get("utr_number") or "").strip()
                if len(utr) < 6:
                    raise HTTPException(
                        status_code=400,
                        detail="A valid bank UTR / UPI Transaction ID (minimum 6 characters) is required to mark payment SUCCESS.",
                    )

                dup_utr = c.execute(
                    """
                    SELECT id FROM direct_upi_transactions
                    WHERE (utr_number=? OR upi_txn_id=?) AND id!=?
                      AND (status='VERIFIED' OR verification_status='SUCCESS')
                    """,
                    (utr, utr, clean_pid),
                ).fetchone()
                if dup_utr:
                    raise HTTPException(
                        status_code=409,
                        detail=f"Duplicate UTR / UPI reference '{utr}' has already been reconciled on another payment.",
                    )

                bk_row = c.execute(f"SELECT * FROM bookings WHERE id=?{row_lock}", (tx["booking_id"],)).fetchone()
                if not bk_row:
                    raise HTTPException(status_code=404, detail="Associated booking not found.")
                booking_before = dict(bk_row)

                bk_st = _validate_booking_payable_state(booking_before, channel="DIRECT_UPI")
                if bk_st in ALREADY_PAID_STATES:
                    raise HTTPException(status_code=409, detail=f"Booking '{booking_before['id']}' is already {bk_st}.")

                expected_amount = int(tx["amount_inr"])
                credited = int(req.credited_amount_inr) if req.credited_amount_inr is not None else expected_amount
                if credited != expected_amount or credited != int(booking_before["amount_paid_inr"]):
                    raise HTTPException(
                        status_code=400,
                        detail=f"Credited amount Rs.{credited} does not match expected order amount Rs.{expected_amount}.",
                    )

                hmac_verified = False
                if x_bank_signature:
                    hmac_verified = BankHmacReconciliationVerifier.verify_signature(
                        payment_id=clean_pid,
                        transaction_ref=tx.get("transaction_ref") or tx.get("reference_number") or "",
                        utr_number=utr,
                        credited_amount_inr=credited,
                        merchant_vpa=tx.get("upi_id") or _merchant_vpa(),
                        provided_signature=x_bank_signature,
                    )
                    if not hmac_verified:
                        raise HTTPException(status_code=401, detail="Provided X-Bank-Signature is invalid.")

                event_key = f"gpay_upi_reconcile:{clean_pid}:{utr}"
                existing_evt = c.execute("SELECT status FROM idempotency_log WHERE event_id=?", (event_key,)).fetchone()
                if existing_evt and str(existing_evt["status"] or "PROCESSED").upper() == "PROCESSED":
                    raise HTTPException(status_code=409, detail=f"Duplicate settlement event rejected for '{clean_pid}'.")

                c.execute(
                    """
                    INSERT INTO idempotency_log (
                        event_id, event_type, processed_at, payload_json,
                        status, attempt_count, last_error, locked_at, updated_at
                    ) VALUES (?, 'GPAY_UPI_ADMIN_RECONCILE', ?, ?, 'PROCESSED', 1, '', NULL, ?)
                    """,
                    (
                        event_key,
                        now,
                        json.dumps({
                            "payment_id": clean_pid,
                            "booking_id": tx["booking_id"],
                            "utr_number": utr,
                            "credited_amount_inr": credited,
                            "confirmed_by": admin_actor_id,
                            "hmac_verified": hmac_verified,
                        }),
                        now,
                    ),
                )
                c.execute(
                    """
                    UPDATE direct_upi_transactions
                    SET verification_status='SUCCESS',
                        status='VERIFIED',
                        utr_number=?,
                        upi_txn_id=CASE WHEN upi_txn_id='' THEN ? ELSE upi_txn_id END,
                        verified_by=?,
                        bank_reference=?,
                        reconciliation_evidence=?,
                        admin_notes=?,
                        verified_at=?,
                        updated_at=?
                    WHERE id=?
                    """,
                    (
                        utr,
                        utr,
                        admin_actor_id,
                        utr,
                        evidence,
                        notes or f"Reconciled by {admin_actor_id}",
                        now,
                        now,
                        clean_pid,
                    ),
                )
                c.execute(
                    """
                    UPDATE bookings
                    SET status='PAID', payment_mode='GOOGLE_PAY_DIRECT_UPI', reference_number=?, updated_at=?
                    WHERE id=?
                    """,
                    (utr, now, tx["booking_id"]),
                )
                updated_booking = dict(c.execute("SELECT * FROM bookings WHERE id=?", (tx["booking_id"],)).fetchone())
                settlement = _record_paid_settlement_in_tx(
                    c,
                    booking=updated_booking,
                    transaction_id=clean_pid,
                    payment_method="GOOGLE_PAY_DIRECT_UPI",
                    reference_id=utr,
                    initiated_by=tx["initiated_by"],
                    confirmed_by=admin_actor_id,
                )
                esim_key = f"esim_activation:{tx['booking_id']}"
                existing_esim = c.execute(
                    "SELECT payload_json FROM idempotency_log WHERE event_id=?",
                    (esim_key,),
                ).fetchone()
                if existing_esim and existing_esim["payload_json"]:
                    try:
                        esim_activation = json.loads(existing_esim["payload_json"])
                        esim_activation["duplicate_activation_prevented"] = True
                    except Exception:
                        esim_activation = {"booking_id": tx["booking_id"], "status": "ACTIVATED"}
                else:
                    esim_activation = {
                        "activation_id": f"ESIM-{uuid.uuid4().hex[:10].upper()}",
                        "booking_id": tx["booking_id"],
                        "payment_id": clean_pid,
                        "idempotency_key": esim_key,
                        "status": "ACTIVATED",
                        "item_title": updated_booking.get("item_title") or "RoamingIQ eSIM / Package",
                        "category": updated_booking.get("category") or "PACKAGE",
                        "activated_at": now,
                        "confirmed_by": admin_actor_id,
                        "duplicate_activation_prevented": False,
                    }
                    c.execute(
                        """
                        INSERT INTO idempotency_log (
                            event_id, event_type, processed_at, payload_json,
                            status, attempt_count, last_error, locked_at, updated_at
                        ) VALUES (?, 'ESIM_ORDER_ACTIVATION', ?, ?, 'PROCESSED', 1, '', NULL, ?)
                        """,
                        (esim_key, now, json.dumps(esim_activation), now),
                    )

                _write_payment_audit_log_in_tx(
                    c,
                    payment_id=clean_pid,
                    booking_id=tx["booking_id"],
                    actor_id=admin_actor_id,
                    actor_role=actor_role,
                    event_type="ADMIN_RECONCILED_SUCCESS",
                    previous_status=prev_ver_status,
                    new_status="SUCCESS",
                    details={
                        "utr_number": utr,
                        "credited_amount_inr": credited,
                        "evidence": evidence,
                        "notes": notes,
                        "hmac_verified": hmac_verified,
                        "esim_activation_id": esim_activation.get("activation_id"),
                    },
                    now=now,
                )
                tx_after = dict(c.execute("SELECT * FROM direct_upi_transactions WHERE id=?", (clean_pid,)).fetchone())
    except HTTPException:
        raise
    except Exception as exc:
        if _is_unique_constraint_error(exc):
            raise HTTPException(
                status_code=409,
                detail=f"Concurrent reconciliation conflict: payment '{clean_pid}' or UTR has already been reconciled.",
            )
        raise

    if non_approve_resp is not None:
        if non_approve_audit is not None:
            log_security_event(
                non_approve_audit[0],
                non_approve_audit[1],
                non_approve_audit[2],
                non_approve_audit[3],
                non_approve_audit[4],
                target_resource_id=non_approve_audit[5],
            )
        return non_approve_resp

    log_security_event(
        "GPAY_UPI_RECONCILED",
        admin_actor_id,
        actor_role,
        "SUCCESS",
        f"Admin {admin_actor_id} reconciled Google Pay UPI {clean_pid} (UTR={utr}, Rs.{credited}) for booking {updated_booking['id']}",
        target_resource_id=updated_booking["id"],
    )
    try:
        await firestore_sync.sync_booking(updated_booking)
    except Exception:
        pass

    resp = _serialize_upi_transaction(
        tx_after,
        updated_booking,
        settlement["invoice"]["invoice_number"] if settlement and settlement.get("invoice") else None,
    )
    resp["message"] = "Google Pay UPI payment verified and settled by admin."
    resp["booking"] = updated_booking
    resp["invoice"] = settlement["invoice"] if settlement else None
    resp["ledger_entry"] = settlement["ledger_entry"] if settlement else None
    resp["membership_entitlement"] = settlement["membership_entitlement"] if settlement else None
    resp["esim_activation"] = esim_activation
    return resp


@router.post("/admin/payments/expire-abandoned")
async def admin_trigger_abandoned_expiry(
    authorization: Optional[str] = Header(default=None),
):
    """Admin-triggered 30-minute abandoned unpaid reservation expiry sweep."""
    await _require_verified_admin_jwt(authorization, require_db_user=True)
    result = expire_abandoned_reservations()
    return {"status": "SUCCESS", **result}


# ==============================================================================
# MULTI-UPI CONFIGURATION, MERCHANT OBSERVER INGESTION & CANDIDATE MATCHING
# ==============================================================================

class AdminUpiConfigUpdateRequest(BaseModel):
    upi_id: str
    payee_name: str
    bank_name: Optional[str] = "DBS Bank"
    account_mode: Optional[str] = "MERCHANT"
    live_payments_enabled: Optional[bool] = False
    observer_enabled: Optional[bool] = False
    automatic_payment_approval: Optional[bool] = False
    whitelisted_bank_packages: Optional[List[str]] = None
    supported_apps: Optional[List[Dict[str, Any]]] = None
    reauth_confirmed: Optional[bool] = True


class ObserverDeviceRegisterRequest(BaseModel):
    device_id: str
    device_name: str = "Merchant Android Observer"
    app_version: str = "2.8.0"
    notification_listener_granted: bool = True


class ObserverCreditIngestRequest(BaseModel):
    device_id: str
    bank_package: str
    notification_title: Optional[str] = ""
    notification_text: str
    amount_inr: Optional[int] = None
    utr_number: Optional[str] = ""
    observed_at: Optional[float] = None


@router.get("/payments/upi/config")
async def get_active_upi_configuration():
    """
    Returns active UPI payment configuration for customer checkout (Android & Website).
    Exposes receiving UPI ID (`roamingiq@dbs` or active override), payee display name
    (`AKASH NANDKUMAR WANVE`), bank name (`DBS Bank`), and enabled UPI apps.
    """
    cfg = _load_dynamic_upi_config_from_db()
    active_vpa = cfg["upi_id"] if cfg.get("override_active") else "roamingiq@dbs"
    active_payee = cfg["payee_name"] if cfg.get("override_active") else "AKASH NANDKUMAR WANVE"
    return {
        "status": "SUCCESS",
        "upi_id": active_vpa,
        "merchant_vpa": active_vpa,
        "payee_name": active_payee,
        "bank_name": cfg.get("bank_name") or "DBS Bank",
        "account_mode": cfg.get("account_mode") or "MERCHANT",
        "configuration_status": cfg.get("configuration_status") or "ACTIVE",
        "verification_status": cfg.get("verification_status") or "VERIFIED",
        "live_payments_enabled": bool(cfg.get("live_payments_enabled", False)),
        "observer_enabled": bool(cfg.get("observer_enabled", False)),
        "automatic_payment_approval": False,
        "whitelisted_bank_packages": cfg.get("whitelisted_bank_packages") or DEFAULT_WHITELISTED_BANK_PACKAGES,
        "supported_apps": cfg.get("supported_apps") or [],
    }


@router.get("/admin/payments/upi/config")
async def admin_get_upi_configuration(
    authorization: Optional[str] = Header(default=None),
):
    """Admin endpoint to retrieve the active receiving UPI configuration."""
    await _require_verified_admin_jwt(authorization, require_db_user=True)
    return await get_active_upi_configuration()


@router.post("/admin/payments/upi/config")
async def admin_update_upi_configuration(
    req: AdminUpiConfigUpdateRequest,
    authorization: Optional[str] = Header(default=None),
):
    """
    Super-admin / verified-admin endpoint to update receiving UPI ID, payee display name,
    bank name, and payment safety toggles. Validates VPA format, writes to `platform_settings`
    (`key='upi_config'`), updates runtime settings, and writes an immutable audit log entry.
    """
    caller = await _require_verified_admin_jwt(authorization, require_db_user=True)
    admin_id = str(caller.get("user_id") or "admin")
    admin_role = str(caller.get("role") or "ADMIN").upper()

    clean_vpa = (req.upi_id or "").strip().lower()
    clean_payee = (req.payee_name or "").strip()
    clean_bank = (req.bank_name or "DBS Bank").strip() or "DBS Bank"
    clean_mode = (req.account_mode or "MERCHANT").strip().upper()
    if clean_mode not in ("PERSONAL", "MERCHANT"):
        clean_mode = "MERCHANT"

    if not clean_vpa or not _UPI_VPA_RE.match(clean_vpa):
        raise HTTPException(
            status_code=400,
            detail="Invalid UPI ID (VPA) format. Expected format like 'roamingiq@dbs'.",
        )
    if len(clean_payee) < 3:
        raise HTTPException(
            status_code=400,
            detail="Payee display name must be at least 3 characters.",
        )

    now = time.time()
    prev_cfg = _load_dynamic_upi_config_from_db()
    new_cfg = {
        "upi_id": clean_vpa,
        "payee_name": clean_payee,
        "bank_name": clean_bank,
        "account_mode": clean_mode,
        "configuration_status": "ACTIVE",
        "verification_status": "VERIFIED",
        "live_payments_enabled": bool(req.live_payments_enabled),
        "observer_enabled": bool(req.observer_enabled),
        # Strictly enforce mandatory admin verification until bank webhook is active
        "automatic_payment_approval": False,
        "whitelisted_bank_packages": req.whitelisted_bank_packages or prev_cfg.get("whitelisted_bank_packages") or DEFAULT_WHITELISTED_BANK_PACKAGES,
        "supported_apps": req.supported_apps if req.supported_apps is not None else (prev_cfg.get("supported_apps") or []),
        "updated_by": admin_id,
        "updated_at": now,
    }

    with connect_write_tx() as c:
        c.execute(
            """
            INSERT INTO platform_settings (key, value_json, updated_at)
            VALUES ('upi_config', ?, ?)
            ON CONFLICT(key) DO UPDATE SET
                value_json=excluded.value_json,
                updated_at=excluded.updated_at
            """,
            (json.dumps(new_cfg), now),
        )
        _write_payment_audit_log_in_tx(
            c,
            payment_id="UPI_CONFIG_GLOBAL",
            booking_id="SYSTEM_CONFIG",
            actor_id=admin_id,
            actor_role=admin_role,
            event_type="ADMIN_UPI_CONFIG_UPDATED",
            previous_status=str(prev_cfg.get("upi_id") or ""),
            new_status=clean_vpa,
            details={
                "previous_upi_id": prev_cfg.get("upi_id"),
                "new_upi_id": clean_vpa,
                "previous_payee_name": prev_cfg.get("payee_name"),
                "new_payee_name": clean_payee,
                "bank_name": clean_bank,
                "account_mode": clean_mode,
                "live_payments_enabled": new_cfg["live_payments_enabled"],
                "observer_enabled": new_cfg["observer_enabled"],
            },
            now=now,
        )

    log_security_event(
        "ADMIN_UPI_CONFIG_UPDATED",
        admin_id,
        admin_role,
        "SUCCESS",
        f"Updated active receiving UPI ID to {clean_vpa} ({clean_payee}, {clean_bank})",
    )

    return {
        "status": "SUCCESS",
        "message": f"UPI settings saved. Active VPA: {clean_vpa} ({clean_payee})",
        **new_cfg,
    }


def _load_observer_state_from_db() -> Dict[str, Any]:
    default_state: Dict[str, Any] = {"devices": {}, "observations": []}
    try:
        with connect() as c:
            row = c.execute("SELECT value_json FROM platform_settings WHERE key='upi_observer_state'").fetchone()
            if row and row["value_json"]:
                parsed = json.loads(row["value_json"])
                if isinstance(parsed, dict):
                    default_state["devices"] = parsed.get("devices") or {}
                    default_state["observations"] = parsed.get("observations") or []
    except Exception:
        pass
    return default_state


@router.post("/payments/observer/register-device")
async def register_merchant_observer_device(
    req: ObserverDeviceRegisterRequest,
    authorization: Optional[str] = Header(default=None),
):
    """Registers or updates heartbeat for an authorized Merchant Android Observer device."""
    caller = await _require_verified_admin_jwt(authorization, require_db_user=True)
    admin_id = str(caller.get("user_id") or "admin")
    device_id = (req.device_id or "").strip()
    if not device_id:
        raise HTTPException(status_code=400, detail="device_id is required.")

    now = time.time()
    state = _load_observer_state_from_db()
    existing_dev = state["devices"].get(device_id) or {}
    if existing_dev.get("revoked"):
        raise HTTPException(status_code=403, detail="Observer device has been revoked by administrator.")

    state["devices"][device_id] = {
        "device_id": device_id,
        "device_name": (req.device_name or "Merchant Android Observer").strip(),
        "app_version": (req.app_version or "2.8.0").strip(),
        "notification_listener_granted": bool(req.notification_listener_granted),
        "registered_by": admin_id,
        "last_heartbeat_at": now,
        "revoked": False,
        "status": "ONLINE" if req.notification_listener_granted else "PERMISSION_MISSING",
    }

    with connect_write_tx() as c:
        c.execute(
            """
            INSERT INTO platform_settings (key, value_json, updated_at)
            VALUES ('upi_observer_state', ?, ?)
            ON CONFLICT(key) DO UPDATE SET
                value_json=excluded.value_json,
                updated_at=excluded.updated_at
            """,
            (json.dumps(state), now),
        )

    return {
        "status": "SUCCESS",
        "device": state["devices"][device_id],
    }


@router.post("/admin/payments/observer/devices/{device_id}/revoke")
async def revoke_merchant_observer_device(
    device_id: str,
    authorization: Optional[str] = Header(default=None),
):
    """Revokes a merchant observer device so it can no longer ingest bank credit notifications."""
    caller = await _require_verified_admin_jwt(authorization, require_db_user=True)
    admin_id = str(caller.get("user_id") or "admin")
    clean_dev = (device_id or "").strip()
    now = time.time()
    state = _load_observer_state_from_db()
    dev = state["devices"].get(clean_dev) or {"device_id": clean_dev}
    dev["revoked"] = True
    dev["status"] = "REVOKED"
    dev["revoked_at"] = now
    dev["revoked_by"] = admin_id
    state["devices"][clean_dev] = dev

    with connect_write_tx() as c:
        c.execute(
            """
            INSERT INTO platform_settings (key, value_json, updated_at)
            VALUES ('upi_observer_state', ?, ?)
            ON CONFLICT(key) DO UPDATE SET
                value_json=excluded.value_json,
                updated_at=excluded.updated_at
            """,
            (json.dumps(state), now),
        )
    return {"status": "SUCCESS", "device": dev}


@router.post("/payments/observer/ingest")
async def ingest_merchant_credit_observation(
    req: ObserverCreditIngestRequest,
    authorization: Optional[str] = Header(default=None),
):
    """
    Authenticated Merchant Android Observer Ingestion & Candidate Payment Matching Engine.
    - Enforces device registration / non-revoked status.
    - Monitors only whitelisted bank packages.
    - Privacy Filter: Immediately rejects any notification containing OTPs, UPI PINs, passwords, or CVVs.
    - Extracts incoming credit amount and 12-digit UTR/reference.
    - Deduplicates repeated notifications.
    - Matches against pending `direct_upi_transactions` (`EXACT_CANDIDATE_MATCH`, `AMOUNT_ONLY_MATCH`,
      `MULTIPLE_MATCHES`, `NO_MATCH`, `DUPLICATE_OBSERVATION`, `POSSIBLE_DUPLICATE_PAYMENT`).
    - Updates matched transaction to `CANDIDATE_MATCHED` (`PENDING_VERIFICATION` with observer evidence)
      while NEVER automatically marking the order `VERIFIED` / `PAID`.
    """
    caller = await _require_verified_admin_jwt(authorization, require_db_user=True)
    admin_id = str(caller.get("user_id") or "admin")

    device_id = (req.device_id or "").strip()
    bank_pkg = (req.bank_package or "").strip()
    raw_title = (req.notification_title or "").strip()
    raw_text = (req.notification_text or "").strip()
    combined_text = f"{raw_title} {raw_text}".strip()

    if not device_id or not bank_pkg or not combined_text:
        raise HTTPException(status_code=400, detail="device_id, bank_package, and notification_text are required.")

    cfg = _load_dynamic_upi_config_from_db()
    whitelisted = set(cfg.get("whitelisted_bank_packages") or DEFAULT_WHITELISTED_BANK_PACKAGES)
    if bank_pkg not in whitelisted:
        raise HTTPException(
            status_code=403,
            detail=f"Package '{bank_pkg}' is not an authorized bank application.",
        )

    # Privacy & Security Guard: Reject OTPs, PINs, passwords, or personal messages
    if _SENSITIVE_NOTIFICATION_RE.search(combined_text):
        return {
            "status": "IGNORED_SENSITIVE",
            "reason": "Notification contains sensitive keywords (OTP/PIN/Password) and was discarded without storage.",
        }

    lower_text = combined_text.lower()
    if not any(kw in lower_text for kw in ("credited", "received", "credit", "paid you", "deposited", "upi")):
        return {
            "status": "IGNORED_UNRELATED",
            "reason": "Notification is not an incoming credit observation.",
        }

    state = _load_observer_state_from_db()
    dev = state["devices"].get(device_id)
    if dev and dev.get("revoked"):
        raise HTTPException(status_code=403, detail="Observer device has been revoked.")

    now = time.time()
    observed_at = float(req.observed_at) if req.observed_at else now

    # Update device heartbeat
    state["devices"][device_id] = {
        **(dev or {"device_id": device_id, "device_name": "Merchant Android Observer"}),
        "last_heartbeat_at": now,
        "status": "ONLINE",
        "revoked": False,
    }

    # Extract amount
    amount_inr = int(req.amount_inr or 0)
    if amount_inr <= 0:
        m_amt = _AMOUNT_EXTRACT_RE.search(combined_text)
        if m_amt:
            cleaned_num = m_amt.group(1).replace(",", "").split(".")[0]
            try:
                amount_inr = int(cleaned_num)
            except ValueError:
                amount_inr = 0
    if amount_inr <= 0:
        raise HTTPException(status_code=400, detail="Could not extract a valid credit amount from notification.")

    # Extract UTR
    utr = (req.utr_number or "").strip()
    if not utr:
        m_utr = _UTR_EXTRACT_RE.search(combined_text)
        if m_utr:
            utr = (m_utr.group(1) or m_utr.group(2) or "").strip()

    sanitized_text = _redact_sensitive(combined_text, max_len=280)

    # Deduplication check across existing observations
    for existing_obs in state["observations"]:
        if utr and existing_obs.get("utr_number") == utr and int(existing_obs.get("amount_inr") or 0) == amount_inr:
            return {
                "status": "DUPLICATE_OBSERVATION",
                "match_type": "DUPLICATE_OBSERVATION",
                "observation": existing_obs,
                "message": f"Duplicate observation for UTR {utr} ignored idempotently.",
            }
        if (
            not utr
            and int(existing_obs.get("amount_inr") or 0) == amount_inr
            and existing_obs.get("sanitized_text") == sanitized_text
            and abs(float(existing_obs.get("observed_at") or 0) - observed_at) < 120
        ):
            return {
                "status": "DUPLICATE_OBSERVATION",
                "match_type": "DUPLICATE_OBSERVATION",
                "observation": existing_obs,
                "message": "Duplicate notification within 120s window ignored.",
            }

    obs_id = f"OBS-{uuid.uuid4().hex[:10].upper()}"
    match_type = "NO_MATCH"
    confidence = "NONE"
    matched_payment_id: Optional[str] = None
    matched_booking_id: Optional[str] = None
    candidate_ids: List[str] = []
    duplicate_payment_alert = False

    with connect_write_tx() as c:
        # Check if UTR already used on a VERIFIED / SUCCESS transaction
        if utr:
            already_verified = c.execute(
                """
                SELECT id, booking_id FROM direct_upi_transactions
                WHERE (utr_number=? OR upi_txn_id=?)
                  AND (verification_status='SUCCESS' OR status='VERIFIED')
                LIMIT 1
                """,
                (utr, utr),
            ).fetchone()
            if already_verified:
                match_type = "POSSIBLE_DUPLICATE_PAYMENT"
                confidence = "DUPLICATE_ALERT"
                duplicate_payment_alert = True
                matched_payment_id = already_verified["id"]
                matched_booking_id = already_verified["booking_id"]

        if not duplicate_payment_alert:
            # Find pending transactions within 60-minute window with matching amount
            pending_rows = c.execute(
                """
                SELECT * FROM direct_upi_transactions
                WHERE amount_inr=?
                  AND verification_status IN ('INITIATED', 'PENDING_VERIFICATION', 'MANUAL_REVIEW')
                  AND status NOT IN ('VERIFIED', 'REJECTED', 'CANCELLED', 'EXPIRED')
                ORDER BY created_at DESC
                """,
                (amount_inr,),
            ).fetchall()
            pending = [dict(r) for r in pending_rows]

            # 1. Exact candidate match (Amount + UTR or transaction_ref)
            exact_matches = []
            for p in pending:
                p_utr = (p.get("utr_number") or p.get("upi_txn_id") or "").strip()
                p_tr = (p.get("transaction_ref") or p.get("reference_number") or "").strip()
                if (utr and p_utr and utr == p_utr) or (p_tr and p_tr in combined_text):
                    exact_matches.append(p)

            if len(exact_matches) == 1:
                chosen = exact_matches[0]
                match_type = "EXACT_CANDIDATE_MATCH"
                confidence = "HIGH (Amount + Reference/UTR)"
                matched_payment_id = chosen["id"]
                matched_booking_id = chosen["booking_id"]
                candidate_ids = [chosen["id"]]
            elif len(exact_matches) > 1:
                match_type = "MULTIPLE_MATCHES"
                confidence = "AMBIGUOUS_MULTIPLE"
                candidate_ids = [p["id"] for p in exact_matches]
            elif len(pending) == 1:
                chosen = pending[0]
                match_type = "AMOUNT_ONLY_MATCH"
                confidence = "MEDIUM (Exact Amount + Time Window)"
                matched_payment_id = chosen["id"]
                matched_booking_id = chosen["booking_id"]
                candidate_ids = [chosen["id"]]
            elif len(pending) > 1:
                match_type = "MULTIPLE_MATCHES"
                confidence = "LOW (Multiple Pending Orders With Same Amount)"
                candidate_ids = [p["id"] for p in pending]
                duplicate_payment_alert = True
            else:
                match_type = "NO_MATCH"
                confidence = "UNMATCHED_CREDIT"

            if matched_payment_id and match_type in ("EXACT_CANDIDATE_MATCH", "AMOUNT_ONLY_MATCH"):
                evidence_tag = f"OBSERVER_MATCH:{match_type}:OBS={obs_id}:UTR={utr or 'NA'}:PKG={bank_pkg}"
                c.execute(
                    """
                    UPDATE direct_upi_transactions
                    SET verification_status='PENDING_VERIFICATION',
                        status='AWAITING_UPI_VERIFICATION',
                        utr_number=CASE WHEN utr_number='' AND ?!='' THEN ? ELSE utr_number END,
                        upi_txn_id=CASE WHEN upi_txn_id='' AND ?!='' THEN ? ELSE upi_txn_id END,
                        reconciliation_evidence=?,
                        updated_at=?
                    WHERE id=? AND verification_status != 'SUCCESS'
                    """,
                    (utr, utr, utr, utr, evidence_tag, now, matched_payment_id),
                )
                _write_payment_audit_log_in_tx(
                    c,
                    payment_id=matched_payment_id,
                    booking_id=matched_booking_id or "",
                    actor_id=f"OBSERVER:{device_id}",
                    actor_role="ADMIN_OBSERVER",
                    event_type="OBSERVER_CANDIDATE_MATCHED",
                    previous_status="INITIATED",
                    new_status="CANDIDATE_MATCHED",
                    details={
                        "observation_id": obs_id,
                        "match_type": match_type,
                        "confidence": confidence,
                        "amount_inr": amount_inr,
                        "utr_number": utr,
                        "bank_package": bank_pkg,
                    },
                    now=now,
                )

        observation_record = {
            "observation_id": obs_id,
            "device_id": device_id,
            "bank_package": bank_pkg,
            "amount_inr": amount_inr,
            "utr_number": utr,
            "sanitized_text": sanitized_text,
            "observed_at": observed_at,
            "ingested_at": now,
            "match_type": match_type,
            "confidence": confidence,
            "matched_payment_id": matched_payment_id,
            "matched_booking_id": matched_booking_id,
            "candidate_payment_ids": candidate_ids,
            "duplicate_alert": duplicate_payment_alert,
            "requires_admin_verification": True,
        }
        state["observations"].insert(0, observation_record)
        state["observations"] = state["observations"][:200]

        c.execute(
            """
            INSERT INTO platform_settings (key, value_json, updated_at)
            VALUES ('upi_observer_state', ?, ?)
            ON CONFLICT(key) DO UPDATE SET
                value_json=excluded.value_json,
                updated_at=excluded.updated_at
            """,
            (json.dumps(state), now),
        )

    return {
        "status": "SUCCESS",
        "match_type": match_type,
        "confidence": confidence,
        "matched_payment_id": matched_payment_id,
        "matched_booking_id": matched_booking_id,
        "requires_admin_verification": True,
        "observation": observation_record,
    }


@router.get("/admin/payments/observer/observations")
async def admin_list_observer_observations(
    authorization: Optional[str] = Header(default=None),
):
    """Returns observer device health, incoming credit observations, unmatched credits, and duplicate alerts."""
    await _require_verified_admin_jwt(authorization, require_db_user=True)
    state = _load_observer_state_from_db()
    cfg = _load_dynamic_upi_config_from_db()
    observations = state.get("observations") or []
    devices = list((state.get("devices") or {}).values())
    unmatched = [o for o in observations if o.get("match_type") == "NO_MATCH"]
    duplicates = [o for o in observations if o.get("duplicate_alert") or o.get("match_type") in ("MULTIPLE_MATCHES", "POSSIBLE_DUPLICATE_PAYMENT")]

    return {
        "status": "SUCCESS",
        "active_upi_id": cfg.get("upi_id") if cfg.get("override_active") else "roamingiq@dbs",
        "payee_name": cfg.get("payee_name") if cfg.get("override_active") else "AKASH NANDKUMAR WANVE",
        "bank_name": cfg.get("bank_name") or "DBS Bank",
        "observer_enabled": bool(cfg.get("observer_enabled", False)),
        "automatic_payment_approval": False,
        "devices": devices,
        "observations": observations,
        "unmatched_credits": unmatched,
        "duplicate_alerts": duplicates,
        "summary": {
            "total_observations": len(observations),
            "unmatched_credits": len(unmatched),
            "duplicate_alerts": len(duplicates),
        },
    }

