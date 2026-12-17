from typing import Any, Dict

try:
    from fastapi import APIRouter, Depends, Request
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
    class Request: pass
    def Depends(dependency=None): return dependency

from ...core.auth import HTTPException, get_current_user, log_security_event
from ...core.config import settings
from ...core.rate_limiter import chat_rate_limiter, gemini_quota_limiter
from ...models.schemas import ChatRequestSchema, ChatResponseSchema
from ...services.ai_service import ai_service
from ...services.ai_planner_service import ai_planner_service

router = APIRouter(prefix="/chat", tags=["Chat"])

_PLACEHOLDER_USER_IDS = {"", "anon", "anon_user", "anonymous", "guest"}


@router.post("", response_model=ChatResponseSchema)
async def chat_endpoint(
    request: ChatRequestSchema,
    req: Request,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Authenticated AI Travel Chat endpoint.
    - Rejects unauthenticated or invalid-token requests (401) before invoking Gemini/RAG.
    - Derives user identity strictly from verified auth context (rejects impersonation with 403).
    - Enforces input size caps and per-user / per-IP / Gemini quota throttling.
    """
    if not current_user or not isinstance(current_user, dict) or not current_user.get("user_id"):
        log_security_event(
            "CHAT_AUTH_MISSING",
            None,
            "ANONYMOUS",
            "UNAUTHORIZED",
            "Unauthenticated request blocked on POST /api/v1/chat",
        )
        raise HTTPException(
            status_code=401,
            detail="Authentication required: Provide a valid Bearer token or API key.",
        )

    verified_user_id = str(current_user.get("user_id") or "").strip()
    caller_role = str(current_user.get("role") or "CUSTOMER").strip().upper()

    # Share the admin-configured daily AI allowance with the dedicated AI endpoints.
    # The existing per-minute and per-IP controls below remain in place as additional protection.
    daily_allowed, daily_limit = ai_planner_service.check_daily_rate_limit(verified_user_id)
    if not daily_allowed:
        log_security_event(
            "CHAT_DAILY_AI_LIMITED",
            verified_user_id,
            caller_role,
            "REJECTED",
            f"Admin-configured daily AI limit ({daily_limit}/day) reached for '{verified_user_id}'",
        )
        raise HTTPException(
            status_code=429,
            detail=f"Your daily AI usage limit of {daily_limit} requests has been reached. Please try again tomorrow.",
        )
    client_ip = req.client.host if (req is not None and getattr(req, "client", None)) else "unknown"

    requested_uid = str(getattr(request, "user_id", "") or "").strip()
    if (
        requested_uid
        and requested_uid.lower() not in _PLACEHOLDER_USER_IDS
        and requested_uid != verified_user_id
        and caller_role not in ("ADMIN", "SUPERADMIN")
    ):
        log_security_event(
            "CHAT_USER_IMPERSONATION_REJECTED",
            verified_user_id,
            caller_role,
            "FORBIDDEN",
            f"Caller '{verified_user_id}' attempted to impersonate user_id '{requested_uid}' on /api/v1/chat",
            ip_address=client_ip,
        )
        raise HTTPException(
            status_code=403,
            detail="Forbidden: You cannot submit chat requests on behalf of another user.",
        )

    message_text = str(getattr(request, "message", "") or "").strip()
    if not message_text:
        raise HTTPException(status_code=422, detail="Message cannot be empty.")
    if len(message_text) > settings.MAX_QUERY_CHARS:
        raise HTTPException(
            status_code=413,
            detail=f"Message exceeds maximum allowed length of {settings.MAX_QUERY_CHARS} characters.",
        )

    per_user_limit = max(1, int(getattr(settings, "CHAT_RATE_LIMIT_PER_MINUTE", 20)))
    per_ip_limit = max(per_user_limit * 2, 30)

    user_allowed, user_rl_unavail = chat_rate_limiter.check_and_increment(
        f"user:{verified_user_id}", limit=per_user_limit, window_seconds=60
    )
    if user_rl_unavail and not user_allowed:
        log_security_event(
            "CHAT_RATE_LIMIT_STORE_UNAVAILABLE",
            verified_user_id,
            caller_role,
            "REJECTED",
            f"Global chat rate-limit store unavailable (fail-closed) for '{verified_user_id}'",
            ip_address=client_ip,
        )
        raise HTTPException(
            status_code=503,
            detail="Rate limit service temporarily unavailable. Please try again shortly.",
        )
    if not user_allowed:
        log_security_event(
            "CHAT_RATE_LIMITED",
            verified_user_id,
            caller_role,
            "REJECTED",
            f"Per-user chat rate limit exceeded for '{verified_user_id}'",
            ip_address=client_ip,
        )
        raise HTTPException(
            status_code=429,
            detail="Rate limit exceeded. Please wait a moment before sending another message.",
        )

    ip_allowed, ip_rl_unavail = chat_rate_limiter.check_and_increment(
        f"ip:{client_ip}", limit=per_ip_limit, window_seconds=60
    )
    if ip_rl_unavail and not ip_allowed:
        log_security_event(
            "CHAT_RATE_LIMIT_STORE_UNAVAILABLE",
            verified_user_id,
            caller_role,
            "REJECTED",
            f"Global per-IP chat rate-limit store unavailable (fail-closed) for '{client_ip}'",
            ip_address=client_ip,
        )
        raise HTTPException(
            status_code=503,
            detail="Rate limit service temporarily unavailable. Please try again shortly.",
        )
    if not ip_allowed:
        log_security_event(
            "CHAT_IP_RATE_LIMITED",
            verified_user_id,
            caller_role,
            "REJECTED",
            f"Per-IP chat rate limit exceeded for '{client_ip}'",
            ip_address=client_ip,
        )
        raise HTTPException(
            status_code=429,
            detail="Too many chat requests from this network. Please try again shortly.",
        )

    if settings.GEMINI_API_KEY and settings.GEMINI_API_KEY.strip():
        hourly_limit = max(1, int(getattr(settings, "GEMINI_USER_HOURLY_LIMIT", 60)))
        gemini_allowed, gemini_rl_unavail = gemini_quota_limiter.check_and_increment(
            f"gemini:{verified_user_id}",
            limit=hourly_limit,
            window_seconds=3600,
        )
        if gemini_rl_unavail:
            # Strict fail-closed policy for paid Gemini API spend
            try:
                log_security_event(
                    "GEMINI_QUOTA_STORE_UNAVAILABLE",
                    verified_user_id,
                    caller_role,
                    "REJECTED",
                    f"Global Gemini quota store unavailable (fail-closed) for '{verified_user_id}'",
                    ip_address=client_ip,
                )
            except Exception:
                pass
            raise HTTPException(
                status_code=503,
                detail="AI quota enforcement service temporarily unavailable. Please try again shortly.",
            )
        if not gemini_allowed:
            log_security_event(
                "GEMINI_QUOTA_EXCEEDED",
                verified_user_id,
                caller_role,
                "REJECTED",
                f"Hourly Gemini chat quota exceeded for '{verified_user_id}'",
                ip_address=client_ip,
            )
            raise HTTPException(
                status_code=429,
                detail="Hourly AI usage quota reached. Please try again later.",
            )

    current_prefs = request.current_preferences.dict() if request.current_preferences else None
    response_data = await ai_service.generate_chat_response_async(
        message=message_text,
        current_prefs=current_prefs,
        user_id=verified_user_id,
    )
    return response_data
