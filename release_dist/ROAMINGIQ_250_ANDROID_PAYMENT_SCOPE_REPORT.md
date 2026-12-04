# RoamingIQ 2.5.0 — Phase 1 Android Payment Scope & Razorpay Audit Report

**Date:** 2026-11-22  
**Blocker Covered:** `BLK-02` (LIVE Razorpay Checkout Scope Gap on Android 2.5.0)  
**Target Android Application ID:** `com.roamingiq.app.next` (`versionName="2.5.0"`, `versionCode=4`)  
**Backend Payment Endpoints Status:** Hardened & Verified (`payments.py` — P0-1 through P1-7 complete)  
**Live Payment Changes Made:** **NONE** (Audit & Implementation Plans only; awaiting explicit owner product-scope sign-off)

---

## 1. Blocker Status Summary

| Capability Audited | Android Razorpay Status | Android Direct UPI Status | Blocks Release? |
|---|---|---|---|
| Razorpay Checkout SDK (`com.razorpay:checkout`) | `FAIL` (Absent) | N/A | **YES** (if LIVE Razorpay required in 2.5.0) |
| `POST /api/v1/payments/create-order` wired | `FAIL` (Not wired) | N/A (`POST /api/v1/payments/direct-upi/initiate` wired) | **YES** (under Option A) |
| `POST /api/v1/payments/verify` wired | `FAIL` (Not wired) | N/A (`POST .../utr` + `GET .../status` wired) | **YES** (under Option A) |
| Payment result callbacks implemented | `FAIL` (Absent) | `PASS` (`DirectUpiPaymentDialog.kt` 2-step flow) | **YES** (under Option A) |
| Duplicate submissions prevented | `FAIL` (N/A on client; backend protected) | `PASS` (`isSubmitting` / `isCheckingStatus` / `isProcessing` guards + backend unique constraints) | No (Direct UPI) / **YES** (Option A) |
| Booking state refreshed after payment | `FAIL` (N/A on client) | `PASS` (`_bookingsFlow` + `_directUpiTransactionsFlow` updated; `ITINERARY` unlock granted on `VERIFIED`) | No (Direct UPI) / **YES** (Option A) |
| Failed & cancelled payment flows handled | `FAIL` (N/A on client) | `PASS` (`REJECTED` badge, error banner, safe dismiss, `DEMO` block) | No (Direct UPI) / **YES** (Option A) |
| **OVERALL (`BLK-02`)** | **`FAIL` / `BLOCKED` (Owner Scope Sign-Off Required)** | **`PASS` (Implemented)** | **YES** |

---

## 2. Direct Source-Code Evidence

### 2.1 Razorpay Client Audit (Android)
1. **SDK Dependency Absent:** `gradle/libs.versions.toml` and `app/build.gradle.kts:298-356` contain **zero** references to `com.razorpay:checkout`.
2. **BuildConfig & Repository Hardcoded Empty:**
   - `app/build.gradle.kts:86`: `buildConfigField("String", "RAZORPAY_KEY_ID", "\"\"")`
   - `app/src/main/java/com/example/data/RoamingRepository.kt:1633`: `const val RAZORPAY_KEY_ID = ""`
   - `app/src/test/java/com/example/EnvironmentSeparationAndPreviewParityTest.kt:327`: `assertTrue(BuildConfig.RAZORPAY_KEY_ID.isEmpty())` (existing test asserts empty client key).
   - `RoamingRepository.kt:1637-1652`: `verifyPaymentGateway()` explicitly returns `UNVERIFIED_REQUIRES_SERVER_CONFIRMATION` with message: *"Client-side instant confirmation is disabled ($mode). Use Direct UPI (wanve.akash.63-2@okhdfcbank) + Admin/server verification."*
