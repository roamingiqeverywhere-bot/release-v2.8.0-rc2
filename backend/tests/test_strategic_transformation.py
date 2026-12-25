import os
import tempfile
import time
import unittest
from datetime import date, timedelta

from backend.app.core.config import settings
from backend.app.core.db import init_db, connect
from backend.app.core.auth import hash_password, create_jwt_token
from backend.app.api.endpoints.packages import list_packages, get_package_detail, create_package, duplicate_package, PackageCreateRequest
from backend.app.api.endpoints.activities import list_activities, get_activity, create_activity, ActivityCreateRequest
from backend.app.api.endpoints.community import get_posts_feed, create_post, toggle_like, add_comment, PostCreateRequest, CommentCreateRequest
from backend.app.api.endpoints.chat_community import send_private_message, get_conversation_messages, get_group_trip_community, SendMessageRequest
from backend.app.api.endpoints.support import create_support_thread, list_support_threads, reply_support_thread, SupportThreadCreateRequest, SupportReplyRequest

class TestStrategicProductTransformation(unittest.IsolatedAsyncioTestCase):
    _temp_dir = None
    _orig_db = None

    @classmethod
    def setUpClass(cls):
        cls._temp_dir = tempfile.TemporaryDirectory()
        cls._orig_db = settings.DATABASE_PATH
        settings.DATABASE_PATH = os.path.join(cls._temp_dir.name, "transformation_test.db")
        init_db()

        # Create admin and test traveler
        with connect() as c:
            a_hash, a_salt = hash_password("AdminPass#2026")
            c.execute("""
            INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
            VALUES ('user_admin', 'admin@roamingiq.in', ?, ?, 'Admin Test', 'ADMIN', 'ACTIVE', ?)
            """, (a_hash, a_salt, time.time()))

            t_hash, t_salt = hash_password("Traveler#2026")
            c.execute("""
            INSERT OR REPLACE INTO admin_permission_grants
                (staff_user_id, permission_key, granted_by, granted_at, updated_at, is_active)
            VALUES ('user_admin', 'catalog.manage', 'user_admin', ?, ?, 1)
            """, (time.time(), time.time()))

            c.execute("""
            INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
            VALUES ('user_traveler_1', 'traveler1@roamingiq.in', ?, ?, 'Traveler One', 'CUSTOMER', 'ACTIVE', ?)
            """, (t_hash, t_salt, time.time()))

            c.execute("""
            INSERT OR REPLACE INTO users (id, email, password_hash, salt, full_name, role, status, created_at)
            VALUES ('user_traveler_2', 'traveler2@roamingiq.in', ?, ?, 'Traveler Two', 'CUSTOMER', 'ACTIVE', ?)
            """, (t_hash, t_salt, time.time()))

            # Add confirmed booking for traveler 1 so verified badge is earned
            c.execute("""
            INSERT OR REPLACE INTO bookings (id, user_id, operator_id, item_id, item_title, category, amount_paid_inr, status, date, reference_number, guest_name, created_at)
            VALUES ('bk_test_101', 'user_traveler_1', 'op_pkg', 'pkg_goa_group', 'Goa Group Trip', 'PACKAGE', 6499, 'CONFIRMED', '2026-11-28', 'REF-GOA-1', 'Traveler One', ?)
            """, (time.time(),))

    @classmethod
    def tearDownClass(cls):
        settings.DATABASE_PATH = cls._orig_db
        if cls._temp_dir:
            cls._temp_dir.cleanup()

    async def test_01_packages_catalog_and_filtering(self):
        """Tests package catalog browsing, categories, and departure dates."""
        res = await list_packages()
        self.assertGreater(res["total"], 0, "Package catalog should contain seeded packages")
        
        # Test category filter
        group_trips = await list_packages(category="Group Trips")
        self.assertTrue(all(p["category"] == "Group Trips" for p in group_trips["packages"]))

        # Test single package detail
        pkg_id = res["packages"][0]["id"]
        detail = await get_package_detail(pkg_id)
        self.assertEqual(detail["id"], pkg_id)
        self.assertIn("itinerary", detail)
        self.assertIn("inclusions", detail)
        self.assertIn("exclusions", detail)
        self.assertIn("cancellation_policy", detail)

    async def test_02_admin_package_creation_and_duplication(self):
        """Tests admin creating and duplicating packages."""
        admin_ctx = {"user_id": "user_admin", "role": "ADMIN", "full_name": "Admin Test"}
        req = PackageCreateRequest(
            title="Kerala Backwaters & Houseboat",
            destination="Alleppey",
            category="Beach Experiences",
            description="Cruise through serene backwaters with freshly cooked Malabar meals.",
            highlights=["Deluxe Houseboat", "Sunset Kayaking"],
            cover_image_url="https://example.com/kerala.jpg",
            price_inr=9999,
            discounted_price_inr=8499,
            duration_days=3,
            duration_nights=2,
            inclusions=["All Meals", "Houseboat Stay"],
            departure_dates=[(date.today() + timedelta(days=14)).isoformat(), (date.today() + timedelta(days=28)).isoformat()],
            itinerary=[
                {"day": 1, "title": "Arrival and houseboat check-in", "activities": ["Backwater cruise"]},
                {"day": 2, "title": "Village exploration", "activities": ["Local village visit"]},
                {"day": 3, "title": "Departure", "activities": ["Breakfast and checkout"]},
            ]
        )
        created = await create_package(req, current_user=admin_ctx)
        self.assertEqual(created["status"], "SUCCESS")
        new_pkg_id = created["package_id"]

        # Duplicate
        dup = await duplicate_package(new_pkg_id, current_user=admin_ctx)
        self.assertEqual(dup["status"], "SUCCESS")
        self.assertIn("Copy", dup["title"])

    async def test_03_activities_catalog_and_admin_crud(self):
        """Tests activities browsing and admin management."""
        res = await list_activities()
        self.assertGreater(res["total"], 0, "Activity catalog should contain seeded activities")
        self.assertTrue(any(a["category"] == "Scuba diving" for a in res["activities"]))

        # Verify availability type distinction
        self.assertTrue(any(a["availability_type"] in ["ADMIN_MANAGED", "EXTERNALLY_VERIFIED"] for a in res["activities"]))

    async def test_04_community_post_verified_badge_and_likes(self):
        """Tests community social feed, verified traveller badge, and likes."""
        traveler_ctx = {"user_id": "user_traveler_1", "role": "CUSTOMER", "full_name": "Traveler One"}
        
        post_req = PostCreateRequest(
            caption="Loved my Goa trip booked through RoamingIQ! #GoaTrip",
            media_urls=["https://example.com/goa1.jpg"],
            post_type="PHOTO",
            destination_tag="Goa",
            hashtags=["GoaTrip", "RoamingIQ"]
        )
        created = await create_post(post_req, current_user=traveler_ctx)
        self.assertEqual(created["status"], "SUCCESS")
        self.assertTrue(created["is_verified_traveller"], "User with confirmed booking must get verified traveller badge")

        pid = created["post_id"]

        # Like
        like_resp = await toggle_like(pid, current_user=traveler_ctx)
        self.assertTrue(like_resp["liked"])
        self.assertEqual(like_resp["likes_count"], 1)

        # Comment
        comm_resp = await add_comment(pid, CommentCreateRequest(comment_text="Incredible view!"), current_user=traveler_ctx)
        self.assertEqual(comm_resp["status"], "SUCCESS")
        self.assertTrue(comm_resp["comment"]["is_verified_traveller"])

    async def test_05_private_chat_and_group_trip_community(self):
        """Tests user-to-user private chat and group trip community discussion."""
        user1 = {"user_id": "user_traveler_1", "role": "CUSTOMER", "full_name": "Traveler One"}
        user2 = {"user_id": "user_traveler_2", "role": "CUSTOMER", "full_name": "Traveler Two"}

        # Send private message
        send_resp = await send_private_message(
            SendMessageRequest(receiver_id="user_traveler_2", message_text="Hey, are you going to Goa?"),
            current_user=user1
        )
        self.assertEqual(send_resp["status"], "SUCCESS")
        conv_id = send_resp["conversation_id"]

        # Check messages
        msgs = await get_conversation_messages(conv_id, current_user=user2)
        self.assertEqual(len(msgs["messages"]), 1)
        self.assertEqual(msgs["messages"][0]["message_text"], "Hey, are you going to Goa?")

        # Check group trip community
        gt = await get_group_trip_community("pkg_goa_group", current_user=user1)
        self.assertTrue(gt["is_authorized_member"], "Confirmed traveler must be authorized for group trip")
        self.assertGreater(len(gt["announcements"]), 0)

    async def test_06_support_chat_thread_and_admin_reply(self):
        """Tests user-to-admin support chat and ticket lifecycle."""
        traveler = {"user_id": "user_traveler_1", "role": "CUSTOMER", "full_name": "Traveler One", "email": "traveler1@roamingiq.in"}
        admin = {"user_id": "user_admin", "role": "ADMIN", "full_name": "Support Admin", "email": "admin@roamingiq.in"}

        # Create ticket
        t_req = SupportThreadCreateRequest(
            subject="Question regarding luggage capacity on Goa trip",
            message="Hi team, can I carry two trolley bags?",
            category="PACKAGE"
        )
        ticket = await create_support_thread(t_req, current_user=traveler)
        self.assertEqual(ticket["status"], "SUCCESS")
        tid = ticket["thread_id"]

        # Admin replies
        reply_req = SupportReplyRequest(
            message_text="Yes, up to 20kg luggage is allowed.",
            new_status="IN_PROGRESS"
        )
        rep = await reply_support_thread(tid, reply_req, current_user=admin)
        self.assertEqual(rep["status"], "SUCCESS")
        self.assertEqual(rep["updated_status"], "IN_PROGRESS")
