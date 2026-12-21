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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

/**
 * Shared floating-chrome bottom clearance so scrollable feeds always rest cleanly
 * above the detached floating OLED glass MiniPlayer and Tab Bar.
 */
val LocalGlassBottomPadding = compositionLocalOf { 190.dp }

data class GlassNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

/**
 * True OLED (#000000) canvas with a barely-visible breathing accent mesh gradient
 * so cards feel suspended in calm atmospheric depth with zero clutter.
 */
@Composable
fun MwAtmosphereCanvas(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "oledMesh")
    val driftX by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(20_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "meshX",
    )
    val driftY by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(26_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "meshY",
    )
    val breathe by transition.animateFloat(
        initialValue = 0.065f,
        targetValue = 0.115f,
        animationSpec = infiniteRepeatable(tween(9_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "meshBreathe",
    )
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(MwColors.BrandCream),
    ) {
        val w = size.width
        val h = size.height
        // Soft breathing blush pink mist (top-left)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(MwColors.BrandPink.copy(alpha = breathe * 2.8f), Color.Transparent),
                center = Offset(w * (0.14f + 0.18f * driftX), h * (0.08f + 0.08f * driftY)),
                radius = w * 0.92f,
            ),
        )
        // Calm lavender aura (mid-right)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(MwColors.BrandLavender.copy(alpha = breathe * 2.6f), Color.Transparent),
                center = Offset(w * (0.90f - 0.16f * driftX), h * (0.42f + 0.12f * driftX)),
                radius = w * 0.90f,
            ),
        )
        // Delicate butter warmth behind bottom dock
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(MwColors.BrandButter.copy(alpha = breathe * 2.9f), Color.Transparent),
                center = Offset(w * (0.40f + 0.20f * driftY), h * 0.92f),
                radius = w * 0.85f,
            ),
        )
    }
}

/**
 * Dark frosted Liquid Glass optical surface modifier (Apple / Linear / Arc grade).
 */
fun Modifier.liquidGlass(
    shape: Shape,
    cornerRadius: Dp = 20.dp,
    tint: Color = Color(0xDCFFFBF6),
    bottomTint: Color = Color(0xD4FCE9EF),
    accentHighlight: Color = MwColors.BrandLavender,
    elevation: Dp = 14.dp,
    borderWidth: Dp = 1.25.dp,
    sheenAlpha: Float = 0.65f,
    ambientShadowAlpha: Float = 0.12f,
): Modifier = this
    .shadow(
        elevation = elevation,
        shape = shape,
        ambientColor = MwColors.BrandInk.copy(alpha = ambientShadowAlpha),
        spotColor = MwColors.BrandLavenderDeep.copy(alpha = ambientShadowAlpha * 1.2f),
    )
    .clip(shape)
    .drawWithCache {
        val radiusPx = cornerRadius.toPx().coerceAtMost(size.minDimension / 2f)
        val strokePx = borderWidth.toPx()
        val inset = strokePx / 2f

        val bodyBrush = Brush.verticalGradient(
            colors = listOf(tint, bottomTint),
        )
        val topSheenBrush = Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = sheenAlpha),
                Color.Transparent,
            ),
            startY = 0f,
            endY = size.height * 0.44f,
        )
        val rimBrush = Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.92f),
                MwColors.BrandPink.copy(alpha = 0.36f),
                accentHighlight.copy(alpha = 0.38f),
                Color.White.copy(alpha = 0.82f),
            ),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )

        onDrawBehind {
            drawRoundRect(
                brush = bodyBrush,
                cornerRadius = CornerRadius(radiusPx, radiusPx),
            )
            drawRoundRect(
                brush = topSheenBrush,
                topLeft = Offset(inset, inset),
                size = Size(
                    width = (size.width - strokePx).coerceAtLeast(0f),
                    height = (size.height * 0.44f).coerceAtLeast(0f),
                ),
                cornerRadius = CornerRadius(radiusPx, radiusPx),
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
 * Elevated #1C1C1E squircle Bento card with frosted hairline rim AND live touch border spotlight glow.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    tint: Color = Color(0xDEFFFBF6),
    borderAlpha: Float = 0.24f,
    enableSpotlight: Boolean = true,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .liquidGlass(
                shape = shape,
                cornerRadius = cornerRadius,
                tint = tint,
                bottomTint = Color(0xD8F8F0FA),
                elevation = 12.dp,
                borderWidth = 1.25.dp,
                sheenAlpha = (0.48f + borderAlpha * 0.65f).coerceIn(0.42f, 0.80f),
            )
            .then(
                if (enableSpotlight) Modifier.spotlightCard(cornerRadius = cornerRadius, accentColor = MwColors.BrandPinkDeep)
                else Modifier,
            ),
    ) {
        content()
    }
}

