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
from ...core.auth import get_current_user, HTTPException
from ...services.fcm_service import fcm_service

router = APIRouter(prefix="/chat", tags=["Private Chat & Group Trip Community"])

class SendMessageRequest(BaseModel):
    receiver_id: str
    message_text: str
    media_url: Optional[str] = ""

class GroupTripPostRequest(BaseModel):
    message_text: str
    media_url: Optional[str] = ""

class GroupTripAnnouncementRequest(BaseModel):
    title: str
    body: str

@router.get("/users/search", dependencies=[Depends(get_current_user)])
async def search_travelers(q: str = "", current_user: dict = Depends(get_current_user)):
    """Search registered travelers to start a conversation."""
    my_id = current_user.get("user_id")
    with connect() as c:
        rows = c.execute(
            "SELECT id, full_name, email, role FROM users WHERE id != ? AND (LOWER(full_name) LIKE ? OR LOWER(email) LIKE ?) LIMIT 20",
            (my_id, f"%{q.lower()}%", f"%{q.lower()}%")
        ).fetchall()

        results = []
        for r in rows:
            results.append({
                "user_id": r["id"],
                "full_name": r["full_name"],
                "email": r["email"],
                "avatar": "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80"
            })
        return {"users": results}

@router.get("/conversations", dependencies=[Depends(get_current_user)])
async def list_conversations(current_user: dict = Depends(get_current_user)):
    """List 1-on-1 conversations for current user with unread counts."""
    my_id = current_user.get("user_id")
    with connect() as c:
        rows = c.execute(
            """
            SELECT * FROM user_conversations 
            WHERE user_a_id = ? OR user_b_id = ?
            ORDER BY last_message_time DESC
            """,
            (my_id, my_id)
        ).fetchall()

        conversations = []
        for r in rows:
            d = dict(r)
            is_user_a = (d["user_a_id"] == my_id)
            other_id = d["user_b_id"] if is_user_a else d["user_a_id"]
            other_name = d["user_b_name"] if is_user_a else d["user_a_name"]
            other_avatar = d["user_b_avatar"] if is_user_a else d["user_a_avatar"]
            unread = d["unread_count_a"] if is_user_a else d["unread_count_b"]

            conversations.append({
                "id": d["id"],
                "other_user_id": other_id,
                "other_user_name": other_name,
                "other_user_avatar": other_avatar or "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80",
                "last_message": d["last_message_text"],
                "last_time": d["last_message_time"],
                "unread_count": unread
            })

        return {"conversations": conversations}

@router.get("/conversations/{conversation_id}/messages", dependencies=[Depends(get_current_user)])
async def get_conversation_messages(conversation_id: str, current_user: dict = Depends(get_current_user)):
    """Retrieve messages in a private 1-on-1 conversation. Strict privacy enforced."""
    my_id = current_user.get("user_id")
    with connect() as c:
        conv = c.execute("SELECT * FROM user_conversations WHERE id = ?", (conversation_id,)).fetchone()
        if not conv:
            raise HTTPException(status_code=404, detail="Conversation not found")

        # Privacy check: only user_a or user_b can view
        if conv["user_a_id"] != my_id and conv["user_b_id"] != my_id:
            raise HTTPException(status_code=403, detail="Unauthorized to view this private conversation")

        # Mark read for this user
        if conv["user_a_id"] == my_id:
            c.execute("UPDATE user_conversations SET unread_count_a = 0 WHERE id = ?", (conversation_id,))
        else:
            c.execute("UPDATE user_conversations SET unread_count_b = 0 WHERE id = ?", (conversation_id,))

        c.execute("UPDATE chat_messages SET is_read = 1 WHERE conversation_id = ? AND receiver_id = ?", (conversation_id, my_id))

        rows = c.execute(
            "SELECT * FROM chat_messages WHERE conversation_id = ? ORDER BY timestamp ASC",
            (conversation_id,)
        ).fetchall()

        messages = []
        for r in rows:
            md = dict(r)
            md["is_delivered"] = bool(md.get("is_delivered", 1))
            md["is_read"] = bool(md.get("is_read", 0))
            messages.append(md)
        return {"messages": messages, "total": len(messages)}

