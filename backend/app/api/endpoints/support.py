import json
import time
import uuid
from typing import List, Optional, Dict, Any
try:
    from fastapi import APIRouter, Depends, Header
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Header(default=None): return default
    def Depends(dependency=None): return dependency

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__

from ...core.db import connect
from ...core.auth import get_current_user, HTTPException, log_security_event_strict
from ...services.fcm_service import fcm_service

router = APIRouter(prefix="/support", tags=["User-to-Admin Support Chat"])

class SupportThreadCreateRequest(BaseModel):
    subject: str
    message: str
    category: Optional[str] = "GENERAL" # GENERAL, BOOKING, PACKAGE, CUSTOM_TRIP, PAYMENT, OPERATOR_SUPPORT
    attachment_url: Optional[str] = ""
    target_user_id: Optional[str] = None
    target_user_name: Optional[str] = None
    target_user_email: Optional[str] = None

class SupportReplyRequest(BaseModel):
    message_text: str
    attachment_url: Optional[str] = ""
    is_internal_note: bool = False
    new_status: Optional[str] = None

class StatusUpdateRequest(BaseModel):
    status: str # OPEN, WAITING_FOR_CUSTOMER, IN_PROGRESS, RESOLVED, CLOSED
    assigned_to: Optional[str] = None


def _resolve_user_identity(cursor, user_id: str, fallback_name: str = "", fallback_email: str = ""):
    row = cursor.execute("SELECT full_name, email FROM users WHERE id = ?", (user_id,)).fetchone()
    if row:
        resolved_email = row["email"] or fallback_email or "traveler@roamingiq.in"
        resolved_name = row["full_name"] or fallback_name or resolved_email.split("@")[0]
        return resolved_name, resolved_email
    resolved_email = fallback_email or "traveler@roamingiq.in"
    resolved_name = fallback_name or resolved_email.split("@")[0] or "Traveler"
    return resolved_name, resolved_email


def _notify_admins_of_support_activity(subject: str, body: str, thread_id: str, sender_role: str):
    try:
        with connect() as c:
            admin_rows = c.execute(
                "SELECT id FROM users WHERE UPPER(role) IN ('ADMIN', 'SUPERADMIN') AND UPPER(status) = 'ACTIVE' LIMIT 20"
            ).fetchall()
            admin_ids = [r["id"] for r in admin_rows]
        for admin_id in admin_ids:
            fcm_service.send_notification(
                user_id=admin_id,
                title=f"Support ({sender_role}): {subject[:60]}",
                body=body[:140],
                category="SUPPORT",
                data={"thread_id": thread_id, "sender_role": sender_role}
            )
    except Exception:
        pass


def _ensure_support_tables(c) -> None:
    if getattr(c, "dialect", "sqlite") == "postgresql":
        return
    c.execute(
        """
        CREATE TABLE IF NOT EXISTS support_threads (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            user_name TEXT DEFAULT '',
            user_email TEXT DEFAULT '',
            subject TEXT NOT NULL DEFAULT '',
            category TEXT DEFAULT 'GENERAL',
            status TEXT DEFAULT 'OPEN',
            assigned_to TEXT DEFAULT 'RoamingIQ Support Team',
            created_at REAL,
            updated_at REAL
        )
        """
    )
    c.execute(
        """
        CREATE TABLE IF NOT EXISTS support_messages (
            id TEXT PRIMARY KEY,
            thread_id TEXT NOT NULL,
            sender_id TEXT,
            sender_name TEXT DEFAULT '',
            sender_role TEXT DEFAULT 'CUSTOMER',
            body TEXT NOT NULL DEFAULT '',
            message_text TEXT NOT NULL DEFAULT '',
            attachment_url TEXT NOT NULL DEFAULT '',
            is_internal_note INTEGER DEFAULT 0,
            created_at REAL
        )
        """
    )


    c.execute("""CREATE TABLE IF NOT EXISTS support_message_reads (
        reader_id TEXT NOT NULL, message_id TEXT NOT NULL, read_at DOUBLE PRECISION NOT NULL,
        PRIMARY KEY (reader_id, message_id))""")


class ReadMessages(BaseModel):
    message_ids: List[str]


