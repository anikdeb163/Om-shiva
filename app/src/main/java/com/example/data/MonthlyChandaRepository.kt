package com.example.data

import com.example.model.MemberProfile
import com.example.model.MonthlyChandaRecord
import com.example.model.PaymentSettingsDoc
import com.example.model.collectedAmount
import com.example.model.effectiveFine
import com.example.model.isPaidStatus
import com.example.model.isPendingVerification
import com.example.model.isUnpaidDue
import com.example.model.totalPayable
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.TimeZone

class MonthlyChandaRepository(
    private val db: FirebaseFirestore,
    private val coreRepo: CoreOrgRepository,
    private val onFinancialsChanged: suspend () -> Unit,
    private val paymentGateway: PaymentGatewayService = ManualBkashPaymentGateway(),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in.")
    }

    fun observePaymentSettings(): Flow<PaymentSettingsDoc?> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return db.collection("app_config").document("payment_settings")
            .snapshots()
            .map { snap -> snap.toObject(PaymentSettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.GET, "app_config/payment_settings")
                throw error
            }
    }

    suspend fun savePaymentSettings(settings: PaymentSettingsDoc): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanDueDay = settings.installmentDueDay.coerceIn(1, 28)
            val cleanFine = settings.fineAmountPerInstallment.coerceAtLeast(0.0)
            db.collection("app_config").document("payment_settings").set(
                mapOf(
                    "configType" to "PAYMENT_SETTINGS",
                    "defaultMonthlyChanda" to settings.defaultMonthlyChanda.coerceAtLeast(1.0),
                    "installmentDueDay" to cleanDueDay,
                    "fineAmountPerInstallment" to cleanFine,
                    "bankName" to "",
                    "bankAccountName" to "",
                    "bankAccountNumber" to "",
                    "bankBranchOrRouting" to "",
                    "bkashNumber" to settings.bkashNumber.trim(),
                    "nagadNumber" to "",
                    "rocketNumber" to "",
                    "paymentInstructions" to settings.paymentInstructions.trim(),
                    "qrPayloadText" to settings.qrPayloadText.trim(),
                    "paymentQrImageUrl" to settings.paymentQrImageUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            coreRepo.logActivity(
                uid,
                "UPDATE_PAYMENT_SETTINGS",
                "app_config",
                "payment_settings",
                "Updated bKash/Bangla QR & Due day ($cleanDueDay, fine=৳$cleanFine)"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_config/payment_settings")
            Result.failure(e)
        }
    }

    fun observeMonthlyChanda(canManageAll: Boolean, uid: String): Flow<List<MonthlyChandaRecord>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val query = if (canManageAll) db.collection("monthly_dues")
        else db.collection("monthly_dues").whereEqualTo("memberUid", uid)
        return query.snapshots()
            .map { snap ->
                snap.toObjects(MonthlyChandaRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending<MonthlyChandaRecord> { it.monthKey }.thenBy { it.memberName })
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "monthly_dues")
                throw error
            }
    }

    private fun computeDueDateMillis(monthKey: String, dueDay: Int): Long {
        val parts = monthKey.trim().split("-")
        val nowCal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka"))
        val year = parts.getOrNull(0)?.toIntOrNull() ?: nowCal.get(Calendar.YEAR)
        val monthZeroBased = ((parts.getOrNull(1)?.toIntOrNull() ?: (nowCal.get(Calendar.MONTH) + 1)) - 1).coerceIn(0, 11)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Dhaka")).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, dueDay.coerceIn(1, maxDay))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    suspend fun generateMonthlyChandaBatch(
        monthKey: String,
        monthLabel: String,
        defaultAmount: Double,
        dueDay: Int,
        members: List<MemberProfile>,
        selectedMemberIds: Set<String>? = null
    ): Result<Int> {
        return try {
            val uid = requireUserId()
            require(defaultAmount > 0) { "Monthly chanda amount must be greater than zero" }
            val cleanMonth = monthKey.trim().replace(Regex("[^a-zA-Z0-9_-]"), "-")
            val dueMillis = computeDueDateMillis(cleanMonth, dueDay.coerceIn(1, 28))
            val existingSnaps = db.collection("monthly_dues").whereEqualTo("monthKey", cleanMonth).get().await()
            val existingMemberIds = existingSnaps.documents.mapNotNull { it.getString("memberId") }.toSet()
            val eligible = members.filter { m ->
                m.approvalStatus == "APPROVED" &&
                    m.status != "SUSPENDED" &&
                    m.id !in existingMemberIds &&
                    (selectedMemberIds == null || m.id in selectedMemberIds)
            }
            var createdCount = 0
            for (chunk in eligible.chunked(200)) {
                val batch = db.batch()
                for (m in chunk) {
                    val docId = "chanda_${m.id}_$cleanMonth".take(120)
                    val docRef = db.collection("monthly_dues").document(docId)
                    batch.set(
                        docRef,
                        mapOf(
                            "memberId" to m.id,
                            "memberUid" to m.userId,
                            "memberNumber" to m.membershipNumber,
                            "memberName" to m.fullName,
                            "memberPhone" to m.phone,
                            "monthKey" to cleanMonth,
                            "monthLabel" to monthLabel.trim(),
                            "amount" to defaultAmount,
                            "paidAmount" to 0.0,
                            "fineAmount" to 0.0,
                            "fineApplied" to false,
                            "fineWaived" to false,
                            "fineWaiveReason" to "",
                            "fineWaivedByUid" to "",
                            "dueDateMillis" to dueMillis,
                            "status" to "DUE",
                            "paymentMethod" to "",
                            "transactionId" to "",
                            "screenshotUrl" to "",
                            "rejectionReason" to "",
                            "receiptNumber" to "",
                            "notes" to "",
                            "paidAtMillis" to 0L,
                            "verifiedByUid" to "",
                            "recordedByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (m.userId.isNotBlank()) {
                        val notifRef = db.collection("notifications").document("inst_${docId}".take(120))
                        batch.set(
                            notifRef,
                            mapOf(
                                "title" to "New Monthly Installment",
                                "body" to "${monthLabel.trim()} মাসের চাঁদা ৳${defaultAmount.toInt()} নির্ধারিত হয়েছে। শেষ তারিখ: ${cleanMonth}-${dueDay.toString().padStart(2, '0')}।",
                                "category" to "GENERAL",
                                "targetType" to "USER",
                                "targetUid" to m.userId,
                                "targetRole" to "",
                                "readByUids" to emptyList<String>(),
                                "sentByUid" to uid,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    createdCount++
                }
                batch.commit().await()
            }
            onFinancialsChanged()
            coreRepo.logActivity(uid, "GENERATE_MONTHLY_CHANDA", "monthly_dues", cleanMonth, "Generated $createdCount dues for $monthLabel")
            Result.success(createdCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "monthly_dues")
            Result.failure(e)
        }
    }

    suspend fun saveMonthlyChanda(
        record: MonthlyChandaRecord,
        isAdminAction: Boolean,
        settings: PaymentSettingsDoc?
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(record.amount > 0) { "Amount must be greater than zero" }

            val req = PaymentSubmissionRequest(
                record = record,
                paymentMethod = record.paymentMethod,
                transactionId = record.transactionId,
                paidAmount = record.paidAmount,
                screenshotDataUri = record.screenshotUrl,
                notes = record.notes,
                isAdminEntry = isAdminAction
            )
            val prep = paymentGateway.validateAndPrepare(req, settings).getOrThrow()

            val cleanMonth = record.monthKey.trim().replace(Regex("[^a-zA-Z0-9_-]"), "-")
            val targetId = record.id.ifBlank {
                if (record.memberId.isNotBlank()) "chanda_${record.memberId}_$cleanMonth".take(120)
                else db.collection("monthly_dues").document().id
            }
            val docRef = db.collection("monthly_dues").document(targetId)

            val desiredStatus = when {
                !isAdminAction -> "PENDING"
                record.status == "PAID" || record.status == "APPROVED" -> "APPROVED"
                else -> record.status
            }
            val receiptNo = if (desiredStatus == "APPROVED") {
                record.receiptNumber.ifBlank { "CHD-${System.currentTimeMillis().toString().takeLast(7)}" }
            } else {
                record.receiptNumber
            }
            val effectivePaid = when {
                desiredStatus == "APPROVED" -> prep.effectivePaidAmount
                desiredStatus == "PENDING" -> prep.effectivePaidAmount
                else -> 0.0
            }
            val effectivePaidMillis = if (desiredStatus == "APPROVED" || desiredStatus == "PENDING") {
                record.paidAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            } else 0L

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists() && !isAdminAction) {
                    val currentStatus = snap.getString("status").orEmpty()
                    if (currentStatus == "PAID" || currentStatus == "APPROVED") {
                        throw IllegalStateException("এই মাসের চাঁদা ইতিমধ্যেই অনুমোদিত ও পরিশোধিত রয়েছে।")
                    }
                    if (currentStatus == "PENDING" || currentStatus == "PENDING_VERIFICATION") {
                        throw IllegalStateException("এই কিস্তির পেমেন্ট ইতিমধ্যেই যাচাইয়ের অপেক্ষায় আছে।")
                    }
                }

                val txKey = prep.uniqueTxClaimKey
                if (txKey != null) {
                    val txRef = db.collection("used_transactions").document(txKey)
                    val txSnap = tx.get(txRef)
                    if (txSnap.exists() && txSnap.getString("dueId") != targetId) {
                        throw IllegalStateException("এই Transaction ID আগে ব্যবহার করা হয়েছে! অনুগ্রহ করে নতুন ও সঠিক ট্রানজেকশন আইডি দিন।")
                    }
                    tx.set(
                        txRef,
                        mapOf(
                            "transactionId" to prep.normalizedTxId,
                            "dueId" to targetId,
                            "ownerUid" to record.memberUid.ifBlank { uid },
                            "amount" to effectivePaid,
                            "status" to if (desiredStatus == "APPROVED") "VERIFIED" else "PENDING",
                            "createdAt" to (txSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp())
                        )
                    )
                }

                if (!snap.exists()) {
                    tx.set(
                        docRef,
                        mapOf(
                            "memberId" to record.memberId.ifBlank { uid },
                            "memberUid" to record.memberUid.ifBlank { uid },
                            "memberNumber" to record.memberNumber,
                            "memberName" to record.memberName.trim(),
                            "memberPhone" to record.memberPhone.trim(),
                            "monthKey" to cleanMonth,
                            "monthLabel" to record.monthLabel.trim().ifBlank { cleanMonth },
                            "amount" to record.amount,
                            "paidAmount" to effectivePaid,
                            "fineAmount" to record.fineAmount.coerceAtLeast(0.0),
                            "fineApplied" to record.fineApplied,
                            "fineWaived" to record.fineWaived,
                            "fineWaiveReason" to record.fineWaiveReason.trim(),
                            "fineWaivedByUid" to record.fineWaivedByUid,
                            "dueDateMillis" to record.dueDateMillis,
                            "status" to desiredStatus,
                            "paymentMethod" to prep.normalizedMethod,
                            "transactionId" to prep.normalizedTxId,
                            "screenshotUrl" to record.screenshotUrl,
                            "rejectionReason" to "",
                            "receiptNumber" to if (isAdminAction) receiptNo else "",
                            "notes" to record.notes.trim(),
                            "paidAtMillis" to effectivePaidMillis,
                            "verifiedByUid" to if (desiredStatus == "APPROVED") uid else "",
                            "recordedByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val updates = mutableMapOf<String, Any>(
                        "paidAmount" to effectivePaid,
                        "status" to desiredStatus,
                        "paymentMethod" to prep.normalizedMethod,
                        "transactionId" to prep.normalizedTxId,
                        "screenshotUrl" to record.screenshotUrl.ifBlank { snap.getString("screenshotUrl").orEmpty() },
                        "rejectionReason" to "",
                        "notes" to record.notes.trim(),
                        "paidAtMillis" to effectivePaidMillis,
                        "recordedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!isAdminAction) {
                        val existingFineApplied = snap.getBoolean("fineApplied") ?: false
                        val existingFineWaived = snap.getBoolean("fineWaived") ?: false
                        if (!existingFineApplied && !existingFineWaived && record.fineApplied && record.fineAmount > 0.0) {
                            updates["fineAmount"] = record.fineAmount
                            updates["fineApplied"] = true
                        }
                    } else {
                        updates["amount"] = record.amount
                        updates["fineAmount"] = record.fineAmount.coerceAtLeast(0.0)
                        updates["fineApplied"] = record.fineApplied
                        updates["fineWaived"] = record.fineWaived
                        updates["fineWaiveReason"] = record.fineWaiveReason.trim()
                        updates["fineWaivedByUid"] = record.fineWaivedByUid
                        updates["dueDateMillis"] = record.dueDateMillis
                        updates["receiptNumber"] = receiptNo
                        updates["verifiedByUid"] = if (desiredStatus == "APPROVED") uid else ""
                    }
                    tx.update(docRef, updates)
                }
            }.await()

            if (isAdminAction) {
                onFinancialsChanged()
            } else {
                coreRepo.notifySuperAdmin(
                    actorUid = uid,
                    title = "নতুন মাসিক চাঁদা যাচাই বাকি",
                    body = "${record.memberName.trim().ifBlank { "একজন সদস্য" }} ${record.monthLabel.ifBlank { cleanMonth }} মাসের চাঁদা ৳${effectivePaid.toInt()} (${prep.normalizedMethod}) পরিশোধের আবেদন করেছেন।",
                    category = "IMPORTANT"
                )
            }
            coreRepo.logActivity(uid, "SAVE_MONTHLY_CHANDA", "monthly_dues", targetId, "${record.memberName} • ${record.monthLabel} ($desiredStatus)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "monthly_dues")
            Result.failure(e)
        }
    }

    suspend fun verifyMonthlyChanda(
        record: MonthlyChandaRecord,
        approve: Boolean,
        rejectionReason: String = ""
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanReason = rejectionReason.trim()
            if (!approve) {
                require(cleanReason.length >= 3) { "পেমেন্ট বাতিলের স্পষ্ট কারণ লিখুন (কমপক্ষে ৩ অক্ষর)।" }
            }
            val receiptNo = if (approve) {
                record.receiptNumber.ifBlank { "CHD-${System.currentTimeMillis().toString().takeLast(7)}" }
            } else ""
            val updates = mapOf(
                "status" to if (approve) "APPROVED" else "REJECTED",
                "paidAmount" to if (approve) (record.paidAmount.takeIf { it > 0 } ?: record.totalPayable()) else 0.0,
                "receiptNumber" to receiptNo,
                "rejectionReason" to if (approve) "" else cleanReason,
                "verifiedByUid" to if (approve) uid else "",
                "paidAtMillis" to if (approve) (record.paidAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()) else 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("monthly_dues").document(record.id).update(updates).await()

            val txKey = record.transactionId.trim().uppercase().replace(Regex("[^A-Z0-9_-]"), "").take(100)
            if (txKey.length >= 4) {
                val txRef = db.collection("used_transactions").document(txKey)
                val txSnap = txRef.get().await()
                if (txSnap.exists() && txSnap.getString("dueId") == record.id) {
                    if (approve) {
                        txRef.update("status", "VERIFIED").await()
                    } else {
                        txRef.delete().await()
                    }
                }
            }

            if (record.memberUid.isNotBlank()) {
                val title = if (approve) "Payment Approved" else "Payment Rejected"
                val body = if (approve) {
                    "${record.monthLabel.ifBlank { record.monthKey }} মাসের চাঁদা (৳${record.collectedAmount().toInt()}) অনুমোদিত হয়েছে। রসিদ নম্বর: $receiptNo।"
                } else {
                    "${record.monthLabel.ifBlank { record.monthKey }} মাসের পেমেন্টটি অনুমোদিত হয়নি। কারণ: $cleanReason। অনুগ্রহ করে সঠিক তথ্য দিয়ে পুনরায় জমা দিন।"
                }
                db.collection("notifications").document().set(
                    mapOf(
                        "title" to title,
                        "body" to body,
                        "category" to if (approve) "GENERAL" else "IMPORTANT",
                        "targetType" to "USER",
                        "targetUid" to record.memberUid,
                        "targetRole" to "",
                        "readByUids" to emptyList<String>(),
                        "sentByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            onFinancialsChanged()
            coreRepo.logActivity(
                uid,
                if (approve) "VERIFY_CHANDA" else "REJECT_CHANDA",
                "monthly_dues",
                record.id,
                "${record.memberName} (${record.monthLabel}) reason=$cleanReason"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "monthly_dues/${record.id}")
            Result.failure(e)
        }
    }

    suspend fun waiveMonthlyChandaFine(record: MonthlyChandaRecord, reason: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim()
            require(cleanReason.length >= 3) { "জরিমানা মওকুফের কারণ লিখুন (কমপক্ষে ৩ অক্ষর)।" }
            val nextStatus = if (record.status == "OVERDUE") "DUE" else record.status
            db.collection("monthly_dues").document(record.id).update(
                mapOf(
                    "fineAmount" to 0.0,
                    "fineWaived" to true,
                    "fineWaiveReason" to cleanReason,
                    "fineWaivedByUid" to uid,
                    "status" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (record.memberUid.isNotBlank()) {
                db.collection("notifications").document().set(
                    mapOf(
                        "title" to "Fine Waived",
                        "body" to "${record.monthLabel.ifBlank { record.monthKey }} মাসের বিলম্ব জরিমানা মওকুফ করা হয়েছে। কারণ: $cleanReason।",
                        "category" to "GENERAL",
                        "targetType" to "USER",
                        "targetUid" to record.memberUid,
                        "targetRole" to "",
                        "readByUids" to emptyList<String>(),
                        "sentByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            onFinancialsChanged()
            coreRepo.logActivity(uid, "WAIVE_CHANDA_FINE", "monthly_dues", record.id, "${record.memberName}: $cleanReason")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "monthly_dues/${record.id}")
            Result.failure(e)
        }
    }

    /**
     * Idempotent overdue +৳10 fine application and due-date reminder reconciliation.
     * Ensures:
     *  - Paid / Approved / Pending / Waived installments are NEVER fined.
     *  - Fine is applied ONCE per installment (!fineApplied && !fineWaived).
     *  - Reminder/overdue/fine notifications use deterministic document IDs to prevent duplicate spam.
     */
    suspend fun reconcileOverdueFinesAndReminders(
        records: List<MonthlyChandaRecord>,
        settings: PaymentSettingsDoc?,
        isAdmin: Boolean
    ): Result<Int> {
        if (!isAdmin) return Result.success(0)
        return try {
            val uid = requireUserId()
            val now = System.currentTimeMillis()
            val threeDaysMs = 3L * 24L * 60L * 60L * 1000L
            val configuredFine = (settings?.fineAmountPerInstallment ?: 10.0).coerceAtLeast(0.0)
            var updatedCount = 0

            val candidates = records.filter { it.dueDateMillis > 0L && it.isUnpaidDue() }
            for (rec in candidates) {
                val msUntilDue = rec.dueDateMillis - now
                if (msUntilDue in 1L..threeDaysMs && rec.memberUid.isNotBlank()) {
                    val remId = "rem_due_${rec.id}".take(120)
                    val remRef = db.collection("notifications").document(remId)
                    if (!remRef.get().await().exists()) {
                        remRef.set(
                            mapOf(
                                "title" to "Installment Due Reminder",
                                "body" to "${rec.monthLabel.ifBlank { rec.monthKey }} মাসের চাঁদা ৳${rec.totalPayable().toInt()} পরিশোধের শেষ সময় আসন্ন। সময়মতো পরিশোধ করুন।",
                                "category" to "IMPORTANT",
                                "targetType" to "USER",
                                "targetUid" to rec.memberUid,
                                "targetRole" to "",
                                "readByUids" to emptyList<String>(),
                                "sentByUid" to uid,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } else if (now > rec.dueDateMillis && !rec.fineApplied && !rec.fineWaived && configuredFine > 0.0) {
                    val dueRef = db.collection("monthly_dues").document(rec.id)
                    val didApply = db.runTransaction { tx ->
                        val snap = tx.get(dueRef)
                        if (!snap.exists()) return@runTransaction false
                        val curStatus = snap.getString("status").orEmpty()
                        val alreadyApplied = snap.getBoolean("fineApplied") ?: false
                        val waived = snap.getBoolean("fineWaived") ?: false
                        if (alreadyApplied || waived || curStatus in setOf("PAID", "APPROVED", "WAIVED", "PENDING", "PENDING_VERIFICATION")) {
                            return@runTransaction false
                        }
                        tx.update(
                            dueRef,
                            mapOf(
                                "fineAmount" to configuredFine,
                                "fineApplied" to true,
                                "status" to if (curStatus == "REJECTED") "REJECTED" else "OVERDUE",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        true
                    }.await()
                    if (didApply) {
                        updatedCount++
                        if (rec.memberUid.isNotBlank()) {
                            val fineNotifId = "fine_${rec.id}".take(120)
                            val fineNotifRef = db.collection("notifications").document(fineNotifId)
                            if (!fineNotifRef.get().await().exists()) {
                                fineNotifRef.set(
                                    mapOf(
                                        "title" to "Overdue Fine Applied",
                                        "body" to "${rec.monthLabel.ifBlank { rec.monthKey }} মাসের চাঁদা নির্ধারিত তারিখের মধ্যে পরিশোধ না করায় +৳${configuredFine.toInt()} বিলম্ব জরিমানা যুক্ত হয়েছে।",
                                        "category" to "EMERGENCY",
                                        "targetType" to "USER",
                                        "targetUid" to rec.memberUid,
                                        "targetRole" to "",
                                        "readByUids" to emptyList<String>(),
                                        "sentByUid" to uid,
                                        "createdAt" to FieldValue.serverTimestamp()
                                    )
                                ).await()
                            }
                        }
                    }
                }
            }
            if (updatedCount > 0) {
                onFinancialsChanged()
                coreRepo.logActivity(uid, "APPLY_OVERDUE_FINES", "monthly_dues", "reconcile", "Applied ৳$configuredFine fine to $updatedCount overdue records")
            }
            Result.success(updatedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "monthly_dues/reconcile")
            Result.failure(e)
        }
    }

    suspend fun deleteMonthlyChanda(dueId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("monthly_dues").document(dueId).delete().await()
            onFinancialsChanged()
            coreRepo.logActivity(uid, "DELETE_MONTHLY_CHANDA", "monthly_dues", dueId, "Removed chanda record")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "monthly_dues/$dueId")
            Result.failure(e)
        }
    }

    fun isRecordCollectionCounted(rec: MonthlyChandaRecord): Boolean = rec.isPaidStatus()
    fun isRecordPending(rec: MonthlyChandaRecord): Boolean = rec.isPendingVerification()
    fun recordFine(rec: MonthlyChandaRecord): Double = rec.effectiveFine()
}
