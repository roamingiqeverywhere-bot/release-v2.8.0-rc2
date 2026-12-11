# RoamingIQ Launch Reset and Admin RBAC Plan

## Status

Planning and audit only. This document does not execute database changes, delete records, enable payments, or deploy services.

## Confirmed repository observations

- FastAPI mounts the PayPur router under both `/api` and `/api/v1` in `backend/app/main.py`.
- `backend/app/api/endpoints/admin.py` currently applies the shared `require_admin_key` dependency to many admin endpoints.
- `backend/app/core/auth.py` currently recognizes ADMIN and SUPERADMIN as broad administrator roles; fine-grained permission checks are not evident in the inspected paths.
- Admin endpoints include user status/verification, coin and wallet adjustments, operators, bookings, reports, community moderation, notifications, settings, branding, payment configuration, and membership/credit operations.
- The migration runner in `backend/database/migrations/migrate.py` deliberately rejects destructive SQL (DROP, TRUNCATE, DELETE). A one-time launch reset must therefore be a separately reviewed, explicitly invoked operational procedure, not an ordinary numbered schema migration.

## Workstream A — pre-launch data reset

### Intended product outcome

All existing users start fresh. Remove legacy/demo/test user-facing state including profiles, reward balances and histories, kilometres travelled, achievements, badges, trip progress, dummy bookings, reservations, fake reviews/posts/comments/ratings, and other fabricated activity. New registrations start with empty profile/progress state and earn progress only through genuine activity.

The travel catalog should remain only where records are verified and intentionally retained (destinations, packages, transport, stays, activities, media, and pricing). No startup seed process may repopulate demo users or fabricated activity in production.

### Mandatory preflight (no deletion until all pass)

1. Confirm the exact production database identity, host/project, database name, schema, and active Cloud Run revision. Never infer the target from a local `.env`.
2. Produce a full encrypted backup and verify that it can be listed/restored to an isolated temporary database. Record backup ID, timestamp, checksum, and operator.
3. Inventory every table, row count, foreign key, trigger, view, and external mirror/queue that contains user, booking, payment, wallet, rewards, community, support, audit, or identity data.
4. Classify each table as: delete, retain verified catalog/configuration, retain legally/financially required record, or manual review. Resolve all ambiguous classifications before execution.
5. Review applicable Indian tax, accounting, consumer-protection, payment-provider, dispute, and privacy-retention requirements with the responsible business/legal owner. A request to clear app history does not itself authorize destruction of records that must be retained.
6. Confirm provider-side records and settlement/reconciliation requirements. Do not delete PayPur dashboard records or provider-side transaction evidence as part of a database cleanup.
7. Generate a dry-run report listing exact tables, row counts, dependency order, and resulting retained counts. Require a second Super Admin approval.
8. Execute in a maintenance window with sign-in, booking, checkout, webhooks, workers, scheduled jobs, and external sync paused. Use a dedicated, audited reset script with explicit production-target acknowledgement; never expose a general-purpose HTTP reset endpoint.
9. Verify referential integrity, retained catalog/configuration, empty user-generated tables, fresh registration, zeroed progress, and no automatic reseeding. Re-enable services only after checks pass.

### Reset safeguards

- Do not delete schema, users required for the new Super Admin bootstrap, service identities, verified catalog, or essential configuration.
- Preserve a minimal immutable operational audit of who approved and executed the reset, when, against which database, and the backup reference. Do not place deleted personal data in the audit.
- External identity-provider accounts, Firebase Auth users, Firestore mirrors, object storage, search indexes, caches, analytics exports, and notification queues require explicit inventory and separate cleanup decisions; deleting PostgreSQL rows alone is not a complete reset.
- Keep `SEED_ON_STARTUP=false` and verify production seeding is disabled.
- Do not remove provider-side financial records or legally required records without documented clearance.

## Workstream B — granular admin access control

### Role model

- SUPERADMIN: full platform control, role/permission administration, feature flags, sensitive settings, reset approvals, and break-glass operations.
- ADMIN: only explicitly granted permissions; no implicit access to secrets or destructive reset.
- FINANCE: payment operations, reconciliation, refund/dispute workflows, and finance reports; no user-role or content administration.
- OPERATIONS: bookings, trip execution, transport, stays, operator assignments, and operational support; no payment secrets.
- CONTENT_MANAGER: destinations, packages, media, descriptions, and published content; no financial or identity administration.
- OPERATOR: only resources and tasks assigned to that operator.

### Authorization requirements

1. Enforce permissions server-side on every route and service method. Hiding UI controls is not authorization.
2. Use deny-by-default permission checks and resource scoping for operator/package/booking ownership.
3. Separate role assignment from permission assignment. Only SUPERADMIN can grant/revoke privileged roles and sensitive permissions.
4. Require step-up confirmation for high-risk actions (refund approval, payment configuration, bulk notification, user deletion, and reset approval).
5. Never expose API keys, signing secrets, database credentials, or cancellation tokens in API responses, logs, admin tables, or Flutter.
6. Log actor ID, actor role, permission, target, outcome, timestamp, and correlation ID for every privileged action. Redact personal/secret values.
7. Protect against self-escalation, last-Super-Admin lockout, IDOR, stale JWT role claims, and concurrent role changes. Re-read current role/permissions from the database for privileged requests.
8. Add tests for every role/permission matrix entry, denial paths, cross-resource access, revoked permissions, audit logging, and last-Super-Admin protection.

### Suggested permission keys

- `users.read`, `users.status.update`, `users.verify`, `users.delete`
- `roles.read`, `roles.assign`, `permissions.manage`
- `bookings.read`, `bookings.manage`, `bookings.cancel`
- `payments.read`, `payments.reconcile`, `payments.refund`, `payments.config.manage`
- `operators.read`, `operators.manage`, `operators.assign`
- `inventory.read`, `inventory.manage`, `content.publish`
- `community.moderate`, `support.manage`, `notifications.broadcast`
- `reports.finance.read`, `reports.operations.read`
- `settings.read`, `settings.manage`, `features.manage`, `audit.read`
- `launch_reset.approve`, `launch_reset.execute`

## Workstream C — admin-controlled feature flags

- Add a database-backed feature registry with typed values, environment scope, rollout state, and audit history.
- Changes must be validated server-side and take effect without an APK rebuild where the feature is backend-controlled.
- Critical payment safety switches remain server-side and fail closed.
- Do not allow flags to bypass authorization, pricing, payment verification, or booking settlement invariants.
- Provide staged rollout, immediate rollback, and a read-only change history.

## Workstream D — release acceptance

- Automated backend and Android regression suites pass.
- Permission matrix tests pass for all roles.
- Production OpenAPI includes the expected PayPur routes.
- PayPur remains disabled until production merchant credentials, callback URL, provider verification, and a controlled end-to-end test are confirmed.
- No demo seeding in production; new user registration produces zero rewards, zero km, no badges, and no fabricated trips.
- Backup restore drill and reset dry-run are signed off.
- Admin UI and backend agree on effective permissions.
- No deployment or destructive database operation is performed by this planning change.

## Immediate next implementation tasks

1. Build schema inventory and a read-only reset dry-run report.
2. Add permission tables/models and a deny-by-default permission dependency.
3. Migrate admin routes in small groups from broad ADMIN access to explicit permission keys.
4. Add the Super Admin role/permission management UI and immutable audit trail.
5. Add feature-flag management and tests.
6. Only after review, execute the separately approved launch reset against the explicitly verified production database.