@router.post("/threads/{thread_id}/read")
def mark_support_read(thread_id: str, req: ReadMessages, current_user: dict = Depends(get_current_user)):
    uid = current_user["user_id"]
    admin = current_user.get("role") in ("ADMIN", "SUPERADMIN")
    if not 1 <= len(req.message_ids) <= 200 or any(len(i) > 128 for i in req.message_ids):
        raise HTTPException(status_code=400, detail="Invalid message selection")
    with connect() as c:
        _ensure_support_tables(c)
        thread = c.execute("SELECT user_id FROM support_threads WHERE id=?", (thread_id,)).fetchone()
        if not thread or (not admin and thread["user_id"] != uid):
            raise HTTPException(status_code=404, detail="Support thread unavailable")
        # A concurrent reply must remain unread even if it arrives before this request.
        slots = ",".join("?" for _ in req.message_ids)
        inbound = " AND sender_role NOT IN ('ADMIN','SUPERADMIN')" if admin else ""
        c.execute(f"""INSERT INTO support_message_reads(reader_id,message_id,read_at)
            SELECT ?,id,? FROM support_messages WHERE thread_id=? AND is_internal_note=0
            AND sender_id<>?{inbound} AND id IN ({slots})
            ON CONFLICT(reader_id,message_id) DO NOTHING""",
            (uid, time.time(), thread_id, uid, *req.message_ids))
        c.commit()
    return {"status":"SUCCESS"}


@router.get("/threads", dependencies=[Depends(get_current_user)])
async def list_support_threads(status_filter: Optional[str] = None, current_user: dict = Depends(get_current_user)):
    """List support conversations. Customers & Operators see own; Admins see all. Always returns [] cleanly if none exist."""
    if not isinstance(current_user, dict) or not current_user.get("user_id"):
        return {"threads": [], "total": 0}
    uid = current_user.get("user_id")
    is_admin = current_user.get("role") in ("ADMIN", "SUPERADMIN")

    with connect() as c:
        _ensure_support_tables(c)
        inbound = " AND sm.sender_role NOT IN ('ADMIN','SUPERADMIN')" if is_admin else ""
        visible = "" if is_admin else " AND sm.is_internal_note=0"
        query = f"""SELECT st.*,
            (SELECT COUNT(*) FROM support_messages sm WHERE sm.thread_id=st.id{visible}) AS msg_count,
            (SELECT COUNT(*) FROM support_messages sm
             WHERE sm.thread_id=st.id AND sm.is_internal_note=0 AND sm.sender_id<>?{inbound}
             AND NOT EXISTS (SELECT 1 FROM support_message_reads r
                             WHERE r.reader_id=? AND r.message_id=sm.id)) AS unread_count
            FROM support_threads st WHERE 1=1"""
        params = [uid, uid]

        if not is_admin:
            query += " AND st.user_id = ?"
            params.append(uid)

        if status_filter and status_filter != "ALL":
            query += " AND st.status = ?"
            params.append(status_filter)

        query += " ORDER BY st.updated_at DESC LIMIT 100"
        rows = c.execute(query, params).fetchall()

        # A single bounded query for the latest private sales entry per visible
        # thread. Never include internal messages in customer or operator lists.
        sales = {}
        if is_admin and rows:
            ids = [r["id"] for r in rows]
            placeholders = ",".join("?" for _ in ids)
            notes = c.execute(f"""
                SELECT thread_id, message_text, sender_role, is_internal_note
                FROM (
                    SELECT thread_id, message_text, sender_role, is_internal_note,
                           ROW_NUMBER() OVER (PARTITION BY thread_id ORDER BY created_at DESC, id DESC) AS rn
                    FROM support_messages
                    WHERE thread_id IN ({placeholders}) AND is_internal_note = 1
                      AND sender_role IN ('ADMIN', 'SUPERADMIN') AND message_text LIKE ?
                ) ranked WHERE rn = 1
            """, (*ids, "RIQ-SALES/1 %")).fetchall()
            sales = {r["thread_id"]: dict(r) for r in notes}

        threads = []
        for r in rows:
            d = dict(r)
            threads.append({
                "id": d["id"],
                **({"sales_note": sales.get(d["id"])} if is_admin else {}),
                "user_id": d["user_id"],
                "user_name": d.get("user_name") or "",
                "customer_name": d.get("user_name") or "",
                "user_email": d.get("user_email") or "",
                "subject": d.get("subject") or "",
                "category": d.get("category") or "GENERAL",
                "status": d.get("status") or "OPEN",
                "assigned_to": d.get("assigned_to") or "RoamingIQ Support Team",
                "unread_count": int(d.get("unread_count") or 0),
                "messages_count": int(d.get("msg_count") or 0),
                "created_at": d.get("created_at"),
                "updated_at": d.get("updated_at"),
            })

        return {"threads": threads, "total": len(threads)}

