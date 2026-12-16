import os
import time
import uuid
from pathlib import Path
from typing import Optional

try:
    from fastapi import APIRouter, UploadFile, File, Form, Depends, Query
    from fastapi.responses import FileResponse
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    class UploadFile: pass
    class FileResponse:
        def __init__(self, path: str, media_type: str = ""):
            self.path = path
            self.media_type = media_type
    def File(default=None): return default
    def Form(default=None): return default
    def Depends(dependency=None): return dependency
    def Query(default=None, **kwargs): return default

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__

from ...core.auth import get_current_user, require_admin_key, log_security_event, HTTPException
from ...core.db import connect
from ...services.storage_service import storage_service, CloudinaryNotConfiguredError

router = APIRouter(prefix="/media", tags=["Media Upload & Storage"])

ADMIN_ALLOWED_FOLDERS = {
    "destinations",
    "packages",
    "activities",
    "banners",
    "cms",
    "stays",
    "properties",
    "operator_verification",
    "operator_listings",
    "brand",
    "branding",
    "knowledge",
    "general",
}
OPERATOR_ALLOWED_FOLDERS = {
    "stays",
    "properties",
    "operator_listings",
    "operator_properties",
}


class MediaSignatureRequest(BaseModel):
    folder: str = "destinations"
    resource_type: str = "image"
    listing_id: Optional[str] = None
    target_entity_type: Optional[str] = None


class MediaRecordRequest(BaseModel):
    public_id: str
    secure_url: str
    folder: str = "destinations"
    resource_type: str = "image"
    filename: Optional[str] = "upload.jpg"
    mime_type: Optional[str] = "image/jpeg"
    size_bytes: Optional[int] = 0
    listing_id: Optional[str] = None
    target_entity_type: Optional[str] = None


class MediaApprovalRequest(BaseModel):
    status: str  # APPROVED or REJECTED
    reason: Optional[str] = ""


def _get_table_columns(c, table_name: str) -> set:
    """
    Dialect-aware column inspection for both PostgreSQL and SQLite.
    - PostgreSQL: queries information_schema.columns for the active schema (no SQLite PRAGMA).
    - SQLite: queries PRAGMA table_info.
    """
    dialect = getattr(c, "dialect", "sqlite")
    if dialect == "postgresql":
        rows = c.execute(
            "SELECT column_name FROM information_schema.columns WHERE table_schema = current_schema() AND table_name = ?",
            (table_name.lower(),),
        ).fetchall()
        cols = set()
        for r in rows:
            if isinstance(r, dict) or hasattr(r, "get"):
                val = r.get("column_name") if hasattr(r, "get") else r["column_name"]
                if val:
                    cols.add(str(val).lower())
            else:
                cols.add(str(r[0]).lower())
        return cols
    rows = c.execute(f"PRAGMA table_info({table_name})").fetchall()
    return {str(r["name"]).lower() for r in rows}


def _ensure_media_table(c):
    dialect = getattr(c, "dialect", "sqlite")
    if dialect == "postgresql":
        # Production/PostgreSQL schema is managed exclusively by explicit SQL migrations (001-005).
        return
    c.execute("""
    CREATE TABLE IF NOT EXISTS media_assets (
        id TEXT PRIMARY KEY,
        public_id TEXT UNIQUE NOT NULL,
        secure_url TEXT NOT NULL,
        folder TEXT NOT NULL DEFAULT 'destinations',
        resource_type TEXT NOT NULL DEFAULT 'image',
        storage_provider TEXT NOT NULL DEFAULT 'CLOUDINARY',
        uploader_id TEXT NOT NULL,
        uploader_role TEXT NOT NULL DEFAULT 'ADMIN',
        approval_status TEXT NOT NULL DEFAULT 'APPROVED',
        target_entity_type TEXT DEFAULT '',
        target_entity_id TEXT DEFAULT '',
        approved_by TEXT DEFAULT '',
        approved_at REAL,
        rejection_reason TEXT DEFAULT '',
        filename TEXT NOT NULL,
        mime_type TEXT NOT NULL,
        size_bytes INTEGER NOT NULL DEFAULT 0,
        created_at REAL NOT NULL
    )
    """)

    required_columns = [
        ("uploader_role", "TEXT NOT NULL DEFAULT 'ADMIN'"),
        ("approval_status", "TEXT NOT NULL DEFAULT 'APPROVED'"),
        ("target_entity_type", "TEXT DEFAULT ''"),
        ("target_entity_id", "TEXT DEFAULT ''"),
        ("approved_by", "TEXT DEFAULT ''"),
        ("approved_at", "REAL"),
        ("rejection_reason", "TEXT DEFAULT ''"),
    ]

    cols = _get_table_columns(c, "media_assets")
    for col_name, col_def in required_columns:
        if col_name not in cols:
            c.execute(f"ALTER TABLE media_assets ADD COLUMN {col_name} {col_def}")


