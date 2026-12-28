import json
import time
import uuid
from datetime import date as date_type
from typing import List, Optional, Dict, Any
try:
    from fastapi import APIRouter, Depends, Query, Header
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Header(default=None): return default
    def Depends(dependency=None): return dependency
    def Query(default=None, **kwargs): return default

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__

from ...core.db import connect, lock_row_clause
from ...core.auth import get_current_user, check_owner_or_admin, require_admin_key, HTTPException, log_security_event_strict
from ...core.admin_permissions import assert_admin_actor_permission
from ...core.cache import cache

router = APIRouter(prefix="/packages", tags=["Travel Packages Management"])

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

def _package_booking_state(c, package_id: str, departures):
    """Package departures are bookable from the published package itself.

    Optional supplier fulfilment records are operational metadata only; they
    must never block a curated package from accepting an unpaid booking request.
    """
    decorated = []
    for departure in departures:
        item = dict(departure)
        item["booking_enabled"] = bool(
            str(item.get("status") or "").upper() == "AVAILABLE"
            and int(item.get("available_slots") or 0) > 0
        )
        item["booking_readiness"] = "READY" if item["booking_enabled"] else "NO_CAPACITY"
        decorated.append(item)
    return {
        "booking_method": "ADMIN_CONFIRMED",
        "booking_enabled": any(item["booking_enabled"] for item in decorated),
        "payment_enabled": False,
        "departures": decorated,
    }


def _get_package_booking_window(c, package_id: str, *, lock=False):
    """Read a package's optional flexible window; tolerate databases awaiting migration 017."""
    try:
        row = c.execute(
            "SELECT window_start_date, window_end_date, available_slots, total_capacity, status FROM package_booking_windows WHERE package_id=?" + (lock_row_clause(c) if lock else ""),
            (package_id,),
        ).fetchone()
    except Exception as exc:
        message = str(exc).lower()
        if "no such table" in message or ("package_booking_windows" in message and "does not exist" in message):
            return None
        raise
    return dict(row) if row else None


def _has_future_departure_dates(values: Optional[List[str]], today=None) -> bool:
    """Return true when supplied ISO dates contain at least one date not in the past."""
    current_date = today or date_type.today()
    for value in values or []:
        try:
            if date_type.fromisoformat(str(value).strip()) >= current_date:
                return True
        except (TypeError, ValueError):
            continue
    return False


class PackageCreateRequest(BaseModel):
    title: str
    destination: str
    category: str
    description: str
    highlights: List[str] = []
    cover_image_url: str
    gallery: List[str] = []
    price_inr: int
    discounted_price_inr: Optional[int] = 0
    duration_days: int
    duration_nights: int
    inclusions: List[str] = []
    exclusions: List[str] = []
    terms: List[str] = []
    cancellation_policy: str = "Free cancellation up to 7 days before trip start."
    itinerary: List[Dict[str, Any]] = []
    min_group_size: int = 1
    max_group_size: int = 20
    is_featured: bool = False
    is_trending: bool = False
    is_recommended: bool = False
    status: str = "PUBLISHED"
    booking_deadline_days: int = 3
    departure_dates: List[str] = []
    booking_window_start: Optional[str] = ""
    booking_window_end: Optional[str] = ""
    booking_window_capacity: Optional[int] = 0
    operator_id: Optional[str] = ""
    operator_name: Optional[str] = ""

class PackageUpdateRequest(BaseModel):
    title: Optional[str] = None
    destination: Optional[str] = None
    category: Optional[str] = None
    description: Optional[str] = None
    highlights: Optional[List[str]] = None
    cover_image_url: Optional[str] = None
    gallery: Optional[List[str]] = None
    price_inr: Optional[int] = None
    discounted_price_inr: Optional[int] = None
    duration_days: Optional[int] = None
    duration_nights: Optional[int] = None
    inclusions: Optional[List[str]] = None
    exclusions: Optional[List[str]] = None
    terms: Optional[List[str]] = None
    cancellation_policy: Optional[str] = None
    itinerary: Optional[List[Dict[str, Any]]] = None
    min_group_size: Optional[int] = None
    max_group_size: Optional[int] = None
    is_featured: Optional[bool] = None
    is_trending: Optional[bool] = None
    is_recommended: Optional[bool] = None
    status: Optional[str] = None
    booking_deadline_days: Optional[int] = None
    operator_id: Optional[str] = None
    operator_name: Optional[str] = None
    departure_dates: Optional[List[str]] = None
    booking_window_start: Optional[str] = None
    booking_window_end: Optional[str] = None
    booking_window_capacity: Optional[int] = None

