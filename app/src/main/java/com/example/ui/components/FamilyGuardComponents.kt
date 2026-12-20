package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BrandTeal
import com.example.ui.theme.DeepInk
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SafeGreen
import com.example.ui.theme.SosRed
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Official uniform Family Guard Shield-with-Family logo mark used identically across all screens.
 */
@Composable
fun FamilyGuardLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    outlined: Boolean = false,
    shieldColor: Color = BrandTeal,
    figureColor: Color = PureWhite
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        val shieldPath = Path().apply {
            moveTo(w * 0.50f, h * 0.06f)
            lineTo(w * 0.90f, h * 0.21f)
            lineTo(w * 0.87f, h * 0.52f)
            cubicTo(
                w * 0.84f, h * 0.72f,
                w * 0.69f, h * 0.87f,
                w * 0.50f, h * 0.95f
            )
            cubicTo(
                w * 0.31f, h * 0.87f,
                w * 0.16f, h * 0.72f,
                w * 0.13f, h * 0.52f
            )
            lineTo(w * 0.10f, h * 0.21f)
            close()
        }

        if (outlined) {
            drawPath(
                path = shieldPath,
                color = shieldColor,
                style = Stroke(
                    width = w * 0.065f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        } else {
            drawPath(path = shieldPath, color = shieldColor)
        }

        val innerColor = if (outlined) shieldColor else figureColor

        // Family silhouettes: two parents slightly behind + child centered forward
        // Left adult head
        drawCircle(
            color = innerColor,
            radius = w * 0.072f,
            center = Offset(w * 0.34f, h * 0.39f)
        )
        // Right adult head
        drawCircle(
            color = innerColor,
            radius = w * 0.072f,
            center = Offset(w * 0.66f, h * 0.39f)
        )
        // Center child head
        drawCircle(
            color = innerColor,
            radius = w * 0.062f,
            center = Offset(w * 0.50f, h * 0.45f)
        )

        // Shoulders arc helper
        val leftBody = Path().apply {
            moveTo(w * 0.23f, h * 0.60f)
            cubicTo(w * 0.23f, h * 0.48f, w * 0.43f, h * 0.48f, w * 0.43f, h * 0.60f)
            close()
        }
        drawPath(leftBody, color = innerColor)

        val rightBody = Path().apply {
            moveTo(w * 0.57f, h * 0.60f)
            cubicTo(w * 0.57f, h * 0.48f, w * 0.77f, h * 0.48f, w * 0.77f, h * 0.60f)
            close()
        }
        drawPath(rightBody, color = innerColor)

        val childBody = Path().apply {
            moveTo(w * 0.39f, h * 0.66f)
            cubicTo(w * 0.39f, h * 0.53f, w * 0.61f, h * 0.53f, w * 0.61f, h * 0.66f)
            close()
        }
        drawPath(childBody, color = innerColor)
    }
}

/**
 * Clean native horizontal battery glyph matching the commercial Family Guard references.
 */
@Composable
fun CrispBatteryIndicator(
    percent: Int,
    charging: Boolean = false,
    modifier: Modifier = Modifier
) {
    val safePct = percent.coerceIn(0, 100)
    val color = when {
        charging -> SafeGreen
        safePct <= 20 -> SosRed
        safePct <= 40 -> WarningAmber
        else -> SafeGreen
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (charging) {
            Icon(
                imageVector = Icons.Rounded.BatteryChargingFull,
                contentDescription = "A carregar $safePct%",
                tint = color,
                modifier = Modifier.size(18.dp)
            )
        } else {
            Canvas(modifier = Modifier.size(width = 24.dp, height = 13.dp)) {
                val stroke = 1.5.dp.toPx()
                val capWidth = 2.5.dp.toPx()
                val bodyW = size.width - capWidth - 1.dp.toPx()
                val bodyH = size.height

                // Outer battery shell
                drawRoundRect(
                    color = color,
                    topLeft = Offset(0f, stroke / 2f),
                    size = Size(bodyW, bodyH - stroke),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                    style = Stroke(width = stroke)
                )
                // Right battery terminal cap
                drawRoundRect(
                    color = color,
                    topLeft = Offset(bodyW + 1.dp.toPx(), bodyH * 0.28f),
                    size = Size(capWidth, bodyH * 0.44f),
                    cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                )
                // Inner charge fill
                val innerPad = 2.5.dp.toPx()
                val maxFillW = (bodyW - innerPad * 2f).coerceAtLeast(0f)
                val fillW = (maxFillW * (safePct / 100f)).coerceAtLeast(if (safePct > 0) 2.dp.toPx() else 0f)
                if (fillW > 0f) {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(innerPad, innerPad),
                        size = Size(fillW, (bodyH - innerPad * 2f).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                    )
                }
            }
        }
        Text(
            text = "$safePct%",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    leadingDot: Boolean = true
) = StatusBadge(
    text = text,
    color = color,
    modifier = modifier,
    leadingDot = leadingDot
)

@Composable
fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun BatteryBadge(percent: Int, charging: Boolean, modifier: Modifier = Modifier) {
    CrispBatteryIndicator(percent = percent, charging = charging, modifier = modifier)
}

@Composable
fun OfflineStatusBanner(isOnline: Boolean, pendingSyncCount: Int) {
    if (!isOnline || pendingSyncCount > 0) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            color = if (!isOnline) WarningAmber.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(
                1.dp,
                if (!isOnline) WarningAmber.copy(alpha = 0.45f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (!isOnline) Icons.Rounded.CloudOff else Icons.Rounded.Sync,
                    contentDescription = null,
                    tint = if (!isOnline) WarningAmber else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = if (!isOnline) {
                        "Sem ligação à internet — dados guardados localmente ($pendingSyncCount pendentes)."
                    } else {
                        "A sincronizar $pendingSyncCount evento(s) guardado(s) offline..."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) = EmptyState(
    icon = icon,
    title = title,
    description = description,
    modifier = modifier,
    action = action
)

/**
 * Clean flat teal brand header replacing generic gradient banners across secondary screens.
 */
@Composable
fun HeroBrandHeader(
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = BrandTeal,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                FamilyGuardLogoMark(
                    size = 34.dp,
                    outlined = true,
                    shieldColor = PureWhite,
                    figureColor = PureWhite
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = PureWhite,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(8.dp))
                trailing()
            }
        }
    }
}

private val decodedDrawableCache = LruCache<String, ImageBitmap>(8)

@Composable
fun AsyncDrawableImage(
    @DrawableRes resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxDimensionPx: Int = 1080,
    placeholderColor: Color = DeepInk
) {
    val context = LocalContext.current
    val cacheKey = "${resId}_$maxDimensionPx"
    val bitmap by produceState<ImageBitmap?>(
        initialValue = decodedDrawableCache.get(cacheKey),
        key1 = cacheKey
    ) {
        if (value != null) return@produceState
        val decoded = withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeResource(context.resources, resId, bounds)
                var sampleSize = 1
                val maxSource = maxOf(bounds.outWidth, bounds.outHeight)
                while (maxSource / sampleSize > maxDimensionPx) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                BitmapFactory.decodeResource(context.resources, resId, opts)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
        if (decoded != null) {
            decodedDrawableCache.put(cacheKey, decoded)
            value = decoded
        }
    }

    val currentBitmap = bitmap
    if (currentBitmap != null) {
        Image(
            bitmap = currentBitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(placeholderColor.copy(alpha = 0.10f)))
    }
}
