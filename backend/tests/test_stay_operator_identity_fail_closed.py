import asyncio
import os
import tempfile
import unittest

from backend.app.api.endpoints.operators import StayUpsertRequest, create_or_upsert_stay, delete_stay
from backend.app.core.auth import HTTPException
from backend.app.core.config import settings
from backend.app.core.db import init_db


class TestStayOperatorIdentityFailClosed(unittest.TestCase):
    def setUp(self):
        self.old_db = settings.DATABASE_PATH
        self.old_env = settings.ENVIRONMENT
        self.tmp = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        self.tmp.close()
        settings.DATABASE_PATH = self.tmp.name
        settings.ENVIRONMENT = "preview"
        init_db()

    def tearDown(self):
        settings.DATABASE_PATH = self.old_db
        settings.ENVIRONMENT = self.old_env
        if os.path.exists(self.tmp.name):
            os.unlink(self.tmp.name)

    def test_operator_without_explicit_operator_id_cannot_create_stay(self):
        body = StayUpsertRequest(
            name="Unassigned Operator Test Stay",
            category="Resort",
            location="Goa",
            destination="Goa",
            price_per_night_inr=1000,
        )
        with self.assertRaises(HTTPException) as ctx:
            asyncio.run(create_or_upsert_stay(body, {"role": "OPERATOR"}))
        self.assertEqual(ctx.exception.status_code, 403)
        self.assertIn("no assigned operator identity", ctx.exception.detail)

    def test_operator_without_explicit_operator_id_cannot_delete_stay(self):
        with self.assertRaises(HTTPException) as ctx:
            asyncio.run(delete_stay("stay_missing_identity", {"role": "OPERATOR", "sub": "user-123"}))
        self.assertEqual(ctx.exception.status_code, 403)
        self.assertIn("no assigned operator identity", ctx.exception.detail)


if __name__ == "__main__":
    unittest.main()
