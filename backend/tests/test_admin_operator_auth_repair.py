import asyncio
import os
import tempfile
import time
import unittest

from backend.app.api.endpoints.admin import (
    StatusUpdateRequest,
    list_operators,
    update_operator_status,
    update_user_status,
)
from backend.app.api.endpoints.auth import (
    FirebaseExchangeRequest,
    LoginRequest,
    OperatorLoginRequest,
    OperatorRegisterRequest,
    exchange_firebase_token,
    get_me,
    login_admin,
    login_operator,
    register_operator,
    seed_default_accounts,
)
from backend.app.core.auth import (
    HTTPException,
    decode_jwt_token,
    get_current_user,
    hash_password,
    require_admin_key,
    require_operator_role,
    verify_password,
)
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.scripts.bootstrap_admin import AdminBootstrapError, provision_initial_admin


class TestAdminOperatorAuthRepair(unittest.TestCase):
    """
    Phase 2 Regression Suite for Admin, SuperAdmin, Operator, Bootstrap Provisioning,
    and Customer Firebase Authentication Parity.
    """

    def setUp(self):
        self._orig_db = settings.DATABASE_PATH
        self._orig_env = settings.ENVIRONMENT
        self._orig_jwt = settings.JWT_SECRET_KEY
        self._orig_seed = settings.SEED_ON_STARTUP

        self._tmp = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        self._tmp.close()

        settings.DATABASE_PATH = self._tmp.name
        settings.ENVIRONMENT = "preview"
        settings.JWT_SECRET_KEY = "phase2-admin-operator-regression-jwt-secret"
        init_db()

        # Start each test with clean users and operators tables
        with connect() as c:
            c.execute("DELETE FROM users")
            c.execute("DELETE FROM operators")

    def tearDown(self):
        settings.DATABASE_PATH = self._orig_db
        settings.ENVIRONMENT = self._orig_env
        settings.JWT_SECRET_KEY = self._orig_jwt
        settings.SEED_ON_STARTUP = self._orig_seed
        for k in (
            "BOOTSTRAP_ADMIN_EMAIL",
            "BOOTSTRAP_ADMIN_PASSWORD",
            "BOOTSTRAP_ADMIN_NAME",
            "BOOTSTRAP_ADMIN_ROLE",
        ):
            os.environ.pop(k, None)
        if os.path.exists(self._tmp.name):
            os.unlink(self._tmp.name)

    def test_01_missing_admin_rejection_and_no_auto_seed_in_production(self):
        # Verify production startup does not auto-provision an admin account
        settings.ENVIRONMENT = "production"
        seed_default_accounts()
        settings.ENVIRONMENT = "preview"
        with connect() as c:
            count = c.execute("SELECT COUNT(*) n FROM users WHERE role IN ('ADMIN', 'SUPERADMIN')").fetchone()["n"]
        self.assertEqual(count, 0)

        # Missing admin must fail with HTTP 401
        with self.assertRaises(HTTPException) as ctx:
            asyncio.run(login_admin(LoginRequest(email="missing.admin@roamingiq.in", password="AnyPassword#123")))
        self.assertEqual(ctx.exception.status_code, 401)
        self.assertIn("Invalid administrator credentials", ctx.exception.detail)

    def test_02_one_time_bootstrap_provisions_admin_and_refuses_overwrite(self):
        os.environ["BOOTSTRAP_ADMIN_EMAIL"] = "central.admin@roamingiq.in"
        os.environ["BOOTSTRAP_ADMIN_PASSWORD"] = "StrongAdminPass#2026"
        os.environ["BOOTSTRAP_ADMIN_NAME"] = "Central Platform Admin"
        os.environ["BOOTSTRAP_ADMIN_ROLE"] = "ADMIN"

        res = provision_initial_admin()
        self.assertEqual(res["status"], "PROVISIONED")
        self.assertEqual(res["email"], "central.admin@roamingiq.in")
        self.assertEqual(res["role"], "ADMIN")
        self.assertEqual(res["account_status"], "ACTIVE")
        self.assertNotIn("password", res)
        self.assertNotIn("password_hash", res)
        self.assertNotIn("salt", res)

        # Verify stored hash uses exact PBKDF2-HMAC-SHA256 verification
        with connect() as c:
            row = c.execute("SELECT * FROM users WHERE email='central.admin@roamingiq.in'").fetchone()
        self.assertIsNotNone(row)
        self.assertTrue(verify_password("StrongAdminPass#2026", row["password_hash"], row["salt"]))

        # Second invocation must strictly refuse to overwrite existing admin
        os.environ["BOOTSTRAP_ADMIN_PASSWORD"] = "AttemptedOverwritePass#999"
        with self.assertRaises(AdminBootstrapError):
            provision_initial_admin()

        # Original password must still be intact
        with connect() as c:
            row_after = c.execute("SELECT * FROM users WHERE email='central.admin@roamingiq.in'").fetchone()
        self.assertTrue(verify_password("StrongAdminPass#2026", row_after["password_hash"], row_after["salt"]))
        self.assertFalse(verify_password("AttemptedOverwritePass#999", row_after["password_hash"], row_after["salt"]))

    def test_03_admin_login_success_and_invalid_password_rejection(self):
        os.environ["BOOTSTRAP_ADMIN_EMAIL"] = "admin@roamingiq.in"
        os.environ["BOOTSTRAP_ADMIN_PASSWORD"] = "VerifiedAdmin#2026"
        provision_initial_admin()

        # Invalid password rejected with 401
        with self.assertRaises(HTTPException) as bad_ctx:
            asyncio.run(login_admin(LoginRequest(email="admin@roamingiq.in", password="WrongPassword#000")))
        self.assertEqual(bad_ctx.exception.status_code, 401)
        self.assertIn("Invalid administrator credentials", bad_ctx.exception.detail)

        # Valid password succeeds and returns ADMIN JWT
        login_res = asyncio.run(login_admin(LoginRequest(email="admin@roamingiq.in", password="VerifiedAdmin#2026")))
        self.assertEqual(login_res["status"], "SUCCESS")
        self.assertEqual(login_res["role"], "ADMIN")
        self.assertTrue(login_res["token"])

        claims = decode_jwt_token(login_res["token"])
        self.assertIsNotNone(claims)
        self.assertEqual(claims["role"], "ADMIN")

        me_ctx = asyncio.run(get_current_user(authorization=f"Bearer {login_res['token']}"))
        self.assertTrue(me_ctx["is_admin"])
        me_res = asyncio.run(get_me(current_user=me_ctx))
        self.assertEqual(me_res["user"]["role"], "ADMIN")
        self.assertTrue(me_res["user"]["is_admin"])

    def test_04_superadmin_login_success_and_jwt_claims(self):
        p_hash, salt = hash_password("SuperAdminSecret#2026")
        with connect() as c:
            c.execute(
                """
                INSERT INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'SUPERADMIN', 'ACTIVE', ?)
                """,
                ("user_superadmin_01", "founder@roamingiq.in", p_hash, salt, "Platform Founder", "", time.time()),
            )

        login_res = asyncio.run(login_admin(LoginRequest(email="founder@roamingiq.in", password="SuperAdminSecret#2026")))
        self.assertEqual(login_res["status"], "SUCCESS")
        self.assertEqual(login_res["role"], "SUPERADMIN")
        self.assertEqual(login_res["user_id"], "user_superadmin_01")

        claims = decode_jwt_token(login_res["token"])
        self.assertEqual(claims["role"], "SUPERADMIN")

        admin_payload = asyncio.run(require_admin_key(authorization=f"Bearer {login_res['token']}"))
        self.assertEqual(admin_payload["role"], "SUPERADMIN")

    def test_05_suspended_admin_rejection_on_login_and_admin_endpoints(self):
        os.environ["BOOTSTRAP_ADMIN_EMAIL"] = "suspended.admin@roamingiq.in"
        os.environ["BOOTSTRAP_ADMIN_PASSWORD"] = "AdminPass#2026"
        boot = provision_initial_admin()
        admin_id = boot["user_id"]

        # Issue token while active
        active_login = asyncio.run(login_admin(LoginRequest(email="suspended.admin@roamingiq.in", password="AdminPass#2026")))
        token = active_login["token"]

        # Suspend the admin account
        asyncio.run(update_user_status(admin_id, StatusUpdateRequest(status="SUSPENDED", reason="Security review"), admin_auth=asyncio.run(require_admin_key(authorization=f"Bearer {token}"))))

        # Subsequent login attempt must fail with HTTP 403
        with self.assertRaises(HTTPException) as login_ctx:
            asyncio.run(login_admin(LoginRequest(email="suspended.admin@roamingiq.in", password="AdminPass#2026")))
        self.assertEqual(login_ctx.exception.status_code, 403)
        self.assertIn("suspended", login_ctx.exception.detail.lower())

        # Existing token must also be rejected on admin endpoints and /auth/me
        with self.assertRaises(HTTPException) as guard_ctx:
            asyncio.run(require_admin_key(authorization=f"Bearer {token}"))
        self.assertEqual(guard_ctx.exception.status_code, 403)

    def test_06_operator_registration_rejection_before_approval_and_login_after_admin_approval(self):
        # 1. Provision Admin
        os.environ["BOOTSTRAP_ADMIN_EMAIL"] = "ops.admin@roamingiq.in"
        os.environ["BOOTSTRAP_ADMIN_PASSWORD"] = "OpsAdmin#2026"
        provision_initial_admin()
        admin_login = asyncio.run(login_admin(LoginRequest(email="ops.admin@roamingiq.in", password="OpsAdmin#2026")))
        admin_bearer = f"Bearer {admin_login['token']}"

        # 2. Register Operator -> defaults to SUBMITTED
        reg_res = asyncio.run(
            register_operator(
                OperatorRegisterRequest(
                    business_name="Konkan Coastal Ferries",
                    category="Bus Operator",
                    contact_name="Sandeep Naik",
                    contact_email="dispatch@konkanferries.in",
                    password="OperatorPass#2026",
                )
            )
        )
        self.assertEqual(reg_res["status"], "SUBMITTED")
        op_id = reg_res["operator_id"]
        self.assertTrue(op_id.startswith("op_"))

        # 3. Operator login before approval must fail with HTTP 403
        with self.assertRaises(HTTPException) as unapproved_ctx:
            asyncio.run(login_operator(OperatorLoginRequest(email="dispatch@konkanferries.in", password="OperatorPass#2026")))
        self.assertEqual(unapproved_ctx.exception.status_code, 403)
        self.assertIn("SUBMITTED", unapproved_ctx.exception.detail)

        # 4. Operator invalid password must fail with HTTP 401
        with self.assertRaises(HTTPException) as bad_pwd_ctx:
            asyncio.run(login_operator(OperatorLoginRequest(email="dispatch@konkanferries.in", password="WrongOperatorPassword")))
        self.assertEqual(bad_pwd_ctx.exception.status_code, 401)
        self.assertIn("Invalid operator password", bad_pwd_ctx.exception.detail)

        # 5. Admin lists operators and approves the SUBMITTED operator
        asyncio.run(require_admin_key(authorization=admin_bearer))
        ops_list = asyncio.run(list_operators())
        self.assertTrue(any(o["id"] == op_id and o["status"] == "SUBMITTED" for o in ops_list))

        approve_res = asyncio.run(
            update_operator_status(op_id, StatusUpdateRequest(status="APPROVED", reason="KYC verified"), admin_auth=asyncio.run(require_admin_key(authorization=admin_bearer)))
        )
        self.assertEqual(approve_res["status"], "SUCCESS")
        self.assertEqual(approve_res["new_status"], "APPROVED")

        # 6. Operator login after approval succeeds by email AND by operator_id
        op_login = asyncio.run(
            login_operator(OperatorLoginRequest(email="dispatch@konkanferries.in", password="OperatorPass#2026"))
        )
        self.assertEqual(op_login["status"], "SUCCESS")
        self.assertEqual(op_login["operator_id"], op_id)
        self.assertEqual(op_login["user_id"], op_id)
        self.assertEqual(op_login["business_name"], "Konkan Coastal Ferries")
        self.assertEqual(op_login["full_name"], "Konkan Coastal Ferries")
        self.assertEqual(op_login["role"], "OPERATOR")
        self.assertTrue(op_login["token"])

        op_login_by_id = asyncio.run(
            login_operator(OperatorLoginRequest(email=op_id, password="OperatorPass#2026"))
        )
        self.assertEqual(op_login_by_id["status"], "SUCCESS")
        self.assertEqual(op_login_by_id["operator_id"], op_id)

        # 7. Verify operator JWT passes require_operator_role and /auth/me
        op_payload = asyncio.run(require_operator_role(authorization=f"Bearer {op_login['token']}"))
        self.assertEqual(op_payload["operator_id"], op_id)
        me_ctx = asyncio.run(get_current_user(authorization=f"Bearer {op_login['token']}"))
        me_res = asyncio.run(get_me(current_user=me_ctx))
        self.assertEqual(me_res["user"]["operator_id"], op_id)
        self.assertEqual(me_res["user"]["account_status"], "APPROVED")

    def test_07_customer_firebase_exchange_regression_and_non_admin_isolation(self):
        fb_res = asyncio.run(
            exchange_firebase_token(
                FirebaseExchangeRequest(
                    id_token="test_token_cust901",
                    full_name="Priya Deshmukh",
                    phone="+919822112233",
                )
            )
        )
        self.assertEqual(fb_res["status"], "SUCCESS")
        self.assertEqual(fb_res["role"], "CUSTOMER")
        self.assertTrue(fb_res["token"])

        # Customer account cannot log in through /admin/login
        with self.assertRaises(HTTPException) as admin_attempt:
            asyncio.run(login_admin(LoginRequest(email=fb_res["email"], password="AnyPassword")))
        self.assertEqual(admin_attempt.exception.status_code, 401)


if __name__ == "__main__":
    unittest.main()
