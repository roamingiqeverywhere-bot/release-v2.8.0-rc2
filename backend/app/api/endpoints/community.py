import json
import time
import uuid
from typing import List, Optional, Dict, Any
try:
    from fastapi import APIRouter, Depends, Header, Query
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    def Header(default=None): return default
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

from ...core.db import connect
from ...core.auth import get_current_user, HTTPException, log_security_event_strict

router = APIRouter(prefix="/community", tags=["Travel Community Social Media"])

class PostCreateRequest(BaseModel):
    caption: str
    media_urls: List[str] = []
    post_type: str = "PHOTO" # PHOTO, CAROUSEL, VIDEO, STORY, EXPERIENCE
    destination_tag: Optional[str] = ""
    package_tag_id: Optional[str] = ""
    package_tag_title: Optional[str] = ""
    hashtags: List[str] = []

class CommentCreateRequest(BaseModel):
    comment_text: str
    parent_comment_id: Optional[str] = None

class ReportRequest(BaseModel):
    target_type: str # POST, USER, COMMENT
    target_id: str
    reason: str

class BlockRequest(BaseModel):
    blocked_user_id: str

def check_is_verified_traveller(c, user_id: str) -> bool:
    """Verifies user has at least one confirmed RoamingIQ booking."""
    row = c.execute(
        "SELECT COUNT(*) FROM bookings WHERE user_id = ? AND status IN ('CONFIRMED', 'PAID', 'ACCEPTED')",
        (user_id,)
    ).fetchone()
    return bool(row and row[0] > 0)

@router.get("/posts")
async def get_posts_feed(
    destination: Optional[str] = None,
    hashtag: Optional[str] = None,
    search: Optional[str] = None,
    user_id_filter: Optional[str] = None,
    current_user_id: Optional[str] = None
):
    """Retrieve social community feed with likes, verification badge, and comments count."""
    with connect() as c:
        query = "SELECT * FROM community_posts WHERE status = 'ACTIVE'"
        params = []

        if destination and destination != "All":
            query += " AND LOWER(destination_tag) = ?"
            params.append(destination.lower())

        if hashtag:
            query += " AND hashtags_json LIKE ?"
            params.append(f"%{hashtag.lower()}%")

        if user_id_filter:
            query += " AND user_id = ?"
            params.append(user_id_filter)

        if search:
            query += " AND (LOWER(caption) LIKE ? OR LOWER(destination_tag) LIKE ? OR LOWER(author_name) LIKE ?)"
            s = f"%{search.lower()}%"
            params.extend([s, s, s])

        query += " ORDER BY created_at DESC LIMIT 50"
        rows = c.execute(query, params).fetchall()

        posts = []
        for r in rows:
            d = dict(r)
            pid = d["id"]

            # Check if current viewer liked this post
            is_liked = False
            is_saved = False
            if current_user_id:
                like_row = c.execute("SELECT 1 FROM post_likes WHERE post_id = ? AND user_id = ?", (pid, current_user_id)).fetchone()
                is_liked = bool(like_row)
                save_row = c.execute("SELECT 1 FROM saved_posts WHERE post_id = ? AND user_id = ?", (pid, current_user_id)).fetchone()
                is_saved = bool(save_row)

            # Accurate count
            real_likes = c.execute("SELECT COUNT(*) FROM post_likes WHERE post_id = ?", (pid,)).fetchone()[0]
            real_comments = c.execute("SELECT COUNT(*) FROM post_comments WHERE post_id = ?", (pid,)).fetchone()[0]

            posts.append({
                "id": d["id"],
                "user_id": d["user_id"],
                "author_name": d["author_name"],
                "author_handle": d["author_handle"],
                "author_avatar": d["author_avatar"],
                "is_verified_traveller": bool(d.get("is_verified_traveller", 0)),
                "post_type": d.get("post_type", "PHOTO"),
                "caption": d["caption"],
                "media_urls": json.loads(d.get("media_urls_json") or "[]"),
                "destination_tag": d.get("destination_tag", ""),
                "package_tag_id": d.get("package_tag_id", ""),
                "package_tag_title": d.get("package_tag_title", ""),
                "hashtags": json.loads(d.get("hashtags_json") or "[]"),
                "likes_count": max(d.get("likes_count", 0), real_likes),
                "comments_count": max(d.get("comments_count", 0), real_comments),
                "is_liked": is_liked,
                "is_saved": is_saved,
                "created_at": d["created_at"]
            })

        return {"posts": posts, "total": len(posts)}

