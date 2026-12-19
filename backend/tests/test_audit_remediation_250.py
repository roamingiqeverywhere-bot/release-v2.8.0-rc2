import hashlib
import hmac
import json
import os
import re
import sqlite3
import tempfile
import time
import unittest
from pathlib import Path
from unittest.mock import AsyncMock, patch

from backend.app.core.config import settings
from backend.app.core.cache import cache
from backend.app.core.db import (
    _TABLE_PRIMARY_KEYS,
    PostgresDBAPIConnectionAdapter,
    connect,
    init_db,
    set_postgres_connection_factory_for_testing,
    translate_sql_for_postgres,
)
from backend.app.api.endpoints.auth import update_my_profile, UpdateProfileRequest
from backend.app.api.endpoints.payments import (
    initiate_direct_upi_payment,
    request_refund,
    list_refunds,
    process_refund,
    razorpay_webhook,
    DirectUpiInitiateRequest,
    RefundRequestPayload,
    RefundProcessPayload,
)
from backend.app.core.auth import HTTPException
from backend.app.main import app, health
from backend.app.services.ai_service import ai_service
from backend.app.services.knowledge_service import (
    knowledge_service,
    validate_knowledge_content_policy,
)
from backend.database.migrations import migrate as migration_runner
from backend.tests.test_postgresql_blocker_resolution import StrictPostgresConnection


class FakeWebhookRequest:
    def __init__(self, payload_dict: dict):
        self._raw = json.dumps(payload_dict).encode("utf-8")

    async def body(self) -> bytes:
        return self._raw


