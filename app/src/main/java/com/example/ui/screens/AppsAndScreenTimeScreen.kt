package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AppCategory
import com.example.data.model.AppUsageRecord
import com.example.data.model.ChildProfile
import com.example.ui.components.CleanSettingsRow
import com.example.ui.components.DailyLimitSelectorCard
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FamilyMemberAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.WeeklyScreenTimeChart
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.SafeGreen
import com.example.ui.theme.SosRed
import com.example.ui.theme.WarningAmber
import com.example.util.DeviceInfoHelper
import java.util.Calendar

@Composable
fun AppsAndScreenTimeScreen(
    isScreenTimeTab: Boolean,
    activeChild: ChildProfile?,
    apps: List<AppUsageRecord>,
    onUpsertAppRule: (String?, String, String, AppCategory, Int, Int, Int, Boolean, Boolean, Boolean) -> Unit,
    onUpdateChildSchedules: (ChildProfile, Int, String, String) -> Unit,
    onOpenAlerts: () -> Unit = {},
    onOpenFamilyManagement: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showAddApp by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<AppUsageRecord?>(null) }
    var showScheduleDialog by remember { mutableStateOf(false) }

    val childApps = remember(apps, activeChild) {
        activeChild?.let { c -> apps.filter { it.childId == c.id } } ?: apps
    }
    val totalMinutes = activeChild?.dailyScreenTimeMinutes ?: childApps.sumOf { it.minutesToday }
    val limitMinutes = activeChild?.dailyLimitMinutes ?: 0

    // Map today's real screen-time minutes onto the current weekday (Seg=0 .. Dom=6).
    // Never invent historical values for days without recorded daily history.
    val dayLabels = remember { listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom") }
    val todayIndex = remember {
        when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 0
            Calendar.TUESDAY -> 1
            Calendar.WEDNESDAY -> 2
            Calendar.THURSDAY -> 3
            Calendar.FRIDAY -> 4
            Calendar.SATURDAY -> 5
            Calendar.SUNDAY -> 6
            else -> 0
        }
    }
    val weeklyRealMinutes = remember(totalMinutes, todayIndex) {
        List(7) { idx -> if (idx == todayIndex) totalMinutes else 0 }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp)
    ) {
        // Child Header matching Official Reference 3 (Controlo parental)
        if (activeChild != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FamilyMemberAvatar(name = activeChild.name, size = 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeChild.name,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (activeChild.online) SafeGreen else SosRed)
                            )
                            Text(
                                text = if (activeChild.online) "Dispositivo ligado" else "Dispositivo offline",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = { showScheduleDialog = true },
                        modifier = Modifier.testTag("edit_schedules_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Configurar limites e horários",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }

            // Tempo de ecrã section with flat Teal vertical bar chart matching Reference 3
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Tempo de ecrã",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Hoje",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = DeviceInfoHelper.formatDuration(totalMinutes),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (limitMinutes > 0) {
                            "Limite diário: ${DeviceInfoHelper.formatDuration(limitMinutes)}"
                        } else {
                            "Limite diário desactivado"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    WeeklyScreenTimeChart(
                        dayLabels = dayLabels,
                        dayMinutes = weeklyRealMinutes,
                        todayIndex = todayIndex
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Dados reais sincronizados hoje (${dayLabels[todayIndex]}). Sem valores fictícios para os restantes dias.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }

            // Clean Action Navigation Rows matching Reference 3 (Controlo parental)
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    CleanSettingsRow(
                        icon = Icons.Rounded.Schedule,
                        title = "Limites de utilização",
                        subtitle = "Configurar tempo diário e horários",
                        statusText = if (limitMinutes > 0) "Activo" else "Desactivado",
                        statusColor = if (limitMinutes > 0) SafeGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { showScheduleDialog = true }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                    CleanSettingsRow(
                        icon = Icons.Rounded.Apps,
                        title = "Aplicações",
                        subtitle = "Gerir acesso (${childApps.size} registadas)",
                        onClick = { showAddApp = true }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                    CleanSettingsRow(
                        icon = Icons.Rounded.Shield,
                        title = "Alertas de segurança",
                        subtitle = "Ver actividade",
                        onClick = onOpenAlerts
                    )
                    if (onOpenFamilyManagement != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
                        CleanSettingsRow(
                            icon = Icons.Rounded.Group,
                            title = "Gerir família e dispositivos",
                            subtitle = "Perfis, códigos QR, co-encarregados e senhas",
                            onClick = onOpenFamilyManagement
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        } else {
            item {
                Column(modifier = Modifier.padding(vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isScreenTimeTab) "Tempo de ecrã" else "Controlo parental",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    EmptyStatePanel(
                        icon = Icons.Rounded.Group,
                        title = "Nenhum perfil seleccionado",
                        description = "Adicione um perfil familiar para acompanhar o tempo de ecrã e gerir aplicações.",
                        action = onOpenFamilyManagement?.let { open ->
                            {
                                Button(onClick = open) {
                                    Text("Gerir família")
                                }
                            }
                        }
                    )
                }
            }
        }

        // Essential calls notice
        item {
            Spacer(Modifier.height(14.dp))
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null, tint = BrandTeal, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Chamadas de emergência e funções essenciais permanecem sempre desbloqueadas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Apps Header
        if (activeChild != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Regras de aplicações",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = { showAddApp = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("add_app_rule_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Regra")
                    }
                }
            }
        }

        if (childApps.isEmpty() && activeChild != null) {
            item {
                Spacer(Modifier.height(8.dp))
                EmptyStatePanel(
                    icon = Icons.Rounded.Apps,
                    title = "Sem aplicações registadas",
                    description = "As estatísticas sincronizam automaticamente do telemóvel do filho ou podem ser configuradas manualmente."
                )
            }
        } else {
            items(childApps, key = { it.id }) { app ->
                val appRatio = if (app.dailyLimitMinutes > 0) {
                    (app.minutesToday.toFloat() / app.dailyLimitMinutes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = app.appName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (app.newlyInstalled) {
                                        StatusPill(text = "Nova", color = WarningAmber, leadingDot = false)
                                    }
                                }
                                Text(
                                    text = if (app.dailyLimitMinutes > 0) {
                                        "${AppCategory.fromRaw(app.category).labelPt} · ${app.minutesToday} min / ${app.dailyLimitMinutes} min"
                                    } else {
                                        "${AppCategory.fromRaw(app.category).labelPt} · ${app.minutesToday} min · Sem limite"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { editingApp = app }) {
                                Text("Editar")
                            }
                        }
                        if (app.dailyLimitMinutes > 0) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { appRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (appRatio >= 0.9f) SosRed else BrandTeal,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round
                            )
                        }
                        if (app.blockedDuringStudy || app.blockedDuringRest) {
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (app.blockedDuringStudy) {
                                    StatusPill(text = "Restrita no estudo", color = BrandTeal, leadingDot = false)
                                }
                                if (app.blockedDuringRest) {
                                    StatusPill(text = "Restrita no descanso", color = SosRed, leadingDot = false)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showAddApp && activeChild != null) {
        AppRuleDialog(
            existing = null,
            onDismiss = { showAddApp = false },
            onSave = { name, cat, used, limit, study, rest, isNew ->
                onUpsertAppRule(null, activeChild.id, name, cat, used, used * 5, limit, study, rest, isNew)
                showAddApp = false
            }
        )
    }

    if (editingApp != null && activeChild != null) {
        val current = editingApp!!
        AppRuleDialog(
            existing = current,
            onDismiss = { editingApp = null },
            onSave = { name, cat, used, limit, study, rest, isNew ->
                onUpsertAppRule(
                    current.id, activeChild.id, name, cat, used,
                    current.weeklyMinutes.coerceAtLeast(used), limit, study, rest, isNew
                )
                editingApp = null
            }
        )
    }

    if (showScheduleDialog && activeChild != null) {
        EditSchedulesDialog(
            child = activeChild,
            onDismiss = { showScheduleDialog = false },
            onSave = { limit, study, bedtime ->
                onUpdateChildSchedules(activeChild, limit, study, bedtime)
                showScheduleDialog = false
            }
        )
    }
}

@Composable
private fun AppRuleDialog(
    existing: AppUsageRecord?,
    onDismiss: () -> Unit,
    onSave: (String, AppCategory, Int, Int, Boolean, Boolean, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(existing?.appName.orEmpty()) }
    var category by remember { mutableStateOf(AppCategory.fromRaw(existing?.category)) }
    var usedText by remember { mutableStateOf((existing?.minutesToday ?: 25).toString()) }
    var limitEnabled by remember { mutableStateOf((existing?.dailyLimitMinutes ?: 60) > 0) }
    var limitText by remember {
        val initial = existing?.dailyLimitMinutes ?: 60
        mutableStateOf((if (initial > 0) initial else 60).toString())
    }
    var blockStudy by remember { mutableStateOf(existing?.blockedDuringStudy ?: true) }
    var blockRest by remember { mutableStateOf(existing?.blockedDuringRest ?: true) }
    var newlyInstalled by remember { mutableStateOf(existing?.newlyInstalled ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nova regra de aplicação" else "Editar ${existing.appName}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Aplicação (ex: TikTok, YouTube)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AppCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.labelPt) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Activar limite diário da app",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (limitEnabled) "Define o máximo em minutos por dia" else "Sem limite individual",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = limitEnabled,
                        onCheckedChange = { limitEnabled = it },
                        modifier = Modifier.testTag("app_rule_limit_enabled_switch")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = usedText,
                        onValueChange = { usedText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Uso hoje (min)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (limitEnabled) {
                        OutlinedTextField(
                            value = limitText,
                            onValueChange = { limitText = it.filter(Char::isDigit).take(4) },
                            label = { Text("Limite (min)") },
                            placeholder = { Text("Até 1440") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("app_rule_limit_input")
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Restringir no horário de estudo", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = blockStudy, onCheckedChange = { blockStudy = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Restringir no horário de descanso", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = blockRest, onCheckedChange = { blockRest = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Marcar como recém-instalada", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = newlyInstalled, onCheckedChange = { newlyInstalled = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val safeLimit = if (!limitEnabled) 0 else limitText.toIntOrNull()?.coerceIn(1, 1440) ?: 60
                    onSave(
                        name,
                        category,
                        usedText.toIntOrNull() ?: 0,
                        safeLimit,
                        blockStudy,
                        blockRest,
                        newlyInstalled
                    )
                },
                enabled = name.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun EditSchedulesDialog(
    child: ChildProfile,
    onDismiss: () -> Unit,
    onSave: (Int, String, String) -> Unit
) {
    var limitEnabled by remember { mutableStateOf(child.dailyLimitMinutes > 0) }
    var limitMinutes by remember {
        mutableIntStateOf(if (child.dailyLimitMinutes > 0) child.dailyLimitMinutes else 180)
    }
    var study by remember { mutableStateOf(child.studySchedule) }
    var bedtime by remember { mutableStateOf(child.bedtimeSchedule) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Horários de ${child.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DailyLimitSelectorCard(
                    limitEnabled = limitEnabled,
                    onLimitEnabledChange = { limitEnabled = it },
                    limitMinutes = limitMinutes,
                    onLimitMinutesChange = { limitMinutes = it },
                    switchTestTag = "edit_schedule_limit_enabled_switch",
                    sliderTestTag = "edit_schedule_limit_slider"
                )
                OutlinedTextField(
                    value = study,
                    onValueChange = { study = it },
                    label = { Text("Horário de estudo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bedtime,
                    onValueChange = { bedtime = it },
                    label = { Text("Horário de descanso") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val safeLimit = if (!limitEnabled) 0 else limitMinutes.coerceIn(15, 1440)
                onSave(safeLimit, study, bedtime)
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
