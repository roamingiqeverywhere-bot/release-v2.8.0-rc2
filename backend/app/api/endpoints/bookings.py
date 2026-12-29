import time
import json
from datetime import date as date_type
import uuid
from typing import Dict, Any, Optional, List
try:
    from fastapi import APIRouter, Depends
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
        def dict(self):
            return self.__dict__

from ...core.config import settings
from ...core.db import connect, connect_write_tx, lock_row_clause
from ...core.auth import (
    HTTPException,
    get_current_user,
    check_owner_or_admin,
    check_operator_ownership,
    log_security_event_strict
)
from ...core.admin_permissions import assert_admin_actor_permission
from ...services.firestore_sync import firestore_sync

router = APIRouter(prefix="/bookings", tags=["Bookings & Transactions"])

class CreateBookingRequest(BaseModel):
    item_id: str
    item_title: str
    category: str # STAY, BUS, PACKAGE, ACTIVITY, MEMBERSHIP
    amount_paid_inr: int
    operator_id: str
    date: str
    checkout_date: Optional[str] = ""
    guest_name: str
    sub_item_id: Optional[str] = ""
    payment_mode: Optional[str] = "UNPAID"
    passenger_count: Optional[int] = 1
    passenger_phone: Optional[str] = ""
    notes: Optional[str] = ""
    quote_id: Optional[str] = ""

class CreateBookingQuoteRequest(BaseModel):
    item_id: str
    category: str
    date: str
    checkout_date: Optional[str] = ""
    sub_item_id: Optional[str] = ""
    passenger_count: Optional[int] = 1
    fare_inr: Optional[int] = 0


@router.post("/quote")
async def create_booking_quote(
    body: CreateBookingQuoteRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Create a short-lived, user-bound server-priced quote for stays and buses."""
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required")
    category = (body.category or "").strip().upper()
    pax = int(body.passenger_count or 1)
    if category not in ("STAY", "BUS") or pax < 1 or pax > 20:
        raise HTTPException(status_code=422, detail="A valid stay or bus quote and traveller count (1-20) are required")
    try:
        from datetime import date as date_type
        checkin = date_type.fromisoformat(body.date)
        if category == "STAY":
            checkout = date_type.fromisoformat(body.checkout_date or "")
            nights = (checkout - checkin).days
            if nights < 1 or nights > 60:
                raise ValueError("invalid stay duration")
        else:
            nights = 1
    except (TypeError, ValueError):
        raise HTTPException(status_code=422, detail="Invalid travel date or checkout date")

    with connect_write_tx() as c:
        if category == "STAY":
            row = c.execute(
                f"SELECT id, operator_id, price_per_night_inr, available_rooms, status, approval_status FROM stays WHERE id=?{lock_row_clause(c)}",
                (body.item_id,),
            ).fetchone()
            if not row or str(row["status"] or "").upper() != "PUBLISHED" or str(row["approval_status"] or "APPROVED").upper() != "APPROVED":
                raise HTTPException(status_code=404, detail="Stay not found or not bookable")
            if int(row["available_rooms"] or 0) < 1:
                raise HTTPException(status_code=409, detail="No rooms are currently available")
            operator_id = str(row["operator_id"] or "").strip()
            if not operator_id:
                raise HTTPException(status_code=409, detail="Stay operator assignment is unavailable; this stay cannot be quoted")
            amount = int(row["price_per_night_inr"] or 0) * nights
            if body.sub_item_id:
                raise HTTPException(status_code=422, detail="Room selection is not supported by the current stay inventory schema")
        else:
            row = c.execute(
                f"""SELECT s.id, s.operator_id, s.min_fare_inr, s.max_fare_inr,
                           s.live_available_seats, s.is_live_connected, s.is_active,
                           s.approval_status
                    FROM private_bus_schedules s
                    WHERE s.id=?{lock_row_clause(c)}""",
                (body.item_id,),
            ).fetchone()
            if not row or not bool(row["is_active"]) or str(row["approval_status"] or "APPROVED").upper() != "APPROVED":
                raise HTTPException(status_code=404, detail="Bus schedule not found or not bookable")
            if not bool(row["is_live_connected"]) or row["live_available_seats"] is None:
                raise HTTPException(status_code=409, detail="Live bus inventory is unavailable; an estimated seat count cannot be quoted")
            if int(row["live_available_seats"]) < pax:
                raise HTTPException(status_code=409, detail="Not enough live seats remain")
            fare = int(body.fare_inr or 0)
            if fare <= 0 or fare < int(row["min_fare_inr"] or 0) or fare > int(row["max_fare_inr"] or 0):
                raise HTTPException(status_code=422, detail="Select a fare within the operator's published fare range")
            operator_id = str(row["operator_id"] or "").strip()
            if not operator_id:
                raise HTTPException(status_code=409, detail="Bus operator assignment is unavailable; this schedule cannot be quoted")
            amount = fare * pax

        if amount <= 0:
            raise HTTPException(status_code=422, detail="The authoritative item price is invalid")
        quote_id = f"QTE_{uuid.uuid4().hex}"
        now = time.time()
        expires_at = now + 600
        c.execute(
            """INSERT INTO booking_quotes
               (id, user_id, category, item_id, sub_item_id, travel_date, checkout_date,
                passenger_count, amount_inr, operator_id, expires_at, consumed_at, created_at)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?)""",
            (quote_id, user_id, category, body.item_id, body.sub_item_id or "",
             body.date, body.checkout_date or "", pax, amount, operator_id, expires_at, now),
        )
    return {
        "status": "SUCCESS", "quote_id": quote_id, "category": category,
        "item_id": body.item_id, "amount_inr": amount, "passenger_count": pax,
        "expires_at": expires_at, "valid_for_seconds": 600,
        "message": "Price and inventory checked by the server. Booking must be created before this quote expires.",
    }


class UpdateStatusRequest(BaseModel):
    status: str # REQUESTED, PENDING_OPERATOR_CONFIRMATION, ACCEPTED, PAYMENT_PENDING, PAID, CONFIRMED, REJECTED, CANCELLED, REFUND_PENDING, REFUNDED
    reason: Optional[str] = ""

VALID_STATUSES = {
    "REQUESTED",
    "PENDING_OPERATOR_CONFIRMATION",
    "ACCEPTED",
    "PAYMENT_PENDING",
    "PAID",
    "CONFIRMED",
    "REJECTED",
    "CANCELLED",
    "REFUND_PENDING",
    "REFUNDED"
}

def seed_default_bookings():
    if settings.ENVIRONMENT == "production" or "production" in settings.DATABASE_PATH:
        # In production, launch with exactly zero customer bookings
        return
    with connect() as c:
        count = c.execute("SELECT COUNT(*) n FROM bookings").fetchone()["n"]
        if count == 0:
            defaults = [
                ("RIQ245678", "user_akash", "op_beachhouse", "stay_beachhouse", "Goa - Hotel Booking", "STAY", 4996, "CONFIRMED", "2026-11-28", "REF-HTL-245", "Akash Wanve", "room_deluxe", "UPI"),
                ("RIQ245621", "user_akash", "op_vrl", "b1", "Pune -> Goa (Bus)", "BUS", 1250, "CONFIRMED", "2026-11-27", "REF-BUS-901", "Akash Wanve", "L1", "UPI"),
                ("RIQ345600", "user_akash", "op_konkan", "pkg_konkan", "Konkan Package", "PACKAGE", 31960, "PENDING_OPERATOR_CONFIRMATION", "2026-12-05", "REF-PKG-442", "Akash Wanve", "", "UNPAID"),
            ]
            for b in defaults:
                c.execute("""
                INSERT OR REPLACE INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, sub_item_id, payment_mode, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, (*b, time.time()))

