"""
RoamingIQ 2.1 — Cloudflare Python Worker Adapter (Neon Serverless HTTP SQL + Named Firestore REST)
==================================================================================================
Pure-Python / WebAssembly (Pyodide) compatible backend adapter for RoamingIQ 2.1.

Key Architectural Guarantees:
1. ZERO hardcoded secrets or fallback keys: Fails closed (HTTP 503) if JWT_SECRET_KEY,
   DATABASE_URL, or BANK_RECONCILIATION_SECRET is missing in production.
2. ZERO fake in-memory production state: Uses Neon's Serverless HTTP SQL endpoint
   (POST https://<neon-host>/sql) with parameterized queries ($1, $2, ...) so existing
   Neon PostgreSQL tables, users, bookings, and IDs are preserved without C-extensions
   (no psycopg2 / libpq sockets required).
3. Named Firestore REST client: Enforces database ID
   'ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40' and refuses '(default)'.
4. Full cryptographic parity with backend/app/core/auth.py:
   - PBKDF2-HMAC-SHA256 (100,000 iterations) password hashing & verification compatible
     with existing 'users.password_hash' and 'users.salt' records.
   - HMAC-SHA256 signed JWTs with 'env' claim binding.
   - Authoritative Direct UPI payment reconciliation requiring both an active ADMIN/SUPERADMIN
     JWT and a valid HMAC-SHA256 'X-Bank-Signature' over canonical settlement fields.
"""

import base64
import hashlib
import hmac
import json
import os
import re
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
from typing import Any, Callable, Dict, List, Optional, Tuple

from backend.app.core.auth import (
    HTTPException,
    create_jwt_token,
    decode_jwt_token,
    hash_password,
    verify_password,
)
from backend.app.core.config import normalize_environment, settings

NAMED_FIRESTORE_DATABASE_ID = "ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40"


def _convert_qmark_to_dollar_placeholders(sql: str) -> str:
    """Converts SQLite/DB-API '?' placeholders to PostgreSQL '$1, $2, ...' placeholders."""
    idx = 0
    out: List[str] = []
    in_single = False
    for ch in sql:
        if ch == "'":
            in_single = not in_single
            out.append(ch)
        elif ch == "?" and not in_single:
            idx += 1
            out.append(f"${idx}")
        else:
            out.append(ch)
    return "".join(out)


class NeonHttpClient:
    """
    Pure-Python client for Neon Serverless PostgreSQL HTTP SQL API (`POST https://<host>/sql`).
    Requires zero native C-extensions (compatible with Cloudflare Python Workers / Pyodide).
    """

    def __init__(
        self,
        database_url: Optional[str] = None,
        transport: Optional[Callable[[str, Dict[str, str], bytes], Tuple[int, bytes]]] = None,
    ):
        self.database_url = (database_url if database_url is not None else os.getenv("DATABASE_URL", "")).strip()
        self._transport = transport or self._default_urllib_transport

    @property
    def is_configured(self) -> bool:
        return bool(self.database_url) and (
            self.database_url.startswith("postgres://")
            or self.database_url.startswith("postgresql://")
            or self.database_url.startswith("postgresql+psycopg")
        )

    def _resolve_http_sql_endpoint_and_dsn(self) -> Tuple[str, str]:
        if not self.is_configured:
            raise HTTPException(
                status_code=503,
                detail="BLOCKED: DATABASE_URL is not configured or is not a valid PostgreSQL connection string.",
            )
        clean_dsn = re.sub(r"^postgresql\+psycopg2?://", "postgresql://", self.database_url)
        parsed = urllib.parse.urlparse(clean_dsn)
        host = parsed.hostname
        if not host:
            raise HTTPException(status_code=503, detail="BLOCKED: Invalid hostname in DATABASE_URL.")
        return f"https://{host}/sql", clean_dsn

    @staticmethod
    def _default_urllib_transport(url: str, headers: Dict[str, str], body: bytes) -> Tuple[int, bytes]:
        req = urllib.request.Request(url, data=body, headers=headers, method="POST")
        try:
            with urllib.request.urlopen(req, timeout=10) as resp:
                return resp.status, resp.read()
        except urllib.error.HTTPError as he:
            return he.code, he.read()
        except Exception as exc:
            raise HTTPException(status_code=503, detail=f"Neon HTTP SQL connection failed: {exc}")

    def query(self, sql: str, params: Tuple[Any, ...] = ()) -> List[Dict[str, Any]]:
        endpoint_url, clean_dsn = self._resolve_http_sql_endpoint_and_dsn()
        pg_sql = _convert_qmark_to_dollar_placeholders(sql)
        payload = json.dumps({"query": pg_sql, "params": list(params)}).encode("utf-8")
        headers = {
            "Content-Type": "application/json",
            "Neon-Connection-String": clean_dsn,
            "Neon-Raw-Text-Output": "false",
        }
        status_code, raw_bytes = self._transport(endpoint_url, headers, payload)
        if status_code >= 400:
            raise HTTPException(
                status_code=503 if status_code >= 500 else 400,
                detail=f"Neon HTTP SQL error (HTTP {status_code})",
            )
        data = json.loads(raw_bytes.decode("utf-8"))
        rows = data.get("rows", [])
        if isinstance(rows, list):
            return rows
        return []


