package com.musicwallah.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

/**
 * Shared floating-chrome bottom clearance so scrollable feeds always rest cleanly
 * above the detached Apple Music Liquid Glass MiniPlayer and Tab Bar.
 */
val LocalGlassBottomPadding = compositionLocalOf { 186.dp }

/**
 * Navigation item descriptor for [LiquidGlassFloatingNavBar].
 */
data class GlassNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

/**
 * Living ambient light-orb background placed beneath the entire app shell so every
 * translucent Liquid Glass card, chip, MiniPlayer, and Tab Bar refracts warm pastel depth.
 */
@Composable
fun MwAtmosphereCanvas(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "mwAtmosphere")
    val driftX by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "atmX",
    )
    val driftY by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "atmY",
    )
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(MwColors.BrandCream),
    ) {
        val w = size.width
        val h = size.height
        // Soft top blush bloom behind editorial headers
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(MwColors.BrandPink.copy(alpha = 0.34f), Color.Transparent),
                center = Offset(w * (0.14f + 0.18f * driftX), h * (0.06f + 0.08f * driftY)),
                radius = w * 0.92f,
            ),
        )
        // Right mid-screen lavender aura refracting behind glass cards
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(MwColors.BrandLavender.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(w * (0.90f - 0.18f * driftX), h * (0.38f + 0.14f * driftX)),
                radius = w * 0.96f,
            ),
        )
        // Warm honey-butter corner glow behind bottom floating dock
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(MwColors.BrandButter.copy(alpha = 0.34f), Color.Transparent),
                center = Offset(w * (0.28f + 0.28f * driftY), h * (0.86f - 0.10f * driftX)),
                radius = w * 0.88f,
            ),
        )
        // Delicate bottom-right rose shimmer
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(MwColors.BrandBlush.copy(alpha = 0.65f), Color.Transparent),
                center = Offset(w * 0.84f, h * 0.92f),
                radius = w * 0.72f,
            ),
        )
    }
}

/**
 * Apple Music iOS 26-inspired optical Liquid Glass surface modifier.
 *
 * Layers:
 * 1. Soft brand-tinted elevation shadow (never harsh black)
 * 2. Frosted translucent crystal body gradient
 * 3. Top inner lens caustic sheen (curved glass refraction highlight)
 * 4. Diagonal Fresnel specular rim with subtle rose/lavender chromatic dispersion
 * 5. Crisp hairline inner reflection depth halo
 */
fun Modifier.liquidGlass(
    shape: Shape,
    cornerRadius: Dp = 24.dp,
    tint: Color = Color(0xBCFFFBF6),
    bottomTint: Color = Color(0xAEFCE9EF),
    accentHighlight: Color = MwColors.BrandLavender,
    elevation: Dp = 14.dp,
    borderWidth: Dp = 1.25.dp,
    sheenAlpha: Float = 0.68f,
    ambientShadowAlpha: Float = 0.13f,
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = MwColors.BrandInk.copy(alpha = ambientShadowAlpha),
        spotColor = MwColors.BrandLavenderDeep.copy(alpha = ambientShadowAlpha * 1.25f),
    )
    .clip(shape)
    .drawWithCache {
        val radiusPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
        val strokePx = borderWidth.toPx()
        val inset = strokePx / 2f

        val bodyBrush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = (tint.alpha * 1.04f).coerceIn(0f, 0.95f)),
                tint,
                bottomTint,
            ),
        )

        val topCausticBrush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = sheenAlpha),
                Color.White.copy(alpha = sheenAlpha * 0.20f),
                Color.Transparent,
            ),
            startY = 0f,
            endY = size.height * 0.46f,
        )

        val rimBrush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                MwColors.BrandPink.copy(alpha = 0.42f),
                accentHighlight.copy(alpha = 0.50f),
                Color.White.copy(alpha = 0.88f),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )

        val innerHaloBrush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.60f),
                Color.Transparent,
                MwColors.BrandInk.copy(alpha = 0.06f),
            ),
        )

        onDrawBehind {
            drawRoundRect(
                brush = bodyBrush,
                cornerRadius = CornerRadius(radiusPx, radiusPx),
            )
            drawRoundRect(
                brush = topCausticBrush,
                topLeft = Offset(inset, inset),
                size = Size(
                    width = (size.width - strokePx).coerceAtLeast(0f),
                    height = (size.height * 0.48f).coerceAtLeast(0f),
                ),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
            )
            drawRoundRect(
                brush = innerHaloBrush,
                topLeft = Offset(strokePx * 1.4f, strokePx * 1.4f),
                size = Size(
                    width = (size.width - strokePx * 2.8f).coerceAtLeast(0f),
                    height = (size.height - strokePx * 2.8f).coerceAtLeast(0f),
                ),
                cornerRadius = CornerRadius((radiusPx - strokePx).coerceAtLeast(0f), (radiusPx - strokePx).coerceAtLeast(0f)),
                style = Stroke(width = strokePx * 0.9f),
            )
            drawRoundRect(
                brush = rimBrush,
                topLeft = Offset(inset, inset),
                size = Size(
                    width = (size.width - strokePx).coerceAtLeast(0f),
                    height = (size.height - strokePx).coerceAtLeast(0f),
                ),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
                style = Stroke(width = strokePx),
            )
        }
    }

