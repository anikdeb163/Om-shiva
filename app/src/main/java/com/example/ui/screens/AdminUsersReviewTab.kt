package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.config.SuperAdminConfig
import com.example.localization.LocalAppStrings
import com.example.model.MemberProfile
import com.example.model.OrgPermission
import com.example.model.UserAccount
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.ErrorCrimsonBg
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.util.PdfGenerator
import com.example.viewmodel.AccessContext
import com.example.viewmodel.OmShivaViewModel

@Composable
fun AdminUsersReviewTab(
    vm: OmShivaViewModel,
    access: AccessContext,
    users: List<UserAccount>,
    members: List<MemberProfile>,
    modifier: Modifier = Modifier,
    onPromoteToAdmin: ((UserAccount, MemberProfile?) -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var filterStatus by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var expandedDocUserIds by remember { mutableStateOf(setOf<String>()) }
    var rejectingTarget by remember { mutableStateOf<Pair<UserAccount, MemberProfile?>?>(null) }
    var suspendingTarget by remember { mutableStateOf<Pair<UserAccount, MemberProfile?>?>(null) }
    var detailTarget by remember { mutableStateOf<Pair<UserAccount, MemberProfile?>?>(null) }
    var editingMember by remember { mutableStateOf<MemberProfile?>(null) }

    val canManageMembers = access.has(OrgPermission.MANAGE_MEMBERS)
    val canApprove = access.has(OrgPermission.APPROVE_MEMBERS)
    val canReview = canManageMembers || canApprove

    val counts = remember(users) {
        mapOf(
            "ALL" to users.size,
            "PENDING" to users.count { it.approvalStatus == "PENDING" },
            "APPROVED" to users.count { it.approvalStatus == "APPROVED" && it.accountStatus == "ACTIVE" },
            "REJECTED" to users.count { it.approvalStatus == "REJECTED" },
            "INCOMPLETE" to users.count { it.approvalStatus == "INCOMPLETE" },
            "SUSPENDED" to users.count { it.accountStatus == "SUSPENDED" }
        )
    }

    val filteredUsers = remember(users, filterStatus, searchQuery) {
        users.filter { u ->
            val matchesFilter = when (filterStatus) {
                "PENDING" -> u.approvalStatus == "PENDING"
                "APPROVED" -> u.approvalStatus == "APPROVED" && u.accountStatus == "ACTIVE"
                "REJECTED" -> u.approvalStatus == "REJECTED"
                "INCOMPLETE" -> u.approvalStatus == "INCOMPLETE"
                "SUSPENDED" -> u.accountStatus == "SUSPENDED"
                else -> true
            }
            val matchesQuery = searchQuery.isBlank() ||
                u.displayName.contains(searchQuery, ignoreCase = true) ||
                u.email.contains(searchQuery, ignoreCase = true) ||
                u.phone.contains(searchQuery, ignoreCase = true) ||
                u.userId.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }.sortedBy {
            when (it.approvalStatus) {
                "PENDING" -> 0
                "REJECTED" -> 1
                "INCOMPLETE" -> 2
                else -> 3
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("নাম, ইমেইল বা ফোন খুঁজুন...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("ALL", "PENDING", "APPROVED", "REJECTED", "INCOMPLETE", "SUSPENDED")) { status ->
                    FilterChip(
                        selected = filterStatus == status,
                        onClick = { filterStatus = status },
                        label = { Text("$status (${counts[status] ?: 0})") },
                        modifier = Modifier.testTag("admin_user_filter_$status")
                    )
                }
            }
        }

        if (filteredUsers.isEmpty()) {
            EmptyStateView("এই ফিল্টারে কোনো ব্যবহারকারী পাওয়া যায়নি।")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredUsers, key = { it.userId.ifBlank { it.id } }) { u ->
                    val resolvedUid = u.userId.ifBlank { u.id }
                    val member = members.firstOrNull { it.userId == resolvedUid }
                    val showDoc = expandedDocUserIds.contains(resolvedUid)
                    val rejectNote = u.rejectionReason.ifBlank { member?.rejectionReason.orEmpty() }

                    OmCard(onClick = { detailTarget = u to member }) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    member?.fullName?.ifBlank { u.displayName } ?: u.displayName.ifBlank { "New User" },
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    StatusPill(u.approvalStatus, u.approvalStatus)
                                    if (u.accountStatus != "ACTIVE") {
                                        StatusPill(u.accountStatus, u.accountStatus)
                                    }
                                }
                            }

                            Text(
                                listOfNotNull(
                                    u.email.takeIf { it.isNotBlank() },
                                    (member?.phone?.ifBlank { u.phone } ?: u.phone).takeIf { it.isNotBlank() },
                                    u.role
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )

                            if (u.authProviders.isNotEmpty()) {
                                Text(
                                    "Login Methods: ${u.authProviders.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RoyalBlueAccent
                                )
                            }

                            if (member != null) {
                                Surface(
                                    color = Color(0xFFF6F8FC),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Badge, contentDescription = null, tint = RoyalBlueAccent, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "ডকুমেন্ট: ${member.documentType.ifBlank { "-" }} • নম্বর: ${member.documentNumber.ifBlank { "-" }}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Text(
                                            "রক্ত: ${member.bloodGroup} • ঠিকানা: ${member.presentAddress.ifBlank { "-" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                        if (member.documentImageUrl.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    expandedDocUserIds = if (showDoc) expandedDocUserIds - resolvedUid else expandedDocUserIds + resolvedUid
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                            ) {
                                                Icon(
                                                    if (showDoc) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                    contentDescription = null
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (showDoc) "ডকুমেন্ট ছবি লুকান" else "ডকুমেন্ট ছবি দেখুন")
                                            }
                                            if (showDoc) {
                                                OmAsyncOrEncodedImage(
                                                    source = member.documentImageUrl,
                                                    contentDescription = "Member Document Photo",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(200.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    "সদস্য নিবন্ধন ফর্ম এখনো জমা দেওয়া হয়নি",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }

                            if (rejectNote.isNotBlank()) {
                                Surface(
                                    color = ErrorCrimsonBg,
                                    border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.3f)),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "কারণ: $rejectNote",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ErrorCrimson,
                                        modifier = Modifier.padding(8.dp)
                                    )
                                }
                            }

                            Text("UID: $resolvedUid", style = MaterialTheme.typography.labelSmall, color = TextSecondary)

                            OutlinedButton(
                                onClick = { detailTarget = u to member },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_user_details_$resolvedUid")
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, tint = RoyalBlueAccent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("বিস্তারিত প্রোফাইল দেখুন", color = RoyalBlueAccent)
                            }

                            if (canReview && !SuperAdminConfig.isSuperAdmin(resolvedUid)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (u.approvalStatus != "APPROVED" || u.accountStatus != "ACTIVE") {
                                        Button(
                                            onClick = {
                                                vm.reviewRegistration(
                                                    targetUid = resolvedUid,
                                                    memberId = member?.id.orEmpty(),
                                                    approve = true
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_approve_user_$resolvedUid")
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (u.accountStatus == "SUSPENDED") "সক্রিয় করুন" else "অনুমোদন")
                                        }
                                    }
                                    if (u.approvalStatus != "REJECTED" && u.accountStatus != "SUSPENDED") {
                                        OutlinedButton(
                                            onClick = { rejectingTarget = u to member },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_reject_user_$resolvedUid")
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = null, tint = ErrorCrimson, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("বাতিল", color = ErrorCrimson)
                                        }
                                    }
                                    if (u.accountStatus != "SUSPENDED") {
                                        OutlinedButton(
                                            onClick = { suspendingTarget = u to member },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_suspend_user_$resolvedUid")
                                        ) {
                                            Icon(Icons.Default.Block, contentDescription = null, tint = ErrorCrimson, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("স্থগিত", color = ErrorCrimson)
                                        }
                                    }
                                }
                            }

                            if (access.isSuperAdmin &&
                                onPromoteToAdmin != null &&
                                !SuperAdminConfig.isSuperAdmin(resolvedUid) &&
                                u.approvalStatus == "APPROVED" &&
                                u.accountStatus == "ACTIVE"
                            ) {
                                OutlinedButton(
                                    onClick = { onPromoteToAdmin(u.copy(userId = resolvedUid), member) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_promote_user_$resolvedUid")
                                ) {
                                    Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = SaffronPrimary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("অ্যাডমিন বানান / ভূমিকা দিন", color = SaffronPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (rejectingTarget != null) {
        val (u, m) = rejectingTarget!!
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingTarget = null },
            title = { Text("নিবন্ধন বাতিলের কারণ লিখুন") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${u.displayName}-এর নিবন্ধন কেন বাতিল করা হচ্ছে তা স্পষ্টভাবে লিখুন, যেন তিনি তথ্য সংশোধন করতে পারেন।")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("বাতিলের কারণ *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("reject_user_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson),
                    onClick = {
                        vm.reviewRegistration(
                            targetUid = u.userId,
                            memberId = m?.id.orEmpty(),
                            approve = false,
                            rejectionReason = reason.trim()
                        )
                        rejectingTarget = null
                    }
                ) { Text("নিবন্ধন বাতিল করুন") }
            },
            dismissButton = {
                TextButton(onClick = { rejectingTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    if (suspendingTarget != null) {
        val (u, m) = suspendingTarget!!
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { suspendingTarget = null },
            title = { Text("অ্যাকাউন্ট স্থগিত করুন") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${u.displayName}-এর অ্যাকাউন্ট স্থগিত (Suspend) করতে চাইলে কারণ লিখুন।")
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("স্থগিত করার কারণ *") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson),
                    onClick = {
                        vm.reviewRegistration(
                            targetUid = u.userId,
                            memberId = m?.id.orEmpty(),
                            approve = false,
                            rejectionReason = reason.trim(),
                            suspend = true
                        )
                        suspendingTarget = null
                    }
                ) { Text("স্থগিত করুন") }
            },
            dismissButton = {
                TextButton(onClick = { suspendingTarget = null }) { Text(strings.cancel) }
            }
        )
    }

    if (detailTarget != null) {
        val (u, m) = detailTarget!!
        val resolvedUid = u.userId.ifBlank { u.id }
        val profile = m ?: MemberProfile(
            id = "mem_$resolvedUid",
            userId = resolvedUid,
            fullName = u.displayName,
            phone = u.phone,
            email = u.email,
            photoUrl = u.photoUrl,
            status = if (u.accountStatus == "SUSPENDED") "SUSPENDED" else "INACTIVE",
            approvalStatus = u.approvalStatus,
            rejectionReason = u.rejectionReason
        )
        AdminMemberDetailDialog(
            member = profile,
            userAccount = u,
            canManageMembers = canManageMembers,
            canApprove = canApprove,
            onDismiss = { detailTarget = null },
            onEdit = {
                detailTarget = null
                editingMember = profile
            },
            onApprove = if (!SuperAdminConfig.isSuperAdmin(resolvedUid) && (u.approvalStatus != "APPROVED" || u.accountStatus != "ACTIVE")) {
                {
                    vm.reviewRegistration(
                        targetUid = resolvedUid,
                        memberId = m?.id.orEmpty(),
                        approve = true
                    )
                    detailTarget = null
                }
            } else null,
            onExportCardPdf = {
                val res = PdfGenerator.exportMembershipCardPdf(context, profile)
                res.onSuccess { PdfGenerator.sharePdf(context, it) }
                    .onFailure { vm.showMessage("PDF তৈরি ব্যর্থ হয়েছে: ${it.localizedMessage}") }
            }
        )
    }

    if (editingMember != null) {
        MemberFormDialog(
            initial = editingMember!!,
            isAdmin = canManageMembers,
            onDismiss = { editingMember = null },
            onSave = { updated, photoUri ->
                vm.saveMember(updated, photoUri)
                editingMember = null
            }
        )
    }
}
