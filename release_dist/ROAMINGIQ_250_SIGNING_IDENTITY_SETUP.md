# RoamingIQ 2.5.0 — Direct APK Release Signing Audit & Key Verification Guide

**Distribution Scope (Owner-Confirmed):** **DIRECT APK DOWNLOADS ONLY** (No Google Play Store release currently; Google Play Console app creation and Play App Signing enrollment are **REMOVED** from current release requirements).  
**Owner Key Policy:** **USE AN EXISTING SIGNING KEY — DO NOT GENERATE A NEW KEY OR MODIFY HISTORICAL ARTIFACTS WITHOUT EXPLICIT APPROVAL.**  
**Application ID:** `com.roamingiq.app.next` (`versionName = "2.5.0"`, `versionCode = 4`)

---

## 1. Forensic Inspection of Previously Distributed Workspace APKs (Requirement 13)

Every `.apk` file present in this workspace was inspected read-only with `aapt2 dump badging` and `apksigner verify --print-certs`:

| Workspace APK Path | Size | Package Name | `versionCode` / `versionName` | Actual Signer DN & SHA-256 |
|---|---|---|---|---|
| `public/apk_downloads/RoamingIQ-2.5.0-DEBUG.apk` | `32,795,100 B` | `com.roamingiq.app.next` | `4` / `2.5.0` | `CN=Android Debug, O=Android, C=US` — `61:EC:DB:15:0B:27:86:E0:23:9D:26:D6:0D:84:C4:9E:2E:52:49:47:27:63:71:56:29:8A:FE:65:33:75:2F:FA` |
| `public/apk_downloads/RoamingIQ-2.5.0-DB-INTEGRATED-DEBUG.apk` | `31,968,051 B` | `com.roamingiq.app.next` | `4` / `2.5.0` | `CN=Android Debug` — `61:EC:DB:15...` (SHA-1 `D7:C0:3B:FA...`) |
| `public/apk_downloads/RoamingIQ-PHASE2-DEBUG.apk` | `32,778,716 B` | `com.roamingiq.app.next` | `2` / `1.0.1` | `CN=Android Debug` — `61:EC:DB:15...` (SHA-1 `D7:C0:3B:FA...`) |
| `public/RoamingIQ-PHASE2-DEBUG.apk` | `32,778,716 B` | `com.roamingiq.app.next` | `2` / `1.0.1` | `CN=Android Debug` — `61:EC:DB:15...` |
| `apk_downloads/RoamingIQ-2.5.0-DEBUG.apk` | `32,795,100 B` | `com.roamingiq.app.next` | `4` / `2.5.0` | `CN=Android Debug` — `61:EC:DB:15...` |
| `apk_downloads/RoamingIQ-2.5.0-DB-INTEGRATED-DEBUG.apk` | `31,968,051 B` | `com.roamingiq.app.next` | `4` / `2.5.0` | `CN=Android Debug` — `61:EC:DB:15...` |
| `apk_downloads/RoamingIQ-PHASE2-DEBUG.apk` | `32,778,716 B` | `com.roamingiq.app.next` | `2` / `1.0.1` | `CN=Android Debug` — `61:EC:DB:15...` |
| `.build-outputs/app-debug.apk` | `28,985,615 B` | `com.roamingiq.app.next` | `4` / `2.5.0` | `CN=Android Debug` — `61:EC:DB:15...` |

**Backend Download Route Finding (`backend/app/main.py`):**
- Lines `95–155`: `/download-apk`, `/RoamingIQ-2.1-FINAL.apk`, and `/RoamingIQ-PHASE2-DEBUG.apk` currently serve `RoamingIQ-PHASE2-DEBUG.apk` (debug-signed `com.roamingiq.app.next`, `vc 2 / 1.0.1`).
- Line `254`: HTML download button links to `/apk_downloads/RoamingIQ-2.5.0.apk`, which **does not exist** in `public/apk_downloads/` or `apk_downloads/`.
- **Zero release-signed APKs exist anywhere in this workspace.**

### Critical Upgrade Compatibility Matrix (Must Verify Before Selecting Signing Key)

Because Android enforces package + signature continuity on direct APK updates, the owner **must inspect the exact APK file actually distributed to external users** before choosing a signing key:

```bash
apksigner verify --verbose --print-certs <ACTUAL_APK_PREVIOUSLY_SHARED_WITH_USERS>
aapt2 dump badging <ACTUAL_APK_PREVIOUSLY_SHARED_WITH_USERS> | head -n 5
```

