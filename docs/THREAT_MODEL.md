# Threat Model — CollegeBusTracker 2.0

| Threat | Impact | Mitigation |
|---|---|---|
| Forged/predictable QR pass (`CBT\|BUS\|ID\|DATE`) | Fake attendance | Replaced by 256-bit CSPRNG `CBT2.*` tokens issued server-side; SHA-256 hash stored in `qrPasses` |
| QR replay / screenshot sharing / double scan | Duplicate attendance | 2-minute TTL, active-trip binding, and atomic Firestore transaction marking `redeemed: true` |
| Student reading another bus's location or route | Privacy leak | `firestore.rules` restricts `buses`, `routes`, `driverStatus`, `trips`, `busNotices` to `isSameBus()` |
| Student reading private/medical SOS text | Sensitive data leak | `sosAlerts` read restricted to Admin & assigned Driver; students read sanitized `busNotices` |
| Self-role escalation (`STUDENT → ADMIN`) | Full compromise | `users/{uid}` writes are `ADMIN`-only; custom claims set only via `setUserRoleAndAssignment` |
| Driver updating another bus's GPS location | Spoofed tracking | `LocationTrackingService` ignores Intent bus IDs and verifies UID/role/assignment; rules enforce `driverUid`/`isSameBus` |
| GPS spoofing / impossible teleportation jumps | Misleading ETA | `GpsValidator` rejects accuracy `> 100 m` and implied speed `> 160 km/h` |
| Client tampering with audit trail | Lost accountability | `auditLogs` has `allow write: if false;` (Admin SDK append-only) |
| Sensitive local cache in cloud backup | Data exposure | `android:allowBackup="false"` + explicit exclusions in `backup_rules.xml` and `data_extraction_rules.xml` |
| Automated abuse / scripted API calls | Quota exhaustion | Firebase App Check integrated in monitoring mode (`PlayIntegrity` / `Debug`) |
