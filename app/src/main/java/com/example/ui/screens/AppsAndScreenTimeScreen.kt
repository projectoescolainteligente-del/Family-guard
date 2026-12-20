package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AppCategory
import com.example.data.model.AppUsageRecord
import com.example.data.model.ChildProfile
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.WarningAmber
import com.example.util.DeviceInfoHelper

@Composable
fun AppsAndScreenTimeScreen(
    isScreenTimeTab: Boolean,
    activeChild: ChildProfile?,
    apps: List<AppUsageRecord>,
    onUpsertAppRule: (String?, String, String, AppCategory, Int, Int, Int, Boolean, Boolean, Boolean) -> Unit,
    onUpdateChildSchedules: (ChildProfile, Int, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddApp by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<AppUsageRecord?>(null) }
    var showScheduleDialog by remember { mutableStateOf(false) }

    val childApps = remember(apps, activeChild) {
        activeChild?.let { c -> apps.filter { it.childId == c.id } } ?: apps
    }
    val totalMinutes = activeChild?.dailyScreenTimeMinutes ?: childApps.sumOf { it.minutesToday }
    val limitMinutes = activeChild?.dailyLimitMinutes ?: 180
    val ratio = if (limitMinutes > 0) (totalMinutes.toFloat() / limitMinutes.toFloat()).coerceIn(0f, 1f) else 0f

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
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
                        text = if (isScreenTimeTab) "Tempo de Ecrã" else "Controlo de Aplicações",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Limites diários, estudo e descanso saudáveis",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isScreenTimeTab && activeChild != null) {
                    OutlinedButton(
                        onClick = { showScheduleDialog = true },
                        modifier = Modifier.testTag("edit_schedules_button")
                    ) { Text("Horários") }
                } else if (activeChild != null) {
                    OutlinedButton(
                        onClick = { showAddApp = true },
                        modifier = Modifier.testTag("add_app_rule_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Regra")
                    }
                }
            }
        }

        // Screen time ring gauge
        if (activeChild != null) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(96.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val trackColor = MaterialTheme.colorScheme.surfaceVariant
                            val arcColor = when {
                                ratio >= 0.95f -> AlertRed
                                ratio >= 0.75f -> WarningAmber
                                else -> ElectricBlue
                            }
                            Canvas(modifier = Modifier.size(92.dp)) {
                                drawArc(
                                    color = trackColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = arcColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f * ratio,
                                    useCenter = false,
                                    style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                            Text(
                                text = "${(ratio * 100).toInt()}%",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.width(18.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = DeviceInfoHelper.formatDuration(totalMinutes),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "de ${DeviceInfoHelper.formatDuration(limitMinutes)} permitidos hoje",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill(text = activeChild.studySchedule, color = ElectricBlue, leadingDot = false)
                            }
                        }
                    }
                }
            }

            // Study & Bedtime cards
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = ElectricBlue)
                            Spacer(Modifier.height(6.dp))
                            Text("Estudo", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(activeChild.studySchedule, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = SafeEmerald)
                            Spacer(Modifier.height(6.dp))
                            Text("Descanso", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(activeChild.bedtimeSchedule, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = SafeEmerald.copy(alpha = 0.12f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = null, tint = SafeEmerald, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Chamadas de emergência e funções essenciais permanecem sempre desbloqueadas.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        if (childApps.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Apps,
                    title = "Sem aplicações configuradas",
                    description = "Adicione aplicações para definir limites diários e restrições nos horários de estudo ou descanso."
                )
            }
        } else {
            items(childApps, key = { it.id }) { app ->
                val appRatio = if (app.dailyLimitMinutes > 0) {
                    (app.minutesToday.toFloat() / app.dailyLimitMinutes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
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
                                    Text(app.appName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (app.newlyInstalled) {
                                        StatusPill(text = "Nova", color = WarningAmber, leadingDot = false)
                                    }
                                }
                                Text(
                                    text = "${AppCategory.fromRaw(app.category).labelPt} • ${app.minutesToday} min / ${app.dailyLimitMinutes} min",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { editingApp = app }) {
                                Text("Editar")
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { appRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (appRatio >= 0.9f) AlertRed else ElectricBlue,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (app.blockedDuringStudy) {
                                StatusPill(text = "Restrita no estudo", color = ElectricBlue, leadingDot = false)
                            }
                            if (app.blockedDuringRest) {
                                StatusPill(text = "Restrita no descanso", color = AlertRed, leadingDot = false)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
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
                onUpsertAppRule(current.id, activeChild.id, name, cat, used, current.weeklyMinutes.coerceAtLeast(used), limit, study, rest, isNew)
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
    var limitText by remember { mutableStateOf((existing?.dailyLimitMinutes ?: 60).toString()) }
    var blockStudy by remember { mutableStateOf(existing?.blockedDuringStudy ?: true) }
    var blockRest by remember { mutableStateOf(existing?.blockedDuringRest ?: true) }
    var newlyInstalled by remember { mutableStateOf(existing?.newlyInstalled ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Nova regra de aplicação" else "Editar ${existing.appName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = usedText,
                        onValueChange = { usedText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Uso hoje (min)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Limite (min)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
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
                    onSave(
                        name,
                        category,
                        usedText.toIntOrNull() ?: 0,
                        limitText.toIntOrNull() ?: 60,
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
    var limitText by remember { mutableStateOf(child.dailyLimitMinutes.toString()) }
    var study by remember { mutableStateOf(child.studySchedule) }
    var bedtime by remember { mutableStateOf(child.bedtimeSchedule) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Horários de ${child.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter(Char::isDigit).take(4) },
                    label = { Text("Limite diário total (min)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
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
                onSave(limitText.toIntOrNull()?.coerceIn(15, 1440) ?: child.dailyLimitMinutes, study, bedtime)
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
