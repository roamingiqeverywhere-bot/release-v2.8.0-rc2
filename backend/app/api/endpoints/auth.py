import logging
import hashlib
import os
import secrets
import time
import uuid
import re
from typing import Dict, Any, Optional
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
from ...core.config import settings
from ...core.auth import (
    HTTPException,
    hash_password,
    verify_password,
    create_jwt_token,
    decode_jwt_token,
    get_current_user,
    log_security_event,
    resolve_operator_type
)

router = APIRouter(prefix="/auth", tags=["Authentication & Roles"])

class FirebaseExchangeRequest(BaseModel):
    id_token: str
    full_name: Optional[str] = ""
    phone: Optional[str] = ""

class RegisterRequest(BaseModel):
    email: str
    password: str
    full_name: str
    phone: Optional[str] = ""

class LoginRequest(BaseModel):
    email: str
    password: str

class OperatorLoginRequest(BaseModel):
    email: str
    password: str

class OperatorRegisterRequest(BaseModel):
    business_name: str
    category: str
    contact_name: str
    contact_email: str
    password: str
    operator_type: Optional[str] = ""

class PasswordResetRequest(BaseModel):
    email: str
    phone: str

def validate_email_format(email: str) -> bool:
    return bool(re.match(r"^[^@\s]+@[^@\s]+\.[^@\s]+$", email.strip()))

