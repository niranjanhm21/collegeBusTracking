<div align="center">

# 🚌 CollegeBusTracker 2.0

### Secure, Intelligent College Transportation Management System

**Security-First • Role-Based • Real-Time • Material 3 Light & Dark**

A production-oriented **Android (Kotlin + Jetpack Compose)** application powered by **Firebase Authentication**, **Cloud Firestore**, **App Check**, and **CameraX + ML Kit** for **Students**, **Bus Drivers/Attenders**, and **College Transport Administrators**.

<p>
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white"/>
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white"/>
  <img alt="UI" src="https://img.shields.io/badge/UI-Material%203%20Light%20%26%20Dark-1A64B8"/>
  <img alt="Firebase" src="https://img.shields.io/badge/Firebase-Auth%20%7C%20Firestore%20%7C%20App%20Check-FFCA28?logo=firebase&logoColor=black"/>
  <img alt="Tests" src="https://img.shields.io/badge/Tests-33%2F33%20Passing-1B7A43"/>
  <img alt="Lint" src="https://img.shields.io/badge/Android%20Lint-0%20Errors-1B7A43"/>
  <img alt="Rules" src="https://img.shields.io/badge/Firestore%20Rules-Deployed%20Live-1B7A43"/>
</p>

</div>

---

## ✨ Key Features

### 🎓 Student Console
- **Live Tracking & Freshness Awareness** — Real-time GPS status (`FRESH`, `DELAYED`, `STALE LOCATION`, `UNAVAILABLE`, `STOPPED`), staleness warnings, Haversine distance, arrival window (`ETA`), **"Bus Approaching"** banner (`<= 500 m`), speed/overspeed alerts (`> 45 km/h`), and **Open in Google Maps**.
- **No Fabricated Coordinates** — ETA is shown **only** when both GPS data is fresh and the pickup stop has valid coordinates configured by Admin.
- **Travel Response** — One-tap **I'm Coming / Not Coming** synced across `studentStatus` and `studentAssignments`.
- **Trip Timeline & Route Stops** — Visual trip stepper (`READY` → `Arrived at Campus`) and live Admin-managed stops highlighting **"Your Stop"**.
- **Sanitized Bus Notices & Issue Reporting** — Reads public `busNotices` (private driver SOS details stay hidden from students) and submits private issue reports to Admin.
- **QR Boarding Pass** — Renders a short-lived, trip-bound, backend-issued opaque QR token (`CBT2.*`) via ZXing *(requires Cloud Functions backend — see Deployment Mode below)*.
- **Emergency Dialer** — Confirmation-protected `112` dialer shortcut.

### 🚌 Driver / Attender Console
- **Hardened Foreground GPS Service** (`LocationTrackingService`) — Keeps location sharing alive with a persistent privacy-safe notification across tab switches and backgrounding; ignores Intent bus extras and independently verifies authenticated UID, `DRIVER` role, bus assignment, and trip revocation.
- **GPS Sanity Validation** (`GpsValidator`) — Rejects invalid/non-finite coords, poor accuracy (`> 100 m`), and impossible jumps (`> 160 km/h`); throttles redundant writes (`< 12 m` AND `< 20 s`); writes `FieldValue.serverTimestamp()`.
- **Student Boarding** — Grouped by pickup stop, live search & filter chips (`All`, `Waiting`, `Boarded`, `Absent`), atomic Firestore `WriteBatch` updates, and **Reset to Waiting**.
- **CameraX + ML Kit QR Scanner** — Real camera barcode scanner with permission rationale and states (`READY`, `SCANNING`, `VALIDATING`, `ACCEPTED`, `REJECTED`, `EXPIRED`); manual recovery submits to the exact same backend verification.
- **All Assigned Student Responses** — Merges `studentAssignments` with live `studentStatus` replies.
- **Trip Controls, Notices & Private SOS** — `Start Trip` / `End Trip` with confirmation dialog, Trip Status updates, **Publish Bus Notice** (public to students), and private **SOS Alert** (visible only to Admin & Driver).