def _authorize_media_upload(
    current_user: dict,
    safe_folder: str,
    listing_id: Optional[str] = None,
    target_entity_type: Optional[str] = None,
) -> dict:
    """
    Strict server-side role-based media upload RBAC:
      - SUPERADMIN: Full media management across all folders (APPROVED).
      - ADMIN: Upload/manage approved application content folders (APPROVED).
      - OPERATOR: Upload property/listing photos ONLY for listings assigned to that operator (PENDING_APPROVAL).
      - CUSTOMER / USER / other: Strictly 403 Forbidden (no media uploads).
    """
    role = (current_user.get("role") or "CUSTOMER").strip().upper()
    actor_id = (current_user.get("user_id") or current_user.get("sub") or "").strip()

    if role == "SUPERADMIN":
        return {
            "role": role,
            "actor_id": actor_id or "superadmin",
            "approval_status": "APPROVED",
            "target_entity_type": (target_entity_type or "").strip(),
            "target_entity_id": (listing_id or "").strip(),
        }

    if role == "ADMIN":
        if safe_folder not in ADMIN_ALLOWED_FOLDERS:
            log_security_event(
                "MEDIA_UPLOAD_FOLDER_DENIED",
                actor_id,
                role,
                "FORBIDDEN",
                f"ADMIN attempted upload to restricted folder '{safe_folder}'",
            )
            raise HTTPException(
                status_code=403,
                detail=f"Admin uploads are restricted to approved application content folders; '{safe_folder}' is not permitted.",
            )
        return {
            "role": role,
            "actor_id": actor_id or "admin",
            "approval_status": "APPROVED",
            "target_entity_type": (target_entity_type or safe_folder).strip(),
            "target_entity_id": (listing_id or "").strip(),
        }

    if role == "OPERATOR":
        if safe_folder not in OPERATOR_ALLOWED_FOLDERS:
            log_security_event(
                "OPERATOR_MEDIA_FOLDER_DENIED",
                actor_id,
                role,
                "FORBIDDEN",
                f"Operator {actor_id} attempted upload to non-listing folder '{safe_folder}'",
            )
            raise HTTPException(
                status_code=403,
                detail="Operators may only upload property/listing photos (stays/properties folders).",
            )
        clean_listing_id = (listing_id or "").strip()
        if not clean_listing_id:
            raise HTTPException(
                status_code=403,
                detail="Operator media uploads require a valid listing_id assigned to your operator account.",
            )
        with connect() as c:
            stay_row = c.execute(
                "SELECT id, operator_id FROM stays WHERE id = ?",
                (clean_listing_id,),
            ).fetchone()
        if not stay_row:
            raise HTTPException(
                status_code=404,
                detail=f"Assigned listing '{clean_listing_id}' not found.",
            )
        assigned_op_id = (stay_row["operator_id"] or "").strip()
        if not actor_id or assigned_op_id != actor_id:
            log_security_event(
                "OPERATOR_MEDIA_OWNERSHIP_DENIED",
                actor_id,
                role,
                "FORBIDDEN",
                f"Operator {actor_id} attempted upload for unassigned listing '{clean_listing_id}' (owner='{assigned_op_id}')",
                target_resource_id=clean_listing_id,
            )
            raise HTTPException(
                status_code=403,
                detail="Operators can only upload photos for listings assigned to their own operator account.",
            )
        return {
            "role": role,
            "actor_id": actor_id,
            "approval_status": "PENDING_APPROVAL",
            "target_entity_type": "stay",
            "target_entity_id": clean_listing_id,
        }

    # CUSTOMER / USER / DEMO / unknown: strictly prohibited
    log_security_event(
        "CUSTOMER_MEDIA_UPLOAD_BLOCKED",
        actor_id,
        role,
        "FORBIDDEN",
        f"Blocked customer/user upload attempt to folder '{safe_folder}'",
    )
    raise HTTPException(
        status_code=403,
        detail="Media uploads are disabled for customer accounts. Only authorized Admins and Operators may upload media.",
    )


