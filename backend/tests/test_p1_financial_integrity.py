import asyncio
import concurrent.futures
import hashlib
import hmac
import importlib.util
import json
import sqlite3
import tempfile
import time
import unittest
from pathlib import Path
from unittest.mock import patch

from backend.app.api.endpoints import payments as payments_mod
from backend.app.api.endpoints.bookings import UpdateStatusRequest, update_booking_status
from backend.app.api.endpoints.chat import chat_endpoint
from backend.app.api.endpoints.payments import (
    AdminDirectUpiVerifyRequest,
    BankReconcileRequest,
    CreateOrderRequest,
    DirectUpiInitiateRequest,
    RefundProcessPayload,
    RefundRequestPayload,
    VerifyPaymentRequest,
    admin_verify_direct_upi_payment,
    create_payment_order,
    get_direct_upi_transaction_status,
    initiate_direct_upi_payment,
    list_direct_upi_transactions,
    list_financial_ledger,
    process_refund,
    razorpay_webhook,
    reconcile_direct_upi_payment,
    request_refund,
    verify_payment,
)
from backend.app.core.auth import HTTPException, create_jwt_token
from backend.app.core.config import settings
from backend.app.core.db import (
    PostgresDBAPIConnectionAdapter,
    connect,
    init_db,
    set_postgres_connection_factory_for_testing,
)
from backend.app.core.rate_limiter import (
    DatabaseRateLimiter,
    chat_rate_limiter,
    gemini_quota_limiter,
)
from backend.app.models.schemas import ChatRequestSchema
from backend.tests.test_postgresql_blocker_resolution import StrictPostgresConnection


def _load_migration_runner():
    path = Path(__file__).resolve().parents[1] / "database" / "migrations" / "migrate.py"
    spec = importlib.util.spec_from_file_location("roamingiq_migrate_p1", str(path))
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


migration_runner = _load_migration_runner()


class _DummyClient:
    def __init__(self, host: str = "198.51.100.42"):
        self.host = host


class _DummyRequest:
    def __init__(self, body_bytes: bytes = b"", host: str = "198.51.100.42"):
        self._body = body_bytes
        self.client = _DummyClient(host)

    async def body(self):
        return self._body


def _sign_razorpay_payment(order_id: str, payment_id: str, secret: str) -> str:
    return hmac.new(
        secret.encode("utf-8"),
        f"{order_id}|{payment_id}".encode("utf-8"),
        hashlib.sha256,
    ).hexdigest()


def _sign_razorpay_webhook(raw_body: bytes, secret: str) -> str:
    return hmac.new(secret.encode("utf-8"), raw_body, hashlib.sha256).hexdigest()


def _sign_bank_reconcile(txn_id: str, utr: str, amount_inr: int, secret: str) -> str:
    canonical = f"{txn_id}|{utr}|{amount_inr}"
    return hmac.new(secret.encode("utf-8"), canonical.encode("utf-8"), hashlib.sha256).hexdigest()


def _mint_jwt(user_id: str, email: str, role: str) -> str:
    return create_jwt_token({"sub": user_id, "user_id": user_id, "email": email, "role": role})


