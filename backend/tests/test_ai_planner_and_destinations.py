"""
Unit tests for RoamingIQ Fix Pack Steps 1.4, 3, 4, and 6.4:
- AI JSON parsing (including markdown-fenced JSON), Pydantic validation, 1 retry on malformed JSON
- 24h caching for identical AI itinerary requests
- Per-user daily AI rate limit (20/day)
- Offline fallback when Gemini key is absent or provider fails
- saved_trips CRUD persistence
- 30 India destinations seed script + server-side search, category filtering & pagination
- Support threads endpoint returning [] cleanly for a user with no tickets
- CORS wildcard stripping
"""

import json
import os
import tempfile
import unittest
from unittest.mock import patch

from backend.app.core import db
from backend.app.core.cache import cache
from backend.app.core.config import Settings, settings
from backend.app.api.endpoints.destinations import list_destinations_catalog, search_destination_places
from backend.app.api.endpoints.support import list_support_threads
from backend.app.services.ai_planner_service import (
    AiItineraryRequest,
    SaveTripRequest,
    ai_daily_rate_limiter,
    ai_planner_service,
    parse_and_validate_itinerary_json,
)
from backend.scripts.seed_destinations import INDIA_DESTINATIONS_SEED, seed_30_india_destinations
from backend.scripts import seed_android_curated_destinations as android_seed


