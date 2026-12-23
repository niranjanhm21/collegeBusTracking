# Deployment & Release Runbook — CollegeBusTracker 2.0

> **Production actions below require explicit project-owner approval. None have been executed automatically on branch `security-upgrade`.**

## Pre-Deployment Checklist
1. Review `git diff master..security-upgrade`.
2. Ensure all `users/{uid}` profiles have `role`, `busNumber` (for `STUDENT`/`DRIVER`), and `studentId` (for `STUDENT`).
3. Verify route stops in `routes/{busNumber}` include valid `latitude`/`longitude` coordinates so Student ETA displays accurately.
4. Register your Android app's **SHA-256 certificate** in **Firebase Console → App Check** (Play Integrity) and verify monitoring metrics before enabling enforcement.
5. Keep Google Cloud API key restrictions set to package `com.example.collegebustracker` + SHA-1.

## Production Commands (Run Only After Owner Approval)
```bash
# 1. Deploy Firestore indexes & hardened security rules
npx firebase-tools deploy --only firestore:indexes,firestore:rules --project collegebustracker-521ce

# 2. Deploy Cloud Functions backend (requires Blaze plan)
cd functions && npm install && npm run build && cd ..
npx firebase-tools deploy --only functions --project collegebustracker-521ce

# 3. Assign authoritative custom claims (after functions deploy)
# Call setUserRoleAndAssignment from Admin session

# 4. Enable App Check enforcement ONLY after monitoring shows clean traffic
# Set ENFORCE_APP_CHECK=true in Cloud Functions environment and redeploy
```

## Rollback Plan
- **Rules rollback:** Restore previous rules version from **Firebase Console → Firestore → Rules → History** or redeploy from `master`.
- **App rollback:** Checkout `master` (`f091b04`) and rebuild.