class TestP1FinancialIntegrityRemediation(unittest.IsolatedAsyncioTestCase):
    """
    Comprehensive P1 Financial Integrity Verification Suite (RoamingIQ 2.5.0):
      - P1-1: Durable Razorpay webhook state machine (RECEIVED -> PROCESSING -> PROCESSED | FAILED),
              failure retryability, duplicate prevention, concurrent deliveries, crash recovery.
      - P1-2: Strict booking payment state transitions (reject CANCELLED, REFUNDED, REFUND_PENDING,
              REJECTED across all channels; preserve idempotent PAID retry; serialize cancel vs pay).
      - P1-3: Active DB admin JWT enforcement across all Direct UPI & financial admin endpoints.
      - P1-4: Cross-instance DB transaction & row-lock concurrency (zero process-local locks).
      - P1-5: Global DB-backed rate limiting & fail-closed Gemini hourly quota across instances.
      - P1-7: Additive Migration 006 PostgreSQL parity, FOR UPDATE emission, zero runtime DDL.
    """

    def setUp(self):
        self.tmp_dir = tempfile.TemporaryDirectory()
        self.orig_db_path = settings.DATABASE_PATH
        self.orig_db_url = settings.DATABASE_URL
        self.orig_env = settings.ENVIRONMENT
        self.orig_rzp_id = settings.RAZORPAY_KEY_ID
        self.orig_rzp_secret = settings.RAZORPAY_KEY_SECRET
        self.orig_rzp_wh_secret = settings.RAZORPAY_WEBHOOK_SECRET
        self.orig_paypur_enabled = settings.PAYPUR_ENABLED
        self.orig_paypur_key = settings.PAYPUR_API_KEY
        self.orig_paypur_secret = settings.PAYPUR_SIGNING_SECRET
        self.orig_bank_secret = settings.BANK_RECONCILIATION_SECRET
        self.orig_wh_timeout = settings.WEBHOOK_PROCESSING_TIMEOUT_SECONDS
        self.orig_gemini_key = settings.GEMINI_API_KEY
        self.orig_chat_rpm = settings.CHAT_RATE_LIMIT_PER_MINUTE
        self.orig_gemini_hourly = settings.GEMINI_USER_HOURLY_LIMIT

        settings.DATABASE_URL = ""
        settings.ENVIRONMENT = "development"
        settings.DATABASE_PATH = str(Path(self.tmp_dir.name) / "p1_financial_integrity.db")
        settings.RAZORPAY_KEY_ID = "rzp_live_testkey_p1"
        settings.RAZORPAY_KEY_SECRET = "rzp_live_secret_strong_p1_987654"
        settings.RAZORPAY_WEBHOOK_SECRET = "rzp_wh_secret_strong_p1_987654"
        settings.PAYPUR_ENABLED = True
        settings.PAYPUR_API_KEY = "pp_test_key_p1_fin"
        settings.PAYPUR_SIGNING_SECRET = "pp_test_secret_p1_fin"
        settings.BANK_RECONCILIATION_SECRET = "bank_recon_secret_strong_p1_987654"
        settings.WEBHOOK_PROCESSING_TIMEOUT_SECONDS = 120
        settings.GEMINI_API_KEY = "fake-key-for-mocked-tests-only"
        settings.CHAT_RATE_LIMIT_PER_MINUTE = 20
        settings.GEMINI_USER_HOURLY_LIMIT = 60

        set_postgres_connection_factory_for_testing(None)
        init_db()
        chat_rate_limiter.reset()
        gemini_quota_limiter.reset()
        self._seed_base_records()

    def tearDown(self):
        set_postgres_connection_factory_for_testing(None)
        settings.DATABASE_PATH = self.orig_db_path
        settings.DATABASE_URL = self.orig_db_url
        settings.ENVIRONMENT = self.orig_env
        settings.RAZORPAY_KEY_ID = self.orig_rzp_id
        settings.RAZORPAY_KEY_SECRET = self.orig_rzp_secret
        settings.RAZORPAY_WEBHOOK_SECRET = self.orig_rzp_wh_secret
        settings.PAYPUR_ENABLED = self.orig_paypur_enabled
        settings.PAYPUR_API_KEY = self.orig_paypur_key
        settings.PAYPUR_SIGNING_SECRET = self.orig_paypur_secret
        settings.BANK_RECONCILIATION_SECRET = self.orig_bank_secret
        settings.WEBHOOK_PROCESSING_TIMEOUT_SECONDS = self.orig_wh_timeout
        settings.GEMINI_API_KEY = self.orig_gemini_key
        settings.CHAT_RATE_LIMIT_PER_MINUTE = self.orig_chat_rpm
        settings.GEMINI_USER_HOURLY_LIMIT = self.orig_gemini_hourly
        self.tmp_dir.cleanup()

    def _seed_base_records(self):
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                VALUES
                    ('usr_alice', 'alice@roamingiq.test', 'h', 's', 'Alice Traveler', '9999990001', 'CUSTOMER', 'ACTIVE', ?),
                    ('usr_bob', 'bob@roamingiq.test', 'h', 's', 'Bob Traveler', '9999990002', 'CUSTOMER', 'ACTIVE', ?),
                    ('usr_op', 'op@roamingiq.test', 'h', 's', 'Operator One', '9999990003', 'OPERATOR', 'ACTIVE', ?),
                    ('adm_active', 'admin@roamingiq.test', 'h', 's', 'Active Admin', '9999990004', 'ADMIN', 'ACTIVE', ?),
                    ('adm_suspended', 'suspended@roamingiq.test', 'h', 's', 'Suspended Admin', '9999990005', 'ADMIN', 'SUSPENDED', ?),
                    ('adm_demoted', 'demoted@roamingiq.test', 'h', 's', 'Demoted Admin', '9999990006', 'CUSTOMER', 'ACTIVE', ?)
                """,
                (now, now, now, now, now, now),
            )
            c.execute(
                """
                INSERT INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    sub_item_id, payment_mode, created_at
                ) VALUES
                    ('BK_WH_1', 'usr_alice', 'usr_op', 'pkg_goa', 'Goa Escape', 'PACKAGE', 7500, 'PENDING_PAYMENT', '2026-12-10', 'REF_WH_1', 'Alice Traveler', '', 'UNPAID', ?),
                    ('BK_WH_2', 'usr_alice', 'usr_op', 'pkg_leh', 'Leh Expedition', 'PACKAGE', 14000, 'PENDING_PAYMENT', '2026-12-11', 'REF_WH_2', 'Alice Traveler', '', 'UNPAID', ?),
                    ('BK_WH_CRASH', 'usr_alice', 'usr_op', 'pkg_spiti', 'Spiti Circuit', 'PACKAGE', 9500, 'PENDING_PAYMENT', '2026-12-12', 'REF_WH_CRASH', 'Alice Traveler', '', 'UNPAID', ?),
                    ('BK_CANCELLED', 'usr_alice', 'usr_op', 'pkg_c1', 'Cancelled Trip', 'PACKAGE', 5000, 'CANCELLED', '2026-12-13', 'REF_C1', 'Alice Traveler', '', 'UNPAID', ?),
                    ('BK_REFUNDED', 'usr_alice', 'usr_op', 'pkg_r1', 'Refunded Trip', 'PACKAGE', 6000, 'REFUNDED', '2026-12-14', 'pay_old_refunded', 'Alice Traveler', '', 'RAZORPAY', ?),
                    ('BK_REF_PEND', 'usr_alice', 'usr_op', 'pkg_r2', 'Refund Pending Trip', 'PACKAGE', 6200, 'REFUND_PENDING', '2026-12-15', 'pay_old_refpend', 'Alice Traveler', '', 'RAZORPAY', ?),
                    ('BK_REJECTED', 'usr_alice', 'usr_op', 'pkg_rej', 'Rejected Trip', 'PACKAGE', 4500, 'REJECTED', '2026-12-16', 'REF_REJ', 'Alice Traveler', '', 'UNPAID', ?),
                    ('BK_CONC_PAY', 'usr_alice', 'usr_op', 'pkg_cp', 'Concurrent Pay Trip', 'PACKAGE', 8800, 'PENDING_PAYMENT', '2026-12-17', 'REF_CP', 'Alice Traveler', '', 'UNPAID', ?),
                    ('BK_CONC_REF', 'usr_alice', 'usr_op', 'pkg_cr', 'Concurrent Refund Trip', 'PACKAGE', 9200, 'PAID', '2026-12-18', 'pay_conc_ref_001', 'Alice Traveler', '', 'RAZORPAY', ?),
                    ('BK_UPI_AUTH', 'usr_alice', 'usr_op', 'pkg_ua', 'Direct UPI Auth Trip', 'PACKAGE', 5400, 'PENDING_PAYMENT', '2026-12-19', 'REF_UA', 'Alice Traveler', '', 'UNPAID', ?)
                """,
                tuple([now] * 10),
            )

    def _insert_order(self, order_id: str, booking_id: str, amount_inr: int, user_id: str = "usr_alice"):
        with connect() as c:
            c.execute(
                """
                INSERT INTO payment_orders (
                    order_id, booking_id, user_id, gateway, amount_inr, amount_paise,
                    currency, status, payment_id, mode, created_at, verified_at
                ) VALUES (?, ?, ?, 'RAZORPAY', ?, ?, 'INR', 'CREATED', '', 'PRODUCTION', ?, NULL)
                """,
                (order_id, booking_id, user_id, amount_inr, amount_inr * 100, time.time()),
            )

    def _build_webhook_request(self, event_id: str, booking_id: str, order_id: str, payment_id: str, amount_paise: int, event: str = "payment.captured"):
        payload = {
            "id": event_id,
            "event": event,
            "payload": {
                "payment": {
                    "entity": {
                        "id": payment_id,
                        "order_id": order_id,
                        "status": "captured",
                        "amount": amount_paise,
                        "currency": "INR",
                        "notes": {"booking_id": booking_id},
                    }
                }
            },
        }
        raw = json.dumps(payload).encode("utf-8")
        sig = _sign_razorpay_webhook(raw, settings.RAZORPAY_WEBHOOK_SECRET)
        return _DummyRequest(raw), sig

    def _insert_paypur_tx(self, order_id: str, booking_id: str, amount_inr: int, user_id: str = "usr_alice"):
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO paypur_transactions (
                    id, order_id, booking_id, user_id, amount_inr, currency,
                    product_info, firstname, email, phone, pay_url, cancel_token,
                    status, verification_status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 'INR', 'Trip', 'Alice', 'alice@roamingiq.test', '9999990001',
                          'https://upi.paypur.in/pay', 'tok', 'INITIATED', 'PENDING_VERIFICATION', ?, ?)
                """,
                (f"tx_{order_id}", order_id, booking_id, user_id, float(amount_inr), now, now),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO payment_orders (
                    order_id, booking_id, user_id, gateway, amount_inr, amount_paise,
                    currency, status, payment_id, mode, created_at, verified_at, paypur_order_id
                ) VALUES (?, ?, ?, 'PAYPUR', ?, ?, 'INR', 'CREATED', '', 'PROD', ?, NULL, ?)
                """,
                (f"ord_{order_id}", booking_id, user_id, amount_inr, amount_inr * 100, now, order_id),
            )

    @staticmethod
    def _signed_event_key(callback):
        # Delivery IDs are unsigned. Seed and inspect the actual durable replay key.
        fields = ("order_id","txn_id","status","amount","signature")
        return "paypur_cb:" + hashlib.sha256("|".join(callback[k] for k in fields).encode()).hexdigest()

    def _build_paypur_callback(self, event_id: str, order_id: str, txn_id: str, amount_inr: int) -> dict:
        from backend.app.api.endpoints.paypur import calculate_paypur_callback_signature
        amt_str = f"{float(amount_inr):.2f}"
        sig = calculate_paypur_callback_signature(txn_id, order_id, "paid", amt_str, settings.PAYPUR_SIGNING_SECRET)
        return {
            "event_id": event_id,
            "order_id": order_id,
            "txn_id": txn_id,
            "status": "paid",
            "amount": amt_str,
            "signature": sig,
        }

    # =========================================================================
    # P1-1: PAYPUR CALLBACK IDEMPOTENCY, FAILURE RETRYABILITY & CRASH RECOVERY
    # =========================================================================

    async def test_p1_1_01_webhook_settlement_failure_marks_failed_and_succeeds_on_retry(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import _process_paypur_settlement

        # Retired Razorpay webhook strictly returns 410 Gone without mutating DB
        req_rzp, sig_rzp = self._build_webhook_request(
            "evt_rzp_retired_001", "BK_WH_1", "order_wh_retry_1", "pay_wh_retry_001", 750000
        )
        with self.assertRaises(HTTPException) as ctx:
            await razorpay_webhook(request=req_rzp, x_razorpay_signature=sig_rzp)
        self.assertEqual(ctx.exception.status_code, 410)

        # PayPur callback: simulate transient DB/runtime failure midway through settlement
        self._insert_paypur_tx("pp_ord_retry_1", "BK_WH_1", 7500)
        cb_data = self._build_paypur_callback("evt_retry_001", "pp_ord_retry_1", "pp_txn_retry_001", 7500)

        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_retry_001", "order_id": "pp_ord_retry_1", "amount": "7500.00"}), \
             patch.object(paypur_mod, "_settle_paypur_transaction_atomically", side_effect=RuntimeError("Simulated transient DB timeout")):
            with self.assertRaises(RuntimeError):
                _process_paypur_settlement(cb_data)

        # Verify event is marked FAILED (NOT PROCESSED), booking still PENDING_PAYMENT, 0 credits
        with connect() as c:
            evt = dict(c.execute("SELECT * FROM idempotency_log WHERE event_id=?", (self._signed_event_key(cb_data),)).fetchone())
            bk = dict(c.execute("SELECT * FROM bookings WHERE id=?", ("BK_WH_1",)).fetchone())
            ledger_cnt = c.execute(
                "SELECT COUNT(*) AS cnt FROM financial_ledger WHERE booking_id=? AND transaction_type='CREDIT'",
                ("BK_WH_1",),
            ).fetchone()["cnt"]
        self.assertEqual(evt["status"], "FAILED")
        self.assertEqual(evt["attempt_count"], 1)
        self.assertIsNone(evt["locked_at"])
        self.assertIn("Simulated transient DB timeout", evt["last_error"])
        self.assertEqual(bk["status"], "PENDING_PAYMENT")
        self.assertEqual(ledger_cnt, 0)

        # Now retry the EXACT SAME event_id -> must transition FAILED -> PROCESSING -> PROCESSED
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_retry_001", "order_id": "pp_ord_retry_1", "amount": "7500.00"}):
            res = _process_paypur_settlement(cb_data)
        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["processing_state"], "PROCESSED")

        with connect() as c:
            evt2 = dict(c.execute("SELECT * FROM idempotency_log WHERE event_id=?", (self._signed_event_key(cb_data),)).fetchone())
            bk2 = dict(c.execute("SELECT * FROM bookings WHERE id=?", ("BK_WH_1",)).fetchone())
            ledger_cnt2 = c.execute(
                "SELECT COUNT(*) AS cnt FROM financial_ledger WHERE booking_id=? AND transaction_type='CREDIT'",
                ("BK_WH_1",),
            ).fetchone()["cnt"]
            inv_cnt = c.execute("SELECT COUNT(*) AS cnt FROM invoices WHERE booking_id=?", ("BK_WH_1",)).fetchone()["cnt"]
        self.assertEqual(evt2["status"], "PROCESSED")
        self.assertEqual(evt2["attempt_count"], 2)
        self.assertIsNone(evt2["locked_at"])
        self.assertEqual(bk2["status"], "CONFIRMED")
        self.assertEqual(ledger_cnt2, 1)
        self.assertEqual(inv_cnt, 1)

    async def test_p1_1_02_duplicate_webhook_after_processed_skipped_zero_duplicates(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import _process_paypur_settlement

        req_rzp, sig_rzp = self._build_webhook_request("evt_dup_rzp", "BK_WH_1", "order_wh_dup_1", "pay_wh_dup_001", 750000)
        with self.assertRaises(HTTPException) as cm_rzp:
            await razorpay_webhook(request=req_rzp, x_razorpay_signature=sig_rzp)
        self.assertEqual(cm_rzp.exception.status_code, 410)

        self._insert_paypur_tx("pp_ord_dup_1", "BK_WH_1", 7500)
        cb = self._build_paypur_callback("evt_dup_001", "pp_ord_dup_1", "pp_txn_dup_001", 7500)
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_dup_001", "order_id": "pp_ord_dup_1", "amount": "7500.00"}):
            res1 = _process_paypur_settlement(cb)
            res2 = _process_paypur_settlement(cb)

        self.assertEqual(res1["status"], "SUCCESS")
        self.assertFalse(res1.get("duplicate_skipped"))
        self.assertTrue(res2.get("duplicate_skipped"))
        self.assertEqual(res2["processing_state"], "PROCESSED")

        with connect() as c:
            ledger_cnt = c.execute(
                "SELECT COUNT(*) AS cnt FROM financial_ledger WHERE booking_id=? AND transaction_type='CREDIT'",
                ("BK_WH_1",),
            ).fetchone()["cnt"]
            inv_cnt = c.execute("SELECT COUNT(*) AS cnt FROM invoices WHERE booking_id=?", ("BK_WH_1",)).fetchone()["cnt"]
        self.assertEqual(ledger_cnt, 1)
        self.assertEqual(inv_cnt, 1)

    async def test_p1_1_03_concurrent_duplicate_webhooks_single_settlement(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import _process_paypur_settlement

        self._insert_paypur_tx("pp_ord_conc_2", "BK_WH_2", 14000)
        cb = self._build_paypur_callback("evt_conc_wh_001", "pp_ord_conc_2", "pp_txn_conc_001", 14000)

        def _deliver(_idx: int):
            return _process_paypur_settlement(dict(cb))

        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_conc_001", "order_id": "pp_ord_conc_2", "amount": "14000.00"}):
            with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
                results = list(pool.map(_deliver, range(6)))

        settled_count = sum(1 for r in results if not r.get("duplicate_skipped") and r.get("status") == "SUCCESS")
        skipped_count = sum(1 for r in results if r.get("duplicate_skipped"))
        self.assertEqual(settled_count, 1)
        self.assertEqual(skipped_count, 5)

        with connect() as c:
            bk = dict(c.execute("SELECT * FROM bookings WHERE id=?", ("BK_WH_2",)).fetchone())
            ledger_cnt = c.execute(
                "SELECT COUNT(*) AS cnt FROM financial_ledger WHERE booking_id=? AND transaction_type='CREDIT'",
                ("BK_WH_2",),
            ).fetchone()["cnt"]
            inv_cnt = c.execute("SELECT COUNT(*) AS cnt FROM invoices WHERE booking_id=?", ("BK_WH_2",)).fetchone()["cnt"]
        self.assertEqual(bk["status"], "CONFIRMED")
        self.assertEqual(ledger_cnt, 1)
        self.assertEqual(inv_cnt, 1)

    async def test_p1_1_04_stale_processing_lease_crash_recovery_and_active_lease_protection(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import _process_paypur_settlement

        self._insert_paypur_tx("pp_ord_crash_1", "BK_WH_CRASH", 9500)
        now = time.time()

        cb = self._build_paypur_callback("evt_crash_001", "pp_ord_crash_1", "pp_txn_crash_001", 9500)
        replay_key = self._signed_event_key(cb)
        # Insert an ACTIVE (fresh) PROCESSING lease -> must NOT be stolen
        with connect() as c:
            c.execute(
                """
                INSERT INTO idempotency_log (
                    event_id, event_type, processed_at, payload_json,
                    status, attempt_count, last_error, locked_at, updated_at
                ) VALUES (?, 'PAYPUR_CALLBACK', ?, '{}', 'PROCESSING', 1, '', ?, ?)
                """,
                (replay_key, now, now, now),
            )

        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_crash_001", "order_id": "pp_ord_crash_1", "amount": "9500.00"}):
            res_fresh = _process_paypur_settlement(dict(cb))
        self.assertTrue(res_fresh.get("duplicate_skipped"))
        self.assertTrue(res_fresh.get("in_progress"))
        self.assertEqual(res_fresh["processing_state"], "PROCESSING")

        # Age the PROCESSING lease past WEBHOOK_PROCESSING_TIMEOUT_SECONDS (worker crash)
        stale_ts = now - (settings.WEBHOOK_PROCESSING_TIMEOUT_SECONDS + 60)
        with connect() as c:
            c.execute(
                "UPDATE idempotency_log SET locked_at=?, updated_at=? WHERE event_id=?",
                (stale_ts, stale_ts, replay_key),
            )

        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_crash_001", "order_id": "pp_ord_crash_1", "amount": "9500.00"}):
            res_recover = _process_paypur_settlement(dict(cb))
        self.assertEqual(res_recover["status"], "SUCCESS")
        self.assertTrue(res_recover.get("recovered_from_crash"))
        self.assertEqual(res_recover["processing_state"], "PROCESSED")

        with connect() as c:
            evt = dict(c.execute("SELECT * FROM idempotency_log WHERE event_id=?", (replay_key,)).fetchone())
            bk = dict(c.execute("SELECT * FROM bookings WHERE id='BK_WH_CRASH'").fetchone())
            ledger_cnt = c.execute(
                "SELECT COUNT(*) AS cnt FROM financial_ledger WHERE booking_id='BK_WH_CRASH' AND transaction_type='CREDIT'"
            ).fetchone()["cnt"]
            audit = c.execute(
                "SELECT * FROM security_audit_logs WHERE event_type='PAYPUR_CALLBACK_CRASH_RECOVERY' AND target_resource_id=?", (replay_key,)
            ).fetchone()
        self.assertEqual(evt["status"], "PROCESSED")
        self.assertEqual(evt["attempt_count"], 2)
        self.assertEqual(bk["status"], "CONFIRMED")
        self.assertEqual(ledger_cnt, 1)
        self.assertIsNotNone(audit)

    # =========================================================================
    # P1-2: BOOKING PAYMENT STATE TRANSITIONS & CANCEL/PAY RACE SERIALIZATION
    # =========================================================================

    async def test_p1_2_01_cancelled_booking_rejected_across_all_payment_channels(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import (
            PayPurInitiateRequest,
            _process_paypur_settlement,
            admin_reconcile_paypur_transaction,
            initiate_paypur_payment,
            reconcile_pending_paypur_transactions_once,
        )

        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        admin_auth = f"Bearer {_mint_jwt('adm_active', 'admin@roamingiq.test', 'ADMIN')}"

        # 1. Retired Razorpay & Direct UPI channels -> 410 Gone
        with self.assertRaises(HTTPException) as c1:
            await create_payment_order(CreateOrderRequest(booking_id="BK_CANCELLED", amount_inr=5000), current_user=alice)
        self.assertEqual(c1.exception.status_code, 410)

        self._insert_order("order_cancelled_1", "BK_CANCELLED", 5000)
        sig = _sign_razorpay_payment("order_cancelled_1", "pay_cancelled_1", settings.RAZORPAY_KEY_SECRET)
        with self.assertRaises(HTTPException) as c2:
            await verify_payment(
                VerifyPaymentRequest(
                    booking_id="BK_CANCELLED",
                    razorpay_order_id="order_cancelled_1",
                    razorpay_payment_id="pay_cancelled_1",
                    razorpay_signature=sig,
                ),
                current_user=alice,
            )
        self.assertEqual(c2.exception.status_code, 410)

        wh_req, wh_sig = self._build_webhook_request(
            "evt_cancelled_rzp_001", "BK_CANCELLED", "order_cancelled_1", "pay_cancelled_wh_1", 500000
        )
        with self.assertRaises(HTTPException) as c3:
            await razorpay_webhook(request=wh_req, x_razorpay_signature=wh_sig)
        self.assertEqual(c3.exception.status_code, 410)

        with self.assertRaises(HTTPException) as c4:
            await initiate_direct_upi_payment(
                DirectUpiInitiateRequest(booking_id="BK_CANCELLED", amount_inr=5000),
                current_user=alice,
            )
        self.assertEqual(c4.exception.status_code, 410)

        bank_sig = _sign_bank_reconcile("UPI_CANCELLED_TX", "UTR1234567890", 5000, settings.BANK_RECONCILIATION_SECRET)
        with self.assertRaises(HTTPException) as c5:
            await reconcile_direct_upi_payment(
                BankReconcileRequest(
                    transaction_id="UPI_CANCELLED_TX",
                    utr_number="UTR1234567890",
                    credited_amount_inr=5000,
                    merchant_upi_id="wanve.akash.63-2@okhdfcbank",
                ),
                x_bank_signature=bank_sig,
                authorization=admin_auth,
            )
        self.assertEqual(c5.exception.status_code, 410)

        with self.assertRaises(HTTPException) as c6:
            await admin_verify_direct_upi_payment(
                transaction_id="UPI_CANCELLED_TX",
                req=AdminDirectUpiVerifyRequest(utr_number="UTR1234567890", credited_amount_inr=5000),
                authorization=admin_auth,
            )
        self.assertEqual(c6.exception.status_code, 410)

        # 2. Active PayPur channels MUST reject CANCELLED booking (initiate -> 409, callback -> REJECTED/FAILED, admin reconcile -> 409, background worker -> REJECTED)
        class _DummyPayPurReq:
            base_url = "https://api.roamingiq.in"

        with self.assertRaises(HTTPException) as pp_init_err:
            await initiate_paypur_payment(
                _DummyPayPurReq(),
                PayPurInitiateRequest(booking_id="BK_CANCELLED", amount_inr=5000, category="PACKAGE"),
                current_user=alice,
            )
        self.assertEqual(pp_init_err.exception.status_code, 409)

        self._insert_paypur_tx("pp_ord_cancelled_1", "BK_CANCELLED", 5000)
        cb_cancel = self._build_paypur_callback("evt_cancelled_001", "pp_ord_cancelled_1", "pp_txn_cancelled_1", 5000)
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_cancelled_1", "order_id": "pp_ord_cancelled_1", "amount": "5000.00"}):
            cb_res = _process_paypur_settlement(cb_cancel)
            self.assertEqual(cb_res["status"], "REJECTED")

            with self.assertRaises(HTTPException) as adm_rec_err:
                await admin_reconcile_paypur_transaction("pp_ord_cancelled_1", authorization=admin_auth)
            self.assertEqual(adm_rec_err.exception.status_code, 409)

            bg_res = reconcile_pending_paypur_transactions_once()
            self.assertTrue(any(r.get("order_id") == "pp_ord_cancelled_1" and r.get("status") == "REJECTED" for r in bg_res))

        with connect() as c:
            wh_evt = dict(c.execute("SELECT * FROM idempotency_log WHERE event_id=?", (self._signed_event_key(cb_cancel),)).fetchone())
            bk = dict(c.execute("SELECT * FROM bookings WHERE id='BK_CANCELLED'").fetchone())
            credits = c.execute(
                "SELECT COUNT(*) AS cnt FROM financial_ledger WHERE booking_id='BK_CANCELLED' AND transaction_type='CREDIT'"
            ).fetchone()["cnt"]
        self.assertEqual(wh_evt["status"], "FAILED")
        self.assertEqual(bk["status"], "CANCELLED")
        self.assertEqual(credits, 0)

    async def test_p1_2_02_refunded_refund_pending_and_rejected_blocked_and_paid_retry_idempotent(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import (
            PayPurInitiateRequest,
            _process_paypur_settlement,
            initiate_paypur_payment,
        )

        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}

        class _DummyPayPurReq:
            base_url = "https://api.roamingiq.in"

        for bk_id, amt in [("BK_REFUNDED", 6000), ("BK_REF_PEND", 6200), ("BK_REJECTED", 4500)]:
            ord_id = f"order_invalid_{bk_id}"
            pay_id = f"pay_invalid_{bk_id}"
            self._insert_order(ord_id, bk_id, amt)
            sig = _sign_razorpay_payment(ord_id, pay_id, settings.RAZORPAY_KEY_SECRET)

            # Retired legacy verify_payment & webhook -> 410
            with self.assertRaises(HTTPException) as cv:
                await verify_payment(
                    VerifyPaymentRequest(
                        booking_id=bk_id,
                        razorpay_order_id=ord_id,
                        razorpay_payment_id=pay_id,
                        razorpay_signature=sig,
                    ),
                    current_user=alice,
                )
            self.assertEqual(cv.exception.status_code, 410, f"{bk_id} verify_payment must return 410")

            wh_req, wh_sig = self._build_webhook_request(
                f"evt_inv_{bk_id}", bk_id, ord_id, f"pay_wh_inv_{bk_id}", amt * 100
            )
            with self.assertRaises(HTTPException) as cw:
                await razorpay_webhook(request=wh_req, x_razorpay_signature=wh_sig)
            self.assertEqual(cw.exception.status_code, 410, f"{bk_id} webhook must return 410")

            # Active PayPur initiate (409) & settlement (REJECTED) must block non-payable bookings
            with self.assertRaises(HTTPException) as cp_init:
                await initiate_paypur_payment(
                    _DummyPayPurReq(),
                    PayPurInitiateRequest(booking_id=bk_id, amount_inr=amt, category="PACKAGE"),
                    current_user=alice,
                )
            self.assertEqual(cp_init.exception.status_code, 409)

            pp_ord = f"pp_ord_inv_{bk_id}"
            self._insert_paypur_tx(pp_ord, bk_id, amt)
            cb_inv = self._build_paypur_callback(f"evt_pp_inv_{bk_id}", pp_ord, f"pp_txn_inv_{bk_id}", amt)
            with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": f"pp_txn_inv_{bk_id}", "order_id": pp_ord, "amount": amt}):
                cb_inv_res = _process_paypur_settlement(cb_inv)
            self.assertEqual(cb_inv_res["status"], "REJECTED")

        # Already-PAID booking idempotent PayPur retry MUST succeed with duplicate_prevented=True and 0 extra credits
        self._insert_paypur_tx("pp_ord_paid_idem", "BK_CONC_REF", 9200)
        cb_paid = self._build_paypur_callback("evt_pp_paid_idem", "pp_ord_paid_idem", "pp_txn_paid_idem", 9200)
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_paid_idem", "order_id": "pp_ord_paid_idem", "amount": "9200.00"}):
            res = _process_paypur_settlement(cb_paid)
        self.assertEqual(res["status"], "SUCCESS")
        self.assertTrue(res.get("duplicate_prevented"))
        self.assertEqual(res["booking_status"], "PAID")

    async def test_p1_2_03_concurrent_payment_verification_and_cancellation_race_serialized(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        now = time.time()

        # Run 4 independent race rounds so we verify serialization deterministically under contention
        for i in range(4):
            bk_id = f"BK_RACE_{i}"
            ord_id = f"order_race_{i}"
            pay_id = f"pay_race_{i}"
            with connect() as c:
                c.execute(
                    """
                    INSERT INTO bookings (
                        id, user_id, operator_id, item_id, item_title, category,
                        amount_paid_inr, status, date, reference_number, guest_name,
                        sub_item_id, payment_mode, created_at
                    ) VALUES (?, 'usr_alice', 'usr_op', 'pkg_r', 'Race Trip', 'PACKAGE',
                              5500, 'PENDING_PAYMENT', '2026-12-21', 'REF_R', 'Alice Traveler', '', 'UNPAID', ?)
                    """,
                    (bk_id, now),
                )
            self._insert_order(ord_id, bk_id, 5500)
            sig = _sign_razorpay_payment(ord_id, pay_id, settings.RAZORPAY_KEY_SECRET)
            gw_payload = {
                "id": pay_id,
                "order_id": ord_id,
                "status": "captured",
                "amount": 550000,
                "currency": "INR",
            }

            def _run_verify():
                try:
                    return ("OK", asyncio.run(verify_payment(
                        VerifyPaymentRequest(
                            booking_id=bk_id,
                            razorpay_order_id=ord_id,
                            razorpay_payment_id=pay_id,
                            razorpay_signature=sig,
                        ),
                        current_user=alice,
                    )))
                except HTTPException as exc:
                    return ("HTTP", exc.status_code)

            def _run_cancel():
                try:
                    return ("OK", asyncio.run(update_booking_status(
                        booking_id=bk_id,
                        body=UpdateStatusRequest(status="CANCELLED"),
                        current_user=alice,
                    )))
                except HTTPException as exc:
                    return ("HTTP", exc.status_code)

            with patch.object(payments_mod, "_fetch_razorpay_payment_details", return_value=gw_payload):
                with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
                    f_pay = pool.submit(_run_verify)
                    f_cancel = pool.submit(_run_cancel)
                    pay_outcome = f_pay.result()
                    cancel_outcome = f_cancel.result()

            with connect() as c:
                final_bk = dict(c.execute("SELECT * FROM bookings WHERE id=?", (bk_id,)).fetchone())
                credits = c.execute(
                    "SELECT COUNT(*) AS cnt FROM financial_ledger WHERE booking_id=? AND transaction_type='CREDIT'",
                    (bk_id,),
                ).fetchone()["cnt"]

            if final_bk["status"] == "PAID":
                self.assertEqual(pay_outcome[0], "OK")
                self.assertEqual(cancel_outcome, ("HTTP", 409))
                self.assertEqual(credits, 1)
            else:
                self.assertEqual(final_bk["status"], "CANCELLED")
                self.assertEqual(cancel_outcome[0], "OK")
                self.assertEqual(pay_outcome, ("HTTP", 410))
                self.assertEqual(credits, 0)

    # =========================================================================
    # P1-3: DIRECT UPI & FINANCIAL ADMIN AUTHORIZATION
    # =========================================================================

    async def test_p1_3_01_direct_upi_and_financial_admin_endpoints_enforce_active_db_admin(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import (
            admin_get_paypur_config,
            admin_list_paypur_transactions,
            admin_reconcile_paypur_transaction,
        )

        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}

        # Retired Direct UPI initiate/reconcile/admin_verify -> 410 Gone
        with self.assertRaises(HTTPException) as cm_ret_init:
            await initiate_direct_upi_payment(
                DirectUpiInitiateRequest(booking_id="BK_UPI_AUTH", amount_inr=5400),
                current_user=alice,
            )
        self.assertEqual(cm_ret_init.exception.status_code, 410)

        # Seed a historical Direct UPI row for read-only lookup RBAC verification + a PayPur order for active admin reconciliation
        txn_id = "UPI_HIST_AUTH_1"
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO direct_upi_transactions (
                    id, booking_id, user_id, customer_name, upi_id, payee_name, amount_inr,
                    reference_number, utr_number, status, initiated_by, created_at
                ) VALUES (?, 'BK_UPI_AUTH', 'usr_alice', 'Alice Traveler', 'roamingiq@okhdfcbank',
                          'RoamingIQ', 5400, 'REF-HIST', 'UTR9988776655', 'VERIFIED', 'usr_alice', ?)
                """,
                (txn_id, now),
            )
        self._insert_paypur_tx("pp_ord_admin_auth_1", "BK_UPI_AUTH", 5400)

        tok_active = f"Bearer {_mint_jwt('adm_active', 'admin@roamingiq.test', 'ADMIN')}"
        tok_suspended = f"Bearer {_mint_jwt('adm_suspended', 'suspended@roamingiq.test', 'ADMIN')}"
        tok_demoted = f"Bearer {_mint_jwt('adm_demoted', 'demoted@roamingiq.test', 'ADMIN')}"
        tok_deleted = f"Bearer {_mint_jwt('adm_deleted_ghost', 'ghost@roamingiq.test', 'ADMIN')}"
        tok_customer = f"Bearer {_mint_jwt('usr_alice', 'alice@roamingiq.test', 'CUSTOMER')}"
        tok_operator = f"Bearer {_mint_jwt('usr_op', 'op@roamingiq.test', 'OPERATOR')}"

        # 1. Missing Bearer / forged static key -> 401 on financial ledger & PayPur admin endpoints
        for bad_auth in [None, "", "X-Admin-Key static_legacy_secret"]:
            with self.assertRaises(HTTPException) as e1:
                await list_financial_ledger(authorization=bad_auth)
            self.assertEqual(e1.exception.status_code, 401)

            with self.assertRaises(HTTPException) as e2:
                await admin_reconcile_paypur_transaction("pp_ord_admin_auth_1", authorization=bad_auth)
            self.assertEqual(e2.exception.status_code, 401)

            with self.assertRaises(HTTPException) as e3:
                await admin_list_paypur_transactions(status=None, limit=50, offset=0, authorization=bad_auth)
            self.assertEqual(e3.exception.status_code, 401)

            with self.assertRaises(HTTPException) as e4:
                await admin_get_paypur_config(authorization=bad_auth)
            self.assertEqual(e4.exception.status_code, 401)

        # 2. Suspended, demoted, deleted, customer, and operator -> 403 on all admin financial routes
        for forbidden_tok in [tok_suspended, tok_demoted, tok_deleted, tok_customer, tok_operator]:
            with self.assertRaises(HTTPException) as fl:
                await list_financial_ledger(authorization=forbidden_tok)
            self.assertEqual(fl.exception.status_code, 403)

            with self.assertRaises(HTTPException) as fr:
                await admin_reconcile_paypur_transaction("pp_ord_admin_auth_1", authorization=forbidden_tok)
            self.assertEqual(fr.exception.status_code, 403)

            with self.assertRaises(HTTPException) as fv:
                await admin_list_paypur_transactions(status=None, limit=50, offset=0, authorization=forbidden_tok)
            self.assertEqual(fv.exception.status_code, 403)

        # 3. Historical Direct UPI read-only queue & cross-user status reject suspended/demoted/deleted/operator claims
        for bad_ctx in [
            {"user_id": "adm_suspended", "role": "ADMIN"},
            {"user_id": "adm_demoted", "role": "ADMIN"},
            {"user_id": "adm_deleted_ghost", "role": "ADMIN"},
            {"user_id": "usr_op", "role": "OPERATOR"},
        ]:
            with self.assertRaises(HTTPException) as q_err:
                await list_direct_upi_transactions(current_user=bad_ctx)
            self.assertEqual(q_err.exception.status_code, 403)

            with self.assertRaises(HTTPException) as s_err:
                await get_direct_upi_transaction_status(transaction_id=txn_id, current_user=bad_ctx)
            self.assertEqual(s_err.exception.status_code, 403)

        # 4. Active DB admin succeeds across historical read-only queue/status, PayPur admin reconcile, and ledger with audit logging
        active_ctx = {"user_id": "adm_active", "role": "ADMIN"}
        q_ok = await list_direct_upi_transactions(current_user=active_ctx)
        self.assertEqual(q_ok["status"], "SUCCESS")

        st_ok = await get_direct_upi_transaction_status(transaction_id=txn_id, current_user=active_ctx)
        self.assertEqual(st_ok["transaction_id"], txn_id)

        tx_list_ok = await admin_list_paypur_transactions(status=None, limit=50, offset=0, authorization=tok_active)
        self.assertGreaterEqual(tx_list_ok["count"], 1)

        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "PP_TXN_ADMIN_AUTH_1", "order_id": "pp_ord_admin_auth_1", "amount": "5400.00"}):
            rec_ok = await admin_reconcile_paypur_transaction("pp_ord_admin_auth_1", authorization=tok_active)
        self.assertEqual(rec_ok["status"], "SUCCESS")
        self.assertEqual(rec_ok["booking_status"], "CONFIRMED")

        ledger_ok = await list_financial_ledger(authorization=tok_active)
        self.assertEqual(ledger_ok["status"], "SUCCESS")
        self.assertGreaterEqual(len(ledger_ok["entries"]), 1)

        with connect() as c:
            audit_types = {
                r["event_type"]
                for r in c.execute("SELECT event_type FROM security_audit_logs").fetchall()
            }
        self.assertIn("DIRECT_UPI_ADMIN_QUEUE_ACCESSED", audit_types)
        self.assertIn("PAYPUR_ADMIN_TRANSACTIONS_ACCESSED", audit_types)
        self.assertIn("FINANCIAL_LEDGER_ACCESSED", audit_types)
        self.assertIn("ADMIN_PAYMENT_AUTH_MISSING", audit_types)
        self.assertIn("ADMIN_PAYMENT_ROLE_FORBIDDEN", audit_types)
        self.assertIn("ADMIN_PAYMENT_ACCOUNT_INACTIVE", audit_types)
        self.assertIn("ADMIN_PAYMENT_DB_ROLE_MISMATCH", audit_types)
        self.assertIn("ADMIN_PAYMENT_ACCOUNT_NOT_FOUND", audit_types)

    # =========================================================================
    # P1-4: CROSS-INSTANCE PAYMENT & REFUND CONCURRENCY (NO PROCESS LOCKS)
    # =========================================================================

    async def test_p1_4_01_concurrent_payment_verification_across_independent_sessions(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import _process_paypur_settlement

        # Confirm process-local threading locks have been removed from payments.py
        self.assertFalse(hasattr(payments_mod, "_PAYMENT_VERIFY_LOCK"))
        self.assertFalse(hasattr(payments_mod, "_REFUND_PROCESS_LOCK"))

        self._insert_paypur_tx("pp_ord_conc_pay_1", "BK_CONC_PAY", 8800)
        pay_id = "pp_txn_conc_verify_001"

        def _worker(idx: int):
            cb = self._build_paypur_callback(f"evt_conc_verify_{idx}", "pp_ord_conc_pay_1", pay_id, 8800)
            return _process_paypur_settlement(cb)

        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": pay_id, "order_id": "pp_ord_conc_pay_1", "amount": "8800.00"}):
            with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
                results = list(pool.map(_worker, range(8)))

        self.assertEqual(len(results), 8)
        for r in results:
            self.assertEqual(r["status"], "SUCCESS")
            self.assertEqual(r["booking_status"], "CONFIRMED")

        # Exactly 1 non-duplicate settlement + 7 duplicate-prevented retries
        non_dup = [r for r in results if not r.get("duplicate_prevented")]
        self.assertEqual(len(non_dup), 1)

        with connect() as c:
            ledger_cnt = c.execute(
                "SELECT COUNT(*) AS cnt FROM financial_ledger WHERE booking_id='BK_CONC_PAY' AND transaction_type='CREDIT'"
            ).fetchone()["cnt"]
            inv_cnt = c.execute(
                "SELECT COUNT(*) AS cnt FROM invoices WHERE booking_id='BK_CONC_PAY'"
            ).fetchone()["cnt"]
        self.assertEqual(ledger_cnt, 1)
        self.assertEqual(inv_cnt, 1)

    async def test_p1_4_02_concurrent_refund_processing_across_independent_sessions(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        admin_auth = f"Bearer {_mint_jwt('adm_active', 'admin@roamingiq.test', 'ADMIN')}"

        req_res = await request_refund(
            RefundRequestPayload(booking_id="BK_CONC_REF", reason="Change of plans"),
            current_user=alice,
        )
        refund_id = req_res["refund_id"]

        gw_refund = {
            "id": "rfnd_conc_gw_001",
            "status": "processed",
            "amount": 920000,
            "currency": "INR",
        }

        def _process_worker(_idx: int):
            try:
                res = asyncio.run(process_refund(
                    refund_id=refund_id,
                    req=RefundProcessPayload(
                        decision="COMPLETE",
                        gateway_refund_id="rfnd_conc_gw_001",
                        admin_notes="Concurrent settlement test",
                    ),
                    authorization=admin_auth,
                ))
                return ("OK", res["status"])
            except HTTPException as exc:
                return ("HTTP", exc.status_code)

        with patch.object(payments_mod, "_fetch_razorpay_refund_details", return_value=gw_refund):
            with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
                outcomes = list(pool.map(_process_worker, range(6)))

        successes = [o for o in outcomes if o == ("OK", "REFUNDED")]
        conflicts = [o for o in outcomes if o == ("HTTP", 409)]
        self.assertEqual(len(successes), 1)
        self.assertEqual(len(conflicts), 5)

        with connect() as c:
            bk = dict(c.execute("SELECT * FROM bookings WHERE id='BK_CONC_REF'").fetchone())
            rf = dict(c.execute("SELECT * FROM refunds WHERE id=?", (refund_id,)).fetchone())
            debits = c.execute(
                "SELECT COUNT(*) AS cnt FROM financial_ledger WHERE booking_id='BK_CONC_REF' AND transaction_type='DEBIT'"
            ).fetchone()["cnt"]
        self.assertEqual(bk["status"], "REFUNDED")
        self.assertEqual(rf["status"], "REFUNDED")
        self.assertEqual(debits, 1)

    # =========================================================================
    # P1-5: GLOBAL RATE LIMITING & FAIL-CLOSED GEMINI QUOTA ACROSS INSTANCES
    # =========================================================================

    async def test_p1_5_01_global_rate_limit_consistency_across_independent_instances(self):
        # Two completely separate limiter objects (simulating 2 Cloud Run containers) sharing the DB
        inst_a = DatabaseRateLimiter(namespace="chat_shared", limit_per_minute=4, window_seconds=60, fail_closed=True)
        inst_b = DatabaseRateLimiter(namespace="chat_shared", limit_per_minute=4, window_seconds=60, fail_closed=True)
        gemini_inst = DatabaseRateLimiter(namespace="gemini_shared", limit_per_minute=2, window_seconds=3600, fail_closed=True)

        t0 = 1_700_000_000.0
        # Alternating requests across Instance A and Instance B hit the shared limit of 4
        self.assertEqual(inst_a.check_and_increment("user:usr_alice", now_override=t0), (True, False))
        self.assertEqual(inst_b.check_and_increment("user:usr_alice", now_override=t0 + 1), (True, False))
        self.assertEqual(inst_a.check_and_increment("user:usr_alice", now_override=t0 + 2), (True, False))
        self.assertEqual(inst_b.check_and_increment("user:usr_alice", now_override=t0 + 3), (True, False))
        # 5th request from Instance A is blocked globally
        self.assertEqual(inst_a.check_and_increment("user:usr_alice", now_override=t0 + 4), (False, False))

        # Separate IP key and separate Gemini namespace do NOT collide with user:usr_alice
        self.assertEqual(inst_b.check_and_increment("ip:198.51.100.42", now_override=t0 + 4), (True, False))
        self.assertEqual(gemini_inst.check_and_increment("usr_alice", now_override=t0 + 4), (True, False))
        self.assertEqual(gemini_inst.check_and_increment("usr_alice", now_override=t0 + 5), (True, False))
        self.assertEqual(gemini_inst.check_and_increment("usr_alice", now_override=t0 + 6), (False, False))

        # Window expiration resets counter cleanly
        self.assertEqual(inst_a.check_and_increment("user:usr_alice", now_override=t0 + 65), (True, False))

        # Expired-record cleanup deletes old windows while preserving active ones
        deleted = inst_a.cleanup_expired(max_age_seconds=60, now_override=t0 + 120)
        self.assertGreaterEqual(deleted, 1)
        with connect() as c:
            rem_user = c.execute(
                "SELECT client_key FROM request_windows WHERE client_key='chat_shared:user:usr_alice'"
            ).fetchone()
            rem_ip = c.execute(
                "SELECT client_key FROM request_windows WHERE client_key='chat_shared:ip:198.51.100.42'"
            ).fetchone()
        self.assertIsNotNone(rem_user)
        self.assertIsNone(rem_ip)

    async def test_p1_5_02_chat_and_gemini_quota_fail_closed_when_db_unavailable(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        req = _DummyRequest(host="203.0.113.99")
        chat_body = ChatRequestSchema(message="Plan a 4-day trip to Goa under 15000 INR")

        # Case 1: Rate-limit DB unavailable during chat_rate_limiter check -> 503, 0 AI calls
        with patch("backend.app.core.rate_limiter.connect_write_tx", side_effect=RuntimeError("Neon connection lost")), \
             patch("backend.app.api.endpoints.chat.ai_service.generate_chat_response_async") as mock_ai:
            with self.assertRaises(HTTPException) as exc:
                await chat_endpoint(request=chat_body, req=req, current_user=alice)
            self.assertEqual(exc.exception.status_code, 503)
            mock_ai.assert_not_called()

        # Case 2: Chat per-user/IP rate limits pass, then Gemini quota store fails -> strict 503 fail-closed, 0 AI calls
        with patch.object(chat_rate_limiter, "check_and_increment", return_value=(True, False)), \
             patch.object(gemini_quota_limiter, "check_and_increment", return_value=(False, True)), \
             patch("backend.app.api.endpoints.chat.ai_service.generate_chat_response_async") as mock_ai2:
            with self.assertRaises(HTTPException) as exc2:
                await chat_endpoint(request=chat_body, req=req, current_user=alice)
            self.assertEqual(exc2.exception.status_code, 503)
            mock_ai2.assert_not_called()

    # =========================================================================
    # P1-7: MIGRATION 006 POSTGRESQL PARITY, FOR UPDATE & ZERO RUNTIME DDL
    # =========================================================================

    async def test_p1_7_01_migration_006_postgres_parity_for_update_and_zero_runtime_ddl(self):
        pg_backing = sqlite3.connect(":memory:")
        sql_log = []
        orig_url = settings.DATABASE_URL

        try:
            settings.DATABASE_URL = "postgresql://test_user:secret@127.0.0.1:5432/roamingiq_p1_pg_test"
            set_postgres_connection_factory_for_testing(
                lambda dsn: PostgresDBAPIConnectionAdapter(StrictPostgresConnection(pg_backing, sql_log))
            )

            # Apply migrations 001..006 twice (verify clean apply + strict idempotency)
            self.assertEqual(migration_runner.run_migration(apply=True), 0)
            self.assertEqual(migration_runner.run_migration(apply=True), 0)

            with connect() as c:
                applied = migration_runner.get_applied_migrations(c)
                self.assertEqual(list(applied.keys()), [v for v, _ in migration_runner.discover_migration_files()])

            # Clear SQL log before executing runtime operations so we can assert ZERO runtime DDL
            # and confirm PostgreSQL FOR UPDATE row locks + atomic ON CONFLICT upsert!
            sql_log.clear()

            now = time.time()
            with connect() as c:
                c.execute(
                    """
                    INSERT INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                    VALUES ('pg_alice', 'pg@roamingiq.test', 'h', 's', 'PG Alice', '9999991111', 'CUSTOMER', 'ACTIVE', ?)
                    """,
                    (now,),
                )
                c.execute(
                    """
                    INSERT INTO bookings (
                        id, user_id, operator_id, item_id, item_title, category,
                        amount_paid_inr, status, date, reference_number, guest_name,
                        sub_item_id, payment_mode, created_at
                    ) VALUES ('BK_PG_1', 'pg_alice', '', 'pkg_pg', 'PG Test Trip', 'PACKAGE',
                              7000, 'PENDING_PAYMENT', '2026-12-25', 'REF_PG', 'PG Alice', '', 'UNPAID', ?)
                    """,
                    (now,),
                )
                c.execute(
                    """
                    INSERT INTO paypur_transactions (
                        id, order_id, booking_id, user_id, amount_inr, currency,
                        product_info, firstname, email, phone, pay_url, cancel_token,
                        status, verification_status, created_at, updated_at
                    ) VALUES ('tx_pg_1', 'pp_ord_pg_1', 'BK_PG_1', 'pg_alice', 7000.0, 'INR',
                              'PG Test Trip', 'PG', 'pg@roamingiq.test', '9999991111',
                              'https://upi.paypur.in/pay', 'tok_pg', 'INITIATED', 'PENDING_VERIFICATION', ?, ?)
                    """,
                    (now, now),
                )
                c.execute(
                    """
                    INSERT INTO payment_orders (
                        order_id, booking_id, user_id, gateway, amount_inr, amount_paise,
                        currency, status, payment_id, mode, created_at, verified_at, paypur_order_id
                    ) VALUES ('order_pg_1', 'BK_PG_1', 'pg_alice', 'PAYPUR', 7000, 700000, 'INR', 'CREATED', '', 'PRODUCTION', ?, NULL, 'pp_ord_pg_1')
                    """,
                    (now,),
                )

            # 1a. Retired Razorpay webhook strictly returns 410 Gone
            wh_req, wh_sig = self._build_webhook_request(
                "evt_pg_wh_001", "BK_PG_1", "order_pg_1", "pay_pg_001", 700000
            )
            with self.assertRaises(HTTPException) as cm_pg_410:
                await razorpay_webhook(request=wh_req, x_razorpay_signature=wh_sig)
            self.assertEqual(cm_pg_410.exception.status_code, 410)

            # 1b. Execute PayPur callback settlement under PostgreSQL dialect (emits SELECT ... FOR UPDATE, zero runtime DDL)
            from backend.app.api.endpoints import paypur as paypur_mod
            from backend.app.api.endpoints.paypur import _process_paypur_settlement

            pg_cb = self._build_paypur_callback("evt_pg_pp_001", "pp_ord_pg_1", "pp_txn_pg_001", 7000)
            with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "pp_txn_pg_001", "order_id": "pp_ord_pg_1", "amount": "7000.00"}):
                wh_res = _process_paypur_settlement(pg_cb)
            self.assertEqual(wh_res["status"], "SUCCESS")
            self.assertEqual(wh_res["booking_status"], "CONFIRMED")

            # 2. Execute atomic global rate limiter under PostgreSQL dialect
            pg_rl = DatabaseRateLimiter(namespace="pg_chat", limit_per_minute=2, window_seconds=60, fail_closed=True)
            self.assertEqual(pg_rl.check_and_increment("pg_alice"), (True, False))
            self.assertEqual(pg_rl.check_and_increment("pg_alice"), (True, False))
            self.assertEqual(pg_rl.check_and_increment("pg_alice"), (False, False))

            # Verify ZERO runtime DDL executed on PostgreSQL during request handling
            ddl_stmts = [
                s for s in sql_log
                if any(kw in s.upper() for kw in ("CREATE TABLE", "ALTER TABLE", "CREATE INDEX", "DROP TABLE"))
            ]
            self.assertEqual(ddl_stmts, [], f"Unexpected runtime DDL on PostgreSQL: {ddl_stmts}")

            # Verify PostgreSQL row-level FOR UPDATE locking WAS emitted
            for_update_stmts = [s for s in sql_log if "FOR UPDATE" in s.upper()]
            self.assertGreaterEqual(len(for_update_stmts), 2, "Expected SELECT ... FOR UPDATE on PostgreSQL")

            # Verify atomic ON CONFLICT ... DO UPDATE ... RETURNING was emitted for rate limiting
            upsert_stmts = [
                s for s in sql_log
                if "INSERT INTO REQUEST_WINDOWS" in s.upper()
                and "ON CONFLICT" in s.upper()
                and "RETURNING" in s.upper()
            ]
            self.assertGreaterEqual(len(upsert_stmts), 3, "Expected atomic request_windows upsert on PostgreSQL")
        finally:
            set_postgres_connection_factory_for_testing(None)
            settings.DATABASE_URL = orig_url
            pg_backing.close()


if __name__ == "__main__":
    unittest.main()
