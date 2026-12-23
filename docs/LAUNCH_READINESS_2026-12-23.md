# RoamingIQ website launch readiness — 23 December 2026

## Current release candidate

- Repository: `roamingiqeverywhere-bot/release-v2.8.0-rc2`
- Candidate branch: `fix/admin-default-operational-permissions-20261223`
- Candidate commit at this handover: `43e6c89ac6f631267d72fd64dc37b148e1d53816`
- Cloudflare Pages preview: `https://31b126db.release-v2-8-0-rc2.pages.dev` (deployment was still in the deploy stage at the time of this note; verify the final deployment record before sharing)
- Production branch: `main`
- Current production commit: `22b6ce986d9864750f6904568faa0a1bcf2c2a15`

This candidate is not promoted to production. The Pages project deploys only the static `website/` directory. It does not deploy the FastAPI backend.

## Code work in this candidate

- Custom package requests remain available without an itinerary pass. The subscription gate remains on itinerary generation.
- Itinerary-pass catalogue defaults are Daily ₹99, Monthly ₹999, 6 Months ₹4,999 and 1 Year ₹10,999. Legacy plan rows are not re-seeded.
- Package checkout can create a request-only booking when live payment credentials are not configured; the customer is told that no payment was collected. It does not pretend a successful payment occurred.
- Packages without a future departure have an enquiry path.
- Admin activity controls include ownership, schedules, highlights, inclusions, package linkage, group/standalone settings, images, price and publication status.
- Admin-created activities default to platform ownership; non-platform provider assignment is validated against approved providers.
- Public activity booking requires a published future schedule and available slots. Capacity is reserved atomically; cancellation and unpaid reservation expiry restore slots. Expired activity reservations cannot start PayPur checkout.
- Activity detail UI presents schedules and a booking action only when a future schedule and places exist; otherwise it offers an enquiry path.
- Normal admins see staff account controls; explicit permission-grant/RBAC screens remain Superadmin-only.
- Admin package readiness checks show published/bookable package count, activity count, approved operators, missing package owners, missing images and payment readiness.

## Production data status observed

Read-only checks on Neon project `wild-moon-77355709`, branch `br-plain-cake-bepg6tk8`:

| Item | Observed |
|---|---:|
| Users | 6 |
| Bookings | 23 |
| Packages | 7 (6 published, 1 draft) |
| Published package cover images missing | 4 |
| Published packages without valid owner | 6 |
| Available future package departures | 0 |
| Past package departures | 1 |
| Activities | 0 |
| Operators | 0 |
| Payment orders | 8 |
| PayPur transaction records | 8 |
| Direct-UPI transaction records | 8 |
| User subscriptions | 1 |
| Saved membership plan override rows | 0 |

The live gateway settings show PayPur disabled, no merchant key configured, no signing secret configured, and no direct-UPI fallback. These settings were not enabled or changed.

An additive schema repair was applied to add the package/activity ownership and booking metadata fields used by the current code. It did not update or delete existing user, booking, package or payment rows. The matching idempotent migration is in `docs/DB_MIGRATION_2026-12-23_ACTIVITY_OWNERSHIP_AND_BOOKING.sql`.

## Verification performed

- Latest fetched `website/assets/js/app.js` parses successfully with the JavaScript engine.
- The transformed `website/assets/js/app.test.mjs` test module parses and contains 16 browser regression cases. The Node test runner was not executed.
- Cloudflare Pages preview builds for recent candidate commits completed successfully; verify the latest commit's deployment record before treating it as the current preview.
- Source-level checks verified activity schedule validation, atomic capacity reservation, capacity release, expiry handling, custom-package access without a pass, and the payment fail-closed behavior.
- The complete Python backend regression suite was not executed after these changes. Do not state that backend tests passed.

## Mandatory blockers before public launch

1. **Backend deployment and integration:** deploy the candidate FastAPI backend to the existing Cloud Run service through an authorized Cloud Run deployment path, then verify the Worker-to-Cloud-Run API calls against it. Cloudflare Pages alone is not sufficient.
2. **Backend test verification:** execute the full Python regression suite and the customer/admin booking journeys in an authorized test environment before promoting.
3. **Payment activation:** provision real PayPur merchant API key and signing secret in the backend's secret store, validate them in sandbox, and verify callback/signature/reconciliation. Do not enable PayPur until credentials and a full end-to-end payment verification exist.
4. **Catalogue operations:** assign each existing package to RoamingIQ Official or a verified approved operator, add genuine current departure dates and available capacity, replace missing cover images with rights-cleared destination images, and confirm actual package inclusions and suppliers. Six existing published packages currently have no future departure and no valid owner.
5. **Activities and partners:** publish genuine activity listings with HTTPS images, accurate prices, verified owners, future dated schedules and real available capacity. There are currently no activity or operator records in production.

Until those blockers are closed, the website is a deployed release candidate, not a launch-ready paid booking platform. Existing customer data and the installed APK must remain untouched.
