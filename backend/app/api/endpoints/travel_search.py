"""Unified travel discovery API.

Phase 1 reuses the existing approved bus route catalog. Train, flight and
accommodation supplier adapters remain explicitly unavailable until configured.
This endpoint does not create reservations or confirm availability.
"""
from typing import Optional
try:
    from fastapi import APIRouter, Depends, HTTPException, Query
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def get(self, *args, **kwargs): return lambda fn: fn
    def Depends(dependency=None): return dependency
    def Query(default=None, **kwargs): return default
    class HTTPException(Exception):
        def __init__(self, status_code: int, detail: str = ""):
            super().__init__(detail)
            self.status_code = status_code
            self.detail = detail

from ...core.auth import require_admin_key
from ...services.bus_route_service import bus_route_service, normalize_city_identifier
from ...services.travel_provider_registry import travel_provider_registry

router = APIRouter(prefix="/travel", tags=["Unified Travel Discovery"])


@router.get("/providers")
async def list_travel_providers():
    """Return public provider capability metadata without secrets."""
    return {
        "status": "success",
        "providers": travel_provider_registry.list_providers(),
        "booking_safety": "Search results are not reservations. Availability and price must be reconfirmed by the relevant operator.",
    }


@router.get("/search")
async def unified_travel_search(
    category: str = Query("all", description="all or bus"),
    origin: str = Query("", description="Origin city for bus search"),
    destination: str = Query("", description="Destination city"),
    date: str = Query("", description="Journey date in YYYY-MM-DD format"),
    limit: int = Query(50, ge=1, le=100),
):
    """Search currently supported inventory and explicitly report unsupported categories."""
    normalized_category = (category or "all").strip().lower()
    if normalized_category not in ("all", "bus"):
        raise HTTPException(status_code=422, detail="Supported search category is 'all' or 'bus' in this phase.")

    if normalized_category == "bus" and (not origin.strip() or not destination.strip()):
        raise HTTPException(status_code=422, detail="Origin and destination are required for bus search.")

    results = []
    searched_categories = []
    unavailable_categories = ["train", "flight", "hotel", "hostel"]

    if normalized_category in ("all", "bus"):
        searched_categories.append("bus")
        if origin.strip() and destination.strip():
            schedules = bus_route_service.search_private_buses(origin, destination, date=date)
            for item in schedules[:limit]:
                live_connected = bool(item.get("is_live_connected"))
                live_seats = item.get("live_available_seats")
                if live_connected and live_seats is not None:
                    availability_state = "LIVE_SEATS_REPORTED" if int(live_seats) > 0 else "NO_SEATS_REPORTED"
                else:
                    availability_state = "QUOTE_REQUIRED"
                results.append({
                    "id": str(item.get("id", "")),
                    "category": "bus",
                    "provider_id": "roamingiq_bus_catalog",
                    "operator_id": item.get("operator_id"),
                    "operator_name": item.get("operator_name"),
                    "origin": item.get("origin"),
                    "destination": item.get("destination"),
                    "departure_time": item.get("departure_time"),
                    "arrival_time": item.get("arrival_time"),
                    "duration": item.get("duration"),
                    "fare_min_inr": item.get("min_fare_inr"),
                    "fare_max_inr": item.get("max_fare_inr"),
                    "currency": "INR",
                    "availability_state": availability_state,
                    "available_seats": live_seats if live_connected else None,
                    "booking_mode": item.get("booking_mode"),
                    "source_status": item.get("verification_status"),
                    "data_source": item.get("data_source"),
                    "is_bookable_here": False,
                })

    origin_match = normalize_city_identifier(origin) if origin.strip() else None
    destination_match = normalize_city_identifier(destination) if destination.strip() else None
    return {
        "status": "success",
        "query": {
            "category": normalized_category,
            "origin": origin,
            "destination": destination,
            "normalized_origin": origin_match[1] if origin_match else origin,
            "normalized_destination": destination_match[1] if destination_match else destination,
            "date": date,
        },
        "total_results": len(results),
        "results": results,
        "searched_categories": searched_categories,
        "unavailable_categories": unavailable_categories,
        "availability_note": "Indicative schedules and fares are not confirmed inventory. A supplier/operator must reconfirm price and availability before payment.",
        "booking_note": "This endpoint is discovery-only and does not reserve seats, charge payments, or issue tickets.",
    }


@router.get("/admin-status", dependencies=[Depends(require_admin_key)])
async def get_travel_provider_admin_status():
    """Admin-only provider readiness view; never returns credentials."""
    providers = travel_provider_registry.list_providers()
    return {
        "status": "success",
        "configured_count": sum(1 for p in providers if p["integration_state"] == "AVAILABLE"),
        "not_configured_count": sum(1 for p in providers if p["integration_state"] != "AVAILABLE"),
        "providers": providers,
    }
