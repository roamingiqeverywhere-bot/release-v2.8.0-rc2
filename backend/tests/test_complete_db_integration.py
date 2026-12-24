import asyncio
import base64
import io
import json
import os
import shutil
import sqlite3
import tempfile
import time
import unittest
import zipfile
from pathlib import Path

from backend.app.core.config import settings
from backend.app.core.db import (
    connect,
    init_db,
    FRESH_START_EXAMPLE_DESTINATIONS,
    set_postgres_connection_factory_for_testing,
)
from backend.app.core.auth import HTTPException
from backend.app.services.destination_service import destination_service
from backend.app.services.excel_service import (
    excel_service,
    EXCEL_MODULES,
    build_xlsx_bytes,
    parse_xlsx_bytes,
)
from backend.app.services.knowledge_service import (
    knowledge_service,
    extract_text_from_document,
)
from backend.app.api.endpoints import (
    admin as admin_ep,
    destinations as dest_ep,
    itineraries as itin_ep,
    operators as op_ep,
    bus_routes as bus_ep,
    excel as excel_ep,
    knowledge as kb_ep,
)
from backend.database.migrations import migrate as migration_runner
from backend.scripts.backup_db import backup_sqlite, write_checksum_manifest
from backend.scripts.fresh_start_reset import (
    inspect_and_reset_sqlite,
    BANNED_SEEDED_DESTINATIONS,
    PRESERVED_CORE_TABLES,
)
from backend.tests.test_postgresql_blocker_resolution import (
    StrictPostgresConnection,
    PostgresDBAPIConnectionAdapter,
)


def _make_minimal_docx(paragraphs):
    buf = io.BytesIO()
    body_xml = "".join(
        f"<w:p><w:r><w:t>{p}</w:t></w:r></w:p>" for p in paragraphs
    )
    doc_xml = (
        '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
        '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">'
        f"<w:body>{body_xml}</w:body></w:document>"
    )
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("word/document.xml", doc_xml)
    return buf.getvalue()


def _make_minimal_pdf(text_line):
    escaped = text_line.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
    stream = f"BT /F1 12 Tf 72 720 Td ({escaped}) Tj ET".encode("latin-1")
    return (
        b"%PDF-1.4\n1 0 obj << /Length "
        + str(len(stream)).encode("ascii")
        + b" >>\nstream\n"
        + stream
        + b"\nendstream\nendobj\n%%EOF\n"
    )


