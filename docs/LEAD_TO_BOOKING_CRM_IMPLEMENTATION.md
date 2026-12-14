# RoamingIQ Lead-to-Booking CRM — Implementation Plan

## Goal
Create a first-party sales and operations pipeline inside the existing RoamingIQ backend and Admin Portal. The RoamingIQ database remains the system of record; no external CRM is required for the core workflow.

## Verified baseline
- Current source repository: roamingiqeverywhere-bot/release-v2.8.0-rc2
- Base branch: main
- Android Gradle metadata on main: versionName 2.8.1, versionCode 273, applicationId com.roamingiq.app.next
- Existing backend already has authenticated custom trip requests in `trip_requests`, admin proposal creation, customer notifications, and separate `bookings` and payment tables.
- Existing trip request creation requires customer authentication. There is not yet a unified anonymous lead intake and sales pipeline.
- This document is a design/implementation contract; it does not claim that CRM endpoints or UI are implemented.

## Core lifecycle
NEW → CONTACTED → QUALIFIED → QUOTE_PREPARING → QUOTE_SENT → FOLLOW_UP → WON / LOST / ON_HOLD

When WON, create or link a booking. Booking/payment states remain separate from lead stages:
REQUESTED → PENDING_OPERATOR_CONFIRMATION → ACCEPTED → PAYMENT_PENDING → PAID → CONFIRMED
Existing refund/cancellation states remain authoritative.

## Lead record
Minimum fields:
- id, created_at, updated_at
- customer_name, phone, email (email optional; phone required)
- source_channel: INSTAGRAM, YOUTUBE, GOOGLE_FORM, WEBSITE, APP, WHATSAPP, PHONE, REFERRAL, OTHER
- source_campaign, source_content_url, source_keyword
- destination, origin_city, travel_start_date, travel_end_date, duration_days
- traveller_count, traveller_type, budget_min_inr, budget_max_inr
- trip_type, accommodation_preference, transport_preference, notes
- stage, priority, assigned_to, next_follow_up_at, last_contacted_at
- consent_to_contact, consent_recorded_at
- linked_user_id, linked_trip_request_id, linked_booking_id
- lost_reason, internal_notes

Sensitive traveller identity documents and payment credentials must not be stored in the lead record.

## Required backend capabilities
1. Public lead intake with validation, rate limiting, spam controls and explicit contact consent.
2. Admin list/search/filter with pagination and stage/source/owner/date filters.
3. Admin lead detail, edit, assign, stage update and follow-up scheduling.
4. Append-only activity history for calls, messages, notes, quotations, stage changes and ownership changes.
5. Quote records with version, INR amount, validity, inclusions/exclusions, status and sent timestamp.
6. Won conversion that links the lead to an existing customer/trip request or creates a booking only after availability/operator confirmation. Never mark payment paid from a lead conversion.
7. Dashboard metrics: new leads, qualified leads, quotes sent, won/lost, conversion rate, quoted value, confirmed booking value, overdue follow-ups and source attribution.
8. Export with role checks and audit logging.

## Security and data rules
- Public intake can create a lead only; it cannot list or read leads, create bookings, alter prices, mark payments paid, or access customer accounts.
- Admin and authorized staff access must use existing backend authorization patterns and role checks.
- All writes must be parameterized and transactional where multiple records change.
- Record actor, timestamp and before/after values for important state transitions.
- Deduplicate cautiously by normalized phone/email; do not merge records automatically when identity is ambiguous.
- Preserve all existing customer, booking, payment and trip-request data. Use additive migrations only.
- Do not auto-run production DDL unless the existing migration policy explicitly authorizes it.

## Admin UI
Add a Lead CRM workspace with:
- Pipeline board and table view
- Lead detail panel and activity timeline
- Quote builder linked to package catalog
- Follow-up queue with overdue indicators
- Conversion action with availability/operator confirmation guard
- Sales dashboard and CSV export

## Acceptance criteria
- Public enquiry can be captured without a customer account and returns a non-sensitive reference ID.
- Public caller cannot retrieve or mutate any lead after creation.
- Admin can assign, qualify, quote, schedule follow-up, mark won/lost with reason, and see a full activity history.
- A won lead can link to a booking without bypassing operator confirmation or payment verification.
- Existing trip request, booking and payment regression tests pass.
- Add migration rollback/backup instructions and tests for SQLite and PostgreSQL compatibility.
- No production rollout until CI passes and the migration is reviewed against the live schema.

## Rollout sequence
1. Add additive database migration and backend tests.
2. Implement public intake and admin CRUD/activity APIs.
3. Implement quote and booking-link workflow.
4. Add Admin Portal UI and reports.
5. Test in non-production, review migration, then deploy behind an admin feature flag.
