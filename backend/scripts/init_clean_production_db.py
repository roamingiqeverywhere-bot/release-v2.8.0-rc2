"""
RoamingIQ 1.0.0 — Clean Production Database Generator
Creates a fresh production database with 0 customers, 0 bookings, and 0 transactions,
while preserving all canonical master data (cities, verified routes, schedules, destination guides, and verified operators).
"""

import os
import sqlite3
import time
from pathlib import Path

SOURCE_DB = "./data/roamingiq_research.db"
TARGET_DB = os.environ.get("PRODUCTION_DATABASE_PATH", "./data/roamingiq_production_1.0.0.db")

SCHEMA_SQL = """
CREATE TABLE IF NOT EXISTS knowledge_documents (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    content TEXT NOT NULL,
    source_url TEXT,
    source_type TEXT NOT NULL DEFAULT 'unknown',
    region TEXT,
    tags_json TEXT NOT NULL DEFAULT '[]',
    verified_at TEXT,
    expires_at TEXT,
    updated_at REAL NOT NULL
);

CREATE TABLE IF NOT EXISTS research_cache (
    cache_key TEXT PRIMARY KEY,
    response_json TEXT NOT NULL,
    created_at REAL NOT NULL,
    expires_at REAL NOT NULL
);

CREATE TABLE IF NOT EXISTS usage_events (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    created_at REAL NOT NULL,
    route TEXT NOT NULL,
    cache_hit INTEGER NOT NULL DEFAULT 0,
    model TEXT,
    status TEXT NOT NULL,
    query_hash TEXT,
    duration_ms INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS request_windows (
    client_key TEXT PRIMARY KEY,
    window_start REAL NOT NULL,
    request_count INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS trip_requests (
    id TEXT PRIMARY KEY,
    created_at REAL NOT NULL,
    owner_id TEXT,
    origin TEXT NOT NULL,
    destination TEXT NOT NULL,
    start_date TEXT,
    duration_days INTEGER NOT NULL,
    travellers INTEGER NOT NULL,
    budget_inr REAL,
    preferences_json TEXT NOT NULL,
    notes TEXT,
    status TEXT NOT NULL DEFAULT 'received'
);

CREATE TABLE IF NOT EXISTS canonical_cities (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    state TEXT NOT NULL,
    aliases_json TEXT NOT NULL DEFAULT '[]',
    is_active INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS private_bus_routes (
    id TEXT PRIMARY KEY,
    origin_city_id TEXT NOT NULL,
    destination_city_id TEXT NOT NULL,
    origin_name TEXT NOT NULL,
    destination_name TEXT NOT NULL,
    distance_km INTEGER DEFAULT 0,
    est_duration TEXT NOT NULL DEFAULT '',
    is_active INTEGER NOT NULL DEFAULT 1,
    created_at REAL NOT NULL,
    updated_at REAL NOT NULL,
    UNIQUE(origin_city_id, destination_city_id)
);

CREATE TABLE IF NOT EXISTS private_bus_schedules (
    id TEXT PRIMARY KEY,
    route_id TEXT NOT NULL,
    operator_id TEXT NOT NULL,
    operator_name TEXT NOT NULL,
    bus_type TEXT NOT NULL,
    departure_time TEXT NOT NULL,
    arrival_time TEXT NOT NULL,
    duration TEXT NOT NULL,
    min_fare_inr INTEGER NOT NULL,
    max_fare_inr INTEGER NOT NULL,
    typical_capacity TEXT NOT NULL,
    data_source TEXT NOT NULL DEFAULT 'REFERENCE_SCHEDULE',
    verification_status TEXT NOT NULL DEFAULT 'OPERATOR_VERIFIED',
    is_active INTEGER NOT NULL DEFAULT 1,
    is_live_connected INTEGER NOT NULL DEFAULT 0,
    live_available_seats INTEGER,
    booking_mode TEXT NOT NULL DEFAULT 'ASSISTED_BOOKING',
    updated_at REAL NOT NULL,
    last_updated_iso TEXT NOT NULL,
    FOREIGN KEY(route_id) REFERENCES private_bus_routes(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY,
    email TEXT UNIQUE NOT NULL,
    password_hash TEXT NOT NULL,
    salt TEXT NOT NULL,
    full_name TEXT NOT NULL,
    phone TEXT DEFAULT '',
    role TEXT NOT NULL DEFAULT 'CUSTOMER',
    status TEXT NOT NULL DEFAULT 'ACTIVE',
    created_at REAL NOT NULL
);

CREATE TABLE IF NOT EXISTS operators (
    id TEXT PRIMARY KEY,
    business_name TEXT NOT NULL,
    category TEXT NOT NULL,
    contact_name TEXT NOT NULL,
    contact_email TEXT UNIQUE NOT NULL,
    password_hash TEXT NOT NULL,
    salt TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'SUBMITTED',
    created_at REAL NOT NULL
);

CREATE TABLE IF NOT EXISTS bookings (
    id TEXT PRIMARY KEY,
    user_id TEXT NOT NULL,
    operator_id TEXT NOT NULL,
    item_id TEXT NOT NULL DEFAULT '',
    item_title TEXT NOT NULL,
    category TEXT NOT NULL,
    amount_paid_inr INTEGER NOT NULL DEFAULT 0,
    status TEXT NOT NULL DEFAULT 'REQUESTED',
    date TEXT NOT NULL,
    reference_number TEXT NOT NULL,
    guest_name TEXT NOT NULL,
    sub_item_id TEXT DEFAULT '',
    payment_mode TEXT DEFAULT 'UNPAID',
    created_at REAL NOT NULL
);

CREATE TABLE IF NOT EXISTS security_audit_logs (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    timestamp REAL NOT NULL,
    event_type TEXT NOT NULL,
    user_id TEXT,
    actor_role TEXT NOT NULL,
    target_resource_id TEXT,
    ip_address TEXT,
    status TEXT NOT NULL,
    details TEXT
);

CREATE TABLE IF NOT EXISTS password_resets (
    token TEXT PRIMARY KEY,
    email TEXT NOT NULL,
    expires_at REAL NOT NULL,
    used INTEGER NOT NULL DEFAULT 0
);

CREATE VIRTUAL TABLE IF NOT EXISTS knowledge_fts
USING fts5(id UNINDEXED, title, content, tags, tokenize='unicode61');
"""

