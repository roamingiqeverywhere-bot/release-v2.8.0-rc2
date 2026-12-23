import unittest
import json
import tempfile
import os
import hmac
import hashlib
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.app.api.endpoints.payments import (
    credentials_status,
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
            c.execute("""
                INSERT OR REPLACE INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
                VALUES ('bk_test_pay_production_gate', 'user_pay_test', 'op_1', 'pkg_goa_group', 'Goa Group Trip', 'PACKAGE', 6499, 'PAYMENT_PENDING', '2027-01-17', '', 'Payment Tester', 1003)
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

    async def test_02_create_order_uses_server_amount_and_persists(self):
        req = CreateOrderRequest(booking_id="bk_test_pay_pending", amount_inr=1, currency="INR")
        owner = {"user_id": "user_pay_test", "role": "CUSTOMER"}
        result = await create_payment_order(req, current_user=owner)
        self.assertEqual(result["status"], "SUCCESS")
        self.assertEqual(result["amount_inr"], 6499)
        self.assertEqual(result["amount_paise"], 649900)
        self.assertEqual(result["mode"], "TEST_SIMULATION")
        self.assertTrue(result["order_id"].startswith("order_test_"))
        with connect() as c:
            order = c.execute("SELECT * FROM payment_orders WHERE order_id=?", (result["order_id"],)).fetchone()
        self.assertIsNotNone(order)
        self.assertEqual(order["booking_id"], "bk_test_pay_pending")
        self.assertEqual(order["amount_paise"], 649900)

    async def test_03_verify_payment_test_simulation(self):
        owner = {"user_id": "user_pay_test", "role": "CUSTOMER"}
        order = await create_payment_order(
            CreateOrderRequest(booking_id="bk_test_pay_pending", amount_inr=6499, currency="INR"),
            current_user=owner,
        )
        req = VerifyPaymentRequest(
            booking_id="bk_test_pay_pending",
            razorpay_order_id=order["order_id"],
            razorpay_payment_id="pay_test_9999",
            razorpay_signature="test_sig"
        )
        result = await verify_payment(req, current_user=owner)
        self.assertEqual(result["status"], "success")
        self.assertEqual(result["booking_status"], "PAID")
        with connect() as c:
            booking = c.execute("SELECT status, payment_mode, reference_number FROM bookings WHERE id='bk_test_pay_pending'").fetchone()
        self.assertEqual(booking["status"], "PAID")
        self.assertEqual(booking["payment_mode"], "RAZORPAY")
        self.assertEqual(booking["reference_number"], "pay_test_9999")

    async def test_04_webhook_signature_and_idempotency(self):
        owner = {"user_id": "user_pay_test", "role": "CUSTOMER"}
        order = await create_payment_order(
            CreateOrderRequest(booking_id="bk_test_pay_webhook", amount_inr=6499, currency="INR"),
            current_user=owner,
        )
        event_id = "evt_captured_test_001"
        payload = {
            "event": "payment.captured",
            "event_id": event_id,
            "payload": {
                "payment": {
                    "entity": {
                        "id": "pay_wh_captured_100",
                        "order_id": order["order_id"],
                        "amount": 649900,
                        "currency": "INR",
                        "status": "captured",
                        "notes": {"booking_id": "bk_test_pay_webhook"}
                    }
                }
            }
        }
        body_bytes = json.dumps(payload).encode("utf-8")
        signature = hmac.new(settings.RAZORPAY_WEBHOOK_SECRET.encode("utf-8"), body_bytes, hashlib.sha256).hexdigest()
        req = DummyRequest(body_bytes)
        result = await razorpay_webhook(req, x_razorpay_signature=signature)
        self.assertEqual(result["status"], "processed")
        duplicate = await razorpay_webhook(req, x_razorpay_signature=signature)
        self.assertEqual(duplicate["status"], "duplicate_skipped")
        with connect() as c:
            booking = c.execute("SELECT status, payment_mode, reference_number FROM bookings WHERE id='bk_test_pay_webhook'").fetchone()
        self.assertEqual(booking["status"], "PAID")
        self.assertEqual(booking["payment_mode"], "RAZORPAY")
        self.assertEqual(booking["reference_number"], "pay_wh_captured_100")

    async def test_06_production_checkout_requires_explicit_activation(self):
        previous = (settings.ENVIRONMENT, settings.RAZORPAY_KEY_ID, settings.RAZORPAY_KEY_SECRET, settings.RAZORPAY_CHECKOUT_ENABLED)
        try:
            settings.ENVIRONMENT = "production"
            settings.RAZORPAY_KEY_ID = "rzp_live_test_key"
            settings.RAZORPAY_KEY_SECRET = "test-secret"
            settings.RAZORPAY_CHECKOUT_ENABLED = False
            with self.assertRaises(HTTPException) as ctx:
                await create_payment_order(
                    CreateOrderRequest(booking_id="bk_test_pay_production_gate", amount_inr=6499, currency="INR"),
                    current_user={"user_id": "user_pay_test", "role": "CUSTOMER"},
                )
            self.assertEqual(ctx.exception.status_code, 503)
            self.assertIn("disabled", str(ctx.exception.detail).lower())
        finally:
            settings.ENVIRONMENT, settings.RAZORPAY_KEY_ID, settings.RAZORPAY_KEY_SECRET, settings.RAZORPAY_CHECKOUT_ENABLED = previous

    async def test_07_webhook_rejects_invalid_signature(self):
        payload = {"event": "payment.failed", "event_id": "evt_bad_signature", "payload": {}}
        body = json.dumps(payload).encode("utf-8")
        with self.assertRaises(HTTPException) as ctx:
            await razorpay_webhook(DummyRequest(body), x_razorpay_signature="invalid")
        self.assertEqual(ctx.exception.status_code, 400)

    async def test_08_payment_history(self):
        owner = {"user_id": "user_pay_test", "role": "CUSTOMER"}
        res = await get_payment_history("user_pay_test", current_user=owner)
        self.assertTrue(len(res) >= 1)
        self.assertEqual(res[0]["status"], "PAID")

        with self.assertRaises(HTTPException) as ctx_other:
            await get_payment_history("user_pay_test", current_user={"user_id": "intruder", "role": "CUSTOMER"})
        self.assertEqual(ctx_other.exception.status_code, 403)

if __name__ == "__main__":
    unittest.main()
