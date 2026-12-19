import io
import csv
import time
import uuid
from typing import Optional, List, Dict, Any
try:
    from fastapi import APIRouter, HTTPException, Query, Response, Depends
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    class Response:
        def __init__(self, content="", media_type="", headers=None):
            self.content = content
            self.media_type = media_type
            self.headers = headers or {}
    def Query(default=None, **kwargs): return default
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
from ...services.bus_route_service import bus_route_service, CANONICAL_CITIES, normalize_city_identifier
from ...core.db import connect
from ...core.auth import HTTPException, require_operator_role, log_security_event

router = APIRouter(prefix="/buses", tags=["Private Bus Routes & Search"])

class RouteToggleRequest(BaseModel):
    route_id: str
    is_active: bool

class ScheduleToggleRequest(BaseModel):
    schedule_id: str
    is_active: bool
    verification_status: Optional[str] = None


class BusScheduleUpsertRequest(BaseModel):
    id: Optional[str] = None
    operator_id: Optional[str] = None
    operator_name: str
    origin: str
    destination: str
    bus_type: str = "AC Sleeper"
    departure_time: str = "09:30 PM"
    arrival_time: str = "06:00 AM"
    duration: str = "8h 30m"
    price_inr: int = 850
    total_seats: int = 30
    available_seats: Optional[int] = None
    is_active: bool = True


@router.get("/search")
async def search_buses(
    origin: str = Query("", description="Origin / Source City (e.g., Beed, Pune)"),
    destination: str = Query("", description="Destination City (e.g., Pune, Mumbai, Goa, Nagpur)"),
    date: str = Query("", description="Journey Date (optional)")
):
    """
    Search private travels buses with exact source-to-destination matching.
    If origin and destination are omitted, returns all active schedules across registered routes.
    """
    if not origin.strip() and not destination.strip():
        return await list_all_bus_schedules()

    results = bus_route_service.search_private_buses(origin=origin, destination=destination, date=date)
    norm_orig = normalize_city_identifier(origin)
    norm_dest = normalize_city_identifier(destination)

    return {
        "status": "success",
        "search_query": {
            "origin": origin,
            "destination": destination,
            "normalized_origin": norm_orig[1] if norm_orig else origin,
            "normalized_destination": norm_dest[1] if norm_dest else destination,
            "date": date
        },
        "total_results": len(results),
        "buses": results,
        "is_exact_match": True,
        "note": "Private Travels Buses Only (Non-MSRTC). Indicative schedules and fare ranges."
    }


@router.get("/schedules")
async def list_all_bus_schedules(
    origin: Optional[str] = None,
    destination: Optional[str] = None,
    operator_id: Optional[str] = None,
    include_pending: bool = False,
    limit: int = 100,
    offset: int = 0,
):
    limit = max(1, min(int(limit or 100), 500))
    offset = max(0, int(offset or 0))
    with connect() as c:
        sql = """
            SELECT s.*, r.origin_name, r.destination_name
            FROM private_bus_schedules s
            JOIN private_bus_routes r ON s.route_id = r.id
            WHERE r.is_active = 1
        """
        if not include_pending:
            sql += " AND s.is_active = 1 AND coalesce(s.approval_status, 'APPROVED') = 'APPROVED'"
        params: List[Any] = []
        if origin and origin.strip():
            norm_o = normalize_city_identifier(origin)
            o_name = norm_o[1] if norm_o else origin.strip()
            sql += " AND LOWER(r.origin_name) LIKE ?"
            params.append(f"%{o_name.lower()}%")
        if destination and destination.strip():
            norm_d = normalize_city_identifier(destination)
            d_name = norm_d[1] if norm_d else destination.strip()
            sql += " AND LOWER(r.destination_name) LIKE ?"
            params.append(f"%{d_name.lower()}%")
        if operator_id and operator_id.strip():
            sql += " AND s.operator_id = ?"
            params.append(operator_id.strip())
        sql += " ORDER BY r.origin_name ASC, s.min_fare_inr ASC LIMIT ? OFFSET ?"
        params.extend([limit, offset])
        rows = c.execute(sql, tuple(params)).fetchall()

    items = []
    for r in rows:
        d = dict(r)
        cap_raw = str(d.get("typical_capacity") or "30")
        digits = "".join(ch for ch in cap_raw if ch.isdigit())
        seats = int(digits) if digits else 30
        live_seats = d.get("live_available_seats")
        inventory_confirmed = bool(d.get("is_live_connected")) and live_seats is not None
        avail = int(live_seats) if inventory_confirmed else None
        items.append({
            "id": d["id"],
            "route_id": d["route_id"],
            "operator_id": d["operator_id"],
            "operator_name": d["operator_name"],
            "origin": d["origin_name"],
            "destination": d["destination_name"],
            "bus_type": d["bus_type"],
            "vehicle_type": d.get("vehicle_type") or d["bus_type"],
            "departure_time": d["departure_time"],
            "arrival_time": d["arrival_time"],
            "duration": d["duration"],
            "min_fare_inr": d["min_fare_inr"],
            "max_fare_inr": d["max_fare_inr"],
            "price_inr": d["min_fare_inr"],
            "total_seats": seats,
            "available_seats": avail,
            "availability_status": "LIVE_CONFIRMED" if inventory_confirmed else "UNAVAILABLE",
            "verification_status": d.get("verification_status", "OPERATOR_VERIFIED"),
            "approval_status": d.get("approval_status", "APPROVED"),
            "is_active": bool(d.get("is_active", 1)),
        })
    return {"status": "success", "total_results": len(items), "buses": items, "limit": limit, "offset": offset}


