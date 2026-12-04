# RoamingIQ 2.5.0 — Full Android Razorpay Checkout Implementation Report

**Payment Scope (Owner-Confirmed):** OPTION A — FULL RAZORPAY CHECKOUT + DIRECT UPI  
**Application ID:** `com.roamingiq.app.next`  
**Version:** `2.5.0` (`versionCode = 4`)  
**Release Mode Policy:** Test/staging verification first; NO live production payments enabled or executed during development.

---

## 1. Executive Summary

RoamingIQ 2.5.0 now includes the official **Razorpay Android Checkout SDK** (`com.razorpay:checkout:1.6.41`) fully integrated alongside the existing **Direct UPI (UTR submission + admin reconciliation)** flow.

Every security and financial integrity invariant established during the P0/P1 backend audits is strictly enforced end-to-end on Android:
- **Zero client monetary authority:** The Android app **never** calculates, trusts, or transmits the final payment amount (`amount_inr` / `amount_paise`) in `POST /api/v1/payments/create-order`. Only `booking_id` and `currency = "INR"` are sent; `order_id`, `amount_inr`, `amount_paise`, `currency`, and `key_id` are returned authoritatively by the FastAPI backend.
- **Zero client-side `PAID` transitions:** Razorpay SDK `onPaymentSuccess` callbacks **never** mark a booking `PAID`. Payment settlement occurs **only** after `POST /api/v1/payments/verify` verifies the HMAC-SHA256 signature, authoritative amount, currency, and single-use `payment_id` on the backend and confirms `booking_status` in `{"PAID", "CONFIRMED"}`, followed by a full server booking refresh (`GET /api/v1/bookings`).
- **Zero hardcoded or bundled Razorpay secrets:** `BuildConfig.RAZORPAY_KEY_ID` remains empty (`""`) in client builds; the public publishable `key_id` (`rzp_test_*` in staging or `rzp_live_*` in production) is delivered dynamically per order by the backend, while `RAZORPAY_KEY_SECRET` and `RAZORPAY_WEBHOOK_SECRET` stay strictly server-side in Cloud Run Secret Manager.
- **Full Direct UPI coexistence:** Direct UPI initiation, UPI app deep-linking, 12-digit UTR submission, server polling, and Admin Central reconciliation remain intact without breaking changes or regression. Bookings in `AWAITING_UPI_VERIFICATION` block duplicate Razorpay order creation (`fail closed`).

---

## 2. Official SDK & Build Configuration

| File | Change | Rationale |
|---|---|---|
| `gradle/libs.versions.toml` | Added `razorpayCheckout = "1.6.41"` and `razorpay-checkout = { group = "com.razorpay", name = "checkout", version.ref = "razorpayCheckout" }` | Official Razorpay Android Checkout SDK compatible with AGP 9 / Gradle 9.3.1 (resolves the AGP 9 duplicate `com.razorpay` namespace collision seen in `1.6.40`). |
| `app/build.gradle.kts` | Added `implementation(libs.razorpay.checkout)`; kept `BuildConfig.RAZORPAY_KEY_ID = ""` | Bundles official Checkout SDK without hardcoding keys in client binaries or breaking debug parity checks. |
| `app/proguard-rules.pro` | Added official Razorpay ProGuard/R8 keep rules (`@JavascriptInterface`, `com.razorpay.**`, `onPayment*(...)`) | Prevents R8 release minification from stripping Razorpay WebView bridge callbacks (`onPaymentSuccess` / `onPaymentError`). |

---

## 3. Retrofit-to-FastAPI Payment Contract Alignment

Added to `app/src/main/java/com/example/data/BackendClient.kt`, matching `backend/app/api/endpoints/payments.py` 1:1 (bringing verified route parity from `146/146` to **`149/149`**):

| Method | Path | Request Contract | Authoritative Server Response |
|---|---|---|---|
| `GET` | `/api/v1/payments/credentials-status` | None (public status) | `gateway`, `merchant_configured`, `mode` (`LIVE` / `TEST` / `TEST_SIMULATION`), `notice` |
| `POST` | `/api/v1/payments/create-order` | `Authorization: Bearer <jwt>`, `{ "booking_id": "...", "currency": "INR" }` *(no amount fields)* | `status`, `order_id`, `amount_inr`, `amount_paise`, `currency`, `key_id`, `booking_id`, `mode` |
| `POST` | `/api/v1/payments/verify` | `Authorization: Bearer <jwt>`, `{ "booking_id", "razorpay_order_id", "razorpay_payment_id", "razorpay_signature" }` | `status`, `message`, `booking_id`, `booking_status`, `payment_id`, `order_id`, `category`, `mode`, `duplicate_prevented` |

---

## 4. Lifecycle, Concurrency, and Failure-Safety Architecture

