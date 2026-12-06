package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bloodtype
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.BloodDonor
import com.example.model.Committee
import com.example.model.OrgPermission
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateOnly
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.OmShivaViewModel
import com.example.viewmodel.UiState

@Composable
fun CommitteesScreen(vm: OmShivaViewModel, onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    val access by vm.accessContext.collectAsState()
    val committees by vm.committees.collectAsState()
    val committeeMembers by vm.committeeMembers.collectAsState()

    var showCurrentOnly by remember { mutableStateOf(true) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var targetCommitteeForMember by remember { mutableStateOf<Committee?>(null) }
    val canManage = access.has(OrgPermission.MANAGE_COMMITTEES)

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.committeesTitle, onBack = onBack) },
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(onClick = { showCreateDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Create Committee")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.padding(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = showCurrentOnly, onClick = { showCurrentOnly = true }, label = { Text("Current Committees") })
                FilterChip(selected = !showCurrentOnly, onClick = { showCurrentOnly = false }, label = { Text("Archive") })
            }
            val list = committees.filter { it.currentCommittee == showCurrentOnly }
            if (list.isEmpty()) {
                EmptyStateView(strings.noDataYet)
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(list, key = { it.id }) { com ->
                        val members = committeeMembers.filter { it.committeeId == com.id }
                        OmCard {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(com.name, style = MaterialTheme.typography.titleMedium)
                                    StatusPill(if (com.currentCommittee) "ACTIVE" else "ARCHIVE", if (com.currentCommittee) "ACTIVE" else "NEUTRAL")
                                }
                                Text("${com.category} • Term: ${com.termDuration} • Appointed: ${com.appointmentDate}", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                                if (com.description.isNotBlank()) {
                                    Text(com.description, style = MaterialTheme.typography.bodyMedium)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("Committee Members (${members.size})", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                                members.forEach { m ->
                                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("${m.memberName} — ${m.position}", style = MaterialTheme.typography.bodyMedium)
                                        if (canManage) {
                                            IconButton(onClick = { vm.removeCommitteeMember(m.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = strings.delete)
                                            }
                                        }
                                    }
                                }
                                if (canManage) {
                                    OutlinedButton(onClick = { targetCommitteeForMember = com }) {
                                        Text("+ Add Committee Member")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("EXECUTIVE") }
        var term by remember { mutableStateOf("2026-2028") }
        var date by remember { mutableStateOf("2026-01-01") }
        var desc by remember { mutableStateOf("") }
        var current by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Committee") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Committee Name *") }, singleLine = true)
                    OutlinedTextField(cat, { cat = it }, label = { Text("Category *") }, singleLine = true)
                    OutlinedTextField(term, { term = it }, label = { Text("Term Duration *") }, singleLine = true)
                    OutlinedTextField(date, { date = it }, label = { Text("Appointment Date *") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = current, onCheckedChange = { current = it })
                        Text("Active Current Committee")
                    }
                }
            },
            confirmButton = {
                Button(enabled = name.trim().length >= 2, onClick = {
                    vm.saveCommittee(Committee(name = name, category = cat, termDuration = term, appointmentDate = date, currentCommittee = current, description = desc))
                    showCreateDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (targetCommitteeForMember != null) {
        var memberName by remember { mutableStateOf("") }
        var position by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { targetCommitteeForMember = null },
            title = { Text("Add Member to ${targetCommitteeForMember!!.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(memberName, { memberName = it }, label = { Text("Member Name *") }, singleLine = true)
                    OutlinedTextField(position, { position = it }, label = { Text("Position *") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(enabled = memberName.trim().length >= 2 && position.trim().length >= 2, onClick = {
                    vm.addCommitteeMember(targetCommitteeForMember!!.id, "manual_${System.currentTimeMillis()}", memberName, position, "2026-01-01")
                    targetCommitteeForMember = null
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { targetCommitteeForMember = null }) { Text(strings.cancel) } }
        )
    }
}

@Composable
fun WelfareScreen(vm: OmShivaViewModel, onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    val access by vm.accessContext.collectAsState()
    val apps by vm.welfareApplications.collectAsState()
    val canReview = access.has(OrgPermission.MANAGE_WELFARE)
    var showApplyDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.welfareTitle, onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showApplyDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                Icon(Icons.Default.Add, contentDescription = "Apply for Welfare")
            }
        }
    ) { padding ->
        if (apps.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) { EmptyStateView(strings.noDataYet) }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(apps, key = { it.id }) { app ->
                    OmCard {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(app.beneficiaryName, style = MaterialTheme.typography.titleMedium)
                                StatusPill(app.status, app.status)
                            }
                            Text("${app.assistanceType} • Requested: ${formatCurrency(app.requestedAmount)}", style = MaterialTheme.typography.bodyMedium, color = RoyalBlueAccent)
                            if (app.approvedAmount > 0) {
                                Text("Approved/Disbursed: ${formatCurrency(app.approvedAmount)}", style = MaterialTheme.typography.bodyMedium, color = SuccessGreen)
                            }
                            Text(app.description, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            if (app.adminNotes.isNotBlank()) {
                                Text("Admin Notes: ${app.adminNotes}", style = MaterialTheme.typography.labelSmall)
                            }
                            if (canReview && app.status == "PENDING") {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { vm.reviewWelfare(app.id, "APPROVED", app.requestedAmount, "Approved by coordinator") }) {
                                        Text(strings.approve)
                                    }
                                    OutlinedButton(onClick = { vm.reviewWelfare(app.id, "REJECTED", 0.0, "Declined") }) {
                                        Text(strings.reject)
                                    }
                                }
                            } else if (canReview && app.status == "APPROVED") {
                                Spacer(Modifier.height(8.dp))
                                Button(onClick = { vm.reviewWelfare(app.id, "DISBURSED", app.approvedAmount, "Assistance disbursed") }) {
                                    Text("Mark Disbursed")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showApplyDialog) {
        var beneficiary by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("FINANCIAL") }
        var amount by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showApplyDialog = false },
            title = { Text("Welfare Assistance Application") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(beneficiary, { beneficiary = it }, label = { Text("Beneficiary Name *") }, singleLine = true)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("FINANCIAL", "MEDICAL", "EDUCATIONAL", "EMERGENCY", "POOR_FAMILY")) { t ->
                            FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.replace('_', ' ')) })
                        }
                    }
                    OutlinedTextField(amount, { amount = it }, label = { Text("Requested Amount *") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Reason & Details *") })
                }
            },
            confirmButton = {
                val amt = amount.toDoubleOrNull() ?: 0.0
                Button(enabled = beneficiary.trim().length >= 2 && amt > 0 && desc.trim().length >= 4, onClick = {
                    vm.submitWelfare(beneficiary, type, amt, desc)
                    showApplyDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showApplyDialog = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
fun BloodDonorsScreen(vm: OmShivaViewModel, onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    val access by vm.accessContext.collectAsState()
    val donors by vm.bloodDonors.collectAsState()

    var bloodFilter by remember { mutableStateOf("ALL") }
    var editingDonor by remember { mutableStateOf<BloodDonor?>(null) }
    var deletingDonor by remember { mutableStateOf<BloodDonor?>(null) }

    val canSeeContacts = access.has(OrgPermission.MANAGE_MEMBERS) || access.has(OrgPermission.MANAGE_WELFARE)

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.bloodDonorsTitle, onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingDonor = BloodDonor(
                        donorUid = vm.currentUserId,
                        donorName = access.userAccount?.displayName ?: "",
                        bloodGroup = "O+",
                        phone = access.userAccount?.phone ?: "",
                        available = true
                    )
                },
                containerColor = ErrorCrimson,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_blood_donor_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Register Donor")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            LazyRow(contentPadding = PaddingValues(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(listOf("ALL", "A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")) { bg ->
                    FilterChip(selected = bloodFilter == bg, onClick = { bloodFilter = bg }, label = { Text(bg) })
                }
            }
            if (!canSeeContacts) {
                Text(
                    "Note: Donor contact numbers are privacy-protected and visible only to the donor and authorized coordinators.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
            val list = donors.filter { bloodFilter == "ALL" || it.bloodGroup == bloodFilter }
            if (list.isEmpty()) {
                EmptyStateView(strings.noDataYet, Icons.Default.Bloodtype)
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp, 6.dp, 16.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(list, key = { it.id }) { d ->
                        val canEditOrDelete = canSeeContacts || d.donorUid == vm.currentUserId
                        OmCard {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${d.donorName} (${d.bloodGroup})", style = MaterialTheme.typography.titleMedium, color = ErrorCrimson, modifier = Modifier.weight(1f))
                                    StatusPill(if (d.available) "AVAILABLE" else "UNAVAILABLE", if (d.available) "ACTIVE" else "INACTIVE")
                                }
                                Text("Location: ${d.location}", style = MaterialTheme.typography.bodyMedium)
                                if (canEditOrDelete) {
                                    Text("Phone: ${d.phone}", style = MaterialTheme.typography.bodyMedium, color = RoyalBlueAccent)
                                }
                                if (d.lastDonationDate.isNotBlank()) {
                                    Text("Last Donation: ${d.lastDonationDate}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                                if (canEditOrDelete) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        IconButton(
                                            onClick = { editingDonor = d },
                                            modifier = Modifier.testTag("edit_donor_${d.id}")
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = strings.edit, tint = RoyalBlueAccent)
                                        }
                                        IconButton(
                                            onClick = { deletingDonor = d },
                                            modifier = Modifier.testTag("delete_donor_${d.id}")
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = ErrorCrimson)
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

    if (editingDonor != null) {
        val current = editingDonor!!
        var name by remember(current.id) { mutableStateOf(current.donorName) }
        var bg by remember(current.id) { mutableStateOf(current.bloodGroup.ifBlank { "O+" }) }
        var phone by remember(current.id) { mutableStateOf(current.phone) }
        var location by remember(current.id) { mutableStateOf(current.location) }
        var lastDate by remember(current.id) { mutableStateOf(current.lastDonationDate) }
        var available by remember(current.id) { mutableStateOf(current.available) }

        AlertDialog(
            onDismissRequest = { editingDonor = null },
            title = { Text(if (current.id.isBlank()) "Register Blood Donor" else "রক্তদাতার তথ্য সম্পাদনা") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Donor Name *") }, singleLine = true)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")) { b ->
                            FilterChip(selected = bg == b, onClick = { bg = b }, label = { Text(b) })
                        }
                    }
                    OutlinedTextField(phone, { phone = it }, label = { Text("Contact Phone *") }, singleLine = true)
                    OutlinedTextField(location, { location = it }, label = { Text("Location / Area *") }, singleLine = true)
                    OutlinedTextField(lastDate, { lastDate = it }, label = { Text("Last Donation Date") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = available, onCheckedChange = { available = it })
                        Text("Currently Available")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.trim().length >= 2 && phone.trim().length >= 5 && location.trim().length >= 2,
                    onClick = {
                        vm.saveBloodDonor(
                            current.copy(
                                donorUid = current.donorUid.ifBlank { vm.currentUserId },
                                donorName = name.trim(),
                                bloodGroup = bg,
                                phone = phone.trim(),
                                location = location.trim(),
                                available = available,
                                lastDonationDate = lastDate.trim()
                            )
                        )
                        editingDonor = null
                    },
                    modifier = Modifier.testTag("save_blood_donor_btn")
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingDonor = null }) { Text(strings.cancel) } }
        )
    }

    if (deletingDonor != null) {
        ConfirmActionDialog(
            title = "রক্তদাতার তথ্য মুছে ফেলুন",
            message = "\"${deletingDonor!!.donorName}\" (${deletingDonor!!.bloodGroup}) তালিকা থেকে মুছে ফেলতে চান?",
            confirmLabel = strings.delete,
            isDestructive = true,
            onConfirm = {
                vm.deleteBloodDonor(deletingDonor!!.id)
                deletingDonor = null
            },
            onDismiss = { deletingDonor = null }
        )
    }
}

@Composable
fun PollsScreen(vm: OmShivaViewModel, onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    val access by vm.accessContext.collectAsState()
    val polls by vm.polls.collectAsState()
    val myVotes by vm.userPollVotes.collectAsState()
    val canManage = access.has(OrgPermission.MANAGE_POLLS)
    var showCreateDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.pollsTitle, onBack = onBack) },
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(onClick = { showCreateDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                    Icon(Icons.Default.Add, contentDescription = "Create Poll")
                }
            }
        }
    ) { padding ->
        if (polls.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding)) { EmptyStateView(strings.noDataYet, Icons.Default.HowToVote) }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(polls, key = { it.id }) { poll ->
                    val existingVote = myVotes.firstOrNull { it.pollId == poll.id }
                    val totalVotes = poll.optionCounts.sum().coerceAtLeast(1L)
                    val expired = poll.deadlineMillis < System.currentTimeMillis()
                    OmCard {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(poll.question, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                StatusPill(if (expired || !poll.active) "CLOSED" else "OPEN", if (expired || !poll.active) "INACTIVE" else "ACTIVE")
                            }
                            Text("Deadline: ${formatDateOnly(poll.deadlineMillis)} • Total Votes: ${poll.optionCounts.sum()}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Spacer(Modifier.height(10.dp))
                            poll.options.forEachIndexed { idx, opt ->
                                val count = poll.optionCounts.getOrElse(idx) { 0L }
                                val pct = count.toFloat() / totalVotes.toFloat()
                                val selectedByMe = existingVote?.selectedOptionIndex?.toInt() == idx
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(if (selectedByMe) "✓ $opt" else opt, style = MaterialTheme.typography.bodyMedium)
                                        Text("$count", style = MaterialTheme.typography.labelSmall, color = RoyalBlueAccent)
                                    }
                                    LinearProgressIndicator(
                                        progress = { pct },
                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                                        color = if (selectedByMe) SaffronPrimary else RoyalBlueAccent
                                    )
                                    if (existingVote == null && !expired && poll.active) {
                                        TextButton(onClick = { vm.voteInPoll(poll, idx) }) {
                                            Text(strings.voteNow)
                                        }
                                    }
                                }
                            }
                            if (existingVote != null) {
                                Text(strings.alreadyVoted, style = MaterialTheme.typography.labelSmall, color = SuccessGreen)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var question by remember { mutableStateOf("") }
        var opt1 by remember { mutableStateOf("") }
        var opt2 by remember { mutableStateOf("") }
        var opt3 by remember { mutableStateOf("") }
        var days by remember { mutableStateOf("7") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Poll") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(question, { question = it }, label = { Text("Question *") })
                    OutlinedTextField(opt1, { opt1 = it }, label = { Text("Option 1 *") }, singleLine = true)
                    OutlinedTextField(opt2, { opt2 = it }, label = { Text("Option 2 *") }, singleLine = true)
                    OutlinedTextField(opt3, { opt3 = it }, label = { Text("Option 3 (optional)") }, singleLine = true)
                    OutlinedTextField(days, { days = it }, label = { Text("Duration (days)") }, singleLine = true)
                }
            },
            confirmButton = {
                val opts = listOf(opt1, opt2, opt3).filter { it.isNotBlank() }
                Button(enabled = question.trim().length >= 4 && opts.size >= 2, onClick = {
                    val d = days.toLongOrNull() ?: 7L
                    vm.createPoll(question, opts, System.currentTimeMillis() + d * 86400000L)
                    showCreateDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text(strings.cancel) } }
        )
    }
}