@router.post("/schedules")
async def upsert_bus_schedule(
    req: BusScheduleUpsertRequest,
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    role = str(current_user.get("role") or "").strip().upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    caller_op_id = current_user.get("operator_id")
    if not is_admin and not caller_op_id:
        raise HTTPException(
            status_code=403,
            detail="Access denied: An explicit operator identity is required to manage bus schedules.",
        )
    if is_admin:
        target_op_id = str(req.operator_id or "").strip()
        if not target_op_id:
            raise HTTPException(
                status_code=422,
                detail="Select an operator before saving this bus schedule.",
            )
    else:
        target_op_id = caller_op_id

    if not is_admin:
        op_type = current_user.get("operator_type") or ""
        if op_type and op_type != "BUS_PROVIDER":
            raise HTTPException(status_code=403, detail="Access denied: Only Bus Providers can manage bus schedules.")

    norm_o = normalize_city_identifier(req.origin) or (f"loc_{req.origin.strip().lower()}", req.origin.strip().title())
    norm_d = normalize_city_identifier(req.destination) or (f"loc_{req.destination.strip().lower()}", req.destination.strip().title())
    route_id = f"rt_{norm_o[0]}_{norm_d[0]}"
    sched_id = (req.id or "").strip() or f"sch_{uuid.uuid4().hex[:10]}"
    now = time.time()
    iso_now = time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime(now))

    with connect() as c:
        schedule_columns = {
            row["name"] for row in c.execute("PRAGMA table_info(private_bus_schedules)").fetchall()
        }
        if "approval_status" not in schedule_columns:
            raise HTTPException(
                status_code=503,
                detail="Bus schedule inventory is unavailable until the approval schema migration is applied.",
            )
        existing_sched = c.execute(
            """SELECT operator_id, approval_status, route_id, live_available_seats, is_live_connected
               FROM private_bus_schedules WHERE id=?""",
            (sched_id,),
        ).fetchone()
        if existing_sched and not is_admin and existing_sched["operator_id"] != caller_op_id:
            raise HTTPException(status_code=403, detail="Access denied: You do not own this bus schedule.")

        # Metadata edits must not reset provider inventory. New schedules only
        # expose inventory when the operator explicitly supplies a seat count.
        if existing_sched:
            # Keep the schedule attached to its existing canonical route. A derived
            # route ID may differ from the seeded route ID for the same city pair.
            route_id = existing_sched["route_id"]
            live_available_seats = existing_sched["live_available_seats"]
            live_connected = int(bool(existing_sched["is_live_connected"]) and live_available_seats is not None)
        else:
            live_available_seats = req.available_seats
            live_connected = int(req.available_seats is not None)

        if is_admin:
            approval_status = "APPROVED"
            is_active_int = 1 if req.is_active else 0
            verif_status = "ADMIN_VERIFIED"
        else:
            approval_status = "PENDING_APPROVAL"
            is_active_int = 0
            verif_status = "PENDING_ADMIN_REVIEW"

        c.execute("""
            INSERT OR IGNORE INTO private_bus_routes (
                id, origin_city_id, destination_city_id, origin_name, destination_name,
                distance_km, est_duration, is_active, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, 300, ?, 1, ?, ?)
        """, (route_id, norm_o[0], norm_d[0], norm_o[1], norm_d[1], req.duration, now, now))

        # Older production schemas may not yet contain vehicle_type. The
        # public response can safely fall back to bus_type, so omit that
        # optional column until the schema is upgraded rather than failing
        # the entire admin/operator save.
        schedule_values = {
            "id": sched_id,
            "route_id": route_id,
            "operator_id": target_op_id,
            "operator_name": req.operator_name.strip(),
            "bus_type": req.bus_type.strip(),
            "departure_time": req.departure_time.strip(),
            "arrival_time": req.arrival_time.strip(),
            "duration": req.duration.strip(),
            "min_fare_inr": req.price_inr,
            "max_fare_inr": int(req.price_inr * 1.15),
            "typical_capacity": f"{req.total_seats} seats",
            "data_source": "OPERATOR_PORTAL",
            "verification_status": verif_status,
            "approval_status": approval_status,
            "is_active": is_active_int,
            "is_live_connected": live_connected,
            "live_available_seats": live_available_seats,
            "booking_mode": "DIRECT_BOOKING",
            "updated_at": now,
            "last_updated_iso": iso_now,
        }
        if "vehicle_type" in schedule_columns:
            schedule_values["vehicle_type"] = req.bus_type.strip()

        insert_columns = ", ".join(schedule_values)
        placeholders = ", ".join("?" for _ in schedule_values)
        update_assignments = ", ".join(
            f"{column}=excluded.{column}"
            for column in schedule_values
            if column != "id"
        )
        c.execute(
            f"INSERT INTO private_bus_schedules ({insert_columns}) "
            f"VALUES ({placeholders}) ON CONFLICT(id) DO UPDATE SET {update_assignments}",
            tuple(schedule_values.values()),
        )
    log_security_event("BUS_SCHEDULE_UPSERTED", caller_op_id, role, "SUCCESS", f"Bus schedule {sched_id} saved ({approval_status})", target_resource_id=sched_id)
    return {
        "status": "success",
        "schedule": {
            "id": sched_id,
            "route_id": route_id,
            "operator_id": target_op_id,
            "operator_name": req.operator_name.strip(),
            "origin": norm_o[1],
            "destination": norm_d[1],
            "bus_type": req.bus_type.strip(),
            "vehicle_type": req.bus_type.strip(),
            "departure_time": req.departure_time.strip(),
            "arrival_time": req.arrival_time.strip(),
            "duration": req.duration.strip(),
            "price_inr": req.price_inr,
            "total_seats": req.total_seats,
            "available_seats": live_available_seats if live_connected else None,
            "availability_status": "LIVE_CONFIRMED" if live_connected else "UNAVAILABLE",
            "approval_status": approval_status,
            "is_active": bool(is_active_int),
        },
    }

