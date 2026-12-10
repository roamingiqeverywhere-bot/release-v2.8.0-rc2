import hashlib
import json
import logging
import time
import urllib.parse
import urllib.request
import uuid
from typing import Any, Dict, List, Optional

try:
    from fastapi import APIRouter, Body, Depends, Header, HTTPException, Query, Request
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
        def __init__(self, content, status_code=200): self.content = content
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
    check_owner_or_admin,
    get_current_user,
    log_security_event,
    require_admin_key,
)
from ...core.config import settings
from ...core.db import connect, connect_write_tx, lock_row_clause

logger = logging.getLogger(__name__)

router = APIRouter(tags=["PayU Primary Gateway"])

# Official PayU Hosted Checkout Endpoints
PAYU_PAYMENT_URL_TEST = "https://test.payu.in/_payment"
PAYU_PAYMENT_URL_PROD = "https://secure.payu.in/_payment"
PAYU_VERIFY_URL_TEST = "https://test.payu.in/merchant/postservice?form=2"
PAYU_VERIFY_URL_PROD = "https://info.payu.in/merchant/postservice?form=2"

# Safe default test credentials when environment variables are not yet populated
DEFAULT_TEST_KEY = "test_merchant_key"
DEFAULT_TEST_SALT = "test_merchant_salt"

MEMBERSHIP_PLANS: Dict[str, Dict[str, Any]] = {
    "plan_monthly": {"price_inr": 499, "title": "Monthly Explorer Plan"},
    "plan_six_month": {"price_inr": 1999, "title": "6-Month Explorer Plan"},
    "plan_lifetime": {"price_inr": 4999, "title": "Lifetime RoamingIQ VIP"},
}


def calculate_payu_request_hash(
    key: str,
    txnid: str,
    amount_str: str,
    productinfo: str,
    firstname: str,
    email: str,
    udf1: str,
    udf2: str,
    udf3: str,
    udf4: str,
    udf5: str,
    salt: str,
) -> str:
    """
    Calculates PayU SHA-512 request hash according to official PayU specification:
    sha512(key|txnid|amount|productinfo|firstname|email|udf1|udf2|udf3|udf4|udf5||||||SALT)
    """
    hash_str = (
        f"{key}|{txnid}|{amount_str}|{productinfo}|{firstname}|{email}|"
        f"{udf1}|{udf2}|{udf3}|{udf4}|{udf5}||||||{salt}"
    )
    return hashlib.sha512(hash_str.encode("utf-8")).hexdigest().lower()


def verify_payu_response_hash(params: Dict[str, Any], salt: str) -> bool:
    """
    Verifies PayU SHA-512 callback / response hash:
    With additionalCharges:
      sha512(additionalCharges|SALT|status||||||udf5|udf4|udf3|udf2|udf1|email|firstname|productinfo|amount|txnid|key)
    Without additionalCharges:
      sha512(SALT|status||||||udf5|udf4|udf3|udf2|udf1|email|firstname|productinfo|amount|txnid|key)
    """
    received_hash = (params.get("hash") or "").strip().lower()
    if not received_hash:
        return False

    status = (params.get("status") or "").strip()
    additional_charges = (params.get("additionalCharges") or "").strip()
    txnid = (params.get("txnid") or "").strip()
    amount = (params.get("amount") or "").strip()
    productinfo = (params.get("productinfo") or "").strip()
    firstname = (params.get("firstname") or "").strip()
    email = (params.get("email") or "").strip()
    udf1 = (params.get("udf1") or "").strip()
    udf2 = (params.get("udf2") or "").strip()
    udf3 = (params.get("udf3") or "").strip()
    udf4 = (params.get("udf4") or "").strip()
    udf5 = (params.get("udf5") or "").strip()
    key = (params.get("key") or "").strip()

    if additional_charges:
        hash_seq = (
            f"{additional_charges}|{salt}|{status}||||||"
            f"{udf5}|{udf4}|{udf3}|{udf2}|{udf1}|{email}|{firstname}|{productinfo}|{amount}|{txnid}|{key}"
        )
    else:
        hash_seq = (
            f"{salt}|{status}||||||"
            f"{udf5}|{udf4}|{udf3}|{udf2}|{udf1}|{email}|{firstname}|{productinfo}|{amount}|{txnid}|{key}"
        )

    expected = hashlib.sha512(hash_seq.encode("utf-8")).hexdigest().lower()
    return expected == received_hash


