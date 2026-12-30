#!/usr/bin/env python3
"""
RoamingIQ API Smoke Test Script (Step 6.5).

Usage:
  BASE_URL=https://your-backend.example.com python3 backend/scripts/smoke_test.py
  # Or run against local FastAPI ASGI app in-process without a live server:
  python3 backend/scripts/smoke_test.py --local
"""

import argparse
import json
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Tuple
from urllib.parse import urlencode

BACKEND_DIR = Path(__file__).resolve().parent.parent
REPO_ROOT = BACKEND_DIR.parent
for p in (str(REPO_ROOT), str(BACKEND_DIR)):
    if p not in sys.path:
        sys.path.insert(0, p)


def _http_get(url: str) -> Tuple[int, str]:
    req = urllib.request.Request(url, headers={"Accept": "application/json"}, method="GET")
    try:
        with urllib.request.urlopen(req, timeout=15) as resp:
            return resp.status, resp.read().decode("utf-8", errors="replace")
    except urllib.error.HTTPError as exc:
        return exc.code, exc.read().decode("utf-8", errors="replace")


def run_remote_smoke(base_url: str) -> int:
    base = base_url.rstrip("/")
    checks = [
        ("GET /api/v1/health", f"{base}/api/v1/health", (200,)),
        ("GET /api/v1/destinations", f"{base}/api/v1/destinations?limit=5", (200,)),
        ("GET /api/v1/destinations/catalog", f"{base}/api/v1/destinations/catalog?page=1&limit=10", (200,)),
        ("GET /api/v1/packages", f"{base}/api/v1/packages", (200,)),
        ("GET /api/v1/activities", f"{base}/api/v1/activities", (200,)),
        ("GET /api/v1/community/posts", f"{base}/api/v1/community/posts", (200,)),
        ("GET /api/v1/payments/credentials-status", f"{base}/api/v1/payments/credentials-status", (200,)),
        ("GET /api/v1/payments/paypur/readiness", f"{base}/api/v1/payments/paypur/readiness", (200,)),
        ("GET /api/v1/payments/paypur/status (unauth blocked)", f"{base}/api/v1/payments/paypur/status/release-check", (401, 403)),
        ("GET /api/v1/support/threads (unauth blocked)", f"{base}/api/v1/support/threads", (401, 403)),
        ("GET /api/v1/ai/saved-trips (unauth blocked)", f"{base}/api/v1/ai/saved-trips", (401, 403)),
    ]
    failed = 0
    for label, url, expected in checks:
        try:
            code, body = _http_get(url)
            ok = code in expected
            status_tag = "PASS" if ok else "FAIL"
            print(f"[{status_tag}] {label} -> HTTP {code}")
            if not ok:
                failed += 1
        except Exception as exc:
            print(f"[FAIL] {label} -> {exc}")
            failed += 1
    # Exercise the same curated place-search and public-guide routes used by the website.
    # The guide request is derived from a real destination returned by the search response.
    search_url = f"{base}/api/v1/destinations/places/search?{urlencode({'q': 'Goa', 'limit': 10})}"
    try:
        started = time.monotonic()
        code, body = _http_get(search_url)
        payload = json.loads(body) if body else {}
        results = payload.get("results") if isinstance(payload, dict) else None
        destination = next(
            (item for item in results or [] if isinstance(item, dict) and item.get("type") == "destination" and item.get("id")),
            None,
        )
        ok = code == 200 and payload.get("status") == "SUCCESS" and destination is not None and (
            destination.get("name", "").casefold() == "goa"
            and all("guide" not in item and "destination" not in item for item in results)
        )
        print(f"[{'PASS' if ok else 'FAIL'}] GET /api/v1/destinations/places/search?q=Goa -> HTTP {code}; results={len(results or [])} seconds={time.monotonic()-started:.2f}")
        if not ok:
            failed += 1
        else:
            guide_url = f"{base}/api/v1/destinations/guides/public/{destination['id']}"
            guide_code, guide_body = _http_get(guide_url)
            guide_payload = json.loads(guide_body) if guide_body else {}
            guide_ok = guide_code == 200 and guide_payload.get("status") == "SUCCESS" and isinstance(guide_payload.get("guide"), dict)
            print(f"[{'PASS' if guide_ok else 'FAIL'}] GET /api/v1/destinations/guides/public/{{id}} -> HTTP {guide_code}")
            if not guide_ok:
                failed += 1
    except Exception as exc:
        print(f"[FAIL] destination search/public guide flow -> {exc}")
        failed += 1
    return 1 if failed else 0


def run_local_smoke() -> int:
    import asyncio
    from backend.app.core.db import init_db
    from backend.app.main import health
    from backend.app.api.endpoints.destinations import list_destinations_catalog
    from backend.app.api.endpoints.support import list_support_threads
    from backend.app.services.ai_planner_service import AiItineraryRequest, ai_planner_service

    init_db()

    async def _checks():
        h = await health()
        assert h["service"] == "roamingiq-backend", f"Unexpected health: {h}"
        print(f"[PASS] health -> version={h['version']} status={h['status']}")

        cat = await list_destinations_catalog(search=None, category=None, page=1, limit=10)
        assert cat["status"] == "SUCCESS" and isinstance(cat["destinations"], list)
        print(f"[PASS] destinations/catalog -> total={cat['total']}")

        sup = await list_support_threads(current_user={"user_id": "smoke_user_no_tickets", "role": "CUSTOMER"})
        assert sup["threads"] == [] and sup["total"] == 0
        print("[PASS] support/threads -> [] for user with no tickets")

        ai_res = await ai_planner_service.generate_itinerary(
            AiItineraryRequest(destination="Goa", origin="Pune", days=3, travelers=2, budget_per_person_inr=7000, mood="Beach"),
            user_id="smoke_user_no_tickets",
        )
        assert ai_res["status"] == "SUCCESS" and len(ai_res["itinerary"]["days"]) == 3
        print(f"[PASS] ai/itinerary -> source={ai_res['source']} days={len(ai_res['itinerary']['days'])}")

    asyncio.run(_checks())
    print("All local smoke checks passed.")
    return 0


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="RoamingIQ Backend Smoke Test")
    parser.add_argument("--base-url", default="", help="Base URL of deployed FastAPI service")
    parser.add_argument("--local", action="store_true", help="Run in-process smoke checks")
    args = parser.parse_args()
    if args.local or not args.base_url:
        sys.exit(run_local_smoke())
    sys.exit(run_remote_smoke(args.base_url))
