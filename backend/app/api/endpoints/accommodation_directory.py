"""Admin-only pilot until the separate directory is reviewed and approved."""
from fastapi import APIRouter, Depends, Query, HTTPException
from ...core.admin_permissions import require_admin_permission
from ...services.accommodation_directory import search

router = APIRouter(prefix="/admin/accommodation-directory", tags=["Accommodation Directory"])

@router.get("", dependencies=[Depends(require_admin_permission("catalog.manage"))])
def directory_search(q: str = Query("", max_length=160), category: str = Query("", max_length=100),
                     limit: int = Query(30, ge=1, le=100), offset: int = Query(0, ge=0, le=1000000)):
    try:
        return search(q=q, category=category, limit=limit, offset=offset)
    except Exception:
        raise HTTPException(503, "Accommodation directory unavailable. Apply the directory migration and import a source snapshot.")


from ...services.hotel_discovery import search as public_search, public_enabled
from ...core.auth import get_current_user
from .payments import has_active_itinerary_subscription, has_destination_itinerary_access
from ...services.destination_service import destination_service
public_router = APIRouter(prefix="/hotel-discovery", tags=["Hotel Discovery"])

@public_router.get("")
def discover_hotels(q: str = Query(..., min_length=2, max_length=160),
                    source: str = Query("all", pattern="^(all|osm|overture)$"),
                    category: str = Query("", pattern="^(|hotel|hostel|resort|guest_house|other)$"),
                    limit: int = Query(25, ge=1, le=50), offset: int = Query(0, ge=0, le=100000),
                    sort: str = Query("relevance", pattern="^(relevance|price_asc|price_desc|popularity)$"),
                    destination_id: str = Query("", max_length=160),
                    current_user: dict = Depends(get_current_user)):
    try:
        if not public_enabled():
            raise HTTPException(503, "Hotel discovery is not enabled yet.")
        uid = str(current_user.get("user_id") or "")
        role = str(current_user.get("role") or "").upper()
        destination = None
        if role not in ("ADMIN", "SUPERADMIN") and not has_active_itinerary_subscription(uid):
            destination = destination_service.get_by_id_or_slug(destination_id or q, include_drafts=False)
            if (not destination
                    or not has_destination_itinerary_access(uid, destination["id"])):
                raise HTTPException(403, "An active pass for this destination is required. Single-destination passes cover that destination only.")
        return public_search(q, source=source, category=category, limit=limit, offset=offset, sort=sort, scoped_to=destination)
    except HTTPException:
        raise
    except ValueError as exc:
        raise HTTPException(422, str(exc))
    except Exception:
        raise HTTPException(503, "Hotel discovery is temporarily unavailable. Please try again later.")


@public_router.get("/public")
def discover_free_hotels(q: str = Query(..., min_length=2, max_length=160),
                         source: str = Query("all", pattern="^(all|osm|overture)$"),
                         category: str = Query("", pattern="^(|hotel|hostel|resort|guest_house|other)$"),
                         limit: int = Query(25, ge=1, le=50), offset: int = Query(0, ge=0, le=100000),
                         sort: str = Query("relevance", pattern="^(relevance|price_asc|price_desc|popularity)$")):
    """Free standalone directory, never a destination guide or booking API."""
    try:
        if not public_enabled():
            raise HTTPException(503, "Hotel discovery is not enabled yet.")
        return public_search(q, source=source, category=category, limit=limit, offset=offset, sort=sort)
    except HTTPException:
        raise
    except ValueError as exc:
        raise HTTPException(422, str(exc))
    except Exception:
        raise HTTPException(503, "Hotel discovery is temporarily unavailable. Please try again later.")


@router.get("/preview", dependencies=[Depends(require_admin_permission("system.settings.manage"))])
def preview_finder(q: str = Query(..., min_length=2, max_length=160),
                   source: str = Query("all", pattern="^(all|osm|overture)$"),
                   category: str = Query("", pattern="^(|hotel|hostel|resort|guest_house|other)$"),
                   limit: int = Query(25, ge=1, le=50), offset: int = Query(0, ge=0, le=100000),
                    sort: str = Query("relevance", pattern="^(relevance|price_asc|price_desc|popularity)$")):
    """Exercise the same search while discovery is still hidden from customers."""
    try:
        return public_search(q, source=source, category=category, limit=limit, offset=offset, sort=sort)
    except ValueError as exc:
        raise HTTPException(422, str(exc))
    except Exception:
        raise HTTPException(503, "Unable to verify the accommodation directory.")
