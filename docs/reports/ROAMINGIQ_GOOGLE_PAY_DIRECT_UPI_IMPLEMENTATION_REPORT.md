# RoamingIQ 2.5.0 — Google Pay–Only Direct UPI Implementation Report

**Date:** November 26, 2026  
**Option Implemented:** Option A — Google Pay–Only Direct UPI (`roamingiq@ptyes`)  
**Application ID:** `com.roamingiq.app.next` (`versionName = "2.5.0"`, `versionCode = 4`)  
**Platforms:** Android (Kotlin / Jetpack Compose) & Backend (FastAPI / PostgreSQL)

---

## 1. Executive Summary

RoamingIQ customer checkout has been migrated to **Google Pay–Only Direct UPI** targeting merchant VPA **`roamingiq@ptyes`** (Payee: **`RoamingIQ`**, Currency: **`INR`**) and explicit Android package **`com.google.android.apps.nbu.paisa.user`**, without requiring Paytm Merchant Key, Razorpay live checkout credentials, or third-party payment gateway APIs.

- **Sole Customer Payment Option:** Customer checkout screens present **Google Pay** as the sole payment option.
- **Removed Customer Affordances:** Razorpay checkout buttons, UPI QR codes, generic `Intent.createChooser` UPI app pickers, other UPI apps, and manual customer UTR entry have been removed from customer-facing checkout.
- **Historical Data Preserved:** All existing `payment_orders` (Razorpay), historical `direct_upi_transactions`, `bookings`, `invoices`, `refunds`, and `financial_ledger` entries remain intact in PostgreSQL and are surfaced read-only in the Admin Portal Payments tab.
- **Server-Authoritative Security & Verification:** Client Google Pay callbacks (`SUCCESS`, `SUBMITTED`, `CANCELLED`, `FAILURE`, `UNKNOWN`) never mark a booking `PAID` or `CONFIRMED`. Submitted payments remain `PENDING_VERIFICATION` / `AWAITING_UPI_VERIFICATION` until confirmed by an active DB-verified Admin (with mandatory verification evidence) or a signed bank reconciliation webhook (`BANK_RECONCILIATION_SECRET`).

---

## 2. Merchant & Intent Configuration

| Parameter | Configured Value |
| :--- | :--- |
| **Merchant VPA (`pa`)** | `roamingiq@ptyes` |
| **Payee Name (`pn`)** | `RoamingIQ` |
| **Currency (`cu`)** | `INR` |
| **Target Android Package** | `com.google.android.apps.nbu.paisa.user` |
| **Package Visibility (`AndroidManifest.xml`)** | `<queries>` declares `<package android:name="com.google.android.apps.nbu.paisa.user" />` and `upi://` `ACTION_VIEW` |
| **Merchant Category Code (`mc`)** | Omitted (unverified `mc` is never invented) |
| **Transaction Reference (`tr`)** | Server-generated unique reference per initiation attempt (`RIQ...`) |

---

## 3. Architecture & Implemented Components

### 3.1 Backend (FastAPI + PostgreSQL)

1. **Additive Database Migration (`backend/database/migrations/008_google_pay_direct_upi.sql`):**
   - 100% additive, non-destructive DDL (zero `DROP`, `TRUNCATE`, or `DELETE`).
   - Extends `direct_upi_transactions` with `transaction_ref`, `currency`, `payment_app`, `payment_app_package`, `upi_txn_id`, `gpay_response_status`, `gpay_approval_ref_no`, `gpay_raw_response`, `verification_status`, `initiated_at`, `response_received_at`, `failure_reason`, `reconciliation_evidence`, `updated_at`, and `expires_at`.
   - Adds `bookings.reservation_expires_at` and creates immutable `payment_audit_logs` table plus unique/partial indexes.
2. **Verification Provider Abstraction (`backend/app/services/upi_verification_service.py`):**
   - `UpiVerificationProvider` interface + `NoOpPspVerificationProvider` (returns `verification_automated = false` and keeps client `SUCCESS`/`SUBMITTED` callbacks in `PENDING_VERIFICATION`).
   - `BankHmacReconciliationVerifier` validates `X-Bank-Signature` HMAC-SHA256 digests when `BANK_RECONCILIATION_SECRET` is configured.
