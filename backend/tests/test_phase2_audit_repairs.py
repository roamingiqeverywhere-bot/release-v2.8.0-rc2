import base64
import json
import os
import sqlite3
import tempfile
import time
import unittest

from backend.app.core.config import settings
from backend.app.core.auth import (
    HTTPException,
    create_jwt_token,
    get_current_user,
    require_admin_key,
    require_operator_role,
    hash_password,
)
from backend.app.core.db import (
    init_db,
    connect,
    get_database_status,
    validate_database_engine,
    translate_sql_for_postgres,
    PostgresDBAPIConnectionAdapter,
    DatabaseConfigurationError,
    set_postgres_connection_factory_for_testing,
)
from backend.app.main import health, ready
from backend.app.api.endpoints.auth import (
    LoginRequest,
    login_customer,
    router as auth_router,
    seed_default_accounts,
)
from backend.app.models.schemas import TripRequestCreate
from backend.app.api.endpoints.trips import (
    create_trip_request,
    list_trip_requests,
)
from backend.app.api.endpoints.operators import (
    HTTPException as OperatorsHTTPException,
    StayUpsertRequest,
    list_stays,
    create_or_upsert_stay,
    update_stay,
)
from backend.app.api.endpoints.destinations import (
    SavedItemToggleRequest,
    toggle_saved_item,
    get_my_saved_items,
)
from backend.app.api.endpoints.admin import (
    get_business_reports,
    get_admin_membership_stats,
    update_membership_plan_endpoint,
    MembershipPlanUpdateRequest,
    moderate_community_post,
    CommunityModerationRequest,
)


class FakePostgresDBAPIConnection:
    """In-memory DB-API connection that accepts PostgreSQL %s placeholders for adapter testing."""

    def __init__(self, sqlite_conn: sqlite3.Connection):
        self._conn = sqlite_conn
        self.executed_queries = []

    def cursor(self):
        return FakePostgresDBAPICursor(self._conn.cursor(), self.executed_queries)

    def commit(self):
        self._conn.commit()

    def rollback(self):
        self._conn.rollback()

    def close(self):
        pass


class FakePostgresDBAPICursor:
    def __init__(self, sqlite_cur: sqlite3.Cursor, log_list: list):
        self._cur = sqlite_cur
        self._log = log_list

    @property
    def description(self):
        return self._cur.description

    @property
    def rowcount(self):
        return self._cur.rowcount

    def execute(self, sql: str, params=()):
        self._log.append((sql, params))
        if "?" in sql:
            raise AssertionError(f"Expected %s placeholders in Postgres SQL, got '?': {sql}")
        sqlite_sql = sql.replace("%s", "?")
        return self._cur.execute(sqlite_sql, params)

    def fetchone(self):
        r = self._cur.fetchone()
        return tuple(r) if r is not None else None

    def fetchall(self):
        return [tuple(r) for r in self._cur.fetchall()]