@router.get("/threads/{thread_id}", dependencies=[Depends(get_current_user)])
async def get_support_thread(thread_id: str, current_user: dict = Depends(get_current_user)):
    """Get full thread with all visible messages."""
    uid = current_user.get("user_id")
    is_admin = current_user.get("role") in ("ADMIN", "SUPERADMIN")

    with connect() as c:
        th = c.execute("SELECT * FROM support_threads WHERE id = ?", (thread_id,)).fetchone()
        if not th:
            raise HTTPException(status_code=404, detail="Support thread not found")

        if th["user_id"] != uid and not is_admin:
            raise HTTPException(status_code=403, detail="Unauthorized to access this support thread")

        # Fetch messages (hide internal notes from customers and operators)
        _ensure_support_tables(c)
        inbound = " AND sm.sender_role NOT IN ('ADMIN','SUPERADMIN')" if is_admin else ""
        msg_query = f"""SELECT sm.*, CASE WHEN sm.is_internal_note=0 AND sm.sender_id<>?{inbound}
                     AND r.message_id IS NULL THEN 1 ELSE 0 END AS unread
                     FROM support_messages sm LEFT JOIN support_message_reads r
                     ON sm.id=r.message_id AND r.reader_id=? WHERE sm.thread_id=?"""
        if not is_admin:
            msg_query += " AND is_internal_note = 0"
        msg_query += " ORDER BY created_at ASC"

        msg_rows = c.execute(msg_query, (uid, uid, thread_id)).fetchall()
        thread_dict = dict(th)
        thread_dict["customer_name"] = thread_dict.get("user_name", "")

        serialized_messages = []
        for m in msg_rows:
            md = dict(m)
            md["is_internal_note"] = bool(md.get("is_internal_note", 0))
            serialized_messages.append(md)

        return {
            "thread": thread_dict,
            "messages": serialized_messages
        }

@router.post("/threads", dependencies=[Depends(get_current_user)])
async def create_support_thread(req: SupportThreadCreateRequest, current_user: dict = Depends(get_current_user)):
    """Initiate a support conversation (Customer, Operator, or Admin targeting a customer/operator)."""
    subject_clean = (req.subject or "").strip()
    message_clean = (req.message or "").strip()
    if not subject_clean or not message_clean:
        raise HTTPException(status_code=400, detail="Support subject and message are required")

    caller_uid = current_user.get("user_id")
    caller_role = str(current_user.get("role") or "CUSTOMER").upper()
    is_admin = caller_role in ("ADMIN", "SUPERADMIN")
    category_clean = (req.category or ("OPERATOR_SUPPORT" if caller_role == "OPERATOR" else "GENERAL")).strip() or "GENERAL"
    safe_attachment = (req.attachment_url or "").strip() if is_admin else ""

    thread_id = f"sup_{uuid.uuid4().hex[:8]}"
    msg_id = f"smsg_{uuid.uuid4().hex[:8]}"
    now = time.time()

    with connect() as c:
        _ensure_support_tables(c)
        sender_name, sender_email = _resolve_user_identity(
            c,
            caller_uid,
            fallback_name=current_user.get("full_name") or ("RoamingIQ Support" if is_admin else ""),
            fallback_email=current_user.get("email") or ""
        )

        # If Admin initiates a thread for a specific customer/operator, bind thread ownership to target_user_id
        if is_admin and req.target_user_id and req.target_user_id.strip():
            owner_uid = req.target_user_id.strip()
            owner_name, owner_email = _resolve_user_identity(
                c,
                owner_uid,
                fallback_name=(req.target_user_name or "").strip(),
                fallback_email=(req.target_user_email or "").strip()
            )
            initial_status = "WAITING_FOR_CUSTOMER"
        else:
            owner_uid = caller_uid
            owner_name = sender_name
            owner_email = sender_email
            initial_status = "OPEN"

        c.execute("""
        INSERT INTO support_threads (id, user_id, user_name, user_email, subject, category, status, assigned_to, created_at, updated_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, 'RoamingIQ Support Team', ?, ?)
        """, (thread_id, owner_uid, owner_name, owner_email, subject_clean, category_clean, initial_status, now, now))

        c.execute("""
        INSERT INTO support_messages (id, thread_id, sender_role, sender_id, sender_name, message_text, attachment_url, is_internal_note, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?)
        """, (msg_id, thread_id, caller_role, caller_uid, sender_name, message_clean, safe_attachment, now))

    # Dispatch notification outside DB transaction so messaging persistence is never impacted
    if is_admin and owner_uid != caller_uid:
        try:
            fcm_service.send_notification(
                user_id=owner_uid,
                title=f"RoamingIQ Support: {subject_clean[:60]}",
                body=message_clean[:140],
                category="SUPPORT",
                data={"thread_id": thread_id}
            )
        except Exception:
            pass
    elif not is_admin:
        _notify_admins_of_support_activity(subject_clean, message_clean, thread_id, caller_role)

    log_security_event_strict("SUPPORT_THREAD_CREATED", str(caller_uid or "unknown"), caller_role, "SUCCESS",
        f"Created support thread {thread_id} for account {owner_uid}", target_resource_id=thread_id)
    return {"status": "SUCCESS", "thread_id": thread_id, "message": "Support request submitted"}

