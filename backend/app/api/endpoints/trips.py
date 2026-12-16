import json
import time
import uuid
from typing import Dict, Any, Optional, List
try:
    from fastapi import APIRouter, Depends, HTTPException
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Depends(dependency=None): return dependency

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def model_dump(self):
            return self.__dict__

from ...core.config import settings
from ...core.db import connect
from ...core.auth import HTTPException, require_app_key, require_admin_key, get_current_user, check_owner_or_admin, log_security_event
from ...models.schemas import TripPlanRequest, TripRequestCreate
from ...services.trip_planner_service import build_trip_plan
from .support import SupportThreadCreateRequest, create_support_thread

router = APIRouter(prefix="/trips", tags=["Trips & Requests"])


class SavedItineraryRequest(BaseModel):
    id: Optional[str] = None
    title: str
    destination: str
    origin: str = "Pune"
    duration_days: int = 3
    travellers_count: int = 2
    budget_inr: int = 6000
    plan_json: str = "{}"


class TripProposalRequest(BaseModel):
    title: str
    total_price_inr: int
    duration_days: int = 3
    accommodation_summary: str = ""
    transport_summary: str = ""
    activities_summary: str = ""
    inclusions: List[str] = []
    exclusions: List[str] = []
    assigned_consultant: str = "RoamingIQ Travel Specialist"
    admin_notes: str = ""
    status: str = "PROPOSAL_SENT"


class TripRequestStatusUpdate(BaseModel):
    status: str
    admin_notes: Optional[str] = ""


@router.post("/plan", dependencies=[Depends(require_app_key)])
async def trip_plan(
    body: TripPlanRequest,
    current_user: Dict[str, Any] = Depends(require_app_key),
):
    if body.duration_days < 1:
        raise HTTPException(status_code=422, detail="Duration must be at least 1 day")
    try:
        payload = body.model_dump() if hasattr(body, "model_dump") else body.__dict__
        res = await build_trip_plan(payload)
        res["gemini_configured"] = bool(settings.GEMINI_API_KEY)
        res["ai_mode"] = "GEMINI_LIVE" if settings.GEMINI_API_KEY else "OFFLINE_DETERMINISTIC_FALLBACK"
        return res
    except Exception:
        raise HTTPException(status_code=503, detail="Trip planning data service is temporarily unavailable")


