const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const crypto = require("node:crypto");

function deviceHashFor(seed) {
  return crypto.createHash("sha256").update(`family_guard_trial_v1:${seed}`).digest("hex");
}

function createUserWithTrial(db, uid, userData, deviceSeed = uid) {
  const hash = userData.trialDeviceHash || deviceHashFor(deviceSeed);
  const batch = db.batch();
  batch.set(db.collection("deviceTrials").doc(hash), {
    deviceHash: hash,
    firstUserId: uid,
    trialStartedAtMs: userData.trialStartedAtMs,
    trialEndsAtMs: userData.trialEndsAtMs,
    createdAt: userData.createdAt,
  });
  batch.set(db.collection("users").doc(uid), {
    ...userData,
    trialDeviceHash: hash,
  });
  return batch.commit();
}

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const PARENT_UID = "parent_alice";
const OTHER_UID = "other_bob";
const CHILD_UID = "child_lucas";
const ADMIN_UID = "admin_masquil";
const BILLING_UID = "ts8JSeZT1XTvpFOHR6AO1snq3BC3";
const PASSWORD_OTHER_UID = "password_stranger";
const PERIOD_30D_MS = 2592000000;
const PLAN_ID = "individual_200mzn_30d";
const LEGACY_PLAN_ID = "individual_100mzn_30d";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function googleDb(uid, extraToken = {}) {
  return testEnv
    .authenticatedContext(uid, {
      ...extraToken,
      firebase: { sign_in_provider: "google.com" },
    })
    .firestore();
}

function passwordDb(uid, extraToken = {}) {
  return testEnv
    .authenticatedContext(uid, {
      ...extraToken,
      firebase: { sign_in_provider: "password" },
    })
    .firestore();
}

function billingDb(extraToken = {}) {
  return passwordDb(BILLING_UID, extraToken);
}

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
  await assertFails(db.collection("users").doc(PARENT_UID).get());
  await assertFails(db.collection("users").doc(PARENT_UID).collection("children").get());
  await assertFails(db.collection("pairingCodes").doc("AB12CD").get());
  await assertFails(db.collection("billingSubscriptions").doc(PARENT_UID).get());
  await assertFails(db.collection("billingOrders").doc("order_1").get());
});

