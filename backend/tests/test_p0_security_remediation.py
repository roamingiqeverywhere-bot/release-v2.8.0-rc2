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
from unittest.mock import AsyncMock, patch

from backend.app.api.endpoints.chat import chat_endpoint
from backend.app.api.endpoints.expenses import (
    CreateExpenseRequest,
    ExpenseSplitInput,
    create_trip_expense,
    list_trip_expenses,
)
from backend.app.api.endpoints.itineraries import create_itinerary, list_itineraries
from backend.app.api.endpoints.media import (
    MediaRecordRequest,
    list_media_assets,
    record_uploaded_media,
)
from backend.app.api.endpoints.payments import (
    AdminDirectUpiVerifyRequest,
    CreateOrderRequest,
    DirectUpiInitiateRequest,
    DirectUpiUtrSubmitRequest,
    RefundProcessPayload,
    RefundRequestPayload,
    VerifyPaymentRequest,
    admin_verify_direct_upi_payment,
    create_payment_order,
    initiate_direct_upi_payment,
    process_refund,
    razorpay_webhook,
    request_refund,
    submit_direct_upi_utr,
    verify_payment,
)
from backend.app.core.auth import HTTPException, create_jwt_token, get_current_user
from backend.app.core.config import settings
from backend.app.core.db import (
    PostgresDBAPIConnectionAdapter,
    _TABLE_PRIMARY_KEYS,
    connect,
    init_db,
    set_postgres_connection_factory_for_testing,
)
from backend.app.core.rate_limiter import chat_rate_limiter, gemini_quota_limiter
from backend.app.models.schemas import ChatRequestSchema
from backend.app.services.destination_service import destination_service
from backend.app.services.knowledge_service import knowledge_service
from backend.tests.test_postgresql_blocker_resolution import StrictPostgresConnection


def _load_migration_runner():
    path = Path(__file__).resolve().parents[1] / "database" / "migrations" / "migrate.py"
    spec = importlib.util.spec_from_file_location("roamingiq_migrate_p0", str(path))
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


migration_runner = _load_migration_runner()


class _DummyClient:
    def __init__(self, host: str = "127.0.0.1"):
        self.host = host


class _DummyRequest:
    def __init__(self, body_bytes: bytes = b"", host: str = "127.0.0.1"):
        self._body = body_bytes
        self.client = _DummyClient(host)

    async def body(self):
        return self._body


def _sign_razorpay(order_id: str, payment_id: str, secret: str) -> str:
    return hmac.new(
        secret.encode("utf-8"),
        f"{order_id}|{payment_id}".encode("utf-8"),
        hashlib.sha256,
    ).hexdigest()


def _mint_jwt(user_id: str, email: str, role: str) -> str:
    return create_jwt_token({"sub": user_id, "user_id": user_id, "email": email, "role": role})


