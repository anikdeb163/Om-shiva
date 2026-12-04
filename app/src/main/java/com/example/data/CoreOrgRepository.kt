package com.example.data

import com.example.config.SuperAdminConfig
import com.example.model.ActivityLog
import com.example.model.Administrator
import com.example.model.AppConfigDoc
import com.example.model.Committee
import com.example.model.CommitteeMember
import com.example.model.MemberProfile
import com.example.model.OrgRole
import com.example.model.UserAccount
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import com.google.firebase.messaging.messaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class CoreOrgRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")
    }

    suspend fun ensureUserAccount(firebaseUser: FirebaseUser, preferredLanguage: String): Result<Unit> {
        val path = "users/${firebaseUser.uid}"
        return try {
            val docRef = db.collection("users").document(firebaseUser.uid)
            val snap = docRef.get().await()
            val token = try {
                Firebase.messaging.token.await()
            } catch (_: Exception) {
                ""
            }
            if (!snap.exists()) {
                val isConfiguredSuper = SuperAdminConfig.isSuperAdmin(firebaseUser.uid)
                val payload = mapOf(
                    "userId" to firebaseUser.uid,
                    "displayName" to (firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: "Om Shiva Devotee"),
                    "email" to (firebaseUser.email ?: ""),
                    "phone" to (firebaseUser.phoneNumber ?: ""),
                    "photoUrl" to (firebaseUser.photoUrl?.toString() ?: ""),
                    "role" to if (isConfiguredSuper) OrgRole.SUPER_ADMIN.code else OrgRole.GENERAL_MEMBER.code,
                    "accountStatus" to "ACTIVE",
                    "approvalStatus" to if (isConfiguredSuper) "APPROVED" else "PENDING",
                    "preferredLanguage" to preferredLanguage,
                    "notificationsEnabled" to true,
                    "fcmToken" to token,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>()
                if (token.isNotBlank()) {
                    updates["fcmToken"] = token
                }
                if (SuperAdminConfig.isSuperAdmin(firebaseUser.uid)) {
                    val currentRole = snap.getString("role")
                    val currentApproval = snap.getString("approvalStatus")
                    val currentStatus = snap.getString("accountStatus")
                    if (currentRole != OrgRole.SUPER_ADMIN.code) {
                        updates["role"] = OrgRole.SUPER_ADMIN.code
                    }
                    if (currentApproval != "APPROVED") {
                        updates["approvalStatus"] = "APPROVED"
                    }
                    if (currentStatus != "ACTIVE") {
                        updates["accountStatus"] = "ACTIVE"
                    }
                }
                if (updates.isNotEmpty()) {
                    updates["updatedAt"] = FieldValue.serverTimestamp()
                    docRef.update(updates).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeCurrentUser(uid: String): Flow<UserAccount?> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        val path = "users/$uid"
        return db.collection("users").document(uid)
            .snapshots()
            .map { snap -> snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                throw error
            }
    }

    fun observeCurrentAdmin(uid: String): Flow<Administrator?> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        val path = "administrators/$uid"
        return db.collection("administrators").document(uid)
            .snapshots()
            .map { snap -> snap.toObject(Administrator::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                throw error
            }
    }

    fun observeAllUsers(canViewAll: Boolean): Flow<List<UserAccount>> {
        val uid = auth.currentUser?.uid ?: ""
        if (!canViewAll || uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("users")
            .snapshots()
            .map { snap -> snap.toObjects(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "users")
                throw error
            }
    }

    fun observeAdministrators(canView: Boolean): Flow<List<Administrator>> {
        val uid = auth.currentUser?.uid ?: ""
        if (!canView || uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("administrators")
            .snapshots()
            .map { snap -> snap.toObjects(Administrator::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "administrators")
                throw error
            }
    }

    suspend fun updateOwnPreferences(languageCode: String, notificationsEnabled: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "preferredLanguage" to languageCode,
                    "notificationsEnabled" to notificationsEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserAccountStatus(targetUid: String, accountStatus: String, approvalStatus: String): Result<Unit> {
        val path = "users/$targetUid"
        if (SuperAdminConfig.isSuperAdmin(targetUid) && (accountStatus != "ACTIVE" || approvalStatus != "APPROVED")) {
            return Result.failure(IllegalArgumentException("Super Admin account cannot be suspended or rejected."))
        }
        return try {
            val actorUid = requireUserId()
            db.collection("users").document(targetUid).update(
                mapOf(
                    "accountStatus" to accountStatus,
                    "approvalStatus" to approvalStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(actorUid, "UPDATE_USER_STATUS", "users", targetUid, "status=$accountStatus, approval=$approvalStatus")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun assignAdministrator(
        targetUid: String,
        displayName: String,
        role: OrgRole,
        permissions: List<String>,
        active: Boolean
    ): Result<Unit> {
        val path = "administrators/$targetUid"
        if (SuperAdminConfig.isSuperAdmin(targetUid) || role == OrgRole.SUPER_ADMIN) {
            return Result.failure(IllegalArgumentException("Super Admin privileges are fixed to the configured Super Admin UID."))
        }
        return try {
            val actorUid = requireUserId()
            val adminRef = db.collection("administrators").document(targetUid)
            val existing = adminRef.get().await()
            val payload = mutableMapOf<String, Any>(
                "userId" to targetUid,
                "displayName" to displayName.trim().take(120),
                "role" to role.code,
                "permissions" to permissions,
                "active" to active,
                "assignedByUid" to actorUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existing.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            adminRef.set(payload, SetOptions.merge()).await()
            val userRef = db.collection("users").document(targetUid)
            if (userRef.get().await().exists()) {
                userRef.update(
                    mapOf(
                        "role" to role.code,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logActivity(actorUid, "ASSIGN_ADMIN_ROLE", "administrators", targetUid, "role=${role.code}, active=$active")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeAdministrator(targetUid: String): Result<Unit> {
        val path = "administrators/$targetUid"
        if (SuperAdminConfig.isSuperAdmin(targetUid)) {
            return Result.failure(IllegalArgumentException("Super Admin cannot be removed."))
        }
        return try {
            val actorUid = requireUserId()
            db.collection("administrators").document(targetUid).delete().await()
            val userRef = db.collection("users").document(targetUid)
            if (userRef.get().await().exists()) {
                userRef.update(
                    mapOf(
                        "role" to OrgRole.GENERAL_MEMBER.code,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logActivity(actorUid, "REMOVE_ADMIN", "administrators", targetUid, "Demoted to GENERAL_MEMBER")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeDashboardStats(): Flow<AppConfigDoc?> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return db.collection("app_config").document("dashboard_stats")
            .snapshots()
            .map { snap -> snap.toObject(AppConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.GET, "app_config/dashboard_stats")
                throw error
            }
    }

    fun observeOrgInfo(): Flow<AppConfigDoc?> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return db.collection("app_config").document("org_info")
            .snapshots()
            .map { snap -> snap.toObject(AppConfigDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.GET, "app_config/org_info")
                throw error
            }
    }

    suspend fun saveOrgInfo(
        organizationName: String,
        emergencyPhone: String,
        emergencyEmail: String,
        officeAddress: String,
        githubRepo: String
    ): Result<Unit> {
        val path = "app_config/org_info"
        return try {
            val actorUid = requireUserId()
            db.collection("app_config").document("org_info").set(
                mapOf(
                    "configType" to "ORG_INFO",
                    "organizationName" to organizationName.trim(),
                    "emergencyPhone" to emergencyPhone.trim(),
                    "emergencyEmail" to emergencyEmail.trim(),
                    "officeAddress" to officeAddress.trim(),
                    "githubRepo" to githubRepo.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            logActivity(actorUid, "UPDATE_ORG_SETTINGS", "app_config", "org_info", "Updated emergency contacts & GitHub repo")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeMembers(canManageAll: Boolean, uid: String): Flow<List<MemberProfile>> {
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        val query = if (canManageAll) {
            db.collection("members")
        } else {
            db.collection("members").whereEqualTo("userId", uid)
        }
        return query.snapshots()
            .map { snap -> snap.toObjects(MemberProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "members")
                throw error
            }
    }

    suspend fun saveMemberProfile(member: MemberProfile, isAdminCreating: Boolean): Result<String> {
        return try {
            val actorUid = requireUserId()
            val isNew = member.id.isBlank()
            val docRef = if (isNew) db.collection("members").document() else db.collection("members").document(member.id)
            val targetOwnerUid = member.userId.ifBlank { actorUid }
            val membershipNo = member.membershipNumber.ifBlank {
                "OS-${SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date())}-${(1000..9999).random()}"
            }
            val qrToken = member.qrToken.ifBlank { UUID.randomUUID().toString().take(12) }

            if (isNew) {
                val payload = mapOf(
                    "userId" to targetOwnerUid,
                    "membershipNumber" to membershipNo,
                    "fullName" to member.fullName.trim(),
                    "fatherName" to member.fatherName.trim(),
                    "motherName" to member.motherName.trim(),
                    "dateOfBirth" to member.dateOfBirth.trim(),
                    "gender" to member.gender,
                    "bloodGroup" to member.bloodGroup,
                    "phone" to member.phone.trim(),
                    "email" to member.email.trim(),
                    "presentAddress" to member.presentAddress.trim(),
                    "permanentAddress" to member.permanentAddress.trim(),
                    "occupation" to member.occupation.trim(),
                    "joiningDate" to member.joiningDate.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) },
                    "photoUrl" to member.photoUrl,
                    "status" to if (isAdminCreating) member.status else "INACTIVE",
                    "approvalStatus" to if (isAdminCreating) member.approvalStatus else "PENDING",
                    "category" to member.category,
                    "emergencyContact" to member.emergencyContact.trim(),
                    "qrToken" to qrToken,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                if (isAdminCreating) {
                    recalculateMemberStats()
                }
                logActivity(actorUid, "REGISTER_MEMBER", "members", docRef.id, "Member ${member.fullName}")
            } else {
                val updates = mutableMapOf<String, Any>(
                    "fullName" to member.fullName.trim(),
                    "fatherName" to member.fatherName.trim(),
                    "motherName" to member.motherName.trim(),
                    "dateOfBirth" to member.dateOfBirth.trim(),
                    "gender" to member.gender,
                    "bloodGroup" to member.bloodGroup,
                    "phone" to member.phone.trim(),
                    "email" to member.email.trim(),
                    "presentAddress" to member.presentAddress.trim(),
                    "permanentAddress" to member.permanentAddress.trim(),
                    "occupation" to member.occupation.trim(),
                    "photoUrl" to member.photoUrl,
                    "emergencyContact" to member.emergencyContact.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (isAdminCreating) {
                    updates["category"] = member.category
                    updates["status"] = member.status
                    updates["approvalStatus"] = member.approvalStatus
                }
                docRef.update(updates).await()
                if (targetOwnerUid == actorUid) {
                    db.collection("users").document(actorUid).update(
                        mapOf(
                            "displayName" to member.fullName.trim().take(100),
                            "phone" to member.phone.trim().take(30),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                if (isAdminCreating) {
                    recalculateMemberStats()
                }
                logActivity(actorUid, "UPDATE_MEMBER", "members", docRef.id, "Updated ${member.fullName}")
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "members")
            Result.failure(e)
        }
    }

    suspend fun updateMemberApprovalAndStatus(
        memberId: String,
        targetUserUid: String,
        approvalStatus: String,
        memberStatus: String
    ): Result<Unit> {
        val path = "members/$memberId"
        return try {
            val actorUid = requireUserId()
            db.collection("members").document(memberId).update(
                mapOf(
                    "approvalStatus" to approvalStatus,
                    "status" to memberStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (targetUserUid.isNotBlank()) {
                db.collection("users").document(targetUserUid).update(
                    mapOf(
                        "approvalStatus" to approvalStatus,
                        "accountStatus" to if (memberStatus == "SUSPENDED") "SUSPENDED" else "ACTIVE",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            recalculateMemberStats()
            logActivity(actorUid, "MEMBER_APPROVAL", "members", memberId, "approval=$approvalStatus, status=$memberStatus")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyMemberByQr(memberId: String, qrToken: String): Result<MemberProfile?> {
        val path = "members/$memberId"
        return try {
            requireUserId()
            val snap = db.collection("members").document(memberId).get().await()
            val member = snap.toObject(MemberProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (member != null && member.qrToken == qrToken) {
                Result.success(member)
            } else {
                Result.success(null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun recalculateMemberStats() {
        try {
            val all = db.collection("members").get().await()
                .toObjects(MemberProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val total = all.size.toLong()
            val active = all.count { it.status == "ACTIVE" && it.approvalStatus == "APPROVED" }.toLong()
            db.collection("app_config").document("dashboard_stats").set(
                mapOf(
                    "configType" to "DASHBOARD_STATS",
                    "totalMembers" to total,
                    "activeMembers" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_config/dashboard_stats")
        }
    }

    fun observeCommittees(): Flow<List<Committee>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("committees")
            .snapshots()
            .map { snap -> snap.toObjects(Committee::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "committees")
                throw error
            }
    }

    fun observeCommitteeMembers(): Flow<List<CommitteeMember>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("committee_members")
            .snapshots()
            .map { snap -> snap.toObjects(CommitteeMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "committee_members")
                throw error
            }
    }

    suspend fun saveCommittee(committee: Committee): Result<Unit> {
        return try {
            val actorUid = requireUserId()
            val isNew = committee.id.isBlank()
            val docRef = if (isNew) db.collection("committees").document() else db.collection("committees").document(committee.id)
            val payload = mutableMapOf<String, Any>(
                "name" to committee.name.trim(),
                "category" to committee.category.trim(),
                "termDuration" to committee.termDuration.trim(),
                "appointmentDate" to committee.appointmentDate.trim(),
                "currentCommittee" to committee.currentCommittee,
                "description" to committee.description.trim(),
                "createdByUid" to actorUid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            logActivity(actorUid, if (isNew) "CREATE_COMMITTEE" else "UPDATE_COMMITTEE", "committees", docRef.id, committee.name)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "committees")
            Result.failure(e)
        }
    }

    suspend fun addCommitteeMember(committeeId: String, memberId: String, memberName: String, position: String, appointmentDate: String): Result<Unit> {
        return try {
            val actorUid = requireUserId()
            val docRef = db.collection("committee_members").document()
            docRef.set(
                mapOf(
                    "committeeId" to committeeId,
                    "memberId" to memberId,
                    "memberName" to memberName.trim(),
                    "position" to position.trim(),
                    "appointmentDate" to appointmentDate.trim(),
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(actorUid, "ADD_COMMITTEE_MEMBER", "committee_members", docRef.id, "$memberName as $position")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "committee_members")
            Result.failure(e)
        }
    }

    suspend fun removeCommitteeMember(cmId: String): Result<Unit> {
        return try {
            val actorUid = requireUserId()
            db.collection("committee_members").document(cmId).delete().await()
            logActivity(actorUid, "REMOVE_COMMITTEE_MEMBER", "committee_members", cmId, "Removed member from committee")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "committee_members/$cmId")
            Result.failure(e)
        }
    }

    fun observeActivityLogs(canView: Boolean): Flow<List<ActivityLog>> {
        val uid = auth.currentUser?.uid ?: ""
        if (!canView || uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("activity_logs")
            .snapshots()
            .map { snap -> snap.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "activity_logs")
                throw error
            }
    }

    suspend fun logActivity(
        actorUid: String,
        action: String,
        targetCollection: String,
        targetId: String,
        details: String
    ) {
        try {
            val actorName = auth.currentUser?.displayName ?: "User"
            db.collection("activity_logs").document().set(
                mapOf(
                    "actorUid" to actorUid,
                    "actorName" to actorName,
                    "action" to action,
                    "targetCollection" to targetCollection,
                    "targetId" to targetId,
                    "details" to details.take(900),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "activity_logs")
        }
    }
}
