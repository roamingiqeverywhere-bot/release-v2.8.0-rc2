"""Admin staff management and audited platform user activity endpoints."""
import re
import time
import uuid
from typing import Any, Dict
from fastapi import APIRouter, Depends, HTTPException
from pydantic import BaseModel, Field

from ...core.db import connect
from ...core.auth import require_admin_key, hash_password, log_security_event_strict
from ...core.admin_permissions import require_admin_permission
from ...core.admin_rbac import has_admin_permission

router = APIRouter(prefix="/admin/management", tags=["Admin User and Staff Management"])

class CreateAdminRequest(BaseModel):
    full_name: str = Field(..., min_length=2, max_length=120)
    email: str = Field(..., min_length=5, max_length=254)
    password: str = Field(..., min_length=10, max_length=256)

class StaffStatusRequest(BaseModel):
    status: str

class OperatorCreateRequest(BaseModel):
    business_name: str = Field(..., min_length=2, max_length=160)
    category: str = Field(..., min_length=2, max_length=80)
    contact_name: str = Field(..., min_length=2, max_length=120)
    contact_email: str = Field(..., min_length=5, max_length=254)
    password: str = Field(..., min_length=10, max_length=256)

class OperatorUpdateRequest(BaseModel):
    business_name: str = Field(..., min_length=2, max_length=160)
    category: str = Field(..., min_length=2, max_length=80)
    contact_name: str = Field(..., min_length=2, max_length=120)
    contact_email: str = Field(..., min_length=5, max_length=254)

def _staff_actor_id(actor: Dict[str, Any]) -> str:
    actor_id = actor.get("sub") or actor.get("user_id")
    if not actor_id:
        raise HTTPException(status_code=403, detail="An individually authenticated staff account is required")
    return str(actor_id)

def _require_operator_manager(actor: Dict[str, Any]) -> str:
    actor_id = _staff_actor_id(actor)
    with connect() as c:
        row = c.execute("SELECT role, status FROM users WHERE id=?", (actor_id,)).fetchone()
        if row is None or str(row["status"] or "").upper() != "ACTIVE":
            raise HTTPException(status_code=403, detail="Active staff account required")
        role = str(row["role"] or "").upper()
        if role == "SUPERADMIN":
            return actor_id
        if role != "ADMIN":
            raise HTTPException(status_code=403, detail="Administrator access required")
        grant = c.execute("""SELECT 1 FROM admin_permission_grants
            WHERE staff_user_id=? AND permission_key='operators.manage' AND is_active=1""", (actor_id,)).fetchone()
        if not grant and not has_admin_permission(role, "operators.manage"):
            raise HTTPException(status_code=403, detail="The operators.manage permission is required")
    return actor_id

@router.get("/staff", dependencies=[Depends(require_admin_permission("staff.accounts.read"))])
async def list_staff(actor: Dict[str, Any] = Depends(require_admin_key)):
    actor_role = str(actor.get("role") or "").upper()
    with connect() as c:
        if actor_role == "SUPERADMIN":
            rows = c.execute("""SELECT id, full_name, email, role, status, created_at
                FROM users WHERE UPPER(role) IN ('ADMIN','SUPERADMIN')
                ORDER BY created_at DESC""").fetchall()
        else:
            rows = c.execute("""SELECT id, full_name, email, role, status, created_at
                FROM users WHERE UPPER(role)='ADMIN'
                ORDER BY created_at DESC""").fetchall()
    return {"staff": [dict(r) for r in rows]}