class TestPhase2AuditRepairs(unittest.IsolatedAsyncioTestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp_db = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        cls.temp_db_path = cls.temp_db.name
        cls.temp_db.close()
        cls.orig_db_path = settings.DATABASE_PATH
        cls.orig_db_url = settings.DATABASE_URL
        settings.DATABASE_PATH = cls.temp_db_path
        settings.DATABASE_URL = ""
        init_db()
        seed_default_accounts()

        p_hash, salt = hash_password("pass1234")
        with connect() as c:
            c.execute(
                """INSERT OR REPLACE INTO users
                   (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                   VALUES (?, ?, ?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', ?)""",
                ("u_phase2_cust", "cust_p2@roamingiq.com", p_hash, salt, "Rohan Traveller", "9888877777", time.time()),
            )

        cls.customer_token = create_jwt_token(
            {"sub": "u_phase2_cust", "email": "cust_p2@roamingiq.com", "role": "CUSTOMER"}
        )
        cls.operator_token = create_jwt_token(
            {"sub": "op_vrl", "email": "dispatch@vrltravels.in", "operator_id": "op_vrl", "role": "OPERATOR"}
        )
        cls.other_operator_token = create_jwt_token(
            {"sub": "op_packages", "email": "ops@roamingiq.in", "operator_id": "op_packages", "role": "OPERATOR"}
        )
        cls.admin_token = create_jwt_token(
            {"sub": "user_admin_001", "email": "admin@roamingiq.in", "role": "ADMIN", "is_admin": True}
        )

    @classmethod
    def tearDownClass(cls):
        set_postgres_connection_factory_for_testing(None)
        settings.DATABASE_PATH = cls.orig_db_path
        settings.DATABASE_URL = cls.orig_db_url
        if os.path.exists(cls.temp_db_path):
            try:
                os.unlink(cls.temp_db_path)
            except Exception:
                pass

    def tearDown(self):
        set_postgres_connection_factory_for_testing(None)
        settings.DATABASE_URL = ""

    async def test_01_custom_trip_request_requires_jwt_and_binds_owner(self):
        # 1. Missing JWT -> 401
        with self.assertRaises(HTTPException) as cm_unauth:
            await get_current_user(authorization=None)
        self.assertEqual(cm_unauth.exception.status_code, 401)

        # 2. Invalid JWT -> 401
        with self.assertRaises(HTTPException) as cm_bad:
            await get_current_user(authorization="Bearer invalid.jwt.token")
        self.assertEqual(cm_bad.exception.status_code, 401)

        # 3. Valid Customer JWT -> binds owner to JWT sub ("u_phase2_cust"), ignoring spoofed owner_id
        user_ctx = await get_current_user(authorization=f"Bearer {self.customer_token}")
        req = TripRequestCreate(
            owner_id="spoofed_owner_id",
            origin="Pune",
            destination="Spiti Valley",
            start_date="2026-12-15",
            duration_days=6,
            travellers=2,
            budget_inr=28000,
            preferences=["Adventure", "Mountains"],
            notes="High altitude acclimatization stop in Kalpa",
        )
        res = await create_trip_request(req, current_user=user_ctx)
        self.assertEqual(res["status"], "received")
        self.assertEqual(res["owner_id"], "u_phase2_cust")
        req_id = res["id"]

        listed = await list_trip_requests(current_user=user_ctx)
        ids = [x["id"] for x in listed["requests"]]
        self.assertIn(req_id, ids)

    async def test_02_database_adapter_sqlite_and_postgres_fail_closed_and_live_check(self):
        # 1. Default SQLite mode reports sqlite, connected=True, and durable=False when K_SERVICE (Cloud Run) is set
        status_sqlite = get_database_status()
        self.assertEqual(status_sqlite["active_engine"], "sqlite")
        self.assertTrue(status_sqlite["connected"])
        os.environ["K_SERVICE"] = "roamingiq-backend"
        try:
            status_cloudrun_sqlite = get_database_status()
            self.assertFalse(status_cloudrun_sqlite["durable_across_restarts"])
        finally:
            os.environ.pop("K_SERVICE", None)

        # 2. Configured PostgreSQL URL with unreachable server MUST NOT silently fall back to SQLite
        #    and MUST NOT report active_engine="postgresql", connected=True.
        settings.DATABASE_URL = "postgresql://unconfigured_user:pass@127.0.0.1:59999/roamingiq_missing"
        status_dead_pg = get_database_status()
        self.assertEqual(status_dead_pg["active_engine"], "postgresql_unavailable")
        self.assertFalse(status_dead_pg["connected"])
        self.assertFalse(status_dead_pg["durable_across_restarts"])

        with self.assertRaises(DatabaseConfigurationError):
            validate_database_engine()

        with self.assertRaises(DatabaseConfigurationError):
            with connect() as _:
                pass

        # 3. Configured PostgreSQL URL with working Postgres connection factory succeeds SELECT 1 and executes translated SQL
        mem_sqlite = sqlite3.connect(":memory:")
        mem_sqlite.execute(
            "CREATE TABLE IF NOT EXISTS stays (id TEXT PRIMARY KEY, title TEXT, city TEXT, price_per_night_inr INTEGER)"
        )
        set_postgres_connection_factory_for_testing(
            lambda dsn: PostgresDBAPIConnectionAdapter(FakePostgresDBAPIConnection(mem_sqlite))
        )
        status_live_pg = get_database_status()
        self.assertEqual(status_live_pg["active_engine"], "postgresql")
        self.assertTrue(status_live_pg["connected"])
        self.assertTrue(status_live_pg["durable_across_restarts"])

        with connect() as pg_conn:
            pg_conn.execute(
                "INSERT OR IGNORE INTO stays (id, title, city, price_per_night_inr) VALUES (?, ?, ?, ?)",
                ("stay_pg_1", "Alpine Chalet", "Manali", 4200),
            )
            row = pg_conn.execute("SELECT id, title, city FROM stays WHERE id = ?", ("stay_pg_1",)).fetchone()
            self.assertIsNotNone(row)
            self.assertEqual(row["title"], "Alpine Chalet")
            self.assertEqual(row[2], "Manali")

        translated = translate_sql_for_postgres(
            "INSERT OR IGNORE INTO users (id, email) VALUES (?, ?)"
        )
        self.assertIn("%s, %s", translated)
        self.assertIn("ON CONFLICT DO NOTHING", translated)

    async def test_03_email_password_jwt_preserves_existing_accounts_and_removes_social_routes(self):
        route_paths = {getattr(r, "path", "") for r in getattr(auth_router, "routes", [])}
        self.assertNotIn("/auth/firebase-exchange", route_paths)
        self.assertNotIn("/auth/oauth", route_paths)

        login_res = await login_customer(LoginRequest(email="cust_p2@roamingiq.com", password="pass1234"))
        self.assertEqual(login_res["user_id"], "u_phase2_cust")
        self.assertEqual(login_res["role"], "CUSTOMER")
        self.assertTrue(login_res["token"])

        with self.assertRaises(HTTPException) as cm_bad_pw:
            await login_customer(LoginRequest(email="cust_p2@roamingiq.com", password="wrong_password"))
        self.assertEqual(cm_bad_pw.exception.status_code, 401)

    async def test_04_stays_and_saved_items_and_admin_endpoints(self):
        # 1. Public list stays
        stays_resp = await list_stays()
        self.assertGreaterEqual(len(stays_resp["stays"]), 1)

        # 2. Customer cannot pass require_operator_role (403)
        with self.assertRaises(HTTPException) as cm_op_forbid:
            await require_operator_role(authorization=f"Bearer {self.customer_token}")
        self.assertEqual(cm_op_forbid.exception.status_code, 403)

        # 3. Operator creates stay and another operator cannot edit it (403)
        op_ctx = await require_operator_role(authorization=f"Bearer {self.operator_token}")
        other_op_ctx = await require_operator_role(authorization=f"Bearer {self.other_operator_token}")

        stay_created = await create_or_upsert_stay(
            StayUpsertRequest(
                name="Valley View Homestay",
                category="Homestay",
                location="Old Manali",
                destination="Manali",
                price_per_night_inr=3400,
                amenities=["WiFi", "Mountain View"],
            ),
            current_user=op_ctx,
        )
        stay_id = stay_created["stay"]["id"]

        with self.assertRaises((HTTPException, OperatorsHTTPException)) as cm_hijack:
            await update_stay(
                stay_id,
                StayUpsertRequest(
                    name="Hijacked Stay",
                    location="Old Manali",
                    destination="Manali",
                    price_per_night_inr=100,
                ),
                current_user=other_op_ctx,
            )
        self.assertEqual(cm_hijack.exception.status_code, 403)

        # 4. Saved items toggle & list
        cust_ctx = await get_current_user(authorization=f"Bearer {self.customer_token}")
        save_res = await toggle_saved_item(
            SavedItemToggleRequest(
                item_id="dest_goa",
                item_type="DESTINATION",
                title="Goa",
                subtitle="Coastal Paradise",
                price_label="₹14,000",
            ),
            current_user=cust_ctx,
        )
        self.assertTrue(save_res["saved"])

        saved_list = await get_my_saved_items(current_user=cust_ctx)
        self.assertEqual(len(saved_list["items"]), 1)

        # 5. Admin dashboard reports, membership stats & community moderation
        with self.assertRaises(HTTPException) as cm_admin_forbid:
            await require_admin_key(authorization=f"Bearer {self.customer_token}")
        self.assertEqual(cm_admin_forbid.exception.status_code, 403)

        admin_ctx = await require_admin_key(authorization=f"Bearer {self.admin_token}")
        rep = await get_business_reports()
        self.assertIn("verified_ledger_credits_inr", rep)
        self.assertIn("pending_upi_reconciliation_count", rep)

        mem_stats = await get_admin_membership_stats()
        self.assertGreaterEqual(len(mem_stats["plans"]), 1)

        upd_res = await update_membership_plan_endpoint(
            "plan_monthly",
            MembershipPlanUpdateRequest(
                title="Monthly RoamingIQ Pro",
                price_inr=299,
                duration_days=30,
                credits=200,
                description="Updated monthly plan",
                features=["200 AI Credits", "Priority support"],
                is_active=True,
            ),
            admin_auth=admin_ctx,
        )
        self.assertEqual(upd_res["status"], "SUCCESS")

        # Seed a community post and test admin moderation
        with connect() as c:
            c.execute(
                """INSERT OR REPLACE INTO community_posts
                   (id, user_id, author_name, author_handle, author_avatar, destination_tag, caption, status, created_at)
                   VALUES ('post_mod_1', 'u_phase2_cust', 'Rohan Traveller', '@rohan', '', 'Goa', 'Spam link post', 'ACTIVE', ?)""",
                (time.time(),),
            )
        mod_res = await moderate_community_post(
            "post_mod_1",
            CommunityModerationRequest(action="HIDE", reason="Spam link"),
            admin_auth=admin_ctx,
        )
        self.assertEqual(mod_res["new_status"], "HIDDEN")

    async def test_08_production_database_safety_and_ready_endpoint(self):
        orig_env = os.environ.get("ENVIRONMENT")
        orig_db_url = os.environ.get("DATABASE_URL")
        orig_settings_db_url = settings.DATABASE_URL
        try:
            # 1. In production without DATABASE_URL: must fail closed, refuse SQLite, ready returns 503
            os.environ["ENVIRONMENT"] = "production"
            os.environ.pop("DATABASE_URL", None)
            settings.DATABASE_URL = ""

            with self.assertRaises(DatabaseConfigurationError):
                validate_database_engine()

            with self.assertRaises(DatabaseConfigurationError):
                with connect() as _:
                    pass

            status_prod_no_db = get_database_status()
            self.assertEqual(status_prod_no_db["active_engine"], "none")
            self.assertFalse(status_prod_no_db["connected"])
            self.assertFalse(status_prod_no_db["ready"])

            ready_res = await ready()
            self.assertEqual(ready_res.status_code, 503)
            if hasattr(ready_res, "body") and isinstance(ready_res.body, (bytes, bytearray)):
                import json as _json
                ready_payload = _json.loads(ready_res.body.decode("utf-8"))
            else:
                ready_payload = getattr(ready_res, "content", ready_res)
            self.assertFalse(ready_payload["ready"])

            health_res = await health()
            self.assertEqual(health_res["status"], "degraded")
            self.assertFalse(health_res["ready"])
            self.assertEqual(health_res["environment"], "production")

            # 2. In production with SQLite URL: must fail closed, refuse SQLite, ready returns 503
            os.environ["DATABASE_URL"] = "sqlite:///tmp/test_should_fail.db"
            settings.DATABASE_URL = "sqlite:///tmp/test_should_fail.db"

            with self.assertRaises(DatabaseConfigurationError):
                validate_database_engine()

            with self.assertRaises(DatabaseConfigurationError):
                with connect() as _:
                    pass

            status_prod_sqlite = get_database_status()
            self.assertEqual(status_prod_sqlite["active_engine"], "none")
            self.assertFalse(status_prod_sqlite["ready"])

            ready_sqlite = await ready()
            self.assertEqual(ready_sqlite.status_code, 503)

            # 3. In production with valid PostgreSQL connection: ready returns 200 READY
            import sqlite3
            mem_sqlite = sqlite3.connect(":memory:")
            set_postgres_connection_factory_for_testing(
                lambda dsn: PostgresDBAPIConnectionAdapter(FakePostgresDBAPIConnection(mem_sqlite))
            )
            os.environ["DATABASE_URL"] = "postgresql://neon_user:pass@ep-pooler.neon.tech/neondb"
            settings.DATABASE_URL = "postgresql://neon_user:pass@ep-pooler.neon.tech/neondb"

            val = validate_database_engine()
            self.assertEqual(val["active_engine"], "postgresql")
            self.assertTrue(val["connected"])

            ready_ok = await ready()
            self.assertEqual(ready_ok["status"], "READY")
            self.assertTrue(ready_ok["ready"])
            self.assertEqual(ready_ok["active_engine"], "postgresql")

            health_ok = await health()
            self.assertEqual(health_ok["status"], "ok")
            self.assertTrue(health_ok["ready"])

            # 4. In development without DATABASE_URL: local SQLite continues working
            os.environ["ENVIRONMENT"] = "development"
            os.environ.pop("DATABASE_URL", None)
            settings.DATABASE_URL = ""
            set_postgres_connection_factory_for_testing(None)

            status_dev = get_database_status()
            self.assertEqual(status_dev["active_engine"], "sqlite")
            self.assertTrue(status_dev["connected"])
            self.assertTrue(status_dev["ready"])

            ready_dev = await ready()
            self.assertEqual(ready_dev["status"], "READY")
            self.assertTrue(ready_dev["ready"])
        finally:
            set_postgres_connection_factory_for_testing(None)
            if orig_env is not None:
                os.environ["ENVIRONMENT"] = orig_env
            else:
                os.environ.pop("ENVIRONMENT", None)
            if orig_db_url is not None:
                os.environ["DATABASE_URL"] = orig_db_url
            else:
                os.environ.pop("DATABASE_URL", None)
            settings.DATABASE_URL = orig_settings_db_url


if __name__ == "__main__":
    unittest.main()
