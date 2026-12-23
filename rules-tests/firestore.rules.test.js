const fs = require("fs");
const path = require("path");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} = require("@firebase/rules-unit-testing");
const { doc, getDoc, setDoc, updateDoc, deleteDoc } = require("firebase/firestore");

const PROJECT_ID = "demo-collegebustracker-rules";
const RULES_PATH = path.resolve(__dirname, "..", "firestore.rules");

let testEnv;

beforeAll(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync(RULES_PATH, "utf8"),
      host: "127.0.0.1",
      port: 8080
    }
  });
});

afterAll(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, "users", "stu-1"), {
      email: "student1@test.com",
      role: "STUDENT",
      busNumber: "BUS001",
      studentId: "STU001"
    });
    await setDoc(doc(db, "users", "stu-2"), {
      email: "student2@test.com",
      role: "STUDENT",
      busNumber: "BUS002",
      studentId: "STU002"
    });
    await setDoc(doc(db, "users", "drv-1"), {
      email: "driver1@test.com",
      role: "DRIVER",
      busNumber: "BUS001"
    });
    await setDoc(doc(db, "users", "adm-1"), {
      email: "admin@test.com",
      role: "ADMIN"
    });
    await setDoc(doc(db, "buses", "BUS001"), {
      busNumber: "BUS001",
      driverName: "Driver 1",
      driverUid: "drv-1",
      driverStatus: "STARTED",
      locationTracking: true
    });
    await setDoc(doc(db, "buses", "BUS002"), {
      busNumber: "BUS002",
      driverName: "Driver 2",
      driverUid: "drv-2",
      driverStatus: "READY",
      locationTracking: false
    });
    await setDoc(doc(db, "routes", "BUS001"), {
      busNumber: "BUS001",
      routeName: "North Route",
      stops: ["Gate", "Junction"]
    });
    await setDoc(doc(db, "sosAlerts", "sos-1"), {
      busNumber: "BUS001",
      driverUid: "drv-1",
      message: "Private medical alert",
      status: "ACTIVE"
    });
    await setDoc(doc(db, "auditLogs", "log-1"), {
      action: "TRIP_STARTED",
      actorUid: "drv-1"
    });
  });
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(getDoc(doc(db, "buses", "BUS001")));
  await assertFails(getDoc(doc(db, "users", "stu-1")));
  await assertFails(setDoc(doc(db, "buses", "BUS999"), { busNumber: "BUS999" }));
});

test("Student reads own profile and assigned bus, denied other profiles/buses", async () => {
  const db = testEnv.authenticatedContext("stu-1", { role: "STUDENT", busNumber: "BUS001", studentId: "STU001" }).firestore();
  await assertSucceeds(getDoc(doc(db, "users", "stu-1")));
  await assertFails(getDoc(doc(db, "users", "stu-2")));
  await assertSucceeds(getDoc(doc(db, "buses", "BUS001")));
  await assertFails(getDoc(doc(db, "buses", "BUS002")));
  await assertSucceeds(getDoc(doc(db, "routes", "BUS001")));
  await assertFails(getDoc(doc(db, "routes", "BUS002")));
});

test("Student cannot escalate role to ADMIN", async () => {
  const db = testEnv.authenticatedContext("stu-1", { role: "STUDENT", busNumber: "BUS001" }).firestore();
  await assertFails(updateDoc(doc(db, "users", "stu-1"), { role: "ADMIN" }));
});

test("Student cannot read private SOS alerts or auditLogs", async () => {
  const db = testEnv.authenticatedContext("stu-1", { role: "STUDENT", busNumber: "BUS001" }).firestore();
  await assertFails(getDoc(doc(db, "sosAlerts", "sos-1")));
  await assertFails(getDoc(doc(db, "auditLogs", "log-1")));
});

test("Driver updates assigned bus telemetry only, denied unrelated bus & immutable fields", async () => {
  const db = testEnv.authenticatedContext("drv-1", { role: "DRIVER", busNumber: "BUS001" }).firestore();
  await assertSucceeds(updateDoc(doc(db, "buses", "BUS001"), { latitude: 12.97, longitude: 77.59, speedKmh: 28 }));
  await assertFails(updateDoc(doc(db, "buses", "BUS001"), { speedKmh: 999 }));
  await assertFails(updateDoc(doc(db, "buses", "BUS001"), { driverUid: "evil-uid" }));
  await assertFails(updateDoc(doc(db, "buses", "BUS002"), { latitude: 12.97, longitude: 77.59 }));
});

test("Clients cannot write directly to trips, qrPasses, or auditLogs", async () => {
  const drv = testEnv.authenticatedContext("drv-1", { role: "DRIVER", busNumber: "BUS001" }).firestore();
  const adm = testEnv.authenticatedContext("adm-1", { role: "ADMIN" }).firestore();
  await assertFails(setDoc(doc(drv, "trips", "t1"), { busNumber: "BUS001", status: "ACTIVE" }));
  await assertFails(setDoc(doc(drv, "qrPasses", "hash1"), { redeemed: false }));
  await assertFails(deleteDoc(doc(adm, "auditLogs", "log-1")));
  await assertSucceeds(getDoc(doc(adm, "auditLogs", "log-1")));
});

test("Admin can manage buses, routes, and read all data", async () => {
  const db = testEnv.authenticatedContext("adm-1", { role: "ADMIN" }).firestore();
  await assertSucceeds(getDoc(doc(db, "buses", "BUS002")));
  await assertSucceeds(getDoc(doc(db, "sosAlerts", "sos-1")));
  await assertSucceeds(setDoc(doc(db, "buses", "BUS003"), { busNumber: "BUS003", driverName: "Driver 3", status: "active" }));
});