@router.get("")
async def list_packages(
    category: Optional[str] = None,
    destination: Optional[str] = None,
    max_price: Optional[int] = None,
    min_days: Optional[int] = None,
    max_days: Optional[int] = None,
    departure_from: Optional[str] = None,
    search: Optional[str] = None,
    featured_only: Optional[bool] = False,
    include_all_status: Optional[bool] = False,
    limit: int = 100,
    offset: int = 0,
    authorization: Optional[str] = Header(None),
    x_admin_key: Optional[str] = Header(None)
):
    """Browse published packages; draft visibility is restricted to administrators."""
    if include_all_status:
        await require_admin_key(authorization=authorization, x_admin_key=x_admin_key)
    limit = max(1, min(int(limit or 100), 500))
    offset = max(0, int(offset or 0))
    with connect() as c:
        if not include_all_status and not _service_is_enabled(c, "packages"):
            return {"packages": [], "total": 0}
        query = "SELECT * FROM packages WHERE 1=1"
        params = []

        if not include_all_status:
            query += " AND status = 'PUBLISHED'"

        if category and category != "All":
            # Package categories are stored as comma-separated labels (for example,
            # "Beach, Adventure"). Match a selected label case-insensitively.
            query += " AND LOWER(',' || REPLACE(category, ', ', ',') || ',') LIKE ?"
            params.append("%," + category.strip().lower() + ",%")

        if destination and destination != "All":
            query += " AND LOWER(destination) LIKE ?"
            params.append(f"%{destination.lower()}%")

        if max_price:
            query += " AND price_inr <= ?"
            params.append(max_price)

        if min_days:
            query += " AND duration_days >= ?"
            params.append(min_days)

        if max_days:
            query += " AND duration_days <= ?"
            params.append(max_days)

        if departure_from:
            query += """ AND (EXISTS (
                SELECT 1 FROM package_departures pd
                WHERE pd.package_id = packages.id AND pd.status='AVAILABLE'
                  AND pd.departure_date >= ? AND pd.available_slots > 0
            ) OR EXISTS (
                SELECT 1 FROM package_booking_windows pw
                WHERE pw.package_id=packages.id AND pw.status='AVAILABLE'
                  AND pw.available_slots>0 AND pw.window_end_date>?
            ))"""
            params.extend([departure_from, departure_from])

        if featured_only:
            query += " AND is_featured = 1"

        if search:
            query += " AND (LOWER(title) LIKE ? OR LOWER(destination) LIKE ? OR LOWER(description) LIKE ?)"
            s = f"%{search.lower()}%"
            params.extend([s, s, s])

        query += " ORDER BY is_featured DESC, is_trending DESC, created_at DESC LIMIT ? OFFSET ?"
        params.extend([limit, offset])
        rows = c.execute(query, params).fetchall()

        # Fetch departures for the full page in one query. Avoid an N+1
        # round-trip pattern when administrators inspect large package catalogues.
        package_ids = [str(dict(row)["id"]) for row in rows]
        departures_by_package = {package_id: [] for package_id in package_ids}
        if package_ids:
            placeholders = ", ".join(["?"] * len(package_ids))
            departure_rows = c.execute(
                "SELECT package_id, id, departure_date, available_slots, total_capacity, status "
                f"FROM package_departures WHERE package_id IN ({placeholders}) "
                "ORDER BY package_id ASC, departure_date ASC",
                package_ids,
            ).fetchall()
            for departure in departure_rows:
                item = dict(departure)
                departures_by_package.setdefault(str(item["package_id"]), []).append(item)

        booking_windows_by_package = {}
        if package_ids:
            placeholders = ", ".join(["?"] * len(package_ids))
            try:
                window_rows = c.execute(
                    "SELECT package_id, window_start_date, window_end_date, available_slots, total_capacity, status "
                    f"FROM package_booking_windows WHERE package_id IN ({placeholders})",
                    package_ids,
                ).fetchall()
                booking_windows_by_package = {
                    str(dict(window)["package_id"]): dict(window) for window in window_rows
                }
            except Exception as exc:
                message = str(exc).lower()
                if not ("no such table" in message or ("package_booking_windows" in message and "does not exist" in message)):
                    raise

        result = []
        for r in rows:
            pkg_dict = dict(r)
            pkg_id = pkg_dict["id"]
            deps = departures_by_package.get(str(pkg_id), [])
            booking_state = _package_booking_state(c, pkg_id, deps)
            booking_window = booking_windows_by_package.get(str(pkg_id))

            result.append({
                "id": pkg_dict["id"],
                "title": pkg_dict["title"],
                "destination": pkg_dict["destination"],
                "category": pkg_dict["category"],
                "description": pkg_dict["description"],
                "highlights": json.loads(pkg_dict.get("highlights_json") or "[]"),
                "cover_image_url": pkg_dict["cover_image_url"],
                "gallery": json.loads(pkg_dict.get("gallery_json") or "[]"),
                "price_inr": pkg_dict["price_inr"],
                "discounted_price_inr": pkg_dict.get("discounted_price_inr") or 0,
                "duration_days": pkg_dict["duration_days"],
                "duration_nights": pkg_dict["duration_nights"],
                "inclusions": json.loads(pkg_dict.get("inclusions_json") or "[]"),
                "exclusions": json.loads(pkg_dict.get("exclusions_json") or "[]"),
                "terms": json.loads(pkg_dict.get("terms_json") or "[]"),
                "cancellation_policy": pkg_dict.get("cancellation_policy") or "",
                "itinerary": json.loads(pkg_dict.get("itinerary_json") or "[]"),
                "min_group_size": pkg_dict.get("min_group_size", 1),
                "max_group_size": pkg_dict.get("max_group_size", 20),
                "booked_count": pkg_dict.get("booked_count", 0),
                "is_featured": bool(pkg_dict.get("is_featured", 0)),
                "is_trending": bool(pkg_dict.get("is_trending", 0)),
                "is_recommended": bool(pkg_dict.get("is_recommended", 0)),
                "status": pkg_dict.get("status", "PUBLISHED"),
                "booking_deadline_days": pkg_dict.get("booking_deadline_days", 3),
                "operator_id": pkg_dict.get("operator_id") or "",
                "operator_name": pkg_dict.get("operator_name") or "",
                "departures": booking_state["departures"],
                "booking_window": booking_window,
                "prorated_windows": True,
                "booking_enabled": booking_state["booking_enabled"] or bool(booking_window and booking_window.get("status") == "AVAILABLE" and int(booking_window.get("available_slots") or 0) > 0),
                "payment_enabled": booking_state["payment_enabled"],
                "booking_method": booking_state["booking_method"],
                "created_at": pkg_dict["created_at"],
                "updated_at": pkg_dict["updated_at"]
            })

        return {"packages": result, "total": len(result)}

