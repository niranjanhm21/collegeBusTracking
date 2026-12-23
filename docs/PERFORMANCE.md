# Performance Optimizations — CollegeBusTracker 2.0

- **Bounded queries everywhere:** Replaced unbounded listeners with `.limit(50)` / `.limit(100)` on `buses`, `studentAssignments`, `studentStatus`, `sosAlerts`, `issues`, `busNotices`, and `auditLogs`.
- **Composite indexes defined** in [`firestore.indexes.json`](../firestore.indexes.json) for sorted bus-scoped and role-scoped queries.
- **GPS write throttling:** `GpsValidator` suppresses redundant Firestore writes when movement is `< 12 m` and elapsed time is `< 20 s`, reducing battery drain and Firestore write costs.
- **Lifecycle-safe listeners:** Every `DisposableEffect` detaches its `ListenerRegistration` on screen exit.
- **CameraX backpressure control:** `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST` prevents frame queuing during QR scanning.
- **Single-pass state derivations:** Search/filter/grouping run inside `remember(...)` blocks to prevent wasted recompositions.