@router.post("/upload", dependencies=[Depends(get_current_user)])
async def upload_media(
    file: UploadFile = File(...),
    folder: str = Form("destinations"),
    listing_id: Optional[str] = Form(None),
    target_entity_type: Optional[str] = Form(None),
    current_user: dict = Depends(get_current_user),
):
    """
    Role-governed Cloudinary media upload.
    - SUPERADMIN / ADMIN: approved app content folders -> APPROVED.
    - OPERATOR: assigned property/listing photos only -> PENDING_APPROVAL.
    - CUSTOMER / USER: strictly 403 Forbidden.
    """
    # Direct endpoint calls in tests bypass FastAPI Form dependency resolution.
    folder = getattr(folder, "default", folder)
    listing_id = getattr(listing_id, "default", listing_id)
    target_entity_type = getattr(target_entity_type, "default", target_entity_type)
    folder = folder if isinstance(folder, str) and folder.strip() else "destinations"
    listing_id = listing_id if isinstance(listing_id, str) else None
    target_entity_type = target_entity_type if isinstance(target_entity_type, str) else None

    safe_folder = storage_service.sanitize_folder(folder)
    authz = _authorize_media_upload(
        current_user=current_user,
        safe_folder=safe_folder,
        listing_id=listing_id,
        target_entity_type=target_entity_type,
    )

    filename = getattr(file, "filename", "upload.jpg") or "upload.jpg"
    contents = await file.read()
    uploader_id = authz["actor_id"]

    try:
        result = await storage_service.save_media(filename, contents, folder=safe_folder)
        asset_id = f"media_{uuid.uuid4().hex[:12]}"
        public_id = result.get("public_id") or f"{result.get('folder', safe_folder)}/{result.get('filename', asset_id)}"
        secure_url = result.get("secure_url") or result.get("url") or ""
        created_at = time.time()
        approved_by = uploader_id if authz["approval_status"] == "APPROVED" else ""
        approved_at = created_at if authz["approval_status"] == "APPROVED" else None

        with connect() as c:
            _ensure_media_table(c)
            c.execute("""
            INSERT OR REPLACE INTO media_assets (
                id, public_id, secure_url, folder, resource_type, storage_provider,
                uploader_id, uploader_role, approval_status, target_entity_type, target_entity_id,
                approved_by, approved_at, rejection_reason,
                filename, mime_type, size_bytes, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, '', ?, ?, ?, ?)
            """, (
                asset_id,
                public_id,
                secure_url,
                result.get("folder", safe_folder),
                result.get("resource_type", "image"),
                result.get("storage_provider", "CLOUDINARY"),
                uploader_id,
                authz["role"],
                authz["approval_status"],
                authz["target_entity_type"],
                authz["target_entity_id"],
                approved_by,
                approved_at,
                result.get("filename", filename),
                result.get("content_type", "application/octet-stream"),
                result.get("size_bytes", len(contents)),
                created_at,
            ))

        result["asset_id"] = asset_id
        result["uploader_id"] = uploader_id
        result["uploader_role"] = authz["role"]
        result["approval_status"] = authz["approval_status"]
        result["target_entity_id"] = authz["target_entity_id"]
        return result
    except CloudinaryNotConfiguredError as e:
        raise HTTPException(status_code=503, detail=f"BLOCKED: {str(e)}")
    except ValueError as e:
        raise HTTPException(status_code=400, detail=str(e))
    except HTTPException:
        raise
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Failed to store media file: {str(e)}")


