# Backend API Integration Report

## 1. Executive Summary
This report details the connection and verification of FastAPI backend endpoints on Google Cloud Run for the unified Direct UPI payment and Merchant UPI Observer ecosystem.

## 2. Core API Endpoints
- `GET /api/v1/payments/config`: Fetches active public payment configuration.
- `POST /api/v1/payments/attempts`: Creates payment attempts with server-calculated amounts (in paise) and immutable merchant snapshots (`roamingiq@dbs`, `AKASH NANDKUMAR WANVE`).
- `GET /api/v1/payments/attempts/{id}`: Retrieves payment status.
- `POST /api/v1/payments/attempts/{id}/utr`: Submits customer UTR claims.
- `POST /api/v1/payments/observer/ingest`: Receives authenticated bank credit notifications from the Merchant Android Observer.
- `GET /api/v1/admin/payments/queue`: Retrieves admin payment verification queues and bank observations.
- `POST /api/v1/admin/payments/{id}/verify`: Admin-authorized endpoint to mark payments `VERIFIED` and trigger idempotent eSIM activation.
- `PUT /api/v1/admin/payments/config`: Updates merchant UPI configuration with audit logging.
