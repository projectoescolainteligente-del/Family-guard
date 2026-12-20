package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.ui.components.AsyncDrawableImage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChildProfile
import com.example.data.model.LocationPoint
import com.example.data.model.SafeZone
import com.example.data.model.ZoneType
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.AlertRed
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SafeEmerald
import com.example.util.DeviceInfoHelper
import com.example.util.LocationHelper

@Composable
fun LocationScreen(
    activeChild: ChildProfile?,
    safeZones: List<SafeZone>,
    locationHistory: List<LocationPoint>,
    onRequestRefresh: (ChildProfile) -> Unit,
    onAddSafeZone: (ChildProfile, String, ZoneType, Double, Double, Int, Boolean, Boolean) -> Unit,
    onDeleteSafeZone: (SafeZone) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAddZone by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted && activeChild != null) {
            onRequestRefresh(activeChild)
        }
    }

    val childZones = remember(safeZones, activeChild) {
        activeChild?.let { c -> safeZones.filter { it.childId == c.id } } ?: safeZones
    }
    val childHistory = remember(locationHistory, activeChild) {
        activeChild?.let { c -> locationHistory.filter { it.childId == c.id } } ?: locationHistory
    }

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Localização e Zonas Seguras",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Partilha transparente • O utilizador é informado quando o GPS está activo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Visual Map Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            ) {
                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    ) {
                        AsyncDrawableImage(
                            resId = R.drawable.img_safe_zone_map,
                            contentDescription = "Visualização de mapa e perímetros seguros",
                            contentScale = ContentScale.Crop,
                            maxDimensionPx = 1080,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Overlay geofence rings & active position marker
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(size.width / 2f, size.height / 2f)
                            childZones.take(3).forEachIndexed { idx, _ ->
                                val r = (size.minDimension * (0.24f + idx * 0.09f))
                                drawCircle(
                                    color = ElectricBlue.copy(alpha = 0.14f),
                                    radius = r,
                                    center = center
                                )
                                drawCircle(
                                    color = ElectricBlue.copy(alpha = 0.7f),
                                    radius = r,
                                    center = center,
                                    style = Stroke(width = 3f)
                                )
                            }
                            if (activeChild?.lastLatitude != null) {
                                drawCircle(
                                    color = SafeEmerald,
                                    radius = 16f,
                                    center = center
                                )
                                drawCircle(
                                    color = Color.White,
                                    radius = 7f,
                                    center = center
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(50.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = if (activeChild?.sharingLocation == true) SafeEmerald else AlertRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (activeChild?.sharingLocation == true) "GPS partilhado" else "Partilha pausada",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (activeChild?.lastLatitude != null && activeChild.lastLongitude != null) {
                            Text(
                                text = activeChild.lastLocationLabel ?: "Última localização conhecida",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Coordenadas: %.5f, %.5f • %s".format(
                                    activeChild.lastLatitude,
                                    activeChild.lastLongitude,
                                    DeviceInfoHelper.formatRelativeTime(activeChild.lastLocationTimeMs ?: 0L)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Ainda sem coordenadas registadas para este perfil.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (activeChild != null) {
                                        if (LocationHelper.hasLocationPermission(context)) {
                                            onRequestRefresh(activeChild)
                                        } else {
                                            permissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        }
                                    }
                                },
                                enabled = activeChild != null,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("refresh_location_button")
                            ) {
                                Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Actualizar GPS")
                            }
                            if (activeChild?.lastLatitude != null && activeChild.lastLongitude != null) {
                                OutlinedButton(
                                    onClick = {
                                        LocationHelper.openInGoogleMaps(
                                            context,
                                            activeChild.lastLatitude,
                                            activeChild.lastLongitude,
                                            activeChild.lastLocationLabel ?: activeChild.name
                                        )
                                    }
                                ) {
                                    Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Maps")
                                }
                            }
                        }
                        Text(
                            text = "Nota: para mapas vectoriais interactivos embutidos, adicione uma chave MAPS_API_KEY; o botão Maps abre as coordenadas reais no Google Maps.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Safe Zones Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Zonas Seguras (${childZones.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = { showAddZone = true },
                    enabled = activeChild != null,
                    modifier = Modifier.testTag("add_safe_zone_button")
                ) {
                    Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Nova zona")
                }
            }
        }

        if (childZones.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Rounded.Home,
                    title = "Sem zonas seguras configuradas",
                    description = "Defina Casa e Escola para receber alertas automáticos de entrada e saída."
                )
            }
        } else {
            items(childZones, key = { it.id }) { zone ->
                val zType = ZoneType.fromRaw(zone.zoneType)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (zType) {
                                ZoneType.HOME -> Icons.Rounded.Home
                                ZoneType.SCHOOL -> Icons.Rounded.School
                                ZoneType.OTHER -> Icons.Rounded.LocationOn
                            },
                            contentDescription = zType.labelPt,
                            tint = ElectricBlue,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(zone.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${zType.labelPt} • Raio ${zone.radiusMeters} m",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteSafeZone(zone) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover zona", tint = AlertRed)
                        }
                    }
                }
            }
        }

        // Location History
        item {
            Text(
                text = "Histórico autorizado",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        if (childHistory.isEmpty()) {
            item {
                Text(
                    text = "Ainda não existem registos de localização no histórico.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(childHistory.take(15), key = { it.id }) { point ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = point.label ?: "Localização registada",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "%.4f, %.4f • %s".format(
                                    point.latitude, point.longitude,
                                    DeviceInfoHelper.formatDateTime(point.recordedAtMs)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!point.zoneEvent.isNullOrBlank()) {
                            StatusPill(text = point.zoneEvent, color = SafeEmerald, leadingDot = false)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddZone && activeChild != null) {
        AddSafeZoneDialog(
            initialLat = activeChild.lastLatitude ?: 38.7223,
            initialLng = activeChild.lastLongitude ?: -9.1393,
            onDismiss = { showAddZone = false },
            onSave = { name, type, lat, lng, radius, enter, exit ->
                onAddSafeZone(activeChild, name, type, lat, lng, radius, enter, exit)
                showAddZone = false
            }
        )
    }
}

@Composable
private fun AddSafeZoneDialog(
    initialLat: Double,
    initialLng: Double,
    onDismiss: () -> Unit,
    onSave: (String, ZoneType, Double, Double, Int, Boolean, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("Casa") }
    var type by remember { mutableStateOf(ZoneType.HOME) }
    var latText by remember { mutableStateOf(initialLat.toString().take(8)) }
    var lngText by remember { mutableStateOf(initialLng.toString().take(8)) }
    var radiusText by remember { mutableStateOf("250") }
    var alertEnter by remember { mutableStateOf(true) }
    var alertExit by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova Zona Segura") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ZoneType.entries.forEach { option ->
                        FilterChip(
                            selected = type == option,
                            onClick = {
                                type = option
                                if (option == ZoneType.HOME) name = "Casa"
                                if (option == ZoneType.SCHOOL) name = "Escola"
                            },
                            label = { Text(option.labelPt) }
                        )
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome da zona") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = radiusText,
                    onValueChange = { radiusText = it.filter(Char::isDigit).take(5) },
                    label = { Text("Raio em metros (50 - 10000)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Alerta ao entrar", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = alertEnter, onCheckedChange = { alertEnter = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Alerta ao sair", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = alertExit, onCheckedChange = { alertExit = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lat = latText.toDoubleOrNull() ?: initialLat
                    val lng = lngText.toDoubleOrNull() ?: initialLng
                    val rad = radiusText.toIntOrNull()?.coerceIn(50, 10000) ?: 250
                    onSave(name, type, lat, lng, rad, alertEnter, alertExit)
                },
                enabled = name.isNotBlank()
            ) { Text("Criar zona") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
