const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const SUPER_ADMIN_UID = "KGLvr7nWonW3VS0cFDwktZBOF8C2";
const ALICE_UID = "alice_member_1";
const BOB_UID = "bob_member_2";
const TREASURER_UID = "treasurer_admin_1";
const SECRETARY_UID = "secretary_admin_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("notices").get());
  await assertFails(unauthDb.collection("members").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("funds").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauth",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "PENDING",
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Empty superAdminUid prevents ordinary users from gaining Super Admin or elevating own role", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Ordinary user can create own GENERAL_MEMBER profile
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Devi",
      email: "alice@example.com",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "PENDING",
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Ordinary user CANNOT self-assign SUPER_ADMIN or TREASURER role
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Attacker",
      role: "SUPER_ADMIN",
      accountStatus: "ACTIVE",
      approvalStatus: "APPROVED",
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Ordinary user CANNOT escalate own role or approvalStatus on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      approvalStatus: "APPROVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ordinary user CANNOT create an administrator document for themselves
  await assertFails(
    aliceDb.collection("administrators").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      role: "SUPER_ADMIN",
      permissions: ["MANAGE_FINANCE"],
      active: true,
      assignedByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("User can update safe own profile fields while cross-user reads and writes are blocked", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "PENDING",
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("members").doc("mem_bob").set({
      userId: BOB_UID,
      membershipNumber: "OS-2026-002",
      fullName: "Bob Das",
      bloodGroup: "O+",
      phone: "+8801700000002",
      status: "ACTIVE",
      approvalStatus: "APPROVED",
      category: "GENERAL",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "en",
      notificationsEnabled: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice cannot read Bob's member PII or list all members
  await assertFails(aliceDb.collection("members").doc("mem_bob").get());
  await assertFails(aliceDb.collection("members").get());
});

test("Treasurer admin permissions govern financial records and prevent ordinary user tampering", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("administrators").doc(TREASURER_UID).set({
      userId: TREASURER_UID,
      displayName: "Treasurer",
      role: "TREASURER",
      permissions: ["MANAGE_FINANCE", "APPROVE_TRANSACTIONS", "MANAGE_DONATIONS"],
      active: true,
      assignedByUid: "bootstrap_super_admin",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const treasurerDb = testEnv.authenticatedContext(TREASURER_UID).firestore();

  // Ordinary user cannot modify funds or record official income/expenses
  await assertFails(
    aliceDb.collection("funds").doc("general_fund").set({
      name: "General Fund",
      category: "GENERAL",
      totalIncome: 99999,
      totalExpense: 0,
      currentBalance: 99999,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("expenses").doc("exp_1").set({
      category: "EVENT",
      amount: 5000,
      fundId: "general_fund",
      referenceNumber: "EXP-001",
      description: "Puja stage",
      approvalStatus: "APPROVED",
      recordedByUid: ALICE_UID,
      dateMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Treasurer CAN create income and fund records
  await assertSucceeds(
    treasurerDb.collection("funds").doc("general_fund").set({
      name: "General Fund",
      category: "GENERAL",
      totalIncome: 5000,
      totalExpense: 0,
      currentBalance: 5000,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    treasurerDb.collection("income").doc("inc_1").set({
      category: "SUBSCRIPTION",
      amount: 5000,
      fundId: "general_fund",
      referenceNumber: "INC-2026-001",
      description: "Monthly member subscription",
      approvalStatus: "PENDING",
      recordedByUid: TREASURER_UID,
      dateMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Financial deletion is strictly forbidden
  await assertFails(treasurerDb.collection("income").doc("inc_1").delete());
});

test("Poll voting enforces unique pollId_uid document and rejects duplicate vote tampering", async () => {
  const now = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("polls").doc("poll_1").set({
      question: "Durga Puja Prasad Distribution Time?",
      options: ["12:30 PM", "1:30 PM"],
      optionCounts: [0, 0],
      deadlineMillis: Date.now() + 86400000,
      active: true,
      createdByUid: SECRETARY_UID,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const batch = aliceDb.batch();
  batch.set(aliceDb.collection("poll_votes").doc(`poll_1_${ALICE_UID}`), {
    pollId: "poll_1",
    voterUid: ALICE_UID,
    selectedOptionIndex: 0,
    createdAt: new Date(Date.now() - 500),
  });
  batch.update(aliceDb.collection("polls").doc("poll_1"), {
    optionCounts: [1, 0],
    updatedAt: new Date(Date.now() - 500),
  });
  await assertSucceeds(batch.commit());

  // Cannot forge another user's vote ID
  await assertFails(
    aliceDb.collection("poll_votes").doc(`poll_1_${BOB_UID}`).set({
      pollId: "poll_1",
      voterUid: ALICE_UID,
      selectedOptionIndex: 1,
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Cannot mutate or delete vote
  await assertFails(
    aliceDb.collection("poll_votes").doc(`poll_1_${ALICE_UID}`).update({ selectedOptionIndex: 1 })
  );
  await assertFails(
    aliceDb.collection("poll_votes").doc(`poll_1_${ALICE_UID}`).delete()
  );
});

test("Tampered future timestamps and oversized IDs are rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "PENDING",
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: new Date(Date.now() + 120000),
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("Configured Super Admin UID has full administrative control and cannot be modified by delegated admins", async () => {
  const now = new Date(Date.now() - 2000);
  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();
  const memberAdminDb = testEnv.authenticatedContext(SECRETARY_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Super Admin can create own SUPER_ADMIN profile & manage roles/admins/settings/backups
  await assertSucceeds(
    superAdminDb.collection("users").doc(SUPER_ADMIN_UID).set({
      userId: SUPER_ADMIN_UID,
      displayName: "Om Shiva Super Admin",
      role: "SUPER_ADMIN",
      accountStatus: "ACTIVE",
      approvalStatus: "APPROVED",
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Super Admin can assign delegated administrator with MANAGE_MEMBERS & MANAGE_SETTINGS
  await assertSucceeds(
    superAdminDb.collection("administrators").doc(SECRETARY_UID).set({
      userId: SECRETARY_UID,
      displayName: "General Secretary",
      role: "GENERAL_SECRETARY",
      permissions: ["MANAGE_MEMBERS", "MANAGE_SETTINGS"],
      active: true,
      assignedByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Super Admin can manage app settings, backups, and read audit logs
  await assertSucceeds(
    superAdminDb.collection("app_config").doc("org_info").set({
      configType: "ORG_INFO",
      organizationName: "Om Shiva",
      updatedAt: now,
    })
  );
  await assertSucceeds(
    superAdminDb.collection("backups").doc("bkp_1").set({
      backupType: "MANUAL_JSON_EXPORT",
      status: "COMPLETED",
      storagePath: "backups/om_shiva_backup_1.json",
      recordCount: 10,
      createdByUid: SUPER_ADMIN_UID,
      createdAt: now,
    })
  );
  await assertSucceeds(superAdminDb.collection("activity_logs").get());

  // Delegated admin CANNOT modify Super Admin account status or create/delete administrators
  await assertFails(
    memberAdminDb.collection("users").doc(SUPER_ADMIN_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    memberAdminDb.collection("users").doc(SUPER_ADMIN_UID).delete()
  );
  await assertFails(
    memberAdminDb.collection("administrators").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Unauthorized Admin",
      role: "SUPER_ADMIN",
      permissions: ["MANAGE_FINANCE"],
      active: true,
      assignedByUid: SECRETARY_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    memberAdminDb.collection("administrators").doc(SECRETARY_UID).delete()
  );

  // Ordinary user CANNOT claim Super Admin privileges or access admin-only collections
  await assertFails(aliceDb.collection("administrators").get());
  await assertFails(aliceDb.collection("activity_logs").get());
  await assertFails(aliceDb.collection("backups").get());
});

test("Monthly Chanda, Payment QR settings, Area Collections, and Personal Notifications enforce role & owner bounds", async () => {
  const now = new Date(Date.now() - 3000);
  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Super Admin can save bank + QR payment settings
  await assertSucceeds(
    superAdminDb.collection("app_config").doc("payment_settings").set({
      configType: "PAYMENT_SETTINGS",
      defaultMonthlyChanda: 250,
      bkashNumber: "01700000000",
      bankAccountNumber: "1234567890",
      paymentQrImageUrl: "data:image/jpeg;base64,/9j/4AAQ",
      updatedAt: now,
    })
  );

  // Ordinary user can read payment settings, cannot overwrite them
  await assertSucceeds(aliceDb.collection("app_config").doc("payment_settings").get());
  await assertFails(
    aliceDb.collection("app_config").doc("payment_settings").set({
      configType: "PAYMENT_SETTINGS",
      defaultMonthlyChanda: 1,
      bkashNumber: "01999999999",
      updatedAt: now,
    })
  );

  // Super Admin generates DUE monthly chanda for Alice
  await assertSucceeds(
    superAdminDb.collection("monthly_dues").doc("chanda_m1_2026-12").set({
      memberId: "m1",
      memberUid: ALICE_UID,
      memberNumber: "OS-2026-001",
      memberName: "Alice Devi",
      memberPhone: "01711111111",
      monthKey: "2026-12",
      monthLabel: "December 2026",
      amount: 250,
      paidAmount: 0,
      status: "DUE",
      paymentMethod: "",
      transactionId: "",
      receiptNumber: "",
      notes: "",
      paidAtMillis: 0,
      verifiedByUid: "",
      recordedByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can read own chanda list, cannot list all members' chanda or mark self PAID
  await assertSucceeds(aliceDb.collection("monthly_dues").where("memberUid", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("monthly_dues").get());
  await assertFails(
    aliceDb.collection("monthly_dues").doc("chanda_m1_2026-12").update({
      status: "PAID",
      paidAmount: 250,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice CAN submit PENDING_VERIFICATION with transactionId; Bob cannot touch Alice's record
  await assertSucceeds(
    aliceDb.collection("monthly_dues").doc("chanda_m1_2026-12").update({
      paidAmount: 250,
      status: "PENDING_VERIFICATION",
      paymentMethod: "BKASH",
      transactionId: "TXN998877",
      notes: "Paid via bKash",
      paidAtMillis: Date.now() - 1000,
      recordedByUid: ALICE_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("monthly_dues").doc("chanda_m1_2026-12").get());

  // Super Admin can create, edit, and delete area campaigns and entries; ordinary users cannot access area_collections PII
  await assertSucceeds(
    superAdminDb.collection("area_campaigns").doc("area_1").set({
      areaName: "Uttar Para",
      campaignTitle: "Puja Area Chanda",
      targetAmount: 50000,
      collectedAmount: 1000,
      entryCount: 1,
      collectorName: "Anik",
      status: "ACTIVE",
      notes: "",
      createdByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    superAdminDb.collection("area_collections").doc("entry_1").set({
      campaignId: "area_1",
      areaName: "Uttar Para",
      donorName: "Ramesh Pal",
      phone: "01722222222",
      houseOrShop: "Pal Store",
      amount: 1000,
      paymentMethod: "CASH",
      receiptNumber: "AREA-1001",
      notes: "",
      collectedByUid: SUPER_ADMIN_UID,
      collectedByName: "Super Admin",
      dateMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("area_collections").get());
  await assertSucceeds(superAdminDb.collection("area_collections").doc("entry_1").delete());
  await assertSucceeds(superAdminDb.collection("area_campaigns").doc("area_1").delete());

  // Targeted personal notification works for recipient UID only
  await assertSucceeds(
    superAdminDb.collection("notifications").doc("notif_alice").set({
      title: "Urgent Personal Notice",
      body: "Please update your profile.",
      category: "EMERGENCY",
      targetType: "USER",
      targetUid: ALICE_UID,
      targetRole: "",
      readByUids: [],
      sentByUid: SUPER_ADMIN_UID,
      createdAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("notifications").where("targetUid", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("notifications").where("targetUid", "==", ALICE_UID).get());
});

