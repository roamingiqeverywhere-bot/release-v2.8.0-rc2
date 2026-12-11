"""FastAPI dependency for current-database-role admin authorization."""
from typing import Any, Dict

try:
    from fastapi import Depends, HTTPException
except ImportError:
    class HTTPException(Exception):
        def __init__(self, status_code: int, detail: str = ""):
            super().__init__(detail)
            self.status_code = status_code
            self.detail = detail
    def Depends(dependency=None):
        return dependency

from .admin_rbac import has_admin_permission
from .auth import require_admin_key, log_security_event


def require_admin_permission(permission: str):
    """Require an authenticated staff JWT and a permission granted to its live DB role.

    The legacy shared ADMIN_API_KEY intentionally cannot satisfy granular checks:
    it has no staff identity and cannot be audited/authorized per person.
    """
    if not isinstance(permission, str) or not permission.strip():
        raise ValueError("A non-empty permission key is required")

    async def _permission_guard(
        admin_auth: Dict[str, Any] = Depends(require_admin_key),
    ) -> Dict[str, Any]:
        actor_id = admin_auth.get("sub") or admin_auth.get("user_id")
        if not actor_id or actor_id == "service_client":
            log_security_event(
                "ADMIN_PERMISSION_DENIED", None, "UNKNOWN", "FORBIDDEN",
                f"Permission '{permission}' requires an identified staff account",
            )
            raise HTTPException(
                status_code=403,
                detail="An individually authenticated staff account is required",
            )

        try:
            from .db import connect
            with connect() as connection:
                row = connection.execute(
                    "SELECT role, status FROM users WHERE id=?",
                    (actor_id,),
                ).fetchone()
        except Exception:
            log_security_event(
                "ADMIN_PERMISSION_LOOKUP_FAILED", str(actor_id), "UNKNOWN",
                "ERROR", f"Could not resolve current role for permission '{permission}'",
            )
            raise HTTPException(status_code=503, detail="Staff authorization is temporarily unavailable")

        if row is None:
            raise HTTPException(status_code=403, detail="Staff account is not registered")

        role = str(row["role"] or "").strip().upper()
        status = str(row["status"] or "ACTIVE").strip().upper()
        if status != "ACTIVE":
            log_security_event(
                "ADMIN_PERMISSION_DENIED", str(actor_id), role, "FORBIDDEN",
                f"Inactive staff account attempted permission '{permission}'",
            )
            raise HTTPException(status_code=403, detail="Staff account is inactive")

        if not has_admin_permission(role, permission):
            log_security_event(
                "ADMIN_PERMISSION_DENIED", str(actor_id), role, "FORBIDDEN",
                f"Permission '{permission}' denied",
            )
            raise HTTPException(status_code=403, detail="Insufficient administrator permission")

        return {**admin_auth, "user_id": str(actor_id), "role": role, "permission": permission}

    return _permission_guard
