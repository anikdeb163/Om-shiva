package com.example.data

import com.example.model.AreaCampaign
import com.example.model.AreaCollectionEntry
import com.example.model.DonationRecord
import com.example.model.EventBudget
import com.example.model.FinanceExpense
import com.example.model.FinanceIncome
import com.example.model.FundAccount
import com.example.model.LedgerTransaction
import com.example.model.Meeting
import com.example.model.MeetingMinute
import com.example.model.MemberProfile
import com.example.model.MonthlyChandaRecord
import com.example.model.Notice
import com.example.model.NotificationItem
import com.example.model.PaymentSettingsDoc
import com.example.model.ReligiousEvent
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FinanceAndEventsRepository(
    private val db: FirebaseFirestore,
    private val coreRepo: CoreOrgRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")
    }

    fun observeFunds(): Flow<List<FundAccount>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("funds")
            .snapshots()
            .map { snap -> snap.toObjects(FundAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "funds")
                throw error
            }
    }

    fun observeIncome(canManageFinance: Boolean, uid: String): Flow<List<FinanceIncome>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val query = if (canManageFinance) db.collection("income")
        else db.collection("income").whereEqualTo("memberUid", uid)
        return query.snapshots()
            .map { snap -> snap.toObjects(FinanceIncome::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "income")
                throw error
            }
    }

    fun observeExpenses(canManageFinance: Boolean): Flow<List<FinanceExpense>> {
        val uid = auth.currentUser?.uid ?: ""
        if (!canManageFinance || uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("expenses")
            .snapshots()
            .map { snap -> snap.toObjects(FinanceExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "expenses")
                throw error
            }
    }

    fun observeDonations(canManageDonations: Boolean, uid: String): Flow<List<DonationRecord>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val query = if (canManageDonations) db.collection("donations")
        else db.collection("donations").whereEqualTo("donorUid", uid)
        return query.snapshots()
            .map { snap -> snap.toObjects(DonationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "donations")
                throw error
            }
    }

    fun observeTransactions(canManageFinance: Boolean, uid: String): Flow<List<LedgerTransaction>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val query = if (canManageFinance) db.collection("transactions")
        else db.collection("transactions").whereEqualTo("createdByUid", uid)
        return query.snapshots()
            .map { snap -> snap.toObjects(LedgerTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "transactions")
                throw error
            }
    }

    suspend fun createFund(name: String, category: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val fundId = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "fund_${System.currentTimeMillis()}" }
            db.collection("funds").document(fundId).set(
                mapOf(
                    "name" to name.trim(),
                    "category" to category.trim(),
                    "totalIncome" to 0.0,
                    "totalExpense" to 0.0,
                    "currentBalance" to 0.0,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "CREATE_FUND", "funds", fundId, name)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "funds")
            Result.failure(e)
        }
    }

    suspend fun recordIncome(
        category: String,
        amount: Double,
        fundId: String,
        description: String,
        memberUid: String,
        memberName: String,
        receiptUrl: String,
        autoApprove: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amount > 0) { "Amount must be greater than zero" }
            val refNo = "INC-${System.currentTimeMillis().toString().takeLast(7)}"
            val status = if (autoApprove) "APPROVED" else "PENDING"
            val nowMillis = System.currentTimeMillis()
            val docRef = db.collection("income").document()
            docRef.set(
                mapOf(
                    "category" to category,
                    "amount" to amount,
                    "fundId" to fundId,
                    "referenceNumber" to refNo,
                    "description" to description.trim(),
                    "memberUid" to memberUid,
                    "memberName" to memberName.trim(),
                    "receiptUrl" to receiptUrl,
                    "approvalStatus" to status,
                    "recordedByUid" to uid,
                    "approvedByUid" to if (autoApprove) uid else "",
                    "dateMillis" to nowMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("transactions").document("tx_inc_${docRef.id}").set(
                mapOf(
                    "type" to "INCOME",
                    "category" to category,
                    "amount" to amount,
                    "fundId" to fundId,
                    "referenceNumber" to refNo,
                    "description" to description.trim(),
                    "receiptUrl" to receiptUrl,
                    "approvalStatus" to status,
                    "createdByUid" to uid,
                    "approvedByUid" to if (autoApprove) uid else "",
                    "dateMillis" to nowMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "RECORD_INCOME", "income", docRef.id, "₹$amount ($category)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "income")
            Result.failure(e)
        }
    }

    suspend fun recordExpense(
        category: String,
        amount: Double,
        fundId: String,
        description: String,
        eventId: String,
        receiptUrl: String,
        autoApprove: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amount > 0) { "Amount must be greater than zero" }
            val refNo = "EXP-${System.currentTimeMillis().toString().takeLast(7)}"
            val status = if (autoApprove) "APPROVED" else "PENDING"
            val nowMillis = System.currentTimeMillis()
            val docRef = db.collection("expenses").document()
            docRef.set(
                mapOf(
                    "category" to category,
                    "amount" to amount,
                    "fundId" to fundId,
                    "referenceNumber" to refNo,
                    "description" to description.trim(),
                    "eventId" to eventId,
                    "receiptUrl" to receiptUrl,
                    "approvalStatus" to status,
                    "recordedByUid" to uid,
                    "approvedByUid" to if (autoApprove) uid else "",
                    "dateMillis" to nowMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("transactions").document("tx_exp_${docRef.id}").set(
                mapOf(
                    "type" to "EXPENSE",
                    "category" to category,
                    "amount" to amount,
                    "fundId" to fundId,
                    "referenceNumber" to refNo,
                    "description" to description.trim(),
                    "receiptUrl" to receiptUrl,
                    "approvalStatus" to status,
                    "createdByUid" to uid,
                    "approvedByUid" to if (autoApprove) uid else "",
                    "dateMillis" to nowMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "RECORD_EXPENSE", "expenses", docRef.id, "₹$amount ($category)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "expenses")
            Result.failure(e)
        }
    }

    suspend fun approveTransactionItem(collection: String, docId: String, txDocId: String, approve: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val newStatus = if (approve) "APPROVED" else "REJECTED"
            db.collection(collection).document(docId).update(
                mapOf(
                    "approvalStatus" to newStatus,
                    "approvedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("transactions").document(txDocId).update(
                mapOf(
                    "approvalStatus" to newStatus,
                    "approvedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "APPROVE_TX", collection, docId, "status=$newStatus")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$collection/$docId")
            Result.failure(e)
        }
    }

    suspend fun recordDonation(
        donorName: String,
        amount: Double,
        category: String,
        paymentMethod: String,
        transactionId: String,
        purpose: String,
        anonymous: Boolean,
        canVerifyImmediately: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amount > 0) { "Donation amount must be positive" }
            val receiptNo = "RCP-${System.currentTimeMillis().toString().takeLast(7)}"
            val status = if (canVerifyImmediately) "VERIFIED" else "PENDING"
            val nowMillis = System.currentTimeMillis()
            val docRef = db.collection("donations").document()
            docRef.set(
                mapOf(
                    "donorUid" to uid,
                    "donorName" to donorName.trim(),
                    "amount" to amount,
                    "category" to category,
                    "paymentMethod" to paymentMethod,
                    "transactionId" to transactionId.trim().ifBlank { receiptNo },
                    "purpose" to purpose.trim(),
                    "anonymous" to anonymous,
                    "receiptNumber" to receiptNo,
                    "status" to status,
                    "dateMillis" to nowMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (canVerifyImmediately) {
                db.collection("receipts").document("rcp_${docRef.id}").set(
                    mapOf(
                        "receiptNumber" to receiptNo,
                        "ownerUid" to uid,
                        "payerName" to if (anonymous) "Anonymous" else donorName.trim(),
                        "amount" to amount,
                        "purpose" to purpose.trim(),
                        "issuedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                recalculateVerifiedFinancials()
            }
            coreRepo.logActivity(uid, "RECORD_DONATION", "donations", docRef.id, "₹$amount ($status)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "donations")
            Result.failure(e)
        }
    }

    suspend fun verifyDonation(donation: DonationRecord, verify: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val newStatus = if (verify) "VERIFIED" else "REJECTED"
            db.collection("donations").document(donation.id).update(
                mapOf(
                    "status" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (verify) {
                db.collection("receipts").document("rcp_${donation.id}").set(
                    mapOf(
                        "receiptNumber" to donation.receiptNumber,
                        "ownerUid" to donation.donorUid,
                        "payerName" to if (donation.anonymous) "Anonymous" else donation.donorName,
                        "amount" to donation.amount,
                        "purpose" to donation.purpose,
                        "issuedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "VERIFY_DONATION", "donations", donation.id, "status=$newStatus")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "donations/${donation.id}")
            Result.failure(e)
        }
    }

    suspend fun recalculateVerifiedFinancials() {
        try {
            val incomes = db.collection("income").get().await()
                .toObjects(FinanceIncome::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.approvalStatus == "APPROVED" }
            val expenses = db.collection("expenses").get().await()
                .toObjects(FinanceExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.approvalStatus == "APPROVED" }
            val donations = db.collection("donations").get().await()
                .toObjects(DonationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.status == "VERIFIED" }
            val chandas = runCatching {
                db.collection("monthly_dues").get().await()
                    .toObjects(MonthlyChandaRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrDefault(emptyList())
            val areaEntries = runCatching {
                db.collection("area_collections").get().await()
                    .toObjects(AreaCollectionEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrDefault(emptyList())

            val totalIncome = incomes.sumOf { it.amount }
            val totalExpenses = expenses.sumOf { it.amount }
            val totalDonations = donations.sumOf { it.amount }
            val totalMonthlyChanda = chandas.filter { it.status == "PAID" }.sumOf { it.paidAmount.takeIf { p -> p > 0 } ?: it.amount }
            val totalMonthlyDue = chandas.filter { it.status == "DUE" || it.status == "PENDING_VERIFICATION" }.sumOf { it.amount }
            val totalAreaCollection = areaEntries.sumOf { it.amount }
            val availableFunds = (totalIncome + totalDonations + totalMonthlyChanda + totalAreaCollection) - totalExpenses

            // Reconcile per-fund balances
            val fundIds = (incomes.map { it.fundId } + expenses.map { it.fundId } + listOf("general_fund")).distinct()
            for (fId in fundIds) {
                if (fId.isBlank()) continue
                val fInc = incomes.filter { it.fundId == fId }.sumOf { it.amount } +
                    if (fId == "general_fund") (totalDonations + totalMonthlyChanda + totalAreaCollection) else 0.0
                val fExp = expenses.filter { it.fundId == fId }.sumOf { it.amount }
                db.collection("funds").document(fId).set(
                    mapOf(
                        "name" to if (fId == "general_fund") "General Fund" else fId.replace('_', ' '),
                        "category" to if (fId == "general_fund") "GENERAL" else "DEDICATED",
                        "totalIncome" to fInc,
                        "totalExpense" to fExp,
                        "currentBalance" to (fInc - fExp),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }

            db.collection("app_config").document("dashboard_stats").set(
                mapOf(
                    "configType" to "DASHBOARD_STATS",
                    "totalDonations" to totalDonations,
                    "totalIncome" to totalIncome,
                    "totalExpenses" to totalExpenses,
                    "totalMonthlyChanda" to totalMonthlyChanda,
                    "totalMonthlyDue" to totalMonthlyDue,
                    "totalAreaCollection" to totalAreaCollection,
                    "availableFunds" to availableFunds,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "funds/reconcile")
        }
    }

    fun observeEvents(): Flow<List<ReligiousEvent>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("events")
            .snapshots()
            .map { snap -> snap.toObjects(ReligiousEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "events")
                throw error
            }
    }

    suspend fun saveEvent(event: ReligiousEvent): Result<Unit> {
        return try {
            val uid = requireUserId()
            val isNew = event.id.isBlank()
            val docRef = if (isNew) db.collection("events").document() else db.collection("events").document(event.id)
            val payload = mutableMapOf<String, Any>(
                "title" to event.title.trim(),
                "pujaType" to event.pujaType,
                "eventDateMillis" to event.eventDateMillis,
                "location" to event.location.trim(),
                "description" to event.description.trim(),
                "organizer" to event.organizer.trim(),
                "budget" to event.budget,
                "totalIncome" to event.totalIncome,
                "totalExpense" to event.totalExpense,
                "photoUrl" to event.photoUrl,
                "announcement" to event.announcement.trim(),
                "participantCount" to event.participantCount,
                "createdByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            coreRepo.logActivity(uid, if (isNew) "CREATE_EVENT" else "UPDATE_EVENT", "events", docRef.id, event.title)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "events")
            Result.failure(e)
        }
    }

    suspend fun deleteEvent(eventId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("events").document(eventId).delete().await()
            coreRepo.logActivity(uid, "DELETE_EVENT", "events", eventId, "Deleted event")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "events/$eventId")
            Result.failure(e)
        }
    }

    fun observeMeetings(): Flow<List<Meeting>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("meetings")
            .snapshots()
            .map { snap -> snap.toObjects(Meeting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "meetings")
                throw error
            }
    }

    suspend fun saveMeeting(meeting: Meeting): Result<Unit> {
        return try {
            val uid = requireUserId()
            val isNew = meeting.id.isBlank()
            val docRef = if (isNew) db.collection("meetings").document() else db.collection("meetings").document(meeting.id)
            val payload = mutableMapOf<String, Any>(
                "title" to meeting.title.trim(),
                "dateTimeMillis" to meeting.dateTimeMillis,
                "location" to meeting.location.trim(),
                "agenda" to meeting.agenda.trim(),
                "status" to meeting.status,
                "organizerUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            coreRepo.logActivity(uid, if (isNew) "SCHEDULE_MEETING" else "UPDATE_MEETING", "meetings", docRef.id, meeting.title)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "meetings")
            Result.failure(e)
        }
    }

    fun observeMeetingMinutes(meetingId: String): Flow<MeetingMinute?> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank() || meetingId.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return db.collection("meeting_minutes").document(meetingId)
            .snapshots()
            .map { snap -> snap.toObject(MeetingMinute::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.GET, "meeting_minutes/$meetingId")
                throw error
            }
    }

    suspend fun saveMeetingMinutes(minute: MeetingMinute): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("meeting_minutes").document(minute.meetingId)
            val snap = docRef.get().await()
            val payload = mutableMapOf<String, Any>(
                "meetingId" to minute.meetingId,
                "attendees" to minute.attendees,
                "minutesText" to minute.minutesText.trim(),
                "decisions" to minute.decisions.trim(),
                "responsibilities" to minute.responsibilities.trim(),
                "recordedByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!snap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            docRef.set(payload, SetOptions.merge()).await()
            coreRepo.logActivity(uid, "SAVE_MEETING_MINUTES", "meeting_minutes", minute.meetingId, "Recorded meeting minutes")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "meeting_minutes/${minute.meetingId}")
            Result.failure(e)
        }
    }

    fun observeNotices(): Flow<List<Notice>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("notices")
            .snapshots()
            .map { snap -> snap.toObjects(Notice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "notices")
                throw error
            }
    }

    suspend fun publishNotice(notice: Notice): Result<Unit> {
        return try {
            val uid = requireUserId()
            val actorName = auth.currentUser?.displayName ?: "Admin"
            val docRef = db.collection("notices").document()
            docRef.set(
                mapOf(
                    "title" to notice.title.trim(),
                    "body" to notice.body.trim(),
                    "category" to notice.category,
                    "important" to notice.important,
                    "attachmentUrl" to notice.attachmentUrl,
                    "expiryDateMillis" to notice.expiryDateMillis,
                    "publishedByUid" to uid,
                    "publishedByName" to actorName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            // Also create a broadcast notification entry
            db.collection("notifications").document().set(
                mapOf(
                    "title" to notice.title.trim(),
                    "body" to notice.body.trim().take(400),
                    "category" to notice.category,
                    "targetType" to "ALL",
                    "targetUid" to "",
                    "targetRole" to "",
                    "readByUids" to emptyList<String>(),
                    "sentByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "PUBLISH_NOTICE", "notices", docRef.id, notice.title)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notices")
            Result.failure(e)
        }
    }

    fun observeNotifications(canManageAll: Boolean, uid: String): Flow<List<NotificationItem>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        if (canManageAll) {
            return db.collection("notifications").snapshots()
                .map { snap ->
                    snap.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "notifications")
                    throw error
                }
        }
        val allFlow = db.collection("notifications").whereEqualTo("targetType", "ALL").snapshots()
            .map { it.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        val userFlow = db.collection("notifications").whereEqualTo("targetUid", uid).snapshots()
            .map { it.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        return combine(allFlow, userFlow) { allList, personalList ->
            (personalList + allList)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }.catch { error ->
            val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "notifications")
            throw error
        }
    }

    suspend fun sendNotification(title: String, body: String, category: String, targetType: String, targetUid: String, targetRole: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("notifications").document()
            docRef.set(
                mapOf(
                    "title" to title.trim(),
                    "body" to body.trim(),
                    "category" to category,
                    "targetType" to targetType,
                    "targetUid" to targetUid.trim(),
                    "targetRole" to targetRole.trim(),
                    "readByUids" to emptyList<String>(),
                    "sentByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "SEND_NOTIFICATION", "notifications", docRef.id, "$title ($targetType)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("notifications").document(notificationId)
                .update("readByUids", FieldValue.arrayUnion(uid))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
            Result.failure(e)
        }
    }

    // =========================================================================
    // PAYMENT SETTINGS & CUSTOM QR
    // =========================================================================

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
            db.collection("app_config").document("payment_settings").set(
                mapOf(
                    "configType" to "PAYMENT_SETTINGS",
                    "defaultMonthlyChanda" to settings.defaultMonthlyChanda.coerceAtLeast(1.0),
                    "bankName" to settings.bankName.trim(),
                    "bankAccountName" to settings.bankAccountName.trim(),
                    "bankAccountNumber" to settings.bankAccountNumber.trim(),
                    "bankBranchOrRouting" to settings.bankBranchOrRouting.trim(),
                    "bkashNumber" to settings.bkashNumber.trim(),
                    "nagadNumber" to settings.nagadNumber.trim(),
                    "rocketNumber" to settings.rocketNumber.trim(),
                    "paymentInstructions" to settings.paymentInstructions.trim(),
                    "qrPayloadText" to settings.qrPayloadText.trim(),
                    "paymentQrImageUrl" to settings.paymentQrImageUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            coreRepo.logActivity(uid, "UPDATE_PAYMENT_SETTINGS", "app_config", "payment_settings", "Updated bank/mobile & QR payment settings")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_config/payment_settings")
            Result.failure(e)
        }
    }

    // =========================================================================
    // MONTHLY CHANDA (SAMITY SUBSCRIPTION & DUES)
    // =========================================================================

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

    suspend fun generateMonthlyChandaBatch(
        monthKey: String,
        monthLabel: String,
        defaultAmount: Double,
        members: List<MemberProfile>
    ): Result<Int> {
        return try {
            val uid = requireUserId()
            require(defaultAmount > 0) { "Monthly chanda amount must be greater than zero" }
            val cleanMonth = monthKey.trim().replace(Regex("[^a-zA-Z0-9_-]"), "-")
            val existingSnaps = db.collection("monthly_dues").whereEqualTo("monthKey", cleanMonth).get().await()
            val existingMemberIds = existingSnaps.documents.mapNotNull { it.getString("memberId") }.toSet()
            val eligible = members.filter { it.approvalStatus == "APPROVED" && it.status != "SUSPENDED" && it.id !in existingMemberIds }
            var createdCount = 0
            for (chunk in eligible.chunked(400)) {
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
                            "status" to "DUE",
                            "paymentMethod" to "",
                            "transactionId" to "",
                            "receiptNumber" to "",
                            "notes" to "",
                            "paidAtMillis" to 0L,
                            "verifiedByUid" to "",
                            "recordedByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    createdCount++
                }
                batch.commit().await()
            }
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "GENERATE_MONTHLY_CHANDA", "monthly_dues", cleanMonth, "Generated $createdCount dues for $monthLabel")
            Result.success(createdCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "monthly_dues")
            Result.failure(e)
        }
    }

    suspend fun saveMonthlyChanda(record: MonthlyChandaRecord, isAdminAction: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(record.amount > 0) { "Amount must be greater than zero" }
            val cleanMonth = record.monthKey.trim().replace(Regex("[^a-zA-Z0-9_-]"), "-")
            val targetId = record.id.ifBlank {
                if (record.memberId.isNotBlank()) "chanda_${record.memberId}_$cleanMonth".take(120)
                else db.collection("monthly_dues").document().id
            }
            val docRef = db.collection("monthly_dues").document(targetId)
            val snap = docRef.get().await()
            val receiptNo = if (record.status == "PAID") {
                record.receiptNumber.ifBlank { "CHD-${System.currentTimeMillis().toString().takeLast(7)}" }
            } else {
                record.receiptNumber
            }
            val effectivePaid = when (record.status) {
                "PAID" -> record.paidAmount.takeIf { it > 0 } ?: record.amount
                "PENDING_VERIFICATION" -> record.paidAmount.takeIf { it > 0 } ?: record.amount
                else -> 0.0
            }
            val effectivePaidMillis = if (record.status == "PAID" || record.status == "PENDING_VERIFICATION") {
                record.paidAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            } else 0L

            if (!snap.exists()) {
                docRef.set(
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
                        "status" to if (isAdminAction) record.status else "PENDING_VERIFICATION",
                        "paymentMethod" to record.paymentMethod,
                        "transactionId" to record.transactionId.trim(),
                        "receiptNumber" to if (isAdminAction) receiptNo else "",
                        "notes" to record.notes.trim(),
                        "paidAtMillis" to effectivePaidMillis,
                        "verifiedByUid" to if (isAdminAction && record.status == "PAID") uid else "",
                        "recordedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "paidAmount" to effectivePaid,
                    "status" to if (isAdminAction) record.status else "PENDING_VERIFICATION",
                    "paymentMethod" to record.paymentMethod,
                    "transactionId" to record.transactionId.trim(),
                    "notes" to record.notes.trim(),
                    "paidAtMillis" to effectivePaidMillis,
                    "recordedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (isAdminAction) {
                    updates["amount"] = record.amount
                    updates["receiptNumber"] = receiptNo
                    updates["verifiedByUid"] = if (record.status == "PAID") uid else ""
                }
                docRef.update(updates).await()
            }
            if (isAdminAction) {
                recalculateVerifiedFinancials()
            }
            coreRepo.logActivity(uid, "SAVE_MONTHLY_CHANDA", "monthly_dues", targetId, "${record.memberName} • ${record.monthLabel} (${record.status})")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "monthly_dues")
            Result.failure(e)
        }
    }

    suspend fun verifyMonthlyChanda(record: MonthlyChandaRecord, approve: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            val receiptNo = if (approve) {
                record.receiptNumber.ifBlank { "CHD-${System.currentTimeMillis().toString().takeLast(7)}" }
            } else ""
            val updates = mapOf(
                "status" to if (approve) "PAID" else "DUE",
                "paidAmount" to if (approve) (record.paidAmount.takeIf { it > 0 } ?: record.amount) else 0.0,
                "receiptNumber" to receiptNo,
                "verifiedByUid" to if (approve) uid else "",
                "paidAtMillis" to if (approve) (record.paidAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()) else 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("monthly_dues").document(record.id).update(updates).await()
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, if (approve) "VERIFY_CHANDA" else "REJECT_CHANDA", "monthly_dues", record.id, "${record.memberName} (${record.monthLabel})")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "monthly_dues/${record.id}")
            Result.failure(e)
        }
    }

    suspend fun deleteMonthlyChanda(dueId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("monthly_dues").document(dueId).delete().await()
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "DELETE_MONTHLY_CHANDA", "monthly_dues", dueId, "Removed chanda record")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "monthly_dues/$dueId")
            Result.failure(e)
        }
    }

    // =========================================================================
    // AREA COLLECTIONS (এলাকার চাঁদা সংগ্রহ - CUSTOM CREATE / EDIT / DELETE)
    // =========================================================================

    fun observeAreaCampaigns(): Flow<List<AreaCampaign>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("area_campaigns")
            .snapshots()
            .map { snap ->
                snap.toObjects(AreaCampaign::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.seconds ?: 0L }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "area_campaigns")
                throw error
            }
    }

    fun observeAreaCollections(canManage: Boolean): Flow<List<AreaCollectionEntry>> {
        val uid = auth.currentUser?.uid ?: ""
        if (!canManage || uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("area_collections")
            .snapshots()
            .map { snap ->
                snap.toObjects(AreaCollectionEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.dateMillis }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "area_collections")
                throw error
            }
    }

    suspend fun saveAreaCampaign(campaign: AreaCampaign): Result<Unit> {
        return try {
            val uid = requireUserId()
            val isNew = campaign.id.isBlank()
            val docRef = if (isNew) db.collection("area_campaigns").document() else db.collection("area_campaigns").document(campaign.id)
            val payload = mutableMapOf<String, Any>(
                "areaName" to campaign.areaName.trim(),
                "campaignTitle" to campaign.campaignTitle.trim(),
                "targetAmount" to campaign.targetAmount.coerceAtLeast(0.0),
                "collectedAmount" to campaign.collectedAmount.coerceAtLeast(0.0),
                "entryCount" to campaign.entryCount.coerceAtLeast(0L),
                "collectorName" to campaign.collectorName.trim(),
                "status" to campaign.status,
                "notes" to campaign.notes.trim(),
                "createdByUid" to campaign.createdByUid.ifBlank { uid },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            coreRepo.logActivity(uid, if (isNew) "CREATE_AREA_CAMPAIGN" else "UPDATE_AREA_CAMPAIGN", "area_campaigns", docRef.id, campaign.areaName)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "area_campaigns")
            Result.failure(e)
        }
    }

    suspend fun deleteAreaCampaign(campaignId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val entries = db.collection("area_collections").whereEqualTo("campaignId", campaignId).get().await()
            for (chunk in entries.documents.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            db.collection("area_campaigns").document(campaignId).delete().await()
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "DELETE_AREA_CAMPAIGN", "area_campaigns", campaignId, "Deleted area campaign & ${entries.size()} entries")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "area_campaigns/$campaignId")
            Result.failure(e)
        }
    }

    suspend fun saveAreaCollectionEntry(entry: AreaCollectionEntry): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(entry.amount > 0) { "Collection amount must be greater than zero" }
            val isNew = entry.id.isBlank()
            val docRef = if (isNew) db.collection("area_collections").document() else db.collection("area_collections").document(entry.id)
            val receiptNo = entry.receiptNumber.ifBlank { "AREA-${System.currentTimeMillis().toString().takeLast(6)}" }
            val collectorName = entry.collectedByName.ifBlank { auth.currentUser?.displayName ?: "Admin" }
            val payload = mutableMapOf<String, Any>(
                "campaignId" to entry.campaignId,
                "areaName" to entry.areaName.trim(),
                "donorName" to entry.donorName.trim(),
                "phone" to entry.phone.trim(),
                "houseOrShop" to entry.houseOrShop.trim(),
                "amount" to entry.amount,
                "paymentMethod" to entry.paymentMethod,
                "receiptNumber" to receiptNo,
                "notes" to entry.notes.trim(),
                "collectedByUid" to entry.collectedByUid.ifBlank { uid },
                "collectedByName" to collectorName,
                "dateMillis" to (entry.dateMillis.takeIf { it > 0L } ?: System.currentTimeMillis()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            if (entry.campaignId.isNotBlank()) {
                recalculateAreaCampaignTotals(entry.campaignId)
            }
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, if (isNew) "ADD_AREA_ENTRY" else "UPDATE_AREA_ENTRY", "area_collections", docRef.id, "${entry.areaName} • ${entry.donorName} (৳${entry.amount})")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "area_collections")
            Result.failure(e)
        }
    }

    suspend fun deleteAreaCollectionEntry(entry: AreaCollectionEntry): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("area_collections").document(entry.id).delete().await()
            if (entry.campaignId.isNotBlank()) {
                recalculateAreaCampaignTotals(entry.campaignId)
            }
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "DELETE_AREA_ENTRY", "area_collections", entry.id, "Removed ${entry.donorName} (৳${entry.amount})")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "area_collections/${entry.id}")
            Result.failure(e)
        }
    }

    private suspend fun recalculateAreaCampaignTotals(campaignId: String) {
        try {
            val entries = db.collection("area_collections").whereEqualTo("campaignId", campaignId).get().await()
                .toObjects(AreaCollectionEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val campRef = db.collection("area_campaigns").document(campaignId)
            if (campRef.get().await().exists()) {
                campRef.update(
                    mapOf(
                        "collectedAmount" to entries.sumOf { it.amount },
                        "entryCount" to entries.size.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "area_campaigns/$campaignId")
        }
    }
}
