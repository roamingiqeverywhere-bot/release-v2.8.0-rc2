# RoamingIQ 2.5.0 — Local Setup & Testing Guide

This guide explains how to validate migrations, run the FastAPI backend locally, execute the full Python and Android test suites, and test the fresh-start reset script safely **without touching live Neon PostgreSQL or Cloud Run**.

---

## 1. Prerequisites
- **Python 3.11+** (with `pip install -r backend/requirements.txt` for full live FastAPI/OpenPyXL/PyPDF/DOCX/PostgreSQL support; local unit tests also run with stdlib fallbacks).
- **JDK 17+ & Gradle** (`gradle`, not `./gradlew`, in the AI Studio container).
- **Android SDK** (`ANDROID_SDK_ROOT` pre-configured).

---

## 2. Database Migration Validation (Offline / Zero Live DB Contact)
Validate all SQL migrations (`001`, `002`, `003`) for syntax, ordering, and absence of destructive DDL (`DROP`, `TRUNCATE`, `DELETE`):

```bash
python3 backend/database/migrations/migrate.py --validate
```

Preview pending migrations against a local/staging database without executing writes:

```bash
python3 backend/database/migrations/migrate.py --dry-run
```

---

## 3. Running Backend Locally (Fresh-Start Clean Mode)
Start FastAPI with a clean local SQLite database containing **only** the 2 approved example destinations (*Sahyadri Valley Reserve* and *Malabar Backwater Trail*) and 3 master membership plans:

```bash
export ROAMINGIQ_FRESH_START_CLEAN=1
export ENVIRONMENT=development
export DATABASE_PATH=/tmp/roamingiq_local_dev.db
uvicorn backend.app.main:app --reload --port 8080
```

Verify health & seeded destinations:

```bash
curl http://127.0.0.1:8080/health
curl http://127.0.0.1:8080/api/v1/destinations
```

---

## 4. Testing the Fresh-Start Reset Script Safely (Dry-Run Only)
`backend/scripts/fresh_start_reset.py` defaults to `--dry-run`, blocks PostgreSQL unless `--allow-production` is explicitly passed, and requires a SHA-256 verified backup before any `--execute`:

```bash
python3 backend/scripts/fresh_start_reset.py --db-path /tmp/roamingiq_local_dev.db --clean-catalog --dry-run
```

All 19 genuine business tables (`users`, `operators`, `bookings`, `direct_upi_transactions`, `financial_ledger`, `invoices`, `membership_plans`, `user_memberships`, `support_threads`, `support_messages`, `conversations`, `direct_messages`, `notifications`, `trip_expenses`, `trip_shares`, `media_assets`, `audit_logs`, `excel_import_jobs`, `schema_migrations`) are strictly preserved.

---

## 5. Running All Automated Tests

### Backend Python Unit & Integration Tests (SQLite + Local PostgreSQL-Dialect Adapter)
```bash
python3 -m unittest discover -s backend/tests -p "test_*.py" -v
```

### Key Focused Suites
- `backend/tests/test_complete_db_integration.py` — Fresh-start catalog & reset preservation, Destinations/Itineraries/Branding/Reports CRUD, Operator stay/bus approval & RBAC isolation, Excel `.xlsx` templates/preview/import/export, AI Knowledge `.txt`/`.docx`/`.pdf`/`.xlsx` upload/RAG toggle, and Migration 003 PostgreSQL-dialect execution.
- `backend/tests/test_postgresql_blocker_resolution.py` — Migration runner ordering, idempotency, stop-on-failure, `knowledge_documents.review_status`, and `StrictPostgresConnection` dialect enforcement.
- `backend/tests/test_api_startup_and_routes.py` — FastAPI router registration (all 22 routers).

### Android Unit Tests & Debug APK Build
```bash
gradle :app:testDebugUnitTest :app:assembleDebug --console=plain
```

---

## 6. Downloadable Excel Templates
Pre-generated `.xlsx` templates are available under `backend/excel_templates/` and via `GET /api/v1/excel/templates/{module}`:
- `roamingiq_destinations_template.xlsx`
- `roamingiq_packages_template.xlsx`
- `roamingiq_activities_template.xlsx`
- `roamingiq_itineraries_template.xlsx`
- `roamingiq_stays_template.xlsx`
- `roamingiq_transport_template.xlsx`
