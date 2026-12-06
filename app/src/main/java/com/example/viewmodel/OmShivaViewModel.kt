package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.config.SuperAdminConfig
import com.example.data.CommunityAndOpsRepository
import com.example.data.CoreOrgRepository
import com.example.data.EffectiveAppUpdate
import com.example.data.FinanceAndEventsRepository
import com.example.data.GitHubReleaseInfo
import com.example.data.GitHubUpdateChecker
import com.example.data.MonthlyChandaRepository
import com.example.data.PreferencesManager
import com.example.data.SmartApkUpdater
import com.example.data.UpdateDownloadState
import com.example.localization.AppLang
import com.example.model.ActivityLog
import com.example.model.Administrator
import com.example.model.AppConfigDoc
import com.example.model.AppVersion
import com.example.model.AreaCampaign
import com.example.model.AreaCollectionEntry
import com.example.model.BackupRecord
import com.example.model.BloodDonor
import com.example.model.Committee
import com.example.model.CommitteeMember
import com.example.model.Complaint
import com.example.model.DonationRecord
import com.example.model.FinanceExpense
import com.example.model.FinanceIncome
import com.example.model.FundAccount
import com.example.model.GalleryAlbum
import com.example.model.GalleryMedia
import com.example.model.LedgerTransaction
import com.example.model.Meeting
import com.example.model.MeetingMinute
import com.example.model.MemberProfile
import com.example.model.MonthlyChandaRecord
import com.example.model.Notice
import com.example.model.NotificationItem
import com.example.model.OrgPermission
import com.example.model.OrgRole
import com.example.model.PaymentSettingsDoc
import com.example.model.Poll
import com.example.model.PollVote
import com.example.model.PublicMemberProfile
import com.example.model.ReligiousEvent
import com.example.model.SpecialDayGreeting
import com.example.model.Suggestion
import com.example.model.UserAccount
import com.example.model.WelfareApplication
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.messaging.messaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class AccessContext(
    val uid: String = "",
    val isSuperAdmin: Boolean = false,
    val role: OrgRole = OrgRole.GENERAL_MEMBER,
    val permissions: Set<String> = emptySet(),
    val userAccount: UserAccount? = null
) {
    fun has(perm: OrgPermission): Boolean = isSuperAdmin || permissions.contains(perm.code)
    val isAnyAdmin: Boolean get() = isSuperAdmin || (role != OrgRole.GENERAL_MEMBER && permissions.isNotEmpty())
    val isApprovedMemberAccess: Boolean
        get() = isSuperAdmin || isAnyAdmin ||
            (userAccount?.registrationCompleted == true &&
             userAccount.approvalStatus == "APPROVED" &&
             userAccount.accountStatus == "ACTIVE")
}

