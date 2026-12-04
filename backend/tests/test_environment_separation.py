import os
import tempfile
import unittest

from backend.app.core.config import Settings, normalize_environment, settings
from backend.app.core.auth import (
    HTTPException,
    create_jwt_token,
    decode_jwt_token,
    get_current_user,
)
from backend.app.core.db import init_db
from backend.app.api.endpoints.bookings import CreateBookingRequest, create_booking
from backend.app.api.endpoints.payments import (
    DirectUpiInitiateRequest,
    initiate_direct_upi_payment,
)


class TestEnvironmentSeparation(unittest.IsolatedAsyncioTestCase):

    @classmethod
    def setUpClass(cls):
        cls._temp_dir = tempfile.TemporaryDirectory()
        cls._orig_db_path = settings.DATABASE_PATH
        cls._orig_env = settings.ENVIRONMENT
        cls._orig_jwt_secret = settings.JWT_SECRET_KEY
        settings.DATABASE_PATH = os.path.join(cls._temp_dir.name, "env_sep_test.db")
        settings.JWT_SECRET_KEY = "test-env-separation-secret-key"
        init_db()

    @classmethod
    def tearDownClass(cls):
        settings.DATABASE_PATH = cls._orig_db_path
        settings.ENVIRONMENT = cls._orig_env
        settings.JWT_SECRET_KEY = cls._orig_jwt_secret
        cls._temp_dir.cleanup()

    def setUp(self):
        settings.ENVIRONMENT = "preview"

    def tearDown(self):
        settings.ENVIRONMENT = "preview"

    def test_01_normalize_environment_and_settings_helpers(self):
        self.assertEqual(normalize_environment("demo"), "demo")
        self.assertEqual(normalize_environment("PREVIEW"), "preview")
        self.assertEqual(normalize_environment("development"), "preview")
        self.assertEqual(normalize_environment("staging"), "preview")
        self.assertEqual(normalize_environment("production"), "production")
        self.assertEqual(normalize_environment("prod"), "production")

        s = Settings()
        self.assertTrue(hasattr(s, "JWT_SECRET_KEY"))
        self.assertTrue(hasattr(s, "FIRESTORE_DATABASE_ID"))

        settings.ENVIRONMENT = "demo"
        self.assertTrue(settings.is_demo_environment())
        self.assertFalse(settings.is_preview_environment())
        self.assertFalse(settings.is_production_environment())

        settings.ENVIRONMENT = "production"
        self.assertTrue(settings.is_production_environment())
        self.assertFalse(settings.is_demo_environment())

    def test_02_jwt_binds_environment_and_rejects_cross_environment_replay(self):
        settings.ENVIRONMENT = "preview"
        preview_tok = create_jwt_token({"sub": "usr_prev_1", "role": "CUSTOMER"})

        # Valid inside preview
        decoded_in_preview = decode_jwt_token(preview_tok, expected_env="preview")
        self.assertIsNotNone(decoded_in_preview)
        self.assertEqual(decoded_in_preview["env"], "preview")

        # Rejected inside production
        settings.ENVIRONMENT = "production"
        self.assertIsNone(decode_jwt_token(preview_tok))

        # Production token rejected in preview
        prod_tok = create_jwt_token({"sub": "usr_prod_1", "role": "CUSTOMER"})
        self.assertIsNotNone(decode_jwt_token(prod_tok, expected_env="production"))
        self.assertIsNone(decode_jwt_token(prod_tok, expected_env="preview"))

    def test_03_demo_identities_and_demo_explorer_role_always_rejected(self):
        settings.ENVIRONMENT = "preview"
        tok_explorer = create_jwt_token({"sub": "demo_explorer", "role": "DEMO_EXPLORER"})
        tok_legacy_demo = create_jwt_token({"sub": "demo_customer_999", "role": "CUSTOMER"})
        tok_role_only = create_jwt_token({"sub": "real_looking_id", "role": "DEMO_EXPLORER"})

        self.assertIsNone(decode_jwt_token(tok_explorer))
        self.assertIsNone(decode_jwt_token(tok_legacy_demo))
        self.assertIsNone(decode_jwt_token(tok_role_only))

    async def test_04_demo_runtime_blocks_authenticated_sessions_bookings_and_payments(self):
        settings.ENVIRONMENT = "demo"
        with self.assertRaises(HTTPException) as auth_cm:
            await get_current_user(authorization="Bearer any_token")
        self.assertEqual(auth_cm.exception.status_code, 403)

        user_ctx = {"user_id": "usr_1", "role": "CUSTOMER"}
        with self.assertRaises(HTTPException) as bk_cm:
            await create_booking(
                CreateBookingRequest(
                    item_id="pkg_1",
                    item_title="Goa Package",
                    category="PACKAGE",
                    amount_paid_inr=12000,
                    operator_id="op_goa",
                    date="2026-12-20",
                    guest_name="Traveler",
                ),
                current_user=user_ctx,
            )
        self.assertEqual(bk_cm.exception.status_code, 403)

        with self.assertRaises(HTTPException) as pay_cm:
            await initiate_direct_upi_payment(
                DirectUpiInitiateRequest(booking_id="BK-1", amount_inr=12000),
                current_user=user_ctx,
            )
        self.assertEqual(pay_cm.exception.status_code, 403)

    async def test_05_demo_booking_ids_and_demo_actors_rejected_even_in_preview(self):
        settings.ENVIRONMENT = "preview"
        demo_ctx = {"user_id": "demo_explorer", "role": "DEMO_EXPLORER"}
        with self.assertRaises(HTTPException) as cm_actor:
            await create_booking(
                CreateBookingRequest(
                    item_id="pkg_1",
                    item_title="Goa Package",
                    category="PACKAGE",
                    amount_paid_inr=12000,
                    operator_id="op_goa",
                    date="2026-12-20",
                    guest_name="Demo Traveler",
                ),
                current_user=demo_ctx,
            )
        self.assertEqual(cm_actor.exception.status_code, 403)

        normal_ctx = {"user_id": "usr_prev_9", "role": "CUSTOMER"}
        with self.assertRaises(HTTPException) as cm_item:
            await create_booking(
                CreateBookingRequest(
                    item_id="DEMO-PKG-1",
                    item_title="Sample",
                    category="PACKAGE",
                    amount_paid_inr=1000,
                    operator_id="op_demo",
                    date="2026-12-20",
                    guest_name="Tester",
                ),
                current_user=normal_ctx,
            )
        self.assertEqual(cm_item.exception.status_code, 400)

        with self.assertRaises(HTTPException) as cm_upi:
            await initiate_direct_upi_payment(
                DirectUpiInitiateRequest(booking_id="DEMO-BK-501", amount_inr=12500),
                current_user=normal_ctx,
            )
        self.assertEqual(cm_upi.exception.status_code, 400)


if __name__ == "__main__":
    unittest.main()
