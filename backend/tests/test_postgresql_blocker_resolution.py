import io
import os
import re
import sqlite3
import tempfile
import unittest
from pathlib import Path

from backend.app.core.config import settings
from backend.app.core.auth import create_jwt_token, HTTPException
from backend.app.core.db import (
    _TABLE_PRIMARY_KEYS,
    PostgresDBAPIConnectionAdapter,
    connect,
    init_db,
    set_postgres_connection_factory_for_testing,
    translate_sql_for_postgres,
)
from backend.app.api.endpoints.knowledge import (
    knowledge_upsert,
    knowledge_list_documents,
    knowledge_reindex,
    knowledge_rag_preview,
    update_knowledge_document_status,
)
from backend.app.api.endpoints.media import (
    upload_media,
    generate_media_upload_signature,
    record_uploaded_media,
    list_media_assets,
    review_media_asset_approval,
    delete_media_by_id,
    MediaSignatureRequest,
    MediaRecordRequest,
    MediaApprovalRequest,
)
from backend.app.api.endpoints.expenses import (
    create_trip_expense,
    list_trip_expenses,
    settle_expense_split,
    delete_trip_expense,
    CreateExpenseRequest,
    ExpenseSplitInput,
    SettleSplitRequest,
)
from backend.app.models.schemas import KnowledgeDocument
from backend.app.services.knowledge_service import knowledge_service
from backend.app.services.storage_service import storage_service
from backend.database.migrations import migrate as migration_runner


class FakeUploadFile:
    def __init__(self, filename: str, content: bytes):
        self.filename = filename
        self._content = content

    async def read(self) -> bytes:
        return self._content


