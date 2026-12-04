import base64
from typing import Any, Dict, Optional

try:
    from fastapi import APIRouter, Body, Depends, File, Query, Response, UploadFile
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
    class Response:
        def __init__(self, content=b"", media_type="", headers=None):
            self.content = content
            self.media_type = media_type
            self.headers = headers or {}
    class UploadFile:
        filename: str = "upload.xlsx"
        async def read(self) -> bytes: return b""
    def Body(default=None): return default
    def Depends(dependency=None): return dependency
    def File(default=None): return default
    def Query(default=None, **kwargs): return default

from ...core.auth import HTTPException, log_security_event, require_admin_key
from ...services.excel_service import excel_service

router = APIRouter(prefix="/excel", tags=["Excel Import & Export (Admin CMS)"])

XLSX_MEDIA_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"


@router.get("/modules", dependencies=[Depends(require_admin_key)])
async def list_excel_modules():
    return {"status": "SUCCESS", "modules": excel_service.get_supported_modules()}


@router.get("/templates/{module}", dependencies=[Depends(require_admin_key)])
async def download_excel_template(module: str):
    try:
        filename, data = excel_service.generate_template(module)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))
    return Response(
        content=data,
        media_type=XLSX_MEDIA_TYPE,
        headers={"Content-Disposition": f'attachment; filename="{filename}"'},
    )


@router.post("/preview/{module}", dependencies=[Depends(require_admin_key)])
async def preview_excel_import(
    module: str,
    payload: Dict[str, Any] = Body(...),
):
    """
    Accepts JSON payload with `file_base64` (standard base64-encoded `.xlsx`), optional
    `column_mapping`, `conflict_policy` (SKIP|REJECT|UPDATE), and `validate_fk` (bool).
    """
    raw_b64 = str(payload.get("file_base64") or "").strip()
    if not raw_b64:
        raise HTTPException(status_code=422, detail="file_base64 (.xlsx content) is required")
    try:
        raw_bytes = base64.b64decode(raw_b64)
        return excel_service.preview_import(
            module=module,
            raw_bytes=raw_bytes,
            column_mapping=payload.get("column_mapping"),
            conflict_policy=str(payload.get("conflict_policy") or "SKIP"),
            validate_fk=bool(payload.get("validate_fk", True)),
        )
    except Exception as exc:
        raise HTTPException(status_code=422, detail=f"Excel preview failed: {exc}")


@router.post("/import/{module}", dependencies=[Depends(require_admin_key)])
async def execute_excel_import(
    module: str,
    payload: Dict[str, Any] = Body(...),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    """
    Executes transaction-safe Excel import into PostgreSQL/SQLite.
    Never silently overwrites existing records (defaults to conflict_policy='SKIP').
    """
    raw_b64 = str(payload.get("file_base64") or "").strip()
    if not raw_b64:
        raise HTTPException(status_code=422, detail="file_base64 (.xlsx content) is required")
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    filename = str(payload.get("filename") or f"{module}_upload.xlsx").strip()
    try:
        raw_bytes = base64.b64decode(raw_b64)
        result = excel_service.execute_import(
            module=module,
            raw_bytes=raw_bytes,
            filename=filename,
            actor_id=actor_id,
            column_mapping=payload.get("column_mapping"),
            conflict_policy=str(payload.get("conflict_policy") or "SKIP"),
            validate_fk=bool(payload.get("validate_fk", True)),
            atomic=bool(payload.get("atomic", True)),
        )
    except Exception as exc:
        raise HTTPException(status_code=422, detail=f"Excel import failed: {exc}")

    log_security_event(
        "EXCEL_IMPORT_EXECUTED",
        actor_id,
        "ADMIN",
        "SUCCESS" if result["failed_rows"] == 0 else "PARTIAL",
        f"Excel import {module} ({filename}): +{result['inserted_rows']} inserted, ~{result['updated_rows']} updated, {result['skipped_rows']} skipped, {result['failed_rows']} failed",
        target_resource_id=result["job_id"],
    )
    return result


@router.post("/upload/{module}", dependencies=[Depends(require_admin_key)])
async def upload_excel_multipart(
    module: str,
    file: UploadFile = File(...),
    conflict_policy: str = Query(default="SKIP"),
    validate_fk: bool = Query(default=True),
    atomic: bool = Query(default=True),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    raw_bytes = await file.read()
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    try:
        result = excel_service.execute_import(
            module=module,
            raw_bytes=raw_bytes,
            filename=getattr(file, "filename", f"{module}.xlsx") or f"{module}.xlsx",
            actor_id=actor_id,
            conflict_policy=conflict_policy,
            validate_fk=validate_fk,
            atomic=atomic,
        )
    except Exception as exc:
        raise HTTPException(status_code=422, detail=f"Excel upload failed: {exc}")
    log_security_event("EXCEL_UPLOAD_EXECUTED", actor_id, "ADMIN", "SUCCESS", f"Multipart Excel import {module}", target_resource_id=result["job_id"])
    return result


@router.get("/history", dependencies=[Depends(require_admin_key)])
async def get_excel_import_history(
    module: Optional[str] = Query(default=None),
    limit: int = Query(default=50, ge=1, le=200),
):
    jobs = excel_service.list_history(module=module, limit=limit)
    return {"status": "SUCCESS", "count": len(jobs), "jobs": jobs}


@router.get("/export/{module}", dependencies=[Depends(require_admin_key)])
async def export_module_excel(module: str):
    try:
        filename, data, count = excel_service.export_module(module)
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))
    return Response(
        content=data,
        media_type=XLSX_MEDIA_TYPE,
        headers={
            "Content-Disposition": f'attachment; filename="{filename}"',
            "X-RoamingIQ-Export-Count": str(count),
        },
    )
