# Frontend Integration Report

## 1. Executive Summary
This report details the integration of the unified Direct UPI payment checkout into the RoamingIQ Android application and website frontend, replacing legacy Google Pay (GPay)–only restrictions.

## 2. Frontend Modules & Workflow
- **Universal UPI Selector**: Customers can now choose from Google Pay, PhonePe, Paytm, BHIM, or any compatible UPI application via Android intent resolvers or scannable dynamic QR codes on the web portal.
- **Dynamic QR & Intent Generation**: Dynamically renders UPI URI intents (`upi://pay?pa=roamingiq@dbs&pn=AKASH%20NANDKUMAR%20WANVE&am=...`) using the active server-side admin configuration.
- **UTR Submission & Status Tracking**: Allows customers to submit their UTR/reference number and track payment verification status in real-time.
- **Safety Flags**: Live payment collection remains safely locked (`livePaymentsEnabled = false`).
