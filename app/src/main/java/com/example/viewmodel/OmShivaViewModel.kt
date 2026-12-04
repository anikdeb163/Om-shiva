package com.example.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.config.SuperAdminConfig
import com.example.data.CommunityAndOpsRepository
import com.example.data.CoreOrgRepository
import com.example.data.FinanceAndEventsRepository
import com.example.data.GitHubReleaseInfo
import com.example.data.GitHubUpdateChecker
import com.example.data.PreferencesManager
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
import com.example.model.ReligiousEvent
import com.example.model.Suggestion
import com.example.model.UserAccount
import com.example.model.WelfareApplication
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
}

@OptIn(ExperimentalCoroutinesApi::class)
class OmShivaViewModel(
    private val coreRepo: CoreOrgRepository,
    private val financeRepo: FinanceAndEventsRepository,
    private val communityRepo: CommunityAndOpsRepository,
    private val prefs: PreferencesManager,
    val currentUserId: String
) : ViewModel() {

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _githubRelease = MutableStateFlow<GitHubReleaseInfo?>(null)
    val githubRelease: StateFlow<GitHubReleaseInfo?> = _githubRelease.asStateFlow()

    private val _lastExportedBackupFile = MutableStateFlow<java.io.File?>(null)
    val lastExportedBackupFile: StateFlow<java.io.File?> = _lastExportedBackupFile.asStateFlow()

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
        coreRepo.observeDashboardStats().toSafeList(null, "dashboardStats")

    val orgInfo: StateFlow<AppConfigDoc?> =
        coreRepo.observeOrgInfo().toSafeList(null, "orgInfo")

    val membersState: StateFlow<UiState<List<MemberProfile>>> =
        accessContext.flatMapLatest { ctx ->
            coreRepo.observeMembers(
                canManageAll = ctx.has(OrgPermission.MANAGE_MEMBERS) || ctx.has(OrgPermission.APPROVE_MEMBERS),
                uid = currentUserId
            )
        }.toSafeUiState("members")

    val allUsers: StateFlow<List<UserAccount>> =
        accessContext.flatMapLatest { ctx ->
            coreRepo.observeAllUsers(ctx.has(OrgPermission.MANAGE_MEMBERS) || ctx.has(OrgPermission.MANAGE_SETTINGS))
        }.toSafeList(emptyList(), "allUsers")

    val administrators: StateFlow<List<Administrator>> =
        accessContext.flatMapLatest { ctx ->
            coreRepo.observeAdministrators(ctx.isSuperAdmin || ctx.has(OrgPermission.MANAGE_SETTINGS))
        }.toSafeList(emptyList(), "administrators")

    val committees: StateFlow<List<Committee>> =
        coreRepo.observeCommittees().toSafeList(emptyList(), "committees")

    val committeeMembers: StateFlow<List<CommitteeMember>> =
        coreRepo.observeCommitteeMembers().toSafeList(emptyList(), "committeeMembers")

    val funds: StateFlow<List<FundAccount>> =
        financeRepo.observeFunds().toSafeList(emptyList(), "funds")

    val incomeList: StateFlow<List<FinanceIncome>> =
        accessContext.flatMapLatest { ctx ->
            financeRepo.observeIncome(
                canManageFinance = ctx.has(OrgPermission.MANAGE_FINANCE) || ctx.has(OrgPermission.APPROVE_TRANSACTIONS),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "income")

    val expenseList: StateFlow<List<FinanceExpense>> =
        accessContext.flatMapLatest { ctx ->
            financeRepo.observeExpenses(
                canManageFinance = ctx.has(OrgPermission.MANAGE_FINANCE) || ctx.has(OrgPermission.APPROVE_TRANSACTIONS)
            )
        }.toSafeList(emptyList(), "expenses")

    val donations: StateFlow<List<DonationRecord>> =
        accessContext.flatMapLatest { ctx ->
            financeRepo.observeDonations(
                canManageDonations = ctx.has(OrgPermission.MANAGE_DONATIONS) || ctx.has(OrgPermission.MANAGE_FINANCE),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "donations")

    val transactions: StateFlow<List<LedgerTransaction>> =
        accessContext.flatMapLatest { ctx ->
            financeRepo.observeTransactions(
                canManageFinance = ctx.has(OrgPermission.MANAGE_FINANCE) || ctx.has(OrgPermission.APPROVE_TRANSACTIONS),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "transactions")

    val paymentSettings: StateFlow<PaymentSettingsDoc?> =
        financeRepo.observePaymentSettings().toSafeList(null, "paymentSettings")

    val monthlyChandaList: StateFlow<List<MonthlyChandaRecord>> =
        accessContext.flatMapLatest { ctx ->
            financeRepo.observeMonthlyChanda(
                canManageAll = ctx.has(OrgPermission.MANAGE_FINANCE) ||
                    ctx.has(OrgPermission.APPROVE_TRANSACTIONS) ||
                    ctx.has(OrgPermission.MANAGE_DONATIONS),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "monthlyChanda")

    val areaCampaigns: StateFlow<List<AreaCampaign>> =
        financeRepo.observeAreaCampaigns().toSafeList(emptyList(), "areaCampaigns")

    val areaCollections: StateFlow<List<AreaCollectionEntry>> =
        accessContext.flatMapLatest { ctx ->
            financeRepo.observeAreaCollections(
                canManage = ctx.has(OrgPermission.MANAGE_FINANCE) ||
                    ctx.has(OrgPermission.MANAGE_DONATIONS) ||
                    ctx.has(OrgPermission.APPROVE_TRANSACTIONS)
            )
        }.toSafeList(emptyList(), "areaCollections")

    val events: StateFlow<List<ReligiousEvent>> =
        financeRepo.observeEvents().toSafeList(emptyList(), "events")

    val meetings: StateFlow<List<Meeting>> =
        financeRepo.observeMeetings().toSafeList(emptyList(), "meetings")

    val notices: StateFlow<List<Notice>> =
        financeRepo.observeNotices().toSafeList(emptyList(), "notices")

    val notifications: StateFlow<List<NotificationItem>> =
        accessContext.flatMapLatest { ctx ->
            financeRepo.observeNotifications(
                canManageAll = ctx.has(OrgPermission.MANAGE_NOTIFICATIONS),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "notifications")

    val albums: StateFlow<List<GalleryAlbum>> =
        communityRepo.observeAlbums().toSafeList(emptyList(), "albums")

    val galleryMedia: StateFlow<List<GalleryMedia>> =
        communityRepo.observeGalleryMedia().toSafeList(emptyList(), "galleryMedia")

    val welfareApplications: StateFlow<List<WelfareApplication>> =
        accessContext.flatMapLatest { ctx ->
            communityRepo.observeWelfareApplications(
                canManageWelfare = ctx.has(OrgPermission.MANAGE_WELFARE),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "welfare")

    val bloodDonors: StateFlow<List<BloodDonor>> =
        accessContext.flatMapLatest { ctx ->
            communityRepo.observeBloodDonors(
                canViewAll = ctx.has(OrgPermission.MANAGE_MEMBERS) || ctx.has(OrgPermission.MANAGE_WELFARE),
                uid = currentUserId
            )
        }.toSafeList(emptyList(), "bloodDonors")

    val polls: StateFlow<List<Poll>> =
        communityRepo.observePolls().toSafeList(emptyList(), "polls")

    val userPollVotes: StateFlow<List<PollVote>> =
        communityRepo.observeUserPollVotes(currentUserId).toSafeList(emptyList(), "pollVotes")

    val complaints: StateFlow<List<Complaint>> =
        accessContext.flatMapLatest { ctx ->
            communityRepo.observeComplaints(ctx.has(OrgPermission.MANAGE_COMPLAINTS), currentUserId)
        }.toSafeList(emptyList(), "complaints")

    val suggestions: StateFlow<List<Suggestion>> =
        accessContext.flatMapLatest { ctx ->
            communityRepo.observeSuggestions(ctx.has(OrgPermission.MANAGE_COMPLAINTS), currentUserId)
        }.toSafeList(emptyList(), "suggestions")

    val activityLogs: StateFlow<List<ActivityLog>> =
        accessContext.flatMapLatest { ctx ->
            coreRepo.observeActivityLogs(ctx.has(OrgPermission.VIEW_AUDIT_LOGS))
        }.toSafeList(emptyList(), "activityLogs")

    val appVersions: StateFlow<List<AppVersion>> =
        communityRepo.observeAppVersions().toSafeList(emptyList(), "appVersions")

    val backups: StateFlow<List<BackupRecord>> =
        accessContext.flatMapLatest { ctx ->
            communityRepo.observeBackups(ctx.has(OrgPermission.MANAGE_BACKUPS))
        }.toSafeList(emptyList(), "backups")

    private var lastAutoCheckedRepo: String = ""

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null && user.uid == currentUserId) {
                coreRepo.ensureUserAccount(user, language.value.code)
            }
        }
        viewModelScope.launch {
            orgInfo.collect { info ->
                val repo = info?.githubRepo?.trim().orEmpty()
                if (repo.contains("/") && repo != lastAutoCheckedRepo) {
                    lastAutoCheckedRepo = repo
                    checkGitHubLatestRelease(repo, silent = true)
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

    fun updateMemberApproval(member: MemberProfile, approvalStatus: String, status: String) {
        runAction("Updated member status") {
            coreRepo.updateMemberApprovalAndStatus(member.id, member.userId, approvalStatus, status)
        }
    }

    suspend fun verifyMemberQr(memberId: String, qrToken: String): Result<MemberProfile?> {
        return coreRepo.verifyMemberByQr(memberId, qrToken)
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
        runAction("Fund created") { financeRepo.createFund(name, category) }
    }

    fun recordIncome(category: String, amount: Double, fundId: String, description: String, memberName: String) {
        val autoApprove = accessContext.value.has(OrgPermission.APPROVE_TRANSACTIONS)
        runAction("Income recorded") {
            financeRepo.recordIncome(category, amount, fundId, description, currentUserId, memberName, "", autoApprove)
        }
    }

    fun recordExpense(category: String, amount: Double, fundId: String, description: String, eventId: String) {
        val autoApprove = accessContext.value.has(OrgPermission.APPROVE_TRANSACTIONS)
        runAction("Expense recorded") {
            financeRepo.recordExpense(category, amount, fundId, description, eventId, "", autoApprove)
        }
    }

    fun approveIncome(income: FinanceIncome, approve: Boolean) {
        runAction(if (approve) "Income approved" else "Income rejected") {
            financeRepo.approveTransactionItem("income", income.id, "tx_inc_${income.id}", approve)
        }
    }

    fun approveExpense(expense: FinanceExpense, approve: Boolean) {
        runAction(if (approve) "Expense approved" else "Expense rejected") {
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
        anonymous: Boolean
    ) {
        val canVerify = accessContext.value.has(OrgPermission.MANAGE_DONATIONS) || accessContext.value.has(OrgPermission.APPROVE_TRANSACTIONS)
        runAction("Donation recorded") {
            financeRepo.recordDonation(donorName, amount, category, method, txId, purpose, anonymous, canVerify)
        }
    }

    fun verifyDonation(donation: DonationRecord, verify: Boolean) {
        runAction(if (verify) "Donation verified" else "Donation rejected") {
            financeRepo.verifyDonation(donation, verify)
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
            val res = financeRepo.savePaymentSettings(settings.copy(paymentQrImageUrl = qrUrl))
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "Payment & QR settings saved" },
                onFailure = { it.localizedMessage ?: "Failed to save payment settings" }
            )
        }
    }

    fun generateMonthlyChandaForMonth(monthKey: String, monthLabel: String, amount: Double) {
        val members = (membersState.value as? UiState.Success)?.data ?: emptyList()
        viewModelScope.launch {
            _isBusy.value = true
            val res = financeRepo.generateMonthlyChandaBatch(monthKey, monthLabel, amount, members)
            _isBusy.value = false
            _actionMessage.value = res.fold(
                onSuccess = { count ->
                    if (count > 0) "Generated dues for $count members ($monthLabel)"
                    else "All active approved members already have an entry for $monthLabel"
                },
                onFailure = { it.localizedMessage ?: "Failed to generate monthly chanda" }
            )
        }
    }

    fun saveMonthlyChanda(record: MonthlyChandaRecord) {
        val ctx = accessContext.value
        val isAdminAction = ctx.has(OrgPermission.MANAGE_FINANCE) ||
            ctx.has(OrgPermission.APPROVE_TRANSACTIONS) ||
            ctx.has(OrgPermission.MANAGE_DONATIONS)
        val msg = if (isAdminAction) "Monthly Chanda record saved" else "Payment submitted for admin verification"
        runAction(msg) {
            financeRepo.saveMonthlyChanda(record, isAdminAction)
        }
    }

    fun verifyMonthlyChanda(record: MonthlyChandaRecord, approve: Boolean) {
        runAction(if (approve) "Chanda payment verified" else "Marked as due again") {
            financeRepo.verifyMonthlyChanda(record, approve)
        }
    }

    fun deleteMonthlyChanda(dueId: String) {
        runAction("Chanda record removed") {
            financeRepo.deleteMonthlyChanda(dueId)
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
        runAction("Blood donor saved") { communityRepo.saveBloodDonor(donor) }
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

    fun checkGitHubLatestRelease(ownerRepo: String, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _isBusy.value = true
            val res = GitHubUpdateChecker.fetchLatestRelease(ownerRepo)
            if (!silent) _isBusy.value = false
            res.onSuccess {
                _githubRelease.value = it
                if (!silent) {
                    _actionMessage.value = "Latest GitHub release: ${it.tagName}"
                }
            }.onFailure {
                if (!silent) {
                    _actionMessage.value = it.localizedMessage ?: "GitHub release check failed"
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
}
