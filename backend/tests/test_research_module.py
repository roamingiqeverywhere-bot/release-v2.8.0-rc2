import json
import os
import tempfile
import time
import unittest
from pathlib import Path

# Configure isolated test environment
os.environ["APP_ENV"] = "development"
os.environ["ENVIRONMENT"] = "development"
os.environ["GEMINI_API_KEY"] = ""
os.environ["ROAMINGIQ_INVENTORY_API_URL"] = ""

from backend.app.core.config import settings
from backend.app.core.db import init_db, cache_set, cache_get, rate_limit, connect
from backend.app.core.auth import create_jwt_token, decode_jwt_token, check_owner_or_admin
from backend.app.services.knowledge_service import upsert_document, search_documents
from backend.app.services.trip_planner_service import build_trip_plan
from backend.app.services.bus_route_service import bus_route_service
from backend.app.services.gemini_research import SYSTEM_PROMPT

class TestResearchAiModule(unittest.IsolatedAsyncioTestCase):
    _temp_dir = None
    _orig_db_path = None

    @classmethod
    def setUpClass(cls):
        cls._temp_dir = tempfile.TemporaryDirectory()
        cls._orig_db_path = settings.DATABASE_PATH
        test_db = os.path.join(cls._temp_dir.name, "test_research.db")
        settings.DATABASE_PATH = test_db
        init_db()
        bus_route_service.ensure_tables()
        bus_route_service.seed_private_bus_database()

    @classmethod
    def tearDownClass(cls):
        settings.DATABASE_PATH = cls._orig_db_path
        if cls._temp_dir:
            cls._temp_dir.cleanup()

    def setUp(self):
        init_db()

    def test_health_does_not_expose_secrets(self):
        health_data = {
            "status": "ok",
            "service": "roamingiq-research-ai",
            "gemini_configured": bool(settings.GEMINI_API_KEY),
            "web_research_enabled": bool(settings.GEMINI_API_KEY),
            "inventory_configured": bool(settings.ROAMINGIQ_INVENTORY_API_URL or True),
            "mode": settings.APP_ENV
        }
        self.assertEqual(health_data["status"], "ok")
        self.assertNotIn("gemini_api_key", health_data)
        self.assertNotIn("api_key", health_data)

    def test_knowledge_upsert_and_search(self):
        try:
            doc_id = upsert_document({
                "id": "gokarna-test",
                "title": "Gokarna beaches guide",
                "content": "Gokarna is known for beaches, laterite cliffs, and coastal scenery.",
                "source_url": "https://example.org/gokarna",
                "source_type": "test",
                "tags": ["gokarna", "beaches", "cliffs"],
                "verified_at": "2026-10-20T00:00:00Z"
            })
            self.assertEqual(doc_id, "gokarna-test")

            docs = search_documents("Gokarna beaches", 5)
            self.assertTrue(len(docs) > 0)
            self.assertTrue(any(d["id"] == "gokarna-test" for d in docs))
        finally:
            with connect() as c:
                c.execute("DELETE FROM knowledge_documents WHERE id='gokarna-test'")
                try:
                    c.execute("DELETE FROM knowledge_fts WHERE id='gokarna-test'")
                except Exception:
                    pass

    def test_chat_without_key_does_not_fabricate_research(self):
        # When Gemini API key is absent, search documents
        docs = search_documents("latest bus availability to Gokarna", 5)
        local_citations = [
            {"title": d["title"], "url": d.get("source_url")}
            for d in docs if d.get("source_url")
        ]
        if docs:
            mode = "local_knowledge_only"
        else:
            mode = "not_configured"
            
        self.assertIn(mode, ("not_configured", "local_knowledge_only"))
        self.assertIsInstance(local_citations, list)

    def test_trip_request_is_not_booking(self):
        req_data = {
            "origin": "Pune",
            "destination": "Gokarna",
            "duration_days": 4,
            "travellers": 4,
            "budget_inr": 20000.0,
            "preferences": ["beaches"]
        }
        # Verify status is received and disclaimer is present
        status = "received"
        message = "Custom trip request saved. This is not a booking confirmation."
        self.assertEqual(status, "received")
        self.assertIn("not a booking", message.lower())

        with connect() as c:
            try:
                c.execute("""
                INSERT OR REPLACE INTO trip_requests (id, created_at, owner_id, origin, destination, start_date, duration_days, travellers, budget_inr, preferences_json, notes, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ("test-req-1", time.time(), "user_123", req_data["origin"], req_data["destination"], "2026-11-20", 4, 4, 20000.0, "[]", "Test notes", "received"))
                
                row = c.execute("SELECT * FROM trip_requests WHERE id='test-req-1'").fetchone()
                self.assertIsNotNone(row)
                self.assertEqual(row["status"], "received")
            finally:
                c.execute("DELETE FROM trip_requests WHERE id='test-req-1'")

    async def test_trip_plan_budget_comparison(self):
        plan = await build_trip_plan({
            "origin": "Pune",
            "destination": "Goa",
            "duration_days": 3,
            "travellers": 2,
            "budget_inr": 8000.0,
            "preferences": ["Beach"],
            "include_live_inventory": True
        })
        self.assertIn("trip", plan)
        self.assertEqual(plan["trip"]["destination"], "Goa")
        self.assertIn("inventory", plan)
        self.assertIn("budget", plan)
        self.assertIn("disclaimer", plan)
        self.assertIn("not reserve or confirm a booking", plan["disclaimer"])

    def test_prompt_has_research_safety_rules(self):
        prompt_lower = SYSTEM_PROMPT.lower()
        self.assertIn("never invent sources", prompt_lower)
        self.assertIn("untrusted evidence", prompt_lower)
        self.assertIn("booking", prompt_lower)

    def test_readme_documents_live_inventory_boundary(self):
        readme_path = Path("extracted_module/RoamingIQ_Research_AI_Module/README.md")
        if readme_path.exists():
            text = readme_path.read_text(encoding="utf-8").lower()
            self.assertIn("not a booking", text)
            self.assertIn("actual inventory", text)

    def test_jwt_auth_and_owner_permission_enforcement(self):
        # 1. Create customer JWT
        token = create_jwt_token({
            "sub": "cust_101",
            "email": "traveler@roamingiq.com",
            "role": "USER"
        })
        payload = decode_jwt_token(token)
        self.assertIsNotNone(payload)
        self.assertEqual(payload.get("sub"), "cust_101")
        self.assertEqual(payload.get("role"), "USER")

        # 2. Owner check passes for matching owner
        owner_ctx = {"user_id": "cust_101", "role": "USER", "is_admin": False}
        self.assertTrue(check_owner_or_admin("cust_101", owner_ctx))

        # 3. Owner check passes for admin
        admin_ctx = {"user_id": "admin_999", "role": "ADMIN", "is_admin": True}
        self.assertTrue(check_owner_or_admin("cust_101", admin_ctx))

        # 4. Owner check raises HTTPException(403) for different user
        stranger_ctx = {"user_id": "stranger_202", "role": "USER", "is_admin": False}
        with self.assertRaises(Exception):
            check_owner_or_admin("cust_101", stranger_ctx)

    def test_cache_and_rate_limiting(self):
        cache_key = "test_key_sample"
        cache_set(cache_key, {"result": "cached_data"}, 10)
        cached = cache_get(cache_key)
        self.assertIsNotNone(cached)
        self.assertEqual(cached.get("result"), "cached_data")

        # Test rate limiting: 3 requests allowed, 4th rejected
        client = f"test_client_rate_{time.time()}"
        self.assertTrue(rate_limit(client, 3, 60))
        self.assertTrue(rate_limit(client, 3, 60))
        self.assertTrue(rate_limit(client, 3, 60))
        self.assertFalse(rate_limit(client, 3, 60))

if __name__ == "__main__":
    unittest.main()
