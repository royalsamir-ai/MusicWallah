package com.musicwallah.core.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Single Source of Truth — Exact Music Wallah Mascot Logo Brand Design System.
 * Sampled directly from the official bunny headphone logo:
 *   Cream Canvas:      #FEF5EC
 *   Warm Card Surface: #FFFBF6
 *   Blush Pink Soft:   #FCE9EF
 *   Lavender Soft:     #F0EAF8
 *   Butter Soft:       #FFF5D6
 *   Berry-Navy Ink:    #252A45 (headings + glossy Dynamic Island anchor)
 *   Secondary Ink:     #5C5E78
 *   Muted Ink:         #8A8BA3
 *   Bow/Cup Pink:      #ED9BB0 (Interactive Deep: #D86B8B)
 *   Headband Lavender: #AA98CF (Interactive Deep: #7B66B0)
 *   Star Butter:       #FAE19A (Highlight Honey: #B8861B)
 *   Island Done Glow:  #22C55E
 */
object MwColors {
    val BrandCream = Color(0xFFFEF5EC)
    val BrandCard = Color(0xFFFFFBF6)
    val BrandBlush = Color(0xFFFCE9EF)
    val BrandLavenderSoft = Color(0xFFF0EAF8)
    val BrandButterSoft = Color(0xFFFFF5D6)

    val BrandInk = Color(0xFF252A45)
    val BrandInkSecondary = Color(0xFF5C5E78)
    val BrandInkMuted = Color(0xFF8A8BA3)

    val BrandPink = Color(0xFFED9BB0)
    val BrandPinkDeep = Color(0xFFD86B8B)
    val BrandLavender = Color(0xFFAA98CF)
    val BrandLavenderDeep = Color(0xFF7B66B0)
    val BrandButter = Color(0xFFFAE19A)
    val BrandHoney = Color(0xFFB8861B)

    val BrandBorder = Color(0xFFE8DAE3)
    val BrandInkOutline = Color(0x24252A45)

    // Unified aliases for God-Tier components & all 31 modules
    val Background = BrandCream
    val Card = BrandCard
    val CardElevated = BrandBlush
    val Accent = BrandPinkDeep
    val AccentSoft = Color(0x2ED86B8B)
    val Success = Color(0xFF22C55E)
    val IslandSurface = Color(0xFF1E2238)

    val InkPrimary = BrandInk
    val InkSecondary = BrandInkSecondary
    val InkMuted = BrandInkMuted
    val HairlineBorder = BrandBorder
    val HairlineBright = Color(0xCCFFFFFF)

    val Obsidian = BrandCream
    val Surface = BrandCard
    val SurfaceElevated = BrandBlush
    val GlassFill = Color(0xDCFFFBF6)
    val GlassBorder = BrandInkOutline
    val AccentCrimson = BrandPinkDeep
    val AccentGold = BrandLavenderDeep
    val TextPrimary = BrandInk
    val TextSecondary = BrandInkSecondary
    val TextMuted = BrandInkMuted
    val LiveBadge = BrandPinkDeep
}

private val MusicWallahColorScheme = lightColorScheme(
    primary = MwColors.BrandPinkDeep,
    onPrimary = Color.White,
    primaryContainer = MwColors.BrandBlush,
    onPrimaryContainer = MwColors.BrandInk,
    secondary = MwColors.BrandLavenderDeep,
    onSecondary = Color.White,
    secondaryContainer = MwColors.BrandLavenderSoft,
    onSecondaryContainer = MwColors.BrandInk,
    tertiary = MwColors.BrandButter,
    onTertiary = MwColors.BrandInk,
    tertiaryContainer = MwColors.BrandButterSoft,
    onTertiaryContainer = MwColors.BrandInk,
    background = MwColors.BrandCream,
    onBackground = MwColors.BrandInk,
    surface = MwColors.BrandCard,
    onSurface = MwColors.BrandInk,
    surfaceVariant = MwColors.BrandBlush,
    onSurfaceVariant = MwColors.BrandInkSecondary,
    outline = MwColors.BrandBorder,
    outlineVariant = MwColors.BrandInkOutline,
)

private val MusicWallahTypography = Typography(
    displaySmall = TextStyle(fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.9).sp, color = MwColors.BrandInk),
    headlineMedium = TextStyle(fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, color = MwColors.BrandInk),
    titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, color = MwColors.BrandInk),
    titleMedium = TextStyle(fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp, color = MwColors.BrandInk),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, letterSpacing = (-0.1).sp, color = MwColors.BrandInk),
    bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, color = MwColors.BrandInkSecondary),
    labelLarge = TextStyle(fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.05.sp, color = MwColors.BrandInk),
    labelMedium = TextStyle(fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, color = MwColors.BrandInkSecondary),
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
