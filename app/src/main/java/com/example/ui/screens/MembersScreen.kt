package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.config.SuperAdminConfig
import com.example.localization.LocalAppStrings
import com.example.model.MemberProfile
import com.example.model.OrgPermission
import com.example.model.PublicMemberProfile
import com.example.model.UserAccount
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.ZoomableScreenshotDialog
import com.example.ui.navigation.Routes
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.RoyalBlueLight
import com.example.ui.theme.SacredGold
import com.example.ui.theme.SacredGoldLight
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SoftGoldBorder
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarmCreamSurface
import com.example.util.PdfGenerator
import com.example.viewmodel.OmShivaViewModel
import com.example.viewmodel.UiState

@Composable
fun MembersScreen(
    vm: OmShivaViewModel,
    onNavigate: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val access by vm.accessContext.collectAsState()
    val membersState by vm.membersState.collectAsState()
    val publicDirState by vm.publicDirectoryMembers.collectAsState()
    val stats by vm.dashboardStats.collectAsState()

    val users by vm.allUsers.collectAsState()
    val admins by vm.administrators.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf("ALL") }
    var sortByName by remember { mutableStateOf(true) }
    var showFormDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<MemberProfile?>(null) }
    var previewPublicMember by remember { mutableStateOf<PublicMemberProfile?>(null) }
    var detailMember by remember { mutableStateOf<MemberProfile?>(null) }
    var promoteTarget by remember { mutableStateOf<MemberProfile?>(null) }

    val canManageMembers = access.has(OrgPermission.MANAGE_MEMBERS)
    val canApprove = access.has(OrgPermission.APPROVE_MEMBERS)
    val canViewFullDetails = canManageMembers || canApprove

    val allFullMembers = (membersState as? UiState.Success)?.data ?: emptyList()
    val ownFullMember = remember(allFullMembers, vm.currentUserId) {
        allFullMembers.firstOrNull { it.userId == vm.currentUserId }
    }
    val allDirectoryMembers = (publicDirState as? UiState.Success)?.data ?: emptyList()

    val visibleDirectoryMembers = remember(allDirectoryMembers, ownFullMember, searchQuery, filterStatus, sortByName) {
        val baseList = if (allDirectoryMembers.isNotEmpty()) {
            allDirectoryMembers.filter { it.approvalStatus == "APPROVED" || it.userId == vm.currentUserId }
        } else if (ownFullMember != null) {
            listOf(
                PublicMemberProfile(
                    id = ownFullMember.id,
                    userId = ownFullMember.userId,
                    membershipNumber = ownFullMember.membershipNumber,
                    fullName = ownFullMember.fullName,
                    bloodGroup = ownFullMember.bloodGroup,
                    photoUrl = ownFullMember.photoUrl,
                    category = ownFullMember.category,
                    status = ownFullMember.status,
                    approvalStatus = ownFullMember.approvalStatus,
                    joiningDate = ownFullMember.joiningDate
                )
            )
        } else {
            emptyList()
        }

        baseList
            .filter { m ->
                val matchesFilter = when (filterStatus) {
                    "ALL" -> true
                    "ACTIVE", "INACTIVE", "SUSPENDED" -> m.status == filterStatus
                    else -> m.category == filterStatus
                }
                val matchesSearch = searchQuery.isBlank() ||
                    m.fullName.contains(searchQuery, ignoreCase = true) ||
                    m.membershipNumber.contains(searchQuery, ignoreCase = true) ||
                    m.bloodGroup.contains(searchQuery, ignoreCase = true) ||
                    m.category.contains(searchQuery, ignoreCase = true)
                matchesFilter && matchesSearch
            }
            .let { list ->
                if (sortByName) list.sortedBy { it.fullName } else list.sortedByDescending { it.joiningDate }
            }
    }

    val filteredFullMembers = remember(allFullMembers, searchQuery, filterStatus, sortByName) {
        allFullMembers
            .filter { m ->
                (filterStatus == "ALL" || m.status == filterStatus || m.approvalStatus == filterStatus) &&
                    (searchQuery.isBlank() ||
                        m.fullName.contains(searchQuery, ignoreCase = true) ||
                        m.membershipNumber.contains(searchQuery, ignoreCase = true) ||
                        m.phone.contains(searchQuery, ignoreCase = true) ||
                        m.bloodGroup.contains(searchQuery, ignoreCase = true))
            }
            .let { list ->
                if (sortByName) list.sortedBy { it.fullName } else list.sortedByDescending { it.joiningDate }
            }
    }

    Scaffold(
        containerColor = IvoryBackground,
        topBar = {
            OmTopBar(
                title = if (canViewFullDetails) strings.membersTitle else "সদস্য তালিকা ও সংখ্যা",
                actions = {
                    IconButton(onClick = { onNavigate(Routes.DIGITAL_CARD) }) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = strings.scanQr, tint = RoyalBlueAccent)
                    }
                    if (canViewFullDetails) {
                        IconButton(onClick = { vm.syncDirectoryAndStats() }) {
                            Icon(Icons.Default.Sync, contentDescription = "Sync Directory", tint = RoyalBlueAccent)
                        }
                    }
                    if (canViewFullDetails && allFullMembers.isNotEmpty()) {
                        IconButton(onClick = {
                            val res = PdfGenerator.exportMemberListPdf(context, filteredFullMembers)
                            res.onSuccess { PdfGenerator.sharePdf(context, it) }
                                .onFailure { vm.showMessage("PDF failed: ${it.localizedMessage}") }
                        }) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = strings.exportPdf, tint = SaffronPrimary)
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (canViewFullDetails) {
                FloatingActionButton(
                    onClick = {
                        editingMember = null
                        showFormDialog = true
                    },
                    containerColor = SaffronPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_member_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.registerMember)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            if (!canViewFullDetails) {
                val approvedDirCount = allDirectoryMembers.count { it.approvalStatus == "APPROVED" }.toLong()
                val activeDirCount = allDirectoryMembers.count { it.approvalStatus == "APPROVED" && it.status == "ACTIVE" }.toLong()
                val totalCount = maxOf(stats?.totalMembers ?: 0L, approvedDirCount)
                val activeCount = maxOf(stats?.activeMembers ?: 0L, activeDirCount)

                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.2.dp, SacredGold.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .background(Brush.linearGradient(listOf(RoyalBlueAccent, Color(0xFF1F478E))))
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Groups, contentDescription = null, tint = SacredGoldLight, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "মোট সদস্য: $totalCount জন • সক্রিয়: $activeCount জন",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = SacredGoldLight, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "গোপনীয়তা সুরক্ষিত: অন্য সদস্যের ফোন, ইমেইল, ঠিকানা ও ডকুমেন্ট শুধু অ্যাডমিন দেখতে পারবেন।",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.92f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(if (canViewFullDetails) strings.search else "নাম, আইডি বা রক্তের গ্রুপ খুঁজুন...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
            )

            Spacer(Modifier.height(8.dp))

            val filterOptions = if (canViewFullDetails) {
                listOf("ALL", "ACTIVE", "PENDING", "INACTIVE", "SUSPENDED")
            } else {
                listOf("ALL", "ACTIVE", "LIFETIME", "GENERAL", "FOUNDER")
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filterOptions) { st ->
                    FilterChip(
                        selected = filterStatus == st,
                        onClick = { filterStatus = st },
                        label = { Text(st) }
                    )
                }
                item {
                    FilterChip(
                        selected = sortByName,
                        onClick = { sortByName = !sortByName },
                        label = { Text(if (sortByName) "Sort: Name" else "Sort: Joining") }
                    )
                }
            }

            if (canViewFullDetails) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Showing: ${filteredFullMembers.size}/${allFullMembers.size}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    val pendingUserCount = users.count { it.approvalStatus == "PENDING" }
                    if (pendingUserCount > 0) {
                        TextButton(onClick = { onNavigate("${Routes.ADMIN_PANEL}/1") }) {
                            Text("Pending Users ($pendingUserCount) • পর্যালোচনা →", color = SaffronPrimary, style = MaterialTheme.typography.labelSmall)
                        }
                    } else {
                        Text(
                            "Active: ${allFullMembers.count { it.status == "ACTIVE" }} • Pending: ${allFullMembers.count { it.approvalStatus == "PENDING" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoyalBlueAccent
                        )
                    }
                }

                when (membersState) {
                    is UiState.Loading -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = SaffronPrimary)
                        }
                    }
                    is UiState.Error -> EmptyStateView((membersState as UiState.Error).message)
                    is UiState.Success -> {
                        if (filteredFullMembers.isEmpty()) {
                            EmptyStateView(
                                message = strings.noDataYet,
                                actionLabel = strings.registerMember,
                                onAction = {
                                    editingMember = null
                                    showFormDialog = true
                                }
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = 88.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(filteredFullMembers, key = { it.id }) { member ->
                                    val canMakeAdmin = access.isSuperAdmin &&
                                        member.userId.isNotBlank() &&
                                        !SuperAdminConfig.isSuperAdmin(member.userId) &&
                                        member.approvalStatus == "APPROVED"
                                    AdminMemberCard(
                                        member = member,
                                        canManageMembers = canManageMembers,
                                        canApprove = canApprove,
                                        isOwnProfile = member.userId == vm.currentUserId,
                                        onViewDetails = { detailMember = member },
                                        onIdCard = { onNavigate(Routes.DIGITAL_CARD) },
                                        onEdit = {
                                            editingMember = member
                                            showFormDialog = true
                                        },
                                        onApprove = { vm.updateMemberApproval(member, "APPROVED", "ACTIVE") },
                                        onDeactivate = { vm.updateMemberApproval(member, member.approvalStatus, "INACTIVE") },
                                        onActivate = { vm.updateMemberApproval(member, "APPROVED", "ACTIVE") },
                                        onMakeAdmin = if (canMakeAdmin) { { promoteTarget = member } } else null
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("প্রদর্শিত সদস্য: ${visibleDirectoryMembers.size} জন", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(
                        "সীমিত প্রোফাইল ডিরেক্টরি",
                        style = MaterialTheme.typography.labelSmall,
                        color = RoyalBlueAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                when (publicDirState) {
                    is UiState.Loading -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = SaffronPrimary)
                        }
                    }
                    is UiState.Error -> EmptyStateView((publicDirState as UiState.Error).message)
                    is UiState.Success -> {
                        if (visibleDirectoryMembers.isEmpty()) {
                            EmptyStateView(strings.noDataYet)
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(bottom = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(visibleDirectoryMembers, key = { it.id }) { dirMember ->
                                    val isMe = dirMember.userId == vm.currentUserId
                                    OmCard(onClick = { previewPublicMember = dirMember }) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (dirMember.photoUrl.isNotBlank()) {
                                                    OmAsyncOrEncodedImage(
                                                        source = dirMember.photoUrl,
                                                        contentDescription = dirMember.fullName,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.size(50.dp).clip(CircleShape)
                                                    )
                                                } else {
                                                    Surface(
                                                        color = RoyalBlueLight,
                                                        shape = CircleShape,
                                                        modifier = Modifier.size(48.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(Icons.Default.Person, contentDescription = null, tint = RoyalBlueAccent)
                                                        }
                                                    }
                                                }
                                                Spacer(Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = if (isMe) "${dirMember.fullName} (আপনি)" else dirMember.fullName,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = "${dirMember.membershipNumber} • ${dirMember.category}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = TextSecondary
                                                    )
                                                    Text(
                                                        text = "রক্তের গ্রুপ: ${dirMember.bloodGroup}${if (dirMember.joiningDate.isNotBlank()) " • যোগদান: ${dirMember.joiningDate}" else ""}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = RoyalBlueAccent
                                                    )
                                                }
                                                StatusPill(dirMember.status, dirMember.status)
                                            }
                                            if (isMe && ownFullMember != null) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    OutlinedButton(
                                                        onClick = { onNavigate(Routes.DIGITAL_CARD) },
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("ডিজিটাল ID")
                                                    }
                                                    OutlinedButton(
                                                        onClick = {
                                                            editingMember = ownFullMember
                                                            showFormDialog = true
                                                        },
                                                        modifier = Modifier.heightIn(min = 48.dp)
                                                    ) {
                                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(strings.edit)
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
        }
    }

    if (previewPublicMember != null) {
        val m = previewPublicMember!!
        AlertDialog(
            onDismissRequest = { previewPublicMember = null },
            title = { Text("সদস্য প্রোফাইল (সীমিত তথ্য)") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (m.photoUrl.isNotBlank()) {
                        OmAsyncOrEncodedImage(
                            source = m.photoUrl,
                            contentDescription = m.fullName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(84.dp).clip(CircleShape)
                        )
                    } else {
                        Surface(color = WarmCreamSurface, shape = CircleShape, modifier = Modifier.size(72.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = RoyalBlueAccent, modifier = Modifier.size(36.dp))
                            }
                        }
                    }
                    Text(m.fullName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    StatusPill(m.status, m.status)
                    Surface(
                        color = WarmCreamSurface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SacredGold.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("সদস্য নং: ${m.membershipNumber}", style = MaterialTheme.typography.bodyMedium)
                            Text("শ্রেণি: ${m.category}", style = MaterialTheme.typography.bodyMedium)
                            Text("রক্তের গ্রুপ: ${m.bloodGroup}", style = MaterialTheme.typography.bodyMedium)
                            if (m.joiningDate.isNotBlank()) {
                                Text("যোগদানের তারিখ: ${m.joiningDate}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "নিরাপত্তার স্বার্থে ফোন নম্বর, ঠিকানা ও ব্যক্তিগত ডকুমেন্ট গোপন রাখা হয়েছে।",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewPublicMember = null }) { Text("ঠিক আছে") }
            }
        )
    }

    if (showFormDialog) {
        MemberFormDialog(
            initial = editingMember ?: MemberProfile(
                userId = vm.currentUserId,
                fullName = access.userAccount?.displayName ?: "",
                email = access.userAccount?.email ?: "",
                phone = access.userAccount?.phone ?: ""
            ),
            isAdmin = canManageMembers,
            onDismiss = { showFormDialog = false },
            onSave = { member, photoUri ->
                vm.saveMember(member, photoUri)
                showFormDialog = false
            }
        )
    }

    if (detailMember != null) {
        val m = detailMember!!
        val matchedUser = users.firstOrNull { (it.userId.ifBlank { it.id }) == m.userId }
        AdminMemberDetailDialog(
            member = m,
            userAccount = matchedUser,
            canManageMembers = canManageMembers,
            canApprove = canApprove,
            onDismiss = { detailMember = null },
            onEdit = {
                detailMember = null
                editingMember = m
                showFormDialog = true
            },
            onApprove = if (m.approvalStatus != "APPROVED") {
                {
                    vm.updateMemberApproval(m, "APPROVED", "ACTIVE")
                    detailMember = null
                }
            } else null,
            onExportCardPdf = {
                val res = PdfGenerator.exportMembershipCardPdf(context, m)
                res.onSuccess { PdfGenerator.sharePdf(context, it) }
                    .onFailure { vm.showMessage("PDF তৈরি ব্যর্থ হয়েছে: ${it.localizedMessage}") }
            }
        )
    }

    if (promoteTarget != null) {
        val m = promoteTarget!!
        AssignAdminFromMemberDialog(
            users = users,
            members = allFullMembers,
            existingAdmins = admins,
            initialTargetUid = m.userId,
            initialDisplayName = m.fullName,
            onDismiss = { promoteTarget = null },
            onAssign = { uid, name, role, perms, active ->
                vm.assignAdminRole(uid, name, role, perms, active)
                promoteTarget = null
            }
        )
    }
}

@Composable
private fun AdminMemberCard(
    member: MemberProfile,
    canManageMembers: Boolean,
    canApprove: Boolean,
    isOwnProfile: Boolean,
    onViewDetails: () -> Unit,
    onIdCard: () -> Unit,
    onEdit: () -> Unit,
    onApprove: () -> Unit,
    onDeactivate: () -> Unit,
    onActivate: () -> Unit,
    onMakeAdmin: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    OmCard(onClick = onViewDetails) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (member.photoUrl.isNotBlank()) {
                    OmAsyncOrEncodedImage(
                        source = member.photoUrl,
                        contentDescription = member.fullName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(50.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Icon(
                        Icons.Default.Person,
                        contentDescription = null,
                        tint = RoyalBlueAccent,
                        modifier = Modifier.size(44.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(member.fullName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${member.membershipNumber} • ${member.category} • Blood: ${member.bloodGroup}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Text(member.phone, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Column(horizontalAlignment = Alignment.End) {
                    StatusPill(member.status, member.status)
                    Spacer(Modifier.height(4.dp))
                    StatusPill(member.approvalStatus, member.approvalStatus)
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    OutlinedButton(
                        onClick = onViewDetails,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("member_details_btn_${member.id}")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("বিস্তারিত")
                    }
                }
                item {
                    OutlinedButton(onClick = onIdCard, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ID")
                    }
                }
                if (canManageMembers || isOwnProfile) {
                    item {
                        OutlinedButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.edit)
                        }
                    }
                }
                if ((canApprove || canManageMembers) && member.approvalStatus != "APPROVED") {
                    item {
                        Button(onClick = onApprove, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.approve)
                        }
                    }
                } else if (canManageMembers && member.status == "ACTIVE") {
                    item {
                        TextButton(onClick = onDeactivate, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Deactivate")
                        }
                    }
                } else if (canManageMembers && member.status != "ACTIVE") {
                    item {
                        TextButton(onClick = onActivate, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text("Activate")
                        }
                    }
                }
            }
            if (onMakeAdmin != null) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onMakeAdmin,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = SaffronPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("অ্যাডমিন বানান / ভূমিকা দিন", color = SaffronPrimary)
                }
            }
        }
    }
}

@Composable
internal fun AdminMemberDetailDialog(
    member: MemberProfile,
    userAccount: UserAccount? = null,
    canManageMembers: Boolean,
    canApprove: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onApprove: (() -> Unit)? = null,
    onExportCardPdf: () -> Unit
) {
    var zoomDoc by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("সদস্যের সম্পূর্ণ প্রোফাইল") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val photoSrc = member.photoUrl.ifBlank { userAccount?.photoUrl.orEmpty() }
                    if (photoSrc.isNotBlank()) {
                        OmAsyncOrEncodedImage(
                            source = photoSrc,
                            contentDescription = member.fullName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(70.dp).clip(CircleShape)
                        )
                    } else {
                        Surface(color = WarmCreamSurface, shape = CircleShape, modifier = Modifier.size(64.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = RoyalBlueAccent, modifier = Modifier.size(34.dp))
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            member.fullName.ifBlank { userAccount?.displayName ?: "-" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "সদস্য নং: ${member.membershipNumber.ifBlank { "-" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = RoyalBlueAccent
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(member.status.ifBlank { "ACTIVE" }, member.status.ifBlank { "ACTIVE" })
                            StatusPill(member.approvalStatus.ifBlank { "PENDING" }, member.approvalStatus.ifBlank { "PENDING" })
                        }
                    }
                }

                Surface(
                    color = WarmCreamSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SoftGoldBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        DetailInfoRow("পিতার নাম", member.fatherName)
                        DetailInfoRow("মাতার নাম", member.motherName)
                        DetailInfoRow("জন্ম তারিখ", member.dateOfBirth)
                        DetailInfoRow("লিঙ্গ", member.gender)
                        DetailInfoRow("রক্তের গ্রুপ", member.bloodGroup)
                        DetailInfoRow("মোবাইল", member.phone.ifBlank { userAccount?.phone.orEmpty() })
                        DetailInfoRow("ইমেইল", member.email.ifBlank { userAccount?.email.orEmpty() })
                        DetailInfoRow("পেশা", member.occupation)
                        DetailInfoRow("বর্তমান ঠিকানা", member.presentAddress)
                        DetailInfoRow("স্থায়ী ঠিকানা", member.permanentAddress)
                        DetailInfoRow("জরুরি যোগাযোগ", member.emergencyContact)
                        DetailInfoRow("সদস্যের ধরণ", member.category)
                        DetailInfoRow("যোগদানের তারিখ", member.joiningDate)
                        DetailInfoRow("পরিচয়পত্রের ধরণ", member.documentType)
                        DetailInfoRow("পরিচয়পত্র নম্বর", member.documentNumber)
                        if (userAccount != null && userAccount.authProviders.isNotEmpty()) {
                            DetailInfoRow("লগইন মেথড", userAccount.authProviders.joinToString(", "))
                        }
                        DetailInfoRow("Firebase UID", member.userId.ifBlank { userAccount?.userId.orEmpty() })
                    }
                }

                val rejectText = member.rejectionReason.ifBlank { userAccount?.rejectionReason.orEmpty() }
                if (rejectText.isNotBlank()) {
                    Surface(
                        color = ErrorCrimsonBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "বাতিল / স্থগিত কারণ: $rejectText",
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorCrimson,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (member.documentImageUrl.isNotBlank()) {
                    Text("সংযুক্ত পরিচয়পত্রের ছবি (বড় করতে ট্যাপ করুন):", style = MaterialTheme.typography.labelMedium, color = RoyalBlueAccent)
                    OmAsyncOrEncodedImage(
                        source = member.documentImageUrl,
                        contentDescription = "Member Document Photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { zoomDoc = true }
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canManageMembers) {
                        OutlinedButton(
                            onClick = onEdit,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("detail_edit_member_btn")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("সম্পাদনা")
                        }
                    }
                    OutlinedButton(
                        onClick = onExportCardPdf,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("detail_card_pdf_btn")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("কার্ড PDF")
                    }
                }
                if ((canApprove || canManageMembers) && onApprove != null) {
                    Button(
                        onClick = onApprove,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("detail_approve_member_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("সদস্য অনুমোদন করুন")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("বন্ধ করুন") }
        }
    )

    if (zoomDoc && member.documentImageUrl.isNotBlank()) {
        ZoomableScreenshotDialog(
            source = member.documentImageUrl,
            title = "সদস্যের পরিচয়পত্র (${member.documentType.ifBlank { "NID" }})",
            onDismiss = { zoomDoc = false }
        )
    }
}

@Composable
private fun DetailInfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("$label:", style = MaterialTheme.typography.labelMedium, color = TextSecondary, modifier = Modifier.weight(0.42f))
        Text(value.ifBlank { "-" }, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, modifier = Modifier.weight(0.58f))
    }
}

@Composable
fun MemberFormDialog(
    initial: MemberProfile,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onSave: (MemberProfile, Uri?) -> Unit
) {
    val strings = LocalAppStrings.current
    var fullName by remember(initial.id, initial.userId) { mutableStateOf(initial.fullName) }
    var fatherName by remember(initial.id, initial.userId) { mutableStateOf(initial.fatherName) }
    var motherName by remember(initial.id, initial.userId) { mutableStateOf(initial.motherName) }
    var dob by remember(initial.id, initial.userId) { mutableStateOf(initial.dateOfBirth) }
    var gender by remember(initial.id, initial.userId) { mutableStateOf(initial.gender) }
    var bloodGroup by remember(initial.id, initial.userId) { mutableStateOf(initial.bloodGroup) }
    var phone by remember(initial.id, initial.userId) { mutableStateOf(initial.phone) }
    var email by remember(initial.id, initial.userId) { mutableStateOf(initial.email) }
    var presentAddress by remember(initial.id, initial.userId) { mutableStateOf(initial.presentAddress) }
    var permanentAddress by remember(initial.id, initial.userId) { mutableStateOf(initial.permanentAddress) }
    var occupation by remember(initial.id, initial.userId) { mutableStateOf(initial.occupation) }
    var category by remember(initial.id, initial.userId) { mutableStateOf(initial.category) }
    var emergencyContact by remember(initial.id, initial.userId) { mutableStateOf(initial.emergencyContact) }
    var pickedUri by remember(initial.id, initial.userId) { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pickedUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) strings.registerMember else strings.edit) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, SoftGoldBorder),
                        color = WarmCreamSurface
                    ) {
                        when {
                            pickedUri != null -> AsyncImage(
                                model = pickedUri,
                                contentDescription = "Selected Member Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(64.dp)
                            )
                            initial.photoUrl.isNotBlank() -> OmAsyncOrEncodedImage(
                                source = initial.photoUrl,
                                contentDescription = "Current Member Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(64.dp)
                            )
                            else -> Box(
                                modifier = Modifier.size(64.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = RoyalBlueAccent)
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                pickedUri != null -> "নতুন ছবি নির্বাচিত"
                                initial.photoUrl.isNotBlank() -> "ছবি পরিবর্তন করুন"
                                else -> "সদস্যের ছবি বাছাই করুন"
                            }
                        )
                    }
                }
                OutlinedTextField(fullName, { fullName = it }, label = { Text("Full Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(fatherName, { fatherName = it }, label = { Text("Father's Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(motherName, { motherName = it }, label = { Text("Mother's Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(dob, { dob = it }, label = { Text("Date of Birth (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Phone (অন্তত ৫ সংখ্যা)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(occupation, { occupation = it }, label = { Text("Occupation") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(presentAddress, { presentAddress = it }, label = { Text("Present Address") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(permanentAddress, { permanentAddress = it }, label = { Text("Permanent Address") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(emergencyContact, { emergencyContact = it }, label = { Text("Emergency Contact") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Blood Group", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")) { bg ->
                        FilterChip(selected = bloodGroup == bg, onClick = { bloodGroup = bg }, label = { Text(bg) })
                    }
                }
                Text("Gender", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("MALE", "FEMALE", "OTHER")) { g ->
                        FilterChip(selected = gender == g, onClick = { gender = g }, label = { Text(g) })
                    }
                }
                if (isAdmin) {
                    Text("সদস্যের ধরণ (Category)", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(
                            listOf(
                                "GENERAL" to "সাধারণ সদস্য",
                                "LIFETIME" to "আজীবন সদস্য",
                                "PATRON" to "উপদেষ্টা / পৃষ্ঠপোষক",
                                "YOUTH" to "যুব সদস্য",
                                "FOUNDER" to "প্রতিষ্ঠাতা সদস্য"
                            )
                        ) { (cat, label) ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(label) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = fullName.trim().length >= 2,
                onClick = {
                    onSave(
                        initial.copy(
                            fullName = fullName.trim(),
                            fatherName = fatherName.trim(),
                            motherName = motherName.trim(),
                            dateOfBirth = dob.trim(),
                            gender = gender,
                            bloodGroup = bloodGroup,
                            phone = phone.trim(),
                            email = email.trim(),
                            presentAddress = presentAddress.trim(),
                            permanentAddress = permanentAddress.trim(),
                            occupation = occupation.trim(),
                            category = category,
                            emergencyContact = emergencyContact.trim()
                        ),
                        pickedUri
                    )
                }
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
