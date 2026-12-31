import asyncio
import time
try:
    from fastapi import APIRouter, Depends, Header, HTTPException, Query, Response
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
        def put(self, *args, **kwargs): return lambda f: f
        def delete(self, *args, **kwargs): return lambda f: f
    class HTTPException(Exception):
        def __init__(self, status_code: int, detail: str = ""):
            super().__init__(detail)
            self.status_code = status_code
            self.detail = detail
    def Header(default=None): return default
    def Depends(dependency=None): return dependency
    def Query(default=None, **kwargs): return default
    class Response:
        def __init__(self, content="", media_type="", status_code=200, headers=None, **kwargs):
            self.content = content
            self.media_type = media_type
            self.status_code = status_code
            self.headers = headers or {}
            self.body = content.encode("utf-8") if isinstance(content, str) else (content or b"")

try:
    from pydantic import BaseModel
except ImportError:
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__

import csv
import io
import re
import uuid
from typing import Dict, Any, Optional, List
from ...core.config import settings
from ...core.cache import cache
from ...core.rate_limiter import rate_limiter
from ...core.auth import require_admin_key, log_security_event_strict, hash_password, resolve_operator_type
from ...core.admin_permissions import require_admin_permission, require_superadmin
from ...core.db import connect, connect_write_tx, lock_row_clause, get_database_status, is_database_ready
from ...services.firestore_sync import firestore_sync

router = APIRouter(prefix="/admin", tags=["Admin Portal & Platform Management"])

@router.get("/payments/razorpay/status", dependencies=[Depends(require_admin_permission("payments.read"))])
async def get_admin_razorpay_status():
    from .payments import credentials_status, lifecycle_ready, checkout_active, managed_credentials
    return {**await credentials_status(), "checkout_enabled": checkout_active(), "can_activate": lifecycle_ready() and (settings.RAZORPAY_CHECKOUT_ENABLED or managed_credentials())}


from pydantic import SecretStr

class RazorpayCredentialsRequest(BaseModel):
    key_id: SecretStr
    key_secret: SecretStr
    webhook_secret: SecretStr

@router.put("/payments/razorpay/credentials")
def configure_razorpay_credentials(body: RazorpayCredentialsRequest, actor=Depends(require_admin_permission("payments.manage"))):
    from ...services.razorpay_settings import save_credentials
    from .payments import checkout_active
    result = save_credentials({k:getattr(body,k).get_secret_value() for k in ("key_id","key_secret","webhook_secret")},actor)
    return {**result,"checkout_enabled":checkout_active()}


class CheckoutSwitch(BaseModel):
    enabled: bool


@router.put("/payments/razorpay/activation")
def configure_checkout(body: CheckoutSwitch, actor=Depends(require_admin_permission("payments.manage"))):
    from .payments import lifecycle_ready, managed_credentials
    if body.enabled and not (lifecycle_ready() and (settings.RAZORPAY_CHECKOUT_ENABLED or managed_credentials())):
        raise HTTPException(status_code=409, detail="Secure release not verified.")
    log_security_event_strict("CHECKOUT_CONFIGURATION", actor["user_id"], actor["role"], "REQUESTED",
                              f"Razorpay enabled={body.enabled}")
    with connect_write_tx() as c:
        c.execute("""INSERT INTO platform_settings(key,value_json,updated_at) VALUES ('razorpay_checkout',?,?)
                     ON CONFLICT(key) DO UPDATE SET value_json=excluded.value_json, updated_at=excluded.updated_at""",
                  (json.dumps(body.enabled), time.time()))
    return {"checkout_enabled": body.enabled}


@router.get("/payments/transactions", dependencies=[Depends(require_admin_permission("payments.read"))])
async def list_admin_payment_transactions(limit: int = 100, offset: int = 0):
    return await asyncio.to_thread(_read_list_admin_payment_transactions, limit, offset)


def _read_list_admin_payment_transactions(limit, offset):
    """Read-only payment history across current and retired gateways; records remain untouched."""
    safe_limit = max(1, min(int(limit or 100), 500))
    safe_offset = max(0, int(offset or 0))
    with connect() as c:
        history = """
            SELECT order_id, booking_id, user_id, gateway, amount_inr, currency, status,
                   payment_id, mode, created_at, verified_at FROM payment_orders
            UNION ALL
            SELECT pt.order_id, pt.booking_id, pt.user_id, 'PAYPUR', pt.amount_inr,
                   pt.currency, pt.status, pt.txn_id, pt.verification_status, pt.created_at, pt.verified_at
            FROM paypur_transactions pt WHERE NOT EXISTS (
                SELECT 1 FROM payment_orders po
                WHERE po.paypur_order_id = pt.order_id OR po.order_id = pt.order_id
            )
        """
        if c.execute("PRAGMA table_info(payu_transactions)").fetchall():
            history += """
                UNION ALL
                SELECT txnid, booking_id, user_id, 'PAYU', amount_inr, currency, status,
                       gateway_reference_id, verification_status, created_at, verified_at
                FROM payu_transactions
            """
        total = c.execute(f"SELECT COUNT(*) AS n FROM ({history}) AS records").fetchone()["n"]
        rows = c.execute(f"SELECT * FROM ({history}) AS records ORDER BY created_at DESC, order_id DESC LIMIT ? OFFSET ?",
                         (safe_limit, safe_offset)).fetchall()
    return {"transactions": [dict(row) for row in rows], "total": total,
            "limit": safe_limit, "offset": safe_offset, "read_only": True}


@router.get("/payments/metrics", dependencies=[Depends(require_admin_permission("payments.read"))])
async def get_admin_payment_metrics():
    return await asyncio.to_thread(_read_get_admin_payment_metrics)


def _read_get_admin_payment_metrics():
    """Read-only aggregate metrics based on the authoritative financial ledger."""
    with connect() as c:
        ledger = c.execute("""SELECT COUNT(*) AS transaction_count, COALESCE(SUM(CASE WHEN UPPER(transaction_type)='CREDIT' THEN amount_inr ELSE 0 END), 0) AS total_collections_inr, COALESCE(SUM(CASE WHEN UPPER(transaction_type)='DEBIT' THEN amount_inr ELSE 0 END), 0) AS total_refunds_inr FROM financial_ledger""").fetchone()
        orders = c.execute("""SELECT SUM(CASE WHEN UPPER(status) IN ('CREATED','PENDING','AUTHORIZED','REVIEW') THEN 1 ELSE 0 END) AS pending_payments, SUM(CASE WHEN UPPER(status) IN ('FAILED','CANCELLED') THEN 1 ELSE 0 END) AS failed_transactions, SUM(CASE WHEN verified_at IS NOT NULL AND UPPER(status) IN ('CAPTURED','SUCCESS','PAID','VERIFIED','BANK_SETTLED') THEN 1 ELSE 0 END) AS successful_transactions FROM payment_orders""").fetchone()
    return {"total_collections_inr": int((ledger["total_collections_inr"] if ledger else 0) or 0), "total_refunds_inr": int((ledger["total_refunds_inr"] if ledger else 0) or 0), "ledger_entries": int((ledger["transaction_count"] if ledger else 0) or 0), "pending_payments": int((orders["pending_payments"] if orders else 0) or 0), "failed_transactions": int((orders["failed_transactions"] if orders else 0) or 0), "successful_transactions": int((orders["successful_transactions"] if orders else 0) or 0), "checkout_enabled": False, "read_only": True}


class StatusUpdateRequest(BaseModel):
    status: str # ACTIVE, SUSPENDED, APPROVED, REJECTED
    reason: Optional[str] = ""

class AdminAllotCoinsRequest(BaseModel):
    coins_delta: int
    reason: Optional[str] = "Admin allotment"

class AdminAllotWalletRequest(BaseModel):
    amount_inr: float
    reason: Optional[str] = "Admin promotional credit"

class AdminCreateOperatorRequest(BaseModel):
    business_name: str
    category: str
    contact_name: str
    contact_email: str
    password: str
    operator_type: Optional[str] = ""

@router.get("/status", dependencies=[Depends(require_admin_permission("admin.dashboard.read"))])
async def get_admin_status(
    admin_auth: Dict[str, Any] = Depends(require_admin_key)
):
    return {
        "status": "OPERATIONAL",
        "environment": settings.ENVIRONMENT,
        "provider_status": {
            "gemini_api_configured": bool(settings.GEMINI_API_KEY),
            "active_model": settings.GEMINI_MODEL,
            "fallback_mode": "DETERMINISTIC_HYBRID_ACTIVE" if not settings.GEMINI_API_KEY else "READY"
        },
        "database": {k: v for k, v in (await asyncio.to_thread(get_database_status)).items() if k not in ("error", "sqlite_path")},
        "firestore_mirror": firestore_sync.get_status(),
        "cache_stats": cache.stats(),
        "prompt_version": settings.PROMPT_VERSION,
        "rate_limit_per_minute": settings.RATE_LIMIT_PER_MINUTE
    }

@router.get("/bookings", dependencies=[Depends(require_admin_permission("bookings.read"))])
async def list_admin_bookings(limit: int = 100, offset: int = 0):
    return await asyncio.to_thread(_read_list_admin_bookings, limit, offset)


def _read_list_admin_bookings(limit, offset):
    safe_limit = max(1, min(limit, 500))
    safe_offset = max(0, offset)
    with connect() as c:
        rows = c.execute(
            "SELECT * FROM bookings ORDER BY created_at DESC LIMIT ? OFFSET ?",
            (safe_limit, safe_offset),
        ).fetchall()
    return [dict(r) for r in rows]

@router.get("/bookings/page", dependencies=[Depends(require_admin_permission("bookings.read"))])
def booking_page(q: str = "", status: str = "", travel: str = "", sort: str = "recent",
                 limit: int = 25, offset: int = 0):
    # Preserve /bookings and its array response for existing clients.
    orders = {"recent": "created_at DESC", "oldest": "created_at ASC",
              "travel": "date ASC", "amount": "amount_paid_inr DESC"}
    groups = {
        "PENDING": ("PENDING", "REQUESTED", "PENDING_OPERATOR_CONFIRMATION", "ACCEPTED",
                    "PAYMENT_PENDING", "AWAITING_UPI_VERIFICATION"),
        "CONFIRMED": ("CONFIRMED", "PAID"), "CANCELLED": ("CANCELLED", "REJECTED"),
        "FAILED": ("PAYMENT_FAILED", "PAYMENT_REJECTED", "FAILED", "EXPIRED"),
        "REFUNDED": ("REFUNDED",), "REFUND_PENDING": ("REFUND_PENDING",),
    }
    if (sort not in orders or status and status not in groups or len(q) > 120
            or not 1 <= limit <= 100 or offset < 0):
        raise HTTPException(status_code=422, detail="Invalid booking filters")
    clauses, args = [], []
    if q.strip():
        fields = ("id", "reference_number", "guest_name", "user_id", "item_title", "date")
        clauses.append("(" + " OR ".join(f"LOWER({f}) LIKE ? ESCAPE '!'" for f in fields) + ")")
        term = q.strip().lower().replace("!", "!!").replace("%", "!%").replace("_", "!_")
        args.extend(["%" + term + "%"] * len(fields))
    if travel:
        clauses.append("date=?")
        args.append(travel)
    if status:
        clauses.append("status IN (" + ",".join("?" for _ in groups[status]) + ")")
        args.extend(groups[status])
    where = " WHERE " + " AND ".join(clauses) if clauses else ""
    with connect() as c:
        rows = c.execute("""SELECT id,reference_number,guest_name,item_title,category,status,date,
            checkout_date,passenger_count,amount_paid_inr,payment_mode,created_at
            FROM bookings""" + where + " ORDER BY " + orders[sort] + ", id ASC LIMIT ? OFFSET ?",
            tuple(args + [limit + 1, offset])).fetchall()
    return {"bookings": [dict(row) for row in rows[:limit]], "more": len(rows) > limit}


