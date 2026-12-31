import time
import uuid
from typing import Dict, Any, Optional
try:
    from fastapi import APIRouter, HTTPException, Depends, Header
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def patch(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    from ...core.auth import HTTPException
    def Depends(dependency=None): return dependency
    def Header(default=None): return default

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
from ...core.auth import (
    require_operator_role,
    get_current_user,
    check_operator_ownership,
    log_security_event,
    require_admin_key,
    HTTPException,
)

router = APIRouter(prefix="/operators", tags=["Operator Portal & Inventory"])

class BookingActionRequest(BaseModel):
    action: str # ACCEPT, REJECT
    reason: Optional[str] = ""

@router.get("/me/profile")
async def get_operator_profile(current_user: Dict[str, Any] = Depends(require_operator_role)):
    op_id = current_user.get("operator_id")
    with connect() as c:
        row = c.execute("SELECT id, business_name, category, contact_name, contact_email, status, created_at FROM operators WHERE id=?", (op_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail="Operator profile not found")
    return dict(row)


@router.put("/me/profile")
async def update_operator_profile(
    payload: Dict[str, Any],
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    op_id = current_user.get("operator_id")
    with connect() as c:
        row = c.execute("SELECT * FROM operators WHERE id=?", (op_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Operator profile not found")
        existing = dict(row)
        business_name = str(payload.get("business_name") or existing["business_name"]).strip()
        contact_name = str(payload.get("contact_name") or existing["contact_name"]).strip()
        category = str(payload.get("category") or existing["category"]).strip()
        c.execute(
            "UPDATE operators SET business_name=?, contact_name=?, category=? WHERE id=?",
            (business_name, contact_name, category, op_id),
        )
        updated = c.execute("SELECT id, business_name, category, contact_name, contact_email, status, created_at FROM operators WHERE id=?", (op_id,)).fetchone()
    log_security_event("OPERATOR_PROFILE_UPDATED", op_id, "OPERATOR", "SUCCESS", f"Operator {op_id} updated profile", target_resource_id=op_id)
    return {"status": "SUCCESS", "profile": dict(updated)}


@router.get("/me/bookings")
async def get_operator_bookings(
    status: Optional[str] = None,
    limit: int = 100,
    offset: int = 0,
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    op_id = current_user.get("operator_id")
    safe_limit = max(1, min(int(limit or 100), 200))
    safe_offset = max(0, int(offset or 0))
    with connect() as c:
        sql = "SELECT * FROM bookings WHERE operator_id=?"
        params: List[Any] = [op_id]
        if status and status.strip() and status.strip().upper() != "ALL":
            sql += " AND UPPER(status) = ?"
            params.append(status.strip().upper())
        sql += " ORDER BY created_at DESC LIMIT ? OFFSET ?"
        params.extend([safe_limit, safe_offset])
        rows = c.execute(sql, tuple(params)).fetchall()
    return [dict(r) for r in rows]


@router.patch("/me/bookings/{booking_id}/notes")
async def update_operator_booking_notes(
    booking_id: str,
    payload: Dict[str, Any],
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    op_id = current_user.get("operator_id")
    role = (current_user.get("role") or "").upper()
    notes = str(payload.get("operational_notes") or payload.get("notes") or "").strip()
    now = time.time()
    with connect() as c:
        booking = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()
        if not booking:
            raise HTTPException(status_code=404, detail="Booking not found")
        if booking["operator_id"] != op_id and role not in ("ADMIN", "SUPERADMIN"):
            raise HTTPException(status_code=403, detail="Access denied: You do not own this booking")
        c.execute(
            "UPDATE bookings SET operational_notes=?, updated_at=? WHERE id=?",
            (notes, now, booking_id),
        )
        updated = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()
    log_security_event("OPERATOR_BOOKING_NOTES_UPDATED", op_id, role, "SUCCESS", f"Updated notes on booking {booking_id}", target_resource_id=booking_id)
    return {"status": "SUCCESS", "booking": dict(updated)}


@router.get("/me/inventory")
async def get_operator_inventory(current_user: Dict[str, Any] = Depends(require_operator_role)):
    op_id = current_user.get("operator_id")
    op_type = current_user.get("operator_type") or "STAYS_PROVIDER"
    with connect() as c:
        stay_rows = c.execute(
            "SELECT * FROM stays WHERE operator_id=? AND status != 'DELETED' ORDER BY updated_at DESC",
            (op_id,),
        ).fetchall()
        try:
            bus_rows = c.execute(
                """
                SELECT s.*, r.origin_name, r.destination_name
                FROM private_bus_schedules s
                JOIN private_bus_routes r ON s.route_id = r.id
                WHERE s.operator_id=?
                ORDER BY s.id ASC
                """,
                (op_id,),
            ).fetchall()
        except Exception:
            bus_rows = []
        try:
            act_rows = c.execute(
                "SELECT * FROM activities WHERE operator_id=? AND status != 'ARCHIVED' ORDER BY created_at DESC",
                (op_id,),
            ).fetchall()
        except Exception:
            act_rows = []
        try:
            pkg_rows = c.execute(
                "SELECT * FROM packages WHERE operator_id=? AND status != 'ARCHIVED' ORDER BY created_at DESC",
                (op_id,),
            ).fetchall()
        except Exception:
            pkg_rows = []
    return {
        "status": "SUCCESS",
        "operator_id": op_id,
        "operator_type": op_type,
        "stays": [_row_to_stay_dict(r) for r in stay_rows],
        "transport_schedules": [dict(r) for r in bus_rows],
        "activities": [dict(r) for r in act_rows],
        "packages": [dict(r) for r in pkg_rows],
    }


@router.patch("/me/stays/{stay_id}/availability")
async def update_operator_stay_availability(
    stay_id: str,
    payload: Dict[str, Any],
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    op_id = current_user.get("operator_id")
    role = (current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    now = time.time()
    with connect() as c:
        row = c.execute("SELECT * FROM stays WHERE id=?", (stay_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Stay property not found")
        if not is_admin and row["operator_id"] != op_id:
            raise HTTPException(status_code=403, detail="Access denied: You do not own this stay")
        avail = int(payload.get("available_rooms", row["available_rooms"]))
        if avail < 0:
            raise HTTPException(status_code=422, detail="available_rooms cannot be negative")
        price = int(payload.get("price_per_night_inr", row["price_per_night_inr"]))
        if price < 0:
            raise HTTPException(status_code=422, detail="price_per_night_inr cannot be negative")
        rooms_json = json.dumps(payload["rooms"]) if "rooms" in payload and isinstance(payload["rooms"], list) else row["rooms_json"]
        c.execute(
            "UPDATE stays SET available_rooms=?, price_per_night_inr=?, rooms_json=?, updated_at=? WHERE id=?",
            (avail, price, rooms_json, now, stay_id),
        )
        updated = c.execute("SELECT * FROM stays WHERE id=?", (stay_id,)).fetchone()
    log_security_event("OPERATOR_STAY_AVAILABILITY_UPDATED", op_id, role, "SUCCESS", f"Stay {stay_id} rooms={avail} price={price}", target_resource_id=stay_id)
    return {"status": "SUCCESS", "stay": _row_to_stay_dict(updated)}


@router.patch("/me/buses/{schedule_id}/availability")
async def update_operator_bus_availability(
    schedule_id: str,
    payload: Dict[str, Any],
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    op_id = current_user.get("operator_id")
    role = (current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    now = time.time()
    with connect() as c:
        row = c.execute("SELECT * FROM private_bus_schedules WHERE id=?", (schedule_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Transport schedule not found")
        if not is_admin and row["operator_id"] != op_id:
            raise HTTPException(status_code=403, detail="Access denied: You do not own this transport schedule")
        avail_seats = int(payload.get("available_seats", row["live_available_seats"] if row["live_available_seats"] is not None else 0))
        if avail_seats < 0:
            raise HTTPException(status_code=422, detail="available_seats cannot be negative")
        dep = str(payload.get("departure_time") or row["departure_time"]).strip()
        arr = str(payload.get("arrival_time") or row["arrival_time"]).strip()
        fare = int(payload.get("price_inr", row["min_fare_inr"]))
        if fare < 0:
            raise HTTPException(status_code=422, detail="price_inr cannot be negative")
        c.execute(
            """
            UPDATE private_bus_schedules
            SET live_available_seats=?, departure_time=?, arrival_time=?, min_fare_inr=?, max_fare_inr=?, updated_at=?
            WHERE id=?
            """,
            (avail_seats, dep, arr, fare, max(fare, int(row["max_fare_inr"] or fare)), now, schedule_id),
        )
        updated = c.execute("SELECT * FROM private_bus_schedules WHERE id=?", (schedule_id,)).fetchone()
    log_security_event("OPERATOR_BUS_AVAILABILITY_UPDATED", op_id, role, "SUCCESS", f"Schedule {schedule_id} seats={avail_seats} fare={fare}", target_resource_id=schedule_id)
    return {"status": "SUCCESS", "schedule": dict(updated)}


@router.get("/me/reports")
async def get_operator_reports(current_user: Dict[str, Any] = Depends(require_operator_role)):
    op_id = current_user.get("operator_id")
    with connect() as c:
        total_stays = c.execute("SELECT COUNT(*) FROM stays WHERE operator_id=? AND status != 'DELETED'", (op_id,)).fetchone()[0]
        published_stays = c.execute("SELECT COUNT(*) FROM stays WHERE operator_id=? AND status='PUBLISHED'", (op_id,)).fetchone()[0]
        pending_stays = c.execute("SELECT COUNT(*) FROM stays WHERE operator_id=? AND status='PENDING_APPROVAL'", (op_id,)).fetchone()[0]
        total_transport = c.execute("SELECT COUNT(*) FROM private_bus_schedules WHERE operator_id=?", (op_id,)).fetchone()[0]
        booking_rows = c.execute("SELECT status FROM bookings WHERE operator_id=?", (op_id,)).fetchall()
        gross_revenue = c.execute("""SELECT COALESCE(SUM(l.amount_inr),0)
            FROM financial_ledger l JOIN bookings b ON l.booking_id=b.id
            WHERE b.operator_id=? AND l.transaction_type='CREDIT'""",(op_id,)).fetchone()[0]
    total_bookings = len(booking_rows)
    confirmed_bookings = sum(1 for r in booking_rows if r["status"] in ("CONFIRMED", "PAID", "COMPLETED"))
    return {
        "status": "SUCCESS",
        "operator_id": op_id,
        "total_stays": int(total_stays),
        "published_stays": int(published_stays),
        "pending_approval_stays": int(pending_stays),
        "total_transport_schedules": int(total_transport),
        "total_bookings": total_bookings,
        "confirmed_bookings": confirmed_bookings,
        "gross_revenue_inr": gross_revenue,
    }

@router.post("/me/bookings/{booking_id}/action")
async def process_booking_action(
    booking_id: str,
    body: BookingActionRequest,
    current_user: Dict[str, Any] = Depends(require_operator_role)
):
    op_id = current_user.get("operator_id")
    with connect() as c:
        booking = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()
        if not booking:
            raise HTTPException(status_code=404, detail="Booking request not found")

        b = dict(booking)
        # Verify resource ownership
        if b["operator_id"] != op_id and current_user.get("role") not in ("ADMIN", "SUPERADMIN"):
            log_security_event("OPERATOR_UNAUTHORIZED_ACTION", current_user.get("user_id"), "OPERATOR", "FORBIDDEN", f"Operator '{op_id}' attempted action on booking '{booking_id}' assigned to '{b['operator_id']}'", target_resource_id=booking_id)
            raise HTTPException(status_code=403, detail="Access denied: You are not authorized to manage this booking")

        action_upper = body.action.upper()
        if action_upper == "ACCEPT":
            current_bk_status = str(b.get("status") or "").strip().upper()
            if current_bk_status in ("AWAITING_UPI_VERIFICATION", "PAYMENT_PENDING", "PAYMENT_FAILED", "PAYMENT_REJECTED"):
                log_security_event(
                    "OPERATOR_UPI_BYPASS_BLOCKED",
                    current_user.get("user_id"),
                    "OPERATOR",
                    "FORBIDDEN",
                    f"Operator '{op_id}' attempted to ACCEPT booking '{booking_id}' in payment state '{current_bk_status}'",
                    target_resource_id=booking_id,
                )
                raise HTTPException(
                    status_code=403,
                    detail="Cannot accept a booking while payment is pending verification or unpaid.",
                )
            new_status = "ACCEPTED"
        elif action_upper == "REJECT":
            new_status = "REJECTED"
        else:
            raise HTTPException(status_code=422, detail="Action must be ACCEPT or REJECT")

        c.execute("UPDATE bookings SET status=? WHERE id=?", (new_status, booking_id))

    log_security_event("OPERATOR_BOOKING_ACTION", op_id, "OPERATOR", "SUCCESS", f"Booking {booking_id} {action_upper}ED by operator", target_resource_id=booking_id)
    return {
        "status": "SUCCESS",
        "booking_id": booking_id,
        "new_status": new_status,
        "message": f"Booking {booking_id} has been {new_status.lower()}."
    }

@router.get("/me/settlements")
async def get_operator_settlements(current_user: Dict[str, Any] = Depends(require_operator_role)):
    op_id = current_user.get("operator_id")
    with connect() as c:
        rows = c.execute("""
            SELECT b.id, SUM(CASE WHEN l.transaction_type='CREDIT' THEN l.amount_inr
                         WHEN l.transaction_type='DEBIT' THEN -l.amount_inr ELSE 0 END) AS collected
            FROM bookings b JOIN financial_ledger l ON l.booking_id=b.id
            WHERE b.operator_id=? AND b.status IN ('CONFIRMED','PAID','COMPLETED')
            GROUP BY b.id
        """, (op_id,)).fetchall()

    gross_volume = sum(max(0,int(r["collected"])) for r in rows)
    commission_rate = 0.10 # 10% platform fee
    platform_commission = int(gross_volume * commission_rate)
    net_payable = gross_volume - platform_commission

    return {
        "operator_id": op_id,
        "commission_rate_percent": 10,
        "total_gross_volume_inr": gross_volume,
        "platform_commission_inr": platform_commission,
        "net_payable_inr": net_payable,
        "settlement_status": "UNVERIFIED",
        "estimate_only": True,
        "next_settlement_cycle": None
    }


import json
import uuid
from typing import List


class StayUpsertRequest(BaseModel):
    id: Optional[str] = None
    operator_id: Optional[str] = None
    name: str
    category: str = "Resort"
    location: str
    destination: str
    price_per_night_inr: int
    rating: Optional[float] = 4.7
    image_url: Optional[str] = ""
    gallery: List[str] = []
    amenities: List[str] = []
    description: Optional[str] = ""
    rooms: List[Dict[str, Any]] = []
    available_rooms: int = 5
    status: str = "PUBLISHED"


def _row_to_stay_dict(row) -> Dict[str, Any]:
    d = dict(row)
    try:
        d["gallery"] = json.loads(d.pop("gallery_json", "[]") or "[]")
    except Exception:
        d["gallery"] = []
    try:
        d["amenities"] = json.loads(d.pop("amenities_json", "[]") or "[]")
    except Exception:
        d["amenities"] = []
    try:
        d["rooms"] = json.loads(d.pop("rooms_json", "[]") or "[]")
    except Exception:
        d["rooms"] = []
    d["is_verified"] = bool(d.get("is_verified", 1))
    return d


@router.get("/stays")
async def list_stays(
    destination: Optional[str] = None,
    category: Optional[str] = None,
    operator_id: Optional[str] = None,
    search: Optional[str] = None,
    include_pending: bool = False,
    limit: int = 50,
    offset: int = 0,
    authorization: Optional[str] = Header(default=None),
):
    if include_pending:
        if not isinstance(authorization, str) or not authorization.startswith("Bearer "):
            raise HTTPException(status_code=403, detail="Administrator authentication is required to view unpublished stays.")
        viewer = await get_current_user(authorization=authorization)
        viewer_id = str(viewer.get("user_id") or "").strip()
        with connect() as c:
            admin_row = c.execute("SELECT role, status FROM users WHERE id=?", (viewer_id,)).fetchone() if viewer_id else None
        if (
            not admin_row
            or str(admin_row["status"] or "").upper() != "ACTIVE"
            or str(admin_row["role"] or "").upper() not in ("ADMIN", "SUPERADMIN")
            or str(viewer.get("role") or "").upper() not in ("ADMIN", "SUPERADMIN")
        ):
            raise HTTPException(status_code=403, detail="An active administrator account is required to view unpublished stays.")
    safe_limit = max(1, min(int(limit or 50), 200))
    safe_offset = max(0, int(offset or 0))
    with connect() as c:
        sql = "SELECT * FROM stays WHERE status != 'DELETED'"
        params: List[Any] = []
        if not include_pending:
            sql += " AND status = 'PUBLISHED' AND COALESCE(approval_status, 'APPROVED') = 'APPROVED'"
        if destination and destination.strip():
            sql += " AND (LOWER(destination) LIKE ? OR LOWER(location) LIKE ?)"
            q = f"%{destination.strip().lower()}%"
            params.extend([q, q])
        if category and category.strip() and category.strip().lower() != "all":
            sql += " AND LOWER(category) = ?"
            params.append(category.strip().lower())
        if operator_id and operator_id.strip():
            sql += " AND operator_id = ?"
            params.append(operator_id.strip())
        if search and search.strip():
            sql += " AND (LOWER(name) LIKE ? OR LOWER(location) LIKE ? OR LOWER(destination) LIKE ?)"
            sq = f"%{search.strip().lower()}%"
            params.extend([sq, sq, sq])
        total = c.execute(f"SELECT COUNT(*) FROM ({sql}) sub", tuple(params)).fetchone()[0]
        sql += " ORDER BY rating DESC, created_at DESC LIMIT ? OFFSET ?"
        rows = c.execute(sql, tuple(params + [safe_limit, safe_offset])).fetchall()
    items = [_row_to_stay_dict(r) for r in rows]
    return {"status": "SUCCESS", "stays": items, "total": int(total), "limit": safe_limit, "offset": safe_offset}


@router.get("/stays/{stay_id}")
async def get_stay_detail(stay_id: str):
    with connect() as c:
        row = c.execute("SELECT * FROM stays WHERE id=?", (stay_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail="Stay property not found")
    return _row_to_stay_dict(row)


@router.post("/stays")
async def create_or_upsert_stay(
    body: StayUpsertRequest,
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    role = (current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    # Never infer operator ownership from a user subject or a hard-coded fallback.
    # Operator identity must be an explicit, server-issued operator claim.
    caller_op_id = str(current_user.get("operator_id") or "").strip()
    if not is_admin and not caller_op_id:
        raise HTTPException(status_code=403, detail="Operator session has no assigned operator identity.")
    target_op_id = (str(body.operator_id or "").strip() if is_admin else caller_op_id)
    if not target_op_id:
        raise HTTPException(status_code=422, detail="An operator must be selected for this stay.")

    if not is_admin:
        op_type = current_user.get("operator_type") or "STAYS_PROVIDER"
        if op_type != "STAYS_PROVIDER":
            raise HTTPException(status_code=403, detail="Access denied: Only Stays Providers can manage accommodations.")

    stay_id = (body.id or "").strip() or f"stay_{uuid.uuid4().hex[:10]}"
    img = (body.image_url or "").strip()
    if img.startswith("data:image/") or img.startswith("content://") or img.startswith("file://"):
        raise HTTPException(status_code=422, detail="Property image URL must be a persistent HTTPS URL.")
    if not img:
        img = (body.gallery[0] if body.gallery else "")

    now = time.time()
    with connect() as c:
        existing = c.execute("SELECT operator_id, created_at, approval_status, status FROM stays WHERE id=?", (stay_id,)).fetchone()
        if existing and not is_admin and existing["operator_id"] != caller_op_id:
            raise HTTPException(status_code=403, detail="Access denied: You do not own this property.")
        created_at = existing["created_at"] if existing else now

        if is_admin:
            approval_status = "APPROVED"
            effective_status = (body.status or "PUBLISHED").upper()
        else:
            approval_status = "PENDING_APPROVAL"
            effective_status = "PENDING_APPROVAL"

        c.execute("""
            INSERT OR REPLACE INTO stays (
                id, operator_id, name, category, location, destination, price_per_night_inr,
                rating, image_url, gallery_json, amenities_json, description, rooms_json,
                available_rooms, is_verified, status, approval_status, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, ?, ?)
        """, (
            stay_id,
            target_op_id,
            body.name.strip(),
            body.category.strip(),
            body.location.strip(),
            body.destination.strip(),
            body.price_per_night_inr,
            body.rating or 0.0,
            img,
            json.dumps(body.gallery),
            json.dumps(body.amenities),
            body.description or "",
            json.dumps(body.rooms),
            body.available_rooms,
            effective_status,
            approval_status,
            created_at,
            now,
        ))
        saved = c.execute("SELECT * FROM stays WHERE id=?", (stay_id,)).fetchone()
    log_security_event("STAY_UPSERTED", caller_op_id, role, "SUCCESS", f"Property {stay_id} saved ({approval_status}/{effective_status})", target_resource_id=stay_id)
    return {"status": "SUCCESS", "stay": _row_to_stay_dict(saved)}


@router.put("/stays/{stay_id}")
async def update_stay(
    stay_id: str,
    body: StayUpsertRequest,
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    body.id = stay_id
    return await create_or_upsert_stay(body, current_user)


@router.delete("/stays/{stay_id}")
async def delete_stay(
    stay_id: str,
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    role = str(current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    # Match the create/update ownership invariant: a JWT subject is not an operator ID.
    caller_op_id = str(current_user.get("operator_id") or "").strip()
    if not is_admin and not caller_op_id:
        raise HTTPException(status_code=403, detail="Operator session has no assigned operator identity.")
    if not is_admin:
        op_type = current_user.get("operator_type") or "STAYS_PROVIDER"
        if op_type != "STAYS_PROVIDER":
            raise HTTPException(status_code=403, detail="Access denied: Only Stays Providers can manage accommodations.")
    with connect() as c:
        existing = c.execute("SELECT operator_id FROM stays WHERE id=?", (stay_id,)).fetchone()
        if not existing:
            raise HTTPException(status_code=404, detail="Stay property not found")
        if not is_admin and existing["operator_id"] != caller_op_id:
            raise HTTPException(status_code=403, detail="Access denied: You do not own this property.")
        c.execute("UPDATE stays SET status='DELETED', updated_at=? WHERE id=?", (time.time(), stay_id))
    return {"status": "SUCCESS", "stay_id": stay_id, "message": "Property archived"}



# Public operator applications are separate from active operator accounts.
def _ensure_operator_applications_table(c):
    c.execute("""
        CREATE TABLE IF NOT EXISTS operator_applications (
            id TEXT PRIMARY KEY, business_name TEXT NOT NULL, category TEXT NOT NULL,
            contact_name TEXT NOT NULL, contact_email TEXT NOT NULL, phone TEXT NOT NULL,
            city TEXT NOT NULL, website TEXT NOT NULL DEFAULT '', message TEXT NOT NULL DEFAULT '',
            status TEXT NOT NULL DEFAULT 'PENDING', admin_notes TEXT NOT NULL DEFAULT '',
            reviewed_by TEXT NOT NULL DEFAULT '', created_at REAL NOT NULL,
            updated_at REAL NOT NULL, reviewed_at REAL
        )
    """)
    c.execute("CREATE INDEX IF NOT EXISTS idx_operator_applications_status_created ON operator_applications(status, created_at)")


@router.post("/applications")
async def submit_operator_application(payload: Dict[str, Any]):
    business_name=str(payload.get("business_name") or "").strip()[:120]
    category=str(payload.get("category") or "").strip()[:80]
    contact_name=str(payload.get("contact_name") or "").strip()[:120]
    contact_email=str(payload.get("contact_email") or "").strip().lower()[:254]
    phone=str(payload.get("phone") or "").strip()[:24]
    city=str(payload.get("city") or "").strip()[:120]
    website=str(payload.get("website") or "").strip()[:500]
    message=str(payload.get("message") or "").strip()[:2000]
    if not all((business_name,category,contact_name,contact_email,phone,city,message)):
        raise HTTPException(status_code=422,detail="Complete all required partner application fields.")
    if "@" not in contact_email or "." not in contact_email.rsplit("@",1)[-1]:
        raise HTTPException(status_code=422,detail="Enter a valid business email address.")
    if website and not website.startswith(("https://","http://")):
        raise HTTPException(status_code=422,detail="Website must start with http:// or https://.")
    now=time.time();application_id="opa_"+uuid.uuid4().hex
    with connect() as c:
        _ensure_operator_applications_table(c)
        existing=c.execute("SELECT id FROM operator_applications WHERE LOWER(contact_email)=? AND status IN ('PENDING','IN_REVIEW') ORDER BY created_at DESC LIMIT 1",(contact_email,)).fetchone()
        if existing: raise HTTPException(status_code=409,detail="An application from this email is already awaiting review.")
        c.execute("""INSERT INTO operator_applications
        (id,business_name,category,contact_name,contact_email,phone,city,website,message,status,created_at,updated_at)
        VALUES (?,?,?,?,?,?,?,?,?,'PENDING',?,?)""",(application_id,business_name,category,contact_name,contact_email,phone,city,website,message,now,now))
    return {"status":"SUCCESS","application_id":application_id,"application_status":"PENDING"}


@router.get("/admin/applications",dependencies=[Depends(require_admin_key)])
async def list_operator_applications():
    with connect() as c:
        _ensure_operator_applications_table(c)
        rows=c.execute("SELECT * FROM operator_applications ORDER BY created_at DESC LIMIT 500").fetchall()
    return {"status":"SUCCESS","applications":[dict(row) for row in rows]}


@router.patch("/admin/applications/{application_id}",dependencies=[Depends(require_admin_key)])
async def review_operator_application(application_id: str,payload: Dict[str,Any],admin_auth: Dict[str,Any]=Depends(require_admin_key)):
    status=str(payload.get("status") or "").strip().upper()
    if status not in ("IN_REVIEW","APPROVED","REJECTED"): raise HTTPException(status_code=422,detail="Status must be IN_REVIEW, APPROVED or REJECTED.")
    notes=str(payload.get("admin_notes") or "").strip()[:2000];actor=str((admin_auth or {}).get("sub") or "admin");now=time.time()
    with connect() as c:
        _ensure_operator_applications_table(c)
        row=c.execute("SELECT id FROM operator_applications WHERE id=?",(application_id,)).fetchone()
        if not row: raise HTTPException(status_code=404,detail="Partner application not found.")
        c.execute("UPDATE operator_applications SET status=?,admin_notes=?,reviewed_by=?,updated_at=?,reviewed_at=? WHERE id=?",(status,notes,actor,now,now,application_id))
    log_security_event("OPERATOR_APPLICATION_REVIEWED",actor,"ADMIN","SUCCESS",f"Partner application {application_id} set to {status}",target_resource_id=application_id)
    return {"status":"SUCCESS","application_id":application_id,"application_status":status}