@router.delete("/schedules/{schedule_id}")
async def delete_bus_schedule(
    schedule_id: str,
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    role = str(current_user.get("role") or "").strip().upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    caller_op_id = current_user.get("operator_id")
    if not is_admin and not caller_op_id:
        raise HTTPException(
            status_code=403,
            detail="Access denied: An explicit operator identity is required to delete bus schedules.",
        )
    with connect() as c:
        sched = c.execute("SELECT * FROM private_bus_schedules WHERE id=?", (schedule_id,)).fetchone()
        if not sched:
            raise HTTPException(status_code=404, detail="Bus schedule not found")
        if not is_admin and sched["operator_id"] != caller_op_id:
            raise HTTPException(status_code=403, detail="Access denied: You do not own this bus schedule.")
        c.execute("DELETE FROM private_bus_schedules WHERE id=?", (schedule_id,))
    log_security_event("BUS_SCHEDULE_DELETED", caller_op_id, role, "SUCCESS", f"Bus schedule {schedule_id} deleted", target_resource_id=schedule_id)
    return {"status": "success", "schedule_id": schedule_id, "message": "Bus schedule removed from fleet"}


@router.get("/routes")
async def get_all_routes():
    """
    Returns all registered private bus routes with operator counts and fare ranges.
    """
    routes = bus_route_service.get_all_routes_summary()
    return {
        "status": "success",
        "total_routes": len(routes),
        "routes": routes
    }

@router.get("/routes/{route_id}/schedules")
async def get_route_schedules(route_id: str):
    """
    Returns all schedules for a specific route.
    """
    schedules = bus_route_service.get_schedules_for_route(route_id)
    return {
        "status": "success",
        "route_id": route_id,
        "total_schedules": len(schedules),
        "schedules": schedules
    }

@router.get("/cities")
async def get_canonical_cities():
    """
    Returns canonical cities with their aliases for autocomplete and normalization.
    """
    return {
        "status": "success",
        "cities": CANONICAL_CITIES
    }

@router.post("/routes/toggle", dependencies=[Depends(require_operator_role)])
async def toggle_route(
    req: RouteToggleRequest,
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    """
    Enables or disables an entire shared city-to-city bus route (Administrator only).
    """
    if isinstance(current_user, dict):
        role = current_user.get("role", "")
        if role not in ("ADMIN", "SUPERADMIN"):
            raise HTTPException(status_code=403, detail="Administrator permission required to toggle shared bus routes")
    success = bus_route_service.toggle_route_active(req.route_id, req.is_active)
    if not success:
        raise HTTPException(status_code=404, detail="Route not found")
    return {"status": "success", "route_id": req.route_id, "is_active": req.is_active}

@router.post("/schedules/toggle", dependencies=[Depends(require_operator_role)])
async def toggle_schedule(
    req: ScheduleToggleRequest,
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    """
    Enables/disables a schedule or updates its verification status (enforces operator ownership or admin role).
    """
    if isinstance(current_user, dict):
        role = current_user.get("role", "")
        is_admin = role in ("ADMIN", "SUPERADMIN")
        caller_op_id = current_user.get("operator_id") or current_user.get("sub")
        with connect() as c:
            sched_row = c.execute("SELECT operator_id FROM private_bus_schedules WHERE id=?", (req.schedule_id,)).fetchone()
        if not sched_row:
            raise HTTPException(status_code=404, detail="Schedule not found")
        if not is_admin and sched_row["operator_id"] != caller_op_id:
            log_security_event(
                "OPERATOR_INVENTORY_DENIED",
                caller_op_id,
                role or "OPERATOR",
                "FORBIDDEN",
                f"Operator '{caller_op_id}' attempted to toggle schedule '{req.schedule_id}' owned by '{sched_row['operator_id']}'",
                target_resource_id=req.schedule_id,
            )
            raise HTTPException(status_code=403, detail="Access denied: You do not own this bus schedule.")
        if req.verification_status and not is_admin:
            raise HTTPException(status_code=403, detail="Only administrators can change schedule verification status.")
    success = bus_route_service.update_schedule_status(req.schedule_id, req.is_active, req.verification_status)
    if not success:
        raise HTTPException(status_code=404, detail="Schedule not found")
    return {"status": "success", "schedule_id": req.schedule_id, "is_active": req.is_active}

@router.get("/export-csv")
async def export_bus_schedules_csv():
    """
    Exports all private bus routes and schedules in CSV format.
    """
    routes = bus_route_service.get_all_routes_summary()
    output = io.StringIO()
    writer = csv.writer(output)
    writer.writerow([
        "Schedule ID", "Route ID", "Origin", "Destination", "Operator",
        "Bus Type", "Departure", "Arrival", "Duration", "Min Fare (INR)",
        "Max Fare (INR)", "Capacity", "Data Source", "Verification Status", "Is Active"
    ])

    for r in routes:
        schedules = bus_route_service.get_schedules_for_route(r["id"])
        for s in schedules:
            writer.writerow([
                s["id"], s["route_id"], r["origin_name"], r["destination_name"],
                s["operator_name"], s["bus_type"], s["departure_time"], s["arrival_time"],
                s["duration"], s["min_fare_inr"], s["max_fare_inr"], s["typical_capacity"],
                s["data_source"], s["verification_status"], s["is_active"]
            ])

    output.seek(0)
    return Response(
        content=output.getvalue(),
        media_type="text/csv",
        headers={"Content-Disposition": "attachment; filename=roamingiq_private_bus_routes.csv"}
    )
