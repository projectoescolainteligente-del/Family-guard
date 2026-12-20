package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Official Family Guard Brand Identity Palette
val BrandTeal = Color(0xFF086E6F)          // Verde-petróleo (Primary)
val BrandTealBright = Color(0xFF0C8A8B)    // Teal mais claro para modo escuro / realces
val BrandTealPressed = Color(0xFF065657)   // Teal profundo para estados pressionados
val BrandTealDarkContainer = Color(0xFF0E3A3B) // Container teal no modo escuro
val SoftMint = Color(0xFFE7F3EF)           // Verde suave (fundos de estado e destaque)
val SoftMintBorder = Color(0xFFC8E3DA)     // Borda suave verde-água

val DeepInk = Color(0xFF172B3A)            // Azul-escuro (Títulos, texto principal, superfícies escuras)
val DeepInkSurface = Color(0xFF10202C)     // Fundo principal escuro
val DeepInkCard = Color(0xFF172B3A)        // Cartão escuro
val DeepInkElevated = Color(0xFF20384A)    // Superfície elevada escura
val DarkBorder = Color(0xFF294356)         // Divisória modo escuro

val PureWhite = Color(0xFFFFFFFF)          // Branco (Superfície principal clara)
val SoftBackground = Color(0xFFF6F8FA)     // Fundo secundário claro
val SubtleSurface = Color(0xFFEEF2F5)      // Fundo subtil de controlos/pistas
val HairlineBorder = Color(0xFFDFE5EA)     // Divisórias limpas 1dp

val TextInk = Color(0xFF172B3A)            // Texto principal claro
val TextSlate = Color(0xFF516371)          // Texto secundário
val TextMist = Color(0xFF8C9AA6)           // Texto auxiliar / ícones inactivos
val TextOnDark = Color(0xFFF1F5F7)         // Texto principal escuro
val TextMutedDark = Color(0xFF9EB0BC)      // Texto secundário escuro

// Semantic Status Colors
val SafeGreen = Color(0xFF1E8E4B)          // Online / Protegido / Bateria boa
val SafeGreenSoft = Color(0xFFE7F3EF)
val SafeGreenDark = Color(0xFF103A24)

val SosRed = Color(0xFFC63842)             // Vermelho SOS oficial
val SosRedDeep = Color(0xFFA02730)
val SosRedSoft = Color(0xFFFBECED)
val SosRedDark = Color(0xFF541C21)

val WarningAmber = Color(0xFFC87D12)       // Atenção / Pendente / Bateria média
val WarningAmberLight = Color(0xFFFDF3E1)
val WarningAmberDark = Color(0xFF4F340B)

// Mozambique Mobile Money Brand Accents
val MpesaAccent = Color(0xFFC63842)
val EmolaAccent = Color(0xFFD95D14)
val MkeshAccent = Color(0xFF086E6F)

// Backward-compatible semantic aliases so every existing screen adopts the official palette immediately
val DeepNavy = DeepInk
val MidnightNavy = DeepInkSurface
val SlateNavy = DeepInkCard
val ElevatedNavy = DeepInkElevated
val ElectricBlue = BrandTeal
val ElectricBlueBright = BrandTealBright
val SkyGlow = SoftMint
val ElectricBlueContainerLight = SoftMint
val ElectricBlueContainerDark = BrandTealDarkContainer
val SoftIce = SoftBackground
val IceSurface = SubtleSurface
val MistBorder = HairlineBorder
val NavyBorder = DarkBorder
val TextNavy = TextInk
val TextIce = TextOnDark
val SafeEmerald = SafeGreen
val SafeEmeraldLight = SafeGreenSoft
val SafeEmeraldDark = SafeGreenDark
val AlertRed = SosRed
val AlertRedDeep = SosRedDeep
val AlertRedLight = SosRedSoft
val AlertRedDark = SosRedDark
