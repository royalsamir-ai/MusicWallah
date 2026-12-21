package com.musicwallah.core.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Single Source of Truth — Music Wallah Flagship True OLED Dark Design System.
 *
 * Strictly obeys:
 *  - True OLED Dark canvas:   #000000
 *  - Elevated Bento cards:    #1C1C1E
 *  - Secondary surface:       #2C2C2E
 *  - ONE vibrant brand accent: #FF4F8B (Electric Rose, harmonic with the bunny mascot headphones/bow)
 *  - High-contrast headings:  #FFFFFF
 *  - Subtle muted text:       #8E8E93 / #AEAEB2
 *  - Success state (Island):  #30D158 (Done ✓ glow)
 */
object MwColors {
    val Background = Color(0xFF000000)
    val Card = Color(0xFF1C1C1E)
    val CardElevated = Color(0xFF2C2C2E)
    val Accent = Color(0xFFFF4F8B)
    val AccentSoft = Color(0x2EFF4F8B)
    val Success = Color(0xFF30D158)

    val InkPrimary = Color(0xFFFFFFFF)
    val InkSecondary = Color(0xFFAEAEB2)
    val InkMuted = Color(0xFF6E6E73)
    val HairlineBorder = Color(0x1FFFFFFF)
    val HairlineBright = Color(0x38FFFFFF)

    // Unified aliases so all 31 modules adopt True OLED Dark + 1 Accent automatically
    val BrandCream = Background
    val BrandCard = Card
    val BrandBlush = AccentSoft
    val BrandLavenderSoft = CardElevated
    val BrandButterSoft = Color(0xFF242426)

    val BrandInk = InkPrimary
    val BrandInkSecondary = InkSecondary
    val BrandInkMuted = InkMuted

    val BrandPink = Accent
    val BrandPinkDeep = Accent
    val BrandLavender = InkSecondary
    val BrandLavenderDeep = InkPrimary
    val BrandButter = InkPrimary
    val BrandHoney = InkSecondary

    val BrandBorder = HairlineBorder
    val BrandInkOutline = HairlineBright

    val Obsidian = Background
    val Surface = Card
    val SurfaceElevated = CardElevated
    val GlassFill = Color(0xCC1C1C1E)
    val GlassBorder = HairlineBorder
    val AccentCrimson = Accent
    val AccentGold = Accent
    val TextPrimary = InkPrimary
    val TextSecondary = InkSecondary
    val TextMuted = InkMuted
    val LiveBadge = Accent
}

private val MusicWallahColorScheme = darkColorScheme(
    primary = MwColors.Accent,
    onPrimary = Color.White,
    primaryContainer = MwColors.AccentSoft,
    onPrimaryContainer = Color.White,
    secondary = MwColors.InkPrimary,
    onSecondary = Color.Black,
    secondaryContainer = MwColors.CardElevated,
    onSecondaryContainer = Color.White,
    tertiary = MwColors.Accent,
    onTertiary = Color.White,
    tertiaryContainer = MwColors.CardElevated,
    onTertiaryContainer = Color.White,
    background = MwColors.Background,
    onBackground = MwColors.InkPrimary,
    surface = MwColors.Card,
    onSurface = MwColors.InkPrimary,
    surfaceVariant = MwColors.CardElevated,
    onSurfaceVariant = MwColors.InkSecondary,
    outline = MwColors.HairlineBorder,
    outlineVariant = MwColors.HairlineBright,
)

private val MusicWallahTypography = Typography(
    displaySmall = TextStyle(fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.9).sp, color = MwColors.InkPrimary),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, color = MwColors.InkPrimary),
    titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, color = MwColors.InkPrimary),
    titleMedium = TextStyle(fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, color = MwColors.InkPrimary),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.1).sp, color = MwColors.InkPrimary),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, color = MwColors.InkSecondary),
    labelLarge = TextStyle(fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.05.sp, color = MwColors.InkPrimary),
    labelMedium = TextStyle(fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp, color = MwColors.InkMuted),
)

private val MusicWallahShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun MusicWallahTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MusicWallahColorScheme,
        typography = MusicWallahTypography,
        shapes = MusicWallahShapes,
        content = content,
    )
}