@router.post("/messages", dependencies=[Depends(get_current_user)])
async def send_private_message(req: SendMessageRequest, current_user: dict = Depends(get_current_user)):
    """Send a 1-to-1 private text-only chat message to another traveler."""
    sender_id = current_user.get("user_id")
    is_admin = current_user.get("role") in ("ADMIN", "SUPERADMIN")
    text_clean = (req.message_text or "").strip()
    if not text_clean:
        raise HTTPException(status_code=400, detail="Message text cannot be empty")
    if not req.receiver_id or req.receiver_id == sender_id:
        raise HTTPException(status_code=400, detail="Valid recipient user_id is required")

    # Enforce strictly text-only direct messaging for non-admin users
    safe_media_url = (req.media_url or "").strip() if is_admin else ""
    now = time.time()

    with connect() as c:
        receiver_row = c.execute("SELECT id, full_name, email FROM users WHERE id = ?", (req.receiver_id,)).fetchone()
        if not receiver_row:
            raise HTTPException(status_code=404, detail="Recipient user not found")

        sender_row = c.execute("SELECT full_name, email FROM users WHERE id = ?", (sender_id,)).fetchone()
        sender_name = (
            current_user.get("full_name")
            or (sender_row["full_name"] if sender_row else "")
            or (current_user.get("email") or "").split("@")[0]
            or "Traveler"
        )
        receiver_name = receiver_row["full_name"] or (receiver_row["email"] or "").split("@")[0] or "Traveler"

        # Check if blocked
        blocked = c.execute(
            "SELECT 1 FROM blocked_users WHERE (user_id = ? AND blocked_user_id = ?) OR (user_id = ? AND blocked_user_id = ?)",
            (sender_id, req.receiver_id, req.receiver_id, sender_id)
        ).fetchone()
        if blocked:
            raise HTTPException(status_code=400, detail="Cannot send message: user is blocked")

        # Find or create conversation
        conv = c.execute(
            """
            SELECT * FROM user_conversations 
            WHERE (user_a_id = ? AND user_b_id = ?) OR (user_a_id = ? AND user_b_id = ?)
            """,
            (sender_id, req.receiver_id, req.receiver_id, sender_id)
        ).fetchone()

        if conv:
            conv_id = conv["id"]
            if conv["user_a_id"] == sender_id:
                c.execute(
                    "UPDATE user_conversations SET last_message_text = ?, last_message_time = ?, unread_count_b = unread_count_b + 1 WHERE id = ?",
                    (text_clean, now, conv_id)
                )
            else:
                c.execute(
                    "UPDATE user_conversations SET last_message_text = ?, last_message_time = ?, unread_count_a = unread_count_a + 1 WHERE id = ?",
                    (text_clean, now, conv_id)
                )
        else:
            conv_id = f"conv_{uuid.uuid4().hex[:8]}"
            c.execute("""
            INSERT INTO user_conversations (
                id, user_a_id, user_b_id, user_a_name, user_b_name,
                user_a_avatar, user_b_avatar, last_message_text, last_message_time,
                unread_count_a, unread_count_b, created_at
            ) VALUES (?, ?, ?, ?, ?, '', '', ?, ?, 0, 1, ?)
            """, (conv_id, sender_id, req.receiver_id, sender_name, receiver_name, text_clean, now, now))

        # Insert message
        msg_id = f"msg_{uuid.uuid4().hex[:8]}"
        c.execute("""
        INSERT INTO chat_messages (
            id, conversation_id, sender_id, sender_name, receiver_id,
            message_text, media_url, timestamp, is_delivered, is_read
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1, 0)
        """, (msg_id, conv_id, sender_id, sender_name, req.receiver_id, text_clean, safe_media_url, now))

    # Dispatch notification to recipient via existing FCM/in-app notification infrastructure
    try:
        fcm_service.send_notification(
            user_id=req.receiver_id,
            title=f"New message from {sender_name}",
            body=text_clean[:140],
            category="MESSAGE",
            data={"conversation_id": conv_id, "sender_id": sender_id, "message_id": msg_id}
        )
    except Exception:
        pass

    return {
        "status": "SUCCESS",
        "conversation_id": conv_id,
        "message": {
            "id": msg_id,
            "conversation_id": conv_id,
            "sender_id": sender_id,
            "sender_name": sender_name,
            "receiver_id": req.receiver_id,
            "message_text": text_clean,
            "media_url": safe_media_url,
            "timestamp": now,
            "is_delivered": True,
            "is_read": False
        }
    }

# ==============================================================================
# GROUP TRIP COMMUNITY ENDPOINTS
# ==============================================================================

