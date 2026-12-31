import asyncio
import concurrent.futures
import hashlib
import hmac
import json
import os
import tempfile
import time
import unittest
from unittest.mock import patch

from backend.app.main import app
from backend.app.core.auth import create_jwt_token, HTTPException
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db, connect_write_tx
from backend.app.api.endpoints import admin as admin_mod
from backend.app.api.endpoints import payments as payments_mod
from backend.app.api.endpoints import paypur as paypur_mod
from backend.app.api.endpoints.paypur import (
    AdminPayPurConfigUpdateRequest,
    PayPurCancelRequest,
    PayPurInitiateRequest,
    _process_paypur_settlement,
    _settle_paypur_transaction_atomically,
    admin_get_paypur_config,
    admin_list_paypur_transactions,
    admin_reconcile_paypur_transaction,
    admin_update_paypur_config,
    calculate_paypur_callback_signature,
    calculate_paypur_request_signature,
    cancel_paypur_payment,
    get_public_paypur_status,
    initiate_paypur_payment,
    paypur_callback_post,
    reconcile_pending_paypur_transactions_once,
)
from backend.database.migrations import migrate as migration_runner


class DummyURL:
    def __init__(self, url: str):
        self._url = url

    def rstrip(self, chars=None):
        return self._url.rstrip(chars)

    def __str__(self):
        return self._url


class DummyRequest:
    def __init__(self, form_data: dict, base_url: str = "https://api.roamingiq.in"):
        self._form = form_data
        self.base_url = DummyURL(base_url)
        self.query_params = {}

    async def form(self):
        return self._form


class TestPayPurCallbackParsing(unittest.IsolatedAsyncioTestCase):
    class JSONRequest(DummyRequest):
        async def body(self):
            return self.raw

    async def test_signed_amount_text_survives_json(self):
        for amount in ("99", "99.00", "99.50", "99.000000000000001"):
            sig = paypur_mod.calculate_paypur_callback_signature("t", "o", "paid", amount, "fixture")
            req = self.JSONRequest({})
            req.raw = ('{"order_id":"o","txn_id":"t","status":"paid","amount":'
                       + amount + ',"signature":"' + sig + '"}').encode()
            data = await paypur_mod._read_paypur_callback(req)
            self.assertEqual(data["amount"], amount)
            self.assertEqual(data["signature"], paypur_mod.calculate_paypur_callback_signature(
                data["txn_id"], data["order_id"], data["status"], data["amount"], "fixture"))

    async def test_reject_invalid_json_fields(self):
        for raw in (b'[]', b'{', b'{"signature":"x","amount":false}',
                    b'{"signature":"x","order_id":[]}', b'{"signature":"x","amount":NaN}'):
            req = self.JSONRequest({})
            req.raw = raw
            with self.assertRaises(HTTPException) as exc:
                await paypur_mod._read_paypur_callback(req)
            self.assertEqual(exc.exception.status_code, 400)

    async def test_existing_form_and_query(self):
        values = {"amount": "99.00", "signature": "abc"}
        self.assertEqual(await paypur_mod._read_paypur_callback(DummyRequest(values)), values)
        req = self.JSONRequest({})
        req.raw = b""
        req.query_params = values
        self.assertEqual(await paypur_mod._read_paypur_callback(req), values)


class _FakeHttpResponse:
    def __init__(self, payload: dict):
        self._bytes = json.dumps(payload).encode("utf-8")

    def __enter__(self):
        return self

    def __exit__(self, *args):
        return False

    def read(self):
        return self._bytes


