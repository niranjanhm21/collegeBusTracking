# Security Rules — CollegeBusTracker 2.0

File: [`firestore.rules`](../firestore.rules) (`rules_version = '2'`, default-deny at root).

## Key Hardening Changes vs. 1.0
1. **Eliminated broad `allow read: if isAuthenticated()`** on `buses`, `routes`, and `driverStatus` — reads are now restricted to `isAdmin() || isSameBus(...)`.
2. **Custom-claim-first RBAC** — `hasRole()`, `userBusNumber()`, and `userStudentId()` prefer Firebase Auth custom claims (`request.auth.token.*`), with a safe migration fallback to admin-controlled `/users/{uid}`.
3. **Separated private `sosAlerts` from public `busNotices`** — Students can no longer read raw SOS alert details.
4. **Locked down backend-only collections** (`trips`, `qrPasses`, `auditLogs`) with `allow write: if false;` so only Cloud Functions Admin SDK can modify them.
5. **Prevented QR method forgery** on `studentBoarding` — clients cannot write or overwrite `verificationMethod: "QR_BACKEND"`.
6. **Added GPS telemetry validation** — `latitude (-90..90)`, `longitude (-180..180)`, `speedKmh (0..200)`, `locationAccuracyMeters (0..5000)`, immutable `activeTripId` / `driverUid`.
7. **Structured route stop validation** — supports both legacy string lists and structured stop maps `{ name, order, latitude?, longitude? }`.

## Automated Rules Test Suite
Located in [`rules-tests/firestore.rules.test.js`](../rules-tests/firestore.rules.test.js) covering unauthenticated denials, cross-bus denials, role escalation denials, SOS/audit privacy, telemetry bounds, and backend-only collection protection.

> **Deployment status:** Updated locally on branch `security-upgrade`. **NOT deployed to production** pending project-owner approval.
