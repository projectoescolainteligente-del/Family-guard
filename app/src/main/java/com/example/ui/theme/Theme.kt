package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ElectricBlueBright,
    onPrimary = PureWhite,
    primaryContainer = ElectricBlueContainerDark,
    onPrimaryContainer = SkyGlow,
    secondary = SafeEmerald,
    onSecondary = PureWhite,
    secondaryContainer = SafeEmeraldDark,
    onSecondaryContainer = SafeEmeraldLight,
    tertiary = SkyGlow,
    onTertiary = DeepNavy,
    error = AlertRed,
    onError = PureWhite,
    errorContainer = AlertRedDark,
    onErrorContainer = AlertRedLight,
    background = DeepNavy,
    onBackground = TextIce,
    surface = MidnightNavy,
    onSurface = TextIce,
    surfaceVariant = SlateNavy,
    onSurfaceVariant = TextMist,
    surfaceContainerLowest = DeepNavy,
    surfaceContainerLow = MidnightNavy,
    surfaceContainer = SlateNavy,
    surfaceContainerHigh = ElevatedNavy,
    surfaceContainerHighest = ElevatedNavy,
    outline = NavyBorder,
    outlineVariant = SlateNavy
)

private val LightColorScheme = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = PureWhite,
    primaryContainer = ElectricBlueContainerLight,
    onPrimaryContainer = DeepNavy,
    secondary = SafeEmerald,
    onSecondary = PureWhite,
    secondaryContainer = SafeEmeraldLight,
    onSecondaryContainer = SafeEmeraldDark,
    tertiary = DeepNavy,
    onTertiary = PureWhite,
    error = AlertRed,
    onError = PureWhite,
    errorContainer = AlertRedLight,
    onErrorContainer = AlertRedDark,
    background = SoftIce,
    onBackground = TextNavy,
    surface = PureWhite,
    onSurface = TextNavy,
    surfaceVariant = IceSurface,
    onSurfaceVariant = TextSlate,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SoftIce,
    surfaceContainer = PureWhite,
    surfaceContainerHigh = IceSurface,
    surfaceContainerHighest = MistBorder,
    outline = MistBorder,
    outlineVariant = IceSurface
)

val FamilyGuardShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun FamilyGuardTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FamilyGuardTypography,
        shapes = FamilyGuardShapes,
        content = content
    )
}