@router.post("/posts", dependencies=[Depends(get_current_user)])
async def create_post(req: PostCreateRequest, current_user: dict = Depends(get_current_user)):
    """Create a new community social post (text + up to 4 images)."""
    caption_clean = (req.caption or "").strip()
    media_clean = [u.strip() for u in (req.media_urls or []) if u and u.strip()][:4]
    if not caption_clean and not media_clean:
        raise HTTPException(status_code=422, detail="Post must include caption text or at least one image.")
    if len(req.media_urls or []) > 4:
        raise HTTPException(status_code=422, detail="A post can include at most 4 images.")

    uid = current_user.get("user_id")
    uname = current_user.get("full_name") or current_user.get("email", "Traveler").split("@")[0]
    handle = "@" + uname.lower().replace(" ", "_")

    post_id = f"post_{uuid.uuid4().hex[:8]}"
    now = time.time()

    with connect() as c:
        # Check if author is a verified traveler
        is_verified = check_is_verified_traveller(c, uid)

        # Get avatar from users table or default
        avatar = ""

        c.execute("""
        INSERT INTO community_posts (
            id, user_id, author_name, author_handle, author_avatar, is_verified_traveller,
            post_type, caption, media_urls_json, destination_tag, package_tag_id,
            package_tag_title, hashtags_json, likes_count, comments_count, is_reported,
            status, created_at
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 0, 'ACTIVE', ?)
        """, (
            post_id, uid, uname, handle, avatar, int(is_verified),
            req.post_type, caption_clean, json.dumps(media_clean),
            req.destination_tag or "", req.package_tag_id or "", req.package_tag_title or "",
            json.dumps(req.hashtags), now
        ))

    log_security_event_strict("CUSTOMER_COMMUNITY_POST_CREATED", str(uid or "unknown"),
        str(current_user.get("role") or "CUSTOMER"), "SUCCESS", f"Created community post {post_id}", target_resource_id=post_id)
    return {
        "status": "SUCCESS",
        "post_id": post_id,
        "is_verified_traveller": is_verified,
        "message": "Post published to RoamingIQ Community"
    }

@router.post("/posts/{post_id}/like", dependencies=[Depends(get_current_user)])
async def toggle_like(post_id: str, current_user: dict = Depends(get_current_user)):
    """Like or unlike a post."""
    uid = current_user.get("user_id")
    with connect() as c:
        existing = c.execute("SELECT 1 FROM post_likes WHERE post_id = ? AND user_id = ?", (post_id, uid)).fetchone()
        if existing:
            c.execute("DELETE FROM post_likes WHERE post_id = ? AND user_id = ?", (post_id, uid))
            c.execute("UPDATE community_posts SET likes_count = MAX(0, likes_count - 1) WHERE id = ?", (post_id,))
            liked = False
        else:
            c.execute("INSERT OR REPLACE INTO post_likes (post_id, user_id, created_at) VALUES (?, ?, ?)", (post_id, uid, time.time()))
            c.execute("UPDATE community_posts SET likes_count = likes_count + 1 WHERE id = ?", (post_id,))
            liked = True

        count = c.execute("SELECT likes_count FROM community_posts WHERE id = ?", (post_id,)).fetchone()
        likes_count = count[0] if count else 0
        return {"liked": liked, "likes_count": likes_count}

@router.get("/posts/{post_id}/comments")
async def get_comments(post_id: str):
    """Retrieve comments for a community post."""
    with connect() as c:
        rows = c.execute(
            "SELECT * FROM post_comments WHERE post_id = ? ORDER BY created_at ASC",
            (post_id,)
        ).fetchall()
        comments = [dict(r) for r in rows]
        return {"comments": comments, "total": len(comments)}

