import os
import tempfile
import time
import unittest
from backend.app.core.config import settings
from backend.app.core.db import init_db
from backend.app.api.endpoints.auth import seed_default_accounts

_temp_test_dir = None
TEST_DB_PATH = ""
ORIG_DB_PATH = settings.DATABASE_PATH
TEST_PARTNER_PWD = f"TestPartner#{os.urandom(8).hex()}"

def setUpModule():
    global _temp_test_dir, TEST_DB_PATH
    _temp_test_dir = tempfile.TemporaryDirectory()
    TEST_DB_PATH = os.path.join(_temp_test_dir.name, "security_test.db")
    settings.DATABASE_PATH = TEST_DB_PATH
    os.environ["TEST_FIXTURE_PARTNER_PASSWORD"] = TEST_PARTNER_PWD

    # Initialize isolated test database schema and seed default fixture accounts
    init_db()
    from backend.app.services.bus_route_service import bus_route_service
    bus_route_service.ensure_tables()
    seed_default_accounts()
    with connect() as c:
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
            ("route_security_b1", "loc_pune", "loc_goa", "Pune", "Goa", 450, "10h", time.time(), time.time()),
        )
        c.execute(
            """
            INSERT OR REPLACE INTO private_bus_schedules (
                id, route_id, operator_id, operator_name, bus_type, vehicle_type,
                departure_time, arrival_time, duration, min_fare_inr, max_fare_inr,
                typical_capacity, updated_at, last_updated_iso
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            ("b1", "route_security_b1", "op_vrl", "VRL Travels", "AC Sleeper",
             "SLEEPER", "20:00", "06:00", "10h", 1250, 1800, "36", time.time(),
             "2026-12-11T00:00:00Z"),
        )

def tearDownModule():
    global _temp_test_dir
    os.environ.pop("TEST_FIXTURE_PARTNER_PASSWORD", None)
    settings.DATABASE_PATH = ORIG_DB_PATH
    if _temp_test_dir:
        _temp_test_dir.cleanup()

from backend.app.core.auth import (
    create_jwt_token,
    decode_jwt_token,
    hash_password,
    verify_password,
    get_current_user,
    require_admin_key,
    require_operator_role,
    check_owner_or_admin,
    check_operator_ownership,
    HTTPException
)
from backend.app.core.db import connect
from backend.app.api.endpoints.auth import (
    register_customer,
    login_customer,
    login_admin,
    login_operator,
    request_password_reset,
    RegisterRequest,
    LoginRequest,
    OperatorLoginRequest,
    PasswordResetRequest
)
from backend.app.api.endpoints.bookings import (
    list_bookings,
    create_booking,
    get_booking_details,
    update_booking_status,
    CreateBookingRequest,
    UpdateStatusRequest
)

class TestSecurityAndRoleSeparation(unittest.IsolatedAsyncioTestCase):

    def setUp(self):
        self.customer_a_token = create_jwt_token({
            "sub": "user_customer_a",
            "email": "customer_a@test.com",
            "role": "CUSTOMER"
        })
        self.customer_a_ctx = {
            "user_id": "user_customer_a",
            "email": "customer_a@test.com",
            "role": "CUSTOMER",
            "is_admin": False
        }

        self.customer_b_ctx = {
            "user_id": "user_customer_b",
            "email": "customer_b@test.com",
            "role": "CUSTOMER",
            "is_admin": False
        }

        self.operator_vrl_token = create_jwt_token({
            "sub": "op_vrl",
            "email": "dispatch@vrltravels.in",
            "operator_id": "op_vrl",
            "role": "OPERATOR"
        })
        self.operator_vrl_ctx = {
            "user_id": "op_vrl",
            "email": "dispatch@vrltravels.in",
            "operator_id": "op_vrl",
            "role": "OPERATOR",
            "is_admin": False
        }

        self.operator_beach_ctx = {
            "user_id": "op_beachhouse",
            "email": "partner@beachhousegoa.in",
            "operator_id": "op_beachhouse",
            "role": "OPERATOR",
            "is_admin": False
        }

        self.admin_token = create_jwt_token({
            "sub": "user_admin_001",
            "email": "admin@roamingiq.in",
            "role": "ADMIN"
        })
        self.admin_ctx = {
            "user_id": "user_admin_001",
            "email": "admin@roamingiq.in",
            "role": "ADMIN",
            "is_admin": True
        }

    # 1. Normal user tries to access admin APIs -> 403 Forbidden
    async def test_01_normal_user_denied_admin_apis(self):
        with self.assertRaises(HTTPException) as cm:
            await require_admin_key(authorization=f"Bearer {self.customer_a_token}")
        self.assertEqual(cm.exception.status_code, 403)
        self.assertIn("Admin permission required", cm.exception.detail)

    # 2. Normal user tries to access operator APIs -> 403 Forbidden
    async def test_02_normal_user_denied_operator_apis(self):
        with self.assertRaises(HTTPException) as cm:
            await require_operator_role(authorization=f"Bearer {self.customer_a_token}")
        self.assertEqual(cm.exception.status_code, 403)
        self.assertIn("Operator permission required", cm.exception.detail)

    # 3. Operator tries to access admin APIs -> 403 Forbidden
    async def test_03_operator_denied_admin_apis(self):
        with self.assertRaises(HTTPException) as cm:
            await require_admin_key(authorization=f"Bearer {self.operator_vrl_token}")
        self.assertEqual(cm.exception.status_code, 403)
        self.assertIn("Admin permission required", cm.exception.detail)

    # 4. Operator tries to access another operator's data -> 403 Forbidden
    def test_04_operator_cannot_access_or_modify_other_operator_data(self):
        with self.assertRaises(HTTPException) as cm:
            check_operator_ownership("op_beachhouse", self.operator_vrl_ctx)
        self.assertEqual(cm.exception.status_code, 403)
        self.assertIn("not authorized", cm.exception.detail.lower())

        # VRL accessing VRL inventory must succeed
        self.assertTrue(check_operator_ownership("op_vrl", self.operator_vrl_ctx))

    # 5. User A tries to access User B's bookings/requests -> 403 Forbidden
    def test_05_user_a_denied_access_to_user_b_resources(self):
        with self.assertRaises(HTTPException) as cm:
            check_owner_or_admin("user_customer_b", self.customer_a_ctx)
        self.assertEqual(cm.exception.status_code, 403)
        self.assertIn("Access denied", cm.exception.detail)

        # User A accessing User A resources must succeed
        self.assertTrue(check_owner_or_admin("user_customer_a", self.customer_a_ctx))

    # 6. Unauthenticated user tries to access protected endpoints -> 401 Unauthorized
    async def test_06_unauthenticated_request_rejected(self):
        with self.assertRaises(HTTPException) as cm:
            await get_current_user(authorization=None)
        self.assertEqual(cm.exception.status_code, 401)
        self.assertIn("Authentication token", cm.exception.detail)

    # 7. Expired or invalid tokens are rejected -> 401 Unauthorized
    async def test_07_expired_and_invalid_token_rejected(self):
        expired_token = create_jwt_token({
            "sub": "cust_expired",
            "role": "CUSTOMER",
            "exp": time.time() - 3600
        })
        with self.assertRaises(HTTPException) as cm:
            await get_current_user(authorization=f"Bearer {expired_token}")
        self.assertEqual(cm.exception.status_code, 401)

        with self.assertRaises(HTTPException) as cm2:
            await get_current_user(authorization="Bearer garbled.invalid.token")
        self.assertEqual(cm2.exception.status_code, 401)

    # 8. Modified role values from client are rejected
    def test_08_tampered_jwt_signature_rejected(self):
        parts = self.customer_a_token.split(".")
        # Tampered payload claiming ADMIN
        tampered_token = f"{parts[0]}.eyJzdWIiOiAieW91IiwgInJvbGUiOiAiQURNSU4ifQ.{parts[2]}"
        decoded = decode_jwt_token(tampered_token)
        self.assertIsNone(decoded, "Tampered JWT payload with forged signature must decode as None")

    # 9. Password reset cannot be abused
    async def test_09_password_reset_endpoint_safety(self):
        resp = await request_password_reset(PasswordResetRequest(email="nonexistent_target_user@domain.com"))
        self.assertEqual(resp["status"], "SUCCESS")
        self.assertIn("If this email address is registered", resp["message"])

    # 10. Duplicate booking prevention
    async def test_10_duplicate_booking_prevention(self):
        unique_seat = f"L9_{time.time()}"
        req = CreateBookingRequest(
            item_id="b1",
            item_title="Pune -> Goa Sleeper",
            category="BUS",
            amount_paid_inr=1250,
            operator_id="op_vrl",
            date="2026-11-28",
            guest_name="Customer A",
            sub_item_id=unique_seat,
            payment_mode="UPI"
        )
        res1 = await create_booking(req, self.customer_a_ctx)
        self.assertEqual(res1["status"], "SUCCESS")

        # Second attempt for same seat and date must fail with 409 Conflict
        with self.assertRaises(HTTPException) as cm:
            await create_booking(req, self.customer_a_ctx)
        self.assertEqual(cm.exception.status_code, 409)
        self.assertIn("already exists", cm.exception.detail.lower())

    # 11. Cryptographic password hashing and verification
    def test_11_cryptographic_password_hashing(self):
        pwd = "SecureLaunch#2026"
        hashed, salt = hash_password(pwd)
        self.assertNotEqual(pwd, hashed)
        self.assertTrue(verify_password(pwd, hashed, salt))
        self.assertFalse(verify_password("WrongPassword", hashed, salt))

    # 12. Account isolation: New user sees zero bookings
    async def test_12_new_user_sees_zero_bookings(self):
        brand_new_ctx = {
            "user_id": f"user_new_{time.time()}",
            "email": "newbie@wanderer.in",
            "role": "CUSTOMER",
            "is_admin": False
        }
        bookings = await list_bookings(category=None, current_user=brand_new_ctx)
        self.assertEqual(len(bookings), 0, "New customer must see zero bookings on initial account creation")

    # 13. Operator unapproved login rejected
    async def test_13_unapproved_operator_login_rejected(self):
        with self.assertRaises(HTTPException) as cm:
            await login_operator(OperatorLoginRequest(
                email="admin@goatours.in", # op_new_bus has status SUBMITTED
                password=TEST_PARTNER_PWD
            ))
        self.assertEqual(cm.exception.status_code, 403)
        self.assertIn("SUBMITTED", cm.exception.detail)

if __name__ == "__main__":
    unittest.main()
