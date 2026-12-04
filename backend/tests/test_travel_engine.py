import os
import tempfile
import time
import unittest

from backend.app.core.config import settings
from backend.app.core.db import init_db
from backend.app.services.ai_service import ai_service
from backend.app.services.destination_service import destination_service
from backend.app.services.itinerary_service import itinerary_service
from backend.app.services.inventory_service import inventory_service
from backend.app.services.geo_service import geo_service
from backend.app.services.bus_route_service import bus_route_service
from backend.app.core.cache import cache
from backend.app.core.rate_limiter import rate_limiter

class TestTravelAiEngine(unittest.TestCase):
    _temp_dir = None
    _orig_db_path = None

    @classmethod
    def setUpClass(cls):
        cls._temp_dir = tempfile.TemporaryDirectory()
        cls._orig_db_path = settings.DATABASE_PATH
        test_db = os.path.join(cls._temp_dir.name, "test_travel_engine.db")
        settings.DATABASE_PATH = test_db
        init_db()
        bus_route_service.ensure_tables()
        bus_route_service.seed_private_bus_database()

    @classmethod
    def tearDownClass(cls):
        settings.DATABASE_PATH = cls._orig_db_path
        if cls._temp_dir:
            cls._temp_dir.cleanup()


    def test_intent_extraction(self):
        query = "Plan a 3-day beach and nightlife trip to Goa from Pune for 4 friends under 8k in a resort"
        prefs = ai_service.extract_intent(query)
        self.assertEqual(prefs["destination"], "Goa")
        self.assertEqual(prefs["origin"], "Pune")
        self.assertEqual(prefs["duration_days"], 3)
        self.assertEqual(prefs["travellers_count"], 4)
        self.assertEqual(prefs["group_type"], "Friends")
        self.assertEqual(prefs["budget_inr"], 8000)
        self.assertEqual(prefs["accommodation_type"], "Resort")
        self.assertIn("Beach", prefs["interests"])
        self.assertIn("Nightlife", prefs["interests"])

    def test_missing_information_detection(self):
        # Short vague message with missing parameters
        missing = ai_service.find_missing_information("hello", {"destination": "Goa"})
        self.assertTrue(len(missing) > 0)
        self.assertTrue(any("Duration" in m for m in missing))

    def test_destination_knowledge_retrieval(self):
        dest = destination_service.get_destination("Sahyadri Valley Reserve")
        self.assertEqual(dest["name"], "Sahyadri Valley Reserve")
        self.assertTrue(len(dest["top_attractions"]) >= 2)
        self.assertTrue(len(dest["famous_foods"]) >= 2)
        self.assertIn("source_url", dest)
        self.assertIn("license_attribution", dest)
        self.assertEqual(dest["review_status"], "VERIFIED")

    def test_itinerary_clustering_and_generation(self):
        prefs = {
            "origin": "Pune",
            "destination": "Goa",
            "duration_days": 3,
            "budget_inr": 8000,
            "travellers_count": 2,
            "group_type": "Couple",
            "interests": ["Beach", "Relaxation"],
            "accommodation_type": "Resort"
        }
        plan = itinerary_service.generate_plan(prefs)
        self.assertEqual(len(plan["day_plans"]), 3)
        for day in plan["day_plans"]:
            self.assertTrue(len(day["activities"]) >= 2)
            self.assertTrue(len(day["suggested_meals"]) >= 2)
            self.assertTrue(day["estimated_day_cost_inr"] > 0)

        # Assert separation of verified facts and estimates
        self.assertTrue(len(plan["verified_facts"]) > 0)
        self.assertTrue(len(plan["estimates_and_assumptions"]) > 0)

    def test_budget_calculation_and_overbudget_warning(self):
        # Very low budget test: ₹2,000 for 4 days in a resort -> must be flagged as over budget
        tight_prefs = {
            "duration_days": 4,
            "travellers_count": 2,
            "budget_inr": 2000,
            "accommodation_type": "Resort"
        }
        budget = itinerary_service.calculate_budget(tight_prefs, {"price_per_night_inr": 4500}, {"fare_inr": 1250})
        self.assertTrue(budget["is_over_budget"])
        self.assertTrue(len(budget["cost_saving_tips"]) > 0)

        # Generous budget test: ₹25,000 for 2 days in a hostel -> within budget
        generous_prefs = {
            "duration_days": 2,
            "travellers_count": 2,
            "budget_inr": 25000,
            "accommodation_type": "Hostel"
        }
        budget2 = itinerary_service.calculate_budget(generous_prefs, {"price_per_night_inr": 600}, {"fare_inr": 950})
        self.assertFalse(budget2["is_over_budget"])

    def test_inventory_filtering_and_status(self):
        buses = inventory_service.search_buses("Pune", "Goa")
        self.assertTrue(len(buses) > 0)
        for b in buses:
            self.assertIn(b["source_status"], ["LIVE", "OPERATOR_MANAGED", "CURATED"])

        stays = inventory_service.search_stays("Goa", "Hostel")
        self.assertTrue(len(stays) > 0)
        self.assertEqual(stays[0]["category"], "Hostel")

    def test_cache_and_rate_limiter(self):
        cache.clear()
        cache.set("test_key", {"data": 123}, ttl=10)
        self.assertEqual(cache.get("test_key")["data"], 123)

        stats = cache.stats()
        self.assertEqual(stats["active_items"], 1)

        # Rate limiter allows under limit
        client = "test_user_ip_1"
        rate_limiter.reset(client)
        for _ in range(10):
            self.assertTrue(rate_limiter.is_allowed(client))

    def test_fallback_mode_response(self):
        # AI service produces complete verified structured response in fallback mode
        res = ai_service.generate_chat_response("Plan a trip to Goa for 2 days under 8000")
        self.assertIsNotNone(res["generated_plan"])
        self.assertEqual(res["generated_plan"]["destination"], "Goa")
        self.assertTrue(len(res["generated_plan"]["day_plans"]) == 2)
        self.assertIn("roamingiq", res["generated_plan"]["source_attribution"].lower())

if __name__ == "__main__":
    unittest.main()
