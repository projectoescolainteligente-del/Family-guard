package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AlertEvent
import com.example.data.model.AlertPreference
import com.example.data.model.AlertSeverity
import com.example.data.model.AlertType
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.WarningAmber
import com.example.util.DeviceInfoHelper
import com.example.util.LocationHelper

@Composable
fun AlertsScreen(
    alerts: List<AlertEvent>,
    alertPreferences: List<AlertPreference>,
    onAcknowledgeAlert: (String) -> Unit,
    onUpdatePreference: (AlertType, Boolean, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    val prefsMap = remember(alertPreferences) {
        alertPreferences.associateBy { it.alertType }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Alertas e Emergências",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Histórico em tempo real e configuração individual por alerta",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Histórico (${alerts.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Configurar") })
            }
        }

        if (tab == 0) {
            if (alerts.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Rounded.NotificationsActive,
                        title = "Sem alertas registados",
                        description = "Alertas de bateria fraca, zonas seguras, limites e pedidos SOS aparecerão aqui instantaneamente."
                    )
                }
            } else {
                items(alerts, key = { it.id }) { alert ->
                    val severity = AlertSeverity.fromRaw(alert.severity)
                    val color = when (severity) {
                        AlertSeverity.CRITICAL -> AlertRed
                        AlertSeverity.WARNING -> WarningAmber
                        AlertSeverity.INFO -> ElectricBlue
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(if (!alert.acknowledged) 1.5.dp else 1.dp, color.copy(alpha = if (!alert.acknowledged) 0.7f else 0.3f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusPill(text = severity.labelPt, color = color)
                                Text(
                                    text = DeviceInfoHelper.formatDateTime(alert.createdAtMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = alert.message,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (alert.batteryPercent != null) {
                                Text(
                                    text = "Bateria no momento: ${alert.batteryPercent}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!alert.acknowledged) {
                                    OutlinedButton(
                                        onClick = { onAcknowledgeAlert(alert.id) },
                                        modifier = Modifier.testTag("ack_alert_${alert.id}")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Marcar como lido")
                                    }
                                }
                                if (alert.latitude != null && alert.longitude != null) {
                                    OutlinedButton(
                                        onClick = {
                                            LocationHelper.openInGoogleMaps(
                                                context,
                                                alert.latitude,
                                                alert.longitude,
                                                alert.title
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Ver local")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            items(AlertType.entries, key = { it.name }) { type ->
                val saved = prefsMap[type.name]
                val enabled = saved?.enabled ?: true
                val threshold = saved?.thresholdValue ?: type.defaultThreshold
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(
                                    imageVector = if (type == AlertType.SOS) Icons.Rounded.Warning else Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (type == AlertType.SOS) AlertRed else ElectricBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(type.labelPt, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            if (threshold > 0) {
                                val unit = when (type) {
                                    AlertType.LOW_BATTERY -> "$threshold%"
                                    else -> "$threshold min"
                                }
                                Text(
                                    text = "Limite configurado: $unit",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { onUpdatePreference(type, it, threshold) },
                            modifier = Modifier.testTag("toggle_alert_${type.name}")
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