try:
    seed_default_bookings()
except Exception:
    pass


# States which represent an unpaid, time-limited package seat hold.
EXPIRABLE_PACKAGE_BOOKING_STATES = (
    "REQUESTED",
    "PENDING_OPERATOR_CONFIRMATION",
    "ACCEPTED",
    "PAYMENT_PENDING",
    "PENDING_PAYMENT",
    "PAYMENT_FAILED",
    "PAYMENT_REJECTED",
    "AWAITING_UPI_VERIFICATION",
)

def validate_package_booking_window(
    start_value: str,
    end_value: str,
    duration_nights: int,
    booking_deadline_days: int,
    window: Dict[str, Any],
    today: Optional[date_type] = None,
):
    """Validate a customer-selected package range against admin window and trip rules."""
    try:
        trip_start = date_type.fromisoformat(str(start_value or "").strip())
        trip_end = date_type.fromisoformat(str(end_value or "").strip())
        window_start = date_type.fromisoformat(str(window.get("window_start_date") or ""))
        window_end = date_type.fromisoformat(str(window.get("window_end_date") or ""))
    except (TypeError, ValueError):
        raise HTTPException(status_code=422, detail="Choose valid package dates and a valid published booking window.")
    current_date = today or date_type.today()
    if trip_end <= trip_start:
        raise HTTPException(status_code=422, detail="Package end date must be after the start date.")
    if (trip_end - trip_start).days > max(0, int(duration_nights or 0)):
        raise HTTPException(status_code=422, detail="Selected date range cannot exceed this package's published night duration.")
    if trip_start < current_date:
        raise HTTPException(status_code=422, detail="Package travel dates cannot be in the past.")
    if (trip_start - current_date).days < max(0, int(booking_deadline_days or 0)):
        raise HTTPException(status_code=409, detail="The selected package start date is inside the booking deadline.")
    if trip_start < window_start or trip_end > window_end:
        raise HTTPException(status_code=409, detail="Selected dates must remain inside the package's published travel window.")
    return trip_start, trip_end


def _release_package_departure_inventory(c, booking: Dict[str, Any]) -> int:
    """Restore seats once, capped at departure capacity; caller must hold booking lock."""
    if str(booking.get("category") or "").upper() != "PACKAGE":
        return 0
    pax = max(1, int(booking.get("passenger_count") or 1))
    checkout_date = str(booking.get("checkout_date") or "").strip()
    if checkout_date:
        result = c.execute(
            "UPDATE package_booking_windows SET available_slots=CASE WHEN available_slots+?>total_capacity THEN total_capacity ELSE available_slots+? END WHERE package_id=? AND window_start_date<=? AND window_end_date>=?",
            (pax, pax, booking.get("item_id") or "", booking.get("date") or "", checkout_date),
        )
        return int(result.rowcount or 0)
    result = c.execute(
        """
        UPDATE package_departures
        SET available_slots = CASE
            WHEN available_slots + ? > total_capacity THEN total_capacity
            ELSE available_slots + ?
        END
        WHERE package_id=? AND departure_date=?
        """,
        (pax, pax, booking.get("item_id") or "", booking.get("date") or ""),
    )
    return int(result.rowcount or 0)


