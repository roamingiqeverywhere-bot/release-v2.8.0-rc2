import base64
import hashlib
import io
import json
import logging
import re
import time
import uuid
import xml.etree.ElementTree as ET
import zipfile
import zlib
from datetime import datetime, timezone
from typing import List, Dict, Any, Optional, Tuple
from ..core.db import connect

logger = logging.getLogger("roamingiq.knowledge")

SUPPORTED_KNOWLEDGE_FORMATS = {"txt", "md", "pdf", "docx", "xlsx"}

DISALLOWED_KNOWLEDGE_SOURCE_TYPES = {
    "private_chat",
    "direct_message",
    "dm",
    "support_message",
    "support_thread",
    "user_chat",
    "private_conversation",
    "whatsapp_export",
}

_SENSITIVE_PII_PATTERNS = [
    ("aadhaar_number", re.compile(r"\b[2-9]\d{3}[\s-]\d{4}[\s-]\d{4}\b")),
    ("pan_number", re.compile(r"\b[A-Z]{5}\d{4}[A-Z]\b")),
    ("payment_card", re.compile(r"\b(?:\d[ -]*?){15,16}\b")),
    ("private_chat_export", re.compile(r"(?im)^\s*\[\d{1,2}/\d{1,2}/\d{2,4},\s*\d{1,2}:\d{2}(?::\d{2})?\s*(?:am|pm)?\]\s+[^:]{1,40}:")),
    ("private_chat_marker", re.compile(r"(?i)\b(?:private\s+chat\s+transcript|direct\s+message\s+dump|support\s+ticket\s+internal\s+note)\b")),
]


def validate_knowledge_content_policy(
    content: str,
    source_type: str = "admin_guide",
    category: str = "GENERAL",
    filename: str = "",
) -> None:
    """Rejects private chat transcripts and sensitive personal/financial PII from entering the shared AI knowledge base."""
    st = (source_type or "").strip().lower()
    cat = (category or "").strip().lower()
    fname = (filename or "").strip().lower()
    if st in DISALLOWED_KNOWLEDGE_SOURCE_TYPES or cat in DISALLOWED_KNOWLEDGE_SOURCE_TYPES:
        raise ValueError(
            "Private chats, direct messages, and internal support transcripts cannot be ingested into the public AI knowledge base."
        )
    if any(tok in fname for tok in ("whatsapp", "private_chat", "dm_export", "support_dump")):
        raise ValueError("Private chat export files are blocked from knowledge base ingestion.")
    text = content or ""
    for label, pattern in _SENSITIVE_PII_PATTERNS:
        if pattern.search(text):
            raise ValueError(
                f"Knowledge document rejected by privacy policy ({label} detected). Remove sensitive personal or private chat data before uploading."
            )


def compute_content_hash(text: str) -> str:
    normalized = re.sub(r"\s+", " ", (text or "")).strip().encode("utf-8", errors="ignore")
    return hashlib.sha256(normalized).hexdigest()


def _extract_pdf_text_stdlib(raw_bytes: bytes) -> str:
    """Pure-Python fallback PDF text extractor for FlateDecode and uncompressed text streams."""
    chunks: List[str] = []

    def _extract_tj_strings(stream_text: str) -> List[str]:
        found: List[str] = []
        # Match literal strings inside parentheses (...) followed by Tj or inside [...] TJ
        for m in re.finditer(r"\(([^()\\]*(?:\\.[^()\\]*)*)\)", stream_text):
            val = m.group(1)
            val = (
                val.replace(r"\(", "(")
                .replace(r"\)", ")")
                .replace(r"\n", "\n")
                .replace(r"\r", " ")
                .replace(r"\t", " ")
                .replace(r"\\", "\\")
            )
            if val.strip():
                found.append(val)
        return found

    # Attempt stream decompression
    for m in re.finditer(rb"stream\r?\n(.*?)\r?\nendstream", raw_bytes, flags=re.DOTALL):
        stream_data = m.group(1)
        decoded_stream: Optional[str] = None
        try:
            decompressed = zlib.decompress(stream_data)
            decoded_stream = decompressed.decode("latin-1", errors="ignore")
        except Exception:
            decoded_stream = stream_data.decode("latin-1", errors="ignore")
        if decoded_stream:
            tj_parts = _extract_tj_strings(decoded_stream)
            if tj_parts:
                chunks.extend(tj_parts)

    if not chunks:
        # Fallback: scan entire raw bytes for literal PDF strings
        raw_text = raw_bytes.decode("latin-1", errors="ignore")
        chunks.extend(_extract_tj_strings(raw_text))

    if not chunks:
        # Final fallback: strip PDF control tokens from printable UTF-8 text
        text_only = raw_bytes.decode("utf-8", errors="ignore")
        lines = [
            ln.strip()
            for ln in text_only.splitlines()
            if ln.strip()
            and not ln.strip().startswith(("%PDF", "%%EOF", "xref", "trailer", "startxref", "endobj", "endstream"))
            and not re.match(r"^\d+\s+\d+\s+obj$", ln.strip())
        ]
        return "\n".join(lines).strip()

    return " ".join(chunks).strip()


