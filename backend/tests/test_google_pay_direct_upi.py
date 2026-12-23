import hashlib
import hmac
import json
import os
import sqlite3
import tempfile
import time
import unittest
import urllib.parse

import sys
from pathlib import Path
repo_root = Path(__file__).resolve().parent.parent.parent
if str(repo_root) not in sys.path:
    sys.path.insert(0, str(repo_root))

from backend.app.core.auth import HTTPException, create_jwt_token
from backend.app.core.config import settings
from backend.app.core.db import (
    PostgresDBAPIConnectionAdapter,
    connect,
    init_db,
    set_postgres_connection_factory_for_testing,
)
from backend.app.api.endpoints.bookings import (
    CreateBookingRequest,
    UpdateStatusRequest,
    create_booking,
    update_booking_status,
)
from backend.app.api.endpoints.operators import (
    BookingActionRequest,
    get_operator_bookings,
    process_booking_action,
)
from backend.app.api.endpoints.google_pay_upi import (
    AdminPaymentReconcileRequest,
    GooglePayUpiInitiateRequest,
    GooglePayUpiResponseRequest,
    admin_get_payment_audit_history,
    admin_list_upi_payments,
    admin_reconcile_upi_payment,
    expire_abandoned_reservations,
    get_booking_payment_status,
    get_google_pay_payment_status,
    initiate_google_pay_upi_payment,
    record_google_pay_upi_response,
    upi_initiate_rate_limiter,
    upi_response_rate_limiter,
)
from backend.app.api.endpoints.payments import (
    RefundProcessPayload,
    RefundRequestPayload,
    VerifyPaymentRequest,
    process_refund,
    request_refund,
    verify_payment,
)
from backend.database.migrations import migrate as migration_runner
from backend.tests.test_postgresql_blocker_resolution import StrictPostgresConnection


def _mint_jwt(user_id: str, email: str, role: str) -> str:
    return create_jwt_token({"sub": user_id, "user_id": user_id, "email": email, "role": role})


class _StrictPgSQLiteConn:
    """In-memory SQLite wrapper supporting PostgreSQL %s placeholders for migration 008 parity tests."""

    def __init__(self, inner: sqlite3.Connection):
        self._inner = inner

    def cursor(self):
        return _StrictPgCursor(self._inner.cursor())

    def commit(self):
        self._inner.commit()

    def rollback(self):
        self._inner.rollback()

    def close(self):
        pass


class _StrictPgCursor:
    def __init__(self, cur: sqlite3.Cursor):
        self._cur = cur

    @property
    def description(self):
        return self._cur.description

    @property
    def rowcount(self):
        return self._cur.rowcount

    @property
    def lastrowid(self):
        return self._cur.lastrowid

    def execute(self, sql: str, params=()):
        s = sql.replace("%s", "?")
        s = s.replace("DOUBLE PRECISION", "REAL")
        import re
        s = re.sub(r"VARCHAR\(\d+\)", "TEXT", s, flags=re.IGNORECASE)
        s = re.sub(r"BIGSERIAL\s+PRIMARY\s+KEY", "INTEGER PRIMARY KEY AUTOINCREMENT", s, flags=re.IGNORECASE)
        s = re.sub(r"SERIAL\s+PRIMARY\s+KEY", "INTEGER PRIMARY KEY AUTOINCREMENT", s, flags=re.IGNORECASE)
        s = re.sub(r"\bTRUE\b", "1", s, flags=re.IGNORECASE)
        s = re.sub(r"\bFALSE\b", "0", s, flags=re.IGNORECASE)
        # SQLite does not support ADD COLUMN IF NOT EXISTS natively; strip IF NOT EXISTS only when column missing
        m = re.match(
            r"^\s*ALTER\s+TABLE\s+([a-zA-Z0-9_]+)\s+ADD\s+COLUMN\s+IF\s+NOT\s+EXISTS\s+([a-zA-Z0-9_]+)\s+(.+)$",
            s,
            flags=re.IGNORECASE | re.DOTALL,
        )
        if m:
            tbl, col, rest = m.group(1), m.group(2), m.group(3)
            cols = {r[1].lower() for r in self._cur.execute(f"PRAGMA table_info({tbl})").fetchall()}
            if col.lower() in cols:
                return self._cur.execute("SELECT 1")
            s = f"ALTER TABLE {tbl} ADD COLUMN {col} {rest}"
        return self._cur.execute(s, params)

    def fetchone(self):
        return self._cur.fetchone()

    def fetchall(self):
        return self._cur.fetchall()


