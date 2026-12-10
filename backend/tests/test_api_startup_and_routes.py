import os
import sys
import types
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

from backend.app.core.config import settings
from backend.app.core.auth import HTTPException as CoreHTTPException
from backend.app.api.endpoints.payments import (
    verify_payment,
    razorpay_webhook,
    VerifyPaymentRequest,
)


class DummyWebhookRequest:
    def __init__(self, body_bytes: bytes):
        self._body = body_bytes

    async def body(self):
        return self._body


def _build_fastapi_pydantic_shims():
    fastapi_mod = types.ModuleType("fastapi")
    middleware_mod = types.ModuleType("fastapi.middleware")
    cors_mod = types.ModuleType("fastapi.middleware.cors")
    responses_mod = types.ModuleType("fastapi.responses")
    staticfiles_mod = types.ModuleType("fastapi.staticfiles")
    pydantic_mod = types.ModuleType("pydantic")

    class ShimFastAPI:
        def __init__(self, *args, **kwargs):
            self.title = kwargs.get("title")
            self.version = kwargs.get("version")
            self.lifespan = kwargs.get("lifespan")
            self.middleware_calls = []
            self.included_routers = []
            self.mounts = []
            self.routes = {}

        def add_middleware(self, middleware_cls, **kwargs):
            self.middleware_calls.append((middleware_cls, kwargs))

        def mount(self, path, app=None, name=None):
            self.mounts.append((path, name))

        def include_router(self, router, prefix=""):
            self.included_routers.append((router, prefix))

        def get(self, path, **kwargs):
            def decorator(fn):
                self.routes[("GET", path)] = fn
                return fn
            return decorator

        def post(self, path, **kwargs):
            def decorator(fn):
                self.routes[("POST", path)] = fn
                return fn
            return decorator

    class ShimAPIRouter:
        def __init__(self, prefix="", tags=None):
            self.prefix = prefix
            self.tags = tags or []
            self.routes = []

        def _reg(self, method, path):
            def decorator(fn):
                self.routes.append((method, path, fn))
                return fn
            return decorator

        def get(self, path="", **kwargs): return self._reg("GET", path)
        def post(self, path="", **kwargs): return self._reg("POST", path)
        def put(self, path="", **kwargs): return self._reg("PUT", path)
        def patch(self, path="", **kwargs): return self._reg("PATCH", path)
        def delete(self, path="", **kwargs): return self._reg("DELETE", path)

    class ShimCORSMiddleware:
        pass

    class ShimFileResponse:
        def __init__(self, path: str, filename: str = "", media_type: str = "", status_code: int = 200):
            self.path = path
            self.filename = filename
            self.media_type = media_type
            self.status_code = status_code

    class ShimHTMLResponse:
        def __init__(self, content: str, status_code: int = 200):
            self.content = content
            self.status_code = status_code

    class ShimStaticFiles:
        def __init__(self, *args, **kwargs):
            pass

    class ShimRequest:
        pass

    class ShimResponse:
        pass

    class ShimUploadFile:
        pass

    def _identity(default=None, **kwargs):
        return default

    fastapi_mod.FastAPI = ShimFastAPI
    fastapi_mod.APIRouter = ShimAPIRouter
    fastapi_mod.HTTPException = CoreHTTPException
    fastapi_mod.Request = ShimRequest
    fastapi_mod.Response = ShimResponse
    fastapi_mod.UploadFile = ShimUploadFile
    fastapi_mod.Depends = _identity
    fastapi_mod.Header = _identity
    fastapi_mod.Query = _identity
    fastapi_mod.Body = _identity
    fastapi_mod.File = _identity
    fastapi_mod.Form = _identity

    class ShimJSONResponse(dict):
        def __init__(self, content=None, status_code: int = 200, **kwargs):
            super().__init__(content or {})
            self.status_code = status_code
            self.content = content

    cors_mod.CORSMiddleware = ShimCORSMiddleware
    middleware_mod.cors = cors_mod
    responses_mod.FileResponse = ShimFileResponse
    responses_mod.HTMLResponse = ShimHTMLResponse
    responses_mod.JSONResponse = ShimJSONResponse
    staticfiles_mod.StaticFiles = ShimStaticFiles

    class ShimBaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return dict(self.__dict__)

    def shim_field(default=None, **kwargs):
        if "default_factory" in kwargs and callable(kwargs["default_factory"]):
            return kwargs["default_factory"]()
        return default

    pydantic_mod.BaseModel = ShimBaseModel
    pydantic_mod.Field = shim_field

    return {
        "fastapi": fastapi_mod,
        "fastapi.middleware": middleware_mod,
        "fastapi.middleware.cors": cors_mod,
        "fastapi.responses": responses_mod,
        "fastapi.staticfiles": staticfiles_mod,
        "pydantic": pydantic_mod,
    }


