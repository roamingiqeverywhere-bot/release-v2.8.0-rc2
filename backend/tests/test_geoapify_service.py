import io
import json
import os
import unittest
from unittest.mock import AsyncMock, patch
from urllib.error import HTTPError, URLError
from urllib.parse import parse_qs, urlparse

from backend.app.services import geoapify_service as geo


FEATURES = {"features": [
    {"properties": {"place_id": "place-1", "name": "Example museum", "lat": 15.5, "lon": 73.8,
                    "formatted": "Example address", "categories": ["entertainment.museum"]}},
    {"properties": {"name": "Missing ID", "lat": 15.5, "lon": 73.8}},
    {"properties": {"place_id": "bad", "name": "Invalid coordinates", "lat": 1000, "lon": 73.8}},
]}


class GeoapifyPilotTests(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        self.env = patch.dict(os.environ, {"GEOAPIFY_PILOT_ENABLED": "true", "GEOAPIFY_API_KEY": "fixture-key"})
        self.env.start()
        self.addCleanup(self.env.stop)
        self.pilot = geo.GeoapifyPlacesPilot()

    async def test_disabled_and_missing_key_never_fetch(self):
        with patch.object(geo, "_fetch_places") as fetch:
            with patch.dict(os.environ, {"GEOAPIFY_PILOT_ENABLED": "false"}):
                self.assertEqual((await self.pilot.nearby(15.5, 73.8))["status"], "DISABLED")
            with patch.dict(os.environ, {"GEOAPIFY_API_KEY": ""}):
                self.assertEqual((await self.pilot.nearby(15.5, 73.8))["status"], "MISSING_CREDENTIAL")
            fetch.assert_not_called()

    async def test_bad_coordinates_never_fetch(self):
        with patch.object(geo, "_fetch_places") as fetch:
            for lat, lon in [(None, 73), (float("nan"), 73), (0, 0), (91, 73), (True, 73)]:
                self.assertEqual((await self.pilot.nearby(lat, lon))["status"], "NO_VERIFIED_COORDINATES")
            fetch.assert_not_called()

    async def test_normalizes_and_labels_results(self):
        with patch.object(geo, "_fetch_places", return_value=FEATURES) as fetch:
            result = await self.pilot.nearby(15.5, 73.8)
        fetch.assert_called_once_with("fixture-key", 15.5, 73.8)
        self.assertEqual(result["status"], "SUCCESS")
        self.assertEqual(len(result["places"]), 1)
        self.assertFalse(result["places"][0]["is_bookable_here"])
        self.assertEqual(result["places"][0]["latitude"], 15.5)
        self.assertEqual(len(result["attribution"]), 2)
        self.assertNotIn("fixture-key", json.dumps(result))

    async def test_process_limits(self):
        with patch.object(geo, "_fetch_places", return_value=FEATURES) as fetch:
            await self.pilot.nearby(15.5, 73.8)
            self.assertEqual((await self.pilot.nearby(15.5, 73.8))["status"], "PILOT_RATE_LIMITED")
            self.pilot._used = geo.DAILY_PILOT_LIMIT
            self.assertEqual((await self.pilot.nearby(15.5, 73.8))["status"], "PILOT_LIMIT_REACHED")
            fetch.assert_called_once()

    async def test_errors_are_sanitized(self):
        for exc, status in [(URLError("fixture-key"), "UPSTREAM_UNAVAILABLE"),
                            (HTTPError("url?apiKey=fixture-key", 429, "fixture-key", {}, None), "UPSTREAM_RATE_LIMITED"),
                            (ValueError("fixture-key"), "UPSTREAM_UNAVAILABLE")]:
            pilot = geo.GeoapifyPlacesPilot()
            with patch.object(geo, "_fetch_places", side_effect=exc):
                result = await pilot.nearby(15.5, 73.8)
            self.assertEqual(result["status"], status)
            self.assertNotIn("fixture-key", json.dumps(result))

    def test_request_uses_geoapify_and_bounded_places_params(self):
        response = io.BytesIO(json.dumps(FEATURES).encode())
        with patch.object(geo, "build_opener") as opener:
            opener.return_value.open.return_value = response
            self.assertEqual(geo._fetch_places("fixture-key", 15.5, 73.8), FEATURES)
            request = opener.return_value.open.call_args.args[0]
            parsed = urlparse(request.full_url)
            params = parse_qs(parsed.query)
            self.assertEqual(parsed.netloc, "api.geoapify.com")
            self.assertEqual(params["filter"], ["circle:73.8,15.5,10000"])
            self.assertEqual(params["limit"], ["20"])
            self.assertEqual(params["apiKey"], ["fixture-key"])


class GeoapifyEndpointTests(unittest.IsolatedAsyncioTestCase):
    async def test_disabled_endpoint_does_not_read_destination(self):
        from backend.app.api.endpoints import destinations as api
        with patch.dict(os.environ, {"GEOAPIFY_PILOT_ENABLED": "false"}), patch.object(api.destination_service, "get_by_id_or_slug") as lookup:
            result = await api.preview_geoapify_places("goa")
        self.assertEqual(result["status"], "DISABLED")
        lookup.assert_not_called()

    async def test_enabled_endpoint_requires_verified_exact_destination(self):
        from backend.app.api.endpoints import destinations as api
        with patch.dict(os.environ, {"GEOAPIFY_PILOT_ENABLED": "true", "GEOAPIFY_API_KEY": "fixture-key"}), patch.object(api.destination_service, "get_by_id_or_slug", return_value={"id": "dest_goa", "slug": "goa", "review_status": "VERIFIED", "is_published": True, "latitude": 15.5, "longitude": 73.8}), patch.object(api.geoapify_places_pilot, "nearby", new_callable=AsyncMock, return_value={"status": "SUCCESS", "places": []}) as nearby:
            with self.assertRaises(api.HTTPException) as exc:
                await api.preview_geoapify_places("go")
            self.assertEqual(exc.exception.status_code, 404)
            nearby.assert_not_called()
            self.assertEqual((await api.preview_geoapify_places("goa"))["destination_id"], "dest_goa")
            nearby.assert_awaited_once_with(15.5, 73.8)


class GeoapifyHttpBoundaryTests(unittest.TestCase):
    def test_http_route_is_admin_protected_and_disabled_by_default(self):
        from fastapi import FastAPI
        from fastapi.testclient import TestClient
        from backend.app.api.endpoints import destinations as api
        app = FastAPI()
        app.include_router(api.router, prefix="/api/v1")
        path = "/api/v1/destinations/admin/geoapify/places?destination_id=goa"
        client = TestClient(app)
        with patch("backend.app.core.auth.log_security_event"), patch.object(api.geoapify_places_pilot, "nearby", new_callable=AsyncMock) as nearby:
            self.assertEqual(client.get(path).status_code, 403)
            nearby.assert_not_called()
        app.dependency_overrides[api.require_admin_key] = lambda: {"role": "ADMIN"}
        with patch.dict(os.environ, {"GEOAPIFY_PILOT_ENABLED": "false"}):
            result = client.get(path)
        self.assertEqual(result.status_code, 200)
        self.assertEqual(result.json()["status"], "DISABLED")


if __name__ == "__main__":
    unittest.main()