3. **Retrofit Endpoints Absent:** `app/src/main/java/com/example/data/BackendClient.kt` declares **0** methods for `api/v1/payments/create-order`, `api/v1/payments/verify`, or `api/v1/payments/credentials-status`.
4. **Callbacks Absent:** `MainActivity.kt` does not implement `com.razorpay.PaymentResultWithDataListener`.
5. **Backend Readiness Confirmed (Standby/Ready):**
   - `backend/app/api/endpoints/payments.py:555-700` (`POST /api/v1/payments/create-order`) creates & persists a booking-bound order in `payment_orders` using server-derived `amount_paid_inr`, returning `{ status, mode, order_id, amount_inr, amount_paise, currency, key_id, booking_id }`. Note: the server returns the public `key_id` dynamically in `create-order`, so no Razorpay secret is ever placed in the APK.
   - `backend/app/api/endpoints/payments.py:703+` (`POST /api/v1/payments/verify`) verifies HMAC-SHA256 signature, persisted order binding, payment-ID anti-replay, server-side Razorpay capture status/amount/currency fetch, and atomic DB settlement (`bookings`, `invoices`, `financial_ledger`, `membership_entitlements`).
   - `POST /api/v1/payments/webhook/razorpay` processes `payment.captured`, `order.paid`, and `refund.processed` via the durable `RECEIVED -> PROCESSING -> PROCESSED | FAILED` state machine.

### 2.2 Direct UPI Client Audit (Android)
- **Active Call Sites:**
  - `DirectUpiPaymentDialog.kt` invoked from `BookingsScreen.kt:367`, `StayDetailsScreen.kt:994`, `BusDetailsScreen.kt:637`, `PlannedItineraryScreen.kt:746`, `SupportChatDialog.kt:355`.
  - `MembershipPlansScreen.kt:337` calls `RoamingRepository.initiateDirectUpiWithBackend(...)`.
- **Retrofit & Repository Wiring:**
  - `BackendClient.kt:1888-1923` wires all 6 Direct UPI endpoints (`initiate`, `list`, `status`, `utr`, `reconcile`, `admin-verify`).
  - `RoamingRepository.kt:3617-3781` handles initiation (`AWAITING_UPI_VERIFICATION`), regex-validated 10–24 char UTR submission, live server status polling, and flow updates (`_bookingsFlow`, `_directUpiTransactionsFlow`, `itineraryAccessEntitlements`).
- **Duplicate Submission & Failure Handling:**
  - `DirectUpiPaymentDialog.kt`: `isSubmitting` disables initiate/UTR/open-UPI/cancel buttons (`lines 220, 289, 313, 355, 415, 450`); `isCheckingStatus` disables concurrent polling (`line 355`); `REJECTED` status badge (`line 79`) and red error banner (`lines 382-391`) display backend rejections; `DEMO` mode blocks all real UPI calls (`lines 44, 101-121, 398-401`).
  - `MembershipPlansScreen.kt:327,370`: `isProcessing` prevents double-tap initiation.
- **Note on Existing Non-Blocking UX Gap (`GAP-01`):** `BookingDetailsScreen.kt` and `AdminPortalScreen.kt` do not yet wire `requestRefundWithBackend` / `processRefundWithBackend` for `PAID` bookings; under either option, consider wiring those UI buttons before/immediately after launch.

---

## 3. Two Implementation Plans (Awaiting Explicit Owner Sign-Off)

> **Product Scope Decision Required:** Do **NOT** proceed silently with either option. The owner must explicitly select **Option A** or **Option B** before implementation begins.

---

### Option A — Full Android Razorpay Checkout in RoamingIQ 2.5.0

**Goal:** Enable end-to-end LIVE Razorpay payments (UPI, Cards, NetBanking) directly inside the Android app alongside Direct UPI, backed by the already-hardened FastAPI payment verification & webhook pipeline.

