package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.config.SuperAdminConfig
import com.example.data.GitHubUpdateChecker
import com.example.localization.AppLang
import com.example.localization.LocalAppStrings
import com.example.model.Administrator
import com.example.model.MemberProfile
import com.example.model.OrgPermission
import com.example.model.OrgRole
import com.example.model.UserAccount
import com.example.model.collectedAmount
import com.example.model.isPaidStatus
import com.example.model.isPendingVerification
import com.example.model.isUnpaidDue
import com.example.model.totalPayable
import com.example.ui.auth.CredentialAuthHelper
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.navigation.Routes
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronContainer
import com.example.ui.theme.SaffronDark
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SoftGoldBorder
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmCreamSurface
import com.example.ui.theme.WarningAmber
import com.example.util.ImageEncodingUtils
import com.example.viewmodel.OmShivaViewModel
import com.example.viewmodel.UiState

@Composable
fun ProfileScreen(
    vm: OmShivaViewModel,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val access by vm.accessContext.collectAsState()
    val lang by vm.language.collectAsState()
    val notifEnabled by vm.notificationsEnabled.collectAsState()
    val membersState by vm.membersState.collectAsState()
    val chandaList by vm.monthlyChandaList.collectAsState()

    val myMember = ((membersState as? UiState.Success)?.data ?: emptyList())
        .firstOrNull { it.userId == vm.currentUserId }
    val myChandas = chandaList.filter { it.memberUid == vm.currentUserId }
    val myPaid = myChandas.filter { it.isPaidStatus() }.sumOf { it.collectedAmount() }
    val myDue = myChandas.filter { it.isUnpaidDue() || it.isPendingVerification() }.sumOf { it.totalPayable() }

    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showEditMyProfile by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.profileTitle, onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (myMember != null) {
                item {
                    DigitalIdCardView(
                        member = myMember,
                        myPaidTotal = myPaid,
                        myDueTotal = myDue
                    )
                }
            }

            item {
                Button(
                    onClick = { showEditMyProfile = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = SaffronPrimary)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.updateMyProfile)
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onNavigate(Routes.DIGITAL_CARD) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Badge, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("ডিজিটাল ID")
                    }
                    OutlinedButton(onClick = { onNavigate(Routes.MONTHLY_CHANDA) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Payments, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("আমার চাঁদা")
                    }
                }
            }

            item {
                OmCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(access.userAccount?.displayName ?: "শিব সংঘ সদস্য", style = MaterialTheme.typography.titleLarge)
                        Text(access.userAccount?.email ?: "", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val roleLabel = if (lang == AppLang.BN) access.role.titleBn else access.role.titleEn
                            StatusPill(roleLabel, "GOLD")
                            StatusPill(access.userAccount?.approvalStatus ?: "PENDING", access.userAccount?.approvalStatus ?: "PENDING")
                            StatusPill(access.userAccount?.accountStatus ?: "ACTIVE", access.userAccount?.accountStatus ?: "ACTIVE")
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Firebase Auth UID:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(vm.currentUserId, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            IconButton(onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Firebase UID", vm.currentUserId))
                                vm.showMessage(strings.uidCopied)
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = strings.copyUid, tint = RoyalBlueAccent)
                            }
                        }
                        if (SuperAdminConfig.SUPER_ADMIN_UID.isBlank()) {
                            Text(
                                strings.superAdminNotConfigured,
                                style = MaterialTheme.typography.labelSmall,
                                color = SaffronPrimary
                            )
                        }
                    }
                }
            }

            item {
                AccountLinkingCard(vm = vm, access = access)
            }

            item {
                OmCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(strings.languageLabel, style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLang.entries.forEach { option ->
                                FilterChip(
                                    selected = lang == option,
                                    onClick = { vm.setLanguage(option) },
                                    label = { Text(option.label) },
                                    modifier = Modifier.testTag("profile_lang_${option.code}")
                                )
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(strings.notificationsLabel, style = MaterialTheme.typography.bodyLarge)
                            Switch(checked = notifEnabled, onCheckedChange = { vm.setNotificationsEnabled(it) })
                        }
                    }
                }
            }

            if (access.isAnyAdmin) {
                item {
                    Button(
                        onClick = { onNavigate(Routes.ADMIN_PANEL) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.adminPanelTitle)
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { onNavigate(Routes.APP_UPDATES) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.SystemUpdate, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("${strings.appUpdatesTitle} (v${vm.currentVersionName})")
                }
            }

            item {
                Button(
                    onClick = { showSignOutConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().testTag("logout_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.signOut)
                }
            }
        }
    }

    if (showEditMyProfile) {
        MemberFormDialog(
            initial = myMember ?: MemberProfile(
                userId = vm.currentUserId,
                fullName = access.userAccount?.displayName.orEmpty(),
                email = access.userAccount?.email.orEmpty(),
                phone = access.userAccount?.phone.orEmpty()
            ),
            isAdmin = access.has(OrgPermission.MANAGE_MEMBERS),
            onDismiss = { showEditMyProfile = false },
            onSave = { updated, photoUri ->
                vm.saveMember(updated, photoUri)
                showEditMyProfile = false
            }
        )
    }

    if (showSignOutConfirm) {
        ConfirmActionDialog(
            title = strings.signOut,
            message = "শিব সংঘ থেকে সাইন আউট করতে চান?",
            confirmLabel = strings.signOut,
            isDestructive = true,
            onConfirm = {
                showSignOutConfirm = false
                CredentialAuthHelper.signOut(credentialManager, scope)
            },
            onDismiss = { showSignOutConfirm = false }
        )
    }
}

@Composable
fun AdminControlPanelScreen(vm: OmShivaViewModel, initialTab: Int = 0, onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val access by vm.accessContext.collectAsState()
    val users by vm.allUsers.collectAsState()
    val admins by vm.administrators.collectAsState()
    val logs by vm.activityLogs.collectAsState()
    val backups by vm.backups.collectAsState()
    val orgInfo by vm.orgInfo.collectAsState()
    val membersState by vm.membersState.collectAsState()
    val lastBackupFile by vm.lastExportedBackupFile.collectAsState()
    val allMembers = (membersState as? UiState.Success)?.data ?: emptyList()

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 4)) }
    var showAssignAdminDialog by remember { mutableStateOf(false) }
    var adminTargetUid by remember { mutableStateOf("") }
    var adminTargetName by remember { mutableStateOf("") }

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.adminPanelTitle, onBack = onBack) }
    ) { padding ->
        if (!access.isAnyAdmin) {
            Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                EmptyStateView("Administrator access required. Super Admin UID must be configured or a role assigned.")
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
                    Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Roles", maxLines = 1) })
                    Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Users (${users.count { it.approvalStatus == "PENDING" }})", maxLines = 1) })
                    Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Settings", maxLines = 1) })
                    Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("Logs", maxLines = 1) })
                    Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("Backups", maxLines = 1) })
                }

                if (selectedTab == 1) {
                    AdminUsersReviewTab(
                        vm = vm,
                        access = access,
                        users = users,
                        members = allMembers,
                        modifier = Modifier.fillMaxSize(),
                        onPromoteToAdmin = { u, m ->
                            adminTargetUid = u.userId
                            adminTargetName = m?.fullName?.ifBlank { u.displayName } ?: u.displayName
                            showAssignAdminDialog = true
                        }
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (selectedTab) {
                            0 -> {
                                if (access.isSuperAdmin) {
                                    item {
                                        Button(
                                            onClick = {
                                                adminTargetUid = ""
                                                adminTargetName = ""
                                                showAssignAdminDialog = true
                                            },
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("+ সদস্য থেকে অ্যাডমিন নিয়োগ করুন")
                                        }
                                    }
                                }
                                if (admins.isEmpty()) {
                                    item { EmptyStateView("No delegated administrators yet.") }
                                } else {
                                    items(admins, key = { it.id }) { adm ->
                                        OmCard {
                                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                    Text(adm.displayName, style = MaterialTheme.typography.titleMedium)
                                                    StatusPill(adm.role, "GOLD")
                                                }
                                                Text("UID: ${adm.userId}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                                Text("Permissions: ${adm.permissions.joinToString(", ")}", style = MaterialTheme.typography.bodyMedium)
                                                if (access.isSuperAdmin) {
                                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                                        TextButton(onClick = {
                                                            adminTargetUid = adm.userId
                                                            adminTargetName = adm.displayName
                                                            showAssignAdminDialog = true
                                                        }) {
                                                            Icon(Icons.Default.Edit, contentDescription = "Edit Admin", modifier = Modifier.size(16.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Edit")
                                                        }
                                                        IconButton(onClick = { vm.removeAdmin(adm.userId) }) {
                                                            Icon(Icons.Default.Delete, contentDescription = "Remove Admin", tint = ErrorCrimson)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        2 -> {
                            item {
                                var orgName by remember(orgInfo) { mutableStateOf(orgInfo?.organizationName ?: "শিব সংঘ") }
                                var phone by remember(orgInfo) { mutableStateOf(orgInfo?.emergencyPhone ?: "") }
                                var email by remember(orgInfo) { mutableStateOf(orgInfo?.emergencyEmail ?: "") }
                                var addr by remember(orgInfo) { mutableStateOf(orgInfo?.officeAddress ?: "") }
                                var repo by remember(orgInfo) {
                                    mutableStateOf(
                                        orgInfo?.githubRepo?.trim().orEmpty().ifBlank { OmShivaViewModel.DEFAULT_GITHUB_REPO }
                                    )
                                }

                                OmCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text("Organization & Emergency Settings", style = MaterialTheme.typography.titleMedium)
                                        OutlinedTextField(orgName, { orgName = it }, label = { Text("Organization Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                        OutlinedTextField(phone, { phone = it }, label = { Text("Emergency Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                        OutlinedTextField(email, { email = it }, label = { Text("Emergency Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                        OutlinedTextField(addr, { addr = it }, label = { Text("Office / Temple Address") }, modifier = Modifier.fillMaxWidth())
                                        OutlinedTextField(repo, { repo = it }, label = { Text("GitHub Repo (owner/repo)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                        Button(
                                            enabled = access.has(OrgPermission.MANAGE_SETTINGS),
                                            onClick = { vm.saveOrgSettings(orgName, phone, email, addr, repo) },
                                            modifier = Modifier.fillMaxWidth()
                                        ) { Text(strings.save) }
                                    }
                                }
                            }
                            if (access.has(OrgPermission.MANAGE_MEMBERS) || access.has(OrgPermission.APPROVE_MEMBERS)) {
                                item {
                                    OmCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text("সদস্য ডিরেক্টরি ও ড্যাশবোর্ড সিঙ্ক", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent)
                                            Text(
                                                "সব সদস্যের সীমিত প্রোফাইল ডিরেক্টরি ও মোট সদস্য সংখ্যা ড্যাশবোর্ডে হালনাগাদ করতে নিচের বাটনে চাপুন।",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary
                                            )
                                            OutlinedButton(
                                                onClick = { vm.syncDirectoryAndStats() },
                                                modifier = Modifier.fillMaxWidth().testTag("admin_sync_directory_btn")
                                            ) {
                                                Icon(Icons.Default.Sync, contentDescription = null)
                                                Spacer(Modifier.width(8.dp))
                                                Text("ডিরেক্টরি ও পরিসংখ্যান সিঙ্ক করুন")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        3 -> {
                            if (logs.isEmpty()) {
                                item { EmptyStateView(strings.noDataYet) }
                            } else {
                                items(logs, key = { it.id }) { log ->
                                    OmCard {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text("${log.action} • ${log.targetCollection}", style = MaterialTheme.typography.titleSmall, color = RoyalBlueAccent)
                                            Text("Actor: ${log.actorName} (${log.actorUid.take(8)})", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                            Text(log.details, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }
                        4 -> {
                            item {
                                Button(
                                    enabled = access.has(OrgPermission.MANAGE_BACKUPS),
                                    onClick = { vm.createBackupSnapshot() },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.Backup, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Export Verified JSON Backup")
                                }
                                if (lastBackupFile != null) {
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { ImageEncodingUtils.shareJsonFile(context, lastBackupFile!!) },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Share / Save JSON (${lastBackupFile!!.name})")
                                    }
                                }
                            }
                            if (backups.isEmpty()) {
                                item { EmptyStateView("No completed backups yet.") }
                            } else {
                                items(backups, key = { it.id }) { bkp ->
                                    OmCard {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(bkp.backupType, style = MaterialTheme.typography.titleSmall)
                                                StatusPill(bkp.status, "COMPLETED")
                                            }
                                            Text("Records: ${bkp.recordCount} • Path: ${bkp.storagePath}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (showAssignAdminDialog) {
        AssignAdminFromMemberDialog(
            users = users,
            members = allMembers,
            existingAdmins = admins,
            initialTargetUid = adminTargetUid,
            initialDisplayName = adminTargetName,
            onDismiss = { showAssignAdminDialog = false },
            onAssign = { uid, name, role, perms, active ->
                vm.assignAdminRole(uid, name, role, perms, active)
                showAssignAdminDialog = false
            }
        )
    }
}

private data class AdminCandidateOption(
    val uid: String,
    val name: String,
    val subtitle: String,
    val photoUrl: String
)

@Composable
internal fun AssignAdminFromMemberDialog(
    users: List<UserAccount>,
    members: List<MemberProfile>,
    existingAdmins: List<Administrator>,
    initialTargetUid: String = "",
    initialDisplayName: String = "",
    onDismiss: () -> Unit,
    onAssign: (uid: String, displayName: String, role: OrgRole, permissions: List<String>, active: Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val existingAdminMap = remember(existingAdmins) { existingAdmins.associateBy { it.userId.ifBlank { it.id } } }

    val candidates = remember(users, members) {
        val map = linkedMapOf<String, AdminCandidateOption>()
        members.filter { it.userId.isNotBlank() && !SuperAdminConfig.isSuperAdmin(it.userId) && it.approvalStatus == "APPROVED" }
            .forEach { m ->
                map[m.userId] = AdminCandidateOption(
                    uid = m.userId,
                    name = m.fullName.ifBlank { "Member" },
                    subtitle = listOfNotNull(m.membershipNumber.takeIf { it.isNotBlank() }, m.phone.takeIf { it.isNotBlank() }).joinToString(" • "),
                    photoUrl = m.photoUrl
                )
            }
        users.forEach { u ->
            val uid = u.userId.ifBlank { u.id }
            if (uid.isNotBlank() && !SuperAdminConfig.isSuperAdmin(uid) && u.approvalStatus == "APPROVED" && u.accountStatus == "ACTIVE" && !map.containsKey(uid)) {
                map[uid] = AdminCandidateOption(
                    uid = uid,
                    name = u.displayName.ifBlank { u.email.ifBlank { "Member" } },
                    subtitle = listOfNotNull(u.email.takeIf { it.isNotBlank() }, u.phone.takeIf { it.isNotBlank() }).joinToString(" • "),
                    photoUrl = u.photoUrl
                )
            }
        }
        map.values.sortedBy { it.name }
    }

    var memberSearch by remember { mutableStateOf("") }
    var useManualUid by remember(initialTargetUid, candidates.isEmpty()) { mutableStateOf(candidates.isEmpty() && initialTargetUid.isBlank()) }
    var uid by remember(initialTargetUid) { mutableStateOf(initialTargetUid) }
    var name by remember(initialDisplayName) { mutableStateOf(initialDisplayName) }

    val initialExisting = existingAdminMap[initialTargetUid]
    var role by remember(initialTargetUid) {
        val r = initialExisting?.let { OrgRole.fromCode(it.role) } ?: OrgRole.TREASURER
        mutableStateOf(if (r == OrgRole.SUPER_ADMIN || r == OrgRole.GENERAL_MEMBER) OrgRole.TREASURER else r)
    }
    val perms = remember(initialTargetUid) {
        mutableStateListOf<String>().apply {
            addAll(initialExisting?.permissions ?: OrgRole.defaultPermissionsFor(role))
        }
    }

    val filteredCandidates = remember(candidates, memberSearch) {
        if (memberSearch.isBlank()) candidates
        else candidates.filter {
            it.name.contains(memberSearch, ignoreCase = true) ||
                it.subtitle.contains(memberSearch, ignoreCase = true) ||
                it.uid.contains(memberSearch, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("সদস্য থেকে অ্যাডমিন নিয়োগ") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = SaffronContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, SoftGoldBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "সকল অ্যাডমিনের ক্ষমতা সুপার অ্যাডমিনের চেয়ে কম থাকবে — অ্যাডমিন নিয়োগ বা বাতিল করার অধিকার শুধু সুপার অ্যাডমিনের।",
                        style = MaterialTheme.typography.labelSmall,
                        color = SaffronDark,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (candidates.isNotEmpty() && !useManualUid) {
                    OutlinedTextField(
                        value = memberSearch,
                        onValueChange = { memberSearch = it },
                        label = { Text("সদস্য খুঁজুন (নাম / আইডি / ফোন)") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        filteredCandidates.take(6).forEach { c ->
                            val isSelected = uid == c.uid
                            val alreadyAdmin = existingAdminMap[c.uid]
                            Surface(
                                onClick = {
                                    uid = c.uid
                                    name = c.name
                                    val ex = existingAdminMap[c.uid]
                                    if (ex != null) {
                                        val r = OrgRole.fromCode(ex.role)
                                        if (r != OrgRole.SUPER_ADMIN && r != OrgRole.GENERAL_MEMBER) {
                                            role = r
                                        }
                                        perms.clear()
                                        perms.addAll(ex.permissions)
                                    }
                                },
                                color = if (isSelected) WarmCreamSurface else Color.White,
                                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) SaffronPrimary else SoftGoldBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (c.photoUrl.isNotBlank()) {
                                        OmAsyncOrEncodedImage(
                                            source = c.photoUrl,
                                            contentDescription = c.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(36.dp).clip(CircleShape)
                                        )
                                    } else {
                                        Surface(color = WarmCreamSurface, shape = CircleShape, modifier = Modifier.size(36.dp)) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.Person, contentDescription = null, tint = RoyalBlueAccent, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(c.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(c.subtitle.ifBlank { c.uid.take(12) }, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        if (alreadyAdmin != null) {
                                            Text("বর্তমানে অ্যাডমিন: ${alreadyAdmin.role}", style = MaterialTheme.typography.labelSmall, color = SaffronPrimary)
                                        }
                                    }
                                    if (isSelected) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SaffronPrimary)
                                    }
                                }
                            }
                        }
                    }
                }

                TextButton(
                    onClick = { useManualUid = !useManualUid },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(if (useManualUid) "সদস্য তালিকা থেকে বাছাই করুন" else "ম্যানুয়াল UID ব্যবহার করুন")
                }

                if (useManualUid || uid.isNotBlank()) {
                    OutlinedTextField(
                        value = uid,
                        onValueChange = { uid = it },
                        label = { Text("User Firebase UID *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Display Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text("অ্যাডমিন পদবী (Role)", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(OrgRole.entries.filter { it != OrgRole.SUPER_ADMIN && it != OrgRole.GENERAL_MEMBER }) { r ->
                        FilterChip(
                            selected = role == r,
                            onClick = {
                                role = r
                                perms.clear()
                                perms.addAll(OrgRole.defaultPermissionsFor(r))
                            },
                            label = { Text("${r.titleBn} (${r.titleEn})") }
                        )
                    }
                }
                Text("অনুমোদিত ক্ষমতা (Permissions)", style = MaterialTheme.typography.labelSmall)
                OrgPermission.entries.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = perms.contains(p.code),
                            onCheckedChange = { checked ->
                                if (checked) {
                                    if (!perms.contains(p.code)) perms.add(p.code)
                                } else {
                                    perms.remove(p.code)
                                }
                            }
                        )
                        Text("${p.labelBn} (${p.labelEn})", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = uid.isNotBlank() && name.isNotBlank() && !SuperAdminConfig.isSuperAdmin(uid.trim()),
                onClick = {
                    onAssign(uid.trim(), name.trim(), role, perms.toList(), true)
                }
            ) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun AppUpdatesScreen(vm: OmShivaViewModel, onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val access by vm.accessContext.collectAsState()
    val versions by vm.appVersions.collectAsState()
    val orgInfo by vm.orgInfo.collectAsState()
    val ghRelease by vm.githubRelease.collectAsState()
    val ghError by vm.githubCheckError.collectAsState()
    val isBusy by vm.isBusy.collectAsState()
    val dlState by vm.updateDownloadState.collectAsState()

    var showPublishDialog by remember { mutableStateOf(false) }
    var editingVersion by remember { mutableStateOf<com.example.model.AppVersion?>(null) }
    var deletingVersion by remember { mutableStateOf<com.example.model.AppVersion?>(null) }
    val latest = versions.maxByOrNull { it.versionCode }
    val effectiveUpdate = remember(versions, ghRelease, vm.currentVersionCode, vm.currentVersionName) {
        GitHubUpdateChecker.resolveEffectiveUpdate(
            firestoreVersions = versions,
            ghRelease = ghRelease,
            currentVersionCode = vm.currentVersionCode,
            currentVersionName = vm.currentVersionName
        )
    }
    val effectiveRepo = orgInfo?.githubRepo?.trim().orEmpty().ifBlank { OmShivaViewModel.DEFAULT_GITHUB_REPO }
    val canManageVersions = access.has(OrgPermission.MANAGE_VERSIONS)

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.appUpdatesTitle, onBack = onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OmCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Installed Version: v${vm.currentVersionName} (Code ${vm.currentVersionCode})", style = MaterialTheme.typography.titleMedium)
                        if (effectiveUpdate != null) {
                            StatusPill(if (effectiveUpdate.mandatory) strings.mandatoryUpdate else strings.updateAvailable, "EMERGENCY")
                            Text("Latest: v${effectiveUpdate.versionName} (${effectiveUpdate.releaseDate})", fontWeight = FontWeight.Bold)
                            if (effectiveUpdate.description.isNotBlank()) {
                                Text(effectiveUpdate.description, style = MaterialTheme.typography.bodyMedium, color = RoyalBlueAccent)
                            }
                            if (effectiveUpdate.changelog.isNotBlank()) {
                                Text(effectiveUpdate.changelog, style = MaterialTheme.typography.bodyMedium)
                            }
                            when (val st = dlState) {
                                is com.example.data.UpdateDownloadState.Preparing -> {
                                    androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(st.label, style = MaterialTheme.typography.bodySmall, color = RoyalBlueAccent)
                                }
                                is com.example.data.UpdateDownloadState.Downloading -> {
                                    if (st.totalBytes > 0L) {
                                        androidx.compose.material3.LinearProgressIndicator(
                                            progress = { (st.downloadedBytes.toFloat() / st.totalBytes.toFloat()).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            "${st.label} (${com.example.data.SmartApkUpdater.formatBytesMb(st.downloadedBytes)} / ${com.example.data.SmartApkUpdater.formatBytesMb(st.totalBytes)})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RoyalBlueAccent
                                        )
                                    } else {
                                        androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Text(st.label, style = MaterialTheme.typography.bodySmall, color = RoyalBlueAccent)
                                    }
                                }
                                is com.example.data.UpdateDownloadState.Patching -> {
                                    androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(st.label, style = MaterialTheme.typography.bodySmall, color = RoyalBlueAccent)
                                }
                                is com.example.data.UpdateDownloadState.ReadyToInstall -> {
                                    val savedInfo = if (st.usedDelta && st.savedBytes > 0L) {
                                        "ডেল্টা প্যাচ তৈরি (${com.example.data.SmartApkUpdater.formatBytesMb(st.downloadedBytes)} ডাউনলোড, সাশ্রয় ${com.example.data.SmartApkUpdater.formatBytesMb(st.savedBytes)})"
                                    } else {
                                        "প্যাকেজ ডাউনলোড সম্পন্ন (${com.example.data.SmartApkUpdater.formatBytesMb(st.downloadedBytes)})"
                                    }
                                    Text(savedInfo, style = MaterialTheme.typography.bodySmall, color = RoyalBlueAccent, fontWeight = FontWeight.SemiBold)
                                    Button(
                                        onClick = { vm.installPreparedApk(context, st.apkFile) },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("ইনস্টল করুন")
                                    }
                                }
                                is com.example.data.UpdateDownloadState.Error -> {
                                    Text(st.message, style = MaterialTheme.typography.bodySmall, color = ErrorCrimson)
                                }
                                com.example.data.UpdateDownloadState.Idle -> Unit
                            }

                            if (dlState !is com.example.data.UpdateDownloadState.ReadyToInstall) {
                                val working = dlState is com.example.data.UpdateDownloadState.Preparing ||
                                    dlState is com.example.data.UpdateDownloadState.Downloading ||
                                    dlState is com.example.data.UpdateDownloadState.Patching
                                Button(
                                    enabled = !working,
                                    onClick = { vm.startSmartApkUpdate(context, effectiveUpdate) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (working) "ডাউনলোড ও প্যাচিং চলছে..." else "স্মার্ট ডেল্টা আপডেট নিন")
                                }
                            }
                            if (effectiveUpdate.apkDownloadUrl.startsWith("https://")) {
                                TextButton(
                                    onClick = {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(effectiveUpdate.apkDownloadUrl))) }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("অথবা ব্রাউজারে সম্পূর্ণ APK ডাউনলোড করুন")
                                }
                            }
                        } else {
                            StatusPill(strings.upToDate, "ACTIVE")
                        }

                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = { vm.checkGitHubLatestRelease(effectiveRepo) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isBusy) "Checking GitHub..." else "Check GitHub Releases ($effectiveRepo)")
                        }

                        if (!ghError.isNullOrBlank()) {
                            Text(
                                text = ghError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorCrimson
                            )
                        }

                        if (ghRelease != null) {
                            val rel = ghRelease!!
                            val relIsNewer = GitHubUpdateChecker.isVersionNewer(rel.tagName, vm.currentVersionName)
                            Text(
                                text = if (relIsNewer) "GitHub-এ নতুন আপডেট: ${rel.tagName} — ${rel.releaseName}"
                                else "GitHub Latest: ${rel.tagName} — ${rel.releaseName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = RoyalBlueAccent
                            )
                            if (rel.apkDownloadUrl.startsWith("https://")) {
                                TextButton(onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.apkDownloadUrl))) }
                                }) {
                                    Text("Open / Download GitHub APK (${rel.tagName})")
                                }
                            }
                        }

                        TextButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GitHubUpdateChecker.releasesPageUrl(effectiveRepo))))
                            }
                        }) {
                            Text("GitHub Releases পেজ খুলুন")
                        }

                        if (canManageVersions) {
                            Button(
                                onClick = { showPublishDialog = true },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(if (ghRelease != null) "+ Publish Live Update from GitHub" else "+ Publish Live Update Link")
                            }
                        }
                    }
                }
            }
            item { Text("Version History", style = MaterialTheme.typography.titleMedium, color = RoyalBlueAccent) }
            items(versions.sortedByDescending { it.versionCode }, key = { it.id }) { v ->
                OmCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("v${v.versionName} (Code ${v.versionCode})", style = MaterialTheme.typography.titleSmall)
                            StatusPill(if (v.mandatory) "MANDATORY" else "OPTIONAL", if (v.mandatory) "EMERGENCY" else "NEUTRAL")
                        }
                        Text("${v.releaseDate} • Min Supported: ${v.minSupportedVersionCode}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        if (v.description.isNotBlank()) {
                            Text(v.description, style = MaterialTheme.typography.bodySmall, color = RoyalBlueAccent)
                        }
                        if (v.changelog.isNotBlank()) {
                            Text(v.changelog, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (canManageVersions && v.id.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { vm.setAppVersionMandatory(v.id, !v.mandatory) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text(if (v.mandatory) "Mandatory বন্ধ করুন" else "Mandatory চালু করুন", maxLines = 1)
                                }
                                IconButton(
                                    onClick = { editingVersion = v },
                                    modifier = Modifier.testTag("edit_version_${v.id}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit version", tint = RoyalBlueAccent)
                                }
                                IconButton(
                                    onClick = { deletingVersion = v },
                                    modifier = Modifier.testTag("delete_version_${v.id}")
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete version", tint = ErrorCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (deletingVersion != null) {
        val target = deletingVersion!!
        AlertDialog(
            onDismissRequest = { deletingVersion = null },
            title = { Text("ভার্সন ডিলিট করুন") },
            text = { Text("আপনি কি v${target.versionName} (Code ${target.versionCode}) এন্ট্রিটি মুছে ফেলতে চান?") },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteAppVersion(target.id)
                        deletingVersion = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson)
                ) { Text("ডিলিট") }
            },
            dismissButton = {
                TextButton(onClick = { deletingVersion = null }) { Text(strings.cancel) }
            }
        )
    }

    val activeEdit = editingVersion
    if (showPublishDialog || activeEdit != null) {
        val isEditing = activeEdit != null
        val cleanedGhTag = ghRelease?.tagName?.trim()?.removePrefix("v")?.removePrefix("V").orEmpty()
        val suggestedVerName = when {
            activeEdit != null -> activeEdit.versionName
            cleanedGhTag.isNotBlank() && GitHubUpdateChecker.isVersionNewer(cleanedGhTag, vm.currentVersionName) -> cleanedGhTag
            else -> GitHubUpdateChecker.suggestNextVersionName(vm.currentVersionName)
        }
        val nextCode = (activeEdit?.versionCode ?: GitHubUpdateChecker.suggestVersionCode(
            remoteTag = ghRelease?.tagName.orEmpty(),
            currentCode = vm.currentVersionCode,
            latestPublishedCode = latest?.versionCode
        )).toString()
        val defaultApkUrl = activeEdit?.apkDownloadUrl?.takeIf { it.isNotBlank() }
            ?: ghRelease?.apkDownloadUrl?.takeIf { it.startsWith("https://") }
            ?: GitHubUpdateChecker.latestDownloadFallbackUrl(effectiveRepo)

        var verName by remember(showPublishDialog, activeEdit?.id) { mutableStateOf(suggestedVerName) }
        var verCode by remember(showPublishDialog, activeEdit?.id) { mutableStateOf(nextCode) }
        var minCode by remember(showPublishDialog, activeEdit?.id) { mutableStateOf((activeEdit?.minSupportedVersionCode ?: 1L).toString()) }
        var mandatory by remember(showPublishDialog, activeEdit?.id) { mutableStateOf(activeEdit?.mandatory ?: false) }
        var date by remember(showPublishDialog, activeEdit?.id) {
            mutableStateOf(
                activeEdit?.releaseDate?.ifBlank { null }
                    ?: java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ENGLISH).format(java.util.Date())
            )
        }
        var desc by remember(showPublishDialog, activeEdit?.id) {
            mutableStateOf(activeEdit?.description ?: ghRelease?.releaseName?.ifBlank { "নতুন শিব সংঘ আপডেট" } ?: "নতুন শিব সংঘ আপডেট")
        }
        var changelog by remember(showPublishDialog, activeEdit?.id) {
            mutableStateOf(activeEdit?.changelog ?: ghRelease?.releaseNotes?.ifBlank { "Bug fixes and improvements" } ?: "Bug fixes and improvements")
        }
        var apkUrl by remember(showPublishDialog, activeEdit?.id) { mutableStateOf(defaultApkUrl) }

        val cleanName = verName.trim().removePrefix("v").removePrefix("V")
        val isNewerThanCurrent = GitHubUpdateChecker.isVersionNewer(cleanName, vm.currentVersionName)

        AlertDialog(
            onDismissRequest = {
                showPublishDialog = false
                editingVersion = null
            },
            title = { Text(if (isEditing) "Edit App Version" else "Publish App Version") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(verName, { verName = it }, label = { Text("Version Name * (e.g. ${GitHubUpdateChecker.suggestNextVersionName(vm.currentVersionName)})") }, singleLine = true)
                    OutlinedTextField(verCode, { verCode = it }, label = { Text("Version Code *") }, singleLine = true)
                    OutlinedTextField(minCode, { minCode = it }, label = { Text("Min Supported Code *") }, singleLine = true)
                    OutlinedTextField(date, { date = it }, label = { Text("Release Date *") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description *") })
                    OutlinedTextField(changelog, { changelog = it }, label = { Text("Changelog *") })
                    OutlinedTextField(apkUrl, { apkUrl = it }, label = { Text("Verified GitHub APK URL (https://...)") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = mandatory, onCheckedChange = { mandatory = it })
                        Text("Mandatory Update")
                    }
                    if (mandatory) {
                        Text(
                            text = "সতর্কতা: Mandatory চালু করলে পুরনো ভার্সনের ব্যবহারকারীরা আপডেট না করা পর্যন্ত অ্যাপে ঢুকতে পারবেন না।",
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorCrimson
                        )
                    }
                    if (!isEditing && !isNewerThanCurrent && cleanName.isNotBlank()) {
                        Text(
                            text = "টিপস: আপনি বর্তমানে v${vm.currentVersionName} ব্যবহার করছেন। নতুন আপডেটের জন্য এর পরের ভার্সন (যেমন v${GitHubUpdateChecker.suggestNextVersionName(vm.currentVersionName)}) লিখুন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarningAmber
                        )
                    }
                }
            },
            confirmButton = {
                val vc = verCode.toLongOrNull() ?: 0L
                val mc = minCode.toLongOrNull() ?: 1L
                Button(enabled = vc > 0 && cleanName.isNotBlank() && apkUrl.trim().startsWith("https://"), onClick = {
                    if (activeEdit != null) {
                        vm.updateAppVersion(activeEdit.id, cleanName, vc, mc, mandatory, date, desc, changelog, apkUrl.trim())
                        editingVersion = null
                    } else {
                        vm.publishAppVersion(cleanName, vc, mc, mandatory, date, desc, changelog, apkUrl.trim())
                        showPublishDialog = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPublishDialog = false
                    editingVersion = null
                }) { Text(strings.cancel) }
            }
        )
    }
}
