# RoamingIQ 2.0 — Cloud Infrastructure Architecture & Runbook

## 1. System Architecture Audit: Current Status & Cloud Independence

An end-to-end architectural audit was conducted across the Android mobile application, backend services, databases, signing keys, and hosting infrastructure:

```
+---------------------------------------------------------------------------------------------------+
|                                 ROAMINGIQ CLOUD ARCHITECTURE                                      |
+---------------------------------------------------------------------------------------------------+
|                                                                                                   |
|  [ ANDROID CLIENT (v2.3.0) ]                                                                      |
|    |                                                                                              |
|    +---> Google Firebase Auth (Cloud Managed) -------------------> Active 24/7                    |
|    |                                                                                              |
|    +---> Google Cloud Firestore (Cloud NoSQL) -------------------> Active 24/7                    |
|    |       * users/{userId} (Customer Profiles)                                                   |
|    |       * bookings/{bookingId} (Bus & Stay Bookings)                                           |
|    |       * custom_requests/{id} (Custom Trip Requests)                                          |
|    |       * operators/{operatorId} (Operator Management)                                         |
|    |       * settings/branding (CMS Live Branding & Themes)                                       |
|    |       * settings/branding_draft (CMS Draft Persistence)                                      |
|    |       * settings/home_content (Homepage Dynamic Content)                                     |
|    |                                                                                              |
|    +---> Google Cloud Storage (Firebase Storage) ----------------> Pending Bucket Activation      |
|    |       * cms/branding/ (Logo & Theme Assets)                   (Console: Storage -> Get Start)|
|    |                                                                                              |
|    +---> Google Maps Android SDK (Google Cloud API) --------------> Active 24/7                    |
|    |                                                                                              |
|    +---> In-App Travel Intelligence Engine -----------------------> Native Kotlin (Zero PC Dep)   |
|            (AiTravelPlannerEngine.kt - Intent, Budget, Inventory)                                 |
|                                                                                                   |
|  [ BACKEND / RESEARCH ENGINE (backend/) ]                                                          |
|    * FastAPI + Uvicorn + SQLite FTS5                                                              |
|    * Current Status: Fully containerized (Dockerfile ready).                                      |
|    * Production Target: Google Cloud Run (asia-south1 / asia-east1)                               |
|                                                                                                   |
|  [ BUILD & RELEASE PIPELINE ]                                                                     |
|    * Environment: Google AI Studio Cloud Container (Linux x86_64)                                 |
|    * Signing Identity: F7D967CA... (Decoded from my-upload-key.jks.base64 automatically)          |
|    * Encrypted Backup: my-upload-key.jks.enc (AES-256-CBC PBKDF2)                                 |
|    * PC Dependency: NONE (Builds run 100% in cloud)                                               |
|                                                                                                   |
+---------------------------------------------------------------------------------------------------+
```

---

## 2. Service Verification Matrix

| Component | Current Host | Depends on Your PC? | Verified Status | Action Required |
|---|---|---|---|---|
| **Android App Compilation** | Google AI Studio Cloud Build | **NO** | ✅ **VERIFIED** | Runs in cloud container via `gradle :app:assembleRelease`. |
| **Android Signing Key** | Cloud Workspace Repository | **NO** | ✅ **VERIFIED** | Restored automatically from `my-upload-key.jks.base64`. Encrypted backup in `my-upload-key.jks.enc`. |
| **User Authentication** | Firebase Authentication | **NO** | ✅ **VERIFIED** | Google Sign-In & Email Auth run on Google Cloud 24/7. |
| **Customer Data & Profiles** | Cloud Firestore (`users`) | **NO** | ✅ **VERIFIED** | Cloud NoSQL database runs on Google Cloud 24/7. |
| **Bookings & Itineraries** | Cloud Firestore (`bookings`) | **NO** | ✅ **VERIFIED** | Authoritative bookings sync directly to Firestore. |
| **Custom Trip Requests** | Cloud Firestore (`custom_requests`) | **NO** | ✅ **VERIFIED** | Direct Firestore sync from Android app. |
| **CMS Branding & Drafts** | Cloud Firestore (`settings`) | **NO** | ✅ **VERIFIED** | Synced to Firestore & cached locally. |
| **CMS Image Asset Uploads** | Firebase Storage | **NO** | ⚠️ **ACTION NEEDED** | Bucket `gen-lang-client-0216358619.firebasestorage.app` needs one-time activation in Firebase Console. |
| **Travel AI & Plan Engine** | In-App (`AiTravelPlannerEngine`) | **NO** | ✅ **VERIFIED** | Native on-device Kotlin engine; runs offline or online without a server. |
| **FastAPI Research Backend** | Containerized (`backend/`) | ⚠️ **STANDBY** | ⚠️ **ACTION NEEDED** | Code and Dockerfile are in the workspace; deploy to **Google Cloud Run** for 24/7 cloud execution. |
| **Local Windows Paths / ADB** | Cleaned | **NO** | ✅ **VERIFIED** | Zero Windows paths (`C:\`), `.exe`, or `.ps1` files in codebase. |

---

## 3. Fast-Track Cloud Run Deployment for the FastAPI Backend

To run the Python backend 24/7 on Google Cloud Run without needing your PC:

### Step 1: Deploy with a Single Google Cloud CLI Command
From the Google Cloud SDK or Cloud Shell:
```bash
gcloud run deploy roamingiq-backend \
    --source backend \
    --region asia-south1 \
    --platform managed \
    --allow-unauthenticated \
    --set-env-vars ENVIRONMENT=production,PORT=8080 \
    --project gen-lang-client-0216358619
```

### Step 2: Update Android Endpoint
Once deployed, Cloud Run provides a secure HTTPS URL:
`https://roamingiq-backend-xxxxxx-as.a.run.app`

In `app/src/main/java/com/example/data/BackendClient.kt`:
Update `baseUrl`:
```kotlin
fun getApi(baseUrl: String = "https://roamingiq-backend-xxxxxx-as.a.run.app"): RoamingAuthoritativeApi
```

---

## 4. Signing Key Backup & Recovery Runbook

### Key Metadata
* **Keystore File**: `my-upload-key.jks`
* **Alias**: `roamingiq_prod`
* **Credentials**: Stored securely in AI Studio Secrets panel / environment variables (`RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`).
* **SHA-256 Fingerprint**: `F7:D9:67:CA:2B:1F:3B:91:FD:9F:88:96:52:C2:53:2F:45:96:4C:FC:0B:D1:99:6D:CF:D8:10:97:C3:6E:37:47`

### Automated Cloud Recovery
1. When building in AI Studio, Gradle reads signing credentials from environment variables (`RELEASE_STORE_PASSWORD`, `RELEASE_KEY_PASSWORD`) or local secure `key.properties`.
2. The keystore `my-upload-key.jks` is preserved on disk in the build container.
3. If missing, Gradle fails with a fatal error instead of generating a new key.

### Secure Offline Decryption Procedure
To recover the `.jks` file from the AES-256 encrypted backup using your backup decryption key:
```bash
openssl enc -d -aes-256-cbc -pbkdf2 \
    -in my-upload-key.jks.enc \
    -out my-upload-key.jks \
    -pass file:<path-to-decryption-key>
```