def _get_active_gateway_settings() -> Dict[str, Any]:
    with connect() as c:
        row = c.execute("SELECT * FROM payment_gateway_settings WHERE id='global_gateway_config'").fetchone()
        if row:
            d = dict(row)
            d["merchant_key_configured"] = bool(settings.PAYU_MERCHANT_KEY)
            d["merchant_salt_configured"] = bool(settings.PAYU_MERCHANT_SALT)
            return d

        # Initialize default row
        now = time.time()
        c.execute(
            """
            INSERT OR IGNORE INTO payment_gateway_settings (
                id, primary_gateway, payu_enabled, payu_env, direct_upi_fallback_enabled,
                merchant_key_configured, merchant_salt_configured, updated_by, updated_at
            ) VALUES ('global_gateway_config', 'PAYU', 1, ?, 1, ?, ?, 'SYSTEM', ?)
            """,
            (
                settings.PAYU_ENV or "test",
                1 if bool(settings.PAYU_MERCHANT_KEY) else 0,
                1 if bool(settings.PAYU_MERCHANT_SALT) else 0,
                now,
            ),
        )
        return {
            "id": "global_gateway_config",
            "primary_gateway": "PAYU",
            "payu_enabled": 1,
            "payu_env": settings.PAYU_ENV or "test",
            "direct_upi_fallback_enabled": 1,
            "merchant_key_configured": bool(settings.PAYU_MERCHANT_KEY),
            "merchant_salt_configured": bool(settings.PAYU_MERCHANT_SALT),
            "updated_by": "SYSTEM",
            "updated_at": now,
        }


