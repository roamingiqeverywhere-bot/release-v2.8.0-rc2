import asyncio
import json
import time
from typing import List, Dict, Any, Optional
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

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)

from ...services.destination_service import destination_service
from ...core.db import connect, connect_write_tx, lock_row_clause
from ...core.cache import cache
from ...core.auth import (
    HTTPException,
    get_current_user,
    require_admin_key,
    check_owner_or_admin,
    decode_jwt_token,
    log_security_event,
)

router = APIRouter(prefix="/destinations", tags=["Destinations & Subscriptions"])


class SavedItemToggleRequest(BaseModel):
    item_id: str
    item_type: str  # DESTINATION, PACKAGE, ACTIVITY, STAY
    title: Optional[str] = ""
    subtitle: Optional[str] = ""
    image_url: Optional[str] = ""
    price_label: Optional[str] = ""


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


@router.get("")
async def list_destinations_endpoint(
    search: Optional[str] = Query(default=None),
    category: Optional[str] = Query(default=None),
    status: Optional[str] = Query(default=None),
    include_drafts: bool = Query(default=False),
    page: Optional[int] = Query(default=None, ge=1),
    limit: int = Query(default=50, ge=1, le=200),
    offset: int = Query(default=0, ge=0),
    authorization: Optional[str] = Header(default=None),
):
    """
    Returns DB-backed destinations.
    Public callers only see PUBLISHED destinations; authenticated Admins may pass include_drafts=true.
    Supports server-side search, category filtering, and pagination via page/limit or offset/limit.
    """
    search = getattr(search, "default", search)
    category = getattr(category, "default", category)
    status = getattr(status, "default", status)
    include_drafts = getattr(include_drafts, "default", include_drafts)
    page = getattr(page, "default", page)
    limit = getattr(limit, "default", limit)
    offset = getattr(offset, "default", offset)
    allow_drafts = bool(include_drafts) and _is_admin_header(authorization)
    effective_status = status if allow_drafts else None
    effective_offset = ((page - 1) * limit) if page is not None else offset
    items, _ = destination_service.list_destinations(
        include_drafts=allow_drafts,
        status=effective_status,
        category=category,
        search=search,
        limit=limit,
        offset=effective_offset,
    )
    return items


@router.get("/catalog")
async def list_destinations_catalog(
    search: Optional[str] = Query(default=None),
    category: Optional[str] = Query(default=None),
    page: int = Query(default=1, ge=1),
    limit: int = Query(default=20, ge=1, le=100),
):
    """Paginated Explore catalog with server-side search, category filtering, and total count."""
    safe_page = max(1, int(page or 1))
    safe_limit = max(1, min(int(limit or 20), 100))
    offset = (safe_page - 1) * safe_limit
    items, total = await asyncio.to_thread(destination_service.list_destinations,
        include_drafts=False,
        category=category,
        search=search,
        limit=safe_limit,
        offset=offset,
    )
    return {
        "status": "SUCCESS",
        "destinations": items,
        "total": total,
        "page": safe_page,
        "limit": safe_limit,
        "has_more": (offset + len(items)) < total,
    }



@router.get("/places/search")
async def search_destination_places(
    q: str = Query(default="", min_length=1, max_length=120),
    limit: int = Query(default=50, ge=1, le=100),
):
    """Search published destination and curated attraction records from the database."""
    query = str(getattr(q, "default", q) or "").strip()
    if len(query) < 2:
        return {"status": "SUCCESS", "query": query, "results": [], "total": 0}
    safe_limit = max(1, min(int(getattr(limit, "default", limit) or 50), 100))
    destinations, _ = await asyncio.to_thread(destination_service.list_destinations,
        include_drafts=False, include_guide=True, prefer_exact_place=True, search=query, limit=safe_limit, offset=0
    )
    results = []
    needle = query.casefold()
    for full in destinations:
        guide = full.get("guide") if isinstance(full.get("guide"), dict) else {}
        results.append({
            "type": "destination", "id": full.get("id"), "name": full.get("name"),
            "state": full.get("state"), "country": full.get("country"),
            "latitude": full.get("latitude"), "longitude": full.get("longitude"),
            "location_label": ", ".join(x for x in [full.get("state"), full.get("country")] if x),
            "description": full.get("description") or full.get("overview") or "",
            "image_url": full.get("cover_image_url"), "overview": full.get("overview"),
        })
        attractions = guide.get("rich_attractions") if isinstance(guide, dict) else []
        for attraction in attractions if isinstance(attractions, list) else []:
            if not isinstance(attraction, dict):
                continue
            searchable = " ".join(str(attraction.get(k) or "") for k in (
                "name", "category", "description", "location_label", "map_query"
            )).casefold()
            if needle not in searchable and needle not in str(full.get("name") or "").casefold():
                continue
            results.append({
                "type": "attraction", "id": attraction.get("id") or attraction.get("name"),
                "name": attraction.get("name") or "Attraction",
                "category": attraction.get("category") or "",
                "destination_id": full.get("id"), "destination_name": full.get("name"),
                "state": full.get("state"), "country": full.get("country"),
                "latitude": attraction.get("latitude", attraction.get("lat")),
                "longitude": attraction.get("longitude", attraction.get("lng")),
                "location_label": attraction.get("location_label") or "",
                "map_query": attraction.get("map_query") or "",
                "description": attraction.get("description") or "",
                "image_url": attraction.get("image_url") or "",
                "visit_duration": attraction.get("visit_duration") or "",
                "entry_fee": attraction.get("entry_fee") or "",
                "opening_hours": attraction.get("opening_hours") or "",
                "best_time": attraction.get("best_time") or "",
                "details": attraction,
            })
            if len(results) >= safe_limit:
                break
        if len(results) >= safe_limit:
            break
    return {"status": "SUCCESS", "query": query, "results": results[:safe_limit], "total": len(results)}


