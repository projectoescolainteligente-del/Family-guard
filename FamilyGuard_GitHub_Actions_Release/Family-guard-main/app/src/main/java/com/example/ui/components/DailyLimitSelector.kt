package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricBlue
import com.example.util.DeviceInfoHelper
import kotlin.math.roundToInt

/**
 * Reusable daily screen-time limit picker with enable/disable switch, quick preset
 * chips (1h to 20h), and a 30 min–20h slider.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyLimitSelectorCard(
    limitEnabled: Boolean,
    onLimitEnabledChange: (Boolean) -> Unit,
    limitMinutes: Int,
    onLimitMinutesChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    switchTestTag: String = "daily_limit_enabled_switch",
    sliderTestTag: String = "daily_limit_slider"
) {
    val quickLimits = remember {
        listOf(
            60 to "1h",
            120 to "2h",
            240 to "4h",
            480 to "8h",
            720 to "12h",
            1200 to "20h"
        )
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = if (limitEnabled) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Limite diário",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    StatusBadge(
                        text = if (limitEnabled) DeviceInfoHelper.formatDuration(limitMinutes) else "Desativado",
                        color = if (limitEnabled) ElectricBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                        leadingDot = false
                    )
                }
                Switch(
                    checked = limitEnabled,
                    onCheckedChange = onLimitEnabledChange,
                    modifier = Modifier.testTag(switchTestTag)
                )
            }

            AnimatedVisibility(visible = limitEnabled) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        quickLimits.forEach { (minutes, label) ->
                            FilterChip(
                                selected = limitMinutes == minutes,
                                onClick = { onLimitMinutesChange(minutes) },
                                label = { Text(label) }
                            )
                        }
                    }

                    Slider(
                        value = limitMinutes.coerceIn(30, 1200).toFloat(),
                        onValueChange = {
                            onLimitMinutesChange(((it / 15f).roundToInt() * 15).coerceIn(30, 1200))
                        },
                        valueRange = 30f..1200f,
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricBlue,
                            activeTrackColor = ElectricBlue
                        ),
                        modifier = Modifier.testTag(sliderTestTag)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "30 min",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "20h",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !limitEnabled) {
                Text(
                    text = "Sem limite diário definido. Poderá activar ou ajustar este limite a qualquer momento.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
