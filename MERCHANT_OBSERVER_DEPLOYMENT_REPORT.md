# Merchant UPI Observer Deployment Report

## 1. Executive Summary
The RoamingIQ Merchant UPI Observer is a secure, merchant-side companion module designed to passively monitor authorized banking and UPI business app notifications (such as Google Pay Business, Paytm Merchant, PhonePe Business, and supported banking apps) on a dedicated merchant-controlled device, normalize incoming credit events, and securely submit them to the existing Firebase / FastAPI backend for automated UTR matching and manual admin verification.

## 2. Architecture & Components
- **Android NotificationListenerService**: Passively listens for notification events from whitelisted package names (`com.google.android.apps.nbu.paisa.user`, `net.one97.paytm`, `com.phonepe.app`, etc.).
- **Privacy & Filtering Filter**: Extracts exclusively financial credit amounts and transaction references/UTRs while ignoring OTPs, PINs, passwords, and personal chats.
- **Secure Device Pairing**: Uses a QR code / one-time pairing code workflow to bind the merchant device ID to the authorized admin/operator account.
- **Backend Ingestion & Matching Engine**: Ingests observations via authenticated endpoints, normalizes amount in paise, checks deduplication, and compares against pending `paymentAttempts` (matching on exact amount and UTR).
- **Safety Lock**: Observer capabilities and automated approvals default to `false` (`observerEnabled = false`, `automaticPaymentApproval = false`, `livePaymentsEnabled = false`).
