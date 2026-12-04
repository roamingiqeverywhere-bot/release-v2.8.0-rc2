# RoamingIQ 2.5.0 — PostgreSQL Blocker Resolution & Fresh Start Release Candidate Acceptance Report

**Date:** 2026-11-20  
**Scope:** Local resolution of critical PostgreSQL blockers (`P0-1`, `P0-2`, `P0-3`), Phase 2 Primary Key Registry alignment, Cloud Run deployment script safety fix, automated verification, debug APK validation, and clean source archive packaging.  
**Production Deployment Status:** **NOT DEPLOYED** (strictly held per safety rules — live Cloud Run, live Neon PostgreSQL, Firebase Auth/users/`google-services.json`, production Cloudinary assets, and signing keystores remain untouched).

---

## 1. Critical PostgreSQL Blocker & Schema Compatibility Resolutions

| ID | Blocker / Issue | Root Cause | Resolution & Exact Files Changed |
| :--- | :--- | :--- | :--- |
| **P0-1** | Missing `knowledge_documents.review_status` on PostgreSQL | `001` schema and `postgres_schema.sql` lacked `review_status` on `knowledge_documents`, while `knowledge_service.py` and `knowledge.py` read/updated `review_status` and used SQLite `PRAGMA` inspection. | Added additive, idempotent `ALTER TABLE knowledge_documents ADD COLUMN IF NOT EXISTS review_status TEXT NOT NULL DEFAULT 'VERIFIED';` + index to `backend/database/migrations/002_fresh_start_blueprint_schema.sql`; synced `backend/database/postgres_schema.sql` *(actual repo path for `postgres_schema.sql`)*; made `knowledge_service._ensure_tables()` dialect-aware (`information_schema.columns` + `ADD COLUMN IF NOT EXISTS` + `DOUBLE PRECISION` on PostgreSQL, `PRAGMA` only on SQLite); updated `upsert_document()` to preserve existing `review_status` on content updates; updated `PUT /api/v1/knowledge/documents/{doc_id}/status` in `backend/app/api/endpoints/knowledge.py` to update both `knowledge_documents` and `knowledge_chunks` while preserving built-in guide status overrides in `platform_settings`. |
| **P0-2** | SQLite-only `PRAGMA` crash in `media.py` on PostgreSQL | `backend/app/api/endpoints/media.py` executed `PRAGMA table_info(media_assets)` directly in the shared PostgreSQL execution path, causing PostgreSQL syntax errors on media upload/listing. | Replaced direct `PRAGMA` usage in `backend/app/api/endpoints/media.py` with dialect-aware `_get_table_columns()` using `information_schema.columns WHERE table_schema = current_schema() AND table_name = ?` on PostgreSQL (retaining `PRAGMA` only for SQLite) and `DOUBLE PRECISION` + `ALTER TABLE media_assets ADD COLUMN IF NOT EXISTS ...`. Preserved 4-role RBAC (`SUPERADMIN`, `ADMIN`, `OPERATOR`, `CUSTOMER` `403` blocked) and existing Cloudinary configuration/URLs. |
| **P0-3** | Hardcoded single-file migration runner | `backend/database/migrations/migrate.py` only targeted a single file without ordered discovery, history tracking, idempotency, or fail-fast transaction protection. | Upgraded `backend/database/migrations/migrate.py` to auto-discover numbered `*.sql` migrations (`^[0-9]+_.*\.sql$`) in ascending numeric order (`001` -> `002`), track applied versions in `schema_migrations (version, filename, checksum_sha256, applied_at)`, skip already-applied versions, reject destructive DDL (`DROP TABLE`, `DROP DATABASE`, `DROP SCHEMA`, `TRUNCATE`, `DELETE FROM`), support `--validate`, `--dry-run`, and `--apply`, and roll back & stop immediately on first failure. |
| **Phase 2** | Unregistered primary keys for new tables in DB adapter | `backend/app/core/db.py` translates `INSERT OR REPLACE` to PostgreSQL `ON CONFLICT (...) DO UPDATE SET ...` via `_TABLE_PRIMARY_KEYS`; new blueprint tables were missing from the registry. | Explicitly registered `"trip_expenses": ["id"]`, `"trip_expense_splits": ["id"]`, `"knowledge_chunks": ["id"]`, `"ai_retrieval_logs": ["id"]`, and `"schema_migrations": ["version"]` in `_TABLE_PRIMARY_KEYS` inside `backend/app/core/db.py`. |
| **Deploy Safety** | Risk of wiping Cloud Run environment secrets | `backend/deploy_cloud_run.sh` used `--set-env-vars`, which overwrites existing Cloud Run secrets (`DATABASE_URL`, `JWT_SECRET_KEY`, `CLOUDINARY_*`, `GEMINI_API_KEY`, `DIRECT_UPI_RECONCILIATION_SECRET`). | Changed `--set-env-vars` to `--update-env-vars` in `backend/deploy_cloud_run.sh`. |

