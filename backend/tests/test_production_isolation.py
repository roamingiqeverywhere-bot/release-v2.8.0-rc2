import os
import unittest
import sqlite3
import time
import tempfile
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.app.api.endpoints.auth import (
    register_customer,
    login_customer,
    login_operator,
    login_admin,
    seed_default_accounts,
    RegisterRequest,
    LoginRequest,
    OperatorLoginRequest
)
from backend.app.api.endpoints.bookings import list_bookings, create_booking, CreateBookingRequest
from backend.app.core.auth import HTTPException

class TestProductionDataIsolation(unittest.IsolatedAsyncioTestCase):

    @classmethod
    def setUpClass(cls):
        import secrets
        # Create an isolated temporary test database environment
        cls._temp_dir = tempfile.TemporaryDirectory()
        cls._orig_db_path = settings.DATABASE_PATH
        cls.test_db_path = os.path.join(cls._temp_dir.name, "isolated_production_test.db")
        settings.DATABASE_PATH = cls.test_db_path

        cls.test_admin_pwd = f"TestAdmin#{secrets.token_hex(8)}"
        cls.test_partner_pwd = f"TestPartner#{secrets.token_hex(8)}"
        os.environ["TEST_FIXTURE_ADMIN_PASSWORD"] = cls.test_admin_pwd
        os.environ["TEST_FIXTURE_PARTNER_PASSWORD"] = cls.test_partner_pwd

        # Initialize fresh schema, canonical routes, and seed default fixture accounts
        init_db()
        from backend.app.services.bus_route_service import bus_route_service
        bus_route_service.ensure_tables()
        bus_route_service.seed_private_bus_database()
        seed_default_accounts()
        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO private_bus_routes (
                    id, origin_city_id, destination_city_id, origin_name,
                    destination_name, distance_km, est_duration, is_active,
                    created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?, ?)
                """,
                ("route_isolation_b1", "loc_pune", "loc_goa", "Pune", "Goa", 450, "10h", time.time(), time.time()),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO private_bus_schedules (
                    id, route_id, operator_id, operator_name, bus_type, vehicle_type,
                    departure_time, arrival_time, duration, min_fare_inr, max_fare_inr,
                    typical_capacity, updated_at, last_updated_iso
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                ("b1", "route_isolation_b1", "op_vrl", "VRL Travels", "AC Sleeper",
                 "SLEEPER", "20:00", "06:00", "10h", 1250, 1800, "36", time.time(),
                 "2026-12-11T00:00:00Z"),
            )

    @classmethod
    def tearDownClass(cls):
        os.environ.pop("TEST_FIXTURE_ADMIN_PASSWORD", None)
        os.environ.pop("TEST_FIXTURE_PARTNER_PASSWORD", None)
        settings.DATABASE_PATH = cls._orig_db_path
        if cls._temp_dir:
            cls._temp_dir.cleanup()

    def test_01_old_database_unmodified_and_intact(self):
        """Verifies local research database if present has not been modified and holds original data."""
        research_db = "data/roamingiq_research.db"
        if not os.path.exists(research_db):
            self.skipTest(f"{research_db} is untracked for safety and not present in this environment")

        conn = sqlite3.connect(research_db)
        c = conn.cursor()
        users_count = c.execute("SELECT count(*) FROM users").fetchone()[0]
        bookings_count = c.execute("SELECT count(*) FROM bookings").fetchone()[0]
        operators_count = c.execute("SELECT count(*) FROM operators").fetchone()[0]
        conn.close()

        self.assertEqual(users_count, 2, "Original database users count must remain 2")
        self.assertEqual(bookings_count, 18, "Original database bookings count must remain 18")
        self.assertEqual(operators_count, 6, "Original database operators count must remain 6")

    def test_02_production_database_starts_with_zero_customers_and_zero_bookings(self):
        """Verifies clean production database starts with 0 customers, 0 bookings, 0 trip requests."""
        with connect() as c:
            customers = c.execute("SELECT count(*) FROM users WHERE role='CUSTOMER'").fetchone()[0]
            bookings = c.execute("SELECT count(*) FROM bookings").fetchone()[0]
            trip_req = c.execute("SELECT count(*) FROM trip_requests").fetchone()[0]
            self.assertEqual(customers, 0, "Production database must start with zero customers")
            self.assertEqual(bookings, 0, "Production database must start with zero bookings")
            self.assertEqual(trip_req, 0, "Production database must start with zero trip requests")

    async def test_03_fresh_customer_registration_and_zero_bookings_visibility(self):
        """Tests that a newly registered customer starts with 0 bookings and sees only their own data."""
        test_email = f"new_traveler_{int(time.time())}@example.com"
        reg_resp = await register_customer(RegisterRequest(
            email=test_email,
            password="StrongPassword#123",
            full_name="New Test Traveler",
            phone="9876543210"
        ))
        self.assertEqual(reg_resp["status"], "SUCCESS")
        user_id = reg_resp["user_id"]

        user_ctx = {
            "user_id": user_id,
            "email": test_email,
            "role": "CUSTOMER",
            "is_admin": False
        }

        try:
            # Query bookings for this fresh customer
            user_bookings = await list_bookings(category=None, current_user=user_ctx)
            self.assertEqual(len(user_bookings), 0, "Newly registered customer must have exactly zero bookings")

            # Create one booking for this customer
            create_resp = await create_booking(
                CreateBookingRequest(
                    item_id="b1",
                    item_title="Pune -> Goa Sleeper",
                    category="BUS",
                    amount_paid_inr=1250,
                    operator_id="op_vrl",
                    date="2026-12-01",
                    guest_name="New Test Traveler",
                    sub_item_id="L1",
                    payment_mode="UNPAID"
                ),
                current_user=user_ctx
            )
            self.assertEqual(create_resp["status"], "SUCCESS")

            # Verify only this customer can see their booking
            updated_bookings = await list_bookings(category=None, current_user=user_ctx)
            self.assertEqual(len(updated_bookings), 1)
            self.assertEqual(updated_bookings[0]["user_id"], user_id)

            # Another customer context cannot see this booking
            other_customer_ctx = {
                "user_id": "other_random_user",
                "email": "other@example.com",
                "role": "CUSTOMER",
                "is_admin": False
            }
            other_bookings = await list_bookings(category=None, current_user=other_customer_ctx)
            self.assertEqual(len(other_bookings), 0, "Other customer cannot see this customer's bookings")
        finally:
            with connect() as c:
                c.execute("DELETE FROM bookings WHERE user_id=?", (user_id,))
                c.execute("DELETE FROM users WHERE id=?", (user_id,))
                c.execute("DELETE FROM security_audit_logs WHERE user_id=?", (user_id,))

    async def test_04_operator_login_status_gates(self):
        """Verifies approved operators can login, while submitted unapproved operators are rejected."""
        # 1. Approved operator login succeeds
        op_login = await login_operator(OperatorLoginRequest(
            email="partner@beachhousegoa.in",
            password=self.test_partner_pwd
        ))
        self.assertEqual(op_login["status"], "SUCCESS")
        self.assertEqual(op_login["role"], "OPERATOR")

        # 2. Unapproved operator login rejected with HTTP 403
        with self.assertRaises(HTTPException) as cm:
            await login_operator(OperatorLoginRequest(
                email="admin@goatours.in",
                password=self.test_partner_pwd
            ))
        self.assertEqual(cm.exception.status_code, 403)
        self.assertIn("SUBMITTED", cm.exception.detail)

    async def test_05_admin_login_verification(self):
        """Verifies administrator authenticates and normal customers cannot access admin login."""
        # 1. Admin login succeeds
        admin_resp = await login_admin(LoginRequest(
            email="admin@roamingiq.in",
            password=self.test_admin_pwd
        ))
        self.assertEqual(admin_resp["status"], "SUCCESS")
        self.assertEqual(admin_resp["role"], "ADMIN")

        # 2. Non-admin attempting admin login is rejected
        with self.assertRaises(HTTPException) as cm:
            await login_admin(LoginRequest(
                email="random_traveler@example.com",
                password="anypassword"
            ))
        self.assertEqual(cm.exception.status_code, 401)

if __name__ == "__main__":
    unittest.main()
