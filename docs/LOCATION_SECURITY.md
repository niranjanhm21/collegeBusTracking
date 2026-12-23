# Location Security — CollegeBusTracker 2.0

## Protections Implemented
- **Zero trust in Intent extras:** `LocationTrackingService.start(context)` accepts no bus ID/number; it resolves `users/{uid}` directly from Firestore using `FirebaseAuth.getInstance().currentUser`.
- **Assignment guard:** Stops immediately if `role != "DRIVER"`, bus is missing, or `buses.driverUid` points to another UID.
- **Live revocation listener:** Observes the assigned bus document and stops tracking automatically on reassignment, document removal, or ended `activeTripId`.
- **GPS sanity validator (`GpsValidator.kt`):**
  - Rejects `NaN`, `Infinity`, and out-of-range coordinates.
  - Rejects low-accuracy fixes (`> 100 m`).
  - Rejects physically impossible jumps (implied speed `> 160 km/h`).
  - Throttles redundant writes (`< 12 m` AND `< 20 s`).
- **Server-authoritative timestamps:** Uses `FieldValue.serverTimestamp()` for `locationUpdatedAt`.
- **Privacy-safe notifications:** Notification text shows no coordinates or student PII.
- **Honest freshness & ETA:** Classifies location as `FRESH` (`<= 60s`), `DELAYED` (`61–120s`), `STALE` (`> 120s`), `UNAVAILABLE`, or `STOPPED`. Hides ETA whenever location is stale or stop coordinates are missing.
- **No hardcoded demo fallback coordinates:** Removed Mumbai `DEFAULT_STOP_COORDINATES`.
