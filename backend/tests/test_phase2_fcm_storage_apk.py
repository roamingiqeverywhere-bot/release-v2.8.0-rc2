import hashlib
import json
import logging
import os
import tempfile
import unittest
from pathlib import Path
from unittest import mock

from backend.app.api.endpoints import notifications as notif_ep
from backend.app.api.endpoints import private_storage as storage_ep
from backend.app.core.auth import HTTPException
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.app.main import (
    KNOWN_DEBUG_SIGNER_SHA256,
    download_final_apk,
    download_verified_release_apk,
    get_apk_distribution_metadata,
    landing_page,
)
from backend.app.services import fcm_service as fcm_mod
from backend.app.services.fcm_service import FCMNotificationService, mask_fcm_token
from backend.app.services.firebase_storage_service import (
    MAX_PRIVATE_FILE_BYTES,
    firebase_storage_service,
)


class _DummyUploadFile:
    def __init__(self, filename: str, content_type: str, data: bytes):
        self.filename = filename
        self.content_type = content_type
        self._data = data

    async def read(self) -> bytes:
        return self._data


class _FakeUnregisteredError(Exception):
    code = "UNREGISTERED"


class _FakeSenderIdMismatchError(Exception):
    code = "SENDER_ID_MISMATCH"


class _FakeInvalidArgumentError(Exception):
    code = "INVALID_ARGUMENT"


class _FakeUnavailableError(Exception):
    code = "UNAVAILABLE"