@router.get("/bookings/{booking_id}/history", dependencies=[Depends(require_admin_permission("bookings.read"))])
def booking_history(booking_id: str):
    with connect() as c:
        history = c.execute("""SELECT timestamp,event_type,status FROM security_audit_logs
            WHERE target_resource_id=? ORDER BY timestamp DESC LIMIT 100""", (booking_id,)).fetchall()
        orders = c.execute("""SELECT order_id, payment_id, status, created_at FROM payment_orders
            WHERE booking_id=? ORDER BY created_at DESC LIMIT 50""", (booking_id,)).fetchall()
    return {"events": [dict(row) for row in history], "payments": [dict(row) for row in orders]}


@router.get("/users", dependencies=[Depends(require_admin_permission("users.read"))])
async def list_users():
    return await asyncio.to_thread(_read_list_users)


def _read_list_users():
    """Return platform accounts without assuming optional columns were migrated."""
    with connect() as c:
        users = [dict(r) for r in c.execute("""SELECT id, email, full_name, phone, role, status, created_at FROM users ORDER BY created_at DESC""").fetchall()]
        wallet_columns = {str(r["name"]) for r in c.execute("PRAGMA table_info(user_wallets)").fetchall()}
        wallets = {}
        if "user_id" in wallet_columns:
            wallets = {str(r["user_id"]): dict(r) for r in c.execute("SELECT * FROM user_wallets").fetchall()}
        booking_columns = {str(r["name"]) for r in c.execute("PRAGMA table_info(bookings)").fetchall()}
        trip_counts = {}
        if {"user_id", "status"}.issubset(booking_columns):
            rows = c.execute("SELECT user_id, COUNT(*) AS trips_count FROM bookings WHERE status IN ('CONFIRMED','PAID') GROUP BY user_id").fetchall()
            trip_counts = {str(r["user_id"]): int(r["trips_count"] or 0) for r in rows}
    for user in users:
        wallet = wallets.get(str(user.get("id") or ""), {})
        user.setdefault("username", "")
        user.setdefault("travel_style", "Backpacker")
        user.setdefault("home_city", "")
        user.setdefault("preferred_season", "All Season")
        user.setdefault("is_verified", 0)
        user["wallet_balance_inr"] = wallet.get("balance_inr", 0.0)
        user["reward_coins"] = wallet.get("reward_coins", 0)
        user["total_km_explored"] = wallet.get("total_km_explored", 0)
        user["trips_count"] = trip_counts.get(str(user.get("id") or ""), 0)
    return users

@router.post("/users/{user_id}/status", dependencies=[Depends(require_admin_permission("users.manage"))])
async def update_user_status(user_id: str, body: StatusUpdateRequest, admin_auth: Dict[str, Any] = Depends(require_admin_key)):
    target_status = body.status.upper()
    if target_status not in ("ACTIVE", "SUSPENDED"):
        raise HTTPException(status_code=422, detail="User status must be ACTIVE or SUSPENDED")

    with connect() as c:
        user = c.execute("SELECT id, email, status FROM users WHERE id=?", (user_id,)).fetchone()
        if not user:
            raise HTTPException(status_code=404, detail="User not found")
        c.execute("UPDATE users SET status=? WHERE id=?", (target_status, user_id))

    log_security_event_strict("USER_STATUS_CHANGED", str(admin_auth.get("sub") or admin_auth.get("user_id") or "unknown"), str(admin_auth.get("role") or "ADMIN"), "SUCCESS", f"User {user_id} status changed to {target_status}", target_resource_id=user_id)
    return {"status": "SUCCESS", "user_id": user_id, "new_status": target_status}

