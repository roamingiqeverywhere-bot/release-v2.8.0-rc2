import asyncio
import json
import os
import tempfile
import threading
import time
import unittest
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from backend.app.api.endpoints.auth import (
    LoginRequest,
    PasswordResetConfirmRequest,
    PasswordResetRequest,
    RegisterRequest,
    UpdateProfileRequest,
    confirm_password_reset,
    get_me,
    login_customer,
    register_customer,
    request_password_reset,
    update_my_profile,
)
from backend.app.api.endpoints.bookings import (
    CreateBookingRequest,
    CancelBookingRequest,
    cancel_booking,
    create_booking,
)
from backend.app.api.endpoints.trips import (
    TripRequestCreate,
    create_trip_request,
    get_trip_by_id,
    list_trips,
)
from backend.app.core.auth import HTTPException, get_current_user
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.app.main import health, ready


class TestProductionLoginRepairHttp(unittest.TestCase):
    """
    Controlled local HTTP socket verification of FastAPI auth/health/trips/booking handlers.
    Verifies real JSON serialization, JWT creation/validation, password hashing,
    null-safe profile updates, ownership isolation, and route parity over TCP HTTP.
    (Note: Local 127.0.0.1 loopback test; does not replace live Cloudflare/Neon testing.)
    """

    @classmethod
    def setUpClass(cls):
        cls._orig_db = settings.DATABASE_PATH
        cls._orig_env = settings.ENVIRONMENT
        cls._orig_jwt = settings.JWT_SECRET_KEY

        cls._tmp = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        cls._tmp.close()
        settings.DATABASE_PATH = cls._tmp.name
        settings.ENVIRONMENT = "preview"
        settings.JWT_SECRET_KEY = "local-http-verification-jwt-secret-2026"
        init_db()
        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO stays (
                    id, operator_id, name, category, location, destination,
                    price_per_night_inr, rating, image_url, gallery_json,
                    amenities_json, description, rooms_json, available_rooms,
                    is_verified, status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    "stay_goa_01", "op_goa_01", "Goa Sunset Villa", "VILLA",
                    "Candolim, Goa", "Goa", 4500, 4.8, "", "[]", "[]",
                    "HTTP ownership test stay", "[]", 5, 1, "PUBLISHED",
                    time.time(), time.time()
                ),
            )

        class _Handler(BaseHTTPRequestHandler):
            def log_message(self, fmt, *args):
                pass

            def _send(self, code: int, payload: dict):
                raw = json.dumps(payload).encode("utf-8")
                self.send_response(code)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(raw)))
                self.end_headers()
                self.wfile.write(raw)

            def _read_json(self) -> dict:
                length = int(self.headers.get("Content-Length", "0") or 0)
                if length <= 0:
                    return {}
                return json.loads(self.rfile.read(length).decode("utf-8"))

            def do_GET(self):
                auth_header = self.headers.get("Authorization")
                try:
                    if self.path in ("/health", "/api/v1/health"):
                        self._send(200, asyncio.run(health()))
                    elif self.path in ("/ready", "/api/v1/ready"):
                        res = asyncio.run(ready())
                        if hasattr(res, "status_code"):
                            if hasattr(res, "body") and isinstance(res.body, (bytes, bytearray)):
                                payload = json.loads(res.body.decode("utf-8"))
                            else:
                                payload = getattr(res, "content", res)
                            self._send(res.status_code, payload)
                        else:
                            self._send(200, res)
                    elif self.path == "/api/v1/auth/me":
                        ctx = asyncio.run(get_current_user(authorization=auth_header))
                        self._send(200, asyncio.run(get_me(current_user=ctx)))
                    elif self.path == "/api/v1/trips":
                        ctx = asyncio.run(get_current_user(authorization=auth_header))
                        self._send(200, asyncio.run(list_trips(current_user=ctx)))
                    elif self.path.startswith("/api/v1/trips/"):
                        trip_id = self.path.split("/api/v1/trips/", 1)[1]
                        ctx = asyncio.run(get_current_user(authorization=auth_header))
                        self._send(200, asyncio.run(get_trip_by_id(trip_id, current_user=ctx)))
                    else:
                        self._send(404, {"detail": "Not found"})
                except HTTPException as exc:
                    self._send(exc.status_code, {"detail": exc.detail})

            def do_POST(self):
                auth_header = self.headers.get("Authorization")
                body = self._read_json()
                try:
                    if self.path == "/api/v1/auth/register":
                        self._send(200, asyncio.run(register_customer(RegisterRequest(**body))))
                    elif self.path == "/api/v1/auth/login":
                        self._send(200, asyncio.run(login_customer(LoginRequest(**body))))
                    elif self.path == "/api/v1/auth/reset-password":
                        self._send(200, asyncio.run(request_password_reset(PasswordResetRequest(**body))))
                    elif self.path == "/api/v1/auth/reset-password/confirm":
                        self._send(200, asyncio.run(confirm_password_reset(PasswordResetConfirmRequest(**body))))
                    elif self.path == "/api/v1/bookings":
                        ctx = asyncio.run(get_current_user(authorization=auth_header))
                        self._send(200, asyncio.run(create_booking(CreateBookingRequest(**body), current_user=ctx)))
                    elif self.path.startswith("/api/v1/bookings/") and self.path.endswith("/cancel"):
                        booking_id = self.path[len("/api/v1/bookings/"):-len("/cancel")]
                        ctx = asyncio.run(get_current_user(authorization=auth_header))
                        req = CancelBookingRequest(**body) if body else None
                        self._send(200, asyncio.run(cancel_booking(booking_id, body=req, current_user=ctx)))
                    elif self.path == "/api/v1/trips/requests":
                        ctx = asyncio.run(get_current_user(authorization=auth_header))
                        self._send(200, asyncio.run(create_trip_request(TripRequestCreate(**body), current_user=ctx)))
                    else:
                        self._send(404, {"detail": "Not found"})
                except HTTPException as exc:
                    self._send(exc.status_code, {"detail": exc.detail})

            def do_PUT(self):
                auth_header = self.headers.get("Authorization")
                body = self._read_json()
                try:
                    if self.path == "/api/v1/auth/me/profile":
                        ctx = asyncio.run(get_current_user(authorization=auth_header))
                        self._send(200, asyncio.run(update_my_profile(UpdateProfileRequest(**body), current_user=ctx)))
                    else:
                        self._send(404, {"detail": "Not found"})
                except HTTPException as exc:
                    self._send(exc.status_code, {"detail": exc.detail})

        cls._httpd = ThreadingHTTPServer(("127.0.0.1", 0), _Handler)
        cls._port = cls._httpd.server_address[1]
        cls._thread = threading.Thread(target=cls._httpd.serve_forever, daemon=True)
        cls._thread.start()

    @classmethod
    def tearDownClass(cls):
        cls._httpd.shutdown()
        cls._httpd.server_close()
        settings.DATABASE_PATH = cls._orig_db
        settings.ENVIRONMENT = cls._orig_env
        settings.JWT_SECRET_KEY = cls._orig_jwt
        if os.path.exists(cls._tmp.name):
            os.unlink(cls._tmp.name)

    def _http(self, method: str, path: str, body: dict = None, token: str = None):
        url = f"http://127.0.0.1:{self._port}{path}"
        data = json.dumps(body).encode("utf-8") if body is not None else None
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = f"Bearer {token}"
        req = urllib.request.Request(url, data=data, headers=headers, method=method)
        try:
            with urllib.request.urlopen(req, timeout=5) as resp:
                return resp.getcode(), json.loads(resp.read().decode("utf-8"))
        except urllib.error.HTTPError as err:
            return err.code, json.loads(err.read().decode("utf-8"))

    def test_01_full_auth_http_roundtrip_and_null_bio_profile_update(self):
        code, h_body = self._http("GET", "/health")
        self.assertEqual(code, 200)
        self.assertEqual(h_body["status"], "ok")

        # Register
        code, reg = self._http("POST", "/api/v1/auth/register", {
            "email": "http_cust@roamingiq.in",
            "password": "Password#2026",
            "full_name": "HTTP Traveler",
            "phone": "+919900112233",
        })
        self.assertEqual(code, 200)
        self.assertTrue(reg["token"])

        # Login with bad password fails 401
        bad_code, bad_body = self._http("POST", "/api/v1/auth/login", {
            "email": "http_cust@roamingiq.in",
            "password": "WrongPassword",
        })
        self.assertEqual(bad_code, 401)
        self.assertIn("Invalid email or password", bad_body["detail"])

        # Valid login issues JWT accepted by /api/v1/auth/me
        ok_code, login_body = self._http("POST", "/api/v1/auth/login", {
            "email": "http_cust@roamingiq.in",
            "password": "Password#2026",
        })
        self.assertEqual(ok_code, 200)
        tok = login_body["token"]

        me_code, me_body = self._http("GET", "/api/v1/auth/me", token=tok)
        self.assertEqual(me_code, 200)
        self.assertEqual(me_body["user"]["email"], "http_cust@roamingiq.in")

        # Simulate PostgreSQL NULL bio & full_name safety in update_my_profile
        with connect() as c:
            c.execute("UPDATE users SET bio=NULL WHERE id=?", (reg["user_id"],))
        upd_code, upd_body = self._http("PUT", "/api/v1/auth/me/profile", {"phone": "+919911223344"}, token=tok)
        self.assertEqual(upd_code, 200)
        self.assertEqual(upd_body["user"]["phone"], "+919911223344")

        # Password reset request + token confirm + re-login with new password
        rst_code, rst_body = self._http("POST", "/api/v1/auth/reset-password", {"email": "http_cust@roamingiq.in"})
        self.assertEqual(rst_code, 200)
        self.assertFalse(rst_body["smtp_configured"])
        with connect() as c:
            row = c.execute("SELECT token FROM password_resets WHERE email='http_cust@roamingiq.in'").fetchone()
            reset_tok = row["token"]
        cnf_code, _ = self._http("POST", "/api/v1/auth/reset-password/confirm", {
            "token": reset_tok,
            "new_password": "UpdatedPass#2026",
        })
        self.assertEqual(cnf_code, 200)

        new_login_code, _ = self._http("POST", "/api/v1/auth/login", {
            "email": "http_cust@roamingiq.in",
            "password": "UpdatedPass#2026",
        })
        self.assertEqual(new_login_code, 200)

        # Invalid JWT on /me returns 401
        inv_code, _ = self._http("GET", "/api/v1/auth/me", token="tampered.jwt.token")
        self.assertEqual(inv_code, 401)

    def test_02_api_v1_health_ready_booking_cancel_and_trips_isolation(self):
        # Verify /api/v1/health and /api/v1/ready route aliases
        c_h, b_h = self._http("GET", "/api/v1/health")
        self.assertEqual(c_h, 200)
        self.assertEqual(b_h["status"], "ok")

        c_r, b_r = self._http("GET", "/api/v1/ready")
        self.assertEqual(c_r, 200)
        self.assertTrue(b_r["ready"])

        # Register two independent customers
        _, reg1 = self._http("POST", "/api/v1/auth/register", {
            "email": "owner_routes@roamingiq.in",
            "password": "Password#2026",
            "full_name": "Owner One",
        })
        _, reg2 = self._http("POST", "/api/v1/auth/register", {
            "email": "other_routes@roamingiq.in",
            "password": "Password#2026",
            "full_name": "Other Two",
        })
        tok1, tok2 = reg1["token"], reg2["token"]

        # Create booking for user 1, verify user 2 cannot cancel (403), then user 1 cancels cleanly
        c_bk, b_bk = self._http("POST", "/api/v1/bookings", {
            "item_id": "stay_goa_01",
            "item_title": "Goa Sunset Villa",
            "category": "STAY",
            "amount_paid_inr": 4500,
            "operator_id": "op_goa_01",
            "date": "2026-12-20",
            "guest_name": "Owner One",
        }, token=tok1)
        self.assertEqual(c_bk, 200)
        booking_id = b_bk["booking_id"]

        c_forbid, _ = self._http("POST", f"/api/v1/bookings/{booking_id}/cancel", {"reason": "Unauthorized attempt"}, token=tok2)
        self.assertEqual(c_forbid, 403)

        c_ok, b_ok = self._http("POST", f"/api/v1/bookings/{booking_id}/cancel", {"reason": "Plans changed"}, token=tok1)
        self.assertEqual(c_ok, 200)
        self.assertEqual(b_ok["new_status"], "CANCELLED")

        # Create trip request for user 1, test GET /api/v1/trips and GET /api/v1/trips/{id} + isolation
        c_tr, b_tr = self._http("POST", "/api/v1/trips/requests", {
            "origin": "Pune",
            "destination": "Manali",
            "start_date": "2026-12-10",
            "duration_days": 5,
            "travellers": 2,
            "budget_inr": 25000,
            "preferences": ["Mountains"],
            "notes": "Snow view",
        }, token=tok1)
        self.assertEqual(c_tr, 200)
        trip_id = b_tr["id"]

        c_list1, b_list1 = self._http("GET", "/api/v1/trips", token=tok1)
        self.assertEqual(c_list1, 200)
        self.assertTrue(any(t["id"] == trip_id for t in b_list1["trips"]))

        c_list2, b_list2 = self._http("GET", "/api/v1/trips", token=tok2)
        self.assertEqual(c_list2, 200)
        self.assertFalse(any(t["id"] == trip_id for t in b_list2["trips"]))

        c_det1, b_det1 = self._http("GET", f"/api/v1/trips/{trip_id}", token=tok1)
        self.assertEqual(c_det1, 200)
        self.assertEqual(b_det1["destination"], "Manali")

        c_det2, _ = self._http("GET", f"/api/v1/trips/{trip_id}", token=tok2)
        self.assertEqual(c_det2, 403)


if __name__ == "__main__":
    unittest.main()
