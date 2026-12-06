package com.example.ui.navigation

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import com.example.data.CommunityAndOpsRepository
import com.example.data.CoreOrgRepository
import com.example.data.FinanceAndEventsRepository
import com.example.data.GitHubUpdateChecker
import com.example.data.MonthlyChandaRepository
import com.example.data.PreferencesManager
import com.example.data.SmartApkUpdater
import com.example.data.UpdateDownloadState
import com.example.localization.AppLang
import com.example.localization.LocalAppStrings
import com.example.localization.stringsFor
import com.example.model.OrgPermission
import com.example.service.BackgroundNotificationWorker
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.CredentialAuthHelper
import com.example.ui.auth.PendingApprovalScreen
import com.example.ui.auth.RegistrationSubmissionScreen
import com.example.ui.auth.RejectedAccountScreen
import com.example.ui.auth.SuspendedAccountScreen
import com.example.ui.screens.AdminControlPanelScreen
import com.example.ui.screens.AppUpdatesScreen
import com.example.ui.screens.AreaCollectionScreen
import com.example.ui.screens.BirthdaysAndSpecialDaysScreen
import com.example.ui.screens.BloodDonorsScreen
import com.example.ui.screens.CommitteesScreen
import com.example.ui.screens.ComplaintsAndSuggestionsScreen
import com.example.ui.screens.DigitalCardScreen
import com.example.ui.screens.EventsAndMeetingsScreen
import com.example.ui.screens.FinanceAndDonationsScreen
import com.example.ui.screens.GalleryScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.MembersScreen
import com.example.ui.screens.MonthlyChandaScreen
import com.example.ui.screens.MoreServicesHubScreen
import com.example.ui.screens.NoticesAndNotificationsScreen
import com.example.ui.screens.PollsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.WelfareScreen
import com.example.ui.theme.CardWhite
import com.example.ui.theme.IvoryBackground
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberBg
import com.example.viewmodel.OmShivaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val MEMBERS = "members"
    const val EVENTS = "events"
    const val FINANCE = "finance"
    const val MORE = "more"

    const val DIGITAL_CARD = "digital_card"
    const val MONTHLY_CHANDA = "monthly_chanda"
    const val AREA_COLLECTION = "area_collection"
    const val DONATIONS = "donations"
    const val BLOOD_DONORS = "blood_donors"
    const val COMMITTEES = "committees"
    const val NOTICES = "notices"
    const val NOTIFICATIONS = "notifications"
    const val MEETINGS = "meetings"
    const val GALLERY = "gallery"
    const val WELFARE = "welfare"
    const val BIRTHDAYS = "birthdays"
    const val POLLS = "polls"
    const val COMPLAINTS = "complaints"
    const val PROFILE = "profile"
    const val ADMIN_PANEL = "admin_panel"
    const val APP_UPDATES = "app_updates"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

private fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val auth = Firebase.auth
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    auth.addAuthStateListener(listener)
    trySend(auth.currentUser)
    awaitClose { auth.removeAuthStateListener(listener) }
}

private fun provideConfiguredFirestore(context: Context): FirebaseFirestore {
    val dbId = context.getString(R.string.firestore_database_id)
    val db = FirebaseFirestore.getInstance(dbId)
    try {
        val settings = FirebaseFirestoreSettings.Builder()
            .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
            .build()
        db.firestoreSettings = settings
    } catch (_: IllegalStateException) {
        // Already configured after first operation
    }
    return db
}

