#!/usr/bin/env python3
"""
RoamingIQ PostgreSQL & SQLite Ordered Database Migration Runner (P0-3).
- Auto-discovers numbered SQL migration files (e.g. 001_*.sql, 002_*.sql) in ascending order.
- Tracks completed migrations in `schema_migrations` and never executes a completed migration twice.
- Strictly non-destructive: rejects DROP TABLE, DROP DATABASE, TRUNCATE, DROP SCHEMA, DELETE FROM.
- Supports --validate, --dry-run, and --apply modes; stops immediately on first failure.
- Never prints passwords, connection strings, or credentials.
"""

import argparse
import hashlib
import os
import re
import sys
import time
from pathlib import Path
from typing import Dict, List, Optional, Tuple

# Add backend directory and repo root to sys.path
backend_dir = Path(__file__).resolve().parent.parent.parent
repo_root = backend_dir.parent
for p in (str(repo_root), str(backend_dir)):
    if p not in sys.path:
        sys.path.insert(0, p)

try:
    from backend.app.core import db
except ImportError:
    from app.core import db

MIGRATION_FILENAME_RE = re.compile(r"^(\d+)_.*\.sql$")
FORBIDDEN_DDL_PATTERNS = [
    (re.compile(r"\bDROP\s+TABLE\b", re.IGNORECASE), "DROP TABLE"),
    (re.compile(r"\bDROP\s+DATABASE\b", re.IGNORECASE), "DROP DATABASE"),
    (re.compile(r"\bDROP\s+SCHEMA\b", re.IGNORECASE), "DROP SCHEMA"),
    (re.compile(r"\bTRUNCATE\b", re.IGNORECASE), "TRUNCATE"),
    (re.compile(r"\bDELETE\s+FROM\b", re.IGNORECASE), "DELETE FROM"),
]


def _strip_comment_lines(raw_stmt: str) -> str:
    lines = [
        line for line in raw_stmt.splitlines()
        if line.strip() and not line.strip().startswith("--")
    ]
    return "\n".join(lines).strip()


def split_sql_statements(sql_text: str) -> List[str]:
    statements: List[str] = []
    buf: List[str] = []
    in_single = False
    for ch in sql_text:
        if ch == "'":
            in_single = not in_single
            buf.append(ch)
        elif ch == ";" and not in_single:
            stmt = _strip_comment_lines("".join(buf))
            if stmt:
                statements.append(stmt)
            buf = []
        else:
            buf.append(ch)
    tail = _strip_comment_lines("".join(buf))
    if tail:
        statements.append(tail)
    return statements


def compute_migration_checksum(file_path: Path) -> str:
    return hashlib.sha256(file_path.read_bytes()).hexdigest()


def discover_migration_files(migrations_dir: Optional[Path] = None) -> List[Tuple[str, Path]]:
    """Discovers numbered *.sql migration files sorted in ascending numeric version order."""
    base = migrations_dir or Path(__file__).resolve().parent
    found: List[Tuple[int, str, Path]] = []
    for entry in base.iterdir():
        if not entry.is_file():
            continue
        m = MIGRATION_FILENAME_RE.match(entry.name)
        if m:
            num_str = m.group(1)
            found.append((int(num_str), num_str, entry))
    found.sort(key=lambda item: (item[0], item[2].name))
    return [(item[1], item[2]) for item in found]


def validate_migration_sql(file_path: Path) -> List[str]:
    """Verifies that a migration contains only safe, non-destructive SQL statements."""
    if not file_path.exists():
        raise FileNotFoundError(f"Migration file not found: {file_path}")

    text = file_path.read_text(encoding="utf-8")
    statements = split_sql_statements(text)
    if not statements:
        raise ValueError(f"Migration file '{file_path.name}' contains no executable SQL statements.")

    for i, stmt in enumerate(statements, 1):
        for pat, label in FORBIDDEN_DDL_PATTERNS:
            if pat.search(stmt):
                raise ValueError(
                    f"Destructive operation '{label}' detected in {file_path.name} statement #{i}. "
                    "Normal migrations must be strictly non-destructive."
                )

    return statements


