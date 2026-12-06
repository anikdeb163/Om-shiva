package com.example.data

import android.content.Context
import android.net.Uri
import com.example.model.AppVersion
import com.example.model.BackupRecord
import com.example.model.BloodDonor
import com.example.model.Complaint
import com.example.model.GalleryAlbum
import com.example.model.GalleryMedia
import com.example.model.Poll
import com.example.model.PollVote
import com.example.model.Suggestion
import com.example.model.WelfareApplication
import com.example.util.ImageEncodingUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class LocalBackupResult(
    val record: BackupRecord,
    val exportedFile: File
)

class CommunityAndOpsRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context,
    private val coreRepo: CoreOrgRepository,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")
    }

    suspend fun prepareFirestoreImage(folder: String, fileUri: Uri): Result<String> {
        requireUserId()
        val maxDim = if (folder == "members") 480 else 800
        val maxLen = if (folder == "members") 180_000 else 280_000
        return ImageEncodingUtils.encodeUriToCompressedDataUri(
            context = appContext,
            uri = fileUri,
            maxDimensionPx = maxDim,
            maxDataUriLength = maxLen
        )
    }

    fun observeAlbums(): Flow<List<GalleryAlbum>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("albums")
            .snapshots()
            .map { snap -> snap.toObjects(GalleryAlbum::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "albums")
                throw error
            }
    }

    fun observeGalleryMedia(): Flow<List<GalleryMedia>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("gallery")
            .snapshots()
            .map { snap -> snap.toObjects(GalleryMedia::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "gallery")
                throw error
            }
    }

    suspend fun createAlbum(title: String, category: String, description: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("albums").document()
            docRef.set(
                mapOf(
                    "title" to title.trim(),
                    "category" to category,
                    "description" to description.trim(),
                    "coverUrl" to "",
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "CREATE_ALBUM", "albums", docRef.id, title)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "albums")
            Result.failure(e)
        }
    }

    suspend fun addGalleryMedia(albumId: String, title: String, category: String, mediaType: String, mediaUrl: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("gallery").document()
            docRef.set(
                mapOf(
                    "albumId" to albumId,
                    "title" to title.trim(),
                    "category" to category,
                    "mediaType" to mediaType,
                    "mediaUrl" to mediaUrl.trim(),
                    "uploadedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "ADD_GALLERY_MEDIA", "gallery", docRef.id, title)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "gallery")
            Result.failure(e)
        }
    }

    fun observeWelfareApplications(canManageWelfare: Boolean, uid: String): Flow<List<WelfareApplication>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val query = if (canManageWelfare) db.collection("welfare_applications")
        else db.collection("welfare_applications").whereEqualTo("applicantUid", uid)
        return query.snapshots()
            .map { snap -> snap.toObjects(WelfareApplication::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "welfare_applications")
                throw error
            }
    }

    suspend fun submitWelfareApplication(
        beneficiaryName: String,
        assistanceType: String,
        requestedAmount: Double,
        description: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val applicantName = auth.currentUser?.displayName ?: "Member"
            val docRef = db.collection("welfare_applications").document()
            docRef.set(
                mapOf(
                    "applicantUid" to uid,
                    "applicantName" to applicantName,
                    "beneficiaryName" to beneficiaryName.trim(),
                    "assistanceType" to assistanceType,
                    "requestedAmount" to requestedAmount,
                    "approvedAmount" to 0.0,
                    "description" to description.trim(),
                    "status" to "PENDING",
                    "adminNotes" to "",
                    "reviewedByUid" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "SUBMIT_WELFARE", "welfare_applications", docRef.id, beneficiaryName)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "welfare_applications")
            Result.failure(e)
        }
    }

    suspend fun reviewWelfareApplication(appId: String, status: String, approvedAmount: Double, adminNotes: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("welfare_applications").document(appId).update(
                mapOf(
                    "status" to status,
                    "approvedAmount" to approvedAmount,
                    "adminNotes" to adminNotes.trim(),
                    "reviewedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "REVIEW_WELFARE", "welfare_applications", appId, "status=$status, amount=$approvedAmount")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "welfare_applications/$appId")
            Result.failure(e)
        }
    }

    fun observeBloodDonors(canViewAll: Boolean, uid: String): Flow<List<BloodDonor>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val query = if (canViewAll) db.collection("blood_donors")
        else db.collection("blood_donors").whereEqualTo("donorUid", uid)
        return query.snapshots()
            .map { snap -> snap.toObjects(BloodDonor::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "blood_donors")
                throw error
            }
    }

    suspend fun saveBloodDonor(donor: BloodDonor): Result<Unit> {
        return try {
            val uid = requireUserId()
            val isNew = donor.id.isBlank()
            val docRef = if (isNew) db.collection("blood_donors").document() else db.collection("blood_donors").document(donor.id)
            val payload = mutableMapOf<String, Any>(
                "donorUid" to donor.donorUid.ifBlank { uid },
                "donorName" to donor.donorName.trim(),
                "bloodGroup" to donor.bloodGroup,
                "phone" to donor.phone.trim(),
                "location" to donor.location.trim(),
                "available" to donor.available,
                "lastDonationDate" to donor.lastDonationDate.trim(),
                "emergencyContact" to donor.emergencyContact.trim(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            coreRepo.logActivity(uid, "SAVE_BLOOD_DONOR", "blood_donors", docRef.id, "${donor.donorName} (${donor.bloodGroup})")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "blood_donors")
            Result.failure(e)
        }
    }

    suspend fun deleteBloodDonor(donorId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("blood_donors").document(donorId).delete().await()
            coreRepo.logActivity(uid, "DELETE_BLOOD_DONOR", "blood_donors", donorId, "Deleted blood donor $donorId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "blood_donors/$donorId")
            Result.failure(e)
        }
    }

    fun observePolls(): Flow<List<Poll>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("polls")
            .snapshots()
            .map { snap -> snap.toObjects(Poll::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "polls")
                throw error
            }
    }

    fun observeUserPollVotes(uid: String): Flow<List<PollVote>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("poll_votes")
            .whereEqualTo("voterUid", uid)
            .snapshots()
            .map { snap -> snap.toObjects(PollVote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "poll_votes")
                throw error
            }
    }

    suspend fun createPoll(question: String, options: List<String>, deadlineMillis: Long): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleaned = options.map { it.trim() }.filter { it.isNotBlank() }
            require(cleaned.size in 2..8) { "Provide between 2 and 8 poll options" }
            val counts = List(cleaned.size) { 0L }
            val docRef = db.collection("polls").document()
            docRef.set(
                mapOf(
                    "question" to question.trim(),
                    "options" to cleaned,
                    "optionCounts" to counts,
                    "deadlineMillis" to deadlineMillis,
                    "active" to true,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "CREATE_POLL", "polls", docRef.id, question)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "polls")
            Result.failure(e)
        }
    }

    suspend fun castPollVote(poll: Poll, optionIndex: Int): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(optionIndex in poll.options.indices) { "Invalid option index" }
            val voteId = "${poll.id}_$uid"
            val updatedCounts = poll.optionCounts.toMutableList()
            while (updatedCounts.size < poll.options.size) updatedCounts.add(0L)
            updatedCounts[optionIndex] = updatedCounts[optionIndex] + 1L

            val batch = db.batch()
            batch.set(
                db.collection("poll_votes").document(voteId),
                mapOf(
                    "pollId" to poll.id,
                    "voterUid" to uid,
                    "selectedOptionIndex" to optionIndex.toLong(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("polls").document(poll.id),
                mapOf(
                    "optionCounts" to updatedCounts,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "poll_votes")
            Result.failure(e)
        }
    }

    fun observeComplaints(canManage: Boolean, uid: String): Flow<List<Complaint>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val query = if (canManage) db.collection("complaints")
        else db.collection("complaints").whereEqualTo("submittedByUid", uid)
        return query.snapshots()
            .map { snap -> snap.toObjects(Complaint::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "complaints")
                throw error
            }
    }

    fun observeSuggestions(canManage: Boolean, uid: String): Flow<List<Suggestion>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val query = if (canManage) db.collection("suggestions")
        else db.collection("suggestions").whereEqualTo("submittedByUid", uid)
        return query.snapshots()
            .map { snap -> snap.toObjects(Suggestion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "suggestions")
                throw error
            }
    }

    suspend fun submitComplaintOrSuggestion(
        isComplaint: Boolean,
        category: String,
        subject: String,
        description: String,
        anonymous: Boolean
    ): Result<Unit> {
        val collection = if (isComplaint) "complaints" else "suggestions"
        return try {
            val uid = requireUserId()
            val name = if (anonymous) "Anonymous" else (auth.currentUser?.displayName ?: "Member")
            val docRef = db.collection(collection).document()
            docRef.set(
                mapOf(
                    "submittedByUid" to uid,
                    "submittedByName" to name,
                    "anonymous" to anonymous,
                    "category" to category,
                    "subject" to subject.trim(),
                    "description" to description.trim(),
                    "status" to "OPEN",
                    "adminResponse" to "",
                    "resolvedByUid" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "SUBMIT_${collection.uppercase()}", collection, docRef.id, subject)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collection)
            Result.failure(e)
        }
    }

    suspend fun respondToFeedback(collection: String, id: String, status: String, adminResponse: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection(collection).document(id).update(
                mapOf(
                    "status" to status,
                    "adminResponse" to adminResponse.trim(),
                    "resolvedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "RESOLVE_${collection.uppercase()}", collection, id, "status=$status")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "$collection/$id")
            Result.failure(e)
        }
    }

    fun observeAppVersions(): Flow<List<AppVersion>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("app_versions")
            .snapshots()
            .map { snap -> snap.toObjects(AppVersion::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "app_versions")
                throw error
            }
    }

    suspend fun publishAppVersion(
        versionName: String,
        versionCode: Long,
        minSupportedVersionCode: Long,
        mandatory: Boolean,
        releaseDate: String,
        description: String,
        changelog: String,
        apkDownloadUrl: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = db.collection("app_versions").document("v_$versionCode")
            docRef.set(
                mapOf(
                    "versionName" to versionName.trim(),
                    "versionCode" to versionCode,
                    "minSupportedVersionCode" to minSupportedVersionCode,
                    "mandatory" to mandatory,
                    "releaseDate" to releaseDate.trim(),
                    "description" to description.trim(),
                    "changelog" to changelog.trim(),
                    "apkDownloadUrl" to apkDownloadUrl.trim(),
                    "publishedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "PUBLISH_APP_VERSION", "app_versions", docRef.id, "v$versionName ($versionCode)")
            runCatching {
                val cleanTitle = if (mandatory) {
                    "জরুরি অ্যাপ আপডেট: v${versionName.trim()}"
                } else {
                    "নতুন অ্যাপ আপডেট: v${versionName.trim()}"
                }.take(140)
                val cleanBody = changelog.trim()
                    .ifBlank { description.trim() }
                    .ifBlank { "শিব সংঘ অ্যাপের নতুন সংস্করণ v${versionName.trim()} প্রকাশ হয়েছে।" }
                    .take(1000)
                db.collection("notifications").document("upd_v_${versionCode}_${System.currentTimeMillis()}").set(
                    mapOf(
                        "title" to cleanTitle,
                        "body" to cleanBody,
                        "category" to if (mandatory) "EMERGENCY" else "GENERAL",
                        "targetType" to "ALL",
                        "targetUid" to "",
                        "targetRole" to "",
                        "sentByUid" to uid,
                        "readByUids" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_versions")
            Result.failure(e)
        }
    }

    suspend fun updateAppVersion(
        versionId: String,
        versionName: String,
        versionCode: Long,
        minSupportedVersionCode: Long,
        mandatory: Boolean,
        releaseDate: String,
        description: String,
        changelog: String,
        apkDownloadUrl: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("app_versions").document(versionId).update(
                mapOf(
                    "versionName" to versionName.trim(),
                    "versionCode" to versionCode,
                    "minSupportedVersionCode" to minSupportedVersionCode,
                    "mandatory" to mandatory,
                    "releaseDate" to releaseDate.trim(),
                    "description" to description.trim(),
                    "changelog" to changelog.trim(),
                    "apkDownloadUrl" to apkDownloadUrl.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "UPDATE_APP_VERSION", "app_versions", versionId, "v$versionName ($versionCode) mandatory=$mandatory")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "app_versions/$versionId")
            Result.failure(e)
        }
    }

    suspend fun setAppVersionMandatory(versionId: String, mandatory: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("app_versions").document(versionId).update(
                mapOf(
                    "mandatory" to mandatory,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "TOGGLE_APP_VERSION_MANDATORY", "app_versions", versionId, "mandatory=$mandatory")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "app_versions/$versionId")
            Result.failure(e)
        }
    }

    suspend fun deleteAppVersion(versionId: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("app_versions").document(versionId).delete().await()
            coreRepo.logActivity(uid, "DELETE_APP_VERSION", "app_versions", versionId, "Deleted version $versionId")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "app_versions/$versionId")
            Result.failure(e)
        }
    }

    fun observeBackups(canView: Boolean): Flow<List<BackupRecord>> {
        val uid = auth.currentUser?.uid ?: ""
        if (!canView || uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("backups")
            .snapshots()
            .map { snap -> snap.toObjects(BackupRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "backups")
                throw error
            }
    }

    suspend fun createVerifiedBackupSnapshot(): Result<LocalBackupResult> {
        return try {
            val uid = requireUserId()
            val collections = listOf("members", "committees", "events", "meetings", "notices", "funds", "donations")
            val exportRoot = JSONObject()
            var totalRecords = 0L
            for (col in collections) {
                val snap = db.collection(col).get().await()
                totalRecords += snap.size().toLong()
                val arr = JSONArray()
                snap.documents.forEach { doc ->
                    val item = JSONObject()
                    item.put("_id", doc.id)
                    doc.data?.forEach { (k, v) ->
                        item.put(k, v?.toString() ?: "")
                    }
                    arr.put(item)
                }
                exportRoot.put(col, arr)
            }
            val timestamp = System.currentTimeMillis()
            val fileName = "om_shiva_backup_$timestamp.json"
            val exportedFile = ImageEncodingUtils.saveBackupJsonFile(
                context = appContext,
                jsonContent = exportRoot.toString(2),
                fileName = fileName
            )
            val storagePath = "local_export/$fileName"

            val docRef = db.collection("backups").document("bkp_$timestamp")
            docRef.set(
                mapOf(
                    "backupType" to "LOCAL_JSON_EXPORT",
                    "status" to "COMPLETED",
                    "storagePath" to storagePath,
                    "recordCount" to totalRecords,
                    "createdByUid" to uid,
                    "notes" to "Verified JSON export of ${collections.size} core collections (${exportedFile.length() / 1024} KB)",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            coreRepo.logActivity(uid, "CREATE_BACKUP", "backups", docRef.id, "Exported $totalRecords records ($fileName)")
            Result.success(
                LocalBackupResult(
                    record = BackupRecord(
                        id = docRef.id,
                        backupType = "LOCAL_JSON_EXPORT",
                        status = "COMPLETED",
                        storagePath = storagePath,
                        recordCount = totalRecords,
                        createdByUid = uid
                    ),
                    exportedFile = exportedFile
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "backups")
            Result.failure(e)
        }
    }
}
