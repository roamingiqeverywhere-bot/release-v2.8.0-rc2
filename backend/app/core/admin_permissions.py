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
import asyncio
from .auth import VerifiedStaff, require_admin_key, log_security_event

def _actor_id(auth: Dict[str, Any]) -> str:
    actor = auth.get("sub") or auth.get("user_id")
    if not actor or actor == "service_client":
        raise HTTPException(status_code=403, detail="An individually authenticated staff account is required")
    return str(actor)

def assert_admin_actor_permission(actor: Dict[str, Any], permission: str) -> bool:
    """Verify a staff actor's live database role/status and permission grant."""
    role_claim = str(actor.get("role") or "").strip().upper()
    if role_claim not in ("ADMIN", "SUPERADMIN"):
        return False
    actor_id = _actor_id(actor)
    try:
        from .db import connect
        with connect() as c:
            staff = c.execute("SELECT role, status FROM users WHERE id=?", (actor_id,)).fetchone()
            if staff is None:
                allowed = False
                db_role = "UNKNOWN"
            else:
                db_role = str(staff["role"] or "").strip().upper()
                active = str(staff["status"] or "ACTIVE").strip().upper() == "ACTIVE"
                if db_role == "SUPERADMIN":
                    allowed = active
                elif db_role == "ADMIN" and active:
                    allowed = has_admin_permission(db_role, permission)
                    if not allowed:
                        grant = c.execute(
                            "SELECT 1 FROM admin_permission_grants WHERE staff_user_id=? AND permission_key=? AND is_active=1",
                            (actor_id, permission),
                        ).fetchone()
                        allowed = bool(grant)
                else:
                    allowed = False
    except Exception as exc:
        log_security_event("ADMIN_PERMISSION_LOOKUP_FAILED", actor_id, role_claim, "ERROR", f"Permission lookup failed: {permission}")
        raise HTTPException(status_code=503, detail="Staff authorization is temporarily unavailable") from exc
    if not allowed:
        log_security_event("ADMIN_PERMISSION_DENIED", actor_id, db_role, "FORBIDDEN", f"Permission denied: {permission}")
        raise HTTPException(status_code=403, detail="Insufficient administrator permission")
    return True


def require_superadmin():
    async def guard(admin_auth: Dict[str, Any] = Depends(require_admin_key)):
        return await asyncio.to_thread(check, admin_auth)

    def check(admin_auth):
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
        return await asyncio.to_thread(check, admin_auth)

    def check(admin_auth):
        actor_id = _actor_id(admin_auth)
        if isinstance(admin_auth, VerifiedStaff) and has_admin_permission(admin_auth["role"], permission):
            return {**admin_auth, "user_id": actor_id, "permission": permission}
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
        # Honor the centralized role defaults first; explicit grants extend ADMIN access.
        # SUPERADMIN remains governed by the wildcard role policy.
        allowed = has_admin_permission(role, permission) or (role == "ADMIN" and bool(grant))
        if status != "ACTIVE" or not allowed:
            log_security_event("ADMIN_PERMISSION_DENIED", actor_id, role, "FORBIDDEN", f"Permission denied: {permission}")
            raise HTTPException(status_code=403, detail="Insufficient administrator permission")
        return {**admin_auth, "user_id": actor_id, "role": role, "permission": permission}
    return guard
