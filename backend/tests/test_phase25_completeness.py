import hashlib
import hmac
import json
import os
import re
import tempfile
import time
import unittest
from unittest.mock import patch

from backend.app.api.endpoints.admin import (
    AdminCancelMembershipRequest,
    AdminCreditAdjustRequest,
    AdminGrantMembershipRequest,
    FreeItinerariesUpdateRequest,
    HTTPException as AdminHTTPException,
    PlatformSettingsRequest,
    admin_adjust_credits,
    admin_cancel_membership,
    admin_grant_membership,
    clear_cache_endpoint,
    get_platform_settings,
    reset_ai_usage_endpoint,
    update_free_itineraries,
    update_platform_settings,
)
from backend.app.api.endpoints.auth import (
    LoginRequest,
    PasswordResetConfirmRequest,
    PasswordResetRequest,
    confirm_password_reset,
    login_customer,
    request_password_reset,
)
from backend.app.api.endpoints.community import list_community_announcements
from backend.app.api.endpoints.knowledge import update_knowledge_document_status
from backend.app.api.endpoints.payments import (
    BankReconcileRequest,
    DirectUpiInitiateRequest,
    DirectUpiUtrSubmitRequest,
    get_direct_upi_transaction_status,
    initiate_direct_upi_payment,
    reconcile_direct_upi_payment,
    submit_direct_upi_utr,
)
from backend.app.api.endpoints.trips import (
    TripProposalRequest,
    TripRequestCreate,
    TripRequestStatusUpdate,
    create_trip_request,
    list_trip_requests,
    send_trip_request_proposal,
    update_trip_request_status,
)
from backend.app.core.auth import HTTPException, create_jwt_token, hash_password
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db


class _FakeSmtpServer:
    sent_messages = []

    def __init__(self, host, port, timeout=15):
        self.host = host
        self.port = port
        self.timeout = timeout
        self.tls_started = False
        self.logged_in = None

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc, tb):
        return False

    def starttls(self):
        self.tls_started = True

    def login(self, user, password):
        self.logged_in = (user, password)

    def send_message(self, msg):
        _FakeSmtpServer.sent_messages.append(msg)


