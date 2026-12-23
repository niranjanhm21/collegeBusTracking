# Baseline Audit — CollegeBusTracker 2.0

**Audit Date:** 2026-12-23  
**Branch:** `security-upgrade` (branched from `master` commit `f091b04`)  
**Package / Application ID:** `com.example.collegebustracker`  
**Build Tooling:** AGP `9.5.3`, Gradle `9.6.0`, Kotlin `2.2.10`, Compose BOM `2026.02.01`, Firebase BoM `34.18.0`, Compile/Target SDK `37`, Min SDK `27`, Java `11`.

---

## 1. Baseline Build, Test & Lint Status (Pre-Upgrade)

| Check | Result | Notes |
|---|---|---|
| `assembleDebug` | Passing | Builds `app/build/outputs/apk/debug/app-debug.apk` |
| `testDebugUnitTest` | Passing | 12/12 unit tests passing (`DemoDataTest.kt`) |
| `lintDebug` | Passing (0 errors) | 26 info/version hints |
| `firestore.rules` deploy | Deployed prior to 2.0 | Live on `collegebustracker-521ce` (NOT modified by 2.0 upgrade without approval) |
| Cloud Functions backend | Absent | No `functions/` directory existed |
| Firestore Rules Tests | Absent | No `@firebase/rules-unit-testing` suite existed |
| CI Workflow | Absent | No `.github/workflows/` existed |

---

## 2. Existing Source Inventory

| File | Responsibility | Issues Found |
|---|---|---|
| `MainActivity.kt` | Session restore & role routing | Direct FirebaseAuth usage in composable; no ViewModel/App Check init |
| `auth/LoginScreen.kt` | Email/password sign-in + `loadUserSession` | Falls back to `"BUS001"` / `uid.take(6)` when `users/{uid}` misses fields |
| `data/DemoData.kt` | Models, ETA, speed, QR, CSV, Firestore helpers | **Hardcoded Mumbai `DEFAULT_STOP_COORDINATES` & fallback to `"village junction"`**; **predictable client-side QR format `CBT\|BUS\|ID\|DATE`** |
| `location/LocationTrackingService.kt` | Foreground GPS tracking service | **Trusts `busNumber`/`busDocId` from Intent**; **no active-trip check**; **no GPS accuracy filter or jump rejection**; **uses client `System.currentTimeMillis()`**; **doesn't stop automatically on logout/auth revocation** |
| `student/StudentScreens.kt` | 7 Student screens | Direct Firestore listeners in composables; predictable QR pass; uses demo stop coordinates; SOS action missing on Student side; dark theme inconsistent (hardcoded gradients & `Color.White`) |
| `driver/DriverScreens.kt` | 6 Driver screens | **Manual text QR verification instead of CameraX + ML Kit**; direct Firestore writes; no formal `Start Trip` / `End Trip` lifecycle with `trips` collection; dark theme inconsistent |
| `admin/AdminScreens.kt` | 5 Admin screens + KPIs | **Unbounded listeners** on `buses`, `sosAlerts`, `studentAssignments`, `issues` (no `limit()`); direct writes without repositories; missing `auditLogs` viewer; missing driver assignment UI |
| `ui/theme/*` | Material 3 template theme | **Still using default Purple/Pink template colors** while screens hardcode navy/teal/purple/orange/red gradients |
| `AndroidManifest.xml` | App manifest | `android:allowBackup="true"` with commented-out template `backup_rules.xml` and `data_extraction_rules.xml` |
| `util/QrCodeGenerator.kt` | ZXing QR bitmap generator | Acceptable rendering helper; payload source must move to backend CSPRNG tokens |

---

## 3. Existing Firestore Collections & Security Weaknesses

| Collection | Current Weaknesses Identified |
|---|---|
| `buses` | `allow read: if isAuthenticated()` lets **any signed-in user read all buses** (even unrelated buses). `locationUpdatedAt` uses client epoch ms. No `activeTripId` enforcement. |
| `driverStatus` | `allow read: if isAuthenticated()` lets students read **unrelated buses' trip status**. |
| `routes` | `allow read: if isAuthenticated()` lets students read **all college routes**. `stops` is flat `List<String>` with **no validated route-specific coordinates**. |
| `studentAssignments` | `allow read` relies on `studentId` match when `studentUid` is absent. Unbounded admin reads. |
| `studentBoarding` | Client-written directly by Driver without active-trip validation or atomic QR token redemption. |
| `studentStatus` | Uses client `System.currentTimeMillis()`. |
| `sosAlerts` | Students on same bus read raw `message` field (risk of exposing sensitive/medical text to peers). |
| `issues` | Unbounded admin reads; lacks `limit()`/pagination. |
| `qrPasses` | **Missing** — no short-lived backend token store or replay protection. |
| `trips` | **Missing** — no active-trip document lifecycle to gate GPS updates & QR boarding. |
| `auditLogs` | **Missing** — no immutable append-only audit trail for privileged actions. |

---

## 4. Critical Privacy & Configuration Findings

1. **Client-only secrets check:** No service-account keys, signing keystores, or passwords found in source. `app/google-services.json` is standard Android client config (already tracked on `master` prior to this branch — API key restrictions must be kept configured in Google Cloud Console).
2. **Android Backup:** `android:allowBackup="true"` with empty rules allows backing up app data/tokens unintentionally.
3. **Logging:** No auth/QR tokens logged, though location & error strings should avoid exposing internal identifiers.
4. **App Check:** Not configured (`firebase-appcheck-playintegrity` / `firebase-appcheck-debug` absent).
5. **Predicted QR & No Backend:** `buildStudentQrPayload()` is trivially forgeable (`CBT|BUS001|STU001|2026-12-23`).

---

## 5. Planned Upgrade Scope (Phases 1–8)

1. **Phase 1:** Hardened `firestore.rules`, `firestore.indexes.json`, `firebase.json` emulators/functions config, `rules-tests/` with `@firebase/rules-unit-testing`.
2. **Phase 2:** Cloud Functions backend (`functions/`) with CSPRNG short-lived QR tokens (SHA-256 hashed), atomic single-use redemption, trip lifecycle (`startTrip`/`endTrip`), role assignment (`setUserRoleAndAssignment`), immutable `auditLogs`, comprehensive Jest tests, and Android **CameraX + ML Kit** scanner.
3. **Phase 3:** Hardened `LocationTrackingService` + `GpsValidator` (UID/role/assignment/active-trip checks, accuracy & jump rejection, movement throttling, server timestamps, auto-stop on revocation/logout/trip-end) + route-specific `RouteStop` coordinates (removing hardcoded Mumbai demo fallbacks).
4. **Phase 4:** Firebase App Check (Play Integrity / Debug monitoring) + strict `backup_rules.xml`, `data_extraction_rules.xml`, manifest privacy review, `.gitignore` hardening.
5. **Phase 5:** Android unit tests + rules tests + backend tests + `.github/workflows/android.yml`.
6. **Phase 6:** Incremental clean architecture (`domain/`, `data/repository/`, `security/`, ViewModels with `StateFlow`, bounded Firestore queries with `limit()`).
7. **Phase 7:** Cohesive **Material 3 light + dark redesign** across Login, Student, Driver, and Admin using a restrained navy/blue mobility palette (no flashy rainbow gradients), full UI states (`Loading`, `Success`, `Empty`, `Error`, `Offline`, `PermissionDenied`), confirmations, and accessibility.
8. **Phase 8:** Full `docs/` technical suite + updated `README.md`.