@router.get("/{package_id}")
async def get_package_detail(package_id: str):
    """Retrieve full package details with itinerary and active departures."""
    with connect() as c:
        if not _service_is_enabled(c, "packages"):
            raise HTTPException(status_code=404, detail="Published package not found")
        row = c.execute("SELECT * FROM packages WHERE id = ?", (package_id,)).fetchone()
        if not row or str(row["status"] or "").upper() != "PUBLISHED":
            raise HTTPException(status_code=404, detail="Published package not found")

        pkg_dict = dict(row)
        deps = c.execute(
            "SELECT id, departure_date, available_slots, total_capacity, status FROM package_departures WHERE package_id = ? ORDER BY departure_date ASC",
            (package_id,)
        ).fetchall()
        booking_state = _package_booking_state(c, package_id, deps)
        booking_window = _get_package_booking_window(c, package_id)

        return {
            "id": pkg_dict["id"],
            "title": pkg_dict["title"],
            "destination": pkg_dict["destination"],
            "category": pkg_dict["category"],
            "description": pkg_dict["description"],
            "highlights": json.loads(pkg_dict.get("highlights_json") or "[]"),
            "cover_image_url": pkg_dict["cover_image_url"],
            "gallery": json.loads(pkg_dict.get("gallery_json") or "[]"),
            "price_inr": pkg_dict["price_inr"],
            "discounted_price_inr": pkg_dict.get("discounted_price_inr") or 0,
            "duration_days": pkg_dict["duration_days"],
            "duration_nights": pkg_dict["duration_nights"],
            "inclusions": json.loads(pkg_dict.get("inclusions_json") or "[]"),
            "exclusions": json.loads(pkg_dict.get("exclusions_json") or "[]"),
            "terms": json.loads(pkg_dict.get("terms_json") or "[]"),
            "cancellation_policy": pkg_dict.get("cancellation_policy") or "",
            "itinerary": json.loads(pkg_dict.get("itinerary_json") or "[]"),
            "min_group_size": pkg_dict.get("min_group_size", 1),
            "max_group_size": pkg_dict.get("max_group_size", 20),
            "booked_count": pkg_dict.get("booked_count", 0),
            "is_featured": bool(pkg_dict.get("is_featured", 0)),
            "is_trending": bool(pkg_dict.get("is_trending", 0)),
            "is_recommended": bool(pkg_dict.get("is_recommended", 0)),
            "status": pkg_dict.get("status", "PUBLISHED"),
            "booking_deadline_days": pkg_dict.get("booking_deadline_days", 3),
            "operator_id": pkg_dict.get("operator_id") or "",
            "operator_name": pkg_dict.get("operator_name") or "",
            "departures": booking_state["departures"],
            "booking_window": booking_window,
            "prorated_windows": True,
            "booking_enabled": booking_state["booking_enabled"] or bool(booking_window and booking_window.get("status") == "AVAILABLE" and int(booking_window.get("available_slots") or 0) > 0),
            "payment_enabled": booking_state["payment_enabled"],
            "booking_method": booking_state["booking_method"],
            "created_at": pkg_dict["created_at"],
            "updated_at": pkg_dict["updated_at"]
        }

