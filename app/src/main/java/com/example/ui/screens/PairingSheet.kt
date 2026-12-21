package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ChildProfile
import com.example.data.model.PairingCode
import com.example.security.ChildLockHelper
import com.example.ui.components.LoadingState
import com.example.ui.components.PrimaryButton
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AlertRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SafeEmerald
import com.example.ui.components.DailyLimitSelectorCard
import com.example.ui.theme.WarningAmber
import com.example.util.DeviceInfoHelper
import com.example.util.QrCodeHelper
import kotlinx.coroutines.delay

/**
 * Extracts a clean 6-character alphanumeric pairing code from raw user input
 * or a pasted QR payload such as "FAMILYGUARD:FG92K4:childId".
 */
internal fun extractPairingCode(raw: String): String {
    val trimmed = raw.trim()
    val candidate = if (trimmed.startsWith("FAMILYGUARD:", ignoreCase = true)) {
        trimmed.split(":").getOrNull(1).orEmpty()
    } else {
        trimmed
    }
    return candidate.uppercase().filter(Char::isLetterOrDigit).take(6)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddChildDialog(
    onDismiss: () -> Unit,
    onSave: (String, Int?, String, Int, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var ageText by remember { mutableStateOf("") }
    var childPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var limitMinutes by remember { mutableIntStateOf(180) }
    var limitEnabled by remember { mutableStateOf(true) }
    var deviceModel by remember { mutableStateOf("Telemóvel Android") }
    var study by remember { mutableStateOf("15:00 - 18:00") }
    var bedtime by remember { mutableStateOf("21:30 - 07:00") }
    var showAdvanced by remember { mutableStateOf(false) }

    val initials = name.trim().take(2).uppercase().ifBlank { "FG" }
    val validPassword = ChildLockHelper.isValidPassword(childPassword)
    val passwordsMatch = childPassword.trim() == confirmPassword.trim()
    val passwordError = when {
        childPassword.isNotEmpty() && !validPassword -> "A senha deve ter entre 4 e 24 caracteres."
        confirmPassword.isNotEmpty() && !passwordsMatch -> "As senhas não coincidem."
        else -> null
    }
    val canSave = name.isNotBlank() && validPassword && passwordsMatch

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (name.isBlank()) {
                                Icon(
                                    imageVector = Icons.Rounded.ChildCare,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            } else {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Novo perfil de filho",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Defina nome, idade e a senha antes de gerar o QR.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                }

                // Name + Age (simple core fields)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(60) },
                        label = { Text("Nome do filho") },
                        placeholder = { Text("Ex.: Lucas") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier
                            .weight(0.7f)
                            .testTag("add_child_name_input")
                    )
                    OutlinedTextField(
                        value = ageText,
                        onValueChange = { ageText = it.filter(Char::isDigit).take(2) },
                        label = { Text("Idade") },
                        placeholder = { Text("10") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(0.3f)
                    )
                }

                // Required child panel password + essential notifications notice
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp).padding(top = 1.dp)
                            )
                            Text(
                                text = "Esta senha será usada no painel do filho para aceder ao Modo Filho ou desbloquear o ecrã.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier.size(18.dp).padding(top = 1.dp)
                            )
                            Text(
                                text = "Essencial: no telemóvel do filho, active o acesso às notificações para acompanhar tudo em tempo real.",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = childPassword,
                    onValueChange = { childPassword = it.take(24) },
                    label = { Text("Senha do painel do filho (4 a 24 caracteres)") },
                    singleLine = true,
                    isError = childPassword.isNotEmpty() && !validPassword,
                    shape = RoundedCornerShape(16.dp),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.testTag("add_child_password_visibility_toggle")
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Ocultar senha" else "Mostrar senha"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_child_password_input")
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it.take(24) },
                    label = { Text("Confirmar senha do filho") },
                    singleLine = true,
                    isError = confirmPassword.isNotEmpty() && !passwordsMatch,
                    shape = RoundedCornerShape(16.dp),
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_child_confirm_password_input")
                )

                if (passwordError != null) {
                    Text(
                        text = passwordError,
                        style = MaterialTheme.typography.bodySmall,
                        color = AlertRed,
                        modifier = Modifier.testTag("add_child_password_error")
                    )
                }

                // Friendly Daily Screen Limit Picker
                DailyLimitSelectorCard(
                    limitEnabled = limitEnabled,
                    onLimitEnabledChange = { limitEnabled = it },
                    limitMinutes = limitMinutes,
                    onLimitMinutesChange = { limitMinutes = it },
                    switchTestTag = "add_child_limit_enabled_switch",
                    sliderTestTag = "add_child_limit_slider"
                )

                // Optional Advanced Customization (device model & schedules)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showAdvanced = !showAdvanced }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showAdvanced) "Ocultar horários e dispositivo" else "Personalizar horários e dispositivo",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            imageVector = if (showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = deviceModel,
                            onValueChange = { deviceModel = it.take(80) },
                            label = { Text("Telemóvel do filho") },
                            placeholder = { Text("Ex.: Samsung A15") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = study,
                            onValueChange = { study = it.take(60) },
                            label = { Text("Horário de estudo") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("08:00 - 12:00" to "Manhã", "15:00 - 18:00" to "Tarde", "17:00 - 19:30" to "Final da tarde").forEach { (value, label) ->
                                FilterChip(
                                    selected = study == value,
                                    onClick = { study = value },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = bedtime,
                            onValueChange = { bedtime = it.take(60) },
                            label = { Text("Horário de descanso") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))
                PrimaryButton(
                    text = "Guardar e gerar QR",
                    icon = Icons.Rounded.QrCode2,
                    enabled = canSave,
                    onClick = {
                        val parsedAge = ageText.toIntOrNull()?.takeIf { it in 1..25 }
                        val safeModel = deviceModel.trim().ifBlank { "Telemóvel Android" }
                        onSave(
                            name.trim(),
                            parsedAge,
                            safeModel,
                            if (limitEnabled) limitMinutes else 0,
                            study.trim(),
                            bedtime.trim(),
                            childPassword.trim()
                        )
                    },
                    modifier = Modifier.testTag("save_child_button")
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Cancelar")
                }
            }
        }
    }
}

