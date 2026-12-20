package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChildProfile
import com.example.data.model.LocationPoint
import com.example.data.model.SafeZone
import com.example.data.model.ZoneType
import com.example.ui.components.AsyncDrawableImage
import com.example.ui.components.CrispBatteryIndicator
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.FamilyMemberAvatar
import com.example.ui.components.PrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.SafeGreen
import com.example.ui.theme.SoftMint
import com.example.ui.theme.SosRed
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
    children: List<ChildProfile> = listOfNotNull(activeChild),
    onSelectChild: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showAddZone by remember { mutableStateOf(false) }
    var showZoneOverlays by remember { mutableStateOf(true) }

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
    val memberList = remember(children, activeChild) {
        if (children.isNotEmpty()) children else listOfNotNull(activeChild)
    }
    val isDark = MaterialTheme.colorScheme.background.red < 0.3f

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Top Interactive Map Area matching Reference 2 (Localização familiar)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncDrawableImage(
                    resId = R.drawable.img_safe_zone_map,
                    contentDescription = "Mapa de localização familiar e zonas seguras",
                    contentScale = ContentScale.Crop,
                    maxDimensionPx = 1080,
                    modifier = Modifier.fillMaxSize()
                )

                // Safe zone rings + position halo
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    if (showZoneOverlays) {
                        childZones.take(3).forEachIndexed { idx, _ ->
                            val r = size.minDimension * (0.24f + idx * 0.08f)
                            drawCircle(
                                color = BrandTeal.copy(alpha = 0.12f),
                                radius = r,
                                center = center
                            )
                            drawCircle(
                                color = BrandTeal.copy(alpha = 0.6f),
                                radius = r,
                                center = center,
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }
                }

                // Active member teardrop pin
                if (activeChild != null) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(BrandTeal)
                                .padding(3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            FamilyMemberAvatar(name = activeChild.name, size = 44.dp)
                        }
                        Canvas(modifier = Modifier.size(width = 18.dp, height = 10.dp)) {
                            val tip = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width, 0f)
                                lineTo(size.width / 2f, size.height)
                                close()
                            }
                            drawPath(tip, color = BrandTeal)
                        }
                    }
                }

                // Status Pill top-left
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(50.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (activeChild?.sharingLocation == true) SafeGreen else SosRed)
                        )
                        Text(
                            text = if (activeChild?.sharingLocation == true) "GPS partilhado" else "Partilha pausada",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Floating square-rounded control buttons on right matching Reference 2
                Column(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        IconButton(onClick = { showZoneOverlays = !showZoneOverlays }) {
                            Icon(
                                imageVector = Icons.Rounded.Layers,
                                contentDescription = "Alternar zonas no mapa",
                                tint = if (showZoneOverlays) BrandTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        IconButton(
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
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = "Actualizar localização actual",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Sheet Style Container: "Membros da família" matching Reference 2
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Handle pill
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(42.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50.dp))
                        .background(MaterialTheme.colorScheme.outline)
                )

                Text(
                    text = "Membros da família",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (memberList.isEmpty()) {
                    Text(
                        text = "Adicione um perfil familiar para acompanhar a localização autorizada.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        memberList.forEachIndexed { idx, child ->
                            val selected = child.id == activeChild?.id
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Button) { onSelectChild(child.id) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) {
                                    if (isDark) MaterialTheme.colorScheme.primaryContainer else SoftMint
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FamilyMemberAvatar(name = child.name, size = 44.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = child.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(child.lastLocationLabel?.takeIf { it.isNotBlank() } ?: "Sem GPS registado")
                                                child.lastLocationTimeMs?.let {
                                                    append(" · ")
                                                    append(DeviceInfoHelper.formatRelativeTime(it))
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    CrispBatteryIndicator(percent = child.batteryPercent, charging = child.charging)
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (!selected && idx < memberList.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
                            }
                        }
                    }
                }

                // Real coordinates note when available
                if (activeChild?.lastLatitude != null && activeChild.lastLongitude != null) {
                    Text(
                        text = "Últimas coordenadas: %.5f, %.5f".format(
                            activeChild.lastLatitude,
                            activeChild.lastLongitude
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Primary CTA matching Reference 2 ("Ver localização" / "Actualizar GPS")
                PrimaryButton(
                    text = if (activeChild?.lastLatitude != null) "Ver localização no mapa" else "Actualizar localização GPS",
                    icon = Icons.Rounded.LocationOn,
                    enabled = activeChild != null,
                    modifier = Modifier.testTag("refresh_location_button"),
                    onClick = {
                        if (activeChild != null) {
                            if (activeChild.lastLatitude != null && activeChild.lastLongitude != null) {
                                LocationHelper.openInGoogleMaps(
                                    context,
                                    activeChild.lastLatitude,
                                    activeChild.lastLongitude,
                                    activeChild.lastLocationLabel ?: activeChild.name
                                )
                            } else if (LocationHelper.hasLocationPermission(context)) {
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
                    }
                )

                if (activeChild?.lastLatitude != null) {
                    OutlinedButton(
                        onClick = {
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
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Actualizar GPS agora")
                    }
                }
            }
        }

        // Safe Zones Section
        item {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Zonas seguras (${childZones.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = { showAddZone = true },
                    enabled = activeChild != null,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("add_safe_zone_button")
                ) {
                    Icon(Icons.Rounded.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Nova zona")
                }
            }
        }

        if (childZones.isEmpty()) {
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Home,
                        title = "Sem zonas seguras configuradas",
                        description = "Adicione Casa ou Escola para receber alertas de entrada e saída."
                    )
                }
            }
        } else {
            items(childZones, key = { it.id }) { zone ->
                val zType = ZoneType.fromRaw(zone.zoneType)
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (zType) {
                                ZoneType.HOME -> Icons.Rounded.Home
                                ZoneType.SCHOOL -> Icons.Rounded.School
                                ZoneType.OTHER -> Icons.Rounded.LocationOn
                            },
                            contentDescription = zType.labelPt,
                            tint = BrandTeal,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(zone.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${zType.labelPt} · Raio ${zone.radiusMeters} m",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteSafeZone(zone) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover zona", tint = SosRed)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                }
            }
        }

        // Authorized Location History
        item {
            Text(
                text = "Histórico autorizado",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp)
            )
        }
        if (childHistory.isEmpty()) {
            item {
                Text(
                    text = "Ainda não existem registos de localização no histórico.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        } else {
            items(childHistory.take(15), key = { it.id }) { point ->
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = point.label ?: "Localização registada",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "%.4f, %.4f · %s".format(
                                    point.latitude,
                                    point.longitude,
                                    DeviceInfoHelper.formatDateTime(point.recordedAtMs)
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!point.zoneEvent.isNullOrBlank()) {
                            StatusPill(text = point.zoneEvent, color = SafeGreen, leadingDot = false)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }

    if (showAddZone && activeChild != null) {
        AddSafeZoneDialog(
            initialLat = activeChild.lastLatitude,
            initialLng = activeChild.lastLongitude,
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
    initialLat: Double?,
    initialLng: Double?,
    onDismiss: () -> Unit,
    onSave: (String, ZoneType, Double, Double, Int, Boolean, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("Casa") }
    var type by remember { mutableStateOf(ZoneType.HOME) }
    var latText by remember { mutableStateOf(initialLat?.toString()?.take(10).orEmpty()) }
    var lngText by remember { mutableStateOf(initialLng?.toString()?.take(10).orEmpty()) }
    var radiusText by remember { mutableStateOf("250") }
    var alertEnter by remember { mutableStateOf(true) }
    var alertExit by remember { mutableStateOf(true) }

    val parsedLat = latText.replace(',', '.').toDoubleOrNull()
    val parsedLng = lngText.replace(',', '.').toDoubleOrNull()
    val coordsValid = parsedLat != null && parsedLng != null &&
        parsedLat in -90.0..90.0 && parsedLng in -180.0..180.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova zona segura") },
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
                        placeholder = { Text("ex: -25.96") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        placeholder = { Text("ex: 32.57") },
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
                    if (parsedLat != null && parsedLng != null) {
                        val rad = radiusText.toIntOrNull()?.coerceIn(50, 10000) ?: 250
                        onSave(name, type, parsedLat, parsedLng, rad, alertEnter, alertExit)
                    }
                },
                enabled = name.isNotBlank() && coordsValid
            ) { Text("Criar zona") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}
