import * as crypto from "crypto";

export type UserRole = "STUDENT" | "DRIVER" | "ADMIN";
export type TripStatus = "ACTIVE" | "COMPLETED" | "CANCELLED";

export const QR_TOKEN_TTL_MS = 2 * 60 * 1000; // 2 minutes short-lived pass
export const QR_TOKEN_PREFIX = "CBT2.";
export const ALLOWED_ROLES: ReadonlyArray<UserRole> = ["STUDENT", "DRIVER", "ADMIN"];

export interface CallerIdentity {
  uid: string;
  role: UserRole | null;
  busNumber: string;
  studentId: string;
}

export interface QrPassRecord {
  tokenHash: string;
  studentUid: string;
  studentId: string;
  studentName: string;
  busNumber: string;
  tripId: string;
  pickupStop: string;
  issuedAtMs: number;
  expiresAtMs: number;
  redeemed: boolean;
  redeemedAtMs?: number;
  redeemedByUid?: string;
}

export interface TripRecord {
  tripId: string;
  busNumber: string;
  driverUid: string;
  status: TripStatus;
  startedAtMs: number;
  endedAtMs?: number;
}

export interface DomainError {
  code:
    | "unauthenticated"
    | "permission-denied"
    | "failed-precondition"
    | "invalid-argument"
    | "not-found"
    | "already-exists"
    | "deadline-exceeded";
  message: string;
}

export type Result<T> = { ok: true; value: T } | { ok: false; error: DomainError };

export function generateOpaqueQrToken(bytes = 32): string {
  const random = crypto.randomBytes(bytes).toString("base64url");
  return `${QR_TOKEN_PREFIX}${random}`;
}

export function hashQrToken(rawToken: string): string {
  return crypto.createHash("sha256").update(rawToken.trim()).digest("hex");
}

export function isValidQrTokenFormat(rawToken: unknown): rawToken is string {
  if (typeof rawToken !== "string") return false;
  const trimmed = rawToken.trim();
  // Prefix + at least 32 chars of base64url entropy (prevents predictable strings like CBT|BUS001|STU001|date)
  return /^CBT2\.[A-Za-z0-9_-]{32,128}$/.test(trimmed);
}

export function validateCanIssueQrPass(params: {
  caller: CallerIdentity | null;
  trip: TripRecord | null;
  assignmentBusNumber: string | null;
}): Result<void> {
  const { caller, trip, assignmentBusNumber } = params;
  if (!caller || !caller.uid) {
    return { ok: false, error: { code: "unauthenticated", message: "Authentication required." } };
  }
  if (caller.role !== "STUDENT") {
    return { ok: false, error: { code: "permission-denied", message: "Only students can request a boarding pass." } };
  }
  if (!caller.busNumber || !assignmentBusNumber || caller.busNumber !== assignmentBusNumber) {
    return { ok: false, error: { code: "permission-denied", message: "Student is not assigned to this bus." } };
  }
  if (!trip || trip.status !== "ACTIVE" || trip.busNumber !== caller.busNumber) {
    return { ok: false, error: { code: "failed-precondition", message: "No active trip for your assigned bus." } };
  }
  return { ok: true, value: undefined };
}

export function validateQrRedemption(params: {
  caller: CallerIdentity | null;
  rawToken: unknown;
  pass: QrPassRecord | null;
  trip: TripRecord | null;
  nowMs: number;
}): Result<QrPassRecord> {
  const { caller, rawToken, pass, trip, nowMs } = params;

  if (!caller || !caller.uid) {
    return { ok: false, error: { code: "unauthenticated", message: "Authentication required." } };
  }
  if (caller.role !== "DRIVER" && caller.role !== "ADMIN") {
    return { ok: false, error: { code: "permission-denied", message: "Only an assigned driver can verify passes." } };
  }
  if (!isValidQrTokenFormat(rawToken)) {
    return { ok: false, error: { code: "invalid-argument", message: "Invalid or unsupported QR pass format." } };
  }
  if (!pass) {
    return { ok: false, error: { code: "not-found", message: "Boarding pass not found or forged." } };
  }
  if (caller.role === "DRIVER" && caller.busNumber !== pass.busNumber) {
    return { ok: false, error: { code: "permission-denied", message: "Pass belongs to a different bus." } };
  }
  if (pass.redeemed) {
    return { ok: false, error: { code: "already-exists", message: "Boarding pass has already been used." } };
  }
  if (nowMs > pass.expiresAtMs) {
    return { ok: false, error: { code: "deadline-exceeded", message: "Boarding pass has expired." } };
  }
  if (!trip || trip.status !== "ACTIVE") {
    return { ok: false, error: { code: "failed-precondition", message: "Trip is no longer active." } };
  }
  if (trip.tripId !== pass.tripId || trip.busNumber !== pass.busNumber) {
    return { ok: false, error: { code: "failed-precondition", message: "Pass does not match the active trip." } };
  }
  if (caller.role === "DRIVER" && trip.driverUid && trip.driverUid !== caller.uid) {
    return { ok: false, error: { code: "permission-denied", message: "Driver is not assigned to this active trip." } };
  }
  return { ok: true, value: pass };
}

