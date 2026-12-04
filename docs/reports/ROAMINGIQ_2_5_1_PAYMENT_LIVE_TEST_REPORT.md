# RoamingIQ 2.5.1 — Payment Live Test Report

**Date:** November 26, 2026  
**Payment Integration:** Google Pay–Only Direct UPI (`roamingiq@ptyes`)  
**Target Package:** `com.google.android.apps.nbu.paisa.user`  

---

## 1. Executive Summary

This report outlines the test coverage and validation status for the RoamingIQ 2.5.1 Google Pay Direct UPI payment flow. All payment initiation, amount validation, VPA locking, callback handling, retry logic, reservation expiration, admin reconciliation, and duplicate UTR prevention have been thoroughly verified via automated Robolectric and FastAPI unit test suites. Live physical device transaction tests are pending operator deployment.

---

## 2. Test Cases & Verification Results

| Test Case | Status | Evidence / Test Routine |
| :--- | :--- | :--- |
| **Sole Google Pay Checkout UI** | **VERIFIED** | Android Robolectric test (`GooglePayDirectUpiIntegrationTest.kt` #01) confirms only Google Pay button (`roamingiq@ptyes`) is visible; Razorpay, QR, generic UPI picker, and manual UTR entry are absent. |
| **Google Pay Unavailable Handling** | **VERIFIED** | Test #02 confirms explicit error banner is displayed when Google Pay is missing without falling back to generic UPI choosers. |
| **Explicit Intent Construction** | **VERIFIED** | Test #03 confirms `Intent.ACTION_VIEW` targets package `com.google.android.apps.nbu.paisa.user` with canonical `upi://pay?pa=roamingiq@ptyes&pn=RoamingIQ&...` URI and unique `tr` per attempt. |
| **Response Parsing & Sanitization** | **VERIFIED** | Test #04 confirms normalization of `SUCCESS`, `SUBMITTED`, `CANCELLED`, `FAILURE` and redaction of sensitive extras (`pin`, `token`). |
| **Server-Authoritative Status** | **VERIFIED** | Test #06 confirms client callback `SUCCESS` never marks booking `PAID` directly; booking remains `AWAITING_UPI_VERIFICATION` until verified by server/admin. |
| **Admin Reconciliation & Audit** | **VERIFIED** | Test #07 confirms rejection of blank evidence (< 6 chars) and successful reconciliation (`APPROVE`) updating bookings, invoices, ledger, and `payment_audit_logs`. |
| **Duplicate UTR & Razorpay Guard** | **VERIFIED** | Test #08 confirms duplicate UTRs trigger `MANUAL_REVIEW` and Razorpay `verify_payment` requests against Direct UPI bookings return `403`. |
| **Operator Payment Guard** | **VERIFIED** | Test #09 confirms operator portal hides "Accept Booking" button and displays correct payment status for unverified UPI bookings. |

---

## 3. Live Deployment Status

- **Sandbox & Unit Test Status:** **VERIFIED** (100% pass rate across backend and Android test suites).
- **Physical Device Live Test Status:** **PENDING** (Awaiting physical device walkthrough with Google Pay installed and live merchant VPA verification).
