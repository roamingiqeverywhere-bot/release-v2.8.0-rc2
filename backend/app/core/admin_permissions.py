"""Live database-backed staff authorization and permission grants."""
from typing import Any, Dict
try:
    from fastapi import Depends, HTTPException
except ImportError:
    class HTTPException(Exception):
        def __init__(self, status_code: int, detail: str = ""):
            super().__init__(detail); self.status_code=status_code; self.detail=detail
    def Depends(dependency=None): return dependency
from .admin_rbac import has_admin_permission
from .auth import require_admin_key, log_security_event

def _actor_id(auth: Dict[str, Any]) -> str:
    actor = auth.get("sub") or auth.get("user_id")
    if not actor or actor == "service_client":
        raise HTTPException(status_code=403, detail="An individually authenticated staff account is required")
    return str(actor)

def require_superadmin():
    async def guard(admin_auth: Dict[str, Any] = Depends(require_admin_key)):
        actor_id = _actor_id(admin_auth)
        try:
            from .db import connect
            with connect() as c:
                row = c.execute("SELECT role, status FROM users WHERE id=?", (actor_id,)).fetchone()
        except Exception:
            log_security_event("ADMIN_SUPERADMIN_LOOKUP_FAILED", actor_id, "UNKNOWN", "ERROR", "Unable to verify SUPERADMIN role")
            raise HTTPException(status_code=503, detail="Staff authorization is temporarily unavailable")
        if row is None or str(row["role"] or "").upper() != "SUPERADMIN" or str(row["status"] or "ACTIVE").upper() != "ACTIVE":
            log_security_event("ADMIN_SUPERADMIN_DENIED", actor_id, "UNKNOWN", "FORBIDDEN", "SUPERADMIN-only action denied")
            raise HTTPException(status_code=403, detail="SUPERADMIN access required")
        return {**admin_auth, "user_id": actor_id, "role": "SUPERADMIN"}
    return guard

def require_admin_permission(permission: str):
    if not isinstance(permission, str) or not permission.strip():
        raise ValueError("A non-empty permission key is required")
    permission = permission.strip()
    async def guard(admin_auth: Dict[str, Any] = Depends(require_admin_key)):
        actor_id = _actor_id(admin_auth)
        try:
            from .db import connect
            with connect() as c:
                staff = c.execute("SELECT role, status FROM users WHERE id=?", (actor_id,)).fetchone()
                grant = None
                if staff is not None and str(staff["role"] or "").strip().upper() == "ADMIN":
                    grant = c.execute("""SELECT permission_key FROM admin_permission_grants
                        WHERE staff_user_id=? AND permission_key=? AND is_active=1""",
                        (actor_id, permission)).fetchone()
        except Exception:
            log_security_event("ADMIN_PERMISSION_LOOKUP_FAILED", actor_id, "UNKNOWN", "ERROR", f"Permission lookup failed: {permission}")
            raise HTTPException(status_code=503, detail="Staff authorization is temporarily unavailable")
        if staff is None:
            raise HTTPException(status_code=403, detail="Staff account is not registered")
        role = str(staff["role"] or "").strip().upper()
        status = str(staff["status"] or "ACTIVE").strip().upper()
        allowed = bool(grant) if role == "ADMIN" else has_admin_permission(role, permission)
        if status != "ACTIVE" or not allowed:
            log_security_event("ADMIN_PERMISSION_DENIED", actor_id, role, "FORBIDDEN", f"Permission denied: {permission}")
            raise HTTPException(status_code=403, detail="Insufficient administrator permission")
        return {**admin_auth, "user_id": actor_id, "role": role, "permission": permission}
    return guard
