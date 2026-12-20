"""Persistent marketplace service availability controls.

Public clients can read enabled flags. Only authenticated administrators can update them.
Provider credentials are intentionally not stored here.
"""
import json
import time
from typing import Any, Dict
try:
    from fastapi import APIRouter, Depends, HTTPException
    from pydantic import BaseModel
except ImportError:
    class APIRouter:
        def __init__(self,*a,**k): pass
        def get(self,*a,**k): return lambda f:f
        def put(self,*a,**k): return lambda f:f
    class HTTPException(Exception):
        def __init__(self,status_code,detail=""): super().__init__(detail); self.status_code=status_code; self.detail=detail
    class BaseModel:
        def __init__(self,**data):
            for k,v in data.items(): setattr(self,k,v)
        def dict(self): return self.__dict__
    def Depends(x): return x
from ...core.db import connect
from ...core.auth import require_admin_key

router = APIRouter(prefix="/services", tags=["Marketplace Service Controls"])
DEFAULTS = {
    "group": True, "packages": True, "bus": True, "stays": True,
    "trains": True, "flights": True, "activities": True,
}
SETTING_KEY = "marketplace_service_controls"

def is_service_enabled(key: str) -> bool:
    """Fail closed only for explicitly disabled flags; legacy installs remain enabled."""
    with connect() as c:
        return bool(_read(c).get(key, True))

class ServiceControlsUpdate(BaseModel):
    services: Dict[str, bool]

def _read(c):
    row = c.execute("SELECT value_json FROM platform_settings WHERE key=?", (SETTING_KEY,)).fetchone()
    value = {}
    if row:
        try: value = json.loads(row["value_json"] or "{}")
        except (TypeError, ValueError): value = {}
    configured = value.get("services") if isinstance(value, dict) else {}
    result = dict(DEFAULTS)
    if isinstance(configured, dict):
        for key in DEFAULTS:
            if isinstance(configured.get(key), bool):
                result[key] = configured[key]
    return result

@router.get("/public")
async def get_public_service_controls():
    with connect() as c:
        services = _read(c)
    return {"services": services, "updated_at": None}

@router.get("")
async def get_admin_service_controls(admin=Depends(require_admin_key)):
    with connect() as c:
        services = _read(c)
        row = c.execute("SELECT updated_at FROM platform_settings WHERE key=?", (SETTING_KEY,)).fetchone()
    return {"services": services, "updated_at": row["updated_at"] if row else None}

@router.put("")
async def update_admin_service_controls(body: ServiceControlsUpdate, admin=Depends(require_admin_key)):
    supplied = body.services or {}
    unknown = sorted(set(supplied) - set(DEFAULTS))
    if unknown:
        raise HTTPException(status_code=422, detail="Unknown service keys: " + ", ".join(unknown))
    if any(not isinstance(v, bool) for v in supplied.values()):
        raise HTTPException(status_code=422, detail="Every service value must be true or false")
    with connect() as c:
        services = _read(c)
        services.update(supplied)
        c.execute(
            "INSERT OR REPLACE INTO platform_settings (key, value_json, updated_at) VALUES (?, ?, ?)",
            (SETTING_KEY, json.dumps({"services": services}, separators=(",", ":")), time.time()),
        )
    return {"status": "SUCCESS", "services": services}
