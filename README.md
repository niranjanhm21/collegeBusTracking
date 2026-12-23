<div align="center">

# 🚌 CollegeBusTracker 2.0

### Secure, Intelligent College Transportation Management System

**Security-First • Role-Based • Real-Time • Material 3**

<p>
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white"/>
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white"/>
  <img alt="UI" src="https://img.shields.io/badge/UI-Material%203%20Light%20%26%20Dark-1A64B8"/>
  <img alt="Backend" src="https://img.shields.io/badge/Firebase-Auth%20%7C%20Firestore%20%7C%20Functions%20%7C%20App%20Check-FFCA28?logo=firebase&logoColor=black"/>
  <img alt="Android Tests" src="https://img.shields.io/badge/Android%20Tests-16%2F16%20Passing-1B7A43"/>
  <img alt="Functions Tests" src="https://img.shields.io/badge/Functions%20Tests-12%2F12%20Passing-1B7A43"/>
  <img alt="Lint" src="https://img.shields.io/badge/Android%20Lint-0%20Errors-1B7A43"/>
</p>

</div>

---

## 🔒 What's New in 2.0 (`security-upgrade` branch)

1. **Hardened Firestore Security Rules** (`firestore.rules`, 979 lines — *deployed live on `collegebustracker-521ce`*):
   - Eliminated blanket `allow read: if isAuthenticated()` on `buses`, `routes`, and `driverStatus` — reads are now bus-scoped (`isAdmin() || isSameBus(...)`).
   - Custom-claim-first RBAC with safe migration fallback to admin-controlled `users/{uid}`.
   - Separated private `sosAlerts` (Admin & assigned Driver only) from sanitized student-facing `busNotices`.
   - Locked `trips`, `qrPasses`, and `auditLogs` to backend-only writes (`allow write: if false;`).
   - Blocked client forgery of `verificationMethod: "QR_BACKEND"` on `studentBoarding`.
2. **Backend-Authoritative QR Boarding & Trip Lifecycle** (`functions/`):
   - CSPRNG opaque tokens (`CBT2.*`), 2-minute TTL, SHA-256 token hashing in Firestore (raw token never stored).
   - Atomic Firestore transaction enforcing expiry, trip binding, bus match, driver authorization, replay protection, and concurrent double-redemption prevention.
   - `startTrip`, `endTrip`, and `setUserRoleAndAssignment` callable functions with immutable `auditLogs`.
   - Real **CameraX + ML Kit** barcode scanner UI (`attendance/QrScannerScreen.kt`); manual token recovery submits to the same backend verification.
3. **Hardened Driver & GPS Security** (`location/LocationTrackingService.kt`, `location/GpsValidator.kt`):
   - Ignores Intent bus extras; independently verifies authenticated UID, `DRIVER` role, bus assignment, and active trip revocation.
   - Rejects invalid coords, accuracy `> 100 m`, and impossible jumps (`> 160 km/h`); throttles writes (`< 12 m && < 20 s`).
   - Uses `FieldValue.serverTimestamp()` and privacy-safe notifications.
   - Removed hardcoded Mumbai stop coordinates; ETA returns unavailable when stop coords are absent or location is stale.
4. **Firebase App Check & Android Privacy**:
   - Play Integrity (release) / Debug provider (debug) in monitoring mode (`security/AppCheckInitializer.kt`).
   - `android:allowBackup="false"` with explicit exclusions in `backup_rules.xml` & `data_extraction_rules.xml`.
   - User-safe error messages via `friendlyFirestoreError()`.
5. **Material 3 Light & Dark Redesign** across Login, Student, Driver, and Admin using a cohesive Navy/Blue/Slate palette with `Loading`, `Empty`, `Error`, `Fresh/Delayed/Stale/Unavailable/Stopped` states and confirmation dialogs.
6. **Architecture, CI & Documentation**:
   - Repositories (`BusRepository`, `AttendanceRepository`, `AdminRepository`) with bounded `.limit()` queries + `firestore.indexes.json`.
   - GitHub Actions workflow (`.github/workflows/android.yml`).
   - Complete `docs/` suite (12 technical documents).

---

## ✅ Verified Checks (`security-upgrade` branch)

| Check | Result | Notes |
|---|---|---|
| Android Debug Build (`assembleDebug`) | ✅ **Passing** | `app/build/outputs/apk/debug/app-debug.apk` |
| Android Unit Tests (`testDebugUnitTest`) | ✅ **16 / 16 passing** | `DemoDataTest` (10), `GpsValidatorTest` (5), `ExampleUnitTest` (1) |
| Android Lint (`lintDebug`) | ✅ **0 errors** | 40 warning/info hints |
| Cloud Functions Build (`tsc`) | ✅ **Passing** | `functions/src/index.ts`, `functions/src/core.ts` |
| Cloud Functions Tests (`jest`) | ✅ **12 / 12 passing** | Includes replay & concurrent double-redemption tests |
| Firestore 2.0 Rules & Indexes | ✅ **Deployed live** | Released to `collegebustracker-521ce` (rules + composite indexes) |
| Firestore Rules Emulator Suite | ✅ **7 / 7 passing** | Verified live against Firestore Emulator v1.23.0 (`rules-tests/firestore.rules.test.js`) |

---

## 📚 Technical Documentation (`docs/`)

- [BASELINE_AUDIT.md](docs/BASELINE_AUDIT.md) — Pre-upgrade repository & security audit
- [ARCHITECTURE.md](docs/ARCHITECTURE.md) — Layers, repositories, services & backend authority
- [DATA_ACCESS_MATRIX.md](docs/DATA_ACCESS_MATRIX.md) — Role × collection access & query constraints
- [SECURITY_RULES.md](docs/SECURITY_RULES.md) — Firestore 2.0 rules summary
- [THREAT_MODEL.md](docs/THREAT_MODEL.md) — Threats, impacts & mitigations
- [QR_ATTENDANCE_SECURITY.md](docs/QR_ATTENDANCE_SECURITY.md) — Token lifecycle, hashing & atomic redemption
- [LOCATION_SECURITY.md](docs/LOCATION_SECURITY.md) — Driver auth, GPS validation & freshness states
- [PRIVACY_AND_PERMISSIONS.md](docs/PRIVACY_AND_PERMISSIONS.md) — Permissions, backup policy & App Check
- [TESTING.md](docs/TESTING.md) — Test suites & commands
- [PERFORMANCE.md](docs/PERFORMANCE.md) — Bounded queries, indexes & write throttling
- [UI_UX_GUIDE.md](docs/UI_UX_GUIDE.md) — Material 3 design system & status language
- [DEPLOYMENT.md](docs/DEPLOYMENT.md) — Production deployment checklist & rollback plan
- [IMPLEMENTATION_TRACKER.md](docs/IMPLEMENTATION_TRACKER.md) — Phase-by-phase completion status

---

## 🚀 Quick Commands

```bash
# Android build, tests & lint
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug --no-daemon

# Cloud Functions backend build & security tests
cd functions && npm install && npm run build && npm test

# Firestore Rules emulator tests (requires Java + Firebase Emulator Suite)
cd rules-tests && npm install && npm test
```

> **Production Safety Notice:** Production deployment of `firestore.rules`, `firestore.indexes.json`, Cloud Functions (`Blaze` plan), App Check enforcement, and custom-claim migration are **intentionally held** pending explicit project-owner approval. See [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).

## ⚠️ Disclaimer
CollegeBusTracker 2.0 is an academic software project demonstrating secure Android architecture, real-time cloud synchronization, and defense-in-depth engineering. It is not a certified emergency dispatch system.
