"""PayU v2 Hosted Checkout (non-seamless) sandbox integration.

Live mode is intentionally not implemented/enabled in this first phase.
All amounts are loaded from the server-side booking record.
"""
import hashlib
import hmac
import json
import logging
import time
import urllib.request
import uuid
from datetime import datetime, timezone
from decimal import Decimal, InvalidOperation
from typing import Any, Dict, Optional
from email.utils import format_datetime

try:
    from fastapi import APIRouter, Depends, Request
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
    class Request: pass
    def Depends(dependency=None): return dependency

try:
    from pydantic import BaseModel, Field
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for key, value in data.items():
                setattr(self, key, value)
    def Field(default=None, **kwargs): return default

from ...core.config import settings
from ...core.db import connect, connect_write_tx, lock_row_clause
from ...core.auth import HTTPException, get_current_user, check_owner_or_admin
from .payments import _record_paid_settlement_in_tx, _validate_booking_payable_state

router = APIRouter(prefix="/payu", tags=["PayU Hosted Checkout"])

PAYU_TEST_PAYMENT_URL = "https://apitest.payu.in/v2/payments"
PAYU_TEST_VERIFY_URL = "https://test.payu.in/v3/transaction"


class PayUCheckoutRequest(BaseModel):
    booking_id: str
    first_name: str
    phone: str
    address1: str
    city: str
    state: str
    zip_code: str
    last_name: Optional[str] = None


def _payu_test_credentials():
    key = str(getattr(settings, "PAYU_TEST_KEY", "") or "").strip()
    secret = str(getattr(settings, "PAYU_TEST_SALT", "") or "").strip()
    return key, secret


def _payu_authorization(body: str, date_header: str, merchant_key: str, merchant_salt: str) -> str:
    digest = hashlib.sha512(f"{body}|{date_header}|{merchant_salt}".encode("utf-8")).hexdigest()
    return f'hmac username="{merchant_key}", algorithm="sha512", headers="date", signature="{digest}"'


def _payu_post_json(url: str, payload: Dict[str, Any], merchant_key: str, merchant_salt: str,
                    extra_headers: Optional[Dict[str, str]] = None) -> Dict[str, Any]:
    body = json.dumps(payload, separators=(",", ":"), ensure_ascii=False)
    date_header = format_datetime(datetime.now(timezone.utc), usegmt=True)
    headers = {
        "Content-Type": "application/json",
        "Accept": "application/json",
        "date": date_header,
        "authorization": _payu_authorization(body, date_header, merchant_key, merchant_salt),
    }
    if extra_headers:
        headers.update(extra_headers)
    req = urllib.request.Request(url, data=body.encode("utf-8"), headers=headers, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=20) as response:
            result = json.loads(response.read().decode("utf-8"))
            if not isinstance(result, dict):
                raise ValueError("Unexpected PayU response")
            return result
    except HTTPException:
        raise
    except Exception as exc:
        logging.warning("PayU sandbox request failed: %s", type(exc).__name__)
        raise HTTPException(status_code=502, detail="PayU sandbox request failed. Check server logs and merchant test configuration.")


def _get_payu_verification(txn_id: str, merchant_key: str, merchant_salt: str) -> Dict[str, Any]:
    payload = {"txnId": [txn_id]}
    return _payu_post_json(
        PAYU_TEST_VERIFY_URL,
        payload,
        merchant_key,
        merchant_salt,
        extra_headers={"Info-Command": "verify_payment"},
    )


@router.get("/status")
async def payu_sandbox_status():
    key, salt = _payu_test_credentials()
    return {
        "gateway": "PAYU",
        "integration": "V2_HOSTED_CHECKOUT_NON_SEAMLESS",
        "environment": "SANDBOX_ONLY",
        "enabled": bool(getattr(settings, "PAYU_SANDBOX_ENABLED", False)),
        "test_key_present": bool(key),
        "test_salt_present": bool(salt),
        "live_payments_enabled": False,
        "notice": "Sandbox integration only. Production endpoints and live credentials are deliberately disabled.",
    }