### Exact Files Changed / Added in This Release Candidate
1. `backend/database/migrations/002_fresh_start_blueprint_schema.sql`
2. `backend/database/postgres_schema.sql` *(note: repository path is `backend/database/postgres_schema.sql`)*
3. `backend/database/migrations/migrate.py`
4. `backend/app/services/knowledge_service.py`
5. `backend/app/api/endpoints/knowledge.py`
6. `backend/app/api/endpoints/media.py`
7. `backend/app/core/db.py`
8. `backend/deploy_cloud_run.sh`
9. `backend/tests/test_postgresql_blocker_resolution.py` *(new PostgreSQL-dialect adapter & migration test suite)*
10. `release_dist/FRESH_START_ACCEPTANCE_REPORT.md` & `release_dist/SHA256SUMS.txt`

---

## 2. Migration Execution Order

`backend/database/migrations/migrate.py` auto-discovers and executes migrations strictly in ascending numeric prefix order, recording each applied version and SHA-256 checksum in `schema_migrations`:

1. **`001` -> `backend/database/migrations/001_roamingiq_production_schema.sql`** (77 additive statements, `sha256=a90446a2e38b...`)
2. **`002` -> `backend/database/migrations/002_fresh_start_blueprint_schema.sql`** (21 additive statements, `sha256=266d45900396...`)

- `python3 backend/database/migrations/migrate.py --validate`: **PASSED** (0 `DROP TABLE`, 0 `DROP DATABASE`, 0 `DROP SCHEMA`, 0 `TRUNCATE`, 0 `DELETE FROM`).

---

## 3. Automated Test Verification Results (Separated by Environment)

> **Environment Tooling Disclosure:** Local `postgres`, `initdb`, `pg_ctl`, `psql`, `pg_dump`, `psycopg`, and `psycopg2` binaries/packages are **NOT installed** in this container. PostgreSQL-dialect tests below executed through `PostgresDBAPIConnectionAdapter` + `StrictPostgresConnection` (which enforces PostgreSQL syntax translation, raises immediately on any `PRAGMA`, serves `information_schema.columns`, handles `ALTER TABLE ... ADD COLUMN IF NOT EXISTS`, `%s` placeholders, `ON CONFLICT (id) DO UPDATE SET`, and `to_tsvector`/`plainto_tsquery`). **Live Neon PostgreSQL 15/16 execution has NOT yet been run and remains required during approved deployment.**

| Verification Layer | Command / Scope | Result |
| :--- | :--- | :--- |
| **Migration Static Safety Audit** | `python3 backend/database/migrations/migrate.py --validate` | **PASSED** (2 migrations, 98 statements, 0 destructive DDL) |
| **PostgreSQL-Dialect Adapter & Migration Tests** *(local adapter, NOT live Neon)* | `python3 -m unittest backend.tests.test_postgresql_blocker_resolution -v` + 3 Postgres dialect/parity tests across `test_phase2_audit_repairs.py`, `test_production_readiness_repairs.py`, `test_cloudflare_worker.py` | **7 / 7 PASSED** (0 FAILED, 0 ERRORS; includes **4 / 4 PASSED** in `test_postgresql_blocker_resolution.py` covering P0-1, P0-2, P0-3, Phase 2 PK registry, and zero `PRAGMA` enforcement) |
| **SQLite Backend Regression Suite** | Remaining 143 tests in `python3 -m unittest discover -s backend/tests -p "test_*.py" -v` | **142 PASSED, 1 SKIPPED, 0 FAILED, 0 ERRORS** *(1 skipped: `test_production_isolation.py:56` — untracked `roamingiq_research.db` intentionally absent)* |
| **Combined Backend Suite Total** | `python3 -m unittest discover -s backend/tests -p "test_*.py" -v` | **150 ran: 149 PASSED, 1 SKIPPED, 0 FAILED, 0 ERRORS** (29.17s) |
| **Android JVM & Robolectric Suite** | `gradle :app:testDebugUnitTest --console=plain` | **304 / 304 PASSED across 29 suites, 0 FAILED, 0 ERRORS, 0 SKIPPED** |
| **Android Platform Build Check** | `compile_applet` | **PASSED** |
| **Live Neon PostgreSQL & Live Cloud Run** | Real PostgreSQL 15/16 server + deployed Cloud Run API + physical Android device | **NOT EXECUTED** (held pending separate production deployment approval) |