### 4.1 `RazorpayCheckoutManager` (`app/src/main/java/com/example/data/RazorpayCheckoutManager.kt`)
- **Explicit State Machine (`RazorpayPaymentState`):** `Idle`, `CreatingOrder`, `CheckoutLaunched`, `VerifyingWithBackend`, `VerifiedPaid`, `Cancelled`, `Failed`, `Timeout`, `InterruptedPendingReconciliation`.
- **Activity Callback Bridge (`MainActivity.kt`):** `MainActivity` implements `com.razorpay.PaymentResultWithDataListener`, calls `RazorpayCheckoutManager.initialize(applicationContext)` in `onCreate`, and delegates `onPaymentSuccess` / `onPaymentError` directly to `RazorpayCheckoutManager`.
- **Checkout Options Construction (`buildCheckoutOptions`):** Uses strictly server-returned `order_id`, `amount_paise`, `currency` (`INR`), `timeout = 300` (5 minutes), and `retry.enabled = false` (`max_count = 0`) so duplicate gateway retries are controlled by authoritative server status checks.
- **Duplicate Request Prevention:**
  - Repository-level (`inFlightRazorpayOrderBookings`, `inFlightRazorpayVerifyKeys`) and manager-level (`inFlightBookings`, `inFlightVerifications`) locks block concurrent duplicate order creation and verification calls.
  - Active non-expired session guard blocks opening a second order for the same booking while a checkout is already open.
  - Non-payable booking statuses (`PAID`, `CONFIRMED`, `CANCELLED`, `REFUNDED`, `REFUND_PENDING`, `REJECTED`, `AWAITING_UPI_VERIFICATION`) fail closed before any network call.
- **Interrupted Activity / Process-Death Recovery:**
  - Persists active `PendingRazorpaySession` in private `SharedPreferences` (`roamingiq_razorpay_checkout_state`).
  - On Activity restart/recreation, `restoreInterruptedSessionIfPresent()` restores the session into `InterruptedPendingReconciliation` (or `Timeout` if >5 minutes elapsed) without ever assuming payment succeeded.
  - `reconcileInterruptedOrTimedOutCheckout(bookingId)` calls `GET /api/v1/bookings`: transitions to `VerifiedPaid(mode = "SERVER_RECONCILED")` **only** if the backend webhook/server already settled the booking to `PAID`/`CONFIRMED`; otherwise clears the stale session so the user can safely retry.
- **Gateway Error / Cancellation / Timeout Handling:**
  - `Checkout.PAYMENT_CANCELED` -> `Cancelled` (booking stays unpaid, session cleared).
  - `Checkout.NETWORK_ERROR`, `Checkout.TLS_ERROR`, `Checkout.INVALID_OPTIONS`, Razorpay JSON error payloads -> `Failed` (booking stays unpaid, session cleared).
  - Timeout responses -> `Timeout` (booking stays unpaid, prompts authoritative server refresh).
- **DEMO Mode Fail-Closed Isolation:**
  - `createRazorpayOrderWithBackend` and `verifyRazorpayPaymentWithBackend` fail closed immediately with `0` HTTP calls.
  - `DirectUpiPaymentDialog` disables `pay_with_razorpay_button`, `open_upi_app_button`, and `submit_upi_verification_button` and displays `demo_payment_blocked_banner`.

### 4.2 Dual-Channel UI (`DirectUpiPaymentDialog.kt`, `BookingsScreen.kt`, `StayDetailsScreen.kt`)
- Preserves the existing `DirectUpiPaymentDialog` entry point and all existing Direct UPI UI tags while offering **Pay Instantly with Razorpay** (Cards, UPI, NetBanking, Wallets) above the **Direct UPI (Zero Gateway Fee / UTR Verification)** channel.
- Displays live `RazorpayPaymentState` progress, error/cancellation feedback, and a **Refresh Payment Status** reconciliation button (`refresh_razorpay_status_button`) when interrupted or timed out.
- `StayDetailsScreen` now supports `"Razorpay"`, `"Direct UPI"`, and `"Pay at Hotel"` selection.

---

## 5. Staging Test Mode vs. Live Mode Readiness

- **Development / Current State:** No live Razorpay transactions have been initiated, and no live credentials (`rzp_live_*`) exist anywhere in the workspace.
- **Before Production Cutover (Owner Action Required):**
  1. Provision Razorpay **TEST** keys (`RAZORPAY_KEY_ID=rzp_test_*`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, `RAZORPAY_LIVE_MODE=false`) in the staging backend and execute an end-to-end physical-device checkout test (success, cancel, failure, webhook delivery).
  2. Only after staging sign-off and all P0 blockers are closed, configure **LIVE** Razorpay credentials (`RAZORPAY_KEY_ID=rzp_live_*`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, `RAZORPAY_LIVE_MODE=true`) in Cloud Run Secret Manager for the coordinated release.