@router.post("/checkout")
async def create_payu_checkout(
    req: PayUCheckoutRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    if not current_user or not current_user.get("user_id"):
        raise HTTPException(status_code=401, detail="Authentication required")
    if not bool(getattr(settings, "PAYU_SANDBOX_ENABLED", False)):
        raise HTTPException(status_code=503, detail="PayU sandbox checkout is disabled until test configuration is completed.")

    merchant_key, merchant_salt = _payu_test_credentials()
    callback_base = str(getattr(settings, "PAYU_CALLBACK_BASE_URL", "") or "").strip().rstrip("/")
    if not merchant_key or not merchant_salt:
        raise HTTPException(status_code=503, detail="PayU test merchant key and salt are not configured.")
    if not callback_base.startswith("https://"):
        raise HTTPException(status_code=503, detail="Set PAYU_CALLBACK_BASE_URL to the public HTTPS API base URL.")

    with connect() as conn:
        row = conn.execute("SELECT * FROM bookings WHERE id=?", (req.booking_id.strip(),)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Booking not found.")
        booking = dict(row)
        user_row = conn.execute("SELECT id, email FROM users WHERE id=?", (booking["user_id"],)).fetchone()
    check_owner_or_admin(booking["user_id"], current_user)
    _validate_booking_payable_state(booking, channel="PAYU")

    amount_inr = int(booking.get("amount_paid_inr") or 0)
    if amount_inr <= 0:
        raise HTTPException(status_code=400, detail="Booking amount must be greater than zero.")
    email = str((dict(user_row).get("email") if user_row else "") or current_user.get("email") or "").strip()
    if not email:
        raise HTTPException(status_code=400, detail="A verified customer email is required for PayU checkout.")
    phone = "".join(ch for ch in str(req.phone) if ch.isdigit())
    if len(phone) < 10:
        raise HTTPException(status_code=400, detail="A valid customer phone number is required.")
    if not all([req.first_name.strip(), req.address1.strip(), req.city.strip(), req.state.strip(), req.zip_code.strip()]):
        raise HTTPException(status_code=400, detail="Customer name and billing address fields are required.")

    txn_id = f"RIQ{int(time.time())}{uuid.uuid4().hex[:10]}".upper()[:50]
    callback_url = f"{callback_base}/api/v1/payu/callback"
    payload = {
        "accountId": merchant_key,
        "txnId": txn_id,
        "currency": "INR",
        "order": {
            "productInfo": str(booking.get("item_title") or "RoamingIQ Booking")[:100],
            "paymentChargeSpecification": {"price": float(Decimal(amount_inr).quantize(Decimal("0.01")))},
            "userDefinedFields": {"udf1": str(booking["id"])[:255], "udf2": "ROAMINGIQ"},
        },
        "billingDetails": {
            "firstName": req.first_name.strip()[:60],
            "lastName": (req.last_name or "").strip()[:60],
            "email": email[:100],
            "phone": phone[:20],
            "address1": req.address1.strip()[:255],
            "city": req.city.strip()[:50],
            "state": req.state.strip()[:50],
            "country": "India",
            "zipCode": req.zip_code.strip()[:20],
        },
        "callBackActions": {
            "successAction": callback_url,
            "failureAction": callback_url,
            "cancelAction": callback_url,
        },
        "additionalInfo": {
            "txnFlow": "nonseamless",
            "createOrder": True,
            "orderId": txn_id,
        },
    }
    response = _payu_post_json(PAYU_TEST_PAYMENT_URL, payload, merchant_key, merchant_salt)
    checkout_url = (((response.get("result") or {}).get("checkoutUrl")) or "").strip()
    if int(response.get("status") or 0) != 1 or not checkout_url.startswith("https://"):
        logging.warning("PayU sandbox did not return a valid checkout URL for txn %s", txn_id)
        raise HTTPException(status_code=502, detail="PayU did not return a valid hosted checkout URL.")

    with connect_write_tx() as conn:
        conn.execute(
            """
            INSERT INTO payment_orders (
                order_id, booking_id, user_id, gateway, amount_inr, amount_paise,
                currency, status, payment_id, mode, created_at, verified_at
            ) VALUES (?, ?, ?, 'PAYU', ?, ?, 'INR', 'CREATED', '', 'SANDBOX', ?, NULL)
            """,
            (txn_id, booking["id"], booking["user_id"], amount_inr, amount_inr * 100, time.time()),
        )
    return {
        "status": "SUCCESS",
        "gateway": "PAYU",
        "mode": "SANDBOX",
        "booking_id": booking["id"],
        "transaction_id": txn_id,
        "amount_inr": amount_inr,
        "currency": "INR",
        "checkout_url": checkout_url,
        "live_payments_enabled": False,
    }


@router.post("/callback")
async def payu_checkout_callback(request: Request):
    """PayU redirect callback. Never trusts the browser result; reconciles via PayU v3 API."""
    try:
        form = await request.form()
        callback = dict(form)
    except Exception:
        try:
            callback = await request.json()
        except Exception:
            callback = {}
    txn_id = str(callback.get("txnId") or callback.get("txnid") or "").strip()
    if not txn_id:
        raise HTTPException(status_code=400, detail="PayU transaction reference is missing.")

    with connect() as conn:
        order_row = conn.execute("SELECT * FROM payment_orders WHERE order_id=? AND gateway='PAYU'", (txn_id,)).fetchone()
    if not order_row:
        raise HTTPException(status_code=404, detail="PayU transaction not found.")

    merchant_key, merchant_salt = _payu_test_credentials()
    if not merchant_key or not merchant_salt:
        raise HTTPException(status_code=503, detail="PayU test credentials are not configured.")
    verification = _get_payu_verification(txn_id, merchant_key, merchant_salt)
    results = verification.get("result") or []
    if not isinstance(results, list) or not results:
        return {"status": "PENDING_VERIFICATION", "transaction_id": txn_id, "booking_id": order_row["booking_id"]}
    result = next((item for item in results if str(item.get("txnId") or "") == txn_id), results[0])
    gateway_status = str(result.get("status") or "").strip().lower()
    gateway_unmapped = str(result.get("unmappedStatus") or "").strip().lower()
    if int(verification.get("status") or 0) != 1 or gateway_status != "success" or gateway_unmapped not in ("captured", "success"):
        return {
            "status": "NOT_PAID",
            "gateway_status": gateway_status or "unknown",
            "transaction_id": txn_id,
            "booking_id": order_row["booking_id"],
        }

    expected_amount = Decimal(str(order_row["amount_inr"])).quantize(Decimal("0.01"))
    try:
        actual_amount = Decimal(str(result.get("amount"))).quantize(Decimal("0.01"))
    except (InvalidOperation, TypeError):
        raise HTTPException(status_code=400, detail="PayU verification returned an invalid amount.")
    if actual_amount != expected_amount or str(result.get("txnId") or "") != txn_id:
        raise HTTPException(status_code=400, detail="PayU verified transaction amount or reference does not match this booking.")
    mihpay_id = str(result.get("mihpayId") or "").strip()
    if not mihpay_id:
        raise HTTPException(status_code=400, detail="PayU verification did not return a payment reference.")

    now = time.time()
    with connect_write_tx() as conn:
        lock = lock_row_clause(conn)
        booking_row = conn.execute(f"SELECT * FROM bookings WHERE id=?{lock}", (order_row["booking_id"],)).fetchone()
        if not booking_row:
            raise HTTPException(status_code=404, detail="Booking not found.")
        booking = dict(booking_row)
        _validate_booking_payable_state(booking, channel="PAYU")
        locked_order = conn.execute(f"SELECT * FROM payment_orders WHERE order_id=?{lock}", (txn_id,)).fetchone()
        if not locked_order or locked_order["booking_id"] != booking["id"] or locked_order["user_id"] != booking["user_id"]:
            raise HTTPException(status_code=403, detail="PayU order does not belong to this booking.")
        if int(booking.get("amount_paid_inr") or 0) != int(order_row["amount_inr"]):
            raise HTTPException(status_code=400, detail="Booking amount changed after PayU checkout was created.")
        if str(booking.get("status") or "").upper() in ("PAID", "CONFIRMED"):
            if str(booking.get("reference_number") or "") == mihpay_id:
                return {"status": "PAID", "booking_id": booking["id"], "transaction_id": txn_id, "duplicate_prevented": True}
            raise HTTPException(status_code=409, detail="Booking was already paid using another transaction.")
        reused = conn.execute("SELECT order_id FROM payment_orders WHERE payment_id=? AND order_id<>?", (mihpay_id, txn_id)).fetchone()
        if reused:
            raise HTTPException(status_code=409, detail="PayU payment reference was already used.")
        conn.execute(
            "UPDATE bookings SET status='PAID', payment_mode='PAYU', reference_number=? WHERE id=?",
            (mihpay_id, booking["id"]),
        )
        conn.execute(
            "UPDATE payment_orders SET status='VERIFIED', payment_id=?, verified_at=? WHERE order_id=? AND gateway='PAYU'",
            (mihpay_id, now, txn_id),
        )
        _record_paid_settlement_in_tx(
            conn, booking, txn_id, "PAYU", mihpay_id,
            booking["user_id"], "PAYU_VERIFIED",
        )
    return {
        "status": "PAID",
        "booking_id": booking["id"],
        "transaction_id": txn_id,
        "payment_id": mihpay_id,
        "amount_inr": int(expected_amount),
        "gateway": "PAYU",
        "mode": "SANDBOX",
    }
