"""Regression coverage of daily-pass isolation without charging real customers."""
import sqlite3
from unittest.mock import patch
from contextlib import contextmanager
from backend.app.api.endpoints import payments

def test_daily_grant_cannot_unlock_another_destination_or_survive_expiry_or_refund():
    db = sqlite3.connect(":memory:")
    db.row_factory = sqlite3.Row
    db.executescript("""
      CREATE TABLE user_subscriptions(user_id TEXT, status TEXT, expires_at REAL);
      CREATE TABLE bookings(id TEXT,user_id TEXT,category TEXT,item_id TEXT,sub_item_id TEXT);
      CREATE TABLE membership_entitlements(user_id TEXT,plan_id TEXT,booking_id TEXT,status TEXT,granted_at REAL);
      INSERT INTO bookings VALUES ('b','u','MEMBERSHIP','plan_daily','satara');
      INSERT INTO membership_entitlements VALUES ('u','plan_daily','b','ACTIVE',1000);
    """)
    @contextmanager
    def connect():
        yield db
    try:
        with patch.object(payments,"connect",connect):
            assert not payments.has_active_itinerary_subscription("u",1100)
            assert payments.has_destination_itinerary_access("u","satara",1100)
            assert not payments.has_destination_itinerary_access("u","wardha",1100)
            assert not payments.has_destination_itinerary_access("other","satara",1100)
            assert not payments.has_destination_itinerary_access("u","satara",87400)
            db.execute("UPDATE membership_entitlements SET status='REVOKED'")
            assert not payments.has_destination_itinerary_access("u","satara",1100)
            db.execute("INSERT INTO user_subscriptions VALUES ('u','ACTIVE',2000)")
            assert payments.has_destination_itinerary_access("u","satara",1100)
            assert payments.has_destination_itinerary_access("u","wardha",1100)
            assert not payments.has_destination_itinerary_access("u","wardha",2000)
    finally:
        db.close()
