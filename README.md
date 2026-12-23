<div align="center">

# 🚌 CollegeBusTracker

### Real-Time College Bus Tracking, QR Boarding & Transport Management System

**Safer Rides • Smarter Routes • Brighter Tomorrows**

A role-based **Android (Kotlin + Jetpack Compose)** application powered by **Firebase Authentication** and **Cloud Firestore** for **Students**, **Bus Drivers**, and **College Transport Administrators**.

<p>
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white"/>
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white"/>
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/UI-Jetpack%20Compose%20M3-4285F4?logo=jetpackcompose&logoColor=white"/>
  <img alt="Firebase" src="https://img.shields.io/badge/Backend-Firebase%20%2B%20Firestore-FFCA28?logo=firebase&logoColor=black"/>
  <img alt="QR" src="https://img.shields.io/badge/QR%20Pass-ZXing%203.5.3-00695C"/>
  <img alt="Tests" src="https://img.shields.io/badge/Unit%20Tests-12%2F12%20Passing-2E7D32"/>
  <img alt="Lint" src="https://img.shields.io/badge/Android%20Lint-0%20Errors-2E7D32"/>
</p>

</div>

---

## ✨ Highlights

- **3 Complete Role Dashboards** — Separate, tailored experiences for **Student**, **Driver**, and **College Admin** with automatic session restore (`Source.SERVER` with offline cache fallback) and one-tap **Sign Out**.
- **True Background GPS Foreground Service** — `LocationTrackingService` streams driver location & smoothed speed with a persistent notification even when switching tabs or minimizing the app.
- **Smart Live ETA & Approaching Alert** — Billing-free **Haversine distance**, estimated arrival window (e.g., `4–6 min`, `Arriving now`), and automatic **"Bus Approaching Your Stop!"** banner within `500 m`.
- **Speed & Safety Monitor** — Real-time GPS speed smoothing (`m/s → km/h`) with visual overspeed warnings (`> 45 km/h`) across Student, Driver, and Admin views.
- **Offline QR Boarding Pass** — Students carry a privacy-safe daily QR code (`CBT|BUS001|STU001|YYYY-MM-DD`) generated offline via ZXing; Drivers verify & mark boarding with duplicate-scan protection.
- **Hardened Role-Based Firestore Security Rules** — `firestore.rules` enforces strict `ADMIN` / `DRIVER` / `STUDENT` access, bus-scoped isolation, monotonic status transitions, bounded field validation, and default-deny at root.
- **Zero Paid APIs Required** — Uses native **Open in Google Maps** links, Haversine ETA math, offline QR generation, and the native Android Share Sheet for **CSV Attendance Export**.

---

## 🧭 System Architecture

```mermaid
flowchart TD
    S["🎓 Student Dashboard"] --> AUTH["Firebase Authentication"]
    D["🚌 Driver Dashboard"] --> AUTH
    A["🛡️ Admin Command Center"] --> AUTH

    AUTH --> ROLE["Role Lookup: users/{uid}"]
    ROLE --> FS["Cloud Firestore (Standard)"]

    D --> SVC["LocationTrackingService (Foreground GPS)"]
    SVC -->|"lat, lng, speedKmh, timestamp"| FS
    SVC --> NOTIF["Persistent Notification"]

    S <-->|"ETA, QR, Responses, Issues"| FS
    D <-->|"Boarding, Messages, Status, SOS"| FS
    A <-->|"Fleet, Routes, SOS, Issues, CSV"| FS

    S -.->|"geo: intent"| GM["Google Maps App"]
    A -.->|"ACTION_SEND text/csv"| SHARE["Android Share Sheet"]
```

### Authentication & Role Routing

```mermaid
sequenceDiagram
    participant U as User
    participant App as Android App
    participant Auth as Firebase Auth
    participant DB as Cloud Firestore

    U->>App: Sign in (Email / Password)
    App->>Auth: Authenticate
    Auth-->>App: Firebase UID
    App->>DB: GET users/{uid} (Source.SERVER)
    DB-->>App: role, busNumber, studentId, fullName
    alt role == STUDENT
        App-->>U: Student Dashboard
    else role == DRIVER
        App-->>U: Driver Dashboard
    else role == ADMIN
        App-->>U: Admin Command Center
    end
```

---

## 📱 Features by Role

