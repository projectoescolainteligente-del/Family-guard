package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.findActivity
import com.example.auth.signOutSafely
import com.example.data.local.AppPreferences
import com.example.data.model.AccountStatus
import com.example.data.model.AlertSeverity
import com.example.data.model.AlertType
import com.example.data.model.ChildProfile
import com.example.ui.screens.AccountSuspendedScreen
import com.example.ui.screens.AdminPanelScreen
import com.example.data.model.UserRole
import com.example.data.repository.FamilyGuardRepository
import com.example.data.repository.ParentalAiRepository
import com.example.security.BiometricHelper
import com.example.util.ContactThreadGrouper
import com.example.util.ParentAlertNotifier
import com.example.ui.FamilyGuardViewModel
import com.example.ui.components.FamilyGuardLogoMark
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.AppsAndScreenTimeScreen
import com.example.ui.screens.ChildModeScreen
import com.example.ui.screens.DeleteChildConfirmDialog
import com.example.ui.screens.FamilyAndSettingsScreen
import com.example.ui.screens.LocationScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ParentDashboardScreen
import com.example.ui.screens.ParentPairingDialog
import com.example.ui.screens.PairingRequiredDialog
import com.example.ui.screens.ReportsAndAiScreen
import com.example.ui.screens.TrialLimitDialog
import com.example.ui.screens.WelcomeAuthScreen
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftMint
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ParentNavDestination(
    val route: String,
    val labelPt: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "Início", Icons.Rounded.Home, Icons.Outlined.Home),
    NOTIFICATIONS("notifications", "Notificações", Icons.Rounded.Notifications, Icons.Outlined.Notifications),
    LOCATION("location", "Mapa", Icons.Rounded.LocationOn, Icons.Outlined.LocationOn),
    APPS("apps", "Aplicações", Icons.Rounded.Apps, Icons.Outlined.Apps),
    SCREEN_TIME("screen_time", "Controlo parental", Icons.Rounded.Group, Icons.Outlined.Group),
    ALERTS("alerts", "Alertas", Icons.Rounded.Warning, Icons.Outlined.Warning),
    REPORTS("reports", "Relatórios", Icons.Rounded.BarChart, Icons.Outlined.BarChart),
    FAMILY("family", "Família", Icons.Rounded.Group, Icons.Outlined.Group),
    SETTINGS("settings", "Perfil", Icons.Rounded.Person, Icons.Outlined.Person)
}