@router.post("/users/{user_id}/verify", dependencies=[Depends(require_admin_permission("users.manage"))])
async def admin_toggle_user_verify(
    user_id: str,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    actor_id = admin_auth.get("sub") or "admin"
    with connect() as c:
        user = c.execute("SELECT id, is_verified FROM users WHERE id=?", (user_id,)).fetchone()
        if not user:
            raise HTTPException(status_code=404, detail="User not found")
        current_verified = int(user["is_verified"] or 0)
        new_verified = 0 if current_verified == 1 else 1
        c.execute("UPDATE users SET is_verified=? WHERE id=?", (new_verified, user_id))
    log_security_event_strict("USER_VERIFIED_TOGGLED", actor_id, "ADMIN", "SUCCESS", f"User {user_id} is_verified set to {new_verified}", target_resource_id=user_id)
    return {"status": "SUCCESS", "user_id": user_id, "is_verified": bool(new_verified)}

@router.post("/users/{user_id}/allot-coins", dependencies=[Depends(require_admin_permission("users.manage"))])
async def admin_allot_coins(
    user_id: str,
    body: AdminAllotCoinsRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    delta = body.coins_delta
    reason = (body.reason or "Admin allotment").strip()
    actor_id = admin_auth.get("sub") or "admin"
    now = time.time()
    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)
        user = c.execute(f"SELECT id, email FROM users WHERE id=?{row_lock}", (user_id,)).fetchone()
        if not user:
            raise HTTPException(status_code=404, detail="User not found")

        w = c.execute(f"SELECT * FROM user_wallets WHERE user_id=?{row_lock}", (user_id,)).fetchone()
        cur_coins = int(w["reward_coins"]) if w else 0
        new_coins = max(0, cur_coins + delta)

        if w:
            c.execute("UPDATE user_wallets SET reward_coins=?, updated_at=? WHERE user_id=?", (new_coins, now, user_id))
        else:
            c.execute("""
                INSERT INTO user_wallets (user_id, balance_inr, reward_coins, linked_upi_id, member_tier, total_km_explored, visited_places_json, updated_at)
                VALUES (?, 0.0, ?, '', 'Explorer', 0, '[]', ?)
            """, (user_id, new_coins, now))

        tx_id = f"wtx_{uuid.uuid4().hex[:10]}"
        action_type = "CREDIT" if delta >= 0 else "DEBIT"
        c.execute("""
            INSERT INTO wallet_transactions (id, user_id, amount_inr, coins_delta, transaction_type, category, description, reference_id, created_at)
            VALUES (?, ?, 0.0, ?, ?, 'ADMIN_COIN_ALLOTMENT', ?, ?, ?)
        """, (tx_id, user_id, delta, action_type, f"Admin coin adjustment: {reason}", actor_id, now))

    log_security_event_strict("ADMIN_COINS_ALLOTTED", actor_id, "ADMIN", "SUCCESS", f"Allotted {delta:+d} coins to {user_id}: {reason}", target_resource_id=user_id)
    return {"status": "SUCCESS", "user_id": user_id, "previous_coins": cur_coins, "new_coins": new_coins, "delta": delta}

@router.post("/users/{user_id}/allot-wallet", dependencies=[Depends(require_admin_permission("users.manage"))])
async def admin_allot_wallet(
    user_id: str,
    body: AdminAllotWalletRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    amount = float(body.amount_inr)
    reason = (body.reason or "Admin promotional credit").strip()
    actor_id = admin_auth.get("sub") or "admin"
    now = time.time()
    with connect_write_tx() as c:
        row_lock = lock_row_clause(c)
        user = c.execute(f"SELECT id, email FROM users WHERE id=?{row_lock}", (user_id,)).fetchone()
        if not user:
            raise HTTPException(status_code=404, detail="User not found")

        w = c.execute(f"SELECT * FROM user_wallets WHERE user_id=?{row_lock}", (user_id,)).fetchone()
        cur_bal = float(w["balance_inr"]) if w else 0.0
        new_bal = round(max(0.0, cur_bal + amount), 2)

        if w:
            c.execute("UPDATE user_wallets SET balance_inr=?, updated_at=? WHERE user_id=?", (new_bal, now, user_id))
        else:
            c.execute("""
                INSERT INTO user_wallets (user_id, balance_inr, reward_coins, linked_upi_id, member_tier, total_km_explored, visited_places_json, updated_at)
                VALUES (?, ?, 0, '', 'Explorer', 0, '[]', ?)
            """, (user_id, new_bal, now))

        tx_id = f"wtx_{uuid.uuid4().hex[:10]}"
        action_type = "CREDIT" if amount >= 0 else "DEBIT"
        c.execute("""
            INSERT INTO wallet_transactions (id, user_id, amount_inr, coins_delta, transaction_type, category, description, reference_id, created_at)
            VALUES (?, ?, ?, 0, ?, 'ADMIN_PROMO_CREDIT', ?, ?, ?)
        """, (tx_id, user_id, amount, action_type, f"Admin wallet adjustment: {reason}", actor_id, now))

    log_security_event_strict("ADMIN_WALLET_ALLOTTED", actor_id, "ADMIN", "SUCCESS", f"Allotted Rs.{amount:+.2f} to {user_id}: {reason}", target_resource_id=user_id)
    return {"status": "SUCCESS", "user_id": user_id, "previous_balance_inr": cur_bal, "new_balance_inr": new_bal, "delta_inr": amount}

@router.get("/operators", dependencies=[Depends(require_admin_permission("operators.read"))])
async def list_operators():
    return await asyncio.to_thread(_read_list_operators)


def _read_list_operators():
    with connect() as c:
        rows = c.execute("""SELECT id, business_name, category, operator_type, contact_name, contact_email, status, created_at FROM operators ORDER BY created_at DESC""").fetchall()
    result = []
    for row in rows:
        item = dict(row)
        item.setdefault("operator_type", "STAYS_PROVIDER")
        result.append(item)
    return result

@router.post("/operators", dependencies=[Depends(require_admin_permission("operators.manage"))])
async def admin_create_operator(
    body: AdminCreateOperatorRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    email = body.contact_email.strip().lower()
    if not re.match(r"^[^@\s]+@[^@\s]+\.[^@\s]+$", email):
        raise HTTPException(status_code=422, detail="Invalid contact email format")
    if len(body.password) < 6:
        raise HTTPException(status_code=422, detail="Password must be at least 6 characters")
    if not body.business_name.strip() or not body.contact_name.strip():
        raise HTTPException(status_code=422, detail="Business name and contact name are required")

    op_type = resolve_operator_type(body.category, body.operator_type)
    op_id = f"op_{uuid.uuid4().hex[:10]}"
    p_hash, salt = hash_password(body.password)
    now = time.time()
    actor_id = admin_auth.get("sub") or "admin"

    with connect() as c:
        existing = c.execute("SELECT id FROM operators WHERE LOWER(contact_email)=?", (email,)).fetchone()
        if existing:
            raise HTTPException(status_code=409, detail="An operator with this email already exists")

        c.execute("""
            INSERT INTO operators (id, business_name, category, operator_type, contact_name, contact_email, password_hash, salt, status, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'APPROVED', ?)
        """, (
            op_id,
            body.business_name.strip(),
            body.category.strip(),
            op_type,
            body.contact_name.strip(),
            email,
            p_hash,
            salt,
            now,
        ))

    log_security_event_strict("ADMIN_CREATED_OPERATOR", actor_id, "ADMIN", "SUCCESS", f"Created APPROVED operator {op_id} ({op_type}) for {email}", target_resource_id=op_id)
    return {
        "status": "APPROVED",
        "operator_id": op_id,
        "business_name": body.business_name.strip(),
        "category": body.category.strip(),
        "operator_type": op_type,
        "contact_name": body.contact_name.strip(),
        "contact_email": email,
        "created_at": now,
    }

@router.post("/operators/{operator_id}/status", dependencies=[Depends(require_admin_permission("operators.manage"))])
async def update_operator_status(operator_id: str, body: StatusUpdateRequest, admin_auth: Dict[str, Any] = Depends(require_admin_key)):
    target_status = body.status.upper()
    if target_status not in ("APPROVED", "SUBMITTED", "SUSPENDED", "REJECTED"):
        raise HTTPException(status_code=422, detail="Operator status must be APPROVED, SUBMITTED, SUSPENDED, or REJECTED")

    with connect() as c:
        op = c.execute("SELECT id, business_name, status FROM operators WHERE id=?", (operator_id,)).fetchone()
        if not op:
            raise HTTPException(status_code=404, detail="Operator not found")
        c.execute("UPDATE operators SET status=? WHERE id=?", (target_status, operator_id))

    log_security_event_strict("OPERATOR_STATUS_CHANGED", str(admin_auth.get("sub") or admin_auth.get("user_id") or "unknown"), str(admin_auth.get("role") or "ADMIN"), "SUCCESS", f"Operator {operator_id} status set to {target_status}", target_resource_id=operator_id)
    return {"status": "SUCCESS", "operator_id": operator_id, "new_status": target_status}

@router.get("/security-logs", dependencies=[Depends(require_admin_permission("system.alerts.read"))])
async def get_security_audit_logs():
    with connect() as c:
        rows = c.execute("SELECT * FROM security_audit_logs ORDER BY id DESC LIMIT 200").fetchall()
    return [dict(r) for r in rows]

@router.get("/dashboard/summary", dependencies=[Depends(require_admin_permission("reports.financial.read"))])
async def get_admin_dashboard_summary():
    return await asyncio.to_thread(_read_get_admin_dashboard_summary)


def _read_get_admin_dashboard_summary():
    """Fast, read-only dashboard KPIs; avoid the full cross-module report scan."""
    with connect() as c:
        # One snapshot and one round trip for all core counts.
        counts = c.execute("""
            SELECT (SELECT COUNT(*) FROM users) AS users_count,
                   COUNT(*) AS bookings_count,
                   COUNT(CASE WHEN status IN ('REQUESTED','PENDING_OPERATOR_CONFIRMATION','ACCEPTED','PAYMENT_PENDING','PENDING','AWAITING_UPI_VERIFICATION') THEN 1 END) AS pending_count,
                   COUNT(CASE WHEN status IN ('CONFIRMED', 'PAID') THEN 1 END) AS confirmed_count,
                   (SELECT COUNT(*) FROM operators WHERE status='APPROVED') AS operators_count
            FROM bookings
        """).fetchone()
        total_users = int(counts["users_count"])
        total_bookings = int(counts["bookings_count"])
        confirmed_bookings = int(counts["confirmed_count"])
        approved_operators = int(counts["operators_count"])
        extra = {}
        try:
            extra = dict(c.execute("""
                SELECT (SELECT COUNT(*) FROM packages WHERE status='PUBLISHED') AS published_packages,
                  (SELECT COUNT(*) FROM activities WHERE status='PUBLISHED') AS published_activities,
                  (SELECT COUNT(*) FROM operators) AS registered_operators,
                  (SELECT COUNT(*) FROM support_threads WHERE status='OPEN') AS open_threads,
                  (SELECT COUNT(*) FROM user_subscriptions WHERE status='ACTIVE' AND expires_at>?) AS active_passes,
                  (SELECT COUNT(*) FROM payment_orders WHERE status='FAILED') AS failed_orders,
                  (SELECT COALESCE(SUM(amount_paise),0) FROM payment_orders WHERE verified_at IS NOT NULL AND currency='INR' AND
                   ((gateway='RAZORPAY' AND mode='PRODUCTION' AND status='CAPTURED') OR
                    (gateway='PAYPUR' AND mode='PROD' AND status IN ('PAID','BANK_SETTLED')))) AS live_paise,
                  (SELECT COALESCE(SUM(amount_inr),0) FROM financial_ledger WHERE transaction_type='CREDIT') AS credits
            """, (time.time(),)).fetchone())
        except Exception:
            # Older schemas may lack these modules. Never report missing metrics as zero.
            extra = {"metrics_unavailable": True}
        verified_ledger_credits = extra.pop("credits", None)
    return {
        "total_registered_users": total_users,
        "total_bookings_count": total_bookings,
        "confirmed_bookings_count": confirmed_bookings,
        "active_verified_operators": approved_operators,
        "ledger_credit_total_inr": verified_ledger_credits,
        **extra,
        "pending_bookings": int(counts["pending_count"]),
        "summary_source": "read_only_database_aggregates",
    }


@router.get("/reports", dependencies=[Depends(require_admin_permission("reports.financial.read"))])
async def get_business_reports(
    start_date: Optional[float] = None,
    end_date: Optional[float] = None,
):
    return await asyncio.to_thread(_read_get_business_reports, start_date, end_date)


def _read_get_business_reports(start_date, end_date):
    """
    Returns authoritative, non-fabricated platform and financial statistics
    calculated strictly from real database records and settled ledger entries.
    Supports optional epoch-timestamp date filters (start_date, end_date).
    """
    now = time.time()
    booking_where = []
    booking_params: List[Any] = []
    if start_date is not None:
        booking_where.append("created_at >= ?")
        booking_params.append(float(start_date))
    if end_date is not None:
        booking_where.append("created_at <= ?")
        booking_params.append(float(end_date))
    bw_and = (" AND " + " AND ".join(booking_where)) if booking_where else ""
    bw_only = (" WHERE " + " AND ".join(booking_where)) if booking_where else ""

    def _safe_count(c, sql: str, params: tuple = ()) -> int:
        # A failed optional-table query aborts the active PostgreSQL transaction.
        # Isolate each defensive report query so one missing legacy table cannot
        # poison every subsequent metric query on the same connection.
        savepoint = "admin_report_count_guard"
        try:
            c.execute(f"SAVEPOINT {savepoint}")
            row = c.execute(sql, params).fetchone()
            c.execute(f"RELEASE SAVEPOINT {savepoint}")
            return int(row[0] or 0) if row else 0
        except Exception:
            try:
                c.execute(f"ROLLBACK TO SAVEPOINT {savepoint}")
                c.execute(f"RELEASE SAVEPOINT {savepoint}")
            except Exception:
                pass
            return 0

    with connect() as c:
        total_users = _safe_count(c, "SELECT COUNT(*) n FROM users")
        total_ops = _safe_count(c, "SELECT COUNT(*) n FROM operators WHERE status='APPROVED'")
        pending_ops = _safe_count(c, "SELECT COUNT(*) n FROM operators WHERE status='SUBMITTED'")
        total_bookings = _safe_count(c, f"SELECT COUNT(*) n FROM bookings{bw_only}", tuple(booking_params))
        confirmed_bookings = _safe_count(
            c,
            f"SELECT COUNT(*) n FROM bookings WHERE status IN ('CONFIRMED', 'PAID'){bw_and}",
            tuple(booking_params),
        )
        pending_bookings = _safe_count(
            c,
            f"SELECT COUNT(*) n FROM bookings WHERE status IN ('REQUESTED', 'PENDING_OPERATOR_CONFIRMATION', 'ACCEPTED', 'PAYMENT_PENDING', 'AWAITING_UPI_VERIFICATION'){bw_and}",
            tuple(booking_params),
        )
        cancelled_bookings = _safe_count(
            c,
            f"SELECT COUNT(*) n FROM bookings WHERE status IN ('CANCELLED', 'REJECTED', 'REFUNDED'){bw_and}",
            tuple(booking_params),
        )

        try:
            booking_columns = {str(r["name"]) for r in c.execute("PRAGMA table_info(bookings)").fetchall()}
            if {"amount_paid_inr", "status", "created_at"}.issubset(booking_columns):
                revenue_row = c.execute(
                    f"SELECT SUM(amount_paid_inr) s FROM bookings WHERE status IN ('CONFIRMED', 'PAID'){bw_and}",
                    tuple(booking_params),
                ).fetchone()
                gross_gmv = int(revenue_row["s"]) if revenue_row and revenue_row["s"] else 0
            else:
                gross_gmv = 0
        except Exception:
            gross_gmv = 0

        ledger_where = []
        ledger_params: List[Any] = []
        if start_date is not None:
            ledger_where.append("created_at >= ?")
            ledger_params.append(float(start_date))
        if end_date is not None:
            ledger_where.append("created_at <= ?")
            ledger_params.append(float(end_date))
        lw_and = (" AND " + " AND ".join(ledger_where)) if ledger_where else ""
        try:
            ledger_columns = {str(r["name"]) for r in c.execute("PRAGMA table_info(financial_ledger)").fetchall()}
            if {"amount_inr", "transaction_type", "created_at"}.issubset(ledger_columns):
                ledger_row = c.execute(
                    f"SELECT SUM(amount_inr) s FROM financial_ledger WHERE transaction_type='CREDIT'{lw_and}",
                    tuple(ledger_params),
                ).fetchone()
                verified_ledger_credits = int(ledger_row["s"]) if ledger_row and ledger_row["s"] else 0
            else:
                verified_ledger_credits = 0
        except Exception:
            verified_ledger_credits = 0

        pending_upi = _safe_count(
            c,
            "SELECT COUNT(*) n FROM direct_upi_transactions WHERE status IN ('AWAITING_UPI_VERIFICATION', 'AWAITING_VERIFICATION')",
        )
        total_destinations = _safe_count(c, "SELECT COUNT(*) n FROM destinations WHERE status != 'ARCHIVED'")
        published_destinations = _safe_count(c, "SELECT COUNT(*) n FROM destinations WHERE status='PUBLISHED' AND is_published=1")
        total_packages = _safe_count(c, "SELECT COUNT(*) n FROM packages WHERE status != 'ARCHIVED'")
        total_itineraries = _safe_count(c, "SELECT COUNT(*) n FROM itineraries WHERE status != 'ARCHIVED'")
        total_activities = _safe_count(c, "SELECT COUNT(*) n FROM activities WHERE status != 'ARCHIVED'")
        total_stays = _safe_count(c, "SELECT COUNT(*) n FROM stays WHERE status != 'DELETED'")
        pending_stays = _safe_count(c, "SELECT COUNT(*) n FROM stays WHERE approval_status='PENDING_APPROVAL' OR status='PENDING_APPROVAL'")
        total_transport = _safe_count(c, "SELECT COUNT(*) n FROM private_bus_schedules")
        pending_transport = _safe_count(c, "SELECT COUNT(*) n FROM private_bus_schedules WHERE approval_status='PENDING_APPROVAL'")
        pending_media = _safe_count(c, "SELECT COUNT(*) n FROM media_assets WHERE approval_status='PENDING_APPROVAL'")
        active_memberships = max(
            _safe_count(c, "SELECT COUNT(*) n FROM user_subscriptions WHERE status='ACTIVE' AND expires_at > ?", (now,)),
            _safe_count(c, "SELECT COUNT(*) n FROM membership_entitlements WHERE status='ACTIVE'"),
        )
        total_knowledge_docs = _safe_count(c, "SELECT COUNT(*) n FROM knowledge_documents")
        open_support = _safe_count(c, "SELECT COUNT(*) n FROM support_threads WHERE status IN ('OPEN', 'IN_PROGRESS')")
        pending_reports = _safe_count(c, "SELECT COUNT(*) n FROM content_reports WHERE status='PENDING'")

        status_breakdown = []
        recent_activities = []
        # Keep optional reporting queries isolated on PostgreSQL as well.
        for query_name, query_sql, query_params in (
            ("admin_report_status_breakdown", f"SELECT status, COUNT(*) AS count FROM bookings{bw_only} GROUP BY status", tuple(booking_params)),
            ("admin_report_recent_activity", "SELECT id, timestamp, event_type, user_id, actor_role, status, details FROM security_audit_logs ORDER BY id DESC LIMIT 15", ()),
        ):
            try:
                c.execute(f"SAVEPOINT {query_name}")
                result_rows = c.execute(query_sql, query_params).fetchall()
                c.execute(f"RELEASE SAVEPOINT {query_name}")
                if query_name == "admin_report_status_breakdown":
                    status_breakdown = result_rows
                else:
                    recent_activities = [dict(r) for r in result_rows]
            except Exception:
                try:
                    c.execute(f"ROLLBACK TO SAVEPOINT {query_name}")
                    c.execute(f"RELEASE SAVEPOINT {query_name}")
                except Exception:
                    pass

    pending_approvals_total = pending_ops + pending_upi + pending_stays + pending_transport + pending_media

    return {
        "total_registered_users": total_users,
        "active_verified_operators": total_ops,
        "pending_operators_count": pending_ops,
        "destinations_count": total_destinations,
        "published_destinations_count": published_destinations,
        "itineraries_count": total_itineraries,
        "stays_count": total_stays,
        "transport_schedules_count": total_transport,
        "active_memberships_count": active_memberships,
        "knowledge_documents_count": total_knowledge_docs,
        "pending_approvals_count": pending_approvals_total,
        "pending_stays_approval_count": pending_stays,
        "pending_transport_approval_count": pending_transport,
        "pending_media_approval_count": pending_media,
        "total_bookings_count": total_bookings,
        "confirmed_bookings_count": confirmed_bookings,
        "pending_bookings_count": pending_bookings,
        "cancelled_bookings_count": cancelled_bookings,
        "gross_booking_volume_inr": gross_gmv,
        "verified_ledger_credits_inr": verified_ledger_credits,
        "estimated_platform_revenue_inr": int(verified_ledger_credits * 0.10),
        "pending_upi_reconciliation_count": pending_upi,
        "total_packages_count": total_packages,
        "total_activities_count": total_activities,
        "open_support_threads_count": open_support,
        "pending_moderation_reports_count": pending_reports,
        "booking_status_distribution": {r["status"]: r["count"] for r in status_breakdown},
        "recent_activities": recent_activities,
        "filters": {"start_date": start_date, "end_date": end_date},
    }


@router.get("/reports/export", dependencies=[Depends(require_admin_permission("reports.financial.read"))])
async def export_business_reports(
    format: str = "csv",
    start_date: Optional[float] = None,
    end_date: Optional[float] = None,
):
    rep = await get_business_reports(start_date=start_date, end_date=end_date)
    if (format or "csv").lower() == "csv":
        output = io.StringIO()
        writer = csv.writer(output)
        writer.writerow(["metric", "value"])
        for k, v in rep.items():
            if not isinstance(v, (dict, list)):
                writer.writerow([k, v])
            elif isinstance(v, dict):
                for sub_k, sub_v in v.items():
                    writer.writerow([f"{k}_{sub_k}", sub_v])
        csv_str = output.getvalue()
        return {
            "status": "SUCCESS",
            "format": "csv",
            "content": csv_str,
            "filename": f"roamingiq_business_report_{int(time.time())}.csv",
        }
    else:
        from ...services.excel_service import build_xlsx_bytes
        rows = []
        for k, v in rep.items():
            if not isinstance(v, (dict, list)):
                rows.append([str(k), str(v)])
        xlsx_bytes = build_xlsx_bytes("BusinessReports", ["Metric", "Value"], rows)
        return {
            "status": "SUCCESS",
            "format": "xlsx",
            "size_bytes": len(xlsx_bytes),
            "filename": f"roamingiq_business_report_{int(time.time())}.xlsx",
        }



import json
import uuid


class MembershipPlanUpdateRequest(BaseModel):
    title: str
    price_inr: int
    duration_days: int
    credits: int
    description: str
    features: List[str] = []
    is_active: bool = True


class CommunityModerationRequest(BaseModel):
    action: str  # APPROVE, HIDE, DELETE, DISMISS_REPORT
    reason: Optional[str] = ""


class BroadcastNotificationRequest(BaseModel):
    title: str
    body: str
    category: Optional[str] = "SYSTEM"
    target_user_id: Optional[str] = None


@router.get("/membership-stats", dependencies=[Depends(require_admin_permission("reports.operational.read"))])
async def get_admin_membership_stats():
    now = time.time()
    with connect() as c:
        plans_rows = c.execute("SELECT * FROM membership_plans ORDER BY price_inr ASC").fetchall()
        plans = []
        for r in plans_rows:
            d = dict(r)
            try:
                d["features"] = json.loads(d.pop("features_json", "[]") or "[]")
            except Exception:
                d["features"] = []
            d["is_active"] = bool(d.get("is_active", 1))
            plans.append(d)

        # Merge saved admin overrides over the four default itinerary passes.
        from .payments import MEMBERSHIP_PLANS as DEFAULT_MEMBERSHIP_PLANS
        plans_by_id = {
            plan_id: {**dict(plan), "features": list(plan.get("features") or []), "is_active": True}
            for plan_id, plan in DEFAULT_MEMBERSHIP_PLANS.items()
        }
        for plan in plans:
            if int(plan.get("catalog_version") or 1) >= 2:
                plans_by_id[str(plan.get("plan_id") or "")] = plan
        plans = list(plans_by_id.values())

        active_subs = c.execute(
            "SELECT COUNT(*) n FROM user_subscriptions WHERE status='ACTIVE' AND expires_at > ?",
            (now,),
        ).fetchone()["n"]
        entitlements_count = c.execute(
            "SELECT COUNT(*) n FROM membership_entitlements WHERE status='ACTIVE'"
        ).fetchone()["n"]
        total_unlocks = c.execute("SELECT COUNT(*) n FROM user_unlocks").fetchone()["n"]
        audit_rows = c.execute("SELECT * FROM membership_audit_logs ORDER BY timestamp DESC LIMIT 100").fetchall()
        sub_rows = c.execute("SELECT * FROM user_subscriptions ORDER BY created_at DESC LIMIT 100").fetchall()
        wallet_rows = c.execute("SELECT * FROM trip_credit_wallets ORDER BY updated_at DESC LIMIT 100").fetchall()
        free_row = c.execute("SELECT value_json FROM platform_settings WHERE key='free_itineraries'").fetchone()

    free_ids: List[str] = []
    if free_row and free_row["value_json"]:
        try:
            free_ids = json.loads(free_row["value_json"])
        except Exception:
            free_ids = []

    subscribers = []
    for row in sub_rows:
        subscriber = dict(row)
        if str(subscriber.get("status") or "").upper() == "ACTIVE" and float(subscriber.get("expires_at") or 0) <= now:
            subscriber["status"] = "EXPIRED"
        subscribers.append(subscriber)

    return {
        "status": "SUCCESS",
        "membership_admin_control_version": 2,
        "plans": plans,
        "active_subscribers_count": int(active_subs),
        "legacy_active_entitlements_count": int(entitlements_count),
        "total_destination_unlocks": total_unlocks,
        "free_itinerary_ids": free_ids,
        "subscribers": subscribers,
        "credit_wallets": [dict(r) for r in wallet_rows],
        "audit_logs": [dict(r) for r in audit_rows],
    }


@router.put("/membership-plans/{plan_id}", dependencies=[Depends(require_admin_permission("catalog.manage"))])
async def update_membership_plan_endpoint(
    plan_id: str,
    body: MembershipPlanUpdateRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    if body.price_inr < 0 or body.duration_days < 1 or body.credits < 0:
        raise HTTPException(status_code=422, detail="Invalid membership plan parameters")

    actor_id = admin_auth.get("sub") or "admin"
    now = time.time()
    with connect() as c:
        c.execute("""
            INSERT OR REPLACE INTO membership_plans (
                plan_id, title, price_inr, duration_days, credits, description, features_json, is_active, updated_at, catalog_version
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 2)
        """, (
            plan_id,
            body.title.strip(),
            body.price_inr,
            body.duration_days,
            body.credits,
            body.description.strip(),
            json.dumps(body.features),
            1 if body.is_active else 0,
            now,
        ))
        log_id = f"mal_{uuid.uuid4().hex[:10]}"
        c.execute("""
            INSERT INTO membership_audit_logs (id, actor_id, action, details, timestamp)
            VALUES (?, ?, 'PLAN_UPDATED', ?, ?)
        """, (
            log_id,
            actor_id,
            f"Updated plan {plan_id} ({body.title}) to ₹{body.price_inr} / {body.duration_days}d / {body.credits} credits",
            now,
        ))
        row = c.execute("SELECT * FROM membership_plans WHERE plan_id=?", (plan_id,)).fetchone()
        d = dict(row)
        try:
            d["features"] = json.loads(d.pop("features_json", "[]") or "[]")
        except Exception:
            d["features"] = []
        d["is_active"] = bool(d.get("is_active", 1))

    log_security_event_strict("MEMBERSHIP_PLAN_UPDATED", actor_id, "ADMIN", "SUCCESS", f"Updated membership plan {plan_id}", target_resource_id=plan_id)
    return {"status": "SUCCESS", "plan": d}


@router.get("/community/reports", dependencies=[Depends(require_admin_permission("community.read"))])
async def list_community_moderation_queue():
    with connect() as c:
        report_rows = c.execute("SELECT * FROM content_reports ORDER BY created_at DESC LIMIT 200").fetchall()
        post_rows = c.execute(
            "SELECT * FROM community_posts WHERE is_reported=1 OR status != 'ACTIVE' ORDER BY created_at DESC LIMIT 200"
        ).fetchall()
        all_posts = c.execute(
            "SELECT * FROM community_posts ORDER BY is_reported DESC, created_at DESC LIMIT 100"
        ).fetchall()

    def _fmt_post(r):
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
        d["is_reported"] = bool(d.get("is_reported", 0))
        return d

    return {
        "status": "SUCCESS",
        "reports": [dict(r) for r in report_rows],
        "flagged_posts": [_fmt_post(r) for r in post_rows],
        "posts": [_fmt_post(r) for r in all_posts],
    }


@router.post("/community/posts/{post_id}/moderate", dependencies=[Depends(require_admin_permission("community.moderate"))])
async def moderate_community_post(
    post_id: str,
    body: CommunityModerationRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    raw_action = (body.action or "").strip().upper()
    action_aliases = {
        "DISMISS": "DISMISS_REPORT",
        "REMOVE": "HIDE",
    }
    action = action_aliases.get(raw_action, raw_action)
    if action not in ("APPROVE", "HIDE", "DELETE", "DISMISS_REPORT", "WARN"):
        raise HTTPException(
            status_code=422,
            detail="Action must be APPROVE, HIDE, DELETE, DISMISS_REPORT, or WARN",
        )

    actor_id = admin_auth.get("sub") or admin_auth.get("user_id") or "unknown"
    actor_role = str(admin_auth.get("role") or "ADMIN").upper()
    post_author_id = ""
    with connect() as c:
        post = c.execute("SELECT id, user_id, status FROM community_posts WHERE id=?", (post_id,)).fetchone()
        if not post:
            raise HTTPException(status_code=404, detail="Community post not found")
        post_author_id = post["user_id"] or ""

        if action in ("APPROVE", "DISMISS_REPORT"):
            new_status = "ACTIVE"
            c.execute("UPDATE community_posts SET status='ACTIVE', is_reported=0 WHERE id=?", (post_id,))
            c.execute("UPDATE content_reports SET status='RESOLVED' WHERE target_id=?", (post_id,))
        elif action == "WARN":
            new_status = "WARNED"
            c.execute("UPDATE community_posts SET status='ACTIVE', is_reported=0 WHERE id=?", (post_id,))
            c.execute("UPDATE content_reports SET status='WARNED' WHERE target_id=?", (post_id,))
        elif action == "HIDE":
            new_status = "HIDDEN"
            c.execute("UPDATE community_posts SET status='HIDDEN', is_reported=0 WHERE id=?", (post_id,))
            c.execute("UPDATE content_reports SET status='ACTIONED' WHERE target_id=?", (post_id,))
        else:
            # Preserve post and discussion history; hide it from public feeds instead of hard-deleting.
            new_status = "REMOVED"
            c.execute("UPDATE community_posts SET status='REMOVED', is_reported=0 WHERE id=?", (post_id,))
            c.execute("UPDATE content_reports SET status='ACTIONED' WHERE target_id=?", (post_id,))

    if action == "WARN" and post_author_id:
        try:
            from ...services.fcm_service import fcm_service
            fcm_service.send_notification(
                user_id=post_author_id,
                title="Community Guidelines Notice",
                body=body.reason or "A moderation warning has been issued for your community post.",
                category="MODERATION",
            )
        except Exception:
            pass

    log_security_event_strict(
        "COMMUNITY_POST_MODERATED",
        actor_id,
        actor_role,
        "SUCCESS",
        f"Post {post_id} moderated with action {action} (reason={body.reason or ''})",
        target_resource_id=post_id,
    )
    return {"status": "SUCCESS", "post_id": post_id, "action": action, "new_status": new_status}


@router.post("/notifications/broadcast", dependencies=[Depends(require_admin_permission("notifications.manage"))])
async def broadcast_admin_notification(
    body: BroadcastNotificationRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    from ...services.fcm_service import fcm_service
    actor_id = admin_auth.get("sub") or "admin"
    if body.target_user_id and body.target_user_id.strip():
        res = fcm_service.send_notification(
            user_id=body.target_user_id.strip(),
            title=body.title.strip(),
            body=body.body.strip(),
            category=body.category or "SYSTEM",
        )
        return {"status": "SUCCESS", "dispatched_count": 1, "last_notification": res}

    with connect() as c:
        users = c.execute("SELECT id FROM users WHERE status='ACTIVE'").fetchall()
    count = 0
    for u in users:
        fcm_service.send_notification(
            user_id=u["id"],
            title=body.title.strip(),
            body=body.body.strip(),
            category=body.category or "SYSTEM",
        )
        count += 1
    log_security_event_strict("ADMIN_NOTIFICATION_BROADCAST", actor_id, "ADMIN", "SUCCESS", f"Broadcast '{body.title}' to {count} users")
    return {"status": "SUCCESS", "dispatched_count": count}


@router.get("/usage", dependencies=[Depends(require_admin_permission("admin.dashboard.read"))])
async def admin_usage():
    with connect() as c:
        totals = c.execute("SELECT COUNT(*) AS events, COUNT(CASE WHEN cache_hit=1 THEN 1 END) AS hits FROM usage_events").fetchone()
        total, hits = totals["events"], totals["hits"]
        rows = c.execute(
            "SELECT created_at, route, cache_hit, model, status, duration_ms FROM usage_events ORDER BY id DESC LIMIT 100"
        ).fetchall()
    return {
        "total_events": total,
        "cache_hits": hits,
        "cache_hit_rate": round(hits / total, 4) if total else 0,
        "recent": [dict(x) for x in rows]
    }

@router.post("/cache/clear", dependencies=[Depends(require_admin_permission("system.settings.manage"))])
async def clear_cache_endpoint():
    with connect() as c:
        c.execute("DELETE FROM research_cache")
    cleared = cache.clear()
    rate_limiter.reset()
    return {"ok": True, "status": "SUCCESS", "message": "Research cache cleared", "cleared_entries": cleared}


@router.post("/usage/reset", dependencies=[Depends(require_admin_permission("system.settings.manage"))])
async def reset_ai_usage_endpoint(admin_auth: Dict[str, Any] = Depends(require_admin_key)):
    actor_id = admin_auth.get("sub") or "admin"
    rate_limiter.reset()
    with connect() as c:
        c.execute("DELETE FROM request_windows")
    log_security_event_strict("AI_QUOTA_RESET", actor_id, "ADMIN", "SUCCESS", "AI rate limiter and request windows reset")
    return {"status": "SUCCESS", "message": "AI request quotas reset"}


class PlatformSettingsRequest(BaseModel):
    commission_rate: int = 10
    cancellation_window_hours: int = 24
    supported_cities: List[str] = ["Pune", "Mumbai", "Goa", "Dapoli", "Alibaug", "Mahabaleshwar"]
    service_fee_percentage: float = 0.0


@router.get("/settings", dependencies=[Depends(require_admin_permission("system.settings.manage"))])
async def get_platform_settings():
    return await asyncio.to_thread(_read_get_platform_settings)


def _read_get_platform_settings():
    defaults = {
        "commission_rate": 10,
        "cancellation_window_hours": 24,
        "supported_cities": ["Pune", "Mumbai", "Goa", "Dapoli", "Alibaug", "Mahabaleshwar"],
        "service_fee_percentage": 0.0,
    }
    with connect() as c:
        row = c.execute("SELECT value_json, updated_at FROM platform_settings WHERE key='global'").fetchone()
    if row and row["value_json"]:
        try:
            stored = json.loads(row["value_json"])
            defaults.update(stored)
            defaults["updated_at"] = row["updated_at"]
        except Exception:
            pass
    return {"status": "SUCCESS", "settings": defaults}


@router.put("/settings", dependencies=[Depends(require_admin_permission("system.settings.manage"))])
async def update_platform_settings(
    body: PlatformSettingsRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    if body.commission_rate < 0 or body.commission_rate > 50:
        raise HTTPException(status_code=422, detail="Commission rate must be between 0% and 50%")
    if body.cancellation_window_hours < 0:
        raise HTTPException(status_code=422, detail="Cancellation window must be non-negative")

    actor_id = admin_auth.get("sub") or "admin"
    now = time.time()
    payload = {
        "commission_rate": body.commission_rate,
        "cancellation_window_hours": body.cancellation_window_hours,
        "supported_cities": body.supported_cities,
        "service_fee_percentage": body.service_fee_percentage,
    }
    with connect() as c:
        c.execute(
            "INSERT OR REPLACE INTO platform_settings (key, value_json, updated_at) VALUES (?, ?, ?)",
            ("global", json.dumps(payload), now),
        )
    log_security_event_strict(
        "PLATFORM_SETTINGS_UPDATED",
        actor_id,
        "ADMIN",
        "SUCCESS",
        f"Updated commission_rate={body.commission_rate}%, cancellation_window={body.cancellation_window_hours}h",
    )
    return {"status": "SUCCESS", "settings": payload, "message": "Platform policy settings saved"}


class ServiceAvailabilityRequest(BaseModel):
    services: Dict[str, bool]

DEFAULT_SERVICE_AVAILABILITY = {
    "group": True, "packages": True, "activities": True,
}

@router.get("/services/public")
async def get_public_service_availability():
    return await asyncio.to_thread(_read_get_public_service_availability)


def _read_get_public_service_availability():
    with connect() as c:
        row = c.execute("SELECT value_json FROM platform_settings WHERE key='service_availability'").fetchone()
    services = dict(DEFAULT_SERVICE_AVAILABILITY)
    if row and row["value_json"]:
        try:
            stored = json.loads(row["value_json"])
            if isinstance(stored, dict):
                services.update({key: bool(stored[key]) for key in DEFAULT_SERVICE_AVAILABILITY if key in stored})
        except (TypeError, ValueError):
            pass
    return {"status": "SUCCESS", "services": services}

@router.put("/services", dependencies=[Depends(require_admin_permission("catalog.manage"))])
async def update_service_availability(body: ServiceAvailabilityRequest, admin_auth: Dict[str, Any] = Depends(require_admin_key)):
    unknown = set(body.services) - set(DEFAULT_SERVICE_AVAILABILITY)
    if unknown:
        raise HTTPException(status_code=422, detail=f"Unsupported services: {', '.join(sorted(unknown))}")
    with connect() as c:
        row = c.execute("SELECT value_json FROM platform_settings WHERE key='service_availability'").fetchone()
        services = dict(DEFAULT_SERVICE_AVAILABILITY)
        if row and row["value_json"]:
            try:
                stored = json.loads(row["value_json"])
                if isinstance(stored, dict):
                    services.update({key: bool(stored[key]) for key in DEFAULT_SERVICE_AVAILABILITY if key in stored})
            except (TypeError, ValueError):
                pass
        services.update({key: bool(value) for key, value in body.services.items()})
        c.execute("INSERT OR REPLACE INTO platform_settings (key, value_json, updated_at) VALUES (?, ?, ?)",
                  ("service_availability", json.dumps(services), time.time()))
    cache.clear()
    actor_id = admin_auth.get("sub") or "admin"
    log_security_event_strict("SERVICE_AVAILABILITY_UPDATED", actor_id, "ADMIN", "SUCCESS", "Updated shared marketplace service availability")
    return {"status": "SUCCESS", "services": services}

class FreeItinerariesUpdateRequest(BaseModel):
    destination_ids: List[str]


@router.put("/free-itineraries", dependencies=[Depends(require_admin_permission("catalog.manage"))])
async def update_free_itineraries(
    body: FreeItinerariesUpdateRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    clean_ids = list(dict.fromkeys([d.strip() for d in body.destination_ids if d and d.strip()]))
    if len(clean_ids) > 50:
        raise HTTPException(status_code=422, detail="Free itinerary allowance cannot exceed 50 destinations")

    actor_id = admin_auth.get("sub") or "admin"
    now = time.time()
    with connect() as c:
        c.execute(
            "INSERT OR REPLACE INTO platform_settings (key, value_json, updated_at) VALUES (?, ?, ?)",
            ("free_itineraries", json.dumps(clean_ids), now),
        )
        c.execute(
            "INSERT INTO membership_audit_logs (id, actor_id, action, details, timestamp) VALUES (?, ?, 'FREE_ITINERARIES_UPDATED', ?, ?)",
            (f"mal_{uuid.uuid4().hex[:10]}", actor_id, f"Updated free itinerary count to {len(clean_ids)}/50", now),
        )
    log_security_event_strict("FREE_ITINERARIES_UPDATED", actor_id, "ADMIN", "SUCCESS", f"Set {len(clean_ids)} free itineraries")
    return {"status": "SUCCESS", "destination_ids": clean_ids, "count": len(clean_ids)}


@router.get("/payments/upi/config", dependencies=[Depends(require_superadmin())])
async def get_admin_upi_configuration_alias():
    return {
        "gateway_retired": True,
        "gateway": "RAZORPAY",
        "checkout_enabled": False,
        "live_payments_enabled": False,
        "observer_enabled": False,
        "automatic_payment_approval": False,
        "detail": "Direct UPI configuration has been retired (HTTP 410). Razorpay checkout remains disabled until secure order, verification and webhook processing are verified.",
    }


@router.post("/payments/upi/config", dependencies=[Depends(require_superadmin())])
async def post_admin_upi_configuration_alias(
    body: Dict[str, Any],
    authorization: Optional[str] = Header(default=None),
):
    raise HTTPException(
        status_code=410,
        detail="Legacy Direct UPI configuration has been retired. Razorpay checkout remains disabled pending secure lifecycle verification.",
    )


class AdminGrantMembershipRequest(BaseModel):
    user_id: str
    plan_id: str
    reason: str = "Promotional grant"


@router.post("/memberships/grant", dependencies=[Depends(require_admin_permission("memberships.manage"))])
async def admin_grant_membership(
    body: AdminGrantMembershipRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    uid = (body.user_id or "").strip()
    pid = (body.plan_id or "").strip()
    if not uid or not pid:
        raise HTTPException(status_code=422, detail="user_id and plan_id are required")

    actor_id = admin_auth.get("sub") or "admin"
    now = time.time()
    with connect() as c:
        plan_row = c.execute(
            "SELECT * FROM membership_plans WHERE plan_id=? AND catalog_version>=2",
            (pid,),
        ).fetchone()
        if plan_row:
            duration_days = int(plan_row["duration_days"])
            credits = int(plan_row["credits"])
        else:
            from .payments import MEMBERSHIP_PLANS as DEFAULT_MEMBERSHIP_PLANS
            default_plan = DEFAULT_MEMBERSHIP_PLANS.get(pid)
            if not default_plan:
                raise HTTPException(status_code=404, detail="Membership plan not found.")
            duration_days = int(default_plan["duration_days"])
            credits = int(default_plan.get("credits") or 0)
        existing_subscription = c.execute(
            "SELECT status, expires_at FROM user_subscriptions WHERE user_id=?",
            (uid,),
        ).fetchone()
        from .payments import _membership_expiry_timestamp
        existing_subscription = dict(existing_subscription) if existing_subscription else {}
        expires_at = _membership_expiry_timestamp(
            existing_subscription.get("status"),
            existing_subscription.get("expires_at"),
            duration_days,
            now,
        )
        c.execute(
            """
            INSERT INTO user_subscriptions (user_id, plan_id, status, expires_at, created_at)
            VALUES (?, ?, 'ACTIVE', ?, ?)
            ON CONFLICT(user_id) DO UPDATE SET
                plan_id=excluded.plan_id,
                status='ACTIVE',
                expires_at=excluded.expires_at,
                created_at=excluded.created_at
            """,
            (uid, pid, expires_at, now),
        )
        ent_id = f"ent_promo_{uuid.uuid4().hex[:8]}"
        c.execute(
            "INSERT OR REPLACE INTO membership_entitlements (id, user_id, plan_id, booking_id, status, granted_by, granted_at) VALUES (?, ?, ?, ?, 'ACTIVE', ?, ?)",
            (ent_id, uid, pid, f"PROMO-{ent_id}", actor_id, now),
        )
        wallet = c.execute("SELECT * FROM trip_credit_wallets WHERE user_id=?", (uid,)).fetchone()
        existing_granted = int(wallet["total_credits_granted"]) if wallet else 0
        used_c = int(wallet["used_credits"]) if wallet else 0
        c.execute(
            "INSERT OR REPLACE INTO trip_credit_wallets (user_id, total_credits_granted, used_credits, updated_at) VALUES (?, ?, ?, ?)",
            (uid, existing_granted + credits, used_c, now),
        )
        c.execute(
            "INSERT INTO membership_audit_logs (id, actor_id, action, details, timestamp) VALUES (?, ?, 'MEMBERSHIP_PROMO_GRANTED', ?, ?)",
            (f"mal_{uuid.uuid4().hex[:10]}", actor_id, f"Granted {pid} to {uid}: {body.reason}", now),
        )
    log_security_event_strict("ADMIN_MEMBERSHIP_GRANTED", actor_id, "ADMIN", "SUCCESS", f"Granted {pid} to {uid}", target_resource_id=uid)
    return {"status": "SUCCESS", "user_id": uid, "plan_id": pid, "expires_at": expires_at}


class AdminCancelMembershipRequest(BaseModel):
    reason: str = "Admin manual cancellation"


@router.post("/memberships/{user_id}/cancel", dependencies=[Depends(require_admin_permission("memberships.manage"))])
async def admin_cancel_membership(
    user_id: str,
    body: AdminCancelMembershipRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    uid = user_id.strip()
    actor_id = admin_auth.get("sub") or "admin"
    now = time.time()
    with connect() as c:
        c.execute("UPDATE user_subscriptions SET status='CANCELLED' WHERE user_id=?", (uid,))
        c.execute("UPDATE membership_entitlements SET status='CANCELLED' WHERE user_id=? AND status='ACTIVE'", (uid,))
        c.execute(
            "INSERT INTO membership_audit_logs (id, actor_id, action, details, timestamp) VALUES (?, ?, 'MEMBERSHIP_CANCELLED', ?, ?)",
            (f"mal_{uuid.uuid4().hex[:10]}", actor_id, f"Cancelled membership for {uid}: {body.reason}", now),
        )
    log_security_event_strict("ADMIN_MEMBERSHIP_CANCELLED", actor_id, "ADMIN", "SUCCESS", f"Cancelled membership for {uid}", target_resource_id=uid)
    return {"status": "SUCCESS", "user_id": uid, "new_status": "CANCELLED"}


class AdminCreditAdjustRequest(BaseModel):
    user_id: str
    adjustment: int
    reason: str


@router.post("/credits/adjust", dependencies=[Depends(require_superadmin())])
async def admin_adjust_credits(
    body: AdminCreditAdjustRequest,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    uid = (body.user_id or "").strip()
    reason = (body.reason or "").strip()
    if not uid or body.adjustment == 0 or not reason:
        raise HTTPException(status_code=422, detail="user_id, non-zero adjustment, and reason are required")

    actor_id = admin_auth.get("sub") or "admin"
    now = time.time()
    with connect() as c:
        wallet = c.execute("SELECT * FROM trip_credit_wallets WHERE user_id=?", (uid,)).fetchone()
        granted = int(wallet["total_credits_granted"]) if wallet else 0
        used = int(wallet["used_credits"]) if wallet else 0
        if body.adjustment > 0:
            granted += body.adjustment
        else:
            deduct = abs(body.adjustment)
            available = granted - used
            if available < deduct:
                raise HTTPException(status_code=400, detail=f"Insufficient credit balance ({available} available)")
            used += deduct
        c.execute(
            "INSERT OR REPLACE INTO trip_credit_wallets (user_id, total_credits_granted, used_credits, updated_at) VALUES (?, ?, ?, ?)",
            (uid, granted, used, now),
        )
        c.execute(
            "INSERT INTO membership_audit_logs (id, actor_id, action, details, timestamp) VALUES (?, ?, 'TRIP_CREDITS_ADJUSTED', ?, ?)",
            (f"mal_{uuid.uuid4().hex[:10]}", actor_id, f"Adjusted credits ({body.adjustment:+d}) for {uid}: {reason}", now),
        )
    log_security_event_strict("ADMIN_CREDITS_ADJUSTED", actor_id, "ADMIN", "SUCCESS", f"Adjusted credits {body.adjustment} for {uid}", target_resource_id=uid)
    return {
        "status": "SUCCESS",
        "user_id": uid,
        "total_credits_granted": granted,
        "used_credits": used,
        "available_credits": granted - used,
    }


@router.get("/credits/ledger", dependencies=[Depends(require_superadmin())])
async def get_admin_credits_ledger(
    user_id: Optional[str] = None,
    limit: int = 100,
):
    """
    Returns persisted trip credit wallets and membership/credit audit ledger entries (Fixes F6).
    """
    safe_limit = max(1, min(limit, 500))
    with connect() as c:
        if user_id and user_id.strip():
            uid = user_id.strip()
            wallet_rows = c.execute(
                """
                SELECT w.user_id, w.total_credits_granted, w.used_credits, w.updated_at,
                       u.email, u.full_name
                FROM trip_credit_wallets w
                LEFT JOIN users u ON u.id = w.user_id
                WHERE w.user_id = ?
                ORDER BY w.updated_at DESC
                """,
                (uid,),
            ).fetchall()
            log_rows = c.execute(
                """
                SELECT * FROM membership_audit_logs
                WHERE details LIKE ?
                ORDER BY timestamp DESC LIMIT ?
                """,
                (f"%{uid}%", safe_limit),
            ).fetchall()
        else:
            wallet_rows = c.execute(
                """
                SELECT w.user_id, w.total_credits_granted, w.used_credits, w.updated_at,
                       u.email, u.full_name
                FROM trip_credit_wallets w
                LEFT JOIN users u ON u.id = w.user_id
                ORDER BY w.updated_at DESC LIMIT ?
                """,
                (safe_limit,),
            ).fetchall()
            log_rows = c.execute(
                "SELECT * FROM membership_audit_logs ORDER BY timestamp DESC LIMIT ?",
                (safe_limit,),
            ).fetchall()

    wallets = []
    for r in wallet_rows:
        d = dict(r)
        granted = int(d.get("total_credits_granted") or 0)
        used = int(d.get("used_credits") or 0)
        d["available_credits"] = max(0, granted - used)
        wallets.append(d)

    return {
        "status": "SUCCESS",
        "wallets": wallets,
        "audit_logs": [dict(r) for r in log_rows],
    }


DEFAULT_BRANDING_CONFIG: Dict[str, Any] = {
    "brand_name": "RoamingIQ",
    "tagline": "Travel Smarter. Explore More.",
    "supporting_tagline": "Verified Indian travel planning & bookings",
    "main_logo_url": "",
    "splash_logo_url": "",
    "splash_background_url": "",
    "login_logo_url": "",
    "login_background_url": "",
    "primary_color_hex": "#F28C28",
    "secondary_color_hex": "#2DD4BF",
    "background_color_hex": "#172B3A",
    "card_color_hex": "#1E3547",
    "hero_title": "Plan Your Next Journey",
    "hero_subtitle": "Published destinations, curated packages, and real-time itineraries.",
    "hero_banner_url": "",
    "home_banners": [],
    "homepage_sections": ["packages", "activities", "ai_search", "itinerary_plans", "how-it-works", "explore", "contact"],
    "website_packages_enabled": True,
    "website_group_packages_enabled": True,
    "website_activities_enabled": True,
    "website_ai_search_enabled": True,
    "website_search_enabled": True,
    "website_hotel_discovery_enabled": False,
    "website_bus_enabled": False,
    "website_stays_enabled": False,
    "website_train_enabled": False,
    "website_flights_enabled": False,
    "website_hotels_enabled": False,
    "website_hostels_enabled": False,
    "contact_email": "support@roamingiq.in",
    "contact_phone": "",
    "welcome_message": "Your next adventure starts here.",
    "login_button_text": "Continue your journey",
    "branding_version": 1,
    "website_meta_title": "RoamingIQ — Travel Smarter. Explore More.",
    "website_meta_description": "Discover extraordinary journeys across India with RoamingIQ.",
    "google_ads_enabled": False,
    "google_ads_client_id": "",
    "google_ads_slot_home": "",
    "google_ads_slot_packages": "",
    "google_ads_slot_content": "",
    "google_ads_slot_footer": "",
    "google_ads_consent_required": True,
}


def _load_branding_from_db(with_appearance=False) -> Dict[str, Any]:
    config = dict(DEFAULT_BRANDING_CONFIG)
    with connect() as c:
        row = c.execute("SELECT value_json, updated_at FROM platform_settings WHERE key='app_branding'").fetchone()
        if with_appearance:
            config["website_appearance"] = _appearance_state(c)["current"]
    if row and row["value_json"]:
        try:
            stored = json.loads(row["value_json"])
            if isinstance(stored, dict):
                config.update(stored)
                config["updated_at"] = row["updated_at"]
        except Exception:
            pass
    return config


def _appearance_state(c, lock=False):
    row = c.execute("SELECT value_json FROM platform_settings WHERE key='website_appearance'" +
                    (lock_row_clause(c) if lock else "")).fetchone()
    return json.loads(row["value_json"]) if row else {
        "current": {"preset": "signature", "primary": "#bd4207", "accent": "#09645b"},
        "previous": None, "version": 0,
    }


@router.get("/branding/appearance")
def read_appearance(actor=Depends(require_admin_permission("system.settings.manage"))):
    with connect() as c:
        return _appearance_state(c)


@router.put("/branding/appearance")
def publish_appearance(payload: Dict[str, Any], actor=Depends(require_admin_permission("system.settings.manage"))):
    import re
    action = payload.get("action")
    if action not in ("publish", "restore") or type(payload.get("version")) is not int:
        raise HTTPException(422, "Choose publish or restore and supply the current version.")
    if action == "publish":
        preset = payload.get("preset")
        if preset not in ("signature", "luxury", "nature", "minimal",
                          "sankranti", "carnival", "holi", "baisakhi", "maharashtra", "yoga",
                          "ratha", "freedom", "ganesh", "diwali", "pushkar", "christmas", "newyear", "summer", "monsoon", "winter"):
            raise HTTPException(422, "Unknown website theme.")
        layout = payload.get("layout", "balanced")
        if layout not in ("balanced", "packages", "activities", "hotels", "planner", "passes", "ads"):
            raise HTTPException(422, "Unknown homepage focus.")
        mode = payload.get("mode", "manual")
        seasonal = payload.get("seasonal", True)
        windows = payload.get("windows", [])
        if mode not in ("auto", "manual") or type(seasonal) is not bool or not isinstance(windows, list) or len(windows)>50:
            raise HTTPException(422, "Invalid calendar options.")
        from datetime import date
        for window in windows:
            try:
                if not isinstance(window, dict) or window.get("preset") not in ("sankranti","carnival","holi","baisakhi","maharashtra","yoga","ratha","freedom","ganesh","diwali","pushkar","christmas","newyear"):
                    raise ValueError()
                start, end = date.fromisoformat(window["start"]), date.fromisoformat(window["end"])
                if start>end or (end-start).days>60:
                    raise ValueError()
            except (ValueError, TypeError, KeyError):
                raise HTTPException(422, "Invalid festival date window.")
        current = {"preset": preset, "layout": layout, "mode": mode, "seasonal": seasonal, "windows": windows}
        for key in ("primary", "accent"):
            color = payload.get(key)
            if not isinstance(color, str) or not re.fullmatch(r"#[0-9a-fA-F]{6}", color):
                raise HTTPException(422, "Use a six-digit hex colour.")
            current[key] = color.lower()
    now = time.time()
    with connect_write_tx() as c:
        state = _appearance_state(c)
        if not state["version"]:
            c.execute("""INSERT INTO platform_settings (key,value_json,updated_at)
                         VALUES ('website_appearance',?,?) ON CONFLICT (key) DO NOTHING""",
                      (json.dumps(state), now))
        state = _appearance_state(c, lock=True)
        if state["version"] != payload["version"]:
            raise HTTPException(409, "Another administrator updated the theme. Reload before publishing.")
        if action == "restore":
            current = state["previous"]
            if not current:
                raise HTTPException(409, "No previous theme is available.")
        if current == state["current"]:
            return state
        new = {"current": current, "previous": state["current"], "version": state["version"] + 1}
        c.execute("UPDATE platform_settings SET value_json=?,updated_at=? WHERE key='website_appearance'",
                  (json.dumps(new), now))
        c.execute("""INSERT INTO security_audit_logs
                     (timestamp,event_type,user_id,actor_role,target_resource_id,status,details)
                     VALUES (?,?,?,?,?,?,?)""",
                  (now, "WEBSITE_APPEARANCE", actor.get("user_id") or actor.get("sub"),
                   actor.get("role"), "website_appearance", "SUCCESS",
                   json.dumps({"action": action, "version": new["version"], "preset": current["preset"],
                               "layout": current.get("layout", "balanced")})))
    cache.clear()
    return new


@router.get("/branding/public")
async def get_public_branding():
    return await asyncio.to_thread(_read_get_public_branding)


def _read_get_public_branding():
    """Public read-only app branding & homepage config served from PostgreSQL."""
    return {"status": "SUCCESS", "branding": _load_branding_from_db(with_appearance=True)}


@router.get("/branding", dependencies=[Depends(require_admin_permission("admin.dashboard.read"))])
async def get_admin_branding():
    return await asyncio.to_thread(_read_get_admin_branding)


def _read_get_admin_branding():
    return {"status": "SUCCESS", "branding": _load_branding_from_db()}


@router.put("/branding", dependencies=[Depends(require_admin_permission("system.settings.manage"))])
async def update_admin_branding(
    payload: Dict[str, Any],
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    merged = _load_branding_from_db()
    allowed_keys = set(DEFAULT_BRANDING_CONFIG.keys())
    for k, v in (payload or {}).items():
        if k in allowed_keys:
            merged[k] = v
    now = time.time()
    merged["updated_at"] = now
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    with connect() as c:
        c.execute(
            "INSERT OR REPLACE INTO platform_settings (key, value_json, updated_at) VALUES (?, ?, ?)",
            ("app_branding", json.dumps(merged, ensure_ascii=False), now),
        )
    cache.clear()
    log_security_event_strict("APP_BRANDING_UPDATED", actor_id, "ADMIN", "SUCCESS", f"Updated branding for {merged.get('brand_name')}")
    return {"status": "SUCCESS", "branding": merged}


@router.post("/stays/{stay_id}/approval", dependencies=[Depends(require_admin_permission("inventory.manage"))])
async def approve_or_reject_operator_stay(
    stay_id: str,
    payload: Dict[str, Any],
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    decision = str(payload.get("decision") or payload.get("status") or "").strip().upper()
    if decision not in ("APPROVED", "REJECTED", "PUBLISHED", "DRAFT"):
        raise HTTPException(status_code=422, detail="decision must be APPROVED, REJECTED, PUBLISHED, or DRAFT")
    approval_status = "APPROVED" if decision in ("APPROVED", "PUBLISHED") else ("REJECTED" if decision == "REJECTED" else "PENDING_APPROVAL")
    pub_status = "PUBLISHED" if decision in ("APPROVED", "PUBLISHED") else ("REJECTED" if decision == "REJECTED" else "DRAFT")
    now = time.time()
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    with connect() as c:
        row = c.execute("SELECT id, name FROM stays WHERE id=?", (stay_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Stay property not found")
        c.execute(
            "UPDATE stays SET approval_status=?, status=?, updated_at=? WHERE id=?",
            (approval_status, pub_status, now, stay_id),
        )
    cache.clear()
    log_security_event_strict("STAY_APPROVAL_UPDATED", actor_id, "ADMIN", "SUCCESS", f"Stay {stay_id} -> {approval_status}/{pub_status}", target_resource_id=stay_id)
    return {"status": "SUCCESS", "stay_id": stay_id, "approval_status": approval_status, "publication_status": pub_status}


@router.post("/buses/{schedule_id}/approval", dependencies=[Depends(require_admin_permission("inventory.manage"))])
async def approve_or_reject_operator_bus_schedule(
    schedule_id: str,
    payload: Dict[str, Any],
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    decision = str(payload.get("decision") or payload.get("status") or "").strip().upper()
    if decision not in ("APPROVED", "REJECTED"):
        raise HTTPException(status_code=422, detail="decision must be APPROVED or REJECTED")
    is_active = 1 if decision == "APPROVED" else 0
    verification_status = "ADMIN_APPROVED" if decision == "APPROVED" else "REJECTED"
    now = time.time()
    actor_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    with connect() as c:
        row = c.execute("SELECT id FROM private_bus_schedules WHERE id=?", (schedule_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="Transport schedule not found")
        c.execute(
            "UPDATE private_bus_schedules SET approval_status=?, verification_status=?, is_active=?, updated_at=? WHERE id=?",
            (decision, verification_status, is_active, now, schedule_id),
        )
    cache.clear()
    log_security_event_strict("BUS_SCHEDULE_APPROVAL_UPDATED", actor_id, "ADMIN", "SUCCESS", f"Schedule {schedule_id} -> {decision}", target_resource_id=schedule_id)
    return {"status": "SUCCESS", "schedule_id": schedule_id, "approval_status": decision, "is_active": bool(is_active)}


@router.get("/monitoring/summary", dependencies=[Depends(require_admin_permission("reports.operational.read"))])
async def admin_monitoring_summary():
    return await asyncio.to_thread(_monitoring_snapshot)


def _monitoring_snapshot():
    start_t = time.monotonic()
    with connect() as c:
        counts = c.execute("""
            SELECT COUNT(*) AS bookings,
                COUNT(CASE WHEN status IN ('AWAITING_UPI_VERIFICATION','PAYMENT_PENDING','PAYMENT_FAILED') THEN 1 END) AS unverified,
                (SELECT COUNT(*) FROM payment_orders WHERE gateway IN ('PAYPUR','RAZORPAY') AND status IN ('CREATED','PENDING','AUTHORIZED','REVIEW')) AS pending_count,
                (SELECT COUNT(*) FROM payment_orders WHERE gateway IN ('PAYPUR','RAZORPAY') AND status='FAILED') AS failed_count
            FROM bookings
        """).fetchone()
        engine = getattr(c, "dialect", "sqlite")
        if engine == "postgresql":
            alerts_available = bool(c.execute("SELECT to_regclass('public.system_alerts') IS NOT NULL").fetchone()[0])
        else:
            alerts_available = bool(c.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='system_alerts'").fetchone())
        active_alerts = c.execute("SELECT COUNT(*) FROM system_alerts WHERE UPPER(status)!='RESOLVED'").fetchone()[0] if alerts_available else None
        ai_stats = [dict(r) for r in c.execute("""SELECT model,status,COUNT(*) AS requests,
            AVG(duration_ms) AS average_ms, MAX(created_at) AS latest
            FROM usage_events WHERE route='/ai/chat' AND created_at>=? GROUP BY model,status
            ORDER BY latest DESC LIMIT 25""",(time.time()-86400,)).fetchall()]
        db_status = {"active_engine":engine,"connected":True,"ready":True}
    latency_ms = round((time.monotonic()-start_t)*1000,2)
    db_ready = True
    now = time.time()
    total_bookings, pending_payments, failed_payments, unverified_bookings = (
        counts[k] for k in ("bookings","pending_count","failed_count","unverified")
    )
    return {
        "status": "SUCCESS",
        "service_status": "OPERATIONAL" if db_ready and alerts_available else "DEGRADED",
        "api_health": "HEALTHY",
        "database_status": db_status,
        "ai_chat_24h": ai_stats or None,
        "revision": __import__("os").getenv("K_REVISION"),
        "database_latency_ms": latency_ms,
        "application_version": "2.8.1",
        "metrics": {
            "total_bookings": int(total_bookings),
            "pending_payments": int(pending_payments),
            "failed_payments": int(failed_payments),
            "unverified_bookings": int(unverified_bookings),
            "active_system_alerts": int(active_alerts) if active_alerts is not None else None,
            "alerts_available": alerts_available,
        },
        "firestore_mirror": firestore_sync.get_status(),
        "last_successful_health_check": now,
        "timestamp": now,
    }


@router.get("/intelligence/analytics", dependencies=[Depends(require_admin_permission("reports.operational.read"))])
async def admin_business_intelligence(
    start_date: Optional[float] = Query(None),
    end_date: Optional[float] = Query(None),
):
    now = time.time()
    s_date = start_date if start_date is not None else (now - 30 * 86400)
    e_date = end_date if end_date is not None else now
    with connect() as c:
        rev_rows = c.execute(
            "SELECT amount_paid_inr, status, created_at, category, item_title FROM bookings WHERE created_at BETWEEN ? AND ?",
            (s_date, e_date),
        ).fetchall()
        credits = c.execute("""
            SELECT l.amount_inr, l.created_at, b.item_title
            FROM financial_ledger l LEFT JOIN bookings b ON b.id=l.booking_id
            WHERE l.transaction_type='CREDIT' AND l.created_at BETWEEN ? AND ?
        """,(s_date,e_date)).fetchall()
        def collected(since):
            return sum(int(r["amount_inr"] or 0) for r in credits if r["created_at"] >= since)
        week_start = now - 7 * 86400
        total_verified_rev = collected(s_date)
        today_rev = collected(now-86400)
        week_rev = collected(week_start)
        month_rev = collected(now-30*86400)
        pending_rev = sum(int(r["amount_paid_inr"] or 0) for r in rev_rows if str(r["status"]).upper() in ("PAYMENT_PENDING", "AWAITING_UPI_VERIFICATION", "REFUND_PENDING"))

        total_bks = len(rev_rows)
        confirmed_bks = sum(1 for r in rev_rows if str(r["status"]).upper() in ("CONFIRMED", "PAID", "COMPLETED"))
        pending_bks = sum(1 for r in rev_rows if str(r["status"]).upper() in ("PAYMENT_PENDING", "AWAITING_UPI_VERIFICATION", "REFUND_PENDING"))
        cancelled_bks = sum(1 for r in rev_rows if str(r["status"]).upper() == "CANCELLED")
        conversion_rate = round((confirmed_bks / total_bks * 100), 2) if total_bks > 0 else 0.0

        cust_rows = c.execute("SELECT id, created_at FROM users WHERE role='CUSTOMER' AND created_at BETWEEN ? AND ?", (s_date, e_date)).fetchall()
        total_customers = len(cust_rows)
        new_registrations = sum(1 for r in cust_rows if r["created_at"] >= week_start)

        op_rows = c.execute("SELECT id, business_name, status FROM operators").fetchall()
        operators_summary = []
        grouped = {r["operator_id"]: r for r in c.execute("""
            SELECT operator_id,COUNT(*) AS total,
            SUM(CASE WHEN status IN ('CONFIRMED','PAID','COMPLETED') THEN 1 ELSE 0 END) AS confirmed
            FROM bookings WHERE created_at BETWEEN ? AND ? GROUP BY operator_id
        """,(s_date,e_date)).fetchall()}
        for op in op_rows:
            stats = grouped.get(op["id"])
            operators_summary.append({"operator_id":op["id"],"business_name":op["business_name"],
                "status":op["status"],"total_bookings":stats["total"] if stats else 0,
                "confirmed_bookings":stats["confirmed"] if stats else 0})
        package_rev,package_counts = {},{}
        for r in credits:
            title=r["item_title"] or "General Service"
            package_rev[title]=package_rev.get(title,0)+int(r["amount_inr"] or 0)
            package_counts.setdefault(title,0)
        for r in rev_rows:
            title=r["item_title"] or "General Service"
            package_counts[title]=package_counts.get(title,0)+1
        top_packages = sorted(
            [{"package_title": k, "bookings_count": v, "revenue_inr": package_rev.get(k, 0)} for k, v in package_counts.items()],
            key=lambda x: x["revenue_inr"],
            reverse=True,
        )[:10]

    return {
        "status": "SUCCESS",
        "date_range": {"start_date": s_date, "end_date": e_date},
        "revenue_analytics": {
            "total_verified_revenue_inr": total_verified_rev,
            "today_verified_revenue_inr": today_rev,
            "this_week_verified_revenue_inr": week_rev,
            "this_month_verified_revenue_inr": month_rev,
            "pending_unverified_revenue_inr": pending_rev,
        },
        "booking_analytics": {
            "total_bookings": total_bks,
            "confirmed_bookings": confirmed_bks,
            "pending_bookings": pending_bks,
            "cancelled_bookings": cancelled_bks,
            "booking_conversion_rate_percent": conversion_rate,
        },
        "customer_analytics": {
            "total_registered_customers": total_customers,
            "new_registrations_last_7_days": new_registrations,
        },
        "operator_analytics": operators_summary,
        "package_destination_analytics": top_packages,
    }


@router.get("/alerts", dependencies=[Depends(require_admin_permission("system.alerts.read"))])
async def list_system_alerts(status: Optional[str] = None):
    with connect() as c:
        if status and status.strip().upper() != "ALL":
            rows = c.execute("SELECT * FROM system_alerts WHERE UPPER(status)=? ORDER BY created_at DESC LIMIT 100", (status.strip().upper(),)).fetchall()
        else:
            rows = c.execute("SELECT * FROM system_alerts ORDER BY created_at DESC LIMIT 100").fetchall()
    return {"status": "SUCCESS", "alerts": [dict(r) for r in rows]}


@router.post("/alerts/{alert_id}/resolve", dependencies=[Depends(require_admin_permission("system.alerts.manage"))])
async def resolve_system_alert(
    alert_id: str,
    admin_auth: Dict[str, Any] = Depends(require_admin_key),
):
    now = time.time()
    admin_id = (admin_auth.get("sub") or "admin") if isinstance(admin_auth, dict) else "admin"
    with connect() as c:
        row = c.execute("SELECT * FROM system_alerts WHERE id=?", (alert_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="System alert not found")
        c.execute("UPDATE system_alerts SET status='RESOLVED', resolved_at=?, resolved_by=? WHERE id=?", (now, admin_id, alert_id))
        updated = dict(c.execute("SELECT * FROM system_alerts WHERE id=?", (alert_id,)).fetchone())
    log_security_event_strict("SYSTEM_ALERT_RESOLVED", admin_id, "ADMIN", "SUCCESS", f"Resolved alert {alert_id}", target_resource_id=alert_id)
    return {"status": "SUCCESS", "alert": updated}


def _sanitize_csv_field(val: Any) -> str:
    s = str(val if val is not None else "")
    if s and s[0] in ("=", "+", "-", "@", "\t", "\r"):
        s = "'" + s
    return s


@router.get("/reports/csv/export", dependencies=[Depends(require_admin_permission("reports.financial.read"))])
async def export_csv_report(
    report_type: str = Query("bookings", regex="^(bookings|payments|revenue|customers|operators|packages)$"),
    start_date: Optional[float] = Query(None),
    end_date: Optional[float] = Query(None),
):
    now = time.time()
    s_date = start_date if start_date is not None else (now - 30 * 86400)
    e_date = end_date if end_date is not None else now
    output = io.StringIO()
    writer = csv.writer(output)
    with connect() as c:
        if report_type == "bookings":
            writer.writerow(["Booking ID", "User ID", "Item Title", "Category", "Amount (INR)", "Status", "Date", "Reference Number", "Guest Name", "Payment Mode", "Created At"])
            rows = c.execute("SELECT * FROM bookings WHERE created_at BETWEEN ? AND ? ORDER BY created_at DESC", (s_date, e_date)).fetchall()
            for r in rows:
                d = dict(r)
                writer.writerow([
                    _sanitize_csv_field(d.get("id")),
                    _sanitize_csv_field(d.get("user_id")),
                    _sanitize_csv_field(d.get("item_title")),
                    _sanitize_csv_field(d.get("category")),
                    _sanitize_csv_field(d.get("amount_paid_inr")),
                    _sanitize_csv_field(d.get("status")),
                    _sanitize_csv_field(d.get("date")),
                    _sanitize_csv_field(d.get("reference_number")),
                    _sanitize_csv_field(d.get("guest_name")),
                    _sanitize_csv_field(d.get("payment_mode")),
                    _sanitize_csv_field(d.get("created_at")),
                ])
        elif report_type == "payments":
            writer.writerow(["Payment ID", "Booking ID", "User ID", "Customer Name", "UPI ID", "Amount (INR)", "Status", "Verification Status", "UPI Txn ID", "UTR", "Created At"])
            rows = c.execute("SELECT * FROM direct_upi_transactions WHERE created_at BETWEEN ? AND ? ORDER BY created_at DESC", (s_date, e_date)).fetchall()
            for r in rows:
                d = dict(r)
                writer.writerow([
                    _sanitize_csv_field(d.get("id")),
                    _sanitize_csv_field(d.get("booking_id")),
                    _sanitize_csv_field(d.get("user_id")),
                    _sanitize_csv_field(d.get("customer_name")),
                    _sanitize_csv_field(d.get("upi_id")),
                    _sanitize_csv_field(d.get("amount_inr")),
                    _sanitize_csv_field(d.get("status")),
                    _sanitize_csv_field(d.get("verification_status")),
                    _sanitize_csv_field(d.get("upi_txn_id")),
                    _sanitize_csv_field(d.get("reference_number")),
                    _sanitize_csv_field(d.get("created_at")),
                ])
        else:
            writer.writerow(["ID", "Name / Title", "Status", "Created At"])
            rows = c.execute("SELECT id, business_name as title, status, created_at FROM operators ORDER BY created_at DESC").fetchall()
            for r in rows:
                d = dict(r)
                writer.writerow([
                    _sanitize_csv_field(d.get("id")),
                    _sanitize_csv_field(d.get("title")),
                    _sanitize_csv_field(d.get("status")),
                    _sanitize_csv_field(d.get("created_at")),
                ])
    csv_data = output.getvalue()
    filename = f"roamingiq_{report_type}_report_{int(now)}.csv"
    return Response(
        content=csv_data,
        media_type="text/csv",
        headers={"Content-Disposition": f"attachment; filename={filename}"},
    )





@router.get("/payments/settlement-review", dependencies=[
    Depends(require_admin_permission("payments.read")),
    Depends(require_admin_permission("bookings.read")),
])
def payment_settlement_review():
    """Check ledger, payment, invoice and pass evidence without mutating orders."""
    from ...services.settlement_review import review
    with connect() as connection:
        return review(connection)
