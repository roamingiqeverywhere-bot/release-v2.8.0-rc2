import asyncio
import os
import shutil
import tempfile
import time
import unittest
from pathlib import Path

from backend.app.api.endpoints.admin import (
    AdminCreditAdjustRequest,
    CommunityModerationRequest,
    admin_adjust_credits,
    get_admin_credits_ledger,
    moderate_community_post,
)
from backend.app.api.endpoints.expenses import (
    CreateExpenseRequest,
    ExpenseSplitInput,
    SettleSplitRequest,
    create_trip_expense,
    delete_trip_expense,
    get_trip_expenses_summary,
    list_trip_expenses,
    settle_expense_split,
)
from backend.app.api.endpoints.knowledge import (
    knowledge_delete_document,
    knowledge_list_documents,
    knowledge_rag_preview,
    knowledge_reindex,
    knowledge_upsert,
    update_knowledge_document_status,
)
from backend.app.api.endpoints.media import (
    MediaApprovalRequest,
    MediaRecordRequest,
    list_media_assets,
    record_uploaded_media,
    review_media_asset_approval,
)
from backend.app.api.endpoints.payments import (
    AdminDirectUpiVerifyRequest,
    admin_verify_direct_upi_payment,
)
from backend.app.core.auth import HTTPException, create_jwt_token
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.app.models.schemas import KnowledgeDocument
from backend.app.services.ai_service import ai_service
from backend.app.services.knowledge_service import knowledge_service
from backend.scripts.backup_db import backup_sqlite, write_checksum_manifest
from backend.scripts.fresh_start_reset import inspect_and_reset_sqlite


