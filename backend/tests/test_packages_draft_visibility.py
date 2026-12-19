"""Regression tests for unpublished package visibility."""
import asyncio
import unittest
from unittest.mock import AsyncMock, patch

from backend.app.api.endpoints import packages
from backend.app.core.auth import HTTPException


class PackageDraftVisibilityTests(unittest.TestCase):
    def test_include_all_status_requires_admin_before_database_access(self):
        denied = HTTPException(status_code=403, detail="Admin permission required")

        with patch.object(packages, "require_admin_key", new=AsyncMock(side_effect=denied)) as admin_check, \
             patch.object(packages, "connect") as database_connect:
            with self.assertRaises(HTTPException):
                asyncio.run(
                    packages.list_packages(
                        include_all_status=True,
                        authorization=None,
                        x_admin_key=None,
                    )
                )

            admin_check.assert_awaited_once_with(authorization=None, x_admin_key=None)
            database_connect.assert_not_called()


if __name__ == "__main__":
    unittest.main()