3. **Google Pay Direct UPI Router (`backend/app/api/endpoints/google_pay_upi.py`, mounted at `/api` in `backend/app/main.py`):**
   - `POST /api/payments/upi/initiate`: Validates JWT ownership, blocks Demo Mode and non-payable booking states, computes authoritative server price (including membership catalog lookup), rejects tampered client amounts (`400`), prevents double-initiation while `PENDING_VERIFICATION` is active (`409`), enforces 30-minute reservation expiration (`expires_at`), writes `PAYMENT_INITIATED` to `payment_audit_logs`, and returns canonical `upi://pay?...` URI.
   - `POST /api/payments/upi/response`: Enforces ownership, `transaction_ref` match, and returned amount verification; redacts sensitive query keys (`pin`, `mpin`, `otp`, `token`, `secret`, `password`) before persistence; provides idempotent duplicate callback handling (`duplicate_prevented = true`); maps `SUCCESS`/`SUBMITTED` -> `PENDING_VERIFICATION` (`AWAITING_UPI_VERIFICATION`), `CANCELLED` -> `CANCELLED`, `FAILURE` -> `FAILED`, `UNKNOWN`/duplicate-UTR/amount-mismatch -> `MANUAL_REVIEW`.
   - `GET /api/payments/{payment_id}/status` & `GET /api/bookings/{booking_id}/payment-status`: Authoritative server polling endpoints that also expire stale unsubmitted `INITIATED` reservations past 30 minutes while never expiring `PAID`, `CONFIRMED`, or `PENDING_VERIFICATION` records.
   - `GET /api/admin/payments/upi`: Verified-admin queue with `verification_status` filtering and read-only `legacy_razorpay_orders` preservation.
   - `GET /api/admin/payments/{payment_id}/audit-history`: Returns chronological `payment_audit_logs` trail.
   - `POST /api/admin/payments/{payment_id}/reconcile`: Verified-admin (`ADMIN`/`SUPERADMIN` active DB check) endpoint supporting `APPROVE`, `REJECT`, and `MANUAL_REVIEW`. Requires `verification_evidence` (>= 6 chars), validates `utr_number`, blocks duplicate UTRs (`409`), validates credited amount and `merchant_vpa`, verifies optional `X-Bank-Signature`, and atomically updates `direct_upi_transactions`, `bookings`, `invoices`, `financial_ledger`, entitlements, and `payment_audit_logs`.
   - `POST /api/admin/payments/expire-abandoned`: Admin-triggered 30-minute abandoned reservation cleanup sweep.
4. **Razorpay Checkout Guard (`backend/app/api/endpoints/payments.py`):**
   - Preserves historical Razorpay verification/webhook records and tests while rejecting Razorpay `verify_payment` attempts against `GOOGLE_PAY_DIRECT_UPI` bookings (`403`).

### 3.2 Android Client (Kotlin / Jetpack Compose)

1. **`GooglePayDirectUpiManager.kt`:**
   - Defines `GooglePayFlowState` (`Idle`, `Initiating`, `OpeningGooglePay`, `WaitingForPaymentResponse`, `VerifyingPayment`, `PaymentPendingVerification`, `PaymentConfirmed`, `PaymentFailed`, `PaymentCancelled`, `GooglePayUnavailable`).
   - Checks `PackageManager` availability and `upi://pay` resolution for `com.google.android.apps.nbu.paisa.user`.
   - Builds explicit `Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.nbu.paisa.user")` without `Intent.createChooser` and without invented `mc`.
   - Implements `tryAcquireLaunchGuard` / `releaseLaunchGuard` to prevent double-tap concurrent launches and `parseUpiActivityResponse` (redacting sensitive extras).
