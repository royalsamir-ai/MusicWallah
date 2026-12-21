package com.musicwallah.core.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

enum class UiSoundKind {
    TAP,
    WHOOSH,
    POP,
    SUCCESS,
}

/**
 * Ultra-lightweight tactile feedback engine providing subtle native haptics
 * (VibrationEffect on API 26+, graceful fallback) and zero-bloat synthesized
 * futuristic UI sound micro-effects with a persisted mute toggle.
 */
@Stable
class MwFeedbackController(private val context: Context) {
    private val prefs = context.getSharedPreferences("mw_tactile_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    var hapticsEnabled by mutableStateOf(prefs.getBoolean(KEY_HAPTICS, true))
        private set

    var soundEnabled by mutableStateOf(prefs.getBoolean(KEY_SOUND, false))
        private set

    private val vibrator: Vibrator? by lazy {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()
    }

    private val pcmCache: Map<UiSoundKind, ShortArray> by lazy {
        mapOf(
            UiSoundKind.TAP to synthesizeSweep(startHz = 560.0, endHz = 720.0, durationMs = 26, peak = 0.08),
            UiSoundKind.POP to synthesizeSweep(startHz = 420.0, endHz = 880.0, durationMs = 46, peak = 0.11),
            UiSoundKind.WHOOSH to synthesizeSweep(startHz = 320.0, endHz = 1120.0, durationMs = 88, peak = 0.07),
            UiSoundKind.SUCCESS to synthesizeChime(),
        )
    }

    fun updateHapticsEnabled(enabled: Boolean) {
        hapticsEnabled = enabled
        prefs.edit().putBoolean(KEY_HAPTICS, enabled).apply()
        if (enabled) hapticTick()
    }

    fun updateSoundEnabled(enabled: Boolean) {
        soundEnabled = enabled
        prefs.edit().putBoolean(KEY_SOUND, enabled).apply()
        if (enabled) playUiSound(UiSoundKind.POP)
    }

    fun hapticTick() {
        if (!hapticsEnabled) return
        runCatching {
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            } else {
                v.vibrate(VibrationEffect.createOneShot(10L, 64))
            }
        }
    }

    fun hapticImpact() {
        if (!hapticsEnabled) return
        runCatching {
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK))
            } else {
                v.vibrate(VibrationEffect.createOneShot(16L, 128))
            }
        }
    }

    fun hapticSuccess() {
        if (!hapticsEnabled) return
        runCatching {
            val v = vibrator ?: return
            if (!v.hasVibrator()) return
            v.vibrate(
                VibrationEffect.createWaveform(
                    longArrayOf(0L, 14L, 48L, 22L),
                    intArrayOf(0, 96, 0, 160),
                    -1,
                ),
            )
        }
    }

    fun playUiSound(kind: UiSoundKind) {
        if (!soundEnabled) return
        scope.launch {
            runCatching {
                val samples = pcmCache[kind] ?: return@launch
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                val bufBytes = maxOf(minBuf, samples.size * 2)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(bufBytes)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                Thread.sleep(((samples.size * 1000L) / SAMPLE_RATE) + 30L)
                track.stop()
                track.release()
            }
        }
    }

    fun release() {
        // Static short-lived AudioTracks clean up immediately after play
    }

    private fun synthesizeSweep(
        startHz: Double,
        endHz: Double,
        durationMs: Int,
        peak: Double,
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs) / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count.coerceAtLeast(1)
            val freq = startHz + (endHz - startHz) * t
            phase += (2.0 * PI * freq) / SAMPLE_RATE
            val window = sin(PI * t) // Smooth Hanning-like zero-click envelope
            val sample = sin(phase) * window * peak
            out[i] = (sample * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun synthesizeChime(): ShortArray {
        val a = synthesizeSweep(659.25, 659.25, 48, 0.09)
        val gap = ShortArray((SAMPLE_RATE * 20) / 1000)
        val b = synthesizeSweep(987.77, 1174.66, 92, 0.11)
        return a + gap + b
    }

    private companion object {
        const val SAMPLE_RATE = 22_050
        const val KEY_HAPTICS = "haptics_enabled"
        const val KEY_SOUND = "ui_sound_enabled"
    }
}

val LocalMwFeedback = compositionLocalOf<MwFeedbackController?> { null }

@Composable
fun rememberMwFeedbackController(context: Context): MwFeedbackController {
    val controller = remember(context.applicationContext) {
        MwFeedbackController(context.applicationContext)
    }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}

/**
 * Tactile 0.95 spring press scale micro-interaction modifier.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.95f,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "mwPressScale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Interactive Linear/Arc-style ambient border spotlight & surface glow that tracks
 * live touch / drag coordinates smoothly without stealing child click or scroll events.
 */
fun Modifier.spotlightCard(
    cornerRadius: Dp = 22.dp,
    accentColor: Color = MwColors.Accent,
    glowRadiusDp: Dp = 150.dp,
    borderWidth: Dp = 1.25.dp,
): Modifier = composed {
    var touchPos by remember { mutableStateOf(Offset.Unspecified) }
    var isActive by remember { mutableStateOf(false) }
    val alpha by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = tween(durationMillis = if (isActive) 140 else 420),
        label = "spotlightAlpha",
    )
    val lastPos = remember { mutableStateOf(Offset.Zero) }
    if (touchPos != Offset.Unspecified) lastPos.value = touchPos

    this
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touchPos = down.position
                isActive = true
                try {
                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        touchPos = change.position
                    }
                } finally {
                    isActive = false
                }
            }
        }
        .drawWithContent {
            drawContent()
            if (alpha > 0.01f) {
                val r = cornerRadius.toPx()
                val glowR = glowRadiusDp.toPx()
                val center = lastPos.value
                // Soft inner ambient light wash following finger
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.14f * alpha),
                            Color.White.copy(alpha = 0.04f * alpha),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = glowR,
                    ),
                    cornerRadius = CornerRadius(r, r),
                )
                // Luminous reactive border spotlight around exact touch edge
                drawRoundRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.85f * alpha),
                            accentColor.copy(alpha = 0.85f * alpha),
                            Color.Transparent,
                        ),
                        center = center,
                        radius = glowR * 0.92f,
                    ),
                    cornerRadius = CornerRadius(r, r),
                    style = Stroke(width = borderWidth.toPx()),
                )
            }
        }
}

/**
 * Helper to trigger haptic tick + optional soft UI tap consistently on clicks.
 */
@Composable
fun rememberTapFeedback(): () -> Unit {
    val controller = LocalMwFeedback.current
    val composeHaptic = LocalHapticFeedback.current
    return remember(controller, composeHaptic) {
        {
            if (controller != null) {
                controller.hapticTick()
                controller.playUiSound(UiSoundKind.TAP)
            } else {
                composeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }
}
