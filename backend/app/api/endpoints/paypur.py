import asyncio
import hashlib
import hmac
import html
import ipaddress
import json
import logging
import time
import urllib.parse
import urllib.request
import uuid
from typing import Any, Dict, List, Optional

try:
    from fastapi import APIRouter, Body, Depends, Header, Query, Request
    from fastapi.responses import HTMLResponse
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    class Request: pass
    class HTMLResponse:
        def __init__(self, content, status_code=200, headers=None, media_type="text/html", **kwargs):
            self.body = content.encode("utf-8") if isinstance(content, str) else bytes(content)
            self.status_code = status_code
            self.headers = headers or {}
            self.media_type = media_type
    def Header(default=None): return default
    def Body(default=None): return default
    def Depends(dependency=None): return dependency
    def Query(default=None, **kwargs): return default

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__

from ...core.auth import (
    HTTPException,
    check_owner_or_admin,
    get_current_user,
    log_security_event,
    require_admin_key,
)
from ...core.config import settings
from ...core.db import connect, connect_write_tx, lock_row_clause
from .bookings import (
    EXPIRABLE_PACKAGE_BOOKING_STATES,
    _release_package_departure_inventory,
    expire_stale_package_reservations_once,
)
from .payments import (
    MEMBERSHIP_PLANS as DEFAULT_MEMBERSHIP_PLANS,
    TERMINAL_NON_PAYABLE_STATES as NON_PAYABLE_BOOKING_STATUSES,
    WEBHOOK_STATUS_FAILED,
    WEBHOOK_STATUS_PROCESSED,
    WEBHOOK_STATUS_PROCESSING,
    WEBHOOK_STATUS_RECEIVED,
    _record_paid_settlement_in_tx,
    _require_verified_admin_jwt,
)

logger = logging.getLogger(__name__)

router = APIRouter(tags=["PayPur UPI Gateway"])

MEMBERSHIP_PLANS: Dict[str, Dict[str, Any]] = {
    plan_id: {"price_inr": int(plan["price_inr"]), "title": str(plan["title"])}
    for plan_id, plan in DEFAULT_MEMBERSHIP_PLANS.items()
}


def calculate_paypur_request_signature(order_id: str, amount_str: str, surl: str, furl: str, secret: str) -> str:
    """
    PayPur request signature: HMAC_SHA256(order_id|amount|surl|furl, signing_secret)
    """
    message = f"{order_id}|{amount_str}|{surl}|{furl}"
    return hmac.new(secret.encode("utf-8"), message.encode("utf-8"), hashlib.sha256).hexdigest()


def calculate_paypur_callback_signature(txn_id: str, order_id: str, status: str, amount_str: str, secret: str) -> str:
    """
    PayPur callback signature: HMAC_SHA256(txn_id|order_id|status|amount, signing_secret)
    """
    message = f"{txn_id}|{order_id}|{status}|{amount_str}"
    return hmac.new(secret.encode("utf-8"), message.encode("utf-8"), hashlib.sha256).hexdigest()


def _get_active_gateway_settings() -> Dict[str, Any]:
    with connect() as c:
        row = c.execute("SELECT * FROM payment_gateway_settings WHERE id='global_gateway_config'").fetchone()
        if row:
            d = dict(row)
            d["payu_enabled"] = 0
            d["api_key_configured"] = bool(settings.PAYPUR_API_KEY)
            d["signing_secret_configured"] = bool(settings.PAYPUR_SIGNING_SECRET)
            return d

        now = time.time()
        c.execute(
            """
            INSERT OR IGNORE INTO payment_gateway_settings (
                id, primary_gateway, payu_enabled, payu_env, direct_upi_fallback_enabled,
                merchant_key_configured, merchant_salt_configured, updated_by, updated_at
            ) VALUES ('global_gateway_config', 'PAYPUR', 0, 'TEST', 0, 0, 0, 'SYSTEM', ?)
            """,
            (now,),
        )
        return {
            "id": "global_gateway_config",
            "primary_gateway": "PAYPUR",
            "payu_enabled": 0,
            "payu_env": "TEST",
            "direct_upi_fallback_enabled": 0,
            "api_key_configured": bool(settings.PAYPUR_API_KEY),
            "signing_secret_configured": bool(settings.PAYPUR_SIGNING_SECRET),
            "updated_by": "SYSTEM",
            "updated_at": now,
        }


def _effective_paypur_config() -> Dict[str, Any]:
    """Returns persisted admin overrides, falling back to environment defaults until configured."""
    cfg = _get_active_gateway_settings()
    enabled_value = cfg.get("paypur_enabled")
    base_url_value = cfg.get("paypur_base_url")
    return {
        "paypur_enabled": bool(settings.PAYPUR_ENABLED if enabled_value is None else enabled_value),
        "paypur_base_url": str(base_url_value or settings.PAYPUR_BASE_URL or "https://upi.paypur.in").rstrip("/"),
    }


def _validate_paypur_base_url(raw_url: str) -> str:
    """Validates PayPur base URL to enforce HTTPS and block SSRF targets."""
    cleaned = (raw_url or "").strip().rstrip("/")
    parsed = urllib.parse.urlparse(cleaned)
    if parsed.scheme != "https" or not parsed.hostname:
        raise HTTPException(status_code=400, detail="PayPur base URL must be a valid https:// URL.")
    host = parsed.hostname.strip().lower()
    if host in ("localhost", "127.0.0.1", "::1", "0.0.0.0", "169.254.169.254") or host.endswith(".local") or host.endswith(".internal"):
        raise HTTPException(status_code=400, detail="PayPur base URL cannot target loopback or internal addresses.")
    try:
        ip_obj = ipaddress.ip_address(host)
        if ip_obj.is_private or ip_obj.is_loopback or ip_obj.is_link_local or ip_obj.is_reserved or ip_obj.is_multicast:
            raise HTTPException(status_code=400, detail="PayPur base URL cannot target private or link-local IP addresses.")
    except ValueError:
        pass
    return cleaned


def _sanitize_paypur_tx_for_api(tx: Dict[str, Any]) -> Dict[str, Any]:
    """Strips backend-only cancellation tokens before returning PayPur transactions to any API caller."""
    sanitized = dict(tx)
    sanitized.pop("cancel_token", None)
    raw_resp = sanitized.get("response_json")
    if isinstance(raw_resp, str) and raw_resp.strip():
        try:
            parsed = json.loads(raw_resp)
            if isinstance(parsed, dict):
                parsed.pop("token", None)
                parsed.pop("cancel_token", None)
                sanitized["response_json"] = json.dumps(parsed)
        except Exception:
            pass
    return sanitized


def _merchant_status_matches_tx(status_res: Dict[str, Any], tx: Dict[str, Any], expected_txn_id: Optional[str] = None) -> tuple[bool, str]:
    """
    Validates authenticated PayPur merchant-status payload against local transaction record.
    Checks ok=True, status='paid', matching order_id (if supplied), and matching amount (if supplied).
    """
    if status_res.get("ok") is not True:
        return False, "Merchant status API returned ok=false or was unreachable."
    m_status = str(status_res.get("status") or "").strip().lower()
    if m_status != "paid":
        return False, f"Merchant status API reported non-paid status '{m_status or 'unknown'}'."

    m_order_id = str(status_res.get("order_id") or "").strip()
    if m_order_id and m_order_id != str(tx.get("order_id") or "").strip():
        return False, f"Merchant status order_id mismatch: expected '{tx.get('order_id')}', got '{m_order_id}'."

    m_txn_id = str(status_res.get("txn_id") or "").strip()
    expected_txn = str(expected_txn_id or tx.get("txn_id") or "").strip()
    if m_txn_id and expected_txn and m_txn_id != expected_txn:
        return False, f"Merchant status txn_id mismatch: expected '{expected_txn}', got '{m_txn_id}'."

    m_amount = status_res.get("amount")
    if m_amount is not None and str(m_amount).strip() != "":
        try:
            if abs(float(m_amount) - float(tx.get("amount_inr") or 0.0)) > 0.01:
                return False, f"Merchant status amount mismatch: expected {tx.get('amount_inr')}, got {m_amount}."
        except Exception:
            return False, "Merchant status returned unparseable amount."

    return True, "VERIFIED"