@Composable
fun OmShivaAppRoot(
    pendingDeepLinkUri: Uri? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val prefs = remember(app) { PreferencesManager(app) }
    val selectedLang by prefs.languageFlow.collectAsState(initial = AppLang.BN)
    val scope = rememberCoroutineScope()
    val currentUser by remember { authStateFlow() }.collectAsState(initial = Firebase.auth.currentUser)

    val isOffline = rememberIsOffline(context)

    CompositionLocalProvider(LocalAppStrings provides stringsFor(selectedLang)) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                selectedLanguage = selectedLang,
                onLanguageChange = { newLang -> scope.launch { prefs.setLanguage(newLang) } },
                onAuthSuccess = {}
            )
        } else {
            key(user.uid) {
                val vm: OmShivaViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            val db = provideConfiguredFirestore(app)
                            val coreRepo = CoreOrgRepository(db)
                            val financeRepo = FinanceAndEventsRepository(db, coreRepo)
                            val monthlyChandaRepo = MonthlyChandaRepository(
                                db = db,
                                coreRepo = coreRepo,
                                onFinancialsChanged = { financeRepo.recalculateVerifiedFinancials() }
                            )
                            val communityRepo = CommunityAndOpsRepository(db, app, coreRepo)
                            OmShivaViewModel(
                                coreRepo = coreRepo,
                                financeRepo = financeRepo,
                                monthlyChandaRepo = monthlyChandaRepo,
                                communityRepo = communityRepo,
                                prefs = prefs,
                                currentUserId = user.uid
                            )
                        }
                    }
                )
                OmShivaGatedEntry(
                    vm = vm,
                    isOffline = isOffline,
                    pendingDeepLinkUri = pendingDeepLinkUri,
                    onDeepLinkConsumed = onDeepLinkConsumed
                )
            }
        }
    }
}

@Composable
private fun OmShivaGatedEntry(
    vm: OmShivaViewModel,
    isOffline: Boolean,
    pendingDeepLinkUri: Uri? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { androidx.credentials.CredentialManager.create(context) }

    val access by vm.accessContext.collectAsState()
    val userAccount by vm.currentUserAccount.collectAsState()
    val membersState by vm.membersState.collectAsState()
    val isBusy by vm.isBusy.collectAsState()
    val actionMessage by vm.actionMessage.collectAsState()
    var editingRejectedForm by remember(userAccount?.userId, userAccount?.approvalStatus) { mutableStateOf(false) }

    val ownMember = (membersState as? com.example.viewmodel.UiState.Success)
        ?.data?.firstOrNull { it.userId == vm.currentUserId }

    val signOutAction: () -> Unit = {
        CredentialAuthHelper.signOut(credentialManager = credentialManager, scope = scope)
    }

    when {
        access.isSuperAdmin || access.isApprovedMemberAccess -> {
            OmShivaAuthenticatedShell(
                vm = vm,
                isOffline = isOffline,
                pendingDeepLinkUri = pendingDeepLinkUri,
                onDeepLinkConsumed = onDeepLinkConsumed
            )
        }
        userAccount == null -> {
            androidx.compose.foundation.layout.Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(IvoryBackground),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                androidx.compose.material3.CircularProgressIndicator()
            }
        }
        userAccount?.accountStatus == "SUSPENDED" -> {
            SuspendedAccountScreen(
                userAccount = userAccount!!,
                reason = userAccount?.rejectionReason.orEmpty(),
                onSignOut = signOutAction
            )
        }
        userAccount?.registrationCompleted == false -> {
            RegistrationSubmissionScreen(
                userAccount = userAccount!!,
                existingMember = ownMember,
                isBusy = isBusy,
                errorMessage = actionMessage,
                isResubmission = false,
                onSubmit = { m, photoUri, docUri, resub ->
                    vm.submitRegistration(m, photoUri, docUri, resub)
                },
                onSignOut = signOutAction
            )
        }
        userAccount?.approvalStatus == "REJECTED" -> {
            if (editingRejectedForm) {
                RegistrationSubmissionScreen(
                    userAccount = userAccount!!,
                    existingMember = ownMember,
                    isBusy = isBusy,
                    errorMessage = actionMessage,
                    isResubmission = true,
                    onSubmit = { m, photoUri, docUri, resub ->
                        editingRejectedForm = false
                        vm.submitRegistration(m, photoUri, docUri, resub)
                    },
                    onSignOut = signOutAction
                )
            } else {
                RejectedAccountScreen(
                    userAccount = userAccount!!,
                    rejectionReason = userAccount?.rejectionReason?.ifBlank { ownMember?.rejectionReason.orEmpty() }.orEmpty(),
                    onEditAndResubmit = { editingRejectedForm = true },
                    onSignOut = signOutAction
                )
            }
        }
        else -> {
            PendingApprovalScreen(
                userAccount = userAccount!!,
                onRefresh = { vm.refreshAccountState() },
                onSignOut = signOutAction
            )
        }
    }
}

