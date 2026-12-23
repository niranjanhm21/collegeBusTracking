import {
  CallerIdentity,
  QR_TOKEN_TTL_MS,
  QrPassRecord,
  TripRecord,
  generateOpaqueQrToken,
  hashQrToken,
  isValidQrTokenFormat,
  redeemInMemoryAtomic,
  validateCanIssueQrPass,
  validateEndTrip,
  validateRoleAssignment,
  validateStartTrip
} from "../src/core";

const student1: CallerIdentity = { uid: "stu-uid-1", role: "STUDENT", busNumber: "BUS001", studentId: "STU001" };
const driver1: CallerIdentity = { uid: "drv-uid-1", role: "DRIVER", busNumber: "BUS001", studentId: "" };
const driver2: CallerIdentity = { uid: "drv-uid-2", role: "DRIVER", busNumber: "BUS002", studentId: "" };
const admin1: CallerIdentity = { uid: "adm-uid-1", role: "ADMIN", busNumber: "", studentId: "" };

function makeActiveTrip(overrides: Partial<TripRecord> = {}): TripRecord {
  return {
    tripId: "trip-101",
    busNumber: "BUS001",
    driverUid: "drv-uid-1",
    status: "ACTIVE",
    startedAtMs: 1_000,
    ...overrides
  };
}

describe("Secure QR token issuance & cryptography", () => {
  test("generates opaque high-entropy tokens and stores only SHA-256 hash", () => {
    const t1 = generateOpaqueQrToken();
    const t2 = generateOpaqueQrToken();
    expect(t1).not.toEqual(t2);
    expect(isValidQrTokenFormat(t1)).toBe(true);
    expect(hashQrToken(t1)).toMatch(/^[a-f0-9]{64}$/);
    expect(hashQrToken(t1)).not.toContain("BUS001");
    expect(hashQrToken(t1)).not.toContain("STU001");
  });

  test("rejects predictable legacy QR strings", () => {
    expect(isValidQrTokenFormat("CBT|BUS001|STU001|2026-12-23")).toBe(false);
    expect(isValidQrTokenFormat("CBT2.short")).toBe(false);
    expect(isValidQrTokenFormat("")).toBe(false);
    expect(isValidQrTokenFormat(null)).toBe(false);
  });

  test("issuance validates role, assignment, and active trip", () => {
    expect(validateCanIssueQrPass({ caller: null, trip: makeActiveTrip(), assignmentBusNumber: "BUS001" }).ok).toBe(false);
    expect(validateCanIssueQrPass({ caller: driver1, trip: makeActiveTrip(), assignmentBusNumber: "BUS001" }).ok).toBe(false);
    expect(validateCanIssueQrPass({ caller: student1, trip: makeActiveTrip(), assignmentBusNumber: "BUS002" }).ok).toBe(false);
    expect(validateCanIssueQrPass({ caller: student1, trip: null, assignmentBusNumber: "BUS001" }).ok).toBe(false);
    expect(validateCanIssueQrPass({ caller: student1, trip: makeActiveTrip({ status: "COMPLETED" }), assignmentBusNumber: "BUS001" }).ok).toBe(false);
    expect(validateCanIssueQrPass({ caller: student1, trip: makeActiveTrip(), assignmentBusNumber: "BUS001" }).ok).toBe(true);
  });
});

