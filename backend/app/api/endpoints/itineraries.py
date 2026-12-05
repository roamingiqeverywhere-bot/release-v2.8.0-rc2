import json
import time
import uuid
from typing import Any, Dict, List, Optional

try:
    from fastapi import APIRouter, Body, Depends, Header, Query
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def patch(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Body(default=None): return default
    def Depends(dependency=None): return dependency
    def Header(default=None): return default
    def Query(default=None, **kwargs): return default

from ...core.auth import HTTPException, decode_jwt_token, log_security_event, require_admin_key
from ...core.cache import cache
from ...core.db import connect

router = APIRouter(prefix="/itineraries", tags=["Itinerary Builder & Published Itineraries"])


def _ensure_table(c) -> None:
    if getattr(c, "dialect", "sqlite") == "postgresql":
        # Production/PostgreSQL schema is managed exclusively by explicit SQL migrations (001-005).
        return
    c.execute("""
    CREATE TABLE IF NOT EXISTS itineraries (
        id TEXT PRIMARY KEY,
        title TEXT NOT NULL,
        destination_id TEXT DEFAULT '',
        destination_name TEXT NOT NULL DEFAULT '',
        package_id TEXT DEFAULT '',
        duration_days INTEGER NOT NULL DEFAULT 1,
        summary TEXT NOT NULL DEFAULT '',
        days_json TEXT NOT NULL DEFAULT '[]',
        cover_image_url TEXT NOT NULL DEFAULT '',
        tags_json TEXT NOT NULL DEFAULT '[]',
        status TEXT NOT NULL DEFAULT 'DRAFT',
        is_published INTEGER NOT NULL DEFAULT 0,
        created_by TEXT NOT NULL DEFAULT 'admin',
        created_at REAL NOT NULL,
        updated_at REAL NOT NULL
    )
    """)


def _is_admin_header(authorization: Optional[str]) -> bool:
    if not authorization or not isinstance(authorization, str):
        return False
    token = authorization.replace("Bearer ", "").strip()
    if not token:
        return False
    try:
        claims = decode_jwt_token(token)
        return str(claims.get("role") or "").upper() in ("ADMIN", "SUPERADMIN")
    except Exception:
        return False


def _normalize_days(raw_days: Any) -> List[Dict[str, Any]]:
    if not isinstance(raw_days, list):
        return []
    normalized: List[Dict[str, Any]] = []
    for idx, item in enumerate(raw_days, start=1):
        if isinstance(item, dict):
            normalized.append({
                "day_number": int(item.get("day_number") or idx),
                "title": str(item.get("title") or f"Day {idx}").strip(),
                "timings": str(item.get("timings") or "").strip(),
                "description": str(item.get("description") or "").strip(),
                "activities": list(item.get("activities") or []),
                "attractions": list(item.get("attractions") or []),
                "travel_instructions": str(item.get("travel_instructions") or "").strip(),
                "meals": str(item.get("meals") or "").strip(),
                "stay_id": str(item.get("stay_id") or "").strip(),
                "stay_name": str(item.get("stay_name") or "").strip(),
                "transport_id": str(item.get("transport_id") or "").strip(),
                "transport_notes": str(item.get("transport_notes") or "").strip(),
            })
        elif isinstance(item, str) and item.strip():
            normalized.append({
                "day_number": idx,
                "title": f"Day {idx}",
                "timings": "",
                "description": item.strip(),
                "activities": [],
                "attractions": [],
                "travel_instructions": "",
                "meals": "",
                "stay_id": "",
                "stay_name": "",
                "transport_id": "",
                "transport_notes": "",
            })
    return normalized


def _row_to_itinerary(row: Any) -> Dict[str, Any]:
    d = dict(row)
    try:
        days = json.loads(d.pop("days_json", "[]") or "[]")
    except Exception:
        days = []
    try:
        tags = json.loads(d.pop("tags_json", "[]") or "[]")
    except Exception:
        tags = []
    d["days"] = days
    d["tags"] = tags
    d["is_published"] = bool(d.get("is_published", 0)) and (d.get("status") or "").upper() == "PUBLISHED"
    return d


@router.get("")
async def list_itineraries(
    destination_id: Optional[str] = Query(default=None),
    destination_name: Optional[str] = Query(default=None),
    package_id: Optional[str] = Query(default=None),
    status: Optional[str] = Query(default=None),
    search: Optional[str] = Query(default=None),
    include_drafts: bool = Query(default=False),
    limit: int = Query(default=50, ge=1, le=200),
    offset: int = Query(default=0, ge=0),
    authorization: Optional[str] = Header(default=None),
):
    destination_id = getattr(destination_id, "default", destination_id)
    destination_name = getattr(destination_name, "default", destination_name)
    package_id = getattr(package_id, "default", package_id)
    status = getattr(status, "default", status)
    search = getattr(search, "default", search)
    include_drafts = getattr(include_drafts, "default", include_drafts)
    limit = getattr(limit, "default", limit)
    offset = getattr(offset, "default", offset)
    allow_drafts = bool(include_drafts) and _is_admin_header(authorization)
    safe_limit = max(1, min(int(limit or 50), 200))
    safe_offset = max(0, int(offset or 0))

    with connect() as c:
        _ensure_table(c)
        where = ["status != 'ARCHIVED'"]
        params: List[Any] = []
        if status and allow_drafts and status.strip().upper() != "ALL":
            where.append("UPPER(status) = ?")
            params.append(status.strip().upper())
        elif not allow_drafts:
            where.append("UPPER(status) = 'PUBLISHED' AND is_published = 1")

        if destination_id and destination_id.strip():
            where.append("destination_id = ?")
            params.append(destination_id.strip())
        if destination_name and destination_name.strip():
            where.append("LOWER(destination_name) LIKE ?")
            params.append(f"%{destination_name.strip().lower()}%")
        if package_id and package_id.strip():
            where.append("package_id = ?")
            params.append(package_id.strip())
        if search and search.strip():
            q = f"%{search.strip().lower()}%"
            where.append("(LOWER(title) LIKE ? OR LOWER(destination_name) LIKE ? OR LOWER(summary) LIKE ?)")
            params.extend([q, q, q])

        where_sql = " AND ".join(where)
        total = c.execute(f"SELECT COUNT(*) FROM itineraries WHERE {where_sql}", tuple(params)).fetchone()[0]
        rows = c.execute(
            f"SELECT * FROM itineraries WHERE {where_sql} ORDER BY updated_at DESC LIMIT ? OFFSET ?",
            tuple(params + [safe_limit, safe_offset]),
        ).fetchall()

    return {
        "status": "SUCCESS",
        "itineraries": [_row_to_itinerary(r) for r in rows],
        "total": int(total),
        "limit": safe_limit,
        "offset": safe_offset,
    }


@router.get("/{itinerary_id}")
async def get_itinerary_detail(
    itinerary_id: str,
    authorization: Optional[str] = Header(default=None),
):
    is_admin = _is_admin_header(authorization)
    with connect() as c:
        _ensure_table(c)
        row = c.execute("SELECT * FROM itineraries WHERE id = ?", (itinerary_id,)).fetchone()
    if not row:
        raise HTTPException(status_code=404, detail="Itinerary not found")
    item = _row_to_itinerary(row)
    if not is_admin and not item["is_published"]:
        raise HTTPException(status_code=404, detail="Published itinerary not found")
    return {"status": "SUCCESS", "itinerary": item}


@router.post("", dependencies=[Depends(require_admin_key)])
async def create_itinerary(
    payload: Dict[str, Any] = Body(...),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    title = str(payload.get("title") or "").strip()
    if not title:
        raise HTTPException(status_code=422, detail="Itinerary title is required")

    days = _normalize_days(payload.get("days") or [])
    duration_days = max(1, int(payload.get("duration_days") or len(days) or 1))
    status = str(payload.get("status") or ("PUBLISHED" if payload.get("is_published") else "DRAFT")).strip().upper()
    if status not in ("DRAFT", "PUBLISHED", "ARCHIVED"):
        raise HTTPException(status_code=422, detail="status must be DRAFT, PUBLISHED, or ARCHIVED")
    is_published = 1 if status == "PUBLISHED" else 0

    itinerary_id = str(payload.get("id") or "").strip() or f"itin_{uuid.uuid4().hex[:10]}"
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    now = time.time()

    with connect() as c:
        _ensure_table(c)
        dest_id = str(payload.get("destination_id") or "").strip()
        dest_name = str(payload.get("destination_name") or "").strip()
        if dest_id and not dest_name:
            drow = c.execute("SELECT name FROM destinations WHERE id = ?", (dest_id,)).fetchone()
            if drow:
                dest_name = drow["name"]
        existing = c.execute("SELECT created_at FROM itineraries WHERE id = ?", (itinerary_id,)).fetchone()
        created_at = existing["created_at"] if existing else now
        c.execute(
            """
            INSERT OR REPLACE INTO itineraries (
                id, title, destination_id, destination_name, package_id, duration_days,
                summary, days_json, cover_image_url, tags_json, status, is_published,
                created_by, created_at, updated_at
            ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,
            (
                itinerary_id,
                title,
                dest_id,
                dest_name,
                str(payload.get("package_id") or "").strip(),
                duration_days,
                str(payload.get("summary") or "").strip(),
                json.dumps(days, ensure_ascii=False),
                str(payload.get("cover_image_url") or "").strip(),
                json.dumps(payload.get("tags") or [], ensure_ascii=False),
                status,
                is_published,
                actor_id,
                created_at,
                now,
            ),
        )
        saved = c.execute("SELECT * FROM itineraries WHERE id = ?", (itinerary_id,)).fetchone()

    cache.clear()
    log_security_event(
        "ITINERARY_SAVED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Saved itinerary {itinerary_id} ({title}, status={status})",
        target_resource_id=itinerary_id,
    )
    return {"status": "SUCCESS", "itinerary": _row_to_itinerary(saved)}


@router.put("/{itinerary_id}", dependencies=[Depends(require_admin_key)])
async def update_itinerary(
    itinerary_id: str,
    payload: Dict[str, Any] = Body(...),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    with connect() as c:
        _ensure_table(c)
        existing = c.execute("SELECT * FROM itineraries WHERE id = ?", (itinerary_id,)).fetchone()
    if not existing:
        raise HTTPException(status_code=404, detail="Itinerary not found")
    merged = {**_row_to_itinerary(existing), **payload, "id": itinerary_id}
    return await create_itinerary(merged, admin_auth=admin_auth)


@router.patch("/{itinerary_id}/status", dependencies=[Depends(require_admin_key)])
async def update_itinerary_status(
    itinerary_id: str,
    payload: Dict[str, Any] = Body(...),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    new_status = str(payload.get("status") or "").strip().upper()
    if new_status not in ("DRAFT", "PUBLISHED", "ARCHIVED"):
        raise HTTPException(status_code=422, detail="status must be DRAFT, PUBLISHED, or ARCHIVED")
    is_pub = 1 if new_status == "PUBLISHED" else 0
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"

    with connect() as c:
        _ensure_table(c)
        existing = c.execute("SELECT id FROM itineraries WHERE id = ?", (itinerary_id,)).fetchone()
        if not existing:
            raise HTTPException(status_code=404, detail="Itinerary not found")
        c.execute(
            "UPDATE itineraries SET status = ?, is_published = ?, updated_at = ? WHERE id = ?",
            (new_status, is_pub, time.time(), itinerary_id),
        )
        updated = c.execute("SELECT * FROM itineraries WHERE id = ?", (itinerary_id,)).fetchone()

    cache.clear()
    log_security_event(
        "ITINERARY_STATUS_CHANGED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Itinerary {itinerary_id} -> {new_status}",
        target_resource_id=itinerary_id,
    )
    return {"status": "SUCCESS", "itinerary": _row_to_itinerary(updated)}


@router.delete("/{itinerary_id}", dependencies=[Depends(require_admin_key)])
async def delete_itinerary(
    itinerary_id: str,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    with connect() as c:
        _ensure_table(c)
        existing = c.execute("SELECT id FROM itineraries WHERE id = ?", (itinerary_id,)).fetchone()
        if not existing:
            raise HTTPException(status_code=404, detail="Itinerary not found")
        c.execute("DELETE FROM itineraries WHERE id = ?", (itinerary_id,))
    cache.clear()
    log_security_event(
        "ITINERARY_DELETED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Deleted itinerary {itinerary_id}",
        target_resource_id=itinerary_id,
    )
    return {"status": "SUCCESS", "deleted_id": itinerary_id}
