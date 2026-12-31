import contextlib
import threading
import hashlib
import json
import os
import re
import sqlite3
import time
from pathlib import Path
from urllib.parse import parse_qsl, urlencode, urlsplit, urlunsplit
from typing import Any, Callable, Dict, Iterable, List, Optional, Sequence
from .config import settings

try:
    import sqlalchemy
    from sqlalchemy import create_engine as sa_create_engine, text as sa_text
    HAS_SQLALCHEMY = True
except ImportError:
    sqlalchemy = None
    sa_create_engine = None
    sa_text = None
    HAS_SQLALCHEMY = False


class DatabaseConfigurationError(RuntimeError):
    """Raised when an explicitly configured database engine (e.g. PostgreSQL) is unavailable."""
    pass


# Primary key metadata used to translate SQLite UPSERTs ("INSERT OR REPLACE", "INSERT OR IGNORE")
# into standard PostgreSQL "ON CONFLICT (...) DO UPDATE / DO NOTHING" clauses.
_TABLE_PRIMARY_KEYS: Dict[str, List[str]] = {
    "knowledge_documents": ["id"],
    "research_cache": ["cache_key"],
    "usage_events": ["id"],
    "request_windows": ["client_key"],
    "trip_requests": ["id"],
    "users": ["id"],
    "admin_permission_grants": ["staff_user_id", "permission_key"],
    "operators": ["id"],
    "bookings": ["id"],
    "security_audit_logs": ["id"],
    "password_resets": ["token"],
    "packages": ["id"],
    "package_departures": ["id"],
    "activities": ["id"],
    "community_posts": ["id"],
    "post_likes": ["post_id", "user_id"],
    "post_comments": ["id"],
    "user_follows": ["follower_id", "following_id"],
    "saved_posts": ["user_id", "post_id"],
    "content_reports": ["id"],
    "blocked_users": ["user_id", "blocked_user_id"],
    "conversations": ["id"],
    "user_conversations": ["id"],
    "chat_messages": ["id"],
    "support_threads": ["id"],
    "support_messages": ["id"],
    "group_trips": ["id"],
    "group_trip_members": ["group_trip_id", "user_id"],
    "group_trip_messages": ["id"],
    "idempotency_log": ["event_id"],
    "fcm_tokens": ["user_id"],
    "notifications": ["id"],
    "user_unlocks": ["user_id", "destination_id"],
    "user_subscriptions": ["user_id"],
    "media_assets": ["id"],
    "invoices": ["id"],
    "direct_upi_transactions": ["id"],
    "financial_ledger": ["id"],
    "membership_entitlements": ["id"],
    "stays": ["id"],
    "saved_items": ["user_id", "item_id", "item_type"],
    "saved_itineraries": ["id"],
    "membership_plans": ["plan_id"],
    "membership_audit_logs": ["id"],
    "canonical_cities": ["id"],
    "private_bus_routes": ["id"],
    "private_bus_schedules": ["id"],
    "platform_settings": ["key"],
    "trip_credit_wallets": ["user_id"],
    "trip_expenses": ["id"],
    "trip_expense_splits": ["id"],
    "knowledge_chunks": ["id"],
    "ai_retrieval_logs": ["id"],
    "schema_migrations": ["version"],
    "destinations": ["id"],
    "itineraries": ["id"],
    "excel_import_jobs": ["id"],
    "refunds": ["id"],
    "payment_orders": ["order_id"],
    "fcm_device_tokens": ["id"],
    "private_storage_objects": ["id"],
    "payment_audit_logs": ["id"],
    "saved_trips": ["id"],
    "user_wallets": ["user_id"],
    "wallet_transactions": ["id"],
    "payu_transactions": ["id"],
    "paypur_transactions": ["id"],
    "payment_gateway_settings": ["id"],
}

# Exactly TWO approved fresh-start example destination records (no banned seeded destinations).
FRESH_START_EXAMPLE_DESTINATIONS: List[Dict[str, Any]] = [
    {
        "id": "dest_sahyadri_reserve",
        "slug": "sahyadri-valley-reserve",
        "name": "Sahyadri Valley Reserve",
        "state": "Maharashtra",
        "country": "India",
        "latitude": 18.5204,
        "longitude": 73.6567,
        "overview": "Example destination showcasing Western Ghats mountain trails, misty valley viewpoints, and eco-certified homestays.",
        "description": "Use this example destination in Admin CMS to preview how published destinations appear in the RoamingIQ User App.",
        "history_culture": "Traditional Sahyadri mountain settlements, stone forts, and local agrarian hospitality.",
        "highlights": ["Valley Sunrise Ridge", "Eco Nature Walk", "Local Culinary Kitchen"],
        "categories": ["Nature", "Eco-Retreat"],
        "tags": ["example", "mountains", "western-ghats"],
        "cover_image_url": "",
        "gallery": [],
        "top_attractions": ["Valley Sunrise Ridge", "Forest Conservation Trail"],
        "famous_foods": ["Millet Bhakri Thali", "Seasonal Forest Honey"],
        "popular_stay_areas": ["Ridge View Eco Zone"],
        "best_seasons": "October to February",
        "weather_notes": "Cool mornings and mild afternoons.",
        "local_experiences": ["Guided birdwatching trail", "Farm-to-table dinner"],
        "transport_access": "Accessible via state highway and regional railhead.",
        "safety_tips": ["Follow marked conservation trails", "Carry drinking water"],
        "source_url": "",
        "license_attribution": "RoamingIQ Admin CMS Example",
        "verified_date": "2026-11-20",
        "status": "PUBLISHED",
        "review_status": "VERIFIED",
        "is_published": 1,
    },
    {
        "id": "dest_malabar_trail",
        "slug": "malabar-backwater-trail",
        "name": "Malabar Backwater Trail",
        "state": "Kerala",
        "country": "India",
        "latitude": 11.2588,
        "longitude": 75.7804,
        "overview": "Example coastal backwater destination highlighting serene canal networks, spice gardens, and heritage waterfront stays.",
        "description": "Use this second example destination to validate destination search, detail pages, and itinerary linking.",
        "history_culture": "Historic Malabar spice trade heritage and traditional wooden boat craftsmanship.",
        "highlights": ["Tranquil Canal Cruise", "Spice Garden Walk", "Sunset Jetty"],
        "categories": ["Backwaters", "Heritage"],
        "tags": ["example", "backwaters", "malabar"],
        "cover_image_url": "",
        "gallery": [],
        "top_attractions": ["Backwater Canal Loop", "Spice Plantation Walk"],
        "famous_foods": ["Malabar Appam & Stew", "Spiced Banana Chips"],
        "popular_stay_areas": ["Waterfront Heritage Quarter"],
        "best_seasons": "November to March",
        "weather_notes": "Warm tropical breezes with clear winter skies.",
        "local_experiences": ["Country boat canal excursion", "Spice tasting session"],
        "transport_access": "Connected via coastal highway and regional rail stations.",
        "safety_tips": ["Use certified lifejackets during boat rides"],
        "source_url": "",
        "license_attribution": "RoamingIQ Admin CMS Example",
        "verified_date": "2026-11-20",
        "status": "PUBLISHED",
        "review_status": "VERIFIED",
        "is_published": 1,
    },
]