class TestPayPurCriticalCorrectionsAndRegression(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        self._tmp_dir = tempfile.TemporaryDirectory()
        self.temp_db_path = os.path.join(self._tmp_dir.name, "paypur_test.db")
        self._orig_db_path = settings.DATABASE_PATH
        self._orig_db_url = settings.DATABASE_URL
        self._orig_enabled = settings.PAYPUR_ENABLED
        self._orig_key = settings.PAYPUR_API_KEY
        self._orig_secret = settings.PAYPUR_SIGNING_SECRET
        self._orig_base_url = settings.PAYPUR_BASE_URL
        self._orig_jwt = settings.JWT_SECRET_KEY

        settings.DATABASE_URL = ""
        settings.DATABASE_PATH = self.temp_db_path
        settings.PAYPUR_ENABLED = True
        settings.PAYPUR_API_KEY = "test_paypur_api_key_valid_123456"
        settings.PAYPUR_SIGNING_SECRET = "test_paypur_signing_secret_valid_987654"
        settings.PAYPUR_BASE_URL = "https://upi.paypur.in"
        settings.JWT_SECRET_KEY = "test_paypur_suite_jwt_secret_key"

        init_db()

        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES
                    ('user_paypur_test', 'traveler@roamingiq.in', 'hash', 'salt', 'Akash Traveler', 'CUSTOMER', 'ACTIVE', 1000),
                    ('user_other_test', 'other@roamingiq.in', 'hash', 'salt', 'Other Traveler', 'CUSTOMER', 'ACTIVE', 1000),
                    ('operator_paypur_test', 'op@roamingiq.in', 'hash', 'salt', 'Partner Operator', 'OPERATOR', 'ACTIVE', 1000),
                    ('admin_paypur_test', 'admin@roamingiq.in', 'hash', 'salt', 'Normal Admin', 'ADMIN', 'ACTIVE', 1000),
                    ('superadmin_paypur_test', 'super@roamingiq.in', 'hash', 'salt', 'Super Admin', 'SUPERADMIN', 'ACTIVE', 1000)
                """
            )
            c.execute(
                """
                INSERT OR REPLACE INTO packages (
                    id, title, destination, category, description, cover_image_url,
                    price_inr, discounted_price_inr, duration_days, duration_nights, status, created_at, updated_at
                ) VALUES (
                    'pkg_goa_paypur', 'Let''s Go Goa Group Expedition', 'Goa', 'PACKAGE', 'Expedition',
                    'https://img', 9375, 6375, 4, 3, 'PUBLISHED', 1000, 1000
                )
                """
            )
            c.execute(
                """
                INSERT OR REPLACE INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category, amount_paid_inr,
                    status, date, reference_number, guest_name, passenger_count, created_at, payment_gateway, payment_mode
                ) VALUES
                    ('bk_paypur_goa_1', 'user_paypur_test', 'op_roamingiq', 'pkg_goa_paypur', 'Let''s Go Goa Group Expedition', 'PACKAGE', 6375, 'PAYMENT_PENDING', '2026-12-25', 'REF_GOA_01', 'Akash Traveler', 1, 1000, 'LEGACY', 'UNPAID'),
                    ('bk_paypur_goa_2', 'user_paypur_test', 'op_roamingiq', 'pkg_goa_paypur', 'Second Goa Trip', 'PACKAGE', 6375, 'PAYMENT_PENDING', '2026-12-26', 'REF_GOA_02', 'Akash Traveler', 1, 1001, 'LEGACY', 'UNPAID'),
                    ('bk_paypur_conc', 'user_paypur_test', 'op_roamingiq', 'pkg_goa_paypur', 'Concurrent Goa Trip', 'PACKAGE', 6375, 'PAYMENT_PENDING', '2026-12-27', 'REF_GOA_03', 'Akash Traveler', 1, 1002, 'LEGACY', 'UNPAID'),
                    ('bk_paypur_delayed', 'user_paypur_test', 'op_roamingiq', 'pkg_goa_paypur', 'Delayed Reconcile Trip', 'PACKAGE', 6375, 'PAYMENT_PENDING', '2026-12-28', 'REF_GOA_04', 'Akash Traveler', 1, 1003, 'LEGACY', 'UNPAID'),
                    ('bk_historical_razorpay', 'user_paypur_test', 'op_roamingiq', 'pkg_goa_paypur', 'Historical Razorpay Trip', 'PACKAGE', 5000, 'CONFIRMED', '2026-01-01', 'REF_HIST_RZP', 'Akash Traveler', 1, 100, 'RAZORPAY', 'RAZORPAY_CARD'),
                    ('bk_historical_payu', 'user_paypur_test', 'op_roamingiq', 'pkg_goa_paypur', 'Historical PayU Trip', 'PACKAGE', 4200, 'CONFIRMED', '2026-01-02', 'REF_HIST_PAYU', 'Akash Traveler', 1, 101, 'PAYU', 'PAYU_UPI'),
                    ('bk_historical_upi', 'user_paypur_test', 'op_roamingiq', 'pkg_goa_paypur', 'Historical Direct UPI Trip', 'PACKAGE', 3100, 'CONFIRMED', '2026-01-03', 'REF_HIST_UPI', 'Akash Traveler', 1, 102, 'DIRECT_UPI', 'GOOGLE_PAY_DIRECT_UPI')
                """
            )

            c.execute("UPDATE bookings SET reservation_expires_at=? WHERE status='PAYMENT_PENDING'", (time.time()+1800,))

        self.customer = {"user_id": "user_paypur_test", "email": "traveler@roamingiq.in", "role": "CUSTOMER"}
        self.other_customer = {"user_id": "user_other_test", "email": "other@roamingiq.in", "role": "CUSTOMER"}
        self.customer_bearer = f"Bearer {create_jwt_token({'sub': 'user_paypur_test', 'user_id': 'user_paypur_test', 'role': 'CUSTOMER'})}"
        self.operator_bearer = f"Bearer {create_jwt_token({'sub': 'operator_paypur_test', 'user_id': 'operator_paypur_test', 'role': 'OPERATOR'})}"
        self.admin_bearer = f"Bearer {create_jwt_token({'sub': 'admin_paypur_test', 'user_id': 'admin_paypur_test', 'role': 'ADMIN'})}"
        self.superadmin_bearer = f"Bearer {create_jwt_token({'sub': 'superadmin_paypur_test', 'user_id': 'superadmin_paypur_test', 'role': 'SUPERADMIN'})}"

    def tearDown(self):
        settings.DATABASE_PATH = self._orig_db_path
        settings.DATABASE_URL = self._orig_db_url
        settings.PAYPUR_ENABLED = self._orig_enabled
        settings.PAYPUR_API_KEY = self._orig_key
        settings.PAYPUR_SIGNING_SECRET = self._orig_secret
        settings.PAYPUR_BASE_URL = self._orig_base_url
        settings.JWT_SECRET_KEY = self._orig_jwt
        self._tmp_dir.cleanup()

    async def test_cleared_bank_credit_requires_match_and_delivers_once(self):
        from pathlib import Path
        with connect() as c:
            c.execute((Path(__file__).parents[1]/"database/migrations/028_bank_credit_reviews.sql").read_text())
            c.execute("""UPDATE bookings SET category='MEMBERSHIP',item_id='plan_daily',sub_item_id='dest_goa',
                         amount_paid_inr=99,status='ACCEPTED' WHERE id='bk_paypur_delayed'""")
            provider={"txn_id":"provider_test","order_id":"test_order","upi_intent":"upi://pay?pa=test%40bank&pn=Fixture&am=99&tr=test_order&cu=INR"}
            c.execute("""INSERT INTO paypur_transactions(id,order_id,txn_id,booking_id,user_id,amount_inr,product_info,response_json,created_at,updated_at)
                         VALUES ('test_id','test_order','provider_test','bk_paypur_delayed','user_paypur_test',99,'pass',?,1,2)""",(json.dumps(provider),))
            c.execute("""INSERT INTO payment_orders(order_id,paypur_order_id,booking_id,user_id,gateway,amount_inr,amount_paise,mode,created_at)
                         VALUES ('ord_test','test_order','bk_paypur_delayed','user_paypur_test','PAYPUR',99,9900,'PROD',1)""")
        paypur_mod._flag_expiry("test_order")
        with self.assertRaises(HTTPException):
            await paypur_mod.apply_bank_credit("test_order",self.admin_bearer)
        with self.assertRaises(HTTPException):
            await paypur_mod.apply_bank_credit("test_order",self.superadmin_bearer)
        with connect() as c:
            c.execute("""INSERT INTO bank_credit_reviews VALUES ('test_order','provider_test','bk_paypur_delayed','123456789012',?,?,9800,'INR',3,'reviewer',4,'CLEARED',NULL,NULL)""",(hashlib.sha256(b"test@bank").hexdigest(),"a"*64))
        with self.assertRaises(HTTPException):
            await paypur_mod.apply_bank_credit("test_order",self.superadmin_bearer)
        with connect() as c:
            c.execute("UPDATE bank_credit_reviews SET amount_paise=9900")
        self.assertEqual((await paypur_mod.apply_bank_credit("test_order",self.superadmin_bearer))["status"],"BANK_SETTLED")
        self.assertTrue((await paypur_mod.apply_bank_credit("test_order",self.superadmin_bearer))["duplicate_prevented"])
        with connect() as c:
            for table in ("financial_ledger","invoices","membership_entitlements","payment_audit_logs"):
                self.assertEqual(c.execute(f"SELECT COUNT(*) FROM {table} WHERE booking_id='bk_paypur_delayed'").fetchone()[0],1)
            self.assertEqual(c.execute("SELECT status FROM paypur_transactions WHERE order_id='test_order'").fetchone()[0],"EXPIRED")
        self.assertTrue(payments_mod.has_destination_itinerary_access("user_paypur_test","dest_goa"))
        self.assertFalse(payments_mod.has_destination_itinerary_access("user_paypur_test","dest_pune"))

    async def test_01_all_legacy_payment_processing_endpoints_return_410_without_mutation(self):
        """All retired Razorpay, PayU, Direct UPI, Google Pay UPI, UTR, Observer, and Admin UPI config endpoints return HTTP 410."""
        legacy_calls = [
            ("create_payment_order", lambda: payments_mod.create_payment_order(payments_mod.CreateOrderRequest(booking_id="bk_paypur_goa_1", amount_inr=6375), current_user=self.customer)),
            ("verify_payment", lambda: payments_mod.verify_payment(payments_mod.VerifyPaymentRequest(booking_id="bk_paypur_goa_1", razorpay_order_id="o", razorpay_payment_id="p", razorpay_signature="s"), current_user=self.customer)),
            ("razorpay_webhook", lambda: payments_mod.razorpay_webhook(request=DummyRequest({}), x_razorpay_signature="sig")),
            ("initiate_direct_upi_payment", lambda: payments_mod.initiate_direct_upi_payment(payments_mod.DirectUpiInitiateRequest(booking_id="bk_paypur_goa_1", amount_inr=6375), current_user=self.customer)),
            ("submit_direct_upi_utr", lambda: payments_mod.submit_direct_upi_utr("tx123", payments_mod.DirectUpiUtrSubmitRequest(utr_number="123456789012"), current_user=self.customer)),
            ("reconcile_direct_upi_payment", lambda: payments_mod.reconcile_direct_upi_payment(payments_mod.BankReconcileRequest(transaction_id="tx123", utr_number="123456789012", credited_amount_inr=6375), authorization=self.admin_bearer)),
            ("admin_verify_direct_upi_payment", lambda: payments_mod.admin_verify_direct_upi_payment("tx123", payments_mod.AdminDirectUpiVerifyRequest(utr_number="123456789012", credited_amount_inr=6375), authorization=self.admin_bearer)),
            ("retired_payu_create_order", lambda: payments_mod.retired_payu_create_order()),
            ("retired_payu_verify", lambda: payments_mod.retired_payu_verify()),
            ("retired_payu_callback", lambda: payments_mod.retired_payu_callback()),
            ("retired_google_pay_upi_initiate", lambda: payments_mod.retired_google_pay_upi_initiate()),
            ("retired_google_pay_upi_response", lambda: payments_mod.retired_google_pay_upi_response()),
            ("retired_upi_observer_credit", lambda: payments_mod.retired_upi_observer_credit()),
            ("admin_post_upi_config", lambda: admin_mod.post_admin_upi_configuration_alias({"upi_id": "x@y", "live_payments_enabled": True}, authorization=self.admin_bearer)),
        ]

        http_exc_types = tuple({HTTPException, payments_mod.HTTPException, admin_mod.HTTPException})
        for name, coro_factory in legacy_calls:
            with self.assertRaises(http_exc_types, msg=f"{name} must raise HTTP 410") as ctx:
                await coro_factory()
            self.assertEqual(ctx.exception.status_code, 410, f"{name} returned {ctx.exception.status_code}")

        with connect() as c:
            bk = c.execute("SELECT status FROM bookings WHERE id='bk_paypur_goa_1'").fetchone()
            ledger_cnt = c.execute("SELECT COUNT(*) AS n FROM financial_ledger").fetchone()["n"]
        self.assertEqual(bk["status"], "PAYMENT_PENDING")
        self.assertEqual(ledger_cnt, 0)

    async def test_02_disabled_paypur_and_missing_credentials_rejected(self):
        """Disabled PAYPUR_ENABLED=False blocks initiation even with credentials; missing credentials also rejected (503)."""
        req_obj = DummyRequest({}, base_url="https://api.roamingiq.in")
        body = PayPurInitiateRequest(booking_id="bk_paypur_goa_1", category="PACKAGE")

        # 1. PAYPUR_ENABLED=False blocks initiation
        settings.PAYPUR_ENABLED = False
        with self.assertRaises(HTTPException) as disabled_ctx:
            await initiate_paypur_payment(req_obj, body, current_user=self.customer)
        self.assertEqual(disabled_ctx.exception.status_code, 503)
        self.assertIn("PAYPUR_ENABLED=false", disabled_ctx.exception.detail)

        # 2. PAYPUR_ENABLED=True with missing API key blocks initiation
        settings.PAYPUR_ENABLED = True
        settings.PAYPUR_API_KEY = ""
        with self.assertRaises(HTTPException) as missing_key_ctx:
            await initiate_paypur_payment(req_obj, body, current_user=self.customer)
        self.assertEqual(missing_key_ctx.exception.status_code, 503)
        self.assertIn("not configured", missing_key_ctx.exception.detail)

    def test_03_sandbox_checkout_route_absent(self):
        """Proves no sandbox checkout simulator route is registered in paypur.py or FastAPI routes."""
        routes = [getattr(r, "path", "") for r in getattr(app, "routes", [])]
        self.assertFalse(any("sandbox-checkout" in p for p in routes))

    async def test_04_request_signature_amount_format_and_callback_verification_matrix(self):
        """
        Tests:
        - Request HMAC-SHA256(order_id|amount|surl|furl) with 2-decimal server-authoritative amount
        - Invalid callback signature rejected
        - Wrong booking association rejected
        - Amount mismatch rejected
        - Callback signature alone insufficient when merchant-status fails (stays PENDING)
        - Failed and cancelled callbacks never confirm booking
        - Merchant-status verified callback confirms booking + ledger + invoice atomically
        """
        captured_request_payload = {}

        def _fake_urlopen(req, timeout=15):
            captured_request_payload["url"] = req.full_url
            captured_request_payload["key_header"] = req.get_header("X-paypur-key")
            captured_request_payload["body"] = json.loads(req.data.decode("utf-8"))
            return _FakeHttpResponse({"pay_url": "https://upi.paypur.in/pay/sess_001", "token": "secret_cancel_tok_001"})

        with patch("urllib.request.urlopen", side_effect=_fake_urlopen):
            init_res = await initiate_paypur_payment(
                DummyRequest({}),
                PayPurInitiateRequest(booking_id="bk_paypur_goa_1", amount_inr=1.0, category="PACKAGE"),
                current_user=self.customer,
            )

        order_id = init_res["order_id"]
        self.assertEqual(captured_request_payload["url"], "https://upi.paypur.in/api/merchant/init")
        self.assertEqual(captured_request_payload["key_header"], settings.PAYPUR_API_KEY)
        self.assertEqual(captured_request_payload["body"]["amount"], "6375.00")
        expected_req_sig = calculate_paypur_request_signature(
            order_id,
            "6375.00",
            captured_request_payload["body"]["surl"],
            captured_request_payload["body"]["furl"],
            settings.PAYPUR_SIGNING_SECRET,
        )
        self.assertEqual(captured_request_payload["body"]["signature"], expected_req_sig)

        # Cross-user status lookup (IDOR) MUST be blocked with 403
        with self.assertRaises(HTTPException) as idor_ctx:
            await get_public_paypur_status(order_id, current_user=self.other_customer)
        self.assertEqual(idor_ctx.exception.status_code, 403)

        # Owner status lookup succeeds
        own_status = await get_public_paypur_status(order_id, current_user=self.customer)
        self.assertEqual(own_status["status"], "INITIATED")

        # 1. Invalid signature -> INVALID_SIGNATURE
        bad_sig = _process_paypur_settlement({
            "order_id": order_id,
            "txn_id": "pp_txn_001",
            "status": "paid",
            "amount": "6375.00",
            "signature": "0" * 64,
        })
        self.assertEqual(bad_sig["status"], "INVALID_SIGNATURE")

        # 2. Wrong booking association -> BOOKING_MISMATCH
        sig_paid = calculate_paypur_callback_signature("pp_txn_001", order_id, "paid", "6375.00", settings.PAYPUR_SIGNING_SECRET)
        wrong_bk = _process_paypur_settlement({
            "order_id": order_id,
            "booking_id": "bk_paypur_goa_2",
            "txn_id": "pp_txn_001",
            "status": "paid",
            "amount": "6375.00",
            "signature": sig_paid,
        })
        self.assertEqual(wrong_bk["status"], "BOOKING_MISMATCH")

        # 3. Amount mismatch -> AMOUNT_MISMATCH
        sig_tamper_amt = calculate_paypur_callback_signature("pp_txn_001", order_id, "paid", "1.00", settings.PAYPUR_SIGNING_SECRET)
        amt_mismatch = _process_paypur_settlement({
            "order_id": order_id,
            "txn_id": "pp_txn_001",
            "status": "paid",
            "amount": "1.00",
            "signature": sig_tamper_amt,
        })
        self.assertEqual(amt_mismatch["status"], "AMOUNT_MISMATCH")

        # 4. Valid signature but merchant-status returns pending/unknown -> stays PENDING
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "pending", "txn_id": "pp_txn_001"}):
            pend_res = _process_paypur_settlement({
                "order_id": order_id,
                "txn_id": "pp_txn_001",
                "status": "paid",
                "amount": "6375.00",
                "signature": sig_paid,
            })
        self.assertEqual(pend_res["status"], "PENDING")

        # 5. Merchant-status amount mismatch -> stays PENDING (never settles)
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_001", "amount": "10.00"}):
            ms_mismatch = _process_paypur_settlement({
                "order_id": order_id,
                "txn_id": "pp_txn_001",
                "status": "paid",
                "amount": "6375.00",
                "signature": sig_paid,
            })
        self.assertEqual(ms_mismatch["status"], "PENDING")

        # 6. Failed callback for the same provider transaction -> FAILED, booking stays unpaid.
        # The preceding pending callback already bound this order to pp_txn_001; a different
        # provider txn_id must not be accepted as a terminal status for the same order.
        sig_failed = calculate_paypur_callback_signature("pp_txn_001", order_id, "failed", "6375.00", settings.PAYPUR_SIGNING_SECRET)
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "failed", "txn_id": "pp_txn_001", "order_id": order_id, "amount": "6375.00"}):
            fail_res = _process_paypur_settlement({
                "order_id": order_id,
                "txn_id": "pp_txn_001",
                "status": "failed",
                "amount": "6375.00",
                "signature": sig_failed,
            })
        self.assertEqual(fail_res["status"], "FAILED")

        # 6b. A failed callback with unavailable merchant verification must remain reconcilable.
        sig_unverified_fail = calculate_paypur_callback_signature(
            "pp_txn_unverified_fail", order_id, "failed", "6375.00", settings.PAYPUR_SIGNING_SECRET
        )
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": False, "error": "provider timeout"}):
            unverified_fail = _process_paypur_settlement({
                "order_id": order_id,
                "txn_id": "pp_txn_unverified_fail",
                "status": "failed",
                "amount": "6375.00",
                "signature": sig_unverified_fail,
            })
        self.assertEqual(unverified_fail["status"], "PENDING")
        with connect() as c:
            pending_after_unverified_fail = c.execute(
                "SELECT status FROM paypur_transactions WHERE order_id=?", (order_id,)
            ).fetchone()["status"]
        self.assertEqual(pending_after_unverified_fail, "PENDING")

        # 6c. Authenticated paid status must refer to the same transaction ID.
        mismatched_sig = calculate_paypur_callback_signature(
            "pp_txn_001", order_id, "paid", "6375.00", settings.PAYPUR_SIGNING_SECRET
        )
        with patch.object(
            paypur_mod,
            "_verify_paypur_merchant_status",
            return_value={"ok": True, "status": "paid", "txn_id": "different_provider_txn", "order_id": order_id, "amount": "6375.00"},
        ):
            mismatch_res = _process_paypur_settlement({
                "order_id": order_id,
                "txn_id": "pp_txn_001",
                "status": "paid",
                "amount": "6375.00",
                "signature": mismatched_sig,
            })
        self.assertEqual(mismatch_res["status"], "PENDING")

        # 7. Valid callback + authenticated merchant-status paid -> SUCCESS
        with patch.object(
            paypur_mod,
            "_verify_paypur_merchant_status",
            return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_001", "order_id": order_id, "amount": "6375.00"},
        ):
            ok_res = _process_paypur_settlement({
                "order_id": order_id,
                "txn_id": "pp_txn_001",
                "status": "paid",
                "amount": "6375.00",
                "signature": sig_paid,
            })
            self.assertEqual(ok_res["status"], "SUCCESS")
            self.assertEqual(ok_res["booking_status"], "CONFIRMED")

            # Duplicate callback -> idempotent, zero duplicate ledger entries
            dup_res = _process_paypur_settlement({
                "order_id": order_id,
                "txn_id": "pp_txn_001",
                "status": "paid",
                "amount": "6375.00",
                "signature": sig_paid,
            })
            self.assertTrue(dup_res.get("duplicate_prevented"))

        # Late failed callback MUST NOT downgrade already-verified payment
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "failed"}):
            late_res = _process_paypur_settlement({
                "order_id": order_id,
                "txn_id": "pp_txn_001",
                "status": "failed",
                "amount": "6375.00",
                "signature": calculate_paypur_callback_signature("pp_txn_001", order_id, "failed", "6375.00", settings.PAYPUR_SIGNING_SECRET),
            })
        self.assertEqual(late_res["status"], "SUCCESS")
        self.assertTrue(late_res.get("duplicate_prevented"))

        # Settled payment cannot be cancelled via PayPur cancel endpoint (cancellation != refund)
        with self.assertRaises(HTTPException) as cancel_paid_ctx:
            await cancel_paypur_payment(PayPurCancelRequest(txn_id=order_id), current_user=self.customer)
        self.assertEqual(cancel_paid_ctx.exception.status_code, 409)

        with connect() as c:
            bk = c.execute("SELECT status, payment_gateway FROM bookings WHERE id='bk_paypur_goa_1'").fetchone()
            ldg_cnt = c.execute("SELECT COUNT(*) AS n FROM financial_ledger WHERE booking_id='bk_paypur_goa_1'").fetchone()["n"]
            inv_cnt = c.execute("SELECT COUNT(*) AS n FROM invoices WHERE booking_id='bk_paypur_goa_1'").fetchone()["n"]
        self.assertEqual(bk["status"], "CONFIRMED")
        self.assertEqual(bk["payment_gateway"], "PAYPUR")
        self.assertEqual(ldg_cnt, 1)
        self.assertEqual(inv_cnt, 1)

        from backend.app.api.endpoints.bookings import get_booking_invoice
        document = await get_booking_invoice("bk_paypur_goa_1", self.customer)
        self.assertEqual(document["ticket"]["number"], "RIQ-bk_paypur_goa_1")
        with connect_write_tx() as c:
            c.execute("UPDATE paypur_transactions SET verification_status='PENDING' WHERE order_id=?", (order_id,))
        self.assertNotIn("ticket", await get_booking_invoice("bk_paypur_goa_1", self.customer))

    async def test_web_pass_and_activity_settlement(self):
        for plan, amount, days in [("plan_daily",99,1), ("plan_monthly",999,30),
                                   ("plan_six_month",4999,180), ("plan_yearly",10999,365),
                                   ("activity",500,0)]:
            category = "MEMBERSHIP" if days else "ACTIVITY"
            with connect_write_tx() as c:
                c.execute("""INSERT INTO bookings
                    (id,user_id,operator_id,item_id,item_title,category,amount_paid_inr,status,date,
                     reference_number,guest_name,passenger_count,created_at,payment_mode,reservation_expires_at,sub_item_id)
                    VALUES (?,?,?,?,?,?,?,'REQUESTED','2027-01-01',?,'Tester',1,?,'UNPAID',?,?)""",
                    (plan,self.customer["user_id"],"op_roamingiq",plan,plan,category,amount,plan,
                     time.time(),time.time()+1800,"goa" if days==1 else ""))
            self.assertEqual((await paypur_mod.refresh_booking_payment(plan, self.customer))["status"], "NO_ORDER")
            with self.assertRaises(HTTPException) as forbidden:
                await paypur_mod.refresh_booking_payment(plan, self.other_customer)
            self.assertEqual(forbidden.exception.status_code, 403)
            with patch("urllib.request.urlopen",return_value=_FakeHttpResponse({"pay_url":"https://upi.paypur.in/pay/fixture","txn_id":"txn_"+plan})) as provider:
                req = PayPurInitiateRequest(booking_id=plan,amount_inr=1)
                order = await initiate_paypur_payment(DummyRequest({}),req,self.customer)
                self.assertEqual(order,await initiate_paypur_payment(DummyRequest({}),req,self.customer))
                self.assertEqual(provider.call_count,1)
            self.assertEqual(order["amount_inr"],amount)
            with connect() as c:
                row = c.execute("SELECT txn_id FROM paypur_transactions WHERE order_id=?", (order["order_id"],)).fetchone()
                self.assertEqual(row["txn_id"], "txn_"+plan)
            with connect_write_tx() as c:
                c.execute("UPDATE paypur_transactions SET updated_at=? WHERE order_id=?", (time.time()-60, order["order_id"]))
            with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"status":"pending"}) as lookup:
                pending = await paypur_mod.refresh_booking_payment(plan, self.customer)
                self.assertEqual(lookup.call_args.args[0], "txn_"+plan)
                self.assertEqual(pending["status"], "INITIATED")
            evidence = dict(txn_id="txn_"+plan,order_id=order["order_id"],status="paid",amount=f"{amount}.00")
            signature = calculate_paypur_callback_signature(evidence["txn_id"],order["order_id"],"paid",evidence["amount"],settings.PAYPUR_SIGNING_SECRET)
            with patch.object(paypur_mod,"_verify_paypur_merchant_status",return_value=dict(evidence,ok=True)):
                if days == 1:
                    with connect_write_tx() as c:
                        c.execute("UPDATE paypur_transactions SET updated_at=? WHERE order_id=?", (time.time()-60, order["order_id"]))
                    response = await paypur_mod.refresh_booking_payment(plan, self.customer)
                    self.assertEqual(response["status"], "SUCCESS")
                    self.assertEqual(response["verification_status"], "VERIFIED")
                response = _process_paypur_settlement(dict(evidence,signature=signature))
                self.assertEqual(response["status"],"SUCCESS")
            with connect() as c:
                self.assertEqual(c.execute("SELECT COUNT(*) AS n FROM invoices WHERE booking_id=?",(plan,)).fetchone()["n"],1)
                if days:
                    self.assertEqual(c.execute("SELECT COUNT(*) AS n FROM membership_entitlements WHERE booking_id=? AND status='ACTIVE'", (plan,)).fetchone()["n"],1)
                    sub=c.execute("SELECT expires_at FROM user_subscriptions WHERE user_id=?",(self.customer["user_id"],)).fetchone()
                    if days==1:
                        self.assertIsNone(sub)
                        previous=time.time()
                    else:
                        self.assertAlmostEqual(sub["expires_at"]-previous,days*86400,delta=10)
                        previous=sub["expires_at"]

    async def test_05_backend_only_cancel_token_and_replayed_txn_id_protection(self):
        """Cancellation uses backend-stored cancel_token only, enforces ownership, and replayed txn_id across bookings is blocked."""
        # Initiate two separate orders for two bookings
        with patch("urllib.request.urlopen", return_value=_FakeHttpResponse({"pay_url": "https://upi.paypur.in/pay/o1", "token": "backend_tok_1"})):
            o1 = (await initiate_paypur_payment(DummyRequest({}), PayPurInitiateRequest(booking_id="bk_paypur_goa_1", category="PACKAGE"), current_user=self.customer))["order_id"]
        with patch("urllib.request.urlopen", return_value=_FakeHttpResponse({"pay_url": "https://upi.paypur.in/pay/o2", "token": "backend_tok_2"})):
            o2 = (await initiate_paypur_payment(DummyRequest({}), PayPurInitiateRequest(booking_id="bk_paypur_goa_2", category="PACKAGE"), current_user=self.customer))["order_id"]

        # Other user cannot cancel customer's payment
        with self.assertRaises(HTTPException) as unauth_cancel:
            await cancel_paypur_payment(PayPurCancelRequest(txn_id=o2, token="client_forged_tok"), current_user=self.other_customer)
        self.assertEqual(unauth_cancel.exception.status_code, 403)

        # Owner cancels o2: verify backend sends stored 'backend_tok_2' (ignoring client 'client_forged_tok') and refund_issued=False
        captured_cancel = {}
        def _fake_cancel(req, timeout=15):
            captured_cancel["url"] = req.full_url
            captured_cancel["body"] = json.loads(req.data.decode("utf-8"))
            return _FakeHttpResponse({"ok": True, "status": "cancelled"})

        with patch("urllib.request.urlopen", return_value=_FakeHttpResponse({"ok": False, "status": "rejected"})):
            with self.assertRaises(HTTPException) as rejected_cancel:
                await cancel_paypur_payment(PayPurCancelRequest(txn_id=o2, token="client_forged_tok"), current_user=self.customer)
        self.assertEqual(rejected_cancel.exception.status_code, 502)
        with connect() as c:
            status_after_rejection = c.execute(
                "SELECT status FROM paypur_transactions WHERE order_id=?", (o2,)
            ).fetchone()["status"]
        self.assertEqual(status_after_rejection, "INITIATED")

        with patch("urllib.request.urlopen", side_effect=_fake_cancel):
            cancel_res = await cancel_paypur_payment(PayPurCancelRequest(txn_id=o2, token="client_forged_tok"), current_user=self.customer)
        self.assertEqual(captured_cancel["url"], "https://upi.paypur.in/api/cancel")
        self.assertEqual(captured_cancel["body"]["token"], "backend_tok_2")
        self.assertEqual(cancel_res["status"], "CANCELLED")
        self.assertFalse(cancel_res["refund_issued"])

        # Settle o1 with txn_id='pp_shared_txn', then attempt replay on o2 -> REPLAY_REJECTED
        sig1 = calculate_paypur_callback_signature("pp_shared_txn", o1, "paid", "6375.00", settings.PAYPUR_SIGNING_SECRET)
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", side_effect=[{"ok": True, "status": "paid", "txn_id": "pp_shared_txn", "order_id": oid, "amount": "6375.00"} for oid in (o1, o2)]):
            r1 = _process_paypur_settlement({"order_id": o1, "txn_id": "pp_shared_txn", "status": "paid", "amount": "6375.00", "signature": sig1})
            self.assertEqual(r1["status"], "SUCCESS")

            sig2 = calculate_paypur_callback_signature("pp_shared_txn", o2, "paid", "6375.00", settings.PAYPUR_SIGNING_SECRET)
            r2 = _process_paypur_settlement({"order_id": o2, "txn_id": "pp_shared_txn", "status": "paid", "amount": "6375.00", "signature": sig2})
            self.assertEqual(r2["status"], "REPLAY_REJECTED")

    async def test_06_expired_package_reservation_cannot_start_paypur_checkout(self):
        """Expired package holds are cancelled and rejected before contacting PayPur."""
        with connect_write_tx() as c:
            c.execute(
                "UPDATE bookings SET reservation_expires_at=? WHERE id='bk_paypur_goa_1'",
                (time.time() - 5,),
            )
            c.execute(
                """
                INSERT INTO package_departures (
                    id, package_id, departure_date, available_slots, total_capacity, status
                ) VALUES ('dep_expired_initiate', 'pkg_goa_paypur', '2026-12-25', 4, 5, 'AVAILABLE')
                """
            )
        with self.assertRaises(HTTPException) as expired_ctx:
            await initiate_paypur_payment(
                DummyRequest({}),
                PayPurInitiateRequest(booking_id="bk_paypur_goa_1", category="PACKAGE"),
                current_user=self.customer,
            )
        self.assertEqual(expired_ctx.exception.status_code, 409)
        with connect() as c:
            booking = c.execute("SELECT status FROM bookings WHERE id='bk_paypur_goa_1'").fetchone()
            departure = c.execute("SELECT available_slots FROM package_departures WHERE id='dep_expired_initiate'").fetchone()
        self.assertEqual(booking["status"], "CANCELLED")
        self.assertEqual(departure["available_slots"], 5)

    def test_07_expired_package_reservation_cannot_be_settled_and_inventory_is_restored(self):
        """A verified PayPur payment arriving after the hold deadline cannot confirm the booking."""
        now = time.time()
        with connect_write_tx() as c:
            c.execute(
                "UPDATE bookings SET reservation_expires_at=? WHERE id='bk_paypur_goa_1'",
                (now - 5,),
            )
            c.execute(
                """
                INSERT INTO package_departures (
                    id, package_id, departure_date, available_slots, total_capacity, status
                ) VALUES ('dep_expired_paypur', 'pkg_goa_paypur', '2026-12-25', 4, 5, 'AVAILABLE')
                """
            )
            c.execute(
                """
                INSERT INTO paypur_transactions (
                    id, order_id, booking_id, user_id, amount_inr, currency,
                    product_info, firstname, email, phone, pay_url, cancel_token,
                    status, verification_status, created_at, updated_at
                ) VALUES (
                    'tx_expired', 'pp_ord_expired', 'bk_paypur_goa_1', 'user_paypur_test',
                    6375.0, 'INR', 'Goa', 'Akash', 't@r.in', '9876543210',
                    'https://upi.paypur.in/p', 'tok_exp', 'INITIATED',
                    'PENDING_VERIFICATION', ?, ?
                )
                """,
                (now - 20, now - 20),
            )

        result = _settle_paypur_transaction_atomically(
            order_id="pp_ord_expired",
            txn_id="pp_txn_expired",
            source="TEST",
            confirmed_by="TEST",
        )
        self.assertEqual(result["status"], "REJECTED")
        self.assertEqual(result["booking_status"], "CANCELLED")
        with connect() as c:
            booking = c.execute("SELECT status FROM bookings WHERE id='bk_paypur_goa_1'").fetchone()
            departure = c.execute("SELECT available_slots FROM package_departures WHERE id='dep_expired_paypur'").fetchone()
            tx = c.execute("SELECT verification_status FROM paypur_transactions WHERE order_id='pp_ord_expired'").fetchone()
        self.assertEqual(booking["status"], "CANCELLED")
        self.assertEqual(departure["available_slots"], 5)
        self.assertEqual(tx["verification_status"], "BOOKING_NOT_PAYABLE")

    def test_08_concurrent_settlement_creates_exactly_one_ledger_and_invoice(self):
        """Parallel settlement attempts on the same booking produce exactly one ledger entry and one invoice."""
        with connect_write_tx() as c:
            c.execute(
                """
                INSERT INTO paypur_transactions (
                    id, order_id, booking_id, user_id, amount_inr, currency,
                    product_info, firstname, email, phone, pay_url, cancel_token,
                    status, verification_status, created_at, updated_at
                ) VALUES ('tx_conc', 'pp_ord_conc', 'bk_paypur_conc', 'user_paypur_test', 6375.0, 'INR', 'Goa', 'Akash', 't@r.in', '9876543210', 'https://upi.paypur.in/p', 'tok_c', 'INITIATED', 'PENDING_VERIFICATION', 1000, 1000)
                """
            )
        sig = calculate_paypur_callback_signature("pp_txn_conc", "pp_ord_conc", "paid", "6375.00", settings.PAYPUR_SIGNING_SECRET)

        def _worker(idx: int):
            return _process_paypur_settlement({
                "event_id": f"evt_conc_{idx}",
                "order_id": "pp_ord_conc",
                "txn_id": "pp_txn_conc",
                "status": "paid",
                "amount": "6375.00",
                "signature": sig,
            })

        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_conc", "order_id": "pp_ord_conc", "amount": "6375.00"}):
            with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
                results = list(pool.map(_worker, range(6)))

        self.assertTrue(all(r["status"] == "SUCCESS" for r in results))
        with connect() as c:
            ldg_cnt = c.execute("SELECT COUNT(*) AS n FROM financial_ledger WHERE booking_id='bk_paypur_conc'").fetchone()["n"]
            inv_cnt = c.execute("SELECT COUNT(*) AS n FROM invoices WHERE booking_id='bk_paypur_conc'").fetchone()["n"]
        self.assertEqual(ldg_cnt, 1)
        self.assertEqual(inv_cnt, 1)

    async def test_web_return_owner_and_merchant_verification(self):
        with patch("urllib.request.urlopen",return_value=_FakeHttpResponse({"pay_url":"https://upi.paypur.in/pay/return"})):
            order = await initiate_paypur_payment(DummyRequest({}), PayPurInitiateRequest(booking_id="bk_paypur_delayed"), self.customer)
        oid = order["order_id"]
        with connect_write_tx() as c:
            c.execute("UPDATE paypur_transactions SET updated_at=1000 WHERE order_id=?", (oid,))
        status = dict(ok=True,status="paid",order_id=oid,txn_id="txn_return",amount="6375.00")
        with patch.object(paypur_mod,"_verify_paypur_merchant_status",return_value=status) as provider:
            with self.assertRaises(HTTPException) as unauthorized:
                await paypur_mod.refresh_web_payment(oid,self.other_customer)
            self.assertEqual(unauthorized.exception.status_code,403)
            provider.assert_not_called()
            for _ in range(2):
                result=await paypur_mod.refresh_web_payment(oid,self.customer)
                self.assertEqual(result["verification_status"],"VERIFIED")
            self.assertEqual(provider.call_count,1)

    async def test_09_app_closure_delayed_reconciliation_and_admin_reconciliation_shared_atomic_service(self):
        """App closure / missed callback is recovered by background worker & admin reconcile stays idempotent with zero duplicate ledger rows."""
        with connect_write_tx() as c:
            c.execute(
                """
                INSERT INTO paypur_transactions (
                    id, order_id, booking_id, user_id, amount_inr, currency,
                    product_info, firstname, email, phone, pay_url, cancel_token,
                    status, verification_status, created_at, updated_at
                ) VALUES ('tx_delay', 'pp_ord_delay', 'bk_paypur_delayed', 'user_paypur_test', 6375.0, 'INR', 'Goa', 'Akash', 't@r.in', '9876543210', 'https://upi.paypur.in/p', 'tok_d', 'INITIATED', 'PENDING_VERIFICATION', 1000, 1000)
                """
            )

        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_delay", "order_id": "pp_ord_delay", "amount": "6375.00"}):
            bg_results = reconcile_pending_paypur_transactions_once()
            self.assertTrue(any(r["order_id"] == "pp_ord_delay" and r["status"] == "SUCCESS" for r in bg_results))

            # Subsequent Admin manual reconcile on the same order is idempotent
            adm_res = await admin_reconcile_paypur_transaction("pp_ord_delay", authorization=self.admin_bearer)
            self.assertEqual(adm_res["status"], "SUCCESS")
            self.assertTrue(adm_res.get("duplicate_prevented"))

        with connect() as c:
            bk = c.execute("SELECT status FROM bookings WHERE id='bk_paypur_delayed'").fetchone()
            ldg_cnt = c.execute("SELECT COUNT(*) AS n FROM financial_ledger WHERE booking_id='bk_paypur_delayed'").fetchone()["n"]
        self.assertEqual(bk["status"], "CONFIRMED")
        self.assertEqual(ldg_cnt, 1)

    async def test_10_admin_and_superadmin_governance_secret_redaction_and_historical_preservation(self):
        """
        - Customers and operators are blocked from PayPur admin endpoints (403).
        - Normal admins can inspect masked config and transactions, but CANNOT modify sensitive PayPur gateway config (403).
        - Only SUPERADMIN can update gateway settings, and SSRF/non-HTTPS base URLs are rejected (400).
        - API keys, signing secrets, and cancel_token are NEVER leaked in API responses.
        - Historical Razorpay, PayU, and Direct UPI bookings remain readable with original classifications intact.
        """
        with connect_write_tx() as c:
            c.execute(
                """
                INSERT INTO paypur_transactions (
                    id, order_id, booking_id, user_id, amount_inr, currency,
                    product_info, firstname, email, phone, pay_url, cancel_token,
                    status, verification_status, response_json, created_at, updated_at
                ) VALUES ('tx_sec', 'pp_ord_sec', 'bk_paypur_goa_1', 'user_paypur_test', 6375.0, 'INR', 'Goa', 'Akash', 't@r.in', '9876543210', 'https://upi.paypur.in/p', 'top_secret_cancel_token', 'INITIATED', 'PENDING_VERIFICATION', '{"pay_url":"https://upi.paypur.in/p","token":"top_secret_cancel_token"}', 1000, 1000)
                """
            )

        # Customer & Operator blocked on config & transactions
        for bad_bearer in (self.customer_bearer, self.operator_bearer):
            with self.assertRaises(HTTPException) as cm_cfg:
                await admin_get_paypur_config(authorization=bad_bearer)
            self.assertEqual(cm_cfg.exception.status_code, 403)
            with self.assertRaises(HTTPException) as cm_upd:
                await admin_update_paypur_config(AdminPayPurConfigUpdateRequest(paypur_enabled=False, paypur_base_url="https://upi.paypur.in"), authorization=bad_bearer)
            self.assertEqual(cm_upd.exception.status_code, 403)

        # Normal ADMIN can read masked config (no raw secrets) & list transactions (no cancel_token)
        cfg = await admin_get_paypur_config(authorization=self.admin_bearer)
        serialized_cfg = json.dumps(cfg)
        self.assertNotIn(settings.PAYPUR_API_KEY, serialized_cfg)
        self.assertNotIn(settings.PAYPUR_SIGNING_SECRET, serialized_cfg)
        self.assertEqual(cfg["primary_gateway"], "PAYPUR")

        tx_list = await admin_list_paypur_transactions(status=None, limit=50, offset=0, authorization=self.admin_bearer)
        serialized_tx = json.dumps(tx_list)
        self.assertNotIn("top_secret_cancel_token", serialized_tx)
        self.assertNotIn("cancel_token", tx_list["transactions"][0])

        # Normal ADMIN CANNOT modify sensitive PayPur gateway config (SUPERADMIN required)
        with self.assertRaises(HTTPException) as normal_adm_upd:
            await admin_update_paypur_config(
                AdminPayPurConfigUpdateRequest(paypur_enabled=False, paypur_base_url="https://upi.paypur.in"),
                authorization=self.admin_bearer,
            )
        self.assertEqual(normal_adm_upd.exception.status_code, 403)

        # SUPERADMIN SSRF/non-HTTPS base URL rejected
        with self.assertRaises(HTTPException) as ssrf_ctx:
            await admin_update_paypur_config(
                AdminPayPurConfigUpdateRequest(paypur_enabled=False, paypur_base_url="http://127.0.0.1:8000"),
                authorization=self.superadmin_bearer,
            )
        self.assertEqual(ssrf_ctx.exception.status_code, 400)

        # SUPERADMIN valid update succeeds while keeping legacy payu_enabled=0
        upd = await admin_update_paypur_config(
            AdminPayPurConfigUpdateRequest(paypur_enabled=False, paypur_base_url="https://upi.paypur.in"),
            authorization=self.superadmin_bearer,
        )
        self.assertEqual(upd["status"], "SUCCESS")
        # Admin configuration must persist and be reflected by the GET endpoint.
        cfg_after_update = await admin_get_paypur_config(authorization=self.admin_bearer)
        self.assertFalse(cfg_after_update["paypur_enabled"])
        self.assertEqual(cfg_after_update["paypur_base_url"], "https://upi.paypur.in")
        with connect() as c:
            persisted_cfg = c.execute(
                "SELECT paypur_enabled, paypur_base_url FROM payment_gateway_settings WHERE id='global_gateway_config'"
            ).fetchone()
        self.assertEqual(persisted_cfg["paypur_enabled"], 0)
        self.assertEqual(persisted_cfg["paypur_base_url"], "https://upi.paypur.in")

        # Historical payment history remains readable and preserves RAZORPAY, PAYU, DIRECT_UPI classifications
        history = await payments_mod.get_payment_history("user_paypur_test", current_user=self.customer)
        by_id = {row["id"]: row for row in history}
        self.assertEqual(by_id["bk_historical_razorpay"]["payment_gateway"], "RAZORPAY")
        self.assertEqual(by_id["bk_historical_payu"]["payment_gateway"], "PAYU")
        self.assertEqual(by_id["bk_historical_upi"]["payment_gateway"], "DIRECT_UPI")

        # Callback HTML escapes XSS payloads safely
        xss_req = DummyRequest({"order_id": '"><script>alert(1)</script>', "txn_id": "t", "status": "failed", "amount": "1", "signature": "bad"})
        html_resp = await paypur_callback_post(xss_req)
        html_content = html_resp.body.decode("utf-8")
        self.assertNotIn('"><script>alert(1)</script>', html_content)

    def test_11_migrations_001_to_latest_fresh_and_upgrade_safety(self):
        """Validates the ordered migrations through the latest ordered migration are strictly additive and apply cleanly to a fresh SQLite DB while preserving historical rows."""
        self.assertEqual(migration_runner.run_migration(validate_only=True), 0)
        with tempfile.TemporaryDirectory() as mig_dir:
            fresh_db = os.path.join(mig_dir, "fresh_migrations.db")
            orig = settings.DATABASE_PATH
            settings.DATABASE_PATH = fresh_db
            try:
                rc = migration_runner.run_migration(apply=True)
                self.assertEqual(rc, 0)
                # Re-running apply is idempotent (0 failures, all skipped)
                rc_again = migration_runner.run_migration(apply=True)
                self.assertEqual(rc_again, 0)
                with connect() as c:
                    applied = c.execute("SELECT COUNT(*) AS n FROM schema_migrations").fetchone()["n"]
                self.assertEqual(applied, len(migration_runner.discover_migration_files()))
            finally:
                settings.DATABASE_PATH = orig


if __name__ == "__main__":
    unittest.main()


class TestProviderUpiIntent(unittest.TestCase):
    def test_provider_intent_bound_to_price_and_order(self):
        order = "pp_ord_abcdef0123456789"
        uri = "upi://pay?pa=merchant%40upi&pn=Merchant&am=99.00&cu=INR&tr=" + order
        provider = {"order_id": order, "upi_intent": uri}
        self.assertEqual(paypur_mod._validated_upi_intent(provider, order, 99), uri)
        for changed in (uri.replace("99.00","1.00"), uri.replace("INR","USD"),
                        uri.replace("upi://pay","https://pay"), uri+"&am=99",
                        uri.replace(order,"other"), uri.replace("99.00","NaN")):
            self.assertIsNone(paypur_mod._validated_upi_intent({**provider,"upi_intent":changed},order,99))
        self.assertIsNone(paypur_mod._validated_upi_intent({**provider,"order_id":"other"},order,99))
        self.assertIsNone(paypur_mod._validated_upi_intent({"order_id":order},order,99))