@router.post("/threads/{thread_id}/reply", dependencies=[Depends(get_current_user)])
async def reply_support_thread(thread_id: str, req: SupportReplyRequest, current_user: dict = Depends(get_current_user)):
    """Reply to support thread (by customer, operator, or admin)."""
    message_clean = (req.message_text or "").strip()
    if not message_clean:
        raise HTTPException(status_code=400, detail="Reply message text cannot be empty")

    uid = current_user.get("user_id")
    role = str(current_user.get("role") or "CUSTOMER").upper()
    is_admin = role in ("ADMIN", "SUPERADMIN")
    if req.is_internal_note and not is_admin:
        raise HTTPException(status_code=403, detail="Administrator permission required")
    if message_clean.startswith("RIQ-SALES/1 ") and not req.is_internal_note:
        raise HTTPException(status_code=400, detail="Sales records must remain private")
    is_internal = bool(req.is_internal_note and is_admin)
    safe_attachment = (req.attachment_url or "").strip() if is_admin else ""

    with connect() as c:
        th = c.execute("SELECT * FROM support_threads WHERE id = ?", (thread_id,)).fetchone()
        if not th:
            raise HTTPException(status_code=404, detail="Support thread not found")

        if th["user_id"] != uid and not is_admin:
            raise HTTPException(status_code=403, detail="Unauthorized")

        uname, _ = _resolve_user_identity(
            c,
            uid,
            fallback_name=current_user.get("full_name") or ("RoamingIQ Support" if is_admin else "Traveler"),
            fallback_email=current_user.get("email") or ""
        )

        msg_id = f"smsg_{uuid.uuid4().hex[:8]}"
        now = time.time()
        c.execute("""
        INSERT INTO support_messages (id, thread_id, sender_role, sender_id, sender_name, message_text, attachment_url, is_internal_note, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, (msg_id, thread_id, role, uid, uname, message_clean, safe_attachment, int(is_internal), now))

        new_status = req.new_status if is_admin else None
        if not new_status:
            if is_admin and is_internal:
                new_status = th["status"]
            elif is_admin:
                new_status = "WAITING_FOR_CUSTOMER"
            else:
                new_status = "OPEN"

        c.execute("UPDATE support_threads SET status = ?, updated_at = ? WHERE id = ?", (new_status, now, thread_id))
        owner_uid = th["user_id"]
        subject = th["subject"]

    # Dispatch notification (skip for internal admin notes)
    if is_admin and not is_internal and owner_uid and owner_uid != uid:
        try:
            fcm_service.send_notification(
                user_id=owner_uid,
                title=f"Support Reply: {subject[:60]}",
                body=message_clean[:140],
                category="SUPPORT",
                data={"thread_id": thread_id, "message_id": msg_id}
            )
        except Exception:
            pass
    elif not is_admin:
        _notify_admins_of_support_activity(subject, message_clean, thread_id, role)

    log_security_event_strict("SUPPORT_THREAD_REPLIED", str(uid or "unknown"), role, "SUCCESS",
        f"Added message {msg_id} to support thread {thread_id}", target_resource_id=thread_id)
    return {"status": "SUCCESS", "message_id": msg_id, "updated_status": new_status}

@router.put("/threads/{thread_id}/status", dependencies=[Depends(get_current_user)])
async def update_thread_status(thread_id: str, req: StatusUpdateRequest, current_user: dict = Depends(get_current_user)):
    """Admin updates ticket status (Open, In Progress, Waiting for Customer, Resolved, Closed) and assigned staff."""
    if current_user.get("role") not in ("ADMIN", "SUPERADMIN"):
        raise HTTPException(status_code=403, detail="Administrator permission required")

    with connect() as c:
        th = c.execute("SELECT id FROM support_threads WHERE id = ?", (thread_id,)).fetchone()
        if not th:
            raise HTTPException(status_code=404, detail="Support thread not found")

        updates = ["status = ?", "updated_at = ?"]
        params = [req.status, time.time()]
        if req.assigned_to:
            updates.append("assigned_to = ?")
            params.append(req.assigned_to)

        params.append(thread_id)
        c.execute(f"UPDATE support_threads SET {', '.join(updates)} WHERE id = ?", params)

    actor_id = str(current_user.get("user_id") or "unknown")
    actor_role = str(current_user.get("role") or "ADMIN").upper()
    log_security_event_strict("SUPPORT_THREAD_STATUS_CHANGED", actor_id, actor_role, "SUCCESS",
        f"Support thread {thread_id} status changed to {req.status}", target_resource_id=thread_id)
    return {"status": "SUCCESS", "message": f"Status updated to {req.status}"}
