"""Regression coverage for admin photo management without external storage calls."""
import json
import sqlite3
import unittest
from contextlib import contextmanager
from unittest.mock import patch

from backend.app.api.endpoints import destinations as endpoint


class AttractionPhotoTests(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.row_factory = sqlite3.Row
        self.db.executescript("""
            CREATE TABLE destinations (id TEXT PRIMARY KEY, slug TEXT, name TEXT, guide_json TEXT, updated_at REAL);
            CREATE TABLE media_assets (id TEXT PRIMARY KEY, secure_url TEXT, resource_type TEXT,
                uploader_role TEXT, approval_status TEXT, target_entity_type TEXT, target_entity_id TEXT);
        """)
        self.original = {"rich_attractions": [
            {"id": "a", "name": "Fort", "image_url": "https://images.unsplash.com/example", "description": "Keep this"},
            {"id": "b", "name": "Temple", "image_url": "https://example.test/temple.jpg"}
        ], "day_itinerary": [{"title": "Keep itinerary"}]}
        self.db.execute("INSERT INTO destinations VALUES (?,?,?,?,?)",
                        ("d", "town", "Town", json.dumps(self.original), 0))
        for asset_id, target in (("photo1", "d"), ("photo2", "d"), ("other", "different")):
            self.db.execute("INSERT INTO media_assets VALUES (?,?,?,?,?,?,?)",
                            (asset_id, "https://example.test/" + asset_id + ".jpg", "image",
                             "ADMIN", "APPROVED", "attraction", target))
        self.db.commit()
        self.addCleanup(self.db.close)
        for name, value in (("connect", self.transaction), ("connect_write_tx", self.transaction)):
            p = patch.object(endpoint, name, value)
            p.start()
            self.addCleanup(p.stop)
        for name in ("log_security_event", "cache"):
            p = patch.object(endpoint, name)
            p.start()
            self.addCleanup(p.stop)

    @contextmanager
    def transaction(self):
        with self.db:
            yield self.db

    def save(self, **overrides):
        payload = {"asset_ids": ["photo1", "photo2"], "rights_confirmed": True,
                   "attribution": "Photo owner", "caption": "Actual fort",
                   "mode": "replace", "expected_image_url": "https://images.unsplash.com/example"}
        payload.update(overrides)
        return endpoint.save_admin_attraction_photos("d", "a", payload, {"sub": "admin"})

    def read(self):
        return json.loads(self.db.execute("SELECT guide_json FROM destinations WHERE id='d'").fetchone()[0])

    def test_pending_filter_and_search(self):
        data = endpoint.admin_attraction_photos("", True, 20, 0)
        self.assertEqual((data["pending"], data["catalogue_total"], data["total"]), (1, 2, 1))
        self.assertEqual(data["items"][0]["attraction_id"], "a")
        self.assertEqual(endpoint.admin_attraction_photos("temple", False, 20, 0)["total"], 1)

    def test_replace_preserves_other_fields_and_updates_queue(self):
        result = self.save()
        self.assertEqual(result["image_url"], "https://example.test/photo1.jpg")
        self.assertEqual(result["image_gallery"][0]["image_url"], "https://example.test/photo2.jpg")
        guide = self.read()
        self.assertEqual(guide["rich_attractions"][0]["previous_image_url"], self.original["rich_attractions"][0]["image_url"])
        self.assertEqual(guide["rich_attractions"][0]["description"], "Keep this")
        self.assertEqual(guide["rich_attractions"][1], self.original["rich_attractions"][1])
        self.assertEqual(guide["day_itinerary"], self.original["day_itinerary"])
        self.assertEqual(endpoint.admin_attraction_photos("", True, 20, 0)["pending"], 0)

    def test_reject_unapproved_target_rights_and_stale_record(self):
        for overrides, code in (({"asset_ids": ["other"]}, 422),
                                ({"rights_confirmed": False}, 422),
                                ({"expected_image_url": "stale"}, 409)):
            with self.assertRaises(endpoint.HTTPException) as failure:
                self.save(**overrides)
            self.assertEqual(failure.exception.status_code, code)
            self.assertEqual(self.read(), self.original)

    def test_append_keeps_main_and_deduplicates(self):
        self.save(asset_ids=["photo1"])
        result = self.save(asset_ids=["photo2"], mode="append",
                           expected_image_url="https://example.test/photo1.jpg")
        self.assertEqual(result["image_url"], "https://example.test/photo1.jpg")
        self.assertEqual(len(result["image_gallery"]), 1)
        result = self.save(asset_ids=["photo2"], mode="append",
                           expected_image_url="https://example.test/photo1.jpg")
        self.assertEqual(len(result["image_gallery"]), 1)


    def test_ai_illustrations_stay_pending_and_not_kept_in_real_gallery(self):
        guide = self.read()
        guide["rich_attractions"][0].update(image_url="https://example.test/ai-illustrations/fort.jpg",
                                           image_rights="AI_GENERATED")
        self.db.execute("UPDATE destinations SET guide_json=? WHERE id='d'", (json.dumps(guide),))
        self.db.commit()
        self.assertEqual(endpoint.admin_attraction_photos("", True, 20, 0)["pending"], 1)
        result = self.save(asset_ids=["photo1"], expected_image_url=guide["rich_attractions"][0]["image_url"])
        self.assertEqual(result["image_gallery"], [])
        self.assertEqual(endpoint.admin_attraction_photos("", True, 20, 0)["pending"], 0)