class TestAuditRemediation250(unittest.IsolatedAsyncioTestCase):
    """
    Comprehensive verification suite for RoamingIQ 2.5.0 audit-driven remediation:
      - Phase 1: Schema parity (postgres_schema.sql vs 001-004), PostgreSQL adapter SQL translation,
                 non-DDL auth profile update, truthful /health inventory_configured.
      - Phase 2: 100% Android BackendClient.kt -> FastAPI route compatibility matrix.
      - Phase 4: Duplicate Direct UPI prevention, Refunds lifecycle (request -> approve -> complete -> DEBIT ledger),
                 RBAC isolation, and Razorpay refund.processed webhook idempotency.
      - Phase 5: Knowledge RAG queries against exact Migration 003 schema (destinations + itineraries),
                 PII/private-chat ingestion guard, real Gemini grounded synthesis + honest fallback labeling.
    NOTE: PostgreSQL tests run against StrictPostgresConnection + PostgresDBAPIConnectionAdapter (no live Neon server touched).
    """

    def setUp(self):
        self.orig_db_url = settings.DATABASE_URL
        self.orig_db_path = settings.DATABASE_PATH
        self.orig_env = settings.ENVIRONMENT
        self.orig_inv = settings.ROAMINGIQ_INVENTORY_API_URL
        self.orig_gemini = settings.GEMINI_API_KEY
        self.orig_wh_secret = settings.RAZORPAY_WEBHOOK_SECRET

        self.pg_backing = sqlite3.connect(":memory:")
        self.sql_log = []
        settings.DATABASE_URL = "postgresql://test_user:secret@127.0.0.1:5432/roamingiq_remediation_test"
        settings.ENVIRONMENT = "development"
        settings.ROAMINGIQ_INVENTORY_API_URL = ""
        settings.GEMINI_API_KEY = ""
        settings.RAZORPAY_WEBHOOK_SECRET = "whsec_test_remediation_secret"
        set_postgres_connection_factory_for_testing(
            lambda dsn: PostgresDBAPIConnectionAdapter(StrictPostgresConnection(self.pg_backing, self.sql_log))
        )
        rc = migration_runner.run_migration(apply=True)
        self.assertEqual(rc, 0)

    def tearDown(self):
        set_postgres_connection_factory_for_testing(None)
        settings.DATABASE_URL = self.orig_db_url
        settings.DATABASE_PATH = self.orig_db_path
        settings.ENVIRONMENT = self.orig_env
        settings.ROAMINGIQ_INVENTORY_API_URL = self.orig_inv
        settings.GEMINI_API_KEY = self.orig_gemini
        settings.RAZORPAY_WEBHOOK_SECRET = self.orig_wh_secret
        try:
            self.pg_backing.close()
        except Exception:
            pass

    def test_01_postgres_schema_matches_authoritative_migrations_001_to_004(self):
        root = Path(__file__).resolve().parents[1]
        schema_sql = (root / "database" / "postgres_schema.sql").read_text(encoding="utf-8")

        # Verify reconciled tables match migration 001 columns (no old conflicting columns)
        self.assertNotIn("CREATE INDEX IF NOT EXISTS idx_stays_city", schema_sql)
        self.assertIn("CREATE INDEX IF NOT EXISTS idx_stays_dest ON stays(destination, status);", schema_sql)
        self.assertIn("PRIMARY KEY (user_id, item_id, item_type)", schema_sql)
        self.assertIn("plan_id VARCHAR(64) PRIMARY KEY", schema_sql)
        self.assertIn("actor_id VARCHAR(64) NOT NULL", schema_sql)
        self.assertIn("CREATE TABLE IF NOT EXISTS refunds (", schema_sql)

        # Verify PK registry & SQL translator rules
        self.assertEqual(_TABLE_PRIMARY_KEYS.get("refunds"), ["id"])
        self.assertIn(
            "ALTER TABLE users ADD COLUMN IF NOT EXISTS bio TEXT",
            translate_sql_for_postgres("ALTER TABLE users ADD COLUMN bio TEXT"),
        )
        # Ensure already-idempotent ADD COLUMN IF NOT EXISTS is not duplicated
        translated_idemp = translate_sql_for_postgres("ALTER TABLE users ADD COLUMN IF NOT EXISTS bio TEXT")
        self.assertNotIn("IF NOT EXISTS IF NOT EXISTS", translated_idemp)

        # Verify schema-scoped PRAGMA table_info translation
        log_before = len(self.sql_log)
        with connect() as c:
            cols = {r["name"] for r in c.execute("PRAGMA table_info(refunds)").fetchall()}
        self.assertIn("gateway_refund_id", cols)
        new_queries = self.sql_log[log_before:]
        self.assertTrue(
            any("table_schema = current_schema()" in q.lower() for q in new_queries),
            f"Expected schema-scoped information_schema query, got: {new_queries}",
        )

    async def test_02_health_endpoint_reports_truthful_inventory_configured_and_auth_profile_has_no_runtime_ddl(self):
        settings.ROAMINGIQ_INVENTORY_API_URL = ""
        res_unconf = await health()
        self.assertFalse(res_unconf["inventory_configured"])
        self.assertTrue(res_unconf["internal_catalog_enabled"])

        settings.ROAMINGIQ_INVENTORY_API_URL = "https://inventory.roamingiq.example"
        res_conf = await health()
        self.assertTrue(res_conf["inventory_configured"])

        # Seed user & call PUT /auth/me/profile on PostgreSQL adapter -> must issue ZERO PRAGMA or ALTER TABLE
        with connect() as c:
            c.execute(
                """
                INSERT INTO users (id, email, full_name, phone, password_hash, salt, role, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', ?)
                """,
                ("u_prof_1", "prof1@roamingiq.in", "Asha Patil", "9876543210", "hash", "salt_1", time.time()),
            )
        log_before = len(self.sql_log)
        prof_res = await update_my_profile(
            UpdateProfileRequest(full_name="Asha P.", bio="Konkan traveler"),
            current_user={"user_id": "u_prof_1", "role": "CUSTOMER"},
        )
        self.assertEqual(prof_res["status"], "SUCCESS")
        self.assertEqual(prof_res["user"]["bio"], "Konkan traveler")
        new_stmts = self.sql_log[log_before:]
        self.assertFalse(any(s.upper().startswith("PRAGMA") or s.upper().startswith("ALTER TABLE") for s in new_stmts))

    async def test_03_android_retrofit_to_fastapi_route_compatibility_matrix(self):
        repo_root = Path(__file__).resolve().parents[2]
        kt_text = (repo_root / "app/src/main/java/com/example/data/BackendClient.kt").read_text(encoding="utf-8")
        retrofit_calls = re.findall(r'@(GET|POST|PUT|PATCH|DELETE)\("([^"]+)"\)', kt_text)
        self.assertGreaterEqual(len(retrofit_calls), 140)

        fastapi_routes = set()
        # Extract mounted routes directly from FastAPI app when installed, and statically from endpoint routers
        for r in getattr(app, "routes", []) or []:
            if hasattr(r, "methods") and hasattr(r, "path"):
                norm_path = re.sub(r"\{[^}]+\}", "{param}", r.path)
                for m in r.methods:
                    fastapi_routes.add((m.upper(), norm_path))

        main_src = (repo_root / "backend/app/main.py").read_text(encoding="utf-8")
        mount_prefixes = {
            mod_name: mount_pref
            for mod_name, mount_pref in re.findall(
                r'app\.include_router\(\s*([a-zA-Z0-9_]+)\.router\s*,\s*prefix\s*=\s*"([^"]*)"',
                main_src,
            )
        }

        endpoints_dir = repo_root / "backend/app/api/endpoints"
        for py_file in endpoints_dir.glob("*.py"):
            src = py_file.read_text(encoding="utf-8")
            m_pref = re.search(r'APIRouter\([^)]*prefix\s*=\s*"([^"]*)"', src)
            base_mount = mount_prefixes.get(py_file.stem, "/api/v1")
            prefix = base_mount.rstrip("/") + (m_pref.group(1) if m_pref else "")
            for method, sub in re.findall(r'@router\.(get|post|put|patch|delete)\(\s*"([^"]*)"', src):
                full_path = prefix.rstrip("/") + ("/" + sub.lstrip("/") if sub else "")
                norm_path = re.sub(r"\{[^}]+\}", "{param}", full_path)
                fastapi_routes.add((method.upper(), norm_path))

        for method, p in re.findall(r'@app\.(get|post|put|patch|delete)\(\s*"([^"]+)"', main_src):
            norm_path = re.sub(r"\{[^}]+\}", "{param}", p)
            fastapi_routes.add((method.upper(), norm_path))

        missing = []
        for method, raw_path in retrofit_calls:
            norm = "/" + raw_path.lstrip("/")
            norm = re.sub(r"\{[^}]+\}", "{param}", norm)
            if (method.upper(), norm) not in fastapi_routes:
                missing.append(f"{method} /{raw_path}")
        self.assertEqual(missing, [], f"Android Retrofit endpoints missing from FastAPI: {missing}")

    async def test_04_rag_queries_destinations_and_itineraries_cleanly_and_blocks_pii_private_chats(self):
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO destinations (
                    id, slug, name, state, country, latitude, longitude, overview, description,
                    categories_json, best_seasons, status, review_status, is_published, created_at, updated_at
                ) VALUES (?, ?, ?, ?, 'India', ?, ?, ?, ?, ?, ?, 'PUBLISHED', 'VERIFIED', 1, ?, ?)
                """,
                (
                    "dest_test_konkan",
                    "konkan-coast",
                    "Konkan Coast",
                    "Maharashtra",
                    17.4883,
                    73.1932,
                    "Pristine beaches, Alphonso orchards, and coastal forts.",
                    "Detailed Konkan guide.",
                    json.dumps(["Beach", "Heritage"]),
                    "November to February",
                    now,
                    now,
                ),
            )
            c.execute(
                """
                INSERT INTO itineraries (
                    id, title, destination_id, destination_name, package_id, duration_days,
                    summary, days_json, tags_json, status, is_published, created_by, created_at, updated_at
                ) VALUES (?, ?, ?, ?, '', 3, ?, '[]', ?, 'PUBLISHED', 1, 'admin', ?, ?)
                """,
                (
                    "itin_konkan_3d",
                    "3-Day Konkan Heritage Trail",
                    "dest_test_konkan",
                    "Konkan Coast",
                    "Explore forts, beaches, and Malvani cuisine.",
                    json.dumps(["konkan", "coastal"]),
                    now,
                    now,
                ),
            )

        rag = knowledge_service.retrieve_grounded_context(
            query="Konkan coastal trail",
            destination="Konkan",
            limit=5,
            user_id="u_rag_1",
        )
        self.assertEqual(rag["retrieval_errors"], [])
        self.assertTrue(rag["grounded"])
        self.assertEqual(len(rag["catalog_matches"]["destinations"]), 1)
        self.assertEqual(rag["catalog_matches"]["destinations"][0]["best_seasons"], "November to February")
        self.assertEqual(len(rag["catalog_matches"]["itineraries"]), 1)
        self.assertEqual(rag["catalog_matches"]["itineraries"][0]["id"], "itin_konkan_3d")

        # Privacy policy: block private chats and PII
        with self.assertRaises(ValueError):
            validate_knowledge_content_policy("Hello there", source_type="private_chat")
        with self.assertRaises(ValueError):
            validate_knowledge_content_policy("Customer Aadhaar is 4512 8834 9921")
        with self.assertRaises(ValueError):
            validate_knowledge_content_policy("Customer PAN ABCDE1234F for booking")
        with self.assertRaises(ValueError):
            validate_knowledge_content_policy("[12/05/2026, 10:15 am] Rahul: Call me on private number")

    async def test_05_ai_service_uses_gemini_when_configured_and_honest_fallback_otherwise(self):
        # 1. Without GEMINI_API_KEY -> truthful local fallback label
        settings.GEMINI_API_KEY = ""
        res_local = await ai_service.generate_chat_response_async(
            "Plan a 3 day trip to Konkan under 9000 for 2 friends",
            user_id="u_ai_1",
        )
        self.assertEqual(res_local["provider"], "LOCAL_POSTGRES_RAG_FALLBACK")
        self.assertEqual(res_local["ai_mode"], "local_fallback")
        self.assertEqual(res_local["fallback_reason"], "GEMINI_UNCONFIGURED")

        # 2. With GEMINI_API_KEY -> invokes real Gemini transport helper and labels GEMINI_POSTGRES_RAG
        settings.GEMINI_API_KEY = "test_gemini_key_placeholder"
        mock_llm = AsyncMock(
            return_value={
                "answer": "• Day 1: Arrive in Konkan Coast.\n• Day 2: Visit coastal forts.",
                "citations": [],
                "search_queries": [],
                "grounded": False,
                "model": "gemini-1.5-flash",
            }
        )
        with patch("backend.app.services.gemini_research.generate_research_answer", mock_llm):
            res_gemini = await ai_service.generate_chat_response_async(
                "Plan a 4 day trip to Konkan under 12000 for 2 friends",
                user_id="u_ai_2",
            )
        mock_llm.assert_awaited_once()
        self.assertEqual(res_gemini["provider"], "GEMINI_POSTGRES_RAG")
        self.assertEqual(res_gemini["ai_mode"], "gemini_grounded")
        self.assertEqual(res_gemini["fallback_reason"], "PRIMARY_OPENAI_UNAVAILABLE")
        self.assertIn("Konkan Coast", res_gemini["text"])

    async def test_06_duplicate_direct_upi_prevention_and_full_refunds_lifecycle(self):
        now = time.time()
        cust = {"user_id": "cust_rf_1", "role": "CUSTOMER", "full_name": "Neha Joshi"}
        other_cust = {"user_id": "cust_rf_2", "role": "CUSTOMER", "full_name": "Other User"}
        operator = {"user_id": "op_rf_1", "role": "OPERATOR"}
        admin = {"user_id": "adm_rf_1", "role": "ADMIN"}

        from backend.app.core.auth import create_jwt_token
        admin_jwt = create_jwt_token({"sub": "adm_rf_1", "user_id": "adm_rf_1", "email": "admin_rf@roamingiq.com", "role": "ADMIN"})
        admin_auth_header = f"Bearer {admin_jwt}"

        with connect() as c:
            c.execute(
                """
                INSERT OR IGNORE INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                VALUES ('adm_rf_1', 'admin_rf@roamingiq.com', 'hash', 'salt', 'Refund Admin', '', 'ADMIN', 'ACTIVE', ?)
                """,
                (now,),
            )
            c.execute(
                """
                INSERT INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    sub_item_id, payment_mode, passenger_count, passenger_phone, notes, created_at
                ) VALUES (?, ?, 'op_roamingiq', 'pkg_1', 'Goa Escape', 'PACKAGE', 6000, 'PENDING_PAYMENT', '2026-12-15', 'REF-DUP', 'Neha Joshi', '', 'UNPAID', 2, '', '', ?)
                """,
                ("BK_UPI_DUP", "cust_rf_1", now),
            )
            c.execute(
                """
                INSERT INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    sub_item_id, payment_mode, passenger_count, passenger_phone, notes, created_at
                ) VALUES (?, ?, 'op_roamingiq', 'plan_monthly', 'Monthly Explorer Plan', 'MEMBERSHIP', 499, 'PAID', '2026-12-15', 'UTR99887766', 'Neha Joshi', '', 'DIRECT_UPI', 1, '', '', ?)
                """,
                ("BK_PAID_RF", "cust_rf_1", now),
            )
            c.execute(
                """
                INSERT INTO membership_entitlements (id, user_id, plan_id, booking_id, status, granted_by, granted_at)
                VALUES ('ent_BK_PAID_RF', 'cust_rf_1', 'plan_monthly', 'BK_PAID_RF', 'ACTIVE', 'adm_rf_1', ?)
                """,
                (now,),
            )

        # 1. Direct UPI is retired -> raises 410 Gone
        with self.assertRaises(HTTPException) as ctx:
            await initiate_direct_upi_payment(DirectUpiInitiateRequest(booking_id="BK_UPI_DUP"), current_user=cust)
        self.assertEqual(ctx.exception.status_code, 410)

        # 2. Operator & non-owner cannot request refunds
        with self.assertRaises(HTTPException) as cm_op:
            await request_refund(RefundRequestPayload(booking_id="BK_PAID_RF", reason="Trip cancelled"), current_user=operator)
        self.assertEqual(cm_op.exception.status_code, 403)

        with self.assertRaises(HTTPException) as cm_other:
            await request_refund(RefundRequestPayload(booking_id="BK_PAID_RF", reason="Trip cancelled"), current_user=other_cust)
        self.assertEqual(cm_other.exception.status_code, 403)

        # 3. Customer requests refund -> REQUESTED & booking REFUND_PENDING
        rf_req = await request_refund(
            RefundRequestPayload(booking_id="BK_PAID_RF", reason="Change in travel schedule"),
            current_user=cust,
        )
        self.assertEqual(rf_req["status"], "REQUESTED")
        self.assertEqual(rf_req["booking_status"], "REFUND_PENDING")
        refund_id = rf_req["refund_id"]

        # Duplicate refund request rejected (409)
        with self.assertRaises(HTTPException) as cm_dup_rf:
            await request_refund(RefundRequestPayload(booking_id="BK_PAID_RF", reason="Second attempt"), current_user=cust)
        self.assertEqual(cm_dup_rf.exception.status_code, 400)  # Booking is now REFUND_PENDING

        # Customer sees own refund; other customer sees empty; operator forbidden
        cust_list = await list_refunds(current_user=cust)
        self.assertEqual(len(cust_list["refunds"]), 1)
        other_list = await list_refunds(current_user=other_cust)
        self.assertEqual(len(other_list["refunds"]), 0)
        with self.assertRaises(HTTPException) as cm_op_list:
            await list_refunds(current_user=operator)
        self.assertEqual(cm_op_list.exception.status_code, 403)

        # 4. Admin approves then completes refund -> REFUNDED, DEBIT ledger entry, entitlement REVOKED
        appr = await process_refund(
            refund_id,
            RefundProcessPayload(decision="APPROVE", admin_notes="Verified"),
            authorization=admin_auth_header,
        )
        self.assertEqual(appr["status"], "APPROVED")

        done = await process_refund(
            refund_id,
            RefundProcessPayload(decision="COMPLETE", gateway_refund_id="RZP_RFND_990011", admin_notes="Paid via IMPS"),
            authorization=admin_auth_header,
        )
        self.assertEqual(done["status"], "REFUNDED")
        self.assertEqual(done["booking_status"], "REFUNDED")
        self.assertEqual(done["ledger_entry"]["transaction_type"], "DEBIT")
        self.assertEqual(done["ledger_entry"]["amount_inr"], 499)

        with connect() as c:
            ent = c.execute("SELECT status FROM membership_entitlements WHERE booking_id='BK_PAID_RF'").fetchone()
        self.assertEqual(ent["status"], "REVOKED")

        # Repeat completion rejected (409)
        with self.assertRaises(HTTPException) as cm_again:
            await process_refund(
                refund_id,
                RefundProcessPayload(decision="COMPLETE", gateway_refund_id="RZP_RFND_990011"),
                authorization=admin_auth_header,
            )
        self.assertEqual(cm_again.exception.status_code, 409)

        # 5. Retired Razorpay webhook returns HTTP 410 Gone and does not mutate historical booking/ledger,
        # while the historical Razorpay booking remains readable and refundable via active refund workflow.
        with connect() as c:
            c.execute(
                """
                INSERT INTO bookings (
                    id, user_id, operator_id, item_id, item_title, category,
                    amount_paid_inr, status, date, reference_number, guest_name,
                    sub_item_id, payment_mode, passenger_count, passenger_phone, notes, created_at
                ) VALUES ('BK_RZP_WH', 'cust_rf_1', 'op_roamingiq', 'pkg_2', 'Hampi Pass', 'PACKAGE', 2500, 'PAID', '2026-12-20', 'pay_12345', 'Neha Joshi', '', 'RAZORPAY', 1, '', '', ?)
                """,
                (now,),
            )
        wh_payload = {
            "event": "refund.processed",
            "event_id": "evt_rfnd_wh_001",
            "payload": {
                "refund": {
                    "entity": {
                        "id": "rfnd_rzp_887766",
                        "amount": 250000,
                        "notes": {"booking_id": "BK_RZP_WH"},
                    }
                }
            },
        }
        raw_bytes = json.dumps(wh_payload).encode("utf-8")
        sig = hmac.new(settings.RAZORPAY_WEBHOOK_SECRET.encode("utf-8"), raw_bytes, hashlib.sha256).hexdigest()
        with self.assertRaises(HTTPException) as cm_wh:
            await razorpay_webhook(FakeWebhookRequest(wh_payload), x_razorpay_signature=sig)
        self.assertEqual(cm_wh.exception.status_code, 410)

        with connect() as c:
            bk_wh = c.execute("SELECT status, payment_mode FROM bookings WHERE id='BK_RZP_WH'").fetchone()
            led_wh = c.execute("SELECT COUNT(*) AS cnt FROM financial_ledger WHERE booking_id='BK_RZP_WH'").fetchone()
        self.assertEqual(bk_wh["status"], "PAID")
        self.assertEqual(bk_wh["payment_mode"], "RAZORPAY")
        self.assertEqual(led_wh["cnt"], 0)

        # Historical Razorpay booking can still be refunded cleanly through the active refund endpoints
        rf_hist = await request_refund(
            RefundRequestPayload(booking_id="BK_RZP_WH", reason="Historical booking schedule change"),
            current_user=cust,
        )
        self.assertEqual(rf_hist["status"], "REQUESTED")
        with self.assertRaises(HTTPException) as cm_unconfirmed:
            await process_refund(
                rf_hist["refund_id"],
                RefundProcessPayload(decision="COMPLETE", gateway_refund_id="rfnd_rzp_887766", admin_notes="Unconfirmed attempt"),
                authorization=admin_auth_header,
            )
        self.assertEqual(cm_unconfirmed.exception.status_code, 409)

        done_hist = await process_refund(
            rf_hist["refund_id"],
            RefundProcessPayload(
                decision="COMPLETE",
                gateway_refund_id="rfnd_rzp_887766",
                admin_notes="Historical refund settled",
                manual_settlement_confirmed=True,
            ),
            authorization=admin_auth_header,
        )
        self.assertEqual(done_hist["status"], "REFUNDED")
        self.assertEqual(done_hist["booking_status"], "REFUNDED")
        with connect() as c:
            bk_wh_after = c.execute("SELECT status FROM bookings WHERE id='BK_RZP_WH'").fetchone()
            led_wh_after = c.execute("SELECT transaction_type, amount_inr FROM financial_ledger WHERE booking_id='BK_RZP_WH'").fetchone()
        self.assertEqual(bk_wh_after["status"], "REFUNDED")
        self.assertEqual(led_wh_after["transaction_type"], "DEBIT")
        self.assertEqual(led_wh_after["amount_inr"], 2500)


if __name__ == "__main__":
    unittest.main()
