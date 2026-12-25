"""Admin APIs for RoamingIQ holiday package operations.

The companion additive migration must be applied before these routes are used.
Customer booking and payment remain disabled until explicit readiness checks pass.
"""
import json
import time
import uuid
from datetime import date
from typing import Any, Dict

from fastapi import APIRouter, Depends, HTTPException
from ...core.auth import log_security_event_strict
from ...core.admin_permissions import require_admin_permission
from ...core.db import connect, connect_write_tx
from ...core.config import settings

router = APIRouter(
    prefix="/admin/package-operations",
    tags=["Admin Holiday Package Operations"],
    dependencies=[Depends(require_admin_permission("catalog.manage"))],
)

SERVICE_TYPES = {"BUS", "TRAIN", "FLIGHT", "STAY", "LOCAL_TRANSPORT", "ACTIVITY", "EVENT"}
BOOKING_METHODS = {"DIRECT_API", "OPERATOR_PORTAL", "EXTERNAL_LINK", "ADMIN_ASSISTED", "CUSTOMER_SELF_BOOK"}
AVAILABILITY = {"UNVERIFIED", "AVAILABLE", "ON_HOLD", "SOLD_OUT", "CANCELLED"}
CONFIRMATION = {"PENDING", "REQUESTED", "CONFIRMED", "FAILED", "CANCELLED"}
CONFIG_METHODS = {"INSTANT", "ADMIN_CONFIRMED", "REQUEST_ONLY", "EXTERNAL_CHECKOUT"}
SERVICE_FIELDS = {
    "service_type", "operator_id", "supplier_name", "service_name", "booking_method",
    "booking_url", "service_date", "start_datetime", "end_datetime", "quantity",
    "unit_cost_inr", "customer_price_inr", "currency", "inventory_reference",
    "availability_status", "confirmation_status", "cancellation_terms", "evidence_url", "notes",
}


def _migration_error(exc: Exception) -> HTTPException:
    return HTTPException(
        status_code=503,
        detail="Holiday operations schema is not available. Apply migration "
               "20261214_package_operations.sql through the approved migration process.",
    )


def _valid_date(value: str, field: str) -> str:
    try:
        date.fromisoformat(value)
    except (TypeError, ValueError):
        raise HTTPException(status_code=422, detail=f"{field} must be YYYY-MM-DD")
    return value


def _service_payload(payload: Dict[str, Any], partial: bool = False) -> Dict[str, Any]:
    unknown = set(payload) - SERVICE_FIELDS
    if unknown:
        raise HTTPException(status_code=422, detail=f"Unsupported fields: {', '.join(sorted(unknown))}")
    data = dict(payload)
    if not partial and not data.get("service_type"):
        raise HTTPException(status_code=422, detail="service_type is required")
    if "service_type" in data:
        data["service_type"] = str(data["service_type"]).upper()
        if data["service_type"] not in SERVICE_TYPES:
            raise HTTPException(status_code=422, detail="Unsupported service_type")
    if "booking_method" in data:
        data["booking_method"] = str(data["booking_method"]).upper()
        if data["booking_method"] not in BOOKING_METHODS:
            raise HTTPException(status_code=422, detail="Unsupported booking_method")
    if "availability_status" in data:
        data["availability_status"] = str(data["availability_status"]).upper()
        if data["availability_status"] not in AVAILABILITY:
            raise HTTPException(status_code=422, detail="Unsupported availability_status")
    if "confirmation_status" in data:
        data["confirmation_status"] = str(data["confirmation_status"]).upper()
        if data["confirmation_status"] not in CONFIRMATION:
            raise HTTPException(status_code=422, detail="Unsupported confirmation_status")
    for key in ("quantity", "unit_cost_inr", "customer_price_inr"):
        if key in data:
            data[key] = int(data[key])
            if data[key] < (1 if key == "quantity" else 0):
                raise HTTPException(status_code=422, detail=f"{key} is outside the allowed range")
    if "service_date" in data and data["service_date"]:
        _valid_date(data["service_date"], "service_date")
    if data.get("confirmation_status") == "CONFIRMED" and not (str(data.get("inventory_reference") or "").strip() or str(data.get("evidence_url") or "").strip()):
        raise HTTPException(status_code=422, detail="A supplier inventory reference or evidence URL is required before confirming a service")
    return data


def _readiness(c, package_id: str, departure_date: str, minimum: int) -> Dict[str, Any]:
    rows = c.execute(
        """SELECT service_type, availability_status, confirmation_status
           FROM package_service_assignments
           WHERE package_id=? AND departure_date=?""",
        (package_id, departure_date),
    ).fetchall()
    confirmed = sum(
        1 for row in rows
        if row["availability_status"] == "AVAILABLE" and row["confirmation_status"] == "CONFIRMED"
    )
    return {
        "service_count": len(rows),
        "confirmed_service_count": confirmed,
        "minimum_confirmed_services": minimum,
        "ready": len(rows) > 0 and confirmed >= minimum and confirmed == len(rows),
    }


