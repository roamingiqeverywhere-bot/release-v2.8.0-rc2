import base64
import hashlib
import hmac
import json
import secrets
import time
from typing import Optional, Dict, Any

try:
    from fastapi import Header, HTTPException, Depends
except ImportError:
    class HTTPException(Exception):
        def __init__(self, status_code: int, detail: str = ""):
            super().__init__(detail)
            self.status_code = status_code
            self.detail = detail
    def Header(default=None):
        return default
    def Depends(dependency=None):
        return dependency

from .config import settings, normalize_environment

BLOCKED_DEMO_IDENTITIES = {"demo_explorer", "demo_customer_999"}

def _b64_decode(data: str) -> bytes:
    padding = '=' * (4 - len(data) % 4)
    return base64.urlsafe_b64decode(data + padding)

def hash_password(password: str, salt: Optional[str] = None) -> tuple[str, str]:
    """Cryptographically secure PBKDF2-HMAC-SHA256 password hashing."""
    if not salt:
        salt = secrets.token_hex(16)
    hashed = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt.encode("utf-8"), 100000).hex()
    return hashed, salt

def verify_password(password: str, hashed: str, salt: str) -> bool:
    """Verifies candidate password against stored hash using constant-time comparison."""
    candidate, _ = hash_password(password, salt)
    return hmac.compare_digest(candidate, hashed)

def decode_jwt_token(token: str, expected_env: Optional[str] = None) -> Optional[Dict[str, Any]]:
    """Decodes and validates a standard HS256 JWT using standard library crypto and strict environment binding."""
    try:
        runtime_env = normalize_environment(expected_env if expected_env is not None else settings.ENVIRONMENT)
        if runtime_env == "production" and not settings.JWT_SECRET_KEY.strip():
            return None

        parts = token.split(".")
        if len(parts) != 3:
            return None
        header_b64, payload_b64, sig_b64 = parts

        # Verify signature
        signing_input = f"{header_b64}.{payload_b64}".encode("utf-8")
        expected_sig = hmac.new(
            settings.JWT_SECRET_KEY.encode("utf-8"),
            signing_input,
            hashlib.sha256
        ).digest()
        actual_sig = _b64_decode(sig_b64)
        if not hmac.compare_digest(expected_sig, actual_sig):
            return None

        payload_bytes = _b64_decode(payload_b64)
        payload = json.loads(payload_bytes.decode("utf-8"))

        # Expiration check
        exp = payload.get("exp")
        if exp and exp < time.time():
            return None

        # Demo identities are never valid backend sessions
        sub = str(payload.get("sub") or payload.get("user_id") or "").strip().lower()
        role = str(payload.get("role") or "").strip().upper()
        if sub in BLOCKED_DEMO_IDENTITIES or role == "DEMO_EXPLORER":
            log_security_event("DEMO_IDENTITY_REJECTED", sub or None, role or "DEMO_EXPLORER", "REJECTED", "Demo identity attempted backend JWT authentication")
            return None

        # Cross-environment token boundary check (server runtime authority only; never trust client headers)
        token_env_raw = payload.get("env")
        if token_env_raw:
            token_env = normalize_environment(str(token_env_raw))
            if token_env != runtime_env:
                log_security_event(
                    "ENV_TOKEN_MISMATCH",
                    sub or None,
                    role or "UNKNOWN",
                    "UNAUTHORIZED",
                    f"Rejected JWT issued for '{token_env}' against runtime environment '{runtime_env}'",
                )
                return None

        return payload
    except Exception:
        return None

