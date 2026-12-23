import * as admin from "firebase-admin";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import {
  ALLOWED_ROLES,
  CallerIdentity,
  QR_TOKEN_TTL_MS,
  QrPassRecord,
  TripRecord,
  UserRole,
  generateOpaqueQrToken,
  hashQrToken,
  isValidQrTokenFormat,
  validateCanIssueQrPass,
  validateEndTrip,
  validateQrRedemption,
  validateRoleAssignment,
  validateStartTrip
} from "./core";

admin.initializeApp();
const db = admin.firestore();

// Keep App Check in monitoring mode until verified in production (toggle via env var).
const ENFORCE_APP_CHECK = process.env.ENFORCE_APP_CHECK === "true";

async function resolveCaller(auth: { uid: string; token: Record<string, unknown> } | undefined): Promise<CallerIdentity> {
  if (!auth?.uid) {
    throw new HttpsError("unauthenticated", "Please sign in first.");
  }
  const userSnap = await db.collection("users").doc(auth.uid).get();
  const profile = userSnap.exists ? userSnap.data() ?? {} : {};
  const claimRole = typeof auth.token.role === "string" ? auth.token.role : null;
  const profileRole = typeof profile.role === "string" ? profile.role : null;
  const rawRole = (claimRole ?? profileRole ?? "").toUpperCase();
  const role: UserRole | null = ALLOWED_ROLES.includes(rawRole as UserRole) ? (rawRole as UserRole) : null;
  const busNumber = String(auth.token.busNumber ?? profile.busNumber ?? "").trim().toUpperCase();
  const studentId = String(auth.token.studentId ?? profile.studentId ?? "").trim().toUpperCase();
  return { uid: auth.uid, role, busNumber, studentId };
}

function throwDomainError(error: { code: string; message: string }): never {
  throw new HttpsError(error.code as any, error.message);
}

async function writeAuditLog(
  txOrDb: admin.firestore.Transaction | admin.firestore.Firestore,
  entry: {
    action: string;
    actorUid: string;
    actorRole: string;
    busNumber?: string;
    tripId?: string;
    targetId?: string;
    outcome: "SUCCESS" | "DENIED";
    details?: string;
  }
) {
  const ref = db.collection("auditLogs").doc();
  const payload = {
    ...entry,
    createdAt: admin.firestore.FieldValue.serverTimestamp()
  };
  if ("set" in txOrDb && typeof (txOrDb as admin.firestore.Transaction).set === "function") {
    (txOrDb as admin.firestore.Transaction).set(ref, payload);
  } else {
    await ref.set(payload);
  }
}