@router.get("/packages/{package_id}/services")
async def list_package_services(package_id: str, departure_date: str):
    _valid_date(departure_date, "departure_date")
    try:
        with connect() as c:
            package = c.execute("SELECT id FROM packages WHERE id=?", (package_id,)).fetchone()
            if not package:
                raise HTTPException(status_code=404, detail="Package not found")
            rows = c.execute(
                """SELECT * FROM package_service_assignments
                   WHERE package_id=? AND departure_date=? ORDER BY service_type, created_at""",
                (package_id, departure_date),
            ).fetchall()
        return {"package_id": package_id, "departure_date": departure_date, "services": [dict(r) for r in rows]}
    except HTTPException:
        raise
    except Exception as exc:
        raise _migration_error(exc) from exc


@router.post("/packages/{package_id}/services")
async def create_package_service(package_id: str, payload: Dict[str, Any], admin: Dict[str, Any] = Depends(require_admin_permission("catalog.manage"))):
    departure = _valid_date(str(payload.get("departure_date") or ""), "departure_date")
    service_fields = {key: value for key, value in payload.items() if key != "departure_date"}
    data = _service_payload(service_fields)
    now = time.time()
    service_id = f"svc_{uuid.uuid4().hex[:16]}"
    columns = ["id", "package_id", "departure_date"] + list(data)
    values = [service_id, package_id, departure] + list(data.values())
    placeholders = ",".join(["?"] * len(columns))
    try:
        with connect_write_tx() as c:
            if not c.execute("SELECT id FROM packages WHERE id=?", (package_id,)).fetchone():
                raise HTTPException(status_code=404, detail="Package not found")
            c.execute(
                f"INSERT INTO package_service_assignments ({','.join(columns)}, created_at, updated_at) "
                f"VALUES ({placeholders}, ?, ?)",
                tuple(values) + (now, now),
            )
            row = c.execute("SELECT * FROM package_service_assignments WHERE id=?", (service_id,)).fetchone()
        actor = admin.get("sub") or "admin"
        log_security_event_strict("PACKAGE_SERVICE_CREATED", actor, "ADMIN", "SUCCESS", f"Created {data['service_type']} assignment for {package_id}", target_resource_id=service_id)
        return {"status": "SUCCESS", "service": dict(row)}
    except HTTPException:
        raise
    except Exception as exc:
        raise _migration_error(exc) from exc


@router.patch("/services/{service_id}")
async def update_package_service(service_id: str, payload: Dict[str, Any], admin: Dict[str, Any] = Depends(require_admin_permission("catalog.manage"))):
    data = _service_payload(payload, partial=True)
    if not data:
        raise HTTPException(status_code=422, detail="At least one supported field is required")
    data["updated_at"] = time.time()
    assignments = ", ".join(f"{key}=?" for key in data)
    try:
        with connect_write_tx() as c:
            current = c.execute("SELECT * FROM package_service_assignments WHERE id=?", (service_id,)).fetchone()
            if not current:
                raise HTTPException(status_code=404, detail="Service assignment not found")
            c.execute(f"UPDATE package_service_assignments SET {assignments} WHERE id=?", tuple(data.values()) + (service_id,))
            row = c.execute("SELECT * FROM package_service_assignments WHERE id=?", (service_id,)).fetchone()
        actor = admin.get("sub") or "admin"
        log_security_event_strict("PACKAGE_SERVICE_UPDATED", actor, "ADMIN", "SUCCESS", f"Updated service assignment {service_id}", target_resource_id=service_id)
        return {"status": "SUCCESS", "service": dict(row)}
    except HTTPException:
        raise
    except Exception as exc:
        raise _migration_error(exc) from exc


@router.get("/packages/{package_id}/booking-config")
async def get_booking_config(package_id: str):
    try:
        with connect() as c:
            if not c.execute("SELECT id FROM packages WHERE id=?", (package_id,)).fetchone():
                raise HTTPException(status_code=404, detail="Package not found")
            row = c.execute("SELECT * FROM package_booking_configs WHERE package_id=?", (package_id,)).fetchone()
            return {"config": dict(row) if row else {
                "package_id": package_id, "booking_method": "ADMIN_CONFIRMED",
                "customer_booking_enabled": 0, "payment_enabled": 0,
                "minimum_confirmed_services": 1, "customer_terms": "",
            }}
    except HTTPException:
        raise
    except Exception as exc:
        raise _migration_error(exc) from exc


