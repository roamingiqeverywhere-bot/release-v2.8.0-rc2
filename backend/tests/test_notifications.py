import unittest
import tempfile
import os
from backend.app.core.config import settings
from backend.app.core.db import init_db
from backend.app.api.endpoints.notifications import (
    register_token,
    refresh_token,
    unregister_token,
    get_notifications,
    mark_read,
    send_test_notification,
    RegisterTokenRequest,
    UnregisterTokenRequest,
    SendNotificationRequest
)

class TestNotificationsModule(unittest.IsolatedAsyncioTestCase):
    @classmethod
    def setUpClass(cls):
        cls.temp_db = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        cls.temp_db_path = cls.temp_db.name
        cls.temp_db.close()
        settings.DATABASE_PATH = cls.temp_db_path
        
        init_db()

    @classmethod
    def tearDownClass(cls):
        if os.path.exists(cls.temp_db_path):
            try:
                os.unlink(cls.temp_db_path)
            except Exception:
                pass

    async def test_01_register_and_refresh_fcm_token(self):
        user_ctx = {"user_id": "user_notif_test", "role": "CUSTOMER"}
        reg_req = RegisterTokenRequest(
            user_id="user_notif_test",
            fcm_token="fcm_token_sample_12345",
            device_type="ANDROID"
        )
        res1 = await register_token(reg_req, current_user=user_ctx)
        self.assertEqual(res1["status"], "SUCCESS")
        self.assertTrue(res1["fcm_token_registered"])

        # Refresh
        ref_req = RegisterTokenRequest(
            user_id="user_notif_test",
            fcm_token="fcm_token_sample_67890",
            device_type="ANDROID"
        )
        res2 = await refresh_token(ref_req, current_user=user_ctx)
        self.assertEqual(res2["status"], "SUCCESS")

    async def test_02_send_and_retrieve_notification(self):
        user_ctx = {"user_id": "user_notif_test", "role": "CUSTOMER"}
        send_req = SendNotificationRequest(
            user_id="user_notif_test",
            title="Booking Confirmed! 🎉",
            body="Your Goa Sun & Sand group trip booking is confirmed.",
            category="BOOKING",
            data={"booking_id": "bk_goa_999"}
        )
        send_res = await send_test_notification(send_req)
        self.assertEqual(send_res["status"], "SUCCESS")
        self.assertTrue(send_res["in_app_saved"])
        notif_id = send_res["notification_id"]

        # Retrieve user notifications
        list_res = await get_notifications("user_notif_test", current_user=user_ctx)
        self.assertTrue(len(list_res) >= 1)
        self.assertEqual(list_res[0]["title"], "Booking Confirmed! 🎉")

        # Mark read
        read_res = await mark_read(notif_id, current_user=user_ctx)
        self.assertEqual(read_res["status"], "SUCCESS")
        self.assertTrue(read_res["is_read"])

    async def test_03_unregister_fcm_token(self):
        user_ctx = {"user_id": "user_notif_test", "role": "CUSTOMER"}
        unreg_req = UnregisterTokenRequest(user_id="user_notif_test")
        unreg_res = await unregister_token(unreg_req, current_user=user_ctx)
        self.assertEqual(unreg_res["status"], "SUCCESS")
        self.assertTrue(unreg_res["token_removed"])

if __name__ == "__main__":
    unittest.main()
