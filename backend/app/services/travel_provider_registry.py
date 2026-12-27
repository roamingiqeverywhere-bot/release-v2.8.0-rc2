"""Secret-free provider capability registry for RoamingIQ discovery.
Providers are not marked connected until credentials, terms, attribution and
runtime connectivity have been verified. Discovery data is never booking stock.
"""
from typing import Any, Dict, List
from .geoapify_service import geoapify_places_pilot

class TravelProviderRegistry:
    def list_providers(self) -> List[Dict[str, Any]]:
        return [
            {
                "provider_id": "roamingiq_bus_catalog",
                "name": "RoamingIQ Operator Bus Catalog",
                "categories": ["bus"],
                "integration_state": "AVAILABLE",
                "inventory_state": "OPERATOR_MANAGED_OR_LIVE_IF_EXPLICITLY_CONNECTED",
                "booking_supported": False,
                "booking_note": "Indicative schedules require operator quote and confirmation.",
            },
            {
                "provider_id": "jodoyatra",
                "name": "JodoYatra Developer API",
                "categories": ["train", "bus", "station", "destination"],
                "integration_state": "PENDING_API_ACCESS",
                "access_state": "EARLY_ACCESS_KEY_BY_REQUEST",
                "published_free_quota": {"requests_per_month": 30000, "requests_per_minute": 60},
                "inventory_state": "TIMETABLE_AND_CORRIDOR_DISCOVERY_ONLY",
                "booking_supported": False,
                "booking_note": "Journey discovery only; not an authorised ticket seller. Preserve source, lastVerified and scheduled/estimated labels.",
                "attribution_required": True,
            },
            {
                "provider_id": "geoapify",
                "name": "Geoapify Places (admin pilot)",
                "categories": ["attraction", "point_of_interest"],
                "integration_state": geoapify_places_pilot.readiness(),
                "inventory_state": "DISCOVERY_ONLY_NOT_LIVE_AVAILABILITY",
                "booking_supported": False,
                "attribution_required": True,
                "booking_note": "Admin-only coverage pilot; no public availability, prices, booking or payment.",
            },
            {
                "provider_id": "opentripmap",
                "name": "OpenTripMap Places API",
                "categories": ["attraction", "restaurant", "hotel", "hostel", "destination", "point_of_interest"],
                "integration_state": "BLOCKED_PENDING_COMMERCIAL_PERMISSION",
                "access_state": "API_KEY_AND_COMMERCIAL_RIGHTS_REQUIRED",
                "published_free_quota": {"requests_per_day": 5000, "requests_per_second": 10},
                "free_plan_use": "NON_COMMERCIAL_ONLY",
                "inventory_state": "PLACE_DISCOVERY_ONLY_NOT_LIVE_AVAILABILITY",
                "booking_supported": False,
                "booking_note": "Do not enable for RoamingIQ production on the free non-commercial plan. Obtain written commercial permission or a suitable commercial plan first.",
                "attribution_required": True,
            },
        ]

    def get_provider(self, provider_id: str) -> Dict[str, Any] | None:
        return next((item for item in self.list_providers() if item["provider_id"] == provider_id), None)

travel_provider_registry = TravelProviderRegistry()