import { onDocumentCreated, onDocumentWritten } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import * as admin from "firebase-admin";

admin.initializeApp();

const db = admin.firestore();

/**
 * Keeps Firebase Auth custom claims aligned with Firestore user approval & role state.
 */
export const syncUserClaims = onDocumentWritten("users/{userId}", async (event) => {
  const after = event.data?.after?.data();
  const uid = event.params.userId;
  if (!after) {
    return;
  }
  const approvalStatus = String(after.approvalStatus || "PENDING");
  const accountStatus = String(after.accountStatus || "ACTIVE");
  const role = String(after.role || "GENERAL_MEMBER");
  const approved = approvalStatus === "APPROVED" && accountStatus === "ACTIVE";

  try {
    await admin.auth().setCustomUserClaims(uid, {
      role,
      approvalStatus,
      accountStatus,
      approved,
    });
  } catch (err) {
    console.error(`Failed to set custom claims for ${uid}`, err);
  }
});

/**
 * Daily Asia/Dhaka scheduler:
 * 1) Sends deterministic installment reminders on the due day and 2 days before.
 * 2) Applies one-time late fine (+৳10 or configured fineAmountPerInstallment) if dueDateMillis passed.
 *    Never applies fine twice (!fineApplied && !fineWaived) or to PAID/APPROVED/WAIVED/PENDING records.
 */
export const scheduledInstallmentRemindersAndFines = onSchedule(
  {
    schedule: "every day 09:00",
    timeZone: "Asia/Dhaka",
  },
  async () => {
    const settingsSnap = await db.doc("app_config/payment_settings").get();
    const configuredFine = Number(settingsSnap.get("fineAmountPerInstallment") ?? 10);
    const fineAmount = configuredFine > 0 ? configuredFine : 10;

    const nowMillis = Date.now();
    const twoDaysMillis = 2 * 24 * 60 * 60 * 1000;

    const dueQuerySnap = await db
      .collection("monthly_dues")
      .where("status", "in", ["DUE", "OVERDUE", "REJECTED"])
      .get();

    for (const docSnap of dueQuerySnap.docs) {
      const data = docSnap.data();
      const dueMillis = Number(data.dueDateMillis || 0);
      const memberUid = String(data.memberUid || "");
      const monthLabel = String(data.monthLabel || data.monthKey || "");
      const fineApplied = Boolean(data.fineApplied);
      const fineWaived = Boolean(data.fineWaived);

      if (dueMillis <= 0) continue;

      if (nowMillis > dueMillis && !fineApplied && !fineWaived) {
        await db.runTransaction(async (tx) => {
          const fresh = await tx.get(docSnap.ref);
          if (!fresh.exists) return;
          const freshData = fresh.data() || {};
          const freshStatus = String(freshData.status || "");
          if (!["DUE", "OVERDUE", "REJECTED"].includes(freshStatus)) return;
          if (Boolean(freshData.fineApplied) || Boolean(freshData.fineWaived)) return;

          tx.update(docSnap.ref, {
            fineAmount,
            fineApplied: true,
            status: freshStatus === "REJECTED" ? "REJECTED" : "OVERDUE",
            updatedAt: admin.firestore.FieldValue.serverTimestamp(),
          });

          if (memberUid) {
            const fineNotifRef = db.collection("notifications").doc(`fine_${docSnap.id}`.slice(0, 120));
            tx.set(
              fineNotifRef,
              {
                title: "Late Installment Fine Added",
                body: `${monthLabel} মাসের কিস্তির নির্ধারিত তারিখ অতিক্রান্ত হওয়ায় ৳${fineAmount} জরিমানা যুক্ত হয়েছে।`,
                category: "IMPORTANT",
                targetType: "USER",
                targetUid: memberUid,
                targetRole: "",
                readByUids: [],
                sentByUid: "SYSTEM_SCHEDULER",
                createdAt: admin.firestore.FieldValue.serverTimestamp(),
              },
              { merge: true }
            );
          }
        });
      } else if (dueMillis >= nowMillis && dueMillis - nowMillis <= twoDaysMillis && memberUid) {
        const remRef = db.collection("notifications").doc(`rem_due_${docSnap.id}`.slice(0, 120));
        await remRef.set(
          {
            title: "Installment Due Reminder",
            body: `${monthLabel} মাসের চাঁদা পরিশোধের শেষ সময় সন্নিকটে। জরিমানা এড়াতে সময়মতো পরিশোধ করুন।`,
            category: "IMPORTANT",
            targetType: "USER",
            targetUid: memberUid,
            targetRole: "",
            readByUids: [],
            sentByUid: "SYSTEM_SCHEDULER",
            createdAt: admin.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      }
    }
  }
);

/**
 * Sends FCM push notification whenever a notification document is created.
 */
export const pushFcmOnNotification = onDocumentCreated("notifications/{notificationId}", async (event) => {
  const data = event.data?.data();
  if (!data) return;

  const title = String(data.title || "Om Shiva");
  const body = String(data.body || "");
  const targetType = String(data.targetType || "USER");
  const targetUid = String(data.targetUid || "");

  if (targetType === "USER" && targetUid) {
    const userSnap = await db.doc(`users/${targetUid}`).get();
    const fcmToken = String(userSnap.get("fcmToken") || "");
    const enabled = userSnap.get("notificationsEnabled") !== false;
    if (fcmToken && enabled) {
      await admin.messaging().send({
        token: fcmToken,
        notification: { title, body },
        data: { notificationId: event.params.notificationId },
      });
    }
  } else if (targetType === "ALL") {
    const usersSnap = await db.collection("users").where("approvalStatus", "==", "APPROVED").get();
    const tokens = usersSnap.docs
      .filter((d) => d.get("notificationsEnabled") !== false)
      .map((d) => String(d.get("fcmToken") || ""))
      .filter((t) => t.length > 10);

    for (let i = 0; i < tokens.length; i += 400) {
      const chunk = tokens.slice(i, i + 400);
      if (chunk.length > 0) {
        await admin.messaging().sendEachForMulticast({
          tokens: chunk,
          notification: { title, body },
          data: { notificationId: event.params.notificationId },
        });
      }
    }
  }
});
