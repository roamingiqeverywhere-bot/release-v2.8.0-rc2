# Paytm Configuration Guide

## 1. Merchant Credentials & Environment Variables
Paytm Business integration requires:
- `PAYTM_MERCHANT_ID`: Configured in Firebase Secret Manager / environment variables.
- `PAYTM_MERCHANT_KEY`: Configured in Firebase Secret Manager / environment variables.

If `PAYTM_MERCHANT_KEY` is missing or incomplete, live payment initiation remains disabled with the notification:
*"Paytm merchant credentials incomplete. Add the approved Merchant Key to Firebase Secret Manager."*

## 2. Safety Lock Configuration
Default initial configuration:
- `paymentsEnabled = false`
- `livePaymentsEnabled = false`
- `paymentEnvironment = "sandbox"`
- `allowRealTransactions = false`