/**
 * Squircle pill filter chip with 0.95 spring press scale, haptic tick, and single vibrant accent.
 */
@Composable
fun LiquidGlassChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selectedPrimary: Color = MwColors.Accent,
    selectedSecondary: Color = MwColors.Accent,
) {
    val tapFeedback = rememberTapFeedback()
    val interaction = remember { MutableInteractionSource() }
    val contentTint by animateColorAsState(
        targetValue = if (selected) Color.White else MwColors.BrandInk,
        animationSpec = tween(180),
        label = "chipTextTint",
    )
    val shape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.95f)
            .then(
                if (selected) {
                    Modifier
                        .shadow(
                            elevation = 10.dp,
                            shape = shape,
                            ambientColor = selectedPrimary.copy(alpha = 0.34f),
                            spotColor = selectedSecondary.copy(alpha = 0.36f),
                        )
                        .clip(shape)
                        .background(Brush.horizontalGradient(listOf(selectedPrimary, MwColors.BrandLavenderDeep)))
                        .drawWithCache {
                            val r = size.height / 2f
                            val gloss = Brush.verticalGradient(
                                listOf(Color.White.copy(alpha = 0.36f), Color.Transparent),
                                endY = size.height * 0.54f,
                            )
                            onDrawBehind {
                                drawRoundRect(gloss, cornerRadius = CornerRadius(r, r))
                                drawRoundRect(
                                    Color.White.copy(alpha = 0.45f),
                                    cornerRadius = CornerRadius(r, r),
                                    style = Stroke(1.dp.toPx()),
                                )
                            }
                        }
                } else {
                    Modifier.liquidGlass(
                        shape = shape,
                        cornerRadius = 999.dp,
                        tint = Color(0xDEFFFBF6),
                        bottomTint = Color(0xCCFCE9EF),
                        elevation = 5.dp,
                        borderWidth = 1.1.dp,
                        sheenAlpha = 0.65f,
                        ambientShadowAlpha = 0.08f,
                    )
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    tapFeedback()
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
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentTint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Circular / squircle dark frosted icon button with 0.95 spring press scale & tactile tick.
 */
@Composable
fun LiquidGlassPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    cornerRadius: Dp = 999.dp,
    tint: Color = Color(0xE0FFFBF6),
    accentHighlight: Color = MwColors.BrandLavender,
    elevation: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val tapFeedback = rememberTapFeedback()
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .pressScale(interactionSource, pressedScale = 0.93f)
            .liquidGlass(
                shape = shape,
                cornerRadius = cornerRadius,
                tint = tint,
                bottomTint = Color(0xD8FCE9EF),
                accentHighlight = accentHighlight,
                elevation = elevation,
                borderWidth = 1.2.dp,
                sheenAlpha = 0.72f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    tapFeedback()
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Signature single-accent Play/Pause orb with tactile 0.93 spring bounce & crisp specular sheen.
 */
@Composable
fun LiquidGlassPlayOrb(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
    accentPrimary: Color = MwColors.BrandPinkDeep,
    accentSecondary: Color = MwColors.BrandLavenderDeep,
    content: @Composable BoxScope.() -> Unit,
) {
    val feedback = LocalMwFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(size)
            .pressScale(interactionSource, pressedScale = 0.92f)
            .shadow(
                elevation = 22.dp,
                shape = CircleShape,
                ambientColor = accentPrimary.copy(alpha = 0.55f),
                spotColor = accentSecondary.copy(alpha = 0.60f),
            )
            .clip(CircleShape)
            .drawWithCache {
                val radius = this.size.minDimension / 2f
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                val fillBrush = Brush.verticalGradient(
                    colors = listOf(accentPrimary, accentPrimary.copy(alpha = 0.88f)),
                )
                val glossBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f),
                        Color.White.copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                    center = Offset(this.size.width * 0.34f, this.size.height * 0.22f),
                    radius = radius * 0.88f,
                )
                onDrawBehind {
                    drawCircle(brush = fillBrush, radius = radius, center = center)
                    drawCircle(brush = glossBrush, radius = radius * 0.96f, center = center)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.38f),
                        radius = radius - 1.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.25.dp.toPx()),
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    feedback?.hapticImpact()
                    feedback?.playUiSound(UiSoundKind.POP)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Spring-sliding dark frosted segmented toggle pill.
 */
@Composable
fun LiquidGlassSegmentedCapsule(
    labels: List<String>,
    icons: List<ImageVector?> = emptyList(),
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp,
    activeColor: Color = MwColors.Accent,
) {
    if (labels.isEmpty()) return
    val tapFeedback = rememberTapFeedback()
    val outerShape = RoundedCornerShape(999.dp)
    BoxWithConstraints(
        modifier = modifier
            .height(height)
            .liquidGlass(
                shape = outerShape,
                cornerRadius = 999.dp,
                tint = Color(0xDCFFFBF6),
                bottomTint = Color(0xD4F0EAF8),
                elevation = 10.dp,
                borderWidth = 1.2.dp,
                sheenAlpha = 0.68f,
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
                    elevation = 8.dp,
                    shape = outerShape,
                    ambientColor = activeColor.copy(alpha = 0.42f),
                    spotColor = activeColor.copy(alpha = 0.45f),
                )
                .clip(outerShape)
                .background(activeColor)
                .drawWithCache {
                    val gloss = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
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
                    targetValue = if (isSelected) Color.White else MwColors.InkSecondary,
                    animationSpec = tween(180),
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
                                if (!isSelected) tapFeedback()
                                onSelect(idx)
                            },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (icon != null) {
                        Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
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
 * Floating dark frosted Tab Bar dock featuring:
 *  - Spring-sliding crystal pill lens behind active tab
 *  - Live glowing progress ring & spring bounce impact target on the Download/Vault Box icon!
 */
@Composable
fun LiquidGlassFloatingNavBar(
    items: List<GlassNavItem>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    downloadNavId: String = "vault",
    downloadProgress: Float = 0f,
    isDownloading: Boolean = false,
    downloadCompleted: Boolean = false,
    downloadBouncePulse: Int = 0,
    onDownloadTargetPositioned: (Offset) -> Unit = {},
) {
    if (items.isEmpty()) return
    val tapFeedback = rememberTapFeedback()
    val outerShape = RoundedCornerShape(28.dp)
    val selectedIndex = items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    val bounceScale = rememberDownloadBoxBounce(downloadBouncePulse)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(66.dp)
            .liquidGlass(
                shape = outerShape,
                cornerRadius = 28.dp,
                tint = Color(0xDCFFFBF6),
                bottomTint = Color(0xDCF7ECF4),
                accentHighlight = MwColors.BrandPink,
                elevation = 20.dp,
                borderWidth = 1.35.dp,
                sheenAlpha = 0.74f,
                ambientShadowAlpha = 0.16f,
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
            label = "navPillOffset",
        )

        // Luminous blush/lavender frosted sliding lens behind active tab
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(itemWidth)
                .fillMaxHeight()
                .padding(horizontal = 2.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(22.dp),
                    cornerRadius = 22.dp,
                    tint = Color(0xF0FFEAF1),
                    bottomTint = Color(0xECF0EAF8),
                    accentHighlight = MwColors.BrandPinkDeep,
                    elevation = 5.dp,
                    borderWidth = 1.2.dp,
                    sheenAlpha = 0.80f,
                    ambientShadowAlpha = 0.10f,
                ),
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val isSelected = item.id == selectedId
                val isDownloadBox = item.id == downloadNavId
                val interaction = remember { MutableInteractionSource() }
                val iconTint by animateColorAsState(
                    targetValue = when {
                        isDownloadBox && downloadCompleted -> MwColors.Success
                        isSelected -> MwColors.BrandPinkDeep
                        else -> MwColors.BrandInkSecondary
                    },
                    animationSpec = tween(220),
                    label = "navIconTint_${item.id}",
                )
                val labelTint by animateColorAsState(
                    targetValue = if (isSelected) MwColors.BrandInk else MwColors.BrandInkSecondary,
                    animationSpec = tween(220),
                    label = "navLabelTint_${item.id}",
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressScale(interaction, pressedScale = 0.92f)
                        .then(
                            if (isDownloadBox) {
                                Modifier.graphicsLayer {
                                    scaleX = bounceScale
                                    scaleY = bounceScale
                                }
                            } else {
                                Modifier
                            },
                        )
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = {
                                if (!isSelected) tapFeedback()
                                onSelect(item.id)
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .then(
                                if (isDownloadBox) {
                                    Modifier.onGloballyPositioned { coords ->
                                        val pos = coords.positionInRoot()
                                        onDownloadTargetPositioned(
                                            Offset(
                                                pos.x + coords.size.width / 2f,
                                                pos.y + coords.size.height / 2f,
                                            ),
                                        )
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        // Glowing circular progress ring around Download Box when downloading or just completed
                        if (isDownloadBox && (isDownloading || downloadCompleted)) {
                            val ringColor = if (downloadCompleted) MwColors.Success else MwColors.Accent
                            val sweep = if (downloadCompleted) 360f else (360f * downloadProgress.coerceIn(0.06f, 1f))
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stroke = 2.dp.toPx()
                                drawArc(
                                    color = ringColor.copy(alpha = 0.22f),
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    topLeft = Offset(stroke / 2f, stroke / 2f),
                                    size = Size(size.width - stroke, size.height - stroke),
                                    style = Stroke(stroke),
                                )
                                drawArc(
                                    color = ringColor,
                                    startAngle = -90f,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = Offset(stroke / 2f, stroke / 2f),
                                    size = Size(size.width - stroke, size.height - stroke),
                                    style = Stroke(stroke, cap = StrokeCap.Round),
                                )
                            }
                        }
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = iconTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = item.label,
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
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
 * Elastic Apple Music-style fluid capsule scrubber with haptics.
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
    val feedback = LocalMwFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    val currentOnSeekStart by rememberUpdatedState(onSeekStart)
    val currentOnSeekChange by rememberUpdatedState(onSeekChange)
    val currentOnSeekFinish by rememberUpdatedState(onSeekFinish)

    val displayed = if (isDragging) dragValue else progress.coerceIn(0f, 1f)
    val barHeight by animateDpAsState(
        targetValue = if (isDragging) 12.dp else 6.dp,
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
                    feedback?.hapticTick()
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    currentOnSeekStart()
                    currentOnSeekChange(frac)
                    currentOnSeekFinish(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        feedback?.hapticTick()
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
                        feedback?.hapticTick()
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
            drawRoundRect(color = trackColor, size = size, cornerRadius = r)
            val fillWidth = (size.width * displayed).coerceIn(0f, size.width)
            if (fillWidth > 1f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(colors = listOf(activePrimary, activeSecondary)),
                    size = Size(fillWidth, h),
                    cornerRadius = r,
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.48f), Color.Transparent),
                        endY = h * 0.6f,
                    ),
                    size = Size(fillWidth, h * 0.58f),
                    cornerRadius = r,
                )
            }
            if (isDragging) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.68f),
                    size = size,
                    cornerRadius = r,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
        }
    }
}

/**
 * Compact animated equalizer waveform bars for Dynamic Island, MiniPlayer & active rows.
 */
@Composable
fun LiveMiniBars(
    isPlaying: Boolean,
    color: Color = MwColors.Accent,
    modifier: Modifier = Modifier.size(width = 14.dp, height = 14.dp),
) {
    val transition = rememberInfiniteTransition(label = "miniBars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "miniBarsPhase",
    )
    Canvas(modifier = modifier) {
        val bars = 3
        val gap = 2.dp.toPx()
        val bw = ((size.width - gap * (bars - 1)) / bars).coerceAtLeast(1.5f)
        for (i in 0 until bars) {
            val factor = if (isPlaying) {
                (0.30f + 0.70f * abs(sin(phase + i * 1.1f))).coerceIn(0.24f, 1f)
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
 * Real-time beat-synced spectrum visualizer tinted cleanly with the single vibrant accent.
 */
@Composable
fun BeatSpectrumVisualizer(
    isPlaying: Boolean,
    bpm: Float = 120f,
    barCount: Int = 28,
    accentPrimary: Color = MwColors.BrandPinkDeep,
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
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(accentSecondary.copy(alpha = 0.82f), accentPrimary),
                    startY = topY,
                    endY = topY + barH,
                ),
                topLeft = Offset(x, topY),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
