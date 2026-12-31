"""Exercise the real support endpoints against an isolated database."""
import asyncio
import sqlite3
import unittest
from unittest.mock import patch
from app.api.endpoints import support


class SalesPrivacy(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.addCleanup(self.db.close)
        self.db.row_factory = sqlite3.Row
        self.db.execute("CREATE TABLE users(id TEXT, full_name TEXT, email TEXT, role TEXT, status TEXT)")
        for key in ("connect", "log_security_event_strict", "fcm_service"):
            p = patch.object(support, key)
            p.start().return_value = self.db
            self.addCleanup(p.stop)
        self.admin = {"user_id": "a", "role": "ADMIN"}
        self.user = {"user_id": "u", "role": "CUSTOMER"}
        self.ticket = asyncio.run(support.create_support_thread(
            support.SupportThreadCreateRequest(subject="Trip", message="Budget", category="CUSTOM_TRIP"),
            self.user))["thread_id"]

    def reply(self, who, message, internal=True):
        return asyncio.run(support.reply_support_thread(self.ticket, support.SupportReplyRequest(
            message_text=message, is_internal_note=internal), who))

    def test_only_latest_internal_stage_is_listed_for_admin(self):
        for stage in ("New", "Contacted"):
            self.reply(self.admin, 'RIQ-SALES/1 {"stage":"%s"}' % stage)
        self.reply(self.admin, "supplier terms")
        thread = asyncio.run(support.list_support_threads(None, self.admin))["threads"][0]
        self.assertIn("Contacted", thread["sales_note"]["message_text"])
        self.assertEqual(thread["status"], "OPEN")
        for role in ("CUSTOMER", "OPERATOR"):
            who = dict(self.user, role=role)
            row = asyncio.run(support.list_support_threads(None, who))["threads"][0]
            self.assertNotIn("sales_note", row)
            self.assertEqual(row["messages_count"], 1)
            self.assertEqual(len(asyncio.run(support.get_support_thread(self.ticket, who))["messages"]), 1)

    def test_fail_closed(self):
        with self.assertRaises(support.HTTPException):
            self.reply(self.user, "private")
        with self.assertRaises(support.HTTPException):
            self.reply(self.admin, "RIQ-SALES/1 {}", False)
        self.assertEqual(self.db.execute("SELECT COUNT(*) FROM support_messages").fetchone()[0], 1)

    def test_read_receipts_are_per_reader_and_never_include_notes_or_later_replies(self):
        def count(who):
            return asyncio.run(support.list_support_threads(None, who))["threads"][0]["unread_count"]

        def read(who, ids):
            return support.mark_support_read(self.ticket, support.ReadMessages(message_ids=ids), who)

        self.assertEqual(count(self.admin), 1)
        self.assertEqual(count(self.user), 0)
        self.reply(self.admin, "staff only")
        self.reply(self.admin, "public reply", False)
        self.assertEqual(count(self.user), 1)
        ids = [m["id"] for m in asyncio.run(support.get_support_thread(self.ticket, self.admin))["messages"]]
        self.reply(self.admin, "second public reply", False)
        with self.assertRaises(support.HTTPException):
            read(dict(self.user,user_id="other"),ids)
        read(self.user,ids)
        read(self.user,ids)
        self.assertEqual(count(self.user), 1)
        self.assertEqual(self.db.execute("SELECT COUNT(*) FROM support_message_reads").fetchone()[0],1)
        self.assertEqual(count(self.admin),1)
        read(self.admin,ids)
        self.assertEqual(count(self.admin),0)
        self.assertEqual(count(dict(self.admin,user_id="second")),1)