@router.get("/group-trips/{package_id}", dependencies=[Depends(get_current_user)])
async def get_group_trip_community(package_id: str, current_user: dict = Depends(get_current_user)):
    """Access the group trip community space for a package."""
    my_id = current_user.get("user_id")
    is_admin = current_user.get("role") in ("ADMIN", "SUPERADMIN")

    with connect() as c:
        gt = c.execute("SELECT * FROM group_trips WHERE package_id = ?", (package_id,)).fetchone()
        if not gt:
            # Check package exists
            pkg = c.execute("SELECT * FROM packages WHERE id = ?", (package_id,)).fetchone()
            if not pkg:
                raise HTTPException(status_code=404, detail="Package not found")
            
            # Create group trip record
            gt_id = f"gt_{package_id}"
            now = time.time()
            c.execute("""
            INSERT INTO group_trips (id, package_id, trip_title, destination, departure_date, max_capacity, confirmed_count, announcements_json, status, created_at)
            VALUES (?, ?, ?, ?, '2026-11-28', ?, 0, '[]', 'CONFIRMED', ?)
            """, (gt_id, package_id, pkg["title"], pkg["destination"], pkg.get("max_group_size", 20), now))
            gt = c.execute("SELECT * FROM group_trips WHERE id = ?", (gt_id,)).fetchone()

        gt_id = gt["id"]
        members = c.execute("SELECT * FROM group_trip_members WHERE group_trip_id = ?", (gt_id,)).fetchall()
        # Check if user has a confirmed booking for this package
        has_booking = c.execute(
            "SELECT id, guest_name FROM bookings WHERE user_id = ? AND item_id = ? AND status IN ('CONFIRMED', 'PAID', 'ACCEPTED')",
            (my_id, package_id)
        ).fetchone()

        if has_booking and not any(m["user_id"] == my_id for m in members):
            u_name = has_booking["guest_name"] or current_user.get("full_name") or "Traveler"
            c.execute("""
            INSERT OR REPLACE INTO group_trip_members (group_trip_id, user_id, user_name, user_avatar, booking_id, joined_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """, (gt_id, my_id, u_name, "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80", has_booking["id"], time.time()))
            members = c.execute("SELECT * FROM group_trip_members WHERE group_trip_id = ?", (gt_id,)).fetchall()

        is_member = any(m["user_id"] == my_id for m in members) or bool(has_booking) or is_admin

        # Fetch messages
        messages = []
        if is_member:
            msg_rows = c.execute(
                "SELECT * FROM group_trip_messages WHERE group_trip_id = ? ORDER BY created_at ASC",
                (gt_id,)
            ).fetchall()
            messages = [dict(m) for m in msg_rows]

        d_gt = dict(gt)
        return {
            "group_trip_id": gt_id,
            "package_id": package_id,
            "trip_title": d_gt["trip_title"],
            "destination": d_gt["destination"],
            "departure_date": d_gt["departure_date"],
            "max_capacity": d_gt["max_capacity"],
            "confirmed_count": len(members),
            "is_authorized_member": is_member,
            "announcements": json.loads(d_gt.get("announcements_json") or "[]"),
            "members": [dict(m) for m in members],
            "messages": messages
        }

@router.post("/group-trips/{package_id}/messages", dependencies=[Depends(get_current_user)])
async def post_group_trip_message(package_id: str, req: GroupTripPostRequest, current_user: dict = Depends(get_current_user)):
    """Post in group trip discussion stream. Only authorized members or admin can post."""
    my_id = current_user.get("user_id")
    my_name = current_user.get("full_name") or "Traveler"
    is_admin = current_user.get("role") in ("ADMIN", "SUPERADMIN")

    with connect() as c:
        gt = c.execute("SELECT id FROM group_trips WHERE package_id = ?", (package_id,)).fetchone()
        if not gt:
            raise HTTPException(status_code=404, detail="Group trip community not found")

        gt_id = gt["id"]
        is_member = c.execute("SELECT 1 FROM group_trip_members WHERE group_trip_id = ? AND user_id = ?", (gt_id, my_id)).fetchone()
        if not is_member and not is_admin:
            raise HTTPException(status_code=403, detail="You must be a confirmed participant to chat in this group")

        msg_id = f"gt_msg_{uuid.uuid4().hex[:8]}"
        now = time.time()
        c.execute("""
        INSERT INTO group_trip_messages (id, group_trip_id, sender_id, sender_name, sender_avatar, message_text, media_url, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """, (
            msg_id, gt_id, my_id, my_name,
            "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80",
            req.message_text, req.media_url or "", now
        ))

        return {
            "status": "SUCCESS",
            "message": {
                "id": msg_id,
                "group_trip_id": gt_id,
                "sender_id": my_id,
                "sender_name": my_name,
                "message_text": req.message_text,
                "media_url": req.media_url or "",
                "created_at": now
            }
        }