@router.post("/requests")
async def create_trip_request(
    body: TripRequestCreate,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Creates an authenticated custom trip request.
    Strictly requires a valid Bearer JWT (or authenticated user context) and binds owner_id
    to the authenticated caller unless caller is an ADMIN specifying an explicit owner_id.
    """
    if not current_user or not current_user.get("user_id"):
        raise HTTPException(status_code=401, detail="Authentication required to submit a custom trip request.")

    caller_id = current_user.get("user_id")
    is_admin = bool(current_user.get("is_admin") or current_user.get("role") in ("ADMIN", "SUPERADMIN"))
    owner_id = (body.owner_id if (is_admin and body.owner_id) else caller_id)

    rid = str(uuid.uuid4())
    now = time.time()
    with connect() as c:
        c.execute("""
        INSERT INTO trip_requests
        (id, created_at, owner_id, origin, destination, start_date, duration_days, travellers, budget_inr, preferences_json, notes, status)
        VALUES(?,?,?,?,?,?,?,?,?,?,?,'received')
        """, (
            rid,
            now,
            owner_id,
            body.origin,
            body.destination,
            body.start_date,
            body.duration_days,
            body.travellers,
            body.budget_inr,
            json.dumps(body.preferences, ensure_ascii=False),
            body.notes,
        ))
    thread_message = (
        f"Custom trip request {rid}\n"
        f"Route: {body.origin} to {body.destination}\n"
        f"Start date: {body.start_date or 'Flexible'}\n"
        f"Duration: {body.duration_days} days\n"
        f"Travellers: {body.travellers}\n"
        f"Budget per person: ₹{body.budget_inr if body.budget_inr is not None else 'Not specified'}\n"
        f"Preferences: {', '.join(body.preferences or [])}\n"
        f"Additional notes: {body.notes or 'None'}"
    )
    support_result = await create_support_thread(
        SupportThreadCreateRequest(
            subject=f"Custom Trip: {body.destination} ({body.duration_days} days) · {rid[:8]}",
            message=thread_message,
            category="CUSTOM_TRIP",
        ),
        current_user=current_user,
    )
    log_security_event("CUSTOM_TRIP_REQUEST_CREATED", caller_id, current_user.get("role", "CUSTOMER"), "SUCCESS", f"Trip request {rid} for {body.destination}", target_resource_id=rid)
    return {
        "id": rid,
        "owner_id": owner_id,
        "support_thread_id": support_result.get("thread_id", ""),
        "status": "received",
        "message": "Custom trip request saved and support conversation opened. This is not a booking confirmation.",
    }


@router.get("/requests")
async def list_trip_requests(
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    caller_id = current_user.get("user_id")
    is_admin = bool(current_user.get("is_admin") or current_user.get("role") in ("ADMIN", "SUPERADMIN"))
    with connect() as c:
        if is_admin:
            rows = c.execute("SELECT * FROM trip_requests ORDER BY created_at DESC LIMIT 200").fetchall()
        else:
            rows = c.execute("SELECT * FROM trip_requests WHERE owner_id=? ORDER BY created_at DESC LIMIT 100", (caller_id,)).fetchall()
    items = []
    for r in rows:
        d = dict(r)
        d["preferences"] = json.loads(d.pop("preferences_json", None) or "[]")
        raw_prop = d.pop("proposal_json", None) or ""
        try:
            d["proposal"] = json.loads(raw_prop) if raw_prop else None
        except Exception:
            d["proposal"] = None
        items.append(d)
    return {"status": "SUCCESS", "requests": items, "total": len(items)}


@router.get("/requests/{request_id}")
async def get_trip_request(
    request_id: str,
    user_context: Dict[str, Any] = Depends(get_current_user),
):
    with connect() as c:
        row = c.execute("SELECT * FROM trip_requests WHERE id=?", (request_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail="Trip request not found")
    out = dict(row)
    # Enforce owner/admin permission check
    check_owner_or_admin(out.get("owner_id"), user_context)
    out["preferences"] = json.loads(out.pop("preferences_json", None) or "[]")
    raw_prop = out.pop("proposal_json", None) or ""
    try:
        out["proposal"] = json.loads(raw_prop) if raw_prop else None
    except Exception:
        out["proposal"] = None
    return out


@router.post("/requests/{request_id}/proposal")
async def send_trip_request_proposal(
    request_id: str,
    body: TripProposalRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    if body.total_price_inr <= 0:
        raise HTTPException(status_code=422, detail="Proposal price must be greater than zero")

    actor_id = admin_auth.get("sub") or "admin"
    now = time.time()
    proposal_id = f"prop_{uuid.uuid4().hex[:8]}"
    proposal_obj = {
        "proposal_id": proposal_id,
        "request_id": request_id,
        "title": body.title.strip(),
        "total_price_inr": body.total_price_inr,
        "duration_days": body.duration_days,
        "accommodation_summary": body.accommodation_summary.strip(),
        "transport_summary": body.transport_summary.strip(),
        "activities_summary": body.activities_summary.strip(),
        "inclusions": body.inclusions,
        "exclusions": body.exclusions,
        "assigned_consultant": body.assigned_consultant.strip(),
        "status": "SENT",
        "sent_at": now,
    }
    target_status = (body.status or "PROPOSAL_SENT").strip().upper()
    with connect() as c:
        row = c.execute("SELECT * FROM trip_requests WHERE id=?", (request_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Custom trip request not found")
        c.execute(
            """
            UPDATE trip_requests
            SET status=?, proposal_json=?, assigned_consultant=?, admin_notes=?, updated_at=?
            WHERE id=?
            """,
            (
                target_status,
                json.dumps(proposal_obj, ensure_ascii=False),
                body.assigned_consultant.strip(),
                body.admin_notes.strip(),
                now,
                request_id,
            ),
        )
        owner_id = row["owner_id"]
        if owner_id:
            try:
                from ...services.fcm_service import fcm_service
                fcm_service.send_notification(
                    user_id=owner_id,
                    title=f"Custom Trip Proposal: {body.title.strip()}",
                    body=f"Price ₹{body.total_price_inr} • Open Bookings/Support to review & pay via Direct UPI.",
                    category="CUSTOM_TRIP",
                )
            except Exception:
                pass

    log_security_event(
        "TRIP_PROPOSAL_SENT",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Sent custom trip proposal {proposal_id} (Rs.{body.total_price_inr}) for request {request_id}",
        target_resource_id=request_id,
    )
    return {
        "status": "SUCCESS",
        "request_id": request_id,
        "request_status": target_status,
        "proposal": proposal_obj,
        "message": "Custom package proposal saved and dispatched.",
    }


@router.put("/requests/{request_id}/status")
async def update_trip_request_status(
    request_id: str,
    body: TripRequestStatusUpdate,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    new_status = (body.status or "").strip().upper()
    if not new_status:
        raise HTTPException(status_code=422, detail="status is required")
    actor_id = admin_auth.get("sub") or "admin"
    with connect() as c:
        row = c.execute("SELECT id FROM trip_requests WHERE id=?", (request_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Custom trip request not found")
        c.execute(
            "UPDATE trip_requests SET status=?, admin_notes=?, updated_at=? WHERE id=?",
            (new_status, (body.admin_notes or "").strip(), time.time(), request_id),
        )
    log_security_event("TRIP_REQUEST_STATUS_UPDATED", actor_id, "ADMIN", "SUCCESS", f"Request {request_id} status set to {new_status}", target_resource_id=request_id)
    return {"status": "SUCCESS", "request_id": request_id, "new_status": new_status}


@router.get("/itineraries")
async def list_saved_itineraries(
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    uid = current_user.get("user_id")
    with connect() as c:
        rows = c.execute(
            "SELECT * FROM saved_itineraries WHERE user_id=? ORDER BY created_at DESC",
            (uid,),
        ).fetchall()
    return {"status": "SUCCESS", "itineraries": [dict(r) for r in rows]}


@router.post("/itineraries")
async def save_itinerary(
    body: SavedItineraryRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    uid = current_user.get("user_id")
    itin_id = (body.id or "").strip() or f"itin_{uuid.uuid4().hex[:10]}"
    now = time.time()
    with connect() as c:
        c.execute("""
            INSERT OR REPLACE INTO saved_itineraries (
                id, user_id, title, destination, origin, duration_days, travellers_count, budget_inr, plan_json, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, (
            itin_id,
            uid,
            body.title,
            body.destination,
            body.origin,
            body.duration_days,
            body.travellers_count,
            body.budget_inr,
            body.plan_json,
            now,
        ))
    return {"status": "SUCCESS", "id": itin_id, "message": "Itinerary saved to backend"}


@router.delete("/itineraries/{itinerary_id}")
async def delete_saved_itinerary(
    itinerary_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    uid = current_user.get("user_id")
    is_admin = bool(current_user.get("is_admin") or current_user.get("role") in ("ADMIN", "SUPERADMIN"))
    with connect() as c:
        row = c.execute("SELECT user_id FROM saved_itineraries WHERE id=?", (itinerary_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Saved itinerary not found")
        if row["user_id"] != uid and not is_admin:
            raise HTTPException(status_code=403, detail="Access denied")
        c.execute("DELETE FROM saved_itineraries WHERE id=?", (itinerary_id,))
    return {"status": "SUCCESS", "id": itinerary_id, "message": "Saved itinerary deleted"}


@router.get("")
async def list_trips(
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    caller_id = current_user.get("user_id")
    is_admin = bool(current_user.get("is_admin") or current_user.get("role") in ("ADMIN", "SUPERADMIN"))
    with connect() as c:
        if is_admin:
            req_rows = c.execute("SELECT * FROM trip_requests ORDER BY created_at DESC LIMIT 200").fetchall()
            itin_rows = c.execute("SELECT * FROM saved_itineraries ORDER BY created_at DESC LIMIT 200").fetchall()
        else:
            req_rows = c.execute(
                "SELECT * FROM trip_requests WHERE owner_id=? ORDER BY created_at DESC LIMIT 100",
                (caller_id,),
            ).fetchall()
            itin_rows = c.execute(
                "SELECT * FROM saved_itineraries WHERE user_id=? ORDER BY created_at DESC LIMIT 100",
                (caller_id,),
            ).fetchall()

    trips_list = []
    for r in req_rows:
        d = dict(r)
        d["trip_type"] = "trip_request"
        d["preferences"] = json.loads(d.pop("preferences_json", None) or "[]")
        raw_prop = d.pop("proposal_json", None) or ""
        try:
            d["proposal"] = json.loads(raw_prop) if raw_prop else None
        except Exception:
            d["proposal"] = None
        trips_list.append(d)

    itineraries = []
    for r in itin_rows:
        d = dict(r)
        d["trip_type"] = "saved_itinerary"
        itineraries.append(d)

    return {
        "status": "SUCCESS",
        "trips": trips_list + itineraries,
        "requests": trips_list,
        "itineraries": itineraries,
        "total": len(trips_list) + len(itineraries),
    }


@router.get("/{trip_id}")
async def get_trip_by_id(
    trip_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    with connect() as c:
        req_row = c.execute("SELECT * FROM trip_requests WHERE id=?", (trip_id,)).fetchone()
        if req_row:
            out = dict(req_row)
            check_owner_or_admin(out.get("owner_id"), current_user)
            out["trip_type"] = "trip_request"
            out["preferences"] = json.loads(out.pop("preferences_json", None) or "[]")
            raw_prop = out.pop("proposal_json", None) or ""
            try:
                out["proposal"] = json.loads(raw_prop) if raw_prop else None
            except Exception:
                out["proposal"] = None
            return out

        itin_row = c.execute("SELECT * FROM saved_itineraries WHERE id=?", (trip_id,)).fetchone()
        if itin_row:
            out = dict(itin_row)
            check_owner_or_admin(out.get("user_id"), current_user)
            out["trip_type"] = "saved_itinerary"
            return out

    raise HTTPException(status_code=404, detail="Trip not found")