### 🛡️ Admin Command Center
- **Live Operational KPIs** — Real-time bounded counts for **Buses**, **Active SOS**, **Boarded / Total Students**, and **Open Issues**.
- **Buses & Live Fleet** — Monitor tracking freshness, speed/overspeed badges, **Open in Maps**, and **+ Add New Bus**.
- **Students & Attendance** — Assign students, search, status/bus filter chips, confirmation-guarded **Reset Day**, and **One-Tap CSV Export** (RFC 4180 safe via Android Share Sheet).
- **Manage Routes** — Publish ordered stops with optional validated `latitude` / `longitude` coordinates directly to Firestore.
- **SOS Queue & Issue Resolution** — Monotonic workflows (`ACTIVE → ACKNOWLEDGED → RESOLVED` and `OPEN → REVIEWED → RESOLVED`).
- **Audit Logs** — Read-only viewer for tamper-proof backend security events (`auditLogs`).

---

## 🔒 Security Architecture

- **Default-Deny Firestore Rules** ([`firestore.rules`](firestore.rules), **deployed live** on `collegebustracker-521ce`):
  - **Custom-claim-first RBAC** with safe migration fallback to admin-controlled `users/{uid}`.
  - **Strict bus-scoped reads** on `buses`, `routes`, `driverStatus`, `trips`, and `busNotices` (`isAdmin() || isSameBus(...)`).
  - **No self-role escalation** (`users/{uid}` writes are `ADMIN`-only).
  - **SOS privacy separation**: students cannot read `sosAlerts` (only sanitized `busNotices`).
  - **Tamper-proof backend collections**: `trips`, `qrPasses`, and `auditLogs` set to `allow write: if false;`.
  - **QR method integrity**: clients cannot forge or overwrite `verificationMethod: "QR_BACKEND"`.
- **Secure QR Backend** ([`functions/`](functions/)): 256-bit CSPRNG opaque tokens, 2-minute TTL, SHA-256 hashing (raw token never stored), atomic Firestore transactions blocking replay and concurrent double-redemption.
- **Firebase App Check** (`security/AppCheckInitializer.kt`): Play Integrity (release) / Debug provider (debug) in monitoring mode.
- **Android Privacy Hardening**: `android:allowBackup="false"`, explicit exclusions in `backup_rules.xml` & `data_extraction_rules.xml`, privacy-safe notifications, and user-safe error messages (`friendlyFirestoreError()`).

---

## 🧭 System Architecture

```mermaid
flowchart TD
    S["Student Console"] --> AUTH["Firebase Authentication"]
    D["Driver Console"] --> AUTH
    A["Admin Command Center"] --> AUTH

    AUTH --> ROLE["Role & Bus Check: Custom Claims / users/{uid}"]
    ROLE --> FS["Cloud Firestore (Hardened Rules + Indexes)"]

    D --> SVC["LocationTrackingService (Foreground GPS + GpsValidator)"]
    SVC -->|"validated lat/lng/speed + serverTimestamp"| FS

    D -.->|"CameraX + ML Kit"| CF["Cloud Functions Backend (Optional / Emulator)"]
    S -.->|"Request CBT2.* Token"| CF
    CF -.->|"Atomic Tx + SHA-256 Hash + Audit Log"| FS

    S -.->|"geo: intent"| GM["Google Maps App"]
    A -.->|"ACTION_SEND text/csv"| SHARE["Android Share Sheet"]
```

---

## 🗂️ Repository Structure

```text
CollegeBusTracker/
├── .github/workflows/android.yml          # CI: Android build/test/lint + Functions + Rules tests
├── app/src/
│   ├── main/java/com/example/collegebustracker/
│   │   ├── MainActivity.kt                # App entry, App Check init, session restore & routing
│   │   ├── auth/LoginScreen.kt            # Server-first session loader & Material 3 sign-in
│   │   ├── student/StudentScreens.kt      # 7 Student screens incl. ETA, Notices & QR Pass
│   │   ├── driver/DriverScreens.kt        # Driver console, stop-grouped boarding & SOS
│   │   ├── admin/AdminScreens.kt          # Fleet, Routes, Attendance/CSV, SOS, Issues & Audit
│   │   ├── attendance/                    # QrAttendanceRepository & CameraX QrScannerScreen
│   │   ├── location/                      # LocationTrackingService & GpsValidator
│   │   ├── security/                      # AppCheckInitializer
│   │   ├── domain/                        # RouteStop, TripInfo, BusNotice, AuditLogEntry, UiState
│   │   ├── data/                          # DemoData helpers & bounded Firestore repositories
│   │   ├── util/                          # ZXing QrCodeGenerator
│   │   └── ui/                            # Material 3 Light/Dark theme & reusable components
│   └── test/java/com/example/collegebustracker/
│       ├── DemoDataTest.kt                # 10 unit tests
│       ├── GpsValidatorTest.kt            # 5 unit tests
│       └── ExampleUnitTest.kt             # 1 unit test
├── functions/                             # TypeScript Cloud Functions v2 + 12 Jest security tests
├── rules-tests/                           # 5 end-to-end Firestore Emulator security & app-flow tests
├── docs/                                  # Complete 13-document technical & security suite
├── firestore.rules                        # Deployed live on collegebustracker-521ce
├── firestore.indexes.json                 # Deployed live on collegebustracker-521ce
└── firebase.json
```

