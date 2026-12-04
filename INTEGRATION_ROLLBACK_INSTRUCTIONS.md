# Integration Rollback Instructions

## 1. Rollback Procedure
If any issue arises during or after deployment:
1. Access Admin Dashboard → Payment Management → UPI Settings.
2. Toggle `enabled = false`, `livePaymentsEnabled = false`, `maintenanceMode = true`, and `observerEnabled = false`.
3. Existing user accounts, bookings, order history, and eSIM inventory remain fully intact and operational without data loss.
