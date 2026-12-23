# Testing Strategy & Verification — CollegeBusTracker 2.0

## Test Suites
1. **Android Unit Tests (`app/src/test/`)**:
   - `DemoDataTest.kt`: timestamp parsing, stale threshold, relative time, trip status display, response normalization, student response merge, structured/legacy route stop parsing, ETA suppression on stale/invalid data, Haversine distance, speed smoothing/overspeed, RFC 4180 CSV escaping, safe error formatting.
   - `GpsValidatorTest.kt`: coordinate validation, unauthorized/inactive trip rejection, poor accuracy (`> 100 m`), impossible jumps (`> 160 km/h`), write throttling (`< 12 m && < 20 s`), all 5 `LocationFreshness` states.
2. **Cloud Functions Backend Tests (`functions/test/core.test.ts`)**:
   - CSPRNG token entropy & SHA-256 hashing, rejection of legacy predictable tokens, issuance checks, redemption expiry/replay/forged/wrong-bus/wrong-trip/ended-trip checks, **concurrent double-redemption**, trip lifecycle transitions, and strict ADMIN-only role assignment.
3. **Firestore Security Rules Tests (`rules-tests/firestore.rules.test.js`)**:
   - Unauthenticated denials, cross-bus read/write denials, self-role escalation denial, SOS/audit privacy, telemetry range bounds, backend-only write lock-down (`trips`, `qrPasses`, `auditLogs`), Admin permitted operations.
4. **Android Lint (`lintDebug`)**: static analysis of manifests, permissions, Compose APIs, resources, and compatibility.
5. **CI Workflow**: [`.github/workflows/android.yml`](../.github/workflows/android.yml).

## Commands
```bash
# Android
gradlew.bat assembleDebug testDebugUnitTest lintDebug --no-daemon

# Cloud Functions
cd functions && npm install && npm run build && npm test

# Firestore Rules (requires Firebase Emulator Suite + Java)
cd rules-tests && npm install && npm test
```
