package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CallLogRecord
import com.example.data.model.CallLogType
import com.example.data.model.ChildProfile
import com.example.data.model.NotificationCategory
import com.example.data.model.SharedNotification
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.WarningAmber
import com.example.util.CallLogHelper
import com.example.util.DeviceInfoHelper

private val SUPPORTED_NOTIF_APPS = listOf(
    "Todas", "WhatsApp", "WhatsApp Business", "Instagram", "Facebook",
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
    onShareNotification: (String, String, NotificationCategory, String, Boolean) -> Unit,
    focusedDeviceName: String? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedSection by remember { mutableIntStateOf(0) } // 0 = Notificações, 1 = Chamadas
    var searchQuery by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf("Todas") }
    var selectedCallFilter by remember { mutableStateOf("Todas") }
    var showShareDialog by remember { mutableStateOf(false) }
    val listenerEnabled = remember(Unit) { DeviceInfoHelper.isNotificationListenerEnabled(context) }

    val filteredNotifs = remember(notifications, activeChild, searchQuery, selectedApp) {
        notifications.filter { n ->
            (activeChild == null || n.childId == activeChild.id) &&
                (selectedApp == "Todas" || n.appName.equals(selectedApp, ignoreCase = true)) &&
                (searchQuery.isBlank() ||
                    n.appName.contains(searchQuery, ignoreCase = true) ||
                    n.contentPreview.contains(searchQuery, ignoreCase = true))
        }
    }

    val childCalls = remember(callLogs, activeChild) {
        callLogs.filter { activeChild == null || it.childId == activeChild.id }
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

    Column(modifier = modifier) {
        TabRow(
            selectedTabIndex = selectedSection,
            containerColor = MaterialTheme.colorScheme.background
        ) {
            Tab(
                selected = selectedSection == 0,
                onClick = {
                    selectedSection = 0
                    searchQuery = ""
                },
                icon = { Icon(Icons.Rounded.Notifications, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = { Text("Notificações") },
                modifier = Modifier.testTag("tab_notifications")
            )
            Tab(
                selected = selectedSection == 1,
                onClick = {
                    selectedSection = 1
                    searchQuery = ""
                },
                icon = { Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(18.dp)) },
                text = { Text("Chamadas (${childCalls.size})") },
                modifier = Modifier.testTag("tab_calls")
            )
        }

        if (selectedSection == 0) {
            if (!canViewNotifications) {
                LazyColumn(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            text = focusedDeviceName?.let { "Notificações de $it" } ?: "Notificações de Mensagens",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    item {
                        NotificationsTrialExpiredBanner(onOpenBilling = onOpenBilling)
                    }
                }
                return@Column
            }

            LazyColumn(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = focusedDeviceName?.let { "Notificações de $it" } ?: "Notificações de Mensagens",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    paidDaysLeft != null -> "Subscrição paga: $paidDaysLeft ${if (paidDaysLeft == 1) "dia restante" else "dias restantes"} • Texto activo"
                                    trialDaysLeft != null -> "Teste grátis: $trialDaysLeft ${if (trialDaysLeft == 1) "dia restante" else "dias restantes"} • Texto activo"
                                    else -> "Texto activo em todas as apps de mensagens"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = { showShareDialog = true },
                            enabled = activeChild != null,
                            modifier = Modifier.testTag("add_shared_notification_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Registar")
                        }
                    }
                }

                item {
                    Surface(
                        color = SafeEmerald.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SafeEmerald.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = SafeEmerald)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pré-visualização Activa + Protecção",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = SafeEmerald
                                )
                                Text(
                                    text = "O texto das mensagens (ex.: \"oi\") de todas as apps de mensagens aparece aqui. Palavras-passe, OTP/2FA e dados bancários continuam bloqueados automaticamente.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                if (!listenerEnabled) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Acesso a notificações",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Active no telemóvel do filho (após desbloquear com a senha) em Notificações de mensagens.",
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
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Pesquisar por aplicação ou texto...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("notifications_search_input")
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SUPPORTED_NOTIF_APPS.forEach { app ->
                            FilterChip(
                                selected = selectedApp == app,
                                onClick = { selectedApp = app },
                                label = { Text(app) }
                            )
                        }
                    }
                }

                if (filteredNotifs.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.NotificationsNone,
                            title = if (focusedDeviceName != null) {
                                "Sem notificações de $focusedDeviceName"
                            } else {
                                "Sem notificações neste filtro"
                            },
                            description = if (focusedDeviceName != null) {
                                "Quando o telemóvel de $focusedDeviceName receber mensagens, elas aparecerão aqui em tempo real."
                            } else {
                                "Quando o dispositivo vinculado receber mensagens, o texto aparecerá aqui em tempo real."
                            }
                        )
                    }
                } else {
                    items(filteredNotifs, key = { it.id }) { notif ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ElectricBlue.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = notif.appName.take(2).uppercase(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = ElectricBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = notif.appName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = DeviceInfoHelper.formatDateTime(notif.timestampMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = notif.contentPreview,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatusPill(
                                            text = NotificationCategory.fromRaw(notif.category).labelPt,
                                            color = ElectricBlue,
                                            leadingDot = false
                                        )
                                        if (notif.sensitiveFiltered) {
                                            StatusPill(
                                                text = "Dado sensível filtrado",
                                                color = SafeEmerald
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        } else {
            val totalSeconds = remember(childCalls) { childCalls.sumOf { it.durationSeconds } }
            val missedCount = remember(childCalls) {
                childCalls.count {
                    it.callType == CallLogType.MISSED.name || it.callType == CallLogType.REJECTED.name
                }
            }

            LazyColumn(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Histórico de Chamadas",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Números que ligaram/receberam chamadas e duração exacta.",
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
                        CallSummaryPill(
                            label = "Total",
                            value = "${childCalls.size}",
                            color = ElectricBlue,
                            modifier = Modifier.weight(1f)
                        )
                        CallSummaryPill(
                            label = "Duração",
                            value = CallLogHelper.formatCallDuration(totalSeconds),
                            color = SafeEmerald,
                            modifier = Modifier.weight(1f)
                        )
                        CallSummaryPill(
                            label = "Perdidas",
                            value = "$missedCount",
                            color = AlertRed,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Pesquisar por número ou contacto...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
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
                            description = "No telemóvel do filho (desbloqueado com a senha), active a permissão \"Registo de chamadas\" para sincronizar números e durações."
                        )
                    }
                } else {
                    items(filteredCalls, key = { it.id }) { call ->
                        val type = CallLogType.fromRaw(call.callType)
                        val (icon, color) = when (type) {
                            CallLogType.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived to SafeEmerald
                            CallLogType.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade to ElectricBlue
                            CallLogType.MISSED -> Icons.AutoMirrored.Rounded.CallMissed to AlertRed
                            CallLogType.REJECTED -> Icons.Rounded.PhoneDisabled to WarningAmber
                            CallLogType.OTHER -> Icons.Rounded.Phone to ElectricBlue
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(color.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = type.labelPt,
                                        tint = color,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = call.contactName?.takeIf { it.isNotBlank() } ?: call.phoneNumber,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (!call.contactName.isNullOrBlank()) {
                                        Text(
                                            text = call.phoneNumber,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        StatusPill(text = type.labelPt, color = color, leadingDot = false)
                                        Text(
                                            text = DeviceInfoHelper.formatDateTime(call.timestampMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = color.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = CallLogHelper.formatCallDuration(call.durationSeconds),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = color,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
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
            onSubmit = { app, cat, text, includePreview ->
                onShareNotification(activeChild.id, app, cat, text, includePreview)
                showShareDialog = false
            }
        )
    }
}

@Composable
private fun CallSummaryPill(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.1f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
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
    onSubmit: (String, NotificationCategory, String, Boolean) -> Unit
) {
    var selectedApp by remember { mutableStateOf("WhatsApp") }
    var text by remember { mutableStateOf("") }
    var allowPreview by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registar notificação partilhada") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    label = { Text("Texto da mensagem (filtrado automaticamente)") },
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
                    onSubmit(selectedApp, cat, text, allowPreview)
                }
            ) { Text("Partilhar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