def seed_fresh_start_destinations(c) -> int:
    """Seeds exactly TWO approved example destinations ONLY when the destinations table is empty."""
    count = c.execute("SELECT COUNT(*) FROM destinations").fetchone()[0]
    if count > 0:
        return 0
    now = time.time()
    inserted = 0
    for d in FRESH_START_EXAMPLE_DESTINATIONS:
        c.execute(
            """
            INSERT OR IGNORE INTO destinations (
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

_engine_lock = threading.Lock()
_sa_engines: Dict[str, Any] = {}
_custom_postgres_factory: Optional[Callable[[str], Any]] = None


def set_postgres_connection_factory_for_testing(factory: Optional[Callable[[str], Any]]) -> None:
    """Allows unit tests to inject a PostgreSQL DB-API connection factory to test Postgres paths."""
    global _custom_postgres_factory
    _custom_postgres_factory = factory


class RowCompat:
    """Row wrapper providing both dict-key (row['col']) and positional (row[0]) access."""

    def __init__(self, columns: Sequence[str], values: Sequence[Any]):
        self._columns = list(columns)
        self._values = list(values)
        self._map = dict(zip(self._columns, self._values))

    def __getitem__(self, item):
        if isinstance(item, int):
            return self._values[item]
        return self._map[item]

    def get(self, key: str, default: Any = None) -> Any:
        return self._map.get(key, default)

    def keys(self) -> List[str]:
        return list(self._columns)

    def values(self) -> List[Any]:
        return list(self._values)

    def items(self):
        return self._map.items()

    def __iter__(self):
        return iter(self._columns)

    def __len__(self) -> int:
        return len(self._values)

    def __contains__(self, key: object) -> bool:
        return key in self._map


class CursorCompat:
    """Unified cursor result wrapper across SQLite, SQLAlchemy, and psycopg/psycopg2."""

    def __init__(self, rows: List[RowCompat], rowcount: int = -1, lastrowid: Any = None):
        self._rows = rows
        self._idx = 0
        self.rowcount = rowcount
        self.lastrowid = lastrowid

    def fetchone(self) -> Optional[RowCompat]:
        if self._idx >= len(self._rows):
            return None
        row = self._rows[self._idx]
        self._idx += 1
        return row

    def fetchall(self) -> List[RowCompat]:
        if self._idx == 0:
            self._idx = len(self._rows)
            return list(self._rows)
        rem = self._rows[self._idx:]
        self._idx = len(self._rows)
        return rem

    def __iter__(self):
        return iter(self._rows)


def translate_sql_for_postgres(sql: str) -> str:
    """
    Translates SQLite-flavored SQL statements into PostgreSQL-compatible SQL:
    1. Converts `INTEGER PRIMARY KEY AUTOINCREMENT` -> `BIGSERIAL PRIMARY KEY`
    2. Converts `INSERT OR IGNORE INTO tbl (...) VALUES (...)` -> `INSERT INTO tbl (...) VALUES (...) ON CONFLICT DO NOTHING`
    3. Converts `INSERT OR REPLACE INTO tbl (cols) VALUES (...)` -> `INSERT INTO tbl (cols) VALUES (...) ON CONFLICT (pk) DO UPDATE SET ...`
    4. Converts `MAX(0, expr)` -> `GREATEST(0, expr)`
    5. Converts `?` positional placeholders -> `%s`
    """
    s = sql.strip()
    if not s:
        return s

    # Skip SQLite-only PRAGMA or FTS5 virtual table statements
    upper = s.upper()
    if upper.startswith("PRAGMA ") or "USING FTS5" in upper:
        return "SELECT 1"

    s = re.sub(
        r"INTEGER\s+PRIMARY\s+KEY\s+AUTOINCREMENT",
        "BIGSERIAL PRIMARY KEY",
        s,
        flags=re.IGNORECASE,
    )
    s = re.sub(r"\bMAX\s*\(\s*0\s*,", "GREATEST(0,", s, flags=re.IGNORECASE)
    # Make ALTER TABLE ... ADD COLUMN idempotent on PostgreSQL
    s = re.sub(
        r"(ALTER\s+TABLE\s+[a-zA-Z0-9_]+\s+ADD\s+COLUMN\s+)(?!IF\s+NOT\s+EXISTS\b)",
        r"\1IF NOT EXISTS ",
        s,
        flags=re.IGNORECASE,
    )

    # INSERT OR IGNORE
    if re.match(r"^\s*INSERT\s+OR\s+IGNORE\s+INTO\s+", s, flags=re.IGNORECASE):
        s = re.sub(r"^\s*INSERT\s+OR\s+IGNORE\s+INTO\s+", "INSERT INTO ", s, flags=re.IGNORECASE)
        s = s.rstrip().rstrip(";") + " ON CONFLICT DO NOTHING"

    # INSERT OR REPLACE
    m_rep = re.match(
        r"^\s*INSERT\s+OR\s+REPLACE\s+INTO\s+([a-zA-Z0-9_]+)\s*(?:\(([^)]+)\))?\s*VALUES\s*\((.+)\)\s*;?\s*$",
        s,
        flags=re.IGNORECASE | re.DOTALL,
    )
    if m_rep:
        table = m_rep.group(1).strip()
        cols_raw = m_rep.group(2)
        vals_raw = m_rep.group(3).strip()
        pks = _TABLE_PRIMARY_KEYS.get(table.lower(), ["id"])
        if cols_raw:
            cols = [c.strip() for c in cols_raw.split(",") if c.strip()]
            non_pk_cols = [c for c in cols if c not in pks]
            conflict_target = ", ".join(pks)
            if non_pk_cols:
                updates = ", ".join(f"{c} = EXCLUDED.{c}" for c in non_pk_cols)
                s = f"INSERT INTO {table} ({', '.join(cols)}) VALUES ({vals_raw}) ON CONFLICT ({conflict_target}) DO UPDATE SET {updates}"
            else:
                s = f"INSERT INTO {table} ({', '.join(cols)}) VALUES ({vals_raw}) ON CONFLICT ({conflict_target}) DO NOTHING"
        else:
            # Table without explicit column list (e.g. research_cache or request_windows)
            if table.lower() == "research_cache":
                cols = ["cache_key", "response_json", "created_at", "expires_at"]
            elif table.lower() == "request_windows":
                cols = ["client_key", "window_start", "request_count"]
            else:
                cols = []
            if cols:
                non_pk_cols = [c for c in cols if c not in pks]
                updates = ", ".join(f"{c} = EXCLUDED.{c}" for c in non_pk_cols)
                s = f"INSERT INTO {table} ({', '.join(cols)}) VALUES ({vals_raw}) ON CONFLICT ({', '.join(pks)}) DO UPDATE SET {updates}"
            else:
                s = f"INSERT INTO {table} VALUES ({vals_raw}) ON CONFLICT DO NOTHING"

    # Convert ? placeholders outside single-quoted literals to %s
    out_chars: List[str] = []
    in_single = False
    for ch in s:
        if ch == "'":
            in_single = not in_single
            out_chars.append(ch)
        elif ch == "?" and not in_single:
            out_chars.append("%s")
        else:
            out_chars.append(ch)
    return "".join(out_chars)


def _split_sql_script(script: str) -> List[str]:
    statements: List[str] = []
    buf: List[str] = []
    in_single = False
    for ch in script:
        if ch == "'":
            in_single = not in_single
            buf.append(ch)
        elif ch == ";" and not in_single:
            stmt = "".join(buf).strip()
            if stmt:
                statements.append(stmt)
            buf = []
        else:
            buf.append(ch)
    tail = "".join(buf).strip()
    if tail:
        statements.append(tail)
    return statements


class PostgresDBAPIConnectionAdapter:
    """
    Wraps a PostgreSQL DB-API 2.0 connection (psycopg / psycopg2 / SQLAlchemy raw_connection)
    so existing repository/endpoint code using `with connect() as c:` and `c.execute(sql, params)`
    executes natively against PostgreSQL with full transaction safety.
    """

    dialect = "postgresql"

    def __init__(self, raw_conn: Any):
        self._conn = raw_conn
        # Cloud PostgreSQL roles can arrive with an empty search_path (notably
        # Neon pooled connections). Set it for real PostgreSQL DB-API sessions.
        # Some tests deliberately inject sqlite3 connections into this adapter
        # to exercise PostgreSQL SQL translation; SQLite does not support SET.
        wrapped_sqlite = isinstance(self._conn, sqlite3.Connection)
        wrapped_candidate = self._conn
        # Test-only PostgreSQL DB-API shims may wrap an in-memory SQLite
        # connection under either _conn or _backing. Unwrap known adapter
        # attributes so PostgreSQL session setup is never sent to SQLite.
        for _ in range(4):
            if wrapped_sqlite:
                break
            wrapped_candidate = getattr(wrapped_candidate, "_conn", None) or getattr(
                wrapped_candidate, "_backing", None
            )
            if wrapped_candidate is None:
                break
            wrapped_sqlite = isinstance(wrapped_candidate, sqlite3.Connection)
        if not wrapped_sqlite:
            cur = self._conn.cursor()
            try:
                cur.execute("SET search_path TO public")
                self._conn.commit()
            finally:
                try:
                    cur.close()
                except Exception:
                    pass

    def __enter__(self):
        return self

    def __exit__(self, exc_type, exc_val, exc_tb):
        try:
            if exc_type is None:
                self._conn.commit()
            else:
                self._conn.rollback()
        finally:
            try:
                self._conn.close()
            except Exception:
                pass
        return False

    def execute(self, sql: str, params: Sequence[Any] = ()) -> CursorCompat:
        stmt_strip = sql.strip()
        # Handle PRAGMA table_info(<table>) on PostgreSQL via information_schema.columns
        m_pragma = re.match(r"^PRAGMA\s+table_info\(\s*([a-zA-Z0-9_]+)\s*\)\s*;?$", stmt_strip, flags=re.IGNORECASE)
        if m_pragma:
            tbl = m_pragma.group(1).lower()
            pg_sql = (
                "SELECT column_name AS name FROM information_schema.columns "
                "WHERE table_schema = current_schema() AND table_name = %s"
            )
            cur = self._conn.cursor()
            cur.execute(pg_sql, (tbl,))
            fetched = cur.fetchall() or []
            rows = [RowCompat(["name"], [r[0]] if isinstance(r, (list, tuple)) else [r]) for r in fetched]
            return CursorCompat(rows, getattr(cur, "rowcount", len(rows)))

        pg_sql = translate_sql_for_postgres(stmt_strip)
        cur = self._conn.cursor()
        if params:
            cur.execute(pg_sql, tuple(params))
        else:
            cur.execute(pg_sql)
        rows: List[RowCompat] = []
        if getattr(cur, "description", None):
            cols = [col[0] for col in cur.description]
            for raw_row in cur.fetchall() or []:
                if isinstance(raw_row, dict):
                    rows.append(RowCompat(list(raw_row.keys()), list(raw_row.values())))
                else:
                    rows.append(RowCompat(cols, list(raw_row)))
        return CursorCompat(rows, getattr(cur, "rowcount", -1), getattr(cur, "lastrowid", None))

    def executescript(self, script: str) -> None:
        for stmt in _split_sql_script(script):
            pg_stmt = translate_sql_for_postgres(stmt)
            if pg_stmt and pg_stmt != "SELECT 1":
                self.execute(pg_stmt)

    def commit(self) -> None:
        self._conn.commit()

    def rollback(self) -> None:
        self._conn.rollback()

    def close(self) -> None:
        self._conn.close()


def _resolve_configured_db_url() -> str:
    return os.getenv("DATABASE_URL", settings.DATABASE_URL).strip()


def _is_postgres_url(db_url: str) -> bool:
    lowered = db_url.lower()
    return lowered.startswith("postgres://") or lowered.startswith("postgresql://") or lowered.startswith("postgresql+")


def _normalize_postgres_url_for_sqlalchemy(db_url: str) -> str:
    """Normalize provider URLs for the installed PostgreSQL DB-API drivers.

    Neon URLs can include the channel_binding option, which is not accepted
    by the deployed SQLAlchemy/DB-API driver combination. Remove only that
    option while preserving TLS settings and all other query parameters.
    """
    if db_url.startswith("postgres://"):
        db_url = "postgresql://" + db_url[len("postgres://"):]

    parts = urlsplit(db_url)
    if not parts.query:
        return db_url
    query = [
        (key, value)
        for key, value in parse_qsl(parts.query, keep_blank_values=True)
        if key.lower() != "channel_binding"
    ]
    return urlunsplit((parts.scheme, parts.netloc, parts.path, urlencode(query), parts.fragment))


def _open_postgres_connection(db_url: str) -> PostgresDBAPIConnectionAdapter:
    """
    Opens a real PostgreSQL connection via custom test factory, SQLAlchemy Engine, psycopg (v3), or psycopg2.
    Never falls back to SQLite if PostgreSQL is configured.
    """
    if _custom_postgres_factory is not None:
        try:
            raw = _custom_postgres_factory(db_url)
            if isinstance(raw, PostgresDBAPIConnectionAdapter):
                return raw
            return PostgresDBAPIConnectionAdapter(raw)
        except Exception as exc:
            raise DatabaseConfigurationError(
                f"PostgreSQL connection failed for configured DATABASE_URL (refusing silent SQLite fallback): {exc}"
            ) from exc

    norm_url = _normalize_postgres_url_for_sqlalchemy(db_url)
    errors: List[str] = []

    if HAS_SQLALCHEMY and sa_create_engine is not None:
        try:
            # Concurrent cold requests must share one bounded pool per DSN.
            with _engine_lock:
                engine = _sa_engines.get(norm_url)
                if engine is None:
                    engine = sa_create_engine(
                        norm_url, pool_pre_ping=True, pool_recycle=300,
                        pool_size=5, max_overflow=5, pool_timeout=4,
                        pool_use_lifo=True, connect_args={"connect_timeout": 8},
                    )
                    _sa_engines[norm_url] = engine
            raw_conn = engine.raw_connection()
            try:
                return PostgresDBAPIConnectionAdapter(raw_conn)
            except Exception:
                raw_conn.close()
                raise
        except Exception as exc:
            # Do not multiply connection attempts or bypass a saturated pool.
            raise DatabaseConfigurationError("PostgreSQL pool unavailable") from exc

    for driver_name in ("psycopg", "psycopg2"):
        try:
            drv = __import__(driver_name)
            conn_str = re.sub(r"^postgresql\+[a-z0-9_]+://", "postgresql://", norm_url, flags=re.IGNORECASE)
            if "connect_timeout" not in conn_str:
                sep = "&" if "?" in conn_str else "?"
                conn_str = f"{conn_str}{sep}connect_timeout=15"
            raw_conn = drv.connect(conn_str)
            return PostgresDBAPIConnectionAdapter(raw_conn)
        except ImportError as exc:
            errors.append(f"{driver_name} not installed ({exc})")
        except Exception as exc:
            errors.append(f"{driver_name}: {exc}")

    raise DatabaseConfigurationError(
        "PostgreSQL is explicitly configured via DATABASE_URL, but no PostgreSQL connection could be established "
        f"(refusing silent fallback to SQLite). Details: {'; '.join(errors)}"
    )


def is_production_environment() -> bool:
    env = os.getenv("ENVIRONMENT", settings.ENVIRONMENT).strip().lower()
    return env in ("production", "prod")


def is_database_ready() -> bool:
    status = get_database_status()
    is_prod = is_production_environment()
    if is_prod:
        # In production, ready requires active PostgreSQL connection. SQLite is NEVER ready in production.
        return status.get("active_engine") == "postgresql" and bool(status.get("connected"))
    return bool(status.get("connected"))


def validate_database_engine() -> Dict[str, Any]:
    """
    Validates the configured database engine at startup or on demand.
    When ENVIRONMENT=production:
      - DATABASE_URL is strictly required.
      - It must be a valid PostgreSQL connection URL.
      - SQLite fallback is completely disabled.
      - Missing or invalid DATABASE_URL raises DatabaseConfigurationError to prevent startup.
      - Verifies live connectivity via `SELECT 1 AS ok`.
    When ENVIRONMENT=development:
      - Existing local SQLite support continues working seamlessly.
      - Existing development tests continue passing.
    """
    db_url = _resolve_configured_db_url()
    is_prod = is_production_environment()

    if is_prod:
        if not db_url:
            raise DatabaseConfigurationError(
                "CRITICAL: In production (ENVIRONMENT=production), DATABASE_URL is strictly required "
                "and must point to a persistent PostgreSQL database. Container-local SQLite is completely disabled."
            )
        if not _is_postgres_url(db_url):
            raise DatabaseConfigurationError(
                f"CRITICAL: In production, DATABASE_URL must be a PostgreSQL connection URL (got: '{db_url}'). "
                "SQLite is disabled in production."
            )
        with _open_postgres_connection(db_url) as conn:
            row = conn.execute("SELECT 1 AS ok").fetchone()
            if not row or int(row[0]) != 1:
                raise DatabaseConfigurationError("PostgreSQL health query SELECT 1 did not return expected result.")
        return {
            "active_engine": "postgresql",
            "configured_engine": "postgresql",
            "connected": True,
            "durable_across_restarts": True,
            "ready": True,
        }

    # Development mode:
    if _is_postgres_url(db_url):
        with _open_postgres_connection(db_url) as conn:
            row = conn.execute("SELECT 1 AS ok").fetchone()
            if not row or int(row[0]) != 1:
                raise DatabaseConfigurationError("PostgreSQL health query SELECT 1 did not return expected result.")
        return {
            "active_engine": "postgresql",
            "configured_engine": "postgresql",
            "connected": True,
            "durable_across_restarts": True,
            "ready": True,
        }

    with connect() as conn:
        row = conn.execute("SELECT 1 AS ok").fetchone()
        if not row or int(row[0]) != 1:
            raise DatabaseConfigurationError("SQLite health query SELECT 1 failed.")
    return {
        "active_engine": "sqlite",
        "configured_engine": "sqlite",
        "connected": True,
        "durable_across_restarts": False,
        "ready": True,
    }


async def probe_database():
    # Injected DB-API factories can own a thread-affine connection.
    if _custom_postgres_factory is not None:
        return get_database_status()
    import asyncio
    return await asyncio.to_thread(get_database_status)


def get_database_status() -> dict:
    db_url = _resolve_configured_db_url()
    cloud_sql = os.getenv("CLOUD_SQL_CONNECTION_NAME", settings.CLOUD_SQL_CONNECTION_NAME).strip()
    is_prod = is_production_environment()

    if _is_postgres_url(db_url):
        try:
            with _open_postgres_connection(db_url) as conn:
                row = conn.execute("SELECT 1 AS ok").fetchone()
                connected = bool(row and int(row[0]) == 1)
            if connected:
                return {
                    "active_engine": "postgresql",
                    "configured_engine": "postgresql",
                    "database_url_configured": True,
                    "connected": True,
                    "cloud_sql_configured": bool(cloud_sql),
                    "durable_across_restarts": True,
                    "sqlalchemy_available": HAS_SQLALCHEMY,
                    "sqlite_path": settings.DATABASE_PATH,
                    "ready": True,
                }
        except Exception as exc:
            return {
                "active_engine": "postgresql_unavailable",
                "configured_engine": "postgresql",
                "database_url_configured": True,
                "connected": False,
                "cloud_sql_configured": bool(cloud_sql),
                "durable_across_restarts": False,
                "sqlalchemy_available": HAS_SQLALCHEMY,
                "error": str(exc),
                "warning": "PostgreSQL is configured in DATABASE_URL, but the connection failed. Backend will refuse silent SQLite fallback.",
                "sqlite_path": settings.DATABASE_PATH,
                "ready": False,
            }

    if is_prod:
        return {
            "active_engine": "none",
            "configured_engine": "missing_postgres_url" if not db_url else "invalid_sqlite_in_production",
            "database_url_configured": bool(db_url),
            "connected": False,
            "cloud_sql_configured": bool(cloud_sql),
            "durable_across_restarts": False,
            "sqlalchemy_available": HAS_SQLALCHEMY,
            "error": "In production, DATABASE_URL must be a valid PostgreSQL connection string. SQLite is completely disabled.",
            "sqlite_path": settings.DATABASE_PATH,
            "ready": False,
        }

    is_cloud_run = bool(os.getenv("K_SERVICE"))
    sqlite_connected = False
    try:
        with connect() as c:
            r = c.execute("SELECT 1").fetchone()
            sqlite_connected = bool(r and int(r[0]) == 1)
    except Exception:
        sqlite_connected = False

    return {
        "active_engine": "sqlite",
        "configured_engine": "sqlite",
        "database_url_configured": bool(db_url),
        "connected": sqlite_connected,
        "cloud_sql_configured": bool(cloud_sql),
        "durable_across_restarts": not is_cloud_run,
        "sqlalchemy_available": HAS_SQLALCHEMY,
        "warning": "Container-local SQLite is ephemeral on Cloud Run scale-to-zero; configure DATABASE_URL for production durability." if is_cloud_run else "",
        "sqlite_path": settings.DATABASE_PATH,
        "ready": sqlite_connected,
    }


def connect():
    db_url = _resolve_configured_db_url()
    is_prod = is_production_environment()

    if _is_postgres_url(db_url):
        return _open_postgres_connection(db_url)

    if is_prod:
        raise DatabaseConfigurationError(
            "CRITICAL: In production (ENVIRONMENT=production), SQLite connections are completely disabled. "
            "A valid PostgreSQL DATABASE_URL must be configured."
        )

    if db_url.startswith("sqlite:///"):
        raw_sqlite_path = db_url[len("sqlite:///"):]
        path = Path(raw_sqlite_path)
    else:
        path = Path(settings.DATABASE_PATH)

    path.parent.mkdir(parents=True, exist_ok=True)
    c = sqlite3.connect(str(path), timeout=30)
    c.row_factory = sqlite3.Row
    try:
        c.execute("PRAGMA journal_mode=WAL")
        c.execute("PRAGMA busy_timeout=30000")
        c.execute("PRAGMA foreign_keys=ON")
    except sqlite3.OperationalError:
        pass
    return c


def is_postgres_connection(conn: Any) -> bool:
    return getattr(conn, "dialect", "sqlite") == "postgresql"


def lock_row_clause(conn: Any) -> str:
    """
    Returns PostgreSQL row-level exclusive lock clause (` FOR UPDATE`) for cross-instance
    financial serialization. On SQLite, `connect_write_tx()` uses `BEGIN IMMEDIATE` to
    serialize concurrent writers across independent connections.
    """
    return " FOR UPDATE" if is_postgres_connection(conn) else ""


@contextlib.contextmanager
def connect_write_tx(max_retries: int = 12, base_backoff_sec: float = 0.02):
    """
    Authoritative cross-instance write transaction context manager:
      - PostgreSQL: opens a DB transaction where callers acquire row locks via `SELECT ... FOR UPDATE`.
      - SQLite (dev/test): opens an autocommit-disabled connection and acquires a write lock
        immediately via `BEGIN IMMEDIATE` with bounded busy retry, serializing concurrent
        independent connections without relying on in-process thread locks.
    """
    db_url = _resolve_configured_db_url()
    is_prod = is_production_environment()

    if _is_postgres_url(db_url):
        with _open_postgres_connection(db_url) as pg_conn:
            yield pg_conn
        return

    if is_prod:
        raise DatabaseConfigurationError(
            "CRITICAL: In production (ENVIRONMENT=production), SQLite connections are completely disabled. "
            "A valid PostgreSQL DATABASE_URL must be configured."
        )

    if db_url.startswith("sqlite:///"):
        raw_sqlite_path = db_url[len("sqlite:///"):]
        path = Path(raw_sqlite_path)
    else:
        path = Path(settings.DATABASE_PATH)

    path.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(str(path), timeout=30, isolation_level=None)
    conn.row_factory = sqlite3.Row
    try:
        try:
            conn.execute("PRAGMA journal_mode=WAL")
            conn.execute("PRAGMA busy_timeout=30000")
            conn.execute("PRAGMA foreign_keys=ON")
        except sqlite3.OperationalError:
            pass

        for attempt in range(max_retries):
            try:
                conn.execute("BEGIN IMMEDIATE")
                break
            except sqlite3.OperationalError as exc:
                msg = str(exc).lower()
                if ("locked" in msg or "busy" in msg) and attempt < max_retries - 1:
                    time.sleep(base_backoff_sec * (attempt + 1))
                    continue
                raise

        try:
            yield conn
            conn.execute("COMMIT")
        except Exception:
            try:
                conn.execute("ROLLBACK")
            except Exception:
                pass
            raise
    finally:
        try:
            conn.close()
        except Exception:
            pass


def init_db(force_ddl: bool = False, force_seed: bool = False):
    """
    Initializes database tables and optional catalog seed data.
    SAFETY INVARIANT: When ENVIRONMENT=production, automatic DDL (38+ tables, 6 ALTER TABLEs,
    16 indexes) and catalog/demo seeding are SKIPPED on startup unless explicitly authorized
    via `force_ddl=True` / `AUTO_MIGRATE_ON_STARTUP=true` (or run via migrate.py --apply).
    """
    if is_production_environment() and not (force_ddl or settings.should_auto_migrate_on_startup()):
        return

    with connect() as c:
        c.executescript("""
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
            status TEXT NOT NULL DEFAULT 'received',
            proposal_json TEXT DEFAULT '',
            admin_notes TEXT DEFAULT '',
            assigned_consultant TEXT DEFAULT '',
            updated_at REAL
        );

        CREATE TABLE IF NOT EXISTS users (
            id TEXT PRIMARY KEY,
            email TEXT UNIQUE NOT NULL,
            password_hash TEXT NOT NULL,
            salt TEXT NOT NULL,
            full_name TEXT NOT NULL,
            phone TEXT DEFAULT '',
            role TEXT NOT NULL DEFAULT 'CUSTOMER', -- CUSTOMER, OPERATOR, ADMIN
            status TEXT NOT NULL DEFAULT 'ACTIVE', -- ACTIVE, SUSPENDED
            username TEXT DEFAULT '',
            travel_style TEXT DEFAULT 'Adventure',
            home_city TEXT DEFAULT 'Mumbai',
            preferred_season TEXT DEFAULT 'Winter',
            is_verified INTEGER DEFAULT 0,
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS operators (
            id TEXT PRIMARY KEY,
            business_name TEXT NOT NULL,
            category TEXT NOT NULL, -- Accommodation, Bus Operator, Hostel Partner, Resort
            contact_name TEXT NOT NULL,
            contact_email TEXT UNIQUE NOT NULL,
            password_hash TEXT NOT NULL,
            salt TEXT NOT NULL,
            status TEXT NOT NULL DEFAULT 'SUBMITTED', -- APPROVED, SUBMITTED, SUSPENDED
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS bookings (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            operator_id TEXT NOT NULL,
            item_id TEXT NOT NULL DEFAULT '',
            item_title TEXT NOT NULL,
            category TEXT NOT NULL, -- STAY, BUS, PACKAGE, ACTIVITY
            amount_paid_inr INTEGER NOT NULL DEFAULT 0,
            status TEXT NOT NULL DEFAULT 'REQUESTED', -- REQUESTED, PENDING_OPERATOR_CONFIRMATION, ACCEPTED, PAYMENT_PENDING, PAID, CONFIRMED, REJECTED, CANCELLED, REFUND_PENDING, REFUNDED
            date TEXT NOT NULL,
            reference_number TEXT NOT NULL,
            guest_name TEXT NOT NULL,
            sub_item_id TEXT DEFAULT '',
            payment_mode TEXT DEFAULT 'UNPAID',
            created_at REAL NOT NULL,
            checkout_date TEXT NOT NULL DEFAULT ''
        );

        CREATE TABLE IF NOT EXISTS booking_quotes (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            category TEXT NOT NULL CHECK (category IN ('STAY','BUS')),
            item_id TEXT NOT NULL,
            sub_item_id TEXT NOT NULL DEFAULT '',
            travel_date TEXT NOT NULL,
            checkout_date TEXT NOT NULL DEFAULT '',
            passenger_count INTEGER NOT NULL CHECK (passenger_count BETWEEN 1 AND 20),
            amount_inr INTEGER NOT NULL CHECK (amount_inr > 0),
            operator_id TEXT NOT NULL DEFAULT '',
            expires_at REAL NOT NULL,
            consumed_at REAL,
            created_at REAL NOT NULL
        );
        CREATE INDEX IF NOT EXISTS idx_booking_quotes_owner_expiry
            ON booking_quotes(user_id, expires_at, consumed_at);

        CREATE TABLE IF NOT EXISTS security_audit_logs (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            timestamp REAL NOT NULL,
            event_type TEXT NOT NULL,
            user_id TEXT,
            actor_role TEXT NOT NULL,
            target_resource_id TEXT,
            ip_address TEXT,
            status TEXT NOT NULL, -- SUCCESS, FORBIDDEN, REJECTED, UNAUTHORIZED
            details TEXT
        );

        CREATE TABLE IF NOT EXISTS admin_permission_grants (
            staff_user_id TEXT NOT NULL,
            permission_key TEXT NOT NULL,
            granted_by TEXT NOT NULL,
            granted_at REAL NOT NULL,
            updated_at REAL NOT NULL,
            is_active INTEGER NOT NULL DEFAULT 1,
            PRIMARY KEY (staff_user_id, permission_key)
        );

        CREATE TABLE IF NOT EXISTS password_resets (
            token TEXT PRIMARY KEY,
            email TEXT NOT NULL,
            expires_at REAL NOT NULL,
            used INTEGER NOT NULL DEFAULT 0
        );

        CREATE TABLE IF NOT EXISTS packages (
            id TEXT PRIMARY KEY,
            title TEXT NOT NULL,
            destination TEXT NOT NULL,
            category TEXT NOT NULL,
            description TEXT NOT NULL,
            highlights_json TEXT NOT NULL DEFAULT '[]',
            cover_image_url TEXT NOT NULL,
            gallery_json TEXT NOT NULL DEFAULT '[]',
            price_inr INTEGER NOT NULL,
            discounted_price_inr INTEGER DEFAULT 0,
            duration_days INTEGER NOT NULL,
            duration_nights INTEGER NOT NULL,
            inclusions_json TEXT NOT NULL DEFAULT '[]',
            exclusions_json TEXT NOT NULL DEFAULT '[]',
            terms_json TEXT NOT NULL DEFAULT '[]',
            cancellation_policy TEXT DEFAULT '',
            itinerary_json TEXT NOT NULL DEFAULT '[]',
            min_group_size INTEGER DEFAULT 1,
            max_group_size INTEGER DEFAULT 20,
            booked_count INTEGER DEFAULT 0,
            is_featured INTEGER DEFAULT 0,
            is_trending INTEGER DEFAULT 0,
            is_recommended INTEGER DEFAULT 0,
            status TEXT DEFAULT 'PUBLISHED',
            booking_deadline_days INTEGER DEFAULT 3,
            created_at REAL NOT NULL,
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS package_departures (
            id TEXT PRIMARY KEY,
            package_id TEXT NOT NULL,
            departure_date TEXT NOT NULL,
            available_slots INTEGER NOT NULL,
            total_capacity INTEGER NOT NULL,
            status TEXT DEFAULT 'AVAILABLE',
            FOREIGN KEY(package_id) REFERENCES packages(id) ON DELETE CASCADE
        );

        -- Add a shared, admin-configured capacity pool for flexible package travel dates.
        -- Existing package_departures and bookings rows are not altered.
        CREATE TABLE IF NOT EXISTS package_booking_windows (
            id VARCHAR(64) PRIMARY KEY,
            package_id VARCHAR(64) NOT NULL UNIQUE REFERENCES packages(id) ON DELETE CASCADE,
            window_start_date VARCHAR(10) NOT NULL,
            window_end_date VARCHAR(10) NOT NULL,
            available_slots INTEGER NOT NULL CHECK (available_slots >= 0),
            total_capacity INTEGER NOT NULL CHECK (total_capacity >= 0),
            status VARCHAR(32) NOT NULL DEFAULT 'AVAILABLE',
            updated_at DOUBLE PRECISION NOT NULL,
            CHECK (window_end_date > window_start_date),
            CHECK (available_slots <= total_capacity)
        );
        CREATE INDEX IF NOT EXISTS idx_package_booking_windows_dates
            ON package_booking_windows(window_start_date, window_end_date, status);

        CREATE TABLE IF NOT EXISTS activities (
            id TEXT PRIMARY KEY,
            title TEXT NOT NULL,
            category TEXT NOT NULL,
            location TEXT NOT NULL,
            destination TEXT NOT NULL,
            duration TEXT NOT NULL,
            price_inr INTEGER NOT NULL,
            discounted_price_inr INTEGER DEFAULT 0,
            rating REAL DEFAULT 4.8,
            difficulty TEXT DEFAULT 'Easy',
            image_url TEXT NOT NULL,
            gallery_json TEXT NOT NULL DEFAULT '[]',
            description TEXT NOT NULL,
            highlights_json TEXT NOT NULL DEFAULT '[]',
            inclusions_json TEXT NOT NULL DEFAULT '[]',
            is_group_booking INTEGER DEFAULT 1,
            is_standalone INTEGER DEFAULT 1,
            linked_package_id TEXT DEFAULT NULL,
            availability_type TEXT DEFAULT 'ADMIN_MANAGED',
            available_slots INTEGER DEFAULT 15,
            schedules_json TEXT DEFAULT '[]',
            status TEXT DEFAULT 'PUBLISHED',
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS community_posts (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            author_name TEXT NOT NULL,
            author_handle TEXT NOT NULL,
            author_avatar TEXT NOT NULL,
            is_verified_traveller INTEGER DEFAULT 0,
            post_type TEXT DEFAULT 'PHOTO',
            caption TEXT NOT NULL,
            media_urls_json TEXT NOT NULL DEFAULT '[]',
            destination_tag TEXT DEFAULT '',
            package_tag_id TEXT DEFAULT '',
            package_tag_title TEXT DEFAULT '',
            hashtags_json TEXT NOT NULL DEFAULT '[]',
            likes_count INTEGER DEFAULT 0,
            comments_count INTEGER DEFAULT 0,
            is_reported INTEGER DEFAULT 0,
            status TEXT DEFAULT 'ACTIVE',
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS post_likes (
            post_id TEXT NOT NULL,
            user_id TEXT NOT NULL,
            created_at REAL NOT NULL,
            PRIMARY KEY (post_id, user_id)
        );

        CREATE TABLE IF NOT EXISTS post_comments (
            id TEXT PRIMARY KEY,
            post_id TEXT NOT NULL,
            user_id TEXT NOT NULL,
            author_name TEXT NOT NULL,
            author_avatar TEXT NOT NULL,
            is_verified_traveller INTEGER DEFAULT 0,
            comment_text TEXT NOT NULL,
            parent_comment_id TEXT DEFAULT NULL,
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS user_follows (
            follower_id TEXT NOT NULL,
            following_id TEXT NOT NULL,
            created_at REAL NOT NULL,
            PRIMARY KEY (follower_id, following_id)
        );

        CREATE TABLE IF NOT EXISTS saved_posts (
            user_id TEXT NOT NULL,
            post_id TEXT NOT NULL,
            created_at REAL NOT NULL,
            PRIMARY KEY (user_id, post_id)
        );

        CREATE TABLE IF NOT EXISTS content_reports (
            id TEXT PRIMARY KEY,
            reporter_id TEXT NOT NULL,
            target_type TEXT NOT NULL,
            target_id TEXT NOT NULL,
            reason TEXT NOT NULL,
            status TEXT DEFAULT 'PENDING',
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS blocked_users (
            user_id TEXT NOT NULL,
            blocked_user_id TEXT NOT NULL,
            created_at REAL NOT NULL,
            PRIMARY KEY (user_id, blocked_user_id)
        );

        CREATE TABLE IF NOT EXISTS user_conversations (
            id TEXT PRIMARY KEY,
            user_a_id TEXT NOT NULL,
            user_b_id TEXT NOT NULL,
            user_a_name TEXT NOT NULL,
            user_b_name TEXT NOT NULL,
            user_a_avatar TEXT NOT NULL DEFAULT '',
            user_b_avatar TEXT NOT NULL DEFAULT '',
            last_message_text TEXT DEFAULT '',
            last_message_time REAL NOT NULL,
            unread_count_a INTEGER DEFAULT 0,
            unread_count_b INTEGER DEFAULT 0,
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS chat_messages (
            id TEXT PRIMARY KEY,
            conversation_id TEXT NOT NULL,
            sender_id TEXT NOT NULL,
            sender_name TEXT NOT NULL,
            receiver_id TEXT NOT NULL,
            message_text TEXT NOT NULL,
            media_url TEXT DEFAULT '',
            timestamp REAL NOT NULL,
            is_delivered INTEGER DEFAULT 1,
            is_read INTEGER DEFAULT 0,
            FOREIGN KEY (conversation_id) REFERENCES user_conversations(id) ON DELETE CASCADE
        );

        CREATE TABLE IF NOT EXISTS support_threads (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            user_name TEXT NOT NULL,
            user_email TEXT NOT NULL,
            subject TEXT NOT NULL,
            category TEXT DEFAULT 'GENERAL',
            status TEXT DEFAULT 'OPEN',
            assigned_to TEXT DEFAULT 'RoamingIQ Support Team',
            created_at REAL NOT NULL,
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS support_message_reads (
            reader_id TEXT NOT NULL,
            message_id TEXT NOT NULL,
            read_at DOUBLE PRECISION NOT NULL,
            PRIMARY KEY (reader_id, message_id)
        );

        CREATE TABLE IF NOT EXISTS support_messages (
            id TEXT PRIMARY KEY,
            thread_id TEXT NOT NULL,
            sender_role TEXT NOT NULL,
            sender_id TEXT NOT NULL,
            sender_name TEXT NOT NULL,
            message_text TEXT NOT NULL,
            attachment_url TEXT DEFAULT '',
            is_internal_note INTEGER DEFAULT 0,
            created_at REAL NOT NULL,
            FOREIGN KEY (thread_id) REFERENCES support_threads(id) ON DELETE CASCADE
        );

        CREATE TABLE IF NOT EXISTS group_trips (
            id TEXT PRIMARY KEY,
            package_id TEXT NOT NULL,
            trip_title TEXT NOT NULL,
            destination TEXT NOT NULL,
            departure_date TEXT NOT NULL,
            max_capacity INTEGER NOT NULL,
            confirmed_count INTEGER DEFAULT 0,
            announcements_json TEXT DEFAULT '[]',
            status TEXT DEFAULT 'CONFIRMED',
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS group_trip_members (
            group_trip_id TEXT NOT NULL,
            user_id TEXT NOT NULL,
            user_name TEXT NOT NULL,
            user_avatar TEXT DEFAULT '',
            booking_id TEXT NOT NULL,
            joined_at REAL NOT NULL,
            PRIMARY KEY (group_trip_id, user_id)
        );

        CREATE TABLE IF NOT EXISTS group_trip_messages (
            id TEXT PRIMARY KEY,
            group_trip_id TEXT NOT NULL,
            sender_id TEXT NOT NULL,
            sender_name TEXT NOT NULL,
            sender_avatar TEXT DEFAULT '',
            message_text TEXT NOT NULL,
            media_url TEXT DEFAULT '',
            created_at REAL NOT NULL,
            FOREIGN KEY (group_trip_id) REFERENCES group_trips(id) ON DELETE CASCADE
        );

        CREATE TABLE IF NOT EXISTS idempotency_log (
            event_id TEXT PRIMARY KEY,
            event_type TEXT NOT NULL,
            processed_at REAL NOT NULL,
            payload_json TEXT DEFAULT '{}',
            status TEXT NOT NULL DEFAULT 'PROCESSED',
            attempt_count INTEGER NOT NULL DEFAULT 1,
            last_error TEXT DEFAULT '',
            locked_at REAL,
            updated_at REAL
        );

        CREATE TABLE IF NOT EXISTS fcm_tokens (
            user_id TEXT PRIMARY KEY,
            fcm_token TEXT NOT NULL,
            device_type TEXT DEFAULT 'ANDROID',
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS fcm_device_tokens (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            fcm_token TEXT UNIQUE NOT NULL,
            device_id TEXT DEFAULT '',
            device_type TEXT NOT NULL DEFAULT 'ANDROID',
            platform TEXT NOT NULL DEFAULT 'ANDROID',
            is_active INTEGER NOT NULL DEFAULT 1,
            created_at REAL NOT NULL,
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS private_storage_objects (
            id TEXT PRIMARY KEY,
            object_path TEXT UNIQUE NOT NULL,
            bucket TEXT NOT NULL,
            category TEXT NOT NULL,
            owner_user_id TEXT NOT NULL,
            operator_id TEXT DEFAULT '',
            booking_id TEXT DEFAULT '',
            support_thread_id TEXT DEFAULT '',
            filename TEXT NOT NULL,
            content_type TEXT NOT NULL,
            size_bytes INTEGER NOT NULL DEFAULT 0,
            sha256 TEXT DEFAULT '',
            storage_provider TEXT NOT NULL DEFAULT 'FIREBASE_STORAGE',
            visibility TEXT NOT NULL DEFAULT 'PRIVATE',
            created_at REAL NOT NULL,
            deleted_at REAL
        );

        CREATE TABLE IF NOT EXISTS notifications (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            title TEXT NOT NULL,
            body TEXT NOT NULL,
            category TEXT NOT NULL DEFAULT 'SYSTEM',
            data_json TEXT DEFAULT '{}',
            is_read INTEGER DEFAULT 0,
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS user_unlocks (
            user_id TEXT NOT NULL,
            destination_id TEXT NOT NULL,
            unlocked_at REAL NOT NULL,
            PRIMARY KEY (user_id, destination_id)
        );

        CREATE TABLE IF NOT EXISTS user_subscriptions (
            user_id TEXT PRIMARY KEY,
            plan_id TEXT NOT NULL,
            status TEXT NOT NULL DEFAULT 'ACTIVE',
            expires_at REAL NOT NULL,
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS media_assets (
            id TEXT PRIMARY KEY,
            public_id TEXT UNIQUE NOT NULL,
            secure_url TEXT NOT NULL,
            folder TEXT NOT NULL DEFAULT 'community',
            resource_type TEXT NOT NULL DEFAULT 'image',
            storage_provider TEXT NOT NULL DEFAULT 'CLOUDINARY',
            uploader_id TEXT NOT NULL,
            filename TEXT NOT NULL,
            mime_type TEXT NOT NULL,
            size_bytes INTEGER NOT NULL DEFAULT 0,
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS invoices (
            id TEXT PRIMARY KEY,
            invoice_number TEXT UNIQUE NOT NULL,
            booking_id TEXT UNIQUE NOT NULL,
            user_id TEXT NOT NULL,
            customer_name TEXT NOT NULL,
            item_title TEXT NOT NULL,
            category TEXT NOT NULL,
            base_amount_inr INTEGER NOT NULL,
            tax_amount_inr INTEGER NOT NULL,
            fee_amount_inr INTEGER NOT NULL,
            total_amount_inr INTEGER NOT NULL,
            payment_status TEXT NOT NULL DEFAULT 'PAID',
            issued_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS direct_upi_transactions (
            id TEXT PRIMARY KEY,
            booking_id TEXT NOT NULL,
            user_id TEXT NOT NULL,
            customer_name TEXT NOT NULL,
            upi_id TEXT NOT NULL,
            payee_name TEXT NOT NULL,
            amount_inr INTEGER NOT NULL,
            reference_number TEXT NOT NULL,
            utr_number TEXT DEFAULT '',
            status TEXT NOT NULL DEFAULT 'AWAITING_UPI_VERIFICATION',
            initiated_by TEXT NOT NULL,
            verified_by TEXT DEFAULT '',
            bank_reference TEXT DEFAULT '',
            admin_notes TEXT DEFAULT '',
            created_at REAL NOT NULL,
            verified_at REAL
        );

        CREATE TABLE IF NOT EXISTS financial_ledger (
            id TEXT PRIMARY KEY,
            booking_id TEXT NOT NULL,
            transaction_id TEXT NOT NULL,
            payment_method TEXT NOT NULL,
            amount_inr INTEGER NOT NULL,
            transaction_type TEXT NOT NULL DEFAULT 'CREDIT',
            reference_id TEXT NOT NULL,
            initiated_by TEXT NOT NULL DEFAULT '',
            confirmed_by TEXT NOT NULL DEFAULT '',
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS membership_entitlements (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            plan_id TEXT NOT NULL,
            booking_id TEXT NOT NULL,
            status TEXT NOT NULL DEFAULT 'ACTIVE',
            granted_by TEXT NOT NULL,
            granted_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS stays (
            id TEXT PRIMARY KEY,
            operator_id TEXT NOT NULL,
            name TEXT NOT NULL,
            category TEXT NOT NULL,
            location TEXT NOT NULL,
            destination TEXT NOT NULL,
            price_per_night_inr INTEGER NOT NULL,
            rating REAL DEFAULT 4.7,
            image_url TEXT NOT NULL,
            gallery_json TEXT NOT NULL DEFAULT '[]',
            amenities_json TEXT NOT NULL DEFAULT '[]',
            description TEXT DEFAULT '',
            rooms_json TEXT NOT NULL DEFAULT '[]',
            available_rooms INTEGER DEFAULT 5,
            is_verified INTEGER DEFAULT 1,
            status TEXT DEFAULT 'PUBLISHED',
            created_at REAL NOT NULL,
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS saved_items (
            user_id TEXT NOT NULL,
            item_id TEXT NOT NULL,
            item_type TEXT NOT NULL,
            title TEXT DEFAULT '',
            subtitle TEXT DEFAULT '',
            image_url TEXT DEFAULT '',
            price_label TEXT DEFAULT '',
            created_at REAL NOT NULL,
            PRIMARY KEY (user_id, item_id, item_type)
        );

        CREATE TABLE IF NOT EXISTS saved_itineraries (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            title TEXT NOT NULL,
            destination TEXT NOT NULL,
            origin TEXT DEFAULT 'Pune',
            duration_days INTEGER NOT NULL,
            travellers_count INTEGER DEFAULT 2,
            budget_inr INTEGER NOT NULL,
            plan_json TEXT NOT NULL,
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS membership_plans (
            plan_id TEXT PRIMARY KEY,
            title TEXT NOT NULL,
            price_inr INTEGER NOT NULL,
            duration_days INTEGER NOT NULL,
            credits INTEGER NOT NULL,
            description TEXT NOT NULL,
            features_json TEXT DEFAULT '[]',
            is_active INTEGER DEFAULT 1,
            updated_at REAL NOT NULL,
            catalog_version INTEGER NOT NULL DEFAULT 1
        );

        CREATE TABLE IF NOT EXISTS membership_audit_logs (
            id TEXT PRIMARY KEY,
            actor_id TEXT NOT NULL,
            action TEXT NOT NULL,
            details TEXT NOT NULL,
            timestamp REAL NOT NULL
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
        CREATE TABLE IF NOT EXISTS platform_settings (
            key TEXT PRIMARY KEY,
            value_json TEXT NOT NULL DEFAULT '{}',
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS trip_credit_wallets (
            user_id TEXT PRIMARY KEY,
            total_credits_granted INTEGER NOT NULL DEFAULT 0,
            used_credits INTEGER NOT NULL DEFAULT 0,
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS trip_expenses (
            id TEXT PRIMARY KEY,
            trip_id TEXT NOT NULL DEFAULT 'general',
            user_id TEXT NOT NULL,
            title TEXT NOT NULL,
            category TEXT NOT NULL DEFAULT 'Other',
            amount_inr REAL NOT NULL,
            currency TEXT NOT NULL DEFAULT 'INR',
            paid_by TEXT NOT NULL,
            split_type TEXT NOT NULL DEFAULT 'EQUAL',
            expense_date TEXT NOT NULL DEFAULT '',
            notes TEXT DEFAULT '',
            created_at REAL NOT NULL,
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS trip_expense_splits (
            id TEXT PRIMARY KEY,
            expense_id TEXT NOT NULL,
            participant_name TEXT NOT NULL,
            participant_user_id TEXT DEFAULT '',
            share_amount_inr REAL NOT NULL,
            is_settled INTEGER NOT NULL DEFAULT 0,
            settled_at REAL,
            FOREIGN KEY(expense_id) REFERENCES trip_expenses(id) ON DELETE CASCADE
        );

        CREATE TABLE IF NOT EXISTS knowledge_chunks (
            id TEXT PRIMARY KEY,
            document_id TEXT NOT NULL,
            chunk_index INTEGER NOT NULL DEFAULT 0,
            title TEXT NOT NULL,
            content TEXT NOT NULL,
            region TEXT DEFAULT '',
            source_type TEXT NOT NULL DEFAULT 'admin_guide',
            tags_json TEXT NOT NULL DEFAULT '[]',
            review_status TEXT NOT NULL DEFAULT 'VERIFIED',
            updated_at REAL NOT NULL,
            FOREIGN KEY(document_id) REFERENCES knowledge_documents(id) ON DELETE CASCADE
        );

        CREATE TABLE IF NOT EXISTS ai_retrieval_logs (
            id TEXT PRIMARY KEY,
            user_id TEXT DEFAULT 'anon',
            query_text TEXT NOT NULL,
            destination TEXT DEFAULT '',
            retrieved_doc_ids_json TEXT NOT NULL DEFAULT '[]',
            retrieved_catalog_json TEXT NOT NULL DEFAULT '[]',
            provider TEXT NOT NULL DEFAULT 'POSTGRES_RAG',
            grounded INTEGER NOT NULL DEFAULT 0,
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS destinations (
            id TEXT PRIMARY KEY,
            slug TEXT NOT NULL UNIQUE,
            name TEXT NOT NULL,
            state TEXT NOT NULL DEFAULT '',
            country TEXT NOT NULL DEFAULT 'India',
            latitude REAL,
            longitude REAL,
            overview TEXT NOT NULL DEFAULT '',
            description TEXT NOT NULL DEFAULT '',
            history_culture TEXT NOT NULL DEFAULT '',
            highlights_json TEXT NOT NULL DEFAULT '[]',
            categories_json TEXT NOT NULL DEFAULT '[]',
            tags_json TEXT NOT NULL DEFAULT '[]',
            cover_image_url TEXT NOT NULL DEFAULT '',
            gallery_json TEXT NOT NULL DEFAULT '[]',
            top_attractions_json TEXT NOT NULL DEFAULT '[]',
            famous_foods_json TEXT NOT NULL DEFAULT '[]',
            popular_stay_areas_json TEXT NOT NULL DEFAULT '[]',
            best_seasons TEXT NOT NULL DEFAULT '',
            weather_notes TEXT NOT NULL DEFAULT '',
            local_experiences_json TEXT NOT NULL DEFAULT '[]',
            transport_access TEXT NOT NULL DEFAULT '',
            safety_tips_json TEXT NOT NULL DEFAULT '[]',
            source_url TEXT NOT NULL DEFAULT '',
            license_attribution TEXT NOT NULL DEFAULT 'RoamingIQ Editorial',
            verified_date TEXT NOT NULL DEFAULT '',
            status TEXT NOT NULL DEFAULT 'DRAFT',
            review_status TEXT NOT NULL DEFAULT 'VERIFIED',
            is_published INTEGER NOT NULL DEFAULT 0,
            created_at REAL NOT NULL,
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS itineraries (
            id TEXT PRIMARY KEY,
            title TEXT NOT NULL,
            destination_id TEXT DEFAULT '',
            destination_name TEXT NOT NULL DEFAULT '',
            package_id TEXT DEFAULT '',
            duration_days INTEGER NOT NULL DEFAULT 1,
            summary TEXT NOT NULL DEFAULT '',
            days_json TEXT NOT NULL DEFAULT '[]',
            cover_image_url TEXT NOT NULL DEFAULT '',
            tags_json TEXT NOT NULL DEFAULT '[]',
            status TEXT NOT NULL DEFAULT 'DRAFT',
            is_published INTEGER NOT NULL DEFAULT 0,
            created_by TEXT NOT NULL DEFAULT 'admin',
            created_at REAL NOT NULL,
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS excel_import_jobs (
            id TEXT PRIMARY KEY,
            module TEXT NOT NULL,
            filename TEXT NOT NULL DEFAULT '',
            actor_id TEXT NOT NULL DEFAULT 'admin',
            conflict_policy TEXT NOT NULL DEFAULT 'SKIP',
            status TEXT NOT NULL DEFAULT 'COMPLETED',
            total_rows INTEGER NOT NULL DEFAULT 0,
            inserted_rows INTEGER NOT NULL DEFAULT 0,
            updated_rows INTEGER NOT NULL DEFAULT 0,
            skipped_rows INTEGER NOT NULL DEFAULT 0,
            failed_rows INTEGER NOT NULL DEFAULT 0,
            row_report_json TEXT NOT NULL DEFAULT '[]',
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS refunds (
            id TEXT PRIMARY KEY,
            booking_id TEXT NOT NULL,
            user_id TEXT NOT NULL,
            payment_transaction_id TEXT DEFAULT '',
            payment_method TEXT NOT NULL DEFAULT 'DIRECT_UPI',
            amount_inr INTEGER NOT NULL,
            reason TEXT NOT NULL DEFAULT '',
            status TEXT NOT NULL DEFAULT 'REQUESTED',
            gateway_refund_id TEXT DEFAULT '',
            requested_by TEXT NOT NULL,
            processed_by TEXT DEFAULT '',
            admin_notes TEXT DEFAULT '',
            confirmation_source TEXT DEFAULT '',
            gateway_confirmed_at REAL,
            created_at REAL NOT NULL,
            updated_at REAL NOT NULL,
            processed_at REAL
        );

        CREATE TABLE IF NOT EXISTS payment_orders (
            order_id TEXT PRIMARY KEY,
            booking_id TEXT NOT NULL,
            user_id TEXT NOT NULL,
            gateway TEXT NOT NULL DEFAULT 'RAZORPAY',
            amount_inr INTEGER NOT NULL,
            amount_paise INTEGER NOT NULL,
            currency TEXT NOT NULL DEFAULT 'INR',
            status TEXT NOT NULL DEFAULT 'CREATED',
            payment_id TEXT DEFAULT '',
            mode TEXT NOT NULL DEFAULT 'PRODUCTION',
            created_at REAL NOT NULL,
            verified_at REAL
        );

        CREATE TABLE IF NOT EXISTS payment_audit_logs (
            id TEXT PRIMARY KEY,
            payment_id TEXT NOT NULL,
            booking_id TEXT NOT NULL,
            actor_id TEXT DEFAULT '',
            actor_role TEXT NOT NULL DEFAULT 'SYSTEM',
            event_type TEXT NOT NULL,
            previous_status TEXT DEFAULT '',
            new_status TEXT DEFAULT '',
            details_json TEXT NOT NULL DEFAULT '{}',
            created_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS system_alerts (
            id TEXT PRIMARY KEY,
            category TEXT NOT NULL,
            severity TEXT NOT NULL DEFAULT 'WARNING',
            message TEXT NOT NULL,
            details_json TEXT DEFAULT '{}',
            status TEXT NOT NULL DEFAULT 'UNREAD',
            created_at REAL NOT NULL,
            resolved_at REAL,
            resolved_by TEXT
        );

        CREATE TABLE IF NOT EXISTS user_wallets (
            user_id TEXT PRIMARY KEY,
            balance_inr REAL NOT NULL DEFAULT 0.0,
            reward_coins INTEGER NOT NULL DEFAULT 0,
            linked_upi_id TEXT NOT NULL DEFAULT '',
            member_tier TEXT NOT NULL DEFAULT 'Explorer',
            total_km_explored INTEGER NOT NULL DEFAULT 0,
            visited_places_json TEXT NOT NULL DEFAULT '[]',
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS wallet_transactions (
            id TEXT PRIMARY KEY,
            user_id TEXT NOT NULL,
            amount_inr REAL NOT NULL DEFAULT 0.0,
            coins_delta INTEGER NOT NULL DEFAULT 0,
            transaction_type TEXT NOT NULL DEFAULT 'CREDIT',
            category TEXT NOT NULL DEFAULT 'GENERAL',
            description TEXT NOT NULL DEFAULT '',
            reference_id TEXT DEFAULT '',
            created_at REAL NOT NULL
        );
        """)

        # Non-destructive schema evolution for existing membership_plans table.
        membership_plan_cols = {r["name"] for r in c.execute("PRAGMA table_info(membership_plans)").fetchall()}
        if "catalog_version" not in membership_plan_cols:
            c.execute("ALTER TABLE membership_plans ADD COLUMN catalog_version INTEGER NOT NULL DEFAULT 1")
        c.execute("UPDATE membership_plans SET catalog_version=1 WHERE catalog_version IS NULL")

        # Non-destructive schema evolution for existing trip_requests table
        trip_req_cols = {r["name"] for r in c.execute("PRAGMA table_info(trip_requests)").fetchall()}
        if "proposal_json" not in trip_req_cols:
            c.execute("ALTER TABLE trip_requests ADD COLUMN proposal_json TEXT DEFAULT ''")
        if "admin_notes" not in trip_req_cols:
            c.execute("ALTER TABLE trip_requests ADD COLUMN admin_notes TEXT DEFAULT ''")
        if "assigned_consultant" not in trip_req_cols:
            c.execute("ALTER TABLE trip_requests ADD COLUMN assigned_consultant TEXT DEFAULT ''")
        if "updated_at" not in trip_req_cols:
            c.execute("ALTER TABLE trip_requests ADD COLUMN updated_at REAL")

        # Non-destructive schema evolution for existing knowledge_documents table
        kd_cols = {r["name"] for r in c.execute("PRAGMA table_info(knowledge_documents)").fetchall()}
        for col_name, col_ddl in (
            ("review_status", "TEXT NOT NULL DEFAULT 'VERIFIED'"),
            ("category", "TEXT NOT NULL DEFAULT 'GENERAL'"),
            ("file_format", "TEXT NOT NULL DEFAULT 'MANUAL'"),
            ("filename", "TEXT NOT NULL DEFAULT ''"),
            ("content_hash", "TEXT NOT NULL DEFAULT ''"),
            ("version", "INTEGER NOT NULL DEFAULT 1"),
            ("processing_status", "TEXT NOT NULL DEFAULT 'PROCESSED'"),
            ("is_enabled", "INTEGER NOT NULL DEFAULT 1"),
            ("chunk_size", "INTEGER NOT NULL DEFAULT 600"),
            ("chunk_count", "INTEGER NOT NULL DEFAULT 0"),
            ("created_at", "REAL"),
        ):
            if col_name not in kd_cols:
                c.execute(f"ALTER TABLE knowledge_documents ADD COLUMN {col_name} {col_ddl}")

        # Non-destructive schema evolution for existing bookings table
        booking_cols = {r["name"] for r in c.execute("PRAGMA table_info(bookings)").fetchall()}
        if "passenger_count" not in booking_cols:
            c.execute("ALTER TABLE bookings ADD COLUMN passenger_count INTEGER NOT NULL DEFAULT 1")
        if "passenger_phone" not in booking_cols:
            c.execute("ALTER TABLE bookings ADD COLUMN passenger_phone TEXT DEFAULT ''")
        if "notes" not in booking_cols:
            c.execute("ALTER TABLE bookings ADD COLUMN notes TEXT DEFAULT ''")
        if "operational_notes" not in booking_cols:
            c.execute("ALTER TABLE bookings ADD COLUMN operational_notes TEXT NOT NULL DEFAULT ''")
        if "updated_at" not in booking_cols:
            c.execute("ALTER TABLE bookings ADD COLUMN updated_at REAL")
        if "reservation_expires_at" not in booking_cols:
            c.execute("ALTER TABLE bookings ADD COLUMN reservation_expires_at REAL")
        if "checkout_date" not in booking_cols:
            c.execute("ALTER TABLE bookings ADD COLUMN checkout_date TEXT NOT NULL DEFAULT ''")

        # Quote persistence is created here for isolated SQLite databases.
        # Production receives the same additive schema through the ordered migration runner.
        c.execute("""
            CREATE TABLE IF NOT EXISTS booking_quotes (
                id TEXT PRIMARY KEY,
                user_id TEXT NOT NULL,
                category TEXT NOT NULL CHECK (category IN ('STAY','BUS')),
                item_id TEXT NOT NULL,
                sub_item_id TEXT NOT NULL DEFAULT '',
                travel_date TEXT NOT NULL,
                checkout_date TEXT NOT NULL DEFAULT '',
                passenger_count INTEGER NOT NULL CHECK (passenger_count BETWEEN 1 AND 20),
                amount_inr INTEGER NOT NULL CHECK (amount_inr > 0),
                operator_id TEXT NOT NULL DEFAULT '',
                expires_at REAL NOT NULL,
                consumed_at REAL,
                created_at REAL NOT NULL
            )
        """)
        c.execute("""
            CREATE INDEX IF NOT EXISTS idx_booking_quotes_owner_expiry
            ON booking_quotes(user_id, expires_at, consumed_at)
        """)

        # Non-destructive schema evolution for activities, stays, private_bus_schedules
        act_cols = {r["name"] for r in c.execute("PRAGMA table_info(activities)").fetchall()}
        if "operator_id" not in act_cols:
            c.execute("ALTER TABLE activities ADD COLUMN operator_id TEXT NOT NULL DEFAULT ''")
        if "updated_at" not in act_cols:
            c.execute("ALTER TABLE activities ADD COLUMN updated_at REAL")

        stay_cols = {r["name"] for r in c.execute("PRAGMA table_info(stays)").fetchall()}
        if "approval_status" not in stay_cols:
            c.execute("ALTER TABLE stays ADD COLUMN approval_status TEXT NOT NULL DEFAULT 'APPROVED'")

        bus_cols = {r["name"] for r in c.execute("PRAGMA table_info(private_bus_schedules)").fetchall()}
        if "approval_status" not in bus_cols:
            c.execute("ALTER TABLE private_bus_schedules ADD COLUMN approval_status TEXT NOT NULL DEFAULT 'APPROVED'")
        if "vehicle_type" not in bus_cols:
            c.execute("ALTER TABLE private_bus_schedules ADD COLUMN vehicle_type TEXT NOT NULL DEFAULT 'BUS'")
        if "updated_at" not in bus_cols:
            c.execute("ALTER TABLE private_bus_schedules ADD COLUMN updated_at REAL")

        # Non-destructive schema evolution for existing users table (Firebase UID & profile metadata)
        user_cols = {r["name"] for r in c.execute("PRAGMA table_info(users)").fetchall()}
        if "firebase_uid" not in user_cols:
            c.execute("ALTER TABLE users ADD COLUMN firebase_uid TEXT DEFAULT ''")
        if "avatar_url" not in user_cols:
            c.execute("ALTER TABLE users ADD COLUMN avatar_url TEXT DEFAULT ''")
        if "bio" not in user_cols:
            c.execute("ALTER TABLE users ADD COLUMN bio TEXT DEFAULT ''")
        if "username" not in user_cols:
            c.execute("ALTER TABLE users ADD COLUMN username TEXT DEFAULT ''")
        if "travel_style" not in user_cols:
            c.execute("ALTER TABLE users ADD COLUMN travel_style TEXT DEFAULT 'Backpacker'")
        if "home_city" not in user_cols:
            c.execute("ALTER TABLE users ADD COLUMN home_city TEXT DEFAULT ''")
        if "preferred_season" not in user_cols:
            c.execute("ALTER TABLE users ADD COLUMN preferred_season TEXT DEFAULT 'All Season'")
        if "is_verified" not in user_cols:
            c.execute("ALTER TABLE users ADD COLUMN is_verified INTEGER NOT NULL DEFAULT 0")

        # Non-destructive schema evolution for operators table (role-based provider category)
        op_cols = {r["name"] for r in c.execute("PRAGMA table_info(operators)").fetchall()}
        if "operator_type" not in op_cols:
            c.execute("ALTER TABLE operators ADD COLUMN operator_type TEXT NOT NULL DEFAULT 'STAYS_PROVIDER'")

        # Non-destructive schema evolution for packages table (operator branding and ownership)
        pkg_cols = {r["name"] for r in c.execute("PRAGMA table_info(packages)").fetchall()}
        if "operator_id" not in pkg_cols:
            c.execute("ALTER TABLE packages ADD COLUMN operator_id TEXT NOT NULL DEFAULT ''")
        if "operator_name" not in pkg_cols:
            c.execute("ALTER TABLE packages ADD COLUMN operator_name TEXT NOT NULL DEFAULT ''")

        # Non-destructive schema evolution for media_assets role-based approval workflow
        media_cols = {r["name"] for r in c.execute("PRAGMA table_info(media_assets)").fetchall()}
        if "uploader_role" not in media_cols:
            c.execute("ALTER TABLE media_assets ADD COLUMN uploader_role TEXT NOT NULL DEFAULT 'ADMIN'")
        if "approval_status" not in media_cols:
            c.execute("ALTER TABLE media_assets ADD COLUMN approval_status TEXT NOT NULL DEFAULT 'APPROVED'")
        if "target_entity_type" not in media_cols:
            c.execute("ALTER TABLE media_assets ADD COLUMN target_entity_type TEXT DEFAULT ''")
        if "target_entity_id" not in media_cols:
            c.execute("ALTER TABLE media_assets ADD COLUMN target_entity_id TEXT DEFAULT ''")
        if "approved_by" not in media_cols:
            c.execute("ALTER TABLE media_assets ADD COLUMN approved_by TEXT DEFAULT ''")
        if "approved_at" not in media_cols:
            c.execute("ALTER TABLE media_assets ADD COLUMN approved_at REAL")
        if "rejection_reason" not in media_cols:
            c.execute("ALTER TABLE media_assets ADD COLUMN rejection_reason TEXT DEFAULT ''")

        # Non-destructive schema evolution for idempotency_log durable webhook state machine (Migration 006 parity)
        idem_cols = {r["name"] for r in c.execute("PRAGMA table_info(idempotency_log)").fetchall()}
        for col_name, col_ddl in (
            ("status", "TEXT NOT NULL DEFAULT 'PROCESSED'"),
            ("attempt_count", "INTEGER NOT NULL DEFAULT 1"),
            ("last_error", "TEXT DEFAULT ''"),
            ("locked_at", "REAL"),
            ("updated_at", "REAL"),
        ):
            if col_name not in idem_cols:
                c.execute(f"ALTER TABLE idempotency_log ADD COLUMN {col_name} {col_ddl}")

        # Financial integrity partial unique indexes (Migration 005 & 006 SQLite parity)
        c.execute("CREATE INDEX IF NOT EXISTS idx_idempotency_log_status_locked ON idempotency_log(status, locked_at)")
        c.execute(
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_payment_orders_payment_id_unique "
            "ON payment_orders(payment_id) WHERE payment_id IS NOT NULL AND payment_id != ''"
        )
        c.execute(
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_financial_ledger_booking_credit_unique "
            "ON financial_ledger(booking_id, transaction_type) WHERE transaction_type = 'CREDIT'"
        )
        c.execute(
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_financial_ledger_debit_tx_unique "
            "ON financial_ledger(booking_id, transaction_id, transaction_type) WHERE transaction_type = 'DEBIT'"
        )
        c.execute(
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_direct_upi_verified_utr_unique "
            "ON direct_upi_transactions(utr_number) WHERE status = 'VERIFIED' AND utr_number IS NOT NULL AND utr_number != ''"
        )
        c.execute(
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_refunds_active_booking_unique "
            "ON refunds(booking_id) WHERE status IN ('REQUESTED', 'APPROVED', 'SUBMITTED_TO_GATEWAY', 'PROCESSING', 'GATEWAY_CONFIRMED', 'REFUNDED')"
        )
        c.execute("CREATE INDEX IF NOT EXISTS idx_request_windows_window_start ON request_windows(window_start)")

        refund_cols = {r["name"] for r in c.execute("PRAGMA table_info(refunds)").fetchall()}
        if "confirmation_source" not in refund_cols:
            c.execute("ALTER TABLE refunds ADD COLUMN confirmation_source TEXT DEFAULT ''")
        if "gateway_confirmed_at" not in refund_cols:
            c.execute("ALTER TABLE refunds ADD COLUMN gateway_confirmed_at REAL")

        # Non-destructive schema evolution for direct_upi_transactions (Migration 008 parity)
        upi_cols = {r["name"] for r in c.execute("PRAGMA table_info(direct_upi_transactions)").fetchall()}
        for col_name, col_ddl in (
            ("transaction_ref", "TEXT DEFAULT ''"),
            ("currency", "TEXT NOT NULL DEFAULT 'INR'"),
            ("payment_app", "TEXT NOT NULL DEFAULT 'GOOGLE_PAY'"),
            ("payment_app_package", "TEXT NOT NULL DEFAULT 'com.google.android.apps.nbu.paisa.user'"),
            ("upi_txn_id", "TEXT DEFAULT ''"),
            ("gpay_response_status", "TEXT DEFAULT ''"),
            ("gpay_approval_ref_no", "TEXT DEFAULT ''"),
            ("gpay_raw_response", "TEXT DEFAULT ''"),
            ("verification_status", "TEXT NOT NULL DEFAULT 'PENDING_VERIFICATION'"),
            ("initiated_at", "REAL"),
            ("response_received_at", "REAL"),
            ("failure_reason", "TEXT DEFAULT ''"),
            ("reconciliation_evidence", "TEXT DEFAULT ''"),
            ("updated_at", "REAL"),
            ("expires_at", "REAL"),
        ):
            if col_name not in upi_cols:
                c.execute(f"ALTER TABLE direct_upi_transactions ADD COLUMN {col_name} {col_ddl}")

        c.execute(
            "CREATE UNIQUE INDEX IF NOT EXISTS idx_direct_upi_transaction_ref_unique "
            "ON direct_upi_transactions(transaction_ref) WHERE transaction_ref IS NOT NULL AND transaction_ref != ''"
        )
        c.execute(
            "CREATE INDEX IF NOT EXISTS idx_direct_upi_verification_status "
            "ON direct_upi_transactions(verification_status, created_at DESC)"
        )
        c.execute("CREATE INDEX IF NOT EXISTS idx_direct_upi_expires_at ON direct_upi_transactions(expires_at)")
        c.execute("CREATE INDEX IF NOT EXISTS idx_bookings_reservation_expires ON bookings(status, reservation_expires_at)")
        c.execute("CREATE INDEX IF NOT EXISTS idx_payment_audit_logs_payment ON payment_audit_logs(payment_id, created_at DESC)")
        c.execute("CREATE INDEX IF NOT EXISTS idx_payment_audit_logs_booking ON payment_audit_logs(booking_id, created_at DESC)")
        c.execute("CREATE INDEX IF NOT EXISTS idx_system_alerts_status_severity ON system_alerts(status, severity)")
        c.execute("CREATE INDEX IF NOT EXISTS idx_system_alerts_category ON system_alerts(category)")
        c.execute("CREATE INDEX IF NOT EXISTS idx_system_alerts_created_at ON system_alerts(created_at)")

        try:
            c.execute("""
            CREATE VIRTUAL TABLE IF NOT EXISTS knowledge_fts
            USING fts5(id UNINDEXED, title, content, tags, tokenize='unicode61')
            """)
        except Exception:
            pass

        # Performance indexes for high-traffic queries
        c.executescript("""
        CREATE INDEX IF NOT EXISTS idx_bookings_user_created ON bookings(user_id, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_bookings_operator_status ON bookings(operator_id, status);
        CREATE INDEX IF NOT EXISTS idx_direct_upi_booking ON direct_upi_transactions(booking_id);
        CREATE INDEX IF NOT EXISTS idx_direct_upi_status ON direct_upi_transactions(status, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_ledger_booking ON financial_ledger(booking_id);
        CREATE INDEX IF NOT EXISTS idx_ledger_txn ON financial_ledger(transaction_id);
        CREATE INDEX IF NOT EXISTS idx_entitlements_user ON membership_entitlements(user_id, status);
        CREATE INDEX IF NOT EXISTS idx_posts_created ON community_posts(status, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_comments_post ON post_comments(post_id, created_at ASC);
        CREATE INDEX IF NOT EXISTS idx_chat_conv_ts ON chat_messages(conversation_id, timestamp ASC);
        CREATE INDEX IF NOT EXISTS idx_support_user ON support_threads(user_id, updated_at DESC);
        CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_stays_dest ON stays(destination, status);
        CREATE INDEX IF NOT EXISTS idx_stays_operator ON stays(operator_id, status);
        CREATE INDEX IF NOT EXISTS idx_stays_approval ON stays(approval_status, status);
        CREATE INDEX IF NOT EXISTS idx_saved_items_user ON saved_items(user_id, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_users_firebase_uid ON users(firebase_uid);
        CREATE INDEX IF NOT EXISTS idx_trip_expenses_user_trip ON trip_expenses(user_id, trip_id, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_trip_expense_splits_expense ON trip_expense_splits(expense_id);
        CREATE INDEX IF NOT EXISTS idx_knowledge_chunks_doc ON knowledge_chunks(document_id, chunk_index);
        CREATE INDEX IF NOT EXISTS idx_media_assets_approval ON media_assets(approval_status, folder, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_destinations_status_pub ON destinations(status, is_published, updated_at DESC);
        CREATE INDEX IF NOT EXISTS idx_itineraries_dest ON itineraries(destination_id, status);
        CREATE INDEX IF NOT EXISTS idx_excel_jobs_module_created ON excel_import_jobs(module, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_refunds_booking ON refunds(booking_id, status);
        CREATE INDEX IF NOT EXISTS idx_refunds_user ON refunds(user_id, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_refunds_status ON refunds(status, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_payment_orders_booking ON payment_orders(booking_id, created_at DESC);
        CREATE UNIQUE INDEX IF NOT EXISTS idx_payment_orders_payment_id_unique ON payment_orders(payment_id) WHERE payment_id IS NOT NULL AND payment_id != '';
        CREATE INDEX IF NOT EXISTS idx_ai_retrieval_logs_user ON ai_retrieval_logs(user_id, created_at DESC);
        """)

        # PayU Primary Gateway tables and non-destructive schema additions
        c.executescript("""
        CREATE TABLE IF NOT EXISTS payu_transactions (
            id TEXT PRIMARY KEY,
            txnid TEXT NOT NULL UNIQUE,
            booking_id TEXT NOT NULL,
            user_id TEXT NOT NULL,
            amount_inr REAL NOT NULL,
            original_amount_inr REAL NOT NULL DEFAULT 0,
            discount_amount_inr REAL NOT NULL DEFAULT 0,
            currency TEXT NOT NULL DEFAULT 'INR',
            product_info TEXT NOT NULL,
            firstname TEXT NOT NULL DEFAULT '',
            email TEXT NOT NULL DEFAULT '',
            phone TEXT NOT NULL DEFAULT '',
            gateway_reference_id TEXT DEFAULT '',
            bank_ref_num TEXT DEFAULT '',
            payment_mode TEXT DEFAULT '',
            status TEXT NOT NULL DEFAULT 'INITIATED',
            verification_status TEXT NOT NULL DEFAULT 'PENDING_VERIFICATION',
            environment TEXT NOT NULL DEFAULT 'TEST',
            request_hash TEXT NOT NULL DEFAULT '',
            response_hash TEXT DEFAULT '',
            error_message TEXT DEFAULT '',
            raw_response_json TEXT DEFAULT '{}',
            callback_at REAL,
            verified_at REAL,
            created_at REAL NOT NULL,
            updated_at REAL NOT NULL
        );

        CREATE TABLE IF NOT EXISTS payment_gateway_settings (
            id TEXT PRIMARY KEY,
            primary_gateway TEXT NOT NULL DEFAULT 'PAYPUR',
            payu_enabled INTEGER NOT NULL DEFAULT 0,
            payu_env TEXT NOT NULL DEFAULT 'TEST',
            direct_upi_fallback_enabled INTEGER NOT NULL DEFAULT 0,
            merchant_key_configured INTEGER NOT NULL DEFAULT 0,
            merchant_salt_configured INTEGER NOT NULL DEFAULT 0,
            paypur_enabled INTEGER,
            paypur_base_url TEXT,
            updated_by TEXT NOT NULL DEFAULT 'SYSTEM',
            updated_at REAL NOT NULL
        );

        CREATE INDEX IF NOT EXISTS idx_payu_transactions_booking ON payu_transactions(booking_id, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_payu_transactions_user ON payu_transactions(user_id, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_payu_transactions_status ON payu_transactions(status, verification_status);
        CREATE INDEX IF NOT EXISTS idx_payu_transactions_gateway_ref ON payu_transactions(gateway_reference_id);

        CREATE TABLE IF NOT EXISTS paypur_transactions (
            id TEXT PRIMARY KEY,
            order_id TEXT NOT NULL UNIQUE,
            txn_id TEXT UNIQUE,
            booking_id TEXT NOT NULL,
            user_id TEXT NOT NULL,
            amount_inr REAL NOT NULL,
            currency TEXT NOT NULL DEFAULT 'INR',
            product_info TEXT NOT NULL,
            firstname TEXT NOT NULL DEFAULT '',
            email TEXT NOT NULL DEFAULT '',
            phone TEXT NOT NULL DEFAULT '',
            pay_url TEXT NOT NULL DEFAULT '',
            cancel_token TEXT DEFAULT '',
            status TEXT NOT NULL DEFAULT 'INITIATED',
            verification_status TEXT NOT NULL DEFAULT 'PENDING_VERIFICATION',
            response_json TEXT DEFAULT '{}',
            callback_at REAL,
            verified_at REAL,
            created_at REAL NOT NULL,
            updated_at REAL NOT NULL
        );

        CREATE INDEX IF NOT EXISTS idx_paypur_transactions_booking ON paypur_transactions(booking_id, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_paypur_transactions_user ON paypur_transactions(user_id, created_at DESC);
        CREATE INDEX IF NOT EXISTS idx_paypur_transactions_status ON paypur_transactions(status, verification_status);
        CREATE INDEX IF NOT EXISTS idx_paypur_transactions_txn_id ON paypur_transactions(txn_id);
        """)

        # Non-destructive schema evolution for payment_orders and bookings
        po_cols = {r["name"] for r in c.execute("PRAGMA table_info(payment_orders)").fetchall()}
        if "gateway_txnid" not in po_cols:
            c.execute("ALTER TABLE payment_orders ADD COLUMN gateway_txnid TEXT DEFAULT ''")
        if "gateway_ref_id" not in po_cols:
            c.execute("ALTER TABLE payment_orders ADD COLUMN gateway_ref_id TEXT DEFAULT ''")
        if "paypur_order_id" not in po_cols:
            c.execute("ALTER TABLE payment_orders ADD COLUMN paypur_order_id TEXT DEFAULT ''")
        if "paypur_txn_id" not in po_cols:
            c.execute("ALTER TABLE payment_orders ADD COLUMN paypur_txn_id TEXT DEFAULT ''")

        bk_cols = {r["name"] for r in c.execute("PRAGMA table_info(bookings)").fetchall()}
        if "payment_gateway" not in bk_cols:
            c.execute("ALTER TABLE bookings ADD COLUMN payment_gateway TEXT DEFAULT 'LEGACY'")

        # Ensure default gateway configuration row exists (PayPur primary, legacy gateways disabled)
        c.execute("""
            INSERT OR IGNORE INTO payment_gateway_settings (
                id, primary_gateway, payu_enabled, payu_env, direct_upi_fallback_enabled,
                merchant_key_configured, merchant_salt_configured, updated_by, updated_at
            ) VALUES (
                'global_gateway_config', 'PAYPUR', 0, 'TEST', 0, 0, 0, 'SYSTEM', ?
            )
        """, (time.time(),))

        seed_fresh_start_destinations(c)
        _seed_membership_plans_if_needed(c)

        fresh_start_clean = os.getenv("ROAMINGIQ_FRESH_START_CLEAN", "").strip().lower() in ("1", "true", "yes")
        if force_seed or (not fresh_start_clean and (not is_production_environment() or settings.should_seed_on_startup())):
            _seed_catalog_if_needed(c)


def _seed_membership_plans_if_needed(c):
    """Do not seed obsolete explorer/lifetime plans; current pass defaults live in payments.MEMBERSHIP_PLANS.
    
    Admin-saved overrides are explicitly versioned by the membership plan editor.
    Existing rows remain version 1 for historical entitlement compatibility.
    """
    return


def _seed_catalog_if_needed(c):
    now = time.time()
    _seed_membership_plans_if_needed(c)

    # 0b. Seed Stays Catalog
    stays_count = c.execute("SELECT COUNT(*) FROM stays").fetchone()[0]
    if stays_count == 0:
        stays_data = [
            (
                "stay_goa_1",
                "op_beachhouse",
                "The Beach House Goa",
                "Boutique Resort",
                "Anjuna, North Goa",
                "Goa",
                3200,
                4.8,
                "https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1566073771259-6a8506099945?w=800&auto=format&fit=crop&q=80"]),
                json.dumps(["Pool", "WiFi", "Beachfront", "Breakfast", "AC"]),
                "Boutique beachfront property steps away from Anjuna cliff with infinity pool and Konkani cafe.",
                json.dumps([
                    {"id": "rm_goa_1a", "name": "Deluxe Garden Room", "price_inr": 3200, "capacity": 2, "available": 4},
                    {"id": "rm_goa_1b", "name": "Sea View Suite", "price_inr": 4800, "capacity": 3, "available": 2},
                ]),
                6,
                1,
                "PUBLISHED",
                now,
                now,
            ),
            (
                "stay_goa_2",
                "op_backpackers",
                "Zostel & Backpacker Social Hub",
                "Hostel",
                "Vagator, Goa",
                "Goa",
                899,
                4.6,
                "https://images.unsplash.com/photo-1555854877-bab0e564b8d5?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1555854877-bab0e564b8d5?w=800&auto=format&fit=crop&q=80"]),
                json.dumps(["WiFi", "Common Lounge", "Lockers", "Cafe", "Workstation"]),
                "Vibrant backpacker hostel near Vagator Fort with community social events and co-working spaces.",
                json.dumps([
                    {"id": "rm_goa_2a", "name": "6-Bed Mixed AC Dorm", "price_inr": 899, "capacity": 1, "available": 12},
                    {"id": "rm_goa_2b", "name": "Private Double Pod", "price_inr": 2199, "capacity": 2, "available": 3},
                ]),
                15,
                1,
                "PUBLISHED",
                now,
                now,
            ),
            (
                "stay_gokarna_1",
                "op_beachhouse",
                "Om Beach Cliff Cottages",
                "Eco Cottage",
                "Om Beach, Gokarna",
                "Gokarna",
                2499,
                4.7,
                "https://images.unsplash.com/photo-1520250497591-112f2f40a3f4?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1520250497591-112f2f40a3f4?w=800&auto=format&fit=crop&q=80"]),
                json.dumps(["Sea View", "Trail Access", "Cafe", "Hammocks"]),
                "Eco-friendly cliff cottages overlooking Om Beach with direct access to the 5-beach trek trail.",
                json.dumps([
                    {"id": "rm_gok_1a", "name": "Sea Breeze Cottage", "price_inr": 2499, "capacity": 2, "available": 5}
                ]),
                5,
                1,
                "PUBLISHED",
                now,
                now,
            ),
            (
                "stay_manali_1",
                "op_new_resort",
                "Cedar Valley Mountain Chalet",
                "Mountain Resort",
                "Old Manali, Himachal",
                "Manali",
                3699,
                4.9,
                "https://images.unsplash.com/photo-1542314831-068cd1dbfeeb?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1542314831-068cd1dbfeeb?w=800&auto=format&fit=crop&q=80"]),
                json.dumps(["Mountain View", "Heater", "Bonfire", "WiFi", "Cafe"]),
                "Handcrafted cedarwood chalet surrounded by apple orchards and snow-draped Pir Panjal peaks.",
                json.dumps([
                    {"id": "rm_man_1a", "name": "Attic Mountain Suite", "price_inr": 3699, "capacity": 2, "available": 4}
                ]),
                4,
                1,
                "PUBLISHED",
                now,
                now,
            ),
        ]
        for st in stays_data:
            c.execute("""
            INSERT OR REPLACE INTO stays (
                id, operator_id, name, category, location, destination, price_per_night_inr,
                rating, image_url, gallery_json, amenities_json, description, rooms_json,
                available_rooms, is_verified, status, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, st)

    # 1. Seed Packages
    pkg_count = c.execute("SELECT COUNT(*) FROM packages").fetchone()[0]
    if pkg_count == 0:
        packages_data = [
            (
                "pkg_goa_group",
                "Goa Sun, Sand & Social Group Trip",
                "Goa",
                "Group Trips",
                "Experience the ultimate coastal group trip to North & South Goa with verified stays, beach hopping, sunset cruise, water sports, and beach club evenings.",
                json.dumps(["North & South Goa beach hopping", "Dolphin cruise & water sports", "Beach club social night", "3-star resort stay with pool"]),
                "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800&auto=format&fit=crop&q=80",
                json.dumps([
                    "https://images.unsplash.com/photo-1512343879784-a960bf40e7f2?w=800&auto=format&fit=crop&q=80",
                    "https://images.unsplash.com/photo-1544644181-1484b3fdfc62?w=800&auto=format&fit=crop&q=80",
                    "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=800&auto=format&fit=crop&q=80"
                ]),
                7999,
                6499,
                4,
                3,
                json.dumps(["3 Nights stay at premium resort", "Daily breakfast & dinner", "Guided AC transport", "Watersports package ticket", "Trip leader"]),
                json.dumps(["Flights/trains to Goa", "Personal expenses", "Alcoholic beverages", "Room service"]),
                json.dumps(["Valid Government ID required", "Minimum age 18 for group trip", "Adhere to trip leader instructions"]),
                "Free cancellation up to 7 days before departure. 50% refund up to 72 hours before departure.",
                json.dumps([
                    {"day": 1, "title": "Arrival, Check-in & Vagator Sunset", "description": "Meet trip companions at resort, relax by the pool, head to Vagator beach for sunset and social dinner."},
                    {"day": 2, "title": "Anjuna, Watersports & Night Market", "description": "Parasailing, jet ski, and bumper ride at Calangute/Baga, followed by cafe hopping in Anjuna."},
                    {"day": 3, "title": "South Goa Heritage & Latin Quarter", "description": "Fontainhas heritage walk in Panjim, Old Goa churches, and sunset cruise on Mandovi river."},
                    {"day": 4, "title": "Brunch & Farewell", "description": "Group brunch, souvenir shopping, and departures."}
                ]),
                8,
                24,
                14,
                1, 1, 1,
                "PUBLISHED",
                3,
                now, now
            ),
            (
                "pkg_gokarna_trek",
                "Gokarna Coastal Trek & Cliffside Escape",
                "Gokarna",
                "Trekking & Camping",
                "Trek across 5 pristine beaches of Gokarna, cliffside camping under the stars, cafe hopping, and sunset acoustic sessions.",
                json.dumps(["5-Beach trail: Kudle, Om, Half Moon, Paradise, Belekan", "Cliffside camping with tents & sleeping bags", "Mahabaleshwar temple visit", "Bonfire & stargazing"]),
                "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800&auto=format&fit=crop&q=80",
                json.dumps([
                    "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800&auto=format&fit=crop&q=80",
                    "https://images.unsplash.com/photo-1476514525535-07fb3b4ae5f1?w=800&auto=format&fit=crop&q=80"
                ]),
                5499,
                4899,
                3,
                2,
                json.dumps(["2 Nights camping stay with gear", "All meals during trek", "Certified trek lead & first aid", "Private vehicle transfers from Gokarna station"]),
                json.dumps(["Travel to Gokarna", "Bottled mineral water", "Personal medication"]),
                json.dumps(["Moderate fitness level recommended", "Carry good grip shoes and torch"]),
                "Full refund if cancelled 5 days prior to trip start.",
                json.dumps([
                    {"day": 1, "title": "Arrival & Belekan to Half Moon Trek", "description": "Arrive in Gokarna, meet group, trek from Belekan to Paradise and Half Moon beaches."},
                    {"day": 2, "title": "Om Beach, Cliff Trail & Sunset Cafe", "description": "Trek to Om Beach, water activities, relax at Namaste Cafe, sunset from cliff viewpoint."},
                    {"day": 3, "title": "Kudle Beach & Town Heritage", "description": "Visit historic town, souvenir shopping, beachside chill, and departure."}
                ]),
                6,
                18,
                11,
                1, 1, 0,
                "PUBLISHED",
                2,
                now, now
            ),
            (
                "pkg_hampi_heritage",
                "Hampi UNESCO Ruins & Boulder Expedition",
                "Hampi",
                "Heritage & Cultural Trips",
                "Journey back to the Vijayanagara Empire with expert historians, bouldering, sunset at Matanga Hill, and coracle rides on the Tungabhadra.",
                json.dumps(["Virupaksha Temple & Vittala Stone Chariot", "Matanga Hill sunrise & sunset", "Coracle boat ride", "Hippie Island cafe culture"]),
                "https://images.unsplash.com/photo-1600100397608-f010f44e1e31?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1600100397608-f010f44e1e31?w=800&auto=format&fit=crop&q=80"]),
                8499,
                7499,
                4,
                3,
                json.dumps(["3 Nights boutique heritage stay", "Breakfast & authentic South Indian meals", "Licensed archaeological guide", "Sightseeing e-rickshaws"]),
                json.dumps(["Monument entry tickets for foreign nationals", "Personal expenses"]),
                json.dumps(["Dress respectfully in temple premises"]),
                "Free cancellation up to 48 hours before trip.",
                json.dumps([
                    {"day": 1, "title": "Sacred Center & Virupaksha", "description": "Arrival, Hemakuta hill sunset, and evening Aarti at Virupaksha temple."},
                    {"day": 2, "title": "Royal Center & Vittala Temple", "description": "Stone Chariot, musical pillars, Queen's Bath, and Lotus Mahal."},
                    {"day": 3, "title": "Anegundi & Sanapur Lake", "description": "Coracle boat ride, cliff jump, and chill cafes in Anegundi."},
                    {"day": 4, "title": "Matanga Sunrise & Departure", "description": "Sunrise hike up Matanga hill, breakfast, and departure."}
                ]),
                4,
                16,
                8,
                1, 0, 1,
                "PUBLISHED",
                4,
                now, now
            ),
            (
                "pkg_lonavala_camp",
                "Lonavala & Rajmachi Weekend Glamping",
                "Lonavala",
                "Weekend Getaways",
                "Quick weekend getaway from Pune/Mumbai: lakeside luxury tents, barbecue, campfire, night trek, and waterfall trails.",
                json.dumps(["Lakeside glamping tents with cots", "Live barbecue and acoustic bonfire", "Night jungle trail", "Tiger point viewpoint"]),
                "https://images.unsplash.com/photo-1504280390367-361c6d9f38f4?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1504280390367-361c6d9f38f4?w=800&auto=format&fit=crop&q=80"]),
                3299,
                2799,
                2,
                1,
                json.dumps(["1 Night glamping accommodation", "Unlimited barbecue, dinner, and breakfast", "Bonfire session", "Trek guide"]),
                json.dumps(["Personal transfers to campsite"]),
                json.dumps(["Bring warm clothes for cold nights"]),
                "Full refund if cancelled 48h prior.",
                json.dumps([
                    {"day": 1, "title": "Check-in, Lake Activities & Campfire", "description": "Arrive by 4 PM, high tea, kayaking on lake, evening barbecue, and bonfire."},
                    {"day": 2, "title": "Sunrise Walk & Fort Trail", "description": "Morning breakfast, trek to viewpoints, checkout by 11 AM."}
                ]),
                2,
                30,
                19,
                0, 1, 1,
                "PUBLISHED",
                1,
                now, now
            ),
            (
                "pkg_tadoba_wildlife",
                "Tadoba Tiger Reserve Safari Expedition",
                "Tadoba",
                "Nature & Wildlife",
                "Deep forest jeep safaris into Maharashtra's premier tiger reserve with naturalists, resort stay, and tribal village walks.",
                json.dumps(["3 Open Gypsy Jungle Safaris (Core + Buffer)", "Naturalist guide on all drives", "Forest resort with swimming pool", "Wildlife photography workshop"]),
                "https://images.unsplash.com/photo-1534567153574-2b12153a87f0?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1534567153574-2b12153a87f0?w=800&auto=format&fit=crop&q=80"]),
                12999,
                11499,
                3,
                2,
                json.dumps(["2 Nights jungle resort stay", "All meals (Veg/Non-veg buffet)", "3 Forest safari permits & Gypsy charges", "Guide fees"]),
                json.dumps(["Travel to Nagpur/Chandrapur", "Camera fees levied by forest department"]),
                json.dumps(["Strict wildlife safari code: no bright clothing, maintain silence"]),
                "Safari permits are non-refundable as per forest department rules.",
                json.dumps([
                    {"day": 1, "title": "Arrival & Afternoon Buffer Safari", "description": "Transfer from Nagpur, resort check-in, afternoon safari in buffer zone."},
                    {"day": 2, "title": "Core Safari & Night Trail", "description": "Early morning core gate safari, afternoon rest, evening nature trail."},
                    {"day": 3, "title": "Morning Core Drive & Departure", "description": "Final morning safari, hearty breakfast, checkout."}
                ]),
                4,
                12,
                6,
                1, 0, 1,
                "PUBLISHED",
                5,
                now, now
            ),
            (
                "pkg_bali_escape",
                "Bali Tropical Island Discovery & Waterfalls",
                "Bali",
                "International Trips",
                "Explore Ubud rainforests, rice terraces, Nusa Penida island, cliffside beach clubs in Canggu, and sacred sea temples.",
                json.dumps(["Ubud jungle swing & Tegallalang terraces", "Nusa Penida Kelingking cliff tour", "Tanah Lot sunset temple", "Uluwatu Kecak fire dance"]),
                "https://images.unsplash.com/photo-1537996194471-e657df975ab4?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1537996194471-e657df975ab4?w=800&auto=format&fit=crop&q=80"]),
                34999,
                29999,
                6,
                5,
                json.dumps(["5 Nights 4-star boutique villa stay", "Daily floating/villa breakfast", "Private AC car & English speaking driver", "Nusa Penida fast boat & tour", "SIM card"]),
                json.dumps(["International flights", "Indonesia Visa on Arrival ($35)", "Lunch & Dinners"]),
                json.dumps(["Passport must be valid for at least 6 months"]),
                "Free cancellation up to 14 days before trip.",
                json.dumps([
                    {"day": 1, "title": "Arrival & Ubud Check-in", "description": "Airport pickup, transfer to Ubud jungle resort, welcome dinner."},
                    {"day": 2, "title": "Ubud Highlights & Waterfalls", "description": "Tegallalang rice terrace, jungle swing, and Tegenungan waterfall."},
                    {"day": 3, "title": "Nusa Penida Island Tour", "description": "Speedboat to Nusa Penida, visit Kelingking T-Rex cliff, Angel Billabong, and Broken beach."},
                    {"day": 4, "title": "Seminyak & Tanah Lot", "description": "Transfer to Seminyak, beach clubs, and sunset at Tanah Lot temple."},
                    {"day": 5, "title": "Uluwatu Cliff & Kecak Dance", "description": "Padang Padang beach, Uluwatu cliff temple, and fire dance at sunset."},
                    {"day": 6, "title": "Souvenirs & Departure", "description": "Coffee plantation tour, duty free shopping, airport transfer."}
                ]),
                2,
                15,
                9,
                1, 1, 1,
                "PUBLISHED",
                7,
                now, now
            )
        ]
        
        for p in packages_data:
            c.execute("""
            INSERT OR REPLACE INTO packages (
                id, title, destination, category, description, highlights_json,
                cover_image_url, gallery_json, price_inr, discounted_price_inr,
                duration_days, duration_nights, inclusions_json, exclusions_json,
                terms_json, cancellation_policy, itinerary_json, min_group_size,
                max_group_size, booked_count, is_featured, is_trending, is_recommended,
                status, booking_deadline_days, created_at, updated_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, p)

            # Insert sample departures
            c.execute("""
            INSERT OR REPLACE INTO package_departures (id, package_id, departure_date, available_slots, total_capacity, status)
            VALUES (?, ?, ?, ?, ?, 'AVAILABLE')
            """, (f"dep_{p[0]}_1", p[0], "2026-11-28", max(2, p[18] - p[19]), p[18]))
            c.execute("""
            INSERT OR REPLACE INTO package_departures (id, package_id, departure_date, available_slots, total_capacity, status)
            VALUES (?, ?, ?, ?, ?, 'AVAILABLE')
            """, (f"dep_{p[0]}_2", p[0], "2026-12-15", p[18], p[18]))

    # 2. Seed Activities
    act_count = c.execute("SELECT COUNT(*) FROM activities").fetchone()[0]
    if act_count == 0:
        activities_data = [
            (
                "act_scuba_goa",
                "Scuba Diving & Underwater Video at Grand Island",
                "Scuba diving",
                "Grand Island, Goa",
                "Goa",
                "4 Hours",
                2499,
                1999,
                4.9,
                "Beginner Friendly",
                "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800&auto=format&fit=crop&q=80"]),
                "Dive into Arabian Sea waters with certified PADI instructors. Includes boat cruise, safety briefing, full dive gear, and HD underwater video/photos.",
                json.dumps(["Certified PADI dive master", "Full underwater video & photos", "Boat ride with dolphin sighting", "Snacks & refreshments"]),
                json.dumps(["Dive equipment", "Life jacket", "Safety training", "Digital photos"]),
                1, 1, "pkg_goa_group",
                "ADMIN_MANAGED",
                12,
                json.dumps(["08:30 AM", "11:30 AM"]),
                "PUBLISHED",
                now
            ),
            (
                "act_kalu_trek",
                "Kalu Waterfall Extreme Canyon Trek & Rappelling",
                "Trekking",
                "Malshej Ghat",
                "Malshej Ghat",
                "6 Hours",
                1899,
                1599,
                4.8,
                "Moderate",
                "https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1432405972618-c60b0225b8f9?w=800&auto=format&fit=crop&q=80"]),
                "Trek to Maharashtra's highest waterfall canyon in the Sahyadris. Includes river crossing, misty trails, and rappelling under expert mountaineers.",
                json.dumps(["Trek to 1,200ft waterfall gorge", "Expert mountaineers & safety ropes", "Forest trail & stream crossing", "Hearty local village lunch"]),
                json.dumps(["Technical gear", "Trek leader", "Breakfast & lunch", "First aid"]),
                1, 1, None,
                "ADMIN_MANAGED",
                20,
                json.dumps(["06:00 AM"]),
                "PUBLISHED",
                now
            ),
            (
                "act_malvan_watersports",
                "Malvan Tsunami Island Watersports Combo",
                "Water sports",
                "Tarkarli / Malvan",
                "Malvan",
                "3 Hours",
                1699,
                1399,
                4.7,
                "Easy",
                "https://images.unsplash.com/photo-1559827291-72ee739d0d9a?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1559827291-72ee739d0d9a?w=800&auto=format&fit=crop&q=80"]),
                "5-in-1 thrills: Parasailing with sea dip, Jetski, Banana ride, Bumper tube ride, and Speedboat cruise.",
                json.dumps(["Parasailing with speed dip", "Jetski with instructor", "Banana boat ride", "Life jackets & insurance"]),
                json.dumps(["5 Water sports rides", "Life jackets", "Guide"]),
                1, 1, None,
                "EXTERNALLY_VERIFIED",
                15,
                json.dumps(["09:00 AM", "01:00 PM", "03:30 PM"]),
                "PUBLISHED",
                now
            ),
            (
                "act_pawna_glamping",
                "Pawna Lake Luxury Glamping & Night Stargazing",
                "Camping",
                "Pawna Lake, Pune",
                "Lonavala",
                "Overnight",
                1499,
                1199,
                4.6,
                "Easy",
                "https://images.unsplash.com/photo-1510312305653-8ed496efae75?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1510312305653-8ed496efae75?w=800&auto=format&fit=crop&q=80"]),
                "Waterfront camping with weather-proof tents, live barbecue, acoustic singing by campfire, and morning kayaking.",
                json.dumps(["Lakeside camp with mattress & blankets", "Evening snacks & barbecue", "Campfire & music", "Kayaking session"]),
                json.dumps(["Tent stay", "Dinner & breakfast", "Sports kit"]),
                1, 1, "pkg_lonavala_camp",
                "ADMIN_MANAGED",
                25,
                json.dumps(["Check-in 04:00 PM"]),
                "PUBLISHED",
                now
            ),
            (
                "act_kolad_rafting",
                "Kundalika River White Water Rafting",
                "Adventure activities",
                "Kolad, Maharashtra",
                "Kolad",
                "3.5 Hours",
                2199,
                1799,
                4.9,
                "Moderate",
                "https://images.unsplash.com/photo-1518457607834-6e8d80c183c5?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1518457607834-6e8d80c183c5?w=800&auto=format&fit=crop&q=80"]),
                "Raft through 12 km of thrilling Grade II & III rapids on the dam-fed Kundalika river. The only 365-day river rafting in South India.",
                json.dumps(["12 km continuous rapid rafting", "Certified river rescue guide", "High buoyancy life jackets & helmets"]),
                json.dumps(["Rafting equipment", "Safety brief", "Guide"]),
                1, 1, None,
                "ADMIN_MANAGED",
                18,
                json.dumps(["08:15 AM"]),
                "PUBLISHED",
                now
            ),
            (
                "act_goa_heritage_walk",
                "Fontainhas Latin Quarter & Old Goa Heritage Walk",
                "Heritage walks",
                "Panjim, Goa",
                "Goa",
                "2.5 Hours",
                899,
                699,
                4.8,
                "Easy",
                "https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800&auto=format&fit=crop&q=80",
                json.dumps(["https://images.unsplash.com/photo-1582510003544-4d00b7f74220?w=800&auto=format&fit=crop&q=80"]),
                "Walk through vibrant 18th-century Portuguese streets, heritage villas, art galleries, and taste authentic Goan Bebinca at a 100-year-old bakery.",
                json.dumps(["Local historian storyteller", "Traditional bakery tasting", "Ancient wishing well & chapel"]),
                json.dumps(["Guide narration", "Bakery tasting sample"]),
                1, 1, "pkg_goa_group",
                "ADMIN_MANAGED",
                15,
                json.dumps(["08:30 AM", "04:30 PM"]),
                "PUBLISHED",
                now
            )
        ]

        for a in activities_data:
            c.execute("""
            INSERT OR REPLACE INTO activities (
                id, title, category, location, destination, duration, price_inr,
                discounted_price_inr, rating, difficulty, image_url, gallery_json,
                description, highlights_json, inclusions_json, is_group_booking,
                is_standalone, linked_package_id, availability_type, available_slots,
                schedules_json, status, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, a)

    # 3. Seed Community Posts
    post_count = c.execute("SELECT COUNT(*) FROM community_posts").fetchone()[0]
    if post_count == 0:
        posts_data = [
            (
                "post_101",
                "user_akash",
                "Akash Wanve",
                "@akash_explorer",
                "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80",
                1,
                "CAROUSEL",
                "Sunrise from the top of Matanga Hill in Hampi. The boulder-strewn ruins look straight out of another era! Booked the Hampi Heritage package through RoamingIQ and the historian guide made all the difference. #HampiDiaries #RoamingIQ #IncredibleIndia",
                json.dumps([
                    "https://images.unsplash.com/photo-1600100397608-f010f44e1e31?w=800&auto=format&fit=crop&q=80",
                    "https://images.unsplash.com/photo-1590523741831-ab7e8b8f9c7f?w=800&auto=format&fit=crop&q=80"
                ]),
                "Hampi",
                "pkg_hampi_heritage",
                "Hampi UNESCO Ruins & Boulder Expedition",
                json.dumps(["HampiDiaries", "RoamingIQ", "IncredibleIndia", "HeritageTrek"]),
                48,
                9,
                0,
                "ACTIVE",
                now - 86400
            ),
            (
                "post_102",
                "user_neha",
                "Neha Sharma",
                "@neha_travels",
                "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=150&auto=format&fit=crop&q=80",
                1,
                "PHOTO",
                "First time scuba diving at Grand Island, Goa! Was super nervous at first but the instructor was incredible. Spotted sea turtles and clownfish! 🌊🤿 #ScubaGoa #RoamingIQExperiences #TravelCommunity",
                json.dumps([
                    "https://images.unsplash.com/photo-1544551763-46a013bb70d5?w=800&auto=format&fit=crop&q=80"
                ]),
                "Goa",
                "pkg_goa_group",
                "Goa Sun, Sand & Social Group Trip",
                json.dumps(["ScubaGoa", "RoamingIQExperiences", "TravelCommunity", "OceanVibes"]),
                72,
                14,
                0,
                "ACTIVE",
                now - 43200
            ),
            (
                "post_103",
                "user_rohan",
                "Rohan Kulkarni",
                "@rohan_trails",
                "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?w=150&auto=format&fit=crop&q=80",
                1,
                "PHOTO",
                "Weekend lakeside camping at Pawna! Bonfire, acoustic guitar sessions, and waking up to misty water. Perfect recharge before Monday. 🏕️🔥",
                json.dumps([
                    "https://images.unsplash.com/photo-1510312305653-8ed496efae75?w=800&auto=format&fit=crop&q=80"
                ]),
                "Lonavala",
                "pkg_lonavala_camp",
                "Lonavala & Rajmachi Weekend Glamping",
                json.dumps(["PawnaCamping", "WeekendGetaway", "MaharashtraTravel"]),
                34,
                5,
                0,
                "ACTIVE",
                now - 18000
            )
        ]

        for p in posts_data:
            c.execute("""
            INSERT OR REPLACE INTO community_posts (
                id, user_id, author_name, author_handle, author_avatar, is_verified_traveller,
                post_type, caption, media_urls_json, destination_tag, package_tag_id,
                package_tag_title, hashtags_json, likes_count, comments_count, is_reported,
                status, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, p)

        # Seed sample comments
        c.execute("""
        INSERT OR REPLACE INTO post_comments (id, post_id, user_id, author_name, author_avatar, is_verified_traveller, comment_text, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """, (
            "comm_1", "post_101", "user_neha", "Neha Sharma",
            "https://images.unsplash.com/photo-1494790108377-be9c29b29330?w=150&auto=format&fit=crop&q=80",
            1, "Matanga hill sunrise is unmatched! Did you also do the coracle boat ride at Sanapur?", now - 80000
        ))
        c.execute("""
        INSERT OR REPLACE INTO post_comments (id, post_id, user_id, author_name, author_avatar, is_verified_traveller, comment_text, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        """, (
            "comm_2", "post_101", "user_akash", "Akash Wanve",
            "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80",
            1, "Yes! The coracle boat ride at sunset was incredible. Highly recommend doing both!", now - 75000
        ))

    # 4. Seed Group Trips
    gt_count = c.execute("SELECT COUNT(*) FROM group_trips").fetchone()[0]
    if gt_count == 0:
        c.execute("""
        INSERT OR REPLACE INTO group_trips (id, package_id, trip_title, destination, departure_date, max_capacity, confirmed_count, announcements_json, status, created_at)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'CONFIRMED', ?)
        """, (
            "gt_goa_nov",
            "pkg_goa_group",
            "Goa Sun & Sand Explorer Batch #14",
            "Goa",
            "2026-11-28",
            24,
            14,
            json.dumps([
                {"id": "ann_1", "title": "Trip WhatsApp Group & Coordinator Assigned", "body": "Welcome everyone! Trip leader Vikram has been assigned. Please ensure you carry a valid photo ID.", "timestamp": "2 days ago"},
                {"id": "ann_2", "title": "Packing List & Pickup Points", "description": "Meetup at Dabolim Airport Gate 2 at 12:30 PM or Mapusa Bus Terminal at 1:30 PM.", "timestamp": "Yesterday"}
            ]),
            now
        ))

        # Add member
        c.execute("""
        INSERT OR REPLACE INTO group_trip_members (group_trip_id, user_id, user_name, user_avatar, booking_id, joined_at)
        VALUES (?, ?, ?, ?, ?, ?)
        """, (
            "gt_goa_nov",
            "user_akash",
            "Akash Wanve",
            "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80",
            "RIQ781294",
            now - 86400
        ))

        c.execute("""
        INSERT OR REPLACE INTO group_trip_messages (id, group_trip_id, sender_id, sender_name, sender_avatar, message_text, media_url, created_at)
        VALUES (?, ?, ?, ?, ?, ?, '', ?)
        """, (
            "gt_msg_1",
            "gt_goa_nov",
            "user_akash",
            "Akash Wanve",
            "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=150&auto=format&fit=crop&q=80",
            "Hey everyone! Excited for the Goa trip. Who else is flying from Mumbai/Pune?",
            now - 50000
        ))


def stable_hash(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()

def cache_get(key: str):
    now = time.time()
    with connect() as c:
        row = c.execute(
            "SELECT response_json, expires_at FROM research_cache WHERE cache_key=?",
            (key,)
        ).fetchone()
        if not row:
            return None
        if row["expires_at"] <= now:
            c.execute("DELETE FROM research_cache WHERE cache_key=?", (key,))
            return None
        try:
            return json.loads(row["response_json"])
        except (json.JSONDecodeError, ValueError):
            return None

def cache_set(key: str, value: any, ttl: int):
    now = time.time()
    with connect() as c:
        c.execute(
            "INSERT OR REPLACE INTO research_cache VALUES(?,?,?,?)",
            (key, json.dumps(value, ensure_ascii=False), now, now + max(1, ttl))
        )

def log_usage(route: str, status: str, query: str = "", cache_hit: bool = False, model: str = "", duration_ms: int = 0):
    with connect() as c:
        c.execute(
            "INSERT INTO usage_events(created_at, route, cache_hit, model, status, query_hash, duration_ms) VALUES(?,?,?,?,?,?,?)",
            (time.time(), route, int(cache_hit), model, status, stable_hash(query) if query else None, max(0, duration_ms))
        )

def rate_limit(client_key: str, limit: int, window_seconds: int = 60) -> bool:
    """
    Atomic database-backed fixed-window rate limiter using the existing `request_windows` table.
    Consistent across multiple horizontally scaled Cloud Run instances via PostgreSQL upsert.
    """
    now = time.time()
    effective_limit = max(1, int(limit))
    effective_window = max(1, int(window_seconds))
    cutoff = now - effective_window

    with connect_write_tx() as c:
        row = c.execute(
            """
            INSERT INTO request_windows (client_key, window_start, request_count)
            VALUES (?, ?, 1)
            ON CONFLICT (client_key) DO UPDATE
            SET request_count = CASE
                    WHEN request_windows.window_start <= ? THEN 1
                    ELSE request_windows.request_count + 1
                END,
                window_start = CASE
                    WHEN request_windows.window_start <= ? THEN ?
                    ELSE request_windows.window_start
                END
            RETURNING request_count
            """,
            (client_key, now, cutoff, cutoff, now),
        ).fetchone()
        count = int(row[0]) if row is not None else 1
        return count <= effective_limit
