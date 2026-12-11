import hashlib
import hmac
import json
import os
import tempfile
import time
import unittest
from unittest.mock import patch

from backend.app.core.auth import HTTPException, create_jwt_token, get_current_user, hash_password, require_admin_key
from backend.app.core.config import settings
from backend.app.core.db import connect, connect_write_tx, init_db
from backend.app.api.endpoints.auth import (
    LoginRequest,
    get_me,
    login_customer,
    router as auth_router,
    seed_default_accounts,
)
from backend.app.api.endpoints.bookings import (
    CreateBookingRequest,
    UpdateStatusRequest,
    create_booking,
    get_booking_details,
    get_booking_invoice,
    update_booking_status,
)
from backend.app.api.endpoints.media import upload_media
from backend.app.api.endpoints.payments import (
    BankReconcileRequest,
    DirectUpiInitiateRequest,
    initiate_direct_upi_payment,
    list_direct_upi_transactions,
    list_financial_ledger,
    reconcile_direct_upi_payment,
)
from backend.app.services.storage_service import CloudinaryNotConfiguredError, storage_service


class _FakeUploadFile:
    def __init__(self, filename: str, content: bytes):
        self.filename = filename
        self._content = content

    async def read(self):
        return self._content


class TestIntegrationRepairs(unittest.IsolatedAsyncioTestCase):
    @classmethod
    def setUpClass(cls):
        cls._tmp_dir = tempfile.TemporaryDirectory(prefix="riq_int_repairs_")
        cls._orig_db_path = settings.DATABASE_PATH
        settings.DATABASE_PATH = os.path.join(cls._tmp_dir.name, "repairs_test.db")
        init_db()
        seed_default_accounts()

        p_hash, salt = hash_password("pass1234")
        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', ?)
                """,
                ("user_repair_1", "repair1@roamingiq.in", p_hash, salt, "Repair Traveler", "9999999999", time.time()),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', ?)
                """,
                ("user_repair_2", "repair2@roamingiq.in", p_hash, salt, "Other Traveler", "8888888888", time.time()),
            )
            # Seed real catalog inventory for package booking tests. Ownership
            # is explicit and is resolved by the booking endpoint, not the client.
            for package_id, title, destination, price in (
                ("pkg_goa_group", "Goa Sun & Sand", "Goa", 6499),
                ("pkg_hampi_heritage", "Hampi UNESCO Ruins", "Hampi", 7499),
            ):
                c.execute(
                    """
                    INSERT OR REPLACE INTO packages (
                        id, operator_id, title, destination, category, description,
                        cover_image_url, price_inr, discounted_price_inr,
                        duration_days, duration_nights, status, created_at, updated_at
                    ) VALUES (?, 'op_packages', ?, ?, 'TRAVEL', 'Test catalog package',
                              '', ?, 0, 3, 2, 'PUBLISHED', ?, ?)
                    """,
                    (package_id, title, destination, price, time.time(), time.time()),
                )
            c.execute(
                "INSERT OR IGNORE INTO canonical_cities (id, name, state, aliases_json, is_active) VALUES (?, ?, ?, '[]', 1)",
                ("loc_pune", "Pune", "Maharashtra"),
            )
            c.execute(
                "INSERT OR IGNORE INTO canonical_cities (id, name, state, aliases_json, is_active) VALUES (?, ?, ?, '[]', 1)",
                ("loc_goa", "Goa", "Goa"),
            )
            c.execute(
                """
                INSERT OR IGNORE INTO private_bus_routes (
                    id, origin_city_id, destination_city_id, origin_name,
                    destination_name, distance_km, est_duration, is_active,
                    created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?, ?)
                """,
                ("route_vrl_test", "loc_pune", "loc_goa", "Pune", "Goa", 450, "10h", time.time(), time.time()),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO private_bus_schedules (
                    id, route_id, operator_id, operator_name, bus_type, vehicle_type,
                    departure_time, arrival_time, duration, min_fare_inr, max_fare_inr,
                    typical_capacity, updated_at, last_updated_iso
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                ("bus_vrl_1", "route_vrl_test", "op_vrl", "VRL Travels", "AC Sleeper",
                 "SLEEPER", "20:00", "06:00", "10h", 1450, 1800, "36", time.time(),
                 "2026-12-11T00:00:00Z"),
            )

        cls.user1_ctx = {
            "user_id": "user_repair_1",
            "email": "repair1@roamingiq.in",
            "role": "CUSTOMER",
            "full_name": "Repair Traveler",
            "is_admin": False,
        }
        cls.user2_ctx = {
            "user_id": "user_repair_2",
            "email": "repair2@roamingiq.in",
            "role": "CUSTOMER",
            "full_name": "Other Traveler",
            "is_admin": False,
        }
        cls.operator_vrl_ctx = {
            "user_id": "op_vrl",
            "email": "dispatch@vrltravels.in",
            "operator_id": "op_vrl",
            "role": "OPERATOR",
            "is_admin": False,
        }
        cls.operator_beach_ctx = {
            "user_id": "op_beachhouse",
            "email": "partner@beachhousegoa.in",
            "operator_id": "op_beachhouse",
            "role": "OPERATOR",
            "is_admin": False,
        }
        cls.admin_ctx = {
            "user_id": "user_admin_001",
            "email": "admin@roamingiq.in",
            "role": "ADMIN",
            "full_name": "RoamingIQ Administrator",
            "is_admin": True,
        }
        cls.customer_token = create_jwt_token({"sub": "user_repair_1", "email": "repair1@roamingiq.in", "role": "CUSTOMER"})
        cls.operator_token = create_jwt_token({"sub": "op_vrl", "email": "dispatch@vrltravels.in", "operator_id": "op_vrl", "role": "OPERATOR"})
        cls.admin_token = create_jwt_token({"sub": "user_admin_001", "email": "admin@roamingiq.in", "role": "ADMIN"})

    @classmethod
    def tearDownClass(cls):
        settings.DATABASE_PATH = cls._orig_db_path
        cls._tmp_dir.cleanup()

    async def test_01_auth_me_rejects_deleted_suspended_and_invalid_tokens(self):
        # Invalid/tampered bearer fails closed with 401
        with self.assertRaises(HTTPException) as bad_tok:
            await get_current_user(authorization="Bearer invalid.jwt.token")
        self.assertEqual(bad_tok.exception.status_code, 401)

        # Deleted user token fails /auth/me with 401
        p_hash, salt = hash_password("temp1234")
        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES ('user_ephemeral', 'ephemeral@roamingiq.in', ?, ?, 'Ephemeral', 'CUSTOMER', 'ACTIVE', ?)
                """,
                (p_hash, salt, time.time()),
            )
        eph_ctx = await get_current_user(
            authorization="Bearer " + create_jwt_token({"sub": "user_ephemeral", "email": "ephemeral@roamingiq.in", "role": "CUSTOMER"})
        )
        me_ok = await get_me(current_user=eph_ctx)
        self.assertEqual(me_ok["status"], "AUTHENTICATED")
        self.assertEqual(me_ok["user"]["user_id"], "user_ephemeral")

        # Suspend user -> 403
        with connect() as c:
            c.execute("UPDATE users SET status='SUSPENDED' WHERE id='user_ephemeral'")
        with self.assertRaises(HTTPException) as susp_ctx:
            await get_me(current_user=eph_ctx)
        self.assertEqual(susp_ctx.exception.status_code, 403)

        # Delete user -> 401
        with connect() as c:
            c.execute("DELETE FROM users WHERE id='user_ephemeral'")
        with self.assertRaises(HTTPException) as del_ctx:
            await get_me(current_user=eph_ctx)
        self.assertEqual(del_ctx.exception.status_code, 401)

    async def test_02_social_oauth_removed_and_email_password_jwt_preserves_accounts(self):
        route_paths = {getattr(r, "path", "") for r in getattr(auth_router, "routes", [])}
        self.assertNotIn("/auth/oauth", route_paths)
        self.assertNotIn("/auth/firebase-exchange", route_paths)

        # Existing customer accounts authenticate with Email/Password and receive FastAPI JWT
        res = await login_customer(LoginRequest(email="repair1@roamingiq.in", password="pass1234"))
        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["user_id"], "user_repair_1")
        self.assertTrue(res["token"])
        ctx = await get_current_user(authorization=f"Bearer {res['token']}")
        me = await get_me(current_user=ctx)
        self.assertEqual(me["user"]["email"], "repair1@roamingiq.in")

    async def test_03_booking_invoice_requires_verified_paid_status_and_owner(self):
        created = await create_booking(
            CreateBookingRequest(
                item_id="pkg_goa_group",
                item_title="Goa Sun & Sand",
                category="PACKAGE",
                amount_paid_inr=6499,
                operator_id="op_packages",
                date="2026-12-20",
                guest_name="Repair Traveler",
            ),
            current_user=self.user1_ctx,
        )
        booking_id = created["booking_id"]

        # Unpaid booking cannot issue invoice (403)
        with self.assertRaises(HTTPException) as unpaid_ctx:
            await get_booking_invoice(booking_id, current_user=self.user1_ctx)
        self.assertEqual(unpaid_ctx.exception.status_code, 403)

        # Another customer cannot view invoice (403)
        with connect() as c:
            c.execute("UPDATE bookings SET status='PAID' WHERE id=?", (booking_id,))
        with self.assertRaises(HTTPException) as other_ctx:
            await get_booking_invoice(booking_id, current_user=self.user2_ctx)
        self.assertEqual(other_ctx.exception.status_code, 403)

        # Owner can retrieve authoritative invoice once PAID
        inv_res = await get_booking_invoice(booking_id, current_user=self.user1_ctx)
        self.assertEqual(inv_res["status"], "SUCCESS")
        inv = inv_res["invoice"]
        self.assertEqual(inv["booking_id"], booking_id)
        self.assertEqual(inv["total_amount_inr"], 6499)
        self.assertEqual(inv["payment_status"], "PAID")

    async def test_04_direct_upi_initiate_and_hmac_bank_reconciliation(self):
        created1 = await create_booking(
            CreateBookingRequest(
                item_id="plan_six_month",
                item_title="RoamingIQ 6-Month Membership",
                category="MEMBERSHIP",
                amount_paid_inr=4899,
                operator_id="op_packages",
                date="2026-12-22",
                guest_name="Repair Traveler",
            ),
            current_user=self.user1_ctx,
        )
        bk1 = created1["booking_id"]

        created2 = await create_booking(
            CreateBookingRequest(
                item_id="pkg_hampi_heritage",
                item_title="Hampi UNESCO Ruins",
                category="PACKAGE",
                amount_paid_inr=7499,
                operator_id="op_packages",
                date="2026-12-25",
                guest_name="Repair Traveler",
            ),
            current_user=self.user1_ctx,
        )
        bk2 = created2["booking_id"]

        # 1. Direct UPI is retired -> raises 410 Gone without modifying booking or ledger
        with self.assertRaises(HTTPException) as ctx:
            await initiate_direct_upi_payment(
                DirectUpiInitiateRequest(booking_id=bk1, amount_inr=4899),
                current_user=self.user1_ctx,
            )
        self.assertEqual(ctx.exception.status_code, 410)

        with self.assertRaises(HTTPException) as ctx_rec_410:
            await reconcile_direct_upi_payment(
                BankReconcileRequest(transaction_id="txn_retired_1", utr_number="UTR555000111", credited_amount_inr=4899),
                x_bank_signature="any",
                authorization=f"Bearer {self.admin_token}",
            )
        self.assertEqual(ctx_rec_410.exception.status_code, 410)

        with connect() as c:
            bk_row = c.execute("SELECT status, payment_mode FROM bookings WHERE id=?", (bk1,)).fetchone()
            self.assertEqual(bk_row["status"], "REQUESTED")
            self.assertEqual(bk_row["payment_mode"], "UNPAID")
            self.assertEqual(c.execute("SELECT COUNT(*) FROM financial_ledger WHERE booking_id=?", (bk1,)).fetchone()[0], 0)

        # 2. Verify active PayPur workflow & financial ledger enforce strict auth, RBAC, HMAC, amount, idempotency & replay
        from unittest.mock import patch
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import (
            PayPurInitiateRequest,
            _process_paypur_settlement,
            admin_reconcile_paypur_transaction,
            calculate_paypur_callback_signature,
            initiate_paypur_payment,
        )

        class _DummyReq:
            base_url = "https://api.roamingiq.in"

        class _FakeInitResp:
            def __init__(self, pay_url: str):
                self._payload = json.dumps({"pay_url": pay_url, "token": "tok_repair"}).encode("utf-8")
            def __enter__(self): return self
            def __exit__(self, *a): pass
            def read(self): return self._payload

        orig_enabled = settings.PAYPUR_ENABLED
        orig_key = settings.PAYPUR_API_KEY
        orig_sec = settings.PAYPUR_SIGNING_SECRET
        try:
            # 2a. Missing PayPur credentials -> 503 fail closed
            settings.PAYPUR_ENABLED = True
            settings.PAYPUR_API_KEY = ""
            settings.PAYPUR_SIGNING_SECRET = ""
            with self.assertRaises(HTTPException) as uncfg_pp:
                await initiate_paypur_payment(
                    _DummyReq(),
                    PayPurInitiateRequest(booking_id=bk1, amount_inr=4899, category="MEMBERSHIP"),
                    current_user=self.user1_ctx,
                )
            self.assertEqual(uncfg_pp.exception.status_code, 503)

            settings.PAYPUR_API_KEY = "test_repair_paypur_key"
            settings.PAYPUR_SIGNING_SECRET = "test_repair_paypur_secret"

            with patch("urllib.request.urlopen", return_value=_FakeInitResp("https://upi.paypur.in/pay/repair1")):
                pp1 = await initiate_paypur_payment(
                    _DummyReq(),
                    PayPurInitiateRequest(booking_id=bk1, amount_inr=4899, category="MEMBERSHIP"),
                    current_user=self.user1_ctx,
                )
            order1 = pp1["order_id"]

            with patch("urllib.request.urlopen", return_value=_FakeInitResp("https://upi.paypur.in/pay/repair2")):
                pp2 = await initiate_paypur_payment(
                    _DummyReq(),
                    PayPurInitiateRequest(booking_id=bk2, amount_inr=7499, category="PACKAGE"),
                    current_user=self.user1_ctx,
                )
            order2 = pp2["order_id"]

            # 2b. Missing authentication on PayPur admin reconcile and financial-ledger -> 401 Unauthorized
            with self.assertRaises(HTTPException) as missing_auth_rec:
                await admin_reconcile_paypur_transaction(order1, authorization=None)
            self.assertEqual(missing_auth_rec.exception.status_code, 401)

            with self.assertRaises(HTTPException) as missing_auth_ldg:
                await list_financial_ledger(authorization=None)
            self.assertEqual(missing_auth_ldg.exception.status_code, 401)

            # 2c. Invalid JWT and Expired JWT -> 401 Unauthorized
            expired_admin_token = create_jwt_token(
                {"sub": "user_admin_001", "email": "admin@roamingiq.in", "role": "ADMIN", "exp": time.time() - 3600}
            )
            for bad_bearer in ("Bearer invalid.tampered.jwt", f"Bearer {expired_admin_token}"):
                with self.assertRaises(HTTPException) as bad_jwt_rec:
                    await admin_reconcile_paypur_transaction(order1, authorization=bad_bearer)
                self.assertEqual(bad_jwt_rec.exception.status_code, 401)

                with self.assertRaises(HTTPException) as bad_jwt_ldg:
                    await list_financial_ledger(authorization=bad_bearer)
                self.assertEqual(bad_jwt_ldg.exception.status_code, 401)

            # 2d. Customer or Operator attempting PayPur admin reconciliation -> 403 Forbidden
            for non_admin_tok in (self.customer_token, self.operator_token):
                with self.assertRaises(HTTPException) as forb_ctx:
                    await admin_reconcile_paypur_transaction(order1, authorization=f"Bearer {non_admin_tok}")
                self.assertEqual(forb_ctx.exception.status_code, 403)

            # Server-authoritative membership pricing ignores client-supplied 4899 and enforces plan_six_month = 1999.00
            authoritative_amt1 = pp1["amount"]
            self.assertEqual(authoritative_amt1, "1999.00")

            # 3. Bad callback HMAC signature -> INVALID_SIGNATURE fail closed
            bad_cb = _process_paypur_settlement({
                "order_id": order1,
                "txn_id": "PP_TXN_REPAIR_1",
                "status": "paid",
                "amount": authoritative_amt1,
                "signature": "deadbeef",
            })
            self.assertEqual(bad_cb["status"], "INVALID_SIGNATURE")

            # 4. Altered amount (underpayment and overpayment) with valid HMAC -> AMOUNT_MISMATCH fail closed
            for altered_amt in ("1500.00", "4899.00", "9999.00"):
                alt_sig = calculate_paypur_callback_signature(
                    "PP_TXN_REPAIR_1", order1, "paid", altered_amt, settings.PAYPUR_SIGNING_SECRET
                )
                alt_res = _process_paypur_settlement({
                    "order_id": order1,
                    "txn_id": "PP_TXN_REPAIR_1",
                    "status": "paid",
                    "amount": altered_amt,
                    "signature": alt_sig,
                })
                self.assertEqual(alt_res["status"], "AMOUNT_MISMATCH")

            # 5. Valid HMAC + merchant-status verification -> SUCCESS + booking + invoice + ledger + membership entitlement
            ok_sig = calculate_paypur_callback_signature(
                "PP_TXN_REPAIR_1", order1, "paid", authoritative_amt1, settings.PAYPUR_SIGNING_SECRET
            )
            with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "PP_TXN_REPAIR_1"}):
                settled = _process_paypur_settlement({
                    "order_id": order1,
                    "txn_id": "PP_TXN_REPAIR_1",
                    "status": "paid",
                    "amount": authoritative_amt1,
                    "signature": ok_sig,
                })
            self.assertEqual(settled["status"], "SUCCESS")
            self.assertEqual(settled["booking_status"], "CONFIRMED")
            self.assertIsNotNone(settled["invoice"])
            self.assertIsNotNone(settled["ledger_entry"])
            self.assertIsNotNone(settled["membership_entitlement"])
            self.assertEqual(settled["membership_entitlement"]["status"], "ACTIVE")

            # 6. Replayed / duplicate settlement of already verified transaction -> idempotent, zero duplicate rows
            with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "PP_TXN_REPAIR_1"}):
                replay_res = _process_paypur_settlement({
                    "order_id": order1,
                    "txn_id": "PP_TXN_REPAIR_1",
                    "status": "paid",
                    "amount": authoritative_amt1,
                    "signature": ok_sig,
                })
            self.assertTrue(replay_res.get("duplicate_prevented"))

            with connect() as c:
                inv_count = c.execute("SELECT COUNT(*) n FROM invoices WHERE booking_id=?", (bk1,)).fetchone()["n"]
                ldg_count = c.execute("SELECT COUNT(*) n FROM financial_ledger WHERE booking_id=?", (bk1,)).fetchone()["n"]
                ent_count = c.execute("SELECT COUNT(*) n FROM membership_entitlements WHERE booking_id=?", (bk1,)).fetchone()["n"]
                self.assertEqual(inv_count, 1)
                self.assertEqual(ldg_count, 1)
                self.assertEqual(ent_count, 1)

            # 7. Cross-booking txn_id replay on bk2 -> REPLAY_REJECTED, bk2 remains unpaid
            dup_sig = calculate_paypur_callback_signature(
                "PP_TXN_REPAIR_1", order2, "paid", "7499.00", settings.PAYPUR_SIGNING_SECRET
            )
            with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "PP_TXN_REPAIR_1"}):
                dup_res = _process_paypur_settlement({
                    "order_id": order2,
                    "txn_id": "PP_TXN_REPAIR_1",
                    "status": "paid",
                    "amount": "7499.00",
                    "signature": dup_sig,
                })
            self.assertEqual(dup_res["status"], "REPLAY_REJECTED")
            with connect() as c:
                self.assertEqual(c.execute("SELECT status FROM bookings WHERE id=?", (bk2,)).fetchone()["status"], "REQUESTED")
        finally:
            settings.PAYPUR_ENABLED = orig_enabled
            settings.PAYPUR_API_KEY = orig_key
            settings.PAYPUR_SIGNING_SECRET = orig_sec

    async def test_05_media_upload_and_delete_fail_closed_without_cloudinary_config(self):
        orig_test_dir = storage_service.test_storage_dir
        orig_url = settings.CLOUDINARY_URL
        orig_name = settings.CLOUDINARY_CLOUD_NAME
        orig_key = settings.CLOUDINARY_API_KEY
        orig_secret = settings.CLOUDINARY_API_SECRET

        storage_service.test_storage_dir = None
        settings.CLOUDINARY_URL = ""
        settings.CLOUDINARY_CLOUD_NAME = ""
        settings.CLOUDINARY_API_KEY = ""
        settings.CLOUDINARY_API_SECRET = ""

        try:
            fake_jpg = b"\xFF\xD8\xFF\xE0\x00\x10JFIF" + b"X" * 128
            # Customers are strictly forbidden from uploading media (403)
            with self.assertRaises(HTTPException) as cust_ctx:
                await upload_media(
                    file=_FakeUploadFile("unconfigured.jpg", fake_jpg),
                    folder="destinations",
                    current_user=self.user1_ctx,
                )
            self.assertEqual(cust_ctx.exception.status_code, 403)

            # Admin upload fails closed with 503 when Cloudinary credentials are not configured
            admin_ctx = {"sub": "admin_1", "user_id": "admin_1", "role": "ADMIN", "is_admin": True}
            with self.assertRaises(HTTPException) as up_ctx:
                await upload_media(
                    file=_FakeUploadFile("unconfigured.jpg", fake_jpg),
                    folder="destinations",
                    current_user=admin_ctx,
                )
            self.assertEqual(up_ctx.exception.status_code, 503)
            self.assertIn("BLOCKED", up_ctx.exception.detail)

            with self.assertRaises(CloudinaryNotConfiguredError):
                await storage_service.delete_media(public_id="roamingiq/community/sample")
        finally:
            storage_service.test_storage_dir = orig_test_dir
            settings.CLOUDINARY_URL = orig_url
            settings.CLOUDINARY_CLOUD_NAME = orig_name
            settings.CLOUDINARY_API_KEY = orig_key
            settings.CLOUDINARY_API_SECRET = orig_secret

    async def test_06_role_authorization_and_client_payment_status_protection(self):
        # Create a booking assigned to op_vrl
        created = await create_booking(
            CreateBookingRequest(
                item_id="bus_vrl_1",
                item_title="Pune -> Goa Sleeper",
                category="BUS",
                amount_paid_inr=1450,
                operator_id="op_vrl",
                date="2026-12-29",
                guest_name="Repair Traveler",
            ),
            current_user=self.user1_ctx,
        )
        bk_id = created["booking_id"]

        # 1. Clients (Customer, Operator, or even Admin via status endpoint) cannot set status to PAID
        for ctx in (self.user1_ctx, self.operator_vrl_ctx, self.admin_ctx):
            with self.assertRaises(HTTPException) as paid_ctx:
                await update_booking_status(bk_id, UpdateStatusRequest(status="PAID"), current_user=ctx)
            self.assertEqual(paid_ctx.exception.status_code, 403)

        # 2. Unrelated Operator (op_beachhouse) cannot view, update, or fetch invoice of op_vrl's booking
        with self.assertRaises(HTTPException) as op_view_ctx:
            await get_booking_details(bk_id, current_user=self.operator_beach_ctx)
        self.assertEqual(op_view_ctx.exception.status_code, 403)

        with self.assertRaises(HTTPException) as op_upd_ctx:
            await update_booking_status(bk_id, UpdateStatusRequest(status="ACCEPTED"), current_user=self.operator_beach_ctx)
        self.assertEqual(op_upd_ctx.exception.status_code, 403)

        # 3. Assigned Operator (op_vrl) cannot confirm a booking that is AWAITING_UPI_VERIFICATION
        with connect_write_tx() as c:
            c.execute("UPDATE bookings SET status='AWAITING_UPI_VERIFICATION' WHERE id=?", (bk_id,))
        with self.assertRaises(HTTPException) as op_conf_ctx:
            await update_booking_status(bk_id, UpdateStatusRequest(status="CONFIRMED"), current_user=self.operator_vrl_ctx)
        self.assertEqual(op_conf_ctx.exception.status_code, 403)

        # 4. Operator cannot view Direct UPI transaction queue
        with self.assertRaises(HTTPException) as op_q_ctx:
            await list_direct_upi_transactions(current_user=self.operator_vrl_ctx)
        self.assertEqual(op_q_ctx.exception.status_code, 403)

        # 5. Customer and Operator cannot access Admin financial ledger; Admin can
        with self.assertRaises(HTTPException) as cust_ldg_ctx:
            await list_financial_ledger(authorization=f"Bearer {self.customer_token}")
        self.assertEqual(cust_ldg_ctx.exception.status_code, 403)

        with self.assertRaises(HTTPException) as op_ldg_ctx:
            await list_financial_ledger(authorization=f"Bearer {self.operator_token}")
        self.assertEqual(op_ldg_ctx.exception.status_code, 403)

        ldg_res = await list_financial_ledger(authorization=f"Bearer {self.admin_token}")
        self.assertEqual(ldg_res["status"], "SUCCESS")


if __name__ == "__main__":
    unittest.main()
