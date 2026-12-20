"""Provider registry for the additive RoamingIQ travel search aggregator.

This first phase deliberately exposes only the existing operator-managed bus
catalog. External supplier adapters are marked unavailable until credentials,
contracts and booking callbacks have been verified. No inventory is fabricated.
"""
from typing import Any, Dict, List


EXTERNAL_PROVIDER_CATEGORIES = ("train", "flight", "hotel", "hostel")


class TravelProviderRegistry:
    """Small, secret-free capability registry; never returns credentials."""

    def list_providers(self) -> List[Dict[str, Any]]:
        return [
            {
                "provider_id": "roamingiq_bus_catalog",
                "name": "RoamingIQ Operator Bus Catalog",
                "category": "bus",
                "integration_state": "AVAILABLE",
                "inventory_state": "OPERATOR_MANAGED_OR_LIVE_IF_EXPLICITLY_CONNECTED",
                "booking_supported": False,
                "booking_note": "Search results are indicative. Continue through the existing verified operator quote and booking workflow.",
            },
            *[
                {
                    "provider_id": f"external_{category}",
                    "name": f"External {category.title()} Supplier Adapter",
                    "category": category,
                    "integration_state": "NOT_CONFIGURED",
                    "inventory_state": "UNAVAILABLE",
                    "booking_supported": False,
                    "booking_note": "No supplier credentials or authorised booking contract are configured.",
                }
                for category in EXTERNAL_PROVIDER_CATEGORIES
            ],
        ]

    def get_provider(self, provider_id: str) -> Dict[str, Any] | None:
        return next((item for item in self.list_providers() if item["provider_id"] == provider_id), None)


travel_provider_registry = TravelProviderRegistry()
