"""Opt-in, admin-only Geoapify POI pilot; never creates inventory or bookings."""
import asyncio
import datetime as dt
import json
import math
import os
import threading
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import HTTPRedirectHandler, Request, build_opener

BASE_URL = "https://api.geoapify.com/v2/places"
ATTRIBUTION = [
    {"label": "Powered by Geoapify", "url": "https://www.geoapify.com/"},
    {"label": "© OpenStreetMap contributors", "url": "https://www.openstreetmap.org/copyright"},
]
DAILY_PILOT_LIMIT = 100  # Per process, not a distributed account quota.
MAX_RESULTS = 20  # One Places credit per 20 results under the current plan.
RADIUS_METRES = 10000
MAX_RESPONSE_BYTES = 1_000_000


class _NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None  # Never forward credentials to an unexpected host.


def _coordinates(latitude, longitude):
    try:
        if isinstance(latitude, bool) or isinstance(longitude, bool):
            return None
        lat, lon = float(latitude), float(longitude)
        if not (math.isfinite(lat) and math.isfinite(lon)) or not (-90 <= lat <= 90 and -180 <= lon <= 180):
            return None
        if lat == lon == 0:
            return None
        return lat, lon
    except (ValueError, TypeError, OverflowError):
        return None


def _safe_text(value, length=250):
    return value.strip()[:length] if isinstance(value, str) else ""


def _fetch_places(key, lat, lon):
    # Do not log URL, exceptions, or headers: Geoapify authenticates via a query parameter.
    params = urlencode({
        "categories": "tourism.sights,entertainment.museum",
        "filter": f"circle:{lon},{lat},{RADIUS_METRES}",
        "bias": f"proximity:{lon},{lat}",
        "limit": MAX_RESULTS,
        "apiKey": key,
    })
    request = Request(f"{BASE_URL}?{params}", headers={"Accept": "application/json", "User-Agent": "RoamingIQ-Places-Pilot/1.0"})
    with build_opener(_NoRedirect()).open(request, timeout=5) as response:
        body = response.read(MAX_RESPONSE_BYTES + 1)
    if len(body) > MAX_RESPONSE_BYTES:
        raise ValueError("Places response exceeded limit")
    return json.loads(body)


def _normalize(payload):
    if not isinstance(payload, dict) or not isinstance(payload.get("features"), list):
        raise ValueError("Invalid Places response")
    results, seen = [], set()
    for feature in payload["features"][:MAX_RESULTS]:
        if not isinstance(feature, dict) or not isinstance(feature.get("properties"), dict):
            continue
        p = feature["properties"]
        ident, name = _safe_text(p.get("place_id"), 512), _safe_text(p.get("name"))
        coordinates = _coordinates(p.get("lat"), p.get("lon"))
        if not ident or not name or not coordinates or ident in seen:
            continue
        seen.add(ident)
        lat, lon = coordinates
        categories = p.get("categories")
        results.append({
            "id": ident, "name": name, "latitude": lat, "longitude": lon,
            "address": _safe_text(p.get("formatted"), 500),
            "categories": [_safe_text(c, 100) for c in categories[:30] if isinstance(c, str)] if isinstance(categories, list) else [],
            "provider": "geoapify", "availability_state": "DISCOVERY_ONLY",
            "is_bookable_here": False,
        })
    return results


class GeoapifyPlacesPilot:
    def __init__(self):
        self._lock = threading.Lock()
        self._day = None
        self._used = 0
        self._last_request = None

    def readiness(self):
        if os.environ.get("GEOAPIFY_PILOT_ENABLED", "").strip().lower() != "true":
            return "DISABLED"
        if not os.environ.get("GEOAPIFY_API_KEY", "").strip():
            return "MISSING_CREDENTIAL"
        return "PILOT_CONFIGURED_NOT_VERIFIED"

    def _claim(self):
        with self._lock:
            day = dt.datetime.now(dt.timezone.utc).date()
            if day != self._day:
                self._day, self._used = day, 0
            if self._used >= DAILY_PILOT_LIMIT:
                return "PILOT_LIMIT_REACHED"
            now = time.monotonic()
            if self._last_request is not None and now - self._last_request < 1:
                return "PILOT_RATE_LIMITED"
            self._last_request = now
            self._used += 1
            return None

    @staticmethod
    def _result(status, places=None):
        return {"status": status, "provider": "geoapify", "places": places or [],
                "attribution": ATTRIBUTION, "booking_supported": False,
                "note": "Discovery only. No rates, availability, reservations or payments; retain the curated RoamingIQ catalogue."}

    async def nearby(self, latitude, longitude):
        state = self.readiness()
        if state != "PILOT_CONFIGURED_NOT_VERIFIED":
            return self._result(state)
        coordinates = _coordinates(latitude, longitude)
        if not coordinates:
            return self._result("NO_VERIFIED_COORDINATES")
        key = os.environ.get("GEOAPIFY_API_KEY", "").strip()
        if not key:
            return self._result("MISSING_CREDENTIAL")
        limiter = self._claim()
        if limiter:
            return self._result(limiter)
        try:
            payload = await asyncio.to_thread(_fetch_places, key, *coordinates)
            return self._result("SUCCESS", _normalize(payload))
        except HTTPError as error:
            status = "UPSTREAM_RATE_LIMITED" if error.code == 429 else "UPSTREAM_UNAVAILABLE"
            error.close()
            return self._result(status)
        except (URLError, OSError, ValueError, TypeError):
            return self._result("UPSTREAM_UNAVAILABLE")


geoapify_places_pilot = GeoapifyPlacesPilot()
