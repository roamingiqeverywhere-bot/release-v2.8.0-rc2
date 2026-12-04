import json
import logging
import os
from ..core.config import settings

try:
    import firebase_admin
    from firebase_admin import credentials, firestore
    HAS_FIREBASE = True
except ImportError:
    HAS_FIREBASE = False

DEFAULT_NAMED_DATABASE_ID = "ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40"

class FirestoreSyncService:
    def __init__(self):
        self.db = None
        self.enabled = False
        self.database_id = settings.FIRESTORE_DATABASE_ID or DEFAULT_NAMED_DATABASE_ID
        self.disabled_reason = ""
        self.initialize()

    def initialize(self):
        self.db = None
        self.enabled = False
        self.database_id = (os.getenv("FIRESTORE_DATABASE_ID", settings.FIRESTORE_DATABASE_ID) or DEFAULT_NAMED_DATABASE_ID).strip()
        mirror_enabled = os.getenv(
            "FIRESTORE_MIRROR_ENABLED",
            "true" if settings.FIRESTORE_MIRROR_ENABLED else "false"
        ).strip().lower() in ("1", "true", "yes")

        if not mirror_enabled:
            self.disabled_reason = "FIRESTORE_MIRROR_ENABLED=false (FastAPI DB is authoritative)"
            logging.info("Firestore Sync Service disabled: FIRESTORE_MIRROR_ENABLED is false")
            return

        if not self.database_id or self.database_id == "(default)":
            self.disabled_reason = "Invalid or (default) FIRESTORE_DATABASE_ID refused"
            logging.warning("Firestore Sync Service refused to initialize: (default) database target is forbidden")
            return

        if not HAS_FIREBASE:
            self.disabled_reason = "firebase_admin not installed"
            logging.info("Firestore Sync Service disabled: firebase_admin not installed")
            return

        try:
            if not firebase_admin._apps:
                creds_json = os.getenv("FIREBASE_CREDENTIALS_JSON", settings.FIREBASE_CREDENTIALS_JSON).strip()
                if creds_json:
                    cred = credentials.Certificate(json.loads(creds_json))
                    firebase_admin.initialize_app(cred)
                else:
                    firebase_admin.initialize_app()
            try:
                self.db = firestore.client(database_id=self.database_id)
            except TypeError:
                self.disabled_reason = "firebase_admin.firestore.client lacks database_id support"
                logging.warning("Firestore Sync Service disabled: installed firebase-admin does not support named database_id")
                return
            self.enabled = True
            self.disabled_reason = ""
            logging.info(f"Firestore Sync Service Initialized for named DB: {self.database_id}")
        except Exception as e:
            self.disabled_reason = str(e)
            logging.warning(f"Firestore Sync Service disabled: {e}")

    def get_status(self) -> dict:
        return {
            "enabled": self.enabled,
            "mirror_opt_in": os.getenv(
                "FIRESTORE_MIRROR_ENABLED",
                "true" if settings.FIRESTORE_MIRROR_ENABLED else "false"
            ).strip().lower() in ("1", "true", "yes"),
            "database_id": self.database_id,
            "targets_default_db": self.database_id == "(default)",
            "reason": self.disabled_reason or ("active" if self.enabled else "disabled"),
        }

    async def sync_booking(self, booking_data: dict):
        """Optional secondary mirror of booking state to the named Firestore DB (never authoritative)."""
        if not self.enabled or not self.db or not HAS_FIREBASE:
            return False
        if not self.database_id or self.database_id == "(default)":
            return False

        try:
            booking_id = booking_data.get("id")
            if not booking_id:
                return False

            doc_ref = self.db.collection("bookings").document(booking_id)
            doc_ref.set({
                "bookingId": booking_id,
                "userId": booking_data.get("user_id"),
                "itemTitle": booking_data.get("item_title"),
                "category": booking_data.get("category"),
                "amountPaidInr": booking_data.get("amount_paid_inr"),
                "status": booking_data.get("status"),
                "date": booking_data.get("date"),
                "referenceNumber": booking_data.get("reference_number"),
                "operatorId": booking_data.get("operator_id"),
                "lastSyncedAt": firestore.SERVER_TIMESTAMP
            }, merge=True)
            return True
        except Exception as e:
            logging.error(f"Failed to mirror booking to Firestore: {e}")
            return False

firestore_sync = FirestoreSyncService()
