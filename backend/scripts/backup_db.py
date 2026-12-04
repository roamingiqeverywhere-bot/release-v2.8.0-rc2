#!/usr/bin/env python3
"""
RoamingIQ 2.1 — Pre-Migration Database Backup Utility (PostgreSQL & SQLite)
- Supports Neon PostgreSQL (`DATABASE_URL=postgresql://...`) via `pg_dump` or
  pure-Python logical JSON snapshot (`app.core.db`).
- Supports SQLite (`DATABASE_PATH`) via `VACUUM INTO` or file copy.
- Strictly masks all connection strings, passwords, and credentials in output.
"""

import json
import os
import shutil
import sqlite3
import subprocess
import sys
import time
from pathlib import Path

# Add backend and repo root to sys.path
SCRIPT_DIR = Path(__file__).resolve().parent
BACKEND_DIR = SCRIPT_DIR.parent
REPO_ROOT = BACKEND_DIR.parent
if str(REPO_ROOT) not in sys.path:
    sys.path.insert(0, str(REPO_ROOT))
if str(BACKEND_DIR) not in sys.path:
    sys.path.insert(0, str(BACKEND_DIR))

from app.core import db

DB_PATH = os.getenv("DATABASE_PATH", "./data/roamingiq_research.db")
BACKUP_DIR = os.getenv("BACKUP_DIR", "./backups/daily")
RETENTION_COUNT = 7

import hashlib

CORE_TABLES = [
    "users",
    "operators",
    "packages",
    "package_departures",
    "activities",
    "stays",
    "bookings",
    "invoices",
    "direct_upi_transactions",
    "financial_ledger",
    "trip_requests",
    "saved_itineraries",
    "saved_items",
    "trip_expenses",
    "trip_expense_splits",
    "membership_plans",
    "membership_entitlements",
    "membership_audit_logs",
    "trip_credit_wallets",
    "user_subscriptions",
    "user_unlocks",
    "community_posts",
    "post_likes",
    "post_comments",
    "content_reports",
    "user_conversations",
    "chat_messages",
    "support_threads",
    "support_messages",
    "group_trips",
    "group_trip_members",
    "group_trip_messages",
    "notifications",
    "fcm_tokens",
    "media_assets",
    "knowledge_documents",
    "knowledge_chunks",
    "ai_retrieval_logs",
    "canonical_cities",
    "private_bus_routes",
    "private_bus_schedules",
    "platform_settings",
    "security_audit_logs",
]