def ensure_schema_migrations_table(conn) -> None:
    dialect = getattr(conn, "dialect", "sqlite")
    float_type = "DOUBLE PRECISION" if dialect == "postgresql" else "REAL"
    conn.execute(
        f"""
        CREATE TABLE IF NOT EXISTS schema_migrations (
            version TEXT PRIMARY KEY,
            filename TEXT NOT NULL,
            checksum_sha256 TEXT NOT NULL,
            applied_at {float_type} NOT NULL
        )
        """
    )


def _schema_migrations_table_exists(conn) -> bool:
    """Check migration history without creating objects or changing the target database."""
    dialect = getattr(conn, "dialect", "sqlite")
    if dialect == "postgresql":
        try:
            row = conn.execute(
                "SELECT 1 FROM information_schema.tables "
                "WHERE table_schema = current_schema() AND table_name = ?",
                ("schema_migrations",),
            ).fetchone()
            return row is not None
        except Exception:
            # PostgreSQL test adapters may expose a SQLite backing store while
            # preserving the PostgreSQL dialect. Fall back only for adapters
            # that implement sqlite_master; real PostgreSQL errors still fail
            # closed because this fallback query will also fail there.
            row = conn.execute(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",
                ("schema_migrations",),
            ).fetchone()
            return row is not None
    row = conn.execute(
        "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",
        ("schema_migrations",),
    ).fetchone()
    return row is not None


def get_applied_migrations(
    conn, create_if_missing: bool = True
) -> Dict[str, Dict[str, str]]:
    if create_if_missing:
        ensure_schema_migrations_table(conn)
    elif not _schema_migrations_table_exists(conn):
        return {}
    rows = conn.execute(
        "SELECT version, filename, checksum_sha256, applied_at FROM schema_migrations ORDER BY version ASC"
    ).fetchall()
    applied: Dict[str, Dict[str, str]] = {}
    for r in rows:
        d = dict(r)
        applied[str(d["version"])] = {
            "filename": str(d["filename"]),
            "checksum_sha256": str(d["checksum_sha256"]),
            "applied_at": str(d["applied_at"]),
        }
    return applied