def _release_non_package_inventory(c, booking: Dict[str, Any]) -> int:
    """Restore stay rooms, activity slots or bus seats once when a booking is cancelled/rejected."""
    category = str(booking.get("category") or "").upper()
    pax = max(1, int(booking.get("passenger_count") or 1))
    if category == "ACTIVITY":
        result = c.execute(
            "UPDATE activities SET available_slots=COALESCE(available_slots, 0)+?, updated_at=? WHERE id=?",
            (pax, time.time(), booking.get("item_id") or ""),
        )
        return int(result.rowcount or 0)
    if category == "STAY":
        result = c.execute(
            "UPDATE stays SET available_rooms=available_rooms+1, updated_at=? WHERE id=?",
            (time.time(), booking.get("item_id") or ""),
        )
        return int(result.rowcount or 0)
    if category == "BUS":
        result = c.execute(
            """UPDATE private_bus_schedules
               SET live_available_seats=live_available_seats+?
               WHERE id=? AND live_available_seats IS NOT NULL AND is_live_connected=1""",
            (pax, booking.get("item_id") or ""),
        )
        return int(result.rowcount or 0)
    return 0


def expire_stale_package_reservations_once(now: Optional[float] = None, *, booking_id: Optional[str] = None) -> Dict[str, int]:
    """Cancel expired unpaid package and activity holds and restore inventory atomically."""
    current_time = float(now if now is not None else time.time())
    placeholders = ",".join("?" for _ in EXPIRABLE_PACKAGE_BOOKING_STATES)
    expired_count = 0
    released_count = 0
    with connect_write_tx() as c:
        rows = c.execute(
            f"""
            SELECT * FROM bookings
            WHERE UPPER(COALESCE(category, '')) IN ('PACKAGE', 'ACTIVITY')
              AND reservation_expires_at IS NOT NULL
              AND reservation_expires_at <= ?
              AND UPPER(COALESCE(status, '')) IN ({placeholders})
              {"AND id=?" if booking_id else ""}
            """,
            (current_time, *EXPIRABLE_PACKAGE_BOOKING_STATES, *((booking_id,) if booking_id else ())),
        ).fetchall()
        for row in rows:
            booking = dict(row)
            locked = c.execute(
                f"SELECT * FROM bookings WHERE id=?{lock_row_clause(c)}",
                (booking["id"],),
            ).fetchone()
            if not locked:
                continue
            current = dict(locked)
            if str(current.get("status") or "").upper() not in EXPIRABLE_PACKAGE_BOOKING_STATES:
                continue
            if current.get("reservation_expires_at") is None or float(current["reservation_expires_at"]) > current_time:
                continue
            changed = c.execute(
                """
                UPDATE bookings SET status='CANCELLED', updated_at=?
                WHERE id=? AND status=? AND reservation_expires_at<=?
                """,
                (current_time, current["id"], current["status"], current_time),
            )
            if changed.rowcount == 1:
                if str(current.get("category") or "").upper() == "PACKAGE":
                    released_count += _release_package_departure_inventory(c, current)
                else:
                    released_count += _release_non_package_inventory(c, current)
                expired_count += 1
    return {"expired_bookings": expired_count, "inventory_rows_restored": released_count}

@router.get("")
async def list_bookings(
    category: Optional[str] = None,
    limit: int = 100,
    offset: int = 0,
    current_user: Dict[str, Any] = Depends(get_current_user)
):
    role = current_user.get("role")
    user_id = current_user.get("user_id")
    operator_id = current_user.get("operator_id")
    if role in ("ADMIN", "SUPERADMIN"):
        assert_admin_actor_permission(current_user, "bookings.read")
    safe_limit = max(1, min(limit, 250))
    safe_offset = max(0, offset)

    with connect() as c:
        if role in ("ADMIN", "SUPERADMIN"):
            if category and category != "All":
                rows = c.execute(
                    "SELECT * FROM bookings WHERE category=? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                    (category.upper(), safe_limit, safe_offset),
                ).fetchall()
            else:
                rows = c.execute(
                    "SELECT * FROM bookings ORDER BY created_at DESC LIMIT ? OFFSET ?",
                    (safe_limit, safe_offset),
                ).fetchall()
        elif role == "OPERATOR":
            if category and category != "All":
                rows = c.execute(
                    "SELECT * FROM bookings WHERE operator_id=? AND category=? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                    (operator_id, category.upper(), safe_limit, safe_offset),
                ).fetchall()
            else:
                rows = c.execute(
                    "SELECT * FROM bookings WHERE operator_id=? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                    (operator_id, safe_limit, safe_offset),
                ).fetchall()
        else:
            if category and category != "All":
                rows = c.execute(
                    "SELECT * FROM bookings WHERE user_id=? AND category=? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                    (user_id, category.upper(), safe_limit, safe_offset),
                ).fetchall()
            else:
                rows = c.execute(
                    "SELECT * FROM bookings WHERE user_id=? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                    (user_id, safe_limit, safe_offset),
                ).fetchall()

    return [dict(r) for r in rows]

