import hashlib
import hmac
import json
import os
import sqlite3
import unittest
from pathlib import Path
from unittest.mock import patch

from backend.app.core.auth import HTTPException, create_jwt_token
from backend.app.core.config import settings
from backend.cloudflare_worker_app import (
    NAMED_FIRESTORE_DATABASE_ID,
    CloudflareEdgeService,
    FirestoreRestClient,
    NeonHttpClient,
    _convert_qmark_to_dollar_placeholders,
)


class _SimulatedNeonHttpTransport:
    """
    In-memory SQLite-backed simulator of Neon's `POST https://<host>/sql` HTTP SQL endpoint
    for isolated unit testing without touching production Neon records.
    """

    def __init__(self):
        self.conn = sqlite3.connect(":memory:")
        self.conn.row_factory = sqlite3.Row
        self.requests = []
        self.conn.executescript(
            """
            CREATE TABLE users (
                id TEXT PRIMARY KEY,
                email TEXT UNIQUE NOT NULL,
                password_hash TEXT NOT NULL,
                salt TEXT NOT NULL,
                full_name TEXT NOT NULL,
                phone TEXT DEFAULT '',
                role TEXT NOT NULL DEFAULT 'CUSTOMER',
                status TEXT NOT NULL DEFAULT 'ACTIVE',
                created_at REAL NOT NULL
            );
            CREATE TABLE bookings (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                item_id TEXT NOT NULL,
                item_title TEXT NOT NULL,
                category TEXT NOT NULL,
                amount_paid_inr INTEGER NOT NULL,
                status TEXT NOT NULL,
                date TEXT NOT NULL,
                reference_number TEXT NOT NULL,
                guest_name TEXT NOT NULL,
                payment_mode TEXT DEFAULT 'UNPAID',
                created_at REAL NOT NULL
            );
            CREATE TABLE direct_upi_transactions (
                id TEXT PRIMARY KEY,
                booking_id TEXT NOT NULL,
                user_id TEXT NOT NULL,
                customer_name TEXT NOT NULL,
                upi_id TEXT NOT NULL,
                payee_name TEXT NOT NULL,
                amount_inr INTEGER NOT NULL,
                reference_number TEXT NOT NULL,
                utr_number TEXT DEFAULT '',
                status TEXT NOT NULL,
                initiated_by TEXT NOT NULL,
                verified_at REAL,
                created_at REAL NOT NULL
            );
            """
        )

    def __call__(self, url: str, headers: dict, body: bytes):
        self.requests.append((url, headers, body))
        payload = json.loads(body.decode("utf-8"))
        pg_query = payload["query"]
        params = payload.get("params", [])
        # Convert $1, $2 back to ? for local SQLite execution
        import re
        sqlite_sql = re.sub(r"\$\d+", "?", pg_query)
        cur = self.conn.execute(sqlite_sql, tuple(params))
        self.conn.commit()
        rows = [dict(r) for r in cur.fetchall()] if cur.description else []
        return 200, json.dumps({"rows": rows}).encode("utf-8")