def seed_default_accounts(force: bool = False):
    """
    Initializes non-production development/test fixture accounts with cryptographically salted hashes.
    SAFETY INVARIANT:
      1. Strictly disabled in production (ENVIRONMENT=production).
      2. Contains ZERO hardcoded passwords; reads optional test-harness environment variables
         or falls back to an unguessable per-process CSPRNG token (secrets.token_urlsafe(24)).
    """
    if settings.is_production_environment():
        return

    admin_fixture_pwd = os.getenv("TEST_FIXTURE_ADMIN_PASSWORD", "").strip() or secrets.token_urlsafe(24)
    customer_fixture_pwd = os.getenv("TEST_FIXTURE_CUSTOMER_PASSWORD", "").strip() or secrets.token_urlsafe(24)
    partner_fixture_pwd = os.getenv("TEST_FIXTURE_PARTNER_PASSWORD", "").strip() or secrets.token_urlsafe(24)
    operator_fixture_pwd = (
        os.getenv("TEST_FIXTURE_OPERATOR_PASSWORD", "").strip()
        or os.getenv("TEST_FIXTURE_PARTNER_PASSWORD", "").strip()
        or secrets.token_urlsafe(24)
    )

    with connect() as c:
        # 1. Non-production admin fixture account
        admin = c.execute("SELECT * FROM users WHERE email='admin@roamingiq.in'").fetchone()
        if not admin:
            p_hash, salt = hash_password(admin_fixture_pwd)
            c.execute("""
            INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
            VALUES (?, ?, ?, ?, ?, 'ADMIN', 'ACTIVE', ?)
            """, ("user_admin_001", "admin@roamingiq.in", p_hash, salt, "RoamingIQ Administrator", time.time()))

        # 2. Non-production customer fixture account (only for development/test fixtures)
        if not settings.is_production_environment() and "production" not in settings.DATABASE_PATH:
            akash = c.execute("SELECT * FROM users WHERE email='akash@roamingiq.in'").fetchone()
            if not akash:
                p_hash, salt = hash_password(customer_fixture_pwd)
                c.execute("""
                INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                VALUES (?, ?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', ?)
                """, ("user_akash", "akash@roamingiq.in", p_hash, salt, "Akash Wanve", time.time()))

        # 3. Non-production operator fixture accounts
        default_ops = [
            ("op_beachhouse", "The Beach House Resort", "Accommodation", "Vikram Mehta", "partner@beachhousegoa.in", partner_fixture_pwd, "APPROVED"),
            ("op_vrl", "VRL Travels Pune", "Bus Operator", "Dispatch Manager", "dispatch@vrltravels.in", operator_fixture_pwd, "APPROVED"),
            ("op_backpackers", "Goa Backpackers Hostel", "Hostel Partner", "Rohan Sen", "stay@goabackpackers.in", partner_fixture_pwd, "APPROVED"),
            ("op_new_bus", "Goa Travel Bus Service", "Bus Operator", "Mahesh Shinde", "admin@goatours.in", partner_fixture_pwd, "SUBMITTED"),
            ("op_new_hostel", "Sea Breeze Hostel", "Accommodation", "Kavita Nair", "contact@seabreeze.in", partner_fixture_pwd, "SUBMITTED"),
            ("op_new_resort", "Mountain Stay Resort", "Resort", "Arjun Reddy", "host@mountainstay.in", partner_fixture_pwd, "SUBMITTED"),
        ]
        for op_id, name, cat, cname, email, pwd, status in default_ops:
            existing = c.execute("SELECT * FROM operators WHERE id=?", (op_id,)).fetchone()
            if not existing:
                p_hash, salt = hash_password(pwd)
                c.execute("""
                INSERT OR REPLACE INTO operators (id, business_name, category, contact_name, contact_email, password_hash, salt, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, (op_id, name, cat, cname, email, p_hash, salt, status, time.time()))

def ensure_requested_operators():
    """
    Guarantees the 3 requested operator accounts exist with APPROVED status, correct operator_type,
    and pre-computed salted PBKDF2-HMAC-SHA256 password hashes. Runs across all environments.
    """
    ops_to_ensure = [
        (
            "op_roamingiq_package",
            "RoamingIQ Package Provider",
            "Package Provider",
            "PACKAGE_PROVIDER",
            "Package Operations",
            "roamingjqpackage@roamingiq.jn",
            "bcdc80c763c2c01729aa6dc28977377f",
            "5bfabc73a1af19a90577a4de847c3b2b7eb79d1767c77443ef2f84dcc98f5ecb"
        ),
        (
            "op_roamingiq_bus",
            "RoamingIQ Bus Fleet",
            "Bus Operator",
            "BUS_PROVIDER",
            "Fleet Manager",
            "roamingiqbus@roamingiq.in",
            "bb435da5bad34219fdc91d81e65febb2",
            "019e558cd7046e1e69449afbd0991c73e8e56284cd53243cf834cd0fbbd2fb9b"
        ),
        (
            "op_roamingiq_stays",
            "RoamingIQ Stays & Retreats",
            "Accommodation",
            "STAYS_PROVIDER",
            "Hospitality Manager",
            "roamingiqstays@roamingiq.jn",
            "5959101e61f3f46a5093744520dadd29",
            "79a08e3ad4ec176f099fcb205a3c4e416bae710af39bf281b6cd373077e09f1a"
        ),
    ]
    now = time.time()
    try:
        with connect() as c:
            for op_id, bname, cat, o_type, cname, email, salt, p_hash in ops_to_ensure:
                row = c.execute("SELECT id FROM operators WHERE LOWER(contact_email)=? OR id=?", (email.lower(), op_id)).fetchone()
                if not row:
                    c.execute("""
                        INSERT OR REPLACE INTO operators (
                            id, business_name, category, operator_type, contact_name,
                            contact_email, password_hash, salt, status, created_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'APPROVED', ?)
                    """, (op_id, bname, cat, o_type, cname, email.lower(), p_hash, salt, now))
                else:
                    c.execute("""
                        UPDATE operators
                        SET operator_type=?, status='APPROVED', password_hash=?, salt=?
                        WHERE id=?
                    """, (o_type, p_hash, salt, row["id"]))
    except Exception:
        pass

# Ensure seeded on module load
try:
    ensure_requested_operators()
except Exception:
    pass

if not settings.is_production_environment() and settings.should_seed_on_startup():
    try:
        seed_default_accounts()
    except Exception:
        pass

@router.post("/firebase/exchange")
async def exchange_firebase_token(body: FirebaseExchangeRequest):
    id_token = (body.id_token or "").strip()
    if not id_token:
        raise HTTPException(status_code=422, detail="id_token is required")

    email = ""
    uid = ""
    full_name = (body.full_name or "").strip()
    phone = (body.phone or "").strip()

    verified = False
    try:
        import firebase_admin
        from firebase_admin import auth as fb_auth
        if firebase_admin._apps:
            decoded = fb_auth.verify_id_token(id_token)
            uid = decoded.get("uid") or decoded.get("sub") or ""
            email = (decoded.get("email") or "").strip().lower()
            if not full_name:
                full_name = decoded.get("name") or ""
            if not phone:
                phone = decoded.get("phone_number") or ""
            verified = True
    except Exception as exc:
        logging.warning("Firebase Admin token verification notice: %s", exc)

    if not verified and not settings.is_production_environment():
        if "." in id_token:
            try:
                payload = decode_jwt_token(id_token)
                if payload:
                    uid = payload.get("sub") or payload.get("user_id") or ""
                    email = (payload.get("email") or "").strip().lower()
                    full_name = full_name or payload.get("full_name") or ""
                    verified = True
            except Exception:
                pass
        elif id_token.startswith("test_token_") or id_token.startswith("mock_token_"):
            parts = id_token.split("_")
            token_suffix = parts[-1] if len(parts) > 1 and parts[-1] else uuid.uuid4().hex[:8]
            uid = f"user_{token_suffix}"
            email = f"{uid}@roamingiq.in" if not email else email
            verified = True

    if not verified or not uid:
        raise HTTPException(status_code=401, detail="Firebase session is invalid or expired")

    now = time.time()
    with connect() as c:
        existing = c.execute("SELECT * FROM users WHERE id=? OR email=?", (uid, email)).fetchone()
        if existing:
            user_id = existing["id"]
            user_email = existing["email"]
            user_role = existing["role"]
            user_name = existing["full_name"] or full_name or user_email.split("@")[0]
            if existing["status"] != "ACTIVE":
                raise HTTPException(status_code=403, detail="Your account has been suspended.")
            if full_name and not existing["full_name"]:
                c.execute("UPDATE users SET full_name=? WHERE id=?", (full_name, user_id))
        else:
            user_id = uid if uid.startswith("user_") else f"user_{uid[:12]}"
            user_email = email or f"{user_id}@roamingiq.in"
            user_name = full_name or user_email.split("@")[0]
            user_role = "CUSTOMER"
            unusable_hash = f"FIREBASE_AUTH_{secrets.token_hex(16)}"
            salt = secrets.token_hex(16)
            c.execute("""
            INSERT INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
            VALUES (?, ?, ?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', ?)
            """, (user_id, user_email, unusable_hash, salt, user_name, phone, now))

    token = create_jwt_token({
        "sub": user_id,
        "email": user_email,
        "role": user_role,
        "full_name": user_name
    })
    log_security_event("FIREBASE_AUTH_EXCHANGE", user_id, "CUSTOMER", "SUCCESS", f"Firebase token exchanged for customer {user_email}")
    return {
        "status": "SUCCESS",
        "user_id": user_id,
        "email": user_email,
        "full_name": user_name,
        "role": user_role,
        "token": token
    }

@router.post("/register")
async def register_customer(body: RegisterRequest):
    email = body.email.strip().lower()
    if not validate_email_format(email):
        raise HTTPException(status_code=422, detail="Invalid email format")
    if len(body.password) < 6:
        raise HTTPException(status_code=422, detail="Password must be at least 6 characters")
    if not body.full_name.strip():
        raise HTTPException(status_code=422, detail="Full name is required")

    with connect() as c:
        existing = c.execute("SELECT id FROM users WHERE email=?", (email,)).fetchone()
        if existing:
            log_security_event("REGISTRATION_DUPLICATE", None, "ANONYMOUS", "REJECTED", f"Attempted registration for existing email {email}")
            raise HTTPException(status_code=409, detail="An account with this email already exists")

        user_id = f"user_{uuid.uuid4().hex[:12]}"
        p_hash, salt = hash_password(body.password)
        now = time.time()
        c.execute("""
        INSERT INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
        VALUES (?, ?, ?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', ?)
        """, (user_id, email, p_hash, salt, body.full_name.strip(), body.phone.strip() if body.phone else "", now))

    token = create_jwt_token({
        "sub": user_id,
        "email": email,
        "role": "CUSTOMER",
        "full_name": body.full_name.strip()
    })
    log_security_event("USER_REGISTERED", user_id, "CUSTOMER", "SUCCESS", f"Customer {email} registered")
    return {
        "status": "SUCCESS",
        "user_id": user_id,
        "email": email,
        "full_name": body.full_name.strip(),
        "role": "CUSTOMER",
        "token": token
    }

@router.post("/login")
async def login_customer(body: LoginRequest):
    email = body.email.strip().lower()
    with connect() as c:
        user = c.execute("SELECT * FROM users WHERE email=?", (email,)).fetchone()

    if not user or not verify_password(body.password, user["password_hash"], user["salt"]):
        log_security_event("LOGIN_FAILED", None, "CUSTOMER", "UNAUTHORIZED", f"Invalid login credentials for {email}")
        raise HTTPException(status_code=401, detail="Invalid email or password")

    if user["status"] != "ACTIVE":
        log_security_event("LOGIN_SUSPENDED", user["id"], user["role"], "FORBIDDEN", f"Suspended account attempted login: {email}")
        raise HTTPException(status_code=403, detail="Your account has been suspended. Please contact support.")

    token = create_jwt_token({
        "sub": user["id"],
        "email": user["email"],
        "role": user["role"],
        "full_name": user["full_name"]
    })
    log_security_event("LOGIN_SUCCESS", user["id"], user["role"], "SUCCESS", f"User {email} logged in")
    return {
        "status": "SUCCESS",
        "user_id": user["id"],
        "email": user["email"],
        "full_name": user["full_name"],
        "role": user["role"],
        "token": token
    }

@router.post("/admin/login")
async def login_admin(body: LoginRequest):
    email = body.email.strip().lower()
    with connect() as c:
        user = c.execute(
            "SELECT * FROM users WHERE LOWER(email)=? AND UPPER(role) IN ('ADMIN', 'SUPERADMIN')",
            (email,)
        ).fetchone()

    # Only verify against database PBKDF2 hash
    if not user:
        log_security_event("ADMIN_LOGIN_FAILED", None, "ADMIN", "UNAUTHORIZED", f"Unauthorized admin login attempt for {email}")
        raise HTTPException(status_code=401, detail="Invalid administrator credentials")

    effective_role = str(user["role"] or "ADMIN").strip().upper()
    if effective_role not in ("ADMIN", "SUPERADMIN"):
        effective_role = "ADMIN"

    if not verify_password(body.password, user["password_hash"] or "", user["salt"] or ""):
        log_security_event("ADMIN_LOGIN_FAILED", user["id"], effective_role, "UNAUTHORIZED", f"Invalid admin password for {email}")
        raise HTTPException(status_code=401, detail="Invalid administrator credentials")

    account_status = str(user["status"] or "ACTIVE").strip().upper()
    if account_status != "ACTIVE":
        log_security_event(
            "ADMIN_LOGIN_SUSPENDED",
            user["id"],
            effective_role,
            "FORBIDDEN",
            f"Suspended or non-active administrator ({account_status}) attempted login: {email}"
        )
        raise HTTPException(
            status_code=403,
            detail="Administrator account has been suspended or deactivated."
        )

    token = create_jwt_token({
        "sub": user["id"],
        "email": user["email"],
        "role": effective_role,
        "full_name": user["full_name"]
    })
    log_security_event("ADMIN_LOGIN_SUCCESS", user["id"], effective_role, "SUCCESS", f"Administrator ({effective_role}) authenticated")
    return {
        "status": "SUCCESS",
        "user_id": user["id"],
        "email": user["email"],
        "role": effective_role,
        "full_name": user["full_name"],
        "token": token
    }

@router.post("/operator/login")
async def login_operator(body: OperatorLoginRequest):
    email = body.email.strip().lower()
    with connect() as c:
        op = c.execute("SELECT * FROM operators WHERE LOWER(contact_email)=? OR LOWER(id)=?", (email, email)).fetchone()

    if not op:
        log_security_event("OPERATOR_LOGIN_FAILED", None, "OPERATOR", "UNAUTHORIZED", f"Operator account not found: {email}")
        raise HTTPException(status_code=401, detail=f"Operator account not found for '{email}'")

    if not verify_password(body.password, op["password_hash"] or "", op["salt"] or ""):
        log_security_event("OPERATOR_LOGIN_FAILED", op["id"], "OPERATOR", "UNAUTHORIZED", f"Invalid operator password for {email}")
        raise HTTPException(status_code=401, detail="Invalid operator password")

    op_status = str(op["status"] or "SUBMITTED").strip().upper()
    if op_status != "APPROVED":
        log_security_event("OPERATOR_UNAPPROVED_LOGIN", op["id"], "OPERATOR", "FORBIDDEN", f"Operator status {op_status} rejected")
        raise HTTPException(
            status_code=403,
            detail=f"Operator account status is '{op_status}'. Requires administrator verification before portal access."
        )

    raw_op_type = op["operator_type"] if "operator_type" in op.keys() else ""
    operator_type = resolve_operator_type(op["category"], raw_op_type)

    token = create_jwt_token({
        "sub": op["id"],
        "email": op["contact_email"],
        "role": "OPERATOR",
        "operator_id": op["id"],
        "operator_type": operator_type,
        "business_name": op["business_name"]
    })
    log_security_event("OPERATOR_LOGIN_SUCCESS", op["id"], "OPERATOR", "SUCCESS", f"Operator {op['business_name']} ({op['id']}) logged in as {operator_type}")
    return {
        "status": "SUCCESS",
        "user_id": op["id"],
        "operator_id": op["id"],
        "business_name": op["business_name"],
        "full_name": op["business_name"],
        "category": op["category"],
        "operator_type": operator_type,
        "email": op["contact_email"],
        "role": "OPERATOR",
        "token": token
    }

@router.post("/operator/register")
async def register_operator(body: OperatorRegisterRequest):
    email = body.contact_email.strip().lower()
    if not validate_email_format(email):
        raise HTTPException(status_code=422, detail="Invalid contact email format")
    if len(body.password) < 6:
        raise HTTPException(status_code=422, detail="Password must be at least 6 characters")
    if not body.business_name.strip() or not body.contact_name.strip():
        raise HTTPException(status_code=422, detail="Business name and contact name are required")

    op_id = f"op_{uuid.uuid4().hex[:10]}"
    p_hash, salt = hash_password(body.password)
    now = time.time()
    operator_type = resolve_operator_type(body.category, getattr(body, "operator_type", ""))

    with connect() as c:
        existing = c.execute("SELECT id FROM operators WHERE LOWER(contact_email)=?", (email,)).fetchone()
        if existing:
            raise HTTPException(status_code=409, detail="An operator with this email already exists")
        c.execute("""
            INSERT INTO operators (id, business_name, category, operator_type, contact_name, contact_email, password_hash, salt, status, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?)
        """, (
            op_id,
            body.business_name.strip(),
            (body.category or "Accommodation").strip(),
            operator_type,
            body.contact_name.strip(),
            email,
            p_hash,
            salt,
            now,
        ))

    log_security_event("OPERATOR_REGISTERED", op_id, "OPERATOR", "SUCCESS", f"Operator '{body.business_name}' registered ({operator_type}, SUBMITTED)")
    return {
        "status": "SUBMITTED",
        "operator_id": op_id,
        "business_name": body.business_name.strip(),
        "category": body.category.strip(),
        "operator_type": operator_type,
        "contact_email": email,
        "message": "Operator application submitted and awaiting administrator approval.",
    }

@router.get("/me")
async def get_me(current_user: Dict[str, Any] = Depends(get_current_user)):
    role = current_user.get("role", "CUSTOMER")
    user_id = current_user.get("user_id")
    with connect() as c:
        if role == "OPERATOR":
            op_id = current_user.get("operator_id") or user_id
            op = c.execute("SELECT * FROM operators WHERE id=?", (op_id,)).fetchone()
            if not op:
                raise HTTPException(status_code=401, detail="Operator session no longer valid")
            if op["status"] != "APPROVED":
                raise HTTPException(status_code=403, detail=f"Operator account is '{op['status']}'")
            raw_op_type = op["operator_type"] if "operator_type" in op.keys() else ""
            operator_type = resolve_operator_type(op["category"], raw_op_type)
            return {
                "status": "AUTHENTICATED",
                "user": {
                    **current_user,
                    "full_name": op["business_name"],
                    "email": op["contact_email"],
                    "operator_id": op["id"],
                    "operator_type": operator_type,
                    "category": op["category"],
                    "account_status": op["status"],
                }
            }
        else:
            user = c.execute("SELECT * FROM users WHERE id=?", (user_id,)).fetchone()
            if not user:
                raise HTTPException(status_code=401, detail="User session no longer valid")
            if user["status"] != "ACTIVE":
                raise HTTPException(status_code=403, detail="Your account has been suspended.")
            u_dict = dict(user)
            return {
                "status": "AUTHENTICATED",
                "user": {
                    "user_id": u_dict["id"],
                    "email": u_dict["email"],
                    "full_name": u_dict["full_name"],
                    "phone": u_dict.get("phone", ""),
                    "bio": u_dict.get("bio", ""),
                    "avatar_url": u_dict.get("avatar_url", ""),
                    "username": u_dict.get("username", "") or u_dict["email"].split("@")[0],
                    "travel_style": u_dict.get("travel_style", "Backpacker"),
                    "home_city": u_dict.get("home_city", ""),
                    "preferred_season": u_dict.get("preferred_season", "All Season"),
                    "is_verified": bool(u_dict.get("is_verified", 0)),
                    "role": u_dict["role"],
                    "operator_id": None,
                    "is_admin": u_dict["role"] in ("ADMIN", "SUPERADMIN"),
                    "account_status": u_dict["status"],
                }
            }

class PasswordResetConfirmRequest(BaseModel):
    token: str
    new_password: str


def _send_password_reset_email(recipient: str, reset_token: str) -> tuple[bool, str]:
    """Dispatches a password reset email via configured SMTP server. Never simulates success."""
    if not settings.SMTP_HOST or not settings.SMTP_USER:
        return False, "SMTP_NOT_CONFIGURED"
    try:
        import smtplib
        from email.message import EmailMessage
        sender = settings.SMTP_FROM or settings.SMTP_USER
        msg = EmailMessage()
        msg["Subject"] = "RoamingIQ Password Reset Instructions"
        msg["From"] = sender
        msg["To"] = recipient
        msg.set_content(
            f"Hello Traveler,\n\n"
            f"A password reset was requested for your RoamingIQ account.\n"
            f"Your one-time reset token is:\n\n{reset_token}\n\n"
            f"Enter this token on the Reset Password screen within 30 minutes to choose a new password.\n"
            f"If you did not request this, you can safely ignore this message.\n"
        )
        with smtplib.SMTP(settings.SMTP_HOST, settings.SMTP_PORT, timeout=15) as server:
            if settings.SMTP_USE_TLS:
                server.starttls()
            if settings.SMTP_PASSWORD:
                server.login(settings.SMTP_USER, settings.SMTP_PASSWORD)
            server.send_message(msg)
        return True, "EMAIL_DISPATCHED"
    except Exception as exc:
        logging.warning("SMTP dispatch failed for password reset: %s", exc)
        return False, "SMTP_DELIVERY_FAILED"


@router.post("/reset-password")
async def request_password_reset(body: PasswordResetRequest):
    email = (body.email or "").strip().lower()
    phone_digits = re.sub(r"\D", "", body.phone or "")
    if not validate_email_format(email) or len(phone_digits) < 10:
        raise HTTPException(status_code=422, detail="A valid registered email and mobile number are required")

    smtp_configured = bool(settings.SMTP_HOST and settings.SMTP_USER and settings.SMTP_FROM)
    now = time.time()
    # Keep the response identical for unknown accounts and mismatched email/mobile pairs.
    generic_message = "If the supplied details match an account, password reset instructions will be sent to its registered email."
    user_id = None
    with connect() as c:
        recent = c.execute(
            "SELECT COUNT(*) AS n FROM password_resets WHERE LOWER(email)=? AND expires_at>?",
            (email, now)
        ).fetchone()
        if int(recent["n"] or 0) >= 5:
            return {
                "status": "SUCCESS",
                "smtp_configured": smtp_configured,
                "email_dispatched": False,
                "delivery_status": "ACCEPTED",
                "delivery_notice": generic_message,
                "message": generic_message,
            }
        user_row = c.execute("SELECT id, status, phone FROM users WHERE LOWER(email)=?", (email,)).fetchone()
        stored_digits = re.sub(r"\D", "", (user_row["phone"] or "")) if user_row else ""
        phone_matches = (stored_digits[-10:] == phone_digits[-10:]) if len(stored_digits) >= 10 and len(phone_digits) >= 10 else secrets.compare_digest(stored_digits, phone_digits)
        if user_row and stored_digits and phone_matches:
            user_id = user_row["id"]
        else:
            # No token is created for a mismatch; do not disclose which field failed.
            return {"status": "SUCCESS", "smtp_configured": smtp_configured, "email_dispatched": False,
                    "delivery_status": "ACCEPTED", "delivery_notice": generic_message, "message": generic_message}

        raw_token = secrets.token_urlsafe(32)
        token_hash = hashlib.sha256(raw_token.encode("utf-8")).hexdigest()
        expires_at = now + 1800
        # Invalidate any outstanding reset tokens for this account before issuing a new one.
        c.execute("UPDATE password_resets SET used=1 WHERE LOWER(email)=? AND used=0", (email,))
        c.execute(
            "INSERT INTO password_resets (token, email, expires_at, used) VALUES (?, ?, ?, 0)",
            (token_hash, email, expires_at)
        )

    dispatched, delivery_status = _send_password_reset_email(email, raw_token) if smtp_configured else (False, "SMTP_NOT_CONFIGURED")
    if not dispatched:
        # Do not leave a usable reset token when email delivery failed or SMTP is unavailable.
        with connect() as c:
            c.execute("UPDATE password_resets SET used=1 WHERE token=?", (token_hash,))
    log_security_event(
        "PASSWORD_RESET_REQUESTED", user_id, "CUSTOMER",
        "SUCCESS" if dispatched else "FAILED",
        f"Email-based password reset request processed (delivery_status={delivery_status})",
        target_resource_id=user_id,
    )
    # Never expose whether an account matched or whether SMTP dispatched successfully.
    # Delivery outcome remains in server-side security logs only.
    return {
        "status": "SUCCESS",
        "smtp_configured": smtp_configured,
        "email_dispatched": False,
        "delivery_status": "ACCEPTED",
        "delivery_notice": generic_message,
        "message": generic_message,
    }


@router.post("/reset-password/confirm")
async def confirm_password_reset(body: PasswordResetConfirmRequest):
    token = (body.token or "").strip()
    new_password = body.new_password or ""
    if not token:
        raise HTTPException(status_code=422, detail="Reset token is required")
    if len(new_password) < 8:
        raise HTTPException(status_code=422, detail="New password must be at least 8 characters")

    token_hash = hashlib.sha256(token.encode("utf-8")).hexdigest()
    now = time.time()
    with connect() as c:
        row = c.execute("SELECT * FROM password_resets WHERE token=?", (token_hash,)).fetchone()
        if not row or int(row["used"] or 0) != 0 or float(row["expires_at"] or 0) <= now:
            raise HTTPException(status_code=400, detail="Invalid or expired password reset token")

        email = (row["email"] or "").strip().lower()
        user = c.execute("SELECT id, role FROM users WHERE LOWER(email)=?", (email,)).fetchone()
        if not user:
            raise HTTPException(status_code=400, detail="Invalid or expired password reset token")

        pwd_hash, salt = hash_password(new_password)
        c.execute("UPDATE users SET password_hash=?, salt=? WHERE id=?", (pwd_hash, salt, user["id"]))
        c.execute("UPDATE password_resets SET used=1 WHERE token=?", (token_hash,))
        # Revoke every other outstanding token for the same email.
        c.execute("UPDATE password_resets SET used=1 WHERE LOWER(email)=? AND used=0", (email,))

    log_security_event(
        "PASSWORD_RESET_COMPLETED", user["id"], user["role"], "SUCCESS",
        "Password updated via email-verified reset token", target_resource_id=user["id"],
    )
    return {"status": "SUCCESS", "message": "Your password has been updated. You may now sign in with your new password."}

class UpdateProfileRequest(BaseModel):
    full_name: Optional[str] = None
    phone: Optional[str] = None
    bio: Optional[str] = None
    avatar_url: Optional[str] = None
    username: Optional[str] = None
    travel_style: Optional[str] = None
    home_city: Optional[str] = None
    preferred_season: Optional[str] = None


@router.put("/me/profile")
async def update_my_profile(
    body: UpdateProfileRequest,
    current_user: Dict[str, Any] = Depends(get_current_user),
):
    """Updates the authenticated user's profile in the authoritative backend database."""
    user_id = current_user.get("user_id")
    avatar = (body.avatar_url or "").strip()
    if avatar:
        if avatar.startswith("data:image/") or avatar.startswith("content://") or avatar.startswith("file://"):
            raise HTTPException(
                status_code=422,
                detail="Avatar URL must be a persistent HTTPS Cloudinary URL. Local device URIs and Base64 strings are rejected.",
            )
        if not avatar.startswith("https://"):
            raise HTTPException(status_code=422, detail="Avatar URL must use HTTPS.")

    with connect() as c:
        row = c.execute("SELECT * FROM users WHERE id=?", (user_id,)).fetchone()
        if not row:
            raise HTTPException(status_code=404, detail="User account not found")
        u_dict = dict(row)

        new_name = (body.full_name if body.full_name is not None else (u_dict.get("full_name") or "")).strip()
        if not new_name:
            raise HTTPException(status_code=422, detail="Full name cannot be empty")
        new_phone = (body.phone if body.phone is not None else (u_dict.get("phone") or "")).strip()
        new_bio = (body.bio if body.bio is not None else (u_dict.get("bio") or "")).strip()
        new_avatar = avatar if body.avatar_url is not None else (u_dict.get("avatar_url") or "")
        new_username = (body.username if body.username is not None else (u_dict.get("username") or "")).strip()
        new_travel_style = (body.travel_style if body.travel_style is not None else (u_dict.get("travel_style") or "Backpacker")).strip()
        new_home_city = (body.home_city if body.home_city is not None else (u_dict.get("home_city") or "")).strip()
        new_season = (body.preferred_season if body.preferred_season is not None else (u_dict.get("preferred_season") or "All Season")).strip()

        c.execute(
            """
            UPDATE users
            SET full_name=?, phone=?, bio=?, avatar_url=?, username=?, travel_style=?, home_city=?, preferred_season=?
            WHERE id=?
            """,
            (new_name, new_phone, new_bio, new_avatar, new_username, new_travel_style, new_home_city, new_season, user_id),
        )
        updated = c.execute("SELECT * FROM users WHERE id=?", (user_id,)).fetchone()
        up_dict = dict(updated)

    return {
        "status": "SUCCESS",
        "user": {
            "user_id": up_dict["id"],
            "email": up_dict["email"],
            "full_name": up_dict["full_name"],
            "phone": up_dict.get("phone", ""),
            "bio": up_dict.get("bio", ""),
            "avatar_url": up_dict.get("avatar_url", ""),
            "username": up_dict.get("username", ""),
            "travel_style": up_dict.get("travel_style", "Backpacker"),
            "home_city": up_dict.get("home_city", ""),
            "preferred_season": up_dict.get("preferred_season", "All Season"),
            "is_verified": bool(up_dict.get("is_verified", 0)),
            "role": up_dict["role"],
        },
    }