@Composable
fun ParentPairingDialog(
    child: ChildProfile,
    pairingCode: PairingCode?,
    isBusy: Boolean,
    onGenerateNew: () -> Unit,
    onDismiss: () -> Unit,
    onDeletePendingChild: ((ChildProfile) -> Unit)? = null
) {
    val context = LocalContext.current
    var autoGenerateAttempted by remember(child.id) { mutableStateOf(false) }
    var copiedFeedback by remember(pairingCode?.id) { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Auto-generate pairing code immediately on open for a frictionless flow
    LaunchedEffect(child.id, pairingCode?.id) {
        if (pairingCode == null && !isBusy && !autoGenerateAttempted) {
            autoGenerateAttempted = true
            onGenerateNew()
        }
    }

    // Lightweight 1-second countdown only while a code is active
    LaunchedEffect(pairingCode?.id, pairingCode?.expiresAtMs) {
        val exp = pairingCode?.expiresAtMs ?: return@LaunchedEffect
        while (System.currentTimeMillis() < exp) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
        nowMs = System.currentTimeMillis()
    }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(2000L)
            copiedFeedback = false
        }
    }

    val qrBitmap = remember(pairingCode?.id) {
        pairingCode?.let {
            QrCodeHelper.generatePairingQr("FAMILYGUARD:${it.id}:${it.childId}", sizePx = 480)
        }
    }

    val remainingSec = pairingCode?.let { ((it.expiresAtMs - nowMs) / 1000L).coerceAtLeast(0L) } ?: 0L
    val isExpired = pairingCode != null && remainingSec <= 0L
    val countdownText = remember(remainingSec) {
        val mins = remainingSec / 60L
        val secs = remainingSec % 60L
        "%02d:%02d".format(mins, secs)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ElectricBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = ElectricBlue)
                        }
                        Column {
                            Text(
                                text = "Emparelhar ${child.name}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Código temporário de uso único",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                }

                if (!child.linkedDeviceUid.isNullOrBlank()) {
                    StatusBadge(
                        text = "Já tem um telemóvel ligado",
                        color = SafeEmerald,
                        icon = Icons.Rounded.CheckCircle
                    )
                }

                if (pairingCode == null) {
                    if (isBusy) {
                        LoadingState(message = "A gerar código seguro e QR Code...")
                    } else {
                        Text(
                            text = "Gere um código de 6 caracteres válido por 15 minutos para ligar o telemóvel de ${child.name}.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        PrimaryButton(
                            text = "Gerar código / QR Code",
                            icon = Icons.Rounded.QrCode2,
                            onClick = onGenerateNew,
                            modifier = Modifier.testTag("generate_pairing_code_button")
                        )
                    }
                } else {
                    // Countdown badge
                    StatusBadge(
                        text = if (isExpired) "Código expirado" else "$countdownText restantes",
                        color = if (isExpired) AlertRed else if (remainingSec <= 120L) WarningAmber else SafeEmerald,
                        icon = Icons.Rounded.Timer
                    )

                    if (qrBitmap != null && !isExpired) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = PureWhite,
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ) {
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = "QR Code de emparelhamento ${pairingCode.id}",
                                modifier = Modifier
                                    .padding(14.dp)
                                    .size(172.dp)
                            )
                        }
                    }

                    // Segmented 6-character code boxes
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        pairingCode.id.take(6).forEach { ch ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isExpired) 0.3f else 0.7f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isExpired) AlertRed.copy(alpha = 0.45f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.size(width = 42.dp, height = 50.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = ch.toString(),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isExpired) AlertRed else MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }

                    // Copy & Share Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Código Family Guard", pairingCode.id))
                                copiedFeedback = true
                            },
                            enabled = !isExpired,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("copy_pairing_code_button")
                        ) {
                            Icon(
                                imageVector = if (copiedFeedback) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                tint = if (copiedFeedback) SafeEmerald else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (copiedFeedback) "Copiado" else "Copiar")
                        }
                        PrimaryButton(
                            text = "Partilhar",
                            icon = Icons.Rounded.Share,
                            enabled = !isExpired,
                            onClick = {
                                val shareText = "Family Guard — Código para vincular ${child.name}: ${pairingCode.id} (válido por 15 minutos)."
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Partilhar código"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_pairing_code_button")
                        )
                    }

                    // Clear 3-step instructions
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Como vincular em 3 passos",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            PairingStepRow("1", "Abra o Family Guard no telemóvel de ${child.name}.")
                            PairingStepRow("2", "Escolha \"Modo Filho\" e toque em introduzir código.")
                            PairingStepRow("3", "Introduza ${pairingCode.id} e active o acesso às notificações (essencial).")
                        }
                    }

                    // Password & notifications safety reminder
                    Surface(
                        color = SafeEmerald.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = SafeEmerald, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (child.parentUnlockHash.isNullOrBlank()) {
                                    "Dica: defina uma senha parental em Família → Definir senha e active as notificações no telemóvel do filho (essencial)."
                                } else {
                                    "O painel do filho ficará protegido pela senha que definiu. Active o acesso às notificações no telemóvel do filho — é essencial."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onGenerateNew,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("generate_pairing_code_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isExpired) "Gerar novo" else "Renovar código")
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Mais tarde")
                        }
                    }
                    if (child.linkedDeviceUid.isNullOrBlank() && onDeletePendingChild != null) {
                        TextButton(
                            onClick = { onDeletePendingChild(child) },
                            enabled = !isBusy,
                            modifier = Modifier.testTag("pairing_dialog_delete_child_button")
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = AlertRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Eliminar perfil de ${child.name}", color = AlertRed)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PairingStepRow(step: String, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(ElectricBlue.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = ElectricBlue
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun ChildClaimPairingDialog(
    isBusy: Boolean,
    onClaim: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SafeEmerald.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = SafeEmerald)
                        }
                        Column {
                            Text(
                                text = "Vincular ao encarregado",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Introduza o código de 6 caracteres",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Fechar")
                    }
                }

                // Segmented 6-box input backed by a single BasicTextField for seamless typing & paste
                BasicTextField(
                    value = code,
                    onValueChange = { code = extractPairingCode(it) },
                    singleLine = true,
                    cursorBrush = SolidColor(ElectricBlue),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii
                    ),
                    decorationBox = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repeat(6) { idx ->
                                val char = code.getOrNull(idx)
                                val isCurrent = idx == code.length.coerceAtMost(5)
                                Box(
                                    modifier = Modifier
                                        .size(width = 44.dp, height = 54.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (char != null) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        )
                                        .border(
                                            width = if (isCurrent && code.length < 6) 2.dp else 1.dp,
                                            color = when {
                                                char != null -> MaterialTheme.colorScheme.primary
                                                isCurrent -> ElectricBlue
                                                else -> MaterialTheme.colorScheme.outline
                                            },
                                            shape = RoundedCornerShape(14.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = char?.toString() ?: "–",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (char != null) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("child_pairing_code_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showScanner = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("child_scan_qr_button")
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ler QR Code", maxLines = 1)
                    }
                    TextButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            val extracted = extractPairingCode(pasted)
                            if (extracted.isNotEmpty()) {
                                code = extracted
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Colar código", maxLines = 1)
                    }
                }

                // Transparent consent summary
                Surface(
                    color = ElectricBlue.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Informações partilhadas com transparência",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "✓ Estado online, bateria e sincronização\n" +
                                "✓ Tempo de utilização e limites acordados\n" +
                                "✓ Localização GPS e botão de emergência SOS\n" +
                                "✓ Notificações não sensíveis (sem senhas ou bancos)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                PrimaryButton(
                    text = if (isBusy) "A vincular..." else "Vincular dispositivo",
                    icon = Icons.Rounded.Link,
                    enabled = code.length == 6 && !isBusy,
                    isLoading = isBusy,
                    containerColor = SafeEmerald,
                    onClick = { onClaim(code) },
                    modifier = Modifier.testTag("confirm_claim_pairing_button")
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Cancelar")
                }
            }
        }
    }

    if (showScanner) {
        QrScannerDialog(
            onCodeScanned = { scanned ->
                code = scanned
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }
}

@Composable
fun PairingRequiredDialog(
    pendingChild: ChildProfile,
    canDelete: Boolean,
    onPairNow: (ChildProfile) -> Unit,
    onDeletePending: (ChildProfile) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(WarningAmber.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LinkOff,
                        contentDescription = null,
                        tint = WarningAmber,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = "Emparelhe primeiro ${pendingChild.name}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Não é possível adicionar outro perfil enquanto ${pendingChild.name} não estiver emparelhado com o telemóvel. Conclua o emparelhamento primeiro ou elimine o perfil pendente.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                PrimaryButton(
                    text = "Emparelhar ${pendingChild.name} agora",
                    icon = Icons.Rounded.QrCode2,
                    onClick = { onPairNow(pendingChild) },
                    modifier = Modifier.testTag("insist_pair_now_button")
                )
                if (canDelete) {
                    OutlinedButton(
                        onClick = { onDeletePending(pendingChild) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.45f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("insist_delete_pending_child_button")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Eliminar perfil pendente")
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Fechar")
                }
            }
        }
    }
}

@Composable
fun DeleteChildConfirmDialog(
    child: ChildProfile,
    isBusy: Boolean,
    onConfirm: (ChildProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val isLinked = !child.linkedDeviceUid.isNullOrBlank()
    Dialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.45f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(AlertRed.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        tint = AlertRed,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = "Eliminar conta de ${child.name}?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Surface(
                    color = AlertRed.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = AlertRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = buildString {
                                append("Esta acção é permanente e vai eliminar o perfil de ${child.name}, os códigos de emparelhamento, regras, zonas seguras, alertas e histórico associado.")
                                if (isLinked) {
                                    append("\n\nO telemóvel vinculado será desvinculado imediatamente.")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Button(
                    onClick = { onConfirm(child) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AlertRed,
                        contentColor = PureWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("confirm_delete_child_button")
                ) {
                    Icon(
                        Icons.Rounded.DeleteForever,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (isBusy) "A eliminar..." else "Eliminar permanentemente")
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Cancelar")
                }
            }
        }
    }
}

@Composable
fun TrialLimitDialog(
    onOpenBilling: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(ElectricBlue.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = ElectricBlue,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = "Limite do teste gratuito",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "O teste gratuito de 5 dias permite apenas 1 perfil de filho, sem possibilidade de trocar ou eliminar o perfil vinculado.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Renove o plano Family Guard (200 MT / 30 dias) para adicionar mais perfis e gerir dispositivos livremente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                PrimaryButton(
                    text = "Ver plano (200 MT / 30 dias)",
                    icon = Icons.Rounded.Shield,
                    onClick = onOpenBilling,
                    modifier = Modifier.testTag("trial_limit_open_billing_button")
                )
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Fechar")
                }
            }
        }
    }
}


