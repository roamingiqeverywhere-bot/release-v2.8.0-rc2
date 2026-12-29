import hashlib
import hmac
import json
import os
import tempfile
import time
import unittest
from pathlib import Path
from unittest.mock import patch

from backend.app.api.endpoints.activities import list_activities
from backend.app.api.endpoints.auth import (
    LoginRequest,
    RegisterRequest,
    get_me,
    login_customer,
    register_customer,
)
from backend.app.api.endpoints.bookings import (
    CreateBookingRequest,
    UpdateStatusRequest,
    create_booking,
    list_bookings,
    update_booking_status,
)
from backend.app.api.endpoints.destinations import list_destinations_endpoint
from backend.app.api.endpoints.packages import list_packages
from backend.app.api.endpoints.payments import (
    BankReconcileRequest,
    DirectUpiInitiateRequest,
    initiate_direct_upi_payment,
    reconcile_direct_upi_payment,
)
from backend.app.core import db
from backend.app.core.auth import (
    HTTPException,
    create_jwt_token,
    decode_jwt_token,
    get_current_user,
    hash_password,
    require_admin_key,
    require_operator_role,
)
from backend.app.core.config import settings
from backend.database.migrations.migrate import validate_migration_sql


class TestPhase15ProductionIntegration(unittest.IsolatedAsyncioTestCase):
    """
    Phase 15 End-to-End Production Integration, Migration Safety, Payment Security,
    and RBAC Verification Suite.
    """

    @classmethod
    def setUpClass(cls):
        cls._temp_dir = tempfile.TemporaryDirectory()
        cls._orig_db_path = settings.DATABASE_PATH
        cls._orig_env = settings.ENVIRONMENT
        cls._orig_jwt_secret = settings.JWT_SECRET_KEY
        cls._orig_admin_key = settings.ADMIN_API_KEY
        cls._orig_bank_secret = settings.BANK_RECONCILIATION_SECRET

        settings.DATABASE_PATH = os.path.join(cls._temp_dir.name, "phase15_e2e.db")
        settings.ENVIRONMENT = "preview"
        settings.JWT_SECRET_KEY = "phase15-verified-hmac-jwt-secret-key-2026"
        settings.ADMIN_API_KEY = "phase15-verified-admin-api-key-2026"
        settings.BANK_RECONCILIATION_SECRET = "phase15-verified-bank-hmac-secret-2026"

        db.init_db()

        # Provision an active ADMIN user in the isolated test DB for reconciliation verification
        pwd_hash, salt = hash_password("AdminPhase15#2026")
        with db.connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    "usr_admin_p15",
                    "admin_p15@roamingiq.test",
                    pwd_hash,
                    salt,
                    "Phase15 Admin",
                    "ADMIN",
                    "ACTIVE",
                    time.time(),
                ),
            )
            c.execute(
                """
                INSERT OR REPLACE INTO packages (
                    id, operator_id, operator_name, title, destination, category, description, cover_image_url,
                    price_inr, discounted_price_inr, duration_days, duration_nights,
                    status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    "pkg_manali_p15",
                    "op_himalaya",
                    "Himalaya Adventures",
                    "Manali Himalayan Expedition",
                    "Manali",
                    "ADVENTURE",
                    "5-day Himalayan alpine trek",
                    "https://images.unsplash.com/photo-1626621341517-bbf3d9990a23",
                    16000,
                    14500,
                    5,
                    4,
                    "PUBLISHED",
                    time.time(),
                    time.time(),
                ),
            )
            c.executemany(
                """
                INSERT OR REPLACE INTO package_departures
                    (id, package_id, departure_date, available_slots, total_capacity, status)
                VALUES (?, ?, ?, ?, ?, 'AVAILABLE')
                """,
                [
                    ("dep_manali_p15_20261215", "pkg_manali_p15", "2026-12-15", 20, 20),
                    ("dep_manali_p15_20261222", "pkg_manali_p15", "2026-12-22", 20, 20),
                ],
            )

    @classmethod
    def tearDownClass(cls):
        settings.DATABASE_PATH = cls._orig_db_path
        settings.ENVIRONMENT = cls._orig_env
        settings.JWT_SECRET_KEY = cls._orig_jwt_secret
        settings.ADMIN_API_KEY = cls._orig_admin_key
        settings.BANK_RECONCILIATION_SECRET = cls._orig_bank_secret
        cls._temp_dir.cleanup()

    def setUp(self):
        settings.ENVIRONMENT = "preview"
        settings.JWT_SECRET_KEY = "phase15-verified-hmac-jwt-secret-key-2026"
        settings.BANK_RECONCILIATION_SECRET = "phase15-verified-bank-hmac-secret-2026"

    def test_01_migration_runner_parses_all_70_non_destructive_statements(self):
        sql_path = (
            Path(__file__).resolve().parent.parent
            / "database"
            / "migrations"
            / "001_roamingiq_production_schema.sql"
        )
        statements = validate_migration_sql(sql_path)
        self.assertEqual(len(statements), 82)

        create_tables = [s for s in statements if s.upper().startswith("CREATE TABLE IF NOT EXISTS")]
        alter_tables = [s for s in statements if s.upper().startswith("ALTER TABLE")]
        create_indexes = [s for s in statements if s.upper().startswith("CREATE INDEX IF NOT EXISTS")]

        self.assertEqual(len(create_tables), 47)
        self.assertEqual(len(alter_tables), 16)
        self.assertEqual(len(create_indexes), 19)

    def test_02_production_jwt_fails_closed_when_secret_is_empty(self):
        settings.ENVIRONMENT = "production"
        settings.JWT_SECRET_KEY = ""
        with patch.dict(os.environ, {"JWT_SECRET_KEY": ""}, clear=False):
            with self.assertRaises(HTTPException) as cm:
                create_jwt_token({"sub": "usr_prod_1", "role": "CUSTOMER"})
            self.assertEqual(cm.exception.status_code, 503)
            self.assertIsNone(decode_jwt_token("any.forged.token"))

    async def test_03_registration_login_token_verification_and_duplicate_protection(self):
        reg_req = RegisterRequest(
            full_name="Phase15 Customer A",
            email="customer_a_p15@roamingiq.test",
            phone="+919811122233",
            password="StrongPassword#2026",
        )
        reg_data = await register_customer(reg_req)
        self.assertIn("token", reg_data)
        self.assertEqual(reg_data["email"], "customer_a_p15@roamingiq.test")

        # Duplicate registration rejected
        with self.assertRaises(HTTPException) as dup_cm:
            await register_customer(reg_req)
        self.assertIn(dup_cm.exception.status_code, (400, 409))

        # Invalid password rejected
        with self.assertRaises(HTTPException) as bad_cm:
            await login_customer(LoginRequest(email="customer_a_p15@roamingiq.test", password="WrongPassword!"))
        self.assertEqual(bad_cm.exception.status_code, 401)

        # Valid login succeeds
        login_data = await login_customer(
            LoginRequest(email="customer_a_p15@roamingiq.test", password="StrongPassword#2026")
        )
        token_a = login_data["token"]
        user_ctx = await get_current_user(authorization=f"Bearer {token_a}")
        me_data = await get_me(current_user=user_ctx)
        self.assertEqual(me_data["user"]["email"], "customer_a_p15@roamingiq.test")

    async def test_04_catalog_endpoints_destinations_packages_activities(self):
        dest_res = await list_destinations_endpoint()
        self.assertIsInstance(dest_res, (list, dict))

        pkg_res = await list_packages()
        self.assertIn("packages", pkg_res)

        act_res = await list_activities()
        self.assertIn("activities", act_res)

    async def test_05_booking_isolation_payment_lifecycle_and_hmac_reconciliation(self):
        reg_a = await register_customer(
            RegisterRequest(
                full_name="Traveler Alpha",
                email="alpha_booking_p15@roamingiq.test",
                phone="+919800011101",
                password="AlphaPassword#2026",
            )
        )
        ctx_a = await get_current_user(authorization=f"Bearer {reg_a['token']}")

        reg_b = await register_customer(
            RegisterRequest(
                full_name="Traveler Beta",
                email="beta_booking_p15@roamingiq.test",
                phone="+919800011102",
                password="BetaPassword#2026",
            )
        )
        ctx_b = await get_current_user(authorization=f"Bearer {reg_b['token']}")

        # Customer A creates a booking (server-authoritative catalog price = 14500)
        bk_res = await create_booking(
            CreateBookingRequest(
                item_id="pkg_manali_p15",
                item_title="Manali Himalayan Expedition",
                category="PACKAGE",
                amount_paid_inr=14500,
                operator_id="op_himalaya",
                date="2026-12-15",
                guest_name="Traveler Alpha",
            ),
            current_user=ctx_a,
        )
        booking_id = bk_res["booking_id"]
        self.assertEqual(bk_res["booking_status"], "REQUESTED")
        self.assertEqual(bk_res["amount_paid_inr"], 14500)

        # Customer B must NOT see Customer A's booking
        list_b = await list_bookings(current_user=ctx_b)
        rows_b = list_b if isinstance(list_b, list) else list_b.get("bookings", [])
        b_ids = [b["id"] for b in rows_b]
        self.assertNotIn(booking_id, b_ids)

        # Customer B must NOT be able to cancel Customer A's booking
        with self.assertRaises(HTTPException) as cancel_cm:
            await update_booking_status(
                booking_id,
                UpdateStatusRequest(status="CANCELLED"),
                current_user=ctx_b,
            )
        self.assertIn(cancel_cm.exception.status_code, (403, 404))

        # Step 1: Retired Direct UPI endpoints return HTTP 410 Gone and do not mutate booking
        with self.assertRaises(HTTPException) as ctx:
            await initiate_direct_upi_payment(
                DirectUpiInitiateRequest(booking_id=booking_id, amount_inr=14500),
                current_user=ctx_a,
            )
        self.assertEqual(ctx.exception.status_code, 410)

        with self.assertRaises(HTTPException) as ctx_rec_410:
            await reconcile_direct_upi_payment(
                BankReconcileRequest(
                    transaction_id="txn_retired_p15",
                    utr_number="632015987654",
                    credited_amount_inr=14500,
                    merchant_upi_id=settings.DIRECT_UPI_VPA,
                    event_id="evt_bank_p15_01",
                ),
                x_bank_signature="any_sig",
                authorization=f"Bearer {reg_a['token']}",
            )
        self.assertEqual(ctx_rec_410.exception.status_code, 410)

        # Step 2: Active PayPur payment lifecycle, admin RBAC, HMAC callback verification, and replay protection
        from unittest.mock import patch
        from backend.app.api.endpoints import paypur as paypur_mod
        from backend.app.api.endpoints.paypur import (
            PayPurInitiateRequest,
            _process_paypur_settlement,
            admin_reconcile_paypur_transaction,
            calculate_paypur_callback_signature,
            initiate_paypur_payment,
        )

        class _DummyReq:
            base_url = "https://api.roamingiq.in"

        class _FakeInitResp:
            def __init__(self, pay_url: str):
                self._payload = json.dumps({"pay_url": pay_url, "token": "tok_p15"}).encode("utf-8")
            def __enter__(self): return self
            def __exit__(self, *a): pass
            def read(self): return self._payload

        orig_enabled = settings.PAYPUR_ENABLED
        orig_key = settings.PAYPUR_API_KEY
        orig_sec = settings.PAYPUR_SIGNING_SECRET
        settings.PAYPUR_ENABLED = True
        settings.PAYPUR_API_KEY = "test_p15_paypur_key"
        settings.PAYPUR_SIGNING_SECRET = "test_p15_paypur_secret"
        try:
            with patch("urllib.request.urlopen", return_value=_FakeInitResp("https://upi.paypur.in/pay/p15_1")):
                pp_init = await initiate_paypur_payment(
                    _DummyReq(),
                    PayPurInitiateRequest(booking_id=booking_id, amount_inr=14500, category="PACKAGE"),
                    current_user=ctx_a,
                )
            order_id = pp_init["order_id"]

            # Customer A cannot call admin reconciliation endpoint (403 Forbidden)
            with self.assertRaises(HTTPException) as cust_reconcile_cm:
                await admin_reconcile_paypur_transaction(
                    order_id,
                    authorization=f"Bearer {reg_a['token']}",
                )
            self.assertEqual(cust_reconcile_cm.exception.status_code, 403)

            # Forged HMAC signature on PayPur callback MUST fail
            forged_res = _process_paypur_settlement({
                "order_id": order_id,
                "txn_id": "PP_P15_TXN_001",
                "status": "paid",
                "amount": "14500.00",
                "signature": "invalid_forged_signature",
            })
            self.assertEqual(forged_res["status"], "INVALID_SIGNATURE")

            # Authentic HMAC + merchant-status verification settles transaction atomically
            valid_sig = calculate_paypur_callback_signature(
                "PP_P15_TXN_001", order_id, "paid", "14500.00", settings.PAYPUR_SIGNING_SECRET
            )
            with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "PP_P15_TXN_001", "order_id": order_id, "amount": "14500.00"}):
                valid_reconcile = _process_paypur_settlement({
                    "order_id": order_id,
                    "txn_id": "PP_P15_TXN_001",
                    "status": "paid",
                    "amount": "14500.00",
                    "signature": valid_sig,
                })
            self.assertEqual(valid_reconcile["status"], "SUCCESS")
            self.assertEqual(valid_reconcile["booking_status"], "CONFIRMED")

            # Replay attack with the same PayPur txn_id on another booking is rejected
            bk_res_2 = await create_booking(
                CreateBookingRequest(
                    item_id="pkg_manali_p15",
                    item_title="Manali Himalayan Expedition",
                    category="PACKAGE",
                    amount_paid_inr=14500,
                    operator_id="op_himalaya",
                    date="2026-12-22",
                    guest_name="Traveler Alpha",
                ),
                current_user=ctx_a,
            )
            booking_id_2 = bk_res_2["booking_id"]
            with patch("urllib.request.urlopen", return_value=_FakeInitResp("https://upi.paypur.in/pay/p15_2")):
                pp_init_2 = await initiate_paypur_payment(
                    _DummyReq(),
                    PayPurInitiateRequest(booking_id=booking_id_2, amount_inr=14500, category="PACKAGE"),
                    current_user=ctx_a,
                )
            order_id_2 = pp_init_2["order_id"]
            replay_sig = calculate_paypur_callback_signature(
                "PP_P15_TXN_001", order_id_2, "paid", "14500.00", settings.PAYPUR_SIGNING_SECRET
            )
            with patch.object(paypur_mod, "_verify_paypur_merchant_status", return_value={"ok": True, "status": "paid", "txn_id": "PP_P15_TXN_001", "order_id": order_id_2, "amount": "14500.00"}):
                replay_res = _process_paypur_settlement({
                    "order_id": order_id_2,
                    "txn_id": "PP_P15_TXN_001",
                    "status": "paid",
                    "amount": "14500.00",
                    "signature": replay_sig,
                })
            self.assertEqual(replay_res["status"], "REPLAY_REJECTED")
        finally:
            settings.PAYPUR_ENABLED = orig_enabled
            settings.PAYPUR_API_KEY = orig_key
            settings.PAYPUR_SIGNING_SECRET = orig_sec

    async def test_06_rbac_blocks_unauthorized_admin_and_operator_access(self):
        cust_tok = create_jwt_token({"sub": "usr_cust_rbac", "role": "CUSTOMER"})
        with self.assertRaises(HTTPException) as rbac_admin:
            await require_admin_key(x_admin_key=None, authorization=f"Bearer {cust_tok}")
        self.assertIn(rbac_admin.exception.status_code, (401, 403))

        with self.assertRaises(HTTPException) as rbac_op:
            await require_operator_role(authorization=f"Bearer {cust_tok}")
        self.assertIn(rbac_op.exception.status_code, (401, 403))

    def test_07_cloudflare_worker_gateway_and_upstream_forwarding_contract(self):
        repo_root = Path(__file__).resolve().parent.parent.parent
        worker_ts = (repo_root / "cloudflare" / "worker.ts").read_text(encoding="utf-8")
        wrangler_toml = (repo_root / "cloudflare" / "wrangler.toml").read_text(encoding="utf-8")

        # Verify named Firestore database ID in worker & wrangler.toml
        self.assertIn("ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40", worker_ts)
        self.assertIn("ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40", wrangler_toml)

        # Verify honest 503 readiness when UPSTREAM_API_BASE is missing and 502 when upstream is unreachable
        self.assertIn("NOT_READY_MISSING_UPSTREAM", worker_ts)
        self.assertIn("UPSTREAM_UNREACHABLE", worker_ts)
        self.assertIn("status: 502", worker_ts)

        # Verify untrusted client environment header stripping and X-Verified-Environment injection
        self.assertIn('sanitizedHeaders.delete("X-App-Environment")', worker_ts)
        self.assertIn('sanitizedHeaders.delete("X-Environment")', worker_ts)
        self.assertIn('sanitizedHeaders.set("X-Verified-Environment", runtimeEnv)', worker_ts)

    async def test_08_community_feed_and_private_chat_integration(self):
        from backend.app.api.endpoints.community import (
            PostCreateRequest,
            create_post,
            get_posts_feed,
        )
        from backend.app.api.endpoints.chat_community import (
            SendMessageRequest,
            get_conversation_messages,
            list_conversations,
            send_private_message,
        )

        reg_u1 = await register_customer(
            RegisterRequest(
                full_name="Community Traveler One",
                email="comm_u1_p23@roamingiq.test",
                phone="+919822211101",
                password="CommUser1#2026",
            )
        )
        ctx_u1 = await get_current_user(authorization=f"Bearer {reg_u1['token']}")

        reg_u2 = await register_customer(
            RegisterRequest(
                full_name="Community Traveler Two",
                email="comm_u2_p23@roamingiq.test",
                phone="+919822211102",
                password="CommUser2#2026",
            )
        )
        ctx_u2 = await get_current_user(authorization=f"Bearer {reg_u2['token']}")

        # 1. Create a social community post and verify it appears in the feed
        post_res = await create_post(
            PostCreateRequest(
                caption="Sunrise over Solang Valley!",
                media_urls=["https://images.unsplash.com/photo-1626621341517-bbf3d9990a23"],
                post_type="PHOTO",
                destination_tag="Manali",
                package_tag_id="pkg_manali_p15",
                package_tag_title="Manali Himalayan Expedition",
                hashtags=["manali", "himalayas"],
            ),
            current_user=ctx_u1,
        )
        self.assertEqual(post_res["status"], "SUCCESS")
        post_id = post_res["post_id"]

        feed_res = await get_posts_feed(destination="Manali")
        self.assertIn("posts", feed_res)
        post_ids = [p["id"] for p in feed_res["posts"]]
        self.assertIn(post_id, post_ids)

        # 2. Send a private chat message from User 1 to User 2 and verify conversation privacy
        msg_res = await send_private_message(
            SendMessageRequest(
                receiver_id=reg_u2["user_id"],
                message_text="Hey! Are you joining the December Manali batch?",
            ),
            current_user=ctx_u1,
        )
        self.assertEqual(msg_res["status"], "SUCCESS")
        conv_id = msg_res["conversation_id"]

        conv_list_u2 = await list_conversations(current_user=ctx_u2)
        self.assertTrue(any(c["id"] == conv_id for c in conv_list_u2["conversations"]))

        msgs_u2 = await get_conversation_messages(conv_id, current_user=ctx_u2)
        self.assertEqual(msgs_u2["total"], 1)
        self.assertEqual(
            msgs_u2["messages"][0]["message_text"],
            "Hey! Are you joining the December Manali batch?",
        )

    async def test_09_regression_research_destinations_bus_rbac_and_all_endpoints(self):
        from backend.app.api.endpoints.research import research_chat
        from backend.app.api.endpoints.destinations import (
            get_user_allowance,
            unlock_destination,
            get_subscription_status,
        )
        from backend.app.api.endpoints.bus_routes import (
            RouteToggleRequest,
            ScheduleToggleRequest,
            BusScheduleUpsertRequest,
            upsert_bus_schedule,
            toggle_route,
            toggle_schedule,
            search_buses,
        )
        from backend.app.api.endpoints.operators import list_stays
        from backend.app.api.endpoints.trips import (
            SavedItineraryRequest,
            save_itinerary,
            list_saved_itineraries,
            delete_saved_itinerary,
        )
        from backend.app.api.endpoints.notifications import (
            RegisterTokenRequest,
            register_token,
            get_my_notifications,
        )
        from backend.app.api.endpoints.support import (
            SupportThreadCreateRequest,
            create_support_thread,
            list_support_threads,
        )
        from backend.app.api.endpoints.admin import get_business_reports
        from backend.app.models.schemas import ResearchChatRequest
        from backend.app.services.storage_service import storage_service

        # 1. Regression for Defect #1: research_chat executes without NameError on time/json
        class _DummyReq:
            class client:
                host = "127.0.0.1"

        res_chat = await research_chat(
            ResearchChatRequest(query="Best time to visit Manali", research=False, language="en", history=[]),
            _DummyReq(),
        )
        self.assertIn("answer", res_chat)
        self.assertIn("mode", res_chat)

        # 2. Regression for Defect #2: Destination allowance/unlock/subscription enforce owner isolation
        reg_owner = await register_customer(
            RegisterRequest(
                full_name="Allowance Owner",
                email="allow_owner_p23@roamingiq.test",
                phone="+919833311101",
                password="OwnerPass#2026",
            )
        )
        ctx_owner = await get_current_user(authorization=f"Bearer {reg_owner['token']}")

        reg_stranger = await register_customer(
            RegisterRequest(
                full_name="Allowance Stranger",
                email="allow_stranger_p23@roamingiq.test",
                phone="+919833311102",
                password="StrangerPass#2026",
            )
        )
        ctx_stranger = await get_current_user(authorization=f"Bearer {reg_stranger['token']}")

        # Stranger cannot read Owner's allowance or subscription status or unlock on Owner's behalf
        with self.assertRaises(HTTPException) as cm_allow:
            await get_user_allowance(reg_owner["user_id"], current_user=ctx_stranger)
        self.assertEqual(cm_allow.exception.status_code, 403)

        with self.assertRaises(HTTPException) as cm_sub:
            await get_subscription_status(reg_owner["user_id"], current_user=ctx_stranger)
        self.assertEqual(cm_sub.exception.status_code, 403)

        with self.assertRaises(HTTPException) as cm_unlock:
            await unlock_destination(
                {"user_id": reg_owner["user_id"], "destination_id": "dk_goa"},
                current_user=ctx_stranger,
            )
        self.assertEqual(cm_unlock.exception.status_code, 403)

        # A real published destination is required, and owners cannot unlock it for free.
        from backend.app.services.destination_service import destination_service
        from backend.app.core.db import connect
        import time
        dest = destination_service.upsert_destination({"id":"dest_entitlement_fixture","name":"Entitlement Fixture","status":"PUBLISHED","is_published":True,"guide":{"description":"Test destination"}})
        self.assertIsNotNone(destination_service.get_by_id_or_slug(dest["id"], include_drafts=False))
        payload = {"user_id": reg_owner["user_id"], "destination_id": dest["id"]}
        with self.assertRaises(HTTPException) as missing_pass:
            await unlock_destination(payload, current_user=ctx_owner)
        self.assertEqual(missing_pass.exception.status_code, 403)
        allow_res = await get_user_allowance(reg_owner["user_id"], current_user=ctx_owner)
        self.assertEqual(allow_res["remaining_free"], 0)
        self.assertNotIn(dest["id"], allow_res["unlocked_destinations"])
        # An active catalogue pass does allow the authenticated owner to unlock a guide.
        with connect() as c:
            c.execute("INSERT INTO user_subscriptions(user_id,plan_id,status,expires_at,created_at) VALUES (?,'plan_monthly','ACTIVE',?,?)", (reg_owner["user_id"], time.time()+3600,time.time()))
        unlock_res = await unlock_destination(payload, current_user=ctx_owner)
        self.assertEqual(unlock_res["status"], "SUCCESS")
        self.assertTrue(unlock_res["unlocked"])

        # 3. Regression for Defect #3: Bus route toggle requires ADMIN; schedule toggle enforces operator ownership
        op_a_ctx = {"user_id": "op_vrl", "sub": "op_vrl", "operator_id": "op_vrl", "role": "OPERATOR"}
        op_b_ctx = {"user_id": "op_other", "sub": "op_other", "operator_id": "op_other", "role": "OPERATOR"}

        sched_res = await upsert_bus_schedule(
            BusScheduleUpsertRequest(
                id="sch_p23_vrl_01",
                operator_id="op_vrl",
                operator_name="VRL Travels",
                origin="Pune",
                destination="Goa",
                price_inr=1200,
            ),
            current_user=op_a_ctx,
        )
        self.assertEqual(sched_res["status"], "success")

        # Non-admin operator cannot disable an entire shared route
        with self.assertRaises(HTTPException) as cm_rt:
            await toggle_route(
                RouteToggleRequest(route_id=sched_res["schedule"]["route_id"], is_active=False),
                current_user=op_a_ctx,
            )
        self.assertEqual(cm_rt.exception.status_code, 403)

        # Operator B cannot toggle Operator A's schedule
        with self.assertRaises(HTTPException) as cm_sch:
            await toggle_schedule(
                ScheduleToggleRequest(schedule_id="sch_p23_vrl_01", is_active=False),
                current_user=op_b_ctx,
            )
        self.assertEqual(cm_sch.exception.status_code, 403)

        # Operator A can toggle their own schedule (without altering verification_status)
        tog_ok = await toggle_schedule(
            ScheduleToggleRequest(schedule_id="sch_p23_vrl_01", is_active=True),
            current_user=op_a_ctx,
        )
        self.assertEqual(tog_ok["status"], "success")

        # 4. Stays, Transport, Itineraries, Notifications, Support, Reports & File Upload Validation
        stays_res = await list_stays(destination="Goa")
        self.assertEqual(stays_res["status"], "SUCCESS")

        bus_res = await search_buses(origin="Pune", destination="Goa", date="")
        self.assertEqual(bus_res["status"], "success")

        itin_save = await save_itinerary(
            SavedItineraryRequest(title="Goa Escape", destination="Goa", duration_days=3, budget_inr=9000),
            current_user=ctx_owner,
        )
        self.assertEqual(itin_save["status"], "SUCCESS")
        itin_list = await list_saved_itineraries(current_user=ctx_owner)
        self.assertEqual(len(itin_list["itineraries"]), 1)
        await delete_saved_itinerary(itin_save["id"], current_user=ctx_owner)

        tok_res = await register_token(
            RegisterTokenRequest(fcm_token="fcm_test_token_p23_valid_length_12345"),
            current_user=ctx_owner,
        )
        self.assertEqual(tok_res["status"], "SUCCESS")
        notif_res = await get_my_notifications(current_user=ctx_owner)
        self.assertEqual(notif_res["status"], "SUCCESS")

        sup_res = await create_support_thread(
            SupportThreadCreateRequest(subject="Booking Query", message="Need invoice help"),
            current_user=ctx_owner,
        )
        self.assertEqual(sup_res["status"], "SUCCESS")
        sup_list = await list_support_threads(current_user=ctx_owner)
        self.assertGreaterEqual(sup_list["total"], 1)

        reports_res = await get_business_reports()
        self.assertIn("total_registered_users", reports_res)
        self.assertIn("verified_ledger_credits_inr", reports_res)

        # File upload extension & size restriction check
        with self.assertRaises(ValueError):
            storage_service.validate_file("exploit.php", b"<?php echo 1; ?>")
        self.assertEqual(storage_service.validate_file("photo.jpg", b"\xff\xd8\xff\xe0"), ".jpg")


if __name__ == "__main__":
    unittest.main()