@router.post("/admin/seed-android", dependencies=[Depends(require_admin_key)])
async def admin_seed_android_destinations(admin_auth: Dict[str, Any] = Depends(require_admin_key)):
    """Idempotently import the Android app's curated destination records and day-wise guides."""
    from ....scripts.seed_android_curated_destinations import seed_android_curated_destinations
    result = seed_android_curated_destinations()
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event("ANDROID_DESTINATIONS_IMPORTED", actor_id, "ADMIN", "SUCCESS",
                       f"Imported {result.get('imported_count', 0)} Android destination guides")
    return result


@router.get("/guides/public/{dest_id}")
async def get_public_destination_guide(dest_id: str):
    """Return published editorial destination information; personal itinerary features remain subscription-gated."""
    destination = await asyncio.to_thread(destination_service.get_by_id_or_slug, dest_id, include_drafts=False, include_guide=True)
    if not destination:
        raise HTTPException(status_code=404, detail="Published destination guide not found.")
    # Allow-list public editorial fields in BOTH representations of the guide.
    allowed = ("description", "tagline", "highlights", "best_time_to_visit", "duration", "safety_tips")
    full = destination.get("guide") or {}
    public = {k: v for k, v in full.items() if k in allowed}
    # Discovery stays free; do not send the detailed planning payload to browsers
    # without an active pass. Keep essential safety information available to all.
    attraction_fields = ("id", "name", "category", "description", "location_label",
                         "image_url", "image_attribution", "image_caption", "image_license_url",
                         "image_source_url", "image_rights", "map_query", "latitude", "longitude",
                         "lat", "lng", "lon")
    public["rich_attractions"] = [
        {k: a[k] for k in attraction_fields if k in a}
        for a in (full.get("rich_attractions") or []) if isinstance(a, dict)
    ]
    return {"status": "SUCCESS", "destination": {**destination, "guide": public}, "guide": public}


@router.get("/guides/{dest_id}")
async def get_paid_destination_guide(dest_id: str, current_user: Dict[str, Any] = Depends(get_current_user)):
    """Detailed curated itineraries are available only to active itinerary-pass holders or admins."""
    user_id = str(current_user.get("user_id") or "").strip()
    role = str(current_user.get("role") or "").upper()
    allowed = role in ("ADMIN", "SUPERADMIN")
    if not allowed:
        if not user_id:
            raise HTTPException(status_code=401, detail="Sign in to access destination itineraries.")
        now = time.time()
        with connect() as c:
            sub = c.execute("SELECT status, expires_at FROM user_subscriptions WHERE user_id=?", (user_id,)).fetchone()
            if sub:
                item = dict(sub)
                allowed = str(item.get("status") or "").upper() == "ACTIVE" and float(item.get("expires_at") or 0) > now
            if not allowed:
                rows = c.execute("SELECT plan_id, granted_at FROM membership_entitlements WHERE user_id=? AND UPPER(status)='ACTIVE'", (user_id,)).fetchall()
                fallback_days = {"plan_daily": 1, "plan_monthly": 30, "plan_six_month": 180, "plan_yearly": 365}
                for row in rows:
                    item = dict(row)
                    plan = c.execute("SELECT duration_days FROM membership_plans WHERE plan_id=?", (item.get("plan_id"),)).fetchone()
                    days = int(plan["duration_days"] if plan else fallback_days.get(str(item.get("plan_id") or ""), 0))
                    if days > 0 and float(item.get("granted_at") or 0) + days * 86400 > now:
                        allowed = True
                        break
    if not allowed:
        raise HTTPException(status_code=403, detail="An active RoamingIQ itinerary pass is required to unlock the full destination guide.")
    destination = destination_service.get_by_id_or_slug(dest_id, include_drafts=role in ("ADMIN", "SUPERADMIN"), include_guide=True)
    if not destination:
        raise HTTPException(status_code=404, detail="Published destination guide not found.")
    return {"status": "SUCCESS", "destination": destination, "guide": destination.get("guide") or {}}


