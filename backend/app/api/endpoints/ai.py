"""
RoamingIQ AI Planner & Saved Trips API Endpoints (`/api/v1/ai/*`).
"""

import asyncio
import time
import logging
from ...core.db import connect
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
    catalogue_place_text,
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
    Generates a structured day-wise India travel itinerary via the configured provider (server-side key),
    with Pydantic JSON validation, 1 automatic retry, 24h caching, 20/day rate limit,
    30s timeout, and friendly offline rules fallback.
    """
    user_id = _require_user_id(current_user)
    await asyncio.to_thread(_require_itinerary_pass,current_user,user_id,body.destination)
    allowed, daily_limit = await asyncio.to_thread(ai_planner_service.check_daily_rate_limit,user_id)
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


def _chat_scope(user, uid, requested):
    if str(user.get("role", "")).upper() in ("ADMIN", "SUPERADMIN") or has_active_itinerary_subscription(uid):
        return None
    now = time.time()
    with connect() as c:
        rows = c.execute("""
            SELECT DISTINCT d.id,d.name,d.slug FROM membership_entitlements e
            JOIN bookings b ON b.id=e.booking_id AND b.user_id=e.user_id
            JOIN destinations d ON d.id=b.sub_item_id
            WHERE e.user_id=? AND e.plan_id='plan_daily' AND e.status='ACTIVE'
            AND b.category='MEMBERSHIP' AND b.item_id=e.plan_id
            AND d.status='PUBLISHED' AND d.is_published=1
            AND e.granted_at>? AND e.granted_at<=?
        """, (uid, now-86400, now)).fetchall()
    key = catalogue_place_text(requested or "")
    matches = [dict(r) for r in rows if not key or key in {str(r[k]).casefold() for k in ("id","slug","name")}]
    if len(matches) != 1:
        raise HTTPException(status_code=402, detail="Choose a destination covered by your active pass.")
    return matches[0]


def _chat_metric(result, elapsed):
    try:
        with connect() as c:
            c.execute("""INSERT INTO usage_events(created_at,route,cache_hit,model,status,duration_ms)
                         VALUES (?,'/ai/chat',0,?,?,?)""",
                      (time.time(), ((result.get("attempted_provider") or result.get("provider") or "local") + "/" + (result.get("attempted_model") or result.get("model") or ""))[:64],
                       (result.get("error_category") or result["source"])[:32], elapsed))
    except Exception as exc:
        logging.getLogger(__name__).warning("AI metric unavailable %s", type(exc).__name__)


@router.post("/chat")
async def ai_concierge_chat(
    body: AiChatRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Resolve scope on each turn, including after pass expiry."""
    user_id = _require_user_id(current_user)
    scope = await asyncio.to_thread(_chat_scope, current_user, user_id, body.destination)
    if scope:
        body.destination = scope["name"]
    allowed, daily_limit = await asyncio.to_thread(ai_planner_service.check_daily_rate_limit, user_id)
    if not allowed:
        raise HTTPException(
            status_code=429,
            detail=f"Daily AI usage limit ({daily_limit}/day) reached. Please try again tomorrow.",
        )
    started = time.monotonic()
    try:
        result = await ai_planner_service.generate_chat_reply(body, user_id=user_id, scope=scope)
    except Exception as exc:
        logging.getLogger(__name__).exception("Chat failed: %s",type(exc).__name__,exc_info=False)
        result = {"status":"ERROR","source":"ai_unavailable","error_category":"internal",
                  "reply":"The travel planner is temporarily unavailable. Please retry."}
    result["duration_ms"] = round((time.monotonic()-started)*1000)
    await asyncio.to_thread(_chat_metric, result, result["duration_ms"])
    if result.get("status")=="ERROR":
        raise HTTPException(status_code=503,detail=result["reply"])
    return result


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
    await asyncio.to_thread(_require_itinerary_pass,current_user,user_id,body.destination)
    try:
        saved = await asyncio.to_thread(ai_planner_service.save_trip,user_id,body)
    except PermissionError:
        raise HTTPException(status_code=403,detail="Trip is not editable.")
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
