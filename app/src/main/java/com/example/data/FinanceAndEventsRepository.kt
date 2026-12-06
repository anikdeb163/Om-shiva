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
import com.example.model.ReligiousEvent
import com.example.model.SpecialDayGreeting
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
            ?: throw IllegalStateException("User must be signed in.")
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

    suspend fun updateFund(fundId: String, name: String, category: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanCat = category.trim()
            require(cleanName.length >= 2 && cleanCat.length >= 2) { "তহবিলের নাম ও ধরন কমপক্ষে ২ অক্ষরের হতে হবে।" }
            db.collection("funds").document(fundId).update(
                mapOf(
                    "name" to cleanName,
                    "category" to cleanCat,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "UPDATE_FUND", "funds", fundId, "$cleanName ($cleanCat)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "funds/$fundId")
            Result.failure(e)
        }
    }

    suspend fun deleteFund(fundId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("funds").document(fundId).delete().await()
            coreRepo.logActivity(uid, "DELETE_FUND", "funds", fundId, "Deleted fund $fundId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "funds/$fundId")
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
        paymentMethod: String = "CASH",
        transactionId: String = "",
        screenshotUrl: String = "",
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
                    "paymentMethod" to paymentMethod.ifBlank { "CASH" },
                    "transactionId" to transactionId.trim(),
                    "screenshotUrl" to screenshotUrl,
                    "receiptUrl" to receiptUrl,
                    "approvalStatus" to status,
                    "rejectionReason" to "",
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
                    "paymentMethod" to paymentMethod.ifBlank { "CASH" },
                    "transactionId" to transactionId.trim(),
                    "screenshotUrl" to screenshotUrl,
                    "receiptUrl" to receiptUrl,
                    "approvalStatus" to status,
                    "createdByUid" to uid,
                    "approvedByUid" to if (autoApprove) uid else "",
                    "dateMillis" to nowMillis,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (autoApprove) {
                recalculateVerifiedFinancials()
            } else {
                coreRepo.notifySuperAdmin(
                    actorUid = uid,
                    title = "নতুন আয় খাত যাচাই বাকি",
                    body = "${memberName.trim().ifBlank { "একজন সদস্য" }} ৳${amount.toInt()} ($category • ${paymentMethod.ifBlank { "CASH" }}) আয়ের এন্ট্রি জমা দিয়েছেন।",
                    category = "IMPORTANT"
                )
            }
            coreRepo.logActivity(uid, "RECORD_INCOME", "income", docRef.id, "৳$amount ($category, $paymentMethod)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "income")
            Result.failure(e)
        }
    }

    suspend fun updateIncome(
        incomeId: String,
        category: String,
        amount: Double,
        fundId: String,
        description: String,
        paymentMethod: String,
        transactionId: String,
        receiptUrl: String = ""
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amount > 0) { "Amount must be greater than zero" }
            db.collection("income").document(incomeId).update(
                mapOf(
                    "category" to category,
                    "amount" to amount,
                    "fundId" to fundId,
                    "description" to description.trim(),
                    "paymentMethod" to paymentMethod.ifBlank { "CASH" },
                    "transactionId" to transactionId.trim(),
                    "receiptUrl" to receiptUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                val txRef = db.collection("transactions").document("tx_inc_$incomeId")
                if (txRef.get().await().exists()) {
                    txRef.update(
                        mapOf(
                            "category" to category,
                            "amount" to amount,
                            "fundId" to fundId,
                            "description" to description.trim(),
                            "paymentMethod" to paymentMethod.ifBlank { "CASH" },
                            "transactionId" to transactionId.trim(),
                            "receiptUrl" to receiptUrl,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "UPDATE_INCOME", "income", incomeId, "Updated ৳$amount ($category)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "income/$incomeId")
            Result.failure(e)
        }
    }

    suspend fun deleteIncome(incomeId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("income").document(incomeId).delete().await()
            runCatching { db.collection("transactions").document("tx_inc_$incomeId").delete().await() }
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "DELETE_INCOME", "income", incomeId, "Deleted income entry")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "income/$incomeId")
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
            coreRepo.logActivity(uid, "RECORD_EXPENSE", "expenses", docRef.id, "৳$amount ($category)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "expenses")
            Result.failure(e)
        }
    }

    suspend fun updateExpense(
        expenseId: String,
        category: String,
        amount: Double,
        fundId: String,
        description: String,
        eventId: String = "",
        receiptUrl: String = ""
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amount > 0) { "Amount must be greater than zero" }
            db.collection("expenses").document(expenseId).update(
                mapOf(
                    "category" to category,
                    "amount" to amount,
                    "fundId" to fundId,
                    "description" to description.trim(),
                    "eventId" to eventId,
                    "receiptUrl" to receiptUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                val txRef = db.collection("transactions").document("tx_exp_$expenseId")
                if (txRef.get().await().exists()) {
                    txRef.update(
                        mapOf(
                            "category" to category,
                            "amount" to amount,
                            "fundId" to fundId,
                            "description" to description.trim(),
                            "receiptUrl" to receiptUrl,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "UPDATE_EXPENSE", "expenses", expenseId, "Updated ৳$amount ($category)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "expenses/$expenseId")
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(expenseId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("expenses").document(expenseId).delete().await()
            runCatching { db.collection("transactions").document("tx_exp_$expenseId").delete().await() }
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "DELETE_EXPENSE", "expenses", expenseId, "Deleted expense entry")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "expenses/$expenseId")
            Result.failure(e)
        }
    }

    suspend fun approveTransactionItem(
        collection: String,
        docId: String,
        txDocId: String,
        approve: Boolean,
        rejectionReason: String = ""
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val newStatus = if (approve) "APPROVED" else "REJECTED"
            val updates = mutableMapOf<String, Any>(
                "approvalStatus" to newStatus,
                "approvedByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (collection == "income") {
                updates["rejectionReason"] = if (approve) "" else rejectionReason.trim()
            }
            db.collection(collection).document(docId).update(updates).await()
            runCatching {
                val txRef = db.collection("transactions").document(txDocId)
                if (txRef.get().await().exists()) {
                    txRef.update(
                        mapOf(
                            "approvalStatus" to newStatus,
                            "approvedByUid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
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
        screenshotUrl: String = "",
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
                    "paymentMethod" to paymentMethod.ifBlank { "CASH" },
                    "transactionId" to transactionId.trim().ifBlank { receiptNo },
                    "screenshotUrl" to screenshotUrl,
                    "purpose" to purpose.trim(),
                    "anonymous" to anonymous,
                    "receiptNumber" to receiptNo,
                    "status" to status,
                    "rejectionReason" to "",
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
            } else {
                val donorDisplay = if (anonymous) "বেনামী দাতা" else donorName.trim().ifBlank { "একজন সদস্য" }
                coreRepo.notifySuperAdmin(
                    actorUid = uid,
                    title = "নতুন অনুদান যাচাই বাকি",
                    body = "$donorDisplay ৳${amount.toInt()} ($category • ${paymentMethod.ifBlank { "CASH" }}) অনুদান জমা দিয়েছেন।",
                    category = "IMPORTANT"
                )
            }
            coreRepo.logActivity(uid, "RECORD_DONATION", "donations", docRef.id, "৳$amount ($status)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "donations")
            Result.failure(e)
        }
    }

    suspend fun verifyDonation(donation: DonationRecord, verify: Boolean, rejectionReason: String = ""): Result<Unit> {
        return try {
            val uid = requireUserId()
            val newStatus = if (verify) "VERIFIED" else "REJECTED"
            db.collection("donations").document(donation.id).update(
                mapOf(
                    "status" to newStatus,
                    "rejectionReason" to if (verify) "" else rejectionReason.trim(),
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

    suspend fun updateDonation(
        donation: DonationRecord,
        donorName: String,
        amount: Double,
        category: String,
        paymentMethod: String,
        transactionId: String,
        purpose: String,
        anonymous: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amount > 0) { "Donation amount must be positive" }
            db.collection("donations").document(donation.id).update(
                mapOf(
                    "donorName" to donorName.trim(),
                    "amount" to amount,
                    "category" to category,
                    "paymentMethod" to paymentMethod.ifBlank { "CASH" },
                    "transactionId" to transactionId.trim().ifBlank { donation.receiptNumber },
                    "purpose" to purpose.trim(),
                    "anonymous" to anonymous,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            runCatching {
                val rcpRef = db.collection("receipts").document("rcp_${donation.id}")
                if (rcpRef.get().await().exists()) {
                    rcpRef.update(
                        mapOf(
                            "payerName" to if (anonymous) "Anonymous" else donorName.trim(),
                            "amount" to amount,
                            "purpose" to purpose.trim()
                        )
                    ).await()
                }
            }
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "UPDATE_DONATION", "donations", donation.id, "Updated ৳$amount ($donorName)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "donations/${donation.id}")
            Result.failure(e)
        }
    }

    suspend fun deleteDonation(donationId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("donations").document(donationId).delete().await()
            runCatching { db.collection("receipts").document("rcp_$donationId").delete().await() }
            recalculateVerifiedFinancials()
            coreRepo.logActivity(uid, "DELETE_DONATION", "donations", donationId, "Deleted donation record")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "donations/$donationId")
            Result.failure(e)
        }
    }

    suspend fun recalculateVerifiedFinancials() {
        try {
            val allIncomes = db.collection("income").get().await()
                .toObjects(FinanceIncome::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val incomes = allIncomes.filter { it.approvalStatus == "APPROVED" }
            val expenses = db.collection("expenses").get().await()
                .toObjects(FinanceExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.approvalStatus == "APPROVED" }
            val allDonations = db.collection("donations").get().await()
                .toObjects(DonationRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val donations = allDonations.filter { it.status == "VERIFIED" }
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
            val totalMonthlyChanda = chandas.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
            val unpaidChandas = chandas.filter { it.isUnpaidDue() }
            val totalMonthlyDue = unpaidChandas.sumOf { it.totalPayable() }
            val totalFinesDue = unpaidChandas.sumOf { it.effectiveFine() }
            val pendingPaymentsCount = (
                chandas.count { it.isPendingVerification() } +
                    allIncomes.count { it.approvalStatus == "PENDING" } +
                    allDonations.count { it.status == "PENDING" }
                ).toLong()
            val totalAreaCollection = areaEntries.sumOf { it.amount }
            val availableFunds = (totalIncome + totalDonations + totalMonthlyChanda + totalAreaCollection) - totalExpenses

            // Reconcile per-fund balances while preserving custom edited fund names/categories
            val existingFundsSnap = runCatching { db.collection("funds").get().await() }.getOrNull()
            val existingFundDocs = existingFundsSnap?.documents?.associateBy { it.id }.orEmpty()
            val fundIds = (incomes.map { it.fundId } + expenses.map { it.fundId } + existingFundDocs.keys + listOf("general_fund"))
                .filter { it.isNotBlank() }
                .distinct()
            for (fId in fundIds) {
                val fInc = incomes.filter { it.fundId == fId }.sumOf { it.amount } +
                    if (fId == "general_fund") (totalDonations + totalMonthlyChanda + totalAreaCollection) else 0.0
                val fExp = expenses.filter { it.fundId == fId }.sumOf { it.amount }
                val existingDoc = existingFundDocs[fId]
                val fundRef = db.collection("funds").document(fId)
                if (existingDoc != null && existingDoc.exists()) {
                    fundRef.update(
                        mapOf(
                            "totalIncome" to fInc,
                            "totalExpense" to fExp,
                            "currentBalance" to (fInc - fExp),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    fundRef.set(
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
            }

            db.collection("app_config").document("dashboard_stats").set(
                mapOf(
                    "configType" to "DASHBOARD_STATS",
                    "totalDonations" to totalDonations,
                    "totalIncome" to totalIncome,
                    "totalExpenses" to totalExpenses,
                    "totalMonthlyChanda" to totalMonthlyChanda,
                    "totalMonthlyDue" to totalMonthlyDue,
                    "totalFinesDue" to totalFinesDue,
                    "pendingPaymentsCount" to pendingPaymentsCount,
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

    suspend fun markAllNotificationsRead(notificationIds: List<String>): Result<Int> {
        return try {
            val uid = requireUserId()
            val cleanIds = notificationIds.filter { it.isNotBlank() }.distinct()
            if (cleanIds.isEmpty()) return Result.success(0)
            for (chunk in cleanIds.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.update(db.collection("notifications").document(id), "readByUids", FieldValue.arrayUnion(uid))
                }
                batch.commit().await()
            }
            Result.success(cleanIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications/mark_all_read")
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
                "occasion" to campaign.occasion.trim(),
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
            require(entry.amount >= 0.0) { "Collection amount cannot be negative" }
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

    // =========================================================================
    // SPECIAL DAYS & BIRTHDAY GREETINGS (বিশেষ দিন ও জন্মদিনের শুভেচ্ছা)
    // =========================================================================

    fun observeSpecialDays(): Flow<List<SpecialDayGreeting>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("special_days")
            .snapshots()
            .map { snap ->
                snap.toObjects(SpecialDayGreeting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.dateMonthDay }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "special_days")
                throw error
            }
    }

    suspend fun saveSpecialDay(day: SpecialDayGreeting): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(day.title.trim().length >= 2) { "অনুগ্রহ করে শিরোনাম লিখুন।" }
            require(day.greetingMessage.trim().length >= 2) { "শুভেচ্ছা বার্তা লিখুন।" }
            require(day.dateMonthDay.trim().length >= 4) { "সঠিক তারিখ নির্বাচন করুন।" }
            val isNew = day.id.isBlank()
            val docRef = if (isNew) db.collection("special_days").document() else db.collection("special_days").document(day.id)
            val actorName = day.createdByName.ifBlank { auth.currentUser?.displayName ?: "Admin" }
            val payload = mutableMapOf<String, Any>(
                "title" to day.title.trim(),
                "occasionType" to day.occasionType,
                "fullDate" to day.fullDate.trim(),
                "dateMonthDay" to day.dateMonthDay.trim(),
                "dateMillis" to day.dateMillis,
                "honoreeName" to day.honoreeName.trim(),
                "greetingMessage" to day.greetingMessage.trim(),
                "themeStyle" to day.themeStyle.ifBlank { "SAFFRON_GOLD" },
                "recurringYearly" to day.recurringYearly,
                "createdByUid" to day.createdByUid.ifBlank { uid },
                "createdByName" to actorName.take(120),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            coreRepo.logActivity(uid, if (isNew) "CREATE_SPECIAL_DAY" else "UPDATE_SPECIAL_DAY", "special_days", docRef.id, day.title)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "special_days")
            Result.failure(e)
        }
    }

    suspend fun deleteSpecialDay(dayId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("special_days").document(dayId).delete().await()
            coreRepo.logActivity(uid, "DELETE_SPECIAL_DAY", "special_days", dayId, "Removed special day greeting")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "special_days/$dayId")
            Result.failure(e)
        }
    }
}
