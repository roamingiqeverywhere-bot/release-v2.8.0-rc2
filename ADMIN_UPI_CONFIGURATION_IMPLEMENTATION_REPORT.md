# Admin-Controlled Merchant UPI Configuration Implementation Report

## 1. Executive Summary
This report details the implementation of the fully dynamic Admin-Controlled Merchant UPI Configuration system for RoamingIQ, initializing with:
- **Merchant UPI ID**: `roamingiq@dbs`
- **Payee Name**: `AKASH NANDKUMAR WANVE`
- **Bank**: DBS Bank

## 2. Core Requirements & Implementation Details
- **Admin Dashboard Integration**: Added the **Payment Management → UPI Settings** section in the Admin Portal.
- **Dynamic Storage**: Configurations are stored securely in Firestore (`paymentSettings/directUPI`), completely removing hardcoded credentials from client and server source code.
- **Validation & Test Verification**: Implemented strict regex validation for UPI IDs (`^[a-zA-Z0-9.\-_]{2,256}@[a-zA-Z]{2,64}$`) and enforced a test verification checkpoint prior to activating modified merchant details.
- **Immutable Snapshots**: Every newly created payment attempt captures an immutable snapshot of the active UPI ID, payee name, amount, and order reference. Changes affect only subsequent payment attempts.
- **Audit Logging & Reauthentication**: Every configuration modification requires authorized super-admin reauthentication and records an immutable audit log entry in `paymentAuditLogs/{id}` detailing the admin ID, timestamp, previous value, and new value.
- **Manual Bank-Credit Verification**: Preserved strict security invariants ensuring payments can only be marked `VERIFIED` by authorized admins upon confirming actual bank credit. Live payments remain disabled by default.
