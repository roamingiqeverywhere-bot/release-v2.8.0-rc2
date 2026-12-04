# Direct UPI Rollback Guide

## 1. Rollback & Emergency Disable Procedure
If any issue occurs with the Direct UPI implementation:
1. Navigate to Admin Dashboard → Payment Management → Direct UPI Settings.
2. Toggle `enabled = false`, `livePaymentsEnabled = false`, and `maintenanceMode = true`.
3. Existing order history, customer profiles, and eSIM inventory remain fully intact and operational.