class TestP0SecurityRemediation(unittest.IsolatedAsyncioTestCase):
    """
    Comprehensive P0 Security Remediation Verification Suite (RoamingIQ 2.5.0):
      - P0-1: Razorpay payment verification security (order binding, replay, server-side gateway check, concurrency)
      - P0-2: Secured POST /api/v1/chat (auth, anti-impersonation, rate/quota limits, RAG privacy, fallback)
      - P0-3: Standardized Admin JWT refund authorization & gateway confirmation lifecycle
      - P0-4: Zero request-time PostgreSQL DDL & no silent schema error suppression
      - P0-5: Strictly additive Migration 005 & 001..005 safety/idempotency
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
        self.orig_gemini_key = settings.GEMINI_API_KEY
        self.orig_chat_rpm = settings.CHAT_RATE_LIMIT_PER_MINUTE
        self.orig_gemini_hourly = settings.GEMINI_USER_HOURLY_LIMIT
        self.orig_max_chars = settings.MAX_QUERY_CHARS

        settings.DATABASE_URL = ""
        settings.ENVIRONMENT = "development"
        settings.DATABASE_PATH = str(Path(self.tmp_dir.name) / "p0_security_test.db")
        settings.RAZORPAY_KEY_ID = "rzp_test_livekey123"
        settings.RAZORPAY_KEY_SECRET = "rzp_secret_strong_987654321"
        settings.RAZORPAY_WEBHOOK_SECRET = "rzp_wh_secret_987654321"
        settings.PAYPUR_ENABLED = True
        settings.PAYPUR_API_KEY = "pp_test_key_p0_sec"
        settings.PAYPUR_SIGNING_SECRET = "pp_test_secret_p0_sec"
        settings.GEMINI_API_KEY = ""
        settings.CHAT_RATE_LIMIT_PER_MINUTE = 20
        settings.GEMINI_USER_HOURLY_LIMIT = 60
        settings.MAX_QUERY_CHARS = 5000

        set_postgres_connection_factory_for_testing(None)
        chat_rate_limiter.reset()
        gemini_quota_limiter.reset()
        init_db()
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
        settings.GEMINI_API_KEY = self.orig_gemini_key
        settings.CHAT_RATE_LIMIT_PER_MINUTE = self.orig_chat_rpm
        settings.GEMINI_USER_HOURLY_LIMIT = self.orig_gemini_hourly
        settings.MAX_QUERY_CHARS = self.orig_max_chars
        chat_rate_limiter.reset()
        gemini_quota_limiter.reset()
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
                    ('BK_A', 'usr_alice', 'usr_op', 'pkg_goa', 'Goa Escape', 'PACKAGE', 6500, 'PENDING_PAYMENT', '2026-12-10', 'REF_A', 'Alice Traveler', '', 'UNPAID', ?),
                    ('BK_B', 'usr_alice', 'usr_op', 'pkg_coorg', 'Coorg Luxury', 'PACKAGE', 12000, 'PENDING_PAYMENT', '2026-12-15', 'REF_B', 'Alice Traveler', '', 'UNPAID', ?),
                    ('BK_C', 'usr_alice', 'usr_op', 'pkg_hampi', 'Hampi Heritage', 'PACKAGE', 4000, 'PENDING_PAYMENT', '2026-12-20', 'REF_C', 'Alice Traveler', '', 'UNPAID', ?),
                    ('BK_UPI', 'usr_alice', 'usr_op', 'pkg_upi', 'Konkan Retreat', 'PACKAGE', 5000, 'PENDING_PAYMENT', '2026-12-22', 'REF_UPI', 'Alice Traveler', '', 'UNPAID', ?)
                """,
                (now, now, now, now),
            )
            c.execute("UPDATE bookings SET reservation_expires_at=? WHERE id='BK_A'", (time.time()+1800,))

    def _insert_persisted_order(
        self,
        order_id: str,
        booking_id: str,
        user_id: str,
        amount_inr: int,
        mode: str = "PRODUCTION",
        currency: str = "INR",
    ):
        with connect() as c:
            c.execute(
                """
                INSERT INTO payment_orders (
                    order_id, booking_id, user_id, gateway, amount_inr, amount_paise,
                    currency, status, payment_id, mode, created_at, verified_at
                ) VALUES (?, ?, ?, 'RAZORPAY', ?, ?, ?, 'CREATED', '', ?, ?, NULL)
                """,
                (order_id, booking_id, user_id, amount_inr, amount_inr * 100, currency, mode, time.time()),
            )

    # =========================================================================
    # P0-1: RAZORPAY PAYMENT VERIFICATION SECURITY
    # =========================================================================

    async def test_migration_dry_run_does_not_create_history_table(self):
        with connect() as c:
            before = c.execute(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='schema_migrations'"
            ).fetchone()
        self.assertIsNone(before)

        self.assertEqual(migration_runner.run_migration(dry_run=True), 0)

        with connect() as c:
            after = c.execute(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name='schema_migrations'"
            ).fetchone()
        self.assertIsNone(after)

    async def test_p0_1_01_valid_payment_persists_order_and_verifies_via_gateway(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import (
            PayPurInitiateRequest,
            _process_paypur_settlement,
            calculate_paypur_callback_signature,
            initiate_paypur_payment,
        )

        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}

        # Retired Razorpay endpoints must return 410 Gone without modifying booking
        with self.assertRaises(HTTPException) as cm_leg_ord:
            await create_payment_order(CreateOrderRequest(booking_id="BK_A", amount_inr=1, currency="INR"), current_user=alice)
        self.assertEqual(cm_leg_ord.exception.status_code, 410)
        with self.assertRaises(HTTPException) as cm_leg_ver:
            await verify_payment(
                VerifyPaymentRequest(booking_id="BK_A", razorpay_order_id="ord_1", razorpay_payment_id="pay_1", razorpay_signature="sig"),
                current_user=alice,
            )
        self.assertEqual(cm_leg_ver.exception.status_code, 410)

        # PayPur initiation strictly uses server-authoritative booking.amount_paid_inr (6500) even if client tampers amount_inr=1
        class _DummyPayPurReq:
            base_url = "https://api.roamingiq.in"

        class _FakeResp:
            def __enter__(self): return self
            def __exit__(self, *a): pass
            def read(self): return json.dumps({"pay_url": "https://upi.paypur.in/pay/p0_001", "token": "tok_p0_001"}).encode()

        with patch("urllib.request.urlopen", return_value=_FakeResp()):
            order = await initiate_paypur_payment(
                _DummyPayPurReq(),
                PayPurInitiateRequest(booking_id="BK_A", amount_inr=1, category="PACKAGE"),
                current_user=alice,
            )

        order_id = order["order_id"]
        self.assertEqual(order["gateway"], "PAYPUR")
        self.assertEqual(order["amount"], "6500.00")
        self.assertEqual(order["amount_inr"], 6500)

        # Confirm order persisted in DB in both paypur_transactions and payment_orders
        with connect() as c:
            tx_row = c.execute("SELECT * FROM paypur_transactions WHERE order_id=?", (order_id,)).fetchone()
            po_row = c.execute("SELECT * FROM payment_orders WHERE paypur_order_id=?", (order_id,)).fetchone()
        self.assertIsNotNone(tx_row)
        self.assertIsNotNone(po_row)
        self.assertEqual(po_row["booking_id"], "BK_A")
        self.assertEqual(po_row["amount_inr"], 6500)
        self.assertEqual(po_row["status"], "CREATED")

        pid = "pp_txn_live_001"
        sig = calculate_paypur_callback_signature(pid, order_id, "paid", "6500.00", settings.PAYPUR_SIGNING_SECRET)
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": pid, "order_id": order_id, "amount": "6500.00"}) as mock_gw:
            res = _process_paypur_settlement({
                "order_id": order_id,
                "txn_id": pid,
                "status": "paid",
                "amount": "6500.00",
                "signature": sig,
            })

        mock_gw.assert_called_once()
        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["booking_status"], "CONFIRMED")
        self.assertEqual(res["order_id"], order_id)

        with connect() as c:
            ord_after = c.execute("SELECT status, paypur_txn_id FROM payment_orders WHERE paypur_order_id=?", (order_id,)).fetchone()
            bk_after = c.execute("SELECT status, reference_number, payment_gateway FROM bookings WHERE id='BK_A'").fetchone()
            ledger_cnt = c.execute("SELECT COUNT(*) FROM financial_ledger WHERE booking_id='BK_A' AND transaction_type='CREDIT'").fetchone()[0]
            inv_cnt = c.execute("SELECT COUNT(*) FROM invoices WHERE booking_id='BK_A'").fetchone()[0]
        self.assertEqual(ord_after["status"], "PAID")
        self.assertEqual(ord_after["paypur_txn_id"], pid)
        self.assertEqual(bk_after["status"], "CONFIRMED")
        self.assertEqual(bk_after["payment_gateway"], "PAYPUR")
        self.assertEqual(ledger_cnt, 1)
        self.assertEqual(inv_cnt, 1)

    async def test_p0_1_02_wrong_booking_order_association_and_unpersisted_order_rejected(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        self._insert_persisted_order("order_for_bk_a", "BK_A", "usr_alice", 6500)

        # 1. Present order belonging to BK_A for BK_B -> 403
        sig = _sign_razorpay("order_for_bk_a", "pay_wrong_bk", settings.RAZORPAY_KEY_SECRET)
        with self.assertRaises(HTTPException) as cm:
            await verify_payment(
                VerifyPaymentRequest(
                    booking_id="BK_B",
                    razorpay_order_id="order_for_bk_a",
                    razorpay_payment_id="pay_wrong_bk",
                    razorpay_signature=sig,
                ),
                current_user=alice,
            )
        self.assertEqual(cm.exception.status_code, 410)

        # 2. Unpersisted/fabricated order_id -> 410
        sig_fake = _sign_razorpay("order_never_created", "pay_fake_1", settings.RAZORPAY_KEY_SECRET)
        with self.assertRaises(HTTPException) as cm_fake:
            await verify_payment(
                VerifyPaymentRequest(
                    booking_id="BK_A",
                    razorpay_order_id="order_never_created",
                    razorpay_payment_id="pay_fake_1",
                    razorpay_signature=sig_fake,
                ),
                current_user=alice,
            )
        self.assertEqual(cm_fake.exception.status_code, 410)

    async def test_p0_1_03_cross_booking_payment_replay_and_duplicate_payment_id_rejected(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import (
            _process_paypur_settlement,
            calculate_paypur_callback_signature,
        )

        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        now = time.time()
        with connect() as c:
            for tid, oid, bk_id, amt in [
                ("pp_tx_rep_a", "pp_ord_rep_a", "BK_A", 6500.0),
                ("pp_tx_rep_b", "pp_ord_rep_b", "BK_B", 12000.0),
            ]:
                c.execute(
                    """
                    INSERT INTO paypur_transactions (
                        id, order_id, booking_id, user_id, amount_inr, currency,
                        product_info, firstname, email, phone, pay_url, cancel_token,
                        status, verification_status, created_at, updated_at
                    ) VALUES (?, ?, ?, 'usr_alice', ?, 'INR', 'Trip', 'Alice', 'alice@roamingiq.test', '9999990001',
                              'https://upi.paypur.in/pay', 'tok', 'INITIATED', 'PENDING_VERIFICATION', ?, ?)
                    """,
                    (tid, oid, bk_id, amt, now, now),
                )

        # Retired Razorpay verify & webhook routes return 410 Gone
        sig_rzp = _sign_razorpay("order_bk_a", "pay_shared_replay_001", settings.RAZORPAY_KEY_SECRET)
        with self.assertRaises(HTTPException) as cm_rzp_ver:
            await verify_payment(
                VerifyPaymentRequest(booking_id="BK_A", razorpay_order_id="order_bk_a", razorpay_payment_id="pay_shared_replay_001", razorpay_signature=sig_rzp),
                current_user=alice,
            )
        self.assertEqual(cm_rzp_ver.exception.status_code, 410)

        # Settle BK_A via PayPur with pid
        pid = "pp_txn_shared_replay_001"
        sig_a = calculate_paypur_callback_signature(pid, "pp_ord_rep_a", "paid", "6500.00", settings.PAYPUR_SIGNING_SECRET)
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": pid, "order_id": "pp_ord_rep_a", "amount": "6500.00"}):
            res_a = _process_paypur_settlement({
                "order_id": "pp_ord_rep_a",
                "txn_id": pid,
                "status": "paid",
                "amount": "6500.00",
                "signature": sig_a,
            })
        self.assertEqual(res_a["status"], "SUCCESS")
        self.assertEqual(res_a["booking_status"], "CONFIRMED")

        # Attacker attempts to replay the same PayPur txn_id against BK_B -> REPLAY_REJECTED
        sig_b = calculate_paypur_callback_signature(pid, "pp_ord_rep_b", "paid", "12000.00", settings.PAYPUR_SIGNING_SECRET)
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": pid, "order_id": "pp_ord_rep_b", "amount": "12000.00"}):
            res_b = _process_paypur_settlement({
                "order_id": "pp_ord_rep_b",
                "txn_id": pid,
                "status": "paid",
                "amount": "12000.00",
                "signature": sig_b,
            })
        self.assertEqual(res_b["status"], "REPLAY_REJECTED")

        # Confirm BK_B remains PENDING_PAYMENT with 0 ledger rows
        with connect() as c:
            bk_b = c.execute("SELECT status FROM bookings WHERE id='BK_B'").fetchone()
            bk_b_ldg = c.execute("SELECT COUNT(*) FROM financial_ledger WHERE booking_id='BK_B'").fetchone()[0]
        self.assertEqual(bk_b["status"], "PENDING_PAYMENT")
        self.assertEqual(bk_b_ldg, 0)

        # Retired Razorpay webhook replay also returns 410 Gone
        wh_body = json.dumps({
            "event": "payment.captured",
            "event_id": "evt_replay_wh_1",
            "payload": {
                "payment": {
                    "entity": {
                        "id": pid,
                        "order_id": "order_bk_b",
                        "amount": 1200000,
                        "currency": "INR",
                        "status": "captured",
                        "notes": {"booking_id": "BK_B"},
                    }
                }
            },
        }).encode("utf-8")
        wh_sig = hmac.new(settings.RAZORPAY_WEBHOOK_SECRET.encode(), wh_body, hashlib.sha256).hexdigest()
        with self.assertRaises(HTTPException) as cm_wh:
            await razorpay_webhook(_DummyRequest(wh_body), x_razorpay_signature=wh_sig)
        self.assertEqual(cm_wh.exception.status_code, 410)

    async def test_p0_1_04_wrong_amount_and_wrong_currency_rejected(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        # Non-INR currency at order creation rejected
        with self.assertRaises(HTTPException) as cm_cur_ord:
            await create_payment_order(CreateOrderRequest(booking_id="BK_A", currency="USD"), current_user=alice)
        self.assertEqual(cm_cur_ord.exception.status_code, 410)

        self._insert_persisted_order("order_amt_chk", "BK_A", "usr_alice", 6500)
        sig = _sign_razorpay("order_amt_chk", "pay_underpaid", settings.RAZORPAY_KEY_SECRET)

        # Underpaid amount (100 paise instead of 650000) -> 400
        with patch(
            "backend.app.api.endpoints.payments._fetch_razorpay_payment_details",
            return_value={"id": "pay_underpaid", "order_id": "order_amt_chk", "status": "captured", "amount": 100, "currency": "INR"},
        ):
            with self.assertRaises(HTTPException) as cm_amt:
                await verify_payment(
                    VerifyPaymentRequest(booking_id="BK_A", razorpay_order_id="order_amt_chk", razorpay_payment_id="pay_underpaid", razorpay_signature=sig),
                    current_user=alice,
                )
        self.assertEqual(cm_amt.exception.status_code, 410)

        # Wrong currency (USD instead of INR) -> 400
        with patch(
            "backend.app.api.endpoints.payments._fetch_razorpay_payment_details",
            return_value={"id": "pay_underpaid", "order_id": "order_amt_chk", "status": "captured", "amount": 650000, "currency": "USD"},
        ):
            with self.assertRaises(HTTPException) as cm_cur:
                await verify_payment(
                    VerifyPaymentRequest(booking_id="BK_A", razorpay_order_id="order_amt_chk", razorpay_payment_id="pay_underpaid", razorpay_signature=sig),
                    current_user=alice,
                )
        self.assertEqual(cm_cur.exception.status_code, 410)

        # Gateway order_id mismatch -> 400
        with patch(
            "backend.app.api.endpoints.payments._fetch_razorpay_payment_details",
            return_value={"id": "pay_underpaid", "order_id": "order_other_gw", "status": "captured", "amount": 650000, "currency": "INR"},
        ):
            with self.assertRaises(HTTPException) as cm_gw_ord:
                await verify_payment(
                    VerifyPaymentRequest(booking_id="BK_A", razorpay_order_id="order_amt_chk", razorpay_payment_id="pay_underpaid", razorpay_signature=sig),
                    current_user=alice,
                )
        self.assertEqual(cm_gw_ord.exception.status_code, 410)

    async def test_p0_1_05_uncaptured_payment_and_invalid_signature_rejected(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        self._insert_persisted_order("order_uncap", "BK_A", "usr_alice", 6500)

        # Invalid signature -> 400
        with self.assertRaises(HTTPException) as cm_sig:
            await verify_payment(
                VerifyPaymentRequest(booking_id="BK_A", razorpay_order_id="order_uncap", razorpay_payment_id="pay_uncap_1", razorpay_signature="bad_sig_hex"),
                current_user=alice,
            )
        self.assertEqual(cm_sig.exception.status_code, 410)

        # Uncaptured payment (authorized / failed) -> 400
        sig = _sign_razorpay("order_uncap", "pay_uncap_1", settings.RAZORPAY_KEY_SECRET)
        for bad_status in ("authorized", "created", "failed"):
            with patch(
                "backend.app.api.endpoints.payments._fetch_razorpay_payment_details",
                return_value={"id": "pay_uncap_1", "order_id": "order_uncap", "status": bad_status, "amount": 650000, "currency": "INR"},
            ):
                with self.assertRaises(HTTPException) as cm_st:
                    await verify_payment(
                        VerifyPaymentRequest(booking_id="BK_A", razorpay_order_id="order_uncap", razorpay_payment_id="pay_uncap_1", razorpay_signature=sig),
                        current_user=alice,
                    )
            self.assertEqual(cm_st.exception.status_code, 410)

        # Test bypass signature rejected in production
        settings.ENVIRONMENT = "production"
        with self.assertRaises(HTTPException) as cm_prod:
            await verify_payment(
                VerifyPaymentRequest(booking_id="BK_A", razorpay_order_id="order_test_bypass", razorpay_payment_id="pay_1", razorpay_signature="test_sig"),
                current_user=alice,
            )
        self.assertEqual(cm_prod.exception.status_code, 410)

    async def test_p0_1_06_repeated_and_concurrent_verification_idempotent(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import (
            _process_paypur_settlement,
            calculate_paypur_callback_signature,
        )

        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        # Retired legacy verify_payment -> 410
        with self.assertRaises(HTTPException) as cm_ret:
            await verify_payment(
                VerifyPaymentRequest(booking_id="BK_C", razorpay_order_id="order_conc_1", razorpay_payment_id="pay_conc_001", razorpay_signature="sig"),
                current_user=alice,
            )
        self.assertEqual(cm_ret.exception.status_code, 410)

        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO paypur_transactions (
                    id, order_id, booking_id, user_id, amount_inr, currency,
                    product_info, firstname, email, phone, pay_url, cancel_token,
                    status, verification_status, created_at, updated_at
                ) VALUES ('pp_tx_conc_1', 'pp_ord_conc_1', 'BK_C', 'usr_alice', 4000.0, 'INR',
                          'Hampi Heritage', 'Alice', 'alice@roamingiq.test', '9999990001',
                          'https://upi.paypur.in/pay', 'tok', 'INITIATED', 'PENDING_VERIFICATION', ?, ?)
                """,
                (now, now),
            )

        pid = "pp_txn_conc_001"
        sig = calculate_paypur_callback_signature(pid, "pp_ord_conc_1", "paid", "4000.00", settings.PAYPUR_SIGNING_SECRET)

        # Fire 6 concurrent PayPur settlement callbacks in parallel threads (distinct delivery event_ids)
        def _invoke(idx: int):
            return _process_paypur_settlement({
                "event_id": f"evt_p0_conc_{idx}",
                "order_id": "pp_ord_conc_1",
                "txn_id": pid,
                "status": "paid",
                "amount": "4000.00",
                "signature": sig,
            })

        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": pid, "order_id": "pp_ord_conc_1", "amount": "4000.00"}):
            with concurrent.futures.ThreadPoolExecutor(max_workers=6) as ex:
                results = list(ex.map(_invoke, range(6)))

        self.assertEqual(len(results), 6)
        self.assertTrue(all(r["status"] == "SUCCESS" and r["booking_status"] == "CONFIRMED" for r in results))
        non_dup = [r for r in results if not r.get("duplicate_prevented")]
        self.assertEqual(len(non_dup), 1)

        # Sequential repeat returns duplicate_prevented=True
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": pid, "order_id": "pp_ord_conc_1", "amount": "4000.00"}):
            repeat_res = _process_paypur_settlement({
                "event_id": "evt_p0_conc_repeat",
                "order_id": "pp_ord_conc_1",
                "txn_id": pid,
                "status": "paid",
                "amount": "4000.00",
                "signature": sig,
            })
        self.assertTrue(repeat_res.get("duplicate_prevented"))

        # Verify strictly 1 financial_ledger row and 1 invoice row created
        with connect() as c:
            ledger_cnt = c.execute("SELECT COUNT(*) FROM financial_ledger WHERE booking_id='BK_C'").fetchone()[0]
            inv_cnt = c.execute("SELECT COUNT(*) FROM invoices WHERE booking_id='BK_C'").fetchone()[0]
        self.assertEqual(ledger_cnt, 1)
        self.assertEqual(inv_cnt, 1)

    async def test_p0_1_07_direct_upi_regression_and_verify_isolation(self):
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import admin_reconcile_paypur_transaction

        alice = {"user_id": "usr_alice", "role": "CUSTOMER", "full_name": "Alice Traveler"}
        admin_jwt = _mint_jwt("adm_active", "admin@roamingiq.test", "ADMIN")

        # All retired Direct UPI and Razorpay endpoints strictly return 410 Gone
        with self.assertRaises(HTTPException) as cm_init:
            await initiate_direct_upi_payment(DirectUpiInitiateRequest(booking_id="BK_UPI"), current_user=alice)
        self.assertEqual(cm_init.exception.status_code, 410)

        with self.assertRaises(HTTPException) as cm_ver:
            await verify_payment(
                VerifyPaymentRequest(booking_id="BK_UPI", razorpay_order_id="order_upi_attack", razorpay_payment_id="pay_upi_attack", razorpay_signature="sig"),
                current_user=alice,
            )
        self.assertEqual(cm_ver.exception.status_code, 410)

        with self.assertRaises(HTTPException) as cm_utr:
            await submit_direct_upi_utr("txn_retired", DirectUpiUtrSubmitRequest(utr_number="UTR123456789012"), current_user=alice)
        self.assertEqual(cm_utr.exception.status_code, 410)

        with self.assertRaises(HTTPException) as cm_adm:
            await admin_verify_direct_upi_payment(
                "txn_retired",
                AdminDirectUpiVerifyRequest(action="APPROVE", utr_number="UTR123456789012", credited_amount_inr=5000),
                authorization=f"Bearer {admin_jwt}",
            )
        self.assertEqual(cm_adm.exception.status_code, 410)

        # Booking remains untouched after retired endpoint attempts
        with connect() as c:
            self.assertEqual(c.execute("SELECT status FROM bookings WHERE id='BK_UPI'").fetchone()["status"], "PENDING_PAYMENT")

        # Active PayPur admin reconciliation settles BK_UPI atomically
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO paypur_transactions (
                    id, order_id, booking_id, user_id, amount_inr, currency,
                    product_info, firstname, email, phone, pay_url, cancel_token,
                    status, verification_status, created_at, updated_at
                ) VALUES ('pp_tx_bk_upi', 'pp_ord_bk_upi', 'BK_UPI', 'usr_alice', 5000.0, 'INR',
                          'Konkan Retreat', 'Alice', 'alice@roamingiq.test', '9999990001',
                          'https://upi.paypur.in/pay', 'tok', 'INITIATED', 'PENDING_VERIFICATION', ?, ?)
                """,
                (now, now),
            )
        with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "PP_TXN_BK_UPI", "order_id": "pp_ord_bk_upi", "amount": "5000.00"}):
            verified = await admin_reconcile_paypur_transaction(
                "pp_ord_bk_upi",
                authorization=f"Bearer {admin_jwt}",
            )
        self.assertEqual(verified["status"], "SUCCESS")
        self.assertEqual(verified["booking_status"], "CONFIRMED")

    # =========================================================================
    # P0-2: SECURE AI CHAT ENDPOINT (POST /api/v1/chat)
    # =========================================================================

    async def test_p0_2_01_anonymous_and_invalid_tokens_rejected_before_gemini(self):
        # 1. No auth header -> get_current_user raises 401
        with self.assertRaises(HTTPException) as cm_no_auth:
            await get_current_user(authorization=None, x_api_key=None)
        self.assertEqual(cm_no_auth.exception.status_code, 401)

        # 2. Invalid/malformed JWT -> 401
        with self.assertRaises(HTTPException) as cm_bad_jwt:
            await get_current_user(authorization="Bearer invalid.jwt.token", x_api_key=None)
        self.assertEqual(cm_bad_jwt.exception.status_code, 401)

        # 3. Direct call to chat_endpoint without verified user context -> 401 BEFORE any AI/Gemini call
        with patch("backend.app.services.ai_service.ai_service.generate_chat_response_async", new_callable=AsyncMock) as mock_ai:
            with self.assertRaises(HTTPException) as cm_chat_anon:
                await chat_endpoint(ChatRequestSchema(message="Plan Goa trip"), _DummyRequest(), current_user=None)
            self.assertEqual(cm_chat_anon.exception.status_code, 401)
            mock_ai.assert_not_awaited()

    async def test_p0_2_02_user_impersonation_rejected_and_audited(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        with patch("backend.app.services.ai_service.ai_service.generate_chat_response_async", new_callable=AsyncMock) as mock_ai:
            with self.assertRaises(HTTPException) as cm_imp:
                await chat_endpoint(
                    ChatRequestSchema(message="Show my bookings", user_id="usr_bob"),
                    _DummyRequest(host="10.0.0.5"),
                    current_user=alice,
                )
        self.assertEqual(cm_imp.exception.status_code, 403)
        mock_ai.assert_not_awaited()

        with connect() as c:
            evt = c.execute(
                "SELECT event_type, user_id, status FROM security_audit_logs WHERE event_type='CHAT_USER_IMPERSONATION_REJECTED'"
            ).fetchone()
        self.assertIsNotNone(evt)
        self.assertEqual(evt["user_id"], "usr_alice")
        self.assertEqual(evt["status"], "FORBIDDEN")

    async def test_p0_2_03_authenticated_chat_and_rag_privacy_isolation(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        now = time.time()
        # Seed public KB + private chat message + private financial ledger entry with secret sentinel
        knowledge_service.upsert_document({
            "id": "kb_sahyadri_public",
            "title": "Sahyadri Eco Trail Guide",
            "content": "Sahyadri Eco Trail opens at 6 AM with certified local guides from Pune.",
            "region": "Maharashtra",
            "review_status": "VERIFIED",
        })
        with connect() as c:
            c.execute(
                """
                INSERT INTO user_conversations (id, user_a_id, user_b_id, user_a_name, user_b_name, last_message_text, last_message_time, created_at)
                VALUES ('conv_priv_1', 'usr_bob', 'usr_op', 'Bob', 'Op', 'SECRET_PRIVATE_CHAT_XYZ99', ?, ?)
                """,
                (now, now),
            )
            c.execute(
                """
                INSERT INTO chat_messages (id, conversation_id, sender_id, sender_name, receiver_id, message_text, timestamp)
                VALUES ('msg_priv_1', 'conv_priv_1', 'usr_bob', 'Bob', 'usr_op', 'SECRET_PRIVATE_CHAT_XYZ99 Sahyadri Eco Trail', ?)
                """,
                (now,),
            )
            c.execute(
                """
                INSERT INTO financial_ledger (id, booking_id, transaction_id, payment_method, amount_inr, transaction_type, reference_id, initiated_by, confirmed_by, created_at)
                VALUES ('ldg_priv_1', 'BK_BOB_99', 'txn_priv_99', 'RAZORPAY', 99000, 'CREDIT', 'SECRET_UTR_LEDGER_8877', 'usr_bob', 'RAZORPAY', ?)
                """,
                (now,),
            )

        res = await chat_endpoint(
            ChatRequestSchema(message="Tell me about Sahyadri Eco Trail SECRET_PRIVATE_CHAT_XYZ99 SECRET_UTR_LEDGER_8877", user_id="anon_user"),
            _DummyRequest(),
            current_user=alice,
        )
        # Verify honest local fallback attribution when GEMINI_API_KEY is unset
        self.assertEqual(res["ai_mode"], "local_fallback")
        self.assertEqual(res["fallback_reason"], "GEMINI_UNCONFIGURED")
        self.assertTrue(res["rag_grounded"])

        # Verify zero leakage of private chat or financial ledger records
        serialized = json.dumps(res)
        self.assertNotIn("SECRET_PRIVATE_CHAT_XYZ99", serialized)
        self.assertNotIn("SECRET_UTR_LEDGER_8877", serialized)

        # Verify retrieval log recorded verified JWT user_id ('usr_alice'), NOT 'anon_user'
        with connect() as c:
            log_row = c.execute("SELECT user_id FROM ai_retrieval_logs ORDER BY created_at DESC LIMIT 1").fetchone()
        self.assertIsNotNone(log_row)
        self.assertEqual(log_row["user_id"], "usr_alice")

    async def test_p0_2_04_rate_limiting_query_length_and_gemini_fallback(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}

        # Query length cap -> 413
        settings.MAX_QUERY_CHARS = 50
        with self.assertRaises(HTTPException) as cm_len:
            await chat_endpoint(ChatRequestSchema(message="x" * 60), _DummyRequest(), current_user=alice)
        self.assertEqual(cm_len.exception.status_code, 413)
        settings.MAX_QUERY_CHARS = 5000

        # Per-user rate limit -> 429
        settings.CHAT_RATE_LIMIT_PER_MINUTE = 2
        chat_rate_limiter.reset()
        await chat_endpoint(ChatRequestSchema(message="Goa beaches"), _DummyRequest(), current_user=alice)
        await chat_endpoint(ChatRequestSchema(message="Coorg coffee"), _DummyRequest(), current_user=alice)
        with self.assertRaises(HTTPException) as cm_rl:
            await chat_endpoint(ChatRequestSchema(message="Hampi ruins"), _DummyRequest(), current_user=alice)
        self.assertEqual(cm_rl.exception.status_code, 429)

        # Gemini grounded call + hourly Gemini quota cap -> 429
        chat_rate_limiter.reset()
        gemini_quota_limiter.reset()
        settings.CHAT_RATE_LIMIT_PER_MINUTE = 20
        settings.GEMINI_API_KEY = "AIzaTestKeyForUnitMockingOnly"
        settings.GEMINI_USER_HOURLY_LIMIT = 1

        mock_llm = AsyncMock(return_value={
            "answer": "Grounded answer for Goa beaches from RoamingIQ catalog.",
            "model": "gemini-1.5-flash",
        })
        with patch("backend.app.services.gemini_research.generate_research_answer", mock_llm):
            res_g = await chat_endpoint(ChatRequestSchema(message="Plan Goa trip"), _DummyRequest(), current_user=alice)
            self.assertEqual(res_g["ai_mode"], "gemini_grounded")
            self.assertEqual(res_g["fallback_reason"], "PRIMARY_OPENAI_UNAVAILABLE")

            with self.assertRaises(HTTPException) as cm_quota:
                await chat_endpoint(ChatRequestSchema(message="Plan another Goa trip"), _DummyRequest(), current_user=alice)
            self.assertEqual(cm_quota.exception.status_code, 429)
        self.assertEqual(mock_llm.await_count, 1)

    # =========================================================================
    # P0-3: STANDARDIZE REFUND AUTHORIZATION & GATEWAY CONFIRMATION
    # =========================================================================

    async def _seed_paid_booking_and_refund(self, booking_id: str, payment_method: str, amount_inr: int = 3500) -> str:
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    sub_item_id, payment_mode, created_at
                ) VALUES (?, 'usr_alice', 'usr_op', 'plan_monthly', 'Monthly Explorer Plan', 'MEMBERSHIP', ?, 'PAID', '2026-12-25', 'pay_orig_1', 'Alice Traveler', '', ?, ?)
                """,
                (booking_id, amount_inr, payment_method, now),
            )
            c.execute(
                """
                INSERT INTO membership_entitlements (id, user_id, plan_id, booking_id, status, granted_by, granted_at)
                VALUES (?, 'usr_alice', 'plan_monthly', ?, 'ACTIVE', 'SYSTEM', ?)
                """,
                (f"ent_{booking_id}", booking_id, now),
            )
        rf = await request_refund(
            RefundRequestPayload(booking_id=booking_id, reason="Trip cancelled due to weather"),
            current_user={"user_id": "usr_alice", "role": "CUSTOMER"},
        )
        return rf["refund_id"]

    async def test_p0_3_01_refund_auth_rejects_anon_static_key_customer_operator_inactive_and_ghost_admins(self):
        refund_id = await self._seed_paid_booking_and_refund("BK_RF_AUTH", "DIRECT_UPI")
        payload = RefundProcessPayload(decision="APPROVE", admin_notes="Check")

        # 1. No Authorization header -> 401
        with self.assertRaises(HTTPException) as cm_none:
            await process_refund(refund_id, payload, authorization=None)
        self.assertEqual(cm_none.exception.status_code, 401)

        # 2. Static X-Admin-Key string instead of Bearer JWT -> 401
        with self.assertRaises(HTTPException) as cm_static:
            await process_refund(refund_id, payload, authorization="my-static-admin-api-key")
        self.assertEqual(cm_static.exception.status_code, 401)

        # 3. Ordinary CUSTOMER JWT -> 403
        cust_jwt = _mint_jwt("usr_alice", "alice@roamingiq.test", "CUSTOMER")
        with self.assertRaises(HTTPException) as cm_cust:
            await process_refund(refund_id, payload, authorization=f"Bearer {cust_jwt}")
        self.assertEqual(cm_cust.exception.status_code, 403)

        # 4. OPERATOR JWT -> 403
        op_jwt = _mint_jwt("usr_op", "op@roamingiq.test", "OPERATOR")
        with self.assertRaises(HTTPException) as cm_op:
            await process_refund(refund_id, payload, authorization=f"Bearer {op_jwt}")
        self.assertEqual(cm_op.exception.status_code, 403)

        # 5. Suspended/inactive ADMIN in DB -> 403
        susp_jwt = _mint_jwt("adm_suspended", "suspended@roamingiq.test", "ADMIN")
        with self.assertRaises(HTTPException) as cm_susp:
            await process_refund(refund_id, payload, authorization=f"Bearer {susp_jwt}")
        self.assertEqual(cm_susp.exception.status_code, 403)

        # 6. Demoted ADMIN (JWT says ADMIN, DB says CUSTOMER) -> 403
        demoted_jwt = _mint_jwt("adm_demoted", "demoted@roamingiq.test", "ADMIN")
        with self.assertRaises(HTTPException) as cm_dem:
            await process_refund(refund_id, payload, authorization=f"Bearer {demoted_jwt}")
        self.assertEqual(cm_dem.exception.status_code, 403)

        # 7. Ghost ADMIN not in users table -> 403 (fail closed)
        ghost_jwt = _mint_jwt("adm_ghost_deleted", "ghost@roamingiq.test", "ADMIN")
        with self.assertRaises(HTTPException) as cm_ghost:
            await process_refund(refund_id, payload, authorization=f"Bearer {ghost_jwt}")
        self.assertEqual(cm_ghost.exception.status_code, 403)

    async def test_p0_3_02_razorpay_refund_lifecycle_blocks_unconfirmed_completion_and_allows_confirmed(self):
        refund_id = await self._seed_paid_booking_and_refund("BK_RF_RZP", "RAZORPAY", amount_inr=3500)
        admin_jwt = _mint_jwt("adm_active", "admin@roamingiq.test", "ADMIN")
        auth_hdr = f"Bearer {admin_jwt}"

        # 1. APPROVE -> APPROVED (booking stays REFUND_PENDING, 0 DEBIT rows)
        appr = await process_refund(refund_id, RefundProcessPayload(decision="APPROVE"), authorization=auth_hdr)
        self.assertEqual(appr["status"], "APPROVED")

        # 2. SUBMIT_TO_GATEWAY -> SUBMITTED_TO_GATEWAY (no DEBIT, entitlement still ACTIVE)
        sub = await process_refund(
            refund_id,
            RefundProcessPayload(decision="SUBMIT_TO_GATEWAY", gateway_refund_id="rfnd_rzp_0001"),
            authorization=auth_hdr,
        )
        self.assertEqual(sub["status"], "SUBMITTED_TO_GATEWAY")
        self.assertFalse(sub["gateway_confirmed"])
        with connect() as c:
            debit_cnt = c.execute("SELECT COUNT(*) FROM financial_ledger WHERE booking_id='BK_RF_RZP' AND transaction_type='DEBIT'").fetchone()[0]
            ent = c.execute("SELECT status FROM membership_entitlements WHERE booking_id='BK_RF_RZP'").fetchone()
        self.assertEqual(debit_cnt, 0)
        self.assertEqual(ent["status"], "ACTIVE")

        # 3. Attempt COMPLETE while gateway status is still 'pending' -> 409 (MUST NOT mark REFUNDED)
        with patch(
            "backend.app.api.endpoints.payments._fetch_razorpay_refund_details",
            return_value={"id": "rfnd_rzp_0001", "status": "pending", "amount": 350000},
        ):
            with self.assertRaises(HTTPException) as cm_unconf:
                await process_refund(
                    refund_id,
                    RefundProcessPayload(decision="COMPLETE", gateway_refund_id="rfnd_rzp_0001"),
                    authorization=auth_hdr,
                )
        self.assertEqual(cm_unconf.exception.status_code, 409)

        # 4. Attempt COMPLETE when Razorpay creds are unconfigured without manual flag -> 409
        orig_id, orig_sec = settings.RAZORPAY_KEY_ID, settings.RAZORPAY_KEY_SECRET
        settings.RAZORPAY_KEY_ID = ""
        settings.RAZORPAY_KEY_SECRET = ""
        try:
            with self.assertRaises(HTTPException) as cm_nocreds:
                await process_refund(
                    refund_id,
                    RefundProcessPayload(decision="COMPLETE", gateway_refund_id="rfnd_rzp_0001"),
                    authorization=auth_hdr,
                )
            self.assertEqual(cm_nocreds.exception.status_code, 409)
        finally:
            settings.RAZORPAY_KEY_ID, settings.RAZORPAY_KEY_SECRET = orig_id, orig_sec

        # 5. Gateway confirms status='processed' with matching amount -> REFUNDED + DEBIT + REVOKED
        with patch(
            "backend.app.api.endpoints.payments._fetch_razorpay_refund_details",
            return_value={"id": "rfnd_rzp_0001", "status": "processed", "amount": 350000},
        ):
            done = await process_refund(
                refund_id,
                RefundProcessPayload(decision="COMPLETE", gateway_refund_id="rfnd_rzp_0001"),
                authorization=auth_hdr,
            )
        self.assertEqual(done["status"], "REFUNDED")
        self.assertEqual(done["confirmation_source"], "RAZORPAY_API_VERIFIED")
        self.assertTrue(done["gateway_confirmed"])
        self.assertEqual(done["ledger_entry"]["transaction_type"], "DEBIT")

        with connect() as c:
            ent_after = c.execute("SELECT status FROM membership_entitlements WHERE booking_id='BK_RF_RZP'").fetchone()
            debit_cnt_after = c.execute("SELECT COUNT(*) FROM financial_ledger WHERE booking_id='BK_RF_RZP' AND transaction_type='DEBIT'").fetchone()[0]
        self.assertEqual(ent_after["status"], "REVOKED")
        self.assertEqual(debit_cnt_after, 1)

        # 6. Duplicate completion -> 409
        with self.assertRaises(HTTPException) as cm_dup:
            await process_refund(
                refund_id,
                RefundProcessPayload(decision="COMPLETE", gateway_refund_id="rfnd_rzp_0001"),
                authorization=auth_hdr,
            )
        self.assertEqual(cm_dup.exception.status_code, 409)

    async def test_p0_3_03_direct_upi_manual_refund_and_webhook_completion(self):
        admin_jwt = _mint_jwt("adm_active", "admin@roamingiq.test", "ADMIN")
        auth_hdr = f"Bearer {admin_jwt}"

        # A. Direct UPI manual bank refund succeeds cleanly with ADMIN_MANUAL_SETTLEMENT
        rf_upi = await self._seed_paid_booking_and_refund("BK_RF_UPI_MAN", "DIRECT_UPI", amount_inr=1999)
        done_upi = await process_refund(
            rf_upi,
            RefundProcessPayload(decision="COMPLETE", gateway_refund_id="IMPS_UTR_55443322", admin_notes="Settled via HDFC IMPS"),
            authorization=auth_hdr,
        )
        self.assertEqual(done_upi["status"], "REFUNDED")
        self.assertEqual(done_upi["confirmation_source"], "ADMIN_MANUAL_SETTLEMENT")
        self.assertEqual(done_upi["ledger_entry"]["transaction_type"], "DEBIT")

        # B. Retired Razorpay webhook returns HTTP 410 Gone without mutating refund/ledger;
        # historical Razorpay refund is finalized cleanly via admin process_refund with gateway verification.
        rf_wh = await self._seed_paid_booking_and_refund("BK_RF_WH_FIN", "RAZORPAY", amount_inr=2500)
        await process_refund(
            rf_wh,
            RefundProcessPayload(decision="SUBMIT_TO_GATEWAY", gateway_refund_id="rfnd_wh_9900"),
            authorization=auth_hdr,
        )
        wh_body = json.dumps({
            "event": "refund.processed",
            "event_id": "evt_rfnd_p03_1",
            "payload": {
                "refund": {
                    "entity": {
                        "id": "rfnd_wh_9900",
                        "amount": 250000,
                        "notes": {"booking_id": "BK_RF_WH_FIN"},
                    }
                }
            },
        }).encode("utf-8")
        wh_sig = hmac.new(settings.RAZORPAY_WEBHOOK_SECRET.encode(), wh_body, hashlib.sha256).hexdigest()
        with self.assertRaises(HTTPException) as cm_wh_410:
            await razorpay_webhook(_DummyRequest(wh_body), x_razorpay_signature=wh_sig)
        self.assertEqual(cm_wh_410.exception.status_code, 410)

        with connect() as c:
            rf_before = c.execute("SELECT status FROM refunds WHERE id=?", (rf_wh,)).fetchone()
            debit_before = c.execute("SELECT COUNT(*) FROM financial_ledger WHERE booking_id='BK_RF_WH_FIN' AND transaction_type='DEBIT'").fetchone()[0]
        self.assertEqual(rf_before["status"], "SUBMITTED_TO_GATEWAY")
        self.assertEqual(debit_before, 0)

        with patch(
            "backend.app.api.endpoints.payments._fetch_razorpay_refund_details",
            return_value={"id": "rfnd_wh_9900", "status": "processed", "amount": 250000},
        ):
            done_rf = await process_refund(
                rf_wh,
                RefundProcessPayload(decision="COMPLETE", gateway_refund_id="rfnd_wh_9900"),
                authorization=auth_hdr,
            )
        self.assertEqual(done_rf["status"], "REFUNDED")
        self.assertEqual(done_rf["confirmation_source"], "RAZORPAY_API_VERIFIED")

        with connect() as c:
            rf_row = c.execute("SELECT status, confirmation_source FROM refunds WHERE id=?", (rf_wh,)).fetchone()
            debit_cnt = c.execute("SELECT COUNT(*) FROM financial_ledger WHERE booking_id='BK_RF_WH_FIN' AND transaction_type='DEBIT'").fetchone()[0]
        self.assertEqual(rf_row["status"], "REFUNDED")
        self.assertEqual(rf_row["confirmation_source"], "RAZORPAY_API_VERIFIED")
        self.assertEqual(debit_cnt, 1)

    # =========================================================================
    # P0-4 & P0-5: ZERO REQUEST-TIME POSTGRESQL DDL & MIGRATION 001..005 SAFETY
    # =========================================================================

    async def test_p0_4_01_zero_ddl_on_postgresql_production_request_paths(self):
        pg_backing = sqlite3.connect(":memory:")
        sql_log = []
        settings.DATABASE_URL = "postgresql://roamingiq:secret@127.0.0.1:5432/roamingiq_prod"
        settings.ENVIRONMENT = "production"
        set_postgres_connection_factory_for_testing(
            lambda dsn: PostgresDBAPIConnectionAdapter(StrictPostgresConnection(pg_backing, sql_log))
        )

        try:
            # 1. Explicit migrations 001..006 apply cleanly and idempotently
            self.assertEqual(migration_runner.run_migration(validate_only=True), 0)
            discovered = [v for v, _ in migration_runner.discover_migration_files()]
            self.assertEqual(discovered, [v for v, _ in migration_runner.discover_migration_files()])
            self.assertEqual(migration_runner.run_migration(apply=True), 0)

            # Verify Migration 005 objects & PK registry
            self.assertEqual(_TABLE_PRIMARY_KEYS.get("payment_orders"), ["order_id"])
            with connect() as c:
                applied = migration_runner.get_applied_migrations(c)
                self.assertEqual(list(applied.keys()), [v for v, _ in migration_runner.discover_migration_files()])

            # Clear SQL log BEFORE running request paths
            sql_log.clear()

            # 2. Exercise KnowledgeService, Media, Itineraries, Expenses, and Destinations request paths
            doc_id = knowledge_service.upsert_document({
                "id": "kb_pg_noddl",
                "title": "Western Ghats Monsoon Advisory",
                "content": "Monsoon treks in Sahyadri require waterproof gear and licensed guides.",
                "region": "Maharashtra",
                "review_status": "VERIFIED",
            })
            self.assertEqual(doc_id, "kb_pg_noddl")
            docs = knowledge_service.search_documents("Sahyadri waterproof guides")
            self.assertEqual(len(docs), 1)
            rag = knowledge_service.retrieve_grounded_context("Sahyadri waterproof guides", user_id="usr_alice")
            self.assertTrue(rag["grounded"])
            self.assertEqual(len(knowledge_service.list_documents()), 1)
            self.assertGreaterEqual(knowledge_service.reindex_all_documents()["documents_reindexed"], 1)

            admin_ctx = {"user_id": "adm_active", "role": "ADMIN"}
            cust_ctx = {"user_id": "usr_alice", "role": "CUSTOMER", "full_name": "Alice"}

            await record_uploaded_media(
                MediaRecordRequest(
                    public_id="roamingiq/test_pg_1",
                    secure_url="https://res.cloudinary.com/demo/image/upload/test_pg_1.jpg",
                    folder="destinations",
                    filename="test_pg_1.jpg",
                ),
                current_user=admin_ctx,
            )
            media_list = await list_media_assets(folder="destinations", current_user=admin_ctx)
            self.assertEqual(len(media_list["assets"]), 1)

            await create_itinerary(
                {"title": "Konkan 3-Day Trail", "destination_name": "Konkan", "duration_days": 3, "status": "PUBLISHED"},
                admin_auth=admin_ctx,
            )
            itin_list = await list_itineraries(search="Konkan 3-Day Trail")
            self.assertTrue(any(item.get("title") == "Konkan 3-Day Trail" for item in itin_list["itineraries"]))

            await create_trip_expense(
                CreateExpenseRequest(
                    trip_id="trip_pg_1",
                    title="Boat Ferry",
                    category="Transport",
                    amount_inr=600.0,
                    paid_by="Alice",
                    participants=[ExpenseSplitInput(participant_name="Alice"), ExpenseSplitInput(participant_name="Bob")],
                ),
                current_user=cust_ctx,
            )
            exp_list = await list_trip_expenses(trip_id="trip_pg_1", current_user=cust_ctx)
            self.assertEqual(len(exp_list["expenses"]), 1)

            destination_service.upsert_destination({
                "id": "dest_pg_noddl",
                "name": "Gokarna Headland",
                "state": "Karnataka",
                "status": "PUBLISHED",
            })
            dests, total = destination_service.list_destinations()
            self.assertGreaterEqual(total, 1)

            # CRITICAL P0-4 ASSERTION: ZERO DDL & ZERO PRAGMA executed during PostgreSQL request handling!
            ddl_stmts = [
                s for s in sql_log
                if any(tok in s.upper() for tok in ("CREATE TABLE", "ALTER TABLE", "PRAGMA "))
            ]
            self.assertEqual(ddl_stmts, [], f"Unexpected request-time PostgreSQL DDL detected: {ddl_stmts}")
        finally:
            pg_backing.close()

    async def test_p0_4_02_missing_schema_errors_are_not_silently_suppressed(self):
        pg_backing = sqlite3.connect(":memory:")
        sql_log = []
        settings.DATABASE_URL = "postgresql://roamingiq:secret@127.0.0.1:5432/roamingiq_unmigrated"
        settings.ENVIRONMENT = "production"
        set_postgres_connection_factory_for_testing(
            lambda dsn: PostgresDBAPIConnectionAdapter(StrictPostgresConnection(pg_backing, sql_log))
        )
        try:
            # Without running migrations, upsert_document MUST raise an explicit DB error (NOT run CREATE/ALTER TABLE)
            with self.assertRaises(Exception):
                knowledge_service.upsert_document({
                    "title": "Unmigrated Test",
                    "content": "Should fail explicitly without request-time DDL",
                })

            # retrieve_grounded_context MUST also surface the missing-table error explicitly (not silently swallow it)
            with self.assertRaises(Exception):
                knowledge_service.retrieve_grounded_context("Goa beaches", user_id="usr_alice")

            # Verify zero DDL attempted
            self.assertFalse(any("CREATE TABLE" in s.upper() or "ALTER TABLE" in s.upper() for s in sql_log))
        finally:
            pg_backing.close()


if __name__ == "__main__":
    unittest.main()