def compute_sha256(file_path: Path) -> str:
    h = hashlib.sha256()
    with open(file_path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def write_checksum_manifest(backup_file: Path) -> str:
    digest = compute_sha256(backup_file)
    checksum_file = backup_file.with_suffix(backup_file.suffix + ".sha256")
    checksum_file.write_text(f"{digest}  {backup_file.name}\n", encoding="utf-8")
    return digest


def backup_postgres(db_url: str, backup_dir: Path, timestamp: str) -> bool:
    """Backs up Neon PostgreSQL before any approved migration without exposing credentials."""
    print("Target database engine: PostgreSQL (credentials masked).")
    pg_dump_bin = shutil.which("pg_dump")
    if pg_dump_bin:
        dump_file = backup_dir / f"neondb_backup_{timestamp}.dump"
        print(f"Running pg_dump logical backup to {dump_file}...")
        try:
            proc = subprocess.run(
                [
                    pg_dump_bin,
                    db_url,
                    "--format=custom",
                    "--no-owner",
                    "--no-acl",
                    f"--file={dump_file}",
                ],
                capture_output=True,
                text=True,
                check=False,
                timeout=120,
            )
            if proc.returncode == 0 and dump_file.exists() and dump_file.stat().st_size > 0:
                digest = write_checksum_manifest(dump_file)
                print(f"PostgreSQL pg_dump backup succeeded: {dump_file} ({dump_file.stat().st_size} bytes, sha256={digest[:16]}...)")
                return True
            print("Notice: pg_dump returned non-zero status; falling back to Python logical snapshot.")
        except Exception:
            print("Notice: pg_dump execution unavailable; falling back to Python logical snapshot.")

    # Pure-Python logical snapshot via app.core.db
    snapshot_file = backup_dir / f"neondb_logical_backup_{timestamp}.json"
    print(f"Creating pure-Python logical snapshot at {snapshot_file}...")
    try:
        snapshot = {
            "timestamp": timestamp,
            "engine": "postgresql",
            "tables": {},
            "row_counts": {},
        }
        with db.connect() as conn:
            for tbl in CORE_TABLES:
                try:
                    rows = conn.execute(f"SELECT * FROM {tbl}").fetchall()
                    serialized = [dict(r) for r in rows]
                    snapshot["tables"][tbl] = serialized
                    snapshot["row_counts"][tbl] = len(serialized)
                except Exception:
                    snapshot["row_counts"][tbl] = 0
                    snapshot["tables"][tbl] = []

        snapshot_file.write_text(json.dumps(snapshot, default=str, indent=2), encoding="utf-8")
        os.chmod(snapshot_file, 0o600)
        digest = write_checksum_manifest(snapshot_file)
        print(f"PostgreSQL logical snapshot succeeded: {snapshot_file} (sha256={digest[:16]}...)")
        print(f"Preserved table row counts: {snapshot['row_counts']}")
        return True
    except Exception as exc:
        print(f"PostgreSQL backup failed (host/credentials masked): {type(exc).__name__}", file=sys.stderr)
        return False


def backup_sqlite(db_path: str, backup_dir: Path, timestamp: str) -> bool:
    """Backs up local SQLite database using VACUUM INTO or file copy."""
    print(f"Starting SQLite database backup for {db_path}...")
    backup_path = backup_dir / f"roamingiq_backup_{timestamp}.db"
    try:
        if Path(db_path).exists():
            source_conn = sqlite3.connect(db_path)
            source_conn.execute("PRAGMA journal_mode=WAL")
            source_conn.execute(f"VACUUM INTO '{backup_path}'")
            source_conn.close()
            print(f"SQLite backup successful: {backup_path}")
            clean_old_backups(backup_dir)
            return True
        else:
            print(f"Error: Source SQLite database {db_path} not found.", file=sys.stderr)
            return False
    except Exception:
        try:
            shutil.copy2(db_path, backup_path)
            print(f"Manual file copy successful: {backup_path}")
            clean_old_backups(backup_dir)
            return True
        except Exception as e2:
            print(f"SQLite backup failed: {e2}", file=sys.stderr)
            return False


def clean_old_backups(backup_dir: Path = Path(BACKUP_DIR)):
    backups = sorted(
        list(backup_dir.glob("roamingiq_backup_*.db"))
        + list(backup_dir.glob("neondb_backup_*.dump"))
        + list(backup_dir.glob("neondb_logical_backup_*.json")),
        key=os.path.getmtime,
        reverse=True,
    )
    if len(backups) > RETENTION_COUNT:
        for old_backup in backups[RETENTION_COUNT:]:
            old_backup.unlink(missing_ok=True)


def backup() -> bool:
    backup_dir = Path(BACKUP_DIR)
    backup_dir.mkdir(parents=True, exist_ok=True)
    timestamp = time.strftime("%Y%m%d_%H%M%S")

    configured_url = db._resolve_configured_db_url()
    if configured_url and db._is_postgres_url(configured_url):
        ok = backup_postgres(configured_url, backup_dir, timestamp)
        if ok:
            clean_old_backups(backup_dir)
        return ok

    return backup_sqlite(DB_PATH, backup_dir, timestamp)


def restore(backup_file, target_path="./data/roamingiq_restored_test.db") -> bool:
    try:
        shutil.copy2(backup_file, target_path)
        conn = sqlite3.connect(target_path)
        conn.execute("SELECT name FROM sqlite_master WHERE type='table'")
        conn.close()
        print(f"Restoration test successful: {target_path}")
        return True
    except Exception as exc:
        print(f"Restoration failed: {exc}", file=sys.stderr)
        return False


if __name__ == "__main__":
    ok = backup()
    if not ok:
        sys.exit(1)
    sqlite_backups = sorted(
        [f for f in Path(BACKUP_DIR).glob("roamingiq_backup_*.db")],
        key=os.path.getmtime,
        reverse=True,
    )
    if sqlite_backups:
        restore(sqlite_backups[0])