class TestCompleteDbIntegration(unittest.IsolatedAsyncioTestCase):
    """End-to-end verification of RoamingIQ 2.5.0 Complete Database-Driven Integration."""

    def setUp(self):
        self._tmp_dir = tempfile.TemporaryDirectory()
        self._db_path = os.path.join(self._tmp_dir.name, "roamingiq_complete.db")
        self._orig_db = settings.DATABASE_PATH
        self._orig_db_url = getattr(settings, "DATABASE_URL", "")
        self._orig_env = settings.ENVIRONMENT
        self._orig_fresh = os.environ.get("ROAMINGIQ_FRESH_START_CLEAN")

        os.environ["ROAMINGIQ_FRESH_START_CLEAN"] = "1"
        settings.DATABASE_PATH = self._db_path
        settings.DATABASE_URL = ""
        settings.ENVIRONMENT = "development"
        init_db()

        self.admin_user = {"sub": "usr_admin", "user_id": "usr_admin", "role": "ADMIN", "email": "admin@roamingiq.app"}
        self.op_a = {"sub": "usr_op_a", "user_id": "usr_op_a", "operator_id": "op_alpha", "role": "OPERATOR", "email": "alpha@ops.app"}
        self.op_b = {"sub": "usr_op_b", "user_id": "usr_op_b", "operator_id": "op_beta", "role": "OPERATOR", "email": "beta@ops.app"}
        self.customer = {"sub": "usr_cust_1", "user_id": "usr_cust_1", "role": "CUSTOMER", "email": "traveler@gmail.com"}

        now = time.time()
        with connect() as c:
            c.execute(
                "INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at) VALUES (?,?,?,?,?,?,?,?)",
                ("usr_admin", "admin@roamingiq.app", "h", "s", "Platform Admin", "ADMIN", "ACTIVE", now),
            )
            c.execute(
                "INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at) VALUES (?,?,?,?,?,?,?,?)",
                ("usr_cust_1", "traveler@gmail.com", "h", "s", "Aarav Real", "CUSTOMER", "ACTIVE", now),
            )
            c.execute(
                "INSERT OR REPLACE INTO operators (id, business_name, category, contact_name, contact_email, password_hash, salt, status, created_at) VALUES (?,?,?,?,?,?,?,?,?)",
                ("op_alpha", "Alpha Eco Stays", "Hotel", "Alpha Lead", "alpha@ops.app", "h", "s", "APPROVED", now),
            )
            c.execute(
                "INSERT OR REPLACE INTO operators (id, business_name, category, contact_name, contact_email, password_hash, salt, status, created_at) VALUES (?,?,?,?,?,?,?,?,?)",
                ("op_beta", "Beta Travels", "Bus", "Beta Lead", "beta@ops.app", "h", "s", "APPROVED", now),
            )

    def tearDown(self):
        settings.DATABASE_PATH = self._orig_db
        settings.DATABASE_URL = self._orig_db_url
        settings.ENVIRONMENT = self._orig_env
        if self._orig_fresh is None:
            os.environ.pop("ROAMINGIQ_FRESH_START_CLEAN", None)
        else:
            os.environ["ROAMINGIQ_FRESH_START_CLEAN"] = self._orig_fresh
        self._tmp_dir.cleanup()

    def test_01_fresh_start_clean_catalog_and_reset_preserves_genuine_business_records(self):
        with connect() as c:
            dests = [dict(r) for r in c.execute("SELECT id, name, state, status FROM destinations").fetchall()]
            self.assertEqual(len(dests), 2)
            names_lower = {d["name"].lower() for d in dests}
            self.assertTrue(names_lower.isdisjoint(BANNED_SEEDED_DESTINATIONS))
            for tbl in ("packages", "activities", "stays", "itineraries", "private_bus_schedules", "knowledge_documents", "community_posts"):
                self.assertEqual(c.execute(f"SELECT COUNT(*) FROM {tbl}").fetchone()[0], 0, f"{tbl} must start empty")

            now = time.time()
            # Seed genuine business records across preserved tables + 1 synthetic demo user & post
            c.execute(
                "INSERT INTO users (id, email, password_hash, salt, full_name, role, status, created_at) VALUES ('demo_99','demo@example.com','h','s','Demo','CUSTOMER','ACTIVE',?)",
                (now,),
            )
            c.execute(
                "INSERT INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at) VALUES ('bk_real_1','usr_cust_1','op_alpha','stay_1','Real Stay','STAY',4500,'CONFIRMED','2026-12-10','REF9','Aarav Real',?)",
                (now,),
            )
            c.execute(
                "INSERT INTO direct_upi_transactions (id, booking_id, user_id, customer_name, upi_id, payee_name, amount_inr, reference_number, status, initiated_by, created_at) VALUES ('upi_1','bk_real_1','usr_cust_1','Aarav Real','merchant@upi','RoamingIQ',4500,'REF9','VERIFIED','usr_cust_1',?)",
                (now,),
            )
            c.execute(
                "INSERT INTO financial_ledger (id, booking_id, transaction_id, payment_method, amount_inr, transaction_type, reference_id, initiated_by, confirmed_by, created_at) VALUES ('led_1','bk_real_1','upi_1','DIRECT_UPI',4500,'CREDIT','UTR123','usr_cust_1','usr_admin',?)",
                (now,),
            )
            c.execute(
                "INSERT INTO invoices (id, invoice_number, booking_id, user_id, customer_name, item_title, category, base_amount_inr, tax_amount_inr, fee_amount_inr, total_amount_inr, payment_status, issued_at) VALUES ('inv_1','INV-1','bk_real_1','usr_cust_1','Aarav Real','Real Stay','STAY',4500,0,0,4500,'PAID',?)",
                (now,),
            )
            c.execute(
                "INSERT INTO support_threads (id, user_id, user_name, user_email, subject, status, created_at, updated_at) VALUES ('sup_1','usr_cust_1','Aarav Real','traveler@gmail.com','Booking Query','OPEN',?,?)",
                (now, now),
            )
            c.execute(
                "INSERT INTO media_assets (id, public_id, secure_url, folder, uploader_id, filename, mime_type, size_bytes, created_at) VALUES ('med_1','roamingiq/d/1','https://res.cloudinary.com/demo/1.jpg','destinations','usr_admin','1.jpg','image/jpeg',1024,?)",
                (now,),
            )
            c.execute(
                "INSERT INTO community_posts (id, user_id, author_name, author_handle, author_avatar, caption, created_at) VALUES ('post_demo','demo_99','Demo','@demo','','Synthetic post',?)",
                (now,),
            )

        backup_dir = Path(self._tmp_dir.name) / "backups"
        backup_dir.mkdir(exist_ok=True)
        self.assertTrue(backup_sqlite(self._db_path, backup_dir, "20261120_verify"))
        bkp = backup_dir / "roamingiq_backup_20261120_verify.db"
        write_checksum_manifest(bkp)

        report = inspect_and_reset_sqlite(
            self._db_path, execute=True, clean_catalog=True, backup_file=str(bkp)
        )
        self.assertEqual(report["example_destinations_seeded"], 2)
        self.assertEqual(report["deleted_rows"]["users_demo_only"], 1)
        self.assertEqual(report["deleted_rows"]["community_posts"], 1)

        # Verify ALL genuine business tables were strictly preserved
        for tbl in ("operators", "bookings", "direct_upi_transactions", "financial_ledger", "invoices", "support_threads", "media_assets"):
            self.assertEqual(report["preserved_counts_after"][tbl], report["preserved_counts_before"][tbl])
            self.assertGreaterEqual(report["preserved_counts_after"][tbl], 1)

    async def test_02_destinations_crud_publish_and_dependency_block(self):
        created = await dest_ep.create_or_upsert_destination_endpoint(
            {
                "name": "Coorg Coffee Highlands",
                "state": "Karnataka",
                "latitude": 12.3375,
                "longitude": 75.8069,
                "overview": "Misty hills and coffee estates.",
                "highlights": ["Abbey Falls", "Estate Trail"],
                "categories": ["Nature", "Hills"],
                "tags": ["coffee", "karnataka"],
                "status": "DRAFT",
            },
            admin_auth=self.admin_user,
        )
        dest_id = created["destination"]["id"]
        self.assertEqual(created["destination"]["status"], "DRAFT")

        # Draft destination must NOT appear in public User App listing
        pub_list = await dest_ep.list_destinations_endpoint(
            search=None, category=None, status=None, include_drafts=False, limit=50, offset=0, authorization=None
        )
        self.assertNotIn(dest_id, [d["id"] for d in pub_list])

        # Publish destination -> appears in User App listing
        await dest_ep.update_destination_status_endpoint(dest_id, {"status": "PUBLISHED"}, admin_auth=self.admin_user)
        pub_list2 = await dest_ep.list_destinations_endpoint(
            search=None, category=None, status=None, include_drafts=False, limit=50, offset=0, authorization=None
        )
        self.assertIn(dest_id, [d["id"] for d in pub_list2])

        # Attach a published itinerary referencing this destination
        itin_res = await itin_ep.create_itinerary(
            {
                "title": "Coorg 2-Day Plantation Trail",
                "destination_id": dest_id,
                "destination_name": "Coorg Coffee Highlands",
                "duration_days": 2,
                "summary": "Guided plantation and waterfall route.",
                "days": [
                    {"day_number": 1, "title": "Arrival & Estate Walk", "activities": ["Coffee Tasting"], "timings": "09:00-17:00"},
                    {"day_number": 2, "title": "Abbey Falls & Departure", "activities": ["Waterfall Hike"], "timings": "08:00-14:00"},
                ],
                "status": "PUBLISHED",
            },
            admin_auth=self.admin_user,
        )
        itin_id = itin_res["itinerary"]["id"]

        # User App fetches published itineraries
        pub_itins = await itin_ep.list_itineraries(
            destination_id=dest_id, status=None, include_drafts=False, limit=50, offset=0, authorization=None
        )
        self.assertEqual(pub_itins["total"], 1)
        self.assertEqual(len(pub_itins["itineraries"][0]["days"]), 2)

        # Dependency check MUST block deleting destination while itinerary references it (409)
        with self.assertRaises(HTTPException) as ctx:
            await dest_ep.delete_destination_endpoint(dest_id, admin_auth=self.admin_user)
        self.assertEqual(ctx.exception.status_code, 409)

        # Delete itinerary first -> destination delete now succeeds
        await itin_ep.delete_itinerary(itin_id, admin_auth=self.admin_user)
        del_res = await dest_ep.delete_destination_endpoint(dest_id, admin_auth=self.admin_user)
        self.assertEqual(del_res["status"], "SUCCESS")

    async def test_03_admin_branding_reports_and_operator_approval_rbac(self):
        # Branding persists to DB and is readable publicly
        await admin_ep.update_admin_branding(
            {"brand_name": "RoamingIQ Pro", "tagline": "Explore Real India", "primary_color_hex": "#F28C28"},
            admin_auth=self.admin_user,
        )
        pub_brand = await admin_ep.get_public_branding()
        self.assertEqual(pub_brand["branding"]["brand_name"], "RoamingIQ Pro")
        self.assertEqual(pub_brand["branding"]["tagline"], "Explore Real India")

        # Operator creates a new stay -> must enter PENDING_APPROVAL (not visible to public User App yet)
        stay_res = await op_ep.create_or_upsert_stay(
            op_ep.StayUpsertRequest(
                name="Alpha Forest Lodge",
                category="Eco Resort",
                location="Sahyadri Ridge",
                destination="Sahyadri Valley Reserve",
                price_per_night_inr=4200,
                available_rooms=6,
                status="PUBLISHED",
            ),
            current_user=self.op_a,
        )
        stay_id = stay_res["stay"]["id"]
        self.assertEqual(stay_res["stay"]["approval_status"], "PENDING_APPROVAL")

        public_stays_before = await op_ep.list_stays(
            destination=None, category=None, operator_id=None, search=None, include_pending=False, limit=50, offset=0
        )
        self.assertEqual(public_stays_before["total"], 0)

        # Operator B cannot mutate Operator A's stay availability (403)
        with self.assertRaises(op_ep.HTTPException) as ctx_forb:
            await op_ep.update_operator_stay_availability(stay_id, {"available_rooms": 2}, current_user=self.op_b)
        self.assertEqual(ctx_forb.exception.status_code, 403)

        # Admin approves stay -> becomes visible to public User App
        await admin_ep.approve_or_reject_operator_stay(stay_id, {"decision": "APPROVED"}, admin_auth=self.admin_user)
        public_stays_after = await op_ep.list_stays(
            destination=None, category=None, operator_id=None, search=None, include_pending=False, limit=50, offset=0
        )
        self.assertEqual(public_stays_after["total"], 1)
        self.assertEqual(public_stays_after["stays"][0]["id"], stay_id)

        # Operator creates a new transport schedule -> PENDING_APPROVAL -> Admin approves -> visible
        bus_res = await bus_ep.upsert_bus_schedule(
            bus_ep.BusScheduleUpsertRequest(
                operator_name="Beta Express",
                origin="Pune",
                destination="Nashik",
                bus_type="AC Seater",
                price_inr=650,
                total_seats=32,
                available_seats=20,
            ),
            current_user=self.op_b,
        )
        sched_id = bus_res["schedule"]["id"]
        self.assertEqual(bus_res["schedule"]["approval_status"], "PENDING_APPROVAL")
        self.assertFalse(bus_res["schedule"]["is_active"])

        pub_buses_before = await bus_ep.list_all_bus_schedules(
            origin=None, destination=None, operator_id=None, include_pending=False, limit=50, offset=0
        )
        self.assertEqual(pub_buses_before["total_results"], 0)

        await admin_ep.approve_or_reject_operator_bus_schedule(sched_id, {"decision": "APPROVED"}, admin_auth=self.admin_user)
        pub_buses_after = await bus_ep.list_all_bus_schedules(
            origin=None, destination=None, operator_id=None, include_pending=False, limit=50, offset=0
        )
        self.assertEqual(pub_buses_after["total_results"], 1)

        # Operator availability update & reports
        await op_ep.update_operator_stay_availability(stay_id, {"available_rooms": 3}, current_user=self.op_a)
        inv = await op_ep.get_operator_inventory(current_user=self.op_a)
        self.assertEqual(len(inv["stays"]), 1)
        self.assertEqual(inv["stays"][0]["available_rooms"], 3)

        # Admin Reports + CSV/XLSX Export
        rep = await admin_ep.get_business_reports()
        self.assertGreaterEqual(rep["destinations_count"], 2)
        self.assertEqual(rep["stays_count"], 1)
        csv_resp = await admin_ep.export_business_reports(format="csv")
        self.assertIn("destinations_count", csv_resp["content"])
        xlsx_resp = await admin_ep.export_business_reports(format="xlsx")
        self.assertEqual(xlsx_resp["format"], "xlsx")
        self.assertGreater(xlsx_resp["size_bytes"], 100)

    async def test_04_excel_templates_preview_duplicate_protection_atomic_import_and_export(self):
        # 1. Verify all 6 templates build valid parseable .xlsx workbooks
        for mod in EXCEL_MODULES:
            fname, raw = excel_service.generate_template(mod)
            self.assertTrue(fname.endswith(".xlsx"))
            self.assertTrue(raw.startswith(b"PK"))
            headers, rows = parse_xlsx_bytes(raw)
            self.assertGreaterEqual(len(headers), 4)
            self.assertEqual(len(rows), 1)

        # 2. Custom column mapping + preview + duplicate protection (SKIP default, REJECT, explicit UPDATE)
        xlsx_bytes = build_xlsx_bytes(
            "Destinations",
            ["dest_code", "place_name", "region_state", "summary_text", "publish_state"],
            [
                ["dest_excel_01", "Wayanad Cloud Forest", "Kerala", "Rainforest sanctuary.", "PUBLISHED"],
                ["dest_sahyadri_reserve", "Sahyadri Valley Reserve", "Maharashtra", "Attempt overwrite", "PUBLISHED"],
            ],
        )
        mapping = {
            "dest_code": "id",
            "place_name": "name",
            "region_state": "state",
            "summary_text": "overview",
            "publish_state": "status",
        }
        prev = excel_service.preview_import("destinations", xlsx_bytes, column_mapping=mapping, conflict_policy="SKIP")
        self.assertEqual(prev["total_rows"], 2)
        self.assertEqual(prev["ready_to_insert"], 1)
        self.assertEqual(prev["duplicates_to_skip"], 1)
        self.assertEqual(prev["error_rows"], 0)

        # Import with SKIP -> inserts Wayanad, NEVER silently overwrites Sahyadri
        imp = excel_service.execute_import(
            "destinations", xlsx_bytes, filename="dests.xlsx", actor_id="usr_admin",
            column_mapping=mapping, conflict_policy="SKIP", atomic=True
        )
        self.assertEqual(imp["inserted_rows"], 1)
        self.assertEqual(imp["skipped_rows"], 1)
        self.assertEqual(imp["updated_rows"], 0)
        sahyadri = destination_service.get_destination("dest_sahyadri_reserve")
        self.assertNotEqual(sahyadri["overview"], "Attempt overwrite")

        # Atomic rollback when a row has missing required field
        bad_xlsx = build_xlsx_bytes(
            "Destinations",
            ["id", "name", "state", "status"],
            [
                ["dest_atomic_ok", "Silent Valley", "Kerala", "PUBLISHED"],
                ["dest_atomic_bad", "", "", "PUBLISHED"],  # missing required name & state
            ],
        )
        bad_imp = excel_service.execute_import(
            "destinations", bad_xlsx, filename="bad.xlsx", actor_id="usr_admin", atomic=True
        )
        self.assertEqual(bad_imp["status"], "FAILED_ROLLED_BACK")
        with connect() as c:
            self.assertIsNone(c.execute("SELECT id FROM destinations WHERE id='dest_atomic_ok'").fetchone())
        self.assertEqual(destination_service.get_destination("dest_atomic_ok")["status"], "UNPUBLISHED")

        # Export live DB destinations back to .xlsx
        exp_name, exp_bytes, exp_count = excel_service.export_module("destinations")
        self.assertTrue(exp_name.endswith(".xlsx"))
        self.assertGreaterEqual(exp_count, 3)
        _, exp_rows = parse_xlsx_bytes(exp_bytes)
        exp_ids = {r["id"] for r in exp_rows}
        self.assertIn("dest_excel_01", exp_ids)
        self.assertIn("dest_sahyadri_reserve", exp_ids)

        # Verify import job history persisted
        hist = excel_service.list_history(limit=20)
        self.assertGreaterEqual(len(hist), 2)

    async def test_05_ai_knowledge_multiformat_upload_dedupe_toggle_reprocess_and_rag(self):
        # 1. TXT upload + duplicate hash protection
        txt_bytes = b"Sahyadri Valley Reserve permit rules: eco-passes are issued at the north gate from 06:00 AM."
        up1 = await kb_ep.knowledge_upload_document(
            {
                "title": "Sahyadri Eco Permit Guide",
                "filename": "sahyadri_permits.txt",
                "file_base64": base64.b64encode(txt_bytes).decode("ascii"),
                "category": "PERMITS",
                "region": "Maharashtra",
                "tags": ["sahyadri", "permits"],
                "chunk_size": 300,
            },
            admin_auth=self.admin_user,
        )
        self.assertEqual(up1["status"], "SUCCESS")
        doc_id = up1["id"]
        self.assertEqual(up1["version"], 1)
        self.assertGreaterEqual(up1["chunk_count"], 1)

        # Re-uploading identical content without allow_duplicate/replace_existing -> DUPLICATE_SKIPPED
        dup = await kb_ep.knowledge_upload_document(
            {
                "title": "Duplicate Attempt",
                "filename": "dup.txt",
                "file_base64": base64.b64encode(txt_bytes).decode("ascii"),
            },
            admin_auth=self.admin_user,
        )
        self.assertEqual(dup["status"], "DUPLICATE_SKIPPED")
        self.assertTrue(dup["duplicate_detected"])

        # 2. DOCX, XLSX, and PDF extraction + upload
        docx_bytes = _make_minimal_docx(["Malabar Backwater Trail houseboat check-in starts at 12:00 PM at Kumarakom jetty."])
        up_docx = await kb_ep.knowledge_upload_document(
            {"title": "Malabar Houseboat Rules", "filename": "malabar.docx", "file_base64": base64.b64encode(docx_bytes).decode("ascii"), "category": "STAY_POLICY"},
            admin_auth=self.admin_user,
        )
        self.assertEqual(up_docx["status"], "SUCCESS")
        self.assertEqual(up_docx["file_format"], "docx")

        pdf_bytes = _make_minimal_pdf("Konkan coastal monsoon advisory: carry waterproof gear between June and September.")
        up_pdf = await kb_ep.knowledge_upload_document(
            {"title": "Monsoon Safety PDF", "filename": "monsoon.pdf", "file_base64": base64.b64encode(pdf_bytes).decode("ascii"), "category": "SAFETY"},
            admin_auth=self.admin_user,
        )
        self.assertEqual(up_pdf["status"], "SUCCESS")
        self.assertEqual(up_pdf["file_format"], "pdf")

        xlsx_kb = build_xlsx_bytes("Tips", ["Topic", "Guidance"], [["Emergency", "Dial 112 across all Indian states."]])
        text_xlsx, fmt_xlsx = extract_text_from_document("tips.xlsx", xlsx_kb)
        self.assertEqual(fmt_xlsx, "xlsx")
        self.assertIn("112", text_xlsx)

        # 3. Grounded RAG retrieval finds enabled doc
        rag1 = knowledge_service.retrieve_grounded_context("Sahyadri eco-passes north gate", destination="Sahyadri")
        self.assertTrue(rag1["grounded"])
        self.assertIn(doc_id, [d["id"] for d in rag1["knowledge_documents"]])

        # 4. Disable document -> excluded from RAG retrieval
        await kb_ep.knowledge_toggle_document(doc_id, {"is_enabled": False}, admin_auth=self.admin_user)
        rag2 = knowledge_service.retrieve_grounded_context("eco-passes north gate")
        self.assertNotIn(doc_id, [d["id"] for d in rag2["knowledge_documents"]])

        # 5. Re-enable & reprocess -> version increments to 2
        await kb_ep.knowledge_toggle_document(doc_id, {"is_enabled": True}, admin_auth=self.admin_user)
        rep = await kb_ep.knowledge_reprocess_document(doc_id, {"chunk_size": 250}, admin_auth=self.admin_user)
        self.assertEqual(rep["version"], 2)

    async def test_06_postgresql_adapter_migration_003_and_full_crud_parity(self):
        """Runs Migration 001->002->003 and key DB operations through StrictPostgresConnection adapter."""
        pg_backing = sqlite3.connect(":memory:")
        sql_log = []
        orig_url = settings.DATABASE_URL

        try:
            settings.DATABASE_URL = "postgresql://test_user:secret@127.0.0.1:5432/roamingiq_complete_pg_test"
            set_postgres_connection_factory_for_testing(
                lambda dsn: PostgresDBAPIConnectionAdapter(StrictPostgresConnection(pg_backing, sql_log))
            )

            # Apply all 3 migrations (001, 002, 003) on strict PostgreSQL dialect
            rc = migration_runner.run_migration(apply=True)
            self.assertEqual(rc, 0)

            # Re-run must be idempotent
            rc2 = migration_runner.run_migration(apply=True)
            self.assertEqual(rc2, 0)

            # Verify Migration 001..006 tables & columns exist in strict PG schema
            with connect() as c:
                applied = migration_runner.get_applied_migrations(c)
                self.assertEqual(list(applied.keys()), ["001", "002", "003", "004", "005", "006", "007", "008", "009", "010", "011", "012", "013", "014", "015", "016", "017"])

            # Verify Destinations + Knowledge + Excel work under strict PostgreSQL dialect
            saved_dest = destination_service.upsert_destination({
                "id": "dest_pg_verify",
                "name": "Ziro Pine Valley",
                "state": "Arunachal Pradesh",
                "latitude": 27.5449,
                "longitude": 93.8197,
                "status": "PUBLISHED",
            })
            self.assertEqual(saved_dest["id"], "dest_pg_verify")
            self.assertEqual(destination_service.get_destination("dest_pg_verify")["state"], "Arunachal Pradesh")

            kb_res = knowledge_service.upload_document(
                title="Ziro Inner Line Permit",
                filename="ziro_ilp.txt",
                raw_bytes=b"Visitors to Ziro Valley require an Inner Line Permit issued online.",
                category="PERMITS",
                region="Arunachal Pradesh",
            )
            self.assertEqual(kb_res["status"], "SUCCESS")
            found = knowledge_service.search_documents("Inner Line Permit Ziro")
            self.assertEqual(len(found), 1)
        finally:
            set_postgres_connection_factory_for_testing(None)
            settings.DATABASE_URL = orig_url
            pg_backing.close()


if __name__ == "__main__":
    unittest.main()