@router.post("/signature", dependencies=[Depends(get_current_user)])
async def generate_media_upload_signature(
    request_data: Optional[MediaSignatureRequest] = None,
    current_user: dict = Depends(get_current_user),
):
    """
    Generates a server-signed Cloudinary upload signature with strict server-side RBAC.
    The API Secret is never exposed to clients.
    """
    raw_folder = request_data.folder if request_data and request_data.folder else "destinations"
    safe_folder = storage_service.sanitize_folder(raw_folder)
    authz = _authorize_media_upload(
        current_user=current_user,
        safe_folder=safe_folder,
        listing_id=request_data.listing_id if request_data else None,
        target_entity_type=request_data.target_entity_type if request_data else None,
    )

    creds = storage_service.get_cloudinary_credentials()
    if not creds:
        raise HTTPException(
            status_code=503,
            detail="BLOCKED: Cloudinary credentials not configured on backend.",
        )
    cloud_name, api_key, api_secret = creds

    timestamp = int(time.time())
    full_folder = f"roamingiq/{safe_folder}"
    signed_params = {
        "folder": full_folder,
        "timestamp": str(timestamp),
    }
    signature = storage_service.generate_cloudinary_signature(signed_params, api_secret)

    return {
        "cloud_name": cloud_name,
        "api_key": api_key,
        "timestamp": timestamp,
        "folder": full_folder,
        "signature": signature,
        "approval_status": authz["approval_status"],
        "upload_url": f"https://api.cloudinary.com/v1_1/{cloud_name}/auto/upload",
    }


@router.post("/record", dependencies=[Depends(get_current_user)])
async def record_uploaded_media(
    req: MediaRecordRequest,
    current_user: dict = Depends(get_current_user),
):
    """
    Persists metadata for a signed Cloudinary upload with strict role-based RBAC & approval status.
    """
    safe_folder = storage_service.sanitize_folder(req.folder)
    authz = _authorize_media_upload(
        current_user=current_user,
        safe_folder=safe_folder,
        listing_id=req.listing_id,
        target_entity_type=req.target_entity_type,
    )

    uploader_id = authz["actor_id"]
    asset_id = f"media_{uuid.uuid4().hex[:12]}"
    created_at = time.time()
    approved_by = uploader_id if authz["approval_status"] == "APPROVED" else ""
    approved_at = created_at if authz["approval_status"] == "APPROVED" else None

    with connect() as c:
        _ensure_media_table(c)
        c.execute("""
        INSERT OR REPLACE INTO media_assets (
            id, public_id, secure_url, folder, resource_type, storage_provider,
            uploader_id, uploader_role, approval_status, target_entity_type, target_entity_id,
            approved_by, approved_at, rejection_reason,
            filename, mime_type, size_bytes, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, '', ?, ?, ?, ?)
        """, (
            asset_id,
            req.public_id,
            req.secure_url,
            safe_folder,
            req.resource_type,
            "CLOUDINARY",
            uploader_id,
            authz["role"],
            authz["approval_status"],
            authz["target_entity_type"],
            authz["target_entity_id"],
            approved_by,
            approved_at,
            req.filename or "upload.jpg",
            req.mime_type or "image/jpeg",
            req.size_bytes or 0,
            created_at,
        ))

    return {
        "status": "RECORDED",
        "asset_id": asset_id,
        "public_id": req.public_id,
        "secure_url": req.secure_url,
        "uploader_id": uploader_id,
        "uploader_role": authz["role"],
        "approval_status": authz["approval_status"],
        "target_entity_id": authz["target_entity_id"],
    }


@router.post("/assets/{asset_id}/approval", dependencies=[Depends(require_admin_key)])
async def review_media_asset_approval(
    asset_id: str,
    req: MediaApprovalRequest,
    admin_auth: dict = Depends(require_admin_key),
):
    """
    Allows ADMIN / SUPERADMIN to approve or reject pending operator property/listing media.
    """
    target_status = (req.status or "").strip().upper()
    if target_status not in ("APPROVED", "REJECTED"):
        raise HTTPException(status_code=422, detail="status must be APPROVED or REJECTED")

    actor_id = admin_auth.get("user_id") or admin_auth.get("sub") or "admin"
    actor_role = (admin_auth.get("role") or "ADMIN").upper()
    now = time.time()

    with connect() as c:
        _ensure_media_table(c)
        row = c.execute(
            "SELECT * FROM media_assets WHERE id = ? OR public_id = ?",
            (asset_id, asset_id),
        ).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Media asset not found")
        asset = dict(row)
        c.execute(
            """
            UPDATE media_assets
            SET approval_status = ?, approved_by = ?, approved_at = ?, rejection_reason = ?
            WHERE id = ?
            """,
            (target_status, actor_id, now, (req.reason or "").strip(), asset["id"]),
        )

    log_security_event(
        "MEDIA_ASSET_APPROVAL_UPDATED",
        actor_id,
        actor_role,
        "SUCCESS",
        f"Media asset {asset['id']} marked {target_status} (reason={req.reason or ''})",
        target_resource_id=asset["id"],
    )
    return {
        "status": "SUCCESS",
        "asset_id": asset["id"],
        "approval_status": target_status,
        "approved_by": actor_id,
        "approved_at": now,
    }


