package com.musicwallah.core.player

import com.musicwallah.core.audiofx.AmbientNoiseMonitor
import com.musicwallah.core.audiofx.AudioFxPreferencesStore
import com.musicwallah.core.audiofx.AutoEqRepository
import com.musicwallah.core.audiofx.SleepTimerController
import com.musicwallah.core.audiofx.SystemAudioFxController
import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.model.AudioFxRuntimeState
import com.musicwallah.core.model.AudioFxSettings
import com.musicwallah.core.model.AutoEqProfile
import com.musicwallah.core.model.RemixPreset
import com.musicwallah.core.model.SponsorSegment
import com.musicwallah.core.model.VocalMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shared singleton reactive coordinator bridging Studio UI, PlaybackController,
 * and MusicWallahPlaybackService's Dual-Player DSP engine.
 */
@Singleton
class AudioFxEngineController @Inject constructor(
    private val prefsStore: AudioFxPreferencesStore,
    private val autoEqRepository: AutoEqRepository,
    private val systemAudioFx: SystemAudioFxController,
    private val sleepTimer: SleepTimerController,
    private val ambientNoiseMonitor: AmbientNoiseMonitor,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val _ephemeral = MutableStateFlow(EphemeralFxState())
    private var sleepExpireCallback: (() -> Unit)? = null

    val runtimeState: StateFlow<AudioFxRuntimeState> = combine(
        prefsStore.settings,
        sleepTimer.state,
        ambientNoiseMonitor.sample,
        _ephemeral,
    ) { settings, timer, noise, eph ->
        AudioFxRuntimeState(
            settings = settings,
            sleepTimerRemainingMs = timer.remainingMs,
            sleepTimerActive = timer.active,
            isFadingOutForSleep = timer.isFadingOut,
            ambientDbSpl = noise.dbSpl,
            ambientNoiseOffsetDb = if (settings.noiseAdaptiveEnabled) noise.volumeOffsetDb else 0f,
            ambientBassBoostDb = if (settings.noiseAdaptiveEnabled) noise.bassBoostDb else 0f,
            micPermissionRequired = noise.permissionMissing,
            lastSkippedLabel = eph.lastSkippedLabel,
            activeSponsorSegments = eph.sponsorSegments,
            estimatedBpm = eph.estimatedBpm,
            isCrossfading = eph.isCrossfading,
        )
    }.stateIn(appScope, SharingStarted.Eagerly, AudioFxRuntimeState())

    init {
        appScope.launch {
            prefsStore.settings.collect { s ->
                systemAudioFx.setLoudnessGainMb(s.loudnessGainMb)
                systemAudioFx.setBassBoostStrength(s.bassBoostStrength)
                if (s.noiseAdaptiveEnabled) {
                    ambientNoiseMonitor.start(s.noiseAdaptiveSensitivity)
                } else {
                    ambientNoiseMonitor.stop()
                }
            }
        }
    }

    fun registerSleepExpireCallback(cb: () -> Unit) {
        sleepExpireCallback = cb
    }

    fun currentSleepVolumeMultiplier(): Float = sleepTimer.state.value.volumeMultiplier

    fun publishSponsorSegments(segments: List<SponsorSegment>) {
        _ephemeral.update { it.copy(sponsorSegments = segments, lastSkippedLabel = null) }
    }

    fun publishSkippedLabel(label: String?) {
        _ephemeral.update { it.copy(lastSkippedLabel = label) }
    }

    fun publishTelemetry(bpm: Float, isCrossfading: Boolean) {
        _ephemeral.update { it.copy(estimatedBpm = bpm, isCrossfading = isCrossfading) }
    }

    fun setEqEnabled(enabled: Boolean) {
        appScope.launch { prefsStore.update { it.copy(eqEnabled = enabled) } }
    }

    fun setEqBand(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0..9) return
        val clamped = gainDb.coerceIn(-12f, 12f)
        appScope.launch {
            prefsStore.update { current ->
                val list = current.eqGainsDb.toMutableList().apply {
                    while (size < 10) add(0f)
                    this[bandIndex] = clamped
                }
                current.copy(eqGainsDb = list, activeAutoEqName = null)
            }
        }
    }

    fun resetEqFlat() {
        appScope.launch {
            prefsStore.update { it.copy(eqGainsDb = List(10) { 0f }, preampDb = 0f, activeAutoEqName = null) }
        }
    }

    fun applyAutoEqProfile(profile: AutoEqProfile) {
        appScope.launch {
            val resolved = autoEqRepository.fetchAndResolveProfile(profile).getOrNull() ?: profile
            val bands = if (resolved.tenBandGainsDb.size == 10) resolved.tenBandGainsDb else List(10) { 0f }
            prefsStore.update {
                it.copy(
                    eqEnabled = true,
                    eqGainsDb = bands,
                    preampDb = resolved.preampDb.coerceIn(-12f, 6f),
                    activeAutoEqName = resolved.name,
                )
            }
        }
    }

    fun setPreampDb(preampDb: Float) {
        appScope.launch { prefsStore.update { it.copy(preampDb = preampDb.coerceIn(-12f, 6f)) } }
    }

    fun setSpatial8d(enabled: Boolean, orbitHz: Float? = null) {
        appScope.launch {
            prefsStore.update {
                it.copy(
                    spatial8dEnabled = enabled,
                    spatial8dOrbitHz = (orbitHz ?: it.spatial8dOrbitHz).coerceIn(0.05f, 0.4f),
                )
            }
        }
    }

    fun setLoudnessGainMb(gainMb: Int) {
        appScope.launch { prefsStore.update { it.copy(loudnessGainMb = gainMb.coerceIn(0, 1500)) } }
    }

    fun setBassBoostStrength(strength: Int) {
        appScope.launch { prefsStore.update { it.copy(bassBoostStrength = strength.coerceIn(0, 1000)) } }
    }

    fun applyRemixPreset(preset: RemixPreset) {
        appScope.launch {
            prefsStore.update {
                it.copy(
                    remixPreset = preset,
                    playbackSpeed = preset.speed,
                    playbackPitch = preset.pitch,
                    reverbMix = preset.reverbMix,
                    vocalMode = preset.vocalMode,
                )
            }
        }
    }

    fun setCustomDsp(speed: Float, pitch: Float, reverbMix: Float, vocalMode: VocalMode, vocalStrength: Float) {
        appScope.launch {
            prefsStore.update {
                it.copy(
                    remixPreset = RemixPreset.CUSTOM,
                    playbackSpeed = speed.coerceIn(0.5f, 2.0f),
                    playbackPitch = pitch.coerceIn(0.5f, 2.0f),
                    reverbMix = reverbMix.coerceIn(0f, 0.75f),
                    vocalMode = vocalMode,
                    vocalStrength = vocalStrength.coerceIn(0f, 1f),
                )
            }
        }
    }

    fun setCrossfade(durationSec: Int, autoMixEnabled: Boolean? = null) {
        appScope.launch {
            prefsStore.update {
                it.copy(
                    crossfadeDurationSec = durationSec.coerceIn(0, 15),
                    autoMixEnabled = autoMixEnabled ?: it.autoMixEnabled,
                )
            }
        }
    }

    fun setSleepTimerFadeOutSec(seconds: Int) {
        appScope.launch { prefsStore.update { it.copy(sleepTimerFadeOutSec = seconds.coerceIn(5, 45)) } }
    }

    fun startSleepTimer(minutes: Int) {
        if (minutes <= 0) {
            sleepTimer.cancel()
            return
        }
        val fadeSec = runtimeState.value.settings.sleepTimerFadeOutSec
        sleepTimer.start(minutes, fadeSec) {
            sleepExpireCallback?.invoke()
        }
    }

    fun cancelSleepTimer() = sleepTimer.cancel()

    fun setSponsorBlockEnabled(enabled: Boolean) {
        appScope.launch { prefsStore.update { it.copy(sponsorBlockEnabled = enabled) } }
    }

    fun toggleSponsorCategory(category: String) {
        appScope.launch {
            prefsStore.update { cur ->
                val next = cur.sponsorCategories.toMutableSet()
                if (!next.add(category)) next.remove(category)
                cur.copy(sponsorCategories = next)
            }
        }
    }

    fun setNoiseAdaptive(enabled: Boolean, sensitivity: Float? = null) {
        appScope.launch {
            prefsStore.update {
                it.copy(
                    noiseAdaptiveEnabled = enabled,
                    noiseAdaptiveSensitivity = (sensitivity ?: it.noiseAdaptiveSensitivity).coerceIn(0.2f, 1.2f),
                )
            }
        }
    }

    fun retryNoiseAdaptiveAfterPermission() {
        if (ambientNoiseMonitor.hasPermission()) {
            ambientNoiseMonitor.start(runtimeState.value.settings.noiseAdaptiveSensitivity)
        }
    }

    private data class EphemeralFxState(
        val sponsorSegments: List<SponsorSegment> = emptyList(),
        val lastSkippedLabel: String? = null,
        val estimatedBpm: Float = 0f,
        val isCrossfading: Boolean = false,
    )
}