@router.post("/admin/seed-india", dependencies=[Depends(require_admin_key)])
async def admin_seed_india_destinations(
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    """Admin-only endpoint to seed the 30 popular India destinations idempotently."""
    from ....scripts.seed_destinations import seed_30_india_destinations
    count = seed_30_india_destinations()
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event(
        "DESTINATIONS_SEEDED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Seeded {count} curated India destinations",
    )
    return {"status": "SUCCESS", "seeded_count": count}


@router.get("/admin/list", dependencies=[Depends(require_admin_key)])
async def admin_list_destinations(
    search: Optional[str] = Query(default=None),
    category: Optional[str] = Query(default=None),
    status: Optional[str] = Query(default=None),
    limit: int = Query(default=50, ge=1, le=200),
    offset: int = Query(default=0, ge=0),
):
    items, total = await asyncio.to_thread(destination_service.list_destinations,
        include_drafts=True,
        status=status,
        category=category,
        search=search,
        limit=limit,
        offset=offset,
    )
    return {
        "status": "SUCCESS",
        "destinations": items,
        "total": total,
        "limit": limit,
        "offset": offset,
    }



def _needs_attraction_photo(attraction):
    url = str(attraction.get("image_url") or "").strip()
    return (not url.lower().startswith("https://") or "unsplash" in url.lower()
            or attraction.get("image_rights") == "AI_GENERATED"
            or "/ai-illustrations/" in url.lower())


def _photo_fields(attraction):
    return {k: attraction[k] for k in (
        "image_url", "image_attribution", "image_caption", "image_source_url",
        "image_license_url", "image_rights"
    ) if k in attraction}


@router.get("/admin/attraction-photos", dependencies=[Depends(require_admin_key)])
def admin_attraction_photos(
    search: str = Query(default="", max_length=150),
    needs_photo: bool = Query(default=True),
    limit: int = Query(default=20, ge=1, le=100),
    offset: int = Query(default=0, ge=0),
):
    """One live, paginated queue; never depend on third-party image searches."""
    with connect() as c:
        rows = c.execute("SELECT id, slug, name, guide_json FROM destinations ORDER BY name, slug, id").fetchall()
    items = []
    needle = search.strip().casefold()
    pending = total = 0
    for row in rows:
        d = dict(row)
        try:
            guide = json.loads(d["guide_json"] or "{}")
        except (ValueError, TypeError):
            continue
        attractions = guide.get("rich_attractions", []) if isinstance(guide, dict) else []
        if not isinstance(attractions, list):
            continue
        for a in attractions:
            if not isinstance(a, dict) or not a.get("id"):
                continue
            missing = _needs_attraction_photo(a)
            total += 1
            pending += int(missing)
            if needs_photo and not missing:
                continue
            if needle and needle not in " ".join(str(x or "") for x in (
                d["name"], d["slug"], a.get("name"), a.get("location_label"), a.get("map_query")
            )).casefold():
                continue
            items.append({"destination_id": d["id"], "destination": d["name"],
                          "slug": d["slug"], "attraction_id": a["id"],
                          "name": a.get("name"), "location": a.get("location_label"),
                          "map_query": a.get("map_query"), "needs_photo": missing,
                          **_photo_fields(a), "image_gallery": a.get("image_gallery") or []})
    return {"items": items[offset:offset + limit], "total": len(items),
            "pending": pending, "catalogue_total": total}


@router.patch("/admin/attraction-photos/{dest_id}/{attraction_id}",
              dependencies=[Depends(require_admin_key)])
def save_admin_attraction_photos(
    dest_id: str, attraction_id: str, payload: Dict[str, Any] = Body(...),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    """Attach approved admin uploads only; preserve unrelated guide content."""
    asset_ids = payload.get("asset_ids")
    if (not isinstance(asset_ids, list) or not 1 <= len(asset_ids) <= 5
            or any(not isinstance(x, str) or not x or len(x) > 128 for x in asset_ids)
            or len(set(asset_ids)) != len(asset_ids)):
        raise HTTPException(status_code=422, detail="Upload one to five distinct photos.")
    if payload.get("rights_confirmed") is not True:
        raise HTTPException(status_code=422, detail="Confirm permission to publish these photographs.")
    attribution = str(payload.get("attribution") or "").strip()
    caption = str(payload.get("caption") or "").strip()
    license_url = str(payload.get("license_url") or "").strip()
    mode = payload.get("mode", "replace")
    expected = payload.get("expected_image_url")
    if not attribution or len(attribution) > 300 or len(caption) > 500 or len(license_url) > 1000:
        raise HTTPException(status_code=422, detail="Enter a photo credit and valid caption.")
    if license_url and not license_url.startswith("https://"):
        raise HTTPException(status_code=422, detail="Use an HTTPS license link or leave it blank.")
    if mode not in ("replace", "append") or not isinstance(expected, str):
        raise HTTPException(status_code=422, detail="Choose a valid photo action and current image.")
    with connect_write_tx() as c:
        row = c.execute("SELECT guide_json FROM destinations WHERE id=?" + lock_row_clause(c), (dest_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Destination not found.")
        guide = json.loads(row["guide_json"] or "{}")
        attractions = guide.get("rich_attractions", []) if isinstance(guide, dict) else []
        matches = [a for a in attractions if isinstance(a, dict) and a.get("id") == attraction_id]
        if len(matches) != 1:
            raise HTTPException(status_code=409, detail="Attraction missing or ambiguous; refresh the catalogue.")
        a = matches[0]
        if str(a.get("image_url") or "") != expected:
            raise HTTPException(status_code=409, detail="Photo changed since you opened this record. Refresh and retry.")
        uploaded = []
        for asset_id in asset_ids:
            asset = c.execute(
                "SELECT secure_url, resource_type, uploader_role, approval_status, target_entity_type, target_entity_id "
                "FROM media_assets WHERE id=?", (asset_id,)
            ).fetchone()
            if (not asset or asset["resource_type"] != "image"
                    or asset["uploader_role"] not in ("ADMIN", "SUPERADMIN")
                    or asset["approval_status"] != "APPROVED"
                    or asset["target_entity_type"] != "attraction"
                    or asset["target_entity_id"] != dest_id
                    or not str(asset["secure_url"]).startswith("https://")):
                raise HTTPException(status_code=422, detail="Use approved image uploads for this destination.")
            uploaded.append({"image_url": asset["secure_url"], "image_source_url": asset["secure_url"],
                             "image_attribution": attribution, "image_caption": caption,
                             "image_license_url": license_url, "image_rights": "ADMIN_CONFIRMED"})
        gallery = a.get("image_gallery") or []
        if not isinstance(gallery, list) or any(not isinstance(p, dict) for p in gallery):
            raise HTTPException(status_code=409, detail="Existing gallery needs editorial review.")
        gallery = list(gallery)
        if mode == "replace" or _needs_attraction_photo(a):
            old = _photo_fields(a)
            if old.get("image_url"):
                a["previous_image_url"] = old["image_url"]
                a["previous_image_metadata"] = old
                if not _needs_attraction_photo(a):
                    gallery.insert(0, old)
            a.update(uploaded.pop(0))
        gallery.extend(uploaded)
        unique = {}
        for p in gallery:
            url = p.get("image_url")
            if url and url != a.get("image_url"):
                unique.setdefault(url, p)
        if len(unique) > 12:
            raise HTTPException(status_code=422, detail="Attraction gallery supports up to 12 additional photos.")
        a["image_gallery"] = list(unique.values())
        c.execute("UPDATE destinations SET guide_json=?, updated_at=? WHERE id=?",
                  (json.dumps(guide, ensure_ascii=False), time.time(), dest_id))
    cache.clear()
    actor = admin_auth.get("sub") or admin_auth.get("user_id") or "admin"
    log_security_event("ATTRACTION_PHOTOS_UPDATED", actor, "ADMIN", "SUCCESS",
                       f"Updated attraction {attraction_id} ({len(asset_ids)} uploads)", target_resource_id=dest_id)
    return {"status": "SUCCESS", "attraction_id": attraction_id,
            **_photo_fields(a), "image_gallery": a["image_gallery"]}


@router.post("", dependencies=[Depends(require_admin_key)])
async def create_or_upsert_destination_endpoint(
    payload: Dict[str, Any] = Body(...),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    try:
        saved = destination_service.upsert_destination(payload)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event(
        "DESTINATION_SAVED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Saved destination {saved['id']} ({saved['name']}, status={saved['status']})",
        target_resource_id=saved["id"],
    )
    return {"status": "SUCCESS", "destination": saved}


@router.get("/saved/me")
async def get_my_saved_items(current_user: Dict[str, Any] = Depends(get_current_user)):
    uid = current_user.get("user_id")
    with connect() as c:
        rows = c.execute(
            "SELECT * FROM saved_items WHERE user_id=? ORDER BY created_at DESC",
            (uid,),
        ).fetchall()
    return {"status": "SUCCESS", "items": [dict(r) for r in rows]}


@router.post("/saved/toggle")
async def toggle_saved_item(
    body: SavedItemToggleRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    uid = current_user.get("user_id")
    item_id = body.item_id.strip()
    item_type = body.item_type.strip().upper()
    if not item_id or not item_type:
        raise HTTPException(status_code=422, detail="item_id and item_type are required")

    with connect() as c:
        existing = c.execute(
            "SELECT 1 FROM saved_items WHERE user_id=? AND item_id=? AND item_type=?",
            (uid, item_id, item_type),
        ).fetchone()
        if existing:
            c.execute(
                "DELETE FROM saved_items WHERE user_id=? AND item_id=? AND item_type=?",
                (uid, item_id, item_type),
            )
            saved = False
        else:
            c.execute("""
                INSERT OR REPLACE INTO saved_items (user_id, item_id, item_type, title, subtitle, image_url, price_label, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """, (
                uid,
                item_id,
                item_type,
                body.title or "",
                body.subtitle or "",
                body.image_url or "",
                body.price_label or "",
                time.time(),
            ))
            saved = True
        rows = c.execute(
            "SELECT * FROM saved_items WHERE user_id=? ORDER BY created_at DESC",
            (uid,),
        ).fetchall()

    return {
        "status": "SUCCESS",
        "saved": saved,
        "item_id": item_id,
        "item_type": item_type,
        "items": [dict(r) for r in rows],
    }


@router.get("/allowance/{user_id}")
async def get_user_allowance(
    user_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    if isinstance(current_user, dict):
        check_owner_or_admin(user_id, current_user)
    with connect() as c:
        unlocked_rows = c.execute("SELECT destination_id FROM user_unlocks WHERE user_id=?", (user_id,)).fetchall()
        unlocked_destinations = [r["destination_id"] for r in unlocked_rows]
        unlocked_count = len(unlocked_destinations)
        sub = c.execute("SELECT * FROM user_subscriptions WHERE user_id=? AND status='ACTIVE' AND expires_at > ?", (user_id, time.time())).fetchone()
        has_active_sub = bool(sub)

    free_limit = 50
    remaining_free = max(0, free_limit - unlocked_count)

    return {
        "user_id": user_id,
        "free_limit": free_limit,
        "unlocked_count": unlocked_count,
        "remaining_free": remaining_free,
        "unlocked_destinations": unlocked_destinations,
        "has_active_subscription": has_active_sub,
        "subscription_details": dict(sub) if sub else None
    }


@router.post("/unlock")
async def unlock_destination(
    payload: Dict[str, Any] = Body(...),
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    caller_uid = current_user.get("user_id") if isinstance(current_user, dict) else None
    user_id = (payload.get("user_id") or caller_uid or "").strip()
    destination_id = (payload.get("destination_id") or "").strip()
    if not user_id or not destination_id:
        raise HTTPException(status_code=400, detail="user_id and destination_id are required")
    if isinstance(current_user, dict):
        check_owner_or_admin(user_id, current_user)

    with connect() as c:
        already = c.execute("SELECT 1 FROM user_unlocks WHERE user_id=? AND destination_id=?", (user_id, destination_id)).fetchone()
        if already:
            return {"status": "SUCCESS", "message": "Destination already unlocked.", "unlocked": True}

        unlocked_count = c.execute("SELECT COUNT(*) FROM user_unlocks WHERE user_id=?", (user_id,)).fetchone()[0]
        sub = c.execute("SELECT * FROM user_subscriptions WHERE user_id=? AND status='ACTIVE' AND expires_at > ?", (user_id, time.time())).fetchone()
        has_active_sub = bool(sub)

        if unlocked_count >= 50 and not has_active_sub:
            raise HTTPException(status_code=403, detail="Free 50 itinerary unlock limit reached. Active subscription required for further unlocks.")

        c.execute("INSERT OR IGNORE INTO user_unlocks (user_id, destination_id, unlocked_at) VALUES (?, ?, ?)", (user_id, destination_id, time.time()))

    return {
        "status": "SUCCESS",
        "message": f"Successfully unlocked destination {destination_id}",
        "unlocked": True,
        "remaining_free": max(0, 50 - (unlocked_count + 1))
    }


@router.get("/subscriptions/status/{user_id}")
async def get_subscription_status(
    user_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    if isinstance(current_user, dict):
        check_owner_or_admin(user_id, current_user)
    with connect() as c:
        sub = c.execute("SELECT * FROM user_subscriptions WHERE user_id=? AND status='ACTIVE' AND expires_at > ?", (user_id, time.time())).fetchone()
        return {
            "user_id": user_id,
            "has_active_subscription": bool(sub),
            "subscription": dict(sub) if sub else None
        }


@router.post("/subscriptions/purchase", dependencies=[Depends(require_admin_key)])
async def purchase_subscription(payload: Dict[str, Any] = Body(...)):
    user_id = payload.get("user_id")
    plan_id = payload.get("plan_id", "monthly_unlimited")
    duration_days = int(payload.get("duration_days", 30))
    if not user_id:
        raise HTTPException(status_code=400, detail="user_id is required")

    expires_at = time.time() + (duration_days * 86400)
    with connect() as c:
        c.execute("""
            INSERT OR REPLACE INTO user_subscriptions (user_id, plan_id, status, expires_at, created_at)
            VALUES (?, ?, 'ACTIVE', ?, ?)
        """, (user_id, plan_id, expires_at, time.time()))

    return {
        "status": "SUCCESS",
        "user_id": user_id,
        "plan_id": plan_id,
        "expires_at": expires_at,
        "message": f"Successfully activated plan {plan_id} for {duration_days} days."
    }


@router.get("/{dest_id}/preview", dependencies=[Depends(require_admin_key)])
async def preview_destination_endpoint(dest_id: str):
    dest = destination_service.get_by_id_or_slug(dest_id, include_drafts=True)
    if not dest:
        raise HTTPException(status_code=404, detail="Destination not found")
    deps = destination_service.check_dependencies(dest["id"])
    return {"status": "SUCCESS", "preview": dest, "linked_counts": deps}


@router.patch("/{dest_id}/status", dependencies=[Depends(require_admin_key)])
async def update_destination_status_endpoint(
    dest_id: str,
    payload: Dict[str, Any] = Body(...),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    new_status = str(payload.get("status") or "").strip().upper()
    try:
        updated = destination_service.set_status(dest_id, new_status)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))
    if not updated:
        raise HTTPException(status_code=404, detail="Destination not found")
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event(
        "DESTINATION_STATUS_CHANGED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Destination {updated['id']} set to {updated['status']}",
        target_resource_id=updated["id"],
    )
    return {"status": "SUCCESS", "destination": updated}


@router.delete("/{dest_id}", dependencies=[Depends(require_admin_key)])
async def delete_destination_endpoint(
    dest_id: str,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    deleted, deps = destination_service.delete_destination(dest_id)
    if not deleted and deps:
        raise HTTPException(
            status_code=409,
            detail=f"Cannot delete destination '{dest_id}': linked records exist ({deps}). Unpublish or detach linked records first.",
        )
    if not deleted:
        raise HTTPException(status_code=404, detail="Destination not found")
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event(
        "DESTINATION_DELETED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Deleted destination {dest_id}",
        target_resource_id=dest_id,
    )
    return {"status": "SUCCESS", "deleted_id": dest_id}


@router.get("/{name}")
async def get_destination_endpoint(name: str):
    return destination_service.get_destination(name)


@router.put("/{dest_id}", dependencies=[Depends(require_admin_key)])
async def update_destination_endpoint(
    dest_id: str,
    updated_data: Dict[str, Any],
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    try:
        updated = destination_service.update_destination(dest_id, updated_data)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))
    if not updated:
        raise HTTPException(status_code=404, detail="Destination entry not found.")
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event(
        "DESTINATION_UPDATED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Updated destination {updated['id']}",
        target_resource_id=updated["id"],
    )
    return {"status": "SUCCESS", "destination": updated, "message": f"Updated destination {dest_id}"}
