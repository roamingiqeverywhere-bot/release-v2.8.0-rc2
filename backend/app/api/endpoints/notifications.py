from typing import Optional, Dict, Any

try:
    from fastapi import APIRouter, Depends, Request
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Depends(dependency=None): return dependency
    class Request:
        client = None

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__

from ...core.auth import get_current_user, require_admin_key, check_owner_or_admin, HTTPException
from ...core.config import settings
from ...core.db import connect
from ...core.rate_limiter import DatabaseRateLimiter
from ...services.fcm_service import fcm_service

router = APIRouter(prefix="/notifications", tags=["Push Notifications & Alerts"])

fcm_send_test_rate_limiter = DatabaseRateLimiter(
    namespace="fcm_send_test",
    limit_per_minute=settings.FCM_TEST_RATE_LIMIT_PER_MINUTE,
    window_seconds=60,
    fail_closed=False,
)


class RegisterTokenRequest(BaseModel):
    user_id: Optional[str] = None
    fcm_token: str
    device_type: Optional[str] = "ANDROID"
    device_id: Optional[str] = None


class UnregisterTokenRequest(BaseModel):
    user_id: Optional[str] = None
    fcm_token: Optional[str] = None
    device_id: Optional[str] = None


class SendNotificationRequest(BaseModel):
    user_id: str
    title: str
    body: str
    category: Optional[str] = "SYSTEM"
    data: Optional[Dict[str, str]] = None


def _require_authenticated_context(current_user: Any) -> Dict[str, Any]:
    if not isinstance(current_user, dict) or not current_user.get("user_id"):
        raise HTTPException(status_code=401, detail="Authentication required")
    return current_user


@router.post("/register-token")
async def register_token(
    req: RegisterTokenRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Registers or updates an FCM device token for the authenticated user (multi-device supported)."""
    user_ctx = _require_authenticated_context(current_user)
    target_uid = (req.user_id or "").strip() or user_ctx.get("user_id")
    check_owner_or_admin(target_uid, user_ctx)
    try:
        return fcm_service.register_token(
            user_id=target_uid,
            fcm_token=req.fcm_token,
            device_type=req.device_type or "ANDROID",
            device_id=req.device_id,
        )
    except ValueError as e:
        raise HTTPException(status_code=400, detail=str(e))


@router.post("/refresh-token")
async def refresh_token(
    req: RegisterTokenRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Refreshes an existing FCM token for the authenticated user."""
    return await register_token(req, current_user)


@router.post("/unregister-token")
async def unregister_token(
    req: UnregisterTokenRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Unregisters a specific device token (or all tokens for the user) on logout."""
    user_ctx = _require_authenticated_context(current_user)
    target_uid = (req.user_id or "").strip() or user_ctx.get("user_id")
    check_owner_or_admin(target_uid, user_ctx)
    return fcm_service.unregister_token(
        user_id=target_uid,
        fcm_token=req.fcm_token,
        device_id=req.device_id,
    )


@router.get("/devices")
async def list_my_devices(
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Lists active registered push devices for the current authenticated user (masked fingerprints only)."""
    user_ctx = _require_authenticated_context(current_user)
    uid = user_ctx.get("user_id")
    devices = fcm_service.list_user_devices(uid)
    return {
        "status": "SUCCESS",
        "user_id": uid,
        "devices": devices,
        "count": len(devices),
    }


@router.get("/me")
async def get_my_notifications(
    limit: int = 50,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    user_ctx = _require_authenticated_context(current_user)
    uid = user_ctx.get("user_id")
    items = fcm_service.get_user_notifications(uid, limit=limit)
    unread_count = sum(1 for n in items if not n.get("is_read"))
    return {"status": "SUCCESS", "notifications": items, "unread_count": unread_count}


@router.get("/{user_id}")
async def get_notifications(
    user_id: str,
    limit: int = 50,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Retrieves in-app notification history for a user (owner or admin only)."""
    user_ctx = _require_authenticated_context(current_user)
    check_owner_or_admin(user_id, user_ctx)
    return fcm_service.get_user_notifications(user_id, limit=limit)


@router.put("/{notification_id}/read")
async def mark_read(
    notification_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Marks a notification as read (verifies ownership unless admin)."""
    user_ctx = _require_authenticated_context(current_user)
    with connect() as c:
        row = c.execute("SELECT user_id FROM notifications WHERE id=?", (notification_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Notification not found")
        uid = user_ctx.get("user_id")
        is_admin = bool(user_ctx.get("is_admin") or user_ctx.get("role") in ("ADMIN", "SUPERADMIN"))
        if row["user_id"] != uid and not is_admin:
            raise HTTPException(status_code=403, detail="Access denied")
    fcm_service.mark_as_read(notification_id, None if is_admin else uid)
    return {"status": "SUCCESS", "notification_id": notification_id, "is_read": True}


@router.post("/mark-all-read")
async def mark_all_read(
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    user_ctx = _require_authenticated_context(current_user)
    uid = user_ctx.get("user_id")
    with connect() as c:
        c.execute("UPDATE notifications SET is_read=1 WHERE user_id=?", (uid,))
    return {"status": "SUCCESS", "user_id": uid, "message": "All notifications marked as read"}


@router.delete("/clear")
async def clear_my_notifications(
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    user_ctx = _require_authenticated_context(current_user)
    uid = user_ctx.get("user_id")
    with connect() as c:
        c.execute("DELETE FROM notifications WHERE user_id=?", (uid,))
    return {"status": "SUCCESS", "user_id": uid, "message": "Notifications cleared"}


@router.post("/send-test")
async def send_test_notification(
    req: SendNotificationRequest,
    request: Request = None,
    admin_user: Dict[str, Any] = Depends(require_admin_key),
):
    """Triggers a push and in-app notification for a given user (Admin only, rate limited)."""
    actor_id = (
        admin_user.get("user_id")
        if isinstance(admin_user, dict) and admin_user.get("user_id")
        else (getattr(getattr(request, "client", None), "host", None) or "admin")
    )
    allowed, _ = fcm_send_test_rate_limiter.check_and_increment(
        client_id=f"{actor_id}:{req.user_id}",
        limit=settings.FCM_TEST_RATE_LIMIT_PER_MINUTE,
        window_seconds=60,
    )
    if not allowed:
        raise HTTPException(
            status_code=429,
            detail="Rate limit exceeded for test push notifications. Please wait before retrying.",
        )

    return fcm_service.send_notification(
        user_id=req.user_id,
        title=req.title,
        body=req.body,
        category=req.category or "SYSTEM",
        data=req.data,
    )
