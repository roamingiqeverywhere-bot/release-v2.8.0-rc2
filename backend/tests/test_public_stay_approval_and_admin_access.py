import os
import tempfile
import unittest

from backend.app.api.endpoints.operators import list_stays
from backend.app.core.auth import HTTPException, create_jwt_token
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db


class TestPublicStayApprovalAndAdminAccess(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        self.old_db_path = settings.DATABASE_PATH
        self.old_db_url = settings.DATABASE_URL
        self.old_environment = settings.ENVIRONMENT
        self.old_env_database_url = os.environ.get("DATABASE_URL")
        self.temp_dir = tempfile.TemporaryDirectory()
        settings.DATABASE_PATH = os.path.join(self.temp_dir.name, "stay_visibility.db")
        settings.DATABASE_URL = "sqlite:///" + settings.DATABASE_PATH
        os.environ["DATABASE_URL"] = settings.DATABASE_URL
        settings.ENVIRONMENT = "preview"
        init_db()
        with connect() as c:
            # init_db seeds catalogue fixtures; this test needs an isolated stay set.
            c.execute("DELETE FROM stays")
            for stay_id, status, approval in (
                ("stay_public_approved", "PUBLISHED", "APPROVED"),
                ("stay_public_pending", "PUBLISHED", "PENDING_APPROVAL"),
                ("stay_draft_approved", "DRAFT", "APPROVED"),
            ):
                c.execute(
                    """
                    INSERT INTO stays (
                        id, operator_id, name, category, location, destination,
                        price_per_night_inr, image_url, status, approval_status,
                        created_at, updated_at
                    ) VALUES (?, 'operator_test', ?, 'Hotel', 'Goa', 'Goa', 1500,
                              'https://example.test/stay.jpg', ?, ?, 1, 1)
                    """,
                    (stay_id, stay_id, status, approval),
                )
        with connect() as c:
            for user_id, role, status in (
                ("customer_test", "CUSTOMER", "ACTIVE"),
                ("admin_test", "ADMIN", "ACTIVE"),
                ("suspended_admin_test", "ADMIN", "SUSPENDED"),
            ):
                c.execute(
                    """
                    INSERT INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
                    VALUES (?, ?, 'hash', 'salt', ?, ?, ?, 1)
                    """,
                    (user_id, user_id + "@example.test", user_id, role, status),
                )
        self.customer_token = "Bearer " + create_jwt_token({"sub": "customer_test", "role": "CUSTOMER"})
        self.admin_token = "Bearer " + create_jwt_token({"sub": "admin_test", "role": "ADMIN"})
        self.suspended_admin_token = "Bearer " + create_jwt_token({"sub": "suspended_admin_test", "role": "ADMIN"})

    def tearDown(self):
        settings.DATABASE_PATH = self.old_db_path
        settings.DATABASE_URL = self.old_db_url
        settings.ENVIRONMENT = self.old_environment
        if self.old_env_database_url is None:
            os.environ.pop("DATABASE_URL", None)
        else:
            os.environ["DATABASE_URL"] = self.old_env_database_url
        self.temp_dir.cleanup()

    async def test_public_listing_exposes_only_published_approved_stays(self):
        result = await list_stays()
        self.assertEqual([row["id"] for row in result["stays"]], ["stay_public_approved"])

    async def test_unpublished_listing_requires_admin_authentication(self):
        with self.assertRaises(HTTPException) as missing:
            await list_stays(include_pending=True)
        self.assertEqual(missing.exception.status_code, 403)

        with self.assertRaises(HTTPException) as customer:
            await list_stays(include_pending=True, authorization=self.customer_token)
        self.assertEqual(customer.exception.status_code, 403)

        with self.assertRaises(HTTPException) as suspended:
            await list_stays(include_pending=True, authorization=self.suspended_admin_token)
        self.assertEqual(suspended.exception.status_code, 403)

        result = await list_stays(include_pending=True, authorization=self.admin_token)
        self.assertEqual({row["id"] for row in result["stays"]}, {
            "stay_public_approved", "stay_public_pending", "stay_draft_approved"
        })


if __name__ == "__main__":
    unittest.main()