@Composable
fun FamilyGuardRoot(
    preferences: AppPreferences,
    initialRole: UserRole
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var selectedRole by remember(initialRole) { mutableStateOf(initialRole) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (currentUser == null) {
        WelcomeAuthScreen(
            selectedRole = selectedRole,
            onSelectRole = { role ->
                selectedRole = role
                scope.launch { preferences.setSelectedRole(role.name) }
            },
            onAuthSuccess = { role ->
                selectedRole = role
                scope.launch { preferences.setSelectedRole(role.name) }
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = currentUser!!.uid
        val email = currentUser?.email
        key(uid) {
            val vm: FamilyGuardViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val appCtx = context.applicationContext
                        val db = FirebaseFirestore.getInstance(
                            appCtx.getString(R.string.firestore_database_id)
                        )
                        FamilyGuardViewModel(
                            appContext = appCtx,
                            currentUserId = uid,
                            currentUserEmail = email,
                            repository = FamilyGuardRepository(appCtx, db),
                            aiRepository = ParentalAiRepository(),
                            preferences = preferences
                        )
                    }
                }
            )
            AuthenticatedShell(
                viewModel = vm,
                currentUserId = uid,
                currentUserEmail = email,
                displayName = currentUser?.displayName ?: "Encarregado"
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShell(
    viewModel: FamilyGuardViewModel,
    currentUserId: String,
    currentUserEmail: String?,
    displayName: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { lazy { CredentialManager.create(context) } }

    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val billingSubscription by viewModel.billingSubscription.collectAsStateWithLifecycle()
    val billingOrders by viewModel.billingOrders.collectAsStateWithLifecycle()
    val isBillingServerLive by viewModel.isBillingServerLive.collectAsStateWithLifecycle()
    val isEligibleForBilling by viewModel.isEligibleForBilling.collectAsStateWithLifecycle()
    val isTrialRestricted by viewModel.isTrialRestricted.collectAsStateWithLifecycle()
    val isSuspended by viewModel.isSuspended.collectAsStateWithLifecycle()
    val canViewNotifications by viewModel.canViewNotifications.collectAsStateWithLifecycle()
    val allAccounts by viewModel.allAccounts.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingSync by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val children by viewModel.children.collectAsStateWithLifecycle()
    val activeChild by viewModel.activeChild.collectAsStateWithLifecycle()
    val linkedChildProfile by viewModel.linkedChildProfile.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val notificationsLimit by viewModel.notificationsLimit.collectAsStateWithLifecycle()
    val callLogs by viewModel.callLogs.collectAsStateWithLifecycle()
    val callLogsLimit by viewModel.callLogsLimit.collectAsStateWithLifecycle()
    val safeZones by viewModel.safeZones.collectAsStateWithLifecycle()
    val locationHistory by viewModel.locationHistory.collectAsStateWithLifecycle()
    val appUsage by viewModel.appUsage.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val alertPreferences by viewModel.alertPreferences.collectAsStateWithLifecycle()
    val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
    val aiInsights by viewModel.aiInsights.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val guardians by viewModel.guardians.collectAsStateWithLifecycle()
    val guardianInvites by viewModel.ownerGuardianInvites.collectAsStateWithLifecycle()
    val activeGuardianInvite by viewModel.activeGuardianInvite.collectAsStateWithLifecycle()
    val isCoGuardian by viewModel.isCoGuardian.collectAsStateWithLifecycle()
    val sharedFamilyLabel by viewModel.activeFamilyLabel.collectAsStateWithLifecycle()
    val pairingCode by viewModel.activePairingCode.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val banner by viewModel.bannerMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by remember { mutableStateOf(ParentNavDestination.HOME) }
    var focusedNotifsChildId by remember { mutableStateOf<String?>(null) }
    var pairingChild by remember { mutableStateOf<ChildProfile?>(null) }
    var pairingRequiredChild by remember { mutableStateOf<ChildProfile?>(null) }
    var showTrialLimitDialog by remember { mutableStateOf(false) }
    var deleteTargetChild by remember { mutableStateOf<ChildProfile?>(null) }
    var isBiometricUnlocked by remember { mutableStateOf(false) }
    var showAdminPanel by remember { mutableStateOf(viewModel.isAdmin) }

    val role = UserRole.fromRaw(prefs.selectedRole)
    var askedPostNotifPermission by remember { mutableStateOf(false) }
    val postNotifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Parent can still see alerts inside the app if denied */ }

    LaunchedEffect(role) {
        if (role == UserRole.CHILD) {
            isBiometricUnlocked = false
            focusedNotifsChildId = null
            if (currentTab == ParentNavDestination.NOTIFICATIONS) {
                currentTab = ParentNavDestination.HOME
            }
        } else {
            ParentAlertNotifier.ensureChannels(context)
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !askedPostNotifPermission &&
                !ParentAlertNotifier.hasPostNotificationsPermission(context)
            ) {
                askedPostNotifPermission = true
                postNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(role, alerts, prefs.lastNotifiedAlertMs) {
        if (role != UserRole.PARENT) return@LaunchedEffect
        val pending = alerts.filter { !it.acknowledged && it.createdAtMs > prefs.lastNotifiedAlertMs }
        if (pending.isEmpty()) return@LaunchedEffect
        val maxCreated = pending.maxOf { it.createdAtMs }
        if (prefs.lastNotifiedAlertMs == 0L) {
            val recentCutoff = System.currentTimeMillis() - 10 * 60 * 1000L
            pending.filter {
                it.createdAtMs >= recentCutoff &&
                    (it.alertType == AlertType.SOS.name || it.severity == AlertSeverity.CRITICAL.name)
            }.sortedBy { it.createdAtMs }.forEach { ParentAlertNotifier.notifyAlert(context, it) }
        } else {
            pending.sortedBy { it.createdAtMs }.forEach { ParentAlertNotifier.notifyAlert(context, it) }
        }
        viewModel.markAlertNotified(maxCreated)
    }
    val unreadAlerts = alerts.count { !it.acknowledged }
    val unreadNotifications = remember(notifications, prefs.readThreadWatermarks, prefs.mutedNotificationApps) {
        val visibleNotifs = if (prefs.mutedNotificationApps.isEmpty()) {
            notifications
        } else {
            notifications.filter { it.appName.trim().lowercase() !in prefs.mutedNotificationApps }
        }
        ContactThreadGrouper.countUnreadNotifications(visibleNotifs, prefs.readThreadWatermarks)
    }
    val deviceTrialReused by viewModel.deviceTrialReused.collectAsStateWithLifecycle()
    val trialDaysLeft = userProfile?.takeIf {
        !viewModel.isAdmin && it.accountStatus == AccountStatus.TRIAL.name && !it.isTrialExpired()
    }?.remainingTrialDays()
    val paidDaysLeft = billingSubscription?.takeIf {
        !viewModel.isAdmin && it.isActivePaid()
    }?.remainingPaidDays()

    LaunchedEffect(banner) {
        banner?.let {
            snackbarHostState.showSnackbar(it.text)
            viewModel.clearBanner()
        }
    }

    val performSignOut: () -> Unit = {
        signOutSafely(credentialManager.value, scope)
    }

    // Suspended Gate (server-enforced in firestore.rules as well)
    if (isSuspended) {
        AccountSuspendedScreen(
            email = currentUserEmail,
            onSignOut = performSignOut
        )
        return
    }

    // Dedicated Admin Panel for masquil0000@gmail.com
    if (viewModel.isAdmin && showAdminPanel) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            AdminPanelScreen(
                accounts = allAccounts,
                currentAdminUid = currentUserId,
                isBusy = isBusy,
                onActivate = { viewModel.adminActivateAccount(it) },
                onSuspend = { viewModel.adminSuspendAccount(it) },
                onResetTrial = { viewModel.adminResetTrial(it, 5) },
                onOpenParentMode = { showAdminPanel = false },
                onSignOut = performSignOut,
                modifier = Modifier.padding(innerPadding)
            )
        }
        return
    }

    // Back handler returns secondary tabs to Início (or Admin Panel for admin)
    BackHandler(enabled = role == UserRole.PARENT && (currentTab != ParentNavDestination.HOME || viewModel.isAdmin)) {
        if (currentTab != ParentNavDestination.HOME) {
            currentTab = ParentNavDestination.HOME
        } else if (viewModel.isAdmin) {
            showAdminPanel = true
        }
    }

    val shouldCheckBiometric = role == UserRole.PARENT && prefs.biometricLockEnabled && !isBiometricUnlocked
    val biometricAvailable by produceState<Boolean?>(
        initialValue = if (shouldCheckBiometric) null else false,
        key1 = shouldCheckBiometric
    ) {
        value = if (shouldCheckBiometric) {
            withContext(Dispatchers.Default) {
                BiometricHelper.isBiometricAvailable(context)
            }
        } else {
            false
        }
    }

    // Biometric Gate for Parent Mode if enabled and supported
    if (shouldCheckBiometric && biometricAvailable != false) {
        if (biometricAvailable == null) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                color = MaterialTheme.colorScheme.background
            ) {}
            return
        }
        val activity = context.findActivity() as? FragmentActivity
        LaunchedEffect(Unit) {
            if (activity != null) {
                BiometricHelper.promptParentAuthentication(
                    activity = activity,
                    onSuccess = { isBiometricUnlocked = true },
                    onError = { /* user can retry with button */ }
                )
            } else {
                isBiometricUnlocked = true
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(ElectricBlue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(40.dp))
                }
                Spacer(Modifier.height(18.dp))
                Text("Painel Parental Bloqueado", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("Confirme a sua identidade biométrica ou código do dispositivo para continuar.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(24.dp))
                Button(
                    onClick = {
                        if (activity != null) {
                            BiometricHelper.promptParentAuthentication(
                                activity = activity,
                                onSuccess = { isBiometricUnlocked = true },
                                onError = { msg -> viewModel.showMessage(msg, isError = true) }
                            )
                        }
                    },
                    modifier = Modifier.testTag("biometric_unlock_button")
                ) {
                    Text("Desbloquear agora")
                }
            }
        }
        return
    }

    if (role == UserRole.CHILD) {
        val isChildPaired = !prefs.pairedParentUid.isNullOrBlank()
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (!isChildPaired) {
                    OfflineStatusBanner(isOnline = isOnline, pendingSyncCount = pendingSync)
                }
                ChildModeScreen(
                    prefs = prefs,
                    activeChild = linkedChildProfile ?: activeChild,
                    unlockPasswordHash = linkedChildProfile?.parentUnlockHash ?: prefs.cachedChildUnlockHash,
                    auditLogs = auditLogs,
                    isBusy = isBusy,
                    onClaimPairingCode = { viewModel.claimPairingCode(it) },
                    onTriggerSos = { viewModel.triggerSos() },
                    onSyncCallLogs = { viewModel.syncCallLogsNow() },
                    onSyncTelemetry = { viewModel.syncChildTelemetryNow() },
                    onToggleAutoLocationSync = { viewModel.setAutoLocationSync(it) },
                    onSwitchToParentMode = { viewModel.setRole(UserRole.PARENT) },
                    onSignOut = performSignOut,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        return
    }

    val focusedNotifsChild = focusedNotifsChildId?.let { targetId ->
        children.firstOrNull { it.id == targetId }
    }

    // Dedicated space showing notifications & calls exclusively for the clicked paired device
    if (role == UserRole.PARENT && focusedNotifsChild != null) {
        BackHandler { focusedNotifsChildId = null }
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = focusedNotifsChild.name,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = "${focusedNotifsChild.deviceModel} • ${if (focusedNotifsChild.online) "Online" else "Offline"} • ${focusedNotifsChild.batteryPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { focusedNotifsChildId = null },
                            modifier = Modifier.testTag("device_notifs_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Voltar ao Início"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                OfflineStatusBanner(isOnline = isOnline, pendingSyncCount = pendingSync)
                NotificationsScreen(
                    activeChild = focusedNotifsChild,
                    notifications = notifications,
                    callLogs = callLogs,
                    canViewNotifications = canViewNotifications,
                    trialDaysLeft = trialDaysLeft,
                    paidDaysLeft = paidDaysLeft,
                    onOpenBilling = {
                        focusedNotifsChildId = null
                        currentTab = ParentNavDestination.SETTINGS
                    },
                    onShareNotification = { childId, app, cat, text, allowPreview, direction ->
                        viewModel.shareNotificationManually(childId, app, cat, text, allowPreview, direction)
                    },
                    readThreadWatermarks = prefs.readThreadWatermarks,
                    onMarkThreadsRead = { viewModel.markNotificationThreadsRead(it) },
                    deviceTrialReused = deviceTrialReused,
                    focusedDeviceName = focusedNotifsChild.name,
                    hasMoreNotifications = notifications.size >= notificationsLimit.toInt(),
                    onLoadMoreNotifications = { viewModel.loadMoreNotifications() },
                    hasMoreCallLogs = callLogs.size >= callLogsLimit.toInt(),
                    onLoadMoreCallLogs = { viewModel.loadMoreCallLogs() },
                    mutedApps = prefs.mutedNotificationApps,
                    onToggleMutedApp = { app, muted -> viewModel.setNotificationAppMuted(app, muted) },
                    onSetMutedApps = { apps -> viewModel.setMutedNotificationApps(apps) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        return
    }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    // Official 4-item commercial bottom navigation bar matching all 3 attached references
    val bottomItems = remember {
        listOf(
            ParentNavDestination.HOME,
            ParentNavDestination.LOCATION,
            ParentNavDestination.SCREEN_TIME,
            ParentNavDestination.SETTINGS
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        ModalNavigationDrawer(
            drawerState = drawerState,
            gesturesEnabled = !isExpanded,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(290.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 12.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FamilyGuardLogoMark(
                                size = 34.dp,
                                outlined = false,
                                shieldColor = BrandTeal,
                                figureColor = PureWhite
                            )
                            Column {
                                Text("Family Guard", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Modo Pai", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        ParentNavDestination.entries.forEach { dest ->
                            NavigationDrawerItem(
                                label = { Text(dest.labelPt) },
                                selected = currentTab == dest,
                                onClick = {
                                    currentTab = dest
                                    scope.launch { drawerState.close() }
                                },
                                icon = {
                                    Icon(
                                        if (currentTab == dest) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.labelPt
                                    )
                                },
                                badge = when {
                                    dest == ParentNavDestination.ALERTS && unreadAlerts > 0 -> {
                                        { Badge { Text("$unreadAlerts") } }
                                    }
                                    dest == ParentNavDestination.NOTIFICATIONS && unreadNotifications > 0 -> {
                                        { Badge { Text("$unreadNotifications") } }
                                    }
                                    else -> null
                                },
                                modifier = Modifier.testTag("drawer_item_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    val useSolidTealHeader = currentTab == ParentNavDestination.SCREEN_TIME || currentTab == ParentNavDestination.APPS
                    Column(modifier = Modifier.fillMaxWidth()) {
                        TopAppBar(
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FamilyGuardLogoMark(
                                        size = 28.dp,
                                        outlined = useSolidTealHeader,
                                        shieldColor = if (useSolidTealHeader) PureWhite else BrandTeal,
                                        figureColor = PureWhite
                                    )
                                    if (useSolidTealHeader) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(18.dp)
                                                .background(PureWhite.copy(alpha = 0.45f))
                                        )
                                    }
                                    Text(
                                        text = "Family Guard",
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (useSolidTealHeader) PureWhite else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            },
                            navigationIcon = {
                                if (!isExpanded) {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("open_menu_drawer_button")
                                    ) {
                                        Icon(
                                            Icons.Rounded.Menu,
                                            contentDescription = "Abrir menu",
                                            tint = if (useSolidTealHeader) PureWhite else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            },
                            actions = {
                                if (viewModel.isAdmin) {
                                    IconButton(
                                        onClick = { showAdminPanel = true },
                                        modifier = Modifier.testTag("topbar_admin_button")
                                    ) {
                                        Icon(
                                            Icons.Rounded.AdminPanelSettings,
                                            contentDescription = "Painel Administrador",
                                            tint = if (useSolidTealHeader) PureWhite else BrandTeal
                                        )
                                    }
                                }
                                if (unreadAlerts > 0 && currentTab != ParentNavDestination.ALERTS) {
                                    IconButton(onClick = { currentTab = ParentNavDestination.ALERTS }) {
                                        BadgedBox(badge = { Badge(containerColor = AlertRed) { Text("$unreadAlerts") } }) {
                                            Icon(
                                                Icons.Rounded.Notifications,
                                                contentDescription = "Alertas",
                                                tint = if (useSolidTealHeader) PureWhite else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                                IconButton(
                                    onClick = { currentTab = ParentNavDestination.SETTINGS },
                                    modifier = Modifier.testTag("topbar_settings_button")
                                ) {
                                    Icon(
                                        Icons.Rounded.Settings,
                                        contentDescription = "Definições e perfil",
                                        tint = if (useSolidTealHeader) PureWhite else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = if (useSolidTealHeader) BrandTeal else MaterialTheme.colorScheme.surface
                            )
                        )
                        if (!useSolidTealHeader) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                            )
                        }
                        // Clean Sub-header for secondary focus screens (matches Reference 2 & 3)
                        if (currentTab != ParentNavDestination.HOME) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surface)
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { currentTab = ParentNavDestination.HOME }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Voltar ao Início",
                                        tint = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = when (currentTab) {
                                        ParentNavDestination.LOCATION -> "Localização familiar"
                                        ParentNavDestination.SCREEN_TIME -> "Controlo parental"
                                        ParentNavDestination.FAMILY -> "Gestão familiar"
                                        ParentNavDestination.SETTINGS -> "Perfil e subscrição"
                                        else -> currentTab.labelPt
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                            )
                        }
                    }
                },
                bottomBar = {
                    if (!isExpanded) {
                        Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)
                            )
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                bottomItems.forEach { dest ->
                                    val selected = when (dest) {
                                        ParentNavDestination.SCREEN_TIME ->
                                            currentTab == ParentNavDestination.SCREEN_TIME ||
                                                currentTab == ParentNavDestination.FAMILY ||
                                                currentTab == ParentNavDestination.APPS
                                        else -> currentTab == dest
                                    }
                                    val shortLabel = when (dest) {
                                        ParentNavDestination.HOME -> "Início"
                                        ParentNavDestination.LOCATION -> "Mapa"
                                        ParentNavDestination.SCREEN_TIME -> "Família"
                                        ParentNavDestination.SETTINGS -> "Perfil"
                                        else -> dest.labelPt
                                    }
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentTab = dest },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        icon = {
                                            val iconVector = if (selected) dest.selectedIcon else dest.unselectedIcon
                                            if (dest == ParentNavDestination.SCREEN_TIME && unreadAlerts > 0) {
                                                BadgedBox(badge = { Badge(containerColor = AlertRed) { Text("$unreadAlerts") } }) {
                                                    Icon(iconVector, contentDescription = shortLabel)
                                                }
                                            } else {
                                                Icon(iconVector, contentDescription = shortLabel)
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = shortLabel,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1
                                            )
                                        },
                                        modifier = Modifier.testTag("bottom_nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                },
                snackbarHost = { SnackbarHost(snackbarHostState) }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isExpanded) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            ParentNavDestination.entries.forEach { dest ->
                                NavigationRailItem(
                                    selected = currentTab == dest,
                                    onClick = { currentTab = dest },
                                    icon = {
                                        Icon(
                                            if (currentTab == dest) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.labelPt
                                        )
                                    },
                                    label = { Text(dest.labelPt, maxLines = 1) }
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        OfflineStatusBanner(isOnline = isOnline, pendingSyncCount = pendingSync)
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            AnimatedContent(
                                targetState = currentTab,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(180)) togetherWith
                                        fadeOut(animationSpec = tween(120))
                                },
                                label = "parent_tab_transition"
                            ) { tab ->
                            when (tab) {
                                ParentNavDestination.HOME -> ParentDashboardScreen(
                                    parentName = displayName,
                                    children = children,
                                    activeChild = activeChild,
                                    notifications = notifications,
                                    alerts = alerts,
                                    onSelectChild = { viewModel.selectChild(it) },
                                    onAddChild = { n, a, m, l, s, b, pwd ->
                                        viewModel.addChild(
                                            name = n,
                                            age = a,
                                            deviceModel = m,
                                            dailyLimitMinutes = l,
                                            studySchedule = s,
                                            bedtimeSchedule = b,
                                            childPassword = pwd,
                                            onBlockedByTrial = {
                                                showTrialLimitDialog = true
                                            },
                                            onBlockedByUnpaired = { pending ->
                                                pairingRequiredChild = pending
                                            },
                                            onCreated = { created ->
                                                viewModel.clearActivePairingCode()
                                                pairingChild = created
                                            }
                                        )
                                    },
                                    onBlockedByUnpaired = { pending ->
                                        pairingRequiredChild = pending
                                    },
                                    onDeleteChild = { target ->
                                        deleteTargetChild = target
                                    },
                                    isCoGuardian = isCoGuardian,
                                    isTrialRestricted = isTrialRestricted,
                                    onTrialLimitReached = { showTrialLimitDialog = true },
                                    onOpenPairing = { c ->
                                        viewModel.clearActivePairingCode()
                                        pairingChild = c
                                    },
                                    onSyncNow = { viewModel.triggerManualSync() },
                                    onOpenAlerts = { currentTab = ParentNavDestination.ALERTS },
                                    onOpenLocation = { currentTab = ParentNavDestination.LOCATION },
                                    onOpenNotifications = { currentTab = ParentNavDestination.NOTIFICATIONS },
                                    onOpenChildNotifications = { child ->
                                        viewModel.selectChild(child.id)
                                        focusedNotifsChildId = child.id
                                    },
                                    onOpenAiReports = { currentTab = ParentNavDestination.REPORTS },
                                    unreadNotificationCount = unreadNotifications
                                )
                                ParentNavDestination.NOTIFICATIONS -> NotificationsScreen(
                                    activeChild = activeChild,
                                    notifications = notifications,
                                    callLogs = callLogs,
                                    canViewNotifications = canViewNotifications,
                                    trialDaysLeft = trialDaysLeft,
                                    paidDaysLeft = paidDaysLeft,
                                    onOpenBilling = { currentTab = ParentNavDestination.SETTINGS },
                                    onShareNotification = { childId, app, cat, text, allowPreview, direction ->
                                        viewModel.shareNotificationManually(childId, app, cat, text, allowPreview, direction)
                                    },
                                    readThreadWatermarks = prefs.readThreadWatermarks,
                                    onMarkThreadsRead = { viewModel.markNotificationThreadsRead(it) },
                                    deviceTrialReused = deviceTrialReused,
                                    hasMoreNotifications = notifications.size >= notificationsLimit.toInt(),
                                    onLoadMoreNotifications = { viewModel.loadMoreNotifications() },
                                    hasMoreCallLogs = callLogs.size >= callLogsLimit.toInt(),
                                    onLoadMoreCallLogs = { viewModel.loadMoreCallLogs() },
                                    mutedApps = prefs.mutedNotificationApps,
                                    onToggleMutedApp = { app, muted -> viewModel.setNotificationAppMuted(app, muted) },
                                    onSetMutedApps = { apps -> viewModel.setMutedNotificationApps(apps) }
                                )
                                ParentNavDestination.LOCATION -> LocationScreen(
                                    activeChild = activeChild,
                                    safeZones = safeZones,
                                    locationHistory = locationHistory,
                                    children = children,
                                    onSelectChild = { viewModel.selectChild(it) },
                                    onRequestRefresh = { viewModel.requestLocationRefresh(it) },
                                    onAddSafeZone = { c, n, t, lat, lng, rad, en, ex ->
                                        viewModel.addSafeZone(c, n, t, lat, lng, rad, en, ex)
                                    },
                                    onDeleteSafeZone = { viewModel.deleteSafeZone(it) }
                                )
                                ParentNavDestination.APPS -> AppsAndScreenTimeScreen(
                                    isScreenTimeTab = false,
                                    activeChild = activeChild,
                                    apps = appUsage,
                                    onUpsertAppRule = { id, cId, name, cat, used, week, lim, s, r, nw ->
                                        viewModel.upsertAppRule(id, cId, name, cat, used, week, lim, s, r, nw)
                                    },
                                    onUpdateChildSchedules = { c, lim, study, bed ->
                                        viewModel.updateChildRules(
                                            c.id, c.name, lim, study, bed,
                                            c.sharingNotifications, c.sharingLocation, c.sharingAppUsage
                                        )
                                    },
                                    onOpenAlerts = { currentTab = ParentNavDestination.ALERTS },
                                    onOpenFamilyManagement = { currentTab = ParentNavDestination.FAMILY }
                                )
                                ParentNavDestination.SCREEN_TIME -> AppsAndScreenTimeScreen(
                                    isScreenTimeTab = true,
                                    activeChild = activeChild,
                                    apps = appUsage,
                                    onUpsertAppRule = { id, cId, name, cat, used, week, lim, s, r, nw ->
                                        viewModel.upsertAppRule(id, cId, name, cat, used, week, lim, s, r, nw)
                                    },
                                    onUpdateChildSchedules = { c, lim, study, bed ->
                                        viewModel.updateChildRules(
                                            c.id, c.name, lim, study, bed,
                                            c.sharingNotifications, c.sharingLocation, c.sharingAppUsage
                                        )
                                    },
                                    onOpenAlerts = { currentTab = ParentNavDestination.ALERTS },
                                    onOpenFamilyManagement = { currentTab = ParentNavDestination.FAMILY }
                                )
                                ParentNavDestination.ALERTS -> AlertsScreen(
                                    alerts = alerts,
                                    alertPreferences = alertPreferences,
                                    onAcknowledgeAlert = { viewModel.acknowledgeAlert(it) },
                                    onUpdatePreference = { type, enabled, threshold ->
                                        viewModel.updateAlertPreference(type, enabled, threshold)
                                    }
                                )
                                ParentNavDestination.REPORTS -> ReportsAndAiScreen(
                                    activeChild = activeChild,
                                    apps = appUsage,
                                    alerts = alerts,
                                    aiInsights = aiInsights,
                                    aiState = aiState,
                                    allowAiConsent = prefs.allowAiAnalysis,
                                    onToggleAiConsent = { viewModel.setAiConsent(it) },
                                    onGenerateAiReport = { c, type, note ->
                                        viewModel.runAiAnalysis(c, type, note)
                                    }
                                )
                                ParentNavDestination.FAMILY -> FamilyAndSettingsScreen(
                                    isSettingsTab = false,
                                    children = children,
                                    guardians = guardians,
                                    guardianInvites = guardianInvites,
                                    activeGuardianInvite = activeGuardianInvite,
                                    isCoGuardian = isCoGuardian,
                                    sharedFamilyLabel = sharedFamilyLabel,
                                    isBusy = isBusy,
                                    auditLogs = auditLogs,
                                    darkThemeEnabled = prefs.darkThemeEnabled,
                                    biometricLockEnabled = prefs.biometricLockEnabled,
                                    onAddChild = { n, a, m, l, s, b, pwd ->
                                        viewModel.addChild(
                                            name = n,
                                            age = a,
                                            deviceModel = m,
                                            dailyLimitMinutes = l,
                                            studySchedule = s,
                                            bedtimeSchedule = b,
                                            childPassword = pwd,
                                            onBlockedByTrial = {
                                                showTrialLimitDialog = true
                                            },
                                            onBlockedByUnpaired = { pending ->
                                                pairingRequiredChild = pending
                                            },
                                            onCreated = { created ->
                                                viewModel.clearActivePairingCode()
                                                pairingChild = created
                                            }
                                        )
                                    },
                                    isTrialRestricted = isTrialRestricted,
                                    onTrialLimitReached = { showTrialLimitDialog = true },
                                    onBlockedByUnpaired = { pending ->
                                        pairingRequiredChild = pending
                                    },
                                    onDeleteChild = { target ->
                                        deleteTargetChild = target
                                    },
                                    onOpenPairing = { c ->
                                        viewModel.clearActivePairingCode()
                                        pairingChild = c
                                    },
                                    onSetChildPassword = { c, pwd, done ->
                                        viewModel.setChildUnlockPassword(c, pwd, done)
                                    },
                                    onRevokeDevice = { viewModel.revokeDevice(it) },
                                    onGenerateGuardianInvite = { role, email -> viewModel.generateGuardianInvite(role, email) },
                                    onClearActiveGuardianInvite = { viewModel.clearActiveGuardianInvite() },
                                    onRevokeGuardianInvite = { viewModel.revokeGuardianInvite(it) },
                                    onJoinFamilyWithCode = { code, done -> viewModel.joinFamilyWithCode(code, done) },
                                    onLeaveSharedFamily = { viewModel.leaveSharedFamily() },
                                    onRemoveGuardian = { viewModel.removeGuardian(it) },
                                    onToggleDarkTheme = { viewModel.setDarkTheme(it) },
                                    onToggleBiometric = { viewModel.setBiometricLock(it) },
                                    onSwitchToChildMode = { viewModel.setRole(UserRole.CHILD) },
                                    onDeleteAllData = { viewModel.deleteAllData(performSignOut) },
                                    onSignOut = performSignOut
                                )
                                ParentNavDestination.SETTINGS -> FamilyAndSettingsScreen(
                                    isSettingsTab = true,
                                    children = children,
                                    guardians = guardians,
                                    guardianInvites = guardianInvites,
                                    activeGuardianInvite = activeGuardianInvite,
                                    isCoGuardian = isCoGuardian,
                                    sharedFamilyLabel = sharedFamilyLabel,
                                    isBusy = isBusy,
                                    auditLogs = auditLogs,
                                    darkThemeEnabled = prefs.darkThemeEnabled,
                                    biometricLockEnabled = prefs.biometricLockEnabled,
                                    userProfile = userProfile,
                                    billingSubscription = billingSubscription,
                                    billingOrders = billingOrders,
                                    isBillingServerLive = isBillingServerLive,
                                    isEligibleForBilling = isEligibleForBilling,
                                    pendingBillingIdempotencyKey = prefs.pendingBillingIdempotencyKey,
                                    pendingBillingOrderId = prefs.pendingBillingOrderId,
                                    onCheckBillingServerStatus = {
                                        viewModel.checkBillingServerStatus()
                                    },
                                    onStartBillingCheckout = { method, phone, planId ->
                                        viewModel.startBillingCheckout(method, phone, planId)
                                    },
                                    onRefreshBillingStatus = {
                                        viewModel.refreshBillingStatusFromWorker()
                                    },
                                    onClearPendingBillingAttempt = {
                                        viewModel.clearPendingBillingAttempt()
                                    },
                                    onAddChild = { n, a, m, l, s, b, pwd ->
                                        viewModel.addChild(
                                            name = n,
                                            age = a,
                                            deviceModel = m,
                                            dailyLimitMinutes = l,
                                            studySchedule = s,
                                            bedtimeSchedule = b,
                                            childPassword = pwd,
                                            onBlockedByTrial = {
                                                showTrialLimitDialog = true
                                            },
                                            onBlockedByUnpaired = { pending ->
                                                pairingRequiredChild = pending
                                            },
                                            onCreated = { created ->
                                                viewModel.clearActivePairingCode()
                                                pairingChild = created
                                            }
                                        )
                                    },
                                    isTrialRestricted = isTrialRestricted,
                                    onTrialLimitReached = { showTrialLimitDialog = true },
                                    onBlockedByUnpaired = { pending ->
                                        pairingRequiredChild = pending
                                    },
                                    onDeleteChild = { target ->
                                        deleteTargetChild = target
                                    },
                                    onOpenPairing = { c ->
                                        viewModel.clearActivePairingCode()
                                        pairingChild = c
                                    },
                                    onSetChildPassword = { c, pwd, done ->
                                        viewModel.setChildUnlockPassword(c, pwd, done)
                                    },
                                    onRevokeDevice = { viewModel.revokeDevice(it) },
                                    onGenerateGuardianInvite = { role, email -> viewModel.generateGuardianInvite(role, email) },
                                    onClearActiveGuardianInvite = { viewModel.clearActiveGuardianInvite() },
                                    onRevokeGuardianInvite = { viewModel.revokeGuardianInvite(it) },
                                    onJoinFamilyWithCode = { code, done -> viewModel.joinFamilyWithCode(code, done) },
                                    onLeaveSharedFamily = { viewModel.leaveSharedFamily() },
                                    onRemoveGuardian = { viewModel.removeGuardian(it) },
                                    onToggleDarkTheme = { viewModel.setDarkTheme(it) },
                                    onToggleBiometric = { viewModel.setBiometricLock(it) },
                                    onSwitchToChildMode = { viewModel.setRole(UserRole.CHILD) },
                                    onDeleteAllData = { viewModel.deleteAllData(performSignOut) },
                                    onSignOut = performSignOut
                                )
                            }
                            }
                        }
                    }
                }
            }
        }
    }

    pairingChild?.let { target ->
        ParentPairingDialog(
            child = target,
            pairingCode = pairingCode?.takeIf { it.childId == target.id },
            isBusy = isBusy,
            onGenerateNew = { viewModel.generatePairingCode(target) },
            onDismiss = { pairingChild = null },
            onDeletePendingChild = if (!isCoGuardian && !isTrialRestricted) {
                { pending ->
                    pairingChild = null
                    deleteTargetChild = pending
                }
            } else null
        )
    }

    pairingRequiredChild?.let { pending ->
        PairingRequiredDialog(
            pendingChild = pending,
            canDelete = !isCoGuardian && !isTrialRestricted,
            onPairNow = { target ->
                pairingRequiredChild = null
                viewModel.clearActivePairingCode()
                pairingChild = target
            },
            onDeletePending = { target ->
                pairingRequiredChild = null
                deleteTargetChild = target
            },
            onDismiss = { pairingRequiredChild = null }
        )
    }

    if (showTrialLimitDialog) {
        TrialLimitDialog(
            onOpenBilling = {
                showTrialLimitDialog = false
                currentTab = ParentNavDestination.SETTINGS
            },
            onDismiss = { showTrialLimitDialog = false }
        )
    }

    deleteTargetChild?.let { target ->
        DeleteChildConfirmDialog(
            child = target,
            isBusy = isBusy,
            onConfirm = { childToDelete ->
                viewModel.deleteChild(childToDelete) {
                    deleteTargetChild = null
                }
            },
            onDismiss = { deleteTargetChild = null }
        )
    }
}
