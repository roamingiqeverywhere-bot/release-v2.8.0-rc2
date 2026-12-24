import unittest
import json
import tempfile
import os
import hmac
import hashlib
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.app.api.endpoints.admin import get_admin_razorpay_status, list_admin_payment_transactions
from backend.app.api.endpoints.payments import (
    credentials_status,
    get_upi_config_in_payments,
    create_payment_order,
    verify_payment,
    get_payment_history,
    razorpay_webhook,
    CreateOrderRequest,
    VerifyPaymentRequest
)
from backend.app.core.auth import HTTPException

class DummyRequest:
    def __init__(self, body_bytes: bytes):
        self._body_bytes = body_bytes

    async def body(self):
        return self._body_bytes

class TestPaymentsModule(unittest.IsolatedAsyncioTestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp_db = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        cls.temp_db_path = cls.temp_db.name
        cls.temp_db.close()
        settings.DATABASE_PATH = cls.temp_db_path
        cls.original_environment = settings.ENVIRONMENT
        cls.original_key_id = settings.RAZORPAY_KEY_ID
        cls.original_key_secret = settings.RAZORPAY_KEY_SECRET
        cls.original_webhook_secret = settings.RAZORPAY_WEBHOOK_SECRET
        cls.original_checkout_enabled = settings.RAZORPAY_CHECKOUT_ENABLED
        settings.ENVIRONMENT = "preview"
        settings.RAZORPAY_CHECKOUT_ENABLED = False
        settings.RAZORPAY_KEY_ID = ""
        settings.RAZORPAY_KEY_SECRET = ""
        settings.RAZORPAY_WEBHOOK_SECRET = "unit-test-webhook-secret"

        init_db()

        # Seed test customer user and booking
        with connect() as c:
            c.execute("""
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES ('user_pay_test', 'paytest@roamingiq.in', 'hash', 'salt', 'Payment Tester', 'CUSTOMER', 'ACTIVE', 1000)
            """)
            c.execute("""
                INSERT OR REPLACE INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at, payment_gateway)
                VALUES ('bk_test_pay_1', 'user_pay_test', 'op_1', 'pkg_goa_group', 'Goa Group Trip', 'PACKAGE', 6499, 'PAID', '2026-11-28', 'REF123', 'Payment Tester', 1000, 'LEGACY')
            """)
            c.execute("""
                INSERT OR REPLACE INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
                VALUES ('bk_test_pay_pending', 'user_pay_test', 'op_1', 'pkg_goa_group', 'Goa Group Trip', 'PACKAGE', 6499, 'PAYMENT_PENDING', '2027-01-15', '', 'Payment Tester', 1001)
            """)
            c.execute("""
                INSERT OR REPLACE INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
                VALUES ('bk_test_pay_webhook', 'user_pay_test', 'op_1', 'pkg_goa_group', 'Goa Group Trip', 'PACKAGE', 6499, 'PAYMENT_PENDING', '2027-01-16', '', 'Payment Tester', 1002)
            """)

    @classmethod
    def tearDownClass(cls):
        settings.ENVIRONMENT = cls.original_environment
        settings.RAZORPAY_KEY_ID = cls.original_key_id
        settings.RAZORPAY_KEY_SECRET = cls.original_key_secret
        settings.RAZORPAY_WEBHOOK_SECRET = cls.original_webhook_secret
        settings.RAZORPAY_CHECKOUT_ENABLED = cls.original_checkout_enabled
        if os.path.exists(cls.temp_db_path):
            try:
                os.unlink(cls.temp_db_path)
            except Exception:
                pass

    async def test_admin_payment_history_handles_missing_payu_table_and_deduplicates_paypur(self):
        with connect() as c:
            c.execute("DELETE FROM payment_orders")
            c.execute("DELETE FROM paypur_transactions")
            c.execute(
                """INSERT INTO payment_orders (
                    order_id, booking_id, user_id, gateway, amount_inr, amount_paise,
                    currency, status, payment_id, mode, created_at, verified_at,
                    paypur_order_id, paypur_txn_id
                ) VALUES (?, ?, ?, 'PAYPUR', 2500, 250000, 'INR', 'CREATED', '',
                          'PROD', 1000, NULL, ?, '')""",
                ("po_mirror_1", "bk_mirror_1", "user_pay_test", "pp_order_1"),
            )
            c.execute(
                """INSERT INTO paypur_transactions (
                    id, order_id, booking_id, user_id, amount_inr, currency,
                    product_info, created_at, updated_at
                ) VALUES (?, ?, ?, ?, 2500, 'INR', 'Goa package', 1000, 1000)""",
                ("pt_mirror_1", "pp_order_1", "bk_mirror_1", "user_pay_test"),
            )
            c.execute("DROP TABLE payu_transactions")

        result = await list_admin_payment_transactions()
        self.assertEqual(result["total"], 1)
        self.assertEqual(len(result["transactions"]), 1)
        self.assertEqual(result["transactions"][0]["gateway"], "PAYPUR")
        self.assertEqual(result["transactions"][0]["booking_id"], "bk_mirror_1")

    async def test_01_credentials_status(self):
        res = await credentials_status()
        self.assertEqual(res["gateway"], "RAZORPAY")
        self.assertFalse(res.get("checkout_enabled"))
        self.assertEqual(res.get("mode"), "STANDBY_DISABLED")
        self.assertIn("key_id_configured", res)
        self.assertIn("key_secret_configured", res)
        self.assertIn("webhook_secret_configured", res)
        self.assertNotIn("key_secret", res)
        self.assertNotIn("webhook_secret", res)

    async def test_status_never_claims_live_when_lifecycle_routes_are_retired(self):
        previous = (
            settings.ENVIRONMENT,
            settings.RAZORPAY_KEY_ID,
            settings.RAZORPAY_KEY_SECRET,
            settings.RAZORPAY_WEBHOOK_SECRET,
            settings.RAZORPAY_CHECKOUT_ENABLED,
        )
        try:
            settings.ENVIRONMENT = "production"
            settings.RAZORPAY_KEY_ID = "rzp_live_presence_only"
            settings.RAZORPAY_KEY_SECRET = "configured-but-not-returned"
            settings.RAZORPAY_WEBHOOK_SECRET = "configured-but-not-returned"
            settings.RAZORPAY_CHECKOUT_ENABLED = True
            public_status = await credentials_status()
            admin_status = await get_admin_razorpay_status()
            for status in (public_status, admin_status):
                self.assertFalse(status["checkout_enabled"])
                self.assertEqual(status["mode"], "STANDBY_DISABLED")
                self.assertTrue(status["merchant_configured"])
                self.assertNotIn("key_secret", status)
                self.assertNotIn("webhook_secret", status)
        finally:
            (
                settings.ENVIRONMENT,
                settings.RAZORPAY_KEY_ID,
                settings.RAZORPAY_KEY_SECRET,
                settings.RAZORPAY_WEBHOOK_SECRET,
                settings.RAZORPAY_CHECKOUT_ENABLED,
            ) = previous

    async def test_legacy_gateway_status_reports_no_active_gateway(self):
        status = await get_upi_config_in_payments()
        self.assertTrue(status["gateway_retired"])
        self.assertEqual(status["active_gateway"], "NONE")
        self.assertEqual(status["target_gateway"], "RAZORPAY")
        self.assertFalse(status["live_payments_enabled"])

    async def test_02_create_order_remains_disabled(self):
        with self.assertRaises(HTTPException) as ctx:
            await create_payment_order(
                CreateOrderRequest(booking_id="bk_test_pay_pending", amount_inr=1, currency="INR"),
                current_user={"user_id": "user_pay_test", "role": "CUSTOMER"},
            )
        self.assertEqual(ctx.exception.status_code, 410)
    async def test_03_payment_verification_remains_disabled(self):
        req = VerifyPaymentRequest(
            booking_id="bk_test_pay_pending",
            razorpay_order_id="order_test_disabled",
            razorpay_payment_id="pay_test_disabled",
            razorpay_signature="test_sig",
        )
        with self.assertRaises(HTTPException) as ctx:
            await verify_payment(req, current_user={"user_id": "user_pay_test", "role": "CUSTOMER"})
        self.assertEqual(ctx.exception.status_code, 410)
    async def test_04_webhook_processing_remains_disabled(self):
        body = json.dumps({"event": "payment.captured", "event_id": "evt_disabled"}).encode("utf-8")
        signature = hmac.new(settings.RAZORPAY_WEBHOOK_SECRET.encode("utf-8"), body, hashlib.sha256).hexdigest()
        with self.assertRaises(HTTPException) as ctx:
            await razorpay_webhook(DummyRequest(body), x_razorpay_signature=signature)
        self.assertEqual(ctx.exception.status_code, 410)
    async def test_06_production_checkout_remains_disabled(self):
        previous = (settings.ENVIRONMENT, settings.RAZORPAY_KEY_ID, settings.RAZORPAY_KEY_SECRET, settings.RAZORPAY_CHECKOUT_ENABLED)
        try:
            settings.ENVIRONMENT = "production"
            settings.RAZORPAY_KEY_ID = "rzp_live_test_key"
            settings.RAZORPAY_KEY_SECRET = "test-secret"
            settings.RAZORPAY_CHECKOUT_ENABLED = False
            with self.assertRaises(HTTPException) as ctx:
                await create_payment_order(
                    CreateOrderRequest(booking_id="bk_test_pay_pending", amount_inr=6499, currency="INR"),
                    current_user={"user_id": "user_pay_test", "role": "CUSTOMER"},
                )
            self.assertEqual(ctx.exception.status_code, 410)
        finally:
            settings.ENVIRONMENT, settings.RAZORPAY_KEY_ID, settings.RAZORPAY_KEY_SECRET, settings.RAZORPAY_CHECKOUT_ENABLED = previous
    async def test_07_webhook_processing_disabled_even_for_invalid_signature(self):
        body = json.dumps({"event": "payment.failed", "event_id": "evt_bad_signature"}).encode("utf-8")
        with self.assertRaises(HTTPException) as ctx:
            await razorpay_webhook(DummyRequest(body), x_razorpay_signature="invalid")
        self.assertEqual(ctx.exception.status_code, 410)
    async def test_08_payment_history(self):
        owner = {"user_id": "user_pay_test", "role": "CUSTOMER"}
        res = await get_payment_history("user_pay_test", current_user=owner)
        self.assertTrue(len(res) >= 1)
        # History is newest-first; the newer pending booking must not hide the
        # older settled booking. Assert the historical paid record by identity.
        paid_rows = [row for row in res if row.get("id") == "bk_test_pay_1"]
        self.assertEqual(len(paid_rows), 1)
        self.assertEqual(paid_rows[0]["status"], "PAID")

        with self.assertRaises(HTTPException) as ctx_other:
            await get_payment_history("user_pay_test", current_user={"user_id": "intruder", "role": "CUSTOMER"})
        self.assertEqual(ctx_other.exception.status_code, 403)

if __name__ == "__main__":
    unittest.main()
