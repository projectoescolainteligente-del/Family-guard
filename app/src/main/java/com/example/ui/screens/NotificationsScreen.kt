package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CallLogRecord
import com.example.data.model.CallLogType
import com.example.data.model.ChildProfile
import com.example.data.model.MessageDirection
import com.example.data.model.NotificationCategory
import com.example.data.model.SharedNotification
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FamilyMemberAvatar
import com.example.ui.components.StatusPill
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SafeGreen
import com.example.ui.theme.SoftMint
import com.example.ui.theme.SosRed
import com.example.ui.theme.WarningAmber
import com.example.util.CallLogHelper
import com.example.util.ContactChatThread
import com.example.util.ContactThreadEvent
import com.example.util.ContactThreadGrouper
import com.example.util.DeviceInfoHelper

private val PRIORITY_NOTIF_APPS = listOf(
    "WhatsApp", "WhatsApp Business", "Instagram", "Facebook",
    "Messenger", "TikTok", "Telegram", "Signal", "Viber", "Discord", "Snapchat", "SMS"
)

@Composable
fun NotificationsScreen(
    activeChild: ChildProfile?,
    notifications: List<SharedNotification>,
    callLogs: List<CallLogRecord> = emptyList(),
    canViewNotifications: Boolean = true,
    trialDaysLeft: Int? = null,
    paidDaysLeft: Int? = null,
    onOpenBilling: (() -> Unit)? = null,
    onShareNotification: (String, String, NotificationCategory, String, Boolean, MessageDirection) -> Unit,
    readThreadWatermarks: Map<String, Long> = emptyMap(),
    onMarkThreadsRead: (Map<String, Long>) -> Unit = {},
    deviceTrialReused: Boolean = false,
    focusedDeviceName: String? = null,
    hasMoreNotifications: Boolean = false,
    onLoadMoreNotifications: () -> Unit = {},
    hasMoreCallLogs: Boolean = false,
    onLoadMoreCallLogs: () -> Unit = {},
    mutedApps: Set<String> = emptySet(),
    onToggleMutedApp: (String, Boolean) -> Unit = { _, _ -> },
    onSetMutedApps: (Set<String>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Conversas/Notificações, 1 = Chamadas
    var searchQuery by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf("Todas") }
    var selectedCallFilter by remember { mutableStateOf("Todas") }
    var selectedContactKey by remember { mutableStateOf<String?>(null) }
    var openedCallThread by remember { mutableStateOf<ContactChatThread?>(null) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showManageAppsDialog by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var listenerEnabled by remember { mutableStateOf(DeviceInfoHelper.isNotificationListenerEnabled(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerEnabled = DeviceInfoHelper.isNotificationListenerEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val childNotifs = remember(notifications, activeChild) {
        notifications.filter { activeChild == null || nMatchesChild(it, activeChild) }
    }
    val childCalls = remember(callLogs, activeChild) {
        callLogs.filter { activeChild == null || it.childId == activeChild.id }
    }
    val visibleChildNotifs = remember(childNotifs, mutedApps) {
        if (mutedApps.isEmpty()) childNotifs
        else childNotifs.filter { it.appName.trim().lowercase() !in mutedApps }
    }
    val notificationCountsByApp = remember(childNotifs) {
        childNotifs.groupingBy { it.appName.trim().lowercase() }.eachCount()
    }
    val allAppsForManager = remember(childNotifs, mutedApps) {
        val priorityOrder = PRIORITY_NOTIF_APPS.withIndex().associate { it.value.lowercase() to it.index }
        val byKey = linkedMapOf<String, String>()
        PRIORITY_NOTIF_APPS.forEach { byKey[it.lowercase()] = it }
        childNotifs.forEach { n ->
            val clean = n.appName.trim()
            if (clean.isNotBlank()) byKey.putIfAbsent(clean.lowercase(), clean)
        }
        mutedApps.forEach { key ->
            if (key.isNotBlank()) {
                byKey.putIfAbsent(key, key.replaceFirstChar { it.uppercase() })
            }
        }
        byKey.values.sortedWith(
            compareBy<String> { priorityOrder[it.lowercase()] ?: Int.MAX_VALUE }
                .thenBy { it.lowercase() }
        )
    }

    val availableApps = remember(visibleChildNotifs) {
        val priorityOrder = PRIORITY_NOTIF_APPS.withIndex().associate { it.value.lowercase() to it.index }
        val sorted = visibleChildNotifs
            .map { it.appName.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sortedWith(
                compareBy<String> { priorityOrder[it.lowercase()] ?: Int.MAX_VALUE }
                    .thenBy { it.lowercase() }
            )
        listOf("Todas") + sorted
    }
    val effectiveSelectedApp = if (availableApps.any { it.equals(selectedApp, ignoreCase = true) }) {
        selectedApp
    } else {
        "Todas"
    }

    val filteredNotifs = remember(visibleChildNotifs, effectiveSelectedApp) {
        visibleChildNotifs.filter { n ->
            effectiveSelectedApp == "Todas" || n.appName.equals(effectiveSelectedApp, ignoreCase = true)
        }
    }

    // Group notifications & matching calls into per-contact chat threads
    val allContactThreads = remember(filteredNotifs, childCalls) {
        ContactThreadGrouper.groupThreads(filteredNotifs, childCalls)
    }
    val unreadCountByThread = remember(allContactThreads, readThreadWatermarks) {
        allContactThreads.associate { thread ->
            thread.contactKey to ContactThreadGrouper.unreadCountForThread(thread, readThreadWatermarks)
        }
    }
    val unreadThreadsCount = remember(unreadCountByThread) {
        unreadCountByThread.values.count { it > 0 }
    }

    val visibleThreads = remember(allContactThreads, searchQuery) {
        if (searchQuery.isBlank()) allContactThreads
        else allContactThreads.filter { t ->
            t.displayName.contains(searchQuery, ignoreCase = true) ||
                t.phoneNumber.orEmpty().contains(searchQuery, ignoreCase = true) ||
                t.appNames.any { it.contains(searchQuery, ignoreCase = true) } ||
                t.events.any { ev ->
                    ev is ContactThreadEvent.MessageEvent &&
                        ev.body.contains(searchQuery, ignoreCase = true)
                }
        }
    }

    val filteredCalls = remember(childCalls, searchQuery, selectedCallFilter) {
        childCalls.filter { c ->
            val typeMatch = when (selectedCallFilter) {
                "Recebidas" -> c.callType == CallLogType.INCOMING.name
                "Efectuadas" -> c.callType == CallLogType.OUTGOING.name
                "Perdidas" -> c.callType == CallLogType.MISSED.name || c.callType == CallLogType.REJECTED.name
                else -> true
            }
            val queryMatch = searchQuery.isBlank() ||
                c.phoneNumber.contains(searchQuery, ignoreCase = true) ||
                c.contactName.orEmpty().contains(searchQuery, ignoreCase = true)
            typeMatch && queryMatch
        }
    }

    // Resolve active chat thread when a contact is tapped
    val activeThread = remember(selectedContactKey, openedCallThread, childNotifs, childCalls) {
        openedCallThread ?: selectedContactKey?.let { key ->
            ContactThreadGrouper.groupThreads(childNotifs, childCalls)
                .firstOrNull { it.contactKey == key }
        }
    }

    if (canViewNotifications && activeThread != null) {
        LaunchedEffect(activeThread.contactKey, activeThread.events.size, activeThread.latestTimestampMs, readThreadWatermarks) {
            val updates = ContactThreadGrouper.buildReadUpdatesForThread(activeThread, readThreadWatermarks)
            if (updates.isNotEmpty()) {
                onMarkThreadsRead(updates)
            }
        }
        BackHandler {
            selectedContactKey = null
            openedCallThread = null
        }
        ContactChatThreadView(
            thread = activeThread,
            onBack = {
                selectedContactKey = null
                openedCallThread = null
            },
            modifier = modifier.fillMaxSize()
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        TabRow(
            selectedTabIndex = selectedSection,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = BrandTeal
        ) {
            Tab(
                selected = selectedSection == 0,
                onClick = {
                    selectedSection = 0
                    searchQuery = ""
                },
                icon = { Icon(Icons.Rounded.Notifications, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = {
                    Text(
                        if (unreadThreadsCount > 0) "Conversas ($unreadThreadsCount)" else "Conversas",
                        maxLines = 1
                    )
                },
                modifier = Modifier.testTag("tab_notifications")
            )
            Tab(
                selected = selectedSection == 1,
                onClick = {
                    selectedSection = 1
                    searchQuery = ""
                },
                icon = { Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = { Text("Chamadas (${childCalls.size})", maxLines = 1) },
                modifier = Modifier.testTag("tab_calls")
            )
        }

        if (selectedSection == 0) {
            if (!canViewNotifications) {
                LazyColumn(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            text = focusedDeviceName?.let { "Notificações de $it" } ?: "Conversas e Notificações",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    item {
                        NotificationsTrialExpiredBanner(
                            onOpenBilling = onOpenBilling,
                            deviceTrialReused = deviceTrialReused
                        )
                    }
                }
                return@Column
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = focusedDeviceName?.let { "Conversas de $it" } ?: "Conversas por contacto",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        paidDaysLeft != null -> "Subscrição activa ($paidDaysLeft d) · Agrupado por nome ou número"
                                        trialDaysLeft != null -> "Teste grátis ($trialDaysLeft d) · Agrupado por nome ou número"
                                        else -> "Toque num contacto para abrir o histórico em chat"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = { showManageAppsDialog = true },
                                    modifier = Modifier.testTag("manage_notification_apps_button")
                                ) {
                                    Icon(
                                        imageVector = if (mutedApps.isNotEmpty()) Icons.Rounded.NotificationsOff else Icons.Rounded.Tune,
                                        contentDescription = "Activar ou desactivar notificações por aplicação",
                                        tint = if (mutedApps.isNotEmpty()) WarningAmber else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showShareDialog = true },
                                    enabled = activeChild != null,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.testTag("add_shared_notification_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Registar")
                                }
                            }
                        }

                        if (mutedApps.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = WarningAmber.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(role = Role.Button) { showManageAppsDialog = true }
                                    .testTag("muted_apps_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.NotificationsOff,
                                        contentDescription = null,
                                        tint = WarningAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = if (mutedApps.size == 1) {
                                            "1 aplicação desactivada neste painel"
                                        } else {
                                            "${mutedApps.size} aplicações desactivadas neste painel"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "Gerir",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = BrandTeal,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Privacy status bar
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = BrandTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Mensagens agrupadas por contacto. Senhas, OTP/2FA e dados bancários são filtrados automaticamente.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        if (!listenerEnabled) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Acesso a notificações",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Active no telemóvel do filho para receber conversas em tempo real.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    TextButton(onClick = { DeviceInfoHelper.openNotificationListenerSettings(context) }) {
                                        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Abrir")
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Pesquisar contacto, número ou mensagem...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("notifications_search_input")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableApps.forEach { app ->
                                FilterChip(
                                    selected = effectiveSelectedApp.equals(app, ignoreCase = true),
                                    onClick = { selectedApp = app },
                                    label = { Text(app) }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                }

                if (visibleThreads.isEmpty()) {
                    item {
                        Box(modifier = Modifier.padding(16.dp)) {
                            EmptyStatePanel(
                                icon = Icons.Rounded.NotificationsNone,
                                title = if (focusedDeviceName != null) {
                                    "Sem conversas de $focusedDeviceName"
                                } else {
                                    "Sem notificações neste filtro"
                                },
                                description = if (mutedApps.isNotEmpty() && childNotifs.isNotEmpty() && visibleChildNotifs.isEmpty()) {
                                    "Todas as aplicações com mensagens estão desactivadas. Toque em \"Gerir\" acima para voltar a activá-las."
                                } else {
                                    "Quando o dispositivo vinculado receber mensagens, cada contacto ou número aparecerá aqui como uma conversa."
                                }
                            )
                        }
                    }
                } else {
                    items(visibleThreads, key = { it.contactKey }) { thread ->
                        ContactThreadRow(
                            thread = thread,
                            unreadCount = unreadCountByThread[thread.contactKey] ?: 0,
                            onClick = {
                                openedCallThread = null
                                selectedContactKey = thread.contactKey
                            }
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                            modifier = Modifier.padding(start = 76.dp, end = 16.dp)
                        )
                    }
                }
                if (hasMoreNotifications) {
                    item(key = "load_more_notifications") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedButton(
                                onClick = onLoadMoreNotifications,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("load_more_notifications_button")
                            ) {
                                Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Carregar histórico mais antigo")
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(18.dp)) }
            }
        } else {
            val totalSeconds = remember(childCalls) { childCalls.sumOf { it.durationSeconds } }
            val missedCount = remember(childCalls) {
                childCalls.count {
                    it.callType == CallLogType.MISSED.name || it.callType == CallLogType.REJECTED.name
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Histórico de Chamadas",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Toque numa chamada para abrir o chat completo do contacto.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CallSummaryPill("Total", "${childCalls.size}", BrandTeal, Modifier.weight(1f))
                        CallSummaryPill("Duração", CallLogHelper.formatCallDuration(totalSeconds), SafeGreen, Modifier.weight(1f))
                        CallSummaryPill("Perdidas", "$missedCount", SosRed, Modifier.weight(1f))
                    }
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Pesquisar por número ou contacto...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calls_search_input")
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Todas", "Recebidas", "Efectuadas", "Perdidas").forEach { label ->
                            FilterChip(
                                selected = selectedCallFilter == label,
                                onClick = { selectedCallFilter = label },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                if (filteredCalls.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Phone,
                            title = "Sem chamadas registadas",
                            description = "No telemóvel do filho, active a permissão \"Registo de chamadas\" para sincronizar números e durações."
                        )
                    }
                } else {
                    items(filteredCalls, key = { it.id }) { call ->
                        val type = CallLogType.fromRaw(call.callType)
                        val (icon, color) = when (type) {
                            CallLogType.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived to SafeGreen
                            CallLogType.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade to BrandTeal
                            CallLogType.MISSED -> Icons.AutoMirrored.Rounded.CallMissed to SosRed
                            CallLogType.REJECTED -> Icons.Rounded.PhoneDisabled to WarningAmber
                            CallLogType.OTHER -> Icons.Rounded.Phone to BrandTeal
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) {
                                    openedCallThread = ContactThreadGrouper.buildThreadForCallContact(
                                        contactName = call.contactName,
                                        phoneNumber = call.phoneNumber,
                                        notifications = childNotifs,
                                        callLogs = childCalls
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(color.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = type.labelPt,
                                        tint = color,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = call.contactName?.takeIf { it.isNotBlank() } ?: call.phoneNumber,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${type.labelPt} · ${DeviceInfoHelper.formatDateTime(call.timestampMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                StatusPill(
                                    text = CallLogHelper.formatCallDuration(call.durationSeconds),
                                    color = color,
                                    leadingDot = false
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        }
                    }
                }
                if (hasMoreCallLogs) {
                    item(key = "load_more_calls") {
                        OutlinedButton(
                            onClick = onLoadMoreCallLogs,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .height(48.dp)
                                .testTag("load_more_calls_button")
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Carregar chamadas mais antigas")
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    if (showShareDialog && activeChild != null) {
        ShareNotificationDialog(
            onDismiss = { showShareDialog = false },
            onSubmit = { app, cat, text, includePreview, direction ->
                onShareNotification(activeChild.id, app, cat, text, includePreview, direction)
                showShareDialog = false
            }
        )
    }

    if (showManageAppsDialog) {
        ManageNotificationAppsDialog(
            apps = allAppsForManager,
            mutedApps = mutedApps,
            countsByApp = notificationCountsByApp,
            onToggleMuted = onToggleMutedApp,
            onSetMutedApps = onSetMutedApps,
            onDismiss = { showManageAppsDialog = false }
        )
    }
}

private fun nMatchesChild(notif: SharedNotification, child: ChildProfile): Boolean =
    notif.childId == child.id

@Composable
private fun ContactThreadRow(
    thread: ContactChatThread,
    unreadCount: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("contact_chat_row_${thread.contactKey}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FamilyMemberAvatar(name = thread.displayName, size = 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = thread.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = ContactThreadGrouper.formatListTime(thread.latestTimestampMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unreadCount > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = if (unreadCount > 0) FontWeight.Medium else FontWeight.Normal
                )
            }
            Spacer(Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (thread.latestIsOutgoing) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = "Última enviada",
                            tint = BrandTeal,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = buildString {
                            val appSummary = thread.appNames.firstOrNull()
                            if (!appSummary.isNullOrBlank()) {
                                append(appSummary)
                                append(" · ")
                            }
                            append(thread.latestPreview)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (unreadCount > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(BrandTeal)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("contact_unread_badge_${thread.contactKey}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$unreadCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactChatThreadView(
    thread: ContactChatThread,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val isDark = MaterialTheme.colorScheme.background.red < 0.3f

    // Group chronologically by day header for authentic chat reading experience
    val groupedByDay = remember(thread.events) {
        val result = mutableListOf<Pair<String, List<ContactThreadEvent>>>()
        var currentDay = ""
        var bucket = mutableListOf<ContactThreadEvent>()
        for (event in thread.events) {
            val day = ContactThreadGrouper.formatDayLabel(event.timestampMs)
            if (day != currentDay) {
                if (bucket.isNotEmpty()) {
                    result.add(currentDay to bucket.toList())
                }
                currentDay = day
                bucket = mutableListOf(event)
            } else {
                bucket.add(event)
            }
        }
        if (bucket.isNotEmpty()) result.add(currentDay to bucket.toList())
        result
    }

    val totalItems = remember(groupedByDay) {
        groupedByDay.sumOf { 1 + it.second.size }
    }

    LaunchedEffect(totalItems) {
        if (totalItems > 0) {
            listState.scrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Chat Header Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 0.dp
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("contact_chat_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar às conversas",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    FamilyMemberAvatar(name = thread.displayName, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = thread.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            if (thread.outgoingCount > 0) {
                                append("${thread.incomingCount} rec. · ${thread.outgoingCount} env.")
                            } else {
                                append(
                                    if (thread.notificationCount == 1) "1 recebida"
                                    else "${thread.notificationCount} recebidas"
                                )
                            }
                            if (thread.callCount > 0) {
                                append(" · ")
                                append(if (thread.callCount == 1) "1 chamada" else "${thread.callCount} chamadas")
                            }
                            if (thread.appNames.isNotEmpty()) {
                                append(" · ")
                                append(thread.appNames.joinToString(", "))
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                // Compact directional legend so parents distinguish received vs sent immediately
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(10.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
                        ) {}
                        Text(
                            text = "Recebidas (esquerda)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(BrandTeal)
                        )
                        Text(
                            text = "Enviadas (direita)",
                            style = MaterialTheme.typography.labelSmall,
                            color = BrandTeal,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            }
        }

        // Chronological Chat Messages & Call Events
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { Spacer(Modifier.height(6.dp)) }

            groupedByDay.forEach { (dayLabel, events) ->
                item(key = "day_$dayLabel") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50.dp),
                            color = if (isDark) MaterialTheme.colorScheme.surfaceVariant else SoftMint
                        ) {
                            Text(
                                text = dayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                items(events, key = { it.keyId }) { event ->
                    when (event) {
                        is ContactThreadEvent.MessageEvent -> {
                            NotificationChatBubble(
                                appName = event.notification.appName,
                                body = event.body,
                                timestampMs = event.notification.timestampMs,
                                sensitiveFiltered = event.notification.sensitiveFiltered,
                                isOutgoing = event.isOutgoing
                            )
                        }
                        is ContactThreadEvent.CallEvent -> {
                            CallTimelinePill(call = event.call)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(10.dp)) }
        }

        // Read-only parental footer note
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Histórico de leitura · Recebidas à esquerda · Enviadas à direita",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun NotificationChatBubble(
    appName: String,
    body: String,
    timestampMs: Long,
    sensitiveFiltered: Boolean,
    isOutgoing: Boolean
) {
    val bubbleShape = if (isOutgoing) {
        RoundedCornerShape(
            topStart = 14.dp,
            topEnd = 4.dp,
            bottomEnd = 14.dp,
            bottomStart = 14.dp
        )
    } else {
        RoundedCornerShape(
            topStart = 4.dp,
            topEnd = 14.dp,
            bottomEnd = 14.dp,
            bottomStart = 14.dp
        )
    }

    val containerColor = if (isOutgoing) BrandTeal else MaterialTheme.colorScheme.surface
    val border = if (isOutgoing) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    val bodyColor = if (isOutgoing) PureWhite else MaterialTheme.colorScheme.onSurface
    val metaColor = if (isOutgoing) PureWhite.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
    val appColor = if (isOutgoing) PureWhite else BrandTeal

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(if (isOutgoing) "chat_bubble_outgoing" else "chat_bubble_incoming"),
        horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = bubbleShape,
            color = containerColor,
            border = border
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = appName,
                        style = MaterialTheme.typography.labelSmall,
                        color = appColor,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isOutgoing) "· Enviada" else "· Recebida",
                        style = MaterialTheme.typography.labelSmall,
                        color = metaColor,
                        fontWeight = FontWeight.Medium
                    )
                    if (sensitiveFiltered) {
                        StatusPill(
                            text = "Filtrado",
                            color = if (isOutgoing) PureWhite else SafeGreen,
                            leadingDot = false
                        )
                    }
                }
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = bodyColor
                )
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = ContactThreadGrouper.formatMessageTime(timestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = metaColor
                    )
                    if (isOutgoing) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = "Enviada",
                            tint = metaColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CallTimelinePill(call: CallLogRecord) {
    val type = CallLogType.fromRaw(call.callType)
    val (icon, color) = when (type) {
        CallLogType.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived to SafeGreen
        CallLogType.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade to BrandTeal
        CallLogType.MISSED -> Icons.AutoMirrored.Rounded.CallMissed to SosRed
        CallLogType.REJECTED -> Icons.Rounded.PhoneDisabled to WarningAmber
        CallLogType.OTHER -> Icons.Rounded.Phone to BrandTeal
    }
    val alignment = when (type) {
        CallLogType.INCOMING -> Alignment.CenterStart
        CallLogType.OUTGOING -> Alignment.CenterEnd
        else -> Alignment.Center
    }
    val tag = when (type) {
        CallLogType.INCOMING -> "call_pill_incoming"
        CallLogType.OUTGOING -> "call_pill_outgoing"
        else -> "call_pill_other"
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .testTag(tag),
        contentAlignment = alignment
    ) {
        Surface(
            shape = RoundedCornerShape(50.dp),
            color = color.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, color.copy(alpha = 0.28f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = type.labelPt, tint = color, modifier = Modifier.size(15.dp))
                Text(
                    text = "${type.labelPt} · ${CallLogHelper.formatCallDuration(call.durationSeconds)} · ${ContactThreadGrouper.formatMessageTime(call.timestampMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun CallSummaryPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.08f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = color,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ShareNotificationDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, NotificationCategory, String, Boolean, MessageDirection) -> Unit
) {
    var selectedApp by remember { mutableStateOf("WhatsApp") }
    var direction by remember { mutableStateOf(MessageDirection.INCOMING) }
    var text by remember { mutableStateOf("") }
    var allowPreview by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registar notificação partilhada") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = direction == MessageDirection.INCOMING,
                        onClick = { direction = MessageDirection.INCOMING },
                        label = { Text("Recebida") },
                        modifier = Modifier.testTag("share_direction_incoming")
                    )
                    FilterChip(
                        selected = direction == MessageDirection.OUTGOING,
                        onClick = { direction = MessageDirection.OUTGOING },
                        label = { Text("Enviada") },
                        modifier = Modifier.testTag("share_direction_outgoing")
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("WhatsApp", "Instagram", "Telegram", "SMS", "TikTok", "Signal").forEach { app ->
                        FilterChip(
                            selected = selectedApp == app,
                            onClick = { selectedApp = app },
                            label = { Text(app) }
                        )
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Contacto: mensagem (ex: João: oi)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = allowPreview, onCheckedChange = { allowPreview = it })
                    Text(
                        text = "Mostrar pré-visualização não sensível",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cat = if (selectedApp in listOf("WhatsApp", "Telegram", "SMS", "Signal")) {
                        NotificationCategory.MESSAGE
                    } else NotificationCategory.SOCIAL
                    onSubmit(selectedApp, cat, text, allowPreview, direction)
                }
            ) { Text("Partilhar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ManageNotificationAppsDialog(
    apps: List<String>,
    mutedApps: Set<String>,
    countsByApp: Map<String, Int>,
    onToggleMuted: (String, Boolean) -> Unit,
    onSetMutedApps: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var filter by remember { mutableStateOf("") }
    val filteredApps = remember(apps, filter) {
        if (filter.isBlank()) apps
        else apps.filter { it.contains(filter, ignoreCase = true) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp)
                .testTag("manage_notification_apps_dialog"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = BrandTeal,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notificações por aplicação",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Desactive as apps que não quer ver neste painel. O histórico continua guardado.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    placeholder = { Text("Procurar aplicação...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manage_apps_search_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = { onSetMutedApps(emptySet()) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("enable_all_notif_apps_button")
                    ) {
                        Text("Activar todas")
                    }
                    TextButton(
                        onClick = { onSetMutedApps(apps.map { it.lowercase() }.toSet()) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("disable_all_notif_apps_button")
                    ) {
                        Text("Desactivar todas", color = SosRed)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (filteredApps.isEmpty()) {
                        Text(
                            text = "Nenhuma aplicação encontrada.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else {
                        filteredApps.forEach { appName ->
                            val key = appName.trim().lowercase()
                            val isMuted = key in mutedApps
                            val count = countsByApp[key] ?: 0
                            val safeTag = key.replace(Regex("[^a-z0-9]+"), "_").trim('_')
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onToggleMuted(appName, !isMuted) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = appName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isMuted) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = when {
                                            isMuted && count > 0 -> "Desactivada · $count no histórico"
                                            isMuted -> "Desactivada"
                                            count == 1 -> "Activa · 1 notificação"
                                            count > 1 -> "Activa · $count notificações"
                                            else -> "Activa"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMuted) WarningAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    checked = !isMuted,
                                    onCheckedChange = { enabled -> onToggleMuted(appName, !enabled) },
                                    modifier = Modifier.testTag("toggle_notif_app_$safeTag")
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("manage_notification_apps_done_button")
                ) {
                    Text("Concluir", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
