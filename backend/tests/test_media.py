import unittest
import tempfile
import os
import shutil
import json
import hashlib
from pathlib import Path
from unittest.mock import patch, AsyncMock
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.app.services.storage_service import storage_service
from backend.app.api.endpoints.media import (
    upload_media,
    get_media_file,
    list_media_assets,
    get_media_asset,
    delete_media_by_id,
    delete_media_by_public_id,
    generate_media_upload_signature,
    record_uploaded_media,
    MediaSignatureRequest,
    MediaRecordRequest,
    upload_customer_profile_photo,
    remove_customer_profile_photo,
)
from backend.app.core.auth import HTTPException


class DummyUploadFile:
    def __init__(self, filename: str, content: bytes, content_type: str = "image/jpeg"):
        self.filename = filename
        self.content_type = content_type
        self._content = content

    async def read(self):
        return self._content


class TestMediaStorageModule(unittest.IsolatedAsyncioTestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp_dir = tempfile.mkdtemp(prefix="media_test_")
        cls._orig_db_path = settings.DATABASE_PATH
        cls.temp_db_path = os.path.join(cls.temp_dir, "media_test.db")
        settings.DATABASE_PATH = cls.temp_db_path
        init_db()
        storage_service.set_test_directory(Path(cls.temp_dir))
        cls.mock_user = {"sub": "user_media_test", "user_id": "user_media_test", "email": "media@roamingiq.in", "role": "CUSTOMER", "is_admin": False}
        cls.other_user = {"sub": "user_other_test", "user_id": "user_other_test", "email": "other@roamingiq.in", "role": "CUSTOMER", "is_admin": False}
        cls.admin_user = {"sub": "user_admin_001", "user_id": "user_admin_001", "email": "admin@roamingiq.in", "role": "ADMIN", "is_admin": True}
        cls.superadmin_user = {"sub": "user_super_001", "user_id": "user_super_001", "email": "super@roamingiq.in", "role": "SUPERADMIN", "is_admin": True}

    @classmethod
    def tearDownClass(cls):
        storage_service.test_storage_dir = None
        settings.DATABASE_PATH = cls._orig_db_path
        if os.path.exists(cls.temp_dir):
            shutil.rmtree(cls.temp_dir, ignore_errors=True)


    async def test_customer_profile_photo_is_owned_and_persisted(self):
        with connect() as c:
            c.execute(
                "INSERT OR IGNORE INTO users (id,email,password_hash,salt,full_name,role,status,created_at) VALUES (?,?,?,?,?,?,?,?)",
                (self.mock_user["user_id"], self.mock_user["email"], "hash", "salt", "Media Test", "CUSTOMER", "ACTIVE", 1.0),
            )
        stored_url = "https://res.cloudinary.com/roamingiq/image/upload/profile.jpg"
        with patch.object(storage_service, "save_media", new=AsyncMock(return_value={
            "secure_url": stored_url, "url": stored_url, "public_id": "roamingiq/profile_photos/profile",
            "folder": "profile_photos", "filename": "profile.jpg", "resource_type": "image"
        })) as save:
            result = await upload_customer_profile_photo(
                DummyUploadFile("profile.jpg", b"\xff\xd8\xff" + b"A" * 128),
                current_user=self.mock_user,
            )
        self.assertEqual(result["avatar_url"], stored_url)
        save.assert_awaited_once()
        with connect() as c:
            row = c.execute("SELECT avatar_url FROM users WHERE id=?", (self.mock_user["user_id"],)).fetchone()
        self.assertEqual(row["avatar_url"], stored_url)

        with self.assertRaises(HTTPException) as denied:
            await upload_customer_profile_photo(
                DummyUploadFile("profile.jpg", b"\xff\xd8\xff", "image/jpeg"),
                current_user=self.admin_user,
            )
        self.assertEqual(denied.exception.status_code, 403)

        removed = await remove_customer_profile_photo(current_user=self.mock_user)
        self.assertEqual(removed["avatar_url"], "")
        with connect() as c:
            row = c.execute("SELECT avatar_url FROM users WHERE id=?", (self.mock_user["user_id"],)).fetchone()
        self.assertEqual(row["avatar_url"], "")

    async def test_profile_photo_rejects_non_image_and_oversized_files(self):
        with self.assertRaises(HTTPException) as mime_error:
            await upload_customer_profile_photo(
                DummyUploadFile("payload.svg", b"<svg/>", "image/svg+xml"),
                current_user=self.mock_user,
            )
        self.assertEqual(mime_error.exception.status_code, 415)
        with self.assertRaises(HTTPException) as size_error:
            await upload_customer_profile_photo(
                DummyUploadFile("large.jpg", b"x" * (5 * 1024 * 1024 + 1)),
                current_user=self.mock_user,
            )
        self.assertEqual(size_error.exception.status_code, 413)

    async def test_01_valid_image_upload_and_retrieval(self):
        fake_jpg_content = b"\xFF\xD8\xFF\xE0\x00\x10JFIF" + b"A" * 1024
        upload_file_obj = DummyUploadFile("test_photo.jpg", fake_jpg_content)

        # Customer upload strictly rejected with 403
        with self.assertRaises(HTTPException) as cust_ctx:
            await upload_media(file=upload_file_obj, folder="destinations", current_user=self.mock_user)
        self.assertEqual(cust_ctx.exception.status_code, 403)

        # Admin upload succeeds on approved content folder
        res = await upload_media(file=upload_file_obj, folder="destinations", current_user=self.admin_user)
        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["folder"], "destinations")
        self.assertEqual(res["approval_status"], "APPROVED")
        self.assertTrue(res["url"].startswith("/media/file/destinations/"))
        self.assertIn("asset_id", res)

        # Test File Retrieval
        filename = res["filename"]
        file_resp = await get_media_file(folder="destinations", filename=filename)
        self.assertEqual(file_resp.media_type, "image/jpeg")

    async def test_02_invalid_extension_rejected(self):
        fake_exe_content = b"MZ" + b"X" * 100
        upload_file_obj = DummyUploadFile("malicious.exe", fake_exe_content)

        with self.assertRaises(HTTPException) as ctx:
            await upload_media(file=upload_file_obj, folder="destinations", current_user=self.admin_user)
        self.assertEqual(ctx.exception.status_code, 400)
        self.assertIn("Unsupported file format", ctx.exception.detail)

    async def test_03_file_size_exceeded_rejected(self):
        huge_content = b"0" * (26 * 1024 * 1024)
        upload_file_obj = DummyUploadFile("huge_photo.png", huge_content)

        with self.assertRaises(HTTPException) as ctx:
            await upload_media(file=upload_file_obj, folder="destinations", current_user=self.admin_user)
        self.assertEqual(ctx.exception.status_code, 400)
        self.assertIn("exceeds the maximum allowed 25 MB limit", ctx.exception.detail)

    async def test_04_authenticated_cloudinary_upload_and_signature(self):
        orig_test_dir = storage_service.test_storage_dir
        orig_url = settings.CLOUDINARY_URL
        orig_name = settings.CLOUDINARY_CLOUD_NAME
        orig_key = settings.CLOUDINARY_API_KEY
        orig_secret = settings.CLOUDINARY_API_SECRET

        storage_service.test_storage_dir = None
        settings.CLOUDINARY_URL = "cloudinary://test_key_123:test_secret_xyz@testcloud"
        settings.CLOUDINARY_CLOUD_NAME = ""
        settings.CLOUDINARY_API_KEY = ""
        settings.CLOUDINARY_API_SECRET = ""

        captured = {}

        class FakeResponse:
            def __init__(self, payload):
                self._payload = json.dumps(payload).encode("utf-8")

            def read(self):
                return self._payload

            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, tb):
                return False

        def fake_urlopen(req, timeout=30):
            captured["url"] = req.full_url
            captured["body"] = req.data
            captured["content_type"] = req.headers.get("Content-type") or req.headers.get("Content-Type")
            return FakeResponse({
                "secure_url": "https://res.cloudinary.com/testcloud/image/upload/v1/roamingiq/destinations/sample.jpg",
                "public_id": "roamingiq/destinations/sample",
                "resource_type": "image",
            })

        try:
            creds = storage_service.get_cloudinary_credentials()
            self.assertEqual(creds, ("testcloud", "test_key_123", "test_secret_xyz"))

            expected_sig = hashlib.sha1(
                b"folder=roamingiq/destinations&public_id=abc123&timestamp=1700000000test_secret_xyz"
            ).hexdigest()
            self.assertEqual(
                storage_service.generate_cloudinary_signature(
                    {"timestamp": "1700000000", "folder": "roamingiq/destinations", "public_id": "abc123"},
                    "test_secret_xyz",
                ),
                expected_sig,
            )

            with patch("urllib.request.urlopen", side_effect=fake_urlopen):
                fake_jpg = b"\xFF\xD8\xFF\xE0\x00\x10JFIF" + b"B" * 256
                res = await upload_media(
                    file=DummyUploadFile("story.jpg", fake_jpg),
                    folder="destinations",
                    current_user=self.admin_user,
                )

            self.assertEqual(captured["url"], "https://api.cloudinary.com/v1_1/testcloud/auto/upload")
            self.assertIn("multipart/form-data; boundary=", captured["content_type"])
            self.assertIn(b'name="api_key"\r\n\r\ntest_key_123', captured["body"])
            self.assertIn(b'name="signature"', captured["body"])
            self.assertIn(b'name="timestamp"', captured["body"])
            self.assertIn(b'name="folder"\r\n\r\nroamingiq/destinations', captured["body"])
            self.assertNotIn(b"unsigned_preset", captured["body"])

            self.assertEqual(res["storage_provider"], "CLOUDINARY")
            self.assertEqual(res["secure_url"], "https://res.cloudinary.com/testcloud/image/upload/v1/roamingiq/destinations/sample.jpg")
            self.assertEqual(res["url"], res["secure_url"])
            self.assertEqual(res["public_id"], "roamingiq/destinations/sample")
            self.assertEqual(res["resource_type"], "image")

            # Approved admin asset is visible read-only to authenticated customer sessions
            persisted = await get_media_asset(res["asset_id"], current_user=self.other_user)
            self.assertEqual(persisted["secure_url"], res["secure_url"])
            self.assertEqual(persisted["public_id"], "roamingiq/destinations/sample")
            self.assertEqual(persisted["uploader_id"], self.admin_user["user_id"])
        finally:
            storage_service.test_storage_dir = orig_test_dir
            settings.CLOUDINARY_URL = orig_url
            settings.CLOUDINARY_CLOUD_NAME = orig_name
            settings.CLOUDINARY_API_KEY = orig_key
            settings.CLOUDINARY_API_SECRET = orig_secret

    async def test_05_cloudinary_configured_failure_does_not_fallback_silently(self):
        orig_test_dir = storage_service.test_storage_dir
        orig_url = settings.CLOUDINARY_URL
        storage_service.test_storage_dir = None
        settings.CLOUDINARY_URL = "cloudinary://k:s@cloud"

        try:
            with patch("urllib.request.urlopen", side_effect=RuntimeError("network error")):
                with self.assertRaises(HTTPException) as ctx:
                    await upload_media(
                        file=DummyUploadFile("banner.png", b"\x89PNG\r\n\x1a\n" + b"C" * 64),
                        folder="banners",
                        current_user=self.admin_user,
                    )
            self.assertEqual(ctx.exception.status_code, 500)
            self.assertIn("Cloudinary upload failed", ctx.exception.detail)
        finally:
            storage_service.test_storage_dir = orig_test_dir
            settings.CLOUDINARY_URL = orig_url

    async def test_06_video_upload_and_cross_user_visibility_after_restart(self):
        fake_mp4 = b"\x00\x00\x00\x18ftypmp42" + b"V" * 512
        res = await upload_media(
            file=DummyUploadFile("reel_goa.mp4", fake_mp4),
            folder="packages",
            current_user=self.admin_user,
        )
        self.assertEqual(res["resource_type"], "video")
        self.assertEqual(res["content_type"], "video/mp4")

        listing = await list_media_assets(folder="packages", current_user=self.other_user)
        ids = [a["id"] for a in listing["assets"]]
        self.assertIn(res["asset_id"], ids)

        asset = await get_media_asset(res["asset_id"], current_user=self.other_user)
        self.assertEqual(asset["resource_type"], "video")
        self.assertEqual(asset["secure_url"], res["secure_url"])

    async def test_07_cross_user_delete_denied_and_signed_cloudinary_destroy_succeeds(self):
        orig_test_dir = storage_service.test_storage_dir
        orig_url = settings.CLOUDINARY_URL
        storage_service.test_storage_dir = None
        settings.CLOUDINARY_URL = "cloudinary://del_key:del_secret@delcloud"

        calls = []

        class FakeResponse:
            def __init__(self, payload):
                self._payload = json.dumps(payload).encode("utf-8")

            def read(self):
                return self._payload

            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, tb):
                return False

        def fake_urlopen(req, timeout=30):
            calls.append({"url": req.full_url, "data": req.data})
            if req.full_url.endswith("/auto/upload"):
                return FakeResponse({
                    "secure_url": "https://res.cloudinary.com/delcloud/video/upload/v1/roamingiq/packages/clip1.mp4",
                    "public_id": "roamingiq/packages/clip1",
                    "resource_type": "video",
                })
            return FakeResponse({"result": "ok"})

        try:
            with patch("urllib.request.urlopen", side_effect=fake_urlopen):
                up = await upload_media(
                    file=DummyUploadFile("clip1.mp4", b"\x00\x00\x00\x18ftypmp42" + b"Z" * 128),
                    folder="packages",
                    current_user=self.admin_user,
                )

                # Customer cannot delete asset (403)
                with self.assertRaises(HTTPException) as ctx:
                    await delete_media_by_id(up["asset_id"], current_user=self.other_user)
                self.assertEqual(ctx.exception.status_code, 403)

                # Admin can delete via public_id using signed /video/destroy
                del_res = await delete_media_by_public_id(
                    public_id="roamingiq/packages/clip1",
                    current_user=self.admin_user,
                )

            self.assertEqual(del_res["status"], "SUCCESS")
            self.assertEqual(del_res["delete_result"]["result"], "ok")
            destroy_call = calls[-1]
            self.assertEqual(destroy_call["url"], "https://api.cloudinary.com/v1_1/delcloud/video/destroy")
            body_str = destroy_call["data"].decode("utf-8")
            self.assertIn("api_key=del_key", body_str)
            self.assertIn("signature=", body_str)
            self.assertIn("public_id=roamingiq%2Fpackages%2Fclip1", body_str)

            with self.assertRaises(HTTPException) as not_found_ctx:
                await get_media_asset(up["asset_id"], current_user=self.admin_user)
            self.assertEqual(not_found_ctx.exception.status_code, 404)
        finally:
            storage_service.test_storage_dir = orig_test_dir
            settings.CLOUDINARY_URL = orig_url

    async def test_08_cloudinary_delete_failure_fails_closed(self):
        orig_test_dir = storage_service.test_storage_dir
        orig_url = settings.CLOUDINARY_URL
        storage_service.test_storage_dir = None
        settings.CLOUDINARY_URL = "cloudinary://del_key:del_secret@delcloud"

        class FakeResponse:
            def __init__(self, payload):
                self._payload = json.dumps(payload).encode("utf-8")

            def read(self):
                return self._payload

            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, tb):
                return False

        def fake_upload_only(req, timeout=30):
            if req.full_url.endswith("/auto/upload"):
                return FakeResponse({
                    "secure_url": "https://res.cloudinary.com/delcloud/image/upload/v1/roamingiq/cms/banner.jpg",
                    "public_id": "roamingiq/cms/banner",
                    "resource_type": "image",
                })
            raise RuntimeError("cloudinary destroy unreachable")

        try:
            with patch("urllib.request.urlopen", side_effect=fake_upload_only):
                up = await upload_media(
                    file=DummyUploadFile("banner.jpg", b"\xFF\xD8\xFF\xE0" + b"D" * 128),
                    folder="cms",
                    current_user=self.admin_user,
                )
                with self.assertRaises(HTTPException) as ctx:
                    await delete_media_by_id(up["asset_id"], current_user=self.admin_user)
                self.assertEqual(ctx.exception.status_code, 500)
                self.assertIn("Cloudinary deletion failed", ctx.exception.detail)
        finally:
            storage_service.test_storage_dir = orig_test_dir
            settings.CLOUDINARY_URL = orig_url

    async def test_10_signed_upload_signature_and_rbac(self):
        orig_url = settings.CLOUDINARY_URL
        settings.CLOUDINARY_URL = "cloudinary://sig_key:sig_secret@sigcloud"
        try:
            # 1. Customer requesting signature for ANY folder is rejected with 403
            cust_req = MediaSignatureRequest(folder="destinations")
            with self.assertRaises(HTTPException) as ctx_cust:
                await generate_media_upload_signature(cust_req, current_user=self.mock_user)
            self.assertEqual(ctx_cust.exception.status_code, 403)

            # 2. Admin requesting signature for packages succeeds
            pkg_req = MediaSignatureRequest(folder="packages")
            admin_res = await generate_media_upload_signature(pkg_req, current_user=self.admin_user)
            self.assertEqual(admin_res["cloud_name"], "sigcloud")
            self.assertEqual(admin_res["api_key"], "sig_key")
            self.assertEqual(admin_res["folder"], "roamingiq/packages")
            self.assertTrue(bool(admin_res["signature"]))
            self.assertIn("https://api.cloudinary.com/v1_1/sigcloud", admin_res["upload_url"])

            # 3. SuperAdmin requesting signature for any folder succeeds
            sa_res = await generate_media_upload_signature(MediaSignatureRequest(folder="archive"), current_user=self.superadmin_user)
            self.assertEqual(sa_res["folder"], "roamingiq/archive")
            self.assertTrue(bool(sa_res["signature"]))
        finally:
            settings.CLOUDINARY_URL = orig_url

    async def test_11_record_uploaded_media(self):
        # Customer record attempt rejected with 403
        cust_req = MediaRecordRequest(
            public_id="roamingiq/destinations/cust_123",
            secure_url="https://res.cloudinary.com/sigcloud/image/upload/v1/roamingiq/destinations/cust_123.jpg",
            folder="destinations",
        )
        with self.assertRaises(HTTPException) as ctx:
            await record_uploaded_media(cust_req, current_user=self.mock_user)
        self.assertEqual(ctx.exception.status_code, 403)

        # Admin record succeeds and appears in list_media_assets
        req = MediaRecordRequest(
            public_id="roamingiq/destinations/client_signed_123",
            secure_url="https://res.cloudinary.com/sigcloud/image/upload/v1/roamingiq/destinations/client_signed_123.jpg",
            folder="destinations",
            resource_type="image",
            filename="client_signed.jpg",
            mime_type="image/jpeg",
            size_bytes=102400,
        )
        res = await record_uploaded_media(req, current_user=self.admin_user)
        self.assertEqual(res["status"], "RECORDED")
        self.assertIn("asset_id", res)
        self.assertEqual(res["public_id"], "roamingiq/destinations/client_signed_123")

        listed = await list_media_assets(folder="destinations", current_user=self.mock_user)
        matching = [a for a in listed["assets"] if a["public_id"] == "roamingiq/destinations/client_signed_123"]
        self.assertEqual(len(matching), 1)


if __name__ == "__main__":
    unittest.main()
