# Payment Rollback Guide

## 1. Rollback Procedure
If any issue occurs with the Paytm integration:
1. Set `paymentsEnabled = false` and `livePaymentsEnabled = false` via Admin Dashboard or environment config.
2. The application gracefully falls back to existing Google Pay Direct UPI / offline verification workflows without disrupting package browsing, booking history, or eSIM fulfilment.
