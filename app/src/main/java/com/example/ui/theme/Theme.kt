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
    primary = BrandTealBright,
    onPrimary = PureWhite,
    primaryContainer = BrandTealDarkContainer,
    onPrimaryContainer = SoftMint,
    secondary = SafeGreen,
    onSecondary = PureWhite,
    secondaryContainer = SafeGreenDark,
    onSecondaryContainer = SoftMint,
    tertiary = SoftMint,
    onTertiary = DeepInk,
    error = SosRed,
    onError = PureWhite,
    errorContainer = SosRedDark,
    onErrorContainer = SosRedSoft,
    background = DeepInkSurface,
    onBackground = TextOnDark,
    surface = DeepInkCard,
    onSurface = TextOnDark,
    surfaceVariant = DeepInkElevated,
    onSurfaceVariant = TextMutedDark,
    surfaceContainerLowest = ColorTokens.DarkLowest,
    surfaceContainerLow = DeepInkSurface,
    surfaceContainer = DeepInkCard,
    surfaceContainerHigh = DeepInkElevated,
    surfaceContainerHighest = DarkBorder,
    outline = DarkBorder,
    outlineVariant = DeepInkElevated
)

private val LightColorScheme = lightColorScheme(
    primary = BrandTeal,
    onPrimary = PureWhite,
    primaryContainer = SoftMint,
    onPrimaryContainer = BrandTeal,
    secondary = SafeGreen,
    onSecondary = PureWhite,
    secondaryContainer = SoftMint,
    onSecondaryContainer = BrandTeal,
    tertiary = DeepInk,
    onTertiary = PureWhite,
    error = SosRed,
    onError = PureWhite,
    errorContainer = SosRedSoft,
    onErrorContainer = SosRedDeep,
    background = SoftBackground,
    onBackground = TextInk,
    surface = PureWhite,
    onSurface = TextInk,
    surfaceVariant = SubtleSurface,
    onSurfaceVariant = TextSlate,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SoftBackground,
    surfaceContainer = PureWhite,
    surfaceContainerHigh = SubtleSurface,
    surfaceContainerHighest = HairlineBorder,
    outline = HairlineBorder,
    outlineVariant = SubtleSurface
)

private object ColorTokens {
    val DarkLowest = androidx.compose.ui.graphics.Color(0xFF0B161F)
}

// Restrained, native Android corner radii matching the commercial reference designs
val FamilyGuardShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp)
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
