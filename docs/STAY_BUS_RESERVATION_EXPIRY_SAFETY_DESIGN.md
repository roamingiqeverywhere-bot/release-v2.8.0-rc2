# Stay and Bus Reservation Expiry — Safety Design

## Status

Design-only proposal. This document does not change booking behavior, inventory, production data, or deployment configuration.

The current booking quote flow reserves one stay room or a number of live bus seats during booking creation. Bookings receive a 30-minute `reservation_expires_at`. The existing expiry worker currently processes package bookings only. Stay and bus bookings are intentionally not auto-expired until inventory restoration can be made safe.

## Why a simple expiry change is unsafe

- Stay inventory is represented by `stays.available_rooms`; the current schema does not provide a stable total capacity or a per-date room ledger.
- Bus availability is represented by `private_bus_schedules.live_available_seats`; a provider refresh can replace this value after a local reservation has deducted seats.
- Incrementing either counter on expiry can overstate availability if an admin/provider has changed inventory since the original reservation.
- Re-running a worker or retrying a status update must never restore the same reservation twice.
- A successful payment or confirmed booking must never be expired as an unpaid hold.

## Required design

### 1. Durable reservation ledger

Add an additive migration for a `booking_inventory_reservations` table with, at minimum:

- `id` primary key and unique `booking_id` (one inventory reservation per booking)
- `category` constrained to `STAY` or `BUS`
- `item_id`, `quantity`, and `travel_date` / `checkout_date`
- `state` constrained to `HELD`, `RELEASED`, `RECONCILIATION_REQUIRED`, `CONSUMED`
- `inventory_source` and a source revision/generation captured at reservation time
- `created_at`, `updated_at`, `released_at`, and a reason/audit field

The unique booking constraint and conditional state transitions are the idempotency boundary. A ledger row must be written in the same transaction as inventory decrement and booking creation.

### 2. Inventory generations

Every authoritative stay inventory edit and every bus provider inventory refresh must advance an inventory generation/version in the same transaction as the quantity update. Reservation creation captures that generation.

A release may increment inventory only when the current generation is compatible with the reservation's captured generation and the provider contract guarantees that the count still includes the reservation's deduction. Otherwise the reservation moves to `RECONCILIATION_REQUIRED`; no quantity is added automatically.

This requires auditing every writer of `stays.available_rooms` and `private_bus_schedules.live_available_seats`. Adding a generation column without updating all writers is not sufficient.

### 3. Atomic lifecycle transitions

- Booking creation: atomically validate quote, decrement inventory, insert booking, insert ledger row.
- Cancellation/rejection before settlement: atomically change booking status and transition ledger from `HELD` to `RELEASED` or `RECONCILIATION_REQUIRED`.
- Expiry: select only unpaid, non-terminal bookings whose expiry has elapsed; lock each booking; conditionally update status; conditionally transition the ledger. A retry must observe the terminal ledger state and do nothing.
- Payment/confirmation: atomically transition `HELD` to `CONSUMED`; expiry must not touch consumed reservations.
- Refunds after settlement are a separate financial workflow and must not be treated as an unpaid inventory expiry.

### 4. Reconciliation workflow

Expose pending `RECONCILIATION_REQUIRED` entries to authorized admins. Require an explicit reconciliation decision against the latest authoritative inventory snapshot before adding any quantity back. Record actor, timestamp, source snapshot/revision, previous state, and decision. Do not expose this action to customers or operators without explicit permissions.

## Required tests before enabling stay/bus expiry

1. SQLite and PostgreSQL schema parity for the ledger and constraints.
2. Booking creation and ledger insertion commit or roll back together.
3. Two concurrent reservations cannot oversell inventory.
4. Worker retries and concurrent workers release a reservation at most once.
5. Expired unpaid stay and bus holds transition correctly.
6. Paid, confirmed, refunded, and already-cancelled bookings are never expired.
7. Provider/admin inventory refresh between reservation and expiry results in reconciliation-required, not blind increment.
8. Reconciliation is role-gated, audited, and idempotent.
9. Failure between booking status and ledger update rolls back the complete transaction.
10. Existing package expiry behavior remains unchanged.

## Rollout gates

- Keep stay/bus expiry disabled until all inventory writers are versioned and covered by tests.
- Apply schema changes only through the approved migration process after backup and deployment review.
- Verify against a non-production database first.
- Do not change live inventory counters or production booking records as part of this design work.
- Do not describe a debug APK or a passing CI run as a production release.

## Current safe behavior

Until the ledger and reconciliation workflow are implemented, leave stay/bus expiry disabled. This can temporarily retain inventory holds longer than intended, but it avoids fabricating availability and risking customer overbooking. Track this as a release blocker, not as completed functionality.
