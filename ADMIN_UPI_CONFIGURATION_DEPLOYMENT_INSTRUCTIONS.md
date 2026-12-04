# Admin-Controlled Merchant UPI Configuration Deployment Instructions

## 1. Deployment Steps
1. **Initialize Default Settings**: Seed `paymentSettings/directUPI` with initial configuration:
   - `merchantUPIId`: `roamingiq@dbs`
   - `merchantName`: `AKASH NANDKUMAR WANVE`
   - `bank`: `DBS Bank`
   - `enabled`: `true`
   - `livePaymentsEnabled`: `false`
2. **Deploy Backend**: Deploy FastAPI backend to Google Cloud Run (`asia-south1`).
3. **Admin Portal**: Access Admin Dashboard → Payment Management → UPI Settings to manage merchant UPI configuration and audit logs.
