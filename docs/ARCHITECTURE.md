# Architecture — CollegeBusTracker 2.0

## Layers

```text
Compose UI (auth/, student/, driver/, admin/, attendance/, ui/)
        │
Repositories (data/repository/, attendance/QrAttendanceRepository.kt)
        │
Domain Logic & Validators (domain/Models.kt, location/GpsValidator.kt, data/DemoData.kt)
        │
Security & Services (security/AppCheckInitializer.kt, location/LocationTrackingService.kt)
        │
Firebase Platform (Auth, Cloud Firestore, Cloud Functions v2, App Check)
```

## Key Architectural Decisions
- **Bounded Listeners**: `BusRepository`, `AttendanceRepository`, and `AdminRepository` scope queries by `busNumber`/`studentUid` and apply `.limit()`.
- **Backend Authority**: Privileged mutations (`startTrip`, `endTrip`, `issueQrBoardingPass`, `redeemQrBoardingPass`, `setUserRoleAndAssignment`) live in `functions/src/index.ts` with atomic Firestore transactions and immutable `auditLogs`.
- **Foreground Telemetry Service**: `LocationTrackingService` verifies driver UID, role, assigned bus, and revocation independently of Intent extras.
- **No Fabricated Demo Data**: `parseRouteStops()` preserves missing coordinates as `null` rather than assigning hardcoded coordinates.
- **Cohesive Material 3 Design System**: Light & Dark palettes in `ui/theme/` and reusable cards/banners/pills in `ui/components/CommonComponents.kt`.
