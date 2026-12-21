package com.musicwallah.core.audiofx

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.common.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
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
import kotlin.math.log10
import kotlin.math.sqrt

data class AmbientNoiseSample(
    val dbSpl: Float = 38f,
    val volumeOffsetDb: Float = 0f,
    val bassBoostDb: Float = 0f,
    val permissionMissing: Boolean = false,
)

/**
 * Privacy-safe ambient noise decibel sampler (NO recording, NO disk writes, NO network transmission).
 * Samples tiny RMS energy windows into a single reused RAM scratch buffer and zeroes it immediately.
 */
@Singleton
class AmbientNoiseMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApplicationScope private val appScope: CoroutineScope,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val _sample = MutableStateFlow(AmbientNoiseSample())
    val sample: StateFlow<AmbientNoiseSample> = _sample.asStateFlow()

    private var monitorJob: Job? = null

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start(sensitivity: Float = 0.7f) {
        if (monitorJob?.isActive == true) return
        if (!hasPermission()) {
            _sample.value = AmbientNoiseSample(permissionMissing = true)
            return
        }

        monitorJob = appScope.launch(ioDispatcher) {
            val sampleRate = 16_000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(2048)

            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf,
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                runCatching { recorder?.release() }
                _sample.value = AmbientNoiseSample(permissionMissing = false)
                return@launch
            }

            val scratchBuffer = ShortArray(1024)
            var smoothedDb = 40f

            try {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(scratchBuffer, 0, scratchBuffer.size)
                    if (read > 0) {
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val norm = scratchBuffer[i] / 32768.0
                            sumSq += norm * norm
                        }
                        // Immediately scrub raw samples from RAM
                        scratchBuffer.fill(0)

                        val rms = sqrt(sumSq / read).coerceAtLeast(1e-6)
                        val dbfs = (20.0 * log10(rms)).toFloat()
                        val approxSpl = (dbfs + 94f).coerceIn(25f, 105f)
                        smoothedDb = smoothedDb * 0.72f + approxSpl * 0.28f

                        // Above ~52 dB SPL (traffic/metro/crowd), gently lift volume & low-shelf bass
                        val excess = (smoothedDb - 52f).coerceAtLeast(0f) * sensitivity.coerceIn(0.2f, 1.2f)
                        val volOffsetDb = (excess * 0.14f).coerceIn(0f, 6.0f)
                        val bassBoostDb = (excess * 0.11f).coerceIn(0f, 4.5f)
                        _sample.value = AmbientNoiseSample(
                            dbSpl = smoothedDb,
                            volumeOffsetDb = volOffsetDb,
                            bassBoostDb = bassBoostDb,
                            permissionMissing = false,
                        )
                    }
                    delay(350L)
                }
            } finally {
                scratchBuffer.fill(0)
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        _sample.value = AmbientNoiseSample()
    }
}
