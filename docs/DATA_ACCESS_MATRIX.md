# Data Access Matrix — CollegeBusTracker 2.0

Every access rule is **default-deny**. Roles (`ADMIN` | `DRIVER` | `STUDENT`) are resolved from Firebase Auth custom claims (`request.auth.token.role`) with a safe migration fallback to admin-controlled `users/{uid}.role`. Bus scoping uses `request.auth.token.busNumber` or `users/{uid}.busNumber`.

| Collection | Unauthenticated | Student (Own / Assigned Bus) | Student (Other / Unrelated Bus) | Driver (Assigned Bus) | Driver (Unrelated Bus) | Admin | Notes |
|---|---|---|---|---|---|---|---|
| `users/{uid}` | ❌ Deny | R (own doc only) | ❌ Deny | R (own doc only) | ❌ Deny | R / C / U / D | PII protected; **no self-role escalation** |
| `buses/{busDocId}` | ❌ Deny | R (assigned bus only) | ❌ Deny | R / U (telemetry only, assigned bus, active trip) | ❌ Deny | R / C / U / D | `driverUid`, `busNumber`, `activeTripId` immutable by Driver |
| `routes/{busNumber}` | ❌ Deny | R (assigned bus only) | ❌ Deny | R (assigned bus only) | ❌ Deny | R / C / U / D | Contains validated `stops` with optional `latitude`/`longitude` |
| `driverStatus/{busNumber}` | ❌ Deny | R (assigned bus only) | ❌ Deny | R / C / U (assigned bus only) | ❌ Deny | R / C / U / D | Validated trip state enum |
| `trips/{tripId}` | ❌ Deny | R (assigned bus only) | ❌ Deny | R (assigned bus only); lifecycle via Cloud Functions | ❌ Deny | R / D (lifecycle via backend) | Server-authoritative `ACTIVE` / `COMPLETED` / `CANCELLED` |
| `studentAssignments/{docId}` | ❌ Deny | R (own UID / matching `studentId`), U (`response` only) | ❌ Deny | R (assigned bus), U (`boardingStatus` only) | ❌ Deny | R / C / U / D | Student query filters by `studentUid` or `busNumber` + `studentId` |
| `studentStatus/{uid}` | ❌ Deny | R / C / U (own UID & assigned bus) | ❌ Deny | R (assigned bus) | ❌ Deny | R / D | `studentUid` immutable |
| `studentBoarding/{recordId}` | ❌ Deny | R (own `studentUid` or `studentId`) | ❌ Deny | R (assigned bus); C/U/D allowed only for legacy fallback; QR boarding **backend-only** | ❌ Deny | R / C / U / D | QR redemption writes via Admin SDK transaction |
| `qrPasses/{tokenHash}` | ❌ Deny | ❌ Deny (issued via Cloud Function) | ❌ Deny | ❌ Deny (redeemed via Cloud Function) | ❌ Deny | R (metadata only) | SHA-256 hash stored; raw token never stored in Firestore |
| `sosAlerts/{alertId}` | ❌ Deny | R (sanitized notices only — **see below**) | ❌ Deny | R / C (`ACTIVE`, own UID, assigned bus) | ❌ Deny | R / U (`ACTIVE→ACKNOWLEDGED→RESOLVED`) / D | Sensitive SOS message restricted to Driver & Admin; Student reads `busNotices` |
| `busNotices/{noticeId}` | ❌ Deny | R (assigned bus only) | ❌ Deny | R / C (assigned bus, non-sensitive notice) | ❌ Deny | R / C / U / D | Separates public delay/safety notices from private SOS PII |
| `issues/{issueId}` | ❌ Deny | R (own `studentUid`), C (`OPEN`, own UID) | ❌ Deny | ❌ Deny | ❌ Deny | R / U (`OPEN→REVIEWED→RESOLVED`) / D | Immutable report content |
| `auditLogs/{logId}` | ❌ Deny | ❌ Deny | ❌ Deny | ❌ Deny | ❌ Deny | R only (append-only via backend) | **No client create/update/delete** — tamper-proof |

## Important Query Constraint Note

Firestore Security Rules are **not filters**. Every client query **must** match its rule scope:
- Student `buses`: `.whereEqualTo("busNumber", session.busNumber).limit(1)`
- Student `routes`: `.document(session.busNumber)`
- Student `driverStatus`: `.document(session.busNumber)`
- Student `trips`: `.whereEqualTo("busNumber", session.busNumber).whereEqualTo("status", "ACTIVE").limit(1)`
- Student `busNotices`: `.whereEqualTo("busNumber", session.busNumber).limit(20)`
- Student `issues`: `.whereEqualTo("studentUid", session.uid).limit(25)`
- Driver `studentAssignments` / `studentStatus` / `studentBoarding`: `.whereEqualTo("busNumber", session.busNumber).limit(100)`
- Admin dashboards: bounded with `.limit(50)` / `.limit(100)` (never unbounded whole-collection scans)