class TestPhase25Completeness(unittest.IsolatedAsyncioTestCase):
    @classmethod
    def setUpClass(cls):
        cls._orig_db_path = settings.DATABASE_PATH
        cls._orig_env = settings.ENVIRONMENT
        cls._orig_jwt = settings.JWT_SECRET_KEY
        cls._orig_reconcile_secret = settings.BANK_RECONCILIATION_SECRET
        cls._orig_smtp = (
            settings.SMTP_HOST,
            settings.SMTP_PORT,
            settings.SMTP_USER,
            settings.SMTP_PASSWORD,
            settings.SMTP_FROM,
            settings.SMTP_USE_TLS,
        )

        cls.temp_db = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        cls.temp_db_path = cls.temp_db.name
        cls.temp_db.close()

        settings.DATABASE_PATH = cls.temp_db_path
        settings.ENVIRONMENT = "preview"
        settings.JWT_SECRET_KEY = "phase25-verified-hmac-jwt-secret-key-2026"
        init_db()

        pwd_hash, salt = hash_password("Customer@123")
        adm_hash, adm_salt = hash_password("Admin@123")
        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                VALUES ('user_p25_cust', 'p25cust@roamingiq.in', ?, ?, 'Phase 25 Traveler', '+919876543210', 'CUSTOMER', 'ACTIVE', 1000)
                """,
                (pwd_hash, salt),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES ('admin_p25', 'p25admin@roamingiq.in', ?, ?, 'Phase 25 Admin', 'ADMIN', 'ACTIVE', 1000)
                """,
                (adm_hash, adm_salt),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
                VALUES ('BK-P25-ITIN', 'user_p25_cust', 'op_roamingiq', 'dest_dapoli', 'Dapoli Coastal Guide', 'ITINERARY', 99, 'PAYMENT_PENDING', '2026-11-28', 'REF-ITIN-1', 'Phase 25 Traveler', 1000)
                """
            )
            c.execute(
                """
                INSERT OR REPLACE INTO notifications (id, user_id, title, body, category, is_read, created_at)
                VALUES ('notif_p25_sys', 'user_p25_cust', 'Coastal Weather Advisory', 'Monsoon ferry schedules updated for Konkan coast.', 'SYSTEM', 0, 2000)
                """
            )

        cls.admin_token = create_jwt_token(
            {"sub": "admin_p25", "email": "p25admin@roamingiq.in", "role": "ADMIN", "full_name": "Phase 25 Admin"}
        )

    @classmethod
    def tearDownClass(cls):
        settings.DATABASE_PATH = cls._orig_db_path
        settings.ENVIRONMENT = cls._orig_env
        settings.JWT_SECRET_KEY = cls._orig_jwt
        settings.BANK_RECONCILIATION_SECRET = cls._orig_reconcile_secret
        (
            settings.SMTP_HOST,
            settings.SMTP_PORT,
            settings.SMTP_USER,
            settings.SMTP_PASSWORD,
            settings.SMTP_FROM,
            settings.SMTP_USE_TLS,
        ) = cls._orig_smtp
        if os.path.exists(cls.temp_db_path):
            try:
                os.unlink(cls.temp_db_path)
            except Exception:
                pass

    async def test_01_direct_upi_utr_submission_polling_and_itinerary_unlock(self):
        cust = {"user_id": "user_p25_cust", "role": "CUSTOMER", "full_name": "Phase 25 Traveler"}
        with self.assertRaises(HTTPException) as ctx:
            await initiate_direct_upi_payment(
                DirectUpiInitiateRequest(booking_id="BK-P25-ITIN", amount_inr=99, category="ITINERARY"),
                current_user=cust,
            )
        self.assertEqual(ctx.exception.status_code, 410)

        with self.assertRaises(HTTPException) as ctx_sub:
            await submit_direct_upi_utr(
                "txn_retired",
                DirectUpiUtrSubmitRequest(utr_number="UTR1234567890"),
                current_user=cust,
            )
        self.assertEqual(ctx_sub.exception.status_code, 410)

        # Read-only historical status endpoint returns 404 for nonexistent ID and 200 for historical records
        with self.assertRaises(HTTPException) as ctx_stat:
            await get_direct_upi_transaction_status("txn_retired", current_user=cust)
        self.assertEqual(ctx_stat.exception.status_code, 404)

        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO direct_upi_transactions (
                    id, booking_id, user_id, customer_name, upi_id, payee_name, amount_inr,
                    reference_number, utr_number, status, initiated_by, created_at
                ) VALUES ('txn_hist_p25', 'BK-P25-ITIN', 'user_p25_cust', 'Phase 25 Traveler',
                          'roamingiq@okhdfcbank', 'RoamingIQ', 99, 'REF-P25', 'UTRHIST001', 'VERIFIED', 'user_p25_cust', ?)
                """,
                (now,),
            )
        hist_status = await get_direct_upi_transaction_status("txn_hist_p25", current_user=cust)
        self.assertEqual(hist_status["transaction_id"], "txn_hist_p25")
        self.assertEqual(hist_status["transaction_status"], "VERIFIED")

        with self.assertRaises(HTTPException) as ctx_rec:
            await reconcile_direct_upi_payment(
                BankReconcileRequest(transaction_id="txn_retired", utr_number="UTR", credited_amount_inr=99),
                x_bank_signature="sig",
                authorization=f"Bearer {self.admin_token}",
            )
        self.assertEqual(ctx_rec.exception.status_code, 410)

        # Active PayPur settlement unlocks the ITINERARY booking atomically
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import (
            _process_paypur_settlement,
            calculate_paypur_callback_signature,
        )

        orig_key = settings.PAYPUR_API_KEY
        orig_sec = settings.PAYPUR_SIGNING_SECRET
        settings.PAYPUR_API_KEY = "test_p25_paypur_key"
        settings.PAYPUR_SIGNING_SECRET = "test_p25_paypur_secret"
        try:
            with connect() as c:
                c.execute(
                    """
                    INSERT OR REPLACE INTO paypur_transactions (
                        id, order_id, booking_id, user_id, amount_inr, currency,
                        product_info, firstname, email, phone, pay_url, cancel_token,
                        status, verification_status, created_at, updated_at
                    ) VALUES ('pp_tx_p25', 'pp_ord_p25_itin', 'BK-P25-ITIN', 'user_p25_cust', 99.0, 'INR',
                              'Konkan Itinerary', 'Phase25', 'p25cust@roamingiq.in', '9876543210',
                              'https://upi.paypur.in/pay/p25', 'tok_p25', 'INITIATED', 'PENDING_VERIFICATION', ?, ?)
                    """,
                    (now, now),
                )
            cb_sig = calculate_paypur_callback_signature("PP_TXN_P25_1", "pp_ord_p25_itin", "paid", "99.00", settings.PAYPUR_SIGNING_SECRET)
            with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "PP_TXN_P25_1"}):
                pp_res = _process_paypur_settlement({
                    "order_id": "pp_ord_p25_itin",
                    "txn_id": "PP_TXN_P25_1",
                    "status": "paid",
                    "amount": "99.00",
                    "signature": cb_sig,
                })
            self.assertEqual(pp_res["status"], "SUCCESS")
            self.assertEqual(pp_res["booking_status"], "CONFIRMED")
            with connect() as c:
                unlocked = c.execute(
                    "SELECT * FROM user_unlocks WHERE user_id='user_p25_cust'"
                ).fetchone()
            self.assertIsNotNone(unlocked)
        finally:
            settings.PAYPUR_API_KEY = orig_key
            settings.PAYPUR_SIGNING_SECRET = orig_sec

    async def test_02_password_reset_honest_smtp_status_and_confirm_flow(self):
        settings.SMTP_HOST = ""
        settings.SMTP_USER = ""
        res_unconfigured = await request_password_reset(PasswordResetRequest(email="p25cust@roamingiq.in", phone="+919876543210"))
        self.assertFalse(res_unconfigured["smtp_configured"])
        self.assertFalse(res_unconfigured["email_dispatched"])
        self.assertEqual(res_unconfigured["delivery_status"], "ACCEPTED")
        with connect() as c:
            unusable = c.execute("SELECT COUNT(*) AS n FROM password_resets WHERE email='p25cust@roamingiq.in' AND used=0").fetchone()
        self.assertEqual(unusable["n"], 0)

        # Configure SMTP with mocked smtplib.SMTP
        settings.SMTP_HOST = "smtp.roamingiq.local"
        settings.SMTP_PORT = 587
        settings.SMTP_USER = "noreply@roamingiq.in"
        settings.SMTP_PASSWORD = "secret"
        settings.SMTP_FROM = "noreply@roamingiq.in"
        settings.SMTP_USE_TLS = True
        _FakeSmtpServer.sent_messages.clear()

        with patch("smtplib.SMTP", _FakeSmtpServer):
            res_dispatched = await request_password_reset(PasswordResetRequest(email="p25cust@roamingiq.in", phone="+919876543210"))

        self.assertTrue(res_dispatched["smtp_configured"])
        self.assertFalse(res_dispatched["email_dispatched"])
        self.assertEqual(res_dispatched["delivery_status"], "ACCEPTED")
        self.assertEqual(len(_FakeSmtpServer.sent_messages), 1)

        email_body = _FakeSmtpServer.sent_messages[0].get_content()
        token = email_body.split("Your one-time reset token is:", 1)[1].strip().splitlines()[0]
        with connect() as c:
            row = c.execute(
                "SELECT token FROM password_resets WHERE email='p25cust@roamingiq.in' ORDER BY expires_at DESC LIMIT 1"
            ).fetchone()
        self.assertIsNotNone(row)
        self.assertNotEqual(row["token"], token)  # Only the SHA-256 digest is stored.

        conf_res = await confirm_password_reset(PasswordResetConfirmRequest(token=token, new_password="NewPass@2026"))
        self.assertEqual(conf_res["status"], "SUCCESS")

        # Single-use check
        with self.assertRaises(HTTPException) as reuse_exc:
            await confirm_password_reset(PasswordResetConfirmRequest(token=token, new_password="AnotherPass@2026"))
        self.assertEqual(reuse_exc.exception.status_code, 400)

        # Customer can log in with new password
        login_res = await login_customer(LoginRequest(email="p25cust@roamingiq.in", password="NewPass@2026"))
        self.assertEqual(login_res["status"], "SUCCESS")

    async def test_03_custom_trip_proposal_and_status_lifecycle(self):
        cust = {"user_id": "user_p25_cust", "role": "CUSTOMER"}
        admin_auth = {"sub": "admin_p25", "role": "ADMIN", "is_admin": True}
        created = await create_trip_request(
            TripRequestCreate(
                origin="Pune",
                destination="Gokarna",
                start_date="2026-12-10",
                duration_days=4,
                travellers=3,
                budget_inr=9000,
                preferences=["Beach", "Trekking"],
                notes="Need sunset shack accommodation",
            ),
            current_user=cust,
        )
        req_id = created["id"]

        st_res = await update_trip_request_status(
            req_id,
            TripRequestStatusUpdate(status="UNDER_REVIEW", admin_notes="Assigning coastal specialist"),
            admin_auth=admin_auth,
        )
        self.assertEqual(st_res["new_status"], "UNDER_REVIEW")

        prop_res = await send_trip_request_proposal(
            req_id,
            TripProposalRequest(
                title="Gokarna Beach Trek Curated",
                total_price_inr=24500,
                duration_days=4,
                accommodation_summary="Kudle Beach Eco Cottages",
                transport_summary="Private Innova from Hubli",
                activities_summary="5 Beaches Trek + Mirjan Fort",
                inclusions=["Breakfast", "Boat Ride"],
                exclusions=["Flights"],
                assigned_consultant="Akash Wanve",
                admin_notes="Quote valid 5 days",
            ),
            admin_auth=admin_auth,
        )
        self.assertEqual(prop_res["request_status"], "PROPOSAL_SENT")
        self.assertEqual(prop_res["proposal"]["total_price_inr"], 24500)

        listed = await list_trip_requests(current_user=cust)
        matched = [r for r in listed["requests"] if r["id"] == req_id]
        self.assertEqual(len(matched), 1)
        self.assertEqual(matched[0]["status"], "PROPOSAL_SENT")
        self.assertEqual(matched[0]["proposal"]["title"], "Gokarna Beach Trek Curated")

    async def test_04_admin_settings_monetization_knowledge_and_announcements(self):
        admin_auth = {"sub": "admin_p25", "role": "ADMIN", "is_admin": True}

        # Platform settings persistence
        await update_platform_settings(
            PlatformSettingsRequest(commission_rate=14, cancellation_window_hours=48),
            admin_auth=admin_auth,
        )
        fetched_settings = await get_platform_settings()
        self.assertEqual(fetched_settings["settings"]["commission_rate"], 14)
        self.assertEqual(fetched_settings["settings"]["cancellation_window_hours"], 48)

        # Free itineraries cap & persistence
        free_res = await update_free_itineraries(
            FreeItinerariesUpdateRequest(destination_ids=["dest_dapoli", "dest_goa"]),
            admin_auth=admin_auth,
        )
        self.assertEqual(free_res["count"], 2)

        with self.assertRaises((HTTPException, AdminHTTPException)) as over50:
            await update_free_itineraries(
                FreeItinerariesUpdateRequest(destination_ids=[f"d_{i}" for i in range(51)]),
                admin_auth=admin_auth,
            )
        self.assertEqual(over50.exception.status_code, 422)

        # Grant + adjust credits + cancel membership
        grant_res = await admin_grant_membership(
            AdminGrantMembershipRequest(user_id="user_p25_cust", plan_id="plan_monthly", reason="VIP Beta"),
            admin_auth=admin_auth,
        )
        self.assertEqual(grant_res["status"], "SUCCESS")

        adj_res = await admin_adjust_credits(
            AdminCreditAdjustRequest(user_id="user_p25_cust", adjustment=2, reason="Loyalty bonus"),
            admin_auth=admin_auth,
        )
# Current itinerary passes are time-based and grant no legacy credits; only the explicit +2 adjustment is available.
        self.assertEqual(adj_res["available_credits"], 2)

        cancel_res = await admin_cancel_membership(
            "user_p25_cust",
            AdminCancelMembershipRequest(reason="End of test"),
            admin_auth=admin_auth,
        )
        self.assertEqual(cancel_res["new_status"], "CANCELLED")

        # AI usage reset & cache clear + knowledge status
        reset_res = await reset_ai_usage_endpoint(admin_auth=admin_auth)
        self.assertEqual(reset_res["status"], "SUCCESS")
        clear_res = await clear_cache_endpoint()
        self.assertTrue(clear_res["ok"])

        know_res = await update_knowledge_document_status("dk_beed", {"review_status": "UNDER_REVIEW"})
        self.assertEqual(know_res["review_status"], "UNDER_REVIEW")

        # Community announcements
        ann_res = await list_community_announcements()
        self.assertEqual(ann_res["status"], "SUCCESS")
        self.assertTrue(any(a["title"] == "Coastal Weather Advisory" for a in ann_res["announcements"]))


if __name__ == "__main__":
    unittest.main()
