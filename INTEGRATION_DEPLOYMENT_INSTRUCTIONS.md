# Integration Deployment Instructions

## 1. Deployment Steps
1. **Firestore Initialization**: Ensure `paymentSettings/directUPI` is seeded with `roamingiq@dbs`, `AKASH NANDKUMAR WANVE`, DBS Bank.
2. **Backend Deployment**: Deploy FastAPI backend to Google Cloud Run (`asia-south1`, `roamingiq-backend`).
3. **Android App Release**: Compile and sign the updated Android APK and publish to `apk_downloads/`.
4. **Safety Verification**: Confirm all live collection and automated approval flags remain disabled until explicit owner sign-off.