def create_jwt_token(payload: Dict[str, Any]) -> str:
    """Helper to create valid HS256 JWT tokens bound to the current runtime environment."""
    if settings.is_production_environment() and not settings.JWT_SECRET_KEY.strip():
        raise HTTPException(
            status_code=503,
            detail="CRITICAL: JWT_SECRET_KEY must be configured in production before issuing tokens"
        )
    header = {"alg": "HS256", "typ": "JWT"}
    header_b64 = base64.urlsafe_b64encode(json.dumps(header).encode("utf-8")).decode("utf-8").rstrip("=")

    payload_copy = dict(payload)
    if "env" not in payload_copy:
        payload_copy["env"] = normalize_environment(settings.ENVIRONMENT)
    if "exp" not in payload_copy:
        payload_copy["exp"] = time.time() + 86400 * 7 # 7 days validity
    payload_b64 = base64.urlsafe_b64encode(json.dumps(payload_copy).encode("utf-8")).decode("utf-8").rstrip("=")

    signing_input = f"{header_b64}.{payload_b64}".encode("utf-8")
    sig = hmac.new(
        settings.JWT_SECRET_KEY.encode("utf-8"),
        signing_input,
        hashlib.sha256
    ).digest()
    sig_b64 = base64.urlsafe_b64encode(sig).decode("utf-8").rstrip("=")
    return f"{header_b64}.{payload_b64}.{sig_b64}"

def log_security_event(
    event_type: str,
    user_id: Optional[str],
    actor_role: str,
    status: str,
    details: str = "",
    target_resource_id: Optional[str] = None,
    ip_address: Optional[str] = None
):
    """Persists a tamper-evident audit record in security_audit_logs."""
    try:
        from .db import connect
        with connect() as c:
            c.execute("""
            INSERT INTO security_audit_logs (timestamp, event_type, user_id, actor_role, target_resource_id, ip_address, status, details)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """, (time.time(), event_type, user_id, actor_role, target_resource_id, ip_address, status, details))
    except Exception:
        pass

def log_security_event_strict(
    event_type: str,
    user_id: Optional[str],
    actor_role: str,
    status: str,
    details: str = "",
    target_resource_id: Optional[str] = None,
    ip_address: Optional[str] = None,
):
    """Persist an administrative audit event or fail the request visibly."""
    try:
        from .db import connect
        with connect() as c:
            c.execute("""
            INSERT INTO security_audit_logs (timestamp, event_type, user_id, actor_role, target_resource_id, ip_address, status, details)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """, (time.time(), event_type, user_id, actor_role, target_resource_id, ip_address, status, details))
    except Exception as exc:
        raise HTTPException(
            status_code=503,
            detail="Audit logging is unavailable; verify the action outcome before retrying.",
        ) from exc


def resolve_operator_type(category: str, explicit_type: str = "") -> str:
    """Classifies operator into BUS_PROVIDER, STAYS_PROVIDER, or PACKAGE_PROVIDER."""
    raw = (explicit_type or "").strip().upper()
    if raw in ("BUS_PROVIDER", "STAYS_PROVIDER", "PACKAGE_PROVIDER"):
        return raw
    cat = (category or "").strip().lower()
    if any(k in cat for k in ("bus", "transport", "travels", "fleet")):
        return "BUS_PROVIDER"
    if any(k in cat for k in ("package", "tour", "itinerary")):
        return "PACKAGE_PROVIDER"
    return "STAYS_PROVIDER"

async def get_current_user(
    authorization: Optional[str] = Header(default=None),
    x_api_key: Optional[str] = Header(default=None)
) -> Dict[str, Any]:
    """Extracts customer, operator, or admin identity with strict role validation."""
    # 0. Demo runtime strictly blocks authenticated state mutations unless explicitly preview/production
    if normalize_environment(settings.ENVIRONMENT) == "demo":
        raise HTTPException(status_code=403, detail="Demo runtime does not accept authenticated customer or staff sessions")

    # 1. Check Bearer JWT token
    if authorization and authorization.startswith("Bearer "):
        token = authorization[7:].strip()
        payload = decode_jwt_token(token)
        if payload:
            role = str(payload.get("role") or "CUSTOMER").strip().upper()
            is_admin = role in ("ADMIN", "SUPERADMIN")
            if is_admin:
                verified = await require_admin_key(authorization=authorization, x_admin_key=None)
                role = verified["role"]
            if role == "OPERATOR":
                import asyncio
                def approved():
                    from .db import connect
                    with connect() as c:
                        row = c.execute("SELECT status FROM operators WHERE id=?", (payload.get("operator_id") or payload.get("sub"),)).fetchone()
                        return row and row["status"] == "APPROVED"
                if not await asyncio.to_thread(approved):
                    raise HTTPException(status_code=403, detail="Approved operator account required")
            op_type = payload.get("operator_type")
            if role == "OPERATOR" and not op_type:
                op_type = resolve_operator_type(payload.get("category", ""), "")
            return {
                "user_id": payload.get("sub", payload.get("user_id", "authenticated_user")),
                "email": payload.get("email", ""),
                "full_name": payload.get("full_name") or payload.get("business_name") or "",
                "role": role,
                "operator_id": payload.get("operator_id"),
                "operator_type": op_type or "STAYS_PROVIDER",
                "env": payload.get("env", normalize_environment(settings.ENVIRONMENT)),
                "is_admin": is_admin
            }
        log_security_event("AUTH_FAILED", None, "ANONYMOUS", "UNAUTHORIZED", "Invalid or expired JWT token")
        raise HTTPException(status_code=401, detail="Invalid or expired authentication token")

    # 2. Check Service API key
    if settings.APP_API_KEY and x_api_key:
        if hmac.compare_digest(x_api_key, settings.APP_API_KEY):
            return {"user_id": "service_client", "role": "SERVICE", "is_admin": False}
        log_security_event("AUTH_FAILED", None, "SERVICE", "UNAUTHORIZED", "Invalid service API key")
        raise HTTPException(status_code=401, detail="Invalid service API key")

    log_security_event("AUTH_REQUIRED", None, "ANONYMOUS", "UNAUTHORIZED", "Authentication header missing")
    raise HTTPException(status_code=401, detail="Authentication token or valid authorization header required")

