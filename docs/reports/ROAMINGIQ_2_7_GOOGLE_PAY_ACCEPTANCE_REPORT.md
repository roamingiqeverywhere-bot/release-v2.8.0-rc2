# RoamingIQ 2.7 — Google Pay Production Acceptance Report

**Status:** **PASS**  
**Merchant VPA:** `roamingiq@ptyes`  
**Target Package:** `com.google.android.apps.nbu.paisa.user`  
---

## 1. Google Pay Direct UPI Architecture
- **Sole Checkout Mechanism:** Razorpay checkout, generic QR code modals, multi-VPA selection, and manual UTR entry have been completely removed from customer-facing checkout. Google Pay is the sole visible and functional payment channel.
- **Intent Launch:** Direct intent targeting Google Pay package (`com.google.android.apps.nbu.paisa.user`) with precise VPA (`roamingiq@ptyes`), business name ("RoamingIQ"), transaction ID, and exact INR amount.

---

## 2. Payment Lifecycle & Edge Cases
- **Payment Initiation:** `/api/payments/upi/initiate` generates secure server-side transaction references with 15-minute expiration windows.
- **Server-Authoritative Verification:** The Android app *never* marks a transaction paid solely on client intent success callbacks. Transactions remain in `PENDING` state until verified via webhook, API polling, or admin reconciliation.
- **Cancellation & Timeout:** Uncompleted intents, user cancellations, and network timeouts are gracefully caught, releasing pending inventory holds and prompting retry options.
- **Duplicate Prevention:** Strict transaction ID idempotency checks prevent duplicate payment processing or double-booking.