@router.post("/posts/{post_id}/comments", dependencies=[Depends(get_current_user)])
async def add_comment(post_id: str, req: CommentCreateRequest, current_user: dict = Depends(get_current_user)):
    """Add a comment to a post."""
    uid = current_user.get("user_id")
    uname = current_user.get("full_name") or current_user.get("email", "Traveler").split("@")[0]
    comm_id = f"comm_{uuid.uuid4().hex[:8]}"
    now = time.time()

    with connect() as c:
        is_verified = check_is_verified_traveller(c, uid)
        avatar = "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80"

        c.execute("""
        INSERT INTO post_comments (id, post_id, user_id, author_name, author_avatar, is_verified_traveller, comment_text, parent_comment_id, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, (comm_id, post_id, uid, uname, avatar, int(is_verified), req.comment_text, req.parent_comment_id, now))

        c.execute("UPDATE community_posts SET comments_count = comments_count + 1 WHERE id = ?", (post_id,))

    log_security_event_strict("CUSTOMER_COMMUNITY_COMMENT_CREATED", str(uid or "unknown"),
        str(current_user.get("role") or "CUSTOMER"), "SUCCESS", f"Commented on post {post_id}", target_resource_id=comm_id)
    return {
        "status": "SUCCESS",
        "comment": {
            "id": comm_id,
            "post_id": post_id,
            "user_id": uid,
            "author_name": uname,
            "author_avatar": avatar,
            "is_verified_traveller": is_verified,
            "comment_text": req.comment_text,
            "created_at": now
        }
    }

@router.delete("/posts/{post_id}", dependencies=[Depends(get_current_user)])
async def delete_post(post_id: str, current_user: dict = Depends(get_current_user)):
    """Delete own post, or admin removes post."""
    uid = current_user.get("user_id")
    is_admin = current_user.get("role") in ("ADMIN", "SUPERADMIN")

    with connect() as c:
        post = c.execute("SELECT user_id FROM community_posts WHERE id = ?", (post_id,)).fetchone()
        if not post:
            raise HTTPException(status_code=404, detail="Post not found")
        if post["user_id"] != uid and not is_admin:
            raise HTTPException(status_code=403, detail="You can only delete your own posts")

        c.execute("UPDATE community_posts SET status='REMOVED' WHERE id = ?", (post_id,))
        # Retain post, likes and comments for moderation/audit history.
    log_security_event_strict("COMMUNITY_POST_REMOVED", str(uid or "unknown"),
        str(current_user.get("role") or "CUSTOMER"), "SUCCESS", f"Removed community post {post_id}; content retained", target_resource_id=post_id)
    return {"status": "SUCCESS", "message": "Post removed"}

@router.post("/follow/{target_user_id}", dependencies=[Depends(get_current_user)])
async def toggle_follow(target_user_id: str, current_user: dict = Depends(get_current_user)):
    """Follow or unfollow another traveler."""
    follower_id = current_user.get("user_id")
    if follower_id == target_user_id:
        raise HTTPException(status_code=400, detail="Cannot follow yourself")

    with connect() as c:
        exists = c.execute(
            "SELECT 1 FROM user_follows WHERE follower_id = ? AND following_id = ?",
            (follower_id, target_user_id)
        ).fetchone()

        if exists:
            c.execute("DELETE FROM user_follows WHERE follower_id = ? AND following_id = ?", (follower_id, target_user_id))
            following = False
        else:
            c.execute("INSERT INTO user_follows (follower_id, following_id, created_at) VALUES (?, ?, ?)", (follower_id, target_user_id, time.time()))
            following = True

        follower_count = c.execute("SELECT COUNT(*) FROM user_follows WHERE following_id = ?", (target_user_id,)).fetchone()[0]
        return {"following": following, "followers_count": follower_count}

@router.get("/users/{user_id}/profile")
async def get_user_community_profile(user_id: str, current_user_id: Optional[str] = None):
    """Get traveler profile with stats, verified badge, and recent posts."""
    with connect() as c:
        user_row = c.execute("SELECT * FROM users WHERE id = ?", (user_id,)).fetchone()
        post_rows = c.execute(
            "SELECT * FROM community_posts WHERE user_id = ? AND status = 'ACTIVE' ORDER BY created_at DESC LIMIT 50",
            (user_id,),
        ).fetchall()

        first_post = dict(post_rows[0]) if post_rows else None
        name = (user_row["full_name"] if user_row else (first_post["author_name"] if first_post else "Traveler"))
        handle = (first_post["author_handle"] if first_post and first_post.get("author_handle") else "@" + name.lower().replace(" ", "_"))
        avatar = (
            (user_row["avatar_url"] if user_row and "avatar_url" in user_row.keys() and user_row["avatar_url"] else "")
            or (first_post["author_avatar"] if first_post and first_post.get("author_avatar") else "")
            or "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80"
        )
        bio = (user_row["bio"] if user_row and "bio" in user_row.keys() and user_row["bio"] else "Explorer on RoamingIQ Travel Community")

        is_verified = check_is_verified_traveller(c, user_id) or bool(first_post and first_post.get("is_verified_traveller"))
        posts_count = len(post_rows)
        followers_count = c.execute("SELECT COUNT(*) FROM user_follows WHERE following_id = ?", (user_id,)).fetchone()[0]
        following_count = c.execute("SELECT COUNT(*) FROM user_follows WHERE follower_id = ?", (user_id,)).fetchone()[0]

        is_followed = False
        if current_user_id:
            f = c.execute("SELECT 1 FROM user_follows WHERE follower_id = ? AND following_id = ?", (current_user_id, user_id)).fetchone()
            is_followed = bool(f)

        formatted_posts = []
        for r in post_rows:
            d = dict(r)
            try:
                d["media_urls"] = json.loads(d.pop("media_urls_json", "[]") or "[]")
            except Exception:
                d["media_urls"] = []
            try:
                d["hashtags"] = json.loads(d.pop("hashtags_json", "[]") or "[]")
            except Exception:
                d["hashtags"] = []
            d["is_verified_traveller"] = bool(d.get("is_verified_traveller", 0))
            d["is_liked"] = False
            formatted_posts.append(d)

        return {
            "user_id": user_id,
            "full_name": name,
            "handle": handle,
            "avatar": avatar,
            "bio": bio,
            "is_verified_traveller": is_verified,
            "posts_count": posts_count,
            "followers_count": followers_count,
            "following_count": following_count,
            "is_followed": is_followed,
            "posts": formatted_posts,
        }

@router.post("/report", dependencies=[Depends(get_current_user)])
async def report_content(req: ReportRequest, current_user: dict = Depends(get_current_user)):
    """Report inappropriate community content or user."""
    rep_id = f"rep_{uuid.uuid4().hex[:8]}"
    uid = current_user.get("user_id")
    with connect() as c:
        c.execute("""
        INSERT INTO content_reports (id, reporter_id, target_type, target_id, reason, status, created_at)
        VALUES (?, ?, ?, ?, ?, 'PENDING', ?)
        """, (rep_id, uid, req.target_type, req.target_id, req.reason, time.time()))

        if req.target_type == "POST":
            c.execute("UPDATE community_posts SET is_reported = 1 WHERE id = ?", (req.target_id,))

        return {"status": "SUCCESS", "report_id": rep_id, "message": "Report submitted for moderation"}

@router.post("/block", dependencies=[Depends(get_current_user)])
async def block_user(req: BlockRequest, current_user: dict = Depends(get_current_user)):
    """Block a user."""
    uid = current_user.get("user_id")
    with connect() as c:
        c.execute("INSERT OR REPLACE INTO blocked_users (user_id, blocked_user_id, created_at) VALUES (?, ?, ?)", (uid, req.blocked_user_id, time.time()))
        return {"status": "SUCCESS", "message": "User blocked"}


@router.get("/announcements")
async def list_community_announcements():
    """Returns persisted admin platform broadcasts and travel advisories."""
    announcements = []
    seen = set()
    with connect() as c:
        rows = c.execute(
            "SELECT id, title, body, category, created_at FROM notifications WHERE category IN ('SYSTEM', 'ANNOUNCEMENT') ORDER BY created_at DESC LIMIT 100"
        ).fetchall()
    for r in rows:
        key = (r["title"], r["body"])
        if key in seen:
            continue
        seen.add(key)
        announcements.append({
            "id": r["id"],
            "title": r["title"],
            "content": r["body"],
            "author": "RoamingIQ Admin Central",
            "created_at": r["created_at"],
        })
    return {"status": "SUCCESS", "announcements": announcements, "total": len(announcements)}
