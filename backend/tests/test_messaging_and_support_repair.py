import asyncio
import os
import tempfile
import time
import unittest

from backend.app.api.endpoints.chat_community import (
    SendMessageRequest,
    get_conversation_messages,
    list_conversations,
    send_private_message,
)
from backend.app.api.endpoints.support import (
    StatusUpdateRequest,
    SupportReplyRequest,
    SupportThreadCreateRequest,
    create_support_thread,
    get_support_thread,
    list_support_threads,
    reply_support_thread,
    update_thread_status,
)
from backend.app.core.auth import HTTPException, create_jwt_token, get_current_user
from backend.app.core.config import settings
from backend.app.core.db import connect, init_db
from backend.app.services.fcm_service import fcm_service


class TestMessagingAndSupportRepair(unittest.TestCase):
    """
    Isolated local SQLite regression test suite covering:
    - Customer-to-Customer text-only direct messaging (persistence, history, unread counts, privacy, notifications)
    - Customer-to-Admin & Admin-to-Customer support threads (creation, replies, internal notes, target_user_id)
    - Operator-to-Admin support threads & role-based authorization (CUSTOMER vs OPERATOR vs ADMIN)
    - Native JSON boolean serialization and JWT full_name preservation.
    Never touches production Neon PostgreSQL or Cloud Run.
    """

    def setUp(self):
        self._orig_db = settings.DATABASE_PATH
        self._orig_db_url = getattr(settings, "DATABASE_URL", "")
        self._orig_env = settings.ENVIRONMENT
        self._orig_jwt = settings.JWT_SECRET_KEY

        self._tmp = tempfile.NamedTemporaryFile(suffix=".db", delete=False)
        self._tmp.close()

        settings.DATABASE_PATH = self._tmp.name
        if hasattr(settings, "DATABASE_URL"):
            settings.DATABASE_URL = ""
        settings.ENVIRONMENT = "preview"
        settings.JWT_SECRET_KEY = "unit-test-secret-key-messaging-repair"

        init_db()
        now = time.time()
        with connect() as c:
            users = [
                ("usr_cust_a", "alice@roamingiq.in", "Alice Traveler", "CUSTOMER"),
                ("usr_cust_b", "bob@roamingiq.in", "Bob Explorer", "CUSTOMER"),
                ("usr_cust_c", "charlie@roamingiq.in", "Charlie Outsider", "CUSTOMER"),
                ("usr_op_1", "villa@roamingiq.in", "Goa Beach Villa", "OPERATOR"),
                ("usr_admin_1", "admin@roamingiq.in", "RoamingIQ Admin", "ADMIN"),
            ]
            for uid, email, full_name, role in users:
                c.execute(
                    """
                    INSERT INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
                    VALUES (?, ?, 'hash', 'salt', ?, '', ?, 'ACTIVE', ?)
                    """,
                    (uid, email, full_name, role, now),
                )

        self.cust_a = {"user_id": "usr_cust_a", "email": "alice@roamingiq.in", "full_name": "Alice Traveler", "role": "CUSTOMER", "is_admin": False}
        self.cust_b = {"user_id": "usr_cust_b", "email": "bob@roamingiq.in", "full_name": "Bob Explorer", "role": "CUSTOMER", "is_admin": False}
        self.cust_c = {"user_id": "usr_cust_c", "email": "charlie@roamingiq.in", "full_name": "Charlie Outsider", "role": "CUSTOMER", "is_admin": False}
        self.operator_1 = {"user_id": "usr_op_1", "email": "villa@roamingiq.in", "full_name": "Goa Beach Villa", "role": "OPERATOR", "is_admin": False}
        self.admin_1 = {"user_id": "usr_admin_1", "email": "admin@roamingiq.in", "full_name": "RoamingIQ Admin", "role": "ADMIN", "is_admin": True}

    def tearDown(self):
        settings.DATABASE_PATH = self._orig_db
        if hasattr(settings, "DATABASE_URL"):
            settings.DATABASE_URL = self._orig_db_url
        settings.ENVIRONMENT = self._orig_env
        settings.JWT_SECRET_KEY = self._orig_jwt
        if os.path.exists(self._tmp.name):
            os.unlink(self._tmp.name)

    def test_01_direct_chat_text_only_lifecycle_unread_and_notification(self):
        # Customer A sends a text message (attempting media_url must be stripped for non-admin)
        resp = asyncio.run(
            send_private_message(
                SendMessageRequest(
                    receiver_id="usr_cust_b",
                    message_text="Hey Bob, ready for Dudhsagar trek?",
                    media_url="https://evil.example.com/photo.jpg",
                ),
                current_user=self.cust_a,
            )
        )
        self.assertEqual(resp["status"], "SUCCESS")
        conv_id = resp["conversation_id"]
        msg = resp["message"]
        self.assertEqual(msg["sender_name"], "Alice Traveler")
        self.assertEqual(msg["media_url"], "", "Non-admin direct messages must remain strictly text-only")
        self.assertIs(msg["is_delivered"], True)
        self.assertIs(msg["is_read"], False)

        # Recipient B sees conversation with unread_count == 1
        b_convs = asyncio.run(list_conversations(current_user=self.cust_b))["conversations"]
        self.assertEqual(len(b_convs), 1)
        self.assertEqual(b_convs[0]["id"], conv_id)
        self.assertEqual(b_convs[0]["other_user_name"], "Alice Traveler")
        self.assertEqual(b_convs[0]["unread_count"], 1)

        # Recipient B received an in-app notification with native boolean is_read == False
        notifs = fcm_service.get_user_notifications("usr_cust_b")
        self.assertEqual(len(notifs), 1)
        self.assertEqual(notifs[0]["category"], "MESSAGE")
        self.assertIn("Alice Traveler", notifs[0]["title"])
        self.assertIs(notifs[0]["is_read"], False)

        # Recipient B opens conversation -> messages returned with native booleans & unread count resets to 0
        history = asyncio.run(get_conversation_messages(conv_id, current_user=self.cust_b))
        self.assertEqual(history["total"], 1)
        self.assertEqual(history["messages"][0]["message_text"], "Hey Bob, ready for Dudhsagar trek?")
        self.assertIs(history["messages"][0]["is_delivered"], True)
        self.assertIs(history["messages"][0]["is_read"], True)

        b_convs_after = asyncio.run(list_conversations(current_user=self.cust_b))["conversations"]
        self.assertEqual(b_convs_after[0]["unread_count"], 0)

        # Outsider Customer C is blocked with 403
        with self.assertRaises(HTTPException) as ctx:
            asyncio.run(get_conversation_messages(conv_id, current_user=self.cust_c))
        self.assertEqual(ctx.exception.status_code, 403)

    def test_02_direct_chat_rejects_self_missing_recipient_and_blank_message(self):
        with self.assertRaises(HTTPException) as ctx_self:
            asyncio.run(
                send_private_message(
                    SendMessageRequest(receiver_id="usr_cust_a", message_text="Hi me"),
                    current_user=self.cust_a,
                )
            )
        self.assertEqual(ctx_self.exception.status_code, 400)

        with self.assertRaises(HTTPException) as ctx_missing:
            asyncio.run(
                send_private_message(
                    SendMessageRequest(receiver_id="usr_does_not_exist", message_text="Hello"),
                    current_user=self.cust_a,
                )
            )
        self.assertEqual(ctx_missing.exception.status_code, 404)

        with self.assertRaises(HTTPException) as ctx_blank:
            asyncio.run(
                send_private_message(
                    SendMessageRequest(receiver_id="usr_cust_b", message_text="   "),
                    current_user=self.cust_a,
                )
            )
        self.assertEqual(ctx_blank.exception.status_code, 400)

    def test_03_customer_to_admin_support_and_admin_reply_isolation(self):
        created = asyncio.run(
            create_support_thread(
                SupportThreadCreateRequest(
                    subject="Goa Package Pickup",
                    message="What time does the bus depart?",
                    category="BOOKING",
                ),
                current_user=self.cust_a,
            )
        )
        thread_id = created["thread_id"]
        self.assertTrue(thread_id.startswith("sup_"))

        # Admin receives notification of new customer ticket
        admin_notifs = fcm_service.get_user_notifications("usr_admin_1")
        self.assertTrue(any(n["category"] == "SUPPORT" for n in admin_notifs))

        # Admin lists all threads and sees customer's real name
        admin_threads = asyncio.run(list_support_threads(current_user=self.admin_1))["threads"]
        self.assertEqual(len(admin_threads), 1)
        self.assertEqual(admin_threads[0]["user_name"], "Alice Traveler")
        self.assertEqual(admin_threads[0]["customer_name"], "Alice Traveler")
        self.assertEqual(admin_threads[0]["messages_count"], 1)

        # Admin posts private internal note (must NOT notify customer or appear to customer)
        asyncio.run(
            reply_support_thread(
                thread_id,
                SupportReplyRequest(message_text="Internal VIP note", is_internal_note=True),
                current_user=self.admin_1,
            )
        )
        self.assertEqual(len(fcm_service.get_user_notifications("usr_cust_a")), 0)

        # Admin posts public reply (status becomes WAITING_FOR_CUSTOMER and notifies customer)
        reply_resp = asyncio.run(
            reply_support_thread(
                thread_id,
                SupportReplyRequest(message_text="Pickup is at 8:00 AM sharp.", is_internal_note=False),
                current_user=self.admin_1,
            )
        )
        self.assertEqual(reply_resp["updated_status"], "WAITING_FOR_CUSTOMER")

        cust_notifs = fcm_service.get_user_notifications("usr_cust_a")
        self.assertEqual(len(cust_notifs), 1)
        self.assertEqual(cust_notifs[0]["category"], "SUPPORT")

        # Customer reads thread: sees original message + admin public reply ONLY (no internal note), with native bool
        cust_detail = asyncio.run(get_support_thread(thread_id, current_user=self.cust_a))
        self.assertEqual(len(cust_detail["messages"]), 2)
        self.assertTrue(all(m["is_internal_note"] is False for m in cust_detail["messages"]))
        self.assertEqual(cust_detail["messages"][1]["message_text"], "Pickup is at 8:00 AM sharp.")

        # Admin reads thread: sees all 3 messages including internal note with native bool True
        admin_detail = asyncio.run(get_support_thread(thread_id, current_user=self.admin_1))
        self.assertEqual(len(admin_detail["messages"]), 3)
        self.assertIs(admin_detail["messages"][1]["is_internal_note"], True)

        # Other customer B gets 403
        with self.assertRaises(HTTPException) as ctx:
            asyncio.run(get_support_thread(thread_id, current_user=self.cust_b))
        self.assertEqual(ctx.exception.status_code, 403)

    def test_04_admin_initiated_thread_targets_customer_properly(self):
        created = asyncio.run(
            create_support_thread(
                SupportThreadCreateRequest(
                    subject="Booking #BK990 Update",
                    message="Your itinerary confirmation is attached in My Trips.",
                    category="BOOKING",
                    target_user_id="usr_cust_b",
                ),
                current_user=self.admin_1,
            )
        )
        thread_id = created["thread_id"]

        # Customer B sees the thread in their own inbox!
        b_threads = asyncio.run(list_support_threads(current_user=self.cust_b))["threads"]
        self.assertEqual(len(b_threads), 1)
        self.assertEqual(b_threads[0]["id"], thread_id)
        self.assertEqual(b_threads[0]["user_id"], "usr_cust_b")
        self.assertEqual(b_threads[0]["user_name"], "Bob Explorer")
        self.assertEqual(b_threads[0]["status"], "WAITING_FOR_CUSTOMER")

        # Customer B received a notification
        b_notifs = fcm_service.get_user_notifications("usr_cust_b")
        self.assertEqual(len(b_notifs), 1)
        self.assertEqual(b_notifs[0]["category"], "SUPPORT")

    def test_05_operator_to_admin_support_and_role_authorization(self):
        created = asyncio.run(
            create_support_thread(
                SupportThreadCreateRequest(
                    subject="Settlement Cycle Inquiry",
                    message="When will October payout settle?",
                    category="OPERATOR_SUPPORT",
                ),
                current_user=self.operator_1,
            )
        )
        op_thread_id = created["thread_id"]

        # Verify sender_role persisted as OPERATOR (not CUSTOMER!)
        op_detail = asyncio.run(get_support_thread(op_thread_id, current_user=self.operator_1))
        self.assertEqual(op_detail["messages"][0]["sender_role"], "OPERATOR")
        self.assertEqual(op_detail["thread"]["user_name"], "Goa Beach Villa")

        # Customer A cannot read Operator's support thread (403)
        with self.assertRaises(HTTPException) as ctx_cust:
            asyncio.run(get_support_thread(op_thread_id, current_user=self.cust_a))
        self.assertEqual(ctx_cust.exception.status_code, 403)

        # Operator cannot update thread status directly (Admin-only 403)
        with self.assertRaises(HTTPException) as ctx_status:
            asyncio.run(
                update_thread_status(
                    op_thread_id,
                    StatusUpdateRequest(status="RESOLVED"),
                    current_user=self.operator_1,
                )
            )
        self.assertEqual(ctx_status.exception.status_code, 403)

        # Admin sees and replies to Operator's thread
        asyncio.run(
            reply_support_thread(
                op_thread_id,
                SupportReplyRequest(message_text="Internal payout audit check", is_internal_note=True),
                current_user=self.admin_1,
            )
        )
        asyncio.run(
            reply_support_thread(
                op_thread_id,
                SupportReplyRequest(message_text="October payout settles Friday.", is_internal_note=False),
                current_user=self.admin_1,
            )
        )

        # Operator sees Admin's public reply only (internal note hidden!) and receives notification
        op_detail_after = asyncio.run(get_support_thread(op_thread_id, current_user=self.operator_1))
        self.assertEqual(len(op_detail_after["messages"]), 2)
        self.assertEqual(op_detail_after["messages"][1]["message_text"], "October payout settles Friday.")
        op_notifs = fcm_service.get_user_notifications("usr_op_1")
        self.assertEqual(len(op_notifs), 1)

    def test_06_jwt_get_current_user_preserves_full_name_and_notification_mark_read(self):
        token = create_jwt_token(
            {
                "sub": "usr_cust_a",
                "email": "alice@roamingiq.in",
                "full_name": "Alice Traveler",
                "role": "CUSTOMER",
            }
        )
        extracted = asyncio.run(get_current_user(authorization=f"Bearer {token}"))
        self.assertEqual(extracted["full_name"], "Alice Traveler")
        self.assertEqual(extracted["role"], "CUSTOMER")

        sent = fcm_service.send_notification("usr_cust_a", "Test Alert", "Hello", category="MESSAGE")
        notifs_before = fcm_service.get_user_notifications("usr_cust_a")
        self.assertIs(notifs_before[0]["is_read"], False)
        fcm_service.mark_as_read(sent["notification_id"], user_id="usr_cust_a")
        notifs_after = fcm_service.get_user_notifications("usr_cust_a")
        self.assertIs(notifs_after[0]["is_read"], True)


if __name__ == "__main__":
    unittest.main()
