import os
import re
import tempfile
from datetime import date
import time
import unittest
from pathlib import Path

from backend.app.api.endpoints.admin import StatusUpdateRequest, list_admin_bookings, update_operator_status
from backend.app.api.endpoints.auth import (
    OperatorLoginRequest,
    OperatorRegisterRequest,
    login_operator,
    register_operator,
    seed_default_accounts,
)
from backend.app.api.endpoints.bookings import CreateBookingRequest, create_booking, list_bookings
from backend.app.api.endpoints.support import SupportThreadCreateRequest, create_support_thread
from backend.app.api.endpoints.operators import (
    BookingActionRequest,
    HTTPException as OperatorsHTTPException,
    process_booking_action,
)
from backend.app.api.endpoints.packages import _has_future_departure_dates
from backend.app.api.endpoints.payments import (
    MEMBERSHIP_PLANS,
    DirectUpiInitiateRequest,
    initiate_direct_upi_payment,
    list_membership_plans,
)
from backend.app.core.auth import HTTPException, create_jwt_token, hash_password, require_admin_key
from backend.app.core.config import settings
from backend.app.core.db import connect, connect_write_tx, get_database_status, init_db
from backend.app.services.firestore_sync import FirestoreSyncService


class TestProductionReadinessRepairs(unittest.IsolatedAsyncioTestCase):
    @classmethod
    def setUpClass(cls):
        cls._tmp_dir = tempfile.TemporaryDirectory(prefix="riq_prod_ready_")
        cls._orig_db_path = settings.DATABASE_PATH
        settings.DATABASE_PATH = os.path.join(cls._tmp_dir.name, "prod_ready_test.db")
        init_db()
        seed_default_accounts()

        p_hash, salt = hash_password("pass1234")
        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', ?)
                """,
                ("user_pr_1", "pr1@roamingiq.in", p_hash, salt, "Prod Ready Traveler", "9999900001", time.time()),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO packages (
                    id, title, destination, category, description, highlights_json,
                    cover_image_url, gallery_json, price_inr, discounted_price_inr,
                    duration_days, duration_nights, inclusions_json, exclusions_json,
                    terms_json, cancellation_policy, min_group_size, max_group_size,
                    is_featured, is_trending, is_recommended, status,
                    booking_deadline_days, created_at, updated_at
                ) VALUES (
                    'pkg_pr_catalog', 'Coorg Mist Expedition', 'Coorg', 'Adventure', 'Scenic stay & trek', '[]',
                    'https://res.cloudinary.com/demo/image/upload/coorg.jpg', '[]', 12000, 8999,
                    3, 2, '[]', '[]', '[]', 'Standard policy', 2, 20, 1, 0, 1, 'PUBLISHED', 1, ?, ?
                )
                """,
                (time.time(), time.time()),
            )
            c.execute("UPDATE packages SET operator_id=? WHERE id=?", ("op_vrl", "pkg_pr_catalog"))
            c.executemany(
                """
                INSERT OR REPLACE INTO package_departures
                    (id, package_id, departure_date, available_slots, total_capacity, status)
                VALUES (?, ?, ?, ?, ?, 'AVAILABLE')
                """,
                [
                    ("dep_pkg_pr_20270110", "pkg_pr_catalog", "2027-01-10", 20, 20),
                    ("dep_pkg_pr_20270112", "pkg_pr_catalog", "2027-01-12", 20, 20),
                    ("dep_pkg_pr_20270113", "pkg_pr_catalog", "2027-01-13", 20, 20),
                    ("dep_pkg_pr_20270114", "pkg_pr_catalog", "2027-01-14", 20, 20),
                ],
            )

        cls.customer_ctx = {
            "user_id": "user_pr_1",
            "email": "pr1@roamingiq.in",
            "role": "CUSTOMER",
            "full_name": "Prod Ready Traveler",
            "is_admin": False,
        }
        cls.operator_ctx = {
            "user_id": "op_vrl",
            "email": "dispatch@vrltravels.in",
            "operator_id": "op_vrl",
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
        cls.customer_token = create_jwt_token({"sub": "user_pr_1", "email": "pr1@roamingiq.in", "role": "CUSTOMER"})
        cls.operator_token = create_jwt_token(
            {"sub": "op_vrl", "email": "dispatch@vrltravels.in", "operator_id": "op_vrl", "role": "OPERATOR"}
        )
        cls.admin_token = create_jwt_token({"sub": "user_admin_001", "email": "admin@roamingiq.in", "role": "ADMIN"})

    @classmethod
    def tearDownClass(cls):
        settings.DATABASE_PATH = cls._orig_db_path
        cls._tmp_dir.cleanup()

    def test_package_publication_requires_a_future_departure_date(self):
        today = date(2026, 12, 23)
        self.assertTrue(_has_future_departure_dates(["2026-12-23"], today=today))
        self.assertTrue(_has_future_departure_dates(["2027-01-10"], today=today))
        self.assertFalse(_has_future_departure_dates(["2026-12-22"], today=today))
        self.assertFalse(_has_future_departure_dates(["not-a-date"], today=today))
        self.assertFalse(_has_future_departure_dates([], today=today))

    async def test_02_membership_plans_enforce_server_authoritative_pricing(self):
        plans_resp = await list_membership_plans()
        plans_by_id = {p["plan_id"]: p for p in plans_resp["plans"]}
        self.assertEqual(set(plans_by_id), {"plan_daily", "plan_monthly", "plan_six_month", "plan_yearly"})
        self.assertEqual(plans_by_id["plan_monthly"]["price_inr"], 999)
        self.assertEqual(plans_by_id["plan_daily"]["price_inr"], 99)
        self.assertEqual(plans_by_id["plan_six_month"]["price_inr"], 4999)
        self.assertEqual(plans_by_id["plan_yearly"]["price_inr"], 10999)
        self.assertEqual(plans_by_id["plan_six_month"]["price_inr"], MEMBERSHIP_PLANS["plan_six_month"]["price_inr"])
        self.assertEqual(plans_by_id["plan_yearly"]["price_inr"], 10999)

        from backend.app.core.db import connect
        with connect() as c:
            dest = c.execute("SELECT id FROM destinations WHERE is_published=1 AND status='PUBLISHED' LIMIT 1").fetchone()
        self.assertIsNotNone(dest)
        created = await create_booking(
            CreateBookingRequest(
                sub_item_id=dest["id"],
                item_id="plan_daily",
                item_title="Daily Itinerary Pass",
                category="MEMBERSHIP",
                amount_paid_inr=99,
                operator_id="op_vrl",
                date="2026-12-30",
                guest_name="Prod Ready Traveler",
            ),
            current_user=self.customer_ctx,
        )
        bk_id = created["booking_id"]

        # Direct UPI is retired -> raises 410 Gone
        with self.assertRaises(HTTPException) as ctx:
            await initiate_direct_upi_payment(
                DirectUpiInitiateRequest(
                    booking_id=bk_id,
                    amount_inr=1,
                    plan_id="plan_daily",
                    category="MEMBERSHIP",
                    item_title="Daily Itinerary Pass",
                ),
                current_user=self.customer_ctx,
            )
        self.assertEqual(ctx.exception.status_code, 410)

    async def test_03_custom_package_request_is_available_without_itinerary_pass(self):
        # A customer with no active itinerary subscription can still contact RoamingIQ
        # to request a custom package and discuss the final quote.
        response = await create_support_thread(
            SupportThreadCreateRequest(
                subject="Custom package request — Hampi",
                message="Please prepare a custom Hampi package with transport, stay and activities.",
                category="CUSTOM_TRIP",
            ),
            current_user=self.customer_ctx,
        )
        self.assertEqual(response["status"], "SUCCESS")
        with connect() as c:
            thread = c.execute(
                "SELECT user_id, category, subject FROM support_threads WHERE id=?",
                (response["thread_id"],),
            ).fetchone()
        self.assertIsNotNone(thread)
        self.assertEqual(thread["user_id"], "user_pr_1")
        self.assertEqual(thread["category"], "CUSTOM_TRIP")
        self.assertEqual(thread["subject"], "Custom package request — Hampi")

    async def test_04_operator_register_starts_submitted_and_requires_admin_approval(self):
        reg = await register_operator(
            OperatorRegisterRequest(
                business_name="Konkan Voyagers",
                category="Travel Operator",
                contact_name="Sagar Joshi",
                contact_email="sagar@konkanvoyagers.in",
                password="operator_pass_2026",
            )
        )
        self.assertEqual(reg["status"], "SUBMITTED")
        op_id = reg["operator_id"]

        with connect() as c:
            row = c.execute("SELECT status FROM operators WHERE id=?", (op_id,)).fetchone()
            self.assertEqual(row["status"], "SUBMITTED")

        # Cannot log in before admin approval
        with self.assertRaises(HTTPException) as pending_login:
            await login_operator(OperatorLoginRequest(email="sagar@konkanvoyagers.in", password="operator_pass_2026"))
        self.assertEqual(pending_login.exception.status_code, 403)

        # Admin approves operator, then operator login works
        approved = await update_operator_status(op_id, StatusUpdateRequest(status="APPROVED", reason="KYC verified"), admin_auth=self.admin_ctx)
        self.assertEqual(approved["new_status"], "APPROVED")

        login_ok = await login_operator(
            OperatorLoginRequest(email="sagar@konkanvoyagers.in", password="operator_pass_2026")
        )
        self.assertEqual(login_ok["status"], "SUCCESS")
        self.assertEqual(login_ok["role"], "OPERATOR")
        self.assertTrue(login_ok["token"])

    async def test_05_operator_accept_blocked_while_awaiting_upi_verification(self):
        created = await create_booking(
            CreateBookingRequest(
                item_id="pkg_pr_catalog",
                item_title="Coorg Mist Expedition",
                category="PACKAGE",
                amount_paid_inr=8999,
                operator_id="op_vrl",
                date="2027-01-10",
                guest_name="Prod Ready Traveler",
            ),
            current_user=self.customer_ctx,
        )
        bk_id = created["booking_id"]

        with connect_write_tx() as c:
            c.execute("UPDATE bookings SET status='AWAITING_UPI_VERIFICATION' WHERE id=?", (bk_id,))

        # Operator ACCEPT must fail closed with 403 and log OPERATOR_UPI_BYPASS_BLOCKED
        with self.assertRaises((HTTPException, OperatorsHTTPException)) as accept_blocked:
            await process_booking_action(
                bk_id,
                BookingActionRequest(action="ACCEPT", reason="Try confirming without reconciliation"),
                current_user=self.operator_ctx,
            )
        self.assertEqual(accept_blocked.exception.status_code, 403)

        with connect() as c:
            bk_status = c.execute("SELECT status FROM bookings WHERE id=?", (bk_id,)).fetchone()["status"]
            audit = c.execute(
                "SELECT event_type, status FROM security_audit_logs WHERE target_resource_id=? ORDER BY id DESC LIMIT 1",
                (bk_id,),
            ).fetchone()
            self.assertEqual(bk_status, "AWAITING_UPI_VERIFICATION")
            self.assertEqual(audit["event_type"], "OPERATOR_UPI_BYPASS_BLOCKED")
            self.assertEqual(audit["status"], "FORBIDDEN")

        # Operator REJECT remains allowed
        rejected = await process_booking_action(
            bk_id,
            BookingActionRequest(action="REJECT", reason="Seat unavailable"),
            current_user=self.operator_ctx,
        )
        self.assertEqual(rejected["new_status"], "REJECTED")

    async def test_06_booking_enforces_catalog_price_and_pagination(self):
        # Attempt to tamper price_inr down to 1 INR for 2 travelers on pkg_pr_catalog (discounted 8999)
        created = await create_booking(
            CreateBookingRequest(
                item_id="pkg_pr_catalog",
                item_title="Coorg Mist Expedition",
                category="PACKAGE",
                amount_paid_inr=1,
                operator_id="op_vrl",
                date="2027-01-10",
                guest_name="Prod Ready Traveler",
                passenger_count=2,
            ),
            current_user=self.customer_ctx,
        )
        self.assertEqual(created["amount_paid_inr"], 8999 * 2)

        # Create extra bookings so pagination window can be tested
        for idx in range(3):
            await create_booking(
                CreateBookingRequest(
                    item_id="pkg_pr_catalog",
                    item_title=f"Coorg Batch {idx}",
                    category="PACKAGE",
                    amount_paid_inr=8999,
                    operator_id="op_vrl",
                    date=f"2027-01-1{idx + 2}",
                    guest_name="Prod Ready Traveler",
                    passenger_count=1,
                ),
                current_user=self.customer_ctx,
            )

        page1 = await list_bookings(category=None, limit=2, offset=0, current_user=self.customer_ctx)
        page2 = await list_bookings(category=None, limit=2, offset=2, current_user=self.customer_ctx)
        self.assertEqual(len(page1), 2)
        self.assertEqual(len(page2), 2)
        self.assertTrue({r["id"] for r in page1}.isdisjoint({r["id"] for r in page2}))

    async def test_07_admin_bookings_enforces_admin_jwt_role(self):
        # Unauthenticated -> 401/403
        with self.assertRaises(HTTPException) as no_auth:
            await require_admin_key(authorization=None, x_admin_key=None)
        self.assertIn(no_auth.exception.status_code, (401, 403))

        # Customer JWT -> 403
        with self.assertRaises(HTTPException) as cust_auth:
            await require_admin_key(authorization=f"Bearer {self.customer_token}", x_admin_key=None)
        self.assertEqual(cust_auth.exception.status_code, 403)

        # Operator JWT -> 403
        with self.assertRaises(HTTPException) as op_auth:
            await require_admin_key(authorization=f"Bearer {self.operator_token}", x_admin_key=None)
        self.assertEqual(op_auth.exception.status_code, 403)

        # Admin JWT -> succeeds and admin bookings list works
        admin_auth = await require_admin_key(authorization=f"Bearer {self.admin_token}", x_admin_key=None)
        self.assertEqual(admin_auth["role"], "ADMIN")
        rows = await list_admin_bookings(limit=50, offset=0)
        self.assertIsInstance(rows, list)
        self.assertGreaterEqual(len(rows), 1)

    async def test_08_firestore_sync_disabled_by_default_and_refuses_default_db(self):
        orig_mirror = settings.FIRESTORE_MIRROR_ENABLED
        orig_db_id = settings.FIRESTORE_DATABASE_ID
        try:
            settings.FIRESTORE_MIRROR_ENABLED = False
            svc_disabled = FirestoreSyncService()
            self.assertFalse(svc_disabled.enabled)
            self.assertEqual(svc_disabled.get_status()["mirror_opt_in"], False)
            self.assertEqual(svc_disabled.get_status()["enabled"], False)
            self.assertFalse(await svc_disabled.sync_booking({"id": "bk_ignored"}))

            # Even when mirror flag is flipped true, "(default)" target must be refused
            settings.FIRESTORE_MIRROR_ENABLED = True
            settings.FIRESTORE_DATABASE_ID = "(default)"
            svc_default = FirestoreSyncService()
            self.assertFalse(svc_default.enabled)
            self.assertIn("(default)", svc_default.disabled_reason)
            self.assertFalse(await svc_default.sync_booking({"id": "bk_blocked"}))
        finally:
            settings.FIRESTORE_MIRROR_ENABLED = orig_mirror
            settings.FIRESTORE_DATABASE_ID = orig_db_id

    def test_09_database_status_and_sqlite_postgres_schema_parity(self):
        status = get_database_status()
        self.assertEqual(status["active_engine"], "sqlite")
        self.assertEqual(status["database_url_configured"], False)

        with connect() as c:
            sqlite_tables = {
                row["name"]
                for row in c.execute(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'knowledge_fts%'"
                ).fetchall()
            }

        schema_path = Path(__file__).resolve().parents[1] / "database" / "postgres_schema.sql"
        self.assertTrue(schema_path.exists(), f"Missing {schema_path}")
        pg_sql = schema_path.read_text(encoding="utf-8")
        pg_tables = set(re.findall(r"CREATE TABLE IF NOT EXISTS\s+([a-zA-Z_][a-zA-Z0-9_]*)", pg_sql))

        self.assertGreaterEqual(len(sqlite_tables), 33)
        missing_in_pg = sqlite_tables - pg_tables
        self.assertEqual(missing_in_pg, set(), f"Tables missing in postgres_schema.sql: {missing_in_pg}")
        self.assertIn("booking_quotes", sqlite_tables)
        self.assertIn("booking_quotes", pg_tables)
        self.assertIn("checkout_date", pg_sql)


if __name__ == "__main__":
    unittest.main()
