package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AiInsight
import com.example.data.model.AiReportType
import com.example.data.model.AlertEvent
import com.example.data.model.AppCategory
import com.example.data.model.AppUsageRecord
import com.example.data.model.ChildProfile
import com.example.ui.AiUiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.ui.theme.WarningAmber
import com.example.util.DeviceInfoHelper

@Composable
fun ReportsAndAiScreen(
    activeChild: ChildProfile?,
    apps: List<AppUsageRecord>,
    alerts: List<AlertEvent>,
    aiInsights: List<AiInsight>,
    aiState: AiUiState,
    allowAiConsent: Boolean,
    onToggleAiConsent: (Boolean) -> Unit,
    onGenerateAiReport: (ChildProfile, AiReportType, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPeriod by remember { mutableStateOf("Hoje") }
    var selectedReportType by remember { mutableStateOf(AiReportType.DAILY) }
    var optionalNote by remember { mutableStateOf("") }

    val childApps = remember(apps, activeChild) {
        activeChild?.let { c -> apps.filter { it.childId == c.id } } ?: apps
    }
    val categoryTotals = remember(childApps, selectedPeriod) {
        childApps.groupBy { AppCategory.fromRaw(it.category).labelPt }
            .mapValues { (_, list) ->
                if (selectedPeriod == "Hoje") list.sumOf { it.minutesToday }
                else list.sumOf { it.weeklyMinutes.coerceAtLeast(it.minutesToday) }
            }
            .toList()
            .sortedByDescending { it.second }
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Relatórios e Assistente IA",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Estatísticas digitais e análise parental inteligente com consentimento",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Period Filter
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Hoje", "Semana").forEach { period ->
                    FilterChip(
                        selected = selectedPeriod == period,
                        onClick = { selectedPeriod = period },
                        label = { Text(period) }
                    )
                }
            }
        }

        // Bar Chart Card (Real data from Firestore)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.BarChart, contentDescription = null, tint = ElectricBlue)
                        Text(
                            text = "Distribuição por categoria ($selectedPeriod)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    if (categoryTotals.isEmpty()) {
                        Text(
                            text = "Adicione aplicações no separador Aplicações para visualizar os gráficos de utilização.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val maxVal = categoryTotals.maxOf { it.second }.coerceAtLeast(1)
                        val barPalette = listOf(ElectricBlue, SafeEmerald, WarningAmber, Color(0xFF38BDF8), Color(0xFF6366F1))
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                        ) {
                            val count = categoryTotals.size.coerceAtMost(5)
                            val slotWidth = size.width / count
                            val barWidth = (slotWidth * 0.55f).coerceAtMost(60f)
                            categoryTotals.take(5).forEachIndexed { idx, (_, value) ->
                                val barHeight = (value.toFloat() / maxVal.toFloat()) * (size.height - 16f)
                                val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                                val y = size.height - barHeight
                                drawRoundRect(
                                    color = barPalette[idx % barPalette.size],
                                    topLeft = Offset(x, y),
                                    size = Size(barWidth, barHeight.coerceAtLeast(6f)),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            categoryTotals.take(5).forEach { (label, value) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(label.take(8), style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        "${value}m",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Total de alertas registados: ${alerts.size} (${alerts.count { !it.acknowledged }} pendentes)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Firebase AI Logic Assistant Card
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ElectricBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = ElectricBlue)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Assistente Parental Inteligente",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Análise segura via Firebase AI Logic",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        color = SafeEmerald.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = SafeEmerald, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Autorizar análise de dados agregados e resumos não sensíveis",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Switch(
                                checked = allowAiConsent,
                                onCheckedChange = onToggleAiConsent,
                                modifier = Modifier.testTag("ai_consent_switch")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AiReportType.entries.forEach { rt ->
                            FilterChip(
                                selected = selectedReportType == rt,
                                onClick = { selectedReportType = rt },
                                label = { Text(rt.labelPt) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = optionalNote,
                        onValueChange = { optionalNote = it },
                        label = { Text("Contexto voluntário opcional (ex: mudança de hábitos)") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )

                    Button(
                        onClick = {
                            if (activeChild != null) {
                                onGenerateAiReport(activeChild, selectedReportType, optionalNote)
                            }
                        },
                        enabled = activeChild != null && allowAiConsent && aiState !is AiUiState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("generate_ai_report_button")
                    ) {
                        if (aiState is AiUiState.Loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("A analisar hábitos digitais...")
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Gerar relatório inteligente")
                        }
                    }

                    when (aiState) {
                        is AiUiState.Error -> {
                            Surface(
                                color = AlertRed.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = aiState.message,
                                    color = AlertRed,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        is AiUiState.Success -> {
                            InsightResultCard(aiState.insight)
                        }
                        else -> Unit
                    }
                }
            }
        }

        // Saved AI Insights History
        item {
            Text(
                text = "Histórico de análises (${aiInsights.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (aiInsights.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Sem análises guardadas",
                    description = "Active o consentimento acima e gere o primeiro relatório diário, semanal ou de segurança."
                )
            }
        } else {
            items(aiInsights, key = { it.id }) { insight ->
                InsightResultCard(insight)
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun InsightResultCard(insight: AiInsight) {
    val riskColor = when (insight.riskLevel) {
        "HIGH" -> AlertRed
        "MODERATE" -> WarningAmber
        else -> SafeEmerald
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, riskColor.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = AiReportType.fromRaw(insight.reportType).labelPt,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(
                    text = when (insight.riskLevel) {
                        "HIGH" -> "Atenção alta"
                        "MODERATE" -> "Atenção moderada"
                        else -> "Equilibrado"
                    },
                    color = riskColor
                )
            }
            Text(text = insight.summary, style = MaterialTheme.typography.bodyMedium)
            if (!insight.cyberbullyingNote.isNullOrBlank()) {
                Text(
                    text = "Segurança e bem-estar: ${insight.cyberbullyingNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (insight.recommendations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Recomendações:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    insight.recommendations.forEach { rec ->
                        Text("• $rec", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (insight.generatedAtMs > 0L) {
                Text(
                    text = DeviceInfoHelper.formatDateTime(insight.generatedAtMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
