"""
RoamingIQ AI Planner & Saved Trips API Endpoints (`/api/v1/ai/*`).
"""

from typing import Any, Dict

try:
    from fastapi import APIRouter, Depends
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Depends(dependency=None): return dependency

from ...core.auth import HTTPException, get_current_user, log_security_event
from .payments import has_active_itinerary_subscription, has_destination_itinerary_access
from ...services.destination_service import destination_service
from ...services.ai_planner_service import (
    AiChatRequest,
    AiItineraryRequest,
    SaveTripRequest,
    ai_planner_service,
)

router = APIRouter(prefix="/ai", tags=["AI Trip Planner & Concierge"])


def _require_user_id(current_user: Any) -> str:
    if not isinstance(current_user, dict) or not current_user.get("user_id"):
        raise HTTPException(status_code=401, detail="Authentication required.")
    return str(current_user["user_id"]).strip()


def _require_itinerary_pass(current_user: Dict[str, Any], user_id: str, destination: str = "") -> None:
    role = str(current_user.get("role") or "CUSTOMER").upper()
    if role in ("ADMIN", "SUPERADMIN"):
        return
    if has_active_itinerary_subscription(user_id):
        return
    if destination:
        item = destination_service.get_by_id_or_slug(destination, include_drafts=False)
        if item and destination.strip().casefold() in {str(item.get(k) or "").casefold() for k in ("id", "slug", "name")} and has_destination_itinerary_access(user_id, item["id"]):
            return
    raise HTTPException(status_code=402, detail="An active pass covering this destination is required.")


@router.post("/itinerary")
async def generate_ai_itinerary(
    body: AiItineraryRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Generates a structured day-wise India travel itinerary via Gemini API (server-side key),
    with Pydantic JSON validation, 1 automatic retry, 24h caching, 20/day rate limit,
    30s timeout, and friendly offline rules fallback.
    """
    user_id = _require_user_id(current_user)
    _require_itinerary_pass(current_user, user_id, body.destination)
    allowed, daily_limit = ai_planner_service.check_daily_rate_limit(user_id)
    if not allowed:
        log_security_event(
            "AI_ITINERARY_RATE_LIMITED",
            user_id,
            str(current_user.get("role") or "CUSTOMER").upper(),
            "REJECTED",
            f"Daily AI itinerary limit ({daily_limit}/day) reached for '{user_id}'",
        )
        raise HTTPException(
            status_code=429,
            detail=f"You have reached your daily limit of {daily_limit} AI itineraries. Please try again tomorrow.",
        )

    return await ai_planner_service.generate_itinerary(body, user_id=user_id)


@router.post("/chat")
async def ai_concierge_chat(
    body: AiChatRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Open-ended concierge chat requires a catalogue-wide pass."""
    user_id = _require_user_id(current_user)
    _require_itinerary_pass(current_user, user_id)
    allowed, daily_limit = ai_planner_service.check_daily_rate_limit(user_id)
    if not allowed:
        raise HTTPException(
            status_code=429,
            detail=f"Daily AI usage limit ({daily_limit}/day) reached. Please try again tomorrow.",
        )
    return await ai_planner_service.generate_chat_reply(body, user_id=user_id)


@router.get("/saved-trips")
async def list_saved_trips(
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Lists persisted AI saved trips for the authenticated user."""
    user_id = _require_user_id(current_user)
    trips = ai_planner_service.list_saved_trips(user_id)
    return {"status": "SUCCESS", "trips": trips, "total": len(trips)}


@router.post("/saved-trips")
async def save_ai_trip(
    body: SaveTripRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Persists a generated AI itinerary into the `saved_trips` table."""
    user_id = _require_user_id(current_user)
    _require_itinerary_pass(current_user, user_id, body.destination)
    saved = ai_planner_service.save_trip(user_id, body)
    return {"status": "SUCCESS", "trip": saved, "message": "Trip saved successfully."}


@router.delete("/saved-trips/{trip_id}")
async def delete_ai_saved_trip(
    trip_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Deletes a saved AI trip owned by the authenticated user (or Admin)."""
    user_id = _require_user_id(current_user)
    is_admin = bool(current_user.get("is_admin") or current_user.get("role") in ("ADMIN", "SUPERADMIN"))
    try:
        deleted = ai_planner_service.delete_saved_trip(user_id, trip_id, is_admin=is_admin)
    except PermissionError:
        raise HTTPException(status_code=403, detail="Access denied.")
    if not deleted:
        raise HTTPException(status_code=404, detail="Saved trip not found.")
    return {"status": "SUCCESS", "deleted_id": trip_id}