class FirestoreRestClient:
    """
    Pure-Python REST client for Google Cloud Firestore targeting the mandatory named database:
    `ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40`.
    Explicitly refuses `(default)` database targets.
    """

    def __init__(
        self,
        project_id: Optional[str] = None,
        database_id: Optional[str] = None,
        access_token: Optional[str] = None,
    ):
        self.project_id = (project_id or os.getenv("FIREBASE_PROJECT_ID") or settings.FIREBASE_PROJECT_ID or "gen-lang-client-0216358619").strip()
        self.database_id = (database_id or os.getenv("FIRESTORE_DATABASE_ID") or settings.FIRESTORE_DATABASE_ID or NAMED_FIRESTORE_DATABASE_ID).strip()
        if not self.database_id or self.database_id == "(default)":
            raise ValueError("CRITICAL: FirestoreRestClient refuses to target '(default)' database.")
        self.access_token = (access_token or os.getenv("FIRESTORE_ACCESS_TOKEN", "")).strip()

    @property
    def base_documents_url(self) -> str:
        return (
            f"https://firestore.googleapis.com/v1/projects/{self.project_id}"
            f"/databases/{self.database_id}/documents"
        )

    @staticmethod
    def encode_firestore_fields(doc: Dict[str, Any]) -> Dict[str, Any]:
        fields: Dict[str, Any] = {}
        for k, v in doc.items():
            if v is None:
                fields[k] = {"nullValue": None}
            elif isinstance(v, bool):
                fields[k] = {"booleanValue": v}
            elif isinstance(v, int):
                fields[k] = {"integerValue": str(v)}
            elif isinstance(v, float):
                fields[k] = {"doubleValue": v}
            else:
                fields[k] = {"stringValue": str(v)}
        return {"fields": fields}