2. **`DirectUpiPaymentDialog.kt` & Checkout Screens:**
   - Displays sole Google Pay option (`roamingiq@ptyes`, `RoamingIQ`, `INR`), server-authoritative amount, explicit status cards, Refresh Payment Status button, Retry on `CANCELLED`/`FAILED`/`EXPIRED`, and explicit `Google Pay is not installed or available on this device...` banner when unavailable.
   - `StayDetailsScreen.kt`, `MembershipPlansScreen.kt`, `BusDetailsScreen.kt`, `PlannedItineraryScreen.kt`, `BookingsScreen.kt`, and `SupportChatDialog.kt` all route through `GOOGLE_PAY_DIRECT_UPI` and `DirectUpiPaymentDialog`.
   - `AdminPortalScreen.kt` Payments tab displays Google Pay queue, status filter chips (`ALL`, `PENDING_VERIFICATION`, `MANUAL_REVIEW`, `SUCCESS`, `FAILED`, `CANCELLED`, `EXPIRED`), mandatory verification evidence + UTR override controls, audit history dialog, and preserved Historical Razorpay Orders section.
   - `OperatorPortalScreen.kt` displays accurate payment status badges and restricts the `"Accept Booking"` button strictly to verified `PAID` / `ACCEPTED` bookings (hiding it on `AWAITING_UPI_VERIFICATION`, `PAYMENT_PENDING`, `PAYMENT_FAILED`).
3. **`BackendClient.kt` & `RoamingRepository.kt`:**
   - Added Retrofit endpoints for all 7 `/api/...` Google Pay Direct UPI routes, DTOs, `legacyRazorpayOrdersFlow`, and fail-closed Demo Mode guards.

---

## 4. Verification & Test Results

### 4.1 Backend Test Suite (`python3 -m unittest discover -s backend/tests -p "test_*.py" -v`)
- **Result:** **211 tests ran — 210 passed, 1 skipped (pre-existing research DB exclusion in `test_production_isolation.py`), 0 failures, 0 errors.**
- Includes `backend/tests/test_google_pay_direct_upi.py` (13 comprehensive tests covering initiation, canonical `upi://pay` construction, tampered amount rejection, ownership isolation, client callback safety, cancellation/failure flows, admin reconciliation RBAC, audit logging, duplicate UTR blocking, operator booking guards, and full refund lifecycles).
- Contract sync checks (`test_api_startup_and_routes.py` and `test_audit_remediation_250.py`) verified all 24 routers and 100% Android Retrofit-to-FastAPI route alignment.

### 4.2 Android Unit & Robolectric Test Suite (`gradle :app:testDebugUnitTest --console=plain`)
- **Result:** **324 tests ran — 324 passed, 0 failed, 0 errors, 0 skipped.**
- Includes `GooglePayDirectUpiIntegrationTest.kt` (9 comprehensive Compose + Robolectric + OkHttp tests verifying sole Google Pay checkout UI, unavailable banner handling, explicit Intent targeting `com.google.android.apps.nbu.paisa.user`, response parsing with sensitive extra redaction, launch guard concurrency prevention, server-authoritative payment flow, admin reconciliation audit history, demo mode fail-closed behavior, and operator portal payment status guards).

### 4.3 Android Build Check (`compile_applet`)
- **Result:** **Build succeeded** (`compile_applet` clean after all edits).

---

## 5. Remaining Blockers & Production Rollout Checklist

1. **Physical Android Device Testing with Google Pay Installed:**
   - Android unit/Robolectric tests verify Intent construction, package targeting (`com.google.android.apps.nbu.paisa.user`), URI parameters, and response parsing, because no physical device or Google Pay APK is present in the cloud build container.
   - **Action Required:** Install a build on a real Android phone with Google Pay (`com.google.android.apps.nbu.paisa.user`) active, initiate a test booking, confirm Google Pay opens directly to `RoamingIQ` (`roamingiq@ptyes`), and verify both completion and user cancellation.
2. **Backend Deployment & Database Migration `008`:**
   - **Action Required:** Deploy the updated `backend/` service to Cloud Run (`roamingiq-backend`, project `gen-lang-client-0216358619`) and apply `backend/database/migrations/008_google_pay_direct_upi.sql` against the live PostgreSQL database.
3. **Production Release APK Signing (`roamingiq-production-v2.jks`):**
   - As expected in this environment, `roamingiq-production-v2.jks` and release passwords reside in the owner's secure vault / Cloud Shell, not in this AI Studio container.
   - **Action Required:** Provide the signing credentials in Cloud Shell or GitHub Actions (`roamingiq-release-apk.yml`), run `gradle :app:assembleRelease`, and validate with `verify_production_signing.py`.