### 🎓 Student
| Feature | Description |
|---|---|
| **Track My Bus** | Live GPS status, staleness check, **Haversine distance**, **ETA range**, **"Bus Approaching!"** alert (`<= 500 m`), **speed / overspeed alert**, and **Open in Google Maps** link. |
| **My QR Boarding Pass** | Offline ZXing-generated daily QR pass containing only non-sensitive metadata (`CBT\|BUS\|ID\|DATE`). |
| **Messages & My Response** | Submit `I'm Coming` / `Not Coming`; writes `studentStatus/{uid}` and syncs matching `studentAssignments`. |
| **Bus Status** | Live trip timeline stepper (`READY` → `STARTED` → `FIRST_STUDENT_PICKED` → `RUNNING_LATE` → `ROUTE_COMPLETED` → `REACHED_COLLEGE`). |
| **View Route** | Live ordered stops from `routes/{busNumber}` (with fallback stops) and highlights **"Your Stop"**. |
| **Notifications** | Live feed combining trip updates, bus alerts, and the student's reported issue status. |
| **Report an Issue** | Category chips (`Delay`, `Safety`, `Cleanliness`, `Route Change`, `Other`) saved directly to Firestore. |

### 🚌 Driver / Attender
| Feature | Description |
|---|---|
| **Live Location (Foreground Service)** | Persistent Android foreground service (`LocationTrackingService`) publishing GPS + smoothed speed every 4–8s, with overspeed badge (`> 45 km/h`). Stays ON across all Driver tabs. |
| **Student Boarding** | Grouped under **pickup stop headers**, live **search bar**, filter chips (`All`, `Waiting`, `Boarded`, `Absent`), atomic Firestore `WriteBatch` sync, **Undo**, and **QR Pass Verification** dialog (duplicate-scan safe). |
| **Student Messages** | Merges **all assigned students** (`studentAssignments`) with live `studentStatus` updates so every student's reply status is visible. |
| **Route & Stops** | Displays Admin-managed route stops synced live from Firestore. |
| **Update Trip Status** | Updates both `driverStatus/{busNumber}` and `buses` with clear success/error feedback. |
| **SOS / Emergency** | Alert type chips, details validation, attaches latest bus coordinates, and confirms before dialing `112`. |

### 🛡️ College Admin
| Feature | Description |
|---|---|
| **Live Command Center KPIs** | Real-time tiles for **Buses**, **Active SOS**, **Boarded / Total Students**, and **Open Issues**. |
| **Buses & Live Fleet** | View all buses, live GPS/speed/overspeed status, **Open in Maps**, and **+ Add New Bus** dialog. |
| **Students & Attendance** | Search bar, status chips, multi-bus filter chips, **+ Add Student** assignment, confirmation-guarded **Reset Day**, and **One-Tap CSV Export** (RFC 4180 safe). |
| **Manage Routes** | Add/remove ordered stops and publish directly to `routes/{busNumber}` (reflects live on Student & Driver apps). |
| **SOS Alerts** | Monotonic workflow (**Acknowledge → Resolve**) with coordinates link to Google Maps. |
| **Reported Issues** | Review student feedback with **Mark Reviewed → Resolve** actions. |

---

## 🗂️ Project Structure

```text
CollegeBusTracker/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   └── java/com/example/collegebustracker/
│       │       ├── MainActivity.kt                  # App entry, session restore & role router
│       │       ├── auth/LoginScreen.kt              # Firebase Auth + server-first profile loader
│       │       ├── data/DemoData.kt                 # Models, ETA/Haversine, speed, QR & CSV helpers
│       │       ├── location/LocationTrackingService.kt  # Foreground GPS service + StateFlow
│       │       ├── student/StudentScreens.kt        # 7 Student screens incl. QR Pass
│       │       ├── driver/DriverScreens.kt          # 6 Driver screens + QR verify & stop grouping
│       │       ├── admin/AdminScreens.kt            # Admin Command Center + CSV export
│       │       ├── util/QrCodeGenerator.kt          # Offline ZXing Bitmap generator
│       │       └── ui/
│       │           ├── components/CommonComponents.kt   # Shared Material 3 design components
│       │           └── theme/                       # App theme, colors & typography
│       └── test/java/com/example/collegebustracker/
│           └── DemoDataTest.kt                      # 12 JUnit unit tests
├── firestore.rules                                  # Deployed role-based security rules
├── firebase.json
├── .firebaserc
└── README.md
```

---

## 🗄️ Firestore Data Model

| Collection | Doc ID | Purpose |
|---|---|---|
| `users` | `{uid}` | User role (`STUDENT` \| `DRIVER` \| `ADMIN`), `email`, `fullName`, `busNumber`, `studentId`, `pickupStop` |
| `buses` | `{busDocId}` | Bus metadata, `driverStatus`, `latitude`, `longitude`, `speedKmh`, `locationTracking`, `locationUpdatedAt` |
| `studentAssignments` | `{docId}` | Assigned students, `pickupStop`, `response`, `boardingStatus` |
| `studentStatus` | `{uid}` | Live student `COMING` / `NOT_COMING` travel responses |
| `studentBoarding` | `{studentId}` | Separate attendance record kept in sync via Firestore `WriteBatch` |
| `driverStatus` | `{busNumber}` | Current trip status code and timestamp |
| `sosAlerts` | `{alertId}` | Driver emergency alerts (`ACTIVE` → `ACKNOWLEDGED` → `RESOLVED`) |
| `routes` | `{busNumber}` | Admin-managed ordered stop list |
| `issues` | `{issueId}` | Student-submitted issue reports (`OPEN` → `REVIEWED` → `RESOLVED`) |