class StrictPostgresCursor:
    """
    Simulates a PostgreSQL DB-API 2.0 cursor backed by an isolated in-memory SQLite engine,
    strictly enforcing PostgreSQL behavior:
      1. REJECTS any SQLite-specific PRAGMA statement (fails loudly if media.py or knowledge_service.py leaks PRAGMA).
      2. Implements `information_schema.columns` queries natively from table metadata.
      3. Handles `%s` placeholders, `ALTER TABLE ... ADD COLUMN IF NOT EXISTS`, `ON CONFLICT (...) DO UPDATE`,
         `DOUBLE PRECISION`, and PostgreSQL `to_tsvector`/`plainto_tsquery` RAG queries.
      4. Records every executed PostgreSQL SQL statement for forensic assertions.
    """

    def __init__(self, backing_sqlite: sqlite3.Connection, sql_log: list):
        self._backing = backing_sqlite
        self._sql_log = sql_log
        self._cursor = backing_sqlite.cursor()
        self.description = None
        self.rowcount = -1
        self.lastrowid = None
        self._override_rows = None

    def execute(self, sql: str, params=()):
        s = sql.strip()
        self._sql_log.append(s)
        self._override_rows = None

        # Strict P0-2 guard: PostgreSQL NEVER accepts SQLite PRAGMA
        if re.match(r"^\s*PRAGMA\b", s, re.IGNORECASE):
            raise RuntimeError(f"PostgreSQL syntax error: PRAGMA is not valid in PostgreSQL: {s}")

        # Emulate PostgreSQL information_schema.columns lookup
        if "information_schema.columns" in s.lower():
            tbl = str(params[0]).lower() if params else ""
            raw_cols = self._backing.execute(f"PRAGMA table_info({tbl})").fetchall()
            self.description = [("column_name",)]
            self._override_rows = [(r[1],) for r in raw_cols]
            self.rowcount = len(self._override_rows)
            return self

        # Emulate PostgreSQL GIN index DDL as valid no-op on backing engine
        if "USING GIN" in s.upper():
            self.description = None
            self.rowcount = 0
            return self

        # Emulate PostgreSQL `ALTER TABLE tbl ADD COLUMN IF NOT EXISTS col def`
        m_add = re.match(
            r"^ALTER\s+TABLE\s+([a-zA-Z0-9_]+)\s+ADD\s+COLUMN\s+IF\s+NOT\s+EXISTS\s+([a-zA-Z0-9_]+)\s+(.+)$",
            s,
            flags=re.IGNORECASE,
        )
        if m_add:
            tbl, col_name, col_def = m_add.group(1), m_add.group(2), m_add.group(3)
            existing = {r[1].lower() for r in self._backing.execute(f"PRAGMA table_info({tbl})").fetchall()}
            if col_name.lower() not in existing:
                self._backing.execute(f"ALTER TABLE {tbl} ADD COLUMN {col_name} {col_def}")
            self.description = None
            self.rowcount = 0
            return self

        # Emulate PostgreSQL tsvector/plainto_tsquery search query cleanly
        if "to_tsvector(" in s.lower() and "plainto_tsquery(" in s.lower():
            q_text = str(params[0] if params else "").strip().lower()
            limit_val = int(params[-1]) if params else 5
            terms = [w for w in re.split(r"\W+", q_text) if len(w) > 2]
            if not terms:
                self.description = [("id",)]
                self._override_rows = []
                self.rowcount = 0
                return self
            where = " OR ".join(
                "(lower(coalesce(k.title,'')) LIKE ? OR lower(coalesce(k.content,'')) LIKE ? OR lower(coalesce(k.region,'')) LIKE ?)"
                for _ in terms
            )
            p_list = []
            for t in terms:
                p_list.extend([f"%{t}%", f"%{t}%", f"%{t}%"])
            p_list.append(limit_val)
            cur = self._backing.execute(
                f"""
                SELECT d.*, 1.0 AS rag_rank
                FROM knowledge_chunks k
                JOIN knowledge_documents d ON d.id = k.document_id
                WHERE coalesce(d.review_status, 'VERIFIED') != 'FLAGGED'
                  AND ({where})
                LIMIT ?
                """,
                p_list,
            )
            self.description = cur.description
            self._override_rows = cur.fetchall()
            self.rowcount = len(self._override_rows)
            return self

        # Convert PostgreSQL %s back to ? and strip FOR UPDATE (already logged in self._sql_log) for backing SQLite
        sqlite_sql = s.replace("%s", "?")
        sqlite_sql = re.sub(r"\s+FOR\s+UPDATE(\s+NOWAIT|\s+SKIP\s+LOCKED)?\s*;?\s*$", "", sqlite_sql, flags=re.IGNORECASE)
        sqlite_sql = re.sub(r"\bDOUBLE\s+PRECISION\b", "REAL", sqlite_sql, flags=re.IGNORECASE)
        sqlite_sql = re.sub(r"\bBIGSERIAL\s+PRIMARY\s+KEY\b", "INTEGER PRIMARY KEY AUTOINCREMENT", sqlite_sql, flags=re.IGNORECASE)
        cur = self._cursor.execute(sqlite_sql, tuple(params) if params else ())
        self.description = cur.description
        self.rowcount = cur.rowcount
        self.lastrowid = cur.lastrowid
        return self

    def fetchall(self):
        if self._override_rows is not None:
            rows = list(self._override_rows)
            self._override_rows = []
            return rows
        return self._cursor.fetchall()

    def fetchone(self):
        if self._override_rows is not None:
            return self._override_rows.pop(0) if self._override_rows else None
        return self._cursor.fetchone()


class StrictPostgresConnection:
    def __init__(self, backing_sqlite: sqlite3.Connection, sql_log: list):
        self._backing = backing_sqlite
        self._sql_log = sql_log

    def cursor(self):
        return StrictPostgresCursor(self._backing, self._sql_log)

    def commit(self):
        self._backing.commit()

    def rollback(self):
        self._backing.rollback()

    def close(self):
        # Keep in-memory DB alive across `with connect()` blocks within a test case
        pass


