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
from backend.app.core.db import connect, init_db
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

        # 1. Initiate leaves booking in AWAITING_UPI_VERIFICATION
        init1 = await initiate_direct_upi_payment(
            DirectUpiInitiateRequest(booking_id=bk1, amount_inr=4899),
            current_user=self.user1_ctx,
        )
        self.assertEqual(init1["status"], "AWAITING_UPI_VERIFICATION")
        self.assertEqual(init1["upi_id"], settings.DIRECT_UPI_VPA)
        txn1 = init1["transaction_id"]

        init2 = await initiate_direct_upi_payment(
            DirectUpiInitiateRequest(booking_id=bk2, amount_inr=7499),
            current_user=self.user1_ctx,
        )
        txn2 = init2["transaction_id"]

        with connect() as c:
            bk_row = c.execute("SELECT status, payment_mode FROM bookings WHERE id=?", (bk1,)).fetchone()
            self.assertEqual(bk_row["status"], "AWAITING_UPI_VERIFICATION")
            self.assertEqual(bk_row["payment_mode"], "DIRECT_UPI")

        orig_secret = settings.BANK_RECONCILIATION_SECRET
        try:
            # 2a. Missing authentication on reconcile and financial-ledger -> 401 Unauthorized
            with self.assertRaises(HTTPException) as missing_auth_rec:
                await reconcile_direct_upi_payment(
                    BankReconcileRequest(transaction_id=txn1, utr_number="UTR555000111", credited_amount_inr=4899),
                    x_bank_signature="any",
                    authorization=None,
                )
            self.assertEqual(missing_auth_rec.exception.status_code, 401)

            with self.assertRaises(HTTPException) as missing_auth_ldg:
                await list_financial_ledger(authorization=None)
            self.assertEqual(missing_auth_ldg.exception.status_code, 401)

            # 2b. Invalid JWT and Expired JWT on reconcile and financial-ledger -> 401 Unauthorized
            expired_admin_token = create_jwt_token(
                {"sub": "user_admin_001", "email": "admin@roamingiq.in", "role": "ADMIN", "exp": time.time() - 3600}
            )
            for bad_bearer in ("Bearer invalid.tampered.jwt", f"Bearer {expired_admin_token}"):
                with self.assertRaises(HTTPException) as bad_jwt_rec:
                    await reconcile_direct_upi_payment(
                        BankReconcileRequest(transaction_id=txn1, utr_number="UTR555000111", credited_amount_inr=4899),
                        x_bank_signature="any",
                        authorization=bad_bearer,
                    )
                self.assertEqual(bad_jwt_rec.exception.status_code, 401)

                with self.assertRaises(HTTPException) as bad_jwt_ldg:
                    await list_financial_ledger(authorization=bad_bearer)
                self.assertEqual(bad_jwt_ldg.exception.status_code, 401)

            # 2c. Customer or Operator attempting reconciliation (even with client-supplied role="ADMIN" / status="PAID") -> 403 Forbidden
            with self.assertRaises(HTTPException) as cust_rec_ctx:
                await reconcile_direct_upi_payment(
                    BankReconcileRequest(
                        transaction_id=txn1,
                        utr_number="UTR555000111",
                        credited_amount_inr=4899,
                        role="ADMIN",
                        status="PAID",
                    ),
                    x_bank_signature="any",
                    authorization=f"Bearer {self.customer_token}",
                )
            self.assertEqual(cust_rec_ctx.exception.status_code, 403)

            with self.assertRaises(HTTPException) as op_rec_ctx:
                await reconcile_direct_upi_payment(
                    BankReconcileRequest(
                        transaction_id=txn1,
                        utr_number="UTR555000111",
                        credited_amount_inr=4899,
                        role="ADMIN",
                        status="PAID",
                    ),
                    x_bank_signature="any",
                    authorization=f"Bearer {self.operator_token}",
                )
            self.assertEqual(op_rec_ctx.exception.status_code, 403)

            # 3. Unconfigured reconciliation secret -> 503 BLOCKED fail closed even for Admin, preserving PENDING status
            settings.BANK_RECONCILIATION_SECRET = ""
            q_res = await list_direct_upi_transactions(current_user=self.admin_ctx)
            self.assertFalse(q_res["reconciliation_configured"])
            with self.assertRaises(HTTPException) as uncfg:
                await reconcile_direct_upi_payment(
                    BankReconcileRequest(transaction_id=txn1, utr_number="UTR555000111", credited_amount_inr=4899),
                    x_bank_signature="any",
                    authorization=f"Bearer {self.admin_token}",
                )
            self.assertEqual(uncfg.exception.status_code, 503)
            self.assertIn("BLOCKED", uncfg.exception.detail)
            with connect() as c:
                self.assertEqual(
                    c.execute("SELECT status FROM bookings WHERE id=?", (bk1,)).fetchone()["status"],
                    "AWAITING_UPI_VERIFICATION",
                )

            # 4. Configured secret + bad HMAC -> 401 fail closed
            secret = "test_bank_recon_hmac_secret_2026"
            settings.BANK_RECONCILIATION_SECRET = secret
            with self.assertRaises(HTTPException) as bad_sig:
                await reconcile_direct_upi_payment(
                    BankReconcileRequest(transaction_id=txn1, utr_number="UTR555000111", credited_amount_inr=4899),
                    x_bank_signature="deadbeef",
                    authorization=f"Bearer {self.admin_token}",
                )
            self.assertEqual(bad_sig.exception.status_code, 401)

            # 5a. Incorrect merchant UPI ID -> 400 fail closed
            ok_msg = f"{txn1}|UTR555000111|4899".encode("utf-8")
            ok_sig = hmac.new(secret.encode("utf-8"), ok_msg, hashlib.sha256).hexdigest()
            with self.assertRaises(HTTPException) as wrong_vpa_ctx:
                await reconcile_direct_upi_payment(
                    BankReconcileRequest(
                        transaction_id=txn1,
                        utr_number="UTR555000111",
                        credited_amount_inr=4899,
                        merchant_upi_id="impostor@okhdfcbank",
                    ),
                    x_bank_signature=ok_sig,
                    authorization=f"Bearer {self.admin_token}",
                )
            self.assertEqual(wrong_vpa_ctx.exception.status_code, 400)

            # 5b. Incorrect transaction ID -> 404 fail closed
            missing_txn_msg = "UPI-NONEXISTENT|UTR555000111|4899".encode("utf-8")
            missing_txn_sig = hmac.new(secret.encode("utf-8"), missing_txn_msg, hashlib.sha256).hexdigest()
            with self.assertRaises(HTTPException) as wrong_txn_ctx:
                await reconcile_direct_upi_payment(
                    BankReconcileRequest(
                        transaction_id="UPI-NONEXISTENT",
                        utr_number="UTR555000111",
                        credited_amount_inr=4899,
                    ),
                    x_bank_signature=missing_txn_sig,
                    authorization=f"Bearer {self.admin_token}",
                )
            self.assertEqual(wrong_txn_ctx.exception.status_code, 404)

            # 5c. Altered amount (both underpayment and overpayment) with valid HMAC -> 400 fail closed
            for altered_amt in (4000, 9999):
                alt_msg = f"{txn1}|UTR555000111|{altered_amt}".encode("utf-8")
                alt_sig = hmac.new(secret.encode("utf-8"), alt_msg, hashlib.sha256).hexdigest()
                with self.assertRaises(HTTPException) as alt_ctx:
                    await reconcile_direct_upi_payment(
                        BankReconcileRequest(transaction_id=txn1, utr_number="UTR555000111", credited_amount_inr=altered_amt),
                        x_bank_signature=alt_sig,
                        authorization=f"Bearer {self.admin_token}",
                    )
                self.assertEqual(alt_ctx.exception.status_code, 400)

            # 6. Exact valid HMAC + Admin JWT + matching merchant UPI ID -> 200 VERIFIED + booking + invoice + ledger + membership entitlement
            rec = await reconcile_direct_upi_payment(
                BankReconcileRequest(
                    transaction_id=txn1,
                    utr_number="UTR555000111",
                    credited_amount_inr=4899,
                    merchant_upi_id=settings.DIRECT_UPI_VPA,
                ),
                x_bank_signature=ok_sig,
                authorization=f"Bearer {self.admin_token}",
            )
            self.assertEqual(rec["status"], "VERIFIED")
            self.assertEqual(rec["booking_status"], "PAID")
            self.assertEqual(rec["initiated_by"], "user_repair_1")
            self.assertEqual(rec["confirmed_by"], "user_admin_001")
            self.assertIsNotNone(rec["booking"])
            self.assertIsNotNone(rec["invoice"])
            self.assertIsNotNone(rec["ledger_entry"])
            self.assertIsNotNone(rec["membership_entitlement"])
            self.assertEqual(rec["membership_entitlement"]["status"], "ACTIVE")

            # 7. Replayed / duplicate settlement of already verified transaction -> 409 Conflict, zero duplicate rows
            with self.assertRaises(HTTPException) as replay_ctx:
                await reconcile_direct_upi_payment(
                    BankReconcileRequest(transaction_id=txn1, utr_number="UTR555000111", credited_amount_inr=4899),
                    x_bank_signature=ok_sig,
                    authorization=f"Bearer {self.admin_token}",
                )
            self.assertEqual(replay_ctx.exception.status_code, 409)

            with connect() as c:
                inv_count = c.execute("SELECT COUNT(*) n FROM invoices WHERE booking_id=?", (bk1,)).fetchone()["n"]
                ldg_count = c.execute("SELECT COUNT(*) n FROM financial_ledger WHERE booking_id=?", (bk1,)).fetchone()["n"]
                ent_count = c.execute("SELECT COUNT(*) n FROM membership_entitlements WHERE booking_id=?", (bk1,)).fetchone()["n"]
                self.assertEqual(inv_count, 1)
                self.assertEqual(ldg_count, 1)
                self.assertEqual(ent_count, 1)

            # 8. Duplicate UTR reuse on another transaction -> 409 conflict
            dup_msg = f"{txn2}|UTR555000111|7499".encode("utf-8")
            dup_sig = hmac.new(secret.encode("utf-8"), dup_msg, hashlib.sha256).hexdigest()
            with self.assertRaises(HTTPException) as dup_ctx:
                await reconcile_direct_upi_payment(
                    BankReconcileRequest(transaction_id=txn2, utr_number="UTR555000111", credited_amount_inr=7499),
                    x_bank_signature=dup_sig,
                    authorization=f"Bearer {self.admin_token}",
                )
            self.assertEqual(dup_ctx.exception.status_code, 409)
        finally:
            settings.BANK_RECONCILIATION_SECRET = orig_secret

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
        await initiate_direct_upi_payment(
            DirectUpiInitiateRequest(booking_id=bk_id, amount_inr=1450),
            current_user=self.user1_ctx,
        )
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
