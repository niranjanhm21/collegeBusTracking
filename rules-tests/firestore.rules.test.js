const fs = require("fs");
const path = require("path");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} = require("@firebase/rules-unit-testing");
const {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  addDoc,
  collection,
  writeBatch,
  serverTimestamp,
  query,
  where,
  getDocs,
  limit
} = require("firebase/firestore");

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
    // Seed WITHOUT custom claims (matching real Spark-plan demo accounts!)
    await setDoc(doc(db, "users", "stu-1"), {
      email: "student@test.com",
      role: "STUDENT",
      busNumber: "BUS001",
      studentId: "STU001",
      fullName: "Student One",
      pickupStop: "Village Junction"
    });
    await setDoc(doc(db, "users", "stu-2"), {
      email: "student2@test.com",
      role: "STUDENT",
      busNumber: "BUS002",
      studentId: "STU002"
    });
    await setDoc(doc(db, "users", "drv-1"), {
      email: "driver@test.com",
      role: "DRIVER",
      busNumber: "BUS001",
      fullName: "Driver 1"
    });
    await setDoc(doc(db, "users", "adm-1"), {
      email: "admin@test.com",
      role: "ADMIN",
      fullName: "Transport Admin"
    });
    await setDoc(doc(db, "buses", "bus-doc-1"), {
      busNumber: "BUS001",
      driverName: "Driver 1",
      driverStatus: "REACHED_COLLEGE",
      locationTracking: false,
      status: "Active"
    });
    await setDoc(doc(db, "buses", "bus-doc-2"), {
      busNumber: "BUS002",
      driverName: "Driver 2",
      driverUid: "drv-2",
      driverStatus: "READY",
      locationTracking: false
    });
    await setDoc(doc(db, "studentAssignments", "assign-1"), {
      studentId: "STU001",
      studentName: "Student One",
      busNumber: "BUS001",
      pickupStop: "Village Junction",
      response: "COMING",
      boardingStatus: "BOARDED"
    });
    await setDoc(doc(db, "studentAssignments", "assign-3"), {
      studentId: "STU003",
      studentName: "Student Three",
      busNumber: "BUS001",
      pickupStop: "Bus Stand",
      response: "COMING",
      boardingStatus: "WAITING"
    });
    await setDoc(doc(db, "studentBoarding", "STU003"), {
      studentId: "STU003",
      studentName: "Student Three",
      busNumber: "BUS001",
      pickupStop: "Bus Stand",
      response: "COMING",
      status: "WAITING",
      timestamp: serverTimestamp()
    });
    await setDoc(doc(db, "routes", "BUS001"), {
      busNumber: "BUS001",
      routeName: "North Route",
      stops: [{ name: "Gate", order: 1, latitude: 12.97, longitude: 77.59 }]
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
  await assertFails(getDoc(doc(db, "buses", "bus-doc-1")));
  await assertFails(getDoc(doc(db, "users", "stu-1")));
  await assertFails(setDoc(doc(db, "buses", "BUS999"), { busNumber: "BUS999" }));
});

test("Spark profile-role Student reads own profile & assigned bus, denied other bus/SOS/audit", async () => {
  const db = testEnv.authenticatedContext("stu-1").firestore();
  await assertSucceeds(getDoc(doc(db, "users", "stu-1")));
  await assertFails(getDoc(doc(db, "users", "stu-2")));
  await assertSucceeds(getDoc(doc(db, "buses", "bus-doc-1")));
  await assertFails(getDoc(doc(db, "buses", "bus-doc-2")));
  await assertSucceeds(getDoc(doc(db, "routes", "BUS001")));
  await assertFails(getDoc(doc(db, "routes", "BUS002")));
  await assertFails(getDoc(doc(db, "sosAlerts", "sos-1")));
  await assertFails(getDoc(doc(db, "auditLogs", "log-1")));
  await assertFails(updateDoc(doc(db, "users", "stu-1"), { role: "ADMIN" }));
});

test("Student full app flow: Travel Response, Bus Notice read, Issue create", async () => {
  const db = testEnv.authenticatedContext("stu-1").firestore();
  // Travel response create + sync to studentAssignments
  await assertSucceeds(
    setDoc(doc(db, "studentStatus", "stu-1"), {
      status: "COMING",
      busNumber: "BUS001",
      studentUid: "stu-1",
      studentId: "STU001",
      studentName: "Student One",
      updatedAt: serverTimestamp()
    })
  );
  const assignSnap = await assertSucceeds(
    getDocs(query(collection(db, "studentAssignments"), where("busNumber", "==", "BUS001"), where("studentId", "==", "STU001"), limit(1)))
  );
  await assertSucceeds(updateDoc(assignSnap.docs[0].ref, { response: "NOT_COMING" }));
  // Student issues create
  await assertSucceeds(
    addDoc(collection(db, "issues"), {
      studentUid: "stu-1",
      studentName: "Student One",
      studentId: "STU001",
      busNumber: "BUS001",
      category: "Delay",
      description: "Bus was 15 minutes late today",
      status: "OPEN",
      createdAt: serverTimestamp()
    })
  );
  // Student busNotices read
  await assertSucceeds(
    getDocs(query(collection(db, "busNotices"), where("busNumber", "==", "BUS001"), limit(20)))
  );
});

