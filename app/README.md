# RoamingIQ 2.1.8 — Production Project Export & Local Build Guide

Welcome to **RoamingIQ v2.1.8 (Build 28)**, an advanced travel planning, booking, and operator management platform built with Kotlin, Jetpack Compose, and FastAPI.

---

## 1. Prerequisites for Local Windows Build

To build and compile the signed production APK on your local Windows machine:
1. **Android Studio** (Koala or newer recommended).
2. **JDK 17** (bundled with Android Studio).
3. **Android SDK Platform 36** (API Level 36) and Build-Tools 36.x.

---

## 2. Opening the Project

1. Open **Android Studio**.
2. Select **Open** and choose the extracted root folder of this exported project.
3. Allow Gradle to sync and download necessary dependencies (ensure you have an active internet connection for the initial sync).

---

## 3. Configuring Secrets Securely

RoamingIQ uses the Secrets Gradle Plugin and `.env` configuration files to keep sensitive API keys secure.
1. In the project root, locate `.env.example`.
2. Create a copy named `.env`.
3. Fill in your production or test keys in `.env`:
   ```env
   RAZORPAY_KEY_ID=rzp_test_YourKeyHere
   RAZORPAY_KEY_SECRET=YourSecretHere
   GEMINI_API_KEY=YourGeminiKeyHere
   GOOGLE_MAPS_API_KEY=YourMapsKeyHere
   ADMIN_API_KEY=YourAdminSecretHere
   JWT_SECRET_KEY=YourJwtSecretHere
   ```
   *(Never commit your actual `.env` file or private signing keystores to public version control).*

---

## 4. Running the Production Gradle Build

### Via Windows Command Prompt or PowerShell (Terminal):
Open your terminal in the project root directory and run:
```cmd
gradlew.bat clean assembleRelease
```
*(If Gradle wrapper is not present, use your local Gradle installation: `gradle clean assembleRelease`)*

---

## 5. Locating the Generated APK

Once the build successfully completes, your signed production APK will be located at:
`app/build/outputs/apk/release/app-release.apk`

---

## 6. Verifying the APK Signature & SHA-256

You can verify the build integrity using Android SDK build-tools in your terminal:
- **Inspect Signature & Certificates**:
  ```cmd
  apksigner verify --print-certs app\build\outputs\apk\release\app-release.apk
  ```
- **Calculate SHA-256 Checksum**:
  ```cmd
  certutil -hashfile app\build\outputs\apk\release\app-release.apk SHA256
  ```
  *(Expected Production SHA-256 Checksum: `ecbefbf71da526a442bd4d1a889835b8d0d38865f98e05748b7bd218d8b4b025`)*

---

## 7. Installing on Your Android Phone

1. Transfer `app-release.apk` to your physical Android device (via USB cable, Google Drive, or local share).
2. On your Android phone, tap the APK file to initiate installation.
3. If prompted by Android or Google Play Protect, select **More details** $\to$ **Install anyway**.
4. Open **RoamingIQ** and log in!