class TestPhase2FcmStorageAndApk(unittest.IsolatedAsyncioTestCase):
    @classmethod
    def setUpClass(cls):
        cls._prev_db_path = settings.DATABASE_PATH
        cls.temp_db = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        cls.temp_db_path = cls.temp_db.name
        cls.temp_db.close()
        settings.DATABASE_PATH = cls.temp_db_path
        init_db()

        # Seed a test booking and support thread for RBAC ownership verification
        with connect() as c:
            c.execute(
                """
                INSERT OR REPLACE INTO bookings
                    (id, user_id, item_title, category, amount_paid_inr, status, date, reference_number, operator_id, guest_name, created_at)
                VALUES ('bk_p2_owner', 'usr_alice', 'Konkan Retreat', 'PACKAGE', 12000, 'CONFIRMED', '2026-12-01', 'REF-P2-1', 'op_alpha', 'Alice Traveler', 1700000000.0)
                """
            )
            c.execute(
                """
                INSERT OR REPLACE INTO support_threads
                    (id, user_id, user_name, user_email, subject, status, created_at, updated_at)
                VALUES ('thr_p2_alice', 'usr_alice', 'Alice', 'alice@roamingiq.in', 'Invoice Query', 'OPEN', 1700000000.0, 1700000000.0)
                """
            )

    @classmethod
    def tearDownClass(cls):
        firebase_storage_service._memory_store_for_testing = None
        settings.DATABASE_PATH = cls._prev_db_path
        if os.path.exists(cls.temp_db_path):
            try:
                os.unlink(cls.temp_db_path)
            except Exception:
                pass

    def setUp(self):
        firebase_storage_service._memory_store_for_testing = {}

    def tearDown(self):
        firebase_storage_service._memory_store_for_testing = None

    # =========================================================================
    # FCM-03: Multi-device lifecycle, ownership, rate-limiting, error handling
    # =========================================================================

    async def test_01_fcm_multi_device_register_refresh_and_single_device_unregister(self):
        alice = {"user_id": "usr_fcm_alice", "role": "CUSTOMER"}
        bob = {"user_id": "usr_fcm_bob", "role": "CUSTOMER"}

        tok_phone = "fcm_tok_android_phone_alpha_1234567890"
        tok_tablet = "fcm_tok_android_tablet_beta_0987654321"
        tok_phone_rotated = "fcm_tok_android_phone_rotated_55555555"

        r1 = await notif_ep.register_token(
            notif_ep.RegisterTokenRequest(user_id="usr_fcm_alice", fcm_token=tok_phone, device_id="dev_phone_1"),
            current_user=alice,
        )
        self.assertEqual(r1["status"], "SUCCESS")

        r2 = await notif_ep.register_token(
            notif_ep.RegisterTokenRequest(user_id="usr_fcm_alice", fcm_token=tok_tablet, device_id="dev_tablet_2"),
            current_user=alice,
        )
        self.assertEqual(r2["status"], "SUCCESS")

        devices = await notif_ep.list_my_devices(current_user=alice)
        self.assertEqual(devices["count"], 2)
        # Raw tokens must NEVER be returned in device listing
        for d in devices["devices"]:
            self.assertNotIn(tok_phone, str(d))
            self.assertNotIn(tok_tablet, str(d))
            self.assertTrue(d["token_fingerprint"].startswith("fcm_sha256:"))

        # Rotate phone token on same device_id -> count remains 2
        await notif_ep.refresh_token(
            notif_ep.RegisterTokenRequest(user_id="usr_fcm_alice", fcm_token=tok_phone_rotated, device_id="dev_phone_1"),
            current_user=alice,
        )
        devices_after_rotate = await notif_ep.list_my_devices(current_user=alice)
        self.assertEqual(devices_after_rotate["count"], 2)

        # Ownership enforcement: Bob cannot register or unregister Alice's token
        with self.assertRaises(HTTPException) as ctx:
            await notif_ep.register_token(
                notif_ep.RegisterTokenRequest(user_id="usr_fcm_alice", fcm_token="fcm_hijack_token_9999999"),
                current_user=bob,
            )
        self.assertEqual(ctx.exception.status_code, 403)

        with self.assertRaises(HTTPException) as ctx2:
            await notif_ep.unregister_token(
                notif_ep.UnregisterTokenRequest(user_id="usr_fcm_alice", device_id="dev_phone_1"),
                current_user=bob,
            )
        self.assertEqual(ctx2.exception.status_code, 403)

        # Unregister only phone device -> tablet remains active
        unreg_one = await notif_ep.unregister_token(
            notif_ep.UnregisterTokenRequest(user_id="usr_fcm_alice", device_id="dev_phone_1"),
            current_user=alice,
        )
        self.assertEqual(unreg_one["removed_count"], 1)
        remaining = await notif_ep.list_my_devices(current_user=alice)
        self.assertEqual(remaining["count"], 1)
        self.assertEqual(remaining["devices"][0]["device_id"], "dev_tablet_2")

        # Shared device handover: Bob signs in on Alice's tablet with same physical token -> reassigned safely
        await notif_ep.register_token(
            notif_ep.RegisterTokenRequest(user_id="usr_fcm_bob", fcm_token=tok_tablet, device_id="dev_tablet_2"),
            current_user=bob,
        )
        self.assertEqual((await notif_ep.list_my_devices(current_user=alice))["count"], 0)
        self.assertEqual((await notif_ep.list_my_devices(current_user=bob))["count"], 1)

    async def test_02_fcm_delivery_invalid_token_cleanup_transient_retention_and_log_redaction(self):
        uid = "usr_fcm_delivery_test"
        valid_tok = "fcm_secret_valid_tok_11111111111111"
        stale_unreg_tok = "fcm_secret_stale_unreg_222222222222"
        stale_mismatch_tok = "fcm_secret_mismatch_33333333333333"
        transient_tok = "fcm_secret_transient_44444444444444"

        svc = FCMNotificationService()
        svc.register_token(uid, valid_tok, device_id="d1")
        svc.register_token(uid, stale_unreg_tok, device_id="d2")
        svc.register_token(uid, stale_mismatch_tok, device_id="d3")
        svc.register_token(uid, transient_tok, device_id="d4")

        class _FakeNotification:
            def __init__(self, title, body):
                self.title = title
                self.body = body

        class _FakeMessage:
            def __init__(self, notification, data, token, android=None):
                self.notification = notification
                self.data = data
                self.token = token
                self.android = android

        class _FakeMessaging:
            Notification = _FakeNotification
            Message = _FakeMessage
            UnregisteredError = _FakeUnregisteredError
            SenderIdMismatchError = _FakeSenderIdMismatchError

            @staticmethod
            def send(message):
                if message.token == valid_tok:
                    return "projects/gen-lang-client-0216358619/messages/msg_ok_1"
                if message.token == stale_unreg_tok:
                    raise _FakeUnregisteredError("Requested entity was not found.")
                if message.token == stale_mismatch_tok:
                    raise _FakeSenderIdMismatchError("Mismatched credential")
                if message.token == transient_tok:
                    raise _FakeUnavailableError("Temporary backend timeout")
                return "ok"

        svc.firebase_initialized = True
        with mock.patch.object(fcm_mod, "messaging", _FakeMessaging), mock.patch.object(
            fcm_mod, "HAS_FIREBASE_ADMIN", True
        ), self.assertLogs(fcm_mod.logger, level=logging.INFO) as captured_logs:
            res = svc.send_notification(
                user_id=uid,
                title="Booking Confirmed",
                body="Your Konkan escape is confirmed.",
                category="BOOKING",
                data={"booking_id": "bk_p2_owner"},
            )

        self.assertEqual(res["status"], "SUCCESS")
        self.assertEqual(res["devices_targeted"], 4)
        self.assertEqual(res["devices_succeeded"], 1)
        self.assertEqual(res["invalid_tokens_cleaned"], 2)
        self.assertEqual(res["transient_failures"], 1)
        self.assertTrue(res["in_app_saved"])

        # Permanently invalid tokens (d2, d3) must be purged; valid (d1) + transient (d4) must remain
        remaining_ids = {d["device_id"] for d in svc.list_user_devices(uid)}
        self.assertEqual(remaining_ids, {"d1", "d4"})

        # Raw FCM tokens must NEVER appear in logs (only masked fingerprints)
        all_logs = "\n".join(captured_logs.output)
        for raw_tok in (valid_tok, stale_unreg_tok, stale_mismatch_tok, transient_tok):
            self.assertNotIn(raw_tok, all_logs)
        self.assertIn(mask_fcm_token(valid_tok), all_logs)

    async def test_03_fcm_send_test_rate_limiting_and_cloud_run_adc_init(self):
        admin_ctx = {"user_id": "admin_rate_test", "role": "ADMIN", "is_admin": True}
        prev_limit = settings.FCM_TEST_RATE_LIMIT_PER_MINUTE
        settings.FCM_TEST_RATE_LIMIT_PER_MINUTE = 2
        try:
            req = notif_ep.SendNotificationRequest(
                user_id="usr_rate_target",
                title="Test",
                body="Ping",
                category="SYSTEM",
            )
            r1 = await notif_ep.send_test_notification(req, request=None, admin_user=admin_ctx)
            r2 = await notif_ep.send_test_notification(req, request=None, admin_user=admin_ctx)
            self.assertEqual(r1["status"], "SUCCESS")
            self.assertEqual(r2["status"], "SUCCESS")

            with self.assertRaises(HTTPException) as ctx:
                await notif_ep.send_test_notification(req, request=None, admin_user=admin_ctx)
            self.assertEqual(ctx.exception.status_code, 429)
        finally:
            settings.FCM_TEST_RATE_LIMIT_PER_MINUTE = prev_limit

        # Verify Cloud Run ADC initialization path when K_SERVICE is set
        fake_fb_admin = mock.MagicMock()
        fake_fb_admin._apps = {}
        fake_creds = mock.MagicMock()
        fake_creds.ApplicationDefault.return_value = "ADC_CRED_OBJ"
        with mock.patch.object(fcm_mod, "HAS_FIREBASE_ADMIN", True), mock.patch.object(
            fcm_mod, "firebase_admin", fake_fb_admin
        ), mock.patch.object(fcm_mod, "credentials", fake_creds), mock.patch.dict(
            os.environ, {"K_SERVICE": "roamingiq-backend"}, clear=False
        ):
            svc_adc = FCMNotificationService()
            self.assertTrue(svc_adc.firebase_initialized)
            self.assertEqual(svc_adc.credential_source, "APPLICATION_DEFAULT_CREDENTIALS")
            fake_creds.ApplicationDefault.assert_called_once()
            fake_fb_admin.initialize_app.assert_called_once()

    # =========================================================================
    # STR-01 & STR-02: Firebase Storage RBAC, Validation, Signed URLs, Rules
    # =========================================================================

    async def test_04_private_storage_upload_rbac_signed_url_download_and_delete(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        bob = {"user_id": "usr_bob", "role": "CUSTOMER"}
        op_alpha = {"user_id": "op_alpha", "role": "OPERATOR", "operator_id": "op_alpha"}
        op_beta = {"user_id": "op_beta", "role": "OPERATOR", "operator_id": "op_beta"}
        admin = {"user_id": "admin_1", "role": "ADMIN", "is_admin": True}

        status_res = await storage_ep.get_private_storage_status(current_user=alice)
        self.assertEqual(status_res["storage"]["provider"], "FIREBASE_STORAGE")
        self.assertEqual(status_res["storage"]["public_media_provider"], "CLOUDINARY")
        self.assertEqual(status_res["storage"]["bucket"], "gen-lang-client-0216358619.firebasestorage.app")

        # 1. Alice uploads private booking invoice PDF
        pdf_bytes = b"%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF"
        up_res = await storage_ep.upload_private_document(
            file=_DummyUploadFile("Booking Invoice #1.pdf", "application/pdf", pdf_bytes),
            category="INVOICE",
            booking_id="bk_p2_owner",
            support_thread_id=None,
            operator_id=None,
            current_user=alice,
        )
        self.assertEqual(up_res["status"], "SUCCESS")
        fdoc = up_res["file"]
        file_id = fdoc["id"]
        self.assertEqual(fdoc["visibility"], "PRIVATE")
        self.assertEqual(fdoc["storage_provider"], "FIREBASE_STORAGE")
        self.assertTrue(fdoc["object_path"].startswith("private/invoices/usr_alice/bk_p2_owner/"))
        self.assertEqual(fdoc["sha256"], hashlib.sha256(pdf_bytes).hexdigest())

        # Zero duplication into Cloudinary media_assets
        with connect() as c:
            cld_count = c.execute("SELECT COUNT(*) FROM media_assets WHERE filename LIKE '%Booking_Invoice%'").fetchone()[0]
            self.assertEqual(cld_count, 0)

        # 2. Alice can list, get signed URL, and stream download
        alice_list = await storage_ep.list_private_documents(category="INVOICE", booking_id="bk_p2_owner", support_thread_id=None, limit=50, current_user=alice)
        self.assertEqual(alice_list["count"], 1)

        dl_url = await storage_ep.get_private_document_download_url(file_id=file_id, expires_in=180, current_user=alice)
        self.assertEqual(dl_url["visibility"], "PRIVATE")
        self.assertIn("X-Goog-Algorithm=GOOG4-RSA-SHA256", dl_url["download_url"])
        self.assertEqual(dl_url["expires_in_seconds"], 180)

        stream_resp = await storage_ep.download_private_document_stream(file_id=file_id, current_user=alice)
        self.assertEqual(stream_resp.body, pdf_bytes)
        self.assertEqual(stream_resp.headers["Cache-Control"], "private, no-store, max-age=0")

        # 3. Bob MUST NOT see, sign, download, or delete Alice's invoice
        bob_list = await storage_ep.list_private_documents(category=None, booking_id=None, support_thread_id=None, limit=50, current_user=bob)
        self.assertTrue(all(x["id"] != file_id for x in bob_list["files"]))
        for fn in (
            lambda: storage_ep.get_private_document_metadata(file_id=file_id, current_user=bob),
            lambda: storage_ep.get_private_document_download_url(file_id=file_id, expires_in=None, current_user=bob),
            lambda: storage_ep.download_private_document_stream(file_id=file_id, current_user=bob),
            lambda: storage_ep.delete_private_document(file_id=file_id, current_user=bob),
        ):
            with self.assertRaises(HTTPException) as exc_ctx:
                await fn()
            self.assertEqual(exc_ctx.exception.status_code, 403)

        # 4. Customer cannot upload OPERATOR_KYC; Operator can upload own KYC; other Operator blocked; Admin allowed
        with self.assertRaises(HTTPException) as cust_kyc_ctx:
            await storage_ep.upload_private_document(
                file=_DummyUploadFile("gst.pdf", "application/pdf", pdf_bytes),
                category="OPERATOR_KYC",
                booking_id=None,
                support_thread_id=None,
                operator_id="op_alpha",
                current_user=alice,
            )
        self.assertEqual(cust_kyc_ctx.exception.status_code, 403)

        kyc_res = await storage_ep.upload_private_document(
            file=_DummyUploadFile("gst_cert.pdf", "application/pdf", pdf_bytes),
            category="OPERATOR_KYC",
            booking_id=None,
            support_thread_id=None,
            operator_id="op_alpha",
            current_user=op_alpha,
        )
        kyc_id = kyc_res["file"]["id"]
        self.assertTrue(kyc_res["file"]["object_path"].startswith("private/kyc/op_alpha/"))

        with self.assertRaises(HTTPException) as other_op_ctx:
            await storage_ep.get_private_document_download_url(file_id=kyc_id, expires_in=None, current_user=op_beta)
        self.assertEqual(other_op_ctx.exception.status_code, 403)

        admin_dl = await storage_ep.get_private_document_download_url(file_id=kyc_id, expires_in=None, current_user=admin)
        self.assertEqual(admin_dl["status"], "SUCCESS")

        # 5. Owner delete succeeds and hides subsequent reads
        del_res = await storage_ep.delete_private_document(file_id=file_id, current_user=alice)
        self.assertTrue(del_res["deleted"])
        with self.assertRaises(HTTPException) as gone_ctx:
            await storage_ep.get_private_document_metadata(file_id=file_id, current_user=alice)
        self.assertEqual(gone_ctx.exception.status_code, 404)

    async def test_05_private_storage_rejects_traversal_spoofing_oversize_and_unconfigured(self):
        alice = {"user_id": "usr_alice", "role": "CUSTOMER"}
        valid_pdf = b"%PDF-1.7\nbody"

        # Path traversal filename
        for bad_name in ("../../etc/passwd.pdf", "..\\secret.pdf", "nested/file.pdf", "evil\x00.pdf"):
            with self.assertRaises(HTTPException) as ctx:
                await storage_ep.upload_private_document(
                    file=_DummyUploadFile(bad_name, "application/pdf", valid_pdf),
                    category="PRIVATE_DOCUMENT",
                    booking_id=None,
                    support_thread_id=None,
                    operator_id=None,
                    current_user=alice,
                )
            self.assertEqual(ctx.exception.status_code, 400)

        # Disallowed executable / HTML / SVG extensions
        for bad_name, mime in (("malware.apk", "application/vnd.android.package-archive"), ("xss.svg", "image/svg+xml"), ("script.html", "text/html")):
            with self.assertRaises(HTTPException) as ctx:
                await storage_ep.upload_private_document(
                    file=_DummyUploadFile(bad_name, mime, b"<svg/>"),
                    category="PRIVATE_DOCUMENT",
                    booking_id=None,
                    support_thread_id=None,
                    operator_id=None,
                    current_user=alice,
                )
            self.assertEqual(ctx.exception.status_code, 400)

        # Spoofed PDF magic bytes
        with self.assertRaises(HTTPException) as spoof_ctx:
            await storage_ep.upload_private_document(
                file=_DummyUploadFile("fake.pdf", "application/pdf", b"NOT_A_REAL_PDF_HEADER"),
                category="PRIVATE_DOCUMENT",
                booking_id=None,
                support_thread_id=None,
                operator_id=None,
                current_user=alice,
            )
        self.assertEqual(spoof_ctx.exception.status_code, 400)

        # Oversize file (> 15 MB)
        with self.assertRaises(HTTPException) as size_ctx:
            await storage_ep.upload_private_document(
                file=_DummyUploadFile("huge.pdf", "application/pdf", b"%PDF-1.4" + b"0" * (MAX_PRIVATE_FILE_BYTES + 1)),
                category="PRIVATE_DOCUMENT",
                booking_id=None,
                support_thread_id=None,
                operator_id=None,
                current_user=alice,
            )
        self.assertEqual(size_ctx.exception.status_code, 400)

        # Fail closed (503) when Firebase Storage credentials are absent and test memory backend is disabled
        firebase_storage_service._memory_store_for_testing = None
        prev_init = firebase_storage_service.firebase_initialized
        firebase_storage_service.firebase_initialized = False
        try:
            with self.assertRaises(HTTPException) as uncfg_ctx:
                await storage_ep.upload_private_document(
                    file=_DummyUploadFile("real.pdf", "application/pdf", valid_pdf),
                    category="PRIVATE_DOCUMENT",
                    booking_id=None,
                    support_thread_id=None,
                    operator_id=None,
                    current_user=alice,
                )
            self.assertEqual(uncfg_ctx.exception.status_code, 503)
        finally:
            firebase_storage_service.firebase_initialized = prev_init

    def test_06_storage_rules_hardened_and_zero_unauthenticated_write_hole(self):
        rules_text = Path("app/storage.rules").read_text(encoding="utf-8")
        self.assertIn("rules_version = '2';", rules_text)
        # The critical <10MB unauthenticated write hole MUST be gone
        self.assertNotIn("isAdmin() || request.resource.size", rules_text)
        # All private operational prefixes must be explicitly default-denied
        for prefix in ("/private/{allPaths=**}", "/invoices/{allPaths=**}", "/kyc/{allPaths=**}", "/support_attachments/{allPaths=**}", "/operational_docs/{allPaths=**}"):
            self.assertIn(f"match {prefix}", rules_text)
        # Catch-all default deny must exist
        self.assertIn("match /{allPaths=**}", rules_text)
        self.assertIn("allow read, write: if false;", rules_text)

    # =========================================================================
    # DIR-02: Controlled Direct APK Distribution Routes & Metadata Truthfulness
    # =========================================================================

    async def test_07_apk_routes_block_unverified_release_and_never_mislabel_debug(self):
        with tempfile.TemporaryDirectory() as td:
            missing_apk = os.path.join(td, "RoamingIQ-2.8.1-release.apk")
            missing_manifest = os.path.join(td, "release_apk_manifest.json")
            with mock.patch.dict(
                os.environ,
                {
                    "VERIFIED_RELEASE_APK_PATH": missing_apk,
                    "VERIFIED_RELEASE_APK_MANIFEST": missing_manifest,
                },
            ):
                meta = await get_apk_distribution_metadata()
                self.assertEqual(meta["package_name"], "com.roamingiq.app.next")
                self.assertEqual(meta["version_name"], "2.8.1")
                self.assertEqual(meta["version_code"], 273)
                self.assertFalse(meta["release_ready"])
                self.assertEqual(meta["signing_status"], "PENDING_RELEASE_SIGNING")
                self.assertIsNone(meta["download_url"])

                rel_resp = await download_verified_release_apk()
                self.assertEqual(rel_resp.status_code, 404)

                html = await landing_page()
                self.assertNotIn('href="/apk_downloads/RoamingIQ-2.8.1.apk"', html)
                self.assertIn("Pending Release Signing Verification", html)

                # Reject release manifest signed by known debug certificate
                fake_apk_bytes = b"PK\x03\x04FAKE_APK_PAYLOAD"
                Path(missing_apk).write_bytes(fake_apk_bytes)
                sha_hex = hashlib.sha256(fake_apk_bytes).hexdigest()
                Path(missing_manifest).write_text(
                    json.dumps(
                        {
                            "package_name": "com.roamingiq.app.next",
                            "version_name": "2.8.1",
                            "version_code": 273,
                            "build_type": "RELEASE",
                            "signing_status": "RELEASE_SIGNED_VERIFIED",
                            "signer_sha256": KNOWN_DEBUG_SIGNER_SHA256,
                            "sha256": sha_hex,
                        }
                    ),
                    encoding="utf-8",
                )
                dbg_rejected = await download_verified_release_apk()
                self.assertEqual(dbg_rejected.status_code, 404)
                self.assertEqual((await get_apk_distribution_metadata())["signing_status"], "REJECTED_DEBUG_CERTIFICATE")

                # Reject release manifest signed by actual workspace debug.keystore SHA-256 (colon or bare hex)
                Path(missing_manifest).write_text(
                    json.dumps(
                        {
                            "package_name": "com.roamingiq.app.next",
                            "version_name": "2.8.1",
                            "version_code": 273,
                            "build_type": "RELEASE",
                            "signing_status": "RELEASE_SIGNED_VERIFIED",
                            "signer_sha256": "61ecdb150b2786e0239d26d60d84c49e2e52494727637156298afe6533752ffa",
                            "sha256": sha_hex,
                        }
                    ),
                    encoding="utf-8",
                )
                ws_dbg_rejected = await download_verified_release_apk()
                self.assertEqual(ws_dbg_rejected.status_code, 404)
                self.assertEqual((await get_apk_distribution_metadata())["signing_status"], "REJECTED_DEBUG_CERTIFICATE")

                # Reject release manifest marked debuggable=True
                Path(missing_manifest).write_text(
                    json.dumps(
                        {
                            "package_name": "com.roamingiq.app.next",
                            "version_name": "2.8.1",
                            "version_code": 273,
                            "build_type": "RELEASE",
                            "signing_status": "RELEASE_SIGNED_VERIFIED",
                            "signer_sha256": "AA:BB:CC:DD:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB",
                            "debuggable": True,
                            "sha256": sha_hex,
                        }
                    ),
                    encoding="utf-8",
                )
                dbg_flag_rejected = await download_verified_release_apk()
                self.assertEqual(dbg_flag_rejected.status_code, 404)
                self.assertEqual((await get_apk_distribution_metadata())["signing_status"], "REJECTED_DEBUGGABLE_APK")

                # Reject checksum mismatch
                Path(missing_manifest).write_text(
                    json.dumps(
                        {
                            "package_name": "com.roamingiq.app.next",
                            "version_name": "2.8.1",
                            "version_code": 273,
                            "build_type": "RELEASE",
                            "signing_status": "RELEASE_SIGNED_VERIFIED",
                            "signer_sha256": "F7:D9:67:CA:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB",
                            "sha256": "0" * 64,
                        }
                    ),
                    encoding="utf-8",
                )
                chk_rejected = await download_verified_release_apk()
                self.assertEqual(chk_rejected.status_code, 404)
                self.assertEqual((await get_apk_distribution_metadata())["signing_status"], "CHECKSUM_MISMATCH")

                # Accept authentic verified release manifest + matching SHA-256
                Path(missing_manifest).write_text(
                    json.dumps(
                        {
                            "package_name": "com.roamingiq.app.next",
                            "version_name": "2.8.1",
                            "version_code": 273,
                            "build_type": "RELEASE",
                            "signing_status": "RELEASE_SIGNED_VERIFIED",
                            "signer_sha256": "F7:D9:67:CA:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB",
                            "sha256": sha_hex,
                        }
                    ),
                    encoding="utf-8",
                )
                ok_meta = await get_apk_distribution_metadata()
                self.assertTrue(ok_meta["release_ready"])
                self.assertEqual(ok_meta["signing_status"], "RELEASE_SIGNED_VERIFIED")
                ok_resp = await download_verified_release_apk()
                self.assertEqual(ok_resp.status_code, 200)
                self.assertEqual(ok_resp.filename, "RoamingIQ-2.8.1-release.apk")

        # Verify /download-apk is bound to download_verified_release_apk (never serves debug APK as official)
        import backend.app.main as main_mod
        if isinstance(getattr(main_mod.app, "routes", None), dict):
            self.assertIs(main_mod.app.routes.get(("GET", "/download-apk")), main_mod.download_verified_release_apk)
        else:
            download_apk_routes = [
                r for r in getattr(main_mod.app, "routes", [])
                if getattr(r, "path", None) == "/download-apk"
            ]
            self.assertTrue(
                any(getattr(r, "endpoint", None) is main_mod.download_verified_release_apk for r in download_apk_routes)
            )

        # Static fallback HTML portal must never claim a debug APK is an official production release
        static_html = Path("public/index.html").read_text(encoding="utf-8")
        self.assertNotIn("Official Android Debug Binary Verified", static_html)
        self.assertIn("Debug APKs are never presented as official releases.", static_html)
        self.assertIn("Download is enabled only after the backend verifies the production signature and SHA-256 checksum.", static_html)


if __name__ == "__main__":
    unittest.main()