class TestApiStartupAndRoutes(unittest.IsolatedAsyncioTestCase):
    @classmethod
    def setUpClass(cls):
        cls._temp_dir = tempfile.TemporaryDirectory()
        cls._orig_db = settings.DATABASE_PATH
        settings.DATABASE_PATH = os.path.join(cls._temp_dir.name, "startup_test.db")

    @classmethod
    def tearDownClass(cls):
        settings.DATABASE_PATH = cls._orig_db
        cls._temp_dir.cleanup()

    async def test_01_fastapi_main_startup_lifespan_cors_and_routers(self):
        try:
            import fastapi  # noqa: F401
            shims = {}
        except ImportError:
            shims = _build_fastapi_pydantic_shims()

        with patch.dict(sys.modules, shims):
            if "backend.app.main" in sys.modules:
                del sys.modules["backend.app.main"]
            import backend.app.main as main_mod

            self.assertTrue(hasattr(main_mod, "app"))
            self.assertTrue(hasattr(main_mod, "lifespan"))

            # Execute lifespan context cleanly against isolated temp DB
            async with main_mod.lifespan(main_mod.app):
                h = await main_mod.health()
                self.assertEqual(h["status"], "ok")
                self.assertIn("cloudinary_configured", h)
                root_html = await main_mod.landing_page()
                self.assertIn("RoamingIQ", root_html)

            # Verify CORS middleware and all 26 routers were wired (25 on /api/v1 + google_pay_upi on /api)
            if shims:
                self.assertEqual(len(main_mod.app.included_routers), 27)
                v1_routers = [r for r, prefix in main_mod.app.included_routers if prefix == "/api/v1"]
                api_routers = [r for r, prefix in main_mod.app.included_routers if prefix == "/api"]
                self.assertEqual(len(v1_routers), 26)
                self.assertEqual(len(api_routers), 1)
                self.assertTrue(any(cls.__name__ == "ShimCORSMiddleware" for cls, _ in main_mod.app.middleware_calls))
                self.assertIn(("GET", "/health"), main_mod.app.routes)
                self.assertIn(("GET", "/"), main_mod.app.routes)
                self.assertIn(("GET", "/api/v1/app/apk-metadata"), main_mod.app.routes)

            # Verify Dockerfile entrypoint matches app.main:app
            dockerfile_path = Path("backend/Dockerfile")
            self.assertTrue(dockerfile_path.exists())
            df_text = dockerfile_path.read_text(encoding="utf-8")
            self.assertIn("uvicorn app.main:app", df_text)
            self.assertIn("PYTHONPATH=/app", df_text)

    async def test_02_production_payment_rejects_unverified_and_test_signatures(self):
        orig_env = settings.ENVIRONMENT
        orig_secret = settings.RAZORPAY_KEY_SECRET
        orig_wh_secret = settings.RAZORPAY_WEBHOOK_SECRET
        try:
            settings.ENVIRONMENT = "production"
            settings.RAZORPAY_KEY_SECRET = "live_secret_for_test"
            settings.RAZORPAY_WEBHOOK_SECRET = "live_wh_secret_for_test"

            test_caller = {"user_id": "user_prod_test", "role": "CUSTOMER"}
            # Simulated test order/sig must be rejected in production
            with self.assertRaises(CoreHTTPException) as ctx1:
                await verify_payment(
                    VerifyPaymentRequest(
                        booking_id="bk_any",
                        razorpay_order_id="order_test_12345",
                        razorpay_payment_id="pay_fake",
                        razorpay_signature="test_sig",
                    ),
                    current_user=test_caller,
                )
            self.assertEqual(ctx1.exception.status_code, 410)

            # Webhook missing signature must be rejected in production
            with self.assertRaises(CoreHTTPException) as ctx2:
                await razorpay_webhook(DummyWebhookRequest(b"{}"), x_razorpay_signature=None)
            self.assertEqual(ctx2.exception.status_code, 410)

            # Missing secret in production fails closed (410 for retired endpoint)
            settings.RAZORPAY_KEY_SECRET = ""
            with self.assertRaises(CoreHTTPException) as ctx3:
                await verify_payment(
                    VerifyPaymentRequest(
                        booking_id="bk_any",
                        razorpay_order_id="order_live_1",
                        razorpay_payment_id="pay_live_1",
                        razorpay_signature="sig",
                    ),
                    current_user=test_caller,
                )
            self.assertEqual(ctx3.exception.status_code, 410)
        finally:
            settings.ENVIRONMENT = orig_env
            settings.RAZORPAY_KEY_SECRET = orig_secret
            settings.RAZORPAY_WEBHOOK_SECRET = orig_wh_secret


if __name__ == "__main__":
    unittest.main()