/**
 * Liquid Glass translucent container used across Now Playing, Studio, Vault, Settings, Social, and Wrapped.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    tint: Color = Color(0xBCFFFBF6),
    borderAlpha: Float = 0.24f,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier.liquidGlass(
            shape = shape,
            cornerRadius = cornerRadius,
            tint = tint,
            bottomTint = MwColors.BrandLavenderSoft.copy(alpha = (tint.alpha * 0.88f).coerceIn(0.42f, 0.90f)),
            elevation = 14.dp,
            borderWidth = 1.3.dp,
            sheenAlpha = (0.50f + borderAlpha * 0.58f).coerceIn(0.42f, 0.80f),
        ),
    ) {
        content()
    }
}

/**
 * Flagship frosted glass pill chip replacing flat default Material FilterChips.
 * Includes spring press bounce, subtle haptics, and glowing gradient active state.
 */
@Composable
fun LiquidGlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selectedPrimary: Color = MwColors.BrandPinkDeep,
    selectedSecondary: Color = MwColors.BrandLavenderDeep,
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "glassChipScale",
    )
    val contentTint by animateColorAsState(
        targetValue = if (selected) Color.White else MwColors.BrandInk,
        animationSpec = tween(180),
        label = "glassChipText",
    )
    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (selected) {
                    Modifier
                        .shadow(
                            elevation = 8.dp,
                            shape = shape,
                            ambientColor = selectedPrimary.copy(alpha = 0.34f),
                            spotColor = selectedSecondary.copy(alpha = 0.34f),
                        )
                        .clip(shape)
                        .background(Brush.horizontalGradient(listOf(selectedPrimary, selectedSecondary)))
                        .drawWithCache {
                            val r = size.height / 2f
                            val gloss = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.42f), Color.Transparent),
                                endY = size.height * 0.56f,
                            )
                            val rim = Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.25f)),
                            )
                            onDrawBehind {
                                drawRoundRect(gloss, cornerRadius = CornerRadius(r, r))
                                drawRoundRect(rim, cornerRadius = CornerRadius(r, r), style = Stroke(1.dp.toPx()))
                            }
                        }
                } else {
                    Modifier.liquidGlass(
                        shape = shape,
                        cornerRadius = 999.dp,
                        tint = Color(0xBCFFFBF6),
                        bottomTint = Color(0xA8F7ECF4),
                        elevation = 5.dp,
                        borderWidth = 1.1.dp,
                        sheenAlpha = 0.68f,
                        ambientShadowAlpha = 0.08f,
                    )
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentTint, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Circular / pill frosted Liquid Glass button with spring-loaded tactile press bounce & haptics.
 */
@Composable
fun LiquidGlassPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 999.dp,
    tint: Color = Color(0xCCFFFBF6),
    accentHighlight: Color = MwColors.BrandLavender,
    elevation: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.89f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "glassPillScale",
    )
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlass(
                shape = shape,
                cornerRadius = cornerRadius,
                tint = tint,
                bottomTint = MwColors.BrandBlush.copy(alpha = 0.72f),
                accentHighlight = accentHighlight,
                elevation = elevation,
                borderWidth = 1.25.dp,
                sheenAlpha = 0.76f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Luminous frosted Liquid Glass primary play/pause orb with specular dome highlight & haptics.
 */
@Composable
fun LiquidGlassPlayOrb(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 74.dp,
    accentPrimary: Color = MwColors.BrandPinkDeep,
    accentSecondary: Color = MwColors.BrandLavenderDeep,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "playOrbScale",
    )
    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 20.dp,
                shape = CircleShape,
                ambientColor = accentPrimary.copy(alpha = 0.44f),
                spotColor = accentSecondary.copy(alpha = 0.48f),
            )
            .clip(CircleShape)
            .drawWithCache {
                val radius = this.size.minDimension / 2f
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val fillBrush = Brush.linearGradient(
                    colors = listOf(accentPrimary, accentSecondary),
                    start = Offset(0f, 0f),
                    end = Offset(this.size.width, this.size.height),
                )
                val glossBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.56f),
                        Color.White.copy(alpha = 0.16f),
                        Color.Transparent,
                    ),
                    center = Offset(this.size.width * 0.34f, this.size.height * 0.24f),
                    radius = radius * 0.88f,
                )
                val rimBrush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.94f),
                        Color.White.copy(alpha = 0.26f),
                        MwColors.BrandButter.copy(alpha = 0.72f),
                    ),
                    start = Offset.Zero,
                    end = Offset(this.size.width, this.size.height),
                )
                onDrawBehind {
                    drawCircle(brush = fillBrush, radius = radius, center = center)
                    drawCircle(brush = glossBrush, radius = radius * 0.96f, center = center)
                    drawCircle(
                        brush = rimBrush,
                        radius = radius - 1.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Apple Music-style Liquid Glass segmented pill toggle with a spring-sliding active capsule.
 */
@Composable
fun LiquidGlassSegmentedCapsule(
    labels: List<String>,
    icons: List<ImageVector?> = emptyList(),
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp,
    activeColor: Color = MwColors.BrandPinkDeep,
) {
    if (labels.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val outerShape = RoundedCornerShape(999.dp)
    BoxWithConstraints(
        modifier = modifier
            .height(height)
            .liquidGlass(
                shape = outerShape,
                cornerRadius = 999.dp,
                tint = Color(0xC6FFFBF6),
                bottomTint = MwColors.BrandLavenderSoft.copy(alpha = 0.78f),
                elevation = 10.dp,
                borderWidth = 1.25.dp,
                sheenAlpha = 0.72f,
            )
            .padding(4.dp),
    ) {
        val count = labels.size
        val segmentWidth = maxWidth / count
        val safeIndex = selectedIndex.coerceIn(0, count - 1)
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * safeIndex,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = 420f,
            ),
            label = "glassSegmentOffset",
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(
                    elevation = 7.dp,
                    shape = outerShape,
                    ambientColor = activeColor.copy(alpha = 0.34f),
                    spotColor = activeColor.copy(alpha = 0.36f),
                )
                .clip(outerShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(activeColor, MwColors.BrandLavenderDeep),
                    ),
                )
                .drawWithCache {
                    val gloss = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.42f), Color.Transparent),
                        endY = size.height * 0.56f,
                    )
                    onDrawBehind {
                        drawRoundRect(
                            brush = gloss,
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                    }
                },
        )

        Row(modifier = Modifier.fillMaxSize()) {
            labels.forEachIndexed { idx, label ->
                val isSelected = idx == safeIndex
                val contentColor by animateColorAsState(
                    targetValue = if (isSelected) Color.White else MwColors.BrandInkSecondary,
                    animationSpec = tween(200),
                    label = "segmentTextColor",
                )
                val icon = icons.getOrNull(idx)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(outerShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (!isSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Floating Apple Music iOS 26 Liquid Glass Tab Bar with a bouncy sliding crystal lens pill.
 */
@Composable
fun LiquidGlassFloatingNavBar(
    items: List<GlassNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val haptic = LocalHapticFeedback.current
    val outerShape = RoundedCornerShape(34.dp)
    val selectedIndex = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .liquidGlass(
                shape = outerShape,
                cornerRadius = 34.dp,
                tint = Color(0xC2FFFBF6),
                bottomTint = Color(0xC4F7ECF4),
                accentHighlight = MwColors.BrandPink,
                elevation = 22.dp,
                borderWidth = 1.4.dp,
                sheenAlpha = 0.78f,
                ambientShadowAlpha = 0.17f,
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        val itemWidth = maxWidth / items.size
        val pillOffset by animateDpAsState(
            targetValue = itemWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = 380f,
            ),
            label = "navLiquidPillOffset",
        )

        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(itemWidth)
                .fillMaxHeight()
                .padding(horizontal = 2.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(28.dp),
                    cornerRadius = 28.dp,
                    tint = Color(0xF0FFEAF1),
                    bottomTint = Color(0xECEFE7FA),
                    accentHighlight = MwColors.BrandPinkDeep,
                    elevation = 6.dp,
                    borderWidth = 1.2.dp,
                    sheenAlpha = 0.84f,
                    ambientShadowAlpha = 0.11f,
                ),
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val isSelected = item.id == selectedId
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val scale by animateFloatAsState(
                    targetValue = when {
                        pressed -> 0.88f
                        isSelected -> 1.04f
                        else -> 0.98f
                    },
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "navItemScale_${item.id}",
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) MwColors.BrandPinkDeep else MwColors.BrandInkSecondary,
                    animationSpec = tween(200),
                    label = "navIconTint_${item.id}",
                )
                val labelTint by animateColorAsState(
                    targetValue = if (isSelected) MwColors.BrandInk else MwColors.BrandInkSecondary,
                    animationSpec = tween(200),
                    label = "navLabelTint_${item.id}",
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(28.dp))
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {
                                if (!isSelected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(item.id)
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = labelTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Elastic Apple Music-style fluid capsule scrubber (thickens smoothly while scrubbing + haptics).
 */
@Composable
fun AppleMusicGlassScrubber(
    progress: Float,
    onSeekStart: () -> Unit = {},
    onSeekChange: (Float) -> Unit,
    onSeekFinish: (Float) -> Unit,
    modifier: Modifier = Modifier,
    activePrimary: Color = MwColors.BrandPinkDeep,
    activeSecondary: Color = MwColors.BrandLavenderDeep,
    trackColor: Color = MwColors.BrandInk.copy(alpha = 0.14f),
) {
    val haptic = LocalHapticFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val currentOnSeekStart by rememberUpdatedState(onSeekStart)
    val currentOnSeekChange by rememberUpdatedState(onSeekChange)
    val currentOnSeekFinish by rememberUpdatedState(onSeekFinish)

    val displayed = if (isDragging) dragValue else progress.coerceIn(0f, 1f)
    val barHeight by animateDpAsState(
        targetValue = if (isDragging) 12.dp else 6.5.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "scrubberHeight",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    currentOnSeekStart()
                    currentOnSeekChange(frac)
                    currentOnSeekFinish(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isDragging = true
                        dragValue = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        currentOnSeekStart()
                        currentOnSeekChange(dragValue)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragValue = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        currentOnSeekChange(dragValue)
                    },
                    onDragEnd = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        isDragging = false
                        currentOnSeekFinish(dragValue)
                    },
                    onDragCancel = {
                        isDragging = false
                        currentOnSeekFinish(dragValue)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight),
        ) {
            val h = size.height
            val r = CornerRadius(h / 2f, h / 2f)
            drawRoundRect(
                color = trackColor,
                size = size,
                cornerRadius = r,
            )
            val fillWidth = (size.width * displayed).coerceIn(0f, size.width)
            if (fillWidth > 1f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(colors = listOf(activePrimary, activeSecondary)),
                    size = Size(fillWidth, h),
                    cornerRadius = r,
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.58f), Color.Transparent),
                        endY = h * 0.6f,
                    ),
                    size = Size(fillWidth, h * 0.58f),
                    cornerRadius = r,
                )
            }
            if (isDragging) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.78f),
                    size = size,
                    cornerRadius = r,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }
    }
}