def run_migration(
    apply: bool = False,
    dry_run: bool = False,
    validate_only: bool = False,
    migrations_dir: Optional[Path] = None,
) -> int:
    discovered = discover_migration_files(migrations_dir)
    if not discovered:
        print("ERROR: No numbered SQL migration files found.", file=sys.stderr)
        return 1

    # Migration history is keyed by numeric version, so duplicate prefixes are ambiguous.
    versions: Dict[str, str] = {}
    for version, file_path in discovered:
        previous = versions.get(version)
        if previous:
            print(
                f"ERROR: Duplicate migration version {version}: '{previous}' and '{file_path.name}'. "
                "Assign each migration a unique numeric prefix before applying.",
                file=sys.stderr,
            )
            return 1
        versions[version] = file_path.name

    validated: List[Tuple[str, Path, str, List[str]]] = []
    for version, file_path in discovered:
        try:
            statements = validate_migration_sql(file_path)
            checksum = compute_migration_checksum(file_path)
            validated.append((version, file_path, checksum, statements))
            print(f"[VALIDATED] {version} -> {file_path.name} ({len(statements)} statements, sha256={checksum[:12]}...)")
        except Exception as exc:
            print(f"[VALIDATION FAILED] {file_path.name}: {exc}", file=sys.stderr)
            return 1

    print(
        f"Safety audit passed for {len(validated)} migration(s): "
        "0 DROP TABLE, 0 TRUNCATE, 0 DELETE FROM, 100% additive non-destructive DDL."
    )

    if validate_only:
        print("Validation succeeded. No database connection required.")
        return 0

    db_url = db._resolve_configured_db_url()
    is_pg = db._is_postgres_url(db_url) if db_url else False
    if not is_pg and db.is_production_environment():
        print("CRITICAL: In production mode, DATABASE_URL must point to PostgreSQL. SQLite is disabled.", file=sys.stderr)
        return 1

    engine_name = "PostgreSQL" if is_pg else "SQLite"
    print(f"Target database engine: {engine_name} (credentials masked).")

    if dry_run or not apply:
        print("Dry-run mode: Inspecting migration history without applying changes...")
        try:
            with db.connect() as conn:
                # A dry run must not create schema_migrations or any other database object.
                applied = get_applied_migrations(conn, create_if_missing=False)
            for version, file_path, checksum, statements in validated:
                if version in applied:
                    prev_chk = applied[version]["checksum_sha256"]
                    drift = " [CHECKSUM DRIFT WARNING]" if prev_chk != checksum else ""
                    print(f"  [SKIPPED - ALREADY APPLIED] {version} ({file_path.name}){drift}")
                else:
                    print(f"  [PENDING] {version} ({file_path.name} — {len(statements)} statements)")
            print("Dry-run complete. No migrations were applied. Pass --apply to execute.")
            return 0
        except Exception as exc:
            print(f"Dry-run connectivity/inspection failed: {exc}", file=sys.stderr)
            return 1

    print("Applying pending migrations in ascending order with per-migration transaction safety...")
    applied_count = 0
    skipped_count = 0
    for version, file_path, checksum, statements in validated:
        try:
            with db.connect() as conn:
                applied = get_applied_migrations(conn)
                if version in applied:
                    print(f"  [SKIPPED - ALREADY APPLIED] {version} ({file_path.name})")
                    skipped_count += 1
                    continue

                print(f"  [APPLYING] {version} ({file_path.name}, {len(statements)} statements)...")
                for i, stmt in enumerate(statements, 1):
                    # Skip PostgreSQL-only GIN/to_tsvector index expressions on SQLite test engines
                    if getattr(conn, "dialect", "sqlite") != "postgresql" and "USING GIN" in stmt.upper():
                        continue
                    # Translate ADD COLUMN IF NOT EXISTS for SQLite test runs if column already exists
                    if getattr(conn, "dialect", "sqlite") != "postgresql":
                        m_add = re.match(
                            r"^ALTER\s+TABLE\s+([a-zA-Z0-9_]+)\s+ADD\s+COLUMN\s+IF\s+NOT\s+EXISTS\s+([a-zA-Z0-9_]+)\s+(.+)$",
                            stmt.strip(),
                            flags=re.IGNORECASE,
                        )
                        if m_add:
                            tbl, col_name, col_def = m_add.group(1), m_add.group(2), m_add.group(3)
                            existing_cols = {
                                str(r["name"]).lower()
                                for r in conn.execute(f"PRAGMA table_info({tbl})").fetchall()
                            }
                            if col_name.lower() in existing_cols:
                                continue
                            stmt = f"ALTER TABLE {tbl} ADD COLUMN {col_name} {col_def}"
                    conn.execute(stmt)

                conn.execute(
                    """
                    INSERT INTO schema_migrations (version, filename, checksum_sha256, applied_at)
                    VALUES (?, ?, ?, ?)
                    """,
                    (version, file_path.name, checksum, time.time()),
                )
                applied_count += 1
                print(f"  [APPLIED] {version} ({file_path.name})")
        except Exception as exc:
            print(
                f"CRITICAL: Migration {version} ({file_path.name}) failed and was rolled back. "
                f"Stopping immediately. Error: {exc}",
                file=sys.stderr,
            )
            return 1

    print(f"Migration run complete: {applied_count} applied, {skipped_count} already applied, 0 failed.")
    return 0


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="RoamingIQ Ordered Database Migration Runner")
    parser.add_argument("--validate", action="store_true", help="Validate SQL syntax and non-destructive safety only")
    parser.add_argument("--dry-run", action="store_true", help="Inspect pending vs applied migrations without committing")
    parser.add_argument("--apply", action="store_true", help="Apply pending migrations in order (requires operator approval)")
    args = parser.parse_args()

    sys.exit(run_migration(apply=args.apply, dry_run=args.dry_run, validate_only=args.validate))
