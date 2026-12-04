# RoamingIQ 2.7 — Rollback and Recovery Plan

**Status:** **READY**  
---

## 1. Database Rollback Strategy
- **Additive Migrations Principle:** Because all database migrations (001–008) are 100% additive and non-destructive (zero `DROP TABLE`, `TRUNCATE`, or `DELETE FROM`), downgrading schema version is safe.
- **Point-In-Time Recovery (PITR):** Neon PostgreSQL automated continuous backups enable instant restoration to any second prior to a faulty deployment.
- **Data Integrity Preservation:** Customer records, historical bookings, and financial ledgers are protected by independent transaction logs.

---

## 2. Application Rollback Strategy
- **Backend Rollback:** Revert FastAPI service deployment to the previous stable Docker container tag or Git commit hash via CI/CD pipeline rollback action.
- **Android App Rollback:** In the event of a client-side regression in a published update, publish the prior signed APK version via Google Play Console track management while maintaining backward-compatible API version support on the backend.
