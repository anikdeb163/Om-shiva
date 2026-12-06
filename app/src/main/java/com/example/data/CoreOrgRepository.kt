package com.example.data

import com.example.config.SuperAdminConfig
import com.example.model.ActivityLog
import com.example.model.Administrator
import com.example.model.AppConfigDoc
import com.example.model.Committee
import com.example.model.CommitteeMember
import com.example.model.MemberProfile
import com.example.model.OrgRole
import com.example.model.PublicMemberProfile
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
            ?: throw IllegalStateException("User must be signed in.")
    }

    private fun extractProviders(user: FirebaseUser): List<String> {
        return user.providerData
            .map { it.providerId }
            .filter { it != "firebase" && it.isNotBlank() }
            .distinct()
    }

    private fun normalizePhoneKey(rawPhone: String): String? {
        val digits = rawPhone.filter { it.isDigit() }
        if (digits.length < 7) return null
        val localDigits = when {
            digits.startsWith("880") && digits.length >= 13 -> digits.takeLast(10)
            digits.startsWith("0") && digits.length >= 11 -> digits.takeLast(10)
            else -> digits.takeLast(10)
        }
        return "phone_$localDigits"
    }

    private fun normalizeEmailKey(rawEmail: String): String? {
        val clean = rawEmail.trim().lowercase(Locale.ENGLISH)
        if (!clean.contains("@") || clean.length < 5) return null
        val safe = clean.replace(Regex("[^a-z0-9._-]"), "_")
        return "email_${safe.take(100)}"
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
            val providers = extractProviders(firebaseUser)
            if (!snap.exists()) {
                val isConfiguredSuper = SuperAdminConfig.isSuperAdmin(firebaseUser.uid)
                val defaultName = firebaseUser.displayName?.takeIf { it.isNotBlank() }
                    ?: firebaseUser.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                    ?: firebaseUser.phoneNumber?.takeIf { it.isNotBlank() }
                    ?: "Shiva Sangha Member"
                val payload = mapOf(
                    "userId" to firebaseUser.uid,
                    "displayName" to defaultName.take(100),
                    "email" to (firebaseUser.email ?: ""),
                    "phone" to (firebaseUser.phoneNumber ?: ""),
                    "photoUrl" to (firebaseUser.photoUrl?.toString() ?: ""),
                    "role" to if (isConfiguredSuper) OrgRole.SUPER_ADMIN.code else OrgRole.GENERAL_MEMBER.code,
                    "accountStatus" to "ACTIVE",
                    "approvalStatus" to if (isConfiguredSuper) "APPROVED" else "PENDING",
                    "registrationCompleted" to isConfiguredSuper,
                    "rejectionReason" to "",
                    "authProviders" to providers,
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
                val existingProviders = (snap.get("authProviders") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                val mergedProviders = (existingProviders + providers).distinct()
                if (mergedProviders != existingProviders) {
                    updates["authProviders"] = mergedProviders
                }
                if (snap.getString("email").isNullOrBlank() && !firebaseUser.email.isNullOrBlank()) {
                    updates["email"] = firebaseUser.email!!
                }
                if (snap.getString("phone").isNullOrBlank() && !firebaseUser.phoneNumber.isNullOrBlank()) {
                    updates["phone"] = firebaseUser.phoneNumber!!
                }
                if (SuperAdminConfig.isSuperAdmin(firebaseUser.uid)) {
                    if (snap.getString("role") != OrgRole.SUPER_ADMIN.code) updates["role"] = OrgRole.SUPER_ADMIN.code
                    if (snap.getString("approvalStatus") != "APPROVED") updates["approvalStatus"] = "APPROVED"
                    if (snap.getString("accountStatus") != "ACTIVE") updates["accountStatus"] = "ACTIVE"
                    if (snap.getBoolean("registrationCompleted") != true) updates["registrationCompleted"] = true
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

    suspend fun syncAuthProvidersAfterLink(firebaseUser: FirebaseUser): Result<Unit> {
        val path = "users/${firebaseUser.uid}"
        return try {
            val providers = extractProviders(firebaseUser)
            val updates = mutableMapOf<String, Any>(
                "authProviders" to providers,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!firebaseUser.email.isNullOrBlank()) {
                updates["email"] = firebaseUser.email!!
            }
            if (!firebaseUser.phoneNumber.isNullOrBlank()) {
                updates["phone"] = firebaseUser.phoneNumber!!
            }
            db.collection("users").document(firebaseUser.uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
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
        return reviewMemberRegistration(
            targetUid = targetUid,
            memberId = "",
            approve = approvalStatus == "APPROVED" && accountStatus == "ACTIVE",
            rejectionReason = if (approvalStatus == "REJECTED") "Admin status update" else "",
            suspend = accountStatus == "SUSPENDED"
        )
    }

    suspend fun submitMemberRegistration(member: MemberProfile, isResubmission: Boolean): Result<String> {
        val path = "members"
        return try {
            val uid = requireUserId()
            require(member.fullName.trim().length >= 2) { "অনুগ্রহ করে সম্পূর্ণ নাম লিখুন।" }
            require(member.phone.trim().length >= 7) { "সঠিক মোবাইল নম্বর প্রদান করুন।" }
            require(member.emergencyContact.trim().length >= 7) { "সঠিক জরুরি যোগাযোগ নম্বর প্রদান করুন।" }
            require(member.category.trim().uppercase() in validMemberCategories) { "সদস্যের ধরণ নির্বাচন করা বাধ্যতামূলক।" }

            val phoneClaimKey = normalizePhoneKey(member.phone)
            val emailClaimKey = normalizeEmailKey(member.email)
            val existingOwnSnap = db.collection("members").whereEqualTo("userId", uid).get().await()
            val existingDoc = existingOwnSnap.documents.firstOrNull()
            val memberDocRef = when {
                member.id.isNotBlank() -> db.collection("members").document(member.id)
                existingDoc != null -> existingDoc.reference
                else -> db.collection("members").document("mem_$uid")
            }

            val membershipNo = member.membershipNumber.ifBlank {
                existingDoc?.getString("membershipNumber")?.takeIf { it.isNotBlank() }
                    ?: "OS-${SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date())}-${(1000..9999).random()}"
            }
            val qrToken = member.qrToken.ifBlank {
                existingDoc?.getString("qrToken")?.takeIf { it.isNotBlank() }
                    ?: UUID.randomUUID().toString().take(12)
            }
            val joiningDate = member.joiningDate.ifBlank {
                existingDoc?.getString("joiningDate")?.takeIf { it.isNotBlank() }
                    ?: SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date())
            }

            db.runTransaction { tx ->
                if (phoneClaimKey != null) {
                    val pRef = db.collection("identity_claims").document(phoneClaimKey)
                    val pSnap = tx.get(pRef)
                    if (pSnap.exists() && pSnap.getString("ownerUid") != uid) {
                        throw IllegalStateException("এই মোবাইল নম্বরটি দিয়ে ইতিমধ্যে অন্য একটি অ্যাকাউন্ট নিবন্ধিত রয়েছে।")
                    }
                    tx.set(
                        pRef,
                        mapOf(
                            "ownerUid" to uid,
                            "type" to "PHONE",
                            "createdAt" to (pSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp())
                        )
                    )
                }
                if (emailClaimKey != null) {
                    val eRef = db.collection("identity_claims").document(emailClaimKey)
                    val eSnap = tx.get(eRef)
                    if (eSnap.exists() && eSnap.getString("ownerUid") != uid) {
                        throw IllegalStateException("এই ইমেইলটি দিয়ে ইতিমধ্যে অন্য একটি অ্যাকাউন্ট নিবন্ধিত রয়েছে।")
                    }
                    tx.set(
                        eRef,
                        mapOf(
                            "ownerUid" to uid,
                            "type" to "EMAIL",
                            "createdAt" to (eSnap.getTimestamp("createdAt") ?: FieldValue.serverTimestamp())
                        )
                    )
                }

                val currentMemberSnap = tx.get(memberDocRef)
                val dirRef = db.collection("member_directory").document(memberDocRef.id)
                val dirSnap = tx.get(dirRef)
                val cleanCategory = sanitizeCategory(member.category)
                val birthMonthDay = extractBirthMonthDay(member.dateOfBirth)
                val memberPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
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
                    "joiningDate" to joiningDate,
                    "photoUrl" to member.photoUrl,
                    "documentType" to member.documentType,
                    "documentNumber" to member.documentNumber.trim(),
                    "documentImageUrl" to member.documentImageUrl,
                    "status" to "INACTIVE",
                    "approvalStatus" to "PENDING",
                    "rejectionReason" to "",
                    "category" to cleanCategory,
                    "emergencyContact" to member.emergencyContact.trim(),
                    "qrToken" to qrToken,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!currentMemberSnap.exists()) {
                    memberPayload["createdAt"] = FieldValue.serverTimestamp()
                    tx.set(memberDocRef, memberPayload)
                } else {
                    tx.update(memberDocRef, memberPayload)
                }

                if (!dirSnap.exists()) {
                    tx.set(
                        dirRef,
                        mapOf(
                            "userId" to uid,
                            "membershipNumber" to membershipNo,
                            "fullName" to member.fullName.trim().take(120),
                            "bloodGroup" to member.bloodGroup,
                            "photoUrl" to member.photoUrl,
                            "birthMonthDay" to birthMonthDay,
                            "category" to cleanCategory,
                            "status" to "INACTIVE",
                            "approvalStatus" to "PENDING",
                            "joiningDate" to joiningDate,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.update(
                        dirRef,
                        mapOf(
                            "fullName" to member.fullName.trim().take(120),
                            "bloodGroup" to member.bloodGroup,
                            "photoUrl" to member.photoUrl,
                            "birthMonthDay" to birthMonthDay,
                            "category" to cleanCategory,
                            "approvalStatus" to "PENDING",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val userRef = db.collection("users").document(uid)
                tx.update(
                    userRef,
                    mapOf(
                        "displayName" to member.fullName.trim().take(100),
                        "phone" to member.phone.trim().take(30),
                        "email" to member.email.trim().take(160),
                        "registrationCompleted" to true,
                        "approvalStatus" to "PENDING",
                        "rejectionReason" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            logActivity(
                uid,
                if (isResubmission) "RESUBMIT_REGISTRATION" else "SUBMIT_REGISTRATION",
                "members",
                memberDocRef.id,
                "${member.fullName} (${member.documentType})"
            )
            val catLabel = when (sanitizeCategory(member.category)) {
                "LIFETIME" -> "আজীবন সদস্য"
                "PATRON" -> "উপদেষ্টা / পৃষ্ঠপোষক"
                "YOUTH" -> "যুব সদস্য"
                "FOUNDER" -> "প্রতিষ্ঠাতা সদস্য"
                else -> "সাধারণ সদস্য"
            }
            notifySuperAdmin(
                actorUid = uid,
                title = if (isResubmission) "সদস্য ফর্ম পুনরায় জমা হয়েছে" else "নতুন সদস্য নিবন্ধন ফর্ম জমা হয়েছে",
                body = "${member.fullName.trim()} ($catLabel • ${member.phone.trim()}) সদস্য ফর্ম জমা দিয়েছেন। অনুমোদনের জন্য Users ট্যাব দেখুন।",
                category = "IMPORTANT"
            )
            Result.success(memberDocRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private val validBloodGroups = setOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-", "UNKNOWN")
    private val validMemberCategories = setOf("LIFETIME", "GENERAL", "PATRON", "YOUTH", "FOUNDER")

    private fun sanitizeBloodGroup(raw: String?): String =
        raw?.trim()?.uppercase()?.takeIf { it in validBloodGroups } ?: "O+"

    private fun sanitizeCategory(raw: String?): String =
        raw?.trim()?.uppercase()?.takeIf { it in validMemberCategories } ?: "GENERAL"

    suspend fun reviewMemberRegistration(
        targetUid: String,
        memberId: String,
        approve: Boolean,
        rejectionReason: String = "",
        suspend: Boolean = false
    ): Result<Unit> {
        val path = "users/$targetUid"
        if (SuperAdminConfig.isSuperAdmin(targetUid) && (!approve || suspend)) {
            return Result.failure(IllegalArgumentException("Super Admin account cannot be suspended or rejected."))
        }
        val cleanReason = rejectionReason.trim()
        if (!approve && !suspend) {
            require(cleanReason.length >= 3) { "প্রত্যাখ্যানের স্পষ্ট কারণ লিখুন (কমপক্ষে ৩ অক্ষর)।" }
        }
        return try {
            val actorUid = requireUserId()
            val newApproval = when {
                suspend -> "APPROVED"
                approve -> "APPROVED"
                else -> "REJECTED"
            }
            val newAccountStatus = if (suspend) "SUSPENDED" else "ACTIVE"
            val newMemberStatus = when {
                suspend -> "SUSPENDED"
                approve -> "ACTIVE"
                else -> "INACTIVE"
            }
            val reasonToSave = if (approve && !suspend) "" else cleanReason

            val userRef = db.collection("users").document(targetUid)
            val userSnap = userRef.get().await()
            val resolvedMemberId = memberId.ifBlank {
                db.collection("members").whereEqualTo("userId", targetUid).get().await()
                    .documents.firstOrNull()?.id.orEmpty()
            }

            if (userSnap.exists()) {
                val userUpdates = mutableMapOf<String, Any>(
                    "accountStatus" to newAccountStatus,
                    "rejectionReason" to reasonToSave,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!suspend) {
                    userUpdates["approvalStatus"] = newApproval
                    if (approve) {
                        userUpdates["registrationCompleted"] = true
                    }
                }
                userRef.update(userUpdates).await()
            }

            if (resolvedMemberId.isNotBlank()) {
                val memberRef = db.collection("members").document(resolvedMemberId)
                val existingMemberSnap = memberRef.get().await()
                val memberUpdates = mutableMapOf<String, Any>(
                    "status" to newMemberStatus,
                    "rejectionReason" to reasonToSave,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!suspend) {
                    memberUpdates["approvalStatus"] = newApproval
                }
                if (existingMemberSnap.getString("membershipNumber").isNullOrBlank()) {
                    memberUpdates["membershipNumber"] = "OS-${SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date())}-${(1000..9999).random()}"
                }
                if (existingMemberSnap.getString("qrToken").isNullOrBlank()) {
                    memberUpdates["qrToken"] = UUID.randomUUID().toString().take(12)
                }
                val safeBlood = sanitizeBloodGroup(existingMemberSnap.getString("bloodGroup"))
                if (existingMemberSnap.getString("bloodGroup") != safeBlood) {
                    memberUpdates["bloodGroup"] = safeBlood
                }
                val safeCategory = sanitizeCategory(existingMemberSnap.getString("category"))
                if (existingMemberSnap.getString("category") != safeCategory) {
                    memberUpdates["category"] = safeCategory
                }
                val existingPhone = existingMemberSnap.getString("phone").orEmpty()
                if (existingPhone.length < 5) {
                    val userPhone = userSnap.getString("phone").orEmpty()
                    memberUpdates["phone"] = if (userPhone.length >= 5) userPhone.take(30) else "00000"
                }
                memberRef.update(memberUpdates).await()
                runCatching { syncSingleDirectoryDoc(memberRef.get().await()) }
            } else if (approve && !suspend && userSnap.exists()) {
                val autoMemberRef = db.collection("members").document("mem_$targetUid")
                val fallbackName = userSnap.getString("displayName")?.trim()?.takeIf { it.length >= 2 } ?: "Shiva Sangha Member"
                val rawPhone = userSnap.getString("phone")?.trim().orEmpty()
                val safePhone = if (rawPhone.length >= 5) rawPhone.take(30) else "00000"
                val membershipNo = "OS-${SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date())}-${(1000..9999).random()}"
                val qrToken = UUID.randomUUID().toString().take(12)
                val joinDate = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date())
                val memberPayload = mapOf(
                    "userId" to targetUid,
                    "membershipNumber" to membershipNo,
                    "fullName" to fallbackName.take(120),
                    "fatherName" to "",
                    "motherName" to "",
                    "dateOfBirth" to "",
                    "gender" to "MALE",
                    "bloodGroup" to "O+",
                    "phone" to safePhone,
                    "email" to (userSnap.getString("email") ?: ""),
                    "presentAddress" to "",
                    "permanentAddress" to "",
                    "occupation" to "",
                    "joiningDate" to joinDate,
                    "photoUrl" to (userSnap.getString("photoUrl") ?: ""),
                    "documentType" to "",
                    "documentNumber" to "",
                    "documentImageUrl" to "",
                    "status" to "ACTIVE",
                    "approvalStatus" to "APPROVED",
                    "rejectionReason" to "",
                    "category" to "GENERAL",
                    "emergencyContact" to "",
                    "qrToken" to qrToken,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                autoMemberRef.set(memberPayload).await()
                runCatching { syncSingleDirectoryDoc(autoMemberRef.get().await()) }
            }

            val notifTitle = when {
                suspend -> "Account Suspended"
                approve -> "Registration Approved"
                else -> "Registration Rejected"
            }
            val notifBody = when {
                suspend -> "আপনার শিব সংঘ অ্যাকাউন্টটি সাময়িকভাবে স্থগিত করা হয়েছে।${if (cleanReason.isNotBlank()) " কারণ: $cleanReason" else ""}"
                approve -> "অভিনন্দন! আপনার শিব সংঘ সদস্য নিবন্ধন অনুমোদিত হয়েছে। এখন অ্যাপের সকল সুবিধা ব্যবহার করতে পারবেন।"
                else -> "আপনার সদস্য নিবন্ধনটি অনুমোদিত হয়নি। কারণ: $cleanReason। অনুগ্রহ করে তথ্য সংশোধন করে পুনরায় জমা দিন।"
            }
            runCatching {
                db.collection("notifications").document().set(
                    mapOf(
                        "title" to notifTitle,
                        "body" to notifBody,
                        "category" to if (approve && !suspend) "GENERAL" else "IMPORTANT",
                        "targetType" to "USER",
                        "targetUid" to targetUid,
                        "targetRole" to "",
                        "readByUids" to emptyList<String>(),
                        "sentByUid" to actorUid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            runCatching { recalculateMemberStats() }
            logActivity(
                actorUid,
                when {
                    suspend -> "SUSPEND_USER"
                    approve -> "APPROVE_REGISTRATION"
                    else -> "REJECT_REGISTRATION"
                },
                "users",
                targetUid,
                "approval=$newApproval, account=$newAccountStatus, reason=$reasonToSave"
            )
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
        if (SuperAdminConfig.isSuperAdmin(targetUid) || role == OrgRole.SUPER_ADMIN || role == OrgRole.GENERAL_MEMBER) {
            return Result.failure(IllegalArgumentException("Only delegated admin roles below Super Admin can be assigned."))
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

    fun observePublicDirectory(): Flow<List<PublicMemberProfile>> {
        val uid = auth.currentUser?.uid ?: ""
        if (uid.isBlank()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return db.collection("member_directory")
            .snapshots()
            .map { snap -> snap.toObjects(PublicMemberProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "member_directory")
                throw error
            }
    }

    private suspend fun syncSingleDirectoryDoc(memberSnap: DocumentSnapshot, ownerEditOnly: Boolean = false) {
        if (!memberSnap.exists()) return
        val dirRef = db.collection("member_directory").document(memberSnap.id)
        val dirSnap = runCatching { dirRef.get().await() }.getOrNull()
        val userId = memberSnap.getString("userId")?.takeIf { it.isNotBlank() } ?: return
        val fullName = memberSnap.getString("fullName")?.trim()?.take(120)?.takeIf { it.length >= 2 } ?: return
        val membershipNo = memberSnap.getString("membershipNumber")?.takeIf { it.isNotBlank() } ?: "OS-2026-000"
        val bloodGroup = memberSnap.getString("bloodGroup")?.takeIf { it.isNotBlank() } ?: "O+"
        val category = memberSnap.getString("category")?.takeIf { it.isNotBlank() } ?: "GENERAL"
        val status = memberSnap.getString("status")?.takeIf { it.isNotBlank() } ?: "INACTIVE"
        val approvalStatus = memberSnap.getString("approvalStatus")?.takeIf { it.isNotBlank() } ?: "PENDING"
        val joiningDate = memberSnap.getString("joiningDate") ?: ""
        val photoUrl = memberSnap.getString("photoUrl") ?: ""
        val birthMonthDay = extractBirthMonthDay(memberSnap.getString("dateOfBirth").orEmpty())

        if (dirSnap == null || !dirSnap.exists()) {
            val createPayload = mapOf(
                "userId" to userId,
                "membershipNumber" to membershipNo,
                "fullName" to fullName,
                "bloodGroup" to bloodGroup,
                "photoUrl" to photoUrl,
                "birthMonthDay" to birthMonthDay,
                "category" to category,
                "status" to status,
                "approvalStatus" to approvalStatus,
                "joiningDate" to joiningDate,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            dirRef.set(createPayload).await()
        } else if (ownerEditOnly) {
            dirRef.update(
                mapOf(
                    "fullName" to fullName,
                    "bloodGroup" to bloodGroup,
                    "photoUrl" to photoUrl,
                    "birthMonthDay" to birthMonthDay,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            dirRef.update(
                mapOf(
                    "userId" to userId,
                    "membershipNumber" to membershipNo,
                    "fullName" to fullName,
                    "bloodGroup" to bloodGroup,
                    "photoUrl" to photoUrl,
                    "birthMonthDay" to birthMonthDay,
                    "category" to category,
                    "status" to status,
                    "approvalStatus" to approvalStatus,
                    "joiningDate" to joiningDate,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun syncPublicMemberDirectory(): Result<Int> {
        return try {
            val actorUid = requireUserId()
            val allMembersSnap = db.collection("members").get().await()
            var syncedCount = 0
            allMembersSnap.documents.forEach { doc ->
                runCatching { syncSingleDirectoryDoc(doc) }.onSuccess { syncedCount++ }
            }
            recalculateMemberStats()
            logActivity(actorUid, "SYNC_MEMBER_DIRECTORY", "member_directory", "batch", "Synced $syncedCount directory profiles")
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "member_directory")
            Result.failure(e)
        }
    }

    suspend fun saveMemberProfile(member: MemberProfile, isAdminCreating: Boolean): Result<String> {
        return try {
            val actorUid = requireUserId()
            val targetOwnerUid = member.userId.ifBlank { actorUid }
            val existingOwnSnap = if (member.id.isBlank() && targetOwnerUid == actorUid) {
                runCatching { db.collection("members").whereEqualTo("userId", actorUid).get().await() }.getOrNull()
            } else null
            val existingOwnId = existingOwnSnap?.documents?.firstOrNull()?.id.orEmpty()
            val resolvedDocId = member.id.ifBlank { existingOwnId }
            val isNew = resolvedDocId.isBlank()
            val docRef = if (isNew) {
                if (targetOwnerUid == actorUid && !isAdminCreating) {
                    db.collection("members").document("mem_$actorUid")
                } else {
                    db.collection("members").document()
                }
            } else {
                db.collection("members").document(resolvedDocId)
            }

            val membershipNo = member.membershipNumber.ifBlank {
                "OS-${SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date())}-${(1000..9999).random()}"
            }
            val qrToken = member.qrToken.ifBlank { UUID.randomUUID().toString().take(12) }
            val safeBlood = sanitizeBloodGroup(member.bloodGroup)
            val safeCategory = sanitizeCategory(member.category)
            val safePhone = member.phone.trim().let { if (it.length >= 5) it.take(30) else "00000" }

            if (isNew) {
                val phoneClaimKey = normalizePhoneKey(member.phone)
                if (phoneClaimKey != null) {
                    val pSnap = runCatching { db.collection("identity_claims").document(phoneClaimKey).get().await() }.getOrNull()
                    if (pSnap != null && pSnap.exists() && pSnap.getString("ownerUid") != targetOwnerUid) {
                        throw IllegalStateException("এই মোবাইল নম্বরটি ইতিমধ্যে অন্য সদস্যের নামে নিবন্ধিত।")
                    }
                }
                val ownerAlreadyApproved = if (!isAdminCreating && targetOwnerUid == actorUid) {
                    val uSnap = runCatching { db.collection("users").document(actorUid).get().await() }.getOrNull()
                    uSnap?.getString("approvalStatus") == "APPROVED" && uSnap.getString("accountStatus") == "ACTIVE"
                } else false

                val initialStatus = when {
                    isAdminCreating -> member.status
                    ownerAlreadyApproved -> "ACTIVE"
                    else -> "INACTIVE"
                }
                val initialApproval = when {
                    isAdminCreating -> member.approvalStatus
                    ownerAlreadyApproved -> "APPROVED"
                    else -> "PENDING"
                }

                val payload = mapOf(
                    "userId" to targetOwnerUid,
                    "membershipNumber" to membershipNo,
                    "fullName" to member.fullName.trim(),
                    "fatherName" to member.fatherName.trim(),
                    "motherName" to member.motherName.trim(),
                    "dateOfBirth" to member.dateOfBirth.trim(),
                    "gender" to member.gender,
                    "bloodGroup" to safeBlood,
                    "phone" to safePhone,
                    "email" to member.email.trim(),
                    "presentAddress" to member.presentAddress.trim(),
                    "permanentAddress" to member.permanentAddress.trim(),
                    "occupation" to member.occupation.trim(),
                    "joiningDate" to member.joiningDate.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).format(Date()) },
                    "photoUrl" to member.photoUrl,
                    "documentType" to member.documentType,
                    "documentNumber" to member.documentNumber.trim(),
                    "documentImageUrl" to member.documentImageUrl,
                    "status" to initialStatus,
                    "approvalStatus" to initialApproval,
                    "rejectionReason" to member.rejectionReason.trim(),
                    "category" to if (isAdminCreating || initialApproval == "PENDING") safeCategory else "GENERAL",
                    "emergencyContact" to member.emergencyContact.trim(),
                    "qrToken" to qrToken,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                runCatching { syncSingleDirectoryDoc(docRef.get().await()) }
                if (targetOwnerUid == actorUid) {
                    val userUpdates = mutableMapOf<String, Any>(
                        "displayName" to member.fullName.trim().take(100),
                        "phone" to safePhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (member.photoUrl.isNotBlank() && member.photoUrl.length <= 350_000) {
                        userUpdates["photoUrl"] = member.photoUrl
                    }
                    runCatching { db.collection("users").document(actorUid).update(userUpdates).await() }
                }
                if (isAdminCreating || ownerAlreadyApproved) {
                    runCatching { recalculateMemberStats() }
                }
                logActivity(actorUid, "REGISTER_MEMBER", "members", docRef.id, "Member ${member.fullName}")
            } else {
                val updates = mutableMapOf<String, Any>(
                    "fullName" to member.fullName.trim(),
                    "fatherName" to member.fatherName.trim(),
                    "motherName" to member.motherName.trim(),
                    "dateOfBirth" to member.dateOfBirth.trim(),
                    "gender" to member.gender,
                    "bloodGroup" to safeBlood,
                    "phone" to safePhone,
                    "email" to member.email.trim(),
                    "presentAddress" to member.presentAddress.trim(),
                    "permanentAddress" to member.permanentAddress.trim(),
                    "occupation" to member.occupation.trim(),
                    "photoUrl" to member.photoUrl,
                    "emergencyContact" to member.emergencyContact.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (member.documentNumber.isNotBlank()) {
                    updates["documentType"] = member.documentType
                    updates["documentNumber"] = member.documentNumber.trim()
                }
                if (member.documentImageUrl.isNotBlank()) {
                    updates["documentImageUrl"] = member.documentImageUrl
                }
                if (isAdminCreating) {
                    updates["category"] = safeCategory
                    updates["status"] = member.status
                    updates["approvalStatus"] = member.approvalStatus
                    updates["rejectionReason"] = member.rejectionReason.trim()
                    if (member.qrToken.isBlank()) {
                        updates["qrToken"] = qrToken
                    }
                }
                docRef.update(updates).await()
                runCatching { syncSingleDirectoryDoc(docRef.get().await(), ownerEditOnly = !isAdminCreating) }
                if (targetOwnerUid == actorUid) {
                    val userUpdates = mutableMapOf<String, Any>(
                        "displayName" to member.fullName.trim().take(100),
                        "phone" to safePhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (member.photoUrl.isNotBlank() && member.photoUrl.length <= 350_000) {
                        userUpdates["photoUrl"] = member.photoUrl
                    }
                    runCatching { db.collection("users").document(actorUid).update(userUpdates).await() }
                }
                if (isAdminCreating) {
                    runCatching { recalculateMemberStats() }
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
            val memberRef = db.collection("members").document(memberId)
            val snap = memberRef.get().await()
            val updates = mutableMapOf<String, Any>(
                "approvalStatus" to approvalStatus,
                "status" to memberStatus,
                "rejectionReason" to if (approvalStatus == "APPROVED") "" else snap.getString("rejectionReason").orEmpty(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.getString("membershipNumber").isNullOrBlank()) {
                updates["membershipNumber"] = "OS-${SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date())}-${(1000..9999).random()}"
            }
            if (snap.getString("qrToken").isNullOrBlank()) {
                updates["qrToken"] = UUID.randomUUID().toString().take(12)
            }
            val safeBlood = sanitizeBloodGroup(snap.getString("bloodGroup"))
            if (snap.getString("bloodGroup") != safeBlood) {
                updates["bloodGroup"] = safeBlood
            }
            val safeCategory = sanitizeCategory(snap.getString("category"))
            if (snap.getString("category") != safeCategory) {
                updates["category"] = safeCategory
            }
            if (snap.getString("phone").orEmpty().length < 5) {
                updates["phone"] = "00000"
            }
            memberRef.update(updates).await()
            runCatching { syncSingleDirectoryDoc(memberRef.get().await()) }
            if (targetUserUid.isNotBlank() && !SuperAdminConfig.isSuperAdmin(targetUserUid)) {
                val uSnap = db.collection("users").document(targetUserUid).get().await()
                if (uSnap.exists()) {
                    val userUpdates = mutableMapOf<String, Any>(
                        "approvalStatus" to approvalStatus,
                        "accountStatus" to if (memberStatus == "SUSPENDED") "SUSPENDED" else "ACTIVE",
                        "rejectionReason" to if (approvalStatus == "APPROVED") "" else uSnap.getString("rejectionReason").orEmpty(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (approvalStatus == "APPROVED") {
                        userUpdates["registrationCompleted"] = true
                    }
                    db.collection("users").document(targetUserUid).update(userUpdates).await()
                }
                if (approvalStatus == "APPROVED" && memberStatus == "ACTIVE") {
                    runCatching {
                        db.collection("notifications").document().set(
                            mapOf(
                                "title" to "Registration Approved",
                                "body" to "অভিনন্দন! আপনার শিব সংঘ সদস্য নিবন্ধন অনুমোদিত হয়েছে।",
                                "category" to "GENERAL",
                                "targetType" to "USER",
                                "targetUid" to targetUserUid,
                                "targetRole" to "",
                                "readByUids" to emptyList<String>(),
                                "sentByUid" to actorUid,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            runCatching { recalculateMemberStats() }
            logActivity(actorUid, "MEMBER_APPROVAL", "members", memberId, "approval=$approvalStatus, status=$memberStatus")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyMemberByQr(
        memberId: String,
        membershipNumber: String,
        qrToken: String
    ): Result<com.example.model.VerifiedMemberCardResult?> {
        val path = if (memberId.isNotBlank()) "member_directory/$memberId" else "member_directory"
        return try {
            requireUserId()
            // 1. Try private members profile when permitted (admin or own profile)
            var privateMember: MemberProfile? = null
            if (memberId.isNotBlank()) {
                privateMember = runCatching {
                    db.collection("members").document(memberId).get().await()
                        .toObject(MemberProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.getOrNull()
            }
            if (privateMember == null && membershipNumber.isNotBlank()) {
                privateMember = runCatching {
                    db.collection("members")
                        .whereEqualTo("membershipNumber", membershipNumber)
                        .limit(1)
                        .get()
                        .await()
                        .toObjects(MemberProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }.getOrNull()
            }

            if (privateMember != null) {
                val tokenValid = qrToken.isBlank() || privateMember.qrToken.isBlank() || privateMember.qrToken == qrToken
                val numValid = membershipNumber.isBlank() || privateMember.membershipNumber.equals(membershipNumber, ignoreCase = true)
                if (tokenValid && numValid) {
                    val pub = PublicMemberProfile(
                        id = privateMember.id,
                        userId = privateMember.userId,
                        membershipNumber = privateMember.membershipNumber,
                        fullName = privateMember.fullName,
                        bloodGroup = privateMember.bloodGroup,
                        photoUrl = privateMember.photoUrl,
                        birthMonthDay = extractBirthMonthDay(privateMember.dateOfBirth),
                        category = privateMember.category,
                        status = privateMember.status,
                        approvalStatus = privateMember.approvalStatus,
                        joiningDate = privateMember.joiningDate
                    )
                    return Result.success(
                        com.example.model.VerifiedMemberCardResult(
                            publicProfile = pub,
                            privateProfile = privateMember
                        )
                    )
                }
            }

            // 2. Fallback to privacy-safe member_directory (readable by every approved member)
            var dirMember: PublicMemberProfile? = null
            if (memberId.isNotBlank()) {
                dirMember = runCatching {
                    db.collection("member_directory").document(memberId).get().await()
                        .toObject(PublicMemberProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }.getOrNull()
            }
            if (dirMember == null && membershipNumber.isNotBlank()) {
                dirMember = runCatching {
                    db.collection("member_directory")
                        .whereEqualTo("membershipNumber", membershipNumber)
                        .limit(1)
                        .get()
                        .await()
                        .toObjects(PublicMemberProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .firstOrNull()
                }.getOrNull()
            }

            if (dirMember != null) {
                val numValid = membershipNumber.isBlank() || dirMember.membershipNumber.equals(membershipNumber, ignoreCase = true)
                if (numValid && dirMember.approvalStatus == "APPROVED") {
                    return Result.success(
                        com.example.model.VerifiedMemberCardResult(
                            publicProfile = dirMember,
                            privateProfile = null
                        )
                    )
                }
            }

            Result.success(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun recalculateMemberStats() {
        try {
            val allMembers = db.collection("members").get().await()
                .toObjects(MemberProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val allUsers = runCatching {
                db.collection("users").get().await()
                    .toObjects(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrDefault(emptyList())

            val total = maxOf(allMembers.size, allUsers.count { it.registrationCompleted }).toLong()
            val approved = allMembers.count { it.approvalStatus == "APPROVED" }.toLong()
            val active = allMembers.count { it.status == "ACTIVE" && it.approvalStatus == "APPROVED" }.toLong()
            val pending = if (allUsers.isNotEmpty()) {
                allUsers.count { it.registrationCompleted && it.approvalStatus == "PENDING" }.toLong()
            } else {
                allMembers.count { it.approvalStatus == "PENDING" }.toLong()
            }
            val rejected = if (allUsers.isNotEmpty()) {
                allUsers.count { it.approvalStatus == "REJECTED" }.toLong()
            } else {
                allMembers.count { it.approvalStatus == "REJECTED" }.toLong()
            }
            db.collection("app_config").document("dashboard_stats").set(
                mapOf(
                    "configType" to "DASHBOARD_STATS",
                    "totalMembers" to total,
                    "activeMembers" to active,
                    "approvedMembers" to approved,
                    "pendingMembers" to pending,
                    "rejectedMembers" to rejected,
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

    suspend fun notifySuperAdmin(
        actorUid: String,
        title: String,
        body: String,
        category: String = "IMPORTANT"
    ) {
        val targetUid = SuperAdminConfig.SUPER_ADMIN_UID.trim()
        if (targetUid.isBlank() || actorUid == targetUid) return
        val safeCategory = if (category in setOf("GENERAL", "IMPORTANT", "EMERGENCY", "FESTIVAL", "MEETING")) {
            category
        } else {
            "IMPORTANT"
        }
        runCatching {
            db.collection("notifications").document().set(
                mapOf(
                    "title" to title.trim().take(200),
                    "body" to body.trim().take(1000),
                    "category" to safeCategory,
                    "targetType" to "USER",
                    "targetUid" to targetUid,
                    "targetRole" to "",
                    "readByUids" to emptyList<String>(),
                    "sentByUid" to actorUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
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

    companion object {
        private val bnDigitsMap = mapOf(
            '০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4',
            '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9'
        )

        fun normalizeAsciiDigits(raw: String): String =
            raw.map { bnDigitsMap[it] ?: it }.joinToString("")

        fun extractBirthMonthDay(rawDob: String): String {
            val cleaned = normalizeAsciiDigits(rawDob).trim()
            if (cleaned.isBlank()) return ""

            // Try numeric split formats: YYYY-MM-DD, DD-MM-YYYY, DD/MM/YYYY, YYYY/MM/DD, DD.MM.YYYY
            val parts = cleaned.split('-', '/', '.', ' ')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (parts.size == 3 && parts.all { p -> p.all { it.isDigit() } }) {
                val p0 = parts[0].toIntOrNull()
                val p1 = parts[1].toIntOrNull()
                val p2 = parts[2].toIntOrNull()
                if (p0 != null && p1 != null && p2 != null) {
                    val (month, day) = when {
                        parts[0].length == 4 -> p1 to p2 // YYYY-MM-DD
                        parts[2].length == 4 -> p1 to p0 // DD-MM-YYYY
                        p0 > 12 -> p1 to p0
                        else -> p1 to p0
                    }
                    if (month in 1..12 && day in 1..31) {
                        return "%02d-%02d".format(month, day)
                    }
                }
            } else if (parts.size == 2 && parts.all { p -> p.all { it.isDigit() } }) {
                val d = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                if (d != null && m != null && m in 1..12 && d in 1..31) {
                    return "%02d-%02d".format(m, d)
                }
            }

            // Fallback text month parsers (e.g., 05 Dec 1996, Dec 05, 1996)
            val patterns = listOf("dd MMM yyyy", "d MMM yyyy", "dd MMMM yyyy", "d MMMM yyyy", "MMM dd yyyy", "MMM dd, yyyy", "yyyy MMM dd")
            for (pat in patterns) {
                val parsed = runCatching {
                    SimpleDateFormat(pat, Locale.ENGLISH).apply { isLenient = false }.parse(cleaned)
                }.getOrNull()
                if (parsed != null) {
                    return SimpleDateFormat("MM-dd", Locale.ENGLISH).format(parsed)
                }
            }
            return ""
        }
    }
}
