import os
import sys
import tempfile
import time
import unittest
import uuid

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..")))
from backend.app.core.config import settings
from backend.app.core.db import init_db, connect
from backend.app.api.endpoints.auth import (
    exchange_firebase_token,
    FirebaseExchangeRequest,
    login_admin,
    login_operator,
    LoginRequest,
    OperatorLoginRequest,
    seed_default_accounts,
    HTTPException
)
from backend.app.core.auth import decode_jwt_token, hash_password, create_jwt_token

_temp_test_dir = None
ORIG_DB_PATH = settings.DATABASE_PATH

def setUpModule():
    global _temp_test_dir
    _temp_test_dir = tempfile.TemporaryDirectory()
    settings.DATABASE_PATH = os.path.join(_temp_test_dir.name, "fb_exchange_test.db")
    init_db()
    seed_default_accounts()

def tearDownModule():
    global _temp_test_dir
    settings.DATABASE_PATH = ORIG_DB_PATH
    if _temp_test_dir:
        _temp_test_dir.cleanup()

class TestFirebaseExchange(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        # Create test customer and admin records
        with connect() as c:
            admin_pwd, admin_salt = hash_password("AdminPass#2026")
            c.execute("""
            INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
            VALUES ('user_admin_test', 'admin_fb@roamingiq.in', ?, ?, 'Admin FB Test', 'ADMIN', 'ACTIVE', ?)
            """, (admin_pwd, admin_salt, time.time()))

            op_pwd, op_salt = hash_password("OperatorPass#2026")
            c.execute("""
            INSERT OR REPLACE INTO operators (id, business_name, category, contact_name, contact_email, password_hash, salt, status, created_at)
            VALUES ('op_fb_test', 'FB Stays Resort', 'Resort', 'Host Test', 'op_fb@roamingiq.in', ?, ?, 'APPROVED', ?)
            """, (op_pwd, op_salt, time.time()))

    async def test_01_empty_token_rejected(self):
        with self.assertRaises(HTTPException) as ctx:
            await exchange_firebase_token(FirebaseExchangeRequest(id_token=""))
        self.assertEqual(ctx.exception.status_code, 422)

    async def test_02_invalid_token_returns_401(self):
        with self.assertRaises(HTTPException) as ctx:
            await exchange_firebase_token(FirebaseExchangeRequest(id_token="completely_invalid_garbage_token"))
        self.assertEqual(ctx.exception.status_code, 401)
        self.assertIn("invalid or expired", ctx.exception.detail)

    async def test_03_valid_token_exchanges_and_creates_neon_customer(self):
        test_uid = f"fb_user_{uuid.uuid4().hex[:8]}"
        res = await exchange_firebase_token(
            FirebaseExchangeRequest(
                id_token=f"test_token_{test_uid}",
                full_name="Pooja Sharma",
                phone="+919876543210"
            )
        )
        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["role"], "CUSTOMER")
        self.assertEqual(res["full_name"], "Pooja Sharma")
        self.assertTrue(res["token"])

        # Verify decoded JWT
        decoded = decode_jwt_token(res["token"])
        self.assertIsNotNone(decoded)
        self.assertEqual(decoded["role"], "CUSTOMER")
        self.assertEqual(decoded["sub"], res["user_id"])

        # Verify Neon PostgreSQL / DB user record
        with connect() as c:
            row = c.execute("SELECT * FROM users WHERE id=?", (res["user_id"],)).fetchone()
            self.assertIsNotNone(row)
            self.assertEqual(row["role"], "CUSTOMER")
            # Invariant: Never store Firebase passwords in Neon
            self.assertTrue(row["password_hash"].startswith("FIREBASE_AUTH_"))

    async def test_04_existing_user_exchange_preserves_identity(self):
        test_uid = f"fb_user_{uuid.uuid4().hex[:8]}"
        res1 = await exchange_firebase_token(
            FirebaseExchangeRequest(
                id_token=f"test_token_{test_uid}",
                full_name="Anand K",
                phone="+919876543211"
            )
        )
        user_id_1 = res1["user_id"]

        # Second login with same Firebase token/uid
        res2 = await exchange_firebase_token(
            FirebaseExchangeRequest(
                id_token=f"test_token_{test_uid}",
                full_name="Anand K Updated"
            )
        )
        self.assertEqual(res2["user_id"], user_id_1)
        self.assertEqual(res2["status"], "SUCCESS")

    async def test_05_admin_and_operator_regression_intact(self):
        # Admin login directly
        admin_res = await login_admin(LoginRequest(email="admin_fb@roamingiq.in", password="AdminPass#2026"))
        self.assertEqual(admin_res["status"], "SUCCESS")
        self.assertEqual(admin_res["role"], "ADMIN")

        # Operator login directly
        op_res = await login_operator(OperatorLoginRequest(email="op_fb@roamingiq.in", password="OperatorPass#2026"))
        self.assertEqual(op_res["status"], "SUCCESS")
        self.assertEqual(op_res["role"], "OPERATOR")

    async def test_06_expired_token_rejected(self):
        # Create an expired token
        expired_payload = {
            "sub": "user_expired_fb_test",
            "email": "expired_fb@roamingiq.in",
            "exp": time.time() - 3600
        }
        expired_token = create_jwt_token(expired_payload)

        with self.assertRaises(HTTPException) as ctx:
            await exchange_firebase_token(FirebaseExchangeRequest(id_token=expired_token))
        self.assertEqual(ctx.exception.status_code, 401)
        self.assertIn("invalid or expired", ctx.exception.detail)

    async def test_07_duplicate_email_registration_handled(self):
        # 1. Existing user in Neon
        with connect() as c:
            c.execute("""
            INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
            VALUES ('usr_dup_test', 'dup_customer@roamingiq.in', 'FIREBASE_AUTH_prev', 'salt', 'Original Name', 'CUSTOMER', 'ACTIVE', ?)
            """, (time.time(),))

        # 2. Exchanging Firebase token with same email resolves to existing Neon record
        valid_jwt = create_jwt_token({
            "sub": "fb_new_uid_same_email",
            "email": "dup_customer@roamingiq.in",
            "full_name": "Updated Name"
        })
        res = await exchange_firebase_token(FirebaseExchangeRequest(id_token=valid_jwt))
        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["user_id"], "usr_dup_test")
        self.assertEqual(res["email"], "dup_customer@roamingiq.in")