@Composable
fun ComplaintsAndSuggestionsScreen(vm: OmShivaViewModel, onBack: () -> Unit) {
    val strings = LocalAppStrings.current
    val access by vm.accessContext.collectAsState()
    val complaints by vm.complaints.collectAsState()
    val suggestions by vm.suggestions.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSubmitDialog by remember { mutableStateOf(false) }
    var respondingItem by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    val canResolve = access.has(OrgPermission.MANAGE_COMPLAINTS)

    Scaffold(
        containerColor = IvoryBackground,
        topBar = { OmTopBar(title = strings.complaintsTitle, onBack = onBack) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showSubmitDialog = true }, containerColor = SaffronPrimary, contentColor = Color.White) {
                Icon(Icons.Default.Add, contentDescription = "Submit Feedback")
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Complaints") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Suggestions") })
            }
            LazyColumn(contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 88.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (selectedTab == 0) {
                    if (complaints.isEmpty()) item { EmptyStateView(strings.noDataYet) }
                    items(complaints, key = { it.id }) { c ->
                        OmCard {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(c.subject, style = MaterialTheme.typography.titleMedium)
                                    StatusPill(c.status, c.status)
                                }
                                Text("${c.category} • By: ${if (c.anonymous) "Anonymous" else c.submittedByName}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Spacer(Modifier.height(4.dp))
                                Text(c.description, style = MaterialTheme.typography.bodyMedium)
                                if (c.adminResponse.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Admin Response: ${c.adminResponse}", style = MaterialTheme.typography.bodyMedium, color = RoyalBlueAccent)
                                }
                                if (canResolve) {
                                    TextButton(onClick = { respondingItem = Triple("complaints", c.id, c.subject) }) {
                                        Text("Respond / Resolve")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (suggestions.isEmpty()) item { EmptyStateView(strings.noDataYet) }
                    items(suggestions, key = { it.id }) { s ->
                        OmCard {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(s.subject, style = MaterialTheme.typography.titleMedium)
                                    StatusPill(s.status, s.status)
                                }
                                Text("${s.category} • By: ${if (s.anonymous) "Anonymous" else s.submittedByName}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                Spacer(Modifier.height(4.dp))
                                Text(s.description, style = MaterialTheme.typography.bodyMedium)
                                if (s.adminResponse.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Admin Response: ${s.adminResponse}", style = MaterialTheme.typography.bodyMedium, color = RoyalBlueAccent)
                                }
                                if (canResolve) {
                                    TextButton(onClick = { respondingItem = Triple("suggestions", s.id, s.subject) }) {
                                        Text("Respond / Resolve")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSubmitDialog) {
        var subject by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("GENERAL") }
        var desc by remember { mutableStateOf("") }
        var anonymous by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showSubmitDialog = false },
            title = { Text(if (selectedTab == 0) strings.submitComplaint else strings.submitSuggestion) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(subject, { subject = it }, label = { Text("Subject *") }, singleLine = true)
                    OutlinedTextField(category, { category = it }, label = { Text("Category") }, singleLine = true)
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description *") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = anonymous, onCheckedChange = { anonymous = it })
                        Text("Submit Anonymously")
                    }
                }
            },
            confirmButton = {
                Button(enabled = subject.trim().length >= 2 && desc.trim().length >= 4, onClick = {
                    vm.submitFeedback(selectedTab == 0, category, subject, desc, anonymous)
                    showSubmitDialog = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showSubmitDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (respondingItem != null) {
        val (col, id, subj) = respondingItem!!
        var status by remember { mutableStateOf("RESOLVED") }
        var response by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { respondingItem = null },
            title = { Text("Respond: $subj") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("IN_REVIEW", "RESOLVED", "CLOSED")) { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                    OutlinedTextField(response, { response = it }, label = { Text("Admin Response *") })
                }
            },
            confirmButton = {
                Button(enabled = response.isNotBlank(), onClick = {
                    vm.resolveFeedback(col, id, status, response)
                    respondingItem = null
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { respondingItem = null }) { Text(strings.cancel) } }
        )
    }
}