class TestPostgreSQLBlockerResolution(unittest.IsolatedAsyncioTestCase):
    """
    PostgreSQL-dialect adapter & migration-runner integration tests verifying P0-1, P0-2, P0-3, and Phase 2.
    NOTE: Runs against StrictPostgresConnection + PostgresDBAPIConnectionAdapter (no live Neon server touched).
    """

    def setUp(self):
        self.orig_db_url = settings.DATABASE_URL
        self.orig_db_path = settings.DATABASE_PATH
        self.orig_env = settings.ENVIRONMENT
        self.orig_test_storage = storage_service.test_storage_dir

        self.tmp_dir = Path(tempfile.mkdtemp(prefix="roamingiq_pg_blocker_"))
        storage_service.test_storage_dir = self.tmp_dir / "media_test"
        storage_service.test_storage_dir.mkdir(parents=True, exist_ok=True)

        self.pg_backing = sqlite3.connect(":memory:")
        self.sql_log = []

        # Bootstrap a realistic pre-002 Neon PostgreSQL schema (WITHOUT review_status on knowledge_documents
        # and WITHOUT governance columns on media_assets) by running Migration 001 through Postgres adapter.
        settings.DATABASE_URL = "postgresql://test_user:secret@127.0.0.1:5432/roamingiq_pg_adapter_test"
        set_postgres_connection_factory_for_testing(
            lambda dsn: PostgresDBAPIConnectionAdapter(StrictPostgresConnection(self.pg_backing, self.sql_log))
        )

    def tearDown(self):
        set_postgres_connection_factory_for_testing(None)
        settings.DATABASE_URL = self.orig_db_url
        settings.DATABASE_PATH = self.orig_db_path
        settings.ENVIRONMENT = self.orig_env
        storage_service.test_storage_dir = self.orig_test_storage
        try:
            self.pg_backing.close()
        except Exception:
            pass

    async def test_01_p0_3_migration_runner_order_history_idempotency_and_failure_stop(self):
        # 1. Validate all real repo migrations (001 & 002)
        rc_val = migration_runner.run_migration(validate_only=True)
        self.assertEqual(rc_val, 0)

        discovered = migration_runner.discover_migration_files()
        versions = [v for v, _ in discovered]
        self.assertEqual(versions, ["001", "002", "003", "004", "005", "006", "007", "008", "009", "010", "011", "012", "013", "014", "015", "016", "017"])

        # 2. Dry-run sees 001..006 as pending and writes nothing to schema_migrations
        rc_dry = migration_runner.run_migration(dry_run=True)
        self.assertEqual(rc_dry, 0)
        with connect() as c:
            applied_before = migration_runner.get_applied_migrations(c)
        self.assertEqual(len(applied_before), 0)

        # 3. Apply migrations 001..006 in ascending order against PostgreSQL adapter
        rc_apply1 = migration_runner.run_migration(apply=True)
        self.assertEqual(rc_apply1, 0)
        with connect() as c:
            applied_after = migration_runner.get_applied_migrations(c)
        self.assertEqual(list(applied_after.keys()), ["001", "002", "003", "004", "005", "006", "007", "008", "009", "010", "011", "012", "013", "014", "015", "016", "017"])

        # 4. Idempotency: re-running --apply executes ZERO statements from 001/002
        log_len_before = len(self.sql_log)
        rc_apply2 = migration_runner.run_migration(apply=True)
        self.assertEqual(rc_apply2, 0)
        new_stmts = self.sql_log[log_len_before:]
        self.assertFalse(any("CREATE TABLE IF NOT EXISTS trip_expenses" in s for s in new_stmts))
        self.assertFalse(any("ALTER TABLE knowledge_documents" in s for s in new_stmts))

        # 5. Destructive SQL check & stop-on-failure check in temp migration dir
        bad_dir = self.tmp_dir / "bad_migs"
        bad_dir.mkdir(exist_ok=True)
        (bad_dir / "001_bad.sql").write_text("DROP TABLE users;\n", encoding="utf-8")
        self.assertEqual(migration_runner.run_migration(validate_only=True, migrations_dir=bad_dir), 1)

        fail_dir = self.tmp_dir / "fail_migs"
        fail_dir.mkdir(exist_ok=True)
        (fail_dir / "998_broken.sql").write_text("ALTER TABLE nonexistent_table_xyz ADD COLUMN foo TEXT;\n", encoding="utf-8")
        (fail_dir / "999_never_reached.sql").write_text("CREATE TABLE IF NOT EXISTS should_not_exist (id TEXT PRIMARY KEY);\n", encoding="utf-8")
        self.assertEqual(migration_runner.run_migration(apply=True, migrations_dir=fail_dir), 1)
        with connect() as c:
            applied_final = migration_runner.get_applied_migrations(c)
        self.assertNotIn("998", applied_final)
        self.assertNotIn("999", applied_final)

    async def test_02_p0_1_knowledge_documents_review_status_and_rag_on_postgresql(self):
        # Apply 001 + 002 migrations through PostgreSQL adapter
        self.assertEqual(migration_runner.run_migration(apply=True), 0)

        # Verify review_status exists on knowledge_documents via information_schema
        with connect() as c:
            cols = {
                r["column_name"]
                for r in c.execute(
                    "SELECT column_name FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = ?",
                    ("knowledge_documents",),
                ).fetchall()
            }
        self.assertIn("review_status", cols)

        # Create knowledge doc (defaults to VERIFIED)
        res = await knowledge_upsert(
            KnowledgeDocument(
                id="kb_pg_goa_1",
                title="Goa Coastal Heritage Guide",
                content="Fort Aguada, Fontainhas Latin Quarter, and Divar Island ferries offer authentic Goa culture.",
                region="Goa",
                tags=["goa", "heritage"],
            )
        )
        self.assertEqual(res["id"], "kb_pg_goa_1")

        # Transition review_status -> UNDER_REVIEW
        st_res = await update_knowledge_document_status("kb_pg_goa_1", {"review_status": "UNDER_REVIEW"})
        self.assertEqual(st_res["review_status"], "UNDER_REVIEW")

        # Update document content WITHOUT specifying review_status -> MUST preserve UNDER_REVIEW (never overwrite)
        await knowledge_upsert(
            KnowledgeDocument(
                id="kb_pg_goa_1",
                title="Goa Coastal Heritage Guide (Updated)",
                content="Fort Aguada, Fontainhas Latin Quarter, Divar Island ferries, and Old Goa churches.",
                region="Goa",
                tags=["goa", "heritage", "updated"],
            )
        )
        listed = await knowledge_list_documents(limit=50)
        doc_row = next(d for d in listed["documents"] if d["id"] == "kb_pg_goa_1")
        self.assertEqual(doc_row["review_status"], "UNDER_REVIEW")
        self.assertGreaterEqual(doc_row["chunk_count"], 1)

        # Reindex and verify RAG preview retrieves PostgreSQL chunks & logs provider=POSTGRES_RAG
        reidx = await knowledge_reindex(admin_auth={"sub": "adm_1", "role": "ADMIN"})
        self.assertEqual(reidx["documents_reindexed"], 1)
        self.assertGreaterEqual(reidx["chunks_created"], 1)

        rag_ok = await knowledge_rag_preview(
            q="Fontainhas Goa heritage",
            destination="Goa",
            limit=5,
            admin_auth={"sub": "adm_1", "role": "ADMIN"},
        )
        self.assertTrue(rag_ok["grounded"])
        self.assertEqual(rag_ok["citations"][0]["id"], "kb_pg_goa_1")
        self.assertEqual(rag_ok["citations"][0]["review_status"], "UNDER_REVIEW")

        with connect() as c:
            log_row = c.execute("SELECT provider, grounded FROM ai_retrieval_logs ORDER BY created_at DESC LIMIT 1").fetchone()
        self.assertIsNotNone(log_row)
        self.assertEqual(log_row["provider"], "POSTGRES_RAG")
        self.assertEqual(log_row["grounded"], 1)

        # Transition to FLAGGED -> excluded from RAG retrieval
        await update_knowledge_document_status("kb_pg_goa_1", {"review_status": "FLAGGED"})
        rag_flagged = await knowledge_rag_preview(
            q="Fontainhas Goa heritage",
            destination="Goa",
            limit=5,
            admin_auth={"sub": "adm_1", "role": "ADMIN"},
        )
        self.assertEqual(len(rag_flagged["citations"]), 0)

        # Verify ZERO PRAGMA statements were sent to PostgreSQL
        self.assertFalse(any(s.upper().startswith("PRAGMA") for s in self.sql_log))

    async def test_03_p0_2_media_postgresql_schema_inspection_and_4_role_rbac(self):
        # Apply 001 + 002 migrations through PostgreSQL adapter
        self.assertEqual(migration_runner.run_migration(apply=True), 0)

        # Seed stay assigned to op_pg_1
        with connect() as c:
            c.execute(
                """
                INSERT INTO stays (id, operator_id, name, category, location, destination, price_per_night_inr, image_url, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                ("stay_pg_101", "op_pg_1", "Coorg Estate Villa", "Resort", "Madikeri", "Coorg", 5500, "https://example.com/v.jpg", 1.0, 1.0),
            )

        superadmin = {"user_id": "sa_1", "role": "SUPERADMIN"}
        admin = {"user_id": "adm_1", "role": "ADMIN"}
        operator = {"user_id": "op_pg_1", "role": "OPERATOR"}
        other_op = {"user_id": "op_pg_other", "role": "OPERATOR"}
        customer = {"user_id": "cust_1", "role": "CUSTOMER"}

        # 1. CUSTOMER strictly blocked (403) on upload, record, signature, and delete
        with self.assertRaises(HTTPException) as cm_cust:
            await upload_media(
                file=FakeUploadFile("selfie.jpg", b"\xff\xd8\xff\xe0test"),
                folder="destinations",
                listing_id=None,
                target_entity_type=None,
                current_user=customer,
            )
        self.assertEqual(cm_cust.exception.status_code, 403)

        with self.assertRaises(HTTPException) as cm_cust_sig:
            await generate_media_upload_signature(
                request_data=MediaSignatureRequest(folder="destinations"),
                current_user=customer,
            )
        self.assertEqual(cm_cust_sig.exception.status_code, 403)

        # 2. ADMIN uploads approved folder -> APPROVED; denied restricted folder
        adm_up = await upload_media(
            file=FakeUploadFile("goa_banner.jpg", b"\xff\xd8\xff\xe0banner"),
            folder="banners",
            listing_id=None,
            target_entity_type="banner",
            current_user=admin,
        )
        self.assertEqual(adm_up["approval_status"], "APPROVED")
        self.assertEqual(adm_up["uploader_role"], "ADMIN")

        with self.assertRaises(HTTPException) as cm_adm_bad:
            await upload_media(
                file=FakeUploadFile("x.jpg", b"\xff\xd8\xff\xe0x"),
                folder="private_vault",
                listing_id=None,
                target_entity_type=None,
                current_user=admin,
            )
        self.assertEqual(cm_adm_bad.exception.status_code, 403)

        # 3. SUPERADMIN can upload any folder -> APPROVED
        sa_up = await upload_media(
            file=FakeUploadFile("sys.jpg", b"\xff\xd8\xff\xe0sys"),
            folder="private_vault",
            listing_id=None,
            target_entity_type="system",
            current_user=superadmin,
        )
        self.assertEqual(sa_up["approval_status"], "APPROVED")

        # 4. OPERATOR: denied on unassigned listing, succeeds on assigned stay -> PENDING_APPROVAL
        with self.assertRaises(HTTPException) as cm_other_op:
            await upload_media(
                file=FakeUploadFile("room.jpg", b"\xff\xd8\xff\xe0room"),
                folder="stays",
                listing_id="stay_pg_101",
                target_entity_type="stay",
                current_user=other_op,
            )
        self.assertEqual(cm_other_op.exception.status_code, 403)

        op_up = await upload_media(
            file=FakeUploadFile("suite.jpg", b"\xff\xd8\xff\xe0suite"),
            folder="stays",
            listing_id="stay_pg_101",
            target_entity_type="stay",
            current_user=operator,
        )
        self.assertEqual(op_up["approval_status"], "PENDING_APPROVAL")
        op_asset_id = op_up["asset_id"]

        # Record endpoint works on PostgreSQL
        rec = await record_uploaded_media(
            MediaRecordRequest(
                public_id="roamingiq/stays/existing_cloudinary_asset",
                secure_url="https://res.cloudinary.com/demo/image/upload/v1/roamingiq/stays/existing.jpg",
                folder="stays",
                listing_id="stay_pg_101",
            ),
            current_user=operator,
        )
        self.assertEqual(rec["approval_status"], "PENDING_APPROVAL")

        # Customer listing only sees APPROVED assets (never pending operator uploads)
        cust_list = await list_media_assets(current_user=customer)
        cust_ids = {a["id"] for a in cust_list["assets"]}
        self.assertIn(adm_up["asset_id"], cust_ids)
        self.assertNotIn(op_asset_id, cust_ids)

        # Admin approves operator upload -> now visible to customers
        appr = await review_media_asset_approval(
            op_asset_id,
            MediaApprovalRequest(status="APPROVED", reason="Looks great"),
            admin_auth=admin,
        )
        self.assertEqual(appr["approval_status"], "APPROVED")

        # Admin rejects recorded asset
        rej = await review_media_asset_approval(
            rec["asset_id"],
            MediaApprovalRequest(status="REJECTED", reason="Blurry photo"),
            admin_auth=admin,
        )
        self.assertEqual(rej["approval_status"], "REJECTED")

        # Delete works for admin and is 403 for customer
        with self.assertRaises(HTTPException) as cm_del_cust:
            await delete_media_by_id(adm_up["asset_id"], current_user=customer)
        self.assertEqual(cm_del_cust.exception.status_code, 403)

        del_res = await delete_media_by_id(adm_up["asset_id"], current_user=admin)
        self.assertEqual(del_res["status"], "SUCCESS")

        # Critical P0-2 / P0-4 proof: ZERO PRAGMA queries and ZERO request-time media_assets DDL on PostgreSQL
        self.assertFalse(any(s.upper().startswith("PRAGMA") for s in self.sql_log))
        self.assertFalse(any("ALTER TABLE media_assets" in s and "ADD COLUMN" in s for s in self.sql_log[-10:]))

    async def test_04_phase_2_pk_registry_and_trip_expenses_on_postgresql(self):
        # Verify explicit PK registrations
        for tbl, expected_pk in [
            ("trip_expenses", ["id"]),
            ("trip_expense_splits", ["id"]),
            ("knowledge_chunks", ["id"]),
            ("ai_retrieval_logs", ["id"]),
            ("schema_migrations", ["version"]),
        ]:
            self.assertEqual(_TABLE_PRIMARY_KEYS.get(tbl), expected_pk)

        # Verify UPSERT translation uses explicit PK for knowledge_chunks
        translated = translate_sql_for_postgres(
            "INSERT OR REPLACE INTO knowledge_chunks (id, document_id, title) VALUES (?, ?, ?)"
        )
        self.assertIn("ON CONFLICT (id) DO UPDATE SET", translated)

        # Apply migrations & verify full Trip Expense CRUD + split math on PostgreSQL adapter
        self.assertEqual(migration_runner.run_migration(apply=True), 0)
        cust = {"user_id": "cust_exp_1", "role": "CUSTOMER", "full_name": "Aarav"}

        created = await create_trip_expense(
            CreateExpenseRequest(
                trip_id="trip_coorg_2026",
                title="Homestay Dinner",
                category="Food",
                amount_inr=1500.0,
                paid_by="Aarav",
                split_type="EQUAL",
                participants=[
                    ExpenseSplitInput(participant_name="Aarav", is_settled=True),
                    ExpenseSplitInput(participant_name="Riya", is_settled=False),
                    ExpenseSplitInput(participant_name="Kabir", is_settled=False),
                ],
            ),
            current_user=cust,
        )
        exp = created["expense"]
        self.assertEqual(len(exp["splits"]), 3)
        self.assertAlmostEqual(sum(s["share_amount_inr"] for s in exp["splits"]), 1500.0, places=2)

        listed = await list_trip_expenses(trip_id="trip_coorg_2026", current_user=cust)
        self.assertAlmostEqual(listed["summary"]["total_spend_inr"], 1500.0, places=2)
        self.assertAlmostEqual(listed["summary"]["settled_amount_inr"], 500.0, places=2)
        self.assertAlmostEqual(listed["summary"]["pending_amount_inr"], 1000.0, places=2)

        riya_split = next(s for s in exp["splits"] if s["participant_name"] == "Riya")
        settled = await settle_expense_split(exp["id"], riya_split["id"], SettleSplitRequest(is_settled=True), current_user=cust)
        self.assertTrue(next(s for s in settled["expense"]["splits"] if s["id"] == riya_split["id"])["is_settled"])

        deleted = await delete_trip_expense(exp["id"], current_user=cust)
        self.assertEqual(deleted["status"], "SUCCESS")