@router.get("/{package_id}/manage", dependencies=[Depends(get_current_user)])
async def get_package_manage_detail(
    package_id: str,
    current_user: dict = Depends(get_current_user),
):
    """Return a package draft to its owning Package Provider or an administrator."""
    role = str(current_user.get("role") or "").upper()
    operator_id = str(current_user.get("operator_id") or current_user.get("id") or "")
    is_admin = role in ("ADMIN", "SUPERADMIN")
    with connect() as c:
        row = c.execute("SELECT * FROM packages WHERE id=?", (package_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Package not found")
        package = dict(row)
        if is_admin:
            assert_admin_actor_permission(current_user, "catalog.read")
            assert_admin_actor_permission(current_user, "catalog.manage")
        elif role != "OPERATOR" or not operator_id or str(package.get("operator_id") or "") != operator_id:
            raise HTTPException(status_code=403, detail="Only the package owner or an administrator can view this draft")
        departures = c.execute(
            "SELECT id, departure_date, available_slots, total_capacity, status FROM package_departures WHERE package_id=? ORDER BY departure_date",
            (package_id,),
        ).fetchall()
        booking_window = _get_package_booking_window(c, package_id)
    return {
        "id": package["id"], "title": package["title"], "destination": package["destination"],
        "category": package["category"], "description": package["description"],
        "highlights": json.loads(package.get("highlights_json") or "[]"),
        "cover_image_url": package.get("cover_image_url") or "",
        "gallery": json.loads(package.get("gallery_json") or "[]"),
        "price_inr": package.get("price_inr") or 0,
        "discounted_price_inr": package.get("discounted_price_inr") or 0,
        "duration_days": package.get("duration_days") or 0,
        "duration_nights": package.get("duration_nights") or 0,
        "inclusions": json.loads(package.get("inclusions_json") or "[]"),
        "exclusions": json.loads(package.get("exclusions_json") or "[]"),
        "terms": json.loads(package.get("terms_json") or "[]"),
        "cancellation_policy": package.get("cancellation_policy") or "",
        "itinerary": json.loads(package.get("itinerary_json") or "[]"),
        "min_group_size": package.get("min_group_size") or 1,
        "max_group_size": package.get("max_group_size") or 20,
        "is_featured": bool(package.get("is_featured")),
        "is_trending": bool(package.get("is_trending")),
        "is_recommended": bool(package.get("is_recommended")),
        "status": package.get("status") or "DRAFT",
        "booking_deadline_days": package.get("booking_deadline_days") or 3,
        "operator_id": package.get("operator_id") or "",
        "operator_name": package.get("operator_name") or "",
        "departures": [dict(item) for item in departures],
        "booking_window": booking_window,
            "prorated_windows": True,
    }


@router.post("", dependencies=[Depends(get_current_user)])
async def create_package(req: PackageCreateRequest, current_user: dict = Depends(get_current_user)):
    """Admin or Package Provider creates a new travel package with departures."""
    role = (current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    op_id = current_user.get("operator_id") or ""
    op_type = current_user.get("operator_type") or ""
    op_business_name = current_user.get("business_name") or current_user.get("full_name") or "RoamingIQ Partner"

    if is_admin:
        assert_admin_actor_permission(current_user, "catalog.manage")
    else:
        if role != "OPERATOR" or not op_id or op_type != "PACKAGE_PROVIDER":
            raise HTTPException(status_code=403, detail="Only Package Providers and Administrators can manage packages.")

    target_op_id = (req.operator_id if (is_admin and req.operator_id) else op_id)
    target_op_name = (req.operator_name if (is_admin and req.operator_name) else (op_business_name if op_id else "RoamingIQ Official"))
    requested_status = (req.status or "DRAFT").upper()
    if is_admin and requested_status not in ("DRAFT", "PUBLISHED"):
        raise HTTPException(status_code=422, detail="Package status must be DRAFT or PUBLISHED.")
    package_status = requested_status if is_admin else "DRAFT"
    if package_status == "PUBLISHED":
        if int(req.price_inr or 0) <= 0 or not str(req.description or "").strip():
            raise HTTPException(status_code=422, detail="A published package needs a description and a positive per-person price.")
        has_window = bool(req.booking_window_start and req.booking_window_end and int(req.booking_window_capacity or 0) > 0)
        if not req.departure_dates and not has_window:
            raise HTTPException(status_code=422, detail="Add a confirmed departure date or a configured flexible booking window before publishing.")
        if req.departure_dates and not _has_future_departure_dates(req.departure_dates) and not has_window:
            raise HTTPException(status_code=422, detail="A published package needs future bookable dates.")
        if any((req.booking_window_start, req.booking_window_end, req.booking_window_capacity)) and not has_window:
            raise HTTPException(status_code=422, detail="Flexible booking requires start date, end date and a positive capacity.")
        if has_window:
            try:
                ws = date_type.fromisoformat(req.booking_window_start)
                we = date_type.fromisoformat(req.booking_window_end)
            except (TypeError, ValueError):
                raise HTTPException(status_code=422, detail="Flexible booking window dates must use YYYY-MM-DD.")
            if ws < date_type.today() or we <= ws or (we - ws).days < int(req.duration_nights or 0):
                raise HTTPException(status_code=422, detail="Flexible booking window must be in the future and long enough for the package duration.")
        if not req.itinerary:
            raise HTTPException(status_code=422, detail="Add the day-wise itinerary before publishing this package.")
        for value in req.departure_dates:
            try:
                date_type.fromisoformat(str(value))
            except (TypeError, ValueError):
                raise HTTPException(status_code=422, detail=f"Invalid departure date: {value}")

    pkg_id = f"pkg_{uuid.uuid4().hex[:8]}"
    now = time.time()

    with connect() as c:
        package_columns = {str(row["name"]) for row in c.execute("PRAGMA table_info(packages)").fetchall()}
        package_values = {
            "id": pkg_id, "title": req.title, "destination": req.destination,
            "category": req.category, "description": req.description,
            "highlights_json": json.dumps(req.highlights), "cover_image_url": req.cover_image_url,
            "gallery_json": json.dumps(req.gallery), "price_inr": req.price_inr,
            "discounted_price_inr": req.discounted_price_inr or 0,
            "duration_days": req.duration_days, "duration_nights": req.duration_nights,
            "inclusions_json": json.dumps(req.inclusions), "exclusions_json": json.dumps(req.exclusions),
            "terms_json": json.dumps(req.terms), "cancellation_policy": req.cancellation_policy,
            "itinerary_json": json.dumps(req.itinerary), "min_group_size": req.min_group_size,
            "max_group_size": req.max_group_size, "booked_count": 0,
            "is_featured": int(req.is_featured), "is_trending": int(req.is_trending),
            "is_recommended": int(req.is_recommended), "status": package_status,
            "booking_deadline_days": req.booking_deadline_days,
            "created_at": now, "updated_at": now,
        }
        if "operator_id" in package_columns:
            package_values["operator_id"] = target_op_id
        if "operator_name" in package_columns:
            package_values["operator_name"] = target_op_name
        insert_columns = [name for name in package_values if name in package_columns]
        placeholders = ", ".join(["?"] * len(insert_columns))
        c.execute(
            f"INSERT INTO packages ({', '.join(insert_columns)}) VALUES ({placeholders})",
            [package_values[name] for name in insert_columns],
        )

        if req.booking_window_start and req.booking_window_end and int(req.booking_window_capacity or 0) > 0:
            capacity = int(req.booking_window_capacity)
            if capacity > 100:
                raise HTTPException(status_code=422, detail="Flexible booking capacity cannot exceed 100.")
            c.execute(
                "INSERT INTO package_booking_windows (id, package_id, window_start_date, window_end_date, available_slots, total_capacity, status, updated_at) VALUES (?, ?, ?, ?, ?, ?, 'AVAILABLE', ?)",
                (f"pwin_{uuid.uuid4().hex[:12]}", pkg_id, req.booking_window_start, req.booking_window_end, capacity, capacity, now),
            )

        # Insert departures if provided
        for d in req.departure_dates:
            dep_id = f"dep_{pkg_id}_{uuid.uuid4().hex[:4]}"
            c.execute("""
            INSERT INTO package_departures (id, package_id, departure_date, available_slots, total_capacity, status)
            VALUES (?, ?, ?, ?, ?, 'AVAILABLE')
            """, (dep_id, pkg_id, d, req.max_group_size, req.max_group_size))

        cache.clear()
    log_security_event_strict("PACKAGE_CREATED", str(current_user.get("user_id") or current_user.get("sub") or op_id or "unknown"),
        role or "OPERATOR", "SUCCESS", f"Created package {pkg_id} with status {package_status}", target_resource_id=pkg_id)
    return {
        "status": "SUCCESS",
        "package_id": pkg_id,
        "operator_id": target_op_id,
        "operator_name": target_op_name,
        "message": "Package created successfully"
    }

@router.post("/{package_id}/duplicate", dependencies=[Depends(get_current_user)])
async def duplicate_package(package_id: str, current_user: dict = Depends(get_current_user)):
    """Admin or owning Package Provider duplicates an existing package."""
    role = (current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    if is_admin:
        assert_admin_actor_permission(current_user, "catalog.manage")
    op_id = current_user.get("operator_id") or current_user.get("id") or ""
    op_type = current_user.get("operator_type") or ""
    op_name = current_user.get("business_name") or current_user.get("full_name") or "RoamingIQ Partner"

    with connect() as c:
        row = c.execute("SELECT * FROM packages WHERE id = ?", (package_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Source package not found")
        orig = dict(row)


        if not is_admin:
            if role != "OPERATOR" or op_type != "PACKAGE_PROVIDER" or not op_id or orig.get("operator_id") != op_id:
                raise HTTPException(status_code=403, detail="Permission denied to duplicate this package.")

        new_id = f"pkg_{uuid.uuid4().hex[:8]}"
        now = time.time()
        new_title = f"{orig['title']} (Copy)"
        target_op_id = orig.get("operator_id") if is_admin else op_id
        target_op_name = orig.get("operator_name") if is_admin else op_name

        c.execute("""
        INSERT INTO packages (
            id, title, destination, category, description, highlights_json,
            cover_image_url, gallery_json, price_inr, discounted_price_inr,
            duration_days, duration_nights, inclusions_json, exclusions_json,
            terms_json, cancellation_policy, itinerary_json, min_group_size,
            max_group_size, booked_count, is_featured, is_trending, is_recommended,
            status, booking_deadline_days, operator_id, operator_name, created_at, updated_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?)
        """, (
            new_id, new_title, orig["destination"], orig["category"], orig["description"],
            orig["highlights_json"], orig["cover_image_url"], orig["gallery_json"],
            orig["price_inr"], orig["discounted_price_inr"], orig["duration_days"], orig["duration_nights"],
            orig["inclusions_json"], orig["exclusions_json"], orig["terms_json"],
            orig["cancellation_policy"], orig["itinerary_json"], orig["min_group_size"],
            orig["max_group_size"], orig["is_featured"], orig["is_trending"], orig["is_recommended"],
            orig["booking_deadline_days"], target_op_id or "", target_op_name or "", now, now
        ))

    log_security_event_strict("PACKAGE_DUPLICATED", str(current_user.get("user_id") or current_user.get("sub") or op_id or "unknown"),
        role or "OPERATOR", "SUCCESS", f"Duplicated package {package_id} as {new_id}", target_resource_id=new_id)
    return {"status": "SUCCESS", "new_package_id": new_id, "title": new_title}

@router.put("/{package_id}", dependencies=[Depends(get_current_user)])
async def update_package(package_id: str, req: PackageUpdateRequest, current_user: dict = Depends(get_current_user)):
    """Admin or owning Package Provider updates an existing package."""
    role = (current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    if is_admin:
        assert_admin_actor_permission(current_user, "catalog.manage")
    op_id = current_user.get("operator_id") or current_user.get("id") or ""
    op_type = current_user.get("operator_type") or ""

    with connect() as c:
        row = c.execute("SELECT * FROM packages WHERE id = ?"+lock_row_clause(c), (package_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Package not found")
        orig = dict(row)

        if not is_admin:
            if role != "OPERATOR" or op_type != "PACKAGE_PROVIDER" or not op_id or orig.get("operator_id") != op_id:
                raise HTTPException(status_code=403, detail="Permission denied to edit this package.")
        if is_admin and str(req.status or "").strip().upper() == "PUBLISHED":
            today_text = date_type.today().isoformat()
            existing_future = c.execute(
                """SELECT 1 FROM package_departures
                   WHERE package_id=? AND departure_date>=?
                     AND status='AVAILABLE' AND available_slots>0
                   LIMIT 1""",
                (package_id, today_text),
            ).fetchone()
            existing_window = _get_package_booking_window(c, package_id, lock=True)
            requested_window = bool(req.booking_window_start and req.booking_window_end and int(req.booking_window_capacity or 0) > 0)
            existing_window_ready = bool(existing_window and str(existing_window.get("status") or "").upper() == "AVAILABLE" and int(existing_window.get("available_slots") or 0) > 0)
            if not existing_future and not _has_future_departure_dates(req.departure_dates) and not requested_window and not existing_window_ready:
                raise HTTPException(status_code=422, detail="A published package needs a future departure or an available flexible booking window.")

        updates = []
        params = []
        
        if req.title is not None:
            updates.append("title = ?"); params.append(req.title)
        if req.destination is not None:
            updates.append("destination = ?"); params.append(req.destination)
        if req.category is not None:
            updates.append("category = ?"); params.append(req.category)
        if req.description is not None:
            updates.append("description = ?"); params.append(req.description)
        if req.highlights is not None:
            updates.append("highlights_json = ?"); params.append(json.dumps(req.highlights))
        if req.cover_image_url is not None:
            updates.append("cover_image_url = ?"); params.append(req.cover_image_url)
        if req.gallery is not None:
            updates.append("gallery_json = ?"); params.append(json.dumps(req.gallery))
        if req.price_inr is not None:
            updates.append("price_inr = ?"); params.append(req.price_inr)
        if req.discounted_price_inr is not None:
            updates.append("discounted_price_inr = ?"); params.append(req.discounted_price_inr)
        if req.duration_days is not None:
            updates.append("duration_days = ?"); params.append(req.duration_days)
        if req.duration_nights is not None:
            updates.append("duration_nights = ?"); params.append(req.duration_nights)
        if req.inclusions is not None:
            updates.append("inclusions_json = ?"); params.append(json.dumps(req.inclusions))
        if req.exclusions is not None:
            updates.append("exclusions_json = ?"); params.append(json.dumps(req.exclusions))
        if req.terms is not None:
            updates.append("terms_json = ?"); params.append(json.dumps(req.terms))
        if req.cancellation_policy is not None:
            updates.append("cancellation_policy = ?"); params.append(req.cancellation_policy)
        if req.itinerary is not None:
            updates.append("itinerary_json = ?"); params.append(json.dumps(req.itinerary))
        if req.min_group_size is not None:
            updates.append("min_group_size = ?"); params.append(req.min_group_size)
        if req.max_group_size is not None:
            updates.append("max_group_size = ?"); params.append(req.max_group_size)
        if is_admin:
            if req.is_featured is not None:
                updates.append("is_featured = ?"); params.append(int(req.is_featured))
            if req.is_trending is not None:
                updates.append("is_trending = ?"); params.append(int(req.is_trending))
            if req.is_recommended is not None:
                updates.append("is_recommended = ?"); params.append(int(req.is_recommended))
            if req.status is not None:
                requested_status = req.status.upper()
                if requested_status not in ("DRAFT", "PUBLISHED", "ARCHIVED"):
                    raise HTTPException(status_code=422, detail="Package status must be DRAFT, PUBLISHED, or ARCHIVED.")
                updates.append("status = ?"); params.append(requested_status)
        else:
            # Operator edits return the listing to draft so an administrator must review it again.
            updates.append("status = 'DRAFT'")
        if req.booking_deadline_days is not None:
            updates.append("booking_deadline_days = ?"); params.append(req.booking_deadline_days)
        package_columns = {str(item["name"]) for item in c.execute("PRAGMA table_info(packages)").fetchall()}
        if is_admin and req.operator_id is not None and "operator_id" in package_columns:
            updates.append("operator_id = ?"); params.append(req.operator_id.strip())
        if is_admin and req.operator_name is not None and "operator_name" in package_columns:
            updates.append("operator_name = ?"); params.append(req.operator_name.strip())

        updates.append("updated_at = ?")
        params.append(time.time())

        params.append(package_id)
        c.execute(f"UPDATE packages SET {', '.join(updates)} WHERE id = ?", params)
        # Editing a package may add new departure dates. Existing departures
        # and their remaining seat counts are preserved to protect reservations.
        if req.departure_dates is not None:
            existing = {
                str(item["departure_date"])
                for item in c.execute(
                    "SELECT departure_date FROM package_departures WHERE package_id=?",
                    (package_id,),
                ).fetchall()
            }
            capacity = max(1, int(req.max_group_size if req.max_group_size is not None else orig.get("max_group_size") or 20))
            for departure_date in req.departure_dates:
                value = str(departure_date or "").strip()
                if not value or value in existing:
                    continue
                try:
                    date_type.fromisoformat(value)
                except ValueError:
                    raise HTTPException(status_code=422, detail=f"Invalid departure date: {value}")
                c.execute(
                    """INSERT INTO package_departures
                       (id, package_id, departure_date, available_slots, total_capacity, status)
                       VALUES (?, ?, ?, ?, ?, 'AVAILABLE')""",
                    (f"dep_{package_id}_{uuid.uuid4().hex[:8]}", package_id, value, capacity, capacity),
                )
        if is_admin and any(value is not None for value in (req.booking_window_start, req.booking_window_end, req.booking_window_capacity)):
            existing_window = _get_package_booking_window(c, package_id, lock=True)
            start_value = str(req.booking_window_start if req.booking_window_start is not None else (existing_window or {}).get("window_start_date") or "").strip()
            end_value = str(req.booking_window_end if req.booking_window_end is not None else (existing_window or {}).get("window_end_date") or "").strip()
            try:
                start_date = date_type.fromisoformat(start_value)
                end_date = date_type.fromisoformat(end_value)
            except (TypeError, ValueError):
                raise HTTPException(status_code=422, detail="Flexible booking window requires valid start and end dates.")
            capacity = int(req.booking_window_capacity if req.booking_window_capacity is not None else (existing_window or {}).get("total_capacity") or 0)
            if end_date <= start_date or (end_date - start_date).days < int(req.duration_nights if req.duration_nights is not None else orig.get("duration_nights") or 0):
                raise HTTPException(status_code=422, detail="Flexible booking window must be longer than the package duration.")
            if start_date < date_type.today() or capacity < 0 or capacity > 100:
                raise HTTPException(status_code=422, detail="Flexible window start must be in the future and capacity must be between 0 and 100.")
            if existing_window:
                booked = int(existing_window.get("total_capacity") or 0) - int(existing_window.get("available_slots") or 0)
                if capacity < booked:
                    raise HTTPException(status_code=409, detail="Capacity cannot be reduced below already reserved travellers.")
                outside_bookings = c.execute(
                    """SELECT COUNT(*) AS n FROM bookings
                       WHERE item_id=? AND category='PACKAGE' AND checkout_date<>''
                         AND UPPER(COALESCE(status,'')) NOT IN ('CANCELLED','REJECTED','REFUNDED')
                         AND (date<? OR checkout_date>?)""",
                    (package_id, start_value, end_value),
                ).fetchone()
                if int(outside_bookings["n"] or 0) > 0:
                    raise HTTPException(status_code=409, detail="The new window would exclude existing active bookings. Keep their travel dates inside the window or resolve those bookings first.")
                if capacity == 0:
                    c.execute("UPDATE package_booking_windows SET status='CANCELLED', available_slots=0, updated_at=? WHERE package_id=?", (time.time(), package_id))
                else:
                    c.execute("UPDATE package_booking_windows SET window_start_date=?, window_end_date=?, total_capacity=?, available_slots=?, status='AVAILABLE', updated_at=? WHERE package_id=?",
                        (start_value, end_value, capacity, capacity - booked, time.time(), package_id))
            elif capacity > 0:
                c.execute("INSERT INTO package_booking_windows (id, package_id, window_start_date, window_end_date, available_slots, total_capacity, status, updated_at) VALUES (?, ?, ?, ?, ?, ?, 'AVAILABLE', ?)",
                    (f"pwin_{uuid.uuid4().hex[:12]}", package_id, start_value, end_value, capacity, capacity, time.time()))
        cache.clear()

    log_security_event_strict("PACKAGE_UPDATED", str(current_user.get("user_id") or current_user.get("sub") or op_id or "unknown"),
        role or "OPERATOR", "SUCCESS", f"Updated package {package_id}", target_resource_id=package_id)
    return {"status": "SUCCESS", "message": "Package updated successfully"}

@router.put("/{package_id}/departures/{departure_id}", dependencies=[Depends(get_current_user)])
async def update_package_departure(
    package_id: str,
    departure_id: str,
    payload: Dict[str, Any],
    current_user: dict = Depends(get_current_user),
):
    """Admin-only departure inventory editor; never creates unverified seats."""
    role = str(current_user.get("role") or "").upper()
    if role not in ("ADMIN", "SUPERADMIN"):
        raise HTTPException(status_code=403, detail="Only an administrator can manage package departures.")
    assert_admin_actor_permission(current_user, "catalog.manage")
    allowed = {"departure_date", "total_capacity", "status"}
    if set(payload) - allowed:
        raise HTTPException(status_code=422, detail="Unsupported departure field.")
    if "departure_date" not in payload or "total_capacity" not in payload or "status" not in payload:
        raise HTTPException(status_code=422, detail="Departure date, capacity and status are required.")
    departure_date = str(payload["departure_date"] or "").strip()
    try:
        date_type.fromisoformat(departure_date)
    except ValueError:
        raise HTTPException(status_code=422, detail="departure_date must be a valid YYYY-MM-DD date.")
    try:
        capacity = int(payload["total_capacity"])
    except (TypeError, ValueError):
        raise HTTPException(status_code=422, detail="total_capacity must be a whole number.")
    if capacity < 0 or capacity > 100:
        raise HTTPException(status_code=422, detail="total_capacity must be between 0 and 100.")
    status = str(payload["status"] or "").upper()
    if status not in ("PENDING_CONFIRMATION", "AVAILABLE", "SOLD_OUT", "CANCELLED"):
        raise HTTPException(status_code=422, detail="Unsupported departure status.")
    if status == "AVAILABLE" and capacity < 1:
        raise HTTPException(status_code=422, detail="An available departure must have confirmed capacity.")
    actor = str(current_user.get("sub") or current_user.get("user_id") or "admin")
    with connect() as c:
        departure = c.execute(
            "SELECT * FROM package_departures WHERE id=? AND package_id=?",
            (departure_id, package_id),
        ).fetchone()
        if not departure:
            raise HTTPException(status_code=404, detail="Package departure not found.")
        old_date = str(departure["departure_date"])
        if old_date != departure_date:
            has_bookings = c.execute(
                """SELECT COUNT(*) AS n FROM bookings
                   WHERE item_id=? AND date=?
                     AND UPPER(COALESCE(status,'')) NOT IN ('CANCELLED','REJECTED','REFUNDED')""",
                (package_id, old_date),
            ).fetchone()
            if int(has_bookings["n"] or 0) > 0:
                raise HTTPException(status_code=409, detail="This departure has bookings and its date cannot be changed.")
        duplicate = c.execute(
            "SELECT id FROM package_departures WHERE package_id=? AND departure_date=? AND id<>?",
            (package_id, departure_date, departure_id),
        ).fetchone()
        if duplicate:
            raise HTTPException(status_code=409, detail="Another departure already uses this date.")
        booked = c.execute(
            """SELECT COUNT(*) AS n FROM bookings
               WHERE item_id=? AND date=?
                 AND UPPER(COALESCE(status,'')) NOT IN ('CANCELLED','REJECTED','REFUNDED')""",
            (package_id, departure_date),
        ).fetchone()
        booked_count = int(booked["n"] or 0)
        if capacity < booked_count:
            raise HTTPException(status_code=409, detail=f"Capacity cannot be lower than the {booked_count} active booking(s).")
        available = max(0, capacity - booked_count)
        if status == "AVAILABLE" and available < 1:
            raise HTTPException(status_code=409, detail="No unreserved seats remain; choose SOLD_OUT or PENDING_CONFIRMATION.")
        c.execute(
            """UPDATE package_departures
               SET departure_date=?, total_capacity=?, available_slots=?, status=?
               WHERE id=? AND package_id=?""",
            (departure_date, capacity, available, status, departure_id, package_id),
        )
        updated = c.execute(
            "SELECT id,package_id,departure_date,available_slots,total_capacity,status FROM package_departures WHERE id=?",
            (departure_id,),
        ).fetchone()
    log_security_event_strict("PACKAGE_DEPARTURE_INVENTORY_UPDATED", actor, role, "SUCCESS",
        f"Updated departure {departure_id} for package {package_id}", target_resource_id=departure_id)
    cache.clear()
    return {"status": "SUCCESS", "departure": dict(updated)}


@router.delete("/{package_id}", dependencies=[Depends(get_current_user)])
async def delete_package(package_id: str, current_user: dict = Depends(get_current_user)):
    """Admin or owning Package Provider archives a package (soft delete to preserve references)."""
    role = (current_user.get("role") or "").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    if is_admin:
        assert_admin_actor_permission(current_user, "catalog.manage")
    op_id = current_user.get("operator_id") or current_user.get("id") or ""
    op_type = current_user.get("operator_type") or ""

    with connect() as c:
        row = c.execute("SELECT * FROM packages WHERE id = ?", (package_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Package not found")
        orig = dict(row)

        if not is_admin:
            if role != "OPERATOR" or op_type != "PACKAGE_PROVIDER" or not op_id or orig.get("operator_id") != op_id:
                raise HTTPException(status_code=403, detail="Permission denied to archive this package.")

        c.execute("UPDATE packages SET status = 'ARCHIVED', updated_at = ? WHERE id = ?", (time.time(), package_id))
        cache.clear()

    log_security_event_strict("PACKAGE_ARCHIVED", str(current_user.get("user_id") or current_user.get("sub") or op_id or "unknown"),
        role or "OPERATOR", "SUCCESS", f"Archived package {package_id}; record retained", target_resource_id=package_id)
    return {"status": "SUCCESS", "message": "Package archived"}


# Reusable Maharashtra package blueprints. These are created as DRAFT records
# with no departures or supplier assignments; they are never customer-bookable
# until an administrator adds real services, confirms availability and publishes.
MAHARASHTRA_PACKAGE_STARTERS = [
    ("ri_mh_lonavala_weekend", "Lonavala & Khandala Weekend Escape", "Lonavala", "2 days / 1 night", 2, 1,
     ["Tiger Point and scenic viewpoints", "Bhushi Dam area (seasonal access)", "Karla or Bhaja Caves option"],
     ["Stay to be assigned", "Transport to be assigned", "Local sightseeing plan"]),
    ("ri_mh_mahabaleshwar", "Mahabaleshwar & Panchgani Hill Retreat", "Mahabaleshwar", "3 days / 2 nights", 3, 2,
     ["Venna Lake and viewpoints", "Panchgani tableland", "Local strawberry and food stops (seasonal)"],
     ["Stay to be assigned", "Transport to be assigned", "Local sightseeing plan"]),
    ("ri_mh_alibaug", "Alibaug Coastal Break", "Alibaug", "2 days / 1 night", 2, 1,
     ["Alibaug beach belt", "Kolaba Fort subject to tide and access", "Local coastal food stops"],
     ["Stay to be assigned", "Transport or ferry connection to be assigned", "Local transfers"]),
    ("ri_mh_ratnagiri_ganpatipule", "Ratnagiri & Ganpatipule Konkan Trail", "Ratnagiri", "3 days / 2 nights", 3, 2,
     ["Ganpatipule beach and temple", "Ratnadurg Fort", "Aare-Ware coastal route"],
     ["Stay to be assigned", "Bus or train connection to be assigned", "Local transfers"]),
    ("ri_mh_tarkarli_malvan", "Tarkarli & Malvan Sea Escape", "Tarkarli", "3 days / 2 nights", 3, 2,
     ["Sindhudurg Fort visit subject to boat operations", "Tarkarli and Devbag beaches", "Optional water activities subject to licensed operator availability"],
     ["Stay to be assigned", "Bus or train connection to be assigned", "Local transfers"]),
    ("ri_mh_nashik", "Nashik Heritage & Vineyard Country", "Nashik", "2 days / 1 night", 2, 1,
     ["Panchavati and Godavari ghats", "Trimbakeshwar visit option", "Vineyard visit only where permitted and pre-booked"],
     ["Stay to be assigned", "Bus or train connection to be assigned", "Local transfers"]),
    ("ri_mh_kolhapur", "Kolhapur Heritage & Food Trail", "Kolhapur", "2 days / 1 night", 2, 1,
     ["Mahalakshmi Temple visit", "New Palace Museum", "Local cuisine trail"],
     ["Stay to be assigned", "Bus or train connection to be assigned", "Local transfers"]),
    ("ri_mh_sambhajinagar", "Chhatrapati Sambhajinagar & Ellora", "Chhatrapati Sambhajinagar", "3 days / 2 nights", 3, 2,
     ["Ellora Caves", "Bibi Ka Maqbara", "Daulatabad Fort subject to access and guide availability"],
     ["Stay to be assigned", "Bus or train connection to be assigned", "Local transfers"]),
    ("ri_mh_pune", "Pune Forts & Culture Weekend", "Pune", "2 days / 1 night", 2, 1,
     ["Shaniwar Wada and city heritage", "Sinhagad Fort subject to weather and access", "Local food and culture trail"],
     ["Stay to be assigned", "Local transport to be assigned", "Sightseeing plan"]),
    ("ri_mh_matheran", "Matheran Nature & Slow Travel", "Matheran", "2 days / 1 night", 2, 1,
     ["Matheran walking trails", "Panorama and Echo Point areas", "Toy train subject to railway operation and availability"],
     ["Stay to be assigned", "Rail/road connection to be assigned", "Local transfers"]),
]


@router.post("/admin/seed-maharashtra-starters", dependencies=[Depends(require_admin_key)])
async def seed_maharashtra_package_starters(current_user: dict = Depends(get_current_user)):
    """Idempotently add draft package blueprints for admin completion."""
    assert_admin_actor_permission(current_user, "catalog.manage")
    now = time.time()
    created, existing = [], []
    with connect() as c:
        for package_id, title, destination, duration, days, nights, highlights, inclusions in MAHARASHTRA_PACKAGE_STARTERS:
            if c.execute("SELECT id FROM packages WHERE id=?", (package_id,)).fetchone():
                existing.append(package_id)
                continue
            c.execute(
                """INSERT INTO packages (
                    id, title, destination, category, description, highlights_json,
                    cover_image_url, gallery_json, price_inr, discounted_price_inr,
                    duration_days, duration_nights, inclusions_json, exclusions_json,
                    terms_json, cancellation_policy, itinerary_json, min_group_size,
                    max_group_size, booked_count, is_featured, is_trending, is_recommended,
                    status, booking_deadline_days, operator_id, operator_name, created_at, updated_at
                ) VALUES (?, ?, ?, 'CURATED_MAHARASHTRA', ?, ?, '', '[]', 0, 0, ?, ?, ?, '[]', '[]',
                          'Supplier availability and final pricing must be verified before publication.',
                          '[]', 1, 20, 0, 0, 0, 0, 'DRAFT', 3, '', 'RoamingIQ Curated', ?, ?)""",
                (
                    package_id, title, destination,
                    f"{duration} curated package blueprint. Draft only: add confirmed bus/train, stay and activity services, set the final customer price and publish only after supplier verification.",
                    json.dumps(highlights), days, nights, json.dumps(inclusions), now, now,
                ),
            )
            created.append(package_id)
    if created:
        cache.clear()
    return {
        "status": "SUCCESS",
        "created_count": len(created),
        "existing_count": len(existing),
        "created_package_ids": created,
        "existing_package_ids": existing,
        "publication_state": "DRAFT",
        "customer_booking_enabled": False,
        "note": "These are package blueprints only. No transport, hotel, activity inventory or departure has been invented or reserved.",
    }