@router.get("/assets", dependencies=[Depends(get_current_user)])
async def list_media_assets(
    folder: Optional[str] = None,
    uploader_id: Optional[str] = None,
    approval_status: Optional[str] = None,
    listing_id: Optional[str] = None,
    limit: int = 50,
    current_user: dict = Depends(get_current_user),
):
    """
    Lists persisted media assets with role-appropriate visibility.
    """
    role = (current_user.get("role") or "CUSTOMER").upper()
    actor_id = current_user.get("user_id") or current_user.get("sub") or ""

    with connect() as c:
        _ensure_media_table(c)
        query = "SELECT * FROM media_assets WHERE 1=1"
        params = []
        if folder:
            query += " AND folder = ?"
            params.append(folder)
        if uploader_id:
            query += " AND uploader_id = ?"
            params.append(uploader_id)
        if listing_id:
            query += " AND target_entity_id = ?"
            params.append(listing_id)
        if role in ("ADMIN", "SUPERADMIN"):
            if approval_status:
                query += " AND approval_status = ?"
                params.append(approval_status.upper())
        elif role == "OPERATOR":
            query += " AND (approval_status = 'APPROVED' OR uploader_id = ?)"
            params.append(actor_id)
        else:
            query += " AND approval_status = 'APPROVED'"
        query += " ORDER BY created_at DESC LIMIT ?"
        params.append(max(1, min(limit, 200)))
        rows = c.execute(query, params).fetchall()
        assets = [dict(r) for r in rows]
        return {"assets": assets, "total": len(assets)}


@router.get("/assets/{asset_id}", dependencies=[Depends(get_current_user)])
async def get_media_asset(asset_id: str, current_user: dict = Depends(get_current_user)):
    """
    Retrieves a single persisted media asset metadata record by asset_id or public_id.
    """
    role = (current_user.get("role") or "CUSTOMER").upper()
    actor_id = current_user.get("user_id") or current_user.get("sub") or ""
    with connect() as c:
        _ensure_media_table(c)
        row = c.execute(
            "SELECT * FROM media_assets WHERE id = ? OR public_id = ?",
            (asset_id, asset_id),
        ).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Media asset not found")
        asset = dict(row)
        if role not in ("ADMIN", "SUPERADMIN") and asset.get("approval_status") != "APPROVED" and asset.get("uploader_id") != actor_id:
            raise HTTPException(status_code=403, detail="Access denied to unapproved media asset.")
        return asset


@router.delete("/asset", dependencies=[Depends(get_current_user)])
async def delete_media_by_public_id(
    public_id: str = Query(...),
    current_user: dict = Depends(get_current_user),
):
    """
    Deletes a media asset by Cloudinary public_id (SUPERADMIN, ADMIN for app content, or OPERATOR for own listing uploads).
    """
    return await _delete_media_record(public_id, current_user)


@router.delete("/{asset_id}", dependencies=[Depends(get_current_user)])
async def delete_media_by_id(asset_id: str, current_user: dict = Depends(get_current_user)):
    """
    Deletes a media asset by asset_id (SUPERADMIN, ADMIN, or OPERATOR for own listing uploads).
    """
    return await _delete_media_record(asset_id, current_user)


async def _delete_media_record(identifier: str, current_user: dict):
    role = (current_user.get("role") or "CUSTOMER").upper()
    actor_id = current_user.get("user_id") or current_user.get("sub") or ""

    if role not in ("SUPERADMIN", "ADMIN", "OPERATOR"):
        raise HTTPException(status_code=403, detail="Customer accounts are not permitted to delete media assets.")

    with connect() as c:
        _ensure_media_table(c)
        row = c.execute(
            "SELECT * FROM media_assets WHERE id = ? OR public_id = ?",
            (identifier, identifier),
        ).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Media asset not found")
        asset = dict(row)

    if role == "OPERATOR" and asset["uploader_id"] != actor_id:
        raise HTTPException(status_code=403, detail="Operators can only delete media they uploaded for their own listings.")

    try:
        delete_result = await storage_service.delete_media(
            public_id=asset["public_id"],
            resource_type=asset.get("resource_type", "image"),
            filename=asset.get("filename"),
            folder=asset.get("folder"),
        )
    except CloudinaryNotConfiguredError as e:
        raise HTTPException(status_code=503, detail=f"BLOCKED: {str(e)}")
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Failed to delete media asset: {str(e)}")

    with connect() as c:
        c.execute("DELETE FROM media_assets WHERE id = ?", (asset["id"],))

    return {
        "status": "SUCCESS",
        "asset_id": asset["id"],
        "public_id": asset["public_id"],
        "delete_result": delete_result,
    }