#### Implementation Steps
1. **Dependencies & Manifest:**
   - Add `razorpayCheckout = "1.6.40"` (or latest verified stable Maven Central release) to `gradle/libs.versions.toml` and `implementation(libs.razorpay.checkout)` in `app/build.gradle.kts`.
   - Keep `RAZORPAY_KEY_SECRET` and `RAZORPAY_WEBHOOK_SECRET` **strictly server-side only** (Cloud Run Secret Manager). Fetch public `key_id` dynamically from `POST /api/v1/payments/create-order` (never hardcode keys in Kotlin or `BuildConfig`, preserving `EnvironmentSeparationAndPreviewParityTest:327`).
   - Add Razorpay ProGuard keep rules in `app/proguard-rules.pro` for future R8 readiness.
2. **API Contract (`BackendClient.kt` + `RoamingRepository.kt`):**
   - Add DTOs and Retrofit methods matching `payments.py` 1:1:
     - `GET api/v1/payments/credentials-status` -> `BackendRazorpayStatusResponse`
     - `POST api/v1/payments/create-order` (`{ booking_id, currency: "INR" }`) -> `BackendCreateOrderResponse` (`order_id`, `amount_inr`, `amount_paise`, `currency`, `key_id`, `mode`, `booking_id`)
     - `POST api/v1/payments/verify` (`{ booking_id, razorpay_order_id, razorpay_payment_id, razorpay_signature }`) -> `BackendVerifyPaymentResponse` (`status`, `booking_status`, `invoice`, `ledger_entry`, `membership_entitlement`)
   - Add repository methods `createRazorpayOrderWithBackend(bookingId)` and `verifyRazorpayPaymentWithBackend(...)` with `DEMO` fail-closed guard, in-flight mutex/dedupe map per `bookingId` (preventing double order creation or double verify calls), and authoritative booking/entitlement refresh (`fetchBookingsFromBackend()` + `fetchMyMembershipsFromBackend()`).
3. **Activity Callback Bridge (`MainActivity.kt`):**
   - Implement `PaymentResultWithDataListener` on `MainActivity` (forwarding `onPaymentSuccess(paymentId, paymentData)` and `onPaymentError(code, response, paymentData)` into a single-consumer `SharedFlow` / state holder).
   - Call `Checkout.preload(applicationContext)` safely inside try/catch.
   - Maintain an active pending-checkout session token (`bookingId`, `orderId`) across Activity lifecycle so callbacks always match the exact initiated booking.
4. **Checkout UI (`PaymentMethodSheet` / Checkout Dialogs):**
   - Offer **Pay Instantly (Razorpay — UPI / Cards / NetBanking)** when `credentials-status` reports `merchant_configured == true`, plus **Direct UPI (Bank Transfer + UTR)**.
   - Disable Pay button while order creation, Razorpay Checkout sheet, or backend `/verify` call is in progress (zero duplicate submissions).
   - Handle all terminal & transient states explicitly:
     - **Success (`onPaymentSuccess`)**: Call `POST /api/v1/payments/verify`; only mark UI `PAID` after server returns `200`; if network drops mid-verify, poll booking status (`GET /api/v1/bookings`) because webhook `payment.captured` / `order.paid` settles authoritatively.
     - **User Cancelled (`Checkout.PAYMENT_CANCELED`)**: Keep booking payable, clear loading state, display non-alarming retry banner.
     - **Gateway Failure (`Checkout.NETWORK_ERROR` / `Checkout.TLS_ERROR` / other)**: Surface actionable message, allow retry with fresh order or fallback to Direct UPI.
     - **Backend Rejection (`409` / `403` / `503`)**: Refresh booking state immediately and show server diagnostic.
5. **Testing & Verification (Offline + Staging Sandbox):**
   - Add Android unit/Robolectric tests covering: `create-order` -> `verify` happy path, duplicate-tap prevention, `onPaymentError` cancellation/failure handling, network drop + booking refresh recovery, and `DEMO` fail-closed blocking.
   - Re-verify Retrofit-to-FastAPI route compatibility (`149/149` routes).
   - Run full Staging sandbox test using Razorpay Test Keys (`rzp_test_...`) before switching Cloud Run to LIVE keys (`rzp_live_...`).

