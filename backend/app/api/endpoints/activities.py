import json
import time
import uuid
from datetime import date as date_type
from typing import List, Optional, Dict, Any
try:
    from fastapi import APIRouter, Depends, Header
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Header(default=None): return default
    def Depends(dependency=None): return dependency

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__

from ...core.db import connect
from ...core.auth import get_current_user, HTTPException
from ...core.admin_permissions import assert_admin_actor_permission
from ...core.cache import cache

router = APIRouter(prefix="/activities", tags=["Activities & Experiences"])

def _audit_activity(c, actor, event, key):
    c.execute("""INSERT INTO security_audit_logs(timestamp,event_type,user_id,actor_role,target_resource_id,status,details)
        VALUES (?,?,?,?,?,'SUCCESS','Activity catalogue update')""",
        (time.time(), event, actor.get("user_id") or actor.get("operator_id"), actor.get("role"), key))


def _service_is_enabled(c, service_key: str, default: bool = True) -> bool:
    """Read shared catalogue visibility; missing settings preserve legacy availability."""
    row = c.execute("SELECT value_json FROM platform_settings WHERE key='service_availability'").fetchone()
    if not row or not row["value_json"]:
        return default
    try:
        settings = json.loads(row["value_json"])
        if isinstance(settings, dict) and service_key in settings:
            return bool(settings[service_key])
    except (TypeError, ValueError):
        pass
    return default


def valid_session(value: str) -> bool:
    from datetime import datetime, timedelta, timezone
    import re
    raw = str(value or "").strip()
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}(?: \d{2}:\d{2}-\d{2}:\d{2})?", raw):
        return False
    try:
        local = datetime.now(timezone(timedelta(hours=5, minutes=30)))
        if len(raw) == 10:
            return date_type.fromisoformat(raw) >= local.date()
        start = datetime.fromisoformat(raw[:16]).replace(tzinfo=local.tzinfo)
        end = datetime.fromisoformat(raw[:11] + raw[17:]).replace(tzinfo=local.tzinfo)
        return local < start < end
    except ValueError:
        return False


def _has_future_activity_schedule(values: Optional[List[str]]) -> bool:
    return any(valid_session(v) for v in values or [])


class ActivityCreateRequest(BaseModel):
    title: str
    category: str
    location: str
    destination: str
    duration: str
    price_inr: int
    discounted_price_inr: Optional[int] = 0
    rating: Optional[float] = 4.8
    difficulty: Optional[str] = "Easy"
    image_url: str
    gallery: List[str] = []
    description: str
    highlights: List[str] = []
    inclusions: List[str] = []
    is_group_booking: bool = True
    is_standalone: bool = True
    linked_package_id: Optional[str] = None
    availability_type: str = "ADMIN_MANAGED"
    available_slots: int = 15
    schedules: List[str] = []
    status: str = "PUBLISHED"
    operator_id: Optional[str] = None

class ActivityUpdateRequest(BaseModel):
    title: Optional[str] = None
    category: Optional[str] = None
    location: Optional[str] = None
    destination: Optional[str] = None
    duration: Optional[str] = None
    price_inr: Optional[int] = None
    discounted_price_inr: Optional[int] = None
    rating: Optional[float] = None
    difficulty: Optional[str] = None
    image_url: Optional[str] = None
    gallery: Optional[List[str]] = None
    description: Optional[str] = None
    highlights: Optional[List[str]] = None
    inclusions: Optional[List[str]] = None
    is_group_booking: Optional[bool] = None
    is_standalone: Optional[bool] = None
    linked_package_id: Optional[str] = None
    availability_type: Optional[str] = None
    available_slots: Optional[int] = None
    schedules: Optional[List[str]] = None
    status: Optional[str] = None
    operator_id: Optional[str] = None

