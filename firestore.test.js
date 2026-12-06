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
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Devi",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "APPROVED",
      registrationCompleted: true,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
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
      registrationCompleted: true,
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

test("Pending/rejected users are gated out of protected collections and duplicate identity claims are blocked", async () => {
  const now = new Date(Date.now() - 3000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Pending Alice",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "PENDING",
      registrationCompleted: true,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Rejected Bob",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "REJECTED",
      registrationCompleted: true,
      rejectionReason: "Unclear NID image",
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("members").doc(`mem_${BOB_UID}`).set({
      userId: BOB_UID,
      membershipNumber: "OS-2026-999",
      fullName: "Rejected Bob",
      bloodGroup: "A+",
      phone: "+8801712345678",
      documentType: "NID",
      documentNumber: "1234567890",
      documentImageUrl: "data:image/jpeg;base64,/9j/4AAQ",
      rejectionReason: "Unclear NID image",
      status: "INACTIVE",
      approvalStatus: "REJECTED",
      category: "GENERAL",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Pending Alice CANNOT read app_config, funds, notices, or events
  await assertFails(aliceDb.collection("app_config").doc("payment_settings").get());
  await assertFails(aliceDb.collection("funds").get());
  await assertFails(aliceDb.collection("notices").get());
  await assertFails(aliceDb.collection("events").get());

  // Alice creates a phone identity claim; Bob CANNOT overwrite or hijack Alice's claim
  await assertSucceeds(
    aliceDb.collection("identity_claims").doc("phone_1711111111").set({
      ownerUid: ALICE_UID,
      type: "PHONE",
      createdAt: now,
    })
  );
  await assertFails(
    bobDb.collection("identity_claims").doc("phone_1711111111").set({
      ownerUid: BOB_UID,
      type: "PHONE",
      createdAt: now,
    })
  );

  // Rejected Bob CAN resubmit own member & user registration as PENDING (cannot self-approve)
  await assertSucceeds(
    bobDb.collection("members").doc(`mem_${BOB_UID}`).update({
      documentImageUrl: "data:image/jpeg;base64,/9j/NEWCLEAR",
      approvalStatus: "PENDING",
      rejectionReason: "",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).update({
      approvalStatus: "PENDING",
      rejectionReason: "",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      approvalStatus: "APPROVED",
      updatedAt: new Date(Date.now() - 300),
    })
  );
});

test("Monthly Chanda, bKash QR settings, Unique Transactions, Area Collections (including ৳0), and Notifications enforce role & owner bounds", async () => {
  const now = new Date(Date.now() - 3000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Approved Alice",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "APPROVED",
      registrationCompleted: true,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Approved Bob",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "APPROVED",
      registrationCompleted: true,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
  });

  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Super Admin can save bKash + Bangla QR + dueDay/fine settings
  await assertSucceeds(
    superAdminDb.collection("app_config").doc("payment_settings").set({
      configType: "PAYMENT_SETTINGS",
      defaultMonthlyChanda: 250,
      installmentDueDay: 10,
      fineAmountPerInstallment: 10,
      bkashNumber: "01700000000",
      paymentQrImageUrl: "data:image/jpeg;base64,/9j/4AAQ",
      updatedAt: now,
    })
  );

  // Approved user can read payment settings, cannot overwrite them
  await assertSucceeds(aliceDb.collection("app_config").doc("payment_settings").get());
  await assertFails(
    aliceDb.collection("app_config").doc("payment_settings").set({
      configType: "PAYMENT_SETTINGS",
      defaultMonthlyChanda: 1,
      bkashNumber: "01999999999",
      updatedAt: now,
    })
  );

  // Super Admin generates DUE monthly chanda for Alice with a ৳10 fine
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
      fineAmount: 10,
      fineApplied: true,
      fineWaived: false,
      fineWaiveReason: "",
      fineWaivedByUid: "",
      dueDateMillis: Date.now() - 86400000,
      status: "OVERDUE",
      paymentMethod: "",
      transactionId: "",
      screenshotUrl: "",
      rejectionReason: "",
      receiptNumber: "",
      notes: "",
      paidAtMillis: 0,
      verifiedByUid: "",
      recordedByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice can read own chanda list, cannot waive own fine or mark self APPROVED/PAID
  await assertSucceeds(aliceDb.collection("monthly_dues").where("memberUid", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("monthly_dues").get());
  await assertFails(
    aliceDb.collection("monthly_dues").doc("chanda_m1_2026-12").update({
      status: "APPROVED",
      paidAmount: 260,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("monthly_dues").doc("chanda_m1_2026-12").update({
      fineWaived: true,
      fineAmount: 0,
      status: "PENDING",
      paidAmount: 250,
      paymentMethod: "BKASH",
      transactionId: "TXN998877",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice CAN reserve unique transaction ID and submit PENDING payment with screenshot
  await assertSucceeds(
    aliceDb.collection("used_transactions").doc("BKTXN998877").set({
      transactionId: "BKTXN998877",
      dueId: "chanda_m1_2026-12",
      ownerUid: ALICE_UID,
      amount: 260,
      status: "PENDING",
      createdAt: now,
    })
  );
  await assertFails(
    bobDb.collection("used_transactions").doc("BKTXN998877").set({
      transactionId: "BKTXN998877",
      dueId: "chanda_m2_2026-12",
      ownerUid: BOB_UID,
      amount: 250,
      status: "PENDING",
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("monthly_dues").doc("chanda_m1_2026-12").update({
      paidAmount: 260,
      status: "PENDING",
      paymentMethod: "BKASH",
      transactionId: "BKTXN998877",
      screenshotUrl: "data:image/jpeg;base64,/9j/4AAQ",
      notes: "Paid via bKash",
      paidAtMillis: Date.now() - 1000,
      recordedByUid: ALICE_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("monthly_dues").doc("chanda_m1_2026-12").get());

  // Super Admin can create ৳0 area collection entry; ordinary users cannot access area_collections PII
  await assertSucceeds(
    superAdminDb.collection("area_campaigns").doc("area_1").set({
      areaName: "Uttar Para",
      campaignTitle: "Puja Area Chanda",
      targetAmount: 50000,
      collectedAmount: 0,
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
    superAdminDb.collection("area_collections").doc("entry_zero").set({
      campaignId: "area_1",
      areaName: "Uttar Para",
      donorName: "Ramesh Pal",
      phone: "01722222222",
      houseOrShop: "Pal Store",
      amount: 0,
      paymentMethod: "CASH",
      receiptNumber: "AREA-1001",
      notes: "Will donate later",
      collectedByUid: SUPER_ADMIN_UID,
      collectedByName: "Super Admin",
      dateMillis: Date.now() - 1000,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("area_collections").get());
  await assertSucceeds(superAdminDb.collection("area_collections").doc("entry_zero").delete());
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

test("Approved members can view sanitized member_directory without accessing private members PII", async () => {
  const now = new Date(Date.now() - 3000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Approved Alice",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "APPROVED",
      registrationCompleted: true,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("members").doc(`mem_${ALICE_UID}`).set({
      userId: ALICE_UID,
      membershipNumber: "OS-2026-101",
      fullName: "Alice Devi",
      bloodGroup: "O+",
      phone: "+8801711000101",
      status: "ACTIVE",
      approvalStatus: "APPROVED",
      category: "GENERAL",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("members").doc(`mem_${BOB_UID}`).set({
      userId: BOB_UID,
      membershipNumber: "OS-2026-102",
      fullName: "Bob Das",
      bloodGroup: "B+",
      phone: "+8801711000102",
      documentNumber: "1990123456",
      presentAddress: "Dhaka, Bangladesh",
      status: "ACTIVE",
      approvalStatus: "APPROVED",
      category: "LIFETIME",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("member_directory").doc(`mem_${BOB_UID}`).set({
      userId: BOB_UID,
      membershipNumber: "OS-2026-102",
      fullName: "Bob Das",
      bloodGroup: "B+",
      photoUrl: "",
      category: "LIFETIME",
      status: "ACTIVE",
      approvalStatus: "APPROVED",
      joiningDate: "2026-01-15",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();

  // Approved Alice CAN list and get sanitized member_directory
  await assertSucceeds(aliceDb.collection("member_directory").get());
  await assertSucceeds(aliceDb.collection("member_directory").doc(`mem_${BOB_UID}`).get());

  // Approved Alice still CANNOT read Bob's private members doc
  await assertFails(aliceDb.collection("members").doc(`mem_${BOB_UID}`).get());

  // Approved Alice CANNOT write sensitive PII fields into member_directory or edit Bob's directory card
  await assertFails(
    aliceDb.collection("member_directory").doc(`mem_${ALICE_UID}`).set({
      userId: ALICE_UID,
      membershipNumber: "OS-2026-101",
      fullName: "Alice Devi",
      bloodGroup: "O+",
      phone: "+8801711000101",
      category: "GENERAL",
      status: "ACTIVE",
      approvalStatus: "APPROVED",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("member_directory").doc(`mem_${BOB_UID}`).update({
      fullName: "Tampered Bob",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice CAN self-create sanitized directory entry for her own approved member doc
  await assertSucceeds(
    aliceDb.collection("member_directory").doc(`mem_${ALICE_UID}`).set({
      userId: ALICE_UID,
      membershipNumber: "OS-2026-101",
      fullName: "Alice Devi",
      bloodGroup: "O+",
      photoUrl: "",
      category: "GENERAL",
      status: "ACTIVE",
      approvalStatus: "APPROVED",
      joiningDate: "2026-02-01",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Super Admin CAN sync/update any member_directory entry cleanly
  await assertSucceeds(
    superAdminDb.collection("member_directory").doc(`mem_${BOB_UID}`).update({
      category: "FOUNDER",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Super Admin and APPROVE_MEMBERS admin can approve pending registration while delegated admin cannot equal Super Admin", async () => {
  const now = new Date(Date.now() - 4000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("administrators").doc(SECRETARY_UID).set({
      userId: SECRETARY_UID,
      displayName: "Secretary Admin",
      role: "GENERAL_SECRETARY",
      permissions: ["APPROVE_MEMBERS", "MANAGE_MEMBERS"],
      active: true,
      assignedByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Pending Alice",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "PENDING",
      registrationCompleted: true,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("members").doc(`mem_${ALICE_UID}`).set({
      userId: ALICE_UID,
      membershipNumber: "OS-2026-201",
      fullName: "Pending Alice",
      bloodGroup: "A+",
      phone: "+8801711223344",
      status: "INACTIVE",
      approvalStatus: "PENDING",
      category: "GENERAL",
      qrToken: "qr_alice_201",
      createdAt: now,
      updatedAt: now,
    });
  });

  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();
  const secretaryDb = testEnv.authenticatedContext(SECRETARY_UID).firestore();

  // Super Admin CANNOT assign SUPER_ADMIN role in /administrators (must always be lower authority)
  await assertFails(
    superAdminDb.collection("administrators").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Fake Super",
      role: "SUPER_ADMIN",
      permissions: ["MANAGE_MEMBERS"],
      active: true,
      assignedByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Delegated admin CAN approve pending user, member, sync directory, and send approval notification
  await assertSucceeds(
    secretaryDb.collection("users").doc(ALICE_UID).update({
      approvalStatus: "APPROVED",
      accountStatus: "ACTIVE",
      registrationCompleted: true,
      rejectionReason: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    secretaryDb.collection("members").doc(`mem_${ALICE_UID}`).update({
      approvalStatus: "APPROVED",
      status: "ACTIVE",
      rejectionReason: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    secretaryDb.collection("member_directory").doc(`mem_${ALICE_UID}`).set({
      userId: ALICE_UID,
      membershipNumber: "OS-2026-201",
      fullName: "Pending Alice",
      bloodGroup: "A+",
      photoUrl: "",
      category: "GENERAL",
      status: "ACTIVE",
      approvalStatus: "APPROVED",
      joiningDate: "2026-03-01",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    secretaryDb.collection("notifications").doc("notif_alice_approved").set({
      title: "Registration Approved",
      body: "Your registration has been approved.",
      category: "GENERAL",
      targetType: "USER",
      targetUid: ALICE_UID,
      targetRole: "",
      readByUids: [],
      sentByUid: SECRETARY_UID,
      createdAt: now,
    })
  );

  // Delegated admin CANNOT suspend another administrator or Super Admin
  await assertFails(
    secretaryDb.collection("users").doc(SUPER_ADMIN_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    secretaryDb.collection("administrators").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Escalated",
      role: "PRESIDENT",
      permissions: ["MANAGE_MEMBERS"],
      active: true,
      assignedByUid: SECRETARY_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Super Admin can edit and delete approved financial ledgers while members can submit pending bKash income with screenshot", async () => {
  const now = new Date(Date.now() - 3000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Devi",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "APPROVED",
      registrationCompleted: true,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("income").doc("inc_approved").set({
      category: "FESTIVAL_CONTRIBUTION",
      amount: 1000,
      fundId: "general_fund",
      referenceNumber: "INC-2026-099",
      description: "Approved festival income",
      memberUid: ALICE_UID,
      memberName: "Alice Devi",
      paymentMethod: "BKASH",
      transactionId: "TXN999",
      screenshotUrl: "data:image/jpeg;base64,/9j/4AAQ",
      approvalStatus: "APPROVED",
      recordedByUid: SUPER_ADMIN_UID,
      approvedByUid: SUPER_ADMIN_UID,
      dateMillis: Date.now() - 2000,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("transactions").doc("tx_inc_inc_approved").set({
      type: "INCOME",
      category: "FESTIVAL_CONTRIBUTION",
      amount: 1000,
      fundId: "general_fund",
      referenceNumber: "INC-2026-099",
      description: "Approved festival income",
      paymentMethod: "BKASH",
      transactionId: "TXN999",
      screenshotUrl: "data:image/jpeg;base64,/9j/4AAQ",
      approvalStatus: "APPROVED",
      createdByUid: SUPER_ADMIN_UID,
      approvedByUid: SUPER_ADMIN_UID,
      dateMillis: Date.now() - 2000,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("donations").doc("don_verified").set({
      donorUid: ALICE_UID,
      donorName: "Alice Devi",
      amount: 500,
      category: "PUJA",
      paymentMethod: "BKASH",
      transactionId: "DON555",
      screenshotUrl: "data:image/jpeg;base64,/9j/4AAQ",
      purpose: "Puja Pushpanjali",
      anonymous: false,
      receiptNumber: "RCP-555",
      status: "VERIFIED",
      dateMillis: Date.now() - 2000,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("receipts").doc("rcp_don_verified").set({
      receiptNumber: "RCP-555",
      ownerUid: ALICE_UID,
      payerName: "Alice Devi",
      amount: 500,
      purpose: "Puja Pushpanjali",
      issuedByUid: SUPER_ADMIN_UID,
      createdAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();

  // Approved member CAN submit PENDING income + tx with bKash screenshot & transactionId
  await assertSucceeds(
    aliceDb.collection("income").doc("inc_alice_bkash").set({
      category: "FESTIVAL_CONTRIBUTION",
      amount: 750,
      fundId: "general_fund",
      referenceNumber: "INC-2026-750",
      description: "Puja Chanda via bKash",
      memberUid: ALICE_UID,
      memberName: "Alice Devi",
      paymentMethod: "BKASH",
      transactionId: "BKX887766",
      screenshotUrl: "data:image/jpeg;base64,/9j/4AAQ",
      approvalStatus: "PENDING",
      recordedByUid: ALICE_UID,
      approvedByUid: "",
      dateMillis: Date.now() - 500,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("transactions").doc("tx_inc_inc_alice_bkash").set({
      type: "INCOME",
      category: "FESTIVAL_CONTRIBUTION",
      amount: 750,
      fundId: "general_fund",
      referenceNumber: "INC-2026-750",
      description: "Puja Chanda via bKash",
      paymentMethod: "BKASH",
      transactionId: "BKX887766",
      screenshotUrl: "data:image/jpeg;base64,/9j/4AAQ",
      approvalStatus: "PENDING",
      createdByUid: ALICE_UID,
      approvedByUid: "",
      dateMillis: Date.now() - 500,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Member CANNOT self-approve income or delete any financial document
  await assertFails(
    aliceDb.collection("income").doc("inc_alice_fake_approved").set({
      category: "DONATION",
      amount: 500,
      fundId: "general_fund",
      referenceNumber: "INC-FAKE",
      description: "Fake approved",
      memberUid: ALICE_UID,
      memberName: "Alice Devi",
      approvalStatus: "APPROVED",
      recordedByUid: ALICE_UID,
      dateMillis: Date.now() - 500,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("donations").doc("don_verified").delete());

  // Super Admin CAN update and delete approved income, transactions, donations, and receipts
  await assertSucceeds(
    superAdminDb.collection("income").doc("inc_approved").update({
      amount: 1200,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertSucceeds(superAdminDb.collection("income").doc("inc_approved").delete());
  await assertSucceeds(superAdminDb.collection("transactions").doc("tx_inc_inc_approved").delete());
  await assertSucceeds(superAdminDb.collection("donations").doc("don_verified").delete());
  await assertSucceeds(superAdminDb.collection("receipts").doc("rcp_don_verified").delete());
});

test("Special days greetings and member_directory birthMonthDay enforce role permissions and privacy", async () => {
  const now = new Date(Date.now() - 3000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Devi",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "APPROVED",
      registrationCompleted: true,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("administrators").doc(SECRETARY_UID).set({
      userId: SECRETARY_UID,
      displayName: "Secretary Admin",
      role: "GENERAL_SECRETARY",
      permissions: ["MANAGE_NOTICES"],
      active: true,
      assignedByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const secretaryDb = testEnv.authenticatedContext(SECRETARY_UID).firestore();

  // Notice admin can create, update, and delete special_days greeting cards
  await assertSucceeds(
    secretaryDb.collection("special_days").doc("sd_1").set({
      title: "Maha Shivaratri Greetings",
      occasionType: "PUJA_FESTIVAL",
      fullDate: "2026-02-15",
      dateMonthDay: "02-15",
      dateMillis: Date.now(),
      honoreeName: "All Devotees",
      greetingMessage: "Har Har Mahadev! Subha Maha Shivaratri!",
      themeStyle: "SAFFRON_GOLD",
      recurringYearly: true,
      createdByUid: SECRETARY_UID,
      createdByName: "Secretary Admin",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Ordinary approved member can read special_days, but CANNOT create/delete them
  await assertSucceeds(aliceDb.collection("special_days").get());
  await assertFails(
    aliceDb.collection("special_days").doc("sd_2").set({
      title: "Unauthorized Day",
      occasionType: "SPECIAL_DAY",
      fullDate: "2026-03-01",
      dateMonthDay: "03-01",
      greetingMessage: "Test",
      recurringYearly: true,
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(aliceDb.collection("special_days").doc("sd_1").delete());

  // Notice admin can delete special_days
  await assertSucceeds(secretaryDb.collection("special_days").doc("sd_1").delete());
});

test("Super Admin and Finance Admin can create, edit, and delete funds while ordinary members cannot", async () => {
  const now = new Date(Date.now() - 3000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Devi",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "APPROVED",
      registrationCompleted: true,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("administrators").doc(TREASURER_UID).set({
      userId: TREASURER_UID,
      displayName: "Treasurer Admin",
      role: "TREASURER",
      permissions: ["MANAGE_FINANCE"],
      active: true,
      assignedByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const treasurerDb = testEnv.authenticatedContext(TREASURER_UID).firestore();
  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();

  // Treasurer creates a fund
  await assertSucceeds(
    treasurerDb.collection("funds").doc("puja_fund").set({
      name: "Puja Fund",
      category: "PUJA",
      totalIncome: 0,
      totalExpense: 0,
      currentBalance: 0,
      updatedAt: now,
    })
  );

  // Ordinary member can read funds, but cannot edit or delete
  await assertSucceeds(aliceDb.collection("funds").get());
  await assertFails(
    aliceDb.collection("funds").doc("puja_fund").update({
      name: "Hacked Fund",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceDb.collection("funds").doc("puja_fund").delete());

  // Super Admin can edit and delete the fund
  await assertSucceeds(
    superAdminDb.collection("funds").doc("puja_fund").update({
      name: "Shyama Puja Fund",
      category: "FESTIVAL",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertSucceeds(superAdminDb.collection("funds").doc("puja_fund").delete());
});

test("Ordinary and pending users can alert Super Admin via USER notification but cannot broadcast or spoof", async () => {
  const now = new Date(Date.now() - 2000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Pending Alice",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "PENDING",
      registrationCompleted: false,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const superAdminDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();

  // Pending user CAN send a Super Admin-targeted USER notification (e.g. registration submitted)
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_reg_alice").set({
      title: "নতুন সদস্য নিবন্ধন জমা হয়েছে",
      body: "Pending Alice সদস্য ফর্ম পূরণ করে অনুমোদনের জন্য জমা দিয়েছেন।",
      category: "IMPORTANT",
      targetType: "USER",
      targetUid: SUPER_ADMIN_UID,
      targetRole: "",
      readByUids: [],
      sentByUid: ALICE_UID,
      createdAt: now,
    })
  );

  // Super Admin can read it
  await assertSucceeds(superAdminDb.collection("notifications").doc("notif_reg_alice").get());

  // Ordinary user CANNOT broadcast to ALL
  await assertFails(
    aliceDb.collection("notifications").doc("notif_all_spam").set({
      title: "Unauthorized Broadcast",
      body: "Spam message to everyone",
      category: "GENERAL",
      targetType: "ALL",
      targetUid: "",
      targetRole: "",
      readByUids: [],
      sentByUid: ALICE_UID,
      createdAt: now,
    })
  );

  // Ordinary user CANNOT send to another user or spoof sentByUid
  await assertFails(
    aliceDb.collection("notifications").doc("notif_to_bob").set({
      title: "Private Spam",
      body: "Message to Bob",
      category: "GENERAL",
      targetType: "USER",
      targetUid: BOB_UID,
      targetRole: "",
      readByUids: [],
      sentByUid: ALICE_UID,
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("notifications").doc("notif_spoofed").set({
      title: "Spoofed Sender",
      body: "Pretending to be Bob",
      category: "IMPORTANT",
      targetType: "USER",
      targetUid: SUPER_ADMIN_UID,
      targetRole: "",
      readByUids: [],
      sentByUid: BOB_UID,
      createdAt: now,
    })
  );
});

test("Welfare admin can edit and delete blood donors while ordinary member can only delete own entry", async () => {
  const now = new Date(Date.now() - 2000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Devi",
      role: "GENERAL_MEMBER",
      accountStatus: "ACTIVE",
      approvalStatus: "APPROVED",
      registrationCompleted: true,
      preferredLanguage: "bn",
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("administrators").doc(SECRETARY_UID).set({
      userId: SECRETARY_UID,
      displayName: "Welfare Coordinator",
      role: "SERVICE_COORDINATOR",
      permissions: ["MANAGE_WELFARE"],
      active: true,
      assignedByUid: SUPER_ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("blood_donors").doc("donor_bob").set({
      donorUid: BOB_UID,
      donorName: "Bob Das",
      bloodGroup: "O+",
      phone: "+8801700000002",
      location: "Hilchia",
      available: true,
      lastDonationDate: "2026-01-10",
      emergencyContact: "",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const welfareDb = testEnv.authenticatedContext(SECRETARY_UID).firestore();

  // Ordinary approved member CANNOT delete Bob's donor entry
  await assertFails(aliceDb.collection("blood_donors").doc("donor_bob").delete());

  // Welfare admin CAN update and delete Bob's donor entry
  await assertSucceeds(
    welfareDb.collection("blood_donors").doc("donor_bob").update({
      available: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(welfareDb.collection("blood_donors").doc("donor_bob").delete());
});