@router.post("/staff", dependencies=[Depends(require_admin_permission("staff.accounts.manage"))])
async def create_admin(body: CreateAdminRequest, actor: Dict[str, Any] = Depends(require_admin_key)):
    email = body.email.strip().lower()
    if not re.match(r"^[^@\s]+@[^@\s]+\.[^@\s]+$", email):
        raise HTTPException(status_code=422, detail="Enter a valid email address")
    password_hash, salt = hash_password(body.password)
    user_id = "staff_" + uuid.uuid4().hex[:14]
    now = time.time()
    with connect() as c:
        if c.execute("SELECT 1 FROM users WHERE LOWER(email)=?", (email,)).fetchone():
            raise HTTPException(status_code=409, detail="An account with this email already exists")
        c.execute("""INSERT INTO users
            (id,email,password_hash,salt,full_name,phone,role,status,created_at)
            VALUES (?,?,?,?,?,'','ADMIN','ACTIVE',?)""",
            (user_id, email, password_hash, salt, body.full_name.strip(), now))
    log_security_event_strict("ADMIN_STAFF_CREATED", actor.get("sub"), str(actor.get("role") or "ADMIN"), "SUCCESS",
        f"Created ADMIN staff account {user_id}", target_resource_id=user_id)
    return {"status":"SUCCESS","staff_user_id":user_id,"email":email,"full_name":body.full_name.strip(),"role":"ADMIN","account_status":"ACTIVE","created_at":now}

@router.post("/staff/{staff_user_id}/status", dependencies=[Depends(require_admin_permission("staff.accounts.manage"))])
async def update_staff_status(staff_user_id: str, body: StaffStatusRequest, actor: Dict[str, Any] = Depends(require_admin_key)):
    status = body.status.strip().upper()
    if status not in ("ACTIVE", "SUSPENDED"):
        raise HTTPException(status_code=422, detail="Status must be ACTIVE or SUSPENDED")
    actor_id = _staff_actor_id(actor)
    if actor_id == staff_user_id:
        raise HTTPException(status_code=409, detail="You cannot deactivate your own admin account")
    with connect() as c:
        row = c.execute("SELECT id, role FROM users WHERE id=?", (staff_user_id,)).fetchone()
        if row is None or str(row["role"] or "").upper() != "ADMIN":
            raise HTTPException(status_code=404, detail="Normal admin account not found")
        c.execute("UPDATE users SET status=? WHERE id=?", (status, staff_user_id))
    log_security_event_strict("ADMIN_STAFF_STATUS_CHANGED", actor_id, str(actor.get("role") or "ADMIN"), "SUCCESS",
        f"Staff account {staff_user_id} status changed to {status}", target_resource_id=staff_user_id)
    return {"status":"SUCCESS","staff_user_id":staff_user_id,"account_status":status}

@router.get("/users/{user_id}/activity")
async def get_user_activity(user_id: str, actor: Dict[str, Any] = Depends(require_admin_permission("users.read"))):
    _staff_actor_id(actor)
    with connect() as c:
        user = c.execute("SELECT id, full_name, email, role, status, created_at FROM users WHERE id=?", (user_id,)).fetchone()
        account_kind = "USER"
        if user is None:
            user = c.execute("""SELECT id, business_name AS full_name, contact_email AS email,
                'OPERATOR' AS role, status, created_at FROM operators WHERE id=?""", (user_id,)).fetchone()
            account_kind = "OPERATOR"
        if user is None:
            raise HTTPException(status_code=404, detail="Platform account not found")
        audit = c.execute("""SELECT timestamp, event_type, actor_role, status, details, target_resource_id
            FROM security_audit_logs WHERE user_id=? OR target_resource_id=?
            ORDER BY timestamp DESC LIMIT 250""", (user_id, user_id)).fetchall()
        if account_kind == "OPERATOR":
            bookings = c.execute("""SELECT id, reference_number, item_title, category, status, date, created_at
                FROM bookings WHERE operator_id=? ORDER BY created_at DESC LIMIT 250""", (user_id,)).fetchall()
        else:
            bookings = c.execute("""SELECT id, reference_number, item_title, category, status, date, created_at
                FROM bookings WHERE user_id=? ORDER BY created_at DESC LIMIT 250""", (user_id,)).fetchall()
    events = [{"activity_type":"AUDIT_EVENT", **dict(r)} for r in audit]
    events.extend([{"activity_type":"BOOKING", "timestamp":r["created_at"], "event_type":"BOOKING_"+str(r["status"] or "UPDATED"),
        "actor_role":account_kind, "status":r["status"], "details":f'{r["item_title"]} ({r["category"]}) · Ref {r["reference_number"]}',
        "target_resource_id":r["id"]} for r in bookings])
    events.sort(key=lambda x: float(x.get("timestamp") or 0), reverse=True)
    return {"user":dict(user),"activities":events[:400],"activity_sources":["security_audit_logs","bookings"],
        "account_kind":account_kind,"note":"This timeline includes recorded authentication/security events and booking events. It does not claim to capture every in-app screen interaction."}