| What Users Actually Have Installed | Can 2.5.0 (`com.roamingiq.app.next`) Update In-Place? | Required Signing Decision |
|---|---|---|
| **Case A:** Release-signed `com.roamingiq.app.next` signed with `F7:D9:67:CA...` (`my-upload-key.jks`) | **YES** — ONLY if 2.5.0 is signed with `F7:D9:67:CA...` | Must select Candidate 1 (`my-upload-key.jks`, alias `roamingiq_prod`) for seamless update. |
| **Case B:** Release-signed `com.roamingiq.app.next` signed with `D3:63:23:17...` (`roamingiq-production.jks`) | **YES** — ONLY if 2.5.0 is signed with `D3:63:23:17...` | Must select Candidate 2 (`roamingiq-production.jks`, alias `upload`) for seamless update. |
| **Case C:** Debug-signed `com.roamingiq.app.next` (`61:EC:DB:15...`, like all 8 workspace APKs) | **NO** (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`) | **NEVER ship production with `debug.keystore`.** Select one verified existing release key (Candidate 1 or 2) and inform existing testers to perform a one-time clean uninstall + install (all backend PostgreSQL user accounts, bookings, payments remain intact on server). |
| **Case D:** Legacy package `com.roamingiq.app.v2` (any certificate) or **no prior install** | **Side-by-side / fresh install** (different `applicationId`) | Select whichever verified existing release key (Candidate 1 or 2) you confirm private-key control over; `com.roamingiq.app.next` will install cleanly as its own app. |

---

## 2. Forensic Status of Both Existing Signing Key Candidates

| Field | Candidate 1: `my-upload-key.jks.enc` | Candidate 2: `roamingiq-production.jks` |
|---|---|---|
| **Workspace Files** | `my-upload-key.jks.enc` (`2,784 B`, OpenSSL AES-256-CBC PBKDF2, SHA-256 `59915a06...60babc9`) + `upload_certificate.pem` (`1,271 B`, SHA-256 `3488e52d...5e28c3c`). Decrypted `.jks` absent. | **ABSENT** from workspace (`verify_production_signing.py:24` states it is held on owner's machine). No public `.pem` in workspace. |
| **Actual Verified SHA-256** | **`F7:D9:67:CA:2B:1F:3B:91:FD:9F:88:96:52:C2:53:2F:45:96:4C:FC:0B:D1:99:6D:CF:D8:10:97:C3:6E:37:47`** *(verified from `upload_certificate.pem`)* | **Unverifiable in workspace** *(documented only as `D3:63:23:17:3D:21:D3:15:B5:45:E7:58:3D:56:EC:7E:57:CD:6F:B8:F9:83:0A:47:E2:82:55:82:7F:A4:CE:0D` in `verify_production_signing.py:6`)* |
| **Actual Verified SHA-1** | **`7F:53:39:FB:D9:A0:5E:82:BA:B6:76:03:EA:A6:94:1F:2D:5F:DA:E7`** | **Unknown / Unverifiable** |
| **Alias** | Documented `roamingiq_prod` *(unverified inside encrypted JKS)* | Documented `upload` *(unverified; file absent)* |
| **Validity & Algorithm** | **`2026-11-03` -> `2054-03-21`** (~27.4 yrs), **2048-bit RSA / `SHA384withRSA`** | **Unknown / Unverifiable** |
| **Private Key Accessible Here?** | **NO** (encrypted; `0` signing env vars; no `app/key.properties`) | **NO** (file absent; `0` signing env vars; no `app/key.properties`) |

---

## 3. Direct APK Release Build & Verification Workflow (Once Key Confirmed & Maps Guard Made Opt-In)

> **Build Prerequisite (`DIR-03`):** Currently `app/build.gradle.kts:408-419` blocks `assembleRelease` when `GOOGLE_MAPS_API_KEY_RELEASE` is unset. In the next code checkpoint, gate `VerifyReleaseMapsApiKeyTask` behind `-PENABLE_GOOGLE_MAPS_RELEASE=true` so direct release APKs build cleanly while Maps is deferred.

Existing `app/build.gradle.kts:185-211` (`signingConfigs.release`) already supports **either** Candidate 1 or Candidate 2 without editing `signingConfigs`:

```bash
export RELEASE_STORE_FILE="/secure/path/to/<CONFIRMED_EXISTING_KEYSTORE>.jks"
export RELEASE_KEY_ALIAS="<roamingiq_prod OR upload>"
export RELEASE_STORE_PASSWORD="<FROM_SECRET_MANAGER>"
export RELEASE_KEY_PASSWORD="<FROM_SECRET_MANAGER>"

gradle :app:assembleRelease --console=plain

# Verify V2/V3 APK signature & exact release certificate
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
aapt2 dump badging app/build/outputs/apk/release/app-release.apk | head -n 5
```

Pass criteria for direct distribution (`RoamingIQ-2.5.0.apk`):
- `Verifies` = `true` (APK Signature Scheme v2 verified).
- Signer SHA-256 matches the **owner-confirmed existing release key** (never `61:EC:DB:15...` debug key).
- `package: name='com.roamingiq.app.next' versionCode='4' versionName='2.5.0'`.

---

## 4. Removed (Not Required for Direct APK Release)

- Google Play Console app creation — **NOT REQUIRED**.
- Google Play App Signing enrollment & `.aab` bundle signing — **NOT REQUIRED**.
- Uploading an upload certificate to Play Console — **NOT REQUIRED** (keep your chosen release keystore securely backed up in at least two independent encrypted vaults, because with direct APK distribution there is no Google Play key-reset service).