/**
 * Compact animated equalizer indicator bars for the floating Liquid Glass MiniPlayer & active rows.
 */
@Composable
fun LiveMiniBars(
    isPlaying: Boolean,
    color: Color = MwColors.BrandPinkDeep,
    modifier: Modifier = Modifier.size(width = 14.dp, height = 14.dp),
) {
    val transition = rememberInfiniteTransition(label = "miniBars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(tween(920, easing = LinearEasing), RepeatMode.Restart),
        label = "miniBarsPhase",
    )
    Canvas(modifier = modifier) {
        val bars = 3
        val gap = 2.dp.toPx()
        val bw = ((size.width - gap * (bars - 1)) / bars).coerceAtLeast(1.5f)
        for (i in 0 until bars) {
            val factor = if (isPlaying) {
                (0.32f + 0.68f * abs(sin(phase + i * 1.1f))).coerceIn(0.24f, 1f)
            } else {
                0.28f
            }
            val bh = size.height * factor
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (bw + gap), size.height - bh),
                size = Size(bw, bh),
                cornerRadius = CornerRadius(bw / 2f, bw / 2f),
            )
        }
    }
}

/**
 * Real-time beat-synced mastering-grade spectrum visualizer with luminous specular caps.
 */
@Composable
fun BeatSpectrumVisualizer(
    isPlaying: Boolean,
    bpm: Float = 120f,
    barCount: Int = 28,
    accentPrimary: Color = MwColors.BrandPink,
    accentSecondary: Color = MwColors.BrandLavender,
    modifier: Modifier = Modifier
        .fillMaxWidth()
        .height(48.dp),
) {
    val cycleMs = (60_000f / bpm.coerceIn(60f, 180f)).toInt().coerceIn(330, 1000)
    val transition = rememberInfiniteTransition(label = "fftSpectrum")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = cycleMs * 2, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spectrumPhase",
    )

    Canvas(modifier = modifier) {
        val gap = 4.dp.toPx()
        val totalGap = gap * (barCount - 1)
        val barWidth = ((size.width - totalGap) / barCount).coerceAtLeast(2f)
        val maxH = size.height

        for (i in 0 until barCount) {
            val norm = i.toFloat() / barCount.toFloat()
            val wave = if (isPlaying) {
                val env = (0.35f + 0.65f * sin(norm * Math.PI).toFloat())
                val osc = abs(sin(phase + i * 0.55f) * 0.65f + sin(phase * 1.7f - i * 0.35f) * 0.35f)
                (0.14f + env * osc * 0.86f).coerceIn(0.12f, 1f)
            } else {
                0.12f
            }
            val barH = maxH * wave
            val topY = (maxH - barH) * 0.5f
            val x = i * (barWidth + gap)
            val color = Brush.verticalGradient(
                colors = listOf(Color.White.copy(alpha = 0.82f), accentSecondary, accentPrimary),
                startY = topY,
                endY = topY + barH,
            )
            drawRoundRect(
                brush = color,
                topLeft = Offset(x, topY),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