**Trade-Offs:**
- **Pros:** Instant automated payment confirmation (UPI/Card/NetBanking), matches the originally stated LIVE Razorpay production goal, eliminates manual UTR waiting for customers.
- **Cons:** Adds 1–2 implementation/verification cycles plus Razorpay Test-mode & Live-mode end-to-end physical device QA before Play Store upload.

---

### Option B — Direct UPI-Only Release for Version 2.5.0 (Razorpay Backend on Standby)

**Goal:** Ship RoamingIQ 2.5.0 exclusively with the already-implemented & verified **Direct UPI + Authoritative Bank Reconciliation** checkout on Android, keeping the hardened FastAPI Razorpay backend in standby for version `2.5.1` / `2.6.0`.

#### Implementation Steps
1. **Explicit Scope Sign-Off & Config Alignment:**
   - Owner formally approves Direct UPI-only checkout for Android `2.5.0`.
   - Cloud Run may keep `RAZORPAY_KEY_ID` / `RAZORPAY_KEY_SECRET` / `RAZORPAY_WEBHOOK_SECRET` either unset (so `/payments/create-order` and `/payments/verify` fail closed with HTTP `503` in `ENVIRONMENT=production` — already enforced at `payments.py:606,739`) or configured strictly for backend-only standby/admin operations with webhook signature verification active.
2. **Android UI & Copy Verification (Minimal/Zero Code Change):**
   - Verify no customer-facing screen promises instant Card/NetBanking/Razorpay checkout in `2.5.0`.
   - Ensure `DirectUpiPaymentDialog` displays clear turnaround expectations for `AWAITING_UPI_VERIFICATION` and ensure `BookingsScreen` refreshes bookings from backend upon dialog completion (`fetchBookingsFromBackend()`).
3. **Operational Readiness for Direct UPI:**
   - Verify `DIRECT_UPI_VPA` (`wanve.akash.63-2@okhdfcbank`), `DIRECT_UPI_PAYEE_NAME`, and `BANK_RECONCILIATION_SECRET` are configured in Cloud Run Secret Manager.
   - Confirm Admin staff workflow in `AdminPortalScreen` (`fetchDirectUpiQueueFromBackend` + `adminVerifyDirectUpiWithBackend`) and/or bank HMAC webhook (`POST /api/v1/payments/direct-upi/reconcile`) is operationally staffed.
4. **Defer Razorpay Checkout to `2.5.1`:**
   - Track Option A as the first post-launch feature milestone (`2.5.1`).

**Trade-Offs:**
- **Pros:** Fastest path to Play Store release; zero new payment SDK risk in `2.5.0`; Direct UPI client + server reconciliation is already implemented and tested.
- **Cons:** Customers cannot pay by Card/NetBanking or get instant automated settlement without bank HMAC webhook or Admin reconciliation; requires explicit product scope revision away from "LIVE Razorpay in 2.5.0".

---

## 4. Exact Remaining Owner Action

1. **Owner Product-Scope Decision (Required):** Reply explicitly choosing **Option A (Full Android Razorpay Checkout in 2.5.0)** or **Option B (Direct UPI-only 2.5.0 with Razorpay backend on standby)**.
2. **If Option A is selected:** Authorize implementation of the Android Razorpay Checkout SDK + Retrofit wiring + unit tests in the workspace, followed by Razorpay Test-mode QA before activating LIVE keys on Cloud Run.
3. **If Option B is selected:** Confirm that 2.5.0 release documentation and customer copy reflect Direct UPI-only checkout, and verify `BANK_RECONCILIATION_SECRET` + Direct UPI Admin reconciliation operations before launch.

---

## 5. Release Gate Impact

- **Blocks Release:** **YES** (`P0` blocker `BLK-02`) until either Option A is implemented & verified OR the owner explicitly signs off on Option B scope reduction.