class TestAiPlannerAndDestinations(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        self._tmp = tempfile.TemporaryDirectory()
        self._orig_db_path = settings.DATABASE_PATH
        self._orig_db_url = settings.DATABASE_URL
        self._orig_gemini_key = settings.GEMINI_API_KEY
        settings.DATABASE_PATH = os.path.join(self._tmp.name, "test_fixpack.db")
        settings.database_path = settings.DATABASE_PATH
        settings.DATABASE_URL = ""
        settings.database_url = ""
        settings.GEMINI_API_KEY = ""
        settings.gemini_api_key = ""
        cache.clear()
        db.init_db()

    def tearDown(self):
        settings.DATABASE_PATH = self._orig_db_path
        settings.database_path = self._orig_db_path
        settings.DATABASE_URL = self._orig_db_url
        settings.database_url = self._orig_db_url
        settings.GEMINI_API_KEY = self._orig_gemini_key
        settings.gemini_api_key = self._orig_gemini_key
        cache.clear()
        self._tmp.cleanup()

    def test_parse_valid_fenced_json_itinerary(self):
        raw = """```json
        {
          "title": "3-Day Goa Coastal Escape",
          "destination": "Goa",
          "origin": "Pune",
          "overview": "Sunsets, heritage streets, and beaches.",
          "days": [
            {
              "day": 1,
              "title": "North Goa Beaches & Fort Aguada",
              "area_focus": "Calangute & Candolim",
              "estimated_cost_inr": 2500,
              "morning": [{"time": "09:00 AM", "title": "Fort Aguada", "description": "Sea views", "location": "Sinquerim", "estimated_cost_inr": 200}],
              "afternoon": [{"time": "01:30 PM", "title": "Goan Thali Lunch", "description": "Local seafood", "location": "Candolim", "estimated_cost_inr": 600}],
              "evening": [{"time": "06:00 PM", "title": "Chapora Sunset", "description": "Golden hour", "location": "Vagator", "estimated_cost_inr": 300}],
              "meals": ["Poi & Omelette", "Fish Curry Rice"]
            }
          ],
          "estimated_cost_inr": 7500,
          "travel_tips": ["Rent a scooter with valid license"],
          "budget_summary": {
            "stay_inr": 3000,
            "transport_inr": 1500,
            "food_inr": 1800,
            "activities_inr": 1200,
            "total_inr": 7500,
            "per_person_inr": 3750,
            "within_budget": true,
            "notes": "Comfortable mid-range budget."
          }
        }
        ```"""
        parsed = parse_and_validate_itinerary_json(raw)
        self.assertEqual(parsed.destination, "Goa")
        self.assertEqual(len(parsed.days), 1)
        self.assertEqual(parsed.days[0].morning[0].title, "Fort Aguada")
        self.assertEqual(parsed.budget_summary.total_inr, 7500)

    def test_parse_invalid_json_raises(self):
        with self.assertRaises(Exception):
            parse_and_validate_itinerary_json("not json at all")

    async def test_retry_once_on_invalid_json_then_cache_24h(self):
        calls = {"count": 0}
        valid_payload = json.dumps({
            "title": "2-Day Hampi Ruins Trail",
            "destination": "Hampi",
            "origin": "Bengaluru",
            "overview": "UNESCO boulder heritage.",
            "days": [
                {
                    "day": 1,
                    "title": "Virupaksha & Hemakuta",
                    "area_focus": "Hampi Bazaar",
                    "estimated_cost_inr": 2000,
                    "morning": [{"time": "08:30 AM", "title": "Virupaksha Temple", "description": "Historic temple", "location": "Hampi", "estimated_cost_inr": 100}],
                    "afternoon": [{"time": "02:00 PM", "title": "Vittala Stone Chariot", "description": "Iconic monument", "location": "Hampi", "estimated_cost_inr": 400}],
                    "evening": [{"time": "05:45 PM", "title": "Matanga Hill Sunset", "description": "Panoramic sunset", "location": "Hampi", "estimated_cost_inr": 0}],
                    "meals": ["Masala Dosa", "North Karnataka Thali"],
                }
            ],
            "estimated_cost_inr": 4200,
            "travel_tips": ["Carry a hat and water bottle."],
            "budget_summary": {
                "stay_inr": 1800,
                "transport_inr": 1000,
                "food_inr": 800,
                "activities_inr": 600,
                "total_inr": 4200,
                "per_person_inr": 2100,
                "within_budget": True,
                "notes": "Well within budget.",
            },
        })

        def flaky_llm(**kwargs):
            calls["count"] += 1
            if calls["count"] == 1:
                return "{invalid json missing closing brace"
            return valid_payload

        req = AiItineraryRequest(destination="Hampi", origin="Bengaluru", days=2, travelers=2, budget_per_person_inr=4000, mood="Heritage")
        first = await ai_planner_service.generate_itinerary(req, user_id="u_retry_test", llm_caller=flaky_llm)
        self.assertEqual(first["source"], "ai")
        self.assertFalse(first["cached"])
        self.assertEqual(calls["count"], 2)  # Failed once, retried once and succeeded

        # Identical second request should hit 24h cache without calling LLM again
        second = await ai_planner_service.generate_itinerary(req, user_id="u_retry_test", llm_caller=flaky_llm)
        self.assertTrue(second["cached"])
        self.assertEqual(calls["count"], 2)

    async def test_offline_fallback_when_no_api_key(self):
        req = AiItineraryRequest(destination="Manali", origin="Delhi", days=3, travelers=2, budget_per_person_inr=8000, mood="Hill")
        res = await ai_planner_service.generate_itinerary(req, user_id="u_offline_test")
        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["source"], "offline_smart_planner")
        self.assertEqual(len(res["itinerary"]["days"]), 3)
        self.assertNotIn("unconfigured", str(res.get("notice") or "").lower())

    async def test_conversation_preserves_followups_and_grounding(self):
        from backend.app.services.ai_planner_service import AiChatRequest
        from backend.app.services.destination_service import destination_service
        from backend.app.core.db import connect
        from unittest.mock import Mock
        # Use a real published row from the isolated fixture catalogue.
        seed_30_india_destinations()
        with connect() as c:
            row = c.execute("SELECT id,name FROM destinations WHERE status='PUBLISHED' AND is_published=1 LIMIT 1").fetchone()
        self.assertIsNotNone(row)
        request = AiChatRequest(message="Make it cheaper", history=[
            {"role":"user", "content":"Plan a trip to " + row["name"]},
            {"role":"assistant", "content":"Here is a three-day plan."},
        ])
        caller = Mock(return_value="Here is a revised budget itinerary.")
        reply = await ai_planner_service.generate_chat_reply(request, user_id="chat_test", llm_caller=caller)
        self.assertEqual(reply["source"], "ai")
        self.assertIn("revised budget", reply["reply"])
        kwargs = caller.call_args.kwargs
        self.assertEqual(kwargs["prompt"], "Make it cheaper")
        self.assertEqual(kwargs["history"][0]["role"], "user")
        self.assertIn("Published catalogue evidence", kwargs["system_instruction"])
        self.assertIn(row["name"], kwargs["system_instruction"])
        self.assertFalse(kwargs["json_mode"])

    async def test_daily_chat_uses_only_granted_guide_and_retains_followup(self):
        from backend.app.api.endpoints import ai
        from backend.app.services.ai_planner_service import AiChatRequest
        from unittest.mock import Mock
        from backend.app.core.db import connect
        import time
        seed_30_india_destinations()
        with connect() as c:
            row = c.execute("SELECT id,name FROM destinations WHERE status='PUBLISHED' AND is_published=1 LIMIT 1").fetchone()
            c.execute("""INSERT INTO bookings(id,user_id,operator_id,item_id,sub_item_id,item_title,category,amount_paid_inr,status,date,reference_number,guest_name,created_at)
                      VALUES ('daily_chat','daily_user','op','plan_daily',?,'Daily','MEMBERSHIP',99,'CONFIRMED','2026-12-31','daily_ref','test',?)""",(row["id"],time.time()))
            c.execute("""INSERT INTO membership_entitlements(id,user_id,plan_id,booking_id,status,granted_by,granted_at)
                      VALUES ('ent_daily_chat','daily_user','plan_daily','daily_chat','ACTIVE','system',?)""",(time.time(),))
        user={"role":"CUSTOMER","user_id":"daily_user"}
        scope=ai._chat_scope(user,"daily_user",None)
        self.assertEqual(scope["id"],row["id"])
        with self.assertRaises(ai.HTTPException) as rejected:
            ai._chat_scope(user,"daily_user","uncovered_destination")
        self.assertEqual(rejected.exception.status_code,402)
        req=AiChatRequest(message="खर्च कमी कर",destination=row["name"],history=[{"role":"user","content":"Plan two days"}])
        caller=Mock(return_value="दोन दिवसांचा प्रवास")
        with patch.object(ai_planner_service,"_chat_destination_context",side_effect=AssertionError("No global retrieval")):
            data=await ai_planner_service.generate_chat_reply(req,user_id="daily_user",llm_caller=caller,scope=scope)
        self.assertEqual(data["source"],"ai")
        self.assertIn(row["name"],caller.call_args.kwargs["system_instruction"])
        self.assertEqual(caller.call_args.kwargs["history"][0]["content"],"Plan two days")
        with connect() as c:
            c.execute("UPDATE membership_entitlements SET granted_at=1 WHERE id='ent_daily_chat'")
        with self.assertRaises(ai.HTTPException):
            ai._chat_scope(user,"daily_user",row["name"])
        self.assertIsNone(ai._chat_scope({"role":"ADMIN"},"admin",None))

    def test_openai_current_model_requests_are_bounded_and_compatible(self):
        from backend.app.services.ai_planner_service import _call_openai_raw_sync
        from backend.app.services.ai_service import _call_openai_grounded
        from unittest.mock import MagicMock
        provider_response = MagicMock()
        provider_response.__enter__.return_value.read.return_value = json.dumps(
            {"choices": [{"message": {"content": "A useful travel answer"}}]}
        ).encode("utf-8")
        cfg = {"openai_model": "gpt-6-luna", "temperature": 0.3, "max_output_tokens": 1200}
        with patch.object(settings, "OPENAI_API_KEY", "fixture-not-a-real-key"), patch(
            "urllib.request.urlopen", return_value=provider_response
        ) as request:
            reply = _call_openai_raw_sync(prompt="Plan Goa", system_instruction="Travel planner",
                                          history=[{"role":"user", "content":"From Pune"}],
                                          config=cfg, json_mode=True)
            self.assertEqual(reply, "A useful travel answer")
            self.assertEqual(_call_openai_grounded("Plan Goa", cfg)["model"], "gpt-6-luna")
            for call in request.call_args_list:
                payload = json.loads(call.args[0].data)
                self.assertEqual(payload["model"], "gpt-6-luna")
                self.assertEqual(payload["max_completion_tokens"], 1200)
                self.assertEqual(payload["reasoning_effort"], "low")
                self.assertFalse(payload["store"])
                self.assertNotIn("temperature", payload)
                self.assertNotIn("max_tokens", payload)
                self.assertEqual(call.args[0].full_url, "https://api.openai.com/v1/chat/completions")
            planner = json.loads(request.call_args_list[0].args[0].data)
            self.assertEqual(planner["response_format"], {"type": "json_object"})
            self.assertEqual(planner["messages"][-2]["content"], "From Pune")

    async def test_chat_failure_uses_local_only_fallback(self):
        from backend.app.services.ai_planner_service import AiChatRequest, ai_service
        from unittest.mock import Mock, AsyncMock
        caller = Mock(side_effect=RuntimeError("provider unavailable"))
        with patch.object(ai_service, "generate_chat_response", return_value={"text":"Local suggestion"}) as local, \
                patch.object(ai_service, "generate_chat_response_async", new_callable=AsyncMock) as external:
            reply = await ai_planner_service.generate_chat_reply(
                AiChatRequest(message="Plan a trip to Beed"), user_id="chat_fixture", llm_caller=caller)
            self.assertEqual(reply["source"], "offline_smart_planner")
            self.assertEqual(reply["reply"], "Local suggestion")
            caller.assert_called_once()
            local.assert_called_once()
            external.assert_not_awaited()

    def test_daily_rate_limit_enforces_20_per_day(self):
        uid = "u_rl_daily_check"
        for i in range(20):
            allowed, limit = ai_planner_service.check_daily_rate_limit(uid)
            self.assertTrue(allowed, f"Call {i+1} should be allowed")
            self.assertEqual(limit, 20)
        allowed_21st, _ = ai_planner_service.check_daily_rate_limit(uid)
        self.assertFalse(allowed_21st)

    def test_saved_trips_crud_persistence(self):
        saved = ai_planner_service.save_trip(
            "u_saver_1",
            SaveTripRequest(
                title="3-Day Gokarna Trek",
                destination="Gokarna",
                params={"days": 3, "travelers": 2},
                itinerary={"days": [{"day": 1, "title": "Kudle & Om Beach"}]},
            ),
        )
        listed = ai_planner_service.list_saved_trips("u_saver_1")
        self.assertEqual(len(listed), 1)
        self.assertEqual(listed[0]["id"], saved["id"])
        self.assertEqual(listed[0]["destination"], "Gokarna")

        # Other user cannot delete
        with self.assertRaises(PermissionError):
            ai_planner_service.delete_saved_trip("u_other", saved["id"])

        self.assertTrue(ai_planner_service.delete_saved_trip("u_saver_1", saved["id"]))
        self.assertEqual(len(ai_planner_service.list_saved_trips("u_saver_1")), 0)

    async def test_30_india_destinations_seed_search_filter_pagination(self):
        self.assertEqual(len(INDIA_DESTINATIONS_SEED), 30)
        seeded = seed_30_india_destinations()
        self.assertEqual(seeded, 30)

        page1 = await list_destinations_catalog(search=None, category=None, page=1, limit=10)
        self.assertGreaterEqual(page1["total"], 30)
        self.assertEqual(len(page1["destinations"]), 10)
        self.assertTrue(page1["has_more"])

        beaches = await list_destinations_catalog(search=None, category="Beach", page=1, limit=50)
        self.assertGreaterEqual(beaches["total"], 5)
        self.assertTrue(any(d["name"] == "Goa" for d in beaches["destinations"]))

        search_hampi = await list_destinations_catalog(search="Hampi", category=None, page=1, limit=10)
        self.assertEqual(search_hampi["total"], 1)
        self.assertEqual(search_hampi["destinations"][0]["name"], "Hampi")
        from backend.app.core.db import connect
        with connect() as c:
            c.execute("UPDATE destinations SET overview=?, updated_at=? WHERE name=?", ("Road to Goa", 9999999999, "Hampi"))
        result = await search_destination_places(q="Goa", limit=1)
        self.assertEqual(result["results"][0]["name"], "Goa")
        exact = await search_destination_places(q="gOA", limit=60)
        self.assertEqual([r["name"] for r in exact["results"] if r["type"] == "destination"], ["Goa"])
        related = await search_destination_places(q="Road to Goa", limit=10)
        self.assertIn("Hampi", [r["name"] for r in related["results"]])


    async def test_place_search_returns_db_curated_attraction_details(self):
        destination = {
            "id": "dest_goa", "name": "Goa", "state": "Goa", "country": "India",
            "latitude": 15.2993, "longitude": 74.1240,
            "description": "Coastal destination", "overview": "Beaches",
            "cover_image_url": "https://example.test/goa.jpg",
            "guide": {"rich_attractions": [{
                "id": "attr_aguada", "name": "Fort Aguada", "category": "Fort",
                "description": "Historic coastal fort", "location_label": "Sinquerim, Goa",
                "map_query": "Fort Aguada Goa", "visit_duration": "2 hours",
                "entry_fee": "Free", "opening_hours": "Daylight", "best_time": "Morning",
            }]},
        }
        with patch("backend.app.api.endpoints.destinations.destination_service.list_destinations",
                   return_value=([destination], 1)), patch(
            "backend.app.api.endpoints.destinations.destination_service.get_by_id_or_slug",
            return_value=destination,
        ):
            result = await search_destination_places(q="Fort Aguada", limit=10)
        attractions = [item for item in result["results"] if item["type"] == "attraction"]
        self.assertEqual(len(attractions), 1)
        self.assertEqual(attractions[0]["name"], "Fort Aguada")
        self.assertTrue(attractions[0]["locked"])
        for key in ("location_label", "map_query", "visit_duration", "latitude", "longitude", "details"):
            self.assertNotIn(key, attractions[0])
        self.assertNotIn("guide", result["results"][0])

    async def test_public_guide_excludes_paid_content(self):
        from backend.app.api.endpoints.destinations import get_public_destination_guide
        guide = {
            "description": "Free overview", "day_itinerary": [{"title": "premium"}],
            "rich_attractions": [{"name": "Fort", "opening_hours": "06:00", "image_rights": "AI_GENERATED",
                                  "image_caption": "Not actual site", "image_gallery": ["premium photo"]}],
            "stay_recommendations": ["premium stay"], "local_food_guide": ["premium food"],
            "transport_guide": {"road": "premium transit"}, "travel_tips": ["premium tip"],
            "safety_tips": ["Essential safety"], "estimated_price_inr": 1000,
        }
        with patch("backend.app.api.endpoints.destinations.destination_service.get_by_id_or_slug",
                   return_value={"guide": guide}):
            result = await get_public_destination_guide("goa")
        for key in ("day_itinerary", "stay_recommendations", "local_food_guide", "transport_guide",
                    "travel_tips", "estimated_price_inr", "opening_hours", "image_gallery"):
            self.assertNotIn(key, str(result))
        self.assertNotIn("rich_attractions", result["guide"])
        self.assertNotIn("safety_tips", result["guide"])
        self.assertEqual(result["guide"]["description"], "Free overview")
        self.assertEqual(result["guide"], result["destination"]["guide"])
        self.assertIn("day_itinerary", guide)

    async def test_paid_destination_guide_uses_shared_entitlement_check(self):
        from backend.app.api.endpoints.destinations import get_paid_destination_guide
        from backend.app.core.auth import HTTPException
        customer = {"role": "CUSTOMER", "user_id": "test-user"}
        with patch("backend.app.api.endpoints.payments.has_destination_itinerary_access", return_value=False) as check, patch("backend.app.api.endpoints.destinations.destination_service.get_by_id_or_slug", return_value={"id":"dest_goa","guide":{}}):
            with self.assertRaises(HTTPException) as err:
                await get_paid_destination_guide("goa", customer)
            self.assertEqual(err.exception.status_code, 403)
            check.assert_called_once_with("test-user","dest_goa")
        guide = {"day_itinerary": [{"title": "Full guide"}], "stay_recommendations": [{"name": "Stay"}]}
        with patch("backend.app.api.endpoints.payments.has_destination_itinerary_access", return_value=True), patch(
            "backend.app.api.endpoints.destinations.destination_service.get_by_id_or_slug", return_value={"id":"dest_goa","guide": guide}
        ):
            self.assertEqual((await get_paid_destination_guide("goa", customer))["guide"], guide)

    def test_goa_curated_guide_has_public_detail_sections(self):
        payload = json.loads(android_seed.DATA_PATH.read_text(encoding="utf-8"))
        goa = next(item for item in payload["destinations"] if item.get("id") == "dest_goa")
        guide = goa["guide"]
        self.assertEqual(goa["slug"], "goa")
        self.assertGreaterEqual(len(guide["rich_attractions"]), 5)
        self.assertEqual(len(guide["day_itinerary"]), 3)
        self.assertGreaterEqual(len(guide["stay_recommendations"]), 3)
        self.assertGreaterEqual(len(guide["local_food_guide"]), 4)
        self.assertTrue(all(item.get("map_query") for item in guide["rich_attractions"]))
        self.assertTrue(guide["safety_tips"])
        self.assertTrue(guide["transport_guide"])

    def test_android_catalog_sync_imports_missing_without_overwriting_existing(self):
        payload = {"destinations": [
            {"id": "dest_existing", "name": "Existing", "guide": {"rich_attractions": []}},
            {"id": "dest_beed", "name": "Beed", "state": "Maharashtra",
             "guide": {"rich_attractions": [{"name": "Kankaleshwar Temple"}]}},
        ]}
        with tempfile.NamedTemporaryFile("w", encoding="utf-8", suffix=".json", delete=False) as handle:
            json.dump(payload, handle)
            data_path = handle.name
        imported = []
        try:
            with (
                patch.object(android_seed, "DATA_PATH", __import__("pathlib").Path(data_path)),
                patch.object(android_seed.destination_service, "get_by_id_or_slug",
                             side_effect=lambda key, include_drafts=True: {"id": key} if key == "dest_existing" else None),
                patch.object(android_seed.destination_service, "upsert_destination",
                             side_effect=lambda record, dest_id_override=None: imported.append(record)),
            ):
                result = android_seed.seed_missing_android_curated_destinations()
        finally:
            os.unlink(data_path)
        self.assertEqual(result["imported_count"], 1)
        self.assertEqual(result["skipped_count"], 1)
        self.assertEqual(imported[0]["id"], "dest_beed")
        self.assertTrue(imported[0]["is_published"])
        self.assertEqual(imported[0]["guide"]["rich_attractions"][0]["name"], "Kankaleshwar Temple")

    async def test_support_threads_returns_empty_list_cleanly(self):
        res = await list_support_threads(current_user={"user_id": "fresh_user_no_tickets", "role": "CUSTOMER"})
        self.assertEqual(res["threads"], [])
        self.assertEqual(res["total"], 0)

    def test_cors_never_allows_wildcard_origin(self):
        orig_env = os.environ.get("ALLOWED_ORIGINS")
        try:
            os.environ["ALLOWED_ORIGINS"] = "*,https://roamingiq.in"
            s = Settings()
            self.assertNotIn("*", s.ALLOWED_ORIGINS)
            self.assertIn("https://roamingiq.in", s.ALLOWED_ORIGINS)
        finally:
            if orig_env is None:
                os.environ.pop("ALLOWED_ORIGINS", None)
            else:
                os.environ["ALLOWED_ORIGINS"] = orig_env


if __name__ == "__main__":
    unittest.main()
