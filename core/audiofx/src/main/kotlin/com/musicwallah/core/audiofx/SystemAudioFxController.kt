package com.musicwallah.core.audiofx

import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Safely manages Android platform LoudnessEnhancer & BassBoost bound to ExoPlayer's audioSessionId.
 */
@Singleton
class SystemAudioFxController @Inject constructor() {

    private var boundSessionId: Int = 0
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var bassBoost: BassBoost? = null

    private var currentLoudnessMb: Int = 0
    private var currentBassStrength: Int = 0

    @Synchronized
    fun bindAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == boundSessionId) return
        releaseEffects()
        boundSessionId = audioSessionId

        loudnessEnhancer = runCatching {
            LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(currentLoudnessMb.coerceIn(0, 1500))
                enabled = currentLoudnessMb > 0
            }
        }.getOrNull()

        bassBoost = runCatching {
            BassBoost(0, audioSessionId).apply {
                if (strengthSupported) {
                    setStrength(currentBassStrength.toShort().coerceIn(0, 1000))
                }
                enabled = currentBassStrength > 0
            }
        }.getOrNull()
    }

    @Synchronized
    fun setLoudnessGainMb(gainMb: Int) {
        currentLoudnessMb = gainMb.coerceIn(0, 1500)
        runCatching {
            loudnessEnhancer?.setTargetGain(currentLoudnessMb)
            loudnessEnhancer?.enabled = currentLoudnessMb > 0
        }
    }

    @Synchronized
    fun setBassBoostStrength(strength: Int) {
        currentBassStrength = strength.coerceIn(0, 1000)
        runCatching {
            bassBoost?.let { bb ->
                if (bb.strengthSupported) bb.setStrength(currentBassStrength.toShort())
                bb.enabled = currentBassStrength > 0
            }
        }
    }

    @Synchronized
    fun releaseEffects() {
        runCatching { loudnessEnhancer?.release() }
        runCatching { bassBoost?.release() }
        loudnessEnhancer = null
        bassBoost = null
        boundSessionId = 0
    }
}