@router.post("/operators")
async def create_operator(body: OperatorCreateRequest, actor: Dict[str, Any] = Depends(require_admin_key)):
    actor_id = _require_operator_manager(actor)
    email = body.contact_email.strip().lower()
    if not re.match(r"^[^@\s]+@[^@\s]+\.[^@\s]+$", email):
        raise HTTPException(status_code=422, detail="Enter a valid operator email")
    password_hash, salt = hash_password(body.password)
    operator_id = "op_" + uuid.uuid4().hex[:14]
    now = time.time()
    with connect() as c:
        if c.execute("SELECT 1 FROM operators WHERE LOWER(contact_email)=?", (email,)).fetchone():
            raise HTTPException(status_code=409, detail="An operator with this email already exists")
        c.execute("""INSERT INTO operators
            (id,business_name,category,contact_name,contact_email,password_hash,salt,status,created_at)
            VALUES (?,?,?,?,?,?,?,'SUBMITTED',?)""",
            (operator_id, body.business_name.strip(), body.category.strip(), body.contact_name.strip(), email, password_hash, salt, now))
    log_security_event_strict("ADMIN_OPERATOR_CREATED", actor_id, str(actor.get("role") or "ADMIN"), "SUCCESS",
        f"Created operator {operator_id}", target_resource_id=operator_id)
    return {"status":"SUBMITTED","operator_id":operator_id,"business_name":body.business_name.strip(),"contact_email":email,"created_at":now}

@router.put("/operators/{operator_id}")
async def update_operator(operator_id: str, body: OperatorUpdateRequest, actor: Dict[str, Any] = Depends(require_admin_key)):
    actor_id = _require_operator_manager(actor)
    email = body.contact_email.strip().lower()
    if not re.match(r"^[^@\s]+@[^@\s]+\.[^@\s]+$", email):
        raise HTTPException(status_code=422, detail="Enter a valid operator email")
    with connect() as c:
        row = c.execute("SELECT id FROM operators WHERE id=?", (operator_id,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Operator not found")
        duplicate = c.execute("SELECT id FROM operators WHERE LOWER(contact_email)=? AND id<>?", (email, operator_id)).fetchone()
        if duplicate:
            raise HTTPException(status_code=409, detail="Another operator already uses this email")
        c.execute("""UPDATE operators
            SET business_name=?, category=?, contact_name=?, contact_email=?
            WHERE id=?""",
            (body.business_name.strip(), body.category.strip(), body.contact_name.strip(), email, operator_id))
    log_security_event_strict("ADMIN_OPERATOR_UPDATED", actor_id, str(actor.get("role") or "ADMIN"), "SUCCESS",
        f"Updated operator profile {operator_id}", target_resource_id=operator_id)
    return {"status":"SUCCESS","operator_id":operator_id,"business_name":body.business_name.strip(),
        "category":body.category.strip(),"contact_name":body.contact_name.strip(),"contact_email":email}

@router.post("/operators/{operator_id}/remove")
async def remove_operator(operator_id: str, actor: Dict[str, Any] = Depends(require_admin_key)):
    actor_id = _require_operator_manager(actor)
    with connect() as c:
        row = c.execute("SELECT id, business_name FROM operators WHERE id=?", (operator_id,)).fetchone()
        if row is None:
            raise HTTPException(status_code=404, detail="Operator not found")
        # Preserve bookings and audit history: removal is a reversible suspension, not a destructive DELETE.
        c.execute("UPDATE operators SET status='SUSPENDED' WHERE id=?", (operator_id,))
    log_security_event_strict("ADMIN_OPERATOR_REMOVED", actor_id, str(actor.get("role") or "ADMIN"), "SUCCESS",
        f"Operator {operator_id} deactivated (records retained)", target_resource_id=operator_id)
    return {"status":"SUCCESS","operator_id":operator_id,"account_status":"SUSPENDED","records_retained":True}