@OptIn(ExperimentalCoroutinesApi::class)
class OmShivaViewModel(
    private val coreRepo: CoreOrgRepository,
    private val financeRepo: FinanceAndEventsRepository,
    private val monthlyChandaRepo: MonthlyChandaRepository,
    private val communityRepo: CommunityAndOpsRepository,
    private val prefs: PreferencesManager,
    val currentUserId: String
) : ViewModel() {

    companion object {
        const val DEFAULT_GITHUB_REPO = "anikdeb163/Om-shiva"
    }

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _githubRelease = MutableStateFlow<GitHubReleaseInfo?>(null)
    val githubRelease: StateFlow<GitHubReleaseInfo?> = _githubRelease.asStateFlow()

    private val _githubCheckError = MutableStateFlow<String?>(null)
    val githubCheckError: StateFlow<String?> = _githubCheckError.asStateFlow()

    private val _lastExportedBackupFile = MutableStateFlow<java.io.File?>(null)
    val lastExportedBackupFile: StateFlow<java.io.File?> = _lastExportedBackupFile.asStateFlow()

    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()

    val language: StateFlow<AppLang> = prefs.languageFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AppLang.BN
    )

    val notificationsEnabled: StateFlow<Boolean> = prefs.notificationsEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = true
    )

    private fun <T> Flow<T>.toSafeUiState(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("OmShivaVM", "Stream error in $tag", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private fun <T> Flow<T>.toSafeList(defaultValue: T, tag: String): StateFlow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w("OmShivaVM", "List stream error in $tag", firestoreError ?: error)
            emit(defaultValue)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = defaultValue
        )

    val currentUserAccount: StateFlow<UserAccount?> =
        coreRepo.observeCurrentUser(currentUserId).toSafeList(null, "currentUser")

    val currentAdmin: StateFlow<Administrator?> =
        coreRepo.observeCurrentAdmin(currentUserId).toSafeList(null, "currentAdmin")

    val accessContext: StateFlow<AccessContext> = combine(
        currentUserAccount,
        currentAdmin
    ) { account, admin ->
        val superAdmin = SuperAdminConfig.isSuperAdmin(currentUserId)
        when {
            superAdmin -> AccessContext(
                uid = currentUserId,
                isSuperAdmin = true,
                role = OrgRole.SUPER_ADMIN,
                permissions = OrgPermission.entries.map { it.code }.toSet(),
                userAccount = account
            )
            admin != null && admin.active -> AccessContext(
                uid = currentUserId,
                isSuperAdmin = false,
                role = OrgRole.fromCode(admin.role),
                permissions = admin.permissions.toSet(),
                userAccount = account
            )
            else -> AccessContext(
                uid = currentUserId,
                isSuperAdmin = false,
                role = OrgRole.GENERAL_MEMBER,
                permissions = emptySet(),
                userAccount = account
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AccessContext(
            uid = currentUserId,
            isSuperAdmin = SuperAdminConfig.isSuperAdmin(currentUserId),
            role = if (SuperAdminConfig.isSuperAdmin(currentUserId)) OrgRole.SUPER_ADMIN else OrgRole.GENERAL_MEMBER,
            permissions = if (SuperAdminConfig.isSuperAdmin(currentUserId)) OrgPermission.entries.map { it.code }.toSet() else emptySet()
        )
    )

    val dashboardStats: StateFlow<AppConfigDoc?> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(null)
            else coreRepo.observeDashboardStats()
        }.toSafeList(null, "dashboardStats")

    val orgInfo: StateFlow<AppConfigDoc?> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(null)
            else coreRepo.observeOrgInfo()
        }.toSafeList(null, "orgInfo")

    val membersState: StateFlow<UiState<List<MemberProfile>>> =
        accessContext.flatMapLatest { ctx ->
            coreRepo.observeMembers(
                canManageAll = ctx.has(OrgPermission.MANAGE_MEMBERS) || ctx.has(OrgPermission.APPROVE_MEMBERS),
                uid = currentUserId
            )
        }.toSafeUiState("members")

    val publicDirectoryMembers: StateFlow<UiState<List<PublicMemberProfile>>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else coreRepo.observePublicDirectory()
        }.toSafeUiState("memberDirectory")

    val allUsers: StateFlow<List<UserAccount>> =
        accessContext.flatMapLatest { ctx ->
            coreRepo.observeAllUsers(
                ctx.has(OrgPermission.MANAGE_MEMBERS) ||
                    ctx.has(OrgPermission.APPROVE_MEMBERS) ||
                    ctx.has(OrgPermission.MANAGE_SETTINGS)
            )
        }.toSafeList(emptyList(), "allUsers")

    val administrators: StateFlow<List<Administrator>> =
        accessContext.flatMapLatest { ctx ->
            coreRepo.observeAdministrators(ctx.isSuperAdmin || ctx.has(OrgPermission.MANAGE_SETTINGS))
        }.toSafeList(emptyList(), "administrators")

    val committees: StateFlow<List<Committee>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else coreRepo.observeCommittees()
        }.toSafeList(emptyList(), "committees")

    val committeeMembers: StateFlow<List<CommitteeMember>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else coreRepo.observeCommitteeMembers()
        }.toSafeList(emptyList(), "committeeMembers")

    val funds: StateFlow<List<FundAccount>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeFunds()
        }.toSafeList(emptyList(), "funds")

    val incomeList: StateFlow<List<FinanceIncome>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeIncome(
                canManageFinance = ctx.has(OrgPermission.MANAGE_FINANCE) || ctx.has(OrgPermission.APPROVE_TRANSACTIONS),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "income")

    val expenseList: StateFlow<List<FinanceExpense>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeExpenses(
                canManageFinance = ctx.has(OrgPermission.MANAGE_FINANCE) || ctx.has(OrgPermission.APPROVE_TRANSACTIONS)
            )
        }.toSafeList(emptyList(), "expenses")

    val donations: StateFlow<List<DonationRecord>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeDonations(
                canManageDonations = ctx.has(OrgPermission.MANAGE_DONATIONS) || ctx.has(OrgPermission.MANAGE_FINANCE),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "donations")

    val transactions: StateFlow<List<LedgerTransaction>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeTransactions(
                canManageFinance = ctx.has(OrgPermission.MANAGE_FINANCE) || ctx.has(OrgPermission.APPROVE_TRANSACTIONS),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "transactions")

    val paymentSettings: StateFlow<PaymentSettingsDoc?> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(null)
            else monthlyChandaRepo.observePaymentSettings()
        }.toSafeList(null, "paymentSettings")

    val monthlyChandaList: StateFlow<List<MonthlyChandaRecord>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else monthlyChandaRepo.observeMonthlyChanda(
                canManageAll = ctx.has(OrgPermission.MANAGE_FINANCE) ||
                    ctx.has(OrgPermission.APPROVE_TRANSACTIONS) ||
                    ctx.has(OrgPermission.MANAGE_DONATIONS),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "monthlyChanda")

    val areaCampaigns: StateFlow<List<AreaCampaign>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeAreaCampaigns()
        }.toSafeList(emptyList(), "areaCampaigns")

    val areaCollections: StateFlow<List<AreaCollectionEntry>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeAreaCollections(
                canManage = ctx.has(OrgPermission.MANAGE_FINANCE) ||
                    ctx.has(OrgPermission.MANAGE_DONATIONS) ||
                    ctx.has(OrgPermission.APPROVE_TRANSACTIONS)
            )
        }.toSafeList(emptyList(), "areaCollections")

    val events: StateFlow<List<ReligiousEvent>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeEvents()
        }.toSafeList(emptyList(), "events")

    val specialDays: StateFlow<List<SpecialDayGreeting>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeSpecialDays()
        }.toSafeList(emptyList(), "specialDays")

    val meetings: StateFlow<List<Meeting>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeMeetings()
        }.toSafeList(emptyList(), "meetings")

    val notices: StateFlow<List<Notice>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeNotices()
        }.toSafeList(emptyList(), "notices")

    val notifications: StateFlow<List<NotificationItem>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else financeRepo.observeNotifications(
                canManageAll = ctx.has(OrgPermission.MANAGE_NOTIFICATIONS),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "notifications")

    val albums: StateFlow<List<GalleryAlbum>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else communityRepo.observeAlbums()
        }.toSafeList(emptyList(), "albums")

    val galleryMedia: StateFlow<List<GalleryMedia>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else communityRepo.observeGalleryMedia()
        }.toSafeList(emptyList(), "galleryMedia")

    val welfareApplications: StateFlow<List<WelfareApplication>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else communityRepo.observeWelfareApplications(
                canManageWelfare = ctx.has(OrgPermission.MANAGE_WELFARE),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "welfare")

    val bloodDonors: StateFlow<List<BloodDonor>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else communityRepo.observeBloodDonors(
                canViewAll = ctx.has(OrgPermission.MANAGE_MEMBERS) || ctx.has(OrgPermission.MANAGE_WELFARE),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "bloodDonors")

    val polls: StateFlow<List<Poll>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else communityRepo.observePolls()
        }.toSafeList(emptyList(), "polls")

    val userPollVotes: StateFlow<List<PollVote>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else communityRepo.observeUserPollVotes(currentUserId)
        }.toSafeList(emptyList(), "pollVotes")

    val complaints: StateFlow<List<Complaint>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else communityRepo.observeComplaints(ctx.has(OrgPermission.MANAGE_COMPLAINTS), currentUserId)
        }.toSafeList(emptyList(), "complaints")

    val suggestions: StateFlow<List<Suggestion>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else communityRepo.observeSuggestions(ctx.has(OrgPermission.MANAGE_COMPLAINTS), currentUserId)
        }.toSafeList(emptyList(), "suggestions")

    val activityLogs: StateFlow<List<ActivityLog>> =
        accessContext.flatMapLatest { ctx ->
            coreRepo.observeActivityLogs(ctx.has(OrgPermission.VIEW_AUDIT_LOGS))
        }.toSafeList(emptyList(), "activityLogs")

    val appVersions: StateFlow<List<AppVersion>> =
        accessContext.flatMapLatest { ctx ->
            if (!ctx.isApprovedMemberAccess) flowOf(emptyList())
            else communityRepo.observeAppVersions()
        }.toSafeList(emptyList(), "appVersions")

    val backups: StateFlow<List<BackupRecord>> =
        accessContext.flatMapLatest { ctx ->
            communityRepo.observeBackups(ctx.has(OrgPermission.MANAGE_BACKUPS))
        }.toSafeList(emptyList(), "backups")

    private var lastAutoCheckedRepo: String = ""
    private var reconciledFinesOnce: Boolean = false
    private var syncedDirectoryOnce: Boolean = false

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == currentUserId) {
                coreRepo.ensureUserAccount(user, language.value.code)
            }
        }
        viewModelScope.launch {
            combine(accessContext, orgInfo) { ctx, info -> ctx to info }
                .collect { (ctx, info) ->
                    if (ctx.isApprovedMemberAccess) {
                        val repo = info?.githubRepo?.trim()
                            ?.takeIf { it.contains("/") }
                            ?: DEFAULT_GITHUB_REPO
                        if (repo != lastAutoCheckedRepo) {
                            lastAutoCheckedRepo = repo
                            checkGitHubLatestRelease(repo, silent = true)
                        }
                    }
                }
        }
        viewModelScope.launch {
            accessContext.collect { ctx ->
                val canSyncDir = ctx.isApprovedMemberAccess &&
                    (ctx.has(OrgPermission.MANAGE_MEMBERS) || ctx.has(OrgPermission.APPROVE_MEMBERS))
                if (canSyncDir && !syncedDirectoryOnce) {
                    syncedDirectoryOnce = true
                    runCatching { coreRepo.syncPublicMemberDirectory() }
                }
            }
        }
        viewModelScope.launch {
            combine(accessContext, monthlyChandaList) { ctx, recs -> ctx to recs }
                .collect { (ctx, recs) ->
                    val canReconcile = ctx.isApprovedMemberAccess && (
                        ctx.has(OrgPermission.MANAGE_FINANCE) ||
                            ctx.has(OrgPermission.APPROVE_TRANSACTIONS) ||
                            ctx.has(OrgPermission.MANAGE_DONATIONS)
                        )
                    if (canReconcile && recs.isNotEmpty() && !reconciledFinesOnce) {
                        reconciledFinesOnce = true
                        monthlyChandaRepo.reconcileOverdueFinesAndReminders(
                            records = recs,
                            settings = paymentSettings.value,
                            isAdmin = true
                        )
                    }
                }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    fun showMessage(msg: String) {
        _actionMessage.value = msg
    }

    fun setLanguage(lang: AppLang) {
        viewModelScope.launch {
            prefs.setLanguage(lang)
            coreRepo.updateOwnPreferences(lang.code, notificationsEnabled.value)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setNotificationsEnabled(enabled)
            coreRepo.updateOwnPreferences(language.value.code, enabled)
            syncFcmTopics(enabled, accessContext.value.isSuperAdmin)
        }
    }

    private fun runAction(successMessage: String, block: suspend () -> Result<Any?>) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = block()
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { successMessage },
                onFailure = { it.localizedMessage ?: "Operation failed" }
            )
        }
    }

    fun saveMember(member: MemberProfile, photoUri: Uri?) {
        val ctx = accessContext.value
        val isAdminCreating = ctx.has(OrgPermission.MANAGE_MEMBERS)
        viewModelScope.launch {
            _isBusy.value = true
            var finalPhoto = member.photoUrl
            if (photoUri != null) {
                val up = communityRepo.prepareFirestoreImage("members", photoUri)
                if (up.isFailure) {
                    _isBusy.value = false
                    _actionMessage.value = "Photo error: ${up.exceptionOrNull()?.localizedMessage ?: "Failed to process image"}"
                    return@launch
                }
                finalPhoto = up.getOrNull().orEmpty()
            }
            val res = coreRepo.saveMemberProfile(member.copy(photoUrl = finalPhoto), isAdminCreating)
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "Member saved successfully" },
                onFailure = { it.localizedMessage ?: "Failed to save member" }
            )
        }
    }

    fun refreshAccountState() {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == currentUserId) {
                runCatching { user.reload().await() }
                coreRepo.ensureUserAccount(user, language.value.code)
            }
        }
    }

    fun syncLinkedAccount() {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser ?: return@launch
            val res = coreRepo.syncAuthProvidersAfterLink(user)
            _actionMessage.value = res.fold(
                onSuccess = { "অ্যাকাউন্ট সফলভাবে সংযুক্ত (Link) করা হয়েছে।" },
                onFailure = { it.localizedMessage ?: "Failed to sync linked provider" }
            )
        }
    }

    fun submitRegistration(
        member: MemberProfile,
        memberPhotoUri: Uri?,
        docPhotoUri: Uri?,
        isResubmission: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            var finalPhoto = member.photoUrl
            if (memberPhotoUri != null) {
                val up = communityRepo.prepareFirestoreImage("members", memberPhotoUri)
                if (up.isFailure) {
                    _isBusy.value = false
                    _actionMessage.value = "Photo error: ${up.exceptionOrNull()?.localizedMessage ?: "Failed to process member photo"}"
                    return@launch
                }
                finalPhoto = up.getOrNull().orEmpty()
            }
            var finalDocPhoto = member.documentImageUrl
            if (docPhotoUri != null) {
                val upDoc = communityRepo.prepareFirestoreImage("documents", docPhotoUri)
                if (upDoc.isFailure) {
                    _isBusy.value = false
                    _actionMessage.value = "Document photo error: ${upDoc.exceptionOrNull()?.localizedMessage ?: "Failed to process document"}"
                    return@launch
                }
                finalDocPhoto = upDoc.getOrNull().orEmpty()
            }
            val res = coreRepo.submitMemberRegistration(
                member.copy(photoUrl = finalPhoto, documentImageUrl = finalDocPhoto),
                isResubmission = isResubmission
            )
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "নিবন্ধন তথ্য জমা হয়েছে। অ্যাডমিন অনুমোদনের পর অ্যাপে প্রবেশ করতে পারবেন।" },
                onFailure = { it.localizedMessage ?: "Registration submission failed" }
            )
        }
    }

    fun reviewRegistration(
        targetUid: String,
        memberId: String,
        approve: Boolean,
        rejectionReason: String = "",
        suspend: Boolean = false
    ) {
        val msg = when {
            suspend -> "অ্যাকাউন্ট স্থগিত করা হয়েছে"
            approve -> "সদস্য নিবন্ধন অনুমোদিত হয়েছে"
            else -> "সদস্য নিবন্ধন বাতিল করা হয়েছে"
        }
        runAction(msg) {
            coreRepo.reviewMemberRegistration(targetUid, memberId, approve, rejectionReason, suspend)
        }
    }

    fun updateMemberApproval(member: MemberProfile, approvalStatus: String, status: String) {
        runAction("Updated member status") {
            coreRepo.updateMemberApprovalAndStatus(member.id, member.userId, approvalStatus, status)
        }
    }

    fun syncDirectoryAndStats() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = coreRepo.syncPublicMemberDirectory()
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { count -> "$count জন সদস্যের ডিরেক্টরি ও পরিসংখ্যান সিঙ্ক হয়েছে" },
                onFailure = { it.localizedMessage ?: "Directory sync failed" }
            )
        }
    }

    suspend fun verifyMemberQr(
        memberId: String,
        membershipNumber: String,
        qrToken: String
    ): Result<com.example.model.VerifiedMemberCardResult?> {
        return coreRepo.verifyMemberByQr(memberId, membershipNumber, qrToken)
    }

    fun updateMyCardPhoto(currentMember: MemberProfile?, photoUri: Uri) {
        val ctx = accessContext.value
        val base = currentMember ?: MemberProfile(
            userId = currentUserId,
            fullName = ctx.userAccount?.displayName?.ifBlank { "Shiva Sangha Member" } ?: "Shiva Sangha Member",
            email = ctx.userAccount?.email.orEmpty(),
            phone = ctx.userAccount?.phone.orEmpty(),
            status = if (ctx.isApprovedMemberAccess) "ACTIVE" else "INACTIVE",
            approvalStatus = if (ctx.isApprovedMemberAccess) "APPROVED" else "PENDING"
        )
        saveMember(base, photoUri)
    }

    fun assignAdminRole(targetUid: String, displayName: String, role: OrgRole, permissions: List<String>, active: Boolean) {
        runAction("Administrator updated") {
            coreRepo.assignAdministrator(targetUid, displayName, role, permissions, active)
        }
    }

    fun removeAdmin(targetUid: String) {
        runAction("Administrator removed") {
            coreRepo.removeAdministrator(targetUid)
        }
    }

    fun updateUserStatus(targetUid: String, accountStatus: String, approvalStatus: String) {
        runAction("User account updated") {
            coreRepo.updateUserAccountStatus(targetUid, accountStatus, approvalStatus)
        }
    }

    fun saveOrgSettings(name: String, phone: String, email: String, address: String, githubRepo: String) {
        runAction("Settings saved") {
            coreRepo.saveOrgInfo(name, phone, email, address, githubRepo)
        }
    }

    fun saveCommittee(committee: Committee) {
        runAction("Committee saved") { coreRepo.saveCommittee(committee) }
    }

    fun addCommitteeMember(committeeId: String, memberId: String, memberName: String, position: String, date: String) {
        runAction("Committee member added") {
            coreRepo.addCommitteeMember(committeeId, memberId, memberName, position, date)
        }
    }

    fun removeCommitteeMember(cmId: String) {
        runAction("Committee member removed") { coreRepo.removeCommitteeMember(cmId) }
    }

    fun createFund(name: String, category: String) {
        runAction("তহবিল তৈরি হয়েছে") { financeRepo.createFund(name, category) }
    }

    fun updateFund(fundId: String, name: String, category: String) {
        runAction("তহবিলের তথ্য হালনাগাদ হয়েছে") { financeRepo.updateFund(fundId, name, category) }
    }

    fun deleteFund(fundId: String) {
        runAction("তহবিল মুছে ফেলা হয়েছে") { financeRepo.deleteFund(fundId) }
    }

    fun recordIncome(
        category: String,
        amount: Double,
        fundId: String,
        description: String,
        memberName: String,
        paymentMethod: String = "CASH",
        transactionId: String = "",
        screenshotUri: Uri? = null
    ) {
        val autoApprove = accessContext.value.has(OrgPermission.APPROVE_TRANSACTIONS)
        viewModelScope.launch {
            _isBusy.value = true
            var finalScreenshot = ""
            if (screenshotUri != null) {
                val up = communityRepo.prepareFirestoreImage("finance_receipts", screenshotUri)
                if (up.isFailure) {
                    _isBusy.value = false
                    _actionMessage.value = "Screenshot error: ${up.exceptionOrNull()?.localizedMessage ?: "Failed to process image"}"
                    return@launch
                }
                finalScreenshot = up.getOrNull().orEmpty()
            }
            val res = financeRepo.recordIncome(
                category = category,
                amount = amount,
                fundId = fundId,
                description = description,
                memberUid = currentUserId,
                memberName = memberName,
                receiptUrl = "",
                paymentMethod = paymentMethod,
                transactionId = transactionId,
                screenshotUrl = finalScreenshot,
                autoApprove = autoApprove
            )
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { if (autoApprove) "আয় খাত সংরক্ষিত হয়েছে" else "আয় ও পেমেন্ট প্রমাণ অনুমোদনের জন্য জমা হয়েছে" },
                onFailure = { it.localizedMessage ?: "Failed to record income" }
            )
        }
    }

    fun updateIncome(
        incomeId: String,
        category: String,
        amount: Double,
        fundId: String,
        description: String,
        paymentMethod: String,
        transactionId: String
    ) {
        runAction("আয় তথ্য হালনাগাদ হয়েছে") {
            financeRepo.updateIncome(incomeId, category, amount, fundId, description, paymentMethod, transactionId)
        }
    }

    fun deleteIncome(incomeId: String) {
        runAction("আয় এন্ট্রি ডিলিট করা হয়েছে") {
            financeRepo.deleteIncome(incomeId)
        }
    }

    fun recordExpense(category: String, amount: Double, fundId: String, description: String, eventId: String) {
        val autoApprove = accessContext.value.has(OrgPermission.APPROVE_TRANSACTIONS)
        runAction("ব্যয় সংরক্ষিত হয়েছে") {
            financeRepo.recordExpense(category, amount, fundId, description, eventId, "", autoApprove)
        }
    }

    fun updateExpense(
        expenseId: String,
        category: String,
        amount: Double,
        fundId: String,
        description: String,
        eventId: String = ""
    ) {
        runAction("ব্যয় তথ্য হালনাগাদ হয়েছে") {
            financeRepo.updateExpense(expenseId, category, amount, fundId, description, eventId)
        }
    }

    fun deleteExpense(expenseId: String) {
        runAction("ব্যয় এন্ট্রি ডিলিট করা হয়েছে") {
            financeRepo.deleteExpense(expenseId)
        }
    }

    fun approveIncome(income: FinanceIncome, approve: Boolean, rejectionReason: String = "") {
        runAction(if (approve) "আয় অনুমোদিত হয়েছে" else "আয় প্রত্যাখ্যান করা হয়েছে") {
            financeRepo.approveTransactionItem("income", income.id, "tx_inc_${income.id}", approve, rejectionReason)
        }
    }

    fun approveExpense(expense: FinanceExpense, approve: Boolean) {
        runAction(if (approve) "ব্যয় অনুমোদিত হয়েছে" else "ব্যয় প্রত্যাখ্যান করা হয়েছে") {
            financeRepo.approveTransactionItem("expenses", expense.id, "tx_exp_${expense.id}", approve)
        }
    }

    fun recordDonation(
        donorName: String,
        amount: Double,
        category: String,
        method: String,
        txId: String,
        purpose: String,
        anonymous: Boolean,
        screenshotUri: Uri? = null
    ) {
        val canVerify = accessContext.value.has(OrgPermission.MANAGE_DONATIONS) || accessContext.value.has(OrgPermission.APPROVE_TRANSACTIONS)
        viewModelScope.launch {
            _isBusy.value = true
            var finalScreenshot = ""
            if (screenshotUri != null) {
                val up = communityRepo.prepareFirestoreImage("finance_receipts", screenshotUri)
                if (up.isFailure) {
                    _isBusy.value = false
                    _actionMessage.value = "Screenshot error: ${up.exceptionOrNull()?.localizedMessage ?: "Failed to process image"}"
                    return@launch
                }
                finalScreenshot = up.getOrNull().orEmpty()
            }
            val res = financeRepo.recordDonation(
                donorName = donorName,
                amount = amount,
                category = category,
                paymentMethod = method,
                transactionId = txId,
                purpose = purpose,
                anonymous = anonymous,
                screenshotUrl = finalScreenshot,
                canVerifyImmediately = canVerify
            )
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { if (canVerify) "অনুদান যাচাই ও সংরক্ষিত হয়েছে" else "অনুদান ও পেমেন্ট প্রমাণ যাচাইয়ের জন্য জমা হয়েছে" },
                onFailure = { it.localizedMessage ?: "Failed to record donation" }
            )
        }
    }

    fun verifyDonation(donation: DonationRecord, verify: Boolean, rejectionReason: String = "") {
        runAction(if (verify) "অনুদান যাচাইকৃত হয়েছে" else "অনুদান প্রত্যাখ্যান করা হয়েছে") {
            financeRepo.verifyDonation(donation, verify, rejectionReason)
        }
    }

    fun updateDonation(
        donation: DonationRecord,
        donorName: String,
        amount: Double,
        category: String,
        paymentMethod: String,
        transactionId: String,
        purpose: String,
        anonymous: Boolean
    ) {
        runAction("অনুদানের তথ্য হালনাগাদ হয়েছে") {
            financeRepo.updateDonation(donation, donorName, amount, category, paymentMethod, transactionId, purpose, anonymous)
        }
    }

    fun deleteDonation(donationId: String) {
        runAction("অনুদান এন্ট্রি ডিলিট করা হয়েছে") {
            financeRepo.deleteDonation(donationId)
        }
    }

    fun savePaymentSettings(settings: PaymentSettingsDoc, qrImageUri: Uri? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            var qrUrl = settings.paymentQrImageUrl
            if (qrImageUri != null) {
                val up = communityRepo.prepareFirestoreImage("qr", qrImageUri)
                if (up.isFailure) {
                    _isBusy.value = false
                    _actionMessage.value = "QR image error: ${up.exceptionOrNull()?.localizedMessage ?: "Failed to process QR"}"
                    return@launch
                }
                qrUrl = up.getOrNull().orEmpty()
            }
            val res = monthlyChandaRepo.savePaymentSettings(settings.copy(paymentQrImageUrl = qrUrl))
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "bKash ও বাংলা QR পেমেন্ট সেটিংস সংরক্ষিত হয়েছে" },
                onFailure = { it.localizedMessage ?: "Failed to save payment settings" }
            )
        }
    }

    fun generateMonthlyChandaForMonth(
        monthKey: String,
        monthLabel: String,
        amount: Double,
        dueDay: Int = 10,
        selectedMemberIds: Set<String>? = null
    ) {
        val members = (membersState.value as? UiState.Success)?.data ?: emptyList()
        viewModelScope.launch {
            _isBusy.value = true
            val res = monthlyChandaRepo.generateMonthlyChandaBatch(
                monthKey = monthKey,
                monthLabel = monthLabel,
                defaultAmount = amount,
                dueDay = dueDay,
                members = members,
                selectedMemberIds = selectedMemberIds
            )
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { count ->
                    if (count > 0) "$count জন সদস্যের জন্য $monthLabel কিস্তি তৈরি হয়েছে"
                    else "$monthLabel মাসের কিস্তি ইতিমধ্যে সকলের জন্য তৈরি রয়েছে"
                },
                onFailure = { it.localizedMessage ?: "Failed to generate monthly chanda" }
            )
        }
    }

    fun saveMonthlyChanda(record: MonthlyChandaRecord, screenshotUri: Uri? = null) {
        val ctx = accessContext.value
        val isAdminAction = ctx.has(OrgPermission.MANAGE_FINANCE) ||
            ctx.has(OrgPermission.APPROVE_TRANSACTIONS) ||
            ctx.has(OrgPermission.MANAGE_DONATIONS)
        viewModelScope.launch {
            _isBusy.value = true
            var finalScreenshot = record.screenshotUrl
            if (screenshotUri != null) {
                val up = communityRepo.prepareFirestoreImage("chanda_receipts", screenshotUri)
                if (up.isFailure) {
                    _isBusy.value = false
                    _actionMessage.value = "Screenshot error: ${up.exceptionOrNull()?.localizedMessage ?: "Failed to process image"}"
                    return@launch
                }
                finalScreenshot = up.getOrNull().orEmpty()
            }
            val res = monthlyChandaRepo.saveMonthlyChanda(
                record = record.copy(screenshotUrl = finalScreenshot),
                isAdminAction = isAdminAction,
                settings = paymentSettings.value
            )
            _isBusy.value = false
            val msg = if (isAdminAction) "মাসিক চাঁদার হিসাব সংরক্ষিত হয়েছে" else "পেমেন্ট প্রমাণ অ্যাডমিন যাচাইয়ের জন্য জমা দেওয়া হয়েছে"
            _actionMessage.value = res.fold(
                onSuccess = { msg },
                onFailure = { it.localizedMessage ?: "Failed to save payment" }
            )
        }
    }

    fun verifyMonthlyChanda(record: MonthlyChandaRecord, approve: Boolean, rejectionReason: String = "") {
        runAction(if (approve) "চাঁদা পেমেন্ট অনুমোদিত হয়েছে" else "পেমেন্ট বাতিল করে বকেয়া হিসেবে চিহ্নিত করা হয়েছে") {
            monthlyChandaRepo.verifyMonthlyChanda(record, approve, rejectionReason)
        }
    }

    fun waiveMonthlyChandaFine(record: MonthlyChandaRecord, reason: String) {
        runAction("জরিমানা মওকুফ করা হয়েছে") {
            monthlyChandaRepo.waiveMonthlyChandaFine(record, reason)
        }
    }

    fun reconcileFinesManually() {
        val ctx = accessContext.value
        val canReconcile = ctx.has(OrgPermission.MANAGE_FINANCE) ||
            ctx.has(OrgPermission.APPROVE_TRANSACTIONS) ||
            ctx.has(OrgPermission.MANAGE_DONATIONS)
        runAction("বকেয়া জরিমানা ও রিমাইন্ডার আপডেট সম্পন্ন") {
            monthlyChandaRepo.reconcileOverdueFinesAndReminders(
                records = monthlyChandaList.value,
                settings = paymentSettings.value,
                isAdmin = canReconcile
            )
        }
    }

    fun deleteMonthlyChanda(dueId: String) {
        runAction("Chanda record removed") {
            monthlyChandaRepo.deleteMonthlyChanda(dueId)
        }
    }

    fun saveAreaCampaign(campaign: AreaCampaign) {
        runAction("Area campaign saved") {
            financeRepo.saveAreaCampaign(campaign)
        }
    }

    fun deleteAreaCampaign(campaignId: String) {
        runAction("Area campaign removed") {
            financeRepo.deleteAreaCampaign(campaignId)
        }
    }

    fun saveAreaCollectionEntry(entry: AreaCollectionEntry) {
        runAction("Area collection entry saved") {
            financeRepo.saveAreaCollectionEntry(entry)
        }
    }

    fun deleteAreaCollectionEntry(entry: AreaCollectionEntry) {
        runAction("Area collection entry removed") {
            financeRepo.deleteAreaCollectionEntry(entry)
        }
    }

    fun saveEvent(event: ReligiousEvent, photoUri: Uri? = null) {
        viewModelScope.launch {
            _isBusy.value = true
            var url = event.photoUrl
            if (photoUri != null) {
                val up = communityRepo.prepareFirestoreImage("events", photoUri)
                if (up.isFailure) {
                    _isBusy.value = false
                    _actionMessage.value = "Photo error: ${up.exceptionOrNull()?.localizedMessage ?: "Failed to process image"}"
                    return@launch
                }
                url = up.getOrNull().orEmpty()
            }
            val res = financeRepo.saveEvent(event.copy(photoUrl = url))
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "Event saved" },
                onFailure = { it.localizedMessage ?: "Failed to save event" }
            )
        }
    }

    fun deleteEvent(eventId: String) {
        runAction("Event deleted") { financeRepo.deleteEvent(eventId) }
    }

    fun saveSpecialDay(day: SpecialDayGreeting) {
        runAction("বিশেষ দিন ও শুভেচ্ছা বার্তা সংরক্ষিত হয়েছে") {
            financeRepo.saveSpecialDay(day)
        }
    }

    fun deleteSpecialDay(dayId: String) {
        runAction("বিশেষ দিন মুছে ফেলা হয়েছে") {
            financeRepo.deleteSpecialDay(dayId)
        }
    }

    fun saveMeeting(meeting: Meeting) {
        runAction("Meeting saved") { financeRepo.saveMeeting(meeting) }
    }

    fun observeMeetingMinutes(meetingId: String): Flow<MeetingMinute?> =
        financeRepo.observeMeetingMinutes(meetingId)

    fun saveMeetingMinutes(minute: MeetingMinute) {
        runAction("Meeting minutes saved") { financeRepo.saveMeetingMinutes(minute) }
    }

    fun publishNotice(title: String, body: String, category: String, important: Boolean, expiryMillis: Long) {
        runAction("Notice published") {
            financeRepo.publishNotice(
                Notice(title = title, body = body, category = category, important = important, expiryDateMillis = expiryMillis)
            )
        }
    }

    fun sendNotification(title: String, body: String, category: String, targetType: String, targetUid: String, targetRole: String) {
        runAction("Notification sent") {
            financeRepo.sendNotification(title, body, category, targetType, targetUid, targetRole)
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { financeRepo.markNotificationRead(id) }
    }

    fun markAllNotificationsRead() {
        val unreadIds = notifications.value
            .filter { !it.readByUids.contains(currentUserId) && it.id.isNotBlank() }
            .map { it.id }
        if (unreadIds.isEmpty()) {
            _actionMessage.value = "সকল নোটিফিকেশন ইতিমধ্যেই পড়া হয়েছে"
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = financeRepo.markAllNotificationsRead(unreadIds)
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { count -> "$count টি নোটিফিকেশন একসাথে পড়া হিসেবে চিহ্নিত হয়েছে ✓" },
                onFailure = { it.localizedMessage ?: "Failed to mark notifications as read" }
            )
        }
    }

    fun createAlbum(title: String, category: String, description: String) {
        runAction("Album created") { communityRepo.createAlbum(title, category, description) }
    }

    fun uploadGalleryImage(albumId: String, title: String, category: String, imageUri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            val uploadRes = communityRepo.prepareFirestoreImage("gallery", imageUri)
            val res = uploadRes.fold(
                onSuccess = { encodedDataUri -> communityRepo.addGalleryMedia(albumId, title, category, "IMAGE", encodedDataUri) },
                onFailure = { Result.failure(it) }
            )
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "Photo saved to gallery" },
                onFailure = { "Image save failed: ${it.localizedMessage}" }
            )
        }
    }

    fun addGalleryVideoLink(albumId: String, title: String, category: String, videoUrl: String) {
        runAction("Video link added") {
            communityRepo.addGalleryMedia(albumId, title, category, "VIDEO_LINK", videoUrl)
        }
    }

    fun submitWelfare(beneficiary: String, type: String, amount: Double, description: String) {
        runAction("Welfare application submitted") {
            communityRepo.submitWelfareApplication(beneficiary, type, amount, description)
        }
    }

    fun reviewWelfare(appId: String, status: String, approvedAmount: Double, notes: String) {
        runAction("Welfare application updated") {
            communityRepo.reviewWelfareApplication(appId, status, approvedAmount, notes)
        }
    }

    fun saveBloodDonor(donor: BloodDonor) {
        runAction("রক্তদাতার তথ্য সংরক্ষিত হয়েছে") { communityRepo.saveBloodDonor(donor) }
    }

    fun deleteBloodDonor(donorId: String) {
        runAction("রক্তদাতার তথ্য মুছে ফেলা হয়েছে") { communityRepo.deleteBloodDonor(donorId) }
    }

    fun syncFcmTopics(enabled: Boolean, isSuperAdmin: Boolean) {
        viewModelScope.launch {
            runCatching {
                val messaging = Firebase.messaging
                if (enabled) {
                    messaging.subscribeToTopic("all_members").await()
                    messaging.subscribeToTopic("app_updates").await()
                    if (isSuperAdmin) {
                        messaging.subscribeToTopic("super_admin").await()
                    } else {
                        messaging.unsubscribeFromTopic("super_admin").await()
                    }
                } else {
                    messaging.unsubscribeFromTopic("all_members").await()
                    messaging.unsubscribeFromTopic("app_updates").await()
                    messaging.unsubscribeFromTopic("super_admin").await()
                }
            }.onFailure { err ->
                Log.w("OmShivaVM", "FCM topic sync skipped: ${err.localizedMessage}")
            }
        }
    }

    fun createPoll(question: String, options: List<String>, deadlineMillis: Long) {
        runAction("Poll created") { communityRepo.createPoll(question, options, deadlineMillis) }
    }

    fun voteInPoll(poll: Poll, optionIndex: Int) {
        runAction("Vote recorded") { communityRepo.castPollVote(poll, optionIndex) }
    }

    fun submitFeedback(isComplaint: Boolean, category: String, subject: String, description: String, anonymous: Boolean) {
        runAction(if (isComplaint) "Complaint submitted" else "Suggestion submitted") {
            communityRepo.submitComplaintOrSuggestion(isComplaint, category, subject, description, anonymous)
        }
    }

    fun resolveFeedback(collection: String, id: String, status: String, response: String) {
        runAction("Response saved") {
            communityRepo.respondToFeedback(collection, id, status, response)
        }
    }

    fun publishAppVersion(
        versionName: String,
        versionCode: Long,
        minSupportedCode: Long,
        mandatory: Boolean,
        releaseDate: String,
        description: String,
        changelog: String,
        apkUrl: String
    ) {
        runAction("App version published") {
            communityRepo.publishAppVersion(
                versionName, versionCode, minSupportedCode, mandatory, releaseDate, description, changelog, apkUrl
            )
        }
    }

    fun updateAppVersion(
        versionId: String,
        versionName: String,
        versionCode: Long,
        minSupportedCode: Long,
        mandatory: Boolean,
        releaseDate: String,
        description: String,
        changelog: String,
        apkUrl: String
    ) {
        runAction("অ্যাপ ভার্সন আপডেট হয়েছে") {
            communityRepo.updateAppVersion(
                versionId, versionName, versionCode, minSupportedCode, mandatory, releaseDate, description, changelog, apkUrl
            )
        }
    }

    fun setAppVersionMandatory(versionId: String, mandatory: Boolean) {
        runAction(if (mandatory) "Mandatory আপডেট চালু হয়েছে" else "Mandatory আপডেট বন্ধ করা হয়েছে") {
            communityRepo.setAppVersionMandatory(versionId, mandatory)
        }
    }

    fun deleteAppVersion(versionId: String) {
        runAction("অ্যাপ ভার্সন ডিলিট করা হয়েছে") {
            communityRepo.deleteAppVersion(versionId)
        }
    }

    fun checkGitHubLatestRelease(ownerRepo: String, silent: Boolean = false) {
        val targetRepo = ownerRepo.trim().takeIf { it.contains("/") } ?: DEFAULT_GITHUB_REPO
        viewModelScope.launch {
            if (!silent) _isBusy.value = true
            _githubCheckError.value = null
            val res = GitHubUpdateChecker.fetchLatestRelease(targetRepo)
            if (!silent) _isBusy.value = false
            res.onSuccess {
                _githubRelease.value = it
                _githubCheckError.value = null
                if (!silent) {
                    _actionMessage.value = "সর্বশেষ GitHub রিলিজ পাওয়া গেছে: ${it.tagName}"
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "GitHub release check failed"
                _githubCheckError.value = msg
                if (!silent) {
                    _actionMessage.value = msg
                }
            }
        }
    }

    fun createBackupSnapshot() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = communityRepo.createVerifiedBackupSnapshot()
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { backup ->
                    _lastExportedBackupFile.value = backup.exportedFile
                    "Backup exported (${backup.record.recordCount} records). Ready to share/save!"
                },
                onFailure = { it.localizedMessage ?: "Backup export failed" }
            )
        }
    }

    val currentVersionCode: Long get() = BuildConfig.VERSION_CODE.toLong()
    val currentVersionName: String get() = BuildConfig.VERSION_NAME

    fun startSmartApkUpdate(context: Context, effectiveUpdate: EffectiveAppUpdate) {
        val currentState = _updateDownloadState.value
        if (currentState is UpdateDownloadState.Preparing ||
            currentState is UpdateDownloadState.Downloading ||
            currentState is UpdateDownloadState.Patching
        ) {
            return
        }
        val repo = orgInfo.value?.githubRepo?.trim()?.takeIf { it.contains("/") } ?: DEFAULT_GITHUB_REPO
        viewModelScope.launch {
            SmartApkUpdater.downloadAndPrepareUpdate(
                context = context.applicationContext,
                ownerRepo = repo,
                effectiveUpdate = effectiveUpdate,
                currentVersionCode = currentVersionCode,
                onState = { st -> _updateDownloadState.value = st }
            )
        }
    }

    fun installPreparedApk(context: Context, apkFile: java.io.File) {
        val res = SmartApkUpdater.installDownloadedApk(context, apkFile)
        res.onFailure { err ->
            _actionMessage.value = err.localizedMessage ?: "ইনস্টল শুরু করা যায়নি"
        }
    }

    fun resetUpdateDownloadState() {
        _updateDownloadState.value = UpdateDownloadState.Idle
    }
}
