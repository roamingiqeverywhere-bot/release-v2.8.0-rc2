try:
    from fastapi import APIRouter, Body, Depends, Query
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def patch(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Body(default=None): return default
    def Depends(d=None): return d
    def Query(default=None, **kwargs): return default

import base64
import json
import time
from typing import Dict, Any, Optional, List
from ...core.auth import require_app_key, require_admin_key, log_security_event, HTTPException
from ...core.db import connect
from ...models.schemas import KnowledgeDocument, KnowledgeImportRequest
from ...services.knowledge_service import knowledge_service, upsert_document, search_documents

router = APIRouter(prefix="/knowledge", tags=["Knowledge Base & PostgreSQL RAG"])


@router.get("/documents", dependencies=[Depends(require_admin_key)])
async def knowledge_list_documents(
    limit: int = Query(default=100, ge=1, le=500),
    offset: int = Query(default=0, ge=0),
    category: Optional[str] = Query(default=None),
    region: Optional[str] = Query(default=None),
    enabled_only: bool = Query(default=False),
):
    limit = getattr(limit, "default", limit)
    offset = getattr(offset, "default", offset)
    category = getattr(category, "default", category)
    region = getattr(region, "default", region)
    enabled_only = getattr(enabled_only, "default", enabled_only)
    docs = knowledge_service.list_documents(
        limit=limit,
        offset=offset,
        category=category,
        region=region,
        enabled_only=enabled_only,
    )
    return {"status": "SUCCESS", "count": len(docs), "documents": docs, "limit": limit, "offset": offset}


@router.post("/documents", dependencies=[Depends(require_app_key), Depends(require_admin_key)])
async def knowledge_upsert(doc: KnowledgeDocument):
    doc_id = upsert_document(doc.model_dump())
    return {"ok": True, "status": "SUCCESS", "id": doc_id}


@router.post("/upload", dependencies=[Depends(require_admin_key)])
async def knowledge_upload_document(
    payload: Dict[str, Any] = Body(...),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    """
    Admin uploads a PDF, TXT, MD, DOCX, or XLSX knowledge document (via base64 or direct text)
    with duplicate SHA-256 hash protection, configurable chunking, and automatic PostgreSQL RAG indexing.
    """
    filename = str(payload.get("filename") or "document.txt").strip()
    title = str(payload.get("title") or "").strip()
    file_b64 = payload.get("file_base64")
    content_text = payload.get("content")
    raw_bytes: Optional[bytes] = None

    if file_b64:
        try:
            raw_bytes = base64.b64decode(str(file_b64))
        except Exception as exc:
            raise HTTPException(status_code=422, detail=f"Invalid base64 payload: {exc}")

    tags_raw = payload.get("tags") or []
    if isinstance(tags_raw, str):
        tags: List[str] = [t.strip() for t in tags_raw.split(",") if t.strip()]
    elif isinstance(tags_raw, list):
        tags = [str(t).strip() for t in tags_raw if str(t).strip()]
    else:
        tags = []

    try:
        result = knowledge_service.upload_document(
            title=title,
            filename=filename,
            raw_bytes=raw_bytes,
            content_text=str(content_text) if content_text is not None else None,
            category=str(payload.get("category") or "GENERAL"),
            region=payload.get("region"),
            tags=tags,
            source_type=str(payload.get("source_type") or "admin_upload"),
            source_url=payload.get("source_url"),
            chunk_size=int(payload.get("chunk_size") or 600),
            allow_duplicate=bool(payload.get("allow_duplicate", False)),
            replace_existing=bool(payload.get("replace_existing", False)),
            is_enabled=bool(payload.get("is_enabled", True)),
        )
    except ValueError as exc:
        raise HTTPException(status_code=422, detail=str(exc))

    actor_id = (admin_auth.get("sub") or admin_auth.get("user_id") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event(
        "KNOWLEDGE_DOCUMENT_UPLOADED",
        actor_id,
        "ADMIN",
        result.get("status", "SUCCESS"),
        f"Uploaded knowledge document '{filename}' ({result.get('id') or result.get('existing_document_id')})",
        target_resource_id=result.get("id") or result.get("existing_document_id") or "",
    )
    return result


@router.put("/documents/{doc_id}/toggle", dependencies=[Depends(require_admin_key)])
async def knowledge_toggle_document(
    doc_id: str,
    payload: Dict[str, Any] = Body(...),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    is_enabled = bool(payload.get("is_enabled", True))
    doc = knowledge_service.toggle_document(doc_id, is_enabled)
    if not doc:
        raise HTTPException(status_code=404, detail="Knowledge document not found")
    actor_id = (admin_auth.get("sub") or admin_auth.get("user_id") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event(
        "KNOWLEDGE_DOCUMENT_TOGGLED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Document {doc_id} is_enabled={is_enabled}",
        target_resource_id=doc_id,
    )
    return {"status": "SUCCESS", "doc_id": doc_id, "is_enabled": is_enabled, "document": doc}


@router.post("/documents/{doc_id}/reprocess", dependencies=[Depends(require_admin_key)])
async def knowledge_reprocess_document(
    doc_id: str,
    payload: Optional[Dict[str, Any]] = Body(default=None),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    body = payload if isinstance(payload, dict) else {}
    tags_val = body.get("tags")
    if isinstance(tags_val, str):
        tags_val = [t.strip() for t in tags_val.split(",") if t.strip()]
    doc = knowledge_service.reprocess_document(
        doc_id,
        chunk_size=int(body["chunk_size"]) if body.get("chunk_size") else None,
        content=body.get("content"),
        title=body.get("title"),
        category=body.get("category"),
        region=body.get("region"),
        tags=tags_val,
    )
    if not doc:
        raise HTTPException(status_code=404, detail="Knowledge document not found")
    actor_id = (admin_auth.get("sub") or admin_auth.get("user_id") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event(
        "KNOWLEDGE_DOCUMENT_REPROCESSED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Reprocessed {doc_id} -> v{doc['version']} ({doc['chunk_count']} chunks)",
        target_resource_id=doc_id,
    )
    return {"status": "SUCCESS", "doc_id": doc_id, "version": doc["version"], "chunk_count": doc["chunk_count"], "document": doc}


@router.post("/import", dependencies=[Depends(require_app_key), Depends(require_admin_key)])
async def knowledge_import(body: KnowledgeImportRequest):
    ids = [upsert_document(d.model_dump()) for d in body.documents]
    return {"ok": True, "status": "SUCCESS", "imported": len(ids), "ids": ids}


@router.delete("/documents/{doc_id}", dependencies=[Depends(require_admin_key)])
async def knowledge_delete_document(
    doc_id: str,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    deleted = knowledge_service.delete_document(doc_id)
    if not deleted:
        raise HTTPException(status_code=404, detail="Knowledge document not found")
    actor_id = (admin_auth.get("sub") or admin_auth.get("user_id") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event("KNOWLEDGE_DOCUMENT_DELETED", actor_id, "ADMIN", "SUCCESS", f"Deleted knowledge doc {doc_id}", target_resource_id=doc_id)
    return {"status": "SUCCESS", "deleted_id": doc_id}


@router.post("/reindex", dependencies=[Depends(require_admin_key)])
async def knowledge_reindex(admin_auth: Dict[str, Any] = Depends(require_admin_key)):
    stats = knowledge_service.reindex_all_documents()
    actor_id = (admin_auth.get("sub") or admin_auth.get("user_id") or "admin") if isinstance(admin_auth, dict) else "admin"
    log_security_event("KNOWLEDGE_REINDEXED", actor_id, "ADMIN", "SUCCESS", f"Reindexed {stats['documents_reindexed']} docs into {stats['chunks_created']} chunks")
    return {"status": "SUCCESS", **stats}


@router.get("/search", dependencies=[Depends(require_app_key)])
async def knowledge_search(
    q: str = Query(..., min_length=1, max_length=500),
    limit: int = Query(default=6, ge=1, le=20),
    category: Optional[str] = Query(default=None),
    region: Optional[str] = Query(default=None),
    tag: Optional[str] = Query(default=None),
):
    docs = knowledge_service.search_documents(q, limit=limit, category=category, region=region, tag=tag)
    return {"query": q, "count": len(docs), "documents": docs}


@router.get("/rag-preview", dependencies=[Depends(require_admin_key)])
async def knowledge_rag_preview(
    q: str = Query(..., min_length=1, max_length=500),
    destination: Optional[str] = Query(default=None),
    category: Optional[str] = Query(default=None),
    limit: int = Query(default=5, ge=1, le=15),
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    actor_id = (admin_auth.get("sub") or admin_auth.get("user_id") or "admin") if isinstance(admin_auth, dict) else "admin"
    result = knowledge_service.retrieve_grounded_context(
        query=q,
        destination=destination,
        limit=limit,
        user_id=actor_id,
        category=category,
    )
    return {"status": "SUCCESS", **result}


@router.put("/documents/{doc_id}/status", dependencies=[Depends(require_admin_key)])
async def update_knowledge_document_status(
    doc_id: str,
    payload: Dict[str, Any] = Body(...),
):
    status = str(payload.get("review_status") or payload.get("status") or "").strip().upper()
    if status not in ("VERIFIED", "UNDER_REVIEW", "FLAGGED"):
        raise HTTPException(status_code=422, detail="review_status must be VERIFIED, UNDER_REVIEW, or FLAGGED")
    now = time.time()
    with connect() as c:
        knowledge_service._ensure_tables(c)
        existing = c.execute("SELECT id FROM knowledge_documents WHERE id=?", (doc_id,)).fetchone()
        if existing:
            c.execute("UPDATE knowledge_documents SET review_status=?, updated_at=? WHERE id=?", (status, now, doc_id))
            c.execute("UPDATE knowledge_chunks SET review_status=?, updated_at=? WHERE document_id=?", (status, now, doc_id))
        row = c.execute("SELECT value_json FROM platform_settings WHERE key='knowledge_review_statuses'").fetchone()
        mapping = json.loads(row["value_json"]) if (row and row["value_json"]) else {}
        mapping[doc_id] = status
        c.execute(
            "INSERT OR REPLACE INTO platform_settings (key, value_json, updated_at) VALUES (?, ?, ?)",
            ("knowledge_review_statuses", json.dumps(mapping), now),
        )
    log_security_event("KNOWLEDGE_STATUS_UPDATED", "admin", "ADMIN", "SUCCESS", f"Guide {doc_id} review_status={status}", target_resource_id=doc_id)
    return {"status": "SUCCESS", "doc_id": doc_id, "review_status": status, "updated_document": bool(existing)}