def _merchant_terminal_status_matches_tx(status_res: Dict[str, Any], tx: Dict[str, Any]) -> bool:
    """Validates identity and amount for authenticated non-paid terminal statuses."""
    if status_res.get("ok") is not True:
        return False
    expected_order = str(tx.get("order_id") or "").strip()
    returned_order = str(status_res.get("order_id") or "").strip()
    if returned_order and returned_order != expected_order:
        return False
    returned_txn = str(status_res.get("txn_id") or "").strip()
    existing_txn = str(tx.get("txn_id") or "").strip()
    if returned_txn and existing_txn and returned_txn != existing_txn:
        return False
    returned_amount = status_res.get("amount")
    if returned_amount not in (None, ""):
        try:
            if abs(float(returned_amount) - float(tx.get("amount_inr") or 0.0)) > 0.01:
                return False
        except (TypeError, ValueError):
            return False
    return True


def _verify_paypur_merchant_status(txn_id: str, api_key: str, base_url: str) -> Dict[str, Any]:
    """
    Calls PayPur authenticated merchant status endpoint:
    GET /api/merchant/status?txn_id=... with header X-PAYPUR-KEY
    """
    url = f"{base_url.rstrip('/')}/api/merchant/status?txn_id={urllib.parse.quote(txn_id)}"
    req = urllib.request.Request(
        url,
        headers={"X-PAYPUR-KEY": api_key},
        method="GET",
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            return data
    except Exception as exc:
        logger.warning(f"PayPur merchant status API request failed for txn_id={txn_id}: {exc}")
        return {"ok": False, "error": str(exc)}


class PayPurInitiateRequest(BaseModel):
    booking_id: str
    amount_inr: Optional[float] = None
    item_title: Optional[str] = None
    category: Optional[str] = None
    plan_id: Optional[str] = None
    firstname: Optional[str] = None
    email: Optional[str] = None
    phone: Optional[str] = None


@router.get("/payments/paypur/availability")
async def get_public_paypur_availability():
    """Expose gateway availability only; never return merchant credentials."""
    effective = _effective_paypur_config()
    configured = bool(settings.PAYPUR_API_KEY and settings.PAYPUR_SIGNING_SECRET)
    enabled = bool(effective["paypur_enabled"] and configured)
    return {
        "gateway": "PAYPUR",
        "available": enabled,
        "checkout_enabled": enabled,
        "reason": "" if enabled else "PayPur is not enabled or merchant credentials are not configured.",
    }


@router.post("/payments/paypur/initiate")
async def initiate_paypur_payment(
    request: Request,
    body: PayPurInitiateRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Initiates a PayPur UPI payment session server-side.
    Validates backend credentials, booking ownership, and authoritative pricing,
    generates HMAC-SHA256 signature, and calls PayPur POST /api/merchant/init.
    """
    effective_gateway = _effective_paypur_config()
    if not effective_gateway["paypur_enabled"]:
        raise HTTPException(
            status_code=503,
            detail="PayPur payment gateway is currently disabled (PAYPUR_ENABLED=false) pending merchant verification.",
        )

    api_key = settings.PAYPUR_API_KEY
    signing_secret = settings.PAYPUR_SIGNING_SECRET
    if not api_key or not signing_secret:
        raise HTTPException(
            status_code=503,
            detail="PayPur gateway credentials are not configured on the backend. PAYPUR_API_KEY and PAYPUR_SIGNING_SECRET must be supplied."
        )

    user_id = current_user.get("user_id") or current_user.get("id") or current_user.get("sub") or "usr_unknown"
    caller_role = str(current_user.get("role") or "CUSTOMER").strip().upper()
    if caller_role == "DEMO_EXPLORER" or str(user_id).lower() in ("demo_explorer", "demo_customer_999"):
        raise HTTPException(status_code=403, detail="Demo Mode: Live PayPur payments are disabled.")

    user_email = current_user.get("email") or body.email or "traveler@roamingiq.in"
    user_name = current_user.get("full_name") or current_user.get("name") or body.firstname or "Traveler"

    booking_id = body.booking_id.strip()
    if not booking_id:
        raise HTTPException(status_code=400, detail="booking_id is required.")
    if booking_id.upper().startswith("DEMO-"):
        raise HTTPException(status_code=403, detail="Demo bookings cannot initiate live PayPur payments.")

    authoritative_amount: float = 0.0
    category = (body.category or "").strip().upper()
    item_title = (body.item_title or "RoamingIQ Booking").strip()
    expired_inventory_reservation = False

    with connect() as c:
        bk = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()
        if bk:
            bk_dict = dict(bk)
            if bk_dict.get("user_id") and bk_dict.get("user_id") != user_id and caller_role not in ("ADMIN", "SUPERADMIN"):
                raise HTTPException(status_code=403, detail="Unauthorized access to booking.")

            bk_status = str(bk_dict.get("status") or "").strip().upper()
            reservation_expiry = bk_dict.get("reservation_expires_at")
            if (
                str(bk_dict.get("category") or "").upper() in ("PACKAGE", "ACTIVITY")
                and bk_status in EXPIRABLE_PACKAGE_BOOKING_STATES
                and reservation_expiry is not None
                and float(reservation_expiry) <= time.time()
            ):
                expired_inventory_reservation = True
            if expired_inventory_reservation:
                # Exit the read connection before the expiry helper opens its write transaction.
                pass
            elif bk_status in NON_PAYABLE_BOOKING_STATUSES:
                raise HTTPException(
                    status_code=409,
                    detail=f"Booking '{booking_id}' has status '{bk_status}' and cannot accept payment.",
                )
            if bk_status in ("PAID", "CONFIRMED"):
                raise HTTPException(
                    status_code=409,
                    detail=f"Booking '{booking_id}' is already settled with status '{bk_status}'.",
                )

            base_amt = float(bk_dict.get("amount_paid_inr") or 0.0)
            category = (bk_dict.get("category") or category).upper()
            item_title = bk_dict.get("item_title") or item_title

            if category == "PACKAGE" and bk_dict.get("item_id"):
                pkg_row = c.execute(
                    "SELECT price_inr, discounted_price_inr FROM packages WHERE id=?",
                    (bk_dict["item_id"],),
                ).fetchone()
                if pkg_row:
                    p = dict(pkg_row)
                    unit_net = float(p.get("discounted_price_inr") or p.get("price_inr") or 6375)
                    pax = max(1, bk_dict.get("passenger_count") or 1)
                    authoritative_amount = unit_net * pax
                else:
                    authoritative_amount = base_amt
            elif category == "MEMBERSHIP" and (body.plan_id or bk_dict.get("sub_item_id") or bk_dict.get("item_id")):
                pid = body.plan_id or bk_dict.get("sub_item_id") or bk_dict.get("item_id")
                plan_row = c.execute(
                    "SELECT price_inr, title, is_active FROM membership_plans WHERE plan_id=?",
                    (pid,),
                ).fetchone()
                if plan_row:
                    plan_data = dict(plan_row)
                    if not bool(plan_data.get("is_active", 1)):
                        raise HTTPException(status_code=404, detail="Membership plan not found or inactive.")
                    authoritative_amount = float(plan_data.get("price_inr") or 0)
                    item_title = plan_data.get("title") or item_title
                else:
                    plan = MEMBERSHIP_PLANS.get(pid)
                    if plan:
                        authoritative_amount = float(plan["price_inr"])
                        item_title = plan["title"]
                    else:
                        authoritative_amount = base_amt
            else:
                authoritative_amount = base_amt
        else:
            if category == "MEMBERSHIP" and body.plan_id:
                plan_row = c.execute("SELECT price_inr, title FROM membership_plans WHERE plan_id=?", (body.plan_id,)).fetchone()
                if plan_row:
                    authoritative_amount = float(plan_row["price_inr"])
                    item_title = plan_row["title"] or item_title
                elif body.plan_id in MEMBERSHIP_PLANS:
                    authoritative_amount = float(MEMBERSHIP_PLANS[body.plan_id]["price_inr"])
                    item_title = MEMBERSHIP_PLANS[body.plan_id]["title"]
                else:
                    raise HTTPException(status_code=404, detail="Booking or membership plan not found.")
            else:
                raise HTTPException(status_code=404, detail=f"Booking '{booking_id}' not found.")

    if expired_inventory_reservation:
        expire_stale_package_reservations_once(now=time.time())
        raise HTTPException(
            status_code=409,
            detail=f"Booking '{booking_id}' inventory reservation has expired. Please select an available date again.",
        )

    if authoritative_amount <= 0:
        raise HTTPException(status_code=400, detail="Invalid payable amount for booking.")

    amount_str = f"{authoritative_amount:.2f}"
    order_id = f"pp_ord_{uuid.uuid4().hex[:16]}"
    now = time.time()

    base_url = effective_gateway["paypur_base_url"]

    host_base = str(request.base_url).rstrip("/")
    surl = settings.PAYPUR_SUCCESS_URL or f"{host_base}/api/v1/payments/paypur/callback"
    furl = settings.PAYPUR_FAILURE_URL or f"{host_base}/api/v1/payments/paypur/callback"

    signature = calculate_paypur_request_signature(order_id, amount_str, surl, furl, signing_secret)

    payload = {
        "order_id": order_id,
        "amount": amount_str,
        "surl": surl,
        "furl": furl,
        "productinfo": item_title[:100],
        "firstname": (user_name.split()[0] if user_name else "Traveler")[:60],
        "email": user_email[:100],
        "phone": (body.phone or current_user.get("phone") or "9876543210")[:20],
        "signature": signature,
    }

    # Strict PayPur API Call POST /api/merchant/init (No simulated fallback)
    try:
        init_url = f"{base_url.rstrip('/')}/api/merchant/init"
        req_data = json.dumps(payload).encode("utf-8")
        req = urllib.request.Request(
            init_url,
            data=req_data,
            headers={
                "X-PAYPUR-KEY": api_key,
                "Content-Type": "application/json",
            },
            method="POST",
        )
        with urllib.request.urlopen(req, timeout=15) as resp:
            resp_body = resp.read().decode("utf-8")
            init_response_json = json.loads(resp_body)
            pay_url = init_response_json.get("pay_url", "")
            cancel_token = init_response_json.get("token", init_response_json.get("cancel_token", ""))
    except Exception as exc:
        logger.error(f"PayPur API init call failed for order_id={order_id}: {exc}")
        raise HTTPException(status_code=502, detail="PayPur payment gateway initiation failed: provider connection error or invalid API key.")

    if not pay_url:
        raise HTTPException(status_code=502, detail="Failed to obtain pay_url from PayPur payment gateway.")

    with connect_write_tx() as c:
        row_id = f"pp_tx_{uuid.uuid4().hex[:12]}"
        c.execute(
            """
            INSERT INTO paypur_transactions (
                id, order_id, booking_id, user_id, amount_inr, currency,
                product_info, firstname, email, phone, pay_url, cancel_token,
                status, verification_status, response_json, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, 'INR', ?, ?, ?, ?, ?, ?, 'INITIATED', 'PENDING_VERIFICATION', ?, ?, ?)
            """,
            (
                row_id,
                order_id,
                booking_id,
                user_id,
                authoritative_amount,
                item_title,
                payload["firstname"],
                payload["email"],
                payload["phone"],
                pay_url,
                cancel_token,
                json.dumps(init_response_json),
                now,
                now,
            ),
        )
        c.execute(
            """
            INSERT OR REPLACE INTO payment_orders (
                order_id, booking_id, user_id, gateway, amount_inr, amount_paise,
                currency, status, mode, created_at, paypur_order_id
            ) VALUES (?, ?, ?, 'PAYPUR', ?, ?, 'INR', 'CREATED', 'PROD', ?, ?)
            """,
            (
                f"ord_{order_id}",
                booking_id,
                user_id,
                int(authoritative_amount),
                int(authoritative_amount * 100),
                now,
                order_id,
            ),
        )

    log_security_event(
        "PAYPUR_ORDER_INITIATED",
        user_id,
        "CUSTOMER",
        "SUCCESS",
        f"PayPur order initiated order_id={order_id} amount={amount_str} booking={booking_id}",
        target_resource_id=order_id,
    )

    return {
        "status": "SUCCESS",
        "order_id": order_id,
        "booking_id": booking_id,
        "pay_url": pay_url,
        "amount": amount_str,
        "amount_inr": int(round(authoritative_amount)),
        "gateway": "PAYPUR",
    }


@router.get("/payments/paypur/status/{txn_id}")
async def get_public_paypur_status(
    txn_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Public payment status endpoint for client UI polling.
    Enforces owner/admin authorization; never solely trusted for marking booking paid.
    """
    with connect() as c:
        row = c.execute("SELECT * FROM paypur_transactions WHERE txn_id=? OR order_id=?", (txn_id, txn_id)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Transaction not found.")
        tx = dict(row)

    check_owner_or_admin(tx.get("user_id") or "", current_user)

    return {
        "status": tx.get("status"),
        "verification_status": tx.get("verification_status"),
        "order_id": tx.get("order_id"),
        "txn_id": tx.get("txn_id"),
        "booking_id": tx.get("booking_id"),
        "amount_inr": tx.get("amount_inr"),
    }


def _settle_paypur_transaction_atomically(
    order_id: str,
    txn_id: str,
    *,
    source: str,
    confirmed_by: str,
    callback_data: Optional[Dict[str, Any]] = None,
    idempotency_event_id: Optional[str] = None,
) -> Dict[str, Any]:
    """
    Single unified atomic settlement service for PayPur transactions.
    Shared by:
      1. PayPur POST / GET callback handlers (_process_paypur_settlement)
      2. Admin CMS manual reconciliation (admin_reconcile_paypur_transaction)
      3. Scheduled background reconciliation worker (reconcile_pending_paypur_transactions_once)

    Enforces:
      - Row-level locking (SELECT ... FOR UPDATE on PostgreSQL, BEGIN IMMEDIATE on SQLite)
        on paypur_transactions and bookings.
      - Strict idempotency (duplicate settlements return duplicate_prevented=True with zero extra ledger/invoice rows).
      - Cross-order / cross-booking txn_id replay protection.
      - Strict booking state transitions (rejects CANCELLED, REFUNDED, REFUND_PENDING, REJECTED, PAYMENT_REJECTED).
      - Atomic update of paypur_transactions, bookings, payment_orders, invoices, financial_ledger,
        membership_entitlements, user_unlocks, and idempotency_log in a single DB transaction.
    """
    now = time.time()
    post_commit_audits: List[tuple] = []

    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)
        tx_row = c.execute(
            f"SELECT * FROM paypur_transactions WHERE order_id=?{row_lock}",
            (order_id,),
        ).fetchone()
        if not tx_row:
            if idempotency_event_id:
                c.execute(
                    """
                    UPDATE idempotency_log
                    SET status=?, last_error=?, locked_at=NULL, updated_at=?
                    WHERE event_id=? AND status != ?
                    """,
                    (WEBHOOK_STATUS_FAILED, "Transaction order_id not found", now, idempotency_event_id, WEBHOOK_STATUS_PROCESSED),
                )
            return {
                "status": "FAILED",
                "reason": "Transaction order_id not found in RoamingIQ database.",
                "order_id": order_id,
            }

        tx = dict(tx_row)
        booking_id = tx.get("booking_id") or ""
        resolved_txn_id = (txn_id or tx.get("txn_id") or "").strip() or f"txn_{uuid.uuid4().hex[:12]}"

        # 1. Idempotency check under row lock
        if tx.get("verification_status") == "VERIFIED" and tx.get("status") == "SUCCESS":
            if idempotency_event_id:
                c.execute(
                    """
                    UPDATE idempotency_log
                    SET status=?, processed_at=?, updated_at=?, locked_at=NULL, last_error=''
                    WHERE event_id=?
                    """,
                    (WEBHOOK_STATUS_PROCESSED, now, now, idempotency_event_id),
                )
            return {
                "status": "SUCCESS",
                "processing_state": WEBHOOK_STATUS_PROCESSED,
                "order_id": order_id,
                "booking_id": booking_id,
                "txn_id": tx.get("txn_id") or resolved_txn_id,
                "booking_status": "CONFIRMED",
                "idempotent": True,
                "duplicate_prevented": True,
                "duplicate_skipped": True,
            }

        # 2. Cross-order / cross-booking txn_id replay protection
        if txn_id:
            replay_row = c.execute(
                """
                SELECT order_id, booking_id FROM paypur_transactions
                WHERE txn_id=? AND order_id != ? AND status='SUCCESS'
                LIMIT 1
                """,
                (txn_id, order_id),
            ).fetchone()
            if replay_row:
                replay_msg = (
                    f"PayPur txn_id '{txn_id}' already settled for order '{replay_row['order_id']}' "
                    f"(booking '{replay_row['booking_id']}'). Replay on '{order_id}' rejected."
                )
                c.execute(
                    """
                    UPDATE paypur_transactions
                    SET status='FAILED', verification_status='REPLAY_REJECTED', updated_at=?
                    WHERE order_id=?
                    """,
                    (now, order_id),
                )
                if idempotency_event_id:
                    c.execute(
                        """
                        UPDATE idempotency_log
                        SET status=?, last_error=?, locked_at=NULL, updated_at=?
                        WHERE event_id=? AND status != ?
                        """,
                        (WEBHOOK_STATUS_FAILED, replay_msg[:500], now, idempotency_event_id, WEBHOOK_STATUS_PROCESSED),
                    )
                post_commit_audits.append(
                    ("PAYPUR_TXN_REPLAY_REJECTED", tx.get("user_id"), "SYSTEM", "REJECTED", replay_msg, order_id)
                )
                res_replay = {
                    "status": "REPLAY_REJECTED",
                    "reason": replay_msg,
                    "order_id": order_id,
                    "booking_id": booking_id,
                }
                # Audits logged after exiting write transaction below
                replay_out = res_replay
            else:
                replay_out = None
        else:
            replay_out = None

        if replay_out is not None:
            result = replay_out
        else:
            # 3. Lock booking row & enforce payable booking state machine
            bk_row = c.execute(
                f"SELECT * FROM bookings WHERE id=?{row_lock}",
                (booking_id,),
            ).fetchone()
            bk_dict = dict(bk_row) if bk_row else None

            if bk_dict is not None:
                bk_status = str(bk_dict.get("status") or "").strip().upper()
                reservation_expiry = bk_dict.get("reservation_expires_at")
                if (
                    str(bk_dict.get("category") or "").upper() == "PACKAGE"
                    and bk_status in EXPIRABLE_PACKAGE_BOOKING_STATES
                    and reservation_expiry is not None
                    and float(reservation_expiry) <= now
                ):
                    # Payment confirmation must not win the gap between the reservation
                    # deadline and the periodic expiry worker. Expire and restore seats
                    # under this same booking lock and write transaction.
                    c.execute(
                        "UPDATE bookings SET status='CANCELLED', updated_at=? WHERE id=? AND status=? AND reservation_expires_at<=?",
                        (now, booking_id, bk_dict.get("status"), now),
                    )
                    _release_package_departure_inventory(c, bk_dict)
                    reject_msg = f"Booking '{booking_id}' reservation expired before payment settlement."
                    c.execute(
                        "UPDATE paypur_transactions SET verification_status='BOOKING_NOT_PAYABLE', updated_at=? WHERE order_id=?",
                        (now, order_id),
                    )
                    if idempotency_event_id:
                        c.execute(
                            """
                            UPDATE idempotency_log
                            SET status=?, last_error=?, locked_at=NULL, updated_at=?
                            WHERE event_id=? AND status != ?
                            """,
                            (WEBHOOK_STATUS_FAILED, reject_msg, now, idempotency_event_id, WEBHOOK_STATUS_PROCESSED),
                        )
                    post_commit_audits.append(
                        ("PAYPUR_SETTLEMENT_EXPIRED_RESERVATION", tx.get("user_id"), "SYSTEM", "REJECTED", reject_msg, booking_id)
                    )
                    result = {
                        "status": "REJECTED",
                        "reason": reject_msg,
                        "order_id": order_id,
                        "booking_id": booking_id,
                        "booking_status": "CANCELLED",
                    }
                elif bk_status in NON_PAYABLE_BOOKING_STATUSES:
                    reject_msg = f"Booking '{booking_id}' is in non-payable state '{bk_status}' and cannot be settled."
                    c.execute(
                        """
                        UPDATE paypur_transactions
                        SET verification_status='BOOKING_NOT_PAYABLE', updated_at=?
                        WHERE order_id=?
                        """,
                        (now, order_id),
                    )
                    if idempotency_event_id:
                        c.execute(
                            """
                            UPDATE idempotency_log
                            SET status=?, last_error=?, locked_at=NULL, updated_at=?
                            WHERE event_id=? AND status != ?
                            """,
                            (WEBHOOK_STATUS_FAILED, reject_msg[:500], now, idempotency_event_id, WEBHOOK_STATUS_PROCESSED),
                        )
                    post_commit_audits.append(
                        ("PAYPUR_SETTLEMENT_NON_PAYABLE_BOOKING", tx.get("user_id"), "SYSTEM", "REJECTED", reject_msg, booking_id)
                    )
                    result = {
                        "status": "REJECTED",
                        "reason": reject_msg,
                        "order_id": order_id,
                        "booking_id": booking_id,
                        "booking_status": bk_status,
                    }
                elif bk_status in ("PAID", "CONFIRMED"):
                    # Already settled booking: mark transaction verified idempotently without double-crediting
                    c.execute(
                        """
                        UPDATE paypur_transactions
                        SET txn_id=?, status='SUCCESS', verification_status='VERIFIED', verified_at=?, updated_at=?
                        WHERE order_id=?
                        """,
                        (resolved_txn_id, now, now, order_id),
                    )
                    if idempotency_event_id:
                        c.execute(
                            """
                            UPDATE idempotency_log
                            SET status=?, processed_at=?, updated_at=?, locked_at=NULL, last_error=''
                            WHERE event_id=?
                            """,
                            (WEBHOOK_STATUS_PROCESSED, now, now, idempotency_event_id),
                        )
                    result = {
                        "status": "SUCCESS",
                        "processing_state": WEBHOOK_STATUS_PROCESSED,
                        "order_id": order_id,
                        "booking_id": booking_id,
                        "txn_id": resolved_txn_id,
                        "booking_status": bk_status,
                        "idempotent": True,
                        "duplicate_prevented": True,
                        "duplicate_skipped": True,
                    }
                else:
                    # 4. Atomic settlement of PayPur transaction + booking + payment_orders + invoice + ledger + entitlements
                    if callback_data is not None:
                        c.execute(
                            """
                            UPDATE paypur_transactions
                            SET txn_id=?, status='SUCCESS', verification_status='VERIFIED',
                                response_json=?, callback_at=?, verified_at=?, updated_at=?
                            WHERE order_id=?
                            """,
                            (resolved_txn_id, json.dumps(callback_data), now, now, now, order_id),
                        )
                    else:
                        c.execute(
                            """
                            UPDATE paypur_transactions
                            SET txn_id=?, status='SUCCESS', verification_status='VERIFIED',
                                verified_at=?, updated_at=?
                            WHERE order_id=?
                            """,
                            (resolved_txn_id, now, now, order_id),
                        )

                    c.execute(
                        """
                        UPDATE bookings
                        SET status='CONFIRMED', payment_mode='PAYPUR_UPI', payment_gateway='PAYPUR',
                            reference_number=?, updated_at=?
                        WHERE id=? AND status NOT IN ('CANCELLED','REFUNDED','REFUND_PENDING','REJECTED','PAYMENT_REJECTED')
                        """,
                        (resolved_txn_id, now, booking_id),
                    )
                    c.execute(
                        "UPDATE payment_orders SET status='PAID', paypur_txn_id=?, verified_at=? WHERE paypur_order_id=?",
                        (resolved_txn_id, now, order_id),
                    )

                    settlement_records = _record_paid_settlement_in_tx(
                        c,
                        booking=bk_dict,
                        transaction_id=f"paypur_{order_id}",
                        payment_method="PAYPUR",
                        reference_id=resolved_txn_id,
                        initiated_by=tx.get("user_id") or bk_dict.get("user_id") or "traveler",
                        confirmed_by=confirmed_by,
                    )

                    if idempotency_event_id:
                        c.execute(
                            """
                            UPDATE idempotency_log
                            SET status=?, processed_at=?, updated_at=?, locked_at=NULL, last_error=''
                            WHERE event_id=?
                            """,
                            (WEBHOOK_STATUS_PROCESSED, now, now, idempotency_event_id),
                        )

                    post_commit_audits.append(
                        (
                            f"PAYPUR_SETTLED_{source}",
                            tx.get("user_id"),
                            "SYSTEM",
                            "SUCCESS",
                            f"Atomically settled order_id={order_id} txn_id={resolved_txn_id} booking={booking_id} via {source}",
                            order_id,
                        )
                    )
                    result = {
                        "status": "SUCCESS",
                        "processing_state": WEBHOOK_STATUS_PROCESSED,
                        "order_id": order_id,
                        "booking_id": booking_id,
                        "txn_id": resolved_txn_id,
                        "booking_status": "CONFIRMED",
                        "invoice": settlement_records.get("invoice"),
                        "ledger_entry": settlement_records.get("ledger_entry"),
                        "membership_entitlement": settlement_records.get("membership_entitlement"),
                        "idempotent": False,
                        "duplicate_prevented": False,
                        "duplicate_skipped": False,
                    }
            else:
                # Transaction has no corresponding row in bookings table; settle paypur_transactions + ledger safely
                if callback_data is not None:
                    c.execute(
                        """
                        UPDATE paypur_transactions
                        SET txn_id=?, status='SUCCESS', verification_status='VERIFIED',
                            response_json=?, callback_at=?, verified_at=?, updated_at=?
                        WHERE order_id=?
                        """,
                        (resolved_txn_id, json.dumps(callback_data), now, now, now, order_id),
                    )
                else:
                    c.execute(
                        """
                        UPDATE paypur_transactions
                        SET txn_id=?, status='SUCCESS', verification_status='VERIFIED',
                            verified_at=?, updated_at=?
                        WHERE order_id=?
                        """,
                        (resolved_txn_id, now, now, order_id),
                    )
                c.execute(
                    "UPDATE payment_orders SET status='PAID', paypur_txn_id=?, verified_at=? WHERE paypur_order_id=?",
                    (resolved_txn_id, now, order_id),
                )
                ledger_id = f"ldg_paypur_{order_id}"
                c.execute(
                    """
                    INSERT OR IGNORE INTO financial_ledger (
                        id, booking_id, transaction_id, payment_method, amount_inr,
                        transaction_type, reference_id, initiated_by, confirmed_by, created_at
                    ) VALUES (?, ?, ?, 'PAYPUR', ?, 'CREDIT', ?, ?, ?, ?)
                    """,
                    (
                        ledger_id,
                        booking_id,
                        f"paypur_{order_id}",
                        int(round(float(tx.get("amount_inr") or 0))),
                        resolved_txn_id,
                        tx.get("user_id") or "traveler",
                        confirmed_by,
                        now,
                    ),
                )
                if idempotency_event_id:
                    c.execute(
                        """
                        UPDATE idempotency_log
                        SET status=?, processed_at=?, updated_at=?, locked_at=NULL, last_error=''
                        WHERE event_id=?
                        """,
                        (WEBHOOK_STATUS_PROCESSED, now, now, idempotency_event_id),
                    )
                result = {
                    "status": "SUCCESS",
                    "processing_state": WEBHOOK_STATUS_PROCESSED,
                    "order_id": order_id,
                    "booking_id": booking_id,
                    "txn_id": resolved_txn_id,
                    "booking_status": "CONFIRMED",
                    "idempotent": False,
                    "duplicate_prevented": False,
                    "duplicate_skipped": False,
                }

    for evt_type, uid, actor_role, evt_status, details, target_id in post_commit_audits:
        log_security_event(evt_type, uid, actor_role, evt_status, details, target_resource_id=target_id)

    return result


def _process_paypur_settlement(callback_data: Dict[str, Any]) -> Dict[str, Any]:
    """
    Authoritative callback processor:
    1. Validates backend credentials exist.
    2. Validates signature using HMAC-SHA256(txn_id|order_id|status|amount, signing_secret) with constant-time comparison.
    3. Validates order_id and amount against database record.
    4. Acquires durable idempotency_log lease (RECEIVED -> PROCESSING -> PROCESSED | FAILED) with stale-lease crash recovery.
    5. Independently verifies via authenticated merchant-status endpoint (GET /api/merchant/status).
    6. Calls unified _settle_paypur_transaction_atomically() to mark payment paid and settle booking atomically and idempotently.
    """
    api_key = settings.PAYPUR_API_KEY
    signing_secret = settings.PAYPUR_SIGNING_SECRET
    if not api_key or not signing_secret:
        return {
            "status": "FAILED",
            "reason": "PayPur gateway credentials are not configured on backend.",
            "order_id": callback_data.get("order_id"),
        }

    order_id = (callback_data.get("order_id") or "").strip()
    txn_id = (callback_data.get("txn_id") or "").strip()
    status_str = (callback_data.get("status") or "").strip().lower()
    amount_str = (callback_data.get("amount") or "0").strip()
    received_signature = (callback_data.get("signature") or "").strip()
    supplied_event_id = str(callback_data.get("event_id") or "").strip()
    canonical_event = "|".join((order_id, txn_id, status_str, amount_str, received_signature))
    event_id = supplied_event_id or ("paypur_cb:" + hashlib.sha256(canonical_event.encode("utf-8")).hexdigest())
    now = time.time()

    base_url = _effective_paypur_config()["paypur_base_url"]

    # 1. Verify Callback Signature using constant-time comparison
    expected_signature = calculate_paypur_callback_signature(txn_id, order_id, status_str, amount_str, signing_secret)
    is_sig_valid = hmac.compare_digest(received_signature, expected_signature)

    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)
        tx_row = c.execute(f"SELECT * FROM paypur_transactions WHERE order_id=?{row_lock}", (order_id,)).fetchone()
        if not tx_row:
            return {
                "status": "FAILED",
                "reason": "Transaction order_id not found in RoamingIQ database.",
                "order_id": order_id,
            }
        tx = dict(tx_row)
        booking_id = tx.get("booking_id")

        if not is_sig_valid:
            log_security_event("PAYPUR_CALLBACK_REJECTED_INVALID_SIGNATURE", None, "PAYPUR_CALLBACK", "REJECTED",
                               f"Rejected callback signature for order_id={order_id}", target_resource_id=order_id)
            return {
                "status": "INVALID_SIGNATURE",
                "reason": "Callback signature verification failed",
                "order_id": order_id,
            }

        # 1b. Booking Association Validation (if callback carries booking_id)
        cb_booking_id = (callback_data.get("booking_id") or "").strip()
        if cb_booking_id and booking_id and cb_booking_id != booking_id:
            log_security_event("PAYPUR_CALLBACK_REJECTED_BOOKING_MISMATCH", None, "PAYPUR_CALLBACK", "REJECTED",
                               f"Rejected callback booking association for order_id={order_id}", target_resource_id=order_id)
            return {
                "status": "BOOKING_MISMATCH",
                "reason": f"Callback booking_id '{cb_booking_id}' does not match order booking '{booking_id}'.",
                "order_id": order_id,
            }

        # 2. Amount Validation
        try:
            received_amount = float(amount_str)
            expected_amount = float(tx.get("amount_inr") or 0.0)
            if abs(received_amount - expected_amount) > 0.01:
                log_security_event("PAYPUR_CALLBACK_REJECTED_AMOUNT_MISMATCH", None, "PAYPUR_CALLBACK", "REJECTED",
                                   f"Rejected callback amount for order_id={order_id}", target_resource_id=order_id)
                return {
                    "status": "AMOUNT_MISMATCH",
                    "reason": f"Amount mismatch: expected {expected_amount}, got {received_amount}",
                    "order_id": order_id,
                }
        except Exception:
            return {
                "status": "AMOUNT_MISMATCH",
                "reason": "Invalid amount format in callback payload.",
                "order_id": order_id,
            }

        # 2b. Never downgrade an already verified settled transaction
        if tx.get("verification_status") == "VERIFIED" and tx.get("status") == "SUCCESS":
            return {
                "status": "SUCCESS",
                "processing_state": WEBHOOK_STATUS_PROCESSED,
                "duplicate_skipped": True,
                "duplicate_prevented": True,
                "idempotent": True,
                "order_id": order_id,
                "booking_id": booking_id,
                "txn_id": tx.get("txn_id") or txn_id,
                "booking_status": "CONFIRMED",
            }

        # 3. Durable Idempotency Lease Claim (RECEIVED -> PROCESSING -> PROCESSED | FAILED)
        payload_snippet = json.dumps(callback_data)[:2000]
        c.execute(
            """
            INSERT OR IGNORE INTO idempotency_log (
                event_id, event_type, processed_at, payload_json,
                status, attempt_count, last_error, locked_at, updated_at
            ) VALUES (?, 'PAYPUR_CALLBACK', ?, ?, ?, 0, '', NULL, ?)
            """,
            (event_id, now, payload_snippet, WEBHOOK_STATUS_RECEIVED, now),
        )
        evt_row = c.execute(
            f"SELECT * FROM idempotency_log WHERE event_id=?{row_lock}",
            (event_id,),
        ).fetchone()
        evt_rec = dict(evt_row) if evt_row else {}
        evt_status = str(evt_rec.get("status") or WEBHOOK_STATUS_PROCESSED).strip().upper()
        locked_at = evt_rec.get("locked_at")
        recovered_from_crash = False

        if evt_status == WEBHOOK_STATUS_PROCESSED:
            return {
                "status": "SUCCESS",
                "processing_state": WEBHOOK_STATUS_PROCESSED,
                "duplicate_skipped": True,
                "duplicate_prevented": True,
                "idempotent": True,
                "order_id": order_id,
                "booking_id": booking_id,
                "txn_id": tx.get("txn_id") or txn_id,
                "booking_status": "CONFIRMED",
            }

        if evt_status == WEBHOOK_STATUS_PROCESSING:
            timeout_sec = max(1, int(getattr(settings, "WEBHOOK_PROCESSING_TIMEOUT_SECONDS", 120) or 120))
            if locked_at is not None and (now - float(locked_at)) < timeout_sec:
                return {
                    "status": "PENDING",
                    "processing_state": WEBHOOK_STATUS_PROCESSING,
                    "duplicate_skipped": True,
                    "in_progress": True,
                    "order_id": order_id,
                    "booking_id": booking_id,
                }
            recovered_from_crash = True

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
            "PAYPUR_CALLBACK_CRASH_RECOVERY",
            tx.get("user_id"),
            "SYSTEM",
            "SUCCESS",
            f"Recovered stale PayPur callback processing lease for event_id={event_id} order_id={order_id}",
            target_resource_id=event_id,
        )

    # 4. Strict Independent Merchant Status Verification (outside DB write lock)
    merchant_status_res = _verify_paypur_merchant_status(txn_id or tx.get("txn_id") or order_id, api_key, base_url)
    is_merchant_verified, merchant_verify_reason = _merchant_status_matches_tx(merchant_status_res, tx, txn_id or tx.get("txn_id") or order_id)
    merchant_reported_status = str(merchant_status_res.get("status") or "").strip().lower() if merchant_status_res.get("ok") is True else ""

    if status_str in ("success", "paid") and is_merchant_verified:
        try:
            settled = _settle_paypur_transaction_atomically(
                order_id=order_id,
                txn_id=txn_id,
                source="CALLBACK",
                confirmed_by="PAYPUR_CALLBACK",
                callback_data=callback_data,
                idempotency_event_id=event_id,
            )
            if recovered_from_crash:
                settled["recovered_from_crash"] = True
            return settled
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
            except Exception:
                pass
            raise
    elif merchant_reported_status in ("cancelled", "canceled") and _merchant_terminal_status_matches_tx(merchant_status_res, tx):
        with connect_write_tx() as c:
            c.execute(
                """
                UPDATE paypur_transactions
                SET txn_id=COALESCE(NULLIF(?, ''), txn_id), status='CANCELLED', verification_status='CANCELLED',
                    callback_at=?, updated_at=?
                WHERE order_id=? AND NOT (status='SUCCESS' AND verification_status='VERIFIED')
                """,
                (txn_id, now, now, order_id),
            )
            c.execute(
                """
                UPDATE idempotency_log
                SET status=?, last_error=?, locked_at=NULL, updated_at=?
                WHERE event_id=? AND status != ?
                """,
                (WEBHOOK_STATUS_FAILED, "Payment cancelled before settlement", time.time(), event_id, WEBHOOK_STATUS_PROCESSED),
            )
        return {
            "status": "CANCELLED",
            "reason": "Payment was cancelled. Booking remains unpaid; cancellation does not imply a refund.",
            "order_id": order_id,
            "booking_id": booking_id,
        }
    elif merchant_reported_status in ("failed", "failure", "expired") and _merchant_terminal_status_matches_tx(merchant_status_res, tx):
        with connect_write_tx() as c:
            c.execute(
                """
                UPDATE paypur_transactions
                SET txn_id=COALESCE(NULLIF(?, ''), txn_id), status='FAILED', verification_status='FAILED',
                    callback_at=?, updated_at=?
                WHERE order_id=? AND NOT (status='SUCCESS' AND verification_status='VERIFIED')
                """,
                (txn_id, now, now, order_id),
            )
            c.execute(
                """
                UPDATE idempotency_log
                SET status=?, last_error=?, locked_at=NULL, updated_at=?
                WHERE event_id=? AND status != ?
                """,
                (WEBHOOK_STATUS_FAILED, "Payment failed at PayPur gateway", time.time(), event_id, WEBHOOK_STATUS_PROCESSED),
            )
        return {
            "status": "FAILED",
            "reason": "Payment failed at PayPur gateway. Booking remains unpaid.",
            "order_id": order_id,
            "booking_id": booking_id,
        }
    else:
        with connect_write_tx() as c:
            c.execute(
                """
                UPDATE paypur_transactions
                SET txn_id=COALESCE(NULLIF(?, ''), txn_id), status='PENDING', verification_status='PENDING_MERCHANT_VERIFICATION',
                    callback_at=?, updated_at=?
                WHERE order_id=? AND NOT (status='SUCCESS' AND verification_status='VERIFIED')
                """,
                (txn_id, now, now, order_id),
            )
            c.execute(
                """
                UPDATE idempotency_log
                SET status=?, last_error=?, locked_at=NULL, updated_at=?
                WHERE event_id=? AND status != ?
                """,
                (
                    WEBHOOK_STATUS_FAILED,
                    merchant_verify_reason[:500],
                    time.time(),
                    event_id,
                    WEBHOOK_STATUS_PROCESSED,
                ),
            )
        return {
            "status": "PENDING",
            "reason": "Merchant status API did not confirm paid status or was unreachable. Payment remains pending.",
            "order_id": order_id,
            "booking_id": booking_id,
        }


