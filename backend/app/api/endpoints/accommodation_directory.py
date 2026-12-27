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