class TestFreshStartBlueprintBackend(unittest.TestCase):
    """
    Isolated local SQLite test suite validating Phases 1–7 of the RoamingIQ Fresh Start Blueprint:
    1. Safe dry-run + verified-backup isolated clean-start DB reset (preserves admins/real users).
    2. Strict 4-role Cloudinary media RBAC (SUPERADMIN, ADMIN, OPERATOR assigned-only + approval, CUSTOMER blocked).
    3. Admin CMS fixes: F1 Admin Direct UPI verify/reject, F3 Moderation enum normalization (DISMISS/WARN/REMOVE/HIDE),
       F6 Server-backed credit wallet ledger.
    4. Trip Expense Tracker & Split Calculator CRUD + equal/custom splits + settlement math.
    5. PostgreSQL/SQLite RAG Knowledge Base CRUD, chunking, reindex, live catalog retrieval, and zero-hallucination guard.
    """

    def setUp(self):
        self._orig_db = settings.DATABASE_PATH
        self._orig_db_url = getattr(settings, "DATABASE_URL", "")
        self._orig_env = settings.ENVIRONMENT
        self._orig_jwt = settings.JWT_SECRET_KEY

        self._tmp = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        self._tmp.close()
        self._backup_dir = tempfile.mkdtemp(prefix="roamingiq_bkp_")

        settings.DATABASE_PATH = self._tmp.name
        if hasattr(settings, "DATABASE_URL"):
            settings.DATABASE_URL = ""
        settings.ENVIRONMENT = "preview"
        settings.JWT_SECRET_KEY = "unit-test-fresh-start-blueprint-secret"

        init_db()
        now = time.time()
        with connect() as c:
            users = [
                ("usr_super", "super@roamingiq.in", "Super Admin", "SUPERADMIN"),
                ("usr_admin", "admin@roamingiq.in", "Ops Admin", "ADMIN"),
                ("usr_op_a", "op_a@roamingiq.in", "Konkan Villa Host", "OPERATOR"),
                ("usr_op_b", "op_b@roamingiq.in", "Other Host", "OPERATOR"),
                ("usr_cust", "real.traveller@gmail.com", "Real Traveller", "CUSTOMER"),
                ("demo_explorer", "demo.user@example.com", "Demo Account", "DEMO_EXPLORER"),
            ]
            for uid, email, name, role in users:
                c.execute(
                    """
                    INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                    VALUES (?, ?, 'hash', 'salt', ?, '', ?, 'ACTIVE', ?)
                    """,
                    (uid, email, name, role, now),
                )
            # Assign a stay listing specifically to usr_op_a
            c.execute(
                """
                INSERT OR REPLACE INTO stays
                (id, operator_id, name, category, location, destination, price_per_night_inr, rating, image_url, status, created_at, updated_at)
                VALUES ('stay_konkan_01', 'usr_op_a', 'Konkan Sea Breeze Villa', 'Villa', 'Murud, Dapoli', 'Dapoli', 4500, 4.8, 'https://res.cloudinary.com/demo/image/upload/stay.jpg', 'PUBLISHED', ?, ?)
                """,
                (now, now),
            )

        self.superadmin = {"user_id": "usr_super", "sub": "usr_super", "email": "super@roamingiq.in", "role": "SUPERADMIN", "is_admin": True}
        self.admin = {"user_id": "usr_admin", "sub": "usr_admin", "email": "admin@roamingiq.in", "role": "ADMIN", "is_admin": True}
        self.op_a = {"user_id": "usr_op_a", "sub": "usr_op_a", "email": "op_a@roamingiq.in", "role": "OPERATOR", "is_admin": False}
        self.op_b = {"user_id": "usr_op_b", "sub": "usr_op_b", "email": "op_b@roamingiq.in", "role": "OPERATOR", "is_admin": False}
        self.customer = {"user_id": "usr_cust", "sub": "usr_cust", "email": "real.traveller@gmail.com", "role": "CUSTOMER", "is_admin": False}
        self.admin_token = create_jwt_token({
            "sub": "usr_admin",
            "user_id": "usr_admin",
            "email": "admin@roamingiq.in",
            "role": "ADMIN",
            "full_name": "Ops Admin",
        })

    def tearDown(self):
        settings.DATABASE_PATH = self._orig_db
        if hasattr(settings, "DATABASE_URL"):
            settings.DATABASE_URL = self._orig_db_url
        settings.ENVIRONMENT = self._orig_env
        settings.JWT_SECRET_KEY = self._orig_jwt
        try:
            os.unlink(self._tmp.name)
        except OSError:
            pass
        shutil.rmtree(self._backup_dir, ignore_errors=True)

    # 1. PHASE 1 & 2 — Safe Dry-Run + Verified-Backup Clean-Start Reset on Isolated DB
    def test_01_safe_fresh_start_reset_preserves_real_accounts_and_requires_backup(self):
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
                VALUES ('bk_test_1', 'usr_cust', 'usr_op_a', 'pkg_1', 'Real Customer Booking', 'PACKAGE', 5000, 'CONFIRMED', '2026-12-01', 'REF1', 'Real User', ?)
                """,
                (now,),
            )

        # Dry run must not delete anything and must strictly classify bookings as preserved
        dry = inspect_and_reset_sqlite(self._tmp.name, execute=False, clean_catalog=False)
        self.assertEqual(dry["mode"], "DRY_RUN")
        self.assertEqual(dry["preserved_counts_before"]["bookings"], 1)
        self.assertNotIn("bookings", dry["clean_counts_before"])
        self.assertEqual(len(dry["demo_users_matched"]), 1)
        self.assertEqual(dry["demo_users_matched"][0]["id"], "demo_explorer")
        self.assertGreaterEqual(dry["preserved_users_count"], 5)

        # Execute without backup must be refused
        with self.assertRaises(ValueError):
            inspect_and_reset_sqlite(self._tmp.name, execute=True, backup_file=None)

        # Create verified backup with checksum manifest
        ok = backup_sqlite(self._tmp.name, Path(self._backup_dir), "20261119_test")
        self.assertTrue(ok)
        bkp_file = Path(self._backup_dir) / "roamingiq_backup_20261119_test.db"
        write_checksum_manifest(bkp_file)

        # Execute reset with verified backup
        res = inspect_and_reset_sqlite(self._tmp.name, execute=True, clean_catalog=False, backup_file=str(bkp_file))
        self.assertEqual(res["mode"], "EXECUTE")
        self.assertTrue(res["backup_verification"]["ok"])
        self.assertEqual(res["preserved_counts_after"]["bookings"], 1)
        self.assertEqual(res["deleted_rows"]["users_demo_only"], 1)

        with connect() as c:
            remaining_ids = {r["id"] for r in c.execute("SELECT id FROM users").fetchall()}
            self.assertIn("usr_super", remaining_ids)
            self.assertIn("usr_admin", remaining_ids)
            self.assertIn("usr_cust", remaining_ids)
            self.assertNotIn("demo_explorer", remaining_ids)
            self.assertEqual(c.execute("SELECT COUNT(*) FROM bookings").fetchone()[0], 1)

    # 2. PHASE 3 — Strict 4-Role Cloudinary Media Upload RBAC
    def test_02_strict_four_role_media_upload_rbac(self):
        # CUSTOMER strictly blocked (403)
        with self.assertRaises(HTTPException) as ctx:
            asyncio.run(record_uploaded_media(
                MediaRecordRequest(
                    public_id="roamingiq/destinations/cust_attempt",
                    secure_url="https://res.cloudinary.com/demo/image/upload/cust.jpg",
                    folder="destinations",
                ),
                current_user=self.customer,
            ))
        self.assertEqual(ctx.exception.status_code, 403)

        # ADMIN allowed on approved content folder -> APPROVED
        admin_res = asyncio.run(record_uploaded_media(
            MediaRecordRequest(
                public_id="roamingiq/destinations/konkan_hero",
                secure_url="https://res.cloudinary.com/demo/image/upload/konkan.jpg",
                folder="destinations",
            ),
            current_user=self.admin,
        ))
        self.assertEqual(admin_res["approval_status"], "APPROVED")

        # OPERATOR blocked on non-property folder (403)
        with self.assertRaises(HTTPException) as ctx_folder:
            asyncio.run(record_uploaded_media(
                MediaRecordRequest(
                    public_id="roamingiq/banners/op_banner",
                    secure_url="https://res.cloudinary.com/demo/image/upload/b.jpg",
                    folder="banners",
                    listing_id="stay_konkan_01",
                ),
                current_user=self.op_a,
            ))
        self.assertEqual(ctx_folder.exception.status_code, 403)

        # OPERATOR blocked on listing owned by another operator (403)
        with self.assertRaises(HTTPException) as ctx_owner:
            asyncio.run(record_uploaded_media(
                MediaRecordRequest(
                    public_id="roamingiq/stays/other_op",
                    secure_url="https://res.cloudinary.com/demo/image/upload/o.jpg",
                    folder="stays",
                    listing_id="stay_konkan_01",
                ),
                current_user=self.op_b,
            ))
        self.assertEqual(ctx_owner.exception.status_code, 403)

        # OPERATOR allowed on OWN assigned listing -> PENDING_APPROVAL
        op_res = asyncio.run(record_uploaded_media(
            MediaRecordRequest(
                public_id="roamingiq/stays/stay_konkan_01_img1",
                secure_url="https://res.cloudinary.com/demo/image/upload/villa1.jpg",
                folder="stays",
                listing_id="stay_konkan_01",
            ),
            current_user=self.op_a,
        ))
        self.assertEqual(op_res["approval_status"], "PENDING_APPROVAL")
        self.assertEqual(op_res["target_entity_id"], "stay_konkan_01")

        # Customer listing hides PENDING_APPROVAL assets
        cust_list = asyncio.run(list_media_assets(folder="stays", current_user=self.customer))
        self.assertEqual(cust_list["total"], 0)

        # Admin approves operator asset -> becomes visible to customer
        appr = asyncio.run(review_media_asset_approval(
            op_res["asset_id"],
            MediaApprovalRequest(status="APPROVED", reason="Verified property photo"),
            admin_auth=self.admin,
        ))
        self.assertEqual(appr["approval_status"], "APPROVED")
        cust_list_after = asyncio.run(list_media_assets(folder="stays", current_user=self.customer))
        self.assertEqual(cust_list_after["total"], 1)

    # 3. PHASE 4 — F1 Admin Direct UPI Verify & Reject
    def test_03_admin_direct_upi_verify_and_reject(self):
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
                VALUES ('bk_upi_1', 'usr_cust', 'usr_op_a', 'pkg_goa', 'Goa Escape', 'PACKAGE', 7500, 'AWAITING_UPI_VERIFICATION', '2026-12-10', 'REF_UPI1', 'Real Traveller', ?)
                """,
                (now,),
            )
            c.execute(
                """
                INSERT INTO direct_upi_transactions
                (id, booking_id, user_id, customer_name, upi_id, payee_name, amount_inr, reference_number, utr_number, status, initiated_by, created_at)
                VALUES ('upi_txn_1', 'bk_upi_1', 'usr_cust', 'Real Traveller', 'wanve.akash.63-2@okhdfcbank', 'RoamingIQ', 7500, 'REF_UPI1', 'UTR429001122334', 'AWAITING_UPI_VERIFICATION', 'usr_cust', ?)
                """,
                (now,),
            )
            c.execute(
                """
                INSERT INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
                VALUES ('bk_upi_2', 'usr_cust', 'usr_op_a', 'pkg_goa', 'Goa Escape 2', 'PACKAGE', 4500, 'AWAITING_UPI_VERIFICATION', '2026-12-12', 'REF_UPI2', 'Real Traveller', ?)
                """,
                (now,),
            )
            c.execute(
                """
                INSERT INTO direct_upi_transactions
                (id, booking_id, user_id, customer_name, upi_id, payee_name, amount_inr, reference_number, utr_number, status, initiated_by, created_at)
                VALUES ('upi_txn_2', 'bk_upi_2', 'usr_cust', 'Real Traveller', 'wanve.akash.63-2@okhdfcbank', 'RoamingIQ', 4500, 'REF_UPI2', 'UTR9988776655', 'AWAITING_UPI_VERIFICATION', 'usr_cust', ?)
                """,
                (now,),
            )

        # Retired Direct UPI admin verification endpoints must return HTTP 410 Gone
        # without mutating historical bookings or financial ledger records.
        with self.assertRaises(HTTPException) as cm_app:
            asyncio.run(admin_verify_direct_upi_payment(
                "upi_txn_1",
                AdminDirectUpiVerifyRequest(action="APPROVE", utr_number="UTR429001122334", credited_amount_inr=7500, notes="Bank credit confirmed"),
                authorization=f"Bearer {self.admin_token}",
            ))
        self.assertEqual(cm_app.exception.status_code, 410)

        with self.assertRaises(HTTPException) as cm_rej:
            asyncio.run(admin_verify_direct_upi_payment(
                "upi_txn_2",
                AdminDirectUpiVerifyRequest(action="REJECT", notes="UTR not credited in HDFC statement"),
                authorization=f"Bearer {self.admin_token}",
            ))
        self.assertEqual(cm_rej.exception.status_code, 410)

        # Verify historical records remain untouched and readable in read-only mode
        from backend.app.api.endpoints.payments import get_direct_upi_transaction_status, list_direct_upi_transactions
        hist_list = asyncio.run(list_direct_upi_transactions(current_user=self.admin))
        self.assertGreaterEqual(len(hist_list["transactions"]), 2)
        hist_tx1 = asyncio.run(get_direct_upi_transaction_status("upi_txn_1", current_user=self.admin))
        self.assertEqual(hist_tx1["transaction_id"], "upi_txn_1")
        self.assertEqual(hist_tx1["booking_status"], "AWAITING_UPI_VERIFICATION")

        with connect() as c:
            self.assertEqual(c.execute("SELECT COUNT(*) FROM financial_ledger WHERE booking_id IN ('bk_upi_1','bk_upi_2')").fetchone()[0], 0)

        # Active PayPur admin reconciliation settles atomically with invoice & ledger entry
        from unittest.mock import patch
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import admin_reconcile_paypur_transaction

        orig_key = settings.PAYPUR_API_KEY
        settings.PAYPUR_API_KEY = "test_paypur_key_fresh"
        try:
            with connect() as c:
                c.execute(
                    """
                    INSERT INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
                    VALUES ('bk_pp_1', 'usr_cust', 'usr_op_a', 'pkg_goa', 'Goa Escape PayPur', 'PACKAGE', 7500, 'PAYMENT_PENDING', '2026-12-10', 'REF_PP1', 'Real Traveller', ?)
                    """,
                    (now,),
                )
                c.execute(
                    """
                    INSERT INTO paypur_transactions (
                        id, order_id, booking_id, user_id, amount_inr, currency,
                        product_info, firstname, email, phone, pay_url, cancel_token,
                        status, verification_status, created_at, updated_at
                    ) VALUES ('pp_tx_1', 'pp_ord_fresh_1', 'bk_pp_1', 'usr_cust', 7500.0, 'INR',
                              'Goa Escape PayPur', 'Real', 'cust@roamingiq.test', '9999999999',
                              'https://upi.paypur.in/pay/1', 'tok_1', 'INITIATED', 'PENDING_VERIFICATION', ?, ?)
                    """,
                    (now, now),
                )
            with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "PP_TXN_FRESH_1", "order_id": "pp_ord_fresh_1", "amount": "7500.00"}):
                settled = asyncio.run(admin_reconcile_paypur_transaction(
                    "pp_ord_fresh_1",
                    authorization=f"Bearer {self.admin_token}",
                ))
            self.assertEqual(settled["status"], "SUCCESS")
            self.assertEqual(settled["booking_status"], "CONFIRMED")
            self.assertIsNotNone(settled["invoice"])
            self.assertIsNotNone(settled["ledger_entry"])
        finally:
            settings.PAYPUR_API_KEY = orig_key

    # 4. PHASE 4 — F3 Moderation Action Normalization & F6 Credit Wallet Ledger
    def test_04_moderation_normalization_and_credit_wallet_ledger(self):
        now = time.time()
        with connect() as c:
            c.execute(
                """
                INSERT INTO community_posts (id, user_id, author_name, author_handle, author_avatar, caption, destination_tag, status, is_reported, created_at)
                VALUES ('post_mod_1', 'usr_cust', 'Real Traveller', '@real', '', 'Sunset view', 'Goa', 'ACTIVE', 1, ?)
                """,
                (now,),
            )
            c.execute(
                """
                INSERT INTO content_reports (id, reporter_id, target_type, target_id, reason, status, created_at)
                VALUES ('rep_1', 'usr_op_a', 'POST', 'post_mod_1', 'Spam check', 'OPEN', ?)
                """,
                (now,),
            )

        # Previously broken "DISMISS" and "WARN" now succeed cleanly
        r_dismiss = asyncio.run(moderate_community_post(
            "post_mod_1",
            CommunityModerationRequest(action="DISMISS", reason="False alarm"),
            admin_auth=self.admin,
        ))
        self.assertEqual(r_dismiss["action"], "DISMISS_REPORT")
        self.assertEqual(r_dismiss["new_status"], "ACTIVE")

        r_warn = asyncio.run(moderate_community_post(
            "post_mod_1",
            CommunityModerationRequest(action="WARN", reason="Please follow guidelines"),
            admin_auth=self.admin,
        ))
        self.assertEqual(r_warn["action"], "WARN")
        self.assertEqual(r_warn["new_status"], "WARNED")

        # F6 Credit adjustment + persisted ledger retrieval
        adj = asyncio.run(admin_adjust_credits(
            AdminCreditAdjustRequest(user_id="usr_cust", adjustment=5, reason="Launch loyalty bonus"),
            admin_auth=self.admin,
        ))
        self.assertEqual(adj["available_credits"], 5)

        ledger = asyncio.run(get_admin_credits_ledger(user_id="usr_cust"))
        self.assertEqual(len(ledger["wallets"]), 1)
        self.assertEqual(ledger["wallets"][0]["available_credits"], 5)
        self.assertGreaterEqual(len(ledger["audit_logs"]), 1)

    # 5. PHASE 5 — Trip Expense Tracker & Split Calculator
    def test_05_trip_expense_tracker_and_split_calculator(self):
        created = asyncio.run(create_trip_expense(
            CreateExpenseRequest(
                trip_id="trip_goa_2026",
                title="Beachside Seafood Dinner",
                category="Food",
                amount_inr=2400.0,
                paid_by="Alice",
                split_type="EQUAL",
                participants=[
                    ExpenseSplitInput(participant_name="Alice"),
                    ExpenseSplitInput(participant_name="Bob"),
                    ExpenseSplitInput(participant_name="Charlie"),
                ],
            ),
            current_user=self.customer,
        ))
        exp = created["expense"]
        self.assertEqual(len(exp["splits"]), 3)
        self.assertAlmostEqual(sum(s["share_amount_inr"] for s in exp["splits"]), 2400.0, places=2)
        bob_split = next(s for s in exp["splits"] if s["participant_name"] == "Bob")
        self.assertFalse(bob_split["is_settled"])

        # Settle Bob's split
        settled = asyncio.run(settle_expense_split(
            exp["id"],
            bob_split["id"],
            SettleSplitRequest(is_settled=True),
            current_user=self.customer,
        ))
        bob_after = next(s for s in settled["expense"]["splits"] if s["participant_name"] == "Bob")
        self.assertTrue(bob_after["is_settled"])

        summary = asyncio.run(get_trip_expenses_summary(trip_id="trip_goa_2026", current_user=self.customer))["summary"]
        self.assertAlmostEqual(summary["total_spend_inr"], 2400.0, places=2)
        self.assertAlmostEqual(summary["settled_amount_inr"], 1600.0, places=2)
        self.assertAlmostEqual(summary["pending_amount_inr"], 800.0, places=2)

        listed = asyncio.run(list_trip_expenses(trip_id="trip_goa_2026", current_user=self.customer))
        self.assertEqual(len(listed["expenses"]), 1)

        deleted = asyncio.run(delete_trip_expense(exp["id"], current_user=self.customer))
        self.assertEqual(deleted["deleted_expense_id"], exp["id"])

    # 6. PHASE 7 — PostgreSQL/SQLite RAG Knowledge Base & AI Grounding
    def test_06_rag_knowledge_crud_chunking_and_ai_grounding(self):
        # Empty DB disclosure check (no hallucinated published catalog)
        empty_rag = knowledge_service.retrieve_grounded_context("best ferry timings", destination="Andaman", user_id="usr_cust")
        self.assertFalse(empty_rag["grounded"])

        # Upsert a detailed multi-chunk guide
        long_text = (
            "Dapoli Coastal Guide: Murud Beach and Ladghar Beach are ideal between October and March. " * 14
            + "Local dolphin-spotting boats depart Harnai Jetty at 7:00 AM daily."
        )
        up = asyncio.run(knowledge_upsert(KnowledgeDocument(
            id="kb_dapoli_guide",
            title="Dapoli Konkan Coast Travel Guide",
            content=long_text,
            region="Dapoli",
            source_type="admin_guide",
            tags=["dapoli", "konkan", "dolphin", "murud"],
        )))
        self.assertTrue(up["ok"])

        listed = asyncio.run(knowledge_list_documents(limit=50))
        doc_row = next((d for d in listed["documents"] if d["id"] == "kb_dapoli_guide"), None)
        self.assertIsNotNone(doc_row)
        self.assertGreaterEqual(doc_row["chunk_count"], 2)

        # Live RAG preview finds both the guide AND the published Dapoli stay in DB
        preview = asyncio.run(knowledge_rag_preview(q="dolphin murud beach", destination="Dapoli", limit=5, admin_auth=self.admin))
        self.assertTrue(preview["grounded"])
        self.assertGreaterEqual(len(preview["citations"]), 1)
        self.assertGreaterEqual(len(preview["catalog_matches"]["stays"]), 1)

        # AI chat response carries grounded_sources and rag_grounded=True
        chat_res = ai_service.generate_chat_response("Plan a 2 day trip to Dapoli with murud beach under 8000", user_id="usr_cust")
        self.assertTrue(chat_res["rag_grounded"])
        self.assertGreaterEqual(len(chat_res["grounded_sources"]), 1)

        # Reindex & delete document cleanly
        reidx = asyncio.run(knowledge_reindex(admin_auth=self.admin))
        self.assertGreaterEqual(reidx["documents_reindexed"], 1)
        status_upd = asyncio.run(update_knowledge_document_status("kb_dapoli_guide", {"review_status": "UNDER_REVIEW"}))
        self.assertEqual(status_upd["review_status"], "UNDER_REVIEW")
        del_res = asyncio.run(knowledge_delete_document("kb_dapoli_guide", admin_auth=self.admin))
        self.assertEqual(del_res["deleted_id"], "kb_dapoli_guide")


if __name__ == "__main__":
    unittest.main()
