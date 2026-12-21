package com.musicwallah.core.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.musicwallah.core.audiofx.DspParamsSnapshot
import com.musicwallah.core.audiofx.MusicWallahDspAudioProcessor
import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.common.MainDispatcher
import com.musicwallah.core.model.DeckFilterMode
import com.musicwallah.core.model.LiveMashupState
import com.musicwallah.core.model.MashupDeckState
import com.musicwallah.core.model.PlaybackMode
import com.musicwallah.core.model.Track
import com.musicwallah.core.player.PlayerConstants.toMediaItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dual-Deck Live Mashup Engine using two independent synchronized ExoPlayer instances,
 * each wired with its own real-time MusicWallahDspAudioProcessor:
 *   - Load vocals of Track A (VOCALS_ONLY) live over beats of Track B (BEAT_ONLY).
 *   - Real-time BPM/tempo sync, pitch adjustment, ±50ms beat nudge, and equal-power crossfader.
 */
@OptIn(UnstableApi::class)
@Singleton
class DualDeckMashupEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaSourceFactory: MusicWallahMediaSourceFactory,
    @ApplicationScope private val appScope: CoroutineScope,
    @MainDispatcher private val mainDispatcher: CoroutineDispatcher,
) {
    private val _state = MutableStateFlow(LiveMashupState())
    val state: StateFlow<LiveMashupState> = _state.asStateFlow()

    private var playerA: ExoPlayer? = null
    private var playerB: ExoPlayer? = null
    private var dspA: MusicWallahDspAudioProcessor? = null
    private var dspB: MusicWallahDspAudioProcessor? = null
    private var tickerJob: Job? = null

    private fun ensurePlayers() {
        if (playerA != null && playerB != null) return
        val procA = MusicWallahDspAudioProcessor().apply {
            updateParams(DspParamsSnapshot(eqEnabled = false, deckFilterMode = _state.value.deckA.filterMode))
        }
        val procB = MusicWallahDspAudioProcessor().apply {
            updateParams(DspParamsSnapshot(eqEnabled = false, deckFilterMode = _state.value.deckB.filterMode))
        }
        dspA = procA
        dspB = procB

        playerA = buildDeckPlayer(procA, isDeckA = true)
        playerB = buildDeckPlayer(procB, isDeckA = false)
        applyCrossfaderVolumes()
        startTicker()
    }

    private fun buildDeckPlayer(processor: MusicWallahDspAudioProcessor, isDeckA: Boolean): ExoPlayer {
        val renderersFactory = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                ctx: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(ctx)
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(processor))
                .build()
        }

        // Disable automatic competing focus on deck B so both decks play simultaneously!
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        return ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(attrs, /* handleAudioFocus = */ isDeckA)
            .setHandleAudioBecomingNoisy(isDeckA)
            .build()
            .apply {
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        updateDeck(isDeckA) { it.copy(isPlaying = isPlaying) }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        updateDeck(isDeckA) { it.copy(isBuffering = playbackState == Player.STATE_BUFFERING) }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        updateDeck(isDeckA) {
                            it.copy(isBuffering = false, errorMessage = error.localizedMessage ?: "Deck stream error")
                        }
                    }
                })
            }
    }

    fun loadTrack(isDeckA: Boolean, track: Track, autoPlay: Boolean = false) {
        appScope.launch(mainDispatcher) {
            ensurePlayers()
            val player = if (isDeckA) playerA else playerB
            updateDeck(isDeckA) {
                it.copy(track = track, durationMs = track.durationMs, positionMs = 0L, isBuffering = true, errorMessage = null)
            }
            player?.apply {
                setMediaItem(track.toMediaItem(PlaybackMode.AUDIO_ONLY))
                prepare()
                playWhenReady = autoPlay
            }
            applyCrossfaderVolumes()
        }
    }

    fun togglePlayPause(isDeckA: Boolean) {
        appScope.launch(mainDispatcher) {
            ensurePlayers()
            val player = if (isDeckA) playerA else playerB
            player?.let { if (it.isPlaying) it.pause() else it.play() }
        }
    }

    fun playBothSynced() {
        appScope.launch(mainDispatcher) {
            ensurePlayers()
            if (_state.value.syncEnabled) syncBpmNow()
            playerA?.play()
            playerB?.play()
        }
    }

    fun pauseBoth() {
        appScope.launch(mainDispatcher) {
            playerA?.pause()
            playerB?.pause()
        }
    }

    fun seekTo(isDeckA: Boolean, positionMs: Long) {
        appScope.launch(mainDispatcher) {
            val player = if (isDeckA) playerA else playerB
            player?.seekTo(positionMs.coerceAtLeast(0L))
            updateDeck(isDeckA) { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
        }
    }

    fun nudgeBeat(isDeckA: Boolean, deltaMs: Long) {
        appScope.launch(mainDispatcher) {
            val player = (if (isDeckA) playerA else playerB) ?: return@launch
            val target = (player.currentPosition + deltaMs).coerceAtLeast(0L)
            player.seekTo(target)
        }
    }

    fun setFilterMode(isDeckA: Boolean, mode: DeckFilterMode) {
        updateDeck(isDeckA) { it.copy(filterMode = mode) }
        val proc = if (isDeckA) dspA else dspB
        proc?.updateParams(DspParamsSnapshot(eqEnabled = false, deckFilterMode = mode))
    }

    fun setDeckVolume(isDeckA: Boolean, volume: Float) {
        updateDeck(isDeckA) { it.copy(volume = volume.coerceIn(0f, 1f)) }
        appScope.launch(mainDispatcher) { applyCrossfaderVolumes() }
    }

    fun setCrossfader(value: Float) {
        _state.update { it.copy(crossfader = value.coerceIn(-1f, 1f)) }
        appScope.launch(mainDispatcher) { applyCrossfaderVolumes() }
    }

    fun setSpeedAndPitch(isDeckA: Boolean, speed: Float, pitch: Float? = null) {
        val clampedSpeed = speed.coerceIn(0.6f, 1.6f)
        val clampedPitch = (pitch ?: (if (isDeckA) _state.value.deckA.pitchFactor else _state.value.deckB.pitchFactor)).coerceIn(0.75f, 1.35f)
        updateDeck(isDeckA) { it.copy(playbackSpeed = clampedSpeed, pitchFactor = clampedPitch) }
        appScope.launch(mainDispatcher) {
            val player = if (isDeckA) playerA else playerB
            player?.playbackParameters = PlaybackParameters(clampedSpeed, clampedPitch)
        }
    }

    fun setSyncEnabled(enabled: Boolean, masterIsA: Boolean = true) {
        _state.update { it.copy(syncEnabled = enabled, masterDeckIsA = masterIsA) }
        if (enabled) syncBpmNow()
    }

    fun syncBpmNow() {
        val s = _state.value
        val masterBpm = (if (s.masterDeckIsA) s.deckA.estimatedBpm else s.deckB.estimatedBpm).coerceIn(65f, 185f)
        val slaveIsA = !s.masterDeckIsA
        val slaveBpm = (if (slaveIsA) s.deckA.estimatedBpm else s.deckB.estimatedBpm).coerceIn(65f, 185f)
        val ratio = (masterBpm / slaveBpm).coerceIn(0.75f, 1.35f)
        setSpeedAndPitch(isDeckA = slaveIsA, speed = ratio, pitch = 1.0f)
    }

    private fun applyCrossfaderVolumes() {
        val s = _state.value
        // Equal-power cosine crossfader: -1 -> A=1,B=0 | 0 -> A=0.71,B=0.71 | +1 -> A=0,B=1
        val t = (s.crossfader + 1f) * 0.5f // 0..1
        val gainA = cos(t * (PI * 0.5)).toFloat().coerceIn(0f, 1f)
        val gainB = sin(t * (PI * 0.5)).toFloat().coerceIn(0f, 1f)
        playerA?.volume = (s.deckA.volume * gainA).coerceIn(0f, 1f)
        playerB?.volume = (s.deckB.volume * gainB).coerceIn(0f, 1f)
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = appScope.launch {
            while (isActive) {
                withContext(mainDispatcher) {
                    val pa = playerA
                    val pb = playerB
                    val bpmA = dspA?.estimatedBpm ?: _state.value.deckA.estimatedBpm
                    val bpmB = dspB?.estimatedBpm ?: _state.value.deckB.estimatedBpm
                    if (pa != null && _state.value.deckA.track != null) {
                        updateDeck(true) {
                            it.copy(
                                positionMs = pa.currentPosition.coerceAtLeast(0L),
                                durationMs = pa.duration.takeIf { d -> d > 0L } ?: it.durationMs,
                                estimatedBpm = bpmA,
                            )
                        }
                    }
                    if (pb != null && _state.value.deckB.track != null) {
                        updateDeck(false) {
                            it.copy(
                                positionMs = pb.currentPosition.coerceAtLeast(0L),
                                durationMs = pb.duration.takeIf { d -> d > 0L } ?: it.durationMs,
                                estimatedBpm = bpmB,
                            )
                        }
                    }
                }
                delay(200L)
            }
        }
    }

    private fun updateDeck(isDeckA: Boolean, transform: (MashupDeckState) -> MashupDeckState) {
        _state.update { cur ->
            if (isDeckA) cur.copy(deckA = transform(cur.deckA)) else cur.copy(deckB = transform(cur.deckB))
        }
    }

    fun release() {
        tickerJob?.cancel()
        tickerJob = null
        appScope.launch(mainDispatcher) {
            playerA?.release(); playerA = null
            playerB?.release(); playerB = null
            dspA = null; dspB = null
        }
    }
}