@Composable
private fun rememberIsOffline(context: Context): Boolean {
    var offline by remember { mutableStateOf(false) }
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        fun checkNow(): Boolean {
            val active = cm.activeNetwork ?: return true
            val caps = cm.getNetworkCapabilities(active) ?: return true
            return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        offline = checkNow()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                offline = false
            }

            override fun onLost(network: Network) {
                offline = checkNow()
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { cm.unregisterNetworkCallback(callback) } }
    }
    return offline
}

@Composable
private fun OmShivaAuthenticatedShell(
    vm: OmShivaViewModel,
    isOffline: Boolean,
    pendingDeepLinkUri: Uri? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME

    val snackbarHostState = remember { SnackbarHostState() }
    val access by vm.accessContext.collectAsState()
    val notifEnabled by vm.notificationsEnabled.collectAsState()
    val actionMessage by vm.actionMessage.collectAsState()
    val appVersions by vm.appVersions.collectAsState()
    val ghRelease by vm.githubRelease.collectAsState()
    var dismissedVersionCode by remember { mutableStateOf(0L) }
    var pendingQrPayload by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(notifEnabled, access.isSuperAdmin) {
        if (notifEnabled) {
            BackgroundNotificationWorker.schedulePeriodic(context)
        }
        vm.syncFcmTopics(notifEnabled, access.isSuperAdmin)
    }

    val canManageVersions = access.isSuperAdmin || access.has(OrgPermission.MANAGE_VERSIONS)
    val effectiveUpdate = remember(appVersions, ghRelease, vm.currentVersionCode, vm.currentVersionName) {
        GitHubUpdateChecker.resolveEffectiveUpdate(
            firestoreVersions = appVersions,
            ghRelease = ghRelease,
            currentVersionCode = vm.currentVersionCode,
            currentVersionName = vm.currentVersionName
        )
    }
    val isMandatoryUpdate = effectiveUpdate != null &&
        (effectiveUpdate.mandatory || vm.currentVersionCode < effectiveUpdate.minSupportedVersionCode)
    val showUpdateDialog = effectiveUpdate != null &&
        ((isMandatoryUpdate && !canManageVersions) || dismissedVersionCode != effectiveUpdate.versionCode)

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            vm.clearMessage()
        }
    }

    val topLevelTabs = listOf(
        BottomNavTab(Routes.HOME, strings.navHome, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
        BottomNavTab(Routes.MEMBERS, strings.navMembers, Icons.Filled.Groups, Icons.Outlined.Groups, "nav_members"),
        BottomNavTab(Routes.EVENTS, strings.navEvents, Icons.Filled.Event, Icons.Outlined.Event, "nav_events"),
        BottomNavTab(Routes.FINANCE, strings.navFinance, Icons.Filled.AccountBalance, Icons.Outlined.AccountBalance, "nav_finance"),
        BottomNavTab(Routes.MORE, strings.navMore, Icons.Filled.Apps, Icons.Outlined.Apps, "nav_more")
    )

    val topLevelRoutes = topLevelTabs.map { it.route }.toSet()
    val showTopLevelChrome = currentRoute in topLevelRoutes

    val navigateTo: (String) -> Unit = { route ->
        if (route in topLevelRoutes) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        } else {
            navController.navigate(route) {
                launchSingleTop = true
            }
        }
    }

    LaunchedEffect(pendingDeepLinkUri) {
        val uri = pendingDeepLinkUri ?: return@LaunchedEffect
        pendingQrPayload = uri.toString()
        onDeepLinkConsumed()
        navigateTo(Routes.DIGITAL_CARD)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(IvoryBackground)
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = IvoryBackground,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showTopLevelChrome && !useRail) {
                    Column {
                        androidx.compose.material3.HorizontalDivider(
                            thickness = 0.8.dp,
                            color = com.example.ui.theme.SoftGoldBorder.copy(alpha = 0.7f)
                        )
                        NavigationBar(
                            containerColor = CardWhite,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            topLevelTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTo(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    colors = androidx.compose.material3.NavigationBarItemDefaults.colors(
                                        selectedIconColor = com.example.ui.theme.SaffronPrimary,
                                        selectedTextColor = com.example.ui.theme.SaffronDark,
                                        indicatorColor = com.example.ui.theme.SaffronContainer,
                                        unselectedIconColor = com.example.ui.theme.TextSecondary,
                                        unselectedTextColor = com.example.ui.theme.TextSecondary
                                    ),
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelChrome && useRail) {
                    NavigationRail(
                        containerColor = CardWhite,
                        modifier = Modifier.statusBarsPadding()
                    ) {
                        topLevelTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                    selectedIconColor = com.example.ui.theme.SaffronPrimary,
                                    selectedTextColor = com.example.ui.theme.SaffronDark,
                                    indicatorColor = com.example.ui.theme.SaffronContainer,
                                    unselectedIconColor = com.example.ui.theme.TextSecondary,
                                    unselectedTextColor = com.example.ui.theme.TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                    if (isOffline) {
                        Surface(
                            color = WarningAmberBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.offlineNotice,
                                color = WarningAmber,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        composable(Routes.HOME) {
                            HomeDashboardScreen(vm = vm, onNavigate = navigateTo)
                        }
                        composable(Routes.MEMBERS) {
                            MembersScreen(vm = vm, onNavigate = navigateTo)
                        }
                        composable(Routes.EVENTS) {
                            EventsAndMeetingsScreen(vm = vm, initialTab = 0)
                        }
                        composable(Routes.MEETINGS) {
                            EventsAndMeetingsScreen(vm = vm, initialTab = 1)
                        }
                        composable(Routes.FINANCE) {
                            FinanceAndDonationsScreen(vm = vm, initialTab = 0, onNavigate = navigateTo)
                        }
                        composable(Routes.DONATIONS) {
                            FinanceAndDonationsScreen(vm = vm, initialTab = 3, onNavigate = navigateTo)
                        }
                        composable(Routes.MONTHLY_CHANDA) {
                            MonthlyChandaScreen(vm = vm, onBack = { navController.popBackStack() }, onNavigate = navigateTo)
                        }
                        composable(Routes.AREA_COLLECTION) {
                            AreaCollectionScreen(vm = vm, onBack = { navController.popBackStack() }, onNavigate = navigateTo)
                        }
                        composable(Routes.MORE) {
                            MoreServicesHubScreen(vm = vm, onNavigate = navigateTo)
                        }
                        composable(Routes.DIGITAL_CARD) {
                            DigitalCardScreen(
                                vm = vm,
                                initialLookupPayload = pendingQrPayload,
                                onInitialLookupConsumed = { pendingQrPayload = null },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(Routes.COMMITTEES) {
                            CommitteesScreen(vm = vm, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.NOTICES) {
                            NoticesAndNotificationsScreen(vm = vm, initialTab = 0, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.NOTIFICATIONS) {
                            NoticesAndNotificationsScreen(vm = vm, initialTab = 1, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.GALLERY) {
                            GalleryScreen(vm = vm, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.WELFARE) {
                            WelfareScreen(vm = vm, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.BLOOD_DONORS) {
                            BloodDonorsScreen(vm = vm, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.BIRTHDAYS) {
                            BirthdaysAndSpecialDaysScreen(vm = vm, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.POLLS) {
                            PollsScreen(vm = vm, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.COMPLAINTS) {
                            ComplaintsAndSuggestionsScreen(vm = vm, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.PROFILE) {
                            ProfileScreen(vm = vm, onNavigate = navigateTo, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.ADMIN_PANEL) {
                            AdminControlPanelScreen(vm = vm, initialTab = 0, onBack = { navController.popBackStack() })
                        }
                        composable(
                            route = "${Routes.ADMIN_PANEL}/{tab}",
                            arguments = listOf(navArgument("tab") { type = NavType.IntType })
                        ) { backStack ->
                            val tab = backStack.arguments?.getInt("tab") ?: 0
                            AdminControlPanelScreen(vm = vm, initialTab = tab, onBack = { navController.popBackStack() })
                        }
                        composable(Routes.APP_UPDATES) {
                            AppUpdatesScreen(vm = vm, onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }

    if (showUpdateDialog && effectiveUpdate != null) {
        val ctx = LocalContext.current
        val dlState by vm.updateDownloadState.collectAsState()
        AlertDialog(
            onDismissRequest = {
                if ((!isMandatoryUpdate || canManageVersions) &&
                    dlState !is UpdateDownloadState.Downloading &&
                    dlState !is UpdateDownloadState.Patching
                ) {
                    dismissedVersionCode = effectiveUpdate.versionCode
                }
            },
            title = {
                Text(if (isMandatoryUpdate) strings.mandatoryUpdate else strings.updateAvailable)
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text("Version v${effectiveUpdate.versionName} (${effectiveUpdate.releaseDate})")
                    if (isMandatoryUpdate && canManageVersions) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "অ্যাডমিন সুবিধা: ভুলবশত Mandatory চালু হয়ে থাকলে নিচের 'আপডেট ম্যানেজ' থেকে এটি বন্ধ বা ডিলিট করতে পারবেন।",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (effectiveUpdate.changelog.isNotBlank()) {
                        Text(effectiveUpdate.changelog, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                    }
                    when (val st = dlState) {
                        is UpdateDownloadState.Preparing -> {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(st.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                        }
                        is UpdateDownloadState.Downloading -> {
                            Spacer(Modifier.height(10.dp))
                            if (st.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { (st.downloadedBytes.toFloat() / st.totalBytes.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    "${st.label}\n${SmartApkUpdater.formatBytesMb(st.downloadedBytes)} / ${SmartApkUpdater.formatBytesMb(st.totalBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                Text("${st.label} (${SmartApkUpdater.formatBytesMb(st.downloadedBytes)})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                        is UpdateDownloadState.Patching -> {
                            Spacer(Modifier.height(10.dp))
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(st.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                        }
                        is UpdateDownloadState.ReadyToInstall -> {
                            Spacer(Modifier.height(10.dp))
                            val info = if (st.usedDelta && st.savedBytes > 0L) {
                                "মিনিমাল ডেল্টা প্যাচ সম্পন্ন (${SmartApkUpdater.formatBytesMb(st.downloadedBytes)} ডাউনলোড, সাশ্রয় ${SmartApkUpdater.formatBytesMb(st.savedBytes)})।"
                            } else {
                                "আপডেট প্যাকেজ প্রস্তুত (${SmartApkUpdater.formatBytesMb(st.downloadedBytes)})।"
                            }
                            Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        is UpdateDownloadState.Error -> {
                            Spacer(Modifier.height(10.dp))
                            Text(st.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                        UpdateDownloadState.Idle -> Unit
                    }
                }
            },
            confirmButton = {
                when (val st = dlState) {
                    is UpdateDownloadState.ReadyToInstall -> {
                        Button(onClick = { vm.installPreparedApk(ctx, st.apkFile) }) {
                            Text("ইনস্টল করুন")
                        }
                    }
                    is UpdateDownloadState.Preparing,
                    is UpdateDownloadState.Downloading,
                    is UpdateDownloadState.Patching -> {
                        Button(enabled = false, onClick = {}) {
                            Text("চলছে...")
                        }
                    }
                    else -> {
                        Button(onClick = { vm.startSmartApkUpdate(ctx, effectiveUpdate) }) {
                            Text("স্মার্ট আপডেট")
                        }
                    }
                }
            },
            dismissButton = {
                Row {
                    if (canManageVersions) {
                        TextButton(onClick = {
                            dismissedVersionCode = effectiveUpdate.versionCode
                            navigateTo(Routes.APP_UPDATES)
                        }) {
                            Text("আপডেট ম্যানেজ")
                        }
                    } else if (effectiveUpdate.apkDownloadUrl.startsWith("https://")) {
                        TextButton(onClick = {
                            runCatching {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(effectiveUpdate.apkDownloadUrl)))
                            }
                        }) {
                            Text("ব্রাউজার")
                        }
                    }
                    if (!isMandatoryUpdate || canManageVersions) {
                        TextButton(onClick = { dismissedVersionCode = effectiveUpdate.versionCode }) {
                            Text(strings.cancel)
                        }
                    }
                }
            }
        )
    }
}
