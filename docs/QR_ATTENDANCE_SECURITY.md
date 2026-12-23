# Secure QR Attendance — CollegeBusTracker 2.0

## End-to-End Flow

```mermaid
sequenceDiagram
    participant S as Student App
    participant CF as Cloud Functions (asia-south1)
    participant DB as Cloud Firestore
    participant D as Driver App (CameraX + ML Kit)

    S->>CF: issueQrBoardingPass()
    CF->>DB: Verify role, assignment & ACTIVE trip
    CF->>DB: Store SHA-256(token) in qrPasses (TTL 2 min)
    CF-->>S: Return opaque CBT2.* token
    S->>S: Render QR via ZXing (no secrets in APK)
    D->>D: Scan QR with CameraX + ML Kit
    D->>CF: redeemQrBoardingPass(token)
    CF->>DB: Atomic Transaction (check unredeemed, unexpired, bus, trip, driver)
    CF->>DB: Mark redeemed + write studentBoarding + studentAssignments + auditLogs
    CF-->>D: ACCEPTED (Student Name, ID, BOARDED)
```

## Security Properties
- **No signing secrets in APK.**
- **Raw token never stored in Firestore** (only SHA-256 hex digest).
- **Short-lived (2 min)**, **trip-bound**, **single-use**, **replay-protected**, **concurrent-safe**.
- **Manual fallback** submits the token to the exact same `redeemQrBoardingPass` Cloud Function — it can never bypass validation.
- **UI states**: `READY`, `SCANNING`, `VALIDATING`, `ACCEPTED`, `REJECTED`, `EXPIRED`.
