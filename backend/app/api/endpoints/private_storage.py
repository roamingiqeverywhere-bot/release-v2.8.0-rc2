from typing import Any, Dict, Optional

try:
    from fastapi import APIRouter, Depends, File, Form, Query, UploadFile
    from fastapi.responses import Response
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    class UploadFile:
        filename: str = ""
        content_type: str = "application/octet-stream"
        async def read(self) -> bytes: return b""
    class Response:
        def __init__(self, content=b"", media_type="", headers=None, status_code=200):
            self.body = content
            self.media_type = media_type
            self.headers = headers or {}
            self.status_code = status_code
    def Depends(dependency=None): return dependency
    def File(default=None): return default
    def Form(default=None): return default
    def Query(default=None, **kwargs): return default

from ...core.auth import HTTPException, get_current_user
from ...services.firebase_storage_service import (
    FirebaseStorageNotConfiguredError,
    FirebaseStoragePermissionError,
    FirebaseStorageValidationError,
    firebase_storage_service,
)

router = APIRouter(prefix="/storage", tags=["Private Operational Storage (Firebase Storage)"])


def _require_user(current_user: Any) -> Dict[str, Any]:
    if not isinstance(current_user, dict) or not current_user.get("user_id"):
        raise HTTPException(status_code=401, detail="Authentication required.")
    return current_user


@router.get("/status")
async def get_private_storage_status(
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Returns non-sensitive Firebase Storage configuration and separation policy metadata."""
    _require_user(current_user)
    return {"status": "SUCCESS", "storage": firebase_storage_service.get_status()}


@router.post("/upload")
async def upload_private_document(
    file: UploadFile = File(...),
    category: str = Form("PRIVATE_DOCUMENT"),
    booking_id: Optional[str] = Form(None),
    support_thread_id: Optional[str] = Form(None),
    operator_id: Optional[str] = Form(None),
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """
    Uploads a private operational file (invoice, operator KYC doc, support attachment, operational doc)
    to Firebase Storage after FastAPI JWT + RBAC authorization and records metadata in PostgreSQL.
    Public media (banners, stays, avatars, community photos) continues to use /api/v1/media (Cloudinary).
    """
    user_ctx = _require_user(current_user)
    raw_bytes = await file.read()
    try:
        record = firebase_storage_service.upload_private_file(
            user_ctx=user_ctx,
            filename=getattr(file, "filename", None) or "",
            content_type=getattr(file, "content_type", None) or "application/octet-stream",
            content_bytes=raw_bytes,
            category=category,
            booking_id=booking_id,
            support_thread_id=support_thread_id,
            operator_id=operator_id,
        )
        return {"status": "SUCCESS", "file": record}
    except FirebaseStorageValidationError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except FirebaseStoragePermissionError as exc:
        raise HTTPException(status_code=403, detail=str(exc))
    except FirebaseStorageNotConfiguredError as exc:
        raise HTTPException(status_code=503, detail=str(exc))


@router.get("/files")
async def list_private_documents(
    category: Optional[str] = Query(default=None),
    booking_id: Optional[str] = Query(default=None),
    support_thread_id: Optional[str] = Query(default=None),
    limit: int = Query(default=50),
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Lists private Firebase Storage metadata records authorized for the current user (or all for Admin)."""
    user_ctx = _require_user(current_user)
    try:
        items = firebase_storage_service.list_files(
            user_ctx=user_ctx,
            category=category,
            booking_id=booking_id,
            support_thread_id=support_thread_id,
            limit=limit,
        )
        return {"status": "SUCCESS", "files": items, "count": len(items)}
    except FirebaseStorageValidationError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@router.get("/files/{file_id}")
async def get_private_document_metadata(
    file_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Returns metadata for a single private document after strict ownership/RBAC verification."""
    user_ctx = _require_user(current_user)
    try:
        record = firebase_storage_service.get_file_metadata(file_id=file_id, user_ctx=user_ctx)
    except FirebaseStorageValidationError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except FirebaseStoragePermissionError as exc:
        raise HTTPException(status_code=403, detail=str(exc))
    if not record:
        raise HTTPException(status_code=404, detail="Private document not found.")
    return {"status": "SUCCESS", "file": record}


@router.get("/files/{file_id}/download-url")
async def get_private_document_download_url(
    file_id: str,
    expires_in: Optional[int] = Query(default=None),
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Issues a short-lived authorized V4 signed download URL (or authenticated backend stream path)."""
    user_ctx = _require_user(current_user)
    try:
        result = firebase_storage_service.generate_download_url(
            file_id=file_id,
            user_ctx=user_ctx,
            expires_in_seconds=expires_in,
        )
    except FirebaseStorageValidationError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except FirebaseStoragePermissionError as exc:
        raise HTTPException(status_code=403, detail=str(exc))
    except FirebaseStorageNotConfiguredError as exc:
        raise HTTPException(status_code=503, detail=str(exc))
    if not result:
        raise HTTPException(status_code=404, detail="Private document not found.")
    return result


@router.get("/files/{file_id}/download")
async def download_private_document_stream(
    file_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Streams a private Firebase Storage document directly after FastAPI JWT + RBAC authorization."""
    user_ctx = _require_user(current_user)
    try:
        payload = firebase_storage_service.download_private_bytes(file_id=file_id, user_ctx=user_ctx)
    except FirebaseStorageValidationError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except FirebaseStoragePermissionError as exc:
        raise HTTPException(status_code=403, detail=str(exc))
    except FirebaseStorageNotConfiguredError as exc:
        raise HTTPException(status_code=503, detail=str(exc))
    if not payload:
        raise HTTPException(status_code=404, detail="Private document not found.")
    content_bytes, content_type, filename = payload
    return Response(
        content=content_bytes,
        media_type=content_type,
        headers={
            "Content-Disposition": f'attachment; filename="{filename}"',
            "Cache-Control": "private, no-store, max-age=0",
            "X-Content-Type-Options": "nosniff",
        },
    )


@router.delete("/files/{file_id}")
async def delete_private_document(
    file_id: str,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Deletes an authorized private Firebase Storage document and marks its metadata deleted."""
    user_ctx = _require_user(current_user)
    try:
        result = firebase_storage_service.delete_private_file(file_id=file_id, user_ctx=user_ctx)
    except FirebaseStorageValidationError as exc:
        raise HTTPException(status_code=400, detail=str(exc))
    except FirebaseStoragePermissionError as exc:
        raise HTTPException(status_code=403, detail=str(exc))
    except FirebaseStorageNotConfiguredError as exc:
        raise HTTPException(status_code=503, detail=str(exc))
    if not result:
        raise HTTPException(status_code=404, detail="Private document not found.")
    return result