class TestCloudflarePythonWorkerEdgeLogic(unittest.TestCase):
    def setUp(self):
        self._orig_env = settings.ENVIRONMENT
        self._orig_jwt = settings.JWT_SECRET_KEY
        self._orig_bank = settings.BANK_RECONCILIATION_SECRET
        settings.ENVIRONMENT = "production"
        settings.JWT_SECRET_KEY = "test-only-ephemeral-jwt-secret-key"
        settings.BANK_RECONCILIATION_SECRET = "test-only-ephemeral-bank-hmac-secret"

    def tearDown(self):
        settings.ENVIRONMENT = self._orig_env
        settings.JWT_SECRET_KEY = self._orig_jwt
        settings.BANK_RECONCILIATION_SECRET = self._orig_bank

    def test_01_zero_hardcoded_secrets_in_cloudflare_worker_app(self):
        src_path = Path(__file__).resolve().parent.parent / "cloudflare_worker_app.py"
        text = src_path.read_text(encoding="utf-8")
        self.assertNotIn("edge-worker-fallback-jwt-secret", text)
        self.assertNotIn("edge-worker-bank-hmac-secret", text)
        self.assertNotIn("EDGE_USERS", text)
        self.assertNotIn("EDGE_BOOKINGS", text)

    def test_02_qmark_to_postgres_dollar_placeholder_conversion(self):
        sql = "SELECT * FROM users WHERE LOWER(email) = ? AND status = 'ACTIVE?' AND role = ?"
        converted = _convert_qmark_to_dollar_placeholders(sql)
        self.assertEqual(
            converted,
            "SELECT * FROM users WHERE LOWER(email) = $1 AND status = 'ACTIVE?' AND role = $2",
        )

    def test_03_neon_http_client_and_readiness_fail_closed_when_unconfigured(self):
        unconfigured_neon = NeonHttpClient(database_url="")
        self.assertFalse(unconfigured_neon.is_configured)
        with self.assertRaises(HTTPException) as cm:
            unconfigured_neon.query("SELECT 1")
        self.assertEqual(cm.exception.status_code, 503)

        svc = CloudflareEdgeService(neon_client=unconfigured_neon)
        h = svc.health()
        self.assertEqual(h["status"], "degraded")
        self.assertFalse(h["database_connected"])
        with self.assertRaises(HTTPException) as ready_cm:
            svc.ready()
        self.assertEqual(ready_cm.exception.status_code, 503)

    def test_04_firestore_rest_client_enforces_named_database(self):
        fs = FirestoreRestClient()
        self.assertEqual(fs.database_id, NAMED_FIRESTORE_DATABASE_ID)
        self.assertIn(NAMED_FIRESTORE_DATABASE_ID, fs.base_documents_url)
        with self.assertRaises(ValueError):
            FirestoreRestClient(database_id="(default)")

    def test_05_edge_service_register_login_upi_initiation_and_hmac_reconciliation(self):
        transport = _SimulatedNeonHttpTransport()
        neon = NeonHttpClient(
            database_url="postgresql://neondb_owner:redacted@ep-wild-moon-pooler.us-east-2.aws.neon.tech/neondb?sslmode=require",
            transport=transport,
        )
        svc = CloudflareEdgeService(neon_client=neon)

        # Readiness passes when DB + secrets are configured
        ready_res = svc.ready()
        self.assertTrue(ready_res["ready"])

        # Register & Login with PBKDF2-HMAC-SHA256
        reg_res = svc.register_customer(
            full_name="Edge Customer",
            email="edge_cust@roamingiq.test",
            phone="+919800011223",
            password="StrongPassword#2026",
        )
        self.assertEqual(reg_res["status"], "SUCCESS")
        cust_id = reg_res["user_id"]

        # Duplicate email rejected (409)
        with self.assertRaises(HTTPException) as dup_cm:
            svc.register_customer("Dup", "edge_cust@roamingiq.test", "+91000", "StrongPassword#2026")
        self.assertEqual(dup_cm.exception.status_code, 409)

        login_res = svc.login_customer("edge_cust@roamingiq.test", "StrongPassword#2026")
        cust_tok = login_res["token"]

        # Insert booking and initiate Direct UPI -> AWAITING_UPI_VERIFICATION
        transport.conn.execute(
            """
            INSERT INTO bookings (id, user_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
            VALUES ('BK-EDGE-1', ?, 'pkg_1', 'Manali Trek', 'PACKAGE', 14500, 'PAYMENT_PENDING', '2026-12-20', 'REF-EDGE-1', 'Edge Customer', 1000)
            """,
            (cust_id,),
        )
        transport.conn.commit()

        upi_init = svc.initiate_direct_upi("BK-EDGE-1", f"Bearer {cust_tok}")
        self.assertEqual(upi_init["status"], "AWAITING_UPI_VERIFICATION")
        txn_id = upi_init["transaction_id"]

        # Customer cannot reconcile payment (403)
        with self.assertRaises(HTTPException) as cust_rec_cm:
            svc.reconcile_direct_upi(
                txn_id, "632099887766", 14500, settings.DIRECT_UPI_VPA, "sig", f"Bearer {cust_tok}"
            )
        self.assertEqual(cust_rec_cm.exception.status_code, 403)

        # Admin with valid HMAC-SHA256 signature reconciles payment -> VERIFIED / PAID
        admin_tok = create_jwt_token({"sub": "usr_admin_1", "role": "ADMIN"})
        canonical = f"{txn_id}|632099887766|14500|{settings.DIRECT_UPI_VPA.lower()}"
        valid_sig = hmac.new(
            settings.BANK_RECONCILIATION_SECRET.encode("utf-8"),
            canonical.encode("utf-8"),
            hashlib.sha256,
        ).hexdigest()

        rec_res = svc.reconcile_direct_upi(
            txn_id,
            "632099887766",
            14500,
            settings.DIRECT_UPI_VPA,
            valid_sig,
            f"Bearer {admin_tok}",
        )
        self.assertEqual(rec_res["status"], "VERIFIED")
        self.assertEqual(rec_res["booking_status"], "PAID")


if __name__ == "__main__":
    unittest.main()