export function validateStartTrip(params: {
  caller: CallerIdentity | null;
  busNumber: string;
  busDriverUid: string | null;
  existingActiveTripId: string | null;
}): Result<void> {
  const { caller, busNumber, busDriverUid, existingActiveTripId } = params;
  if (!caller || !caller.uid) {
    return { ok: false, error: { code: "unauthenticated", message: "Authentication required." } };
  }
  if (caller.role !== "DRIVER" && caller.role !== "ADMIN") {
    return { ok: false, error: { code: "permission-denied", message: "Only an assigned driver or admin can start a trip." } };
  }
  if (!busNumber.trim()) {
    return { ok: false, error: { code: "invalid-argument", message: "Bus number is required." } };
  }
  if (caller.role === "DRIVER") {
    if (caller.busNumber !== busNumber) {
      return { ok: false, error: { code: "permission-denied", message: "Driver is not assigned to this bus." } };
    }
    if (busDriverUid && busDriverUid !== caller.uid) {
      return { ok: false, error: { code: "permission-denied", message: "Bus is assigned to a different driver." } };
    }
  }
  if (existingActiveTripId) {
    return { ok: false, error: { code: "already-exists", message: "An active trip is already running for this bus." } };
  }
  return { ok: true, value: undefined };
}

export function validateEndTrip(params: {
  caller: CallerIdentity | null;
  trip: TripRecord | null;
}): Result<void> {
  const { caller, trip } = params;
  if (!caller || !caller.uid) {
    return { ok: false, error: { code: "unauthenticated", message: "Authentication required." } };
  }
  if (caller.role !== "DRIVER" && caller.role !== "ADMIN") {
    return { ok: false, error: { code: "permission-denied", message: "Only an assigned driver or admin can end a trip." } };
  }
  if (!trip) {
    return { ok: false, error: { code: "not-found", message: "Trip not found." } };
  }
  if (trip.status !== "ACTIVE") {
    return { ok: false, error: { code: "failed-precondition", message: "Trip is not currently active." } };
  }
  if (caller.role === "DRIVER" && (caller.busNumber !== trip.busNumber || (trip.driverUid && trip.driverUid !== caller.uid))) {
    return { ok: false, error: { code: "permission-denied", message: "Not authorized to end this trip." } };
  }
  return { ok: true, value: undefined };
}

export function validateRoleAssignment(params: {
  caller: CallerIdentity | null;
  targetUid: unknown;
  role: unknown;
  busNumber: unknown;
}): Result<{ targetUid: string; role: UserRole; busNumber: string }> {
  const { caller, targetUid, role, busNumber } = params;
  if (!caller || !caller.uid) {
    return { ok: false, error: { code: "unauthenticated", message: "Authentication required." } };
  }
  if (caller.role !== "ADMIN") {
    return { ok: false, error: { code: "permission-denied", message: "Admin privilege required." } };
  }
  if (typeof targetUid !== "string" || targetUid.trim().length === 0) {
    return { ok: false, error: { code: "invalid-argument", message: "targetUid is required." } };
  }
  if (typeof role !== "string" || !ALLOWED_ROLES.includes(role as UserRole)) {
    return { ok: false, error: { code: "invalid-argument", message: "role must be STUDENT, DRIVER, or ADMIN." } };
  }
  const normalizedBus = typeof busNumber === "string" ? busNumber.trim().toUpperCase() : "";
  if ((role === "STUDENT" || role === "DRIVER") && normalizedBus.length === 0) {
    return { ok: false, error: { code: "invalid-argument", message: "busNumber is required for STUDENT and DRIVER roles." } };
  }
  return {
    ok: true,
    value: {
      targetUid: targetUid.trim(),
      role: role as UserRole,
      busNumber: normalizedBus
    }
  };
}

/**
 * In-memory atomic redemption simulator used by concurrency/replay unit tests.
 * Mirrors the exact Firestore transaction executed in functions/src/index.ts.
 */
export function redeemInMemoryAtomic(
  passes: Map<string, QrPassRecord>,
  trips: Map<string, TripRecord>,
  caller: CallerIdentity | null,
  rawToken: unknown,
  nowMs: number
): Result<{ studentId: string; studentName: string; busNumber: string; tripId: string }> {
  if (!isValidQrTokenFormat(rawToken)) {
    return { ok: false, error: { code: "invalid-argument", message: "Invalid or unsupported QR pass format." } };
  }
  const hash = hashQrToken(rawToken);
  const pass = passes.get(hash) ?? null;
  const trip = pass ? (trips.get(pass.tripId) ?? null) : null;

  const check = validateQrRedemption({ caller, rawToken, pass, trip, nowMs });
  if (!check.ok) return check;

  // Atomic commit (mutates pass before returning)
  passes.set(hash, {
    ...check.value,
    redeemed: true,
    redeemedAtMs: nowMs,
    redeemedByUid: caller!.uid
  });

  return {
    ok: true,
    value: {
      studentId: check.value.studentId,
      studentName: check.value.studentName,
      busNumber: check.value.busNumber,
      tripId: check.value.tripId
    }
  };
}