@router.put("/packages/{package_id}/booking-config")
async def update_booking_config(package_id: str, payload: Dict[str, Any], admin: Dict[str, Any] = Depends(require_admin_permission("catalog.manage"))):
    allowed = {"booking_method", "customer_booking_enabled", "payment_enabled", "minimum_confirmed_services", "customer_terms"}
    if set(payload) - allowed:
        raise HTTPException(status_code=422, detail="Unsupported booking configuration field")
    method = str(payload.get("booking_method", "ADMIN_CONFIRMED")).upper()
    if method not in CONFIG_METHODS:
        raise HTTPException(status_code=422, detail="Unsupported booking_method")
    minimum = int(payload.get("minimum_confirmed_services", 1))
    if minimum < 1:
        raise HTTPException(status_code=422, detail="minimum_confirmed_services must be at least 1")
    enable_booking = bool(payload.get("customer_booking_enabled", False))
    enable_payment = bool(payload.get("payment_enabled", False))
    if enable_payment and not enable_booking:
        raise HTTPException(status_code=422, detail="Payment cannot be enabled while customer booking is disabled")
    if enable_payment:
        # Package checkout requires an explicitly enabled PayPur gateway and
        # both merchant credentials present only in the backend environment.
        if not settings.PAYPUR_API_KEY or not settings.PAYPUR_SIGNING_SECRET:
            raise HTTPException(status_code=503, detail="PayPur server credentials are not configured; package payments remain disabled.")
        with connect() as gateway_conn:
            gateway_row = gateway_conn.execute(
                "SELECT paypur_enabled FROM payment_gateway_settings WHERE id='global_gateway_config'"
            ).fetchone()
        gateway_enabled = bool(gateway_row["paypur_enabled"]) if gateway_row else bool(settings.PAYPUR_ENABLED)
        if not gateway_enabled:
            raise HTTPException(status_code=503, detail="Enable and verify PayPur in Admin → Payments before enabling package payments.")
    now = time.time()
    actor = admin.get("sub") or "admin"
    try:
        with connect_write_tx() as c:
            if not c.execute("SELECT id FROM packages WHERE id=?", (package_id,)).fetchone():
                raise HTTPException(status_code=404, detail="Package not found")
            if enable_booking:
                departures = c.execute(
                    "SELECT DISTINCT departure_date FROM package_service_assignments WHERE package_id=?",
                    (package_id,),
                ).fetchall()
                if not departures:
                    raise HTTPException(status_code=409, detail="No service assignments exist; customer booking remains disabled")
                for dep in departures:
                    gate = _readiness(c, package_id, dep["departure_date"], minimum)
                    if not gate["ready"]:
                        raise HTTPException(status_code=409, detail=f"Departure {dep['departure_date']} is not ready: {gate}")
            c.execute(
                """INSERT INTO package_booking_configs
                   (package_id, booking_method, customer_booking_enabled, payment_enabled,
                    minimum_confirmed_services, customer_terms, updated_by, updated_at)
                   VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                   ON CONFLICT(package_id) DO UPDATE SET
                    booking_method=excluded.booking_method,
                    customer_booking_enabled=excluded.customer_booking_enabled,
                    payment_enabled=excluded.payment_enabled,
                    minimum_confirmed_services=excluded.minimum_confirmed_services,
                    customer_terms=excluded.customer_terms,
                    updated_by=excluded.updated_by, updated_at=excluded.updated_at""",
                (package_id, method, int(enable_booking), int(enable_payment), minimum,
                 str(payload.get("customer_terms") or ""), actor, now),
            )
            row = c.execute("SELECT * FROM package_booking_configs WHERE package_id=?", (package_id,)).fetchone()
            c.execute(
                """INSERT INTO package_booking_events
                   (id, package_id, departure_date, event_type, actor_id, details_json, created_at)
                   VALUES (?, ?, '', 'BOOKING_CONFIG_UPDATED', ?, ?, ?)""",
                (f"evt_{uuid.uuid4().hex[:16]}", package_id, actor, json.dumps(dict(row)), now),
            )
        log_security_event_strict("PACKAGE_BOOKING_CONFIG_UPDATED", actor, "ADMIN", "SUCCESS", f"Updated booking configuration for {package_id}", target_resource_id=package_id)
        return {"status": "SUCCESS", "config": dict(row)}
    except HTTPException:
        raise
    except Exception as exc:
        raise _migration_error(exc) from exc


