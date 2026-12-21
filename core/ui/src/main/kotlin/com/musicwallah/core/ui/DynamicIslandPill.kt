package com.musicwallah.core.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlin.math.sin

private enum class IslandMode {
    IDLE,
    COMPLETED,
    DOWNLOADING,
    PLAYING,
}

/**
 * Glossy Berry-Navy Dynamic Island "Smart Floating Pill" matched to the exact
 * outline ink (#252A45) and bow pink (#ED9BB0 / #D86B8B) of the Music Wallah logo.
 *
 * - Completely hidden when idle for zero clutter.
 * - Shows live pink audio waveforms when playing or a glowing sine wave when downloading.
 * - Flashes emerald green "Done ✓" glow when a download completes before collapsing away.
 */
@Composable
fun DynamicIslandPill(
    isPlaying: Boolean,
    isBuffering: Boolean,
    trackTitle: String?,
    artworkUrl: String?,
    activeDownloadCount: Int,
    downloadProgress: Float,
    downloadTitle: String?,
    completedTitle: String?,
    onOpenPlayer: () -> Unit,
    onOpenVault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mode = when {
        !completedTitle.isNullOrBlank() -> IslandMode.COMPLETED
        activeDownloadCount > 0 -> IslandMode.DOWNLOADING
        (isPlaying || isBuffering) && !trackTitle.isNullOrBlank() -> IslandMode.PLAYING
        else -> IslandMode.IDLE
    }

    val isVisible = mode != IslandMode.IDLE
    val borderGlow by animateColorAsState(
        targetValue = when (mode) {
            IslandMode.COMPLETED -> Color(0xCC22C55E)
            IslandMode.DOWNLOADING -> MwColors.BrandPink.copy(alpha = 0.85f)
            else -> MwColors.BrandLavender.copy(alpha = 0.42f)
        },
        animationSpec = tween(320),
        label = "islandBorderGlow",
    )
    val shadowGlow by animateColorAsState(
        targetValue = when (mode) {
            IslandMode.COMPLETED -> Color(0x8822C55E)
            IslandMode.DOWNLOADING -> MwColors.BrandPinkDeep.copy(alpha = 0.45f)
            else -> MwColors.BrandInk.copy(alpha = 0.36f)
        },
        animationSpec = tween(320),
        label = "islandShadowGlow",
    )

    val tapFeedback = rememberTapFeedback()
    val interaction = remember { MutableInteractionSource() }

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInVertically(
            initialOffsetY = { -it },
            animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        ) + scaleIn(
            initialScale = 0.65f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        ) + fadeIn(tween(180)),
        exit = slideOutVertically(
            targetOffsetY = { -it },
            animationSpec = tween(260),
        ) + scaleOut(targetScale = 0.72f, animationSpec = tween(220)) + fadeOut(tween(180)),
        modifier = modifier,
    ) {
        val pillShape = RoundedCornerShape(999.dp)
        Box(
            modifier = Modifier
                .pressScale(interaction, pressedScale = 0.94f)
                .shadow(
                    elevation = 18.dp,
                    shape = pillShape,
                    ambientColor = shadowGlow,
                    spotColor = shadowGlow,
                )
                .clip(pillShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF2D3354), MwColors.IslandSurface),
                    ),
                )
                .border(width = 1.25.dp, color = borderGlow, shape = pillShape)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = {
                        tapFeedback()
                        when (mode) {
                            IslandMode.DOWNLOADING, IslandMode.COMPLETED -> onOpenVault()
                            IslandMode.PLAYING -> onOpenPlayer()
                            IslandMode.IDLE -> Unit
                        }
                    },
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    (fadeIn(tween(200)) + scaleIn(initialScale = 0.88f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)))
                        .togetherWith(fadeOut(tween(150)) + scaleOut(targetScale = 0.92f))
                },
                label = "islandModeContent",
            ) { current ->
                when (current) {
                    IslandMode.COMPLETED -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Done",
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Done ✓",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF4ADE80),
                                maxLines = 1,
                            )
                            if (!completedTitle.isNullOrBlank()) {
                                Text(
                                    text = completedTitle,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFFEAEAF5),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 120.dp),
                                )
                            }
                        }
                    }

                    IslandMode.DOWNLOADING -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(20.dp)) {
                                Canvas(modifier = Modifier.size(20.dp)) {
                                    val stroke = 2.2.dp.toPx()
                                    drawArc(
                                        color = Color.White.copy(alpha = 0.18f),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        topLeft = Offset(stroke / 2f, stroke / 2f),
                                        size = Size(size.width - stroke, size.height - stroke),
                                        style = Stroke(width = stroke),
                                    )
                                    drawArc(
                                        color = MwColors.BrandPink,
                                        startAngle = -90f,
                                        sweepAngle = 360f * downloadProgress.coerceIn(0.05f, 1f),
                                        useCenter = false,
                                        topLeft = Offset(stroke / 2f, stroke / 2f),
                                        size = Size(size.width - stroke, size.height - stroke),
                                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                                    )
                                }
                                Icon(
                                    Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                            Text(
                                text = downloadTitle?.take(14) ?: "Saving…",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            GlowingProgressWave(
                                progress = downloadProgress,
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(14.dp),
                            )
                            Text(
                                text = "${(downloadProgress * 100f).toInt()}%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = MwColors.BrandPink,
                            )
                        }
                    }

                    IslandMode.PLAYING -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (!artworkUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = artworkUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, MwColors.BrandPink.copy(alpha = 0.55f), CircleShape),
                                )
                            }
                            Text(
                                text = trackTitle.orEmpty(),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 126.dp),
                            )
                            LiveMiniBars(
                                isPlaying = isPlaying,
                                color = MwColors.BrandPink,
                                modifier = Modifier.size(width = 16.dp, height = 13.dp),
                            )
                        }
                    }

                    IslandMode.IDLE -> Spacer(Modifier.size(0.dp))
                }
            }
        }
    }
}

@Composable
private fun GlowingProgressWave(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "islandWave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "islandWavePhase",
    )
    Canvas(modifier = modifier) {
        val midY = size.height / 2f
        val path = Path()
        val fillW = (size.width * progress.coerceIn(0.1f, 1f))
        val steps = 16
        for (i in 0..steps) {
            val x = (i.toFloat() / steps) * size.width
            val amp = if (x <= fillW) 4.2.dp.toPx() else 1.2.dp.toPx()
            val y = midY + sin(phase + i * 0.65f) * amp
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                listOf(MwColors.BrandPink, MwColors.BrandButter, Color.White.copy(alpha = 0.25f)),
            ),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}
