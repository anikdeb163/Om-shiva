package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.localization.LocalAppStrings
import com.example.model.MemberProfile
import com.example.model.OrgPermission
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OmAsyncOrEncodedImage
import com.example.ui.components.OmCard
import com.example.ui.components.OmTopBar
import com.example.ui.components.StatusPill
import com.example.ui.navigation.Routes
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.RoyalBlueAccent
import com.example.ui.theme.SaffronPrimary
import com.example.ui.theme.TextSecondary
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

    var searchQuery by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf("ALL") }
    var sortByName by remember { mutableStateOf(true) }
    var showFormDialog by remember { mutableStateOf(false) }
    var editingMember by remember { mutableStateOf<MemberProfile?>(null) }

    val canManageMembers = access.has(OrgPermission.MANAGE_MEMBERS)
    val canApprove = access.has(OrgPermission.APPROVE_MEMBERS)

    val allMembers = (membersState as? UiState.Success)?.data ?: emptyList()
    val filtered = remember(allMembers, searchQuery, filterStatus, sortByName) {
        allMembers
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
                title = strings.membersTitle,
                actions = {
                    IconButton(onClick = { onNavigate(Routes.DIGITAL_CARD) }) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = strings.scanQr, tint = RoyalBlueAccent)
                    }
                    if (allMembers.isNotEmpty()) {
                        IconButton(onClick = {
                            val res = PdfGenerator.exportMemberListPdf(context, filtered)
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
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.search) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            )

            Spacer(Modifier.height(8.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("ALL", "ACTIVE", "PENDING", "INACTIVE", "SUSPENDED")) { st ->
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

            // Member Statistics Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Showing: ${filtered.size}/${allMembers.size}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(
                    "Active: ${allMembers.count { it.status == "ACTIVE" }} • Pending: ${allMembers.count { it.approvalStatus == "PENDING" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = RoyalBlueAccent
                )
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
                is UiState.Error -> {
                    EmptyStateView((membersState as UiState.Error).message)
                }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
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
                            items(filtered, key = { it.id }) { member ->
                                OmCard {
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

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(onClick = { onNavigate(Routes.DIGITAL_CARD) }) {
                                                Icon(Icons.Default.Badge, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("ID")
                                            }
                                            if (canManageMembers || member.userId == vm.currentUserId) {
                                                OutlinedButton(onClick = {
                                                    editingMember = member
                                                    showFormDialog = true
                                                }) {
                                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(strings.edit)
                                                }
                                            }
                                            if ((canApprove || canManageMembers) && member.approvalStatus != "APPROVED") {
                                                Button(
                                                    onClick = { vm.updateMemberApproval(member, "APPROVED", "ACTIVE") }
                                                ) {
                                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(strings.approve)
                                                }
                                            } else if (canManageMembers && member.status == "ACTIVE") {
                                                TextButton(
                                                    onClick = { vm.updateMemberApproval(member, member.approvalStatus, "INACTIVE") }
                                                ) {
                                                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Text("Deactivate")
                                                }
                                            } else if (canManageMembers && member.status != "ACTIVE") {
                                                TextButton(
                                                    onClick = { vm.updateMemberApproval(member, "APPROVED", "ACTIVE") }
                                                ) {
                                                    Text("Activate")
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
}

@Composable
private fun MemberFormDialog(
    initial: MemberProfile,
    isAdmin: Boolean,
    onDismiss: () -> Unit,
    onSave: (MemberProfile, Uri?) -> Unit
) {
    val strings = LocalAppStrings.current
    var fullName by remember { mutableStateOf(initial.fullName) }
    var fatherName by remember { mutableStateOf(initial.fatherName) }
    var motherName by remember { mutableStateOf(initial.motherName) }
    var dob by remember { mutableStateOf(initial.dateOfBirth) }
    var gender by remember { mutableStateOf(initial.gender) }
    var bloodGroup by remember { mutableStateOf(initial.bloodGroup) }
    var phone by remember { mutableStateOf(initial.phone) }
    var email by remember { mutableStateOf(initial.email) }
    var presentAddress by remember { mutableStateOf(initial.presentAddress) }
    var permanentAddress by remember { mutableStateOf(initial.permanentAddress) }
    var occupation by remember { mutableStateOf(initial.occupation) }
    var category by remember { mutableStateOf(initial.category) }
    var emergencyContact by remember { mutableStateOf(initial.emergencyContact) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }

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
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (pickedUri != null) "Photo Selected" else "Select Member Photograph")
                }
                OutlinedTextField(fullName, { fullName = it }, label = { Text("Full Name *") }, singleLine = true)
                OutlinedTextField(fatherName, { fatherName = it }, label = { Text("Father's Name") }, singleLine = true)
                OutlinedTextField(motherName, { motherName = it }, label = { Text("Mother's Name") }, singleLine = true)
                OutlinedTextField(dob, { dob = it }, label = { Text("Date of Birth (YYYY-MM-DD)") }, singleLine = true)
                OutlinedTextField(phone, { phone = it }, label = { Text("Phone *") }, singleLine = true)
                OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true)
                OutlinedTextField(occupation, { occupation = it }, label = { Text("Occupation") }, singleLine = true)
                OutlinedTextField(presentAddress, { presentAddress = it }, label = { Text("Present Address") })
                OutlinedTextField(permanentAddress, { permanentAddress = it }, label = { Text("Permanent Address") })
                OutlinedTextField(emergencyContact, { emergencyContact = it }, label = { Text("Emergency Contact") }, singleLine = true)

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
                    Text("Category", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("GENERAL", "LIFETIME", "PATRON", "YOUTH", "FOUNDER")) { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = fullName.trim().length >= 2 && phone.trim().length >= 5,
                onClick = {
                    onSave(
                        initial.copy(
                            fullName = fullName,
                            fatherName = fatherName,
                            motherName = motherName,
                            dateOfBirth = dob,
                            gender = gender,
                            bloodGroup = bloodGroup,
                            phone = phone,
                            email = email,
                            presentAddress = presentAddress,
                            permanentAddress = permanentAddress,
                            occupation = occupation,
                            category = category,
                            emergencyContact = emergencyContact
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