---

## ✅ Verified Automated Checks (33 / 33 Passing)

| Suite | Command | Status |
|---|---|---|
| Android Debug Build | `.\gradlew.bat assembleDebug --no-daemon` | ✅ **Passing** (0 Kotlin warnings) |
| Android Unit Tests | `.\gradlew.bat testDebugUnitTest --no-daemon` | ✅ **16 / 16 passing** |
| Android Lint | `.\gradlew.bat lintDebug --no-daemon` | ✅ **0 errors** |
| Cloud Functions Build | `cd functions && npm run build` | ✅ **Passing** (`tsc`) |
| Cloud Functions Security Tests | `cd functions && npm test` | ✅ **12 / 12 passing** (`jest`, incl. replay & concurrency) |
| Firestore Rules Emulator Tests | `cd rules-tests && npm test` | ✅ **5 / 5 end-to-end passing** (Spark Student/Driver/Admin flows) |
| Live Rules & Indexes Deploy | `firebase deploy --only firestore:indexes,firestore:rules` | ✅ **Deployed live** on `collegebustracker-521ce` |

---

## 💡 Deployment Mode: Free Spark Plan (\$0) vs. Optional Cloud Functions

- **Active mode (Spark Plan — \$0 / Free):** Firebase Authentication, Cloud Firestore (hardened rules & composite indexes live), live GPS tracking, freshness & ETA, manual boarding, stop grouping, search/filters, routes, `busNotices`, private `sosAlerts`, issues, CSV export, and App Check all run completely free.
- **Optional Cloud Functions backend (`functions/`):** Fully implemented and tested (`12/12` Jest tests) for live backend-authoritative QR pass issuance/redemption and `startTrip`/`endTrip`. Requires either:
  - **Free local emulator demo:** `firebase emulators:start --only functions,firestore,auth`, **or**
  - **Cloud production deploy:** Firebase **Blaze** plan (includes 2M free invocations/month).

---

## 🚀 Getting Started

1. **Clone the repository**
   ```bash
   git clone https://github.com/niranjanhm21/collegeBusTracking.git
   cd collegeBusTracking
   ```
2. **Connect Firebase**
   - Ensure `app/google-services.json` matches your Firebase project (with Email/Password Auth and Cloud Firestore enabled).
   - Restrict your Android API key in Google Cloud Console to package `com.example.collegebustracker` + your SHA-1 fingerprint.
3. **Verify Firestore `users/{uid}` profiles**
   - **Student:** `email`, `role: "STUDENT"`, `fullName`, `studentId`, `busNumber`, `pickupStop`
   - **Driver:** `email`, `role: "DRIVER"`, `fullName`, `busNumber`
   - **Admin:** `email`, `role: "ADMIN"`, `fullName`
4. **Add real stop coordinates**
   - In **Admin → Manage Routes**, enter each stop's real `latitude` and `longitude` so Student ETA & approaching alerts activate accurately.
5. **Build & Run**
   - Open in Android Studio → sync Gradle → run on an emulator or physical Android device (API 27+).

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

## ⚠️ Academic Prototype Disclaimer

CollegeBusTracker 2.0 is an academic software project demonstrating secure Android architecture, real-time cloud synchronization, foreground location services, role-based security rules, and automated testing. It is not a certified emergency dispatch system.

<p align="center">
  Made with ❤️ in Kotlin & Jetpack Compose • <strong>CollegeBusTracker 2.0</strong>
</p>