test("Driver full app flow: Boarding batch (create & update), GPS, Trip Status, Notice, SOS", async () => {
  const db = testEnv.authenticatedContext("drv-1").firestore();
  // 1. Real Driver Student Boarding WriteBatch (existing doc in studentBoarding!)
  const batch1 = writeBatch(db);
  batch1.update(doc(db, "studentAssignments", "assign-3"), { boardingStatus: "BOARDED" });
  batch1.set(doc(db, "studentBoarding", "STU003"), {
    studentId: "STU003",
    studentName: "Student Three",
    busNumber: "BUS001",
    pickupStop: "Bus Stand",
    response: "COMING",
    status: "BOARDED",
    verificationMethod: "MANUAL",
    verifiedByUid: "drv-1",
    timestamp: serverTimestamp()
  });
  await assertSucceeds(batch1.commit());

  // 2. Real Driver Student Boarding Reset (update again)
  const batch2 = writeBatch(db);
  batch2.update(doc(db, "studentAssignments", "assign-3"), { boardingStatus: "WAITING" });
  batch2.set(doc(db, "studentBoarding", "STU003"), {
    studentId: "STU003",
    studentName: "Student Three",
    busNumber: "BUS001",
    pickupStop: "Bus Stand",
    response: "COMING",
    status: "WAITING",
    verificationMethod: "MANUAL",
    verifiedByUid: "drv-1",
    timestamp: serverTimestamp()
  });
  await assertSucceeds(batch2.commit());

  // 3. Driver GPS telemetry + accuracy + speed
  await assertSucceeds(
    updateDoc(doc(db, "buses", "bus-doc-1"), {
      latitude: 12.97,
      longitude: 77.59,
      speedKmh: 28.5,
      locationAccuracyMeters: 12.0,
      locationTracking: true,
      locationUpdatedAt: serverTimestamp()
    })
  );
  // 4. Denied cross-bus / overspeed / driverUid spoof / QR_BACKEND forgery
  await assertFails(updateDoc(doc(db, "buses", "bus-doc-1"), { speedKmh: 999 }));
  await assertFails(updateDoc(doc(db, "buses", "bus-doc-1"), { driverUid: "evil-uid" }));
  await assertFails(updateDoc(doc(db, "buses", "bus-doc-2"), { latitude: 12.97, longitude: 77.59 }));
  await assertFails(
    setDoc(doc(db, "studentBoarding", "STU001"), {
      studentId: "STU001",
      studentName: "Student One",
      busNumber: "BUS001",
      status: "BOARDED",
      verificationMethod: "QR_BACKEND",
      verifiedByUid: "drv-1",
      timestamp: serverTimestamp()
    })
  );
  // 5. Trip Status create/update
  await assertSucceeds(
    setDoc(doc(db, "driverStatus", "BUS001"), {
      busNumber: "BUS001",
      status: "STARTED",
      updatedAt: serverTimestamp()
    })
  );
  // 6. Publish Bus Notice
  await assertSucceeds(
    addDoc(collection(db, "busNotices"), {
      busNumber: "BUS001",
      severity: "WARNING",
      message: "Bus delayed by 10 minutes due to traffic.",
      createdAt: serverTimestamp()
    })
  );
  // 7. Create Private SOS
  await assertSucceeds(
    addDoc(collection(db, "sosAlerts"), {
      busNumber: "BUS001",
      driverUid: "drv-1",
      alertType: "Breakdown",
      message: "Tire puncture near bus stand",
      status: "ACTIVE",
      createdAt: serverTimestamp()
    })
  );
  // 8. Cannot write directly to trips, qrPasses, or auditLogs
  await assertFails(setDoc(doc(db, "trips", "t1"), { busNumber: "BUS001", status: "ACTIVE" }));
  await assertFails(setDoc(doc(db, "qrPasses", "hash1"), { redeemed: false }));
});

test("Admin full app flow: read all, route map stops, SOS ack/resolve, auditLogs read-only", async () => {
  const db = testEnv.authenticatedContext("adm-1").firestore();
  await assertSucceeds(getDoc(doc(db, "buses", "bus-doc-2")));
  await assertSucceeds(getDoc(doc(db, "sosAlerts", "sos-1")));
  await assertSucceeds(updateDoc(doc(db, "sosAlerts", "sos-1"), { status: "ACKNOWLEDGED", acknowledgedAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(doc(db, "sosAlerts", "sos-1"), { status: "RESOLVED", resolvedAt: serverTimestamp() }));
  await assertSucceeds(setDoc(doc(db, "buses", "BUS003"), { busNumber: "BUS003", driverName: "Driver 3", status: "active" }));
  await assertSucceeds(
    setDoc(doc(db, "routes", "BUS001"), {
      busNumber: "BUS001",
      routeName: "North Route",
      stops: [{ name: "Gate", order: 1, latitude: 12.97, longitude: 77.59 }],
      updatedAt: serverTimestamp()
    })
  );
  await assertSucceeds(getDoc(doc(db, "auditLogs", "log-1")));
  await assertFails(deleteDoc(doc(db, "auditLogs", "log-1")));
});