class CloudflareEdgeService:
    """
    Stateless business-logic handler for Cloudflare Python Workers using NeonHttpClient
    and FirestoreRestClient while enforcing all RoamingIQ 2.1 security invariants.
    """

    def __init__(self, neon_client: NeonHttpClient, firestore_client: Optional[FirestoreRestClient] = None):
        self.neon = neon_client
        self.firestore = firestore_client or FirestoreRestClient()

    def health(self) -> Dict[str, Any]:
        env_name = normalize_environment(settings.ENVIRONMENT)
        db_connected = False
        if self.neon.is_configured:
            try:
                rows = self.neon.query("SELECT 1 AS ok")
                db_connected = bool(rows)
            except Exception:
                db_connected = False
        return {
            "status": "healthy" if db_connected else "degraded",
            "runtime": "cloudflare-python-worker",
            "environment": env_name,
            "database_connected": db_connected,
            "firestore_database_id": self.firestore.database_id,
            "jwt_secret_configured": bool((settings.JWT_SECRET_KEY or os.getenv("JWT_SECRET_KEY", "")).strip()),
            "bank_reconciliation_configured": bool(
                (settings.BANK_RECONCILIATION_SECRET or os.getenv("BANK_RECONCILIATION_SECRET", "")).strip()
            ),
        }

    def ready(self) -> Dict[str, Any]:
        h = self.health()
        is_ready = bool(
            h["database_connected"]
            and h["jwt_secret_configured"]
            and h["bank_reconciliation_configured"]
            and h["firestore_database_id"] == NAMED_FIRESTORE_DATABASE_ID
        )
        if not is_ready:
            raise HTTPException(
                status_code=503,
                detail="NOT_READY: Missing database connectivity or mandatory production secrets.",
            )
        return {
            "ready": True,
            "status": "READY",
            "environment": h["environment"],
            "firestore_database_id": h["firestore_database_id"],
        }

    def register_customer(self, full_name: str, email: str, phone: str, password: str) -> Dict[str, Any]:
        if normalize_environment(settings.ENVIRONMENT) == "demo":
            raise HTTPException(status_code=403, detail="Demo Mode: Registration is disabled.")
        clean_email = (email or "").strip().lower()
        if not clean_email or "@" not in clean_email:
            raise HTTPException(status_code=400, detail="Valid email is required.")
        if len(password or "") < 8:
            raise HTTPException(status_code=400, detail="Password must be at least 8 characters.")

        existing = self.neon.query("SELECT id FROM users WHERE LOWER(email) = ?", (clean_email,))
        if existing:
            raise HTTPException(status_code=409, detail="Email is already registered.")

        user_id = f"usr_{uuid.uuid4().hex[:12]}"
        pwd_hash, salt = hash_password(password)
        now = time.time()
        self.neon.query(
            """
            INSERT INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
            VALUES (?, ?, ?, ?, ?, ?, 'CUSTOMER', 'ACTIVE', ?)
            """,
            (user_id, clean_email, pwd_hash, salt, full_name.strip(), phone.strip(), now),
        )
        token = create_jwt_token({"sub": user_id, "email": clean_email, "role": "CUSTOMER"})
        return {
            "status": "SUCCESS",
            "token": token,
            "user_id": user_id,
            "email": clean_email,
            "full_name": full_name.strip(),
            "role": "CUSTOMER",
        }

    def login_customer(self, email: str, password: str) -> Dict[str, Any]:
        if normalize_environment(settings.ENVIRONMENT) == "demo":
            raise HTTPException(status_code=403, detail="Demo Mode: Login is disabled.")
        clean_email = (email or "").strip().lower()
        rows = self.neon.query(
            "SELECT id, email, password_hash, salt, full_name, role, status FROM users WHERE LOWER(email) = ?",
            (clean_email,),
        )
        if not rows:
            raise HTTPException(status_code=401, detail="Invalid email or password.")
        user = rows[0]
        if not verify_password(password, user["password_hash"], user["salt"]):
            raise HTTPException(status_code=401, detail="Invalid email or password.")
        if user.get("status") != "ACTIVE":
            raise HTTPException(status_code=403, detail="Account is not active.")
        token = create_jwt_token({"sub": user["id"], "email": user["email"], "role": user["role"]})
        return {
            "status": "SUCCESS",
            "token": token,
            "user_id": user["id"],
            "email": user["email"],
            "full_name": user["full_name"],
            "role": user["role"],
        }

    def initiate_direct_upi(self, booking_id: str, authorization: Optional[str]) -> Dict[str, Any]:
        if not authorization or not authorization.startswith("Bearer "):
            raise HTTPException(status_code=401, detail="Bearer token required.")
        claims = decode_jwt_token(authorization.split(" ", 1)[1])
        if not claims:
            raise HTTPException(status_code=401, detail="Invalid or expired token.")
        user_id = claims.get("sub")

        rows = self.neon.query("SELECT * FROM bookings WHERE id = ?", (booking_id,))
        if not rows:
            raise HTTPException(status_code=404, detail="Booking not found.")
        booking = rows[0]
        if booking["user_id"] != user_id and claims.get("role") not in ("ADMIN", "SUPERADMIN"):
            raise HTTPException(status_code=403, detail="Forbidden: Cannot access another user's booking.")
        if booking["status"] in ("PAID", "CONFIRMED"):
            raise HTTPException(status_code=409, detail="Booking is already paid.")

        amount_inr = int(booking["amount_paid_inr"])
        txn_id = f"UPI-{uuid.uuid4().hex[:8].upper()}"
        ref_no = booking.get("reference_number") or txn_id
        now = time.time()

        self.neon.query(
            "UPDATE bookings SET status = 'AWAITING_UPI_VERIFICATION', payment_mode = 'DIRECT_UPI' WHERE id = ?",
            (booking_id,),
        )
        self.neon.query(
            """
            INSERT INTO direct_upi_transactions (
                id, booking_id, user_id, customer_name, upi_id, payee_name,
                amount_inr, reference_number, status, initiated_by, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'AWAITING_UPI_VERIFICATION', ?, ?)
            """,
            (
                txn_id,
                booking_id,
                user_id,
                booking.get("guest_name", "Traveler"),
                settings.DIRECT_UPI_VPA,
                settings.DIRECT_UPI_PAYEE_NAME,
                amount_inr,
                ref_no,
                user_id,
                now,
            ),
        )
        return {
            "status": "AWAITING_UPI_VERIFICATION",
            "transaction_id": txn_id,
            "booking_id": booking_id,
            "amount_inr": amount_inr,
            "upi_id": settings.DIRECT_UPI_VPA,
        }

    def reconcile_direct_upi(
        self,
        transaction_id: str,
        utr_number: str,
        credited_amount_inr: int,
        merchant_upi_id: str,
        x_bank_signature: Optional[str],
        authorization: Optional[str],
    ) -> Dict[str, Any]:
        if not authorization or not authorization.startswith("Bearer "):
            raise HTTPException(status_code=401, detail="Admin Bearer token required.")
        claims = decode_jwt_token(authorization.split(" ", 1)[1])
        if not claims:
            raise HTTPException(status_code=401, detail="Invalid or expired token.")
        if claims.get("role") not in ("ADMIN", "SUPERADMIN"):
            raise HTTPException(status_code=403, detail="Admin role required for payment reconciliation.")

        secret = (settings.BANK_RECONCILIATION_SECRET or os.getenv("BANK_RECONCILIATION_SECRET", "")).strip()
        if not secret:
            raise HTTPException(
                status_code=503,
                detail="BLOCKED: BANK_RECONCILIATION_SECRET is not configured.",
            )

        canonical = f"{transaction_id}|{utr_number}|{credited_amount_inr}|{merchant_upi_id.strip().lower()}"
        expected_sig = hmac.new(secret.encode("utf-8"), canonical.encode("utf-8"), hashlib.sha256).hexdigest()
        if not x_bank_signature or not hmac.compare_digest(x_bank_signature.strip().lower(), expected_sig.lower()):
            raise HTTPException(status_code=401, detail="Invalid X-Bank-Signature HMAC.")

        # Check UTR replay
        dup_utr = self.neon.query(
            "SELECT id FROM direct_upi_transactions WHERE utr_number = ? AND id != ?",
            (utr_number, transaction_id),
        )
        if dup_utr:
            raise HTTPException(status_code=409, detail="UTR number has already been used.")

        txns = self.neon.query("SELECT * FROM direct_upi_transactions WHERE id = ?", (transaction_id,))
        if not txns:
            raise HTTPException(status_code=404, detail="Transaction not found.")
        txn = txns[0]
        if int(txn["amount_inr"]) != int(credited_amount_inr):
            raise HTTPException(status_code=400, detail="Credited amount does not match transaction amount.")

        now = time.time()
        self.neon.query(
            "UPDATE direct_upi_transactions SET status = 'VERIFIED', utr_number = ?, verified_at = ? WHERE id = ?",
            (utr_number, now, transaction_id),
        )
        self.neon.query(
            "UPDATE bookings SET status = 'PAID' WHERE id = ?",
            (txn["booking_id"],),
        )
        return {
            "status": "VERIFIED",
            "transaction_id": transaction_id,
            "booking_id": txn["booking_id"],
            "booking_status": "PAID",
        }
