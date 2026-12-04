import unittest
import os
import shutil
import tempfile
from pathlib import Path
import sys

backend_dir = Path(__file__).resolve().parent.parent.parent
backend_pkg_dir = Path(__file__).resolve().parent.parent
if str(backend_dir) not in sys.path:
    sys.path.insert(0, str(backend_dir))
if str(backend_pkg_dir) not in sys.path:
    sys.path.insert(0, str(backend_pkg_dir))

from app.services.firestore_sync import FirestoreSyncService, DEFAULT_NAMED_DATABASE_ID
from app.services.storage_service import CloudStorageService, CloudinaryNotConfiguredError


class TestFirestoreAndStorageRemediation(unittest.TestCase):
    
    def setUp(self):
        self.test_dir = tempfile.mkdtemp()
        self.storage = CloudStorageService()
        self.storage.set_test_directory(Path(self.test_dir))

    def tearDown(self):
        shutil.rmtree(self.test_dir, ignore_errors=True)

    def test_01_named_firestore_database_target(self):
        """Verifies that FirestoreSyncService defaults to the exact required named database and forbids (default)."""
        service = FirestoreSyncService()
        # Verify default ID matches AI Studio named database
        self.assertEqual(service.database_id, DEFAULT_NAMED_DATABASE_ID)
        self.assertFalse(service.get_status()["targets_default_db"])

        # Verify that explicit (default) is refused
        os.environ["FIRESTORE_DATABASE_ID"] = "(default)"
        service.initialize()
        self.assertFalse(service.enabled)
        self.assertTrue(service.get_status()["targets_default_db"])
        
        # Cleanup env
        os.environ.pop("FIRESTORE_DATABASE_ID", None)

    def test_02_storage_test_mode_isolated_uploads(self):
        """Verifies that CloudStorageService handles uploads and deletions perfectly in test isolation mode."""
        import asyncio
        
        async def run_test():
            file_bytes = b"\xff\xd8\xff\xe0\x00\x10JFIF" # fake JPEG header
            res = await self.storage.save_media("test_photo.jpg", file_bytes, folder="community")
            self.assertEqual(res["status"], "SUCCESS")
            self.assertEqual(res["storage_provider"], "TEST_ISOLATED")
            self.assertTrue(res["secure_url"].startswith("/media/file/community/"))

            # Test deletion
            del_res = await self.storage.delete_media(
                public_id=res["public_id"],
                resource_type="image",
                filename=res["filename"],
                folder="community"
            )
            self.assertEqual(del_res["status"], "SUCCESS")
            self.assertEqual(del_res["result"], "ok")

        asyncio.run(run_test())

    def test_03_storage_unconfigured_fails_closed(self):
        """Verifies that when CloudStorageService has no test override and no Cloudinary credentials, it fails closed with CloudinaryNotConfiguredError."""
        import asyncio
        
        async def run_test():
            unconfigured_storage = CloudStorageService()
            # Clear test dir
            unconfigured_storage.test_storage_dir = None
            
            # Clear credentials env
            old_url = os.environ.get("CLOUDINARY_URL")
            if "CLOUDINARY_URL" in os.environ:
                del os.environ["CLOUDINARY_URL"]

            with self.assertRaises(CloudinaryNotConfiguredError):
                await unconfigured_storage.save_media("test.jpg", b"data")

            if old_url:
                os.environ["CLOUDINARY_URL"] = old_url

        asyncio.run(run_test())


if __name__ == "__main__":
    unittest.main()
