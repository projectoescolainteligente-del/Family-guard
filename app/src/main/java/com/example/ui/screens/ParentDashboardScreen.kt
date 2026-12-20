package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AlertEvent
import com.example.data.model.AlertSeverity
import com.example.data.model.ChildProfile
import com.example.data.model.SharedNotification
import com.example.ui.components.AsyncDrawableImage
import com.example.ui.components.BatteryBadge
import com.example.ui.components.EmptyState
import com.example.ui.components.HeroBrandHeader
import com.example.ui.components.MetricCard
import com.example.ui.components.PremiumCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AlertRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.WarningAmber
import com.example.util.DeviceInfoHelper
import java.util.Calendar

@Composable
fun ParentDashboardScreen(
    parentName: String,
    children: List<ChildProfile>,
    activeChild: ChildProfile?,
    notifications: List<SharedNotification>,
    alerts: List<AlertEvent>,
    onSelectChild: (String) -> Unit,
    onAddChild: (String, Int?, String, Int, String, String) -> Unit,
    onOpenPairing: (ChildProfile) -> Unit,
    onSyncNow: () -> Unit,
    onOpenAlerts: () -> Unit,
    onOpenLocation: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAiReports: () -> Unit,
    onOpenChildNotifications: (ChildProfile) -> Unit = { onOpenNotifications() },
    isCoGuardian: Boolean = false,
    isTrialRestricted: Boolean = false,
    onTrialLimitReached: () -> Unit = {},
    onBlockedByUnpaired: (ChildProfile) -> Unit = {},
    onDeleteChild: ((ChildProfile) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showAddDialog by remember { mutableStateOf(false) }
    val pairedChildren = remember(children) {
        children.filter { !it.linkedDeviceUid.isNullOrBlank() }
    }
    val unpairedChild = remember(children) {
        children.firstOrNull { it.linkedDeviceUid.isNullOrBlank() }
    }
    val trialLimitReached = isTrialRestricted && children.isNotEmpty()
    val requestAddChild: () -> Unit = {
        when {
            trialLimitReached -> onTrialLimitReached()
            unpairedChild != null -> onBlockedByUnpaired(unpairedChild)
            else -> showAddDialog = true
        }
    }

    val unreadAlerts = alerts.filter { !it.acknowledged }
    val criticalAlerts = unreadAlerts.filter { it.severity == AlertSeverity.CRITICAL.name }
    val childNotifications = remember(notifications, activeChild) {
        activeChild?.let { c -> notifications.filter { it.childId == c.id } } ?: notifications
    }
    val greeting = remember(parentName) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val period = when {
            hour < 12 -> "Bom dia"
            hour < 18 -> "Boa tarde"
            else -> "Boa noite"
        }
        val firstName = parentName.trim().substringBefore(" ").ifBlank { "Encarregado" }
        "$period, $firstName"
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HeroBrandHeader(
            title = greeting,
            subtitle = if (children.isEmpty()) {
                "Adicione o primeiro perfil para iniciar a protecção familiar"
            } else {
                val onlineCount = pairedChildren.count { it.online }
                "${pairedChildren.size} emparelhado(s) • $onlineCount online agora"
            },
            trailing = {
                IconButton(
                    onClick = onSyncNow,
                    modifier = Modifier.testTag("parent_sync_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "Sincronizar agora",
                            tint = PureWhite,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        )

        // Critical SOS Alert Banner if any
        if (criticalAlerts.isNotEmpty()) {
            val latest = criticalAlerts.first()
            PremiumCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("critical_alert_banner"),
                cornerRadius = 20.dp,
                containerColor = AlertRed.copy(alpha = 0.11f),
                borderColor = AlertRed,
                borderWidth = 1.5.dp,
                elevation = 2.dp,
                onClick = onOpenAlerts,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(AlertRed),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = "Alerta crítico",
                            tint = PureWhite,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = latest.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = AlertRed,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = latest.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(text = "Urgente", color = AlertRed, leadingDot = false)
                }
            }
        }

        // Primary Home Action: Adicionar perfil
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PrimaryButton(
                text = if (trialLimitReached) "Adicionar perfil (limite do teste)" else "Adicionar perfil do filho",
                icon = Icons.Rounded.PersonAdd,
                onClick = { requestAddChild() },
                containerColor = if (trialLimitReached) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("home_add_profile_button")
            )
            if (trialLimitReached) {
                Text(
                    text = "Teste grátis de 5 dias: 1 perfil fixo incluído, sem possibilidade de trocar.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        // Pending Unpaired Profile Banner (enforces pairing before adding another child)
        if (unpairedChild != null) {
            PremiumCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pending_pairing_banner"),
                cornerRadius = 20.dp,
                containerColor = WarningAmber.copy(alpha = 0.12f),
                borderColor = WarningAmber.copy(alpha = 0.65f),
                borderWidth = 1.25.dp,
                elevation = 0.dp,
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(WarningAmber.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LinkOff,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Por emparelhar: ${unpairedChild.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isTrialRestricted) {
                                    "Emparelhe este telemóvel. No teste de 5 dias não é possível trocar o perfil."
                                } else {
                                    "Emparelhe este telemóvel antes de adicionar outro perfil."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!isCoGuardian && !isTrialRestricted && onDeleteChild != null) {
                            IconButton(
                                onClick = { onDeleteChild(unpairedChild) },
                                modifier = Modifier.testTag("dashboard_delete_child_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Eliminar perfil de ${unpairedChild.name}",
                                    tint = AlertRed
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { onOpenPairing(unpairedChild) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, WarningAmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dashboard_pair_now_button")
                    ) {
                        Icon(
                            Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Emparelhar ${unpairedChild.name} agora",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Paired Profiles Section (click any paired device to open its dedicated notifications space)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Perfis emparelhados",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                StatusBadge(
                    text = "${pairedChildren.size}",
                    color = if (pairedChildren.isEmpty()) WarningAmber else SafeEmerald,
                    leadingDot = false
                )
            }

            if (pairedChildren.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Devices,
                    title = if (children.isEmpty()) {
                        "Nenhum perfil emparelhado"
                    } else {
                        "Aguardando emparelhamento"
                    },
                    description = if (children.isEmpty()) {
                        "Toque em \"Adicionar perfil do filho\" acima para criar um perfil e gerar o código ou QR Code."
                    } else {
                        "Assim que concluir o emparelhamento do telemóvel pendente, ele aparecerá aqui para ver as notificações."
                    }
                )
            } else {
                pairedChildren.forEach { child ->
                    val notifCount = remember(notifications, child.id) {
                        notifications.count { it.childId == child.id }
                    }
                    val rawFraction = if (child.dailyLimitMinutes > 0) {
                        (child.dailyScreenTimeMinutes.toFloat() / child.dailyLimitMinutes.toFloat())
                            .coerceIn(0f, 1f)
                    } else 0f
                    val usageFraction by animateFloatAsState(
                        targetValue = rawFraction,
                        animationSpec = tween(400),
                        label = "paired_usage_${child.id}"
                    )

                    PremiumCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paired_child_card_${child.id}"),
                        cornerRadius = 22.dp,
                        borderColor = if (activeChild?.id == child.id) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                        },
                        borderWidth = if (activeChild?.id == child.id) 1.5.dp else 1.dp,
                        elevation = 2.dp,
                        onClick = {
                            onSelectChild(child.id)
                            onOpenChildNotifications(child)
                        },
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = child.name.take(2).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(13.dp)
                                        .align(Alignment.BottomEnd)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surface)
                                        .padding(2.dp)
                                        .clip(CircleShape)
                                        .background(if (child.online) SafeEmerald else AlertRed)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = child.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    StatusBadge(
                                        text = if (child.online) "Online" else "Offline",
                                        color = if (child.online) SafeEmerald else AlertRed
                                    )
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "${child.deviceModel} • Sinc. ${DeviceInfoHelper.formatRelativeTime(child.lastSyncMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            BatteryBadge(percent = child.batteryPercent, charging = child.charging)
                        }

                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { usageFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50.dp)),
                            color = when {
                                usageFraction >= 0.9f -> AlertRed
                                usageFraction >= 0.7f -> WarningAmber
                                else -> ElectricBlue
                            },
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round
                        )
                        Spacer(Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Notifications,
                                    contentDescription = null,
                                    tint = ElectricBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (notifCount == 1) "Ver 1 notificação" else "Ver notificações ($notifCount)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = ElectricBlue,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = ElectricBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (!isTrialRestricted) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onOpenPairing(child) },
                                        modifier = Modifier.testTag("open_pairing_button_${child.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QrCode2,
                                            contentDescription = "QR Code de ${child.name}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    if (!isCoGuardian && onDeleteChild != null) {
                                        IconButton(
                                            onClick = { onDeleteChild(child) },
                                            modifier = Modifier.testTag("delete_paired_child_button_${child.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Eliminar conta de ${child.name}",
                                                tint = AlertRed,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (activeChild != null) {

            // Visual Security Indicators Grid (2 x 2)
            Text(
                text = "Indicadores de segurança",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    title = "Tempo hoje",
                    value = DeviceInfoHelper.formatDuration(activeChild.dailyScreenTimeMinutes),
                    subtitle = "Limite ${DeviceInfoHelper.formatDuration(activeChild.dailyLimitMinutes)}",
                    icon = Icons.Rounded.Schedule,
                    accentColor = ElectricBlue,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Notificações",
                    value = "${childNotifications.size}",
                    subtitle = "Com privacidade protegida",
                    icon = Icons.Rounded.NotificationsActive,
                    accentColor = SafeEmerald,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenNotifications)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    title = "Alertas activos",
                    value = "${unreadAlerts.size}",
                    subtitle = if (unreadAlerts.isEmpty()) "Tudo tranquilo" else "Toque para rever",
                    icon = Icons.Rounded.Warning,
                    accentColor = if (unreadAlerts.isEmpty()) SafeEmerald else AlertRed,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenAlerts)
                )
                MetricCard(
                    title = "Localização",
                    value = activeChild.lastLocationLabel?.take(12) ?: "Sem GPS",
                    subtitle = if (activeChild.lastLocationTimeMs != null) {
                        DeviceInfoHelper.formatRelativeTime(activeChild.lastLocationTimeMs)
                    } else "Aguardando permissão",
                    icon = Icons.Rounded.LocationOn,
                    accentColor = ElectricBlue,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onOpenLocation)
                )
            }

            // Quick Safe Zone Card
            PremiumCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 20.dp,
                elevation = 1.dp,
                onClick = onOpenLocation,
                contentPadding = PaddingValues(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncDrawableImage(
                        resId = R.drawable.img_safe_zone_map,
                        contentDescription = "Mapa ilustrativo de zonas seguras",
                        maxDimensionPx = 480,
                        modifier = Modifier
                            .size(width = 96.dp, height = 74.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Zonas Seguras e GPS",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = activeChild.lastLocationLabel
                                ?: "Configure Casa e Escola para receber alertas de entrada e saída.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Quick AI Assistant Shortcut
            PremiumCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_ai_reports_card"),
                cornerRadius = 20.dp,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                elevation = 0.dp,
                onClick = onOpenAiReports,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Relatórios e Sugestões",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Analise hábitos e sugira limites saudáveis com consentimento.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Button(
                        onClick = onOpenAiReports,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text("Abrir")
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }

    if (showAddDialog) {
        AddChildDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, age, model, limit, study, bedtime ->
                onAddChild(name, age, model, limit, study, bedtime)
                showAddDialog = false
            }
        )
    }
}
