import logging
import threading
import time
from typing import Optional, Tuple

from .config import settings
from .db import connect_write_tx, is_production_environment

logger = logging.getLogger(__name__)


class RateLimiterUnavailableError(RuntimeError):
    """Raised when the database-backed rate-limit store is unreachable under fail-closed policy."""


class DatabaseRateLimiter:
    """
    PostgreSQL-backed (and SQLite-compatible) global rate limiter backed by the existing
    `request_windows` table (provisioned in Migration 001; zero runtime DDL).

    Properties:
      - Atomic `INSERT ... ON CONFLICT (client_key) DO UPDATE ... RETURNING request_count`
        ensuring exact cross-instance consistency across horizontally scaled Cloud Run containers.
      - Namespaced client keys so per-user chat, per-IP chat, and hourly Gemini quotas
        never collide.
      - Automatic window expiration reset (`window_start <= now - window_seconds`).
      - Configurable fail-closed behavior (strictly enabled for paid Gemini quotas so a DB
        outage can never result in unthrottled paid API spend).
      - Throttled, safe background-free cleanup of expired `request_windows` rows.
    """

    def __init__(
        self,
        namespace: str,
        limit_per_minute: int = 60,
        window_seconds: int = 60,
        fail_closed: bool = True,
        cleanup_max_age_seconds: int = 7200,
    ):
        self.namespace = namespace.strip(":")
        self.limit = max(1, int(limit_per_minute))
        self.window_seconds = max(1, int(window_seconds))
        self.fail_closed = fail_closed
        self.cleanup_max_age_seconds = max(self.window_seconds * 2, int(cleanup_max_age_seconds))
        self._cleanup_lock = threading.Lock()
        self._last_cleanup_at: float = 0.0

    def _scoped_key(self, client_id: str) -> str:
        raw = str(client_id or "unknown").strip()
        scoped = f"{self.namespace}:{raw}"
        # Fit safely within VARCHAR(128) on PostgreSQL
        if len(scoped) > 128:
            import hashlib
            digest = hashlib.sha256(raw.encode("utf-8")).hexdigest()[:32]
            scoped = f"{self.namespace}:h:{digest}"
        return scoped

    def check_and_increment(
        self,
        client_id: str,
        limit: Optional[int] = None,
        window_seconds: Optional[int] = None,
        now_override: Optional[float] = None,
    ) -> Tuple[bool, bool]:
        """
        Atomically evaluates and increments the global counter for `client_id`.
        Returns `(allowed, backend_unavailable)`:
          - `(True, False)`  -> within limit
          - `(False, False)` -> limit exceeded (HTTP 429)
          - `(False, True)`  -> database unavailable and fail_closed=True (HTTP 503)
          - `(True, True)`   -> database unavailable and fail_closed=False (best-effort fail-open)
        """
        effective_limit = max(1, int(limit if limit is not None else self.limit))
        effective_window = max(1, int(window_seconds if window_seconds is not None else self.window_seconds))
        now = float(now_override) if now_override is not None else time.time()
        cutoff = now - effective_window
        scoped_key = self._scoped_key(client_id)

        try:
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
                    (scoped_key, now, cutoff, cutoff, now),
                ).fetchone()
                current_count = int(row[0]) if row is not None else 1
        except Exception as exc:
            logger.error(
                "Global rate-limiter DB error for namespace='%s' key='%s' (fail_closed=%s): %s",
                self.namespace,
                scoped_key,
                self.fail_closed,
                exc,
            )
            must_fail_closed = self.fail_closed or is_production_environment()
            return (not must_fail_closed, True)

        self._maybe_cleanup_expired(now)
        return (current_count <= effective_limit, False)

    def is_allowed(
        self,
        client_id: str,
        limit: Optional[int] = None,
        window_seconds: Optional[int] = None,
        now_override: Optional[float] = None,
    ) -> bool:
        allowed, _ = self.check_and_increment(
            client_id=client_id,
            limit=limit,
            window_seconds=window_seconds,
            now_override=now_override,
        )
        return allowed

    def cleanup_expired(
        self,
        max_age_seconds: Optional[int] = None,
        now_override: Optional[float] = None,
    ) -> int:
        """Safely deletes expired `request_windows` rows older than `max_age_seconds`."""
        age = max(60, int(max_age_seconds if max_age_seconds is not None else self.cleanup_max_age_seconds))
        now = float(now_override) if now_override is not None else time.time()
        threshold = now - age
        try:
            with connect_write_tx() as c:
                cur = c.execute(
                    "DELETE FROM request_windows WHERE client_key LIKE ? AND window_start < ?",
                    (f"{self.namespace}:%", threshold),
                )
                return int(getattr(cur, "rowcount", 0) or 0)
        except Exception as exc:
            logger.warning("Expired rate-limit cleanup skipped for '%s': %s", self.namespace, exc)
            return 0

    def _maybe_cleanup_expired(self, now: float) -> None:
        interval = max(30, int(getattr(settings, "RATE_LIMIT_CLEANUP_INTERVAL_SECONDS", 300)))
        if (now - self._last_cleanup_at) < interval:
            return
        if not self._cleanup_lock.acquire(blocking=False):
            return
        try:
            if (now - self._last_cleanup_at) >= interval:
                self._last_cleanup_at = now
                self.cleanup_expired(now_override=now)
        finally:
            self._cleanup_lock.release()

    def reset(self, client_id: str = "") -> None:
        """Clears persisted window counters (primarily for isolated tests and admin quota resets)."""
        try:
            with connect_write_tx() as c:
                if client_id:
                    c.execute(
                        "DELETE FROM request_windows WHERE client_key = ?",
                        (self._scoped_key(client_id),),
                    )
                else:
                    c.execute(
                        "DELETE FROM request_windows WHERE client_key LIKE ?",
                        (f"{self.namespace}:%",),
                    )
        except Exception:
            # In tests where DB has not yet been initialized, ignore gracefully
            pass


# Preserve legacy symbol name for backwards compatibility with any direct imports
SlidingWindowRateLimiter = DatabaseRateLimiter

rate_limiter = DatabaseRateLimiter(
    namespace="api",
    limit_per_minute=60,
    window_seconds=60,
    fail_closed=False,
    cleanup_max_age_seconds=600,
)
chat_rate_limiter = DatabaseRateLimiter(
    namespace="chat",
    limit_per_minute=20,
    window_seconds=60,
    fail_closed=True,
    cleanup_max_age_seconds=600,
)
gemini_quota_limiter = DatabaseRateLimiter(
    namespace="gemini_hr",
    limit_per_minute=60,
    window_seconds=3600,
    fail_closed=True,
    cleanup_max_age_seconds=7200,
)