@router.get("/packages/{package_id}/readiness")
async def get_package_readiness(package_id: str):
    try:
        with connect() as c:
            if not c.execute("SELECT id FROM packages WHERE id=?", (package_id,)).fetchone():
                raise HTTPException(status_code=404, detail="Package not found")
            config = c.execute("SELECT minimum_confirmed_services FROM package_booking_configs WHERE package_id=?", (package_id,)).fetchone()
            minimum = int(config["minimum_confirmed_services"]) if config else 1
            departures = c.execute(
                "SELECT DISTINCT departure_date FROM package_service_assignments WHERE package_id=? ORDER BY departure_date",
                (package_id,),
            ).fetchall()
            results = {d["departure_date"]: _readiness(c, package_id, d["departure_date"], minimum) for d in departures}
            cfg = c.execute("SELECT customer_booking_enabled, payment_enabled FROM package_booking_configs WHERE package_id=?", (package_id,)).fetchone()
        return {
            "package_id": package_id,
            "departures": results,
            "customer_booking_enabled": bool(cfg["customer_booking_enabled"]) if cfg else False,
            "payment_enabled": bool(cfg["payment_enabled"]) if cfg else False,
        }
    except HTTPException:
        raise
    except Exception as exc:
        raise _migration_error(exc) from exc


# Operator-facing service fulfilment API. The admin-only router above remains
# protected by catalog.manage permission; this separate router uses operator JWT claims.
from ...core.auth import require_operator_role

operator_router = APIRouter(
    prefix="/operators/me/package-services",
    tags=["Operator Package Fulfilment"],
)

@operator_router.get("")
async def list_operator_package_services(
    departure_date: str = "",
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    operator_id = str(current_user.get("operator_id") or "").strip()
    if not operator_id:
        raise HTTPException(status_code=403, detail="Operator identity is not assigned to this account")
    if departure_date:
        _valid_date(departure_date, "departure_date")
    try:
        with connect() as c:
            sql = """SELECT s.*, p.title AS package_title, p.destination AS package_destination
                     FROM package_service_assignments s
                     JOIN packages p ON p.id=s.package_id
                     WHERE s.operator_id=?"""
            params = [operator_id]
            if departure_date:
                sql += " AND s.departure_date=?"
                params.append(departure_date)
            sql += " ORDER BY s.departure_date ASC, s.package_id, s.service_type"
            rows = c.execute(sql, tuple(params)).fetchall()
        return {"services": [dict(row) for row in rows], "total": len(rows)}
    except Exception as exc:
        raise _migration_error(exc) from exc


@operator_router.patch("/{service_id}")
async def update_operator_package_service(
    service_id: str,
    payload: Dict[str, Any],
    current_user: Dict[str, Any] = Depends(require_operator_role),
):
    operator_id = str(current_user.get("operator_id") or "").strip()
    if not operator_id:
        raise HTTPException(status_code=403, detail="Operator identity is not assigned to this account")
    allowed = {
        "availability_status", "confirmation_status", "inventory_reference",
        "evidence_url", "notes", "service_date", "start_datetime", "end_datetime",
    }
    if not payload or set(payload) - allowed:
        raise HTTPException(status_code=422, detail="Only assigned service availability and fulfilment fields can be updated")
    data = _service_payload(payload, partial=True)
    if "confirmation_status" in data and data["confirmation_status"] == "CONFIRMED":
        reference = str(data.get("inventory_reference") or payload.get("inventory_reference") or "").strip()
        evidence = str(data.get("evidence_url") or payload.get("evidence_url") or "").strip()
        if not reference and not evidence:
            raise HTTPException(status_code=422, detail="Add a supplier reference or evidence URL before confirming this service")
    data["updated_at"] = time.time()
    assignments = ", ".join(f"{key}=?" for key in data)
    try:
        with connect_write_tx() as c:
            current = c.execute(
                "SELECT id FROM package_service_assignments WHERE id=? AND operator_id=?",
                (service_id, operator_id),
            ).fetchone()
            if not current:
                raise HTTPException(status_code=404, detail="Assigned package service not found")
            c.execute(
                f"UPDATE package_service_assignments SET {assignments} WHERE id=? AND operator_id=?",
                tuple(data.values()) + (service_id, operator_id),
            )
            row = c.execute(
                "SELECT * FROM package_service_assignments WHERE id=? AND operator_id=?",
                (service_id, operator_id),
            ).fetchone()
        log_security_event_strict("OPERATOR_PACKAGE_SERVICE_UPDATED", operator_id, "OPERATOR", "SUCCESS", f"Updated assigned package service {service_id}", target_resource_id=service_id)
        return {"status": "SUCCESS", "service": dict(row)}
    except HTTPException:
        raise
    except Exception as exc:
        raise _migration_error(exc) from exc