@router.get("")
async def list_activities(
    category: Optional[str] = None,
    destination: Optional[str] = None,
    is_standalone: Optional[bool] = None,
    search: Optional[str] = None,
    include_all_status: bool = False,
    limit: int = 100,
    offset: int = 0,
    authorization: Optional[str] = Header(default=None),
):
    """Browse published activities publicly; only administrators may view drafts."""
    if include_all_status:
        if not authorization or not authorization.startswith("Bearer "):
            raise HTTPException(status_code=403, detail="Administrator authentication is required to view unpublished activities.")
        viewer = await get_current_user(authorization=authorization)
        if str(viewer.get("role") or "").upper() not in ("ADMIN", "SUPERADMIN"):
            raise HTTPException(status_code=403, detail="Only administrators may view unpublished activities.")
        assert_admin_actor_permission(viewer, "catalog.manage")
    limit = max(1, min(int(limit or 100), 500))
    offset = max(0, int(offset or 0))
    with connect() as c:
        if not include_all_status and not _service_is_enabled(c, "activities"):
            return {"activities": [], "total": 0}
        query = "SELECT * FROM activities WHERE 1=1"
        if not include_all_status:
            query += " AND status = 'PUBLISHED'"
        params: List[Any] = []

        if category and category != "All":
            query += " AND category = ?"
            params.append(category)

        if destination and destination != "All":
            query += " AND LOWER(destination) LIKE ?"
            params.append(f"%{destination.lower()}%")

        if is_standalone is not None:
            query += " AND is_standalone = ?"
            params.append(int(is_standalone))

        if search:
            query += " AND (LOWER(title) LIKE ? OR LOWER(location) LIKE ? OR LOWER(description) LIKE ?)"
            s = f"%{search.lower()}%"
            params.extend([s, s, s])

        query += " ORDER BY rating DESC, created_at DESC LIMIT ? OFFSET ?"
        params.extend([limit, offset])
        rows = c.execute(query, params).fetchall()

        result = []
        for r in rows:
            d = dict(r)
            result.append({
                "id": d["id"],
                "title": d["title"],
                "category": d["category"],
                "location": d["location"],
                "destination": d["destination"],
                "duration": d["duration"],
                "price_inr": d["price_inr"],
                "discounted_price_inr": d.get("discounted_price_inr") or 0,
                "rating": d["rating"],
                "difficulty": d["difficulty"],
                "image_url": d["image_url"],
                "gallery": json.loads(d.get("gallery_json") or "[]"),
                "description": d["description"],
                "highlights": json.loads(d.get("highlights_json") or "[]"),
                "inclusions": json.loads(d.get("inclusions_json") or "[]"),
                "is_group_booking": bool(d["is_group_booking"]),
                "is_standalone": bool(d["is_standalone"]),
                "linked_package_id": d.get("linked_package_id"),
                "availability_type": d.get("availability_type", "ADMIN_MANAGED"),
                "available_slots": d.get("available_slots", 15),
                "schedules": json.loads(d.get("schedules_json") or "[]"),
                "status": d.get("status", "PUBLISHED"),
                "operator_id": d.get("operator_id") or "",
                "created_at": d["created_at"]
            })

        return {"activities": result, "total": len(result)}

