import hashlib
import json
import os
import tempfile
import time
import unittest

from backend.app.core.auth import create_jwt_token
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.app.api.endpoints.payu import (
    calculate_payu_request_hash,
    verify_payu_response_hash,
    create_payu_order,
    payu_callback_post,
    verify_payu_payment,
    admin_get_gateway_config,
    admin_update_gateway_config,
    admin_list_payu_transactions,
    PayUCreateOrderRequest,
    PayUVerifyRequest,
    AdminGatewayConfigUpdateRequest,
    _process_payu_settlement,
)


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

    async def form(self):
        return self._form


class TestPayUIntegration(unittest.IsolatedAsyncioTestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp_db = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        cls.temp_db_path = cls.temp_db.name
        cls.temp_db.close()
        settings.DATABASE_PATH = cls.temp_db_path

        init_db()

        # Seed test customer, admin, and test package
        with connect() as c:
            c.execute("""
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES ('user_payu_test', 'traveler@roamingiq.in', 'hash', 'salt', 'Akash Traveler', 'CUSTOMER', 'ACTIVE', 1000)
            """)
            c.execute("""
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES ('admin_payu_test', 'admin@roamingiq.in', 'hash', 'salt', 'Admin Super', 'ADMIN', 'ACTIVE', 1000)
            """)
            # Package with price 9375, discounted 6375 (Let's Go Goa 9375 / 6375)
            c.execute("""
                INSERT OR REPLACE INTO packages (id, title, destination, category, description, cover_image_url, price_inr, discounted_price_inr, duration_days, duration_nights, status, created_at, updated_at)
                VALUES ('pkg_goa_payu', 'Let''s Go Goa Group Expedition', 'Goa', 'PACKAGE', 'Expedition', 'https://img', 9375, 6375, 4, 3, 'PUBLISHED', 1000, 1000)
            """)
            # Bookings
            c.execute("""
                INSERT OR REPLACE INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, passenger_count, created_at)
                VALUES ('bk_payu_goa_1', 'user_payu_test', 'op_roamingiq', 'pkg_goa_payu', 'Let''s Go Goa Group Expedition', 'PACKAGE', 6375, 'PAYMENT_PENDING', '2026-12-25', 'REF_GOA_01', 'Akash Traveler', 1, 1000)
            """)

    @classmethod
    def tearDownClass(cls):
        if os.path.exists(cls.temp_db_path):
            try:
                os.unlink(cls.temp_db_path)
            except Exception:
                pass

    def test_01_request_hash_generation(self):
        """Validates PayU SHA-512 request hash sequence against official formula."""
        key = "TEST_MERCHANT_KEY"
        salt = "TEST_MERCHANT_SALT"
        txnid = "tx_123456"
        amount = "6375.00"
        productinfo = "Goa Trip"
        firstname = "Akash"
        email = "traveler@roamingiq.in"
        udf1 = "bk_001"
        udf2 = "usr_001"
        udf3 = "PACKAGE"

        req_hash = calculate_payu_request_hash(
            key, txnid, amount, productinfo, firstname, email, udf1, udf2, udf3, "", "", salt
        )
        expected_raw = f"{key}|{txnid}|{amount}|{productinfo}|{firstname}|{email}|{udf1}|{udf2}|{udf3}||||||||{salt}"
        expected_hash = hashlib.sha512(expected_raw.encode("utf-8")).hexdigest().lower()
        self.assertEqual(req_hash, expected_hash)
        self.assertEqual(len(req_hash), 128)

    def test_02_response_hash_verification(self):
        """Validates PayU response callback hash verification (both with and without additionalCharges)."""
        key = "TEST_KEY"
        salt = "TEST_SALT"
        txnid = "tx_999"
        status = "success"
        amount = "6375.00"
        productinfo = "Goa Trip"
        firstname = "Akash"
        email = "traveler@roamingiq.in"
        udf1 = "bk_001"

        # 1. Without additionalCharges
        seq = f"{salt}|{status}||||||||||{udf1}|{email}|{firstname}|{productinfo}|{amount}|{txnid}|{key}"
        v_hash = hashlib.sha512(seq.encode("utf-8")).hexdigest().lower()
        params = {
            "key": key,
            "txnid": txnid,
            "status": status,
            "amount": amount,
            "productinfo": productinfo,
            "firstname": firstname,
            "email": email,
            "udf1": udf1,
            "hash": v_hash,
        }
        self.assertTrue(verify_payu_response_hash(params, salt))

        # 2. Tampered hash must be rejected
        params_tampered = dict(params, hash="tampered_hash_value")
        self.assertFalse(verify_payu_response_hash(params_tampered, salt))

        # 3. With additionalCharges
        add_charges = "15.00"
        seq_add = f"{add_charges}|{salt}|{status}||||||||||{udf1}|{email}|{firstname}|{productinfo}|{amount}|{txnid}|{key}"
        v_hash_add = hashlib.sha512(seq_add.encode("utf-8")).hexdigest().lower()
        params_add = dict(params, additionalCharges=add_charges, hash=v_hash_add)
        self.assertTrue(verify_payu_response_hash(params_add, salt))

    async def test_03_create_payu_order_server_side_pricing(self):
        """Verifies PayU order creation enforces authoritative server-side package pricing (₹6,375 net)."""
        req_obj = DummyRequest({}, base_url="https://api.roamingiq.in")
        user = {"user_id": "user_payu_test", "email": "traveler@roamingiq.in", "role": "CUSTOMER"}

        # Attempt to pass tampered amount ₹1.00 - server MUST override with authoritative ₹6,375
        body = PayUCreateOrderRequest(
            booking_id="bk_payu_goa_1",
            amount_inr=1.00,
            category="PACKAGE",
        )
        res = await create_payu_order(req_obj, body, current_user=user)
        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["amount"], "6375.00")
        self.assertEqual(res["gateway"], "PAYU")
        self.assertTrue(res["txnid"].startswith("payu_"))
        self.assertTrue(len(res["hash"]) == 128)

        # Verify transaction logged in DB
        with connect() as c:
            tx = c.execute("SELECT * FROM payu_transactions WHERE txnid=?", (res["txnid"],)).fetchone()
            self.assertIsNotNone(tx)
            self.assertEqual(tx["amount_inr"], 6375.0)
            self.assertEqual(tx["status"], "INITIATED")

    async def test_04_process_payu_settlement_success(self):
        """Verifies successful PayU callback transitions booking to CONFIRMED and credits financial ledger."""
        # Create order first
        req_obj = DummyRequest({}, base_url="https://api.roamingiq.in")
        user = {"user_id": "user_payu_test", "email": "traveler@roamingiq.in", "role": "CUSTOMER"}
        body = PayUCreateOrderRequest(booking_id="bk_payu_goa_1", category="PACKAGE")
        ord_res = await create_payu_order(req_obj, body, current_user=user)
        txnid = ord_res["txnid"]

        # Simulate valid PayU success callback
        salt = settings.PAYU_MERCHANT_SALT or "test_merchant_salt"
        seq = f"{salt}|success||||||||||bk_payu_goa_1|traveler@roamingiq.in|Akash|Let's Go Goa Group Expedition|6375.00|{txnid}|{ord_res['key']}"
        cb_hash = hashlib.sha512(seq.encode("utf-8")).hexdigest().lower()

        form_data = {
            "key": ord_res["key"],
            "txnid": txnid,
            "status": "success",
            "amount": "6375.00",
            "productinfo": "Let's Go Goa Group Expedition",
            "firstname": "Akash",
            "email": "traveler@roamingiq.in",
            "udf1": "bk_payu_goa_1",
            "mihpayid": "mih_987654321",
            "bank_ref_num": "BRN_123456",
            "mode": "UPI",
            "hash": cb_hash,
        }

        settlement = _process_payu_settlement(form_data)
        self.assertEqual(settlement["status"], "SUCCESS")

        # Verify DB state
        with connect() as c:
            bk = c.execute("SELECT status, payment_mode FROM bookings WHERE id='bk_payu_goa_1'").fetchone()
            self.assertEqual(bk["status"], "CONFIRMED")
            self.assertEqual(bk["payment_mode"], "PAYU_UPI")

            tx = c.execute("SELECT status, verification_status, gateway_reference_id FROM payu_transactions WHERE txnid=?", (txnid,)).fetchone()
            self.assertEqual(tx["status"], "SUCCESS")
            self.assertEqual(tx["verification_status"], "VERIFIED")
            self.assertEqual(tx["gateway_reference_id"], "mihpayid_val" if False else "mih_987654321")

            ldg = c.execute("SELECT amount_inr, transaction_type FROM financial_ledger WHERE transaction_id=?", (txnid,)).fetchone()
            self.assertIsNotNone(ldg)
            self.assertEqual(ldg["amount_inr"], 6375)
            self.assertEqual(ldg["transaction_type"], "CREDIT")

    async def test_05_admin_gateway_governance(self):
        """Verifies Admin CMS Gateway governance: config read, update, and transaction listing."""
        admin_token = "Bearer " + create_jwt_token({
            "sub": "admin_payu_test",
            "user_id": "admin_payu_test",
            "email": "admin@roamingiq.in",
            "role": "ADMIN",
        })

        # Read config (admin bearer)
        cfg = await admin_get_gateway_config(admin_token)
        self.assertIn("primary_gateway", cfg)
        self.assertIn("payu_enabled", cfg)
        self.assertIn("payu_env", cfg)

        # Update primary gateway and environment
        update_req = AdminGatewayConfigUpdateRequest(
            primary_gateway="PAYU",
            payu_enabled=True,
            payu_env="test",
            direct_upi_fallback_enabled=True,
        )
        updated = await admin_update_gateway_config(update_req, admin_token)
        self.assertEqual(updated["primary_gateway"], "PAYU")
        self.assertEqual(updated["payu_env"], "test")

        # List transactions
        tx_list = await admin_list_payu_transactions(status="ALL", limit=10, offset=0, authorization=admin_token)
        self.assertGreater(tx_list["count"], 0)


if __name__ == "__main__":
    unittest.main()
