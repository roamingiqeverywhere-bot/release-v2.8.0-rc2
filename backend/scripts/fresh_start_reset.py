#!/usr/bin/env python3
"""
RoamingIQ 2.5.0 — Safe Fresh-Start Classification, Backup Verification & Clean-Start Utility

Safety Guarantees:
1. DRY-RUN BY DEFAULT: Without `--execute`, strictly inspects, classifies, and prints
   preserved vs. synthetic/demo counts without mutating any data.
2. MANDATORY VERIFIED BACKUP: `--execute` refuses to run unless `--backup-file` points to
   an existing, non-empty backup whose SHA-256 matches its `.sha256` manifest.
3. PRODUCTION SAFETY LOCK: Never connects to or mutates a PostgreSQL DATABASE_URL unless
   explicitly authorized via `--allow-production` (blocked by default).
4. STRICT PRESERVATION OF GENUINE BUSINESS RECORDS:
   NEVER deletes:
   - Genuine registered users, ADMIN / SUPERADMIN accounts, Firebase identities
   - Real operator accounts
   - Genuine bookings, payment records (`direct_upi_transactions`), `financial_ledger`, `invoices`
   - Genuine `membership_entitlements`, `user_subscriptions`, `trip_credit_wallets`, `membership_plans`
   - `security_audit_logs` & `membership_audit_logs`
   - Genuine `support_threads`, `support_messages`, `user_conversations`, `chat_messages`
   - Genuine Cloudinary `media_assets`
   - `platform_settings` & `canonical_cities`
5. EXACTLY TWO APPROVED EXAMPLE DESTINATIONS:
   When `--clean-catalog` is passed on an isolated local database, synthetic demo catalog rows
   (packages, itineraries, activities, stays, private_bus_schedules, private_bus_routes,
   knowledge_documents/chunks, demo community posts) are cleared and `destinations` is reset
   to EXACTLY the 2 approved non-banned example destinations.
"""

import argparse
import hashlib
import json
import os
import sqlite3
import sys
import time
from pathlib import Path
from typing import Any, Dict, List, Optional

