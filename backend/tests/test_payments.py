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
        
        init_db()

        # Seed test customer user and booking
        with connect() as c:
            c.execute("""
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES ('user_pay_test', 'paytest@roamingiq.in', 'hash', 'salt', 'Payment Tester', 'CUSTOMER', 'ACTIVE', 1000)
            """)
            c.execute("""
                INSERT OR REPLACE INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at, payment_gateway)
                VALUES ('bk_test_pay_1', 'user_pay_test', 'op_1', 'pkg_goa_group', 'Goa Group Trip', 'PACKAGE', 6499, 'PAID', '2026-11-28', 'REF123', 'Payment Tester', 1000, 'PAYPUR')
            """)

    @classmethod
    def tearDownClass(cls):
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

    async def test_02_create_order_simulation(self):
        req = CreateOrderRequest(booking_id="bk_test_pay_1", amount_inr=6499, currency="INR")
        owner = {"user_id": "user_pay_test", "role": "CUSTOMER"}
        # Legacy endpoint retired -> raises 410
        with self.assertRaises(HTTPException) as ctx:
            await create_payment_order(req, current_user=owner)
        self.assertEqual(ctx.exception.status_code, 410)

        # Retired endpoint returns 410 Gone
        with self.assertRaises(HTTPException) as ctx_anon:
            await create_payment_order(req, current_user={})
        self.assertEqual(ctx_anon.exception.status_code, 410)

    async def test_03_verify_payment_test_simulation(self):
        owner = {"user_id": "user_pay_test", "role": "CUSTOMER"}
        req = VerifyPaymentRequest(
            booking_id="bk_test_pay_1",
            razorpay_order_id="order_test",
            razorpay_payment_id="pay_test_9999",
            razorpay_signature="test_sig"
        )
        # Legacy endpoint retired -> raises 410
        with self.assertRaises(HTTPException) as ctx:
            await verify_payment(req, current_user=owner)
        self.assertEqual(ctx.exception.status_code, 410)

    async def test_04_webhook_idempotency_and_captured_event(self):
        event_id = "evt_captured_test_001"
        payload = {
            "event": "payment.captured",
            "event_id": event_id,
            "payload": {
                "payment": {
                    "entity": {
                        "id": "pay_wh_captured_100",
                        "notes": {
                            "booking_id": "bk_test_pay_1"
                        }
                    }
                }
            }
        }
        body_bytes = json.dumps(payload).encode("utf-8")
        req = DummyRequest(body_bytes)

        # Legacy webhook retired -> raises 410
        with self.assertRaises(HTTPException) as ctx:
            await razorpay_webhook(req, x_razorpay_signature=None)
        self.assertEqual(ctx.exception.status_code, 410)

    async def test_05_payment_history(self):
        owner = {"user_id": "user_pay_test", "role": "CUSTOMER"}
        res = await get_payment_history("user_pay_test", current_user=owner)
        self.assertTrue(len(res) >= 1)
        self.assertEqual(res[0]["status"], "PAID")

        with self.assertRaises(HTTPException) as ctx_other:
            await get_payment_history("user_pay_test", current_user={"user_id": "intruder", "role": "CUSTOMER"})
        self.assertEqual(ctx_other.exception.status_code, 403)

if __name__ == "__main__":
    unittest.main()
