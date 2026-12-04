# RoamingIQ 2.0 — Firebase & Cloud Backend Setup Guide

## 1. Firebase Project Configuration
To connect RoamingIQ 2.0 to your live Firebase project:
1. Go to the [Firebase Console](https://console.firebase.google.com/).
2. Create or open your project.
3. Add an **Android App** with package name `com.example` (or your configured namespace).
4. Download the `google-services.json` file and place it in the `/app` directory of the project.
5. Enable **Firebase Authentication** (Google Sign-In / Email Password).
6. Enable **Cloud Firestore** in your desired cloud region (e.g. `asia-south1` for India).

---

## 2. Cloud Firestore Security Rules (`firestore.rules`)
Deploy the following zero-trust security rules to your Firestore project:

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    
    // Users Collection: users can read/write their own profile
    match /users/{userId} {
      allow read, write: if request.auth != null && request.auth.uid == userId;
    }

    // Bookings: customers access their own bookings; operators access their own listings' bookings
    match /bookings/{bookingId} {
      allow read, create: if request.auth != null && (resource.data.userId == request.auth.uid || request.auth.token.admin == true);
      allow update: if request.auth != null && request.auth.token.admin == true;
    }

    // Operators: operators only manage their own records
    match /operators/{operatorId} {
      allow read, write: if request.auth != null && (request.auth.uid == operatorId || request.auth.token.admin == true);
    }

    // Destinations & Marketplace Inventory: public read, admin write
    match /destinations/{destinationId} {
      allow read: if true;
      allow write: if request.auth != null && request.auth.token.admin == true;
    }

    match /buses/{busId} {
      allow read: if true;
      allow write: if request.auth != null && (resource.data.operatorId == request.auth.uid || request.auth.token.admin == true);
    }

    match /stays/{stayId} {
      allow read: if true;
      allow write: if request.auth != null && (resource.data.operatorId == request.auth.uid || request.auth.token.admin == true);
    }
  }
}
```

---

## 3. Razorpay Payment Gateway Configuration
1. Obtain live API Key ID and Key Secret from the [Razorpay Dashboard](https://dashboard.razorpay.com/).
2. Add them securely to the **Secrets panel in AI Studio** as `RAZORPAY_KEY_ID` and `RAZORPAY_KEY_SECRET`.
3. Configure your server-side webhook endpoint to handle `payment.captured` and `order.paid` idempotently.