export const startTrip = onCall(
  { enforceAppCheck: ENFORCE_APP_CHECK, region: "asia-south1" },
  async (request) => {
    const caller = await resolveCaller(request.auth as any);
    const busNumber = String(request.data?.busNumber ?? caller.busNumber ?? "").trim().toUpperCase();

    const busQuery = await db.collection("buses").where("busNumber", "==", busNumber).limit(1).get();
    if (busQuery.empty) {
      throw new HttpsError("not-found", `Bus ${busNumber} not found.`);
    }
    const busDoc = busQuery.docs[0];
    const busData = busDoc.data();

    const check = validateStartTrip({
      caller,
      busNumber,
      busDriverUid: typeof busData.driverUid === "string" && busData.driverUid.length > 0 ? busData.driverUid : null,
      existingActiveTripId: typeof busData.activeTripId === "string" && busData.activeTripId.length > 0 ? busData.activeTripId : null
    });
    if (!check.ok) throwDomainError(check.error);

    const tripRef = db.collection("trips").doc();
    const statusRef = db.collection("driverStatus").doc(busNumber);

    await db.runTransaction(async (tx) => {
      const freshBus = await tx.get(busDoc.ref);
      if (freshBus.data()?.activeTripId) {
        throw new HttpsError("already-exists", "An active trip is already running for this bus.");
      }
      tx.set(tripRef, {
        tripId: tripRef.id,
        busNumber,
        driverUid: caller.uid,
        status: "ACTIVE",
        startedAt: admin.firestore.FieldValue.serverTimestamp()
      });
      tx.update(busDoc.ref, {
        activeTripId: tripRef.id,
        driverStatus: "STARTED",
        locationTracking: true
      });
      tx.set(statusRef, {
        busNumber,
        status: "STARTED",
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
      await writeAuditLog(tx, {
        action: "TRIP_STARTED",
        actorUid: caller.uid,
        actorRole: caller.role ?? "UNKNOWN",
        busNumber,
        tripId: tripRef.id,
        outcome: "SUCCESS"
      });
    });

    return { tripId: tripRef.id, busNumber, status: "ACTIVE" };
  }
);

export const endTrip = onCall(
  { enforceAppCheck: ENFORCE_APP_CHECK, region: "asia-south1" },
  async (request) => {
    const caller = await resolveCaller(request.auth as any);
    const tripId = String(request.data?.tripId ?? "").trim();
    if (!tripId) throw new HttpsError("invalid-argument", "tripId is required.");

    const tripRef = db.collection("trips").doc(tripId);
    const tripSnap = await tripRef.get();
    const tripData = tripSnap.exists ? tripSnap.data() : null;
    const tripRecord: TripRecord | null = tripData
      ? {
          tripId: tripRef.id,
          busNumber: String(tripData.busNumber ?? ""),
          driverUid: String(tripData.driverUid ?? ""),
          status: tripData.status,
          startedAtMs: tripData.startedAt?.toMillis?.() ?? 0
        }
      : null;

    const check = validateEndTrip({ caller, trip: tripRecord });
    if (!check.ok) throwDomainError(check.error);

    const busNumber = tripRecord!.busNumber;
    const busQuery = await db.collection("buses").where("busNumber", "==", busNumber).limit(1).get();
    const statusRef = db.collection("driverStatus").doc(busNumber);

    await db.runTransaction(async (tx) => {
      const freshTrip = await tx.get(tripRef);
      if (freshTrip.data()?.status !== "ACTIVE") {
        throw new HttpsError("failed-precondition", "Trip is already ended.");
      }
      tx.update(tripRef, {
        status: "COMPLETED",
        endedAt: admin.firestore.FieldValue.serverTimestamp()
      });
      if (!busQuery.empty) {
        tx.update(busQuery.docs[0].ref, {
          activeTripId: admin.firestore.FieldValue.delete(),
          driverStatus: "ROUTE_COMPLETED",
          locationTracking: false
        });
      }
      tx.set(statusRef, {
        busNumber,
        status: "ROUTE_COMPLETED",
        updatedAt: admin.firestore.FieldValue.serverTimestamp()
      });
      await writeAuditLog(tx, {
        action: "TRIP_ENDED",
        actorUid: caller.uid,
        actorRole: caller.role ?? "UNKNOWN",
        busNumber,
        tripId,
        outcome: "SUCCESS"
      });
    });

    return { tripId, busNumber, status: "COMPLETED" };
  }
);

export const issueQrBoardingPass = onCall(
  { enforceAppCheck: ENFORCE_APP_CHECK, region: "asia-south1" },
  async (request) => {
    const caller = await resolveCaller(request.auth as any);

    const assignmentSnap = await db
      .collection("studentAssignments")
      .where("busNumber", "==", caller.busNumber)
      .where("studentId", "==", caller.studentId)
      .limit(1)
      .get();

    const assignmentDoc = assignmentSnap.empty ? null : assignmentSnap.docs[0];
    const assignmentData = assignmentDoc?.data() ?? null;

    const tripSnap = await db
      .collection("trips")
      .where("busNumber", "==", caller.busNumber)
      .where("status", "==", "ACTIVE")
      .limit(1)
      .get();

    const tripDoc = tripSnap.empty ? null : tripSnap.docs[0];
    const tripData = tripDoc?.data() ?? null;
    const tripRecord: TripRecord | null = tripDoc && tripData
      ? {
          tripId: tripDoc.id,
          busNumber: String(tripData.busNumber ?? ""),
          driverUid: String(tripData.driverUid ?? ""),
          status: tripData.status,
          startedAtMs: tripData.startedAt?.toMillis?.() ?? 0
        }
      : null;

    const check = validateCanIssueQrPass({
      caller,
      trip: tripRecord,
      assignmentBusNumber: assignmentData ? String(assignmentData.busNumber ?? "") : null
    });
    if (!check.ok) throwDomainError(check.error);

    const rawToken = generateOpaqueQrToken();
    const tokenHash = hashQrToken(rawToken);
    const nowMs = Date.now();
    const expiresAtMs = nowMs + QR_TOKEN_TTL_MS;

    await db.collection("qrPasses").doc(tokenHash).set({
      tokenHash,
      studentUid: caller.uid,
      studentId: caller.studentId,
      studentName: String(assignmentData!.studentName ?? "Student"),
      busNumber: caller.busNumber,
      tripId: tripRecord!.tripId,
      pickupStop: String(assignmentData!.pickupStop ?? "").trim(),
      issuedAt: admin.firestore.FieldValue.serverTimestamp(),
      expiresAt: admin.firestore.Timestamp.fromMillis(expiresAtMs),
      redeemed: false
    });

    await writeAuditLog(db, {
      action: "QR_PASS_ISSUED",
      actorUid: caller.uid,
      actorRole: caller.role ?? "STUDENT",
      busNumber: caller.busNumber,
      tripId: tripRecord!.tripId,
      targetId: caller.studentId,
      outcome: "SUCCESS"
    });

    // Raw opaque token is returned ONLY to the owning student — never persisted in plaintext.
    return {
      token: rawToken,
      expiresAtMs,
      ttlSeconds: Math.floor(QR_TOKEN_TTL_MS / 1000),
      busNumber: caller.busNumber,
      tripId: tripRecord!.tripId
    };
  }
);

export const redeemQrBoardingPass = onCall(
  { enforceAppCheck: ENFORCE_APP_CHECK, region: "asia-south1" },
  async (request) => {
    const caller = await resolveCaller(request.auth as any);
    const rawToken = request.data?.token;
    if (!isValidQrTokenFormat(rawToken)) {
      throw new HttpsError("invalid-argument", "Invalid or unsupported QR pass format.");
    }

    const tokenHash = hashQrToken(rawToken);
    const passRef = db.collection("qrPasses").doc(tokenHash);
    const nowMs = Date.now();

    const result = await db.runTransaction(async (tx) => {
      const passSnap = await tx.get(passRef);
      const passData = passSnap.exists ? passSnap.data() : null;
      const passRecord: QrPassRecord | null = passData
        ? {
            tokenHash,
            studentUid: String(passData.studentUid ?? ""),
            studentId: String(passData.studentId ?? ""),
            studentName: String(passData.studentName ?? "Student"),
            busNumber: String(passData.busNumber ?? ""),
            tripId: String(passData.tripId ?? ""),
            pickupStop: String(passData.pickupStop ?? ""),
            issuedAtMs: passData.issuedAt?.toMillis?.() ?? 0,
            expiresAtMs: passData.expiresAt?.toMillis?.() ?? 0,
            redeemed: passData.redeemed === true
          }
        : null;

      let tripRecord: TripRecord | null = null;
      if (passRecord?.tripId) {
        const tripSnap = await tx.get(db.collection("trips").doc(passRecord.tripId));
        if (tripSnap.exists) {
          const td = tripSnap.data()!;
          tripRecord = {
            tripId: tripSnap.id,
            busNumber: String(td.busNumber ?? ""),
            driverUid: String(td.driverUid ?? ""),
            status: td.status,
            startedAtMs: td.startedAt?.toMillis?.() ?? 0
          };
        }
      }

      const check = validateQrRedemption({
        caller,
        rawToken,
        pass: passRecord,
        trip: tripRecord,
        nowMs
      });
      if (!check.ok) throwDomainError(check.error);

      const validPass = check.value;

      // 1. Atomically mark QR pass redeemed (prevents replay & concurrent double-redemption)
      tx.update(passRef, {
        redeemed: true,
        redeemedAt: admin.firestore.FieldValue.serverTimestamp(),
        redeemedByUid: caller.uid
      });

      // 2. Write authoritative boarding record with server timestamp
      const boardingRef = db.collection("studentBoarding").doc(validPass.studentId);
      tx.set(boardingRef, {
        studentId: validPass.studentId,
        studentUid: validPass.studentUid,
        studentName: validPass.studentName,
        busNumber: validPass.busNumber,
        pickupStop: validPass.pickupStop,
        tripId: validPass.tripId,
        status: "BOARDED",
        verificationMethod: "QR_BACKEND",
        verifiedByUid: caller.uid,
        timestamp: admin.firestore.FieldValue.serverTimestamp()
      });

      // 3. Update assignment status for dashboard visibility
      const assignQuery = await db
        .collection("studentAssignments")
        .where("busNumber", "==", validPass.busNumber)
        .where("studentId", "==", validPass.studentId)
        .limit(1)
        .get();
      if (!assignQuery.empty) {
        tx.update(assignQuery.docs[0].ref, {
          boardingStatus: "BOARDED"
        });
      }

      // 4. Immutable audit log
      await writeAuditLog(tx, {
        action: "QR_PASS_REDEEMED",
        actorUid: caller.uid,
        actorRole: caller.role ?? "DRIVER",
        busNumber: validPass.busNumber,
        tripId: validPass.tripId,
        targetId: validPass.studentId,
        outcome: "SUCCESS"
      });

      return {
        studentId: validPass.studentId,
        studentName: validPass.studentName,
        busNumber: validPass.busNumber,
        tripId: validPass.tripId,
        status: "BOARDED",
        verificationMethod: "QR_BACKEND"
      };
    });

    return result;
  }
);

export const setUserRoleAndAssignment = onCall(
  { enforceAppCheck: ENFORCE_APP_CHECK, region: "asia-south1" },
  async (request) => {
    const caller = await resolveCaller(request.auth as any);
    const check = validateRoleAssignment({
      caller,
      targetUid: request.data?.targetUid,
      role: request.data?.role,
      busNumber: request.data?.busNumber
    });
    if (!check.ok) throwDomainError(check.error);

    const { targetUid, role, busNumber } = check.value;
    const studentId = typeof request.data?.studentId === "string" ? request.data.studentId.trim().toUpperCase() : "";

    await admin.auth().setCustomUserClaims(targetUid, {
      role,
      busNumber: busNumber || null,
      studentId: studentId || null
    });

    await db.collection("users").doc(targetUid).set(
      {
        role,
        ...(busNumber ? { busNumber } : {}),
        ...(studentId ? { studentId } : {})
      },
      { merge: true }
    );

    await writeAuditLog(db, {
      action: "USER_ROLE_UPDATED",
      actorUid: caller.uid,
      actorRole: "ADMIN",
      busNumber,
      targetId: targetUid,
      outcome: "SUCCESS",
      details: `role=${role}`
    });

    return { targetUid, role, busNumber, studentId };
  }
);
