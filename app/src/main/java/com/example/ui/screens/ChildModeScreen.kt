package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SupervisorAccount
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.local.LocalPrefsState
import com.example.data.model.AuditLog
import com.example.data.model.ChildProfile
import com.example.security.ChildLockHelper
import com.example.ui.components.EmergencyButton
import com.example.ui.components.FamilyGuardLogoMark
import com.example.ui.components.HeroBrandHeader
import com.example.ui.components.PremiumCard
import com.example.ui.components.PrimaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AlertRed
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.WarningAmber
import com.example.util.CallLogHelper
import com.example.util.DeviceInfoHelper
import com.example.util.LocationHelper
import com.example.util.UsageStatsHelper
import com.example.worker.SyncWorker

@Composable
fun ChildModeScreen(
    prefs: LocalPrefsState,
    activeChild: ChildProfile?,
    unlockPasswordHash: String?,
    auditLogs: List<AuditLog>,
    isBusy: Boolean,
    onClaimPairingCode: (String) -> Unit,
    onTriggerSos: () -> Unit,
    onSyncCallLogs: () -> Unit,
    onSyncTelemetry: () -> Unit,
    onToggleAutoLocationSync: (Boolean) -> Unit,
    onSwitchToParentMode: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPaired = !prefs.pairedParentUid.isNullOrBlank()
    var isUnlocked by remember { mutableStateOf(false) }
    var showClaimDialog by remember { mutableStateOf(false) }

    // Automatically re-lock whenever the app leaves the foreground
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, isPaired) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && isPaired) {
                isUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (isPaired && !isUnlocked) {
        BackHandler(enabled = true) { /* intentionally consumed */ }
        ChildLockedPasswordScreen(
            childName = prefs.pairedChildName,
            hasConfiguredPassword = !unlockPasswordHash.isNullOrBlank(),
            onVerifyPassword = { input ->
                val ok = ChildLockHelper.verifyPassword(input, unlockPasswordHash)
                if (ok) isUnlocked = true
                ok
            },
            modifier = modifier.fillMaxSize()
        )
        return
    }

    if (isPaired && isUnlocked) {
        BackHandler(enabled = true) { isUnlocked = false }
    }

    if (!isPaired) {
        ChildUnpairedSetupScreen(
            onOpenPairing = { showClaimDialog = true },
            onSwitchToParentMode = onSwitchToParentMode,
            onSignOut = onSignOut,
            modifier = modifier
        )
    } else {
        ChildUnlockedPanelScreen(
            prefs = prefs,
            activeChild = activeChild,
            unlockPasswordHash = unlockPasswordHash,
            auditLogs = auditLogs,
            isBusy = isBusy,
            onLockNow = { isUnlocked = false },
            onOpenPairing = { showClaimDialog = true },
            onTriggerSos = onTriggerSos,
            onSyncCallLogs = onSyncCallLogs,
            onSyncTelemetry = onSyncTelemetry,
            onToggleAutoLocationSync = onToggleAutoLocationSync,
            onSwitchToParentMode = onSwitchToParentMode,
            onSignOut = onSignOut,
            modifier = modifier
        )
    }

    if (showClaimDialog) {
        ChildClaimPairingDialog(
            isBusy = isBusy,
            onClaim = { code ->
                onClaimPairingCode(code)
                showClaimDialog = false
                isUnlocked = false
            },
            onDismiss = { showClaimDialog = false }
        )
    }
}