---

## 4. Release Candidate Artifacts & Cryptographic Checksums

| Deliverable | Path | Size (Bytes) | SHA-256 Checksum |
| :--- | :--- | ---: | :--- |
| **Debug APK** | `release_dist/RoamingIQ-2.5.0-FRESH-START-DEBUG.apk` *(also synced to `apk_downloads/` & `public/apk_downloads/`)* | `36,459,331` | `4c69f034ac34076cde66656fe35626acfb42b811a552e742575c99da6b54e5a5` |
| **Clean Source Archive** | `release_dist/RoamingIQ-2.5.0-FRESH-START-SOURCE.zip` *(308 clean source files; excludes `.git`, `.gradle`, `build`, caches, DBs, binaries, and chat-uploaded assets)* | `5,839,711` | `ddf0b4720dacd06710be80ebcdda970ddb43aae3203d07b7982f4ae029541b6f` |
| **Checksum Manifest** | `release_dist/SHA256SUMS.txt` | — | Verified (`sha256sum -c`: both `OK`) |

### APK Inspection (`aapt2` 36.0.0 & `apksigner`)
- **Application ID (`package`):** `com.roamingiq.app.next` *(preserved to match registered Firebase client in `app/google-services.json`; `com.roamingiq.app.v3` is NOT registered in `google-services.json`)*
- **Version:** `versionName='2.5.0'`, `versionCode='4'`
- **SDK Targets:** `minSdkVersion='24'`, `targetSdkVersion='36'`, `compileSdkVersion='36'`
- **`FileProvider` Manifest Check:** `androidx.core.content.FileProvider` (`com.roamingiq.app.next.fileprovider`) = **Present**
- **Embedded Production Backend URL in DEX:** `https://roamingiq-backend-824410808428.asia-south1.run.app` = **Present** *(note: `BackendClient.kt` retains only the defensive sanitizer constant `INVALID_TYPO_PROD_HOST = "roamingiq-backend-82441088428.asia-south1.run.app"` to auto-repair stale cached preferences into the verified 12-digit host)*
- **APK Signature Verification:** `Verifies` (APK Signature Scheme v2 = `true`, Signer #1 DN = `CN=Android Debug, O=Android, C=US`, Cert SHA-256 = `61ecdb150b2786e0239d26d60d84c49e2e52494727637156298afe6533752ffa`)

---

## 5. Phase 5 Live Verification Plan (Required After Approved Production Deployment)

Execute these 11 live checks against deployed Cloud Run (`https://roamingiq-backend-824410808428.asia-south1.run.app`) and live Neon PostgreSQL **only after** explicit deployment approval:

1. **Health & DB Engine Check:** `GET /api/v1/health` and `GET /api/v1/admin/system/health` confirm `200 OK` and `PostgreSQL` engine active.
2. **Migration History & Schema Check (P0-3 & P0-1):** Query live Neon `schema_migrations` (`001` and `002` present), confirm `knowledge_documents.review_status` exists, and confirm `knowledge_chunks`, `ai_retrieval_logs`, `trip_expenses`, `trip_expense_splits`, and `media_assets` governance columns exist.
3. **PostgreSQL Media Upload & 4-Role RBAC (P0-2):** Verify `SUPERADMIN` and `ADMIN` uploads succeed against live Cloudinary + Neon PostgreSQL without `PRAGMA` errors, `OPERATOR` uploads only to assigned stays (`PENDING_APPROVAL`), and `CUSTOMER` receives `403 Forbidden`.
4. **Knowledge CRUD, Status Transition & RAG Grounding (P0-1):** Create/update a document via `/api/v1/knowledge/documents`, transition `review_status` (`VERIFIED` -> `UNDER_REVIEW` -> `FLAGGED`), reindex (`/api/v1/knowledge/reindex`), and verify `/api/v1/knowledge/rag-preview` logs `POSTGRES_RAG` in `ai_retrieval_logs` and excludes `FLAGGED` docs.
5. **Direct UPI Admin Verification (F1):** Submit a test Direct UPI payment and verify authenticated `POST /api/v1/payments/direct-upi/{id}/admin-verify` (`APPROVE`/`REJECT`) updates booking/payment state and writes an audit log.
6. **Trip Expenses & Split Calculator:** Create, update, summarize, settle splits, and delete a test expense via `/api/v1/trips/{trip_id}/expenses` against live Neon PostgreSQL.
7. **Messaging & Support End-to-End:** Verify Customer->Admin support thread creation, Admin reply delivery, Operator->Admin support thread, Customer->Customer text-only direct chat persistence across app restart, and unread counts.
8. **Credits Ledger & Membership Audit (F6):** Verify `GET /api/v1/admin/credits/ledger` returns live wallet + audit entries.
9. **Moderation Action Normalization (F3):** Verify `DISMISS`, `WARN`, and `REMOVE`/`HIDE` actions persist cleanly on live reports.
10. **Android `FileProvider` Export/Share (F2):** Install `RoamingIQ-2.5.0-FRESH-START-DEBUG.apk` on a physical/emulator Android device and verify itinerary/PDF export sharing via `com.roamingiq.app.next.fileprovider`.
11. **Existing User & Cloudinary Preservation Check:** Confirm zero unexpected drops in existing user accounts, historical bookings/messages, and production Cloudinary assets.

---

## 6. Exact Production Commands (NOT EXECUTED — Pending Separate Approval)

### Step A — Production Backup (Mandatory Before Any Migration)
```bash
export DATABASE_URL="<PRODUCTION_NEON_POSTGRESQL_URL>"
python3 backend/scripts/backup_db.py --output-dir ./prod_backups
pg_dump "$DATABASE_URL" --format=custom --no-owner --file=./prod_backups/roamingiq_neon_$(date +%Y%m%d_%H%M%S).dump
sha256sum ./prod_backups/* > ./prod_backups/BACKUP_SHA256SUMS.txt
```

### Step B — Validate, Dry-Run & Apply Ordered Non-Destructive Migrations
```bash
export DATABASE_URL="<PRODUCTION_NEON_POSTGRESQL_URL>"
python3 backend/database/migrations/migrate.py --validate
python3 backend/database/migrations/migrate.py --dry-run
python3 backend/database/migrations/migrate.py --apply
```

### Step C — Deploy Updated FastAPI Backend to Cloud Run (Preserving Existing Secrets)
```bash
cd backend
bash deploy_cloud_run.sh
```
*(Uses `--update-env-vars` so existing Cloud Run secrets `DATABASE_URL`, `JWT_SECRET_KEY`, `CLOUDINARY_*`, `GEMINI_API_KEY`, and `DIRECT_UPI_RECONCILIATION_SECRET` remain intact.)*

---

## 7. Remaining Prerequisites Before Declaring Live Production Readiness
1. Execute Steps A–C above against live Neon PostgreSQL and Cloud Run under separate deployment approval.
2. Complete all 11 checks in the Section 5 Live Verification Plan on live Neon PostgreSQL (real `psycopg` + GIN `to_tsvector` index verification) and a physical/emulator Android device.
3. Optional: If switching `applicationId` from `com.roamingiq.app.next` to `com.roamingiq.app.v3`, first register `com.roamingiq.app.v3` in Firebase Console and update `app/google-services.json`.
4. For Google Play Store distribution, build and sign a release `.aab`/`.apk` with the production upload keystore (current artifact is signed with the debug keystore).
