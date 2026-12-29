package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import com.example.ui.components.LegalDocDialog
import com.example.ui.components.LegalDocType
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AuditLog
import com.example.data.model.BillingOrder
import com.example.data.model.BillingPaymentMethod
import com.example.data.model.BillingSubscription
import com.example.data.model.ChildProfile
import com.example.data.model.GuardianInvite
import com.example.data.model.GuardianMember
import com.example.data.model.UserProfile
import com.example.security.ChildLockHelper
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.WarningAmber
import com.example.util.DeviceInfoHelper
import com.example.util.QrCodeHelper

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyAndSettingsScreen(
    isSettingsTab: Boolean,
    children: List<ChildProfile>,
    guardians: List<GuardianMember>,
    guardianInvites: List<GuardianInvite>,
    activeGuardianInvite: GuardianInvite?,
    isCoGuardian: Boolean,
    sharedFamilyLabel: String?,
    isBusy: Boolean,
    auditLogs: List<AuditLog>,
    darkThemeEnabled: Boolean,
    biometricLockEnabled: Boolean,
    userProfile: UserProfile? = null,
    billingSubscription: BillingSubscription? = null,
    billingOrders: List<BillingOrder> = emptyList(),
    isBillingServerLive: Boolean = false,
    isEligibleForBilling: Boolean = false,
    pendingBillingIdempotencyKey: String? = null,
    pendingBillingOrderId: String? = null,
    onCheckBillingServerStatus: (() -> Unit)? = null,
    onStartBillingCheckout: ((BillingPaymentMethod, String, String) -> Unit)? = null,
    onRefreshBillingStatus: (() -> Unit)? = null,
    onClearPendingBillingAttempt: (() -> Unit)? = null,
    onAddChild: (String, Int?, String, Int, String, String, String) -> Unit,
    isTrialRestricted: Boolean = false,
    onTrialLimitReached: () -> Unit = {},
    onBlockedByUnpaired: (ChildProfile) -> Unit = {},
    onDeleteChild: (ChildProfile) -> Unit,
    onOpenPairing: (ChildProfile) -> Unit,
    onSetChildPassword: (ChildProfile, String, () -> Unit) -> Unit,
    onRevokeDevice: (ChildProfile) -> Unit,
    onGenerateGuardianInvite: (String, String?) -> Unit,
    onClearActiveGuardianInvite: () -> Unit,
    onRevokeGuardianInvite: (String) -> Unit,
    onJoinFamilyWithCode: (String, () -> Unit) -> Unit,
    onLeaveSharedFamily: () -> Unit,
    onRemoveGuardian: (GuardianMember) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onSwitchToChildMode: () -> Unit,
    onDeleteAllData: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddChild by remember { mutableStateOf(false) }
    var passwordTargetChild by remember { mutableStateOf<ChildProfile?>(null) }
    var showInviteGuardian by remember { mutableStateOf(false) }
    var showJoinFamily by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val pendingInvites = remember(guardianInvites) {
        val now = System.currentTimeMillis()
        guardianInvites.filter { !it.used && it.expiresAtMs > now }
    }
    val unpairedChild = remember(children) {
        children.firstOrNull { it.linkedDeviceUid.isNullOrBlank() }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = if (isSettingsTab) "Definições e Segurança" else "Gestão Familiar",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (!isSettingsTab) {
            if (isCoGuardian) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = ElectricBlue.copy(alpha = 0.1f)
                        ),
                        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = sharedFamilyLabel ?: "Família partilhada",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                StatusPill(text = "Co-encarregado", color = SafeEmerald)
                            }
                            Text(
                                text = "A sua conta Google está ligada em tempo real a esta família. Pode acompanhar alertas, localização, limites e relatórios.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { showLeaveConfirm = true },
                                modifier = Modifier.testTag("leave_shared_family_button"),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertRed),
                                border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.45f))
                            ) {
                                Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sair da família partilhada")
                            }
                        }
                    }
                }
            }

            // Children Profiles
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Filhos (${children.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedButton(
                            onClick = {
                                when {
                                    isTrialRestricted && children.isNotEmpty() -> onTrialLimitReached()
                                    unpairedChild != null -> onBlockedByUnpaired(unpairedChild)
                                    else -> showAddChild = true
                                }
                            },
                            modifier = Modifier.testTag("family_add_child_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Adicionar")
                        }
                    }
                    if (isTrialRestricted) {
                        Text(
                            text = "Teste grátis de 5 dias: apenas 1 perfil fixo, sem possibilidade de trocar ou eliminar.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarningAmber
                        )
                    }
                }
            }
            items(children, key = { it.id }) { child ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(child.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${child.deviceModel} • ${if (child.dailyLimitMinutes > 0) "Limite ${DeviceInfoHelper.formatDuration(child.dailyLimitMinutes)}" else "Sem limite diário"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = if (!child.parentUnlockHash.isNullOrBlank()) {
                                        "Senha do painel: definida"
                                    } else {
                                        "Senha do painel: por definir"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!child.parentUnlockHash.isNullOrBlank()) SafeEmerald else WarningAmber,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            StatusPill(
                                text = if (!child.linkedDeviceUid.isNullOrBlank()) "Vinculado" else "Pendente",
                                color = if (!child.linkedDeviceUid.isNullOrBlank()) SafeEmerald else ElectricBlue
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!isTrialRestricted || child.linkedDeviceUid.isNullOrBlank()) {
                                OutlinedButton(onClick = { onOpenPairing(child) }) {
                                    Icon(Icons.Rounded.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Código / QR")
                                }
                            }
                            OutlinedButton(
                                onClick = { passwordTargetChild = child },
                                modifier = Modifier.testTag("set_child_password_button_${child.id}")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (!child.parentUnlockHash.isNullOrBlank()) "Alterar senha" else "Definir senha")
                            }
                            if (!isCoGuardian && !isTrialRestricted && !child.linkedDeviceUid.isNullOrBlank()) {
                                OutlinedButton(onClick = { onRevokeDevice(child) }) {
                                    Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Desvincular")
                                }
                            }
                            if (!isCoGuardian && !isTrialRestricted) {
                                IconButton(
                                    onClick = { onDeleteChild(child) },
                                    modifier = Modifier.testTag("delete_child_button_${child.id}")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar conta de ${child.name}", tint = AlertRed)
                                }
                            }
                        }
                    }
                }
            }

            // Authorized Guardians (Multi-Guardian Shared Access)
            item {
                Spacer(Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Encarregados (${guardians.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Convide outros encarregados (mãe, pai, avós, tutores) sem limite fixo. Cada um inicia sessão com a sua própria conta Google.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!isCoGuardian) {
                            Button(
                                onClick = {
                                    onClearActiveGuardianInvite()
                                    showInviteGuardian = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("invite_guardian_button")
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Convidar", maxLines = 1)
                            }
                        }
                        if (!isCoGuardian) {
                            OutlinedButton(
                                onClick = { showJoinFamily = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("join_family_button")
                            ) {
                                Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Entrar", maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Active pending invites (Owner only)
            if (!isCoGuardian && pendingInvites.isNotEmpty()) {
                item {
                    Text(
                        "Convites pendentes (${pendingInvites.size})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(pendingInvites, key = { it.id }) { invite ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Key, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = invite.id,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${invite.roleLabel} • Expira ${DeviceInfoHelper.formatDateTime(invite.expiresAtMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onRevokeGuardianInvite(invite.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Cancelar convite", tint = AlertRed)
                            }
                        }
                    }
                }
            }

            items(guardians, key = { it.id }) { g ->
                val isActiveMember = g.status == "ACTIVE"
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.SupervisorAccount,
                            contentDescription = null,
                            tint = if (isActiveMember) SafeEmerald else ElectricBlue
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(g.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                StatusPill(
                                    text = if (isActiveMember) "Activo" else "Contacto",
                                    color = if (isActiveMember) SafeEmerald else ElectricBlue
                                )
                            }
                            Text(
                                "${g.email} • ${g.roleLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!isCoGuardian) {
                            IconButton(onClick = { onRemoveGuardian(g) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover encarregado e revogar acesso", tint = AlertRed)
                            }
                        }
                    }
                }
            }
        } else {
            // Settings switches
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.DarkMode, contentDescription = null, tint = ElectricBlue)
                                Column {
                                    Text("Modo escuro", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("Alternar entre tema claro e azul-escuro", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = darkThemeEnabled,
                                onCheckedChange = onToggleDarkTheme,
                                modifier = Modifier.testTag("settings_dark_theme_switch")
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = SafeEmerald)
                                Column {
                                    Text("Bloqueio biométrico", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text("Proteger o painel parental ao abrir", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(
                                checked = biometricLockEnabled,
                                onCheckedChange = onToggleBiometric,
                                modifier = Modifier.testTag("settings_biometric_switch")
                            )
                        }
                    }
                }
            }

            item {
                BillingRenewalSection(
                    userProfile = userProfile,
                    subscription = billingSubscription,
                    orders = billingOrders,
                    isCoGuardian = isCoGuardian,
                    isServerLive = isBillingServerLive,
                    isEligibleForCheckout = isEligibleForBilling,
                    isBusy = isBusy,
                    pendingIdempotencyKey = pendingBillingIdempotencyKey,
                    pendingOrderId = pendingBillingOrderId,
                    onCheckServerStatus = onCheckBillingServerStatus,
                    onStartCheckout = onStartBillingCheckout,
                    onRefreshWorkerStatus = onRefreshBillingStatus,
                    onClearPendingAttempt = onClearPendingBillingAttempt
                )
            }

            item {
                OutlinedButton(
                    onClick = onSwitchToChildMode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("switch_to_child_mode_button")
                ) {
                    Icon(Icons.Rounded.ChildCare, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Mudar este dispositivo para Modo Filho")
                }
            }

            item {
                Text(
                    text = "Registo transparente de acessos (${auditLogs.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(auditLogs.take(15), key = { it.id }) { log ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Security, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.details, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(
                                "${log.actorName} • ${DeviceInfoHelper.formatDateTime(log.timestampMs)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                var activeLegalDoc by remember { mutableStateOf<LegalDocType?>(null) }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Privacidade e termos",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        OutlinedButton(
                            onClick = { activeLegalDoc = LegalDocType.PRIVACY },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_privacy_button")
                        ) {
                            Icon(Icons.Rounded.PrivacyTip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Política de Privacidade")
                        }
                        OutlinedButton(
                            onClick = { activeLegalDoc = LegalDocType.TERMS },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("settings_terms_button")
                        ) {
                            Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Termos de Utilização")
                        }
                    }
                }

                activeLegalDoc?.let { doc ->
                    LegalDocDialog(
                        docType = doc,
                        onDismiss = { activeLegalDoc = null }
                    )
                }
            }

            item {
                Button(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Terminar sessão")
                }
            }

            if (isCoGuardian) {
                item {
                    OutlinedButton(
                        onClick = { showLeaveConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("settings_leave_family_button"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertRed),
                        border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sair da família partilhada")
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("delete_family_data_button"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertRed),
                    border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Eliminar conta e dados")
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddChild) {
        AddChildDialog(
            onDismiss = { showAddChild = false },
            onSave = { name, age, model, limit, study, bedtime, childPassword ->
                onAddChild(name, age, model, limit, study, bedtime, childPassword)
                showAddChild = false
            }
        )
    }

    if (showInviteGuardian) {
        InviteGuardianDialog(
            activeInvite = activeGuardianInvite,
            isBusy = isBusy,
            onDismiss = {
                showInviteGuardian = false
                onClearActiveGuardianInvite()
            },
            onGenerate = { role, email ->
                onGenerateGuardianInvite(role, email)
            }
        )
    }

    if (showJoinFamily) {
        JoinFamilyDialog(
            isBusy = isBusy,
            onDismiss = { showJoinFamily = false },
            onJoin = { code ->
                onJoinFamilyWithCode(code) {
                    showJoinFamily = false
                }
            }
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Sair da família partilhada?") },
            text = { Text("Perderá imediatamente o acesso aos dados desta família. Os perfis dos filhos e o histórico continuarão seguros na conta principal.") },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveConfirm = false
                        onLeaveSharedFamily()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) { Text("Sair") }
            },
            dismissButton = { TextButton(onClick = { showLeaveConfirm = false }) { Text("Cancelar") } }
        )
    }

    passwordTargetChild?.let { target ->
        SetChildPasswordDialog(
            childName = target.name,
            hasExistingPassword = !target.parentUnlockHash.isNullOrBlank(),
            isBusy = isBusy,
            onDismiss = { passwordTargetChild = null },
            onSave = { newPassword ->
                onSetChildPassword(target, newPassword) {
                    passwordTargetChild = null
                }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Eliminar conta e dados?") },
            text = {
                Text(
                    "Esta acção elimina permanentemente a sua conta e os dados pessoais associados (perfis, alertas, histórico de localização, zonas seguras e relatórios).\n\nNota de segurança: o registo cifrado do teste gratuito de 5 dias deste dispositivo e eventuais comprovativos de pagamento permanecem preservados para evitar abuso e cumprir auditoria."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRed)
                ) { Text("Eliminar conta") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun InviteGuardianDialog(
    activeInvite: GuardianInvite?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onGenerate: (String, String?) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var role by remember { mutableStateOf("Mãe / Pai") }
    var optionalEmail by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Convidar encarregado") },
        text = {
            if (activeInvite == null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Gere um código único (válido por 24 h). O outro encarregado só precisa de iniciar sessão com a própria conta Google e introduzir o código.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = role,
                        onValueChange = { role = it },
                        label = { Text("Parentesco / função") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = optionalEmail,
                        onValueChange = { optionalEmail = it },
                        label = { Text("E-mail (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                val qrBitmap = remember(activeInvite.id) {
                    QrCodeHelper.generatePairingQr("FAMILYGUARD_INVITE:${activeInvite.id}", 420)
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = activeInvite.id,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 28.sp,
                        letterSpacing = 4.sp,
                        color = ElectricBlue
                    )
                    qrBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp,
                            contentDescription = "Código QR de convite para encarregado",
                            modifier = Modifier.size(168.dp)
                        )
                    }
                    Text(
                        "Função: ${activeInvite.roleLabel} • Utilização única (24 h)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(activeInvite.id)) }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copiar")
                        }
                        Button(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Convite Family Guard (${activeInvite.familyLabel}): abra a aplicação, vá a Família → Entrar e introduza o código ${activeInvite.id} (válido por 24 horas)."
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Partilhar convite"))
                            }
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Partilhar")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (activeInvite == null) {
                Button(
                    onClick = { onGenerate(role, optionalEmail.takeIf { it.isNotBlank() }) },
                    enabled = !isBusy && role.isNotBlank()
                ) { Text(if (isBusy) "A gerar..." else "Gerar código") }
            } else {
                Button(onClick = onDismiss) { Text("Concluir") }
            }
        },
        dismissButton = {
            if (activeInvite == null) {
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        }
    )
}

@Composable
private fun JoinFamilyDialog(
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit
) {
    var code by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Entrar numa família") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Introduza o código de 6 caracteres gerado pelo proprietário da família para aceder em tempo real.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().filter(Char::isLetterOrDigit).take(6) },
                    label = { Text("Código de convite (6 caracteres)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("join_family_code_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onJoin(code) },
                enabled = !isBusy && code.length == 6,
                modifier = Modifier.testTag("confirm_join_family_button")
            ) { Text(if (isBusy) "A ligar..." else "Aderir") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun SetChildPasswordDialog(
    childName: String,
    hasExistingPassword: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val validLength = ChildLockHelper.isValidPassword(password)
    val matches = password.trim() == confirmPassword.trim()
    val errorHint = when {
        password.isNotEmpty() && !validLength -> "A senha deve ter entre 4 e 24 caracteres."
        confirmPassword.isNotEmpty() && !matches -> "As senhas não coincidem."
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = ElectricBlue) },
        title = {
            Text(
                if (hasExistingPassword) "Alterar senha de $childName"
                else "Definir senha de $childName"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Depois de sincronizado, o telemóvel do filho mostrará apenas o ecrã bloqueado e exigirá esta senha para aceder ao painel.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.take(24) },
                    label = { Text("Nova senha (4 a 24 caracteres)") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Ocultar senha" else "Mostrar senha"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("parent_child_password_input")
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it.take(24) },
                    label = { Text("Confirmar senha") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("parent_child_password_confirm_input")
                )
                if (errorHint != null) {
                    Text(
                        text = errorHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = AlertRed
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(password) },
                enabled = !isBusy && validLength && matches,
                modifier = Modifier.testTag("save_child_password_button")
            ) {
                Text(if (isBusy) "A guardar..." else "Guardar senha")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