@router.get("/file/{folder}/{filename}")
async def get_media_file(folder: str, filename: str):
    """
    Retrieves isolated test media file securely with correct content headers.
    Container-local persistent uploads are disabled; production uses Cloudinary HTTPS URLs.
    """
    if ".." in folder or ".." in filename or "/" in filename or "\\" in filename:
        raise HTTPException(status_code=400, detail="Invalid path parameter")

    if storage_service.test_storage_dir:
        target = storage_service.test_storage_dir / folder / filename
        if target.exists() and target.is_file():
            ext = target.suffix.lower()
            media_type = storage_service._guess_content_type(ext)
            return FileResponse(path=str(target), media_type=media_type)

    raise HTTPException(status_code=404, detail="Requested media file not found")


@router.post("/profile-photo", dependencies=[Depends(get_current_user)])
async def upload_customer_profile_photo(
    file: UploadFile = File(...),
    current_user: dict = Depends(get_current_user),
):
    """Upload and persist the authenticated customer's own profile photo."""
    role = (current_user.get("role") or "CUSTOMER").strip().upper()
    user_id = (current_user.get("user_id") or current_user.get("sub") or "").strip()
    if role not in ("CUSTOMER", "USER") or not user_id:
        raise HTTPException(status_code=403, detail="Profile photo uploads are available only to signed-in customer accounts.")
    filename = getattr(file, "filename", "") or "profile.jpg"
    content_type = (getattr(file, "content_type", "") or "").lower().split(";")[0].strip()
    if content_type not in ("image/jpeg", "image/png", "image/webp"):
        raise HTTPException(status_code=415, detail="Choose a JPG, PNG, or WebP image.")
    contents = await file.read()
    if not contents:
        raise HTTPException(status_code=400, detail="The selected image is empty.")
    if len(contents) > 5 * 1024 * 1024:
        raise HTTPException(status_code=413, detail="Profile photos must be 5 MB or smaller.")
    try:
        ext = storage_service.validate_file(filename, contents)
        if ext not in (".jpg", ".jpeg", ".png", ".webp"):
            raise ValueError("Choose a JPG, PNG, or WebP image.")
        result = await storage_service.save_media(filename, contents, folder="profile_photos")
    except CloudinaryNotConfiguredError as exc:
        raise HTTPException(status_code=503, detail=f"Persistent profile photo storage is not configured: {exc}")
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except Exception as exc:
        raise HTTPException(status_code=502, detail="Profile photo upload failed. Please try again.")

    photo_url = (result.get("secure_url") or result.get("url") or "").strip()
    if not photo_url.startswith("https://"):
        raise HTTPException(status_code=502, detail="Storage provider did not return a secure image URL.")
    with connect() as c:
        row = c.execute("SELECT id FROM users WHERE id = ?", (user_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Customer account not found.")
        c.execute("UPDATE users SET avatar_url = ? WHERE id = ?", (photo_url, user_id))
    return {"status": "SUCCESS", "avatar_url": photo_url}


@router.delete("/profile-photo", dependencies=[Depends(get_current_user)])
async def remove_customer_profile_photo(current_user: dict = Depends(get_current_user)):
    """Remove the authenticated customer's profile photo reference."""
    role = (current_user.get("role") or "CUSTOMER").strip().upper()
    user_id = (current_user.get("user_id") or current_user.get("sub") or "").strip()
    if role not in ("CUSTOMER", "USER") or not user_id:
        raise HTTPException(status_code=403, detail="Profile photo removal is available only to signed-in customer accounts.")
    with connect() as c:
        row = c.execute("SELECT id FROM users WHERE id = ?", (user_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Customer account not found.")
        c.execute("UPDATE users SET avatar_url = '' WHERE id = ?", (user_id,))
    return {"status": "SUCCESS", "avatar_url": ""}