@router.post("/payments/paypur/callback")
async def paypur_callback_post(request: Request):
    """POST callback handler for PayPur redirects."""
    form = await request.form()
    data = dict(form)
    if not data:
        try:
            data = await request.json()
        except Exception:
            data = dict(request.query_params)

    result = _process_paypur_settlement(data)
    is_success = result.get("status") == "SUCCESS"
    order_id = str(result.get("order_id") or "")
    safe_order_id_html = html.escape(order_id, quote=True)
    safe_order_id_url = urllib.parse.quote(order_id, safe="")
    safe_order_id_js = (
        json.dumps(order_id)
        .replace("<", "\\u003c")
        .replace(">", "\\u003e")
        .replace("&", "\\u0026")
        .replace("\u2028", "\\u2028")
        .replace("\u2029", "\\u2029")
    )
    safe_status_str = "SUCCESS" if is_success else "PENDING"
    safe_reason_html = html.escape(
        str(result.get("reason") or "Payment verification is pending or requires review."),
        quote=True,
    )

    html_content = f"""
    <!DOCTYPE html>
    <html>
    <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>RoamingIQ Payment {"Success" if is_success else "Status"}</title>
        <style>
            body {{
                background-color: #0d1b2a;
                color: #ffffff;
                font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                display: flex;
                flex-direction: column;
                align-items: center;
                justify-content: center;
                height: 100vh;
                margin: 0;
                padding: 20px;
                box-sizing: border-box;
                text-align: center;
            }}
            .card {{
                background-color: #1b263b;
                border: 1px solid {"#00A896" if is_success else "#E63946"};
                border-radius: 16px;
                padding: 24px;
                max-width: 360px;
                width: 100%;
            }}
            .icon {{
                font-size: 48px;
                margin-bottom: 12px;
                color: {"#00A896" if is_success else "#E63946"};
            }}
            h2 {{ margin: 0 0 8px; font-size: 20px; }}
            p {{ color: #a0aec0; font-size: 13px; line-height: 1.5; margin: 8px 0; }}
            .btn {{
                margin-top: 16px;
                background-color: #00A896;
                color: #0d1b2a;
                border: none;
                border-radius: 8px;
                padding: 12px 24px;
                font-weight: bold;
                font-size: 14px;
                cursor: pointer;
                text-decoration: none;
                display: inline-block;
            }}
        </style>
    </head>
    <body>
        <div class="card">
            <div class="icon">{"✓" if is_success else "✕"}</div>
            <h2>{"Payment Confirmed!" if is_success else "Payment Pending / Verification Required"}</h2>
            <p>{"Your PayPur UPI payment has been verified and your booking is confirmed." if is_success else safe_reason_html}</p>
            <p><strong>Order ID:</strong> {safe_order_id_html}</p>
            <a href="roamingiq://payment_result?status={safe_status_str}&order_id={safe_order_id_url}" class="btn">Return to RoamingIQ</a>
        </div>
        <script>
            if (window.RoamingIQPayPurBridge) {{
                window.RoamingIQPayPurBridge.onPaymentFinished({json.dumps(safe_status_str)}, {safe_order_id_js});
            }}
        </script>
    </body>
    </html>
    """
    return HTMLResponse(content=html_content, status_code=200)