test("Owner can create/update profile and child records; other users are isolated", async () => {
  const aliceDb = googleDb(PARENT_UID);
  const bobDb = googleDb(OTHER_UID);
  const now = new Date(Date.now() - 2000);

  const trialStart = Date.now() - 2000;
  const trialEnd = trialStart + 432000000;

  await assertSucceeds(
    createUserWithTrial(aliceDb, PARENT_UID, {
      userId: PARENT_UID,
      displayName: "Ana Silva",
      email: "ana@example.com",
      role: "PARENT",
      biometricEnabled: true,
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialEnd,
      activatedByAdmin: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").set({
      userId: PARENT_UID,
      name: "Lucas",
      age: 12,
      deviceModel: "Pixel 8",
      online: true,
      batteryPercent: 84,
      charging: false,
      lastSyncMs: Date.now(),
      dailyScreenTimeMinutes: 95,
      dailyLimitMinutes: 180,
      studySchedule: "15:00 - 18:00",
      bedtimeSchedule: "21:30 - 07:00",
      sharingNotifications: true,
      sharingLocation: true,
      sharingAppUsage: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").update({
      batteryPercent: 72,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").update({
      batteryPercent: 70,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertFails(bobDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").get());
  await assertFails(bobDb.collection("users").doc(PARENT_UID).collection("children").get());
  await assertFails(
    bobDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").update({
      batteryPercent: 10,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Pairing code creation, lookup, single-use claim, and anti-enumeration", async () => {
  const aliceDb = googleDb(PARENT_UID);
  const childDb = googleDb(CHILD_UID);
  const bobDb = googleDb(OTHER_UID);
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("pairingCodes").doc("FG92K4").set({
      ownerId: PARENT_UID,
      childId: "child_1",
      childName: "Lucas",
      familyLabel: "Família Silva",
      expiresAtMs: Date.now() + 900000,
      used: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("pairingCodes").get());
  await assertSucceeds(aliceDb.collection("pairingCodes").where("ownerId", "==", PARENT_UID).get());

  await assertSucceeds(
    childDb.collection("pairingCodes").doc("FG92K4").update({
      used: true,
      claimedByUid: CHILD_UID,
      childDeviceModel: "Galaxy A55",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    bobDb.collection("pairingCodes").doc("FG92K4").update({
      used: true,
      claimedByUid: OTHER_UID,
      childDeviceModel: "Fake Phone",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Linked child can send SOS alert but cannot read sibling data or tamper with rules", async () => {
  const aliceDb = googleDb(PARENT_UID);
  const childDb = googleDb(CHILD_UID);
  const bobDb = googleDb(OTHER_UID);
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("linkedDevices").doc(CHILD_UID).set({
      ownerId: PARENT_UID,
      deviceUid: CHILD_UID,
      childId: "child_1",
      childName: "Lucas",
      createdAt: now,
    })
  );

  await assertSucceeds(
    childDb.collection("users").doc(PARENT_UID).collection("alerts").doc("sos_1").set({
      userId: PARENT_UID,
      childId: "child_1",
      childName: "Lucas",
      alertType: "SOS",
      severity: "CRITICAL",
      title: "Pedido SOS",
      message: "Preciso de ajuda agora.",
      batteryPercent: 45,
      acknowledged: false,
      createdAtMs: Date.now(),
      createdAt: now,
    })
  );

  await assertFails(
    bobDb.collection("users").doc(PARENT_UID).collection("alerts").doc("sos_2").set({
      userId: PARENT_UID,
      childId: "child_1",
      childName: "Lucas",
      alertType: "SOS",
      severity: "CRITICAL",
      title: "Fake SOS",
      message: "Spoof",
      acknowledged: false,
      createdAtMs: Date.now(),
      createdAt: now,
    })
  );

  await assertFails(
    childDb.collection("users").doc(PARENT_UID).collection("alerts").doc("sos_1").update({
      acknowledged: true,
    })
  );
});

test("Safe zones, notifications, app usage, AI insights, guardians, and audit logs obey owner rules", async () => {
  const aliceDb = googleDb(PARENT_UID);
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("safeZones").doc("zone_home").set({
      userId: PARENT_UID,
      childId: "child_1",
      name: "Casa",
      zoneType: "HOME",
      latitude: 38.7223,
      longitude: -9.1393,
      radiusMeters: 250,
      alertOnEnter: true,
      alertOnExit: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").doc("notif_1").set({
      userId: PARENT_UID,
      childId: "child_1",
      appName: "WhatsApp",
      packageName: "com.whatsapp",
      category: "MESSAGE",
      contentPreview: "Nova mensagem partilhada (dados sensíveis filtrados).",
      sensitiveFiltered: true,
      timestampMs: Date.now(),
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("aiInsights").doc("ins_1").set({
      userId: PARENT_UID,
      childId: "child_1",
      reportType: "DAILY",
      summary: "Utilização equilibrada com ligeiro aumento à noite.",
      riskLevel: "LOW",
      recommendations: ["Ativar modo descanso às 21:30"],
      generatedAtMs: Date.now(),
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("auditLogs").doc("log_1").set({
      userId: PARENT_UID,
      actorUid: PARENT_UID,
      actorName: "Ana Silva",
      action: "CREATE_ZONE",
      details: "Criou zona segura Casa",
      targetChildId: "child_1",
      timestampMs: Date.now(),
      createdAt: now,
    })
  );
});

test("Multi-guardian invite, claim, shared access, privilege limits, and instant revocation", async () => {
  const aliceDb = googleDb(PARENT_UID);
  const guardianDb = googleDb("co_guardian_carlos");
  const strangerDb = googleDb(OTHER_UID);
  const now = new Date(Date.now() - 2000);
  const expiresAt = Date.now() + 24 * 60 * 60 * 1000;

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").set({
      userId: PARENT_UID,
      name: "Lucas",
      deviceModel: "Pixel 8",
      batteryPercent: 80,
      dailyLimitMinutes: 180,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(strangerDb.collection("users").doc(PARENT_UID).collection("children").get());
  await assertFails(
    strangerDb.collection("users").doc(PARENT_UID).collection("guardians").doc(OTHER_UID).set({
      userId: PARENT_UID,
      displayName: "Intruso",
      email: "bob@example.com",
      roleLabel: "Pai",
      guardianUid: OTHER_UID,
      status: "ACTIVE",
      addedAtMs: Date.now(),
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("guardianInvites").doc("G4K9M2").set({
      ownerId: PARENT_UID,
      familyLabel: "Família Silva",
      roleLabel: "Pai",
      expiresAtMs: expiresAt,
      used: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(strangerDb.collection("guardianInvites").get());

  await assertSucceeds(
    guardianDb.collection("guardianInvites").doc("G4K9M2").update({
      used: true,
      claimedByUid: "co_guardian_carlos",
      claimedByName: "Carlos Silva",
      claimedByEmail: "carlos@example.com",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    strangerDb.collection("guardianInvites").doc("G4K9M2").update({
      used: true,
      claimedByUid: OTHER_UID,
      claimedByName: "Bob",
      claimedByEmail: "bob@example.com",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    guardianDb.collection("users").doc(PARENT_UID).collection("guardians").doc("co_guardian_carlos").set({
      userId: PARENT_UID,
      displayName: "Carlos Silva",
      email: "carlos@example.com",
      roleLabel: "Pai",
      permissionsSummary: "Acesso partilhado: alertas, localização, regras e relatórios",
      guardianUid: "co_guardian_carlos",
      inviteCode: "G4K9M2",
      status: "ACTIVE",
      addedAtMs: Date.now(),
      createdAt: now,
    })
  );

  await assertSucceeds(guardianDb.collection("users").doc(PARENT_UID).collection("children").get());
  await assertSucceeds(
    guardianDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").update({
      dailyLimitMinutes: 150,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    guardianDb.collection("users").doc(PARENT_UID).collection("safeZones").doc("zone_school").set({
      userId: PARENT_UID,
      childId: "child_1",
      name: "Escola",
      zoneType: "SCHOOL",
      latitude: 38.73,
      longitude: -9.14,
      radiusMeters: 200,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    guardianDb.collection("pairingCodes").where("ownerId", "==", PARENT_UID).get()
  );
  await assertSucceeds(
    guardianDb.collection("users").doc(PARENT_UID).collection("auditLogs").doc("log_carlos").set({
      userId: PARENT_UID,
      actorUid: "co_guardian_carlos",
      actorName: "Carlos Silva",
      action: "UPDATE_RULES",
      details: "Actualizou limite diário",
      timestampMs: Date.now(),
      createdAt: now,
    })
  );

  await assertFails(guardianDb.collection("users").doc(PARENT_UID).get());
  await assertFails(guardianDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").delete());
  await assertFails(
    guardianDb.collection("users").doc(PARENT_UID).collection("auditLogs").doc("log_spoof").set({
      userId: PARENT_UID,
      actorUid: PARENT_UID,
      actorName: "Ana Silva",
      action: "FAKE",
      details: "Spoof",
      timestampMs: Date.now(),
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("guardians").doc("co_guardian_carlos").delete()
  );
  await assertFails(guardianDb.collection("users").doc(PARENT_UID).collection("children").get());
  await assertFails(guardianDb.collection("users").doc(PARENT_UID).collection("safeZones").get());
});

test("Co-guardian can voluntarily leave shared family by deleting own membership", async () => {
  const aliceDb = googleDb(PARENT_UID);
  const guardianDb = googleDb("co_guardian_maria");
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("guardians").doc("co_guardian_maria").set({
      userId: PARENT_UID,
      displayName: "Maria Silva",
      email: "maria@example.com",
      roleLabel: "Avó",
      guardianUid: "co_guardian_maria",
      status: "ACTIVE",
      addedAtMs: Date.now(),
      createdAt: now,
    })
  );

  await assertSucceeds(
    guardianDb.collection("users").doc(PARENT_UID).collection("guardians").doc("co_guardian_maria").delete()
  );
  await assertFails(guardianDb.collection("users").doc(PARENT_UID).collection("children").get());
});

test("Admin RBAC, 5-day free trial enforcement, notification lock after expiry, and suspension", async () => {
  const adminDb = googleDb(ADMIN_UID, {
    email: "masquil0000@gmail.com",
    email_verified: true,
  });
  const fakeAdminDb = googleDb("fake_admin", {
    email: "masquil0000@gmail.com",
    email_verified: false,
  });
  const aliceDb = googleDb(PARENT_UID, {
    email: "ana@example.com",
    email_verified: true,
  });

  const now = new Date(Date.now() - 2000);
  const trialStart = Date.now() - 2000;
  const trialEnd = trialStart + 432000000;

  await assertFails(
    aliceDb.collection("users").doc(PARENT_UID).set({
      userId: PARENT_UID,
      displayName: "Ana Silva",
      email: "ana@example.com",
      role: "PARENT",
      accountStatus: "ACTIVE",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialEnd,
      activatedByAdmin: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(PARENT_UID).set({
      userId: PARENT_UID,
      displayName: "Ana Silva",
      email: "ana@example.com",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialStart + 30 * 86400000,
      activatedByAdmin: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    createUserWithTrial(aliceDb, PARENT_UID, {
      userId: PARENT_UID,
      displayName: "Ana Silva",
      email: "ana@example.com",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialEnd,
      activatedByAdmin: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").set({
      userId: PARENT_UID,
      name: "Lucas",
      deviceModel: "Pixel 8",
      batteryPercent: 85,
      dailyLimitMinutes: 180,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").doc("n1").set({
      userId: PARENT_UID,
      childId: "child_1",
      appName: "WhatsApp",
      category: "MESSAGE",
      contentPreview: "Teste dentro do prazo",
      sensitiveFiltered: false,
      timestampMs: Date.now(),
      createdAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").get());

  await assertFails(
    aliceDb.collection("users").doc(PARENT_UID).update({
      accountStatus: "ACTIVE",
      activatedByAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(aliceDb.collection("users").get());
  await assertFails(fakeAdminDb.collection("users").get());
  await assertFails(
    fakeAdminDb.collection("users").doc(PARENT_UID).update({
      accountStatus: "ACTIVE",
      activatedByAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(adminDb.collection("users").get());

  await assertSucceeds(
    adminDb.collection("users").doc(PARENT_UID).update({
      accountStatus: "TRIAL",
      trialEndsAtMs: Date.now() - 10000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(PARENT_UID).collection("children").get());
  await assertFails(aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").get());

  await assertSucceeds(
    adminDb.collection("users").doc(PARENT_UID).update({
      accountStatus: "ACTIVE",
      activatedByAdmin: true,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").get());

  await assertSucceeds(
    adminDb.collection("users").doc(PARENT_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(aliceDb.collection("users").doc(PARENT_UID).collection("children").get());
  await assertFails(aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").get());
  await assertSucceeds(aliceDb.collection("users").doc(PARENT_UID).get());
});

test("Linked child can read only own profile unlock hash and cannot modify or list children", async () => {
  const aliceDb = googleDb(PARENT_UID);
  const childDb = googleDb(CHILD_UID);
  const bobDb = googleDb(OTHER_UID);
  const now = new Date(Date.now() - 2000);
  const sampleHash = "sha256$0123456789abcdef0123456789abcdef$" + "a".repeat(64);

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("linkedDevices").doc(CHILD_UID).set({
      ownerId: PARENT_UID,
      deviceUid: CHILD_UID,
      childId: "child_1",
      childName: "Lucas",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").set({
      userId: PARENT_UID,
      name: "Lucas",
      deviceModel: "Galaxy A55",
      batteryPercent: 80,
      dailyLimitMinutes: 180,
      linkedDeviceUid: CHILD_UID,
      parentUnlockHash: sampleHash,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("children").doc("child_2").set({
      userId: PARENT_UID,
      name: "Sofia",
      deviceModel: "Pixel 7",
      batteryPercent: 90,
      dailyLimitMinutes: 120,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(childDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").get());
  await assertFails(childDb.collection("users").doc(PARENT_UID).collection("children").doc("child_2").get());
  await assertFails(childDb.collection("users").doc(PARENT_UID).collection("children").get());
  await assertFails(
    childDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").update({
      parentUnlockHash: "sha256$tampered",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(bobDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").get());
  await assertFails(
    aliceDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").update({
      parentUnlockHash: "x".repeat(161),
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Call logs allow linked child create and parent read while blocking tampering and strangers", async () => {
  const aliceDb = googleDb(PARENT_UID);
  const childDb = googleDb(CHILD_UID);
  const bobDb = googleDb(OTHER_UID);
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("linkedDevices").doc(CHILD_UID).set({
      ownerId: PARENT_UID,
      deviceUid: CHILD_UID,
      childId: "child_1",
      childName: "Lucas",
      createdAt: now,
    })
  );

  await assertSucceeds(
    childDb.collection("users").doc(PARENT_UID).collection("callLogs").doc("call_1").set({
      userId: PARENT_UID,
      childId: "child_1",
      phoneNumber: "+351912345678",
      contactName: "Mãe",
      callType: "INCOMING",
      durationSeconds: 185,
      timestampMs: Date.now() - 60000,
      createdAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(PARENT_UID).collection("callLogs").get());
  await assertFails(childDb.collection("users").doc(PARENT_UID).collection("callLogs").get());
  await assertFails(
    childDb.collection("users").doc(PARENT_UID).collection("callLogs").doc("call_1").update({
      durationSeconds: 10,
    })
  );
  await assertFails(bobDb.collection("users").doc(PARENT_UID).collection("callLogs").get());
  await assertFails(
    bobDb.collection("users").doc(PARENT_UID).collection("callLogs").doc("call_2").set({
      userId: PARENT_UID,
      childId: "child_1",
      phoneNumber: "+351900000000",
      callType: "MISSED",
      durationSeconds: 0,
      timestampMs: Date.now() - 30000,
      createdAt: now,
    })
  );
  await assertFails(
    childDb.collection("users").doc(PARENT_UID).collection("callLogs").doc("call_bad").set({
      userId: PARENT_UID,
      childId: "child_1",
      phoneNumber: "+351900000001",
      callType: "OUTGOING",
      durationSeconds: -5,
      timestampMs: Date.now() - 30000,
      createdAt: now,
    })
  );
});

// ---- Billing Module & Strict Isolation Tests ----

test("Billing technical UID manages 100 MZN / 30d subscriptions and orders with valid transitions", async () => {
  const billDb = billingDb();
  const aliceDb = googleDb(PARENT_UID);
  const now = new Date(Date.now() - 2000);
  const startMs = Date.now() - 1000;
  const endMs = startMs + PERIOD_30D_MS;

  await assertSucceeds(
    createUserWithTrial(aliceDb, PARENT_UID, {
      userId: PARENT_UID,
      displayName: "Alice",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: startMs,
      trialEndsAtMs: startMs + 432000000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Create PENDING order
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_001").set({
      orderId: "ord_001",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "MPESA",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Transition PENDING -> PAID with exact 30d window
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_001").update({
      status: "PAID",
      externalReference: "MPESA-REF-123",
      paidAtMs: startMs,
      periodStartMs: startMs,
      periodEndMs: endMs,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Create ACTIVE subscription for 30 days
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(PARENT_UID).set({
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "ACTIVE",
      currentPeriodStartMs: startMs,
      paidUntilMs: endMs,
      lastOrderId: "ord_001",
      paymentMethod: "MPESA",
      updatedByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Extend ACTIVE subscription by exact +30 days
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(PARENT_UID).update({
      paidUntilMs: endMs + PERIOD_30D_MS,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Billing service can read/list both billing collections
  await assertSucceeds(billDb.collection("billingSubscriptions").get());
  await assertSucceeds(billDb.collection("billingOrders").get());

  // PAID -> REFUNDED allowed
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_001").update({
      status: "REFUNDED",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Mark subscription CANCELLED keeping existing paidUntilMs
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(PARENT_UID).update({
      status: "CANCELLED",
      cancelledAtMs: Date.now() - 200,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Billing technical UID has zero access to family data, pairing, invites, or admin functions", async () => {
  const aliceDb = googleDb(PARENT_UID);
  const childDb = googleDb(CHILD_UID);
  const now = new Date(Date.now() - 2000);
  const trialStart = Date.now() - 2000;

  // Seed family data & invites
  await assertSucceeds(
    createUserWithTrial(aliceDb, PARENT_UID, {
      userId: PARENT_UID,
      displayName: "Ana Silva",
      email: "ana@example.com",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialStart + 432000000,
      activatedByAdmin: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("children").doc("child_1").set({
      userId: PARENT_UID,
      name: "Lucas",
      deviceModel: "Pixel 8",
      batteryPercent: 80,
      dailyLimitMinutes: 180,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("linkedDevices").doc(BILLING_UID).set({
      ownerId: PARENT_UID,
      deviceUid: BILLING_UID,
      childId: "child_1",
      childName: "Lucas",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("pairingCodes").doc("ZZ11AA").set({
      ownerId: PARENT_UID,
      childId: "child_1",
      childName: "Lucas",
      expiresAtMs: Date.now() + 900000,
      used: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("guardianInvites").doc("GG22BB").set({
      ownerId: PARENT_UID,
      familyLabel: "Família Silva",
      roleLabel: "Pai",
      expiresAtMs: Date.now() + 900000,
      used: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    childDb.collection("users").doc(PARENT_UID).collection("linkedDevices").get().catch(() => null)
  ).catch(() => null);

  // Even if billing UID carries admin email claim AND google.com provider, it is strictly blocked everywhere outside billing!
  const contexts = [
    billingDb(),
    billingDb({ email: "masquil0000@gmail.com", email_verified: true }),
    googleDb(BILLING_UID, { email: "masquil0000@gmail.com", email_verified: true }),
  ];

  for (const ctxDb of contexts) {
    await assertFails(ctxDb.collection("users").get());
    await assertFails(ctxDb.collection("users").doc(PARENT_UID).get());
    await assertFails(
      ctxDb.collection("users").doc(PARENT_UID).update({
        accountStatus: "ACTIVE",
        activatedByAdmin: true,
        updatedAt: new Date(Date.now() - 500),
      })
    );
    await assertFails(
      ctxDb.collection("users").doc(BILLING_UID).set({
        userId: BILLING_UID,
        displayName: "Billing Bot",
        role: "PARENT",
        accountStatus: "TRIAL",
        trialStartedAtMs: trialStart,
        trialEndsAtMs: trialStart + 432000000,
        activatedByAdmin: false,
        createdAt: now,
        updatedAt: now,
      })
    );
    await assertFails(ctxDb.collection("users").doc(PARENT_UID).collection("children").get());
    await assertFails(ctxDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").get());
    await assertFails(ctxDb.collection("users").doc(PARENT_UID).collection("callLogs").get());
    await assertFails(ctxDb.collection("users").doc(PARENT_UID).collection("alerts").get());
    // Even if someone mistakenly added billing UID as linkedDevices/{BILLING_UID}, it cannot read it!
    await assertFails(ctxDb.collection("users").doc(PARENT_UID).collection("linkedDevices").doc(BILLING_UID).get());
    await assertFails(ctxDb.collection("pairingCodes").doc("ZZ11AA").get());
    await assertFails(ctxDb.collection("guardianInvites").doc("GG22BB").get());
    await assertFails(
      ctxDb.collection("guardianInvites").doc("GG22BB").update({
        used: true,
        claimedByUid: BILLING_UID,
        updatedAt: new Date(Date.now() - 500),
      })
    );
  }
});

test("Other email/password accounts and non-Google providers are blocked from all collections", async () => {
  const aliceDb = googleDb(PARENT_UID);
  const billDb = billingDb();
  const now = new Date(Date.now() - 2000);
  const startMs = Date.now() - 1000;
  const endMs = startMs + PERIOD_30D_MS;

  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(PASSWORD_OTHER_UID).set({
      userId: PASSWORD_OTHER_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "ACTIVE",
      currentPeriodStartMs: startMs,
      paidUntilMs: endMs,
      updatedByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("pairingCodes").doc("PP33QQ").set({
      ownerId: PARENT_UID,
      childId: "child_1",
      childName: "Lucas",
      expiresAtMs: Date.now() + 900000,
      used: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  const blockedDbs = [
    passwordDb(PASSWORD_OTHER_UID),
    passwordDb(PASSWORD_OTHER_UID, { email: "masquil0000@gmail.com", email_verified: true }),
    testEnv.authenticatedContext("custom_user", { firebase: { sign_in_provider: "custom" } }).firestore(),
    testEnv.authenticatedContext("anon_user", { firebase: { sign_in_provider: "anonymous" } }).firestore(),
    testEnv.authenticatedContext("no_provider_user").firestore(),
  ];

  for (const bDb of blockedDbs) {
    await assertFails(bDb.collection("users").get());
    await assertFails(bDb.collection("users").doc(PASSWORD_OTHER_UID).set({
      userId: PASSWORD_OTHER_UID,
      displayName: "Blocked",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: startMs,
      trialEndsAtMs: startMs + 432000000,
      createdAt: now,
      updatedAt: now,
    }));
    await assertFails(bDb.collection("pairingCodes").doc("PP33QQ").get());
    await assertFails(bDb.collection("guardianInvites").doc("GG22BB").get());
    await assertFails(bDb.collection("billingSubscriptions").doc(PASSWORD_OTHER_UID).get());
    await assertFails(bDb.collection("billingSubscriptions").get());
    await assertFails(bDb.collection("billingOrders").where("userId", "==", PASSWORD_OTHER_UID).get());
  }
});

test("Google clients can read only own subscription/orders and cannot tamper with billing validity; admin is read-only", async () => {
  const billDb = billingDb();
  const aliceDb = googleDb(PARENT_UID);
  const bobDb = googleDb(OTHER_UID);
  const adminDb = googleDb(ADMIN_UID, { email: "masquil0000@gmail.com", email_verified: true });
  const now = new Date(Date.now() - 2000);
  const startMs = Date.now() - 1000;
  const endMs = startMs + PERIOD_30D_MS;

  await assertSucceeds(
    createUserWithTrial(aliceDb, PARENT_UID, {
      userId: PARENT_UID,
      displayName: "Alice",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: startMs,
      trialEndsAtMs: startMs + 432000000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    createUserWithTrial(bobDb, OTHER_UID, {
      userId: OTHER_UID,
      displayName: "Bob",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: startMs,
      trialEndsAtMs: startMs + 432000000,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(PARENT_UID).set({
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "ACTIVE",
      currentPeriodStartMs: startMs,
      paidUntilMs: endMs,
      updatedByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_alice").set({
      orderId: "ord_alice",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PAID",
      provider: "MPESA",
      paidAtMs: startMs,
      periodStartMs: startMs,
      periodEndMs: endMs,
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_bob").set({
      orderId: "ord_bob",
      userId: OTHER_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "EMOLA",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice CAN read own subscription and own orders (get + filtered list)
  await assertSucceeds(aliceDb.collection("billingSubscriptions").doc(PARENT_UID).get());
  await assertSucceeds(aliceDb.collection("billingOrders").doc("ord_alice").get());
  await assertSucceeds(aliceDb.collection("billingOrders").where("userId", "==", PARENT_UID).get());

  // Alice CANNOT list all subscriptions, unfiltered orders, or read Bob's docs
  await assertFails(aliceDb.collection("billingSubscriptions").get());
  await assertFails(aliceDb.collection("billingOrders").get());
  await assertFails(aliceDb.collection("billingOrders").doc("ord_bob").get());
  await assertFails(bobDb.collection("billingSubscriptions").doc(PARENT_UID).get());
  await assertFails(bobDb.collection("billingOrders").where("userId", "==", PARENT_UID).get());

  // Client CANNOT create, modify validity, or delete billing docs
  await assertFails(
    aliceDb.collection("billingSubscriptions").doc(PARENT_UID).update({
      paidUntilMs: endMs + PERIOD_30D_MS,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    aliceDb.collection("billingSubscriptions").doc(PARENT_UID).delete()
  );
  await assertFails(
    aliceDb.collection("billingOrders").doc("ord_forged").set({
      orderId: "ord_forged",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PAID",
      provider: "MPESA",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("billingOrders").doc("ord_alice").delete());

  // Admin CAN read billing for support, CANNOT write or delete billing records
  await assertSucceeds(adminDb.collection("billingSubscriptions").get());
  await assertSucceeds(adminDb.collection("billingOrders").get());
  await assertFails(
    adminDb.collection("billingSubscriptions").doc(PARENT_UID).update({
      paidUntilMs: endMs + PERIOD_30D_MS,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    adminDb.collection("billingOrders").doc("ord_alice").update({
      status: "REFUNDED",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Billing schema, pricing (100 MZN / 30d), immutability, terminal states, and no-delete enforcement", async () => {
  const billDb = billingDb();
  const aliceDb = googleDb(PARENT_UID);
  const now = new Date(Date.now() - 2000);
  const startMs = Date.now() - 1000;
  const endMs = startMs + PERIOD_30D_MS;

  await assertSucceeds(
    createUserWithTrial(aliceDb, PARENT_UID, {
      userId: PARENT_UID,
      displayName: "Alice",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: startMs,
      trialEndsAtMs: startMs + 432000000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject wrong amount (50 MZN)
  await assertFails(
    billDb.collection("billingOrders").doc("bad_amt").set({
      orderId: "bad_amt",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 50,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "MPESA",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject wrong currency
  await assertFails(
    billDb.collection("billingOrders").doc("bad_cur").set({
      orderId: "bad_cur",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "USD",
      durationDays: 30,
      status: "PENDING",
      provider: "MPESA",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject wrong duration (60 days)
  await assertFails(
    billDb.collection("billingSubscriptions").doc("bad_dur").set({
      userId: "bad_dur",
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 60,
      status: "ACTIVE",
      currentPeriodStartMs: startMs,
      paidUntilMs: startMs + 2 * PERIOD_30D_MS,
      updatedByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject mismatched paidUntilMs (!= start + 30d) on ACTIVE create
  await assertFails(
    billDb.collection("billingSubscriptions").doc("bad_win").set({
      userId: "bad_win",
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "ACTIVE",
      currentPeriodStartMs: startMs,
      paidUntilMs: startMs + 365 * 86400000,
      updatedByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject future timestamp & ghost field
  await assertFails(
    billDb.collection("billingOrders").doc("bad_ts").set({
      orderId: "bad_ts",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "MPESA",
      createdByUid: BILLING_UID,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: now,
    })
  );
  await assertFails(
    billDb.collection("billingOrders").doc("bad_ghost").set({
      orderId: "bad_ghost",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "MPESA",
      secretKey: "nope",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Seed PAID order & verify terminal transition & immutability
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_paid").set({
      orderId: "ord_paid",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PAID",
      provider: "MPESA",
      paidAtMs: startMs,
      periodStartMs: startMs,
      periodEndMs: endMs,
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cannot revert PAID -> PENDING or mutate amountMzn or delete
  await assertFails(
    billDb.collection("billingOrders").doc("ord_paid").update({
      status: "PENDING",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    billDb.collection("billingOrders").doc("ord_paid").update({
      amountMzn: 300,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(billDb.collection("billingOrders").doc("ord_paid").delete());

  // PAID -> REFUNDED succeeds, then REFUNDED -> PAID fails
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_paid").update({
      status: "REFUNDED",
      updatedAt: new Date(Date.now() - 250),
    })
  );
  await assertFails(
    billDb.collection("billingOrders").doc("ord_paid").update({
      status: "PAID",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // FAILED is terminal
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_failed").set({
      orderId: "ord_failed",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "FAILED",
      provider: "EMOLA",
      failureReason: "Saldo insuficiente",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    billDb.collection("billingOrders").doc("ord_failed").update({
      status: "PAID",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Free trial, paid subscription validity, and manual admin activation remain strictly separate", async () => {
  const aliceDb = googleDb(PARENT_UID, { email: "ana@example.com", email_verified: true });
  const adminDb = googleDb(ADMIN_UID, { email: "masquil0000@gmail.com", email_verified: true });
  const billDb = billingDb();
  const childDb = googleDb(CHILD_UID);
  const now = new Date(Date.now() - 2000);
  const trialStart = Date.now() - 2000;

  await assertSucceeds(
    createUserWithTrial(aliceDb, PARENT_UID, {
      userId: PARENT_UID,
      displayName: "Ana Silva",
      email: "ana@example.com",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialStart + 432000000,
      activatedByAdmin: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("linkedDevices").doc(CHILD_UID).set({
      ownerId: PARENT_UID,
      deviceUid: CHILD_UID,
      childId: "child_1",
      childName: "Lucas",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").doc("n1").set({
      userId: PARENT_UID,
      childId: "child_1",
      appName: "WhatsApp",
      category: "MESSAGE",
      contentPreview: "Olá",
      sensitiveFiltered: false,
      timestampMs: Date.now(),
      createdAt: now,
    })
  );

  // Expire 5-day free trial via admin (activatedByAdmin remains false)
  await assertSucceeds(
    adminDb.collection("users").doc(PARENT_UID).update({
      accountStatus: "TRIAL",
      trialEndsAtMs: Date.now() - 5000,
      updatedAt: new Date(Date.now() - 600),
    })
  );
  await assertFails(aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").get());

  // Billing service activates paid 30-day subscription WITHOUT touching users/{uid}
  const paidStart = Date.now() - 1000;
  const paidEnd = paidStart + PERIOD_30D_MS;
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(PARENT_UID).set({
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "ACTIVE",
      currentPeriodStartMs: paidStart,
      paidUntilMs: paidEnd,
      updatedByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Notifications unlock via paid subscription while users/{uid}.accountStatus stays TRIAL!
  const userDoc = await assertSucceeds(aliceDb.collection("users").doc(PARENT_UID).get());
  if (userDoc.data().accountStatus !== "TRIAL" || userDoc.data().activatedByAdmin !== false) {
    throw new Error("Paid subscription should not mutate users/{uid} trial/admin fields");
  }
  await assertSucceeds(aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").get());

  // SOS emergency alert from linked Google child still works!
  await assertSucceeds(
    childDb.collection("users").doc(PARENT_UID).collection("alerts").doc("sos_emerg").set({
      userId: PARENT_UID,
      childId: "child_1",
      childName: "Lucas",
      alertType: "SOS",
      severity: "CRITICAL",
      title: "SOS",
      message: "Emergência!",
      acknowledged: false,
      createdAtMs: Date.now(),
      createdAt: now,
    })
  );

  // Expire paid subscription -> notifications lock again
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(PARENT_UID).update({
      status: "ACTIVE",
      currentPeriodStartMs: Date.now() - PERIOD_30D_MS - 10000,
      paidUntilMs: Date.now() - 10000,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").get());

  // Re-activate paid subscription, then Admin SUSPENDS account -> suspension overrides paid access!
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(PARENT_UID).update({
      status: "ACTIVE",
      currentPeriodStartMs: paidStart,
      paidUntilMs: paidEnd,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").get());

  await assertSucceeds(
    adminDb.collection("users").doc(PARENT_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(aliceDb.collection("users").doc(PARENT_UID).collection("sharedNotifications").get());
  await assertFails(aliceDb.collection("users").doc(PARENT_UID).collection("children").get());
  // Client can still read own billing subscription record even when suspended
  await assertSucceeds(aliceDb.collection("billingSubscriptions").doc(PARENT_UID).get());
});

test("Two guardians in the same family: 100 MZN subscription is strictly individual (never shared)", async () => {
  const OWNER_UID = "family_owner_ana";
  const CO_UID = "family_coguardian_carlos";
  const anaDb = googleDb(OWNER_UID, { email: "ana@example.com", email_verified: true });
  const carlosDb = googleDb(CO_UID, { email: "carlos@example.com", email_verified: true });
  const adminDb = googleDb(ADMIN_UID, { email: "masquil0000@gmail.com", email_verified: true });
  const billDb = billingDb();
  const childDb = googleDb(CHILD_UID);
  const now = new Date(Date.now() - 2000);
  const trialStart = Date.now() - 2000;
  const trialEnd = trialStart + 432000000;

  // Both guardians create their own accounts
  await assertSucceeds(
    createUserWithTrial(anaDb, OWNER_UID, {
      userId: OWNER_UID,
      displayName: "Ana",
      email: "ana@example.com",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialEnd,
      activatedByAdmin: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    createUserWithTrial(carlosDb, CO_UID, {
      userId: CO_UID,
      displayName: "Carlos",
      email: "carlos@example.com",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialEnd,
      activatedByAdmin: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Add Carlos as ACTIVE co-guardian of Ana's family, link child device, seed child & notification
  await assertSucceeds(
    anaDb.collection("users").doc(OWNER_UID).collection("guardians").doc(CO_UID).set({
      userId: OWNER_UID,
      displayName: "Carlos",
      email: "carlos@example.com",
      roleLabel: "Pai",
      guardianUid: CO_UID,
      status: "ACTIVE",
      addedAtMs: Date.now(),
      createdAt: now,
    })
  );
  await assertSucceeds(
    anaDb.collection("users").doc(OWNER_UID).collection("linkedDevices").doc(CHILD_UID).set({
      ownerId: OWNER_UID,
      deviceUid: CHILD_UID,
      childId: "child_1",
      childName: "Lucas",
      createdAt: now,
    })
  );
  await assertSucceeds(
    anaDb.collection("users").doc(OWNER_UID).collection("children").doc("child_1").set({
      userId: OWNER_UID,
      name: "Lucas",
      deviceModel: "Pixel 8",
      batteryPercent: 90,
      dailyLimitMinutes: 180,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    anaDb.collection("users").doc(OWNER_UID).collection("sharedNotifications").doc("n1").set({
      userId: OWNER_UID,
      childId: "child_1",
      appName: "WhatsApp",
      category: "MESSAGE",
      contentPreview: "Olá mãe",
      sensitiveFiltered: false,
      timestampMs: Date.now(),
      createdAt: now,
    })
  );

  // Expire free trial for BOTH guardians
  await assertSucceeds(
    adminDb.collection("users").doc(OWNER_UID).update({
      accountStatus: "TRIAL",
      trialEndsAtMs: Date.now() - 10000,
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc(CO_UID).update({
      accountStatus: "TRIAL",
      trialEndsAtMs: Date.now() - 10000,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Neither guardian can read notifications yet
  await assertFails(anaDb.collection("users").doc(OWNER_UID).collection("sharedNotifications").get());
  await assertFails(carlosDb.collection("users").doc(OWNER_UID).collection("sharedNotifications").get());

  // CASE A: ONLY Ana (owner) pays 100 MZN / 30 days
  const paidStart = Date.now() - 1000;
  const paidEnd = paidStart + PERIOD_30D_MS;
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(OWNER_UID).set({
      userId: OWNER_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "ACTIVE",
      currentPeriodStartMs: paidStart,
      paidUntilMs: paidEnd,
      updatedByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Ana CAN read notifications; Carlos CANNOT ride on Ana's paid subscription!
  await assertSucceeds(anaDb.collection("users").doc(OWNER_UID).collection("sharedNotifications").get());
  await assertFails(carlosDb.collection("users").doc(OWNER_UID).collection("sharedNotifications").get());

  // Carlos STILL has shared family authorization (children, SOS alerts) and privacy isolation on billing
  await assertSucceeds(carlosDb.collection("users").doc(OWNER_UID).collection("children").get());
  await assertFails(carlosDb.collection("billingSubscriptions").doc(OWNER_UID).get());
  await assertFails(carlosDb.collection("billingOrders").where("userId", "==", OWNER_UID).get());

  // SOS emergency alert from linked child keeps working
  await assertSucceeds(
    childDb.collection("users").doc(OWNER_UID).collection("alerts").doc("sos_family").set({
      userId: OWNER_UID,
      childId: "child_1",
      childName: "Lucas",
      alertType: "SOS",
      severity: "CRITICAL",
      title: "SOS",
      message: "Preciso de ajuda!",
      acknowledged: false,
      createdAtMs: Date.now(),
      createdAt: now,
    })
  );

  // CASE B: Ana's subscription expires; NOW ONLY Carlos (co-guardian) pays 100 MZN / 30 days
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(OWNER_UID).update({
      status: "EXPIRED",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(CO_UID).set({
      userId: CO_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "ACTIVE",
      currentPeriodStartMs: paidStart,
      paidUntilMs: paidEnd,
      updatedByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Carlos CAN read notifications; Ana CANNOT ride on Carlos's paid subscription!
  await assertSucceeds(carlosDb.collection("users").doc(OWNER_UID).collection("sharedNotifications").get());
  await assertFails(anaDb.collection("users").doc(OWNER_UID).collection("sharedNotifications").get());
  await assertFails(anaDb.collection("billingSubscriptions").doc(CO_UID).get());

  // Suspending Carlos blocks Carlos even though his paid subscription is ACTIVE
  await assertSucceeds(
    adminDb.collection("users").doc(CO_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(carlosDb.collection("users").doc(OWNER_UID).collection("sharedNotifications").get());
  await assertFails(carlosDb.collection("users").doc(OWNER_UID).collection("children").get());
  await assertSucceeds(carlosDb.collection("billingSubscriptions").doc(CO_UID).get());
});

test("Only eligible non-suspended PARENT guardians can initiate billing orders server-side", async () => {
  const billDb = billingDb();
  const adminDb = googleDb(ADMIN_UID, { email: "masquil0000@gmail.com", email_verified: true });
  const parentDb = googleDb("elig_parent");
  const suspendedParentDb = googleDb("elig_suspended_parent");
  const childUserDb = googleDb("elig_child");
  const now = new Date(Date.now() - 2000);
  const startMs = Date.now() - 1000;
  const endMs = startMs + PERIOD_30D_MS;

  await assertSucceeds(
    createUserWithTrial(parentDb, "elig_parent", {
      userId: "elig_parent",
      displayName: "Encarregado Elegível",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: startMs,
      trialEndsAtMs: startMs + 432000000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    createUserWithTrial(suspendedParentDb, "elig_suspended_parent", {
      userId: "elig_suspended_parent",
      displayName: "Encarregado Suspenso",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: startMs,
      trialEndsAtMs: startMs + 432000000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("users").doc("elig_suspended_parent").update({
      accountStatus: "SUSPENDED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    createUserWithTrial(childUserDb, "elig_child", {
      userId: "elig_child",
      displayName: "Filho",
      role: "CHILD",
      accountStatus: "TRIAL",
      trialStartedAtMs: startMs,
      trialEndsAtMs: startMs + 432000000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Eligible PARENT CAN have a PENDING order created
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_elig_ok").set({
      orderId: "ord_elig_ok",
      userId: "elig_parent",
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "MPESA",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Billing UID STILL cannot directly read users/{uid}
  await assertFails(billDb.collection("users").doc("elig_parent").get());

  // CHILD account CANNOT initiate PENDING or PAID orders
  await assertFails(
    billDb.collection("billingOrders").doc("ord_child_pending").set({
      orderId: "ord_child_pending",
      userId: "elig_child",
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "MPESA",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    billDb.collection("billingOrders").doc("ord_child_paid").set({
      orderId: "ord_child_paid",
      userId: "elig_child",
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PAID",
      provider: "MPESA",
      paidAtMs: startMs,
      periodStartMs: startMs,
      periodEndMs: endMs,
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // SUSPENDED parent CANNOT initiate new PENDING or PAID orders
  await assertFails(
    billDb.collection("billingOrders").doc("ord_susp_pending").set({
      orderId: "ord_susp_pending",
      userId: "elig_suspended_parent",
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "EMOLA",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Missing user profile CANNOT initiate PENDING orders
  await assertFails(
    billDb.collection("billingOrders").doc("ord_ghost_user").set({
      orderId: "ord_ghost_user",
      userId: "nonexistent_uid",
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "MKESH",
      createdByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Child cannot forge or read another guardian's billing docs
  await assertFails(childUserDb.collection("billingOrders").doc("ord_elig_ok").get());
  await assertFails(childUserDb.collection("billingSubscriptions").doc("elig_parent").get());
  await assertFails(
    childUserDb.collection("billingOrders").doc("ord_child_forge").set({
      orderId: "ord_child_forge",
      userId: "elig_child",
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "MPESA",
      createdByUid: "elig_child",
      createdAt: now,
      updatedAt: now,
    })
  );

  // If an eligible parent is suspended AFTER order creation, settling PENDING -> PAID still succeeds
  await assertSucceeds(
    adminDb.collection("users").doc("elig_parent").update({
      accountStatus: "SUSPENDED",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_elig_ok").update({
      status: "PAID",
      paidAtMs: startMs,
      periodStartMs: startMs,
      periodEndMs: endMs,
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Trial account cannot delete child profile, unlink device, or swap linkedDeviceUid until paid plan is active", async () => {
  const trialUid = "trial_single_parent";
  const trialDb = googleDb(trialUid);
  const billDb = billingDb();
  const now = new Date(Date.now() - 2000);
  const startMs = Date.now() - 2000;

  await assertSucceeds(
    createUserWithTrial(trialDb, trialUid, {
      userId: trialUid,
      displayName: "Pai Teste",
      email: "teste@example.com",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: startMs,
      trialEndsAtMs: startMs + 432000000,
      activatedByAdmin: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    trialDb.collection("users").doc(trialUid).collection("children").doc("child_fixed").set({
      userId: trialUid,
      name: "Filho 1",
      deviceModel: "Galaxy A15",
      online: true,
      batteryPercent: 80,
      dailyLimitMinutes: 180,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Initial pairing (setting linkedDeviceUid from null -> CHILD_UID) is allowed during trial
  await assertSucceeds(
    trialDb.collection("users").doc(trialUid).collection("linkedDevices").doc(CHILD_UID).set({
      ownerId: trialUid,
      deviceUid: CHILD_UID,
      childId: "child_fixed",
      childName: "Filho 1",
      createdAt: now,
    })
  );
  await assertSucceeds(
    trialDb.collection("users").doc(trialUid).collection("children").doc("child_fixed").update({
      linkedDeviceUid: CHILD_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Updating harmless fields (batteryPercent) still works while keeping same linkedDeviceUid
  await assertSucceeds(
    trialDb.collection("users").doc(trialUid).collection("children").doc("child_fixed").update({
      batteryPercent: 75,
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Trial CANNOT swap linkedDeviceUid, clear linkedDeviceUid, unlink device, or delete child
  await assertFails(
    trialDb.collection("users").doc(trialUid).collection("children").doc("child_fixed").update({
      linkedDeviceUid: "another_device_uid",
      updatedAt: new Date(Date.now() - 600),
    })
  );
  await assertFails(
    trialDb.collection("users").doc(trialUid).collection("children").doc("child_fixed").update({
      linkedDeviceUid: null,
      updatedAt: new Date(Date.now() - 600),
    })
  );
  await assertFails(
    trialDb.collection("users").doc(trialUid).collection("linkedDevices").doc(CHILD_UID).delete()
  );
  await assertFails(
    trialDb.collection("users").doc(trialUid).collection("children").doc("child_fixed").delete()
  );

  // Once the user has an ACTIVE paid subscription, unlinking and deleting are allowed
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(trialUid).set({
      userId: trialUid,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "ACTIVE",
      currentPeriodStartMs: startMs,
      paidUntilMs: startMs + PERIOD_30D_MS,
      paymentMethod: "MPESA",
      updatedByUid: BILLING_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    trialDb.collection("users").doc(trialUid).collection("linkedDevices").doc(CHILD_UID).delete()
  );
  await assertSucceeds(
    trialDb.collection("users").doc(trialUid).collection("children").doc("child_fixed").delete()
  );
});

test("Child profile allows dailyLimitMinutes 0 (disabled) and rejects values between 1..14 or negative", async () => {
  const limitParentUid = "limit_test_parent";
  const aliceDb = googleDb(limitParentUid);
  const baseMs = Date.now() - 5000;
  const baseDate = new Date(baseMs);

  await assertSucceeds(
    createUserWithTrial(aliceDb, limitParentUid, {
      userId: limitParentUid,
      displayName: "Alice Parent",
      email: "alice@example.com",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: baseMs,
      trialEndsAtMs: baseMs + 432000000,
      activatedByAdmin: false,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );

  const childRef = aliceDb.collection("users").doc(limitParentUid).collection("children").doc("child_nolimit");

  await assertSucceeds(
    childRef.set({
      userId: limitParentUid,
      name: "Sofia",
      deviceModel: "Pixel 8",
      online: true,
      batteryPercent: 80,
      dailyLimitMinutes: 0,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );

  await assertSucceeds(
    childRef.update({
      dailyLimitMinutes: 1200,
      updatedAt: new Date(baseMs + 500),
    })
  );

  await assertSucceeds(
    childRef.update({
      dailyLimitMinutes: 0,
      updatedAt: new Date(baseMs + 1000),
    })
  );

  await assertFails(
    childRef.update({
      dailyLimitMinutes: 10,
      updatedAt: new Date(baseMs + 1500),
    })
  );

  await assertFails(
    childRef.update({
      dailyLimitMinutes: -1,
      updatedAt: new Date(baseMs + 2000),
    })
  );
});

test("Linked child can sync own screen time, battery, GPS, and appUsage minutes without altering parental limits", async () => {
  const pUid = "sync_parent_uid";
  const cUid = "sync_child_uid";
  const otherChildUid = "other_child_uid";
  const parentDb = googleDb(pUid);
  const childDb = googleDb(cUid);
  const baseMs = Date.now() - 10000;
  const baseDate = new Date(baseMs);

  await assertSucceeds(
    createUserWithTrial(parentDb, pUid, {
      userId: pUid,
      displayName: "Pai Sync",
      email: "paisync@example.com",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: baseMs,
      trialEndsAtMs: baseMs + 432000000,
      activatedByAdmin: false,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );

  await assertSucceeds(
    parentDb.collection("users").doc(pUid).collection("children").doc("c_own").set({
      userId: pUid,
      name: "Filho Sync",
      deviceModel: "Galaxy A15",
      online: true,
      batteryPercent: 80,
      dailyScreenTimeMinutes: 10,
      dailyLimitMinutes: 180,
      linkedDeviceUid: cUid,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );

  await assertSucceeds(
    parentDb.collection("users").doc(pUid).collection("children").doc("c_other").set({
      userId: pUid,
      name: "Outro Filho",
      deviceModel: "Redmi 12",
      online: true,
      batteryPercent: 60,
      dailyLimitMinutes: 120,
      linkedDeviceUid: otherChildUid,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );

  await assertSucceeds(
    parentDb.collection("users").doc(pUid).collection("linkedDevices").doc(cUid).set({
      ownerId: pUid,
      deviceUid: cUid,
      childId: "c_own",
      childName: "Filho Sync",
      createdAt: baseDate,
    })
  );

  // Child CAN update own telemetry fields
  await assertSucceeds(
    childDb.collection("users").doc(pUid).collection("children").doc("c_own").update({
      online: true,
      batteryPercent: 72,
      charging: false,
      dailyScreenTimeMinutes: 45,
      lastLatitude: -25.9692,
      lastLongitude: 32.5732,
      lastLocationLabel: "Maputo",
      lastLocationTimeMs: baseMs + 1000,
      lastSyncMs: baseMs + 1000,
      updatedAt: new Date(baseMs + 1000),
    })
  );

  // Child CANNOT alter dailyLimitMinutes or unlink itself or update another child
  await assertFails(
    childDb.collection("users").doc(pUid).collection("children").doc("c_own").update({
      dailyLimitMinutes: 0,
      updatedAt: new Date(baseMs + 1200),
    })
  );
  await assertFails(
    childDb.collection("users").doc(pUid).collection("children").doc("c_own").update({
      linkedDeviceUid: null,
      updatedAt: new Date(baseMs + 1200),
    })
  );
  await assertFails(
    childDb.collection("users").doc(pUid).collection("children").doc("c_other").update({
      dailyScreenTimeMinutes: 1,
      updatedAt: new Date(baseMs + 1200),
    })
  );

  // Child CAN create/update appUsage minutes for own childId (dailyLimitMinutes must be 0 on create)
  const ownAppRef = childDb.collection("users").doc(pUid).collection("appUsage").doc("usage_c_own_yt");
  await assertSucceeds(
    ownAppRef.set({
      userId: pUid,
      childId: "c_own",
      appName: "YouTube",
      packageName: "com.google.android.youtube",
      category: "VIDEO",
      minutesToday: 25,
      weeklyMinutes: 25,
      dailyLimitMinutes: 0,
      blockedDuringStudy: false,
      blockedDuringRest: false,
      newlyInstalled: false,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );
  await assertSucceeds(
    ownAppRef.update({
      minutesToday: 30,
      weeklyMinutes: 30,
      updatedAt: new Date(baseMs + 1500),
    })
  );

  // Child CANNOT tamper with dailyLimitMinutes or blockedDuringStudy, nor write for another child
  await assertFails(
    ownAppRef.update({
      dailyLimitMinutes: 999,
      updatedAt: new Date(baseMs + 1600),
    })
  );
  await assertFails(
    ownAppRef.update({
      blockedDuringStudy: true,
      updatedAt: new Date(baseMs + 1600),
    })
  );
  await assertFails(
    childDb.collection("users").doc(pUid).collection("appUsage").doc("usage_c_other_yt").set({
      userId: pUid,
      childId: "c_other",
      appName: "YouTube",
      category: "VIDEO",
      minutesToday: 10,
      dailyLimitMinutes: 0,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );
});

test("Strictly accepts only individual_200mzn_30d (200 MZN / 30d) and rejects 100 MZN", async () => {
  const billDb = billingDb();
  const aliceDb = googleDb(PARENT_UID);
  const nowMs = Date.now();
  const baseDate = new Date(nowMs - 5000);
  const startMs = nowMs - 2000;
  const endMs = startMs + PERIOD_30D_MS;

  await assertSucceeds(
    createUserWithTrial(aliceDb, PARENT_UID, {
      userId: PARENT_UID,
      displayName: "Alice",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: nowMs - 1000,
      trialEndsAtMs: nowMs - 1000 + 432000000,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );

  // Reject 100 MZN plan on order create
  await assertFails(
    billDb.collection("billingOrders").doc("ord_100_rejected").set({
      orderId: "ord_100_rejected",
      userId: PARENT_UID,
      planId: LEGACY_PLAN_ID,
      amountMzn: 100,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "MPESA",
      createdByUid: BILLING_UID,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );

  // Reject mismatched planId / amountMzn
  await assertFails(
    billDb.collection("billingOrders").doc("ord_mismatch").set({
      orderId: "ord_mismatch",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 100,
      currency: "MZN",
      durationDays: 30,
      status: "PENDING",
      provider: "MPESA",
      createdByUid: BILLING_UID,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );

  // Reject 100 MZN plan on subscription create
  await assertFails(
    billDb.collection("billingSubscriptions").doc(PARENT_UID).set({
      userId: PARENT_UID,
      planId: LEGACY_PLAN_ID,
      amountMzn: 100,
      currency: "MZN",
      durationDays: 30,
      status: "ACTIVE",
      currentPeriodStartMs: startMs,
      paidUntilMs: endMs,
      updatedByUid: BILLING_UID,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );

  // Accept 200 MZN plan on order and subscription create, and reject downgrade back to 100 MZN
  await assertSucceeds(
    billDb.collection("billingOrders").doc("ord_200_ok").set({
      orderId: "ord_200_ok",
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "PAID",
      provider: "MPESA",
      paidAtMs: startMs,
      periodStartMs: startMs,
      periodEndMs: endMs,
      createdByUid: BILLING_UID,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );
  await assertSucceeds(
    billDb.collection("billingSubscriptions").doc(PARENT_UID).set({
      userId: PARENT_UID,
      planId: PLAN_ID,
      amountMzn: 200,
      currency: "MZN",
      durationDays: 30,
      status: "ACTIVE",
      currentPeriodStartMs: startMs,
      paidUntilMs: endMs,
      lastOrderId: "ord_200_ok",
      paymentMethod: "MPESA",
      updatedByUid: BILLING_UID,
      createdAt: baseDate,
      updatedAt: baseDate,
    })
  );
  await assertFails(
    billDb.collection("billingSubscriptions").doc(PARENT_UID).update({
      planId: LEGACY_PLAN_ID,
      amountMzn: 100,
      updatedAt: new Date(nowMs - 500),
    })
  );
});

test("Device trial anti-abuse lock blocks sign-out, clear-data, and new-email trial resets", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = googleDb(PARENT_UID);
  const bobDb = googleDb(OTHER_UID);
  const adminDb = googleDb(ADMIN_UID, { email: "masquil0000@gmail.com", email_verified: true });
  const sharedHash = deviceHashFor("phone_moz_001");
  const nowMs = Date.now();
  const nowDate = new Date(nowMs - 1000);
  const trialStart = nowMs - 1000;
  const trialEnd = trialStart + 432000000;

  // Unauthenticated cannot read or write deviceTrials
  await assertFails(unauthDb.collection("deviceTrials").doc(sharedHash).get());
  await assertFails(
    unauthDb.collection("deviceTrials").doc(sharedHash).set({
      deviceHash: sharedHash,
      firstUserId: PARENT_UID,
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialEnd,
      createdAt: nowDate,
    })
  );

  // Regular user cannot create users/{uid} without claiming deviceTrials or without trialDeviceHash
  await assertFails(
    aliceDb.collection("users").doc(PARENT_UID).set({
      userId: PARENT_UID,
      displayName: "No Hash",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialEnd,
      createdAt: nowDate,
      updatedAt: nowDate,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(PARENT_UID).set({
      userId: PARENT_UID,
      displayName: "Unclaimed Device",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialEnd,
      trialDeviceHash: sharedHash,
      createdAt: nowDate,
      updatedAt: nowDate,
    })
  );

  // First account claims the device trial atomically
  await assertSucceeds(
    createUserWithTrial(aliceDb, PARENT_UID, {
      userId: PARENT_UID,
      displayName: "Alice",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialEnd,
      activatedByAdmin: false,
      createdAt: nowDate,
      updatedAt: nowDate,
    }, "phone_moz_001")
  );

  // Anti-enumeration: regular users cannot list deviceTrials, cannot update, cannot delete
  await assertFails(bobDb.collection("deviceTrials").get());
  await assertFails(
    aliceDb.collection("deviceTrials").doc(sharedHash).update({
      trialEndsAtMs: trialEnd + 432000000,
    })
  );
  await assertFails(aliceDb.collection("deviceTrials").doc(sharedHash).delete());

  // Second account (new email after sign-out / clear data) on the SAME device CANNOT start a fresh 5-day trial
  await assertFails(
    createUserWithTrial(bobDb, OTHER_UID, {
      userId: OTHER_UID,
      displayName: "Bob New Email",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: trialStart,
      trialEndsAtMs: trialEnd,
      activatedByAdmin: false,
      createdAt: nowDate,
      updatedAt: nowDate,
    }, "phone_moz_001")
  );
  await assertFails(
    bobDb.collection("users").doc(OTHER_UID).set({
      userId: OTHER_UID,
      displayName: "Bob Fresh Reset",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: nowMs,
      trialEndsAtMs: nowMs + 432000000,
      trialDeviceHash: sharedHash,
      activatedByAdmin: false,
      createdAt: nowDate,
      updatedAt: nowDate,
    })
  );

  // Simulate expired device trial (started 10 days ago, ended 5 days ago)
  const expiredHash = deviceHashFor("phone_moz_expired");
  const expiredStart = nowMs - 10 * 86400000;
  const expiredEnd = expiredStart + 432000000;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("deviceTrials").doc(expiredHash).set({
      deviceHash: expiredHash,
      firstUserId: PARENT_UID,
      trialStartedAtMs: expiredStart,
      trialEndsAtMs: expiredEnd,
      createdAt: nowDate,
    });
  });

  // New email on expired device MUST inherit the expired window and cannot read notifications
  await assertSucceeds(
    bobDb.collection("users").doc(OTHER_UID).set({
      userId: OTHER_UID,
      displayName: "Bob On Expired Phone",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: expiredStart,
      trialEndsAtMs: expiredEnd,
      trialDeviceHash: expiredHash,
      activatedByAdmin: false,
      createdAt: nowDate,
      updatedAt: nowDate,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(OTHER_UID).collection("sharedNotifications").get()
  );

  // Existing user with legacy profile (without deviceTrials entry) can backfill exact existing window
  const legacyHash = deviceHashFor("phone_moz_legacy");
  const legacyUid = "legacy_user_1";
  const legacyDb = googleDb(legacyUid);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(legacyUid).set({
      userId: legacyUid,
      displayName: "Legacy",
      role: "PARENT",
      accountStatus: "TRIAL",
      trialStartedAtMs: expiredStart,
      trialEndsAtMs: expiredEnd,
      createdAt: nowDate,
      updatedAt: nowDate,
    });
  });
  await assertFails(
    legacyDb.collection("deviceTrials").doc(legacyHash).set({
      deviceHash: legacyHash,
      firstUserId: legacyUid,
      trialStartedAtMs: expiredStart,
      trialEndsAtMs: nowMs + 432000000,
      createdAt: nowDate,
    })
  );
  await assertSucceeds(
    legacyDb.collection("deviceTrials").doc(legacyHash).set({
      deviceHash: legacyHash,
      firstUserId: legacyUid,
      trialStartedAtMs: expiredStart,
      trialEndsAtMs: expiredEnd,
      createdAt: nowDate,
    })
  );

  // Admin can list and delete deviceTrials for support
  await assertSucceeds(adminDb.collection("deviceTrials").get());
  await assertSucceeds(adminDb.collection("deviceTrials").doc(sharedHash).delete());
});
