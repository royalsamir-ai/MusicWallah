package com.musicwallah.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

/**
 * Liquid Glass translucent container used across Phase 6 Now Playing styles & overlays.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    tint: Color = Color(0xEBFFFBF6),
    borderAlpha: Float = 0.16f,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = tint,
        border = BorderStroke(
            width = 1.5.dp,
            brush = Brush.verticalGradient(
                colors = listOf(
                    MwColors.BrandInk.copy(alpha = borderAlpha),
                    MwColors.BrandLavender.copy(alpha = borderAlpha * 1.4f),
                ),
            ),
        ),
        content = content,
    )
}

/**
 * Real-time beat-synced spectrum visualizer animated by active BPM & playing state.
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
            val color = Brush.verticalGradient(colors = listOf(accentSecondary, accentPrimary))
            drawRoundRect(
                brush = color,
                topLeft = Offset(i * (barWidth + gap), topY),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
