# RoamingIQ 2.5.0 — Production Migration & Deployment Plan

> **STATUS: NOT EXECUTED — AWAITING EXPLICIT USER APPROVAL.**
> No live Neon PostgreSQL queries, schema changes, Cloud Run deployments, Firebase changes, or Cloudinary changes were executed during local implementation.

---

## 1. Pre-Flight Safety Checklist
- [ ] Confirm maintenance window and notify Admins/Operators.
- [ ] Verify preserved rollback artifacts remain intact:
  - `release_dist/RoamingIQ-2.5.0-FRESH-START-DEBUG.apk` (SHA-256 `4c69f034ac34076cde66656fe35626acfb42b811a552e742575c99da6b54e5a5`)
  - `release_dist/RoamingIQ-2.5.0-FRESH-START-SOURCE.zip` (SHA-256 `ddf0b4720dacd06710be80ebcdda970ddb43aae3203d07b7982f4ae029541b6f`)
- [ ] Verify Cloud Run target service: `roamingiq-backend` in `asia-south1` (`https://roamingiq-backend-82441088428.asia-south1.run.app`).
- [ ] Confirm Android `applicationId` remains `com.roamingiq.app.next` matching `app/google-services.json` (`gen-lang-client-0216358619`).

---

## 2. Step 1 — Mandatory Neon PostgreSQL Backup & Checksum Verification
Create a full logical backup of live Neon PostgreSQL **before** running any migration:

```bash
export BACKUP_TS=$(date -u +%Y%m%d_%H%M%S)
mkdir -p backups
pg_dump "$DATABASE_URL" --format=custom --no-owner --no-privileges \
  -f "backups/roamingiq_neon_${BACKUP_TS}.dump"
sha256sum "backups/roamingiq_neon_${BACKUP_TS}.dump" \
  > "backups/roamingiq_neon_${BACKUP_TS}.dump.sha256"
sha256sum -c "backups/roamingiq_neon_${BACKUP_TS}.dump.sha256"
```

---

## 3. Step 2 — Validate & Dry-Run Additive Migrations (`001`, `002`, `003`)
All three migrations are strictly additive (`CREATE TABLE IF NOT EXISTS`, `ALTER TABLE ... ADD COLUMN IF NOT EXISTS`, `CREATE INDEX IF NOT EXISTS`) with **zero** `DROP`, `TRUNCATE`, or `DELETE` statements.

```bash
# 1. Static offline validation
python3 backend/database/migrations/migrate.py --validate

# 2. Live read-only dry-run against Neon PostgreSQL
DATABASE_URL="$NEON_DATABASE_URL" \
  python3 backend/database/migrations/migrate.py --dry-run
```

---

## 4. Step 3 — Apply Migrations to Neon PostgreSQL
```bash
DATABASE_URL="$NEON_DATABASE_URL" \
  python3 backend/database/migrations/migrate.py --apply
```

Verify recorded versions in `schema_migrations`:
```bash
psql "$NEON_DATABASE_URL" -c "SELECT version, filename, applied_at FROM schema_migrations ORDER BY version;"
```
Expected rows: `001`, `002`, `003`.

---

## 5. Step 4 — Optional Controlled Fresh-Start Catalog Reset (Only If Requested)
If you want to clear synthetic seeded catalog entries while **preserving all 19 genuine business tables** (users, operators, bookings, UPI transactions, ledger, invoices, memberships, support threads, messages, notifications, expenses, media assets, audit logs):

```bash
# Dry-run inspection first (mandatory)
DATABASE_URL="$NEON_DATABASE_URL" python3 backend/scripts/fresh_start_reset.py \
  --clean-catalog --dry-run

# Execute ONLY after verifying dry-run output and backup checksum
DATABASE_URL="$NEON_DATABASE_URL" python3 backend/scripts/fresh_start_reset.py \
  --clean-catalog --allow-production \
  --backup-file "backups/roamingiq_neon_${BACKUP_TS}.dump" \
  --execute
```

---

## 6. Step 5 — Deploy Backend to Cloud Run (`asia-south1`)
Deploy with `--no-traffic` first to verify health on the new revision before shifting 100% traffic:

```bash
gcloud run deploy roamingiq-backend \
  --source ./backend \
  --region asia-south1 \
  --platform managed \
  --no-traffic \
  --tag rc-250-db-integrated \
  --update-env-vars "ENVIRONMENT=production,ROAMINGIQ_FRESH_START_CLEAN=1"
```

*(Existing Cloud Run secrets — `DATABASE_URL`, `JWT_SECRET_KEY`, `GEMINI_API_KEY`, `CLOUDINARY_*` — are preserved automatically by `--update-env-vars`.)*

---

## 7. Step 6 — Live Smoke Tests Against Tagged Revision
Run read-only & non-destructive smoke checks against the tagged revision URL before shifting live traffic:

1. `GET /health` -> HTTP 200, version `2.5.0`.
2. `GET /api/v1/destinations` -> HTTP 200, DB-backed list (no hardcoded fallback).
3. `GET /api/v1/admin/branding/public` -> HTTP 200, DB-backed branding payload.
4. `GET /api/v1/excel/modules` (Admin JWT) -> HTTP 200, all 6 modules listed.
5. `GET /api/v1/excel/templates/destinations` (Admin JWT) -> HTTP 200, valid `.xlsx` binary.
6. `GET /api/v1/knowledge` (Admin JWT) -> HTTP 200, `review_status`, `is_enabled`, `version` columns present.
7. `GET /api/v1/operators/me/inventory` (Operator JWT) -> HTTP 200, operator-scoped inventory only.
8. `POST /api/v1/media/upload` (Customer JWT) -> HTTP 403 Forbidden (RBAC enforced).
9. Shift traffic once all smoke tests pass:
   ```bash
   gcloud run services update-traffic roamingiq-backend \
     --region asia-south1 \
     --to-latest
   ```

---

## 8. Step 7 — Instant Rollback Plan
Because Migration `003` is 100% additive and backwards-compatible with the prior revision:
1. **Backend Rollback (Zero Downtime):** Route 100% Cloud Run traffic back to the previous healthy revision:
   ```bash
   gcloud run services update-traffic roamingiq-backend \
     --region asia-south1 \
     --to-revisions <PREVIOUS_REVISION_NAME>=100
   ```
2. **Android Rollback:** Distribute the preserved, verified rollback APK `release_dist/RoamingIQ-2.5.0-FRESH-START-DEBUG.apk`.
3. **Database Restore (Emergency Only):** Restore `backups/roamingiq_neon_${BACKUP_TS}.dump` via `pg_restore` into a new Neon branch before switching connection strings.