@router.post("")
async def create_booking(
    body: CreateBookingRequest,
    current_user: Dict[str, Any] = Depends(get_current_user)
):
    user_id = current_user.get("user_id")
    if not user_id:
        raise HTTPException(status_code=401, detail="Authentication required to create a booking")

    from ...core.config import normalize_environment
    if normalize_environment(settings.ENVIRONMENT) == "demo" or str(user_id).lower() in ("demo_explorer", "demo_customer_999") or str(current_user.get("role", "")).upper() == "DEMO_EXPLORER":
        raise HTTPException(status_code=403, detail="Demo accounts and Demo runtime cannot persist real bookings")
    if (body.item_id or "").strip().upper().startswith("DEMO-"):
        raise HTTPException(status_code=400, detail="Simulated Demo items cannot be booked as real orders")

    cat_upper = (body.category or "").strip().upper()
    if cat_upper not in ("STAY", "BUS", "PACKAGE", "ACTIVITY", "MEMBERSHIP"):
        raise HTTPException(status_code=422, detail="Unsupported booking category.")
    if body.passenger_count is None or body.passenger_count < 1:
        raise HTTPException(status_code=422, detail="At least one traveller is required.")
    pax = body.passenger_count
    server_amount_inr = int(body.amount_paid_inr or 0)

    quote = None
    if cat_upper in ("STAY", "BUS"):
        if not body.quote_id:
            raise HTTPException(status_code=422, detail="A valid server-generated booking quote is required for stays and buses")
        with connect() as c:
            quote_row = c.execute(
                "SELECT * FROM booking_quotes WHERE id=? AND user_id=?",
                (body.quote_id, user_id),
            ).fetchone()
        if not quote_row:
            raise HTTPException(status_code=404, detail="Booking quote not found for this account")
        quote = dict(quote_row)
        if quote.get("consumed_at") is not None or float(quote.get("expires_at") or 0) <= time.time():
            raise HTTPException(status_code=409, detail="Booking quote has expired or has already been used")
        if (quote.get("category") != cat_upper or quote.get("item_id") != body.item_id
            or quote.get("travel_date") != body.date
            or int(quote.get("passenger_count") or 0) != pax
            or (quote.get("sub_item_id") or "") != (body.sub_item_id or "")):
            raise HTTPException(status_code=409, detail="Booking details do not match the server-generated quote")
        server_amount_inr = int(quote["amount_inr"])

    # Authoritative price, duplicate check, and package departure inventory reservation.
    # The write transaction serializes competing reservations; PostgreSQL locks the
    # departure row and SQLite uses BEGIN IMMEDIATE in connect_write_tx().
    # Flush rejection audits after rollback so the audit writer never competes
    # for the reservation transaction's database write lock.
    from contextlib import ExitStack
    with ExitStack() as stack, connect_write_tx() as c:
        def audit_rejection(*args, **kwargs):
            stack.callback(log_security_event_strict, *args, **kwargs)

        if cat_upper == "MEMBERSHIP":
            plan = c.execute(
                f"SELECT plan_id, price_inr, is_active FROM membership_plans WHERE plan_id=? AND catalog_version>=2{lock_row_clause(c)}",
                (body.item_id,),
            ).fetchone()
            if plan:
                if not bool(plan["is_active"]):
                    raise HTTPException(status_code=404, detail="Membership plan not found or inactive.")
                server_amount_inr = int(plan["price_inr"] or 0)
            else:
                # Use the versioned default catalogue until an admin saves a database override.
                from .payments import MEMBERSHIP_PLANS as DEFAULT_MEMBERSHIP_PLANS
                fallback_plan = DEFAULT_MEMBERSHIP_PLANS.get(str(body.item_id or "").strip())
                if not fallback_plan:
                    raise HTTPException(status_code=404, detail="Membership plan not found or inactive.")
                server_amount_inr = int(fallback_plan["price_inr"])
            booking_operator_id = "platform_roamingiq"
            if body.item_id == "plan_daily":
                destination = c.execute(
                    "SELECT id, name FROM destinations WHERE id=? AND is_published=1 AND UPPER(status)='PUBLISHED'",
                    (str(body.sub_item_id or "").strip(),),
                ).fetchone()
                if not destination:
                    raise HTTPException(status_code=422, detail="Select one published destination for the daily pass.")
                body.sub_item_id = str(destination["id"])
                body.item_title = "Destination Pass - " + str(destination["name"])
            else:
                body.sub_item_id = ""
        elif cat_upper == "PACKAGE":
            pkg = c.execute(
                f"SELECT id, title, price_inr, discounted_price_inr, operator_id, operator_name, status, min_group_size, max_group_size, duration_nights, booking_deadline_days FROM packages WHERE id=?{lock_row_clause(c)}",
                (body.item_id,),
            ).fetchone()
            if not pkg or str(pkg["status"] or "").upper() != "PUBLISHED":
                raise HTTPException(status_code=404, detail="Package not found or no longer bookable.")
            body.item_title = pkg["title"]
            # Fixed group departures pool seats across individual reservations.
            if body.checkout_date and pax < max(1, int(pkg["min_group_size"] or 1)):
                raise HTTPException(status_code=422, detail="Below package minimum group size.")
            maximum_group = max(1, int(pkg["max_group_size"] or 20))
            if pax > maximum_group:
                raise HTTPException(status_code=422, detail=f"This package allows at most {maximum_group} travellers per booking.")

            # Packages created by the admin as "RoamingIQ Official" are
            # platform-owned inventory. All other packages must have an explicit
            # persisted operator owner before a customer can reserve a departure.
            booking_operator_id = str(pkg["operator_id"] or "").strip()
            if not booking_operator_id and str(pkg["operator_name"] or "").strip().casefold() == "roamingiq official":
                booking_operator_id = "platform_roamingiq"
            if not booking_operator_id:
                audit_rejection(
                    "BOOKING_OWNER_UNRESOLVED",
                    user_id,
                    current_user.get("role", "CUSTOMER"),
                    "REJECTED",
                    f"Package {body.item_id} has no assigned operator owner",
                    target_resource_id=body.item_id,
                )
                raise HTTPException(status_code=409, detail="This package is not assigned to an operator and cannot be booked.")
            requested_operator_id = str(body.operator_id or "").strip()
            if requested_operator_id and requested_operator_id != booking_operator_id:
                audit_rejection(
                    "BOOKING_OPERATOR_MISMATCH",
                    user_id,
                    current_user.get("role", "CUSTOMER"),
                    "REJECTED",
                    f"Client operator_id did not match package owner for item {body.item_id}",
                    target_resource_id=body.item_id,
                )
                raise HTTPException(status_code=409, detail="Booking operator does not match the selected package.")

            # A curated package is sold as one product. Supplier service
            # assignments are optional fulfilment metadata and must not gate
            # customer booking. Payment remains unpaid unless a separate,
            # verified payment flow is explicitly enabled.
            if str(body.payment_mode or "UNPAID").upper() not in (
                "UNPAID", "ASSISTED_OPERATOR_CONFIRMATION", "ADMIN_ASSISTED"
            ):
                raise HTTPException(status_code=409, detail="Online payment is not enabled for package checkout. Submit an unpaid booking request instead.")

            unit_price = pkg["discounted_price_inr"] if (pkg["discounted_price_inr"] or 0) > 0 else pkg["price_inr"]
            server_amount_inr = int(unit_price or 0) * pax
            if server_amount_inr <= 0:
                raise HTTPException(status_code=422, detail="Package price must be greater than zero.")
            if body.checkout_date:
                window = c.execute(
                    f"SELECT id, window_start_date, window_end_date, available_slots, total_capacity, status FROM package_booking_windows WHERE package_id=?{lock_row_clause(c)}",
                    (body.item_id,),
                ).fetchone()
                if not window or str(window["status"] or "").upper() != "AVAILABLE":
                    raise HTTPException(status_code=409, detail="Flexible date booking is not enabled for this package.")
                arrival, departure_date = validate_package_booking_window(
                    body.date, body.checkout_date, pkg["duration_nights"],
                    pkg["booking_deadline_days"], dict(window),
                )
                nights = (departure_date - arrival).days
                duration = int(pkg["duration_nights"])
                # Round each traveller's prorated price once, to the nearest rupee.
                server_amount_inr = ((int(unit_price) * nights + duration // 2) // duration) * pax
                reserved = c.execute(
                    "UPDATE package_booking_windows SET available_slots=available_slots-? WHERE id=? AND status='AVAILABLE' AND available_slots>=?",
                    (pax, window["id"], pax),
                )
                if reserved.rowcount != 1:
                    raise HTTPException(status_code=409, detail="Not enough package places remain in this travel window.")
            else:
                departure = c.execute(
                    f"SELECT id, available_slots, status FROM package_departures WHERE package_id=? AND departure_date=?{lock_row_clause(c)}",
                    (body.item_id, body.date),
                ).fetchone()
                if not departure or str(departure["status"] or "").upper() != "AVAILABLE":
                    raise HTTPException(status_code=409, detail="Selected package departure is unavailable.")
                reserved = c.execute(
                    "UPDATE package_departures SET available_slots = available_slots - ? WHERE id = ? AND status = 'AVAILABLE' AND available_slots >= ?",
                    (pax, departure["id"], pax),
                )
                if reserved.rowcount != 1:
                    raise HTTPException(status_code=409, detail="Not enough seats remain for this departure. Please choose another date or reduce the traveller count.")
        elif cat_upper == "ACTIVITY" and body.item_id:
            act = c.execute(
                f"SELECT title, price_inr, discounted_price_inr, operator_id, status, available_slots, schedules_json, availability_type FROM activities WHERE id=?{lock_row_clause(c)}",
                (body.item_id,),
            ).fetchone()
            if not act or str(act["status"] or "").upper() != "PUBLISHED":
                raise HTTPException(status_code=404, detail="Activity not found or no longer bookable.")
            try:
                requested_activity_date = date_type.fromisoformat(str(body.date or "").strip())
                activity_schedules = json.loads(act["schedules_json"] or "[]")
            except (TypeError, ValueError):
                raise HTTPException(status_code=422, detail="Choose a valid published activity date.")
            from .activities import valid_session
            body.item_title = act["title"]
            if act["availability_type"] == "ENQUIRY_ONLY":
                raise HTTPException(status_code=409, detail="This experience accepts enquiries only.")
            session = (body.sub_item_id or body.date).strip()
            published = {str(s).strip() for s in activity_schedules} if isinstance(activity_schedules, list) else set()
            if session not in published or session[:10] != requested_activity_date.isoformat() or not valid_session(session):
                raise HTTPException(status_code=409, detail="Choose an available published activity date and session.")
            body.sub_item_id = session
            available_slots = max(0, int(act["available_slots"] or 0))
            if available_slots < pax:
                raise HTTPException(status_code=409, detail="Not enough activity places remain. Please reduce the traveller count or request another date.")
            reserved = c.execute(
                "UPDATE activities SET available_slots=available_slots-?, updated_at=? WHERE id=? AND available_slots>=?",
                (pax, time.time(), body.item_id, pax),
            )
            if reserved.rowcount != 1:
                raise HTTPException(status_code=409, detail="Activity availability changed. Please refresh and try again.")
            unit_price = act["discounted_price_inr"] if (act["discounted_price_inr"] or 0) > 0 else act["price_inr"]
            server_amount_inr = int(unit_price or 0) * pax

            # Activity ownership is authoritative inventory data; never accept
            # a client-supplied operator assignment as the booking owner.
            booking_operator_id = str(act["operator_id"] or "").strip()
            if not booking_operator_id:
                audit_rejection(
                    "BOOKING_UNASSIGNED_INVENTORY_REJECTED",
                    user_id,
                    current_user.get("role", "CUSTOMER"),
                    "REJECTED",
                    f"Activity {body.item_id} has no assigned operator",
                    target_resource_id=body.item_id,
                )
                raise HTTPException(
                    status_code=409,
                    detail="This activity is not assigned to an operator and cannot be booked.",
                )

            requested_operator_id = str(body.operator_id or "").strip()
            if requested_operator_id and requested_operator_id != booking_operator_id:
                audit_rejection(
                    "BOOKING_OPERATOR_MISMATCH",
                    user_id,
                    current_user.get("role", "CUSTOMER"),
                    "REJECTED",
                    f"Client operator_id did not match activity owner for item {body.item_id}",
                    target_resource_id=body.item_id,
                )
                raise HTTPException(
                    status_code=409,
                    detail="Booking operator does not match the selected activity.",
                )
        elif cat_upper in ("STAY", "BUS"):
            # Recheck inventory under the same transaction that consumes the quote.
            if cat_upper == "STAY":
                stay = c.execute(
                    f"SELECT available_rooms, status, approval_status FROM stays WHERE id=?{lock_row_clause(c)}",
                    (body.item_id,),
                ).fetchone()
                if not stay or str(stay["status"] or "").upper() != "PUBLISHED" or str(stay["approval_status"] or "APPROVED").upper() != "APPROVED" or int(stay["available_rooms"] or 0) < 1:
                    raise HTTPException(status_code=409, detail="Stay inventory is no longer available")
                room_update = c.execute("UPDATE stays SET available_rooms=available_rooms-1, updated_at=? WHERE id=? AND available_rooms>=1", (time.time(), body.item_id))
                if room_update.rowcount != 1:
                    raise HTTPException(status_code=409, detail="Stay room was just booked by another customer")
            else:
                bus = c.execute(
                    f"SELECT live_available_seats, is_live_connected, is_active, approval_status FROM private_bus_schedules WHERE id=?{lock_row_clause(c)}",
                    (body.item_id,),
                ).fetchone()
                if not bus or not bool(bus["is_active"]) or not bool(bus["is_live_connected"]) or bus["live_available_seats"] is None or int(bus["live_available_seats"]) < pax or str(bus["approval_status"] or "APPROVED").upper() != "APPROVED":
                    raise HTTPException(status_code=409, detail="Live bus inventory is no longer available")
                seat_update = c.execute("UPDATE private_bus_schedules SET live_available_seats=live_available_seats-? WHERE id=? AND live_available_seats>=?", (pax, body.item_id, pax))
                if seat_update.rowcount != 1:
                    raise HTTPException(status_code=409, detail="Bus seats were just booked by another customer")
            booking_operator_id = quote["operator_id"]
            consumed = c.execute(
                "UPDATE booking_quotes SET consumed_at=? WHERE id=? AND user_id=? AND consumed_at IS NULL AND expires_at>?",
                (time.time(), body.quote_id, user_id, time.time()),
            )
            if consumed.rowcount != 1:
                raise HTTPException(status_code=409, detail="Booking quote has expired or has already been used")
        else:
            raise HTTPException(status_code=422, detail="Unsupported booking category.")

        if server_amount_inr <= 0:
            raise HTTPException(status_code=422, detail="Booking amount must be greater than zero")

        if cat_upper == "PACKAGE":
            duplicate = c.execute("""
                SELECT 1 FROM bookings WHERE user_id=? AND item_id=? AND category='PACKAGE'
                AND date=? AND COALESCE(checkout_date,'')=? AND status NOT IN ('CANCELLED','REJECTED','REFUNDED')
            """, (user_id,body.item_id,body.date,body.checkout_date or "")).fetchone()
            if duplicate:
                raise HTTPException(status_code=409, detail="You already have this trip in My bookings.")
        elif body.sub_item_id:
            duplicate = c.execute("""
            SELECT id FROM bookings
            WHERE user_id=? AND item_id=? AND sub_item_id=? AND date=? AND status NOT IN ('CANCELLED', 'REJECTED', 'REFUNDED')
            """, (user_id, body.item_id, body.sub_item_id, body.date)).fetchone()
            if duplicate:
                audit_rejection("BOOKING_DUPLICATE_REJECTED", user_id, current_user.get("role", "CUSTOMER"), "REJECTED", f"Duplicate booking prevented for seat/room {body.sub_item_id}")
                raise HTTPException(status_code=409, detail="A booking for this item and date already exists for your account.")

        booking_id = "RIQ" + uuid.uuid4().hex[:20]
        ref_no = f"REF-{cat_upper[:3]}-{uuid.uuid4().hex[:6].upper()}"
        initial_status = "PENDING_OPERATOR_CONFIRMATION" if body.payment_mode == "ASSISTED_OPERATOR_CONFIRMATION" else "REQUESTED"
        now = time.time()
        res_expires_at = now + 1800

        c.execute("""
        INSERT INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, sub_item_id, payment_mode, passenger_count, passenger_phone, notes, reservation_expires_at, created_at, checkout_date)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, (
            booking_id, user_id, booking_operator_id, body.item_id, body.item_title,
            cat_upper, server_amount_inr, initial_status, body.date, ref_no,
            body.guest_name, body.sub_item_id, body.payment_mode, pax,
            body.passenger_phone or "", body.notes or "", res_expires_at, now,
            (body.checkout_date or "") if cat_upper == "PACKAGE" else (quote.get("checkout_date", "") if quote else "")
        ))

    log_security_event_strict("BOOKING_CREATED", user_id, current_user.get("role", "CUSTOMER"), "SUCCESS", f"Booking {booking_id} created for {body.item_title}", target_resource_id=booking_id)

    # The primary booking transaction has already committed. Firestore is a
    # secondary sync target and must never turn a successfully-created booking
    # into an HTTP 500 response (which could cause duplicate customer retries).
    if firestore_sync.enabled:
        try:
            await firestore_sync.sync_booking({
                "id": booking_id,
                "user_id": user_id,
                "item_title": body.item_title,
                "category": cat_upper,
                "amount_paid_inr": server_amount_inr,
                "status": initial_status,
                "date": body.date,
                "reference_number": ref_no,
                "operator_id": booking_operator_id
            })
        except Exception:
            import logging
            logging.getLogger(__name__).exception(
                "Booking %s was committed but secondary Firestore sync failed",
                booking_id
            )

    return {
        "status": "SUCCESS",
        "booking_id": booking_id,
        "reference_number": ref_no,
        "booking_status": initial_status,
        "amount_paid_inr": server_amount_inr,
        "message": "Booking request successfully recorded."
    }

@router.get("/{booking_id}")
async def get_booking_details(
    booking_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user)
):
    with connect() as c:
        row = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()

    if not row:
        raise HTTPException(status_code=404, detail="Booking record not found")

    b = dict(row)
    role = current_user.get("role")
    user_id = current_user.get("user_id")
    operator_id = current_user.get("operator_id")

    # Strict Data Isolation:
    # 1. Admin can view
    # 2. Customer can ONLY view their own booking
    # 3. Operator can ONLY view bookings assigned to their operator_id
    if role in ("ADMIN", "SUPERADMIN"):
        pass
    elif role == "OPERATOR":
        if b["operator_id"] != operator_id:
            log_security_event_strict("BOOKING_ACCESS_DENIED", user_id, "OPERATOR", "FORBIDDEN", f"Operator '{operator_id}' attempted to access booking '{booking_id}' belonging to operator '{b['operator_id']}'", target_resource_id=booking_id)
            raise HTTPException(status_code=403, detail="Access denied: You are not authorized to view this booking")
    else:
        if b["user_id"] != user_id:
            log_security_event_strict("BOOKING_ACCESS_DENIED", user_id, "CUSTOMER", "FORBIDDEN", f"User '{user_id}' attempted to access booking '{booking_id}' belonging to user '{b['user_id']}'", target_resource_id=booking_id)
            raise HTTPException(status_code=403, detail="Access denied: You do not own this booking")

    return b

@router.post("/{booking_id}/status")
async def update_booking_status(
    booking_id: str,
    body: UpdateStatusRequest,
    current_user: Dict[str, Any] = Depends(get_current_user)
):
    target_status = body.status.upper()
    if target_status not in VALID_STATUSES:
        raise HTTPException(status_code=422, detail=f"Invalid booking status '{body.status}'")

    role = current_user.get("role")
    user_id = current_user.get("user_id")
    operator_id = current_user.get("operator_id")
    denied_audit = None

    # 0. No client or manual status endpoint call may mark a booking PAID directly.
    if target_status == "PAID":
        log_security_event_strict(
            "STATUS_UPDATE_DENIED",
            user_id,
            role or "UNKNOWN",
            "FORBIDDEN",
            f"Caller '{user_id}' ({role}) attempted to set booking '{booking_id}' to PAID via status endpoint",
            target_resource_id=booking_id,
        )
        raise HTTPException(
            status_code=403,
            detail="Clients cannot set booking status to PAID directly. Payment status is updated exclusively by authoritative payment reconciliation.",
        )

    with connect_write_tx() as c:
        row = c.execute(
            f"SELECT * FROM bookings WHERE id=?{lock_row_clause(c)}",
            (booking_id,),
        ).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Booking record not found")

        b = dict(row)
        current_status = str(b.get("status") or "").strip().upper()

        if role in ("ADMIN", "SUPERADMIN"):
            # Re-check the live database role and the individually granted booking permission.
            assert_admin_actor_permission(current_user, "bookings.manage")
        elif role == "OPERATOR":
            # Operator can only transition bookings assigned to them
            if b["operator_id"] != operator_id:
                denied_audit = (
                    "STATUS_UPDATE_DENIED",
                    user_id,
                    "OPERATOR",
                    "FORBIDDEN",
                    f"Operator '{operator_id}' attempted status update on booking '{booking_id}' owned by '{b['operator_id']}'",
                    booking_id,
                )
            elif target_status not in ("ACCEPTED", "REJECTED", "CONFIRMED"):
                raise HTTPException(status_code=403, detail=f"Operators cannot set booking status to '{target_status}'")
            elif target_status == "CONFIRMED" and current_status in ("AWAITING_UPI_VERIFICATION", "PAYMENT_PENDING", "PAYMENT_FAILED", "PAYMENT_REJECTED"):
                raise HTTPException(status_code=403, detail="Operators cannot confirm a booking awaiting payment verification")
        else:
            # Customer can only cancel their own booking
            if b["user_id"] != user_id:
                denied_audit = (
                    "STATUS_UPDATE_DENIED",
                    user_id,
                    "CUSTOMER",
                    "FORBIDDEN",
                    f"User '{user_id}' attempted status update on booking '{booking_id}' owned by '{b['user_id']}'",
                    booking_id,
                )
            elif target_status not in ("CANCELLED", "REFUND_PENDING"):
                raise HTTPException(status_code=403, detail="Customers can only cancel bookings")

        if denied_audit is None:
            # P1-2 / P1-4: Prevent silent overwrite of settled or refunded bookings under concurrency.
            if current_status == "REFUNDED" and target_status != "REFUNDED":
                raise HTTPException(
                    status_code=409,
                    detail="Booking is already REFUNDED and cannot transition to another state.",
                )
            if target_status == "CANCELLED" and current_status in ("PAID", "CONFIRMED", "REFUND_PENDING", "REFUNDED"):
                raise HTTPException(
                    status_code=409,
                    detail=f"Booking is already {current_status} and cannot be cancelled directly. Please use the refund workflow.",
                )
            if target_status == "REJECTED" and current_status in ("PAID", "CONFIRMED", "REFUND_PENDING", "REFUNDED"):
                raise HTTPException(
                    status_code=409,
                    detail=f"Booking is already {current_status} and cannot be rejected. Use the refund workflow if a refund is required.",
                )

            c.execute("UPDATE bookings SET status=?, updated_at=? WHERE id=?", (target_status, time.time(), booking_id))
            if target_status in ("CANCELLED", "REJECTED") and current_status not in ("CANCELLED", "REJECTED"):
                _release_package_departure_inventory(c, b)
                _release_non_package_inventory(c, b)

    if denied_audit is not None:
        log_security_event_strict(
            denied_audit[0],
            denied_audit[1],
            denied_audit[2],
            denied_audit[3],
            denied_audit[4],
            target_resource_id=denied_audit[5],
        )
        detail = (
            "Access denied: Operator is not authorized to update this booking"
            if denied_audit[2] == "OPERATOR"
            else "Access denied: You do not own this booking"
        )
        raise HTTPException(status_code=403, detail=detail)

    log_security_event_strict("BOOKING_STATUS_UPDATED", user_id, role, "SUCCESS", f"Booking {booking_id} status changed from {b['status']} to {target_status}", target_resource_id=booking_id)
    
    if firestore_sync.enabled:
        await firestore_sync.sync_booking({
            "id": booking_id,
            "user_id": b["user_id"],
            "item_title": b["item_title"],
            "category": b["category"],
            "amount_paid_inr": b["amount_paid_inr"],
            "status": target_status,
            "date": b["date"],
            "reference_number": b["reference_number"],
            "operator_id": b["operator_id"]
        })

    return {
        "status": "SUCCESS",
        "booking_id": booking_id,
        "previous_status": b["status"],
        "new_status": target_status,
        "message": f"Booking status updated to {target_status}"
    }

class CancelBookingRequest(BaseModel):
    reason: Optional[str] = ""

@router.post("/{booking_id}/cancel")
async def cancel_booking(
    booking_id: str,
    body: Optional[CancelBookingRequest] = None,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    reason = body.reason if body and body.reason else "Cancelled by user"
    return await update_booking_status(
        booking_id=booking_id,
        body=UpdateStatusRequest(status="CANCELLED", reason=reason),
        current_user=current_user,
    )

@router.get("/{booking_id}/invoice")
async def get_booking_invoice(
    booking_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user)
):
    """
    Retrieves the authoritative backend invoice for a booking.
    Invoices are ONLY issued after payment/confirmation is verified on the backend.
    """
    with connect() as c:
        row = c.execute("SELECT * FROM bookings WHERE id=?", (booking_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Booking record not found")

        b = dict(row)
        role = current_user.get("role")
        user_id = current_user.get("user_id")
        operator_id = current_user.get("operator_id")

        if role in ("ADMIN", "SUPERADMIN"):
            pass
        elif role == "OPERATOR":
            if b["operator_id"] != operator_id:
                raise HTTPException(status_code=403, detail="Access denied: You are not authorized to view this invoice")
        else:
            if b["user_id"] != user_id:
                raise HTTPException(status_code=403, detail="Access denied: You do not own this booking")

        inv = c.execute("SELECT * FROM invoices WHERE booking_id=?", (booking_id,)).fetchone()
        def document(invoice):
            result = {"status": "SUCCESS", "invoice": dict(invoice)}
            if (b["category"] in ("PACKAGE", "ACTIVITY") and b["status"] in ("PAID", "CONFIRMED")
                    and b.get("reference_number")
                    and c.execute("""SELECT 1 FROM payment_orders WHERE booking_id=? AND user_id=?
                        AND ((?='RAZORPAY' AND gateway='RAZORPAY' AND payment_id=? AND status='CAPTURED')
                          OR (?='PAYPUR_UPI' AND gateway='PAYPUR' AND paypur_txn_id=? AND status='PAID'
                            AND EXISTS (SELECT 1 FROM paypur_transactions t
                              WHERE t.order_id=payment_orders.paypur_order_id AND t.txn_id=payment_orders.paypur_txn_id
                              AND t.booking_id=payment_orders.booking_id AND t.user_id=payment_orders.user_id
                              AND t.amount_inr=payment_orders.amount_inr AND t.currency='INR'
                              AND t.status='SUCCESS' AND t.verification_status='VERIFIED')))
                        AND verified_at IS NOT NULL AND currency='INR' AND amount_paise=?""",
                        (booking_id, b["user_id"], b.get("payment_mode"), b["reference_number"],
                         b.get("payment_mode"), b["reference_number"], int(b["amount_paid_inr"]) * 100)).fetchone()):
                result["ticket"] = {
                    "number": "RIQ-" + booking_id, "guest": b["guest_name"], "item": b["item_title"],
                    "start": (b.get("sub_item_id") or b["date"]) if b["category"] == "ACTIVITY" else b["date"], "end": b.get("checkout_date") or "",
                    "travellers": b["passenger_count"], "status": b["status"],
                }
            return result

        if inv:
            return document(inv)

        if b["status"] not in ("PAID", "CONFIRMED"):
            raise HTTPException(
                status_code=403,
                detail=f"Invoice unavailable while booking status is '{b['status']}'. Payment must be verified on the backend first."
            )

        total = int(b["amount_paid_inr"] or 0)
        base = int(round(total / 1.05))
        tax = total - base
        inv_id = f"inv_{uuid.uuid4().hex[:10]}"
        inv_number = f"RIQ-INV-{booking_id}"
        now = time.time()
        c.execute("""
            INSERT OR IGNORE INTO invoices (
                id, invoice_number, booking_id, user_id, customer_name, item_title,
                category, base_amount_inr, tax_amount_inr, fee_amount_inr, total_amount_inr,
                payment_status, issued_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 'PAID', ?)
        """, (
            inv_id, inv_number, booking_id, b["user_id"], b["guest_name"], b["item_title"],
            b["category"], base, tax, total, now
        ))
        inv = c.execute("SELECT * FROM invoices WHERE booking_id=?", (booking_id,)).fetchone()
        return document(inv)