def _extract_docx_text_stdlib(raw_bytes: bytes) -> str:
    """Pure-Python DOCX extractor using zipfile + word/document.xml."""
    with zipfile.ZipFile(io.BytesIO(raw_bytes), "r") as zf:
        if "word/document.xml" not in zf.namelist():
            raise ValueError("Invalid DOCX archive: missing word/document.xml")
        xml_bytes = zf.read("word/document.xml")
    root = ET.fromstring(xml_bytes)
    paragraphs: List[str] = []
    for elem in root.iter():
        if elem.tag.endswith("}p") or elem.tag == "p":
            texts = [
                t.text
                for t in elem.iter()
                if (t.tag.endswith("}t") or t.tag == "t") and t.text
            ]
            if texts:
                paragraphs.append("".join(texts).strip())
    return "\n".join(p for p in paragraphs if p).strip()


def extract_text_from_document(filename: str, raw_bytes: bytes) -> Tuple[str, str]:
    """
    Extracts searchable plain text from TXT, MD, DOCX, XLSX, or PDF bytes.
    Returns (extracted_text, normalized_format).
    """
    ext = (filename or "document.txt").rsplit(".", 1)[-1].strip().lower() if "." in (filename or "") else "txt"
    if ext not in SUPPORTED_KNOWLEDGE_FORMATS:
        raise ValueError(f"Unsupported document format '.{ext}'. Supported formats: {', '.join(sorted(SUPPORTED_KNOWLEDGE_FORMATS))}")
    if not raw_bytes:
        raise ValueError("Uploaded file is empty")

    if ext in ("txt", "md"):
        text = raw_bytes.decode("utf-8", errors="replace").strip()
        return text, ext

    if ext == "docx":
        try:
            import docx  # type: ignore
            doc = docx.Document(io.BytesIO(raw_bytes))
            parts = [p.text.strip() for p in doc.paragraphs if p.text and p.text.strip()]
            for table in doc.tables:
                for row in table.rows:
                    cells = [cell.text.strip() for cell in row.cells if cell.text and cell.text.strip()]
                    if cells:
                        parts.append(" | ".join(cells))
            return "\n".join(parts).strip(), "docx"
        except ImportError:
            return _extract_docx_text_stdlib(raw_bytes), "docx"
        except Exception:
            # Accept minimal but valid OOXML archives that contain document.xml
            # without optional package metadata (e.g. generated by integrations).
            try:
                return _extract_docx_text_stdlib(raw_bytes), "docx"
            except Exception as exc:
                raise ValueError(f"Invalid DOCX document: {exc}") from exc

    if ext == "xlsx":
        from .excel_service import parse_xlsx_bytes
        _, rows = parse_xlsx_bytes(raw_bytes)
        lines: List[str] = []
        for idx, row in enumerate(rows, start=1):
            kv = [f"{k}: {v}" for k, v in row.items() if str(v or "").strip()]
            if kv:
                lines.append(f"Row {idx} - " + "; ".join(kv))
        return "\n".join(lines).strip(), "xlsx"

    if ext == "pdf":
        try:
            from pypdf import PdfReader  # type: ignore
            reader = PdfReader(io.BytesIO(raw_bytes))
            pages = [(page.extract_text() or "").strip() for page in reader.pages]
            text = "\n\n".join(p for p in pages if p).strip()
            if text:
                return text, "pdf"
        except ImportError:
            pass
        except Exception:
            pass
        return _extract_pdf_text_stdlib(raw_bytes), "pdf"

    raise ValueError(f"Unsupported document format '.{ext}'")


