const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_EMAIL = "hdtaninew99@gmail.com";
const ADMIN_UID = "admin_owner_1";
const ALICE_UID = "emp_alice_1";
const BOB_UID = "emp_bob_2";
const TODAY_KEY = "2026-12-28";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("attendance").where("userId", "==", ALICE_UID).get());
  await assertFails(db.collection("employees").get());
  await assertFails(db.collection("audit_logs").get());
});

test("Employee cannot self-assign ADMIN role on user creation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@hdtani.id", email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@hdtani.id",
      displayName: "Alice",
      role: "ADMIN",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      uid: ALICE_UID,
      email: "alice@hdtani.id",
      displayName: "Alice",
      role: "EMPLOYEE",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Spoofed unverified owner email is rejected", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  await assertFails(spoofDb.collection("audit_logs").get());
  await assertFails(spoofDb.collection("employees").get());
});

test("Verified owner admin can manage employees, schedules, holidays, and audit logs", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);
  await assertSucceeds(
    adminDb.collection("employees").doc("emp_1").set({
      userId: ALICE_UID,
      employeeCode: "HDT-001",
      fullName: "Alice Pratama",
      email: "alice@hdtani.id",
      position: "Staf",
      department: "Operasional",
      phone: "08123456789",
      scheduleId: "default",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("work_schedules").doc("default").set({
      name: "Jadwal Standar HD Tani",
      employeeUserId: "ALL",
      checkInTime: "08:00",
      checkOutTime: "17:00",
      lateToleranceMinutes: 15,
      workDays: [1, 2, 3, 4, 5, 6],
      timezone: "Asia/Jakarta",
      updatedBy: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("audit_logs").doc("log_1").set({
      actorUid: ADMIN_UID,
      actorEmail: ADMIN_EMAIL,
      action: "ADD_EMPLOYEE",
      targetCollection: "employees",
      targetId: "emp_1",
      summary: "Tambah karyawan Alice Pratama",
      reason: "",
      createdAt: now,
    })
  );
  // Audit logs are append-only (no update/delete even by admin)
  await assertFails(adminDb.collection("audit_logs").doc("log_1").delete());
});

test("Employee check-in, photo, location, and check-out follow rules and block duplicates/tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@hdtani.id", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@hdtani.id", email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);
  const attId = `${ALICE_UID}_${TODAY_KEY}`;

  // Reading non-existent own attendance doc before first check-in succeeds
  await assertSucceeds(aliceDb.collection("attendance").doc(attId).get());
  // Bob cannot probe Alice's attendance doc
  await assertFails(bobDb.collection("attendance").doc(attId).get());

  await assertSucceeds(
    aliceDb.collection("attendance_photos").doc(`${attId}_in`).set({
      userId: ALICE_UID,
      attendanceId: attId,
      photoType: "CHECK_IN",
      dateKey: TODAY_KEY,
      imageBase64: "A".repeat(40),
      mimeType: "image/jpeg",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("attendance_locations").doc(`${attId}_in`).set({
      userId: ALICE_UID,
      attendanceId: attId,
      employeeName: "Alice Pratama",
      dateKey: TODAY_KEY,
      eventType: "CHECK_IN",
      latitude: -6.2,
      longitude: 106.8,
      accuracyMeters: 12.5,
      address: "Jakarta Selatan",
      mockLocationSuspected: false,
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("attendance").doc(attId).set({
      userId: ALICE_UID,
      employeeName: "Alice Pratama",
      employeeEmail: "alice@hdtani.id",
      dateKey: TODAY_KEY,
      checkInTimeWib: "08:05",
      checkOutTimeWib: "",
      checkInTimestamp: now,
      workDurationMinutes: 0,
      lateMinutes: 0,
      status: "HADIR",
      checkInAddress: "Jakarta Selatan",
      checkOutAddress: "",
      checkInMockSuspected: false,
      checkOutMockSuspected: false,
      correctionReason: "",
      correctedBy: "",
      photoInId: `${attId}_in`,
      photoOutId: "",
      locationInId: `${attId}_in`,
      locationOutId: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Employee cannot tamper checkInTimeWib on update
  await assertFails(
    aliceDb.collection("attendance").doc(attId).update({
      checkInTimeWib: "07:00",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Employee can perform check-out once
  await assertSucceeds(
    aliceDb.collection("attendance").doc(attId).update({
      checkOutTimeWib: "17:02",
      checkOutTimestamp: new Date(Date.now() - 500),
      workDurationMinutes: 537,
      checkOutAddress: "Jakarta Selatan",
      checkOutMockSuspected: false,
      photoOutId: `${attId}_out`,
      locationOutId: `${attId}_out`,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Duplicate check-out is blocked
  await assertFails(
    aliceDb.collection("attendance").doc(attId).update({
      checkOutTimeWib: "18:00",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Filtered list query succeeds; unfiltered query fails for employee
  await assertSucceeds(aliceDb.collection("attendance").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("attendance").get());
  await assertFails(bobDb.collection("attendance").where("userId", "==", ALICE_UID).get());
});

test("Leave request cannot be self-approved by employee", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@hdtani.id", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("leave_requests").doc("lr_bad").set({
      userId: ALICE_UID,
      employeeName: "Alice",
      employeeEmail: "alice@hdtani.id",
      leaveType: "IZIN",
      startDate: TODAY_KEY,
      endDate: TODAY_KEY,
      reason: "Urusan keluarga",
      attachmentBase64: "",
      status: "APPROVED",
      adminNote: "",
      reviewedBy: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("leave_requests").doc("lr_1").set({
      userId: ALICE_UID,
      employeeName: "Alice",
      employeeEmail: "alice@hdtani.id",
      leaveType: "IZIN",
      startDate: TODAY_KEY,
      endDate: TODAY_KEY,
      reason: "Urusan keluarga",
      attachmentBase64: "",
      status: "PENDING",
      adminNote: "",
      reviewedBy: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("leave_requests").doc("lr_1").update({
      status: "APPROVED",
      reviewedBy: ALICE_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    adminDb.collection("leave_requests").doc("lr_1").update({
      status: "APPROVED",
      adminNote: "Silakan istirahat",
      reviewedBy: ADMIN_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
