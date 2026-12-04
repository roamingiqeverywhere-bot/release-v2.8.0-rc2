# Admin-Controlled Merchant UPI Configuration Migration Safety

## 1. Non-Destructive DDL & Schema Parity
- **Additive Schema Evolution**: All database updates to `paymentSettings`, `paymentAttempts`, and `paymentAuditLogs` are strictly additive and non-destructive.
- **Backward Compatibility**: Existing bookings, orders, user profiles, eSIM inventory, and historical payment records remain fully intact and unaffected.
- **Default Safety State**: Live payments remain disabled (`livePaymentsEnabled = false`) upon migration deployment.