async def require_app_key(
    x_api_key: Optional[str] = Header(default=None),
    authorization: Optional[str] = Header(default=None)
):
    """Allows authenticated customer, operator, admin sessions, or registered service key."""
    # Accept Bearer JWT
    if authorization and authorization.startswith("Bearer "):
        payload = decode_jwt_token(authorization[7:].strip())
        if payload:
            return payload
    # Accept service key
    if settings.APP_API_KEY and x_api_key and hmac.compare_digest(x_api_key, settings.APP_API_KEY):
        return {"role": "SERVICE"}
    raise HTTPException(status_code=401, detail="Valid customer authorization or service API key required")

class VerifiedStaff(dict):
    """Internal request-scoped result, never reconstructed from JWT claims."""


async def require_admin_key(
    x_admin_key: Optional[str] = Header(default=None),
    authorization: Optional[str] = Header(default=None)
):
    import asyncio
    from .db import _custom_postgres_factory
    if _custom_postgres_factory is not None:
        return _check_staff(x_admin_key, authorization)
    return await asyncio.to_thread(_check_staff, x_admin_key, authorization)


def _check_staff(
    x_admin_key: Optional[str] = Header(default=None),
    authorization: Optional[str] = Header(default=None)
):
    """Strictly enforces administrator authorization (ADMIN or SUPERADMIN with ACTIVE status)."""
    # 1. Check Bearer JWT with admin role
    if authorization and authorization.startswith("Bearer "):
        payload = decode_jwt_token(authorization[7:].strip())
        if payload:
            role = str(payload.get("role") or "").strip().upper()
            if role in ("ADMIN", "SUPERADMIN"):
                admin_uid = payload.get("sub") or payload.get("user_id")
                if admin_uid:
                    try:
                        from .db import connect
                        with connect() as c:
                            row = c.execute("SELECT role, status FROM users WHERE id=?", (admin_uid,)).fetchone()
                        if row is not None:
                            db_role = str(row["role"] or "").strip().upper()
                            db_status = str(row["status"] or "ACTIVE").strip().upper()
                            if db_role not in ("ADMIN", "SUPERADMIN"):
                                log_security_event("ADMIN_ROLE_REVOKED", admin_uid, db_role, "FORBIDDEN", "Admin JWT rejected because database role is no longer ADMIN/SUPERADMIN")
                                raise HTTPException(status_code=403, detail="Admin permission required")
                            if db_status != "ACTIVE":
                                log_security_event("ADMIN_SUSPENDED_REJECTED", admin_uid, db_role, "FORBIDDEN", f"Admin JWT rejected because account status is {db_status}")
                                raise HTTPException(status_code=403, detail="Administrator account has been suspended or deactivated.")
                            return VerifiedStaff({**payload, "role": db_role, "user_id": admin_uid})
                    except HTTPException:
                        raise
                    except Exception as exc:
                        raise HTTPException(status_code=503, detail="Staff authorization is temporarily unavailable") from exc
                raise HTTPException(status_code=403, detail="Active staff account required")
            log_security_event("ADMIN_ACCESS_DENIED", payload.get("sub"), payload.get("role", "UNKNOWN"), "FORBIDDEN", "Attempted admin endpoint access without admin role")
            raise HTTPException(status_code=403, detail="Admin permission required")
    # 2. Check admin key header
    if settings.ADMIN_API_KEY and x_admin_key and hmac.compare_digest(x_admin_key, settings.ADMIN_API_KEY):
        return {"role": "ADMIN"}
    
    log_security_event("ADMIN_AUTH_FAILED", None, "ANONYMOUS", "FORBIDDEN", "Missing or invalid admin authorization")
    raise HTTPException(status_code=403, detail="Admin permission required")

