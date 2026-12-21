package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AlertEvent
import com.example.data.model.AlertSeverity
import com.example.data.model.ChildProfile
import com.example.data.model.SharedNotification
import com.example.ui.components.AsyncDrawableImage
import com.example.ui.components.CleanSettingsRow
import com.example.ui.components.CrispBatteryIndicator
import com.example.ui.components.EmptyState
import com.example.ui.components.FamilyMemberAvatar
import com.example.ui.components.OutlinedSosButton
import com.example.ui.components.PremiumCard
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SafeGreen
import com.example.ui.theme.SoftMint
import com.example.ui.theme.SosRed
import com.example.ui.theme.SosRedSoft
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WarningAmberLight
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
    onAddChild: (String, Int?, String, Int, String, String, String) -> Unit,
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
    unreadNotificationCount: Int = notifications.size,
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
    val isDark = MaterialTheme.colorScheme.background.red < 0.3f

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
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Greeting Header matching Official Reference 1 (Home)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "A sua família, mais perto.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onSyncNow,
                modifier = Modifier.testTag("parent_sync_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = "Sincronizar agora",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Status Banner — Soft Mint (#E7F3EF) when protected, Amber if pending, Soft Red if SOS/Critical
        val statusBg = when {
            criticalAlerts.isNotEmpty() -> if (isDark) SosRed.copy(alpha = 0.2f) else SosRedSoft
            unpairedChild != null -> if (isDark) WarningAmber.copy(alpha = 0.18f) else WarningAmberLight
            else -> if (isDark) MaterialTheme.colorScheme.primaryContainer else SoftMint
        }
        val statusDotColor = when {
            criticalAlerts.isNotEmpty() -> SosRed
            unpairedChild != null -> WarningAmber
            else -> SafeGreen
        }
        val statusTitle = when {
            criticalAlerts.isNotEmpty() -> criticalAlerts.first().title
            unreadAlerts.isNotEmpty() -> "${unreadAlerts.size} alerta(s) por rever"
            unpairedChild != null -> "Emparelhamento pendente"
            else -> "Família protegida"
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button) {
                    if (unreadAlerts.isNotEmpty()) onOpenAlerts()
                    else if (unpairedChild != null) onOpenPairing(unpairedChild)
                    else onOpenLocation()
                }
                .then(
                    if (criticalAlerts.isNotEmpty()) Modifier.testTag("critical_alert_banner") else Modifier
                ),
            shape = RoundedCornerShape(12.dp),
            color = statusBg
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (criticalAlerts.isNotEmpty()) Icons.Rounded.Warning else Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = if (criticalAlerts.isNotEmpty()) SosRed else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = statusTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (criticalAlerts.isNotEmpty()) SosRed else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
            }
        }

        // Compact Real Map Preview Card matching Reference 1 (Home)
        val mapFocusChild = activeChild ?: pairedChildren.firstOrNull()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.Button, onClick = onOpenLocation)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            AsyncDrawableImage(
                resId = R.drawable.img_safe_zone_map,
                contentDescription = "Pré-visualização do mapa familiar",
                contentScale = ContentScale.Crop,
                maxDimensionPx = 720,
                modifier = Modifier.fillMaxSize()
            )
            // Soft centered Family Guard teardrop pin for the active real member
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                // Soft mint accuracy ring
                Canvas(modifier = Modifier.size(84.dp)) {
                    drawCircle(
                        color = BrandTeal.copy(alpha = 0.16f),
                        radius = size.minDimension / 2f
                    )
                    drawCircle(
                        color = BrandTeal.copy(alpha = 0.28f),
                        radius = size.minDimension * 0.34f
                    )
                }
                if (mapFocusChild != null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(BrandTeal)
                                .padding(3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            FamilyMemberAvatar(
                                name = mapFocusChild.name,
                                size = 38.dp
                            )
                        }
                        Canvas(modifier = Modifier.size(width = 16.dp, height = 8.dp)) {
                            val pinTip = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width, 0f)
                                lineTo(size.width / 2f, size.height)
                                close()
                            }
                            drawPath(pinTip, color = BrandTeal)
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(BrandTeal),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = PureWhite,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Real status label pill at bottom-left (never fake location names)
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    text = when {
                        mapFocusChild?.lastLocationLabel?.isNotBlank() == true -> mapFocusChild.lastLocationLabel
                        mapFocusChild?.lastLatitude != null -> "%.4f, %.4f".format(
                            mapFocusChild.lastLatitude,
                            mapFocusChild.lastLongitude ?: 0.0
                        )
                        else -> "Toque para abrir o mapa"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        // Pending Unpaired Profile Notice (keeps pairing enforcement & trial lock)
        if (unpairedChild != null) {
            PremiumCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pending_pairing_banner"),
                cornerRadius = 12.dp,
                containerColor = if (isDark) WarningAmber.copy(alpha = 0.14f) else WarningAmberLight,
                borderColor = WarningAmber.copy(alpha = 0.5f),
                contentPadding = PaddingValues(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LinkOff,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Por emparelhar: ${unpairedChild.name}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isTrialRestricted) {
                                    "No teste de 5 dias, emparelhe este perfil único."
                                } else {
                                    "Conclua o emparelhamento antes de adicionar outro perfil."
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
                                    tint = SosRed
                                )
                            }
                        }
                    }
                    OutlinedButton(
                        onClick = { onOpenPairing(unpairedChild) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, WarningAmber),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dashboard_pair_now_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCode2,
                            contentDescription = null,
                            tint = WarningAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Emparelhar ${unpairedChild.name}",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Section: "A sua família" matching Reference 1 (Home)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "A sua família",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = { requestAddChild() },
                    modifier = Modifier.testTag("home_add_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PersonAdd,
                        contentDescription = null,
                        tint = if (trialLimitReached) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (trialLimitReached) "Limite (1)" else "Adicionar",
                        color = if (trialLimitReached) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (trialLimitReached) {
                Text(
                    text = "Teste gratuito de 5 dias: 1 perfil fixo incluído.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            if (pairedChildren.isEmpty()) {
                EmptyState(
                    icon = Icons.Rounded.Devices,
                    title = if (children.isEmpty()) "Nenhum perfil adicionado" else "Aguardando emparelhamento",
                    description = if (children.isEmpty()) {
                        "Toque em \"Adicionar\" para criar o primeiro perfil e gerar o código ou QR Code."
                    } else {
                        "Conclua a vinculação do telemóvel pendente para ver as notificações aqui."
                    }
                )
            } else {
                pairedChildren.forEachIndexed { idx, child ->
                    val notifCount = remember(notifications, child.id) {
                        notifications.count { it.childId == child.id }
                    }
                    val statusSubtitle = buildString {
                        append(child.lastLocationLabel?.takeIf { it.isNotBlank() } ?: if (child.online) "Ligado" else "Offline")
                        append(" · ")
                        append(DeviceInfoHelper.formatRelativeTime(child.lastSyncMs))
                        if (notifCount > 0) {
                            append(" · $notifCount notif.")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) {
                                onSelectChild(child.id)
                                onOpenChildNotifications(child)
                            }
                            .padding(vertical = 12.dp, horizontal = 2.dp)
                            .testTag("paired_child_card_${child.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FamilyMemberAvatar(
                            name = child.name,
                            size = 48.dp,
                            showStatusDot = true,
                            isOnline = child.online
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = child.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = statusSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(26.dp)
                                .background(MaterialTheme.colorScheme.outline)
                        )
                        Spacer(Modifier.width(12.dp))
                        CrispBatteryIndicator(percent = child.batteryPercent, charging = child.charging)
                        if (!isTrialRestricted) {
                            IconButton(
                                onClick = { onOpenPairing(child) },
                                modifier = Modifier.testTag("open_pairing_button_${child.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QrCode2,
                                    contentDescription = "QR Code de ${child.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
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
                                        tint = SosRed,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        } else {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (idx < pairedChildren.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                    }
                }
            }
        }

        // Prominent Outlined SOS Action matching Reference 1 (Home)
        OutlinedSosButton(
            text = if (unreadAlerts.isNotEmpty()) "SOS • ${unreadAlerts.size} alerta(s)" else "SOS",
            onClick = onOpenAlerts
        )

        // Quiet flat quick links (no bloated gradient/card grid)
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        Column {
            CleanSettingsRow(
                icon = Icons.Rounded.Notifications,
                title = "Notificações",
                subtitle = "Ver mensagens partilhadas (apenas no Modo Pai)",
                statusText = if (unreadNotificationCount > 0) "$unreadNotificationCount" else null,
                statusColor = MaterialTheme.colorScheme.primary,
                onClick = onOpenNotifications
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
            CleanSettingsRow(
                icon = Icons.Rounded.AutoAwesome,
                title = "Relatórios e sugestões",
                subtitle = "Análise de hábitos e tempo de ecrã com consentimento",
                onClick = onOpenAiReports,
                modifier = Modifier.testTag("open_ai_reports_card")
            )
        }

        Spacer(Modifier.height(8.dp))
    }

    if (showAddDialog) {
        AddChildDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, age, model, limit, study, bedtime, childPassword ->
                onAddChild(name, age, model, limit, study, bedtime, childPassword)
                showAddDialog = false
            }
        )
    }
}