@Composable
private fun ChildLockedPasswordScreen(
    childName: String?,
    hasConfiguredPassword: Boolean,
    onVerifyPassword: (String) -> Boolean,
    modifier: Modifier = Modifier
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val tryUnlock = {
        if (hasConfiguredPassword) {
            if (onVerifyPassword(password)) {
                password = ""
                errorText = null
            } else {
                errorText = "Senha incorrecta. Tente novamente."
                password = ""
            }
        }
    }

    Box(
        modifier = modifier
            .background(DeepNavy)
            .padding(horizontal = 24.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(ElectricBlue),
                contentAlignment = Alignment.Center
            ) {
                FamilyGuardLogoMark(
                    size = 42.dp,
                    outlined = true,
                    shieldColor = PureWhite,
                    figureColor = PureWhite
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Dispositivo Protegido",
                    style = MaterialTheme.typography.headlineMedium,
                    color = PureWhite,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (hasConfiguredPassword) {
                        "Introduza a senha definida pelo encarregado para desbloquear."
                    } else {
                        "O encarregado ainda não definiu uma senha neste perfil.\nDefina-a no telemóvel do pai em Família → Senha."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center
                )
            }

            if (!childName.isNullOrBlank()) {
                Surface(
                    color = SafeEmerald.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(50.dp),
                    border = BorderStroke(1.dp, SafeEmerald.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = SafeEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Sincronizado • $childName",
                            style = MaterialTheme.typography.labelMedium,
                            color = PureWhite,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.08f)),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it.take(24)
                            if (errorText != null) errorText = null
                        },
                        enabled = hasConfiguredPassword,
                        label = { Text("Senha do encarregado") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { tryUnlock() }),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = ElectricBlueBright
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Ocultar senha" else "Mostrar senha",
                                    tint = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = PureWhite,
                            unfocusedTextColor = PureWhite,
                            disabledTextColor = Color.White.copy(alpha = 0.5f),
                            focusedBorderColor = ElectricBlueBright,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                            focusedLabelColor = ElectricBlueBright,
                            unfocusedLabelColor = Color.White.copy(alpha = 0.7f),
                            cursorColor = ElectricBlueBright
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("child_lock_password_input")
                    )

                    if (errorText != null) {
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFCA5A5),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (!hasConfiguredPassword) {
                        Surface(
                            color = WarningAmber.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Por segurança, o acesso permanece bloqueado até que o encarregado defina a senha.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFFDE68A),
                                modifier = Modifier.padding(10.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    PrimaryButton(
                        text = "Desbloquear",
                        icon = Icons.Rounded.LockOpen,
                        enabled = hasConfiguredPassword && password.isNotBlank(),
                        onClick = tryUnlock,
                        modifier = Modifier.testTag("child_lock_unlock_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun ChildUnpairedSetupScreen(
    onOpenPairing: () -> Unit,
    onSwitchToParentMode: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSwitchConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HeroBrandHeader(
            title = "Modo Filho",
            subtitle = "Vincule este telemóvel ao encarregado com total transparência."
        )

        PremiumCard(
            cornerRadius = 22.dp,
            contentPadding = PaddingValues(22.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatusBadge(text = "Aguardando vinculação", color = ElectricBlue)
                Text(
                    text = "Peça o código de 6 caracteres gerado no telemóvel do encarregado. Este modo mostra claramente tudo o que é partilhado.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                PrimaryButton(
                    text = "Introduzir código de vinculação",
                    icon = Icons.Rounded.Link,
                    onClick = onOpenPairing,
                    modifier = Modifier.testTag("child_open_pairing_dialog")
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { showSwitchConfirm = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("switch_to_parent_mode_button")
            ) {
                Icon(Icons.Rounded.SupervisorAccount, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Modo Pai")
            }
            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sair")
            }
        }
    }

    if (showSwitchConfirm) {
        AlertDialog(
            onDismissRequest = { showSwitchConfirm = false },
            title = { Text("Aceder ao Modo Pai?") },
            text = {
                Text("O Modo Pai e o acesso às notificações são exclusivos do encarregado. Deseja mudar para o Modo Pai neste dispositivo?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSwitchConfirm = false
                        onSwitchToParentMode()
                    },
                    modifier = Modifier.testTag("confirm_switch_parent_button")
                ) {
                    Text("Sim, sou encarregado")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSwitchConfirm = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun ChildUnlockedPanelScreen(
    prefs: LocalPrefsState,
    activeChild: ChildProfile?,
    unlockPasswordHash: String?,
    auditLogs: List<AuditLog>,
    isBusy: Boolean,
    onLockNow: () -> Unit,
    onOpenPairing: () -> Unit,
    onTriggerSos: () -> Unit,
    onSyncCallLogs: () -> Unit,
    onSyncTelemetry: () -> Unit,
    onToggleAutoLocationSync: (Boolean) -> Unit,
    onSwitchToParentMode: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasLocation by remember { mutableStateOf(LocationHelper.hasLocationPermission(context)) }
    var hasNotifAccess by remember { mutableStateOf(DeviceInfoHelper.isNotificationListenerEnabled(context)) }
    var hasUsageStats by remember { mutableStateOf(UsageStatsHelper.hasUsageStatsPermission(context)) }
    var hasCallLog by remember { mutableStateOf(CallLogHelper.hasCallLogPermission(context)) }
    var showParentAuthDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasLocation = LocationHelper.hasLocationPermission(context)
                hasNotifAccess = DeviceInfoHelper.isNotificationListenerEnabled(context)
                hasUsageStats = UsageStatsHelper.hasUsageStatsPermission(context)
                hasCallLog = CallLogHelper.hasCallLogPermission(context)
                if (!prefs.pairedParentUid.isNullOrBlank() && (hasCallLog || hasNotifAccess)) {
                    SyncWorker.enqueueImmediate(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        hasLocation = LocationHelper.hasLocationPermission(context)
        if (hasLocation) {
            onSyncTelemetry()
        }
    }

    val callLogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCallLog = granted
        if (granted) {
            onSyncCallLogs()
        }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HeroBrandHeader(
            title = prefs.pairedChildName?.let { "Olá, $it" } ?: "Modo Filho",
            subtitle = "Protecção transparente • veja sempre o que está partilhado."
        )

        // Prominent SOS Emergency Button
        EmergencyButton(
            onClick = onTriggerSos,
            enabled = !isBusy,
            isLoading = isBusy
        )

        PrimaryButton(
            text = "Bloquear painel agora",
            icon = Icons.Rounded.Lock,
            containerColor = DeepNavy,
            onClick = onLockNow,
            modifier = Modifier.testTag("child_lock_now_button")
        )

        // Pairing Status Card
        PremiumCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    StatusBadge(text = "Ligação activa", color = SafeEmerald)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = prefs.pairedChildName?.let { "Perfil: $it" } ?: "Dispositivo sincronizado",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onOpenPairing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("child_open_pairing_dialog")
                ) {
                    Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Código")
                }
            }
        }

        // Screen time & Schedules
        PremiumCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, tint = ElectricBlue)
                    Text(
                        "Informações partilhadas e horários",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = if ((activeChild?.dailyLimitMinutes ?: 180) > 0) {
                        "Tempo hoje: ${DeviceInfoHelper.formatDuration(activeChild?.dailyScreenTimeMinutes ?: 0)} de ${DeviceInfoHelper.formatDuration(activeChild?.dailyLimitMinutes ?: 180)}"
                    } else {
                        "Tempo hoje: ${DeviceInfoHelper.formatDuration(activeChild?.dailyScreenTimeMinutes ?: 0)} • Sem limite diário"
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Estudo: ${activeChild?.studySchedule ?: "15:00 - 18:00"}  •  Descanso: ${activeChild?.bedtimeSchedule ?: "21:30 - 07:00"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Transparent Permissions Management
        PremiumCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Permissões concedidas",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "As notificações não ficam acessíveis no Modo Filho — apenas no Modo Pai.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ChildPermissionRow(
                    icon = Icons.Rounded.LocationOn,
                    label = "Localização GPS",
                    isActive = hasLocation,
                    activeLabel = "Activa",
                    actionLabel = if (hasLocation) "Activa" else "Permitir",
                    onAction = {
                        locationLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Localização periódica",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            "Actualiza automaticamente a localização em segundo plano (a cada 15 min) quando o GPS está autorizado.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = prefs.autoLocationSyncEnabled,
                        onCheckedChange = onToggleAutoLocationSync,
                        modifier = Modifier.testTag("child_auto_location_switch")
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ChildPermissionRow(
                    icon = Icons.Rounded.Schedule,
                    label = "Estatísticas de tempo de ecrã",
                    isActive = hasUsageStats,
                    activeLabel = "Activa",
                    actionLabel = if (hasUsageStats) "Sincronizar" else "Permitir",
                    buttonTestTag = "child_usage_stats_permission_button",
                    onAction = {
                        if (hasUsageStats) onSyncTelemetry()
                        else UsageStatsHelper.openUsageStatsSettings(context)
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ChildPermissionRow(
                    icon = Icons.Rounded.Notifications,
                    label = "Partilha de notificações (só no Modo Pai)",
                    isActive = hasNotifAccess,
                    activeLabel = "A partilhar",
                    actionLabel = if (hasNotifAccess) "Gerir" else "Permitir",
                    onAction = { DeviceInfoHelper.openNotificationListenerSettings(context) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                ChildPermissionRow(
                    icon = Icons.Rounded.Phone,
                    label = "Registo de chamadas",
                    isActive = hasCallLog,
                    activeLabel = "Activa",
                    actionLabel = if (hasCallLog) "Sincronizar" else "Permitir",
                    buttonTestTag = "child_call_log_permission_button",
                    onAction = {
                        if (hasCallLog) onSyncCallLogs()
                        else callLogLauncher.launch(Manifest.permission.READ_CALL_LOG)
                    }
                )
            }
        }

        // Parental Access Audit Log
        PremiumCard(cornerRadius = 20.dp, contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = ElectricBlue)
                    Text(
                        "Histórico de acessos parentais",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (auditLogs.isEmpty()) {
                    Text(
                        text = "Sem alterações registadas ainda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    auditLogs.take(5).forEach { log ->
                        Text(
                            text = "• ${log.details} (${DeviceInfoHelper.formatRelativeTime(log.timestampMs)})",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { showParentAuthDialog = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("switch_to_parent_mode_button")
            ) {
                Icon(Icons.Rounded.SupervisorAccount, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Modo Pai")
            }
            PrimaryButton(
                text = "Sair",
                icon = Icons.AutoMirrored.Rounded.Logout,
                onClick = onSignOut,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(14.dp))
    }

    if (showParentAuthDialog) {
        ConfirmParentSwitchDialog(
            hasConfiguredPassword = !unlockPasswordHash.isNullOrBlank(),
            onVerifyPassword = { input -> ChildLockHelper.verifyPassword(input, unlockPasswordHash) },
            onConfirmed = {
                showParentAuthDialog = false
                onSwitchToParentMode()
            },
            onDismiss = { showParentAuthDialog = false }
        )
    }
}

@Composable
private fun ConfirmParentSwitchDialog(
    hasConfiguredPassword: Boolean,
    onVerifyPassword: (String) -> Boolean,
    onConfirmed: () -> Unit,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val tryConfirm = {
        if (!hasConfiguredPassword) {
            onConfirmed()
        } else if (onVerifyPassword(password)) {
            onConfirmed()
        } else {
            errorText = "Senha incorrecta. Tente novamente."
            password = ""
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirmar acesso ao Modo Pai") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (hasConfiguredPassword) {
                        "Para aceder ao Modo Pai e às notificações, confirme a senha definida pelo encarregado."
                    } else {
                        "O Modo Pai e as notificações são exclusivos do encarregado. Pretende continuar?"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (hasConfiguredPassword) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it.take(24)
                            if (errorText != null) errorText = null
                        },
                        label = { Text("Senha do encarregado") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { tryConfirm() }),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showPassword) "Ocultar senha" else "Mostrar senha"
                                )
                            }
                        },
                        isError = errorText != null,
                        supportingText = errorText?.let { msg -> { Text(msg) } },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_parent_password_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = tryConfirm,
                enabled = !hasConfiguredPassword || password.isNotBlank(),
                modifier = Modifier.testTag("confirm_switch_parent_button")
            ) {
                Text("Confirmar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun ChildPermissionRow(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    activeLabel: String,
    actionLabel: String,
    onAction: () -> Unit,
    buttonTestTag: String? = null
) {
    val accent = if (isActive) SafeEmerald else WarningAmber
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
            }
            Column {
                Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                StatusBadge(
                    text = if (isActive) activeLabel else "Inactiva",
                    color = accent
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
            onClick = onAction,
            shape = RoundedCornerShape(12.dp),
            modifier = if (buttonTestTag != null) Modifier.testTag(buttonTestTag) else Modifier
        ) {
            Text(actionLabel)
        }
    }
}