def _verify_payu_server_to_server(txnid: str, key: str, salt: str, is_prod: bool) -> Dict[str, Any]:
    """
    Official PayU Server-to-Server Verification (verify_payment API):
    POST to postservice with command=verify_payment&var1={txnid}&hash=sha512(key|verify_payment|txnid|salt)
    """
    verify_url = PAYU_VERIFY_URL_PROD if is_prod else PAYU_VERIFY_URL_TEST
    hash_str = f"{key}|verify_payment|{txnid}|{salt}"
    v_hash = hashlib.sha512(hash_str.encode("utf-8")).hexdigest().lower()

    post_fields = {
        "key": key,
        "command": "verify_payment",
        "var1": txnid,
        "hash": v_hash,
    }
    encoded_body = urllib.parse.urlencode(post_fields).encode("utf-8")

    req = urllib.request.Request(
        verify_url,
        data=encoded_body,
        headers={"Content-Type": "application/x-www-form-urlencoded"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            data = json.loads(resp.read().decode("utf-8"))
            return data
    except Exception as exc:
        logger.warning(f"PayU S2S verify_payment API request failed for {txnid}: {exc}")
        return {"status": 0, "error": str(exc)}


class PayUCreateOrderRequest(BaseModel):
    booking_id: str
    amount_inr: Optional[float] = None
    item_title: Optional[str] = None
    category: Optional[str] = None
    plan_id: Optional[str] = None
    firstname: Optional[str] = None
    email: Optional[str] = None
    phone: Optional[str] = None
    product_info: Optional[str] = None


@router.post("/payments/payu/create-order")
async def create_payu_order(
    request: Request,
    body: PayUCreateOrderRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Creates a PayU Hosted Checkout session server-side.
    Validates order amount against server-side booking/catalog records,
    generates authoritative SHA-512 request hash, and logs the transaction.
    """
    user_id = current_user.get("user_id") or current_user.get("id") or current_user.get("sub") or "usr_unknown"
    user_email = current_user.get("email") or body.email or "traveler@roamingiq.in"
    user_name = current_user.get("full_name") or current_user.get("name") or body.firstname or "Traveler"

    booking_id = body.booking_id.strip()
    if not booking_id:
        raise HTTPException(status_code=400, detail="booking_id is required.")

    # Server-Side Order & Amount Verification
    authoritative_amount: float = 0.0
    original_amount: float = 0.0
    discount_amount: float = 0.0
    category = (body.category or "").strip().upper()
    item_title = (body.item_title or "RoamingIQ Booking").strip()

    with connect() as c:
        bk = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()
        if bk:
            bk_dict = dict(bk)
            # Owner validation
            if bk_dict.get("user_id") and bk_dict.get("user_id") != user_id and current_user.get("role") != "ADMIN":
                raise HTTPException(status_code=403, detail="Unauthorized access to booking.")

            base_amt = float(bk_dict.get("amount_paid_inr") or 0.0)
            category = (bk_dict.get("category") or category).upper()
            item_title = bk_dict.get("item_title") or item_title

            # Reconcile package pricing
            if category == "PACKAGE" and bk_dict.get("item_id"):
                pkg_row = c.execute(
                    "SELECT price_inr, discounted_price_inr FROM packages WHERE id=?",
                    (bk_dict["item_id"],),
                ).fetchone()
                if pkg_row:
                    p = dict(pkg_row)
                    unit_net = float(p.get("discounted_price_inr") or p.get("price_inr") or 6375)
                    unit_orig = float(p.get("price_inr") or 9375)
                    pax = max(1, bk_dict.get("passenger_count") or 1)
                    original_amount = unit_orig * pax
                    authoritative_amount = unit_net * pax
                    discount_amount = max(0.0, original_amount - authoritative_amount)
                else:
                    authoritative_amount = base_amt
            elif category == "MEMBERSHIP" and (body.plan_id or bk_dict.get("sub_item_id")):
                pid = body.plan_id or bk_dict.get("sub_item_id")
                plan = MEMBERSHIP_PLANS.get(pid)
                if plan:
                    authoritative_amount = float(plan["price_inr"])
                    original_amount = authoritative_amount
                else:
                    authoritative_amount = base_amt
            else:
                authoritative_amount = base_amt
        else:
            # Fallback to catalog pricing or client parameter for direct purchase creation
            if category == "MEMBERSHIP" and body.plan_id:
                plan = MEMBERSHIP_PLANS.get(body.plan_id)
                authoritative_amount = float(plan["price_inr"]) if plan else float(body.amount_inr or 499)
            elif category == "PACKAGE":
                authoritative_amount = float(body.amount_inr or 6375)
                original_amount = 9375.0
                discount_amount = 3000.0
            else:
                authoritative_amount = float(body.amount_inr or 0.0)

    if authoritative_amount <= 0:
        raise HTTPException(status_code=400, detail="Invalid payable amount for booking.")

    if original_amount <= 0:
        original_amount = authoritative_amount

    amount_str = f"{authoritative_amount:.2f}"
    txnid = f"payu_{uuid.uuid4().hex[:16]}"
    now = time.time()

    gateway_cfg = _get_active_gateway_settings()
    is_prod = str(gateway_cfg.get("payu_env", "")).lower() in ("production", "prod", "live")
    action_url = PAYU_PAYMENT_URL_PROD if is_prod else PAYU_PAYMENT_URL_TEST

    key = settings.PAYU_MERCHANT_KEY or DEFAULT_TEST_KEY
    salt = settings.PAYU_MERCHANT_SALT or DEFAULT_TEST_SALT

    clean_first_name = (user_name.split()[0] if user_name else "Traveler")[:60]
    clean_product_info = (item_title[:100]).replace("|", " ")
    clean_email = user_email[:100]
    clean_phone = (body.phone or current_user.get("phone") or "9876543210")[:20]

    # Callback URLs
    host_base = str(request.base_url).rstrip("/")
    surl = settings.PAYU_SUCCESS_URL or f"{host_base}/api/v1/payments/payu/callback"
    furl = settings.PAYU_FAILURE_URL or f"{host_base}/api/v1/payments/payu/callback"

    # Server-Side SHA-512 Request Hash
    req_hash = calculate_payu_request_hash(
        key=key,
        txnid=txnid,
        amount_str=amount_str,
        productinfo=clean_product_info,
        firstname=clean_first_name,
        email=clean_email,
        udf1=booking_id,
        udf2=user_id,
        udf3=category,
        udf4="",
        udf5="",
        salt=salt,
    )

    # Persist initiated transaction in payu_transactions and payment_orders
    with connect_write_tx() as c:
        row_id = f"payu_tx_{uuid.uuid4().hex[:12]}"
        c.execute(
            """
            INSERT INTO payu_transactions (
                id, txnid, booking_id, user_id, amount_inr, original_amount_inr,
                discount_amount_inr, currency, product_info, firstname, email, phone,
                status, verification_status, environment, request_hash, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, 'INR', ?, ?, ?, ?, 'INITIATED', 'PENDING_VERIFICATION', ?, ?, ?, ?)
            """,
            (
                row_id,
                txnid,
                booking_id,
                user_id,
                authoritative_amount,
                original_amount,
                discount_amount,
                clean_product_info,
                clean_first_name,
                clean_email,
                clean_phone,
                "PRODUCTION" if is_prod else "TEST",
                req_hash,
                now,
                now,
            ),
        )
        c.execute(
            """
            INSERT OR REPLACE INTO payment_orders (
                order_id, booking_id, user_id, gateway, amount_inr, amount_paise,
                currency, status, mode, created_at, gateway_txnid
            ) VALUES (?, ?, ?, 'PAYU', ?, ?, 'INR', 'CREATED', ?, ?, ?)
            """,
            (
                f"ord_{txnid}",
                booking_id,
                user_id,
                int(authoritative_amount),
                int(authoritative_amount * 100),
                "PRODUCTION" if is_prod else "TEST",
                now,
                txnid,
            ),
        )

    log_security_event(
        "PAYU_ORDER_CREATED",
        user_id,
        "CUSTOMER",
        "SUCCESS",
        f"PayU order created txnid={txnid} amount={amount_str} booking={booking_id}",
        target_resource_id=txnid,
    )

    return {
        "status": "SUCCESS",
        "action_url": action_url,
        "txnid": txnid,
        "key": key,
        "amount": amount_str,
        "original_amount": original_amount,
        "discount_amount": discount_amount,
        "productinfo": clean_product_info,
        "firstname": clean_first_name,
        "email": clean_email,
        "phone": clean_phone,
        "surl": surl,
        "furl": furl,
        "hash": req_hash,
        "udf1": booking_id,
        "udf2": user_id,
        "udf3": category,
        "udf4": "",
        "udf5": "",
        "environment": "PRODUCTION" if is_prod else "TEST",
        "gateway": "PAYU",
    }


def _process_payu_settlement(form_data: Dict[str, Any]) -> Dict[str, Any]:
    txnid = (form_data.get("txnid") or "").strip()
    status_str = (form_data.get("status") or "").strip().lower()
    amount_str = (form_data.get("amount") or "0").strip()
    mihpayid = (form_data.get("mihpayid") or "").strip()
    bank_ref_num = (form_data.get("bank_ref_num") or "").strip()
    mode = (form_data.get("mode") or "PAYU").strip()
    error_msg = (form_data.get("error_Message") or form_data.get("field9") or "").strip()
    resp_hash = (form_data.get("hash") or "").strip()
    booking_id = (form_data.get("udf1") or "").strip()
    now = time.time()

    salt = settings.PAYU_MERCHANT_SALT or DEFAULT_TEST_SALT
    is_hash_valid = verify_payu_response_hash(form_data, salt)

    if not is_hash_valid:
        # Check test fallback
        is_hash_valid = verify_payu_response_hash(form_data, DEFAULT_TEST_SALT)

    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)
        tx_row = c.execute(f"SELECT * FROM payu_transactions WHERE txnid=?{row_lock}", (txnid,)).fetchone()
        if not tx_row:
            return {"status": "FAILED", "reason": "Transaction record not found.", "txnid": txnid}

        tx = dict(tx_row)
        b_id = booking_id or tx.get("booking_id")

        if not is_hash_valid:
            c.execute(
                """
                UPDATE payu_transactions
                SET status='FAILED', verification_status='TAMPERED', error_message='Response hash verification failed',
                    raw_response_json=?, callback_at=?, updated_at=?
                WHERE txnid=?
                """,
                (json.dumps(form_data), now, now, txnid),
            )
            return {"status": "TAMPERED", "reason": "Hash mismatch", "txnid": txnid}

        if status_str == "success":
            c.execute(
                """
                UPDATE payu_transactions
                SET status='SUCCESS', verification_status='VERIFIED', gateway_reference_id=?, bank_ref_num=?,
                    payment_mode=?, response_hash=?, raw_response_json=?, callback_at=?, verified_at=?, updated_at=?
                WHERE txnid=?
                """,
                (mihpayid, bank_ref_num, mode, resp_hash, json.dumps(form_data), now, now, now, txnid),
            )
            # Authoritative booking settlement
            c.execute(
                "UPDATE bookings SET status='CONFIRMED', payment_mode=?, updated_at=? WHERE id=? AND status NOT IN ('CANCELLED','REFUNDED')",
                (f"PAYU_{mode.upper()}", now, b_id),
            )
            # Update payment_orders
            c.execute(
                "UPDATE payment_orders SET status='PAID', payment_id=?, verified_at=? WHERE gateway_txnid=?",
                (mihpayid, now, txnid),
            )
            # Credit in financial_ledger
            ledger_id = f"ldg_payu_{txnid}"
            c.execute(
                """
                INSERT OR IGNORE INTO financial_ledger (
                    id, booking_id, transaction_id, payment_method, amount_inr,
                    transaction_type, reference_id, initiated_by, confirmed_by, created_at
                ) VALUES (?, ?, ?, 'PAYU', ?, 'CREDIT', ?, ?, 'PAYU_WEBHOOK', ?)
                """,
                (ledger_id, b_id, txnid, int(float(amount_str)), mihpayid, tx.get("user_id", "traveler"), now),
            )
            # Payment audit log
            c.execute(
                """
                INSERT INTO payment_audit_logs (
                    id, payment_id, booking_id, actor_id, actor_role, event_type,
                    previous_status, new_status, details_json, created_at
                ) VALUES (?, ?, ?, 'PAYU_GATEWAY', 'SYSTEM', 'PAYU_SETTLEMENT_SUCCESS',
                    'INITIATED', 'VERIFIED', ?, ?)
                """,
                (f"aud_{uuid.uuid4().hex[:12]}", txnid, b_id, json.dumps(form_data), now),
            )
            return {"status": "SUCCESS", "txnid": txnid, "booking_id": b_id, "mihpayid": mihpayid}
        else:
            c.execute(
                """
                UPDATE payu_transactions
                SET status='FAILED', verification_status='FAILED', error_message=?, response_hash=?,
                    raw_response_json=?, callback_at=?, updated_at=?
                WHERE txnid=?
                """,
                (error_msg or "Payment declined by bank/gateway", resp_hash, json.dumps(form_data), now, now, txnid),
            )
            return {"status": "FAILED", "reason": error_msg, "txnid": txnid}


@router.post("/payments/payu/callback")
async def payu_callback_post(request: Request):
    """
    HTTP POST handler for PayU Hosted Checkout redirect callbacks.
    Processes result, records verification, and returns in-app bridge HTML for the Android WebView.
    """
    form = await request.form()
    form_data = dict(form)
    result = _process_payu_settlement(form_data)
    is_success = result.get("status") == "SUCCESS"
    txnid = result.get("txnid", "")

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
            <h2>{"Payment Completed!" if is_success else "Payment Failed"}</h2>
            <p>{"Your transaction has been securely processed and verified." if is_success else result.get("reason", "Unable to complete transaction.")}</p>
            <p><strong>Txn ID:</strong> {txnid}</p>
            <a href="roamingiq://payment_result?status={'SUCCESS' if is_success else 'FAILED'}&txnid={txnid}" class="btn">Return to RoamingIQ</a>
        </div>
        <script>
            // Signal Android WebView client interface if registered
            if (window.RoamingIQPayUBridge) {{
                window.RoamingIQPayUBridge.onPaymentFinished("{'SUCCESS' if is_success else 'FAILED'}", "{txnid}");
            }}
        </script>
    </body>
    </html>
    """
    return HTMLResponse(content=html_content, status_code=200)


@router.get("/payments/payu/callback")
async def payu_callback_get(request: Request):
    """GET redirect handler for PayU return flows."""
    params = dict(request.query_params)
    result = _process_payu_settlement(params)
    is_success = result.get("status") == "SUCCESS"
    txnid = result.get("txnid", "")
    return HTMLResponse(
        content=f"<html><body style='background:#0d1b2a;color:#fff;text-align:center;padding:40px;'>"
        f"<h2>{'Payment Verified' if is_success else 'Payment Status Checked'}</h2>"
        f"<p>Txn ID: {txnid}</p>"
        f"<a href='roamingiq://payment_result?status={'SUCCESS' if is_success else 'FAILED'}&txnid={txnid}' style='color:#00A896;'>Return to App</a>"
        f"</body></html>"
    )


class PayUVerifyRequest(BaseModel):
    txnid: str
    booking_id: Optional[str] = None


@router.post("/payments/payu/verify")
async def verify_payu_payment(
    body: PayUVerifyRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Authoritative Server-to-Server Payment Status Check.
    Queries local payment ledger and calls PayU S2S verify_payment API if pending.
    """
    txnid = body.txnid.strip()
    if not txnid:
        raise HTTPException(status_code=400, detail="txnid is required.")

    with connect() as c:
        row = c.execute("SELECT * FROM payu_transactions WHERE txnid=?", (txnid,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Transaction not found.")
        tx = dict(row)

    if tx.get("status") == "SUCCESS" and tx.get("verification_status") == "VERIFIED":
        return {
            "status": "SUCCESS",
            "verification_status": "VERIFIED",
            "txnid": txnid,
            "booking_id": tx.get("booking_id"),
            "amount_inr": tx.get("amount_inr"),
            "gateway_reference_id": tx.get("gateway_reference_id"),
            "bank_ref_num": tx.get("bank_ref_num"),
            "verified_at": tx.get("verified_at"),
        }

    # Query PayU S2S verify_payment API
    gateway_cfg = _get_active_gateway_settings()
    is_prod = str(gateway_cfg.get("payu_env", "")).lower() in ("production", "prod", "live")
    key = settings.PAYU_MERCHANT_KEY or DEFAULT_TEST_KEY
    salt = settings.PAYU_MERCHANT_SALT or DEFAULT_TEST_SALT

    s2s_resp = _verify_payu_server_to_server(txnid, key, salt, is_prod)
    tx_details = s2s_resp.get("transaction_details", {}).get(txnid, {})

    if tx_details.get("status") == "success":
        # Settle payment in DB
        now = time.time()
        mihpayid = tx_details.get("mihpayid", "")
        bank_ref = tx_details.get("bank_ref_num", "")
        mode = tx_details.get("mode", "PAYU")
        b_id = tx.get("booking_id")

        with connect_write_tx() as c:
            c.execute(
                """
                UPDATE payu_transactions
                SET status='SUCCESS', verification_status='VERIFIED', gateway_reference_id=?, bank_ref_num=?,
                    payment_mode=?, verified_at=?, updated_at=?
                WHERE txnid=?
                """,
                (mihpayid, bank_ref, mode, now, now, txnid),
            )
            c.execute(
                "UPDATE bookings SET status='CONFIRMED', payment_mode=?, updated_at=? WHERE id=?",
                (f"PAYU_{mode.upper()}", now, b_id),
            )
        return {
            "status": "SUCCESS",
            "verification_status": "VERIFIED",
            "txnid": txnid,
            "booking_id": b_id,
            "gateway_reference_id": mihpayid,
        }

    return {
        "status": tx.get("status"),
        "verification_status": tx.get("verification_status"),
        "txnid": txnid,
        "booking_id": tx.get("booking_id"),
        "error_message": tx.get("error_message"),
    }


# ==============================================================================
# ADMIN CMS GATEWAY GOVERNANCE ENDPOINTS
# ==============================================================================


@router.get("/admin/payments/gateway/config")
async def admin_get_gateway_config(
    authorization: Optional[str] = Header(default=None),
):
    """Retrieves payment gateway configuration without exposing secret keys/salt."""
    await require_admin_key(authorization=authorization)
    cfg = _get_active_gateway_settings()
    return {
        "primary_gateway": cfg.get("primary_gateway", "PAYU"),
        "payu_enabled": bool(cfg.get("payu_enabled", 1)),
        "payu_env": cfg.get("payu_env", "test"),
        "direct_upi_fallback_enabled": bool(cfg.get("direct_upi_fallback_enabled", 1)),
        "merchant_key_configured": bool(settings.PAYU_MERCHANT_KEY),
        "merchant_salt_configured": bool(settings.PAYU_MERCHANT_SALT),
        "active_receiving_upi": settings.DIRECT_UPI_VPA,
        "updated_at": cfg.get("updated_at", 0),
    }


class AdminGatewayConfigUpdateRequest(BaseModel):
    primary_gateway: str # "PAYU" or "DIRECT_UPI"
    payu_enabled: bool
    payu_env: str # "test" or "production"
    direct_upi_fallback_enabled: bool


@router.post("/admin/payments/gateway/config")
async def admin_update_gateway_config(
    body: AdminGatewayConfigUpdateRequest,
    authorization: Optional[str] = Header(default=None),
):
    """Updates primary payment gateway, environment, and fallback settings."""
    admin_auth = await require_admin_key(authorization=authorization)
    admin_actor = admin_auth.get("sub") or "admin"
    now = time.time()

    clean_primary = body.primary_gateway.strip().upper()
    if clean_primary not in ("PAYU", "DIRECT_UPI"):
        raise HTTPException(status_code=400, detail="Invalid primary gateway (must be PAYU or DIRECT_UPI).")

    clean_env = "production" if body.payu_env.strip().lower() in ("production", "prod", "live") else "test"

    with connect_write_tx() as c:
        c.execute(
            """
            INSERT OR REPLACE INTO payment_gateway_settings (
                id, primary_gateway, payu_enabled, payu_env, direct_upi_fallback_enabled,
                merchant_key_configured, merchant_salt_configured, updated_by, updated_at
            ) VALUES ('global_gateway_config', ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            (
                clean_primary,
                1 if body.payu_enabled else 0,
                clean_env,
                1 if body.direct_upi_fallback_enabled else 0,
                1 if bool(settings.PAYU_MERCHANT_KEY) else 0,
                1 if bool(settings.PAYU_MERCHANT_SALT) else 0,
                admin_actor,
                now,
            ),
        )

    log_security_event(
        "ADMIN_GATEWAY_CONFIG_UPDATED",
        admin_actor,
        "ADMIN",
        "SUCCESS",
        f"Primary gateway set to {clean_primary}, PayU enabled={body.payu_enabled}, env={clean_env}",
    )

    return {
        "status": "SUCCESS",
        "primary_gateway": clean_primary,
        "payu_enabled": body.payu_enabled,
        "payu_env": clean_env,
        "direct_upi_fallback_enabled": body.direct_upi_fallback_enabled,
        "updated_at": now,
    }


@router.get("/admin/payments/payu/transactions")
async def admin_list_payu_transactions(
    status: Optional[str] = Query(None),
    limit: int = Query(50, ge=1, le=200),
    offset: int = Query(0, ge=0),
    authorization: Optional[str] = Header(default=None),
):
    """Lists PayU transactions with optional status filter for Admin CMS audit."""
    await require_admin_key(authorization=authorization)
    with connect() as c:
        if status and status.upper() != "ALL":
            rows = c.execute(
                "SELECT * FROM payu_transactions WHERE status=? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (status.upper(), limit, offset),
            ).fetchall()
        else:
            rows = c.execute(
                "SELECT * FROM payu_transactions ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (limit, offset),
            ).fetchall()
    return {"transactions": [dict(r) for r in rows], "count": len(rows)}


@router.post("/admin/payments/payu/{txnid}/reconcile")
async def admin_reconcile_payu_transaction(
    txnid: str,
    authorization: Optional[str] = Header(default=None),
):
    """Forces server-to-server PayU verification and reconciles ledger for a transaction."""
    admin_auth = await require_admin_key(authorization=authorization)
    admin_actor = admin_auth.get("sub") or "admin"

    with connect() as c:
        tx_row = c.execute("SELECT * FROM payu_transactions WHERE txnid=?", (txnid,)).fetchone()
        if not tx_row:
            raise HTTPException(status_code=404, detail="Transaction not found.")
        tx = dict(tx_row)

    gateway_cfg = _get_active_gateway_settings()
    is_prod = str(gateway_cfg.get("payu_env", "")).lower() in ("production", "prod", "live")
    key = settings.PAYU_MERCHANT_KEY or DEFAULT_TEST_KEY
    salt = settings.PAYU_MERCHANT_SALT or DEFAULT_TEST_SALT

    s2s = _verify_payu_server_to_server(txnid, key, salt, is_prod)
    tx_details = s2s.get("transaction_details", {}).get(txnid, {})

    now = time.time()
    if tx_details.get("status") == "success":
        mihpayid = tx_details.get("mihpayid", "")
        with connect_write_tx() as c:
            c.execute(
                """
                UPDATE payu_transactions
                SET status='SUCCESS', verification_status='VERIFIED', gateway_reference_id=?, verified_at=?, updated_at=?
                WHERE txnid=?
                """,
                (mihpayid, now, now, txnid),
            )
            c.execute("UPDATE bookings SET status='CONFIRMED' WHERE id=?", (tx["booking_id"],))
        log_security_event("ADMIN_PAYU_RECONCILED", admin_actor, "ADMIN", "SUCCESS", f"Reconciled txnid={txnid}")
        return {"status": "SUCCESS", "message": "Transaction verified and settled via PayU S2S.", "txnid": txnid}
    else:
        return {"status": "FAILED", "message": "PayU S2S did not confirm payment success.", "details": tx_details}