@router.get("/{activity_id}")
async def get_activity(
    activity_id: str,
    authorization: Optional[str] = Header(default=None),
):
    """Get a published activity; unpublished records remain staff-only."""
    with connect() as c:
        if not _service_is_enabled(c, "activities"):
            raise HTTPException(status_code=404, detail="Activity not found")
        row = c.execute("SELECT * FROM activities WHERE id = ?", (activity_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Activity not found")
        d = dict(row)
        if str(d.get("status") or "").upper() != "PUBLISHED":
            if not authorization or not authorization.startswith("Bearer "):
                raise HTTPException(status_code=404, detail="Activity not found")
            viewer = await get_current_user(authorization=authorization)
            if str(viewer.get("role") or "").upper() not in ("ADMIN", "SUPERADMIN"):
                raise HTTPException(status_code=404, detail="Activity not found")
            assert_admin_actor_permission(viewer, "catalog.manage")
        return {
            "id": d["id"],
            "title": d["title"],
            "category": d["category"],
            "location": d["location"],
            "destination": d["destination"],
            "duration": d["duration"],
            "price_inr": d["price_inr"],
            "discounted_price_inr": d.get("discounted_price_inr") or 0,
            "rating": d["rating"],
            "difficulty": d["difficulty"],
            "image_url": d["image_url"],
            "gallery": json.loads(d.get("gallery_json") or "[]"),
            "description": d["description"],
            "highlights": json.loads(d.get("highlights_json") or "[]"),
            "inclusions": json.loads(d.get("inclusions_json") or "[]"),
            "is_group_booking": bool(d["is_group_booking"]),
            "is_standalone": bool(d["is_standalone"]),
            "linked_package_id": d.get("linked_package_id"),
            "availability_type": d.get("availability_type", "ADMIN_MANAGED"),
            "available_slots": d.get("available_slots", 15),
            "schedules": json.loads(d.get("schedules_json") or "[]"),
            "status": d.get("status", "PUBLISHED"),
            "operator_id": d.get("operator_id") or "",
            "created_at": d["created_at"]
        }

@router.post("", dependencies=[Depends(get_current_user)])
async def create_activity(req: ActivityCreateRequest, current_user: dict = Depends(get_current_user)):
    """Admin or Stays Provider creates a new activity listing."""
    role = str(current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    op_type = current_user.get("operator_type") or ""
    if is_admin:
        assert_admin_actor_permission(current_user, "catalog.manage")
        op_id = str(req.operator_id or "").strip() or "platform_roamingiq"
        if op_id != "platform_roamingiq":
            with connect() as provider_conn:
                provider = provider_conn.execute(
                    "SELECT id, status FROM operators WHERE id=?",
                    (op_id,),
                ).fetchone()
            if not provider or str(provider["status"] or "").upper() != "APPROVED":
                raise HTTPException(status_code=422, detail="Choose an approved activity provider or leave the owner blank for RoamingIQ Official.")
    else:
        if role != "OPERATOR" or op_type != "STAYS_PROVIDER":
            raise HTTPException(status_code=403, detail="Only Stays Providers and Administrators can manage activities.")
        op_id = str(current_user.get("operator_id") or "").strip()
        if not op_id:
            raise HTTPException(status_code=403, detail="An approved activity provider account is required.")

    requested_status = str(req.status or "DRAFT").strip().upper()
    if requested_status not in ("DRAFT", "PUBLISHED"):
        raise HTTPException(status_code=422, detail="Activity status must be DRAFT or PUBLISHED.")
    activity_status = requested_status if is_admin else "DRAFT"
    if activity_status == "PUBLISHED":
        if int(req.price_inr or 0) <= 0 or not str(req.description or "").strip():
            raise HTTPException(status_code=422, detail="A published activity needs a description and a positive price.")
        if not str(req.image_url or "").strip().lower().startswith("https://"):
            raise HTTPException(status_code=422, detail="A published activity needs a secure HTTPS image URL.")
        if req.availability_type != "ENQUIRY_ONLY" and int(req.available_slots or 0) < 1:
            raise HTTPException(status_code=422, detail="A published activity needs at least one available slot.")
        if req.availability_type != "ENQUIRY_ONLY" and not _has_future_activity_schedule(req.schedules):
            raise HTTPException(status_code=422, detail="A published activity needs at least one future schedule date in YYYY-MM-DD format.")

    act_id = f"act_{uuid.uuid4().hex[:8]}"
    now = time.time()

    with connect() as c:
        c.execute("""
        INSERT INTO activities (
            id, operator_id, title, category, location, destination, duration, price_inr,
            discounted_price_inr, rating, difficulty, image_url, gallery_json,
            description, highlights_json, inclusions_json, is_group_booking,
            is_standalone, linked_package_id, availability_type, available_slots,
            schedules_json, status, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, (
            act_id, op_id, req.title, req.category, req.location, req.destination, req.duration,
            req.price_inr, req.discounted_price_inr or 0, req.rating or 4.8, req.difficulty or "Easy",
            req.image_url, json.dumps(req.gallery), req.description, json.dumps(req.highlights),
            json.dumps(req.inclusions), int(req.is_group_booking), int(req.is_standalone),
            req.linked_package_id, req.availability_type, req.available_slots,
            json.dumps(req.schedules), activity_status, now, now
        ))
        cache.clear()
        _audit_activity(c,current_user,"ACTIVITY_CREATED",act_id)
        return {"status": "SUCCESS", "activity_id": act_id, "message": "Activity created"}

@router.put("/{activity_id}", dependencies=[Depends(get_current_user)])
async def update_activity(activity_id: str, req: ActivityUpdateRequest, current_user: dict = Depends(get_current_user)):
    """Admin or owning Stays Provider updates an activity."""
    role = str(current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    op_id = str(current_user.get("operator_id") or "").strip()
    op_type = current_user.get("operator_type") or ""
    if is_admin:
        assert_admin_actor_permission(current_user, "catalog.manage")

    with connect() as c:
        row = c.execute("SELECT * FROM activities WHERE id = ?", (activity_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Activity not found")

        if not is_admin:
            if role != "OPERATOR" or op_type != "STAYS_PROVIDER" or row["operator_id"] != op_id:
                raise HTTPException(status_code=403, detail="Access denied: You do not own this activity.")

        updates = []
        params = []
        if req.title is not None: updates.append("title = ?"); params.append(req.title)
        if req.category is not None: updates.append("category = ?"); params.append(req.category)
        if req.location is not None: updates.append("location = ?"); params.append(req.location)
        if req.destination is not None: updates.append("destination = ?"); params.append(req.destination)
        if req.duration is not None: updates.append("duration = ?"); params.append(req.duration)
        if req.price_inr is not None: updates.append("price_inr = ?"); params.append(req.price_inr)
        if req.discounted_price_inr is not None: updates.append("discounted_price_inr = ?"); params.append(req.discounted_price_inr)
        if req.rating is not None: updates.append("rating = ?"); params.append(req.rating)
        if req.difficulty is not None: updates.append("difficulty = ?"); params.append(req.difficulty)
        if req.image_url is not None: updates.append("image_url = ?"); params.append(req.image_url)
        if req.gallery is not None: updates.append("gallery_json = ?"); params.append(json.dumps(req.gallery))
        if req.description is not None: updates.append("description = ?"); params.append(req.description)
        if req.highlights is not None: updates.append("highlights_json = ?"); params.append(json.dumps(req.highlights))
        if req.inclusions is not None: updates.append("inclusions_json = ?"); params.append(json.dumps(req.inclusions))
        if req.is_group_booking is not None: updates.append("is_group_booking = ?"); params.append(int(req.is_group_booking))
        if req.is_standalone is not None: updates.append("is_standalone = ?"); params.append(int(req.is_standalone))
        if req.linked_package_id is not None: updates.append("linked_package_id = ?"); params.append(req.linked_package_id)
        if not is_admin and req.availability_type is not None and req.availability_type != row["availability_type"]:
            raise HTTPException(status_code=403, detail="Only an administrator can change booking mode.")
        if req.availability_type is not None: updates.append("availability_type = ?"); params.append(req.availability_type)
        if req.available_slots is not None: updates.append("available_slots = ?"); params.append(req.available_slots)
        if req.schedules is not None: updates.append("schedules_json = ?"); params.append(json.dumps(req.schedules))
        if req.status is not None:
            requested_status = str(req.status).strip().upper()
            if requested_status not in ("DRAFT", "PUBLISHED", "ARCHIVED"):
                raise HTTPException(status_code=422, detail="Invalid activity status.")
            if not is_admin and requested_status == "PUBLISHED":
                requested_status = "DRAFT"
            updates.append("status = ?"); params.append(requested_status)
        if is_admin and req.operator_id is not None:
            next_owner = str(req.operator_id or "").strip() or "platform_roamingiq"
            if next_owner != "platform_roamingiq":
                provider = c.execute("SELECT id, status FROM operators WHERE id=?", (next_owner,)).fetchone()
                if not provider or str(provider["status"] or "").upper() != "APPROVED":
                    raise HTTPException(status_code=422, detail="Choose an approved activity provider or leave the owner blank for RoamingIQ Official.")
            updates.append("operator_id = ?"); params.append(next_owner)

        if req.status is not None:
            target_status = str(req.status).strip().upper()
            if target_status == "PUBLISHED":
                final_price = req.price_inr if req.price_inr is not None else row["price_inr"]
                final_description = req.description if req.description is not None else row["description"]
                final_image = req.image_url if req.image_url is not None else row["image_url"]
                final_slots = req.available_slots if req.available_slots is not None else row["available_slots"]
                if int(final_price or 0) <= 0 or not str(final_description or "").strip():
                    raise HTTPException(status_code=422, detail="A published activity needs a description and a positive price.")
                if not str(final_image or "").strip().lower().startswith("https://"):
                    raise HTTPException(status_code=422, detail="A published activity needs a secure HTTPS image URL.")
                enquiry = (req.availability_type or row["availability_type"]) == "ENQUIRY_ONLY"
                if not enquiry and int(final_slots or 0) < 1:
                    raise HTTPException(status_code=422, detail="A published activity needs at least one available slot.")
                final_schedules = req.schedules if req.schedules is not None else json.loads(row["schedules_json"] or "[]")
                if not enquiry and not _has_future_activity_schedule(final_schedules):
                    raise HTTPException(status_code=422, detail="A published activity needs at least one future schedule date in YYYY-MM-DD format.")

        if not is_admin and req.status is None and updates:
            updates.append("status = 'DRAFT'")
        if updates:
            updates.append("updated_at = ?")
            params.append(time.time())
            params.append(activity_id)
            c.execute(f"UPDATE activities SET {', '.join(updates)} WHERE id = ?", params)
            _audit_activity(c,current_user,"ACTIVITY_UPDATED",activity_id)
            cache.clear()

        return {"status": "SUCCESS", "message": "Activity updated successfully"}

@router.delete("/{activity_id}", dependencies=[Depends(get_current_user)])
async def delete_activity(activity_id: str, current_user: dict = Depends(get_current_user)):
    """Admin or owning Stays Provider removes an activity."""
    role = str(current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    op_id = str(current_user.get("operator_id") or "").strip()
    op_type = current_user.get("operator_type") or ""
    if is_admin:
        assert_admin_actor_permission(current_user, "catalog.manage")

    with connect() as c:
        row = c.execute("SELECT * FROM activities WHERE id = ?", (activity_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Activity not found")

        if not is_admin:
            if role != "OPERATOR" or op_type != "STAYS_PROVIDER" or row["operator_id"] != op_id:
                raise HTTPException(status_code=403, detail="Access denied: You do not own this activity.")

        c.execute("UPDATE activities SET status='ARCHIVED',updated_at=? WHERE id=?", (time.time(),activity_id))
        _audit_activity(c,current_user,"ACTIVITY_ARCHIVED",activity_id)
        cache.clear()
        return {"status": "SUCCESS", "message": "Activity archived"}
