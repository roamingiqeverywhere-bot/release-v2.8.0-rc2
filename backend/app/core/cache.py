import time
import threading
from typing import Any, Optional, Dict

class SimpleTtlCache:
    """
    Thread-safe in-memory cache with TTL expiration and metrics.
    """
    def __init__(self, default_ttl: int = 3600):
        self.default_ttl = default_ttl
        self._cache: Dict[str, Dict[str, Any]] = {}
        self._lock = threading.Lock()
        self.hits = 0
        self.misses = 0

    def get(self, key: str) -> Optional[Any]:
        with self._lock:
            record = self._cache.get(key)
            if not record:
                self.misses += 1
                return None
            if time.time() > record["expires_at"]:
                del self._cache[key]
                self.misses += 1
                return None
            self.hits += 1
            return record["value"]

    def set(self, key: str, value: Any, ttl: Optional[int] = None) -> None:
        duration = ttl if ttl is not None else self.default_ttl
        with self._lock:
            self._cache[key] = {
                "value": value,
                "expires_at": time.time() + duration,
                "created_at": time.time()
            }

    def clear(self) -> int:
        with self._lock:
            count = len(self._cache)
            self._cache.clear()
            return count

    def stats(self) -> Dict[str, Any]:
        with self._lock:
            now = time.time()
            valid_keys = [k for k, v in self._cache.items() if v["expires_at"] > now]
            return {
                "active_items": len(valid_keys),
                "total_entries": len(self._cache),
                "hits": self.hits,
                "misses": self.misses,
                "hit_ratio": round(self.hits / max(1, self.hits + self.misses), 2)
            }

cache = SimpleTtlCache()
