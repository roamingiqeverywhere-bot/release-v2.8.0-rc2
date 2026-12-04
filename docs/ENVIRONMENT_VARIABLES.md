# RoamingIQ 2.5.0 — Environment Variables Reference

> **Security Rule:** Never commit real secrets, passwords, private keys, or API keys to source control. Manage production values in Cloud Run Secret Manager / environment configuration and Android build secrets via the AI Studio Secrets panel.

---

## 1. Backend Environment Variables (FastAPI / Cloud Run)

| Variable | Required | Default | Description |
|---|---|---|---|
| `DATABASE_URL` | Production | *(empty — falls back to SQLite locally)* | PostgreSQL connection URI (Neon PostgreSQL with `?sslmode=require`). When set, all API routes, migrations, and RAG queries run against PostgreSQL. |
| `DATABASE_PATH` | Local dev only | `data/roamingiq_production_1.0.0.db` | Local SQLite file path used only when `DATABASE_URL` is unset. |
| `ENVIRONMENT` | Yes | `development` | `development` or `production`. Production enforces strict JWT secret checks and disables insecure dev shortcuts. |
| `JWT_SECRET_KEY` | Production | Dev ephemeral fallback | Strong random secret (≥ 32 chars) used to sign and verify JWT access tokens. |
| `ROAMINGIQ_FRESH_START_CLEAN` | Optional | `0` (`false`) | Set to `1` on a fresh-start database so startup seeds **only** the 2 approved example destinations (*Sahyadri Valley Reserve*, *Malabar Backwater Trail*) and 3 master membership plans, leaving all other catalog tables empty for Admin CMS / Excel import. |
| `SEED_DEMO_DATA` | Optional | `0` (`false`) | Legacy dev flag; ignored when `ROAMINGIQ_FRESH_START_CLEAN=1` or `ENVIRONMENT=production`. |
| `GEMINI_API_KEY` | For live AI | *(empty)* | Google Gemini API key used by `ai_service.py` for RAG-grounded itinerary/assistant responses. |
| `GEMINI_MODEL` | Optional | `gemini-2.0-flash` | Gemini model ID for backend AI endpoints. |
| `CLOUDINARY_CLOUD_NAME` | For live media | *(empty)* | Cloudinary cloud name for Admin/Operator media uploads. |
| `CLOUDINARY_API_KEY` | For live media | *(empty)* | Cloudinary API key. |
| `CLOUDINARY_API_SECRET` | For live media | *(empty)* | Cloudinary API secret. |
| `FIREBASE_PROJECT_ID` | Production | `gen-lang-client-0216358619` | Firebase project ID matching Android `google-services.json` for ID token verification. |
| `GOOGLE_APPLICATION_CREDENTIALS` | Optional | *(Workload Identity on Cloud Run)* | Path to Firebase/GCP service account JSON when running outside Cloud Run Workload Identity. |
| `CORS_ORIGINS` | Production | `*` (dev) | Comma-separated allowed origins for Admin/web clients. |
| `SMTP_HOST` / `SMTP_PORT` / `SMTP_USER` / `SMTP_PASSWORD` | Optional | *(empty)* | Outbound email notifications (booking confirmation, support updates). |
| `PORT` | Cloud Run | `8080` | HTTP port bound by Uvicorn in the Cloud Run container. |

---

## 2. Android Application Configuration (`app/build.gradle.kts` / Secrets Panel)

| Key / Config | Value / Source | Notes |
|---|---|---|
| `applicationId` | `com.roamingiq.app.next` | Matches `app/google-services.json` (project `gen-lang-client-0216358619`). **Do not change.** |
| `versionName` / `versionCode` | `2.5.0` / `4` | Current RoamingIQ 2.5.0 DB-Integrated release candidate. |
| `ROAMINGIQ_API_BASE_URL` | `https://roamingiq-backend-82441088428.asia-south1.run.app` | Verified production Cloud Run backend URL compiled into `BackendClient.kt` default. |
| `app/google-services.json` | Bundled Firebase config | Preserved untouched for Firebase Auth & FCM push notifications. |
| `debug.keystore` / release signing | Preserved build signing configs | Never regenerate or modify existing signing configurations. |