### Security Model (`firestore.rules`)
- **Role-based access control** driven solely by admin-controlled `users/{uid}` profiles (or Auth custom claims).
- **Zero self-role escalation** (`users/{uid}` writes are `ADMIN`-only).
- **Bus-scoped isolation** (`isSameBus(busNumber)`) prevents cross-bus reads/writes by Drivers or Students.
- **Strict schema validation** on `create`, targeted changed-key validation on `update`, bounded ranges (`latitude`, `longitude`, `speedKmh 0..200`), monotonic status transitions, and **default-deny** for all other paths.

---

## 🚀 Getting Started

### Prerequisites
- **Android Studio** (with Kotlin & Android SDK Platform 37)
- **Android Emulator** (e.g., Pixel 9) or physical Android phone (Android 8.1+ / API 27+)
- **Firebase project** with **Authentication (Email/Password)** and **Cloud Firestore** enabled

### Setup Steps
1. **Clone the repository**
   ```bash
   git clone https://github.com/niranjanhm21/collegeBusTracking.git
   cd collegeBusTracking
   ```
2. **Connect Firebase**
   - Place your Firebase project's `google-services.json` inside `app/`.
   - *(Note: restrict your Firebase API key in Google Cloud Console before publishing to production.)*
3. **Create demo profiles in Firestore (`users/{uid}`)**
   - **Student**: `email`, `role: "STUDENT"`, `fullName`, `studentId: "STU001"`, `busNumber: "BUS001"`, `pickupStop`
   - **Driver**: `email`, `role: "DRIVER"`, `fullName`, `busNumber: "BUS001"`
   - **Admin**: `email`, `role: "ADMIN"`, `fullName`
4. **Deploy Security Rules** *(optional if using your own Firebase project)*
   ```bash
   npx -y firebase-tools@latest deploy --only firestore:rules
   ```
5. **Run in Android Studio**
   - Open the folder → wait for Gradle sync → select your emulator/device → press **Run ▶**.

---

## 🎬 Suggested College Demo Walkthrough

1. **Admin** logs in → checks KPI tiles → saves route stops under **Manage Routes** → inspects **Buses & Live Fleet**.
2. **Student** logs in → opens **Track My Bus** (ETA, distance, approaching alert, Google Maps link) → shows **QR Boarding Pass** → submits **I'm Coming** → files a test issue.
3. **Driver** logs in → verifies all 3 assigned students in **Student Messages** → turns ON **Live Location** (persistent notification stays ON while switching tabs!) → updates **Trip Status** → verifies QR pass or marks **BOARDED** in **Student Boarding** → sends a test **SOS Alert**.
4. **Admin** logs back in → **Acknowledges & Resolves** the SOS alert → **Resolves** the issue → exports **Attendance CSV** → optionally runs **Reset Day** for the next demo.

---

## ✅ Quality & Verification

| Check | Command | Result |
|---|---|---|
| Debug Build | `./gradlew assembleDebug` | **BUILD SUCCESSFUL** |
| Unit Tests | `./gradlew testDebugUnitTest` | **12 / 12 passed** (`DemoDataTest.kt`) |
| Android Lint | `./gradlew lintDebug` | **0 errors** |
| Firestore Rules | `firebase deploy --only firestore:rules` | **Compiled & released live** |

Unit tests cover: timestamp extraction, stale-location detection, relative time formatting, trip status display, response normalization, merging assigned students with live responses, friendly `PERMISSION_DENIED` messages, Haversine distance & ETA range, approaching-stop geofence, speed smoothing & overspeed detection, QR payload roundtrip/validation, and RFC 4180 CSV escaping.

---

## 🔮 Future Scope

- Embedded interactive map & route polylines (MapLibre or Google Maps SDK with billing enabled)
- Firebase Cloud Messaging (FCM) push notifications for approaching bus & SOS events
- Camera-based live QR scanner (CameraX + ML Kit) replacing the manual/demo verification dialog
- Multi-trip historical attendance collections (`trips/{tripId}/attendance/{studentUid}`) & analytics charts
- Optional ESP32 + GPS hardware ingestion for dedicated bus trackers

---

## ⚠️ Academic Prototype Disclaimer

CollegeBusTracker is an academic project demonstrating modern Android development, Kotlin/Jetpack Compose architecture, Firebase Authentication, real-time Cloud Firestore synchronization, foreground location services, role-based security rules, and practical transport workflows. It is not a certified emergency response system.

---

<p align="center">
  Made with ❤️ in Kotlin & Jetpack Compose • <strong>CollegeBusTracker</strong>
</p>