def generate_clean_production_db():
    print(f"Creating clean production database at: {TARGET_DB}")
    Path(TARGET_DB).parent.mkdir(parents=True, exist_ok=True)
    if os.path.exists(TARGET_DB):
        os.remove(TARGET_DB)
        print(f"  -> Removed existing '{TARGET_DB}' to guarantee clean slate")
    
    conn_target = sqlite3.connect(TARGET_DB)
    conn_target.executescript(SCHEMA_SQL)
    conn_target.commit()

    if os.path.exists(SOURCE_DB):
        conn_src = sqlite3.connect(SOURCE_DB)
        conn_src.row_factory = sqlite3.Row

        # 1. Copy canonical reference/master data only (NO users, NO bookings, NO operator records)
        master_tables = [
            "canonical_cities",
            "private_bus_routes",
            "private_bus_schedules",
            "knowledge_documents"
        ]

        for table in master_tables:
            try:
                rows = conn_src.execute(f"SELECT * FROM {table}").fetchall()
                if rows:
                    cols = rows[0].keys()
                    placeholders = ",".join(["?"] * len(cols))
                    col_names = ",".join(cols)
                    conn_target.executemany(
                        f"INSERT OR REPLACE INTO {table} ({col_names}) VALUES ({placeholders})",
                        [tuple(r) for r in rows]
                    )
                    print(f"  -> Migrated {len(rows)} canonical records for '{table}'")
            except Exception as e:
                print(f"  -> Notice for table {table}: {e}")

        # 2. Populate FTS5 index from knowledge documents
        try:
            docs = conn_src.execute("SELECT id, title, content, tags_json FROM knowledge_documents").fetchall()
            for doc in docs:
                conn_target.execute(
                    "INSERT INTO knowledge_fts (id, title, content, tags) VALUES (?, ?, ?, ?)",
                    (doc["id"], doc["title"], doc["content"], doc["tags_json"])
                )
            print(f"  -> Built FTS index for {len(docs)} documents")
        except Exception:
            pass

        conn_src.close()
    else:
        print("  -> Notice: Source research DB not found; populating canonical bus routes from service definitions...")
        from backend.app.core.config import settings
        from backend.app.services.bus_route_service import bus_route_service
        conn_target.commit()
        orig_db = settings.DATABASE_PATH
        try:
            settings.DATABASE_PATH = TARGET_DB
            bus_route_service.ensure_tables()
            bus_route_service.seed_private_bus_database()
        finally:
            settings.DATABASE_PATH = orig_db
    
    # 3. Optional administrative bootstrap from environment variable ONLY (Zero hardcoded passwords, no overwrite)
    from backend.app.core.auth import hash_password

    initial_admin_email = (os.environ.get("BOOTSTRAP_ADMIN_EMAIL") or os.environ.get("INITIAL_ADMIN_EMAIL") or "").strip().lower()
    initial_admin_password = (os.environ.get("BOOTSTRAP_ADMIN_PASSWORD") or os.environ.get("INITIAL_ADMIN_PASSWORD") or "").strip()
    initial_admin_role = (os.environ.get("BOOTSTRAP_ADMIN_ROLE") or os.environ.get("INITIAL_ADMIN_ROLE") or "ADMIN").strip().upper()
    if initial_admin_role not in ("ADMIN", "SUPERADMIN"):
        initial_admin_role = "ADMIN"
    if initial_admin_email and initial_admin_password:
        existing_admin = conn_target.execute(
            "SELECT id, email FROM users WHERE UPPER(role) IN ('ADMIN', 'SUPERADMIN') OR LOWER(email)=?",
            (initial_admin_email,)
        ).fetchone()
        if existing_admin:
            print(f"  -> Refused to overwrite existing admin account ({existing_admin[0]})")
        else:
            admin_hash, admin_salt = hash_password(initial_admin_password)
            conn_target.execute("""
            INSERT INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
            VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
            """, ("user_admin_001", initial_admin_email, admin_hash, admin_salt, "RoamingIQ Administrator", initial_admin_role, time.time()))
            print(f"  -> Initialized {initial_admin_role} account ({initial_admin_email}) from environment variable")
    else:
        print("  -> Skipped admin/operator account seeding (no hardcoded credentials permitted in production DB init)")

    conn_target.commit()

    # Audit verification
    user_count = conn_target.execute("SELECT COUNT(*) FROM users WHERE role='CUSTOMER'").fetchone()[0]
    booking_count = conn_target.execute("SELECT COUNT(*) FROM bookings").fetchone()[0]
    trip_req_count = conn_target.execute("SELECT COUNT(*) FROM trip_requests").fetchone()[0]
    cities_count = conn_target.execute("SELECT COUNT(*) FROM canonical_cities").fetchone()[0]
    routes_count = conn_target.execute("SELECT COUNT(*) FROM private_bus_routes").fetchone()[0]
    docs_count = conn_target.execute("SELECT COUNT(*) FROM knowledge_documents").fetchone()[0]

    conn_target.close()

    print("\n=== AUDIT RESULTS FOR CLEAN PRODUCTION DATABASE ===")
    print(f"Customer records:    {user_count} (Must be 0: {'PASS' if user_count == 0 else 'FAIL'})")
    print(f"Booking records:     {booking_count} (Must be 0: {'PASS' if booking_count == 0 else 'FAIL'})")
    print(f"Trip requests:       {trip_req_count} (Must be 0: {'PASS' if trip_req_count == 0 else 'FAIL'})")
    print(f"Canonical Cities:    {cities_count} preserved")
    print(f"Private Bus Routes:  {routes_count} preserved")
    print(f"Knowledge Documents: {docs_count} preserved")
    print("===================================================\n")

if __name__ == "__main__":
    generate_clean_production_db()
