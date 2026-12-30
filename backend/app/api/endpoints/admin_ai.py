"""Admin-managed AI behaviour settings. Provider credentials remain in Secret Manager/env."""
import json
import time
from typing import Any, Dict, Optional

try:
    from fastapi import APIRouter, Depends, HTTPException
    from pydantic import BaseModel, Field
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
    def Depends(dep=None): return dep
    class HTTPException(Exception):
        def __init__(self, status_code=400, detail=""):
            super().__init__(detail)
            self.status_code, self.detail = status_code, detail
    class BaseModel:
        def __init__(self, **kwargs):
            for k, v in kwargs.items(): setattr(self, k, v)
    def Field(default=None, **kwargs): return default

from ...core.auth import require_admin_key, log_security_event
from ...core.config import settings
from ...core.db import connect, connect_write_tx

router = APIRouter(prefix="/admin/ai", tags=["Admin AI Configuration"])
CONFIG_KEY = "ai_assistant_config"
DEFAULTS = {
    "enabled": True,
    "primary_provider": "openai",
    "fallback_provider": "gemini",
    "openai_model": getattr(settings, "OPENAI_MODEL", "") or "gpt-6-luna",
    "gemini_model": "gemini-1.5-flash",
    "temperature": 0.3,
    "max_output_tokens": 1200,
    "daily_limit_per_user": 20,
    "system_instructions": (
        "You are RoamingIQ's travel assistant. Ground package names, prices, availability, "
        "and booking status in current backend data. Never invent inventory or confirm payments. "
        "Ask concise clarifying questions when essential details are missing."
    ),
    "require_admin_approval_for_publish": True,
    "allow_ai_package_drafts": True,
}

class AiConfigUpdate(BaseModel):
    enabled: Optional[bool] = None
    primary_provider: Optional[str] = None
    fallback_provider: Optional[str] = None
    openai_model: Optional[str] = None
    gemini_model: Optional[str] = None
    temperature: Optional[float] = None
    max_output_tokens: Optional[int] = None
    daily_limit_per_user: Optional[int] = None
    system_instructions: Optional[str] = None
    require_admin_approval_for_publish: Optional[bool] = None
    allow_ai_package_drafts: Optional[bool] = None

def _load_config() -> Dict[str, Any]:
    with connect() as c:
        row = c.execute("SELECT value_json FROM platform_settings WHERE key=?", (CONFIG_KEY,)).fetchone()
    saved = {}
    if row and row["value_json"]:
        try: saved = json.loads(row["value_json"])
        except (TypeError, ValueError): saved = {}
    return {**DEFAULTS, **saved}

def _public_config() -> Dict[str, Any]:
    cfg = _load_config()
    return {
        **cfg,
        "credentials": {
            "openai_configured": bool((getattr(settings, "OPENAI_API_KEY", "") or "").strip()),
            "gemini_configured": bool((settings.GEMINI_API_KEY or "").strip()),
            "secrets_managed_outside_admin_api": True,
        },
    }

@router.get("/config")
async def get_ai_config(admin_auth: Dict[str, Any] = Depends(require_admin_key)):
    return {"status": "SUCCESS", "config": _public_config()}

@router.put("/config")
async def update_ai_config(body: AiConfigUpdate, admin_auth: Dict[str, Any] = Depends(require_admin_key)):
    current = _load_config()
    patch = body.dict(exclude_unset=True) if hasattr(body, "dict") else body.__dict__
    allowed = {"openai", "gemini", "local"}
    if "primary_provider" in patch and patch["primary_provider"] not in allowed:
        raise HTTPException(status_code=422, detail="Unsupported primary AI provider.")
    if "fallback_provider" in patch and patch["fallback_provider"] not in allowed:
        raise HTTPException(status_code=422, detail="Unsupported fallback AI provider.")
    if "temperature" in patch and not 0 <= patch["temperature"] <= 1:
        raise HTTPException(status_code=422, detail="Temperature must be between 0 and 1.")
    if "max_output_tokens" in patch and not 128 <= patch["max_output_tokens"] <= 8192:
        raise HTTPException(status_code=422, detail="Output token limit must be between 128 and 8192.")
    if "daily_limit_per_user" in patch and not 1 <= patch["daily_limit_per_user"] <= 200:
        raise HTTPException(status_code=422, detail="Daily limit must be between 1 and 200.")
    if "system_instructions" in patch and len(patch["system_instructions"]) > 12000:
        raise HTTPException(status_code=422, detail="System instructions are limited to 12,000 characters.")
    current.update(patch)
    now = time.time()
    with connect_write_tx() as c:
        c.execute(
            "INSERT INTO platform_settings (key, value_json, updated_at) VALUES (?, ?, ?) "
            "ON CONFLICT(key) DO UPDATE SET value_json=excluded.value_json, updated_at=excluded.updated_at",
            (CONFIG_KEY, json.dumps(current, ensure_ascii=False), now),
        )
    actor = str(admin_auth.get("user_id") or admin_auth.get("admin_id") or "admin")
    log_security_event("ADMIN_AI_CONFIG_UPDATED", actor, "ADMIN", "SUCCESS", "Updated AI assistant configuration")
    return {"status": "SUCCESS", "config": _public_config()}