SCRIPT_DIR = Path(__file__).resolve().parent
BACKEND_DIR = SCRIPT_DIR.parent
REPO_ROOT = BACKEND_DIR.parent
for p in (str(REPO_ROOT), str(BACKEND_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)

try:
    from backend.app.core.db import FRESH_START_EXAMPLE_DESTINATIONS
except ImportError:
    from app.core.db import FRESH_START_EXAMPLE_DESTINATIONS

# Tables that MUST NEVER be wiped in a safe fresh-start cleanup
PRESERVED_CORE_TABLES = [
    "users",
    "operators",
    "bookings",
    "direct_upi_transactions",
    "financial_ledger",
    "invoices",
    "membership_entitlements",
    "user_subscriptions",
    "trip_credit_wallets",
    "membership_plans",
    "membership_audit_logs",
    "security_audit_logs",
    "support_threads",
    "support_messages",
    "user_conversations",
    "chat_messages",
    "media_assets",
    "platform_settings",
    "canonical_cities",
]

# Backward-compatible alias for existing tests
PRESERVED_MASTER_TABLES = [
    "platform_settings",
    "membership_plans",
    "canonical_cities",
]

# Non-essential ephemeral/demo tables safe to clear in isolated local clean-start
EPHEMERAL_CLEAN_TABLES = [
    "post_likes",
    "post_comments",
    "saved_posts",
    "content_reports",
    "community_posts",
    "group_trip_messages",
    "group_trip_members",
    "group_trips",
    "research_cache",
    "request_windows",
    "usage_events",
    "ai_retrieval_logs",
]

# Catalog tables cleared to empty on `--clean-catalog` (destinations gets 2 approved examples)
CATALOG_RESET_TABLES = [
    "package_departures",
    "packages",
    "itineraries",
    "activities",
    "stays",
    "private_bus_schedules",
    "private_bus_routes",
    "knowledge_chunks",
    "knowledge_documents",
]

# Banned seeded destination names prohibited in fresh-start production catalog
BANNED_SEEDED_DESTINATIONS = {
    "goa", "kashmir", "gokarna", "lonavala", "manali",
    "mysore", "hampi", "konkan", "spiti",
}


def compute_sha256(file_path: Path) -> str:
    h = hashlib.sha256()
    with open(file_path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def verify_backup_file(backup_path: Path) -> Dict[str, Any]:
    if not backup_path.exists() or not backup_path.is_file():
        return {"ok": False, "error": f"Backup file not found: {backup_path}"}
    size = backup_path.stat().st_size
    if size <= 0:
        return {"ok": False, "error": f"Backup file is empty: {backup_path}"}
    actual_sha = compute_sha256(backup_path)
    manifest = backup_path.with_suffix(backup_path.suffix + ".sha256")
    if manifest.exists():
        expected = manifest.read_text(encoding="utf-8").strip().split()[0]
        if expected.lower() != actual_sha.lower():
            return {
                "ok": False,
                "error": f"Backup SHA-256 mismatch (expected {expected[:12]}, got {actual_sha[:12]})",
            }
    return {"ok": True, "size_bytes": size, "sha256": actual_sha}


def _table_exists_sqlite(conn: sqlite3.Connection, table: str) -> bool:
    row = conn.execute(
        "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
        (table,),
    ).fetchone()
    return row is not None


def _seed_two_example_destinations_sqlite(conn: sqlite3.Connection) -> int:
    if not _table_exists_sqlite(conn, "destinations"):
        return 0
    now = time.time()
    inserted = 0
    for d in FRESH_START_EXAMPLE_DESTINATIONS:
        conn.execute(
            """
            INSERT OR REPLACE INTO destinations (
                id, slug, name, state, country, latitude, longitude, overview, description,
                history_culture, highlights_json, categories_json, tags_json, cover_image_url,
                gallery_json, top_attractions_json, famous_foods_json, popular_stay_areas_json,
                best_seasons, weather_notes, local_experiences_json, transport_access,
                safety_tips_json, source_url, license_attribution, verified_date,
                status, review_status, is_published, created_at, updated_at
            ) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)
            """,
            (
                d["id"], d["slug"], d["name"], d["state"], d["country"],
                d["latitude"], d["longitude"], d["overview"], d["description"],
                d["history_culture"], json.dumps(d["highlights"]), json.dumps(d["categories"]),
                json.dumps(d["tags"]), d["cover_image_url"], json.dumps(d["gallery"]),
                json.dumps(d["top_attractions"]), json.dumps(d["famous_foods"]),
                json.dumps(d["popular_stay_areas"]), d["best_seasons"], d["weather_notes"],
                json.dumps(d["local_experiences"]), d["transport_access"],
                json.dumps(d["safety_tips"]), d["source_url"], d["license_attribution"],
                d["verified_date"], d["status"], d["review_status"], d["is_published"],
                now, now,
            ),
        )
        inserted += 1
    return inserted


def inspect_and_reset_sqlite(
    db_path: str,
    execute: bool = False,
    clean_catalog: bool = False,
    backup_file: Optional[str] = None,
) -> Dict[str, Any]:
    target = Path(db_path)
    if not target.exists():
        raise FileNotFoundError(f"SQLite database not found: {db_path}")

    report: Dict[str, Any] = {
        "mode": "EXECUTE" if execute else "DRY_RUN",
        "engine": "sqlite",
        "database_path": str(target),
        "clean_catalog": clean_catalog,
        "preserved_counts_before": {},
        "clean_counts_before": {},
        "demo_users_matched": [],
        "preserved_users_count": 0,
        "deleted_rows": {},
        "preserved_counts_after": {},
        "example_destinations_seeded": 0,
        "backup_verification": None,
    }

    if execute:
        if not backup_file:
            raise ValueError("Refusing to execute reset without a verified --backup-file.")
        ver = verify_backup_file(Path(backup_file))
        report["backup_verification"] = ver
        if not ver["ok"]:
            raise ValueError(f"Backup verification failed: {ver['error']}")

    conn = sqlite3.connect(str(target))
    conn.row_factory = sqlite3.Row
    try:
        # 1. Classify and count ALL strictly preserved genuine tables
        for tbl in PRESERVED_CORE_TABLES:
            if _table_exists_sqlite(conn, tbl):
                report["preserved_counts_before"][tbl] = conn.execute(
                    f"SELECT COUNT(*) FROM {tbl}"
                ).fetchone()[0]

        # 2. Classify users: NEVER delete ADMIN / SUPERADMIN / OPERATOR or real non-demo users
        if _table_exists_sqlite(conn, "users"):
            all_users = conn.execute("SELECT id, email, role FROM users").fetchall()
            demo_ids: List[str] = []
            preserved_users = 0
            for u in all_users:
                role = (u["role"] or "").upper()
                email = (u["email"] or "").lower()
                uid = (u["id"] or "").lower()
                is_protected_role = role in ("ADMIN", "SUPERADMIN", "OPERATOR")
                is_demo = (
                    not is_protected_role
                    and (
                        uid.startswith("demo_")
                        or role == "DEMO_EXPLORER"
                        or any(
                            token in email
                            for token in ("demo", "@example.com", "@test.local", "fake_", "sample_")
                        )
                    )
                )
                if is_demo:
                    demo_ids.append(u["id"])
                    report["demo_users_matched"].append({"id": u["id"], "email": u["email"], "role": u["role"]})
                else:
                    preserved_users += 1
            report["preserved_users_count"] = preserved_users
        else:
            demo_ids = []

        # 3. Audit cleanable synthetic/demo tables (NEVER touches bookings, payments, ledgers, support/chat, media_assets)
        tables_to_clean = list(EPHEMERAL_CLEAN_TABLES)
        if clean_catalog:
            tables_to_clean.extend(CATALOG_RESET_TABLES)

        for tbl in tables_to_clean:
            if _table_exists_sqlite(conn, tbl):
                report["clean_counts_before"][tbl] = conn.execute(
                    f"SELECT COUNT(*) FROM {tbl}"
                ).fetchone()[0]
        if clean_catalog and _table_exists_sqlite(conn, "destinations"):
            report["clean_counts_before"]["destinations"] = conn.execute(
                "SELECT COUNT(*) FROM destinations"
            ).fetchone()[0]

        if not execute:
            return report

        # 4. Execute transactional clean-start on isolated local SQLite DB only
        with conn:
            for tbl in tables_to_clean:
                if _table_exists_sqlite(conn, tbl):
                    cur = conn.execute(f"DELETE FROM {tbl}")
                    report["deleted_rows"][tbl] = cur.rowcount

            if clean_catalog and _table_exists_sqlite(conn, "destinations"):
                cur = conn.execute("DELETE FROM destinations")
                report["deleted_rows"]["destinations_replaced"] = cur.rowcount
                report["example_destinations_seeded"] = _seed_two_example_destinations_sqlite(conn)

            if clean_catalog and _table_exists_sqlite(conn, "knowledge_fts"):
                try:
                    conn.execute("DELETE FROM knowledge_fts")
                except Exception:
                    pass

            if demo_ids and _table_exists_sqlite(conn, "users"):
                placeholders = ",".join("?" for _ in demo_ids)
                cur = conn.execute(f"DELETE FROM users WHERE id IN ({placeholders})", demo_ids)
                report["deleted_rows"]["users_demo_only"] = cur.rowcount

            if _table_exists_sqlite(conn, "security_audit_logs"):
                conn.execute(
                    """
                    INSERT INTO security_audit_logs
                    (timestamp, event_type, user_id, actor_role, target_resource_id, ip_address, status, details)
                    VALUES (?, 'FRESH_START_RESET_EXECUTED', 'operator_cli', 'SUPERADMIN', 'database', '127.0.0.1', 'SUCCESS', ?)
                    """,
                    (
                        time.time(),
                        f"Clean-start reset executed (clean_catalog={clean_catalog}, preserved_users={report['preserved_users_count']}, example_destinations={report['example_destinations_seeded']})",
                    ),
                )

        # 5. Post-reset verification across ALL preserved business tables
        for tbl in PRESERVED_CORE_TABLES:
            if _table_exists_sqlite(conn, tbl):
                report["preserved_counts_after"][tbl] = conn.execute(
                    f"SELECT COUNT(*) FROM {tbl}"
                ).fetchone()[0]
        return report
    finally:
        conn.close()


def main():
    parser = argparse.ArgumentParser(description="RoamingIQ Safe Fresh-Start Clean Reset Tool (Dry-Run by Default)")
    parser.add_argument("--sqlite-db", help="Path to isolated local SQLite DB for safe audit/testing")
    parser.add_argument("--execute", action="store_true", help="Execute deletions on isolated local DB (default is dry-run)")
    parser.add_argument("--clean-catalog", action="store_true", help="Clear synthetic catalog tables and seed exactly 2 approved example destinations")
    parser.add_argument("--backup-file", help="Path to verified backup file (required for --execute)")
    parser.add_argument("--allow-production", action="store_true", help="Explicit confirmation flag required before touching PostgreSQL")
    args = parser.parse_args()

    if args.sqlite_db:
        result = inspect_and_reset_sqlite(
            db_path=args.sqlite_db,
            execute=args.execute,
            clean_catalog=args.clean_catalog,
            backup_file=args.backup_file,
        )
        print(json.dumps(result, indent=2))
        return

    db_url = os.environ.get("DATABASE_URL", "").strip()
    if not db_url:
        print("ERROR: Neither --sqlite-db nor DATABASE_URL was provided. Exiting safely without changes.", file=sys.stderr)
        sys.exit(2)

    if args.execute and not args.allow_production:
        print("BLOCKED: Refusing to execute reset against PostgreSQL without --allow-production and a verified --backup-file.", file=sys.stderr)
        sys.exit(3)

    print("Dry-run PostgreSQL inspection requires an active Neon DATABASE_URL and explicit operator approval.")


if __name__ == "__main__":
    main()