def chunk_text(text: str, max_chars: int = 600, overlap: int = 80) -> List[str]:
    """Splits a knowledge document into overlapping searchable chunks."""
    max_chars = max(120, min(int(max_chars or 600), 4000))
    overlap = max(0, min(int(overlap or 80), max_chars // 3))
    clean = re.sub(r"\s+", " ", (text or "")).strip()
    if not clean:
        return []
    if len(clean) <= max_chars:
        return [clean]
    chunks: List[str] = []
    start = 0
    while start < len(clean):
        end = min(len(clean), start + max_chars)
        if end < len(clean):
            split_at = clean.rfind(". ", start + max_chars // 2, end)
            if split_at == -1:
                split_at = clean.rfind(" ", start + max_chars // 2, end)
            if split_at > start:
                end = split_at + 1
        piece = clean[start:end].strip()
        if piece:
            chunks.append(piece)
        if end >= len(clean):
            break
        start = max(end - overlap, start + 1)
    return chunks


class KnowledgeService:

    def _ensure_tables(self, c):
        dialect = getattr(c, "dialect", "sqlite")
        if dialect == "postgresql":
            # Production/PostgreSQL schema is managed exclusively by explicit SQL migrations (001-005).
            # Never run CREATE TABLE, ALTER TABLE, or PRAGMA on PostgreSQL request paths.
            return

        extra_kd_columns = [
            ("review_status", "TEXT NOT NULL DEFAULT 'VERIFIED'"),
            ("category", "TEXT NOT NULL DEFAULT 'GENERAL'"),
            ("file_format", "TEXT NOT NULL DEFAULT 'txt'"),
            ("filename", "TEXT DEFAULT ''"),
            ("content_hash", "TEXT DEFAULT ''"),
            ("version", "INTEGER NOT NULL DEFAULT 1"),
            ("processing_status", "TEXT NOT NULL DEFAULT 'PROCESSED'"),
            ("is_enabled", "INTEGER NOT NULL DEFAULT 1"),
            ("chunk_size", "INTEGER NOT NULL DEFAULT 600"),
            ("chunk_count", "INTEGER NOT NULL DEFAULT 0"),
            ("created_at", "REAL DEFAULT 0"),
        ]

        kd_cols = {
            str(r["name"]).lower()
            for r in c.execute("PRAGMA table_info(knowledge_documents)").fetchall()
        }
        if kd_cols:
            for col_name, col_def in extra_kd_columns:
                if col_name not in kd_cols:
                    c.execute(
                        f"ALTER TABLE knowledge_documents ADD COLUMN {col_name} {col_def}"
                    )

        c.execute("""
        CREATE TABLE IF NOT EXISTS knowledge_chunks (
            id TEXT PRIMARY KEY,
            document_id TEXT NOT NULL,
            chunk_index INTEGER NOT NULL DEFAULT 0,
            title TEXT NOT NULL,
            content TEXT NOT NULL,
            region TEXT DEFAULT '',
            source_type TEXT NOT NULL DEFAULT 'admin_guide',
            tags_json TEXT NOT NULL DEFAULT '[]',
            review_status TEXT NOT NULL DEFAULT 'VERIFIED',
            updated_at REAL NOT NULL
        )
        """)
        c.execute("""
        CREATE TABLE IF NOT EXISTS ai_retrieval_logs (
            id TEXT PRIMARY KEY,
            user_id TEXT DEFAULT 'anon',
            query_text TEXT NOT NULL,
            destination TEXT DEFAULT '',
            retrieved_doc_ids_json TEXT NOT NULL DEFAULT '[]',
            retrieved_catalog_json TEXT NOT NULL DEFAULT '[]',
            provider TEXT NOT NULL DEFAULT 'POSTGRES_RAG',
            grounded INTEGER NOT NULL DEFAULT 0,
            created_at REAL NOT NULL
        )
        """)

    def _write_chunks_in_tx(self, c, doc_id: str, doc: Dict[str, Any], now_ts: float) -> int:
        self._ensure_tables(c)
        c.execute("DELETE FROM knowledge_chunks WHERE document_id = ?", (doc_id,))
        chunk_size = int(doc.get("chunk_size") or 600)
        pieces = chunk_text(doc.get("content", ""), max_chars=chunk_size)
        tags_json = json.dumps(doc.get("tags") or [], ensure_ascii=False)
        review_status = (doc.get("review_status") or "VERIFIED").strip().upper()
        for idx, piece in enumerate(pieces):
            chunk_id = f"chk_{doc_id[:16]}_{idx}_{uuid.uuid4().hex[:6]}"
            c.execute(
                """
                INSERT OR REPLACE INTO knowledge_chunks
                (id, document_id, chunk_index, title, content, region, source_type, tags_json, review_status, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    chunk_id,
                    doc_id,
                    idx,
                    doc.get("title", ""),
                    piece,
                    doc.get("region") or "",
                    doc.get("source_type", "admin_guide"),
                    tags_json,
                    review_status,
                    now_ts,
                ),
            )
        return len(pieces)

    def upsert_document(self, doc: Dict[str, Any]) -> str:
        doc_id = doc.get("id") or f"kb_{uuid.uuid4().hex[:12]}"
        tags = doc.get("tags") or []
        now_ts = time.time()
        content = str(doc.get("content") or "")
        content_hash = doc.get("content_hash") or compute_content_hash(content)
        chunk_size = max(120, min(int(doc.get("chunk_size") or 600), 4000))
        category = str(doc.get("category") or "GENERAL").strip().upper() or "GENERAL"
        file_format = str(doc.get("file_format") or "txt").strip().lower() or "txt"
        filename = str(doc.get("filename") or "").strip()
        source_type = str(doc.get("source_type") or "admin_guide").strip()
        validate_knowledge_content_policy(
            content=content,
            source_type=source_type,
            category=category,
            filename=filename,
        )
        is_enabled = 1 if doc.get("is_enabled", True) else 0
        explicit_status = (doc.get("review_status") or "").strip().upper()

        with connect() as c:
            self._ensure_tables(c)
            existing = c.execute(
                "SELECT review_status, version, created_at FROM knowledge_documents WHERE id = ?",
                (doc_id,),
            ).fetchone()
            if explicit_status:
                review_status = explicit_status
            elif existing and existing["review_status"]:
                review_status = str(existing["review_status"]).strip().upper()
            else:
                review_status = "VERIFIED"

            prev_version = int(existing["version"] or 1) if existing else 0
            version = int(doc.get("version") or (prev_version + 1 if existing else 1))
            created_at = float(existing["created_at"] or now_ts) if existing else now_ts

            c.execute(
                """
                INSERT OR REPLACE INTO knowledge_documents
                (id, title, content, source_url, source_type, region, tags_json, verified_at, expires_at,
                 updated_at, review_status, category, file_format, filename, content_hash, version,
                 processing_status, is_enabled, chunk_size, chunk_count, created_at)
                VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
                """,
                (
                    doc_id,
                    doc.get("title", ""),
                    content,
                    doc.get("source_url"),
                    doc.get("source_type", "admin_guide"),
                    doc.get("region"),
                    json.dumps(tags, ensure_ascii=False),
                    doc.get("verified_at"),
                    doc.get("expires_at"),
                    now_ts,
                    review_status,
                    category,
                    file_format,
                    filename,
                    content_hash,
                    version,
                    "PROCESSING",
                    is_enabled,
                    chunk_size,
                    0,
                    created_at,
                ),
            )
            chunk_count = self._write_chunks_in_tx(
                c,
                doc_id,
                {**doc, "tags": tags, "review_status": review_status, "chunk_size": chunk_size},
                now_ts,
            )
            c.execute(
                "UPDATE knowledge_documents SET processing_status = 'PROCESSED', chunk_count = ?, updated_at = ? WHERE id = ?",
                (chunk_count, now_ts, doc_id),
            )
            if getattr(c, "dialect", "sqlite") != "postgresql":
                try:
                    c.execute("DELETE FROM knowledge_fts WHERE id=?", (doc_id,))
                    c.execute(
                        "INSERT INTO knowledge_fts(id, title, content, tags) VALUES(?,?,?,?)",
                        (doc_id, doc.get("title", ""), content, " ".join(tags)),
                    )
                except Exception:
                    pass
        return doc_id

    def upload_document(
        self,
        *,
        title: str,
        filename: str = "document.txt",
        raw_bytes: Optional[bytes] = None,
        content_text: Optional[str] = None,
        category: str = "GENERAL",
        region: Optional[str] = None,
        tags: Optional[List[str]] = None,
        source_type: str = "admin_upload",
        source_url: Optional[str] = None,
        chunk_size: int = 600,
        allow_duplicate: bool = False,
        replace_existing: bool = False,
        is_enabled: bool = True,
    ) -> Dict[str, Any]:
        """Ingests a PDF/TXT/DOCX/XLSX file or plain text, checks duplicate hash, chunks, and indexes."""
        if raw_bytes is not None:
            extracted_text, file_format = extract_text_from_document(filename, raw_bytes)
        elif content_text is not None:
            extracted_text = content_text.strip()
            ext = (filename or "document.txt").rsplit(".", 1)[-1].lower() if "." in (filename or "") else "txt"
            file_format = ext if ext in SUPPORTED_KNOWLEDGE_FORMATS else "txt"
        else:
            raise ValueError("Provide either file bytes or content text")

        if not extracted_text:
            raise ValueError("No readable text could be extracted from the uploaded document")

        validate_knowledge_content_policy(
            content=extracted_text,
            source_type=source_type,
            category=category,
            filename=filename,
        )

        content_hash = compute_content_hash(extracted_text)
        clean_title = (title or "").strip() or (filename.rsplit(".", 1)[0] if filename else "Knowledge Document")

        with connect() as c:
            self._ensure_tables(c)
            dup = c.execute(
                "SELECT id, title, version, chunk_count FROM knowledge_documents WHERE content_hash = ? AND content_hash != '' LIMIT 1",
                (content_hash,),
            ).fetchone()

        if dup and not allow_duplicate and not replace_existing:
            return {
                "status": "DUPLICATE_SKIPPED",
                "duplicate_detected": True,
                "existing_document_id": dup["id"],
                "existing_title": dup["title"],
                "version": int(dup["version"] or 1),
                "content_hash": content_hash,
                "message": f"Identical document content already exists as '{dup['title']}' ({dup['id']}).",
            }

        target_id = dup["id"] if (dup and replace_existing) else f"kb_{uuid.uuid4().hex[:12]}"
        next_version = (int(dup["version"] or 1) + 1) if (dup and replace_existing) else 1

        doc_id = self.upsert_document({
            "id": target_id,
            "title": clean_title,
            "content": extracted_text,
            "source_url": source_url,
            "source_type": source_type,
            "region": region or "",
            "tags": tags or [],
            "category": category or "GENERAL",
            "file_format": file_format,
            "filename": filename or f"{target_id}.{file_format}",
            "content_hash": content_hash,
            "version": next_version,
            "chunk_size": chunk_size,
            "is_enabled": is_enabled,
        })

        saved = self.get_document(doc_id)
        return {
            "status": "SUCCESS",
            "duplicate_detected": bool(dup),
            "id": doc_id,
            "document": saved,
            "chunk_count": int((saved or {}).get("chunk_count") or 0),
            "version": int((saved or {}).get("version") or next_version),
            "file_format": file_format,
            "content_hash": content_hash,
        }

    def get_document(self, doc_id: str) -> Optional[Dict[str, Any]]:
        with connect() as c:
            self._ensure_tables(c)
            row = c.execute(
                """
                SELECT d.*,
                       (SELECT COUNT(*) FROM knowledge_chunks k WHERE k.document_id = d.id) AS live_chunk_count
                FROM knowledge_documents d
                WHERE d.id = ?
                """,
                (doc_id,),
            ).fetchone()
        if not row:
            return None
        d = dict(row)
        d["tags"] = json.loads(d.pop("tags_json", None) or "[]")
        d["chunk_count"] = int(d.pop("live_chunk_count", None) or d.get("chunk_count") or 0)
        d["is_enabled"] = bool(d.get("is_enabled", 1))
        d["version"] = int(d.get("version") or 1)
        d["chunk_size"] = int(d.get("chunk_size") or 600)
        d["processing_status"] = d.get("processing_status") or "PROCESSED"
        d["category"] = d.get("category") or "GENERAL"
        d["file_format"] = d.get("file_format") or "txt"
        return d

    def toggle_document(self, doc_id: str, is_enabled: bool) -> Optional[Dict[str, Any]]:
        now_ts = time.time()
        with connect() as c:
            self._ensure_tables(c)
            existing = c.execute("SELECT id FROM knowledge_documents WHERE id = ?", (doc_id,)).fetchone()
            if not existing:
                return None
            c.execute(
                "UPDATE knowledge_documents SET is_enabled = ?, updated_at = ? WHERE id = ?",
                (1 if is_enabled else 0, now_ts, doc_id),
            )
        return self.get_document(doc_id)

    def reprocess_document(
        self,
        doc_id: str,
        *,
        chunk_size: Optional[int] = None,
        content: Optional[str] = None,
        title: Optional[str] = None,
        category: Optional[str] = None,
        region: Optional[str] = None,
        tags: Optional[List[str]] = None,
    ) -> Optional[Dict[str, Any]]:
        current = self.get_document(doc_id)
        if not current:
            return None
        new_content = content if content is not None else current.get("content", "")
        new_chunk_size = int(chunk_size or current.get("chunk_size") or 600)
        new_version = int(current.get("version") or 1) + 1
        self.upsert_document({
            "id": doc_id,
            "title": title if title is not None else current.get("title", ""),
            "content": new_content,
            "source_url": current.get("source_url"),
            "source_type": current.get("source_type", "admin_guide"),
            "region": region if region is not None else current.get("region"),
            "tags": tags if tags is not None else current.get("tags", []),
            "verified_at": current.get("verified_at"),
            "expires_at": current.get("expires_at"),
            "review_status": current.get("review_status", "VERIFIED"),
            "category": category if category is not None else current.get("category", "GENERAL"),
            "file_format": current.get("file_format", "txt"),
            "filename": current.get("filename", ""),
            "content_hash": compute_content_hash(new_content),
            "version": new_version,
            "chunk_size": new_chunk_size,
            "is_enabled": current.get("is_enabled", True),
        })
        return self.get_document(doc_id)

    def delete_document(self, doc_id: str) -> bool:
        with connect() as c:
            self._ensure_tables(c)
            existing = c.execute("SELECT id FROM knowledge_documents WHERE id = ?", (doc_id,)).fetchone()
            if not existing:
                return False
            c.execute("DELETE FROM knowledge_chunks WHERE document_id = ?", (doc_id,))
            c.execute("DELETE FROM knowledge_documents WHERE id = ?", (doc_id,))
            if getattr(c, "dialect", "sqlite") != "postgresql":
                try:
                    c.execute("DELETE FROM knowledge_fts WHERE id = ?", (doc_id,))
                except Exception:
                    pass
        return True

    def reindex_all_documents(self) -> Dict[str, Any]:
        now_ts = time.time()
        total_docs = 0
        total_chunks = 0
        with connect() as c:
            self._ensure_tables(c)
            rows = c.execute("SELECT * FROM knowledge_documents").fetchall()
            for r in rows:
                d = dict(r)
                tags = json.loads(d.get("tags_json") or "[]")
                d["tags"] = tags
                doc_chunks = self._write_chunks_in_tx(c, d["id"], d, now_ts)
                total_chunks += doc_chunks
                c.execute(
                    "UPDATE knowledge_documents SET chunk_count = ?, processing_status = 'PROCESSED', updated_at = ? WHERE id = ?",
                    (doc_chunks, now_ts, d["id"]),
                )
                if getattr(c, "dialect", "sqlite") != "postgresql":
                    try:
                        c.execute("DELETE FROM knowledge_fts WHERE id=?", (d["id"],))
                        c.execute(
                            "INSERT INTO knowledge_fts(id, title, content, tags) VALUES(?,?,?,?)",
                            (d["id"], d.get("title", ""), d.get("content", ""), " ".join(tags)),
                        )
                    except Exception:
                        pass
                total_docs += 1
        return {"documents_reindexed": total_docs, "chunks_created": total_chunks}

    def search_documents(
        self,
        query: str,
        limit: int = 6,
        *,
        category: Optional[str] = None,
        region: Optional[str] = None,
        tag: Optional[str] = None,
    ) -> List[Dict[str, Any]]:
        # FastAPI Query defaults can reach service methods during direct test invocation.
        query = getattr(query, "default", query)
        limit = getattr(limit, "default", limit)
        category = getattr(category, "default", category)
        region = getattr(region, "default", region)
        tag = getattr(tag, "default", tag)
        limit = max(1, min(int(limit or 6), 100))
        category = category if isinstance(category, str) else None
        region = region if isinstance(region, str) else None
        tag = tag if isinstance(tag, str) else None
        words = [w.strip(".,?!:;()[]{}\"'").lower() for w in (query or "").split()]
        words = [w for w in words if len(w) > 2][:12]
        if not words:
            return []
        with connect() as c:
            self._ensure_tables(c)
            rows = []
            dialect = getattr(c, "dialect", "sqlite")
            extra_filters = ""
            extra_params: List[Any] = []
            if category and category.strip() and category.strip().upper() != "ALL":
                extra_filters += " AND UPPER(coalesce(d.category, 'GENERAL')) = ?"
                extra_params.append(category.strip().upper())
            if region and region.strip():
                extra_filters += " AND LOWER(coalesce(d.region, '')) LIKE ?"
                extra_params.append(f"%{region.strip().lower()}%")
            if tag and tag.strip():
                extra_filters += " AND LOWER(coalesce(d.tags_json, '')) LIKE ?"
                extra_params.append(f"%{tag.strip().lower()}%")

            if dialect == "postgresql":
                try:
                    rows = c.execute(
                        f"""
                        SELECT d.*,
                               ts_rank(
                                   to_tsvector('english', coalesce(k.title, '') || ' ' || coalesce(k.content, '') || ' ' || coalesce(k.region, '')),
                                   plainto_tsquery('english', ?)
                               ) AS rag_rank
                        FROM knowledge_chunks k
                        JOIN knowledge_documents d ON d.id = k.document_id
                        WHERE coalesce(d.review_status, 'VERIFIED') != 'FLAGGED'
                          AND coalesce(d.is_enabled, 1) = 1
                          {extra_filters}
                          AND to_tsvector('english', coalesce(k.title, '') || ' ' || coalesce(k.content, '') || ' ' || coalesce(k.region, ''))
                              @@ plainto_tsquery('english', ?)
                        ORDER BY rag_rank DESC
                        LIMIT ?
                        """,
                        [query] + extra_params + [query, limit],
                    ).fetchall()
                except Exception:
                    rows = []
            else:
                try:
                    fts_q = " OR ".join('"' + w.replace('"', '') + '"' for w in words)
                    rows = c.execute(
                        f"""
                        SELECT d.* FROM knowledge_fts f
                        JOIN knowledge_documents d ON d.id = f.id
                        WHERE knowledge_fts MATCH ?
                          AND coalesce(d.review_status, 'VERIFIED') != 'FLAGGED'
                          AND coalesce(d.is_enabled, 1) = 1
                          {extra_filters}
                        ORDER BY bm25(knowledge_fts)
                        LIMIT ?
                        """,
                        [fts_q] + extra_params + [limit],
                    ).fetchall()
                except Exception:
                    rows = []

            if not rows:
                where = " OR ".join(
                    "lower(coalesce(d.title,'') || ' ' || coalesce(d.content,'') || ' ' || coalesce(d.region,'') || ' ' || coalesce(d.tags_json,'')) LIKE ?"
                    for _ in words
                )
                params = extra_params + [f"%{w}%" for w in words] + [limit]
                rows = c.execute(
                    f"""
                    SELECT d.* FROM knowledge_documents d
                    WHERE coalesce(d.review_status, 'VERIFIED') != 'FLAGGED'
                      AND coalesce(d.is_enabled, 1) = 1
                      {extra_filters}
                      AND ({where})
                    LIMIT ?
                    """,
                    params,
                ).fetchall()

        out: List[Dict[str, Any]] = []
        seen_ids = set()
        now = datetime.now(timezone.utc)
        for row in rows:
            d = dict(row)
            if d["id"] in seen_ids:
                continue
            seen_ids.add(d["id"])
            if d.get("expires_at"):
                try:
                    exp = datetime.fromisoformat(d["expires_at"].replace("Z", "+00:00"))
                    if exp.tzinfo is None:
                        exp = exp.replace(tzinfo=timezone.utc)
                    if exp < now:
                        continue
                except ValueError:
                    pass
            d["tags"] = json.loads(d.pop("tags_json", None) or "[]")
            d["is_enabled"] = bool(d.get("is_enabled", 1))
            d.pop("updated_at", None)
            out.append(d)
        return out

    def retrieve_grounded_context(
        self,
        query: str,
        destination: Optional[str] = None,
        limit: int = 5,
        user_id: str = "anon",
        category: Optional[str] = None,
    ) -> Dict[str, Any]:
        """
        PostgreSQL/SQLite RAG retriever: combines enabled, verified knowledge documents/chunks
        with live published catalog records (destinations, itineraries, packages, activities, stays) and logs retrieval.
        """
        # Normalize FastAPI defaults for direct service/test invocation.
        query = getattr(query, "default", query)
        destination = getattr(destination, "default", destination)
        limit = getattr(limit, "default", limit)
        category = getattr(category, "default", category)
        limit = max(1, min(int(limit or 5), 100))
        destination = destination if isinstance(destination, str) else None
        category = category if isinstance(category, str) else None
        query = query if isinstance(query, str) else ""
        search_q = f"{destination or ''} {query or ''}".strip()
        docs = self.search_documents(search_q, limit=limit, category=category)
        dest_clean = (destination or "").strip().lower()
        terms = [t for t in [dest_clean] + [w.strip(".,?!").lower() for w in (query or "").split() if len(w) > 3] if t][:6]

        matched_destinations: List[Dict[str, Any]] = []
        matched_itineraries: List[Dict[str, Any]] = []
        matched_packages: List[Dict[str, Any]] = []
        matched_activities: List[Dict[str, Any]] = []
        matched_stays: List[Dict[str, Any]] = []
        retrieval_errors: List[Dict[str, str]] = []

        with connect() as c:
            self._ensure_tables(c)
            if terms:
                # Live published destinations (strictly using Migration 003 PostgreSQL columns)
                try:
                    d_where = " OR ".join(
                        "(lower(coalesce(name,'')) LIKE ? OR lower(coalesce(state,'')) LIKE ? OR lower(coalesce(overview,'')) LIKE ?)"
                        for _ in terms
                    )
                    d_params: List[Any] = []
                    for t in terms:
                        d_params.extend([f"%{t}%", f"%{t}%", f"%{t}%"])
                    d_params.append(limit)
                    d_rows = c.execute(
                        f"""
                        SELECT id, name, state, categories_json, best_seasons, overview, latitude, longitude
                        FROM destinations
                        WHERE status = 'PUBLISHED' AND ({d_where})
                        LIMIT ?
                        """,
                        d_params,
                    ).fetchall()
                    for r in d_rows:
                        item = dict(r)
                        try:
                            cats = json.loads(item.get("categories_json") or "[]")
                        except Exception:
                            cats = []
                        item["categories"] = cats if isinstance(cats, list) else []
                        item["category"] = item["categories"][0] if item["categories"] else ""
                        item["best_time_to_visit"] = item.get("best_seasons") or ""
                        matched_destinations.append(item)
                except Exception as exc:
                    logger.warning("RAG destinations retrieval failed: %s", exc)
                    retrieval_errors.append({"source": "destinations", "error": str(exc)})
                    matched_destinations = []

                # Live published itineraries (strictly using Migration 003 PostgreSQL columns)
                try:
                    i_where = " OR ".join(
                        "(lower(coalesce(title,'')) LIKE ? OR lower(coalesce(destination_name,'')) LIKE ? OR lower(coalesce(summary,'')) LIKE ?)"
                        for _ in terms
                    )
                    i_params: List[Any] = []
                    for t in terms:
                        i_params.extend([f"%{t}%", f"%{t}%", f"%{t}%"])
                    i_params.append(limit)
                    i_rows = c.execute(
                        f"""
                        SELECT id, title, destination_id, destination_name, duration_days, summary, tags_json
                        FROM itineraries
                        WHERE status = 'PUBLISHED' AND ({i_where})
                        ORDER BY updated_at DESC
                        LIMIT ?
                        """,
                        i_params,
                    ).fetchall()
                    for r in i_rows:
                        item = dict(r)
                        try:
                            item["tags"] = json.loads(item.get("tags_json") or "[]")
                        except Exception:
                            item["tags"] = []
                        matched_itineraries.append(item)
                except Exception as exc:
                    logger.warning("RAG itineraries retrieval failed: %s", exc)
                    retrieval_errors.append({"source": "itineraries", "error": str(exc)})
                    matched_itineraries = []

                # Live published packages
                try:
                    pkg_where = " OR ".join(
                        "(lower(coalesce(title,'')) LIKE ? OR lower(coalesce(destination,'')) LIKE ?)"
                        for _ in terms
                    )
                    pkg_params = []
                    for t in terms:
                        pkg_params.extend([f"%{t}%", f"%{t}%"])
                    pkg_params.append(limit)
                    pkg_rows = c.execute(
                        f"SELECT id, title, destination, duration_days, price_inr, category FROM packages WHERE coalesce(status,'PUBLISHED')='PUBLISHED' AND ({pkg_where}) LIMIT ?",
                        pkg_params,
                    ).fetchall()
                    matched_packages = [dict(r) for r in pkg_rows]
                except Exception as exc:
                    logger.warning("RAG packages retrieval failed: %s", exc)
                    retrieval_errors.append({"source": "packages", "error": str(exc)})
                    matched_packages = []

                # Live published activities
                try:
                    act_where = " OR ".join(
                        "(lower(coalesce(title,'')) LIKE ? OR lower(coalesce(location,'')) LIKE ?)"
                        for _ in terms
                    )
                    act_params = []
                    for t in terms:
                        act_params.extend([f"%{t}%", f"%{t}%"])
                    act_params.append(limit)
                    act_rows = c.execute(
                        f"SELECT id, title, location, price_inr, category, duration FROM activities WHERE coalesce(status,'PUBLISHED')='PUBLISHED' AND ({act_where}) LIMIT ?",
                        act_params,
                    ).fetchall()
                    matched_activities = [dict(r) for r in act_rows]
                except Exception as exc:
                    logger.warning("RAG activities retrieval failed: %s", exc)
                    retrieval_errors.append({"source": "activities", "error": str(exc)})
                    matched_activities = []

                # Live published stays
                try:
                    stay_where = " OR ".join(
                        "(lower(coalesce(name,'')) LIKE ? OR lower(coalesce(destination,'')) LIKE ? OR lower(coalesce(location,'')) LIKE ?)"
                        for _ in terms
                    )
                    stay_params = []
                    for t in terms:
                        stay_params.extend([f"%{t}%", f"%{t}%", f"%{t}%"])
                    stay_params.append(limit)
                    stay_rows = c.execute(
                        f"SELECT id, name, destination, location, price_per_night_inr, category FROM stays WHERE coalesce(status,'PUBLISHED')='PUBLISHED' AND ({stay_where}) LIMIT ?",
                        stay_params,
                    ).fetchall()
                    matched_stays = [dict(r) for r in stay_rows]
                except Exception as exc:
                    logger.warning("RAG stays retrieval failed: %s", exc)
                    retrieval_errors.append({"source": "stays", "error": str(exc)})
                    matched_stays = []

            grounded = bool(
                docs or matched_destinations or matched_itineraries
                or matched_packages or matched_activities or matched_stays
            )
            catalog_summary = (
                [{"type": "destination", "id": d["id"], "title": d["name"]} for d in matched_destinations]
                + [{"type": "itinerary", "id": i["id"], "title": i["title"]} for i in matched_itineraries]
                + [{"type": "package", "id": p["id"], "title": p["title"], "price_inr": p.get("price_inr")} for p in matched_packages]
                + [{"type": "activity", "id": a["id"], "title": a["title"], "price_inr": a.get("price_inr")} for a in matched_activities]
                + [{"type": "stay", "id": s["id"], "title": s["name"], "price_inr": s.get("price_per_night_inr")} for s in matched_stays]
            )

            try:
                c.execute(
                    """
                    INSERT INTO ai_retrieval_logs
                    (id, user_id, query_text, destination, retrieved_doc_ids_json, retrieved_catalog_json, provider, grounded, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    (
                        f"rag_{uuid.uuid4().hex[:10]}",
                        user_id or "anon",
                        "[redacted]",
                        destination or "",
                        json.dumps([d["id"] for d in docs]),
                        json.dumps(catalog_summary),
                        "POSTGRES_RAG" if getattr(c, "dialect", "sqlite") == "postgresql" else "SQLITE_RAG",
                        1 if grounded else 0,
                        time.time(),
                    ),
                )
            except Exception as exc:
                logger.warning("Failed to persist ai_retrieval_logs entry: %s", type(exc).__name__)
                retrieval_errors.append({"source": "ai_retrieval_logs", "error": str(exc)})

        return {
            "query": query,
            "destination": destination or "",
            "grounded": grounded,
            "retrieval_errors": retrieval_errors,
            "knowledge_documents": docs,
            "catalog_matches": {
                "destinations": matched_destinations,
                "itineraries": matched_itineraries,
                "packages": matched_packages,
                "activities": matched_activities,
                "stays": matched_stays,
            },
            "citations": [
                {
                    "id": d["id"],
                    "title": d.get("title", ""),
                    "region": d.get("region") or "",
                    "category": d.get("category") or "GENERAL",
                    "source_type": d.get("source_type", "admin_guide"),
                    "review_status": d.get("review_status", "VERIFIED"),
                    "version": int(d.get("version") or 1),
                }
                for d in docs
            ],
        }

    def list_documents(
        self,
        limit: int = 100,
        offset: int = 0,
        category: Optional[str] = None,
        region: Optional[str] = None,
        enabled_only: bool = False,
    ) -> List[Dict[str, Any]]:
        with connect() as c:
            self._ensure_tables(c)
            sql = """
                SELECT d.*,
                       (SELECT COUNT(*) FROM knowledge_chunks k WHERE k.document_id = d.id) AS live_chunk_count
                FROM knowledge_documents d
                WHERE 1=1
            """
            params: List[Any] = []
            if category and category.strip() and category.strip().upper() != "ALL":
                sql += " AND UPPER(coalesce(d.category, 'GENERAL')) = ?"
                params.append(category.strip().upper())
            if region and region.strip():
                sql += " AND LOWER(coalesce(d.region, '')) LIKE ?"
                params.append(f"%{region.strip().lower()}%")
            if enabled_only:
                sql += " AND coalesce(d.is_enabled, 1) = 1"
            sql += " ORDER BY d.updated_at DESC LIMIT ? OFFSET ?"
            params.extend([max(1, min(limit, 500)), max(0, offset)])
            rows = c.execute(sql, tuple(params)).fetchall()
        out = []
        for r in rows:
            d = dict(r)
            d["tags"] = json.loads(d.pop("tags_json", None) or "[]")
            d["chunk_count"] = int(d.pop("live_chunk_count", None) or d.get("chunk_count") or 0)
            d["is_enabled"] = bool(d.get("is_enabled", 1))
            d["version"] = int(d.get("version") or 1)
            d["chunk_size"] = int(d.get("chunk_size") or 600)
            d["processing_status"] = d.get("processing_status") or "PROCESSED"
            d["category"] = d.get("category") or "GENERAL"
            d["file_format"] = d.get("file_format") or "txt"
            out.append(d)
        return out


knowledge_service = KnowledgeService()


def upsert_document(doc: Dict[str, Any]) -> str:
    return knowledge_service.upsert_document(doc)


def search_documents(query: str, limit: int = 6) -> List[Dict[str, Any]]:
    return knowledge_service.search_documents(query, limit)
