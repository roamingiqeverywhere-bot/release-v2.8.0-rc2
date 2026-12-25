#!/usr/bin/env python3
"""Idempotently import detailed destination guides exported from the Android app."""
import json
from pathlib import Path
from typing import Any, Dict

from backend.app.services.destination_service import destination_service

DATA_PATH = Path(__file__).resolve().parents[1] / "data" / "android_curated_destinations.json"


def seed_android_curated_destinations() -> Dict[str, Any]:
    if not DATA_PATH.exists():
        raise FileNotFoundError(f"Android destination export missing: {DATA_PATH}")
    payload = json.loads(DATA_PATH.read_text(encoding="utf-8"))
    rows = payload.get("destinations") or []
    imported = skipped = 0
    for record in rows:
        if not record.get("id") or not record.get("name"):
            skipped += 1
            continue
        existing = destination_service.get_by_id_or_slug(str(record["id"]), include_drafts=True)
        merged = dict(existing or {})
        for key, value in record.items():
            if key in ("guide", "source_file"):
                continue
            if value not in (None, "", [], {}):
                merged[key] = value
        merged.update({
            "id": record["id"],
            "name": record["name"],
            "status": "PUBLISHED",
            "is_published": True,
            "review_status": (existing or {}).get("review_status") or "UNDER_REVIEW",
            "source_url": "android-app://curated-destination-catalogue",
            "license_attribution": "RoamingIQ Android app curated destination guide",
            "guide": record.get("guide") or {},
        })
        destination_service.upsert_destination(merged, dest_id_override=str(record["id"]))
        imported += 1
    return {"status": "SUCCESS", "imported_count": imported, "skipped_count": skipped, "source_record_count": len(rows)}


if __name__ == "__main__":
    print(json.dumps(seed_android_curated_destinations(), ensure_ascii=False, indent=2))


def seed_missing_android_curated_destinations() -> Dict[str, Any]:
    """Import missing Android-curated guides without overwriting existing CMS editorial records."""
    if not DATA_PATH.exists():
        raise FileNotFoundError(f"Android destination export missing: {DATA_PATH}")
    payload = json.loads(DATA_PATH.read_text(encoding="utf-8"))
    rows = payload.get("destinations") or []
    imported = skipped = 0
    for record in rows:
        record_id = str(record.get("id") or "").strip()
        if not record_id or not record.get("name"):
            skipped += 1
            continue
        existing = destination_service.get_by_id_or_slug(record_id, include_drafts=True)
        if existing:
            skipped += 1
            continue
        merged = {key: value for key, value in record.items() if key not in ("source_file",)}
        merged.update({
            "id": record_id,
            "status": "PUBLISHED",
            "is_published": True,
            "review_status": "UNDER_REVIEW",
            "source_url": "android-app://curated-destination-catalogue",
            "license_attribution": "RoamingIQ Android app curated destination guide",
            "guide": record.get("guide") or {},
        })
        destination_service.upsert_destination(merged, dest_id_override=record_id)
        imported += 1
    return {"status": "SUCCESS", "imported_count": imported, "skipped_count": skipped,
            "source_record_count": len(rows)}
