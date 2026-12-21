"""SUPERADMIN-only grant and revoke API for individually permissioned ADMIN staff."""
import time
from typing import Any, Dict, Optional
try:
    from fastapi import APIRouter, Depends, HTTPException
    from pydantic import BaseModel, Field
except ImportError:
    class APIRouter:
        def __init__(self,*a,**k): pass
        def get(self,*a,**k): return lambda f:f
        def post(self,*a,**k): return lambda f:f
    class HTTPException(Exception):
        def __init__(self,status_code:int,detail:str=""): super().__init__(detail); self.status_code=status_code; self.detail=detail
    def Depends(dependency=None): return dependency
    class BaseModel:
        def __init__(self,**data): self.__dict__.update(data)
        def dict(self): return self.__dict__
    def Field(default=None,**kwargs): return default
from ...core.db import connect
from ...core.admin_permissions import require_superadmin
from ...core.admin_rbac import ASSIGNABLE_ADMIN_PERMISSIONS
from ...core.auth import log_security_event_strict

router = APIRouter(prefix="/admin/rbac", tags=["Admin RBAC"])

class PermissionGrantRequest(BaseModel):
    staff_user_id: str = Field(..., min_length=1, max_length=64)
    permission_key: str = Field(..., min_length=1, max_length=128)

@router.get("/permissions")
async def list_assignable_permissions(actor: Dict[str, Any] = Depends(require_superadmin())):
    return {"permissions": sorted(ASSIGNABLE_ADMIN_PERMISSIONS)}

@router.get("/staff/{staff_user_id}/grants")
async def list_staff_grants(staff_user_id: str, actor: Dict[str, Any] = Depends(require_superadmin())):
    with connect() as c:
        staff = c.execute("SELECT id, role, status FROM users WHERE id=?", (staff_user_id,)).fetchone()
        if staff is None or str(staff["role"] or "").upper() != "ADMIN":
            raise HTTPException(status_code=404, detail="ADMIN staff account not found")
        rows = c.execute("""SELECT permission_key, granted_by, granted_at, updated_at, is_active
            FROM admin_permission_grants WHERE staff_user_id=? ORDER BY permission_key""", (staff_user_id,)).fetchall()
    return {"staff_user_id": staff_user_id, "grants": [dict(r) for r in rows]}

@router.post("/grants")
async def grant_permission(body: PermissionGrantRequest, actor: Dict[str, Any] = Depends(require_superadmin())):
    staff_user_id = body.staff_user_id.strip()
    permission_key = body.permission_key.strip()
    if permission_key not in ASSIGNABLE_ADMIN_PERMISSIONS:
        raise HTTPException(status_code=422, detail="Unknown or non-assignable permission")
    now = time.time()
    with connect() as c:
        staff = c.execute("SELECT id, role, status FROM users WHERE id=?", (staff_user_id,)).fetchone()
        if staff is None or str(staff["role"] or "").upper() != "ADMIN":
            raise HTTPException(status_code=404, detail="ADMIN staff account not found")
        if str(staff["status"] or "ACTIVE").upper() != "ACTIVE":
            raise HTTPException(status_code=409, detail="Cannot grant permissions to an inactive staff account")
        c.execute("""INSERT INTO admin_permission_grants
            (staff_user_id, permission_key, granted_by, granted_at, updated_at, is_active)
            VALUES (?, ?, ?, ?, ?, 1)
            ON CONFLICT(staff_user_id, permission_key) DO UPDATE SET
              granted_by=excluded.granted_by, granted_at=excluded.granted_at,
              updated_at=excluded.updated_at, is_active=1""",
            (staff_user_id, permission_key, actor["user_id"], now, now))
    log_security_event_strict("ADMIN_PERMISSION_GRANTED", actor["user_id"], "SUPERADMIN", "SUCCESS",
        f"Granted {permission_key} to staff {staff_user_id}", target_resource_id=staff_user_id)
    return {"status":"SUCCESS","staff_user_id":staff_user_id,"permission_key":permission_key,"is_active":True}

@router.post("/grants/revoke")
async def revoke_permission(body: PermissionGrantRequest, actor: Dict[str, Any] = Depends(require_superadmin())):
    staff_user_id = body.staff_user_id.strip()
    permission_key = body.permission_key.strip()
    if permission_key not in ASSIGNABLE_ADMIN_PERMISSIONS:
        raise HTTPException(status_code=422, detail="Unknown or non-assignable permission")
    now = time.time()
    with connect() as c:
        result = c.execute("""UPDATE admin_permission_grants SET is_active=0, updated_at=?
            WHERE staff_user_id=? AND permission_key=? AND is_active=1""",
            (now, staff_user_id, permission_key))
        changed = getattr(result, "rowcount", 0)
    log_security_event_strict("ADMIN_PERMISSION_REVOKED", actor["user_id"], "SUPERADMIN", "SUCCESS",
        f"Revoked {permission_key} from staff {staff_user_id}", target_resource_id=staff_user_id)
    return {"status":"SUCCESS","staff_user_id":staff_user_id,"permission_key":permission_key,"revoked":bool(changed)}