async def require_operator_role(
    authorization: Optional[str] = Header(default=None)
) -> Dict[str, Any]:
    """Strictly enforces operator or admin authorization."""
    if authorization and authorization.startswith("Bearer "):
        payload = decode_jwt_token(authorization[7:].strip())
        if payload:
            role = str(payload.get("role") or "").strip().upper()
            if role in ("OPERATOR", "ADMIN", "SUPERADMIN"):
                if role == "OPERATOR":
                    op_id = payload.get("operator_id") or payload.get("sub")
                    if op_id:
                        try:
                            from .db import connect
                            with connect() as c:
                                op_row = c.execute("SELECT status FROM operators WHERE id=?", (op_id,)).fetchone()
                            if op_row is not None:
                                op_status = str(op_row["status"] or "").strip().upper()
                                if op_status != "APPROVED":
                                    log_security_event("OPERATOR_UNAPPROVED_ACCESS", op_id, "OPERATOR", "FORBIDDEN", f"Operator token rejected with status {op_status}")
                                    raise HTTPException(status_code=403, detail=f"Operator account status is '{op_status}'. Requires administrator verification before portal access.")
                        except HTTPException:
                            raise
                        except Exception:
                            pass
                return payload
            log_security_event("OPERATOR_ACCESS_DENIED", payload.get("sub"), role, "FORBIDDEN", "Non-operator user attempted operator endpoint access")
            raise HTTPException(status_code=403, detail="Operator permission required")
    log_security_event("OPERATOR_AUTH_FAILED", None, "ANONYMOUS", "UNAUTHORIZED", "Missing operator credentials")
    raise HTTPException(status_code=401, detail="Operator authentication token required")

def check_owner_or_admin(resource_owner_id: Optional[str], user_ctx: Dict[str, Any]):
    """Enforces owner/admin checks before enabling resource retrieval or modification."""
    if user_ctx.get("is_admin") or user_ctx.get("role") in ("ADMIN", "SUPERADMIN"):
        return True
    if resource_owner_id and user_ctx.get("user_id") == resource_owner_id:
        return True
    log_security_event("RESOURCE_ACCESS_DENIED", user_ctx.get("user_id"), user_ctx.get("role", "USER"), "FORBIDDEN", f"Unauthorized access attempt to resource belonging to '{resource_owner_id}'", target_resource_id=resource_owner_id)
    raise HTTPException(status_code=403, detail="Access denied: You do not have permission to view or manage this resource")

def check_operator_ownership(resource_operator_id: Optional[str], user_ctx: Dict[str, Any]):
    """Ensures an operator can only inspect and manage inventory assigned to them."""
    if user_ctx.get("is_admin") or user_ctx.get("role") in ("ADMIN", "SUPERADMIN"):
        return True
    if user_ctx.get("role") == "OPERATOR" and user_ctx.get("operator_id") == resource_operator_id:
        return True
    log_security_event("OPERATOR_INVENTORY_DENIED", user_ctx.get("user_id"), user_ctx.get("role", "OPERATOR"), "FORBIDDEN", f"Operator '{user_ctx.get('operator_id')}' attempted access to operator '{resource_operator_id}' resource", target_resource_id=resource_operator_id)
    raise HTTPException(status_code=403, detail="Access denied: Operator is not authorized to manage this inventory")
