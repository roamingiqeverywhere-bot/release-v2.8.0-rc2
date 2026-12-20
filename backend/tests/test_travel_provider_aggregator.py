import unittest
from unittest.mock import patch

from fastapi import HTTPException
from backend.app.api.endpoints.travel_search import unified_travel_search, list_travel_providers
from backend.app.services.travel_provider_registry import travel_provider_registry


class TestTravelProviderRegistry(unittest.TestCase):
    def test_external_categories_are_explicitly_not_configured(self):
        providers = travel_provider_registry.list_providers()
        by_category = {item["category"]: item for item in providers}
        for category in ("train", "flight", "hotel", "hostel"):
            self.assertEqual(by_category[category]["integration_state"], "NOT_CONFIGURED")
            self.assertFalse(by_category[category]["booking_supported"])

    def test_provider_status_does_not_expose_credentials(self):
        response = travel_provider_registry.list_providers()
        serialized = repr(response).lower()
        self.assertNotIn("api_key", serialized)
        self.assertNotIn("secret", serialized)


class TestUnifiedTravelSearch(unittest.IsolatedAsyncioTestCase):
    async def test_rejects_unsupported_category(self):
        with self.assertRaises(HTTPException):
            await unified_travel_search(category="train")

    async def test_bus_search_marks_unconfirmed_inventory_as_quote_required(self):
        bus = {
            "id": "bus-1",
            "operator_id": "operator-1",
            "operator_name": "Verified Operator",
            "origin": "Pune",
            "destination": "Goa",
            "departure_time": "21:00",
            "arrival_time": "07:00",
            "duration": "10h",
            "min_fare_inr": 900,
            "max_fare_inr": 1200,
            "is_live_connected": 0,
            "live_available_seats": None,
            "booking_mode": "ASSISTED_BOOKING",
            "verification_status": "OPERATOR_VERIFIED",
            "data_source": "REFERENCE_SCHEDULE",
        }
        with patch("backend.app.api.endpoints.travel_search.bus_route_service.search_private_buses", return_value=[bus]):
            response = await unified_travel_search(category="bus", origin="Pune", destination="Goa")
        self.assertEqual(response["total_results"], 1)
        self.assertEqual(response["results"][0]["availability_state"], "QUOTE_REQUIRED")
        self.assertIsNone(response["results"][0]["available_seats"])
        self.assertFalse(response["results"][0]["is_bookable_here"])
        self.assertIn("train", response["unavailable_categories"])

    async def test_missing_bus_route_inputs_are_rejected(self):
        with self.assertRaises(HTTPException):
            await unified_travel_search(category="bus", origin="Pune", destination="")


if __name__ == "__main__":
    unittest.main()
