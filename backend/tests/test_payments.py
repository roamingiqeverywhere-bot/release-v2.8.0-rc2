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
                INSERT OR REPLACE INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
                VALUES ('bk_test_pay_1', 'user_pay_test', 'op_1', 'pkg_goa_group', 'Goa Group Trip', 'PACKAGE', 6499, 'PAYMENT_PENDING', '2026-11-28', 'REF123', 'Payment Tester', 1000)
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
        self.assertEqual(res["gateway"], "Razorpay")
        self.assertIn("merchant_configured", res)
        self.assertIn("mode", res)

    async def test_02_create_order_simulation(self):
        req = CreateOrderRequest(booking_id="bk_test_pay_1", amount_inr=6499, currency="INR")
        owner = {"user_id": "user_pay_test", "role": "CUSTOMER"}
        res = await create_payment_order(req, current_user=owner)
        self.assertEqual(res["status"], "SUCCESS")
        self.assertTrue(res["order_id"].startswith("order_"))
        self.assertEqual(res["booking_id"], "bk_test_pay_1")
        self.assertEqual(res["amount_inr"], 6499)

        # Unauthenticated or wrong customer must be rejected
        with self.assertRaises(HTTPException) as ctx_anon:
            await create_payment_order(req, current_user={})
        self.assertEqual(ctx_anon.exception.status_code, 401)
        with self.assertRaises(HTTPException) as ctx_other:
            await create_payment_order(req, current_user={"user_id": "other_user", "role": "CUSTOMER"})
        self.assertEqual(ctx_other.exception.status_code, 403)

    async def test_03_verify_payment_test_simulation(self):
        owner = {"user_id": "user_pay_test", "role": "CUSTOMER"}
        order_res = await create_payment_order(
            CreateOrderRequest(booking_id="bk_test_pay_1", amount_inr=6499, currency="INR"),
            current_user=owner,
        )
        req = VerifyPaymentRequest(
            booking_id="bk_test_pay_1",
            razorpay_order_id=order_res["order_id"],
            razorpay_payment_id="pay_test_9999",
            razorpay_signature="test_sig"
        )
        res = await verify_payment(req, current_user=owner)
        self.assertEqual(res["status"], "success")
        self.assertEqual(res["booking_status"], "PAID")
        self.assertEqual(res["payment_id"], "pay_test_9999")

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

        # First Delivery
        res1 = await razorpay_webhook(req, x_razorpay_signature=None)
        self.assertEqual(res1["status"], "processed")
        self.assertEqual(res1["event_id"], event_id)

        # Duplicate Delivery (Idempotency Check)
        res2 = await razorpay_webhook(req, x_razorpay_signature=None)
        self.assertEqual(res2["status"], "duplicate_skipped")
        self.assertEqual(res2["event_id"], event_id)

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