describe("QR redemption security (expiry, replay, concurrency, wrong bus/trip)", () => {
  function seedValidPass(nowMs = 10_000) {
    const rawToken = generateOpaqueQrToken();
    const tokenHash = hashQrToken(rawToken);
    const passes = new Map<string, QrPassRecord>();
    const trips = new Map<string, TripRecord>();
    const trip = makeActiveTrip();
    trips.set(trip.tripId, trip);
    passes.set(tokenHash, {
      tokenHash,
      studentUid: student1.uid,
      studentId: student1.studentId,
      studentName: "Student One",
      busNumber: "BUS001",
      tripId: trip.tripId,
      pickupStop: "Village Junction",
      issuedAtMs: nowMs,
      expiresAtMs: nowMs + QR_TOKEN_TTL_MS,
      redeemed: false
    });
    return { rawToken, passes, trips, nowMs };
  }

  test("accepts valid pass once and blocks replay", () => {
    const { rawToken, passes, trips, nowMs } = seedValidPass();
    const first = redeemInMemoryAtomic(passes, trips, driver1, rawToken, nowMs + 1_000);
    expect(first.ok).toBe(true);

    const replay = redeemInMemoryAtomic(passes, trips, driver1, rawToken, nowMs + 2_000);
    expect(replay.ok).toBe(false);
    if (!replay.ok) expect(replay.error.code).toBe("already-exists");
  });

  test("concurrent double redemption allows exactly one winner", async () => {
    const { rawToken, passes, trips, nowMs } = seedValidPass();
    const results = await Promise.all([
      Promise.resolve().then(() => redeemInMemoryAtomic(passes, trips, driver1, rawToken, nowMs + 500)),
      Promise.resolve().then(() => redeemInMemoryAtomic(passes, trips, driver1, rawToken, nowMs + 500))
    ]);
    const successes = results.filter((r) => r.ok);
    const failures = results.filter((r) => !r.ok);
    expect(successes).toHaveLength(1);
    expect(failures).toHaveLength(1);
  });

  test("rejects expired pass", () => {
    const { rawToken, passes, trips, nowMs } = seedValidPass();
    const res = redeemInMemoryAtomic(passes, trips, driver1, rawToken, nowMs + QR_TOKEN_TTL_MS + 1);
    expect(res.ok).toBe(false);
    if (!res.ok) expect(res.error.code).toBe("deadline-exceeded");
  });

  test("rejects forged/unknown pass", () => {
    const { passes, trips, nowMs } = seedValidPass();
    const forged = generateOpaqueQrToken();
    const res = redeemInMemoryAtomic(passes, trips, driver1, forged, nowMs + 100);
    expect(res.ok).toBe(false);
    if (!res.ok) expect(res.error.code).toBe("not-found");
  });

  test("rejects wrong bus driver and student self-redemption", () => {
    const { rawToken, passes, trips, nowMs } = seedValidPass();
    const wrongBus = redeemInMemoryAtomic(passes, trips, driver2, rawToken, nowMs + 100);
    expect(wrongBus.ok).toBe(false);
    if (!wrongBus.ok) expect(wrongBus.error.code).toBe("permission-denied");

    const studentSelf = redeemInMemoryAtomic(passes, trips, student1, rawToken, nowMs + 100);
    expect(studentSelf.ok).toBe(false);
    if (!studentSelf.ok) expect(studentSelf.error.code).toBe("permission-denied");
  });

  test("rejects pass when trip has ended", () => {
    const { rawToken, passes, trips, nowMs } = seedValidPass();
    trips.set("trip-101", makeActiveTrip({ status: "COMPLETED" }));
    const res = redeemInMemoryAtomic(passes, trips, driver1, rawToken, nowMs + 100);
    expect(res.ok).toBe(false);
    if (!res.ok) expect(res.error.code).toBe("failed-precondition");
  });
});

describe("Trip lifecycle & role assignment authorization", () => {
  test("startTrip enforces role, bus assignment, and single active trip", () => {
    expect(validateStartTrip({ caller: student1, busNumber: "BUS001", busDriverUid: "drv-uid-1", existingActiveTripId: null }).ok).toBe(false);
    expect(validateStartTrip({ caller: driver2, busNumber: "BUS001", busDriverUid: "drv-uid-1", existingActiveTripId: null }).ok).toBe(false);
    expect(validateStartTrip({ caller: driver1, busNumber: "BUS001", busDriverUid: "drv-uid-1", existingActiveTripId: "trip-old" }).ok).toBe(false);
    expect(validateStartTrip({ caller: driver1, busNumber: "BUS001", busDriverUid: "drv-uid-1", existingActiveTripId: null }).ok).toBe(true);
    expect(validateStartTrip({ caller: admin1, busNumber: "BUS001", busDriverUid: "drv-uid-1", existingActiveTripId: null }).ok).toBe(true);
  });

  test("endTrip rejects inactive trip and wrong driver", () => {
    expect(validateEndTrip({ caller: driver2, trip: makeActiveTrip() }).ok).toBe(false);
    expect(validateEndTrip({ caller: driver1, trip: makeActiveTrip({ status: "COMPLETED" }) }).ok).toBe(false);
    expect(validateEndTrip({ caller: driver1, trip: makeActiveTrip() }).ok).toBe(true);
  });

  test("setUserRoleAndAssignment strictly requires ADMIN", () => {
    expect(validateRoleAssignment({ caller: student1, targetUid: "x", role: "ADMIN", busNumber: "" }).ok).toBe(false);
    expect(validateRoleAssignment({ caller: driver1, targetUid: "x", role: "STUDENT", busNumber: "BUS001" }).ok).toBe(false);
    expect(validateRoleAssignment({ caller: admin1, targetUid: "x", role: "STUDENT", busNumber: "" }).ok).toBe(false);
    const valid = validateRoleAssignment({ caller: admin1, targetUid: "stu-1", role: "STUDENT", busNumber: "bus001" });
    expect(valid.ok).toBe(true);
    if (valid.ok) expect(valid.value.busNumber).toBe("BUS001");
  });
});
