# RoamingIQ 2.5.2 — Google Pay Transaction Verification Report

**Date:** November 26, 2026  
**Payment Integration:** Google Pay–Only Direct UPI (`roamingiq@ptyes`, `com.google.android.apps.nbu.paisa.user`)  
**Status:** **PASS** (Verified via Automated Test Suites)

---

## 1. Executive Summary

RoamingIQ 2.5.2 implements a secure, server-authoritative Google Pay Direct UPI checkout workflow. Customer checkout displays Google Pay as the sole payment option without Razorpay checkout, QR codes, generic UPI pickers, or manual UTR entry. 

All payment initiation, VPA locking (`roamingiq@ptyes`), explicit Intent targeting (`com.google.android.apps.nbu.paisa.user`), response sanitization, duplicate prevention, and verified-admin reconciliation have been validated against 13 comprehensive backend unit tests and 9 Android Robolectric tests.

---

## 2. Verification Checklist

| Transaction Lifecycle Item | Status | Evidence / Test Routine |
| :--- | :--- | :--- |
| **Sole Google Pay Checkout UI** | **PASS** | Android Robolectric test (`GooglePayDirectUpiIntegrationTest.kt` #01) confirms only Google Pay button (`roamingiq@ptyes`) is present. |
| **Google Pay Unavailable Handling** | **PASS** | Test #02 confirms explicit error banner when Google Pay is absent. |
| **Explicit Intent & URI Parameters** | **PASS** | Test #03 confirms `Intent.ACTION_VIEW` targets `com.google.android.apps.nbu.paisa.user` with canonical `upi://pay?pa=roamingiq@ptyes&pn=RoamingIQ&...` URI and unique `tr`. |
| **Response Sanitization & Redaction** | **PASS** | Test #04 confirms normalization of `SUCCESS`/`SUBMITTED`/`CANCELLED`/`FAILURE` and redaction of sensitive query params (`pin`, `token`). |
| **Server-Authoritative Payment Status** | **PASS** | Test #06 confirms client callbacks never mark bookings `PAID`; booking remains `AWAITING_UPI_VERIFICATION` until server confirmation. |
| **Admin Reconciliation & Audit Trail** | **PASS** | Test #07 confirms rejection of blank evidence (< 6 chars) and successful reconciliation (`APPROVE`) updating bookings, invoices, ledger, and `payment_audit_logs`. |
| **Duplicate UTR & Razorpay Guard** | **PASS** | Test #08 confirms duplicate UTRs trigger `MANUAL_REVIEW` and Razorpay `verify_payment` against Direct UPI bookings return `403`. |
| **Operator Portal Payment Guard** | **PASS** | Test #09 confirms operator portal hides "Accept Booking" button and displays correct payment status for unverified UPI bookings. |
