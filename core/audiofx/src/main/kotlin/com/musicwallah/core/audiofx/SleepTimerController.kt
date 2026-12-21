package com.musicwallah.core.audiofx

import com.musicwallah.core.common.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.cos

data class SleepTimerSnapshot(
    val active: Boolean = false,
    val remainingMs: Long = 0L,
    val volumeMultiplier: Float = 1.0f,
    val isFadingOut: Boolean = false,
)

@Singleton
class SleepTimerController @Inject constructor(
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val _state = MutableStateFlow(SleepTimerSnapshot())
    val state: StateFlow<SleepTimerSnapshot> = _state.asStateFlow()

    private var timerJob: Job? = null

    fun start(durationMinutes: Int, fadeOutSeconds: Int = 15, onTimerExpired: () -> Unit) {
        cancel()
        if (durationMinutes <= 0) return

        val totalMs = durationMinutes * 60_000L
        val fadeMs = (fadeOutSeconds.coerceIn(5, 60) * 1000L).coerceAtMost(totalMs)
        val deadlineMs = System.currentTimeMillis() + totalMs

        timerJob = appScope.launch {
            while (isActive) {
                val remaining = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)
                if (remaining <= 0L) {
                    onTimerExpired()
                    // Reset multiplier immediately after pausing so next manual play starts at full volume
                    _state.value = SleepTimerSnapshot(active = false, remainingMs = 0L, volumeMultiplier = 1.0f, isFadingOut = false)
                    break
                }
                val isFading = remaining <= fadeMs
                val mult = if (isFading) {
                    val t = remaining.toFloat() / fadeMs.toFloat() // 1 -> 0
                    (0.5f - 0.5f * cos(t * PI).toFloat()).coerceIn(0.02f, 1.0f)
                } else {
                    1.0f
                }
                _state.value = SleepTimerSnapshot(
                    active = true,
                    remainingMs = remaining,
                    volumeMultiplier = mult,
                    isFadingOut = isFading,
                )
                delay(200L)
            }
        }
    }

    fun cancel() {
        timerJob?.cancel()
        timerJob = null
        _state.value = SleepTimerSnapshot()
    }
}