@router.get("/payments/paypur/callback")
async def paypur_callback_get(request: Request):
    """GET redirect callback handler for PayPur."""
    params = dict(request.query_params)
    result = _process_paypur_settlement(params)
    is_success = result.get("status") == "SUCCESS"
    order_id = str(result.get("order_id") or "")
    safe_order_id_html = html.escape(order_id, quote=True)
    safe_order_id_url = urllib.parse.quote(order_id, safe="")
    safe_status_str = "SUCCESS" if is_success else "PENDING"
    return HTMLResponse(
        content=f"<html><body style='background:#0d1b2a;color:#fff;text-align:center;padding:40px;'>"
        f"<h2>{'Payment Verified' if is_success else 'Payment Pending'}</h2>"
        f"<p>Order ID: {safe_order_id_html}</p>"
        f"<a href='roamingiq://payment_result?status={safe_status_str}&order_id={safe_order_id_url}' style='color:#00A896;'>Return to App</a>"
        f"</body></html>"
    )


class PayPurCancelRequest(BaseModel):
    txn_id: str
    token: Optional[str] = None  # Ignored; cancellation tokens remain strictly backend-only


@router.post("/payments/paypur/cancel")
async def cancel_paypur_payment(
    body: PayPurCancelRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Cancels an unsettled PayPur transaction via POST /api/cancel using the
    backend-stored cancel_token. Enforces owner/admin access and never treats
    cancellation as a refund.
    """
    api_key = settings.PAYPUR_API_KEY
    if not api_key:
        raise HTTPException(status_code=503, detail="PayPur API key is not configured on backend.")

    lookup_id = (body.txn_id or "").strip()
    if not lookup_id:
        raise HTTPException(status_code=400, detail="txn_id or order_id is required.")

    with connect() as c:
        row = c.execute(
            "SELECT * FROM paypur_transactions WHERE txn_id=? OR order_id=?",
            (lookup_id, lookup_id),
        ).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="PayPur transaction not found.")
        tx = dict(row)

    check_owner_or_admin(tx.get("user_id") or "", current_user)

    tx_status = str(tx.get("status") or "").strip().upper()
    if tx_status == "SUCCESS" and str(tx.get("verification_status") or "").strip().upper() == "VERIFIED":
        raise HTTPException(
            status_code=409,
            detail="Settled PayPur payments cannot be cancelled. Submit a separate refund request instead.",
        )

    backend_cancel_token = (tx.get("cancel_token") or "").strip()
    if not backend_cancel_token:
        raise HTTPException(
            status_code=409,
            detail="Cancellation token is unavailable for this transaction on the backend.",
        )

    base_url = _effective_paypur_config()["paypur_base_url"]
    url = f"{base_url.rstrip('/')}/api/cancel"
    upstream_txn_id = (tx.get("txn_id") or tx.get("order_id") or lookup_id).strip()
    payload = {"txn_id": upstream_txn_id, "token": backend_cancel_token}
    req_data = json.dumps(payload).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=req_data,
        headers={"X-PAYPUR-KEY": api_key, "Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        if (
            not isinstance(data, dict)
            or data.get("ok") is not True
            or str(data.get("status") or "").strip().lower() not in ("cancelled", "canceled")
        ):
            raise HTTPException(status_code=502, detail="PayPur did not confirm cancellation; transaction status unchanged.")
        response_txn_id = str(data.get("txn_id") or upstream_txn_id).strip()
        if response_txn_id != upstream_txn_id:
            raise HTTPException(status_code=502, detail="PayPur cancellation response transaction mismatch; transaction status unchanged.")
        with connect_write_tx() as c:
            c.execute(
                """
                UPDATE paypur_transactions
                SET status='CANCELLED', verification_status='CANCELLED', updated_at=?
                WHERE order_id=? AND NOT (status='SUCCESS' AND verification_status='VERIFIED')
                """,
                (time.time(), tx["order_id"]),
            )
        log_security_event(
            "PAYPUR_PAYMENT_CANCELLED",
            current_user.get("user_id"),
            current_user.get("role", "CUSTOMER"),
            "SUCCESS",
            f"Cancelled unsettled PayPur order_id={tx['order_id']} (no refund assumed)",
            target_resource_id=tx["order_id"],
        )
        return {
            "status": "CANCELLED",
            "order_id": tx["order_id"],
            "txn_id": tx.get("txn_id") or upstream_txn_id,
            "refund_issued": False,
            "provider_response": {k: v for k, v in data.items() if k not in ("token", "cancel_token")} if isinstance(data, dict) else {},
        }
    except Exception as exc:
        logger.warning(f"PayPur cancel request failed for order_id={tx['order_id']}: {exc}")
        raise HTTPException(status_code=502, detail="PayPur cancel request failed; transaction status unchanged.")


# ==============================================================================
# AUTOMATIC BACKGROUND RECONCILIATION WORKER (Critical 5)
# ==============================================================================

def reconcile_pending_paypur_transactions_once() -> List[Dict[str, Any]]:
    """
    Single reconciliation sweep for pending/initiated PayPur transactions.
    Calls PayPur authenticated merchant status API and delegates settlement to the
    exact same unified atomic settlement service (_settle_paypur_transaction_atomically).
    """
    api_key = settings.PAYPUR_API_KEY
    if not api_key:
        return []
    base_url = _effective_paypur_config()["paypur_base_url"]
    settled_results: List[Dict[str, Any]] = []

    with connect() as c:
        pending_rows = c.execute(
            "SELECT * FROM paypur_transactions WHERE status IN ('INITIATED', 'PENDING') ORDER BY updated_at ASC, created_at ASC LIMIT 25"
        ).fetchall()

    for row in pending_rows:
        tx = dict(row)
        target_txn_id = tx.get("txn_id") or tx.get("order_id")
        if not target_txn_id:
            continue
        with connect_write_tx() as c:
            c.execute("UPDATE paypur_transactions SET updated_at=? WHERE order_id=? AND status IN ('INITIATED', 'PENDING')",
                      (time.time(), tx["order_id"]))
        status_res = _verify_paypur_merchant_status(target_txn_id, api_key, base_url)
        # An order_id fallback is a lookup key, not an expected provider transaction ID.
        # Only compare txn_id when RoamingIQ already has a provider txn_id stored.
        expected_txn_id = tx.get("txn_id") or None
        is_ok, _ = _merchant_status_matches_tx(status_res, tx, expected_txn_id)
        if is_ok:
            resolved_txn = (status_res.get("txn_id") or target_txn_id).strip()
            res = _settle_paypur_transaction_atomically(
                order_id=tx["order_id"],
                txn_id=resolved_txn,
                source="BACKGROUND_WORKER",
                confirmed_by="PAYPUR_BACKGROUND_WORKER",
            )
            settled_results.append(res)
            if res.get("status") == "SUCCESS" and not res.get("duplicate_prevented"):
                log_security_event(
                    "PAYPUR_BACKGROUND_RECONCILED",
                    "SYSTEM",
                    "SYSTEM",
                    "SUCCESS",
                    f"Background worker reconciled order_id={tx['order_id']}",
                    target_resource_id=tx["order_id"],
                )
    return settled_results


async def run_paypur_background_reconciliation():
    """
    Real backend scheduled background worker running periodically every 60 seconds.
    Queries pending/initiated PayPur transactions, verifies them via authenticated
    PayPur merchant status API, and settles verified payments atomically.
    """
    while True:
        try:
            await asyncio.sleep(60)
            reconcile_pending_paypur_transactions_once()
        except asyncio.CancelledError:
            break
        except Exception as exc:
            logger.error(f"PayPur background reconciliation worker error: {exc}")
            await asyncio.sleep(10)


# ==============================================================================
# ADMIN CMS GATEWAY GOVERNANCE ENDPOINTS
# ==============================================================================


@router.get("/admin/payments/paypur/config")
async def admin_get_paypur_config(
    authorization: Optional[str] = Header(default=None),
):
    """Retrieves PayPur configuration without exposing raw API keys or signing secrets."""
    await _require_verified_admin_jwt(authorization, require_db_user=True)
    cfg = _get_active_gateway_settings()
    effective = _effective_paypur_config()
    raw_key = settings.PAYPUR_API_KEY
    masked_key = f"{raw_key[:4]}****{raw_key[-4:]}" if len(raw_key) > 8 else ("****" if raw_key else "")
    return {
        "config_control_version": 2,
        "primary_gateway": cfg.get("primary_gateway", "PAYPUR"),
        "paypur_enabled": effective["paypur_enabled"],
        "payu_enabled": False,
        "fallback_direct_upi_enabled": False,
        "legacy_razorpay_read_only": True,
        "paypur_base_url": effective["paypur_base_url"],
        "base_url": effective["paypur_base_url"],
        "api_key_configured": bool(settings.PAYPUR_API_KEY),
        "api_key_masked": masked_key,
        "masked_api_key": masked_key,
        "signing_secret_configured": bool(settings.PAYPUR_SIGNING_SECRET),
        "updated_at": cfg.get("updated_at", 0),
    }


class AdminPayPurConfigUpdateRequest(BaseModel):
    paypur_enabled: bool
    paypur_base_url: str


@router.post("/admin/payments/paypur/config")
async def admin_update_paypur_config(
    body: AdminPayPurConfigUpdateRequest,
    authorization: Optional[str] = Header(default=None),
):
    """Updates PayPur gateway governance settings. Strictly restricted to SUPERADMIN."""
    admin_auth = await _require_verified_admin_jwt(authorization, require_db_user=True)
    admin_role = str(admin_auth.get("role") or "").strip().upper()
    admin_actor = admin_auth.get("user_id") or admin_auth.get("sub") or "admin"

    current_config = _effective_paypur_config()
    if admin_role != "SUPERADMIN":
        with connect() as c:
            payment_manage_grant = c.execute(
                """
                SELECT 1 FROM admin_permission_grants
                WHERE staff_user_id=? AND permission_key='payments.manage' AND is_active=1
                LIMIT 1
                """,
                (admin_actor,),
            ).fetchone()
        if not payment_manage_grant:
            log_security_event(
                "ADMIN_PAYPUR_CONFIG_FORBIDDEN",
                admin_actor,
                admin_role,
                "FORBIDDEN",
                f"Admin '{admin_actor}' ({admin_role}) attempted to modify PayPur settings without payments.manage",
            )
            raise HTTPException(
                status_code=403,
                detail="Your admin account does not have permission to manage payment gateway status.",
            )

    validated_base_url = _validate_paypur_base_url(body.paypur_base_url or current_config["paypur_base_url"])
    if admin_role != "SUPERADMIN" and validated_base_url != current_config["paypur_base_url"]:
        raise HTTPException(
            status_code=403,
            detail="Normal admins may enable or disable PayPur but cannot change its gateway URL.",
        )
    if body.paypur_enabled and (not settings.PAYPUR_API_KEY or not settings.PAYPUR_SIGNING_SECRET):
        raise HTTPException(
            status_code=400,
            detail="Cannot enable PayPur without backend PAYPUR_API_KEY and PAYPUR_SIGNING_SECRET configured.",
        )

    now = time.time()

    with connect_write_tx() as c:
        c.execute(
            """
            INSERT INTO payment_gateway_settings (
                id, primary_gateway, payu_enabled, payu_env, direct_upi_fallback_enabled,
                merchant_key_configured, merchant_salt_configured, paypur_enabled,
                paypur_base_url, updated_by, updated_at
            ) VALUES ('global_gateway_config', 'PAYPUR', 0, 'TEST', 0, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
                merchant_key_configured=excluded.merchant_key_configured,
                merchant_salt_configured=excluded.merchant_salt_configured,
                paypur_enabled=excluded.paypur_enabled,
                paypur_base_url=excluded.paypur_base_url,
                updated_by=excluded.updated_by,
                updated_at=excluded.updated_at
            """,
            (
                1 if bool(settings.PAYPUR_API_KEY) else 0,
                1 if bool(settings.PAYPUR_SIGNING_SECRET) else 0,
                1 if body.paypur_enabled else 0,
                validated_base_url,
                admin_actor,
                now,
            ),
        )

    log_security_event(
        "ADMIN_PAYPUR_CONFIG_UPDATED",
        admin_actor,
        admin_role,
        "SUCCESS",
        f"PayPur enabled={body.paypur_enabled}, base_url={validated_base_url}",
    )

    return {
        "status": "SUCCESS",
        "paypur_enabled": bool(body.paypur_enabled),
        "paypur_base_url": validated_base_url,
        "updated_at": now,
    }


@router.get("/admin/payments/paypur/transactions")
async def admin_list_paypur_transactions(
    status: Optional[str] = Query(None),
    limit: int = Query(50, ge=1, le=200),
    offset: int = Query(0, ge=0),
    authorization: Optional[str] = Header(default=None),
):
    """Lists PayPur transactions with status filter for Admin CMS audit (backend cancel tokens stripped)."""
    admin_auth = await _require_verified_admin_jwt(authorization, require_db_user=True)
    with connect() as c:
        if status and status.upper() != "ALL":
            rows = c.execute(
                "SELECT * FROM paypur_transactions WHERE status=? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (status.upper(), limit, offset),
            ).fetchall()
        else:
            rows = c.execute(
                "SELECT * FROM paypur_transactions ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (limit, offset),
            ).fetchall()
    log_security_event(
        "PAYPUR_ADMIN_TRANSACTIONS_ACCESSED",
        admin_auth.get("user_id"),
        admin_auth.get("role", "ADMIN"),
        "SUCCESS",
        f"Listed {len(rows)} PayPur transactions",
    )
    return {"transactions": [_sanitize_paypur_tx_for_api(dict(r)) for r in rows], "count": len(rows)}


@router.post("/admin/payments/paypur/{txn_id}/reconcile")
async def admin_reconcile_paypur_transaction(
    txn_id: str,
    authorization: Optional[str] = Header(default=None),
):
    """
    Forces server-to-server PayPur merchant status verification and reconciles ledger.
    Uses the exact same unified atomic settlement service (_settle_paypur_transaction_atomically)
    as callback processing and background reconciliation.
    """
    admin_auth = await _require_verified_admin_jwt(authorization, require_db_user=True)
    admin_actor = admin_auth.get("user_id") or admin_auth.get("sub") or "admin"

    api_key = settings.PAYPUR_API_KEY
    if not api_key:
        raise HTTPException(status_code=503, detail="PayPur API key is not configured on backend.")

    base_url = _effective_paypur_config()["paypur_base_url"]

    with connect() as c:
        tx_row = c.execute("SELECT * FROM paypur_transactions WHERE txn_id=? OR order_id=?", (txn_id, txn_id)).fetchone()
        if not tx_row:
            raise HTTPException(status_code=404, detail="Transaction not found.")
        tx = dict(tx_row)

    target_txn_id = tx.get("txn_id") or tx.get("order_id")
    status_res = _verify_paypur_merchant_status(target_txn_id, api_key, base_url)
    is_ok, reason_msg = _merchant_status_matches_tx(status_res, tx)

    if is_ok:
        resolved_txn = (status_res.get("txn_id") or target_txn_id).strip()
        settled = _settle_paypur_transaction_atomically(
            order_id=tx["order_id"],
            txn_id=resolved_txn,
            source="ADMIN_RECONCILE",
            confirmed_by=admin_actor,
        )
        if settled.get("status") in ("REJECTED", "REPLAY_REJECTED"):
            raise HTTPException(status_code=409, detail=settled.get("reason", "PayPur settlement rejected."))
        if settled.get("status") != "SUCCESS":
            return {
                "status": settled.get("status", "FAILED"),
                "message": settled.get("reason", "Settlement failed."),
                "order_id": tx["order_id"],
            }
        log_security_event(
            "ADMIN_PAYPUR_RECONCILED",
            admin_actor,
            "ADMIN",
            "SUCCESS",
            f"Reconciled order_id={tx['order_id']}",
            target_resource_id=tx["order_id"],
        )
        settled["message"] = (
            "Transaction already verified and settled."
            if settled.get("duplicate_prevented")
            else "Transaction verified and settled via PayPur merchant-status API."
        )
        return settled
    else:
        return {
            "status": "PENDING_RECONCILIATION",
            "reason_code": "MERCHANT_STATUS_NOT_CONFIRMED",
            "message": f"PayPur merchant-status did not confirm payment success; transaction remains open for reconciliation: {reason_msg}",
            "details": status_res,
        }


@router.get("/admin/payments/paypur/metrics")
async def admin_get_paypur_metrics(
    authorization: Optional[str] = Header(default=None),
):
    """Returns summary metrics for PayPur collections, success, pending, failed, and reconciliation required."""
    await _require_verified_admin_jwt(authorization, require_db_user=True)
    now = time.time()
    ten_mins_ago = now - 600

    with connect() as c:
        total_collections = c.execute("SELECT COALESCE(SUM(amount_inr), 0.0) FROM paypur_transactions WHERE status='SUCCESS'").fetchone()[0]
        successful_count = c.execute("SELECT COUNT(*) FROM paypur_transactions WHERE status='SUCCESS'").fetchone()[0]
        pending_count = c.execute("SELECT COUNT(*) FROM paypur_transactions WHERE status IN ('INITIATED', 'PENDING')").fetchone()[0]
        failed_count = c.execute("SELECT COUNT(*) FROM paypur_transactions WHERE status='FAILED'").fetchone()[0]
        reconciliation_required_count = c.execute("SELECT COUNT(*) FROM paypur_transactions WHERE status IN ('INITIATED', 'PENDING') AND created_at < ?", (ten_mins_ago,)).fetchone()[0]

    return {
        "total_collections_inr": float(total_collections),
        "successful_transactions": int(successful_count),
        "pending_payments": int(pending_count),
        "failed_payments": int(failed_count),
        "reconciliation_required": int(reconciliation_required_count),
        "gateway": "PAYPUR",
    }
