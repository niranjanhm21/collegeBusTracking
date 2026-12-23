# Privacy, App Check & Permissions — CollegeBusTracker 2.0

## Android Permissions
| Permission | Justification |
|---|---|
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | Driver live bus GPS sharing during active trips |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION` | Persistent location sharing when Driver switches tabs or minimizes app |
| `POST_NOTIFICATIONS` | Android 13+ foreground tracking notification |
| `CAMERA` (`required="false"`) | Driver CameraX + ML Kit QR pass scanning; no photos stored |

## Backup & Data Hygiene
- `android:allowBackup="false"` in `AndroidManifest.xml`.
- `backup_rules.xml` and `data_extraction_rules.xml` explicitly exclude `sharedpref`, `database`, `file`, and `root` from cloud backup and device transfer.
- `friendlyFirestoreError()` suppresses raw internal exception text and paths from user-facing UI.
- Notifications omit coordinates and student names.

## Firebase App Check
- `AppCheckInitializer.kt` initializes **Play Integrity** in release builds and **DebugAppCheckProviderFactory** in debug builds.
- Default mode is **monitoring** (`ENFORCE_APP_CHECK=false` in Cloud Functions). Enable enforcement **only after** registering your SHA-256 certificate in Firebase Console and validating real traffic.