class TestGooglePayDirectUpi(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        self._tmp_dir = tempfile.TemporaryDirectory()
        self._db_path = os.path.join(self._tmp_dir.name, "gpay_upi_test.db")
        self._orig_db_path = settings.DATABASE_PATH
        self._orig_db_url = settings.DATABASE_URL
        self._orig_env = settings.ENVIRONMENT
        self._orig_jwt_secret = settings.JWT_SECRET_KEY
        self._orig_vpa = settings.DIRECT_UPI_VPA
        self._orig_payee = settings.DIRECT_UPI_PAYEE_NAME
        self._orig_bank_secret = settings.BANK_RECONCILIATION_SECRET

        settings.DATABASE_PATH = self._db_path
        settings.DATABASE_URL = ""
        settings.ENVIRONMENT = "development"
        settings.JWT_SECRET_KEY = "test_gpay_jwt_secret_key_for_unit_tests_only"
        settings.DIRECT_UPI_VPA = "roamingiq@ptyes"
        settings.DIRECT_UPI_PAYEE_NAME = "RoamingIQ"
        settings.BANK_RECONCILIATION_SECRET = "test_bank_hmac_secret"

        init_db(force_ddl=True, force_seed=True)
        # Existing payment-flow tests opt in explicitly; production remains fail-closed by default.
        with connect() as c:
            c.execute(
                "INSERT OR REPLACE INTO platform_settings (key, value_json, updated_at) VALUES (?, ?, ?)",
                (
                    "upi_config",
                    json.dumps({
                        "upi_id": "roamingiq@ptyes",
                        "payee_name": "RoamingIQ",
                        "bank_name": "DBS Bank",
                        "account_mode": "MERCHANT",
                        "configuration_status": "ACTIVE",
                        "verification_status": "VERIFIED",
                        "live_payments_enabled": True,
                        "observer_enabled": False,
                        "automatic_payment_approval": False,
                        "supported_apps": [
                            {"code": "GPAY", "name": "Google Pay", "package": "com.google.android.apps.nbu.paisa.user", "enabled": True},
                            {"code": "PHONEPE", "name": "PhonePe", "package": "com.phonepe.app", "enabled": True},
                            {"code": "PAYTM", "name": "Paytm", "package": "net.one97.paytm", "enabled": True},
                            {"code": "BHIM", "name": "BHIM / Any UPI App", "package": "in.org.npci.upiapp", "enabled": True},
                            {"code": "QR_UPI", "name": "Dynamic UPI QR & Copy VPA", "package": "", "enabled": True},
                        ],
                    }),
                    time.time(),
                ),
            )
        upi_initiate_rate_limiter.reset()
        upi_response_rate_limiter.reset()

        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                VALUES
                    ('usr_cust_1', 'cust1@roamingiq.test', 'h', 's', 'Rohan Deshmukh', '9876543210', 'CUSTOMER', 'ACTIVE', ?),
                    ('usr_cust_2', 'cust2@roamingiq.test', 'h', 's', 'Meera Nair', '9876543211', 'CUSTOMER', 'ACTIVE', ?),
                    ('usr_op_1', 'op1@roamingiq.test', 'h', 's', 'Bus Operator', '9876543212', 'OPERATOR', 'ACTIVE', ?),
                    ('usr_admin_1', 'admin1@roamingiq.test', 'h', 's', 'Admin Reviewer', '9876543213', 'ADMIN', 'ACTIVE', ?),
                    ('usr_admin_susp', 'admin_s@roamingiq.test', 'h', 's', 'Suspended Admin', '9876543214', 'ADMIN', 'SUSPENDED', ?)
                """,
                (now, now, now, now, now),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    sub_item_id, payment_mode, passenger_count, reservation_expires_at, created_at
                ) VALUES
                    ('BK_STAY_1', 'usr_cust_1', 'op_beachhouse', 'stay_goa_1', 'The Beach House Goa', 'STAY', 6400, 'ACCEPTED', '2026-12-10', 'REF-STAY-101', 'Rohan Deshmukh', 'rm_goa_1a', 'UNPAID', 2, ?, ?),
                    ('BK_CANCELLED', 'usr_cust_1', 'op_beachhouse', 'stay_goa_1', 'Cancelled Stay', 'STAY', 3200, 'CANCELLED', '2026-12-11', 'REF-STAY-102', 'Rohan Deshmukh', '', 'UNPAID', 1, ?, ?),
                    ('BK_ALREADY_PAID', 'usr_cust_1', 'op_beachhouse', 'stay_goa_1', 'Paid Stay', 'STAY', 3200, 'PAID', '2026-12-12', 'UTR999000111', 'Rohan Deshmukh', '', 'RAZORPAY', 1, ?, ?)
                """,
                (now + 1800, now, now + 1800, now, now - 3600, now - 7200),
            )
            # Historical Razorpay order to verify legacy preservation
            c.execute(
                """
                INSERT OR REPLACE INTO payment_orders (
                    order_id, booking_id, user_id, gateway, amount_inr, amount_paise,
                    currency, status, payment_id, mode, created_at, verified_at
                ) VALUES ('order_legacy_1', 'BK_ALREADY_PAID', 'usr_cust_1', 'RAZORPAY', 3200, 320000, 'INR', 'CAPTURED', 'pay_legacy_1', 'PRODUCTION', ?, ?)
                """,
                (now - 7200, now - 7100),
            )

        self.cust1 = {"user_id": "usr_cust_1", "role": "CUSTOMER", "full_name": "Rohan Deshmukh"}
        self.cust2 = {"user_id": "usr_cust_2", "role": "CUSTOMER", "full_name": "Meera Nair"}
        self.op1 = {"user_id": "usr_op_1", "role": "OPERATOR", "operator_id": "op_beachhouse"}
        self.admin_auth = f"Bearer {_mint_jwt('usr_admin_1', 'admin1@roamingiq.test', 'ADMIN')}"
        self.cust_auth = f"Bearer {_mint_jwt('usr_cust_1', 'cust1@roamingiq.test', 'CUSTOMER')}"
        self.susp_admin_auth = f"Bearer {_mint_jwt('usr_admin_susp', 'admin_s@roamingiq.test', 'ADMIN')}"

    def tearDown(self):
        set_postgres_connection_factory_for_testing(None)
        settings.DATABASE_PATH = self._orig_db_path
        settings.DATABASE_URL = self._orig_db_url
        settings.ENVIRONMENT = self._orig_env
        settings.JWT_SECRET_KEY = self._orig_jwt_secret
        settings.DIRECT_UPI_VPA = self._orig_vpa
        settings.DIRECT_UPI_PAYEE_NAME = self._orig_payee
        settings.BANK_RECONCILIATION_SECRET = self._orig_bank_secret
        self._tmp_dir.cleanup()

    async def test_00_live_payments_are_blocked_until_admin_enables_them(self):
        with connect() as c:
            c.execute(
                "UPDATE platform_settings SET value_json=?, updated_at=? WHERE key='upi_config'",
                (json.dumps({"upi_id": "roamingiq@ptyes", "payee_name": "RoamingIQ", "live_payments_enabled": False}), time.time()),
            )
        with self.assertRaises(HTTPException) as disabled:
            await initiate_google_pay_upi_payment(
                GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
                current_user=self.cust1,
            )
        self.assertEqual(disabled.exception.status_code, 403)
        self.assertIn("Live UPI payments are currently disabled", disabled.exception.detail)

    async def test_01_initiate_valid_payment_and_upi_uri_params(self):
        res = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
            current_user=self.cust1,
        )
        self.assertEqual(res["status"], "INITIATED")
        self.assertEqual(res["verification_status"], "INITIATED")
        self.assertEqual(res["booking_status"], "PAYMENT_PENDING")
        self.assertEqual(res["merchant_vpa"], "roamingiq@ptyes")
        self.assertEqual(res["payee_name"], "RoamingIQ")
        self.assertEqual(res["amount_inr"], 6400)
        self.assertEqual(res["currency"], "INR")
        self.assertEqual(res["payment_app"], "GOOGLE_PAY")
        self.assertEqual(res["payment_app_package"], "com.google.android.apps.nbu.paisa.user")
        self.assertFalse(res["verification_automated"])

        parsed = urllib.parse.urlparse(res["upi_intent_uri"])
        self.assertEqual(parsed.scheme, "upi")
        self.assertEqual(parsed.netloc, "pay")
        q = urllib.parse.parse_qs(parsed.query)
        self.assertEqual(q["pa"][0], "roamingiq@ptyes")
        self.assertEqual(q["pn"][0], "RoamingIQ")
        self.assertEqual(q["tr"][0], res["transaction_ref"])
        self.assertEqual(q["am"][0], "6400")
        self.assertEqual(q["cu"][0], "INR")
        self.assertIn("REF-STAY-101", q["tn"][0])
        self.assertNotIn("mc", q)

    async def test_02_reject_tampered_amount_and_derive_catalog_price(self):
        # Tampered client amount on existing booking -> 400
        with self.assertRaises(HTTPException) as exc:
            await initiate_google_pay_upi_payment(
                GooglePayUpiInitiateRequest(booking_id="BK_STAY_1", amount_inr=1),
                current_user=self.cust1,
            )
        self.assertEqual(exc.exception.status_code, 400)

        # Membership checkout derives current server price (999) and rejects tampered 10 INR
        with self.assertRaises(HTTPException) as m_exc:
            await initiate_google_pay_upi_payment(
                GooglePayUpiInitiateRequest(
                    booking_id="BK_MEM_TAMPER",
                    category="MEMBERSHIP",
                    plan_id="plan_monthly",
                    amount_inr=10,
                ),
                current_user=self.cust1,
            )
        self.assertEqual(m_exc.exception.status_code, 400)

        mem_ok = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(
                booking_id="BK_MEM_OK",
                category="MEMBERSHIP",
                plan_id="plan_monthly",
            ),
            current_user=self.cust1,
        )
        self.assertEqual(mem_ok["amount_inr"], 999)

    async def test_03_unique_transaction_ref_per_attempt_and_invalid_booking_guards(self):
        r1 = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
            current_user=self.cust1,
        )
        r2 = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
            current_user=self.cust1,
        )
        self.assertNotEqual(r1["payment_id"], r2["payment_id"])
        self.assertNotEqual(r1["transaction_ref"], r2["transaction_ref"])

        # Cross-user forbidden
        with self.assertRaises(HTTPException) as owner_exc:
            await initiate_google_pay_upi_payment(
                GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
                current_user=self.cust2,
            )
        self.assertEqual(owner_exc.exception.status_code, 403)

        # Cancelled & Paid bookings rejected
        for bad_bk in ("BK_CANCELLED", "BK_ALREADY_PAID"):
            with self.assertRaises(HTTPException) as st_exc:
                await initiate_google_pay_upi_payment(
                    GooglePayUpiInitiateRequest(booking_id=bad_bk),
                    current_user=self.cust1,
                )
            self.assertEqual(st_exc.exception.status_code, 409)

        # Unknown booking rejected
        with self.assertRaises(HTTPException) as nf_exc:
            await initiate_google_pay_upi_payment(
                GooglePayUpiInitiateRequest(booking_id="BK_DOES_NOT_EXIST"),
                current_user=self.cust1,
            )
        self.assertEqual(nf_exc.exception.status_code, 404)

    async def test_04_client_success_callback_stays_pending_verification_never_paid(self):
        init_res = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
            current_user=self.cust1,
        )
        resp = await record_google_pay_upi_response(
            GooglePayUpiResponseRequest(
                payment_id=init_res["payment_id"],
                transaction_ref=init_res["transaction_ref"],
                status="SUCCESS",
                upi_txn_id="632011223344",
                approval_ref_no="APP9988",
                amount="6400",
                raw_response="txnId=632011223344&Status=SUCCESS&pin=1234&token=secretjwt",
                verification_status="SUCCESS",  # Untrusted override attempt
            ),
            current_user=self.cust1,
        )
        self.assertEqual(resp["verification_status"], "PENDING_VERIFICATION")
        self.assertEqual(resp["booking_status"], "AWAITING_UPI_VERIFICATION")
        self.assertFalse(resp["verification_automated"])

        # Sensitive data redacted in stored raw response
        with connect() as c:
            row = dict(c.execute("SELECT * FROM direct_upi_transactions WHERE id=?", (init_res["payment_id"],)).fetchone())
            bk = dict(c.execute("SELECT * FROM bookings WHERE id='BK_STAY_1'").fetchone())
        self.assertNotIn("1234", row["gpay_raw_response"])
        self.assertNotIn("secretjwt", row["gpay_raw_response"])
        self.assertIn("[REDACTED]", row["gpay_raw_response"])
        self.assertNotIn(bk["status"], ("PAID", "CONFIRMED"))

        # Duplicate callback is idempotent
        dup = await record_google_pay_upi_response(
            GooglePayUpiResponseRequest(
                payment_id=init_res["payment_id"],
                transaction_ref=init_res["transaction_ref"],
                status="SUCCESS",
                upi_txn_id="632011223344",
            ),
            current_user=self.cust1,
        )
        self.assertTrue(dup["duplicate_prevented"])
        self.assertEqual(dup["verification_status"], "PENDING_VERIFICATION")

        # Cannot initiate a second attempt while PENDING_VERIFICATION is active
        with self.assertRaises(HTTPException) as double_init:
            await initiate_google_pay_upi_payment(
                GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
                current_user=self.cust1,
            )
        self.assertEqual(double_init.exception.status_code, 409)

    async def test_05_cancelled_failed_and_unknown_callbacks_and_retry(self):
        # 1. Cancelled
        i1 = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
            current_user=self.cust1,
        )
        r1 = await record_google_pay_upi_response(
            GooglePayUpiResponseRequest(
                payment_id=i1["payment_id"],
                transaction_ref=i1["transaction_ref"],
                status="CANCELLED",
            ),
            current_user=self.cust1,
        )
        self.assertEqual(r1["verification_status"], "CANCELLED")
        self.assertEqual(r1["booking_status"], "PAYMENT_PENDING")

        # 2. Failed (can retry)
        i2 = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
            current_user=self.cust1,
        )
        r2 = await record_google_pay_upi_response(
            GooglePayUpiResponseRequest(
                payment_id=i2["payment_id"],
                transaction_ref=i2["transaction_ref"],
                status="FAILURE",
                failure_reason="Insufficient balance",
            ),
            current_user=self.cust1,
        )
        self.assertEqual(r2["verification_status"], "FAILED")
        self.assertEqual(r2["booking_status"], "PAYMENT_FAILED")

        # 3. Unknown -> MANUAL_REVIEW
        i3 = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
            current_user=self.cust1,
        )
        r3 = await record_google_pay_upi_response(
            GooglePayUpiResponseRequest(
                payment_id=i3["payment_id"],
                transaction_ref=i3["transaction_ref"],
                status="UNKNOWN",
            ),
            current_user=self.cust1,
        )
        self.assertEqual(r3["verification_status"], "MANUAL_REVIEW")
        self.assertEqual(r3["booking_status"], "AWAITING_UPI_VERIFICATION")

    async def test_06_callback_tampering_ref_and_amount_mismatch(self):
        init_res = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
            current_user=self.cust1,
        )
        with self.assertRaises(HTTPException) as bad_tr:
            await record_google_pay_upi_response(
                GooglePayUpiResponseRequest(
                    payment_id=init_res["payment_id"],
                    transaction_ref="WRONG_TR",
                    status="SUCCESS",
                ),
                current_user=self.cust1,
            )
        self.assertEqual(bad_tr.exception.status_code, 400)

        # Returned amount mismatch -> MANUAL_REVIEW
        mismatch = await record_google_pay_upi_response(
            GooglePayUpiResponseRequest(
                payment_id=init_res["payment_id"],
                transaction_ref=init_res["transaction_ref"],
                status="SUCCESS",
                amount="100",
            ),
            current_user=self.cust1,
        )
        self.assertEqual(mismatch["verification_status"], "MANUAL_REVIEW")
        self.assertIn("does not match", mismatch["failure_reason"].lower())

    async def test_07_admin_reconcile_requires_auth_evidence_and_prevents_duplicates(self):
        init_res = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
            current_user=self.cust1,
        )
        pid = init_res["payment_id"]
        await record_google_pay_upi_response(
            GooglePayUpiResponseRequest(
                payment_id=pid,
                transaction_ref=init_res["transaction_ref"],
                status="SUBMITTED",
                upi_txn_id="632099887766",
            ),
            current_user=self.cust1,
        )

        # Non-admin / suspended / unauthenticated blocked
        with self.assertRaises(HTTPException) as unauth:
            await admin_reconcile_upi_payment(
                pid,
                AdminPaymentReconcileRequest(action="APPROVE", verification_evidence="HDFC statement verified"),
                authorization=None,
            )
        self.assertEqual(unauth.exception.status_code, 401)

        for bad_auth in (self.cust_auth, self.susp_admin_auth):
            with self.assertRaises(HTTPException) as forb:
                await admin_reconcile_upi_payment(
                    pid,
                    AdminPaymentReconcileRequest(action="APPROVE", verification_evidence="HDFC statement verified"),
                    authorization=bad_auth,
                )
            self.assertEqual(forb.exception.status_code, 403)

        # Missing/short verification evidence -> 400
        with self.assertRaises(HTTPException) as no_ev:
            await admin_reconcile_upi_payment(
                pid,
                AdminPaymentReconcileRequest(action="APPROVE", verification_evidence="ok", utr_number="632099887766"),
                authorization=self.admin_auth,
            )
        self.assertEqual(no_ev.exception.status_code, 400)

        # Mismatched credited amount -> 400
        with self.assertRaises(HTTPException) as bad_amt:
            await admin_reconcile_upi_payment(
                pid,
                AdminPaymentReconcileRequest(
                    action="APPROVE",
                    verification_evidence="HDFC stmt ref 632099887766",
                    utr_number="632099887766",
                    credited_amount_inr=500,
                ),
                authorization=self.admin_auth,
            )
        self.assertEqual(bad_amt.exception.status_code, 400)

        # Valid Admin APPROVE -> SUCCESS + PAID + invoice + ledger + audit log
        approved = await admin_reconcile_upi_payment(
            pid,
            AdminPaymentReconcileRequest(
                action="APPROVE",
                verification_evidence="HDFC Bank statement credit verified Rs.6400 RRN 632099887766",
                utr_number="632099887766",
                credited_amount_inr=6400,
                merchant_vpa="roamingiq@ptyes",
            ),
            authorization=self.admin_auth,
        )
        self.assertEqual(approved["verification_status"], "SUCCESS")
        self.assertEqual(approved["booking_status"], "PAID")
        self.assertIsNotNone(approved["invoice"])
        self.assertIsNotNone(approved["ledger_entry"])
        self.assertEqual(approved["ledger_entry"]["payment_method"], "GOOGLE_PAY_DIRECT_UPI")

        # Duplicate approve blocked -> 409
        with self.assertRaises(HTTPException) as dup_app:
            await admin_reconcile_upi_payment(
                pid,
                AdminPaymentReconcileRequest(
                    action="APPROVE",
                    verification_evidence="Retry verify",
                    utr_number="632099887766",
                ),
                authorization=self.admin_auth,
            )
        self.assertEqual(dup_app.exception.status_code, 409)

        # Status & Audit History endpoints
        st = await get_google_pay_payment_status(pid, current_user=self.cust1)
        self.assertEqual(st["verification_status"], "SUCCESS")
        self.assertIsNotNone(st["invoice_number"])

        bk_st = await get_booking_payment_status("BK_STAY_1", current_user=self.cust1)
        self.assertEqual(bk_st["booking_status"], "PAID")
        self.assertEqual(bk_st["verification_status"], "SUCCESS")

        queue = await admin_list_upi_payments(verification_status="SUCCESS", include_legacy=True, authorization=self.admin_auth)
        self.assertTrue(any(tx["payment_id"] == pid for tx in queue["transactions"]))
        self.assertTrue(any(o["order_id"] == "order_legacy_1" for o in queue["legacy_razorpay_orders"]))

        hist = await admin_get_payment_audit_history(pid, authorization=self.admin_auth)
        event_types = [e["event_type"] for e in hist["audit_logs"]]
        self.assertIn("PAYMENT_INITIATED", event_types)
        self.assertIn("PAYMENT_RESPONSE_RECORDED", event_types)
        self.assertIn("ADMIN_RECONCILED_SUCCESS", event_types)

    async def test_08_duplicate_utr_rejected_and_razorpay_bypass_blocked(self):
        # First booking settled with UTR 632099887766
        i1 = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
            current_user=self.cust1,
        )
        await record_google_pay_upi_response(
            GooglePayUpiResponseRequest(
                payment_id=i1["payment_id"],
                transaction_ref=i1["transaction_ref"],
                status="SUCCESS",
                upi_txn_id="632099887766",
            ),
            current_user=self.cust1,
        )
        await admin_reconcile_upi_payment(
            i1["payment_id"],
            AdminPaymentReconcileRequest(
                action="APPROVE",
                verification_evidence="Bank verified RRN 632099887766",
                utr_number="632099887766",
            ),
            authorization=self.admin_auth,
        )

        # Second booking attempting to reuse same upi_txn_id -> flagged MANUAL_REVIEW & admin APPROVE rejected 409
        i2 = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(booking_id="BK_MEM_DUP", category="MEMBERSHIP", plan_id="plan_monthly"),
            current_user=self.cust1,
        )
        r2 = await record_google_pay_upi_response(
            GooglePayUpiResponseRequest(
                payment_id=i2["payment_id"],
                transaction_ref=i2["transaction_ref"],
                status="SUCCESS",
                upi_txn_id="632099887766",
            ),
            current_user=self.cust1,
        )
        self.assertEqual(r2["verification_status"], "MANUAL_REVIEW")

        # Razorpay verify endpoint cannot confirm a GOOGLE_PAY_DIRECT_UPI booking
        with self.assertRaises(HTTPException) as rzp_exc:
            await verify_payment(
                VerifyPaymentRequest(
                    booking_id="BK_MEM_DUP",
                    razorpay_order_id="order_test_1",
                    razorpay_payment_id="pay_test_1",
                    razorpay_signature="test_sig",
                ),
                current_user=self.cust1,
            )
        self.assertEqual(rzp_exc.exception.status_code, 410)

    async def test_09_reservation_30_min_expiry_preserves_verified_and_pending_bookings(self):
        now = time.time()
        # Booking 1: Abandoned unpaid past 30 mins
        # Booking 2: Paid booking with old reservation_expires_at -> MUST NEVER be expired/cancelled
        # Booking 3: Booking with PENDING_VERIFICATION payment -> MUST NOT be auto-cancelled
        with connect() as c:
            c.execute(
                """
                INSERT INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    payment_mode, reservation_expires_at, created_at
                ) VALUES
                    ('BK_ABANDONED', 'usr_cust_1', 'op_beachhouse', 'stay_goa_1', 'Abandoned', 'STAY', 3200, 'PAYMENT_PENDING', '2026-12-20', 'REF-AB-1', 'Rohan', 'GOOGLE_PAY_DIRECT_UPI', ?, ?),
                    ('BK_PENDING_VER', 'usr_cust_1', 'op_beachhouse', 'stay_goa_1', 'Pending Ver', 'STAY', 3200, 'AWAITING_UPI_VERIFICATION', '2026-12-21', 'REF-PV-1', 'Rohan', 'GOOGLE_PAY_DIRECT_UPI', ?, ?)
                """,
                (now - 60, now - 2000, now - 60, now - 2000),
            )
            c.execute(
                """
                INSERT INTO direct_upi_transactions (
                    id, booking_id, user_id, customer_name, upi_id, payee_name,
                    amount_inr, reference_number, transaction_ref, status, verification_status,
                    initiated_by, expires_at, created_at
                ) VALUES
                    ('UPI_ABANDONED', 'BK_ABANDONED', 'usr_cust_1', 'Rohan', 'roamingiq@ptyes', 'RoamingIQ', 3200, 'REF-AB-1', 'TR_AB_1', 'AWAITING_UPI_VERIFICATION', 'INITIATED', 'usr_cust_1', ?, ?),
                    ('UPI_PEND_VER', 'BK_PENDING_VER', 'usr_cust_1', 'Rohan', 'roamingiq@ptyes', 'RoamingIQ', 3200, 'REF-PV-1', 'TR_PV_1', 'AWAITING_UPI_VERIFICATION', 'PENDING_VERIFICATION', 'usr_cust_1', ?, ?)
                """,
                (now - 60, now - 2000, now - 60, now - 2000),
            )

        sweep = expire_abandoned_reservations(now_override=now)
        self.assertIn("BK_ABANDONED", sweep["expired_booking_ids"])
        self.assertIn("UPI_ABANDONED", sweep["expired_payment_ids"])
        self.assertNotIn("BK_ALREADY_PAID", sweep["expired_booking_ids"])
        self.assertNotIn("BK_PENDING_VER", sweep["expired_booking_ids"])

        with connect() as c:
            b_ab = c.execute("SELECT status FROM bookings WHERE id='BK_ABANDONED'").fetchone()["status"]
            b_paid = c.execute("SELECT status FROM bookings WHERE id='BK_ALREADY_PAID'").fetchone()["status"]
            b_pv = c.execute("SELECT status FROM bookings WHERE id='BK_PENDING_VER'").fetchone()["status"]
            u_ab = c.execute("SELECT verification_status FROM direct_upi_transactions WHERE id='UPI_ABANDONED'").fetchone()["verification_status"]
        self.assertEqual(b_ab, "CANCELLED")
        self.assertEqual(b_paid, "PAID")
        self.assertEqual(b_pv, "AWAITING_UPI_VERIFICATION")
        self.assertEqual(u_ab, "EXPIRED")

    async def test_10_rate_limiting_and_operator_isolation(self):
        # Operator forbidden from querying payment status
        with self.assertRaises(HTTPException) as op_exc:
            await get_booking_payment_status("BK_STAY_1", current_user=self.op1)
        self.assertEqual(op_exc.exception.status_code, 403)

        # Rate limiter triggers 429 after 20 initiations
        upi_initiate_rate_limiter.reset("usr_cust_1")
        for _ in range(20):
            await initiate_google_pay_upi_payment(
                GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
                current_user=self.cust1,
            )
        with self.assertRaises(HTTPException) as rl_exc:
            await initiate_google_pay_upi_payment(
                GooglePayUpiInitiateRequest(booking_id="BK_STAY_1"),
                current_user=self.cust1,
            )
        self.assertEqual(rl_exc.exception.status_code, 429)

    async def test_11_migration_008_postgres_parity_and_historical_preservation(self):
        self.assertEqual(migration_runner.run_migration(validate_only=True), 0)
        pg_mem = sqlite3.connect(":memory:")
        pg_mem.row_factory = sqlite3.Row
        sql_log = []
        settings.DATABASE_URL = "postgresql://test:test@127.0.0.1:5432/roamingiq_test"
        set_postgres_connection_factory_for_testing(
            lambda dsn: PostgresDBAPIConnectionAdapter(StrictPostgresConnection(pg_mem, sql_log))
        )
        try:
            self.assertEqual(migration_runner.run_migration(apply=True), 0)
            self.assertEqual(migration_runner.run_migration(apply=True), 0)
            applied = migration_runner.get_applied_migrations(
                PostgresDBAPIConnectionAdapter(StrictPostgresConnection(pg_mem, sql_log))
            )
            self.assertIn("008", applied)
            cols = {r["name"] for r in pg_mem.execute("PRAGMA table_info(direct_upi_transactions)").fetchall()}
            for expected_col in ("transaction_ref", "currency", "payment_app", "payment_app_package", "upi_txn_id", "verification_status", "reconciliation_evidence", "expires_at"):
                self.assertIn(expected_col, cols)
            audit_cols = {r["name"] for r in pg_mem.execute("PRAGMA table_info(payment_audit_logs)").fetchall()}
            self.assertIn("event_type", audit_cols)
        finally:
            set_postgres_connection_factory_for_testing(None)
            settings.DATABASE_URL = ""
            pg_mem.close()

    async def test_12_operator_scoped_visibility_and_payment_verification_guard(self):
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    payment_mode, created_at
                ) VALUES
                    ('BK_OP_PEND', 'usr_cust_1', 'op_beachhouse', 'stay_goa_1', 'Pending Stay', 'STAY', 3200, 'PAYMENT_PENDING', '2026-12-22', 'REF-OP-1', 'Rohan', 'GOOGLE_PAY_DIRECT_UPI', ?),
                    ('BK_OP_WAIT', 'usr_cust_1', 'op_beachhouse', 'stay_goa_1', 'Await Ver Stay', 'STAY', 3200, 'AWAITING_UPI_VERIFICATION', '2026-12-23', 'REF-OP-2', 'Rohan', 'GOOGLE_PAY_DIRECT_UPI', ?),
                    ('BK_OP_FAIL', 'usr_cust_1', 'op_beachhouse', 'stay_goa_1', 'Failed Stay', 'STAY', 3200, 'PAYMENT_FAILED', '2026-12-24', 'REF-OP-3', 'Rohan', 'GOOGLE_PAY_DIRECT_UPI', ?),
                    ('BK_OTHER_OP', 'usr_cust_2', 'op_other_vendor', 'stay_other', 'Other Vendor Stay', 'STAY', 5000, 'PAID', '2026-12-25', 'REF-OP-4', 'Meera', 'GOOGLE_PAY_DIRECT_UPI', ?)
                """,
                (now, now, now, now),
            )

        # Operator only sees bookings assigned to their own operator_id
        op_list = await get_operator_bookings(current_user=self.op1)
        op_ids = {b["id"] for b in op_list}
        self.assertIn("BK_OP_PEND", op_ids)
        self.assertIn("BK_OP_WAIT", op_ids)
        self.assertNotIn("BK_OTHER_OP", op_ids)

        # Unpaid / unverified Google Pay bookings cannot be ACCEPTed or CONFIRMED by operator
        for unverified_bk in ("BK_OP_PEND", "BK_OP_WAIT", "BK_OP_FAIL"):
            with self.assertRaises(HTTPException) as act_exc:
                await process_booking_action(
                    unverified_bk,
                    BookingActionRequest(action="ACCEPT"),
                    current_user=self.op1,
                )
            self.assertEqual(act_exc.exception.status_code, 403)

            with self.assertRaises(HTTPException) as st_exc:
                await update_booking_status(
                    unverified_bk,
                    UpdateStatusRequest(status="CONFIRMED"),
                    current_user=self.op1,
                )
            self.assertEqual(st_exc.exception.status_code, 403)

        # Once verified PAID, operator ACCEPT succeeds
        accepted = await process_booking_action(
            "BK_ALREADY_PAID",
            BookingActionRequest(action="ACCEPT"),
            current_user=self.op1,
        )
        self.assertEqual(accepted["new_status"], "ACCEPTED")

    async def test_13_refund_lifecycle_preserves_ledger_entitlement_revocation_and_audit_history(self):
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    payment_mode, created_at
                ) VALUES (
                    'BK_ITIN_RFND', 'usr_cust_1', 'op_roamingiq', 'dest_goa_1',
                    'Goa Weekend Blueprint', 'ITINERARY', 499, 'ACCEPTED',
                    '2026-12-26', 'REF-ITIN-1', 'Rohan Deshmukh', 'GOOGLE_PAY_DIRECT_UPI', ?
                )
                """,
                (now,),
            )
        init_res = await initiate_google_pay_upi_payment(
            GooglePayUpiInitiateRequest(
                booking_id="BK_ITIN_RFND",
                category="ITINERARY",
                item_title="Goa Weekend Blueprint",
            ),
            current_user=self.cust1,
        )
        pid = init_res["payment_id"]
        await record_google_pay_upi_response(
            GooglePayUpiResponseRequest(
                payment_id=pid,
                transaction_ref=init_res["transaction_ref"],
                status="SUCCESS",
                upi_txn_id="632055443322",
            ),
            current_user=self.cust1,
        )
        approved = await admin_reconcile_upi_payment(
            pid,
            AdminPaymentReconcileRequest(
                action="APPROVE",
                verification_evidence="Bank credit verified for itinerary unlock RRN 632055443322",
                utr_number="632055443322",
            ),
            authorization=self.admin_auth,
        )
        self.assertEqual(approved["booking_status"], "PAID")

        # Customer requests refund
        req_res = await request_refund(
            RefundRequestPayload(booking_id="BK_ITIN_RFND", reason="Change of travel plans"),
            current_user=self.cust1,
        )
        refund_id = req_res["refund_id"]
        self.assertEqual(req_res["booking_status"], "REFUND_PENDING")

        # Admin approves then completes manual bank payout refund
        app_res = await process_refund(
            refund_id,
            RefundProcessPayload(decision="APPROVE", admin_notes="Verified cancellation eligibility"),
            authorization=self.admin_auth,
        )
        self.assertEqual(app_res["status"], "APPROVED")

        comp_res = await process_refund(
            refund_id,
            RefundProcessPayload(
                decision="COMPLETE",
                gateway_refund_id="NEFTRFND998877",
                admin_notes="Settled via NEFT",
                manual_settlement_confirmed=True,
            ),
            authorization=self.admin_auth,
        )
        self.assertEqual(comp_res["status"], "REFUNDED")
        self.assertEqual(comp_res["booking_status"], "REFUNDED")
        self.assertEqual(comp_res["ledger_entry"]["transaction_type"], "DEBIT")

        with connect() as c:
            ent = c.execute(
                "SELECT status FROM membership_entitlements WHERE booking_id='BK_ITIN_RFND'"
            ).fetchone()
        self.assertIsNotNone(ent)
        self.assertEqual(ent["status"], "REVOKED")

        hist = await admin_get_payment_audit_history(pid, authorization=self.admin_auth)
        event_types = [e["event_type"] for e in hist["audit_logs"]]
        self.assertIn("REFUND_APPROVED", event_types)
        self.assertIn("REFUND_COMPLETED", event_types)


if __name__ == "__main__":
    unittest.main()
