import unittest
from unittest.mock import patch

from fastapi import HTTPException
from backend.app.api.endpoints.travel_search import unified_travel_search
from backend.app.services.travel_provider_registry import travel_provider_registry


class TestTravelProviderRegistry(unittest.TestCase):
    def test_jodoyatra_is_pending_access_and_not_a_booking_provider(self):
        provider = travel_provider_registry.get_provider("jodoyatra")
        self.assertEqual(provider["integration_state"], "PENDING_API_ACCESS")
        self.assertFalse(provider["booking_supported"])
        self.assertEqual(provider["published_free_quota"]["requests_per_month"], 30000)

    def test_opentripmap_free_plan_is_blocked_pending_commercial_permission(self):
        provider = travel_provider_registry.get_provider("opentripmap")
        self.assertEqual(provider["integration_state"], "BLOCKED_PENDING_COMMERCIAL_PERMISSION")
        self.assertEqual(provider["free_plan_use"], "NON_COMMERCIAL_ONLY")
        self.assertFalse(provider["booking_supported"])

    def test_provider_status_does_not_expose_credential_fields(self):
        # Public readiness metadata may explain that credentials are required.
        # The security invariant is that credential values/fields are never returned.
        forbidden_field_names = {
            "api_key",
            "api_secret",
            "secret",
            "client_secret",
            "access_token",
            "refresh_token",
            "password",
            "authorization",
        }

        def assert_no_credential_fields(value):
            if isinstance(value, dict):
                for key, nested in value.items():
                    self.assertNotIn(str(key).lower(), forbidden_field_names)
                    assert_no_credential_fields(nested)
            elif isinstance(value, (list, tuple)):
                for nested in value:
                    assert_no_credential_fields(nested)

        assert_no_credential_fields(travel_provider_registry.list_providers())


class TestUnifiedTravelSearch(unittest.IsolatedAsyncioTestCase):
    async def test_rejects_unsupported_category(self):
        with self.assertRaises(HTTPException):
            await unified_travel_search(category="train")

    async def test_bus_search_marks_unconfirmed_inventory_as_quote_required(self):
        bus = {
            "id": "bus-1", "operator_id": "operator-1", "operator_name": "Verified Operator",
            "origin": "Pune", "destination": "Goa", "departure_time": "21:00",
            "arrival_time": "07:00", "duration": "10h", "min_fare_inr": 900,
            "max_fare_inr": 1200, "is_live_connected": 0, "live_available_seats": None,
            "booking_mode": "ASSISTED_BOOKING", "verification_status": "OPERATOR_VERIFIED",
            "data_source": "REFERENCE_SCHEDULE",
        }
        with patch("backend.app.api.endpoints.travel_search.bus_route_service.search_private_buses", return_value=[bus]):
            # Direct calls bypass FastAPI's Query parameter injection; pass the
            # same integer value that the HTTP layer supplies for its default.
            response = await unified_travel_search(
                category="bus", origin="Pune", destination="Goa", limit=50
            )
        self.assertEqual(response["total_results"], 1)
        self.assertEqual(response["results"][0]["availability_state"], "QUOTE_REQUIRED")
        self.assertIsNone(response["results"][0]["available_seats"])
        self.assertFalse(response["results"][0]["is_bookable_here"])

    async def test_missing_bus_route_inputs_are_rejected(self):
        with self.assertRaises(HTTPException):
            await unified_travel_search(category="bus", origin="Pune", destination="")


if __name__ == "__main__":
    unittest.main()
