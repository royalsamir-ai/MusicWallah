package com.musicwallah.core.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.musicwallah.core.audiofx.MusicWallahDspAudioProcessor
import com.musicwallah.core.audiofx.SponsorBlockClient
import com.musicwallah.core.audiofx.SystemAudioFxController
import com.musicwallah.core.audiofx.toDspSnapshot
import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.common.MainDispatcher
import com.musicwallah.core.database.PlaybackHistoryDao
import com.musicwallah.core.database.PlaybackHistoryEntity
import com.musicwallah.core.database.TrackDao
import com.musicwallah.core.datastore.PlayerPreferencesStore
import com.musicwallah.core.domain.StreamResolverRepository
import com.musicwallah.core.model.PlaybackMode
import com.musicwallah.core.model.SponsorSegment
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Phase 2 Upgraded Media3 MediaSessionService featuring:
 *  - Dual-Player ExoPlayer engine (Primary + Standby) for equal-power DJ Crossfade & AutoMix
 *  - Dedicated real-time MusicWallahDspAudioProcessor per player (10-band EQ, AutoEq, 8D,
 *    Freeverb Slowed+Reverb, Karaoke Vocal Remover / Vocal Boost, BPM Onset Detector)
 *  - Hardware LoudnessEnhancer & BassBoost bound to active audioSessionId
 *  - SponsorBlock auto-skip loop for non-music intros/outros/sponsors
 *  - Smooth Sleep Timer fade-out + Noise-Adaptive Ambient Volume/Bass integration
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class MusicWallahPlaybackService : MediaSessionService() {

    @Inject lateinit var mediaSourceFactory: MusicWallahMediaSourceFactory
    @Inject lateinit var streamResolverRepository: StreamResolverRepository
    @Inject lateinit var preferencesStore: PlayerPreferencesStore
    @Inject lateinit var playbackHistoryDao: PlaybackHistoryDao
    @Inject lateinit var trackDao: TrackDao
    @Inject lateinit var audioFxController: AudioFxEngineController
    @Inject lateinit var systemAudioFx: SystemAudioFxController
    @Inject lateinit var sponsorBlockClient: SponsorBlockClient
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope
    @Inject @MainDispatcher lateinit var mainDispatcher: CoroutineDispatcher

    private lateinit var primaryDsp: MusicWallahDspAudioProcessor
    private lateinit var standbyDsp: MusicWallahDspAudioProcessor
    private lateinit var primaryPlayer: ExoPlayer
    private lateinit var standbyPlayer: ExoPlayer

    private var activeIsPrimary = true
    private var mediaSession: MediaSession? = null
    private var fxCollectorJob: Job? = null
    private var engineLoopJob: Job? = null
    private var bufferingWatchdogJob: Job? = null
    private var isCrossfading = false
    private var crossfadeStartMs = 0L
    private var crossfadeDurationMs = 0L
    private var crossfadeTargetVideoId: String? = null
    private val retriedVideoIds = mutableSetOf<String>()
    private val m4aFallbackTriedIds = mutableSetOf<String>()
    private val skippedSegmentIds = mutableSetOf<String>()
    private var activeSegments: List<SponsorSegment> = emptyList()
    private var loadedSponsorVideoId: String? = null

    private fun activePlayer(): ExoPlayer = if (activeIsPrimary) primaryPlayer else standbyPlayer
    private fun inactivePlayer(): ExoPlayer = if (activeIsPrimary) standbyPlayer else primaryPlayer
    private fun activeDsp(): MusicWallahDspAudioProcessor = if (activeIsPrimary) primaryDsp else standbyDsp

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        primaryDsp = MusicWallahDspAudioProcessor()
        standbyDsp = MusicWallahDspAudioProcessor()
        primaryPlayer = buildExoPlayer(primaryDsp, handleFocus = true)
        standbyPlayer = buildExoPlayer(standbyDsp, handleFocus = false)

        primaryPlayer.addListener(playerListener)
        standbyPlayer.addListener(playerListener)
        systemAudioFx.bindAudioSession(primaryPlayer.audioSessionId)

        audioFxController.registerSleepExpireCallback {
            appScope.launch(mainDispatcher) {
                activePlayer().pause()
                standbyPlayer.pause()
                isCrossfading = false
            }
        }

        val sessionActivityIntent = packageManager
            .getLaunchIntentForPackage(packageName)
            ?.apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP }
            ?.let {
                PendingIntent.getActivity(
                    this,
                    0,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

        mediaSession = MediaSession.Builder(this, primaryPlayer)
            .apply { sessionActivityIntent?.let { setSessionActivity(it) } }
            .setCallback(sessionCallback)
            .build()

        observeAudioFxState()
        startCrossfadeAndSponsorLoop()
    }

    private fun buildExoPlayer(
        dspProcessor: MusicWallahDspAudioProcessor,
        handleFocus: Boolean,
    ): ExoPlayer {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 1_000, 2_000)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(dspProcessor))
                .build()
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

        return ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, handleFocus)
            .setHandleAudioBecomingNoisy(handleFocus)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setLoadControl(loadControl)
            .build()
    }

    private fun observeAudioFxState() {
        fxCollectorJob = appScope.launch {
            audioFxController.runtimeState.collect { fx ->
                val dspSnapshot = fx.settings.toDspSnapshot(dynamicBassBoostDb = fx.ambientBassBoostDb)
                primaryDsp.updateParams(dspSnapshot)
                standbyDsp.updateParams(dspSnapshot)

                withContext(mainDispatcher) {
                    val params = PlaybackParameters(
                        fx.settings.playbackSpeed.coerceIn(0.5f, 2.0f),
                        fx.settings.playbackPitch.coerceIn(0.5f, 2.0f),
                    )
                    primaryPlayer.playbackParameters = params
                    standbyPlayer.playbackParameters = params
                }
            }
        }
    }

    private fun startCrossfadeAndSponsorLoop() {
        engineLoopJob = appScope.launch {
            while (isActive) {
                val fx = audioFxController.runtimeState.value
                val sleepMult = audioFxController.currentSleepVolumeMultiplier()
                val noiseLinearBoost = 10.0.pow((fx.ambientNoiseOffsetDb / 20.0).toDouble()).toFloat()
                // Baseline 0.85 leaves headroom for noise-adaptive lifting without hard clipping
                val masterGain = (0.85f * sleepMult * noiseLinearBoost).coerceIn(0.0f, 1.0f)

                withContext(mainDispatcher) {
                    val act = activePlayer()
                    val std = inactivePlayer()
                    val curItem = act.currentMediaItem
                    val curVideoId = curItem?.mediaId

                    // 1. Publish BPM & crossfade telemetry
                    audioFxController.publishTelemetry(
                        bpm = activeDsp().estimatedBpm,
                        isCrossfading = isCrossfading,
                    )

                    // 2. SponsorBlock auto-skip check
                    if (fx.settings.sponsorBlockEnabled && !curVideoId.isNullOrBlank() && act.isPlaying) {
                        if (loadedSponsorVideoId == curVideoId && activeSegments.isNotEmpty()) {
                            val pos = act.currentPosition
                            val hit = activeSegments.firstOrNull { seg ->
                                seg.segmentId !in skippedSegmentIds && pos in seg.startMs..(seg.endMs - 400L)
                            }
                            if (hit != null) {
                                skippedSegmentIds.add(hit.segmentId)
                                act.seekTo(hit.endMs)
                                audioFxController.publishSkippedLabel("Skipped ${hit.displayCategory()}")
                            }
                        }
                    }

                    // 3. Dual-Player Equal-Power DJ Crossfade & AutoMix
                    val fadeSec = fx.settings.crossfadeDurationSec
                    val duration = act.duration
                    val position = act.currentPosition
                    val canCrossfade = fadeSec > 0 &&
                        act.isPlaying &&
                        act.hasNextMediaItem() &&
                        duration > (fadeSec * 1000L + 6_000L) &&
                        act.repeatMode != Player.REPEAT_MODE_ONE

                    if (!isCrossfading && canCrossfade) {
                        val remainingMs = duration - position
                        val triggerMs = if (fx.settings.autoMixEnabled) {
                            // AutoMix triggers up to 2s earlier on low-energy outro dips
                            val dipBoost = if (activeDsp().currentBassEnergy < 0.08f) 2_000L else 0L
                            (fadeSec * 1000L + dipBoost).coerceAtMost(16_000L)
                        } else {
                            fadeSec * 1000L
                        }

                        if (remainingMs in 300L..triggerMs) {
                            beginCrossfade(act, std, remainingMs)
                        }
                    }

                    if (isCrossfading) {
                        val elapsed = (System.currentTimeMillis() - crossfadeStartMs).coerceAtLeast(0L)
                        val t = (elapsed.toFloat() / crossfadeDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        val outGain = cos(t * PI * 0.5).toFloat()
                        val inGain = sin(t * PI * 0.5).toFloat()
                        act.volume = (masterGain * outGain).coerceIn(0f, 1f)
                        std.volume = (masterGain * inGain).coerceIn(0f, 1f)

                        if (t >= 1f || !std.isPlaying) {
                            completeCrossfadeSwap()
                        }
                    } else {
                        act.volume = masterGain
                        std.volume = 0f
                    }
                }
                delay(120L)
            }
        }
    }

    private fun beginCrossfade(act: ExoPlayer, std: ExoPlayer, durationMs: Long) {
        val nextIndex = act.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET || nextIndex >= act.mediaItemCount) return
        val nextItems = (nextIndex until act.mediaItemCount).map { act.getMediaItemAt(it) }
        val targetItem = nextItems.firstOrNull() ?: return

        isCrossfading = true
        crossfadeStartMs = System.currentTimeMillis()
        crossfadeDurationMs = durationMs.coerceIn(1_500L, 16_000L)
        crossfadeTargetVideoId = targetItem.mediaId

        std.setMediaItems(nextItems, 0, 0L)
        std.volume = 0f
        std.prepare()
        std.play()
    }

    private fun completeCrossfadeSwap() {
        val oldActive = activePlayer()
        val newActive = inactivePlayer()
        isCrossfading = false
        crossfadeTargetVideoId = null

        oldActive.pause()
        oldActive.clearMediaItems()
        oldActive.volume = 0f

        activeIsPrimary = !activeIsPrimary
        systemAudioFx.bindAudioSession(newActive.audioSessionId)
        mediaSession?.player = newActive
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val currentPlayer = mediaSession?.player
        if (currentPlayer == null || !currentPlayer.playWhenReady || currentPlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        bufferingWatchdogJob?.cancel()
        fxCollectorJob?.cancel()
        engineLoopJob?.cancel()
        systemAudioFx.releaseEffects()
        mediaSession?.release()
        mediaSession = null
        primaryPlayer.release()
        standbyPlayer.release()
        super.onDestroy()
    }

    private val playerListener = object : Player.Listener {
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (audioSessionId > 0) {
                systemAudioFx.bindAudioSession(audioSessionId)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            bufferingWatchdogJob?.cancel()
            if (playbackState == Player.STATE_BUFFERING) {
                val exo = activePlayer()
                val currentItem = exo.currentMediaItem ?: return
                val videoId = currentItem.mediaId.takeIf { it.isNotBlank() } ?: return
                val mode = currentItem.mediaMetadata.extras?.getString(PlayerConstants.EXTRA_PLAYBACK_MODE)
                    ?.let { runCatching { PlaybackMode.valueOf(it) }.getOrNull() }
                    ?: PlaybackMode.AUDIO_ONLY
                val subLang = currentItem.mediaMetadata.extras?.getString(PlayerConstants.EXTRA_SUBTITLE_LANG)
                if (m4aFallbackTriedIds.add(videoId)) {
                    bufferingWatchdogJob = appScope.launch {
                        delay(5_000L)
                        withContext(mainDispatcher) {
                            val act = activePlayer()
                            if (act.playbackState == Player.STATE_BUFFERING && act.currentMediaItem?.mediaId == videoId) {
                                fallbackToM4aOrMuxed(act, videoId, mode, subLang)
                            }
                        }
                    }
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val item = mediaItem ?: return
            val videoId = item.mediaId.takeIf { it.isNotBlank() } ?: return
            retriedVideoIds.remove(videoId)
            m4aFallbackTriedIds.remove(videoId)

            if (loadedSponsorVideoId != videoId) {
                loadedSponsorVideoId = videoId
                skippedSegmentIds.clear()
                activeSegments = emptyList()
                appScope.launch {
                    val fx = audioFxController.runtimeState.value.settings
                    if (fx.sponsorBlockEnabled) {
                        val segments = sponsorBlockClient.getSegments(videoId, fx.sponsorCategories)
                        if (loadedSponsorVideoId == videoId) {
                            activeSegments = segments
                            audioFxController.publishSponsorSegments(segments)
                        }
                    }
                }
            }

            appScope.launch {
                val cal = Calendar.getInstance()
                val duration = item.mediaMetadata.extras?.getLong(PlayerConstants.EXTRA_DURATION_MS) ?: 0L
                runCatching {
                    playbackHistoryDao.insert(
                        PlaybackHistoryEntity(
                            trackId = videoId,
                            title = item.mediaMetadata.title?.toString().orEmpty(),
                            artistDisplay = item.mediaMetadata.artist?.toString().orEmpty(),
                            thumbnailUrl = item.mediaMetadata.artworkUri?.toString(),
                            durationMs = duration,
                            hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                            dayOfWeek = cal.get(Calendar.DAY_OF_WEEK),
                        ),
                    )
                    trackDao.incrementPlayCount(videoId)
                }

                val trackingUrl = mediaSourceFactory.lastResolvedStream.value
                    ?.takeIf { it.bundle.videoId == videoId }
                    ?.bundle?.playbackTrackingUrl
                streamResolverRepository.reportPlaybackStarted(videoId, trackingUrl)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            bufferingWatchdogJob?.cancel()
            val exo = activePlayer()
            val currentItem = exo.currentMediaItem ?: return
            val videoId = currentItem.mediaId.takeIf { it.isNotBlank() } ?: return
            val mode = currentItem.mediaMetadata.extras?.getString(PlayerConstants.EXTRA_PLAYBACK_MODE)
                ?.let { runCatching { PlaybackMode.valueOf(it) }.getOrNull() }
                ?: PlaybackMode.AUDIO_ONLY
            val subLang = currentItem.mediaMetadata.extras?.getString(PlayerConstants.EXTRA_SUBTITLE_LANG)

            if (m4aFallbackTriedIds.add(videoId)) {
                appScope.launch {
                    fallbackToM4aOrMuxed(exo, videoId, mode, subLang)
                }
            } else if (retriedVideoIds.add(videoId)) {
                appScope.launch {
                    streamResolverRepository.invalidateCache(videoId)
                    switchActiveItemSourceAsync(exo, mode, subLang, forceRefresh = true, autoPlay = true)
                }
            } else if (mode == PlaybackMode.MUSIC_VIDEO_1080P) {
                // Automatic graceful fallback: if adaptive 1080p video cannot decode/merge, keep music playing in Audio Mode
                appScope.launch {
                    preferencesStore.setPlaybackMode(PlaybackMode.AUDIO_ONLY)
                    switchActiveItemSourceAsync(exo, PlaybackMode.AUDIO_ONLY, null, forceRefresh = true, autoPlay = true)
                }
            }
        }

        private suspend fun fallbackToM4aOrMuxed(
            exo: ExoPlayer,
            videoId: String,
            mode: PlaybackMode,
            subLang: String?,
        ) {
            val bundle = streamResolverRepository.resolveStreams(videoId, forceRefresh = false).getOrNull()
                ?: streamResolverRepository.resolveStreams(videoId, forceRefresh = true).getOrNull()
                ?: return
            val m4a = bundle.audioStreams.firstOrNull {
                it.mimeType.contains("mp4", ignoreCase = true) || it.codec.contains("mp4a", ignoreCase = true)
            }
            val muxed = bundle.videoStreams.firstOrNull { !it.isVideoOnly }
            val fallbackUrl = m4a?.url ?: muxed?.url ?: return
            val fallbackMime = m4a?.mimeType ?: muxed?.mimeType ?: "audio/mp4"

            mediaSourceFactory.publishSnapshot(
                ActiveStreamSnapshot(
                    bundle = bundle.copy(debugSourceLabel = "${bundle.debugSourceLabel} (M4A/Muxed fallback)"),
                    mode = PlaybackMode.AUDIO_ONLY,
                    audioBitrateKbps = m4a?.averageBitrateKbps ?: 128,
                    videoHeight = null,
                ),
            )

            withContext(mainDispatcher) {
                val idx = exo.currentMediaItemIndex
                val cur = exo.currentMediaItem ?: return@withContext
                if (cur.mediaId != videoId) return@withContext
                val updatedExtras = Bundle(cur.mediaMetadata.extras ?: Bundle.EMPTY).apply {
                    putString(PlayerConstants.EXTRA_PLAYBACK_MODE, PlaybackMode.AUDIO_ONLY.name)
                    putString(PlayerConstants.EXTRA_RESOLVED_AUDIO_URL, fallbackUrl)
                    putString(PlayerConstants.EXTRA_RESOLVED_AUDIO_MIME, fallbackMime)
                    remove(PlayerConstants.EXTRA_RESOLVED_VIDEO_URL)
                    remove(PlayerConstants.EXTRA_RESOLVED_VIDEO_MIME)
                    remove(PlayerConstants.EXTRA_RESOLVED_VIDEO_ONLY)
                }
                val fallbackUri = android.net.Uri.parse(fallbackUrl)
                val updatedItem = cur.buildUpon()
                    .setUri(fallbackUri)
                    .setMimeType(fallbackMime)
                    .setMediaMetadata(cur.mediaMetadata.buildUpon().setExtras(updatedExtras).build())
                    .setRequestMetadata(
                        MediaItem.RequestMetadata.Builder()
                            .setMediaUri(fallbackUri)
                            .setExtras(updatedExtras)
                            .build(),
                    )
                    .build()
                exo.replaceMediaItem(idx, updatedItem)
                exo.playWhenReady = true
                exo.prepare()
                exo.play()
            }
        }
    }

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val base = super.onConnect(session, controller)
            val customCommands = base.availableSessionCommands.buildUpon()
                .add(SessionCommand(PlayerConstants.ACTION_SWITCH_MODE, Bundle.EMPTY))
                .add(SessionCommand(PlayerConstants.ACTION_SET_SUBTITLE, Bundle.EMPTY))
                .add(SessionCommand(PlayerConstants.ACTION_REFRESH_STREAM, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(customCommands)
                .setAvailablePlayerCommands(base.availablePlayerCommands)
                .build()
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(restoreMediaItemUris(mediaItems))

        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(
                    restoreMediaItemUris(mediaItems),
                    startIndex,
                    startPositionMs,
                ),
            )

        private fun restoreMediaItemUris(mediaItems: List<MediaItem>): MutableList<MediaItem> =
            mediaItems.map { item ->
                val uri = item.localConfiguration?.uri
                    ?: item.requestMetadata.mediaUri
                    ?: item.mediaId.takeIf { it.isNotBlank() }?.let { id ->
                        val modeName = item.mediaMetadata.extras?.getString(PlayerConstants.EXTRA_PLAYBACK_MODE)
                        val mode = modeName?.let { runCatching { PlaybackMode.valueOf(it) }.getOrNull() }
                            ?: PlaybackMode.AUDIO_ONLY
                        val sub = item.mediaMetadata.extras?.getString(PlayerConstants.EXTRA_SUBTITLE_LANG)
                        PlayerConstants.buildTrackUri(id, mode, sub)
                    }
                if (uri != null && item.localConfiguration?.uri == null) {
                    item.buildUpon().setUri(uri).build()
                } else {
                    item
                }
            }.toMutableList()

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val exo = activePlayer()
            when (customCommand.customAction) {
                PlayerConstants.ACTION_SWITCH_MODE -> {
                    val modeName = args.getString(PlayerConstants.EXTRA_PLAYBACK_MODE) ?: PlaybackMode.AUDIO_ONLY.name
                    val mode = runCatching { PlaybackMode.valueOf(modeName) }.getOrDefault(PlaybackMode.AUDIO_ONLY)
                    val subtitleLang = args.getString(PlayerConstants.EXTRA_SUBTITLE_LANG)
                    appScope.launch { switchActiveItemSourceAsync(exo, mode, subtitleLang, forceRefresh = false) }
                }
                PlayerConstants.ACTION_SET_SUBTITLE -> {
                    val subtitleLang = args.getString(PlayerConstants.EXTRA_SUBTITLE_LANG)
                    val currentMode = exo.currentMediaItem?.mediaMetadata?.extras?.getString(PlayerConstants.EXTRA_PLAYBACK_MODE)
                        ?.let { runCatching { PlaybackMode.valueOf(it) }.getOrNull() }
                        ?: PlaybackMode.MUSIC_VIDEO_1080P
                    appScope.launch { switchActiveItemSourceAsync(exo, currentMode, subtitleLang, forceRefresh = false) }
                }
                PlayerConstants.ACTION_REFRESH_STREAM -> {
                    val vid = exo.currentMediaItem?.mediaId
                    val mode = exo.currentMediaItem?.mediaMetadata?.extras?.getString(PlayerConstants.EXTRA_PLAYBACK_MODE)
                        ?.let { runCatching { PlaybackMode.valueOf(it) }.getOrNull() }
                        ?: PlaybackMode.AUDIO_ONLY
                    val sub = exo.currentMediaItem?.mediaMetadata?.extras?.getString(PlayerConstants.EXTRA_SUBTITLE_LANG)
                    if (!vid.isNullOrBlank()) {
                        appScope.launch {
                            streamResolverRepository.invalidateCache(vid)
                            switchActiveItemSourceAsync(exo, mode, sub, forceRefresh = true)
                        }
                    }
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }

    private suspend fun switchActiveItemSourceAsync(
        exo: ExoPlayer,
        targetMode: PlaybackMode,
        subtitleLang: String?,
        forceRefresh: Boolean,
        autoPlay: Boolean = false,
    ) {
        val (index, current, videoId, resumePosition, wasPlaying) = withContext(mainDispatcher) {
            val idx = exo.currentMediaItemIndex
            val cur = exo.currentMediaItem ?: return@withContext null
            val vid = cur.mediaId.takeIf { it.isNotBlank() } ?: return@withContext null
            val shouldPlay = autoPlay || exo.playWhenReady || exo.playerError != null
            Tuple5(idx, cur, vid, exo.currentPosition.coerceAtLeast(0L), shouldPlay)
        } ?: return

        val prefs = preferencesStore.snapshot()
        val bundle = streamResolverRepository.resolveStreams(videoId, forceRefresh = forceRefresh).getOrNull()
        if (bundle == null) {
            if (targetMode == PlaybackMode.MUSIC_VIDEO_1080P) {
                preferencesStore.setPlaybackMode(PlaybackMode.AUDIO_ONLY)
            }
            return
        }

        val bestAudio = bundle.selectBestAudio(prefs.audioQuality)
        val bestVideo = if (targetMode == PlaybackMode.MUSIC_VIDEO_1080P) {
            bundle.selectBestVideo(prefs.videoQuality)
        } else {
            null
        }
        val subtitle = subtitleLang?.let { lang ->
            bundle.subtitles.firstOrNull { it.languageTag.equals(lang, ignoreCase = true) }
        }

        mediaSourceFactory.publishSnapshot(
            ActiveStreamSnapshot(
                bundle = bundle,
                mode = targetMode,
                audioBitrateKbps = bestAudio?.averageBitrateKbps ?: 0,
                videoHeight = bestVideo?.height,
            ),
        )

        val updatedExtras = Bundle(current.mediaMetadata.extras ?: Bundle.EMPTY).apply {
            putString(PlayerConstants.EXTRA_PLAYBACK_MODE, targetMode.name)
            putLong(PlayerConstants.EXTRA_DURATION_MS, bundle.durationMs)
            if (bundle.isLive && !bundle.hlsManifestUrl.isNullOrBlank()) {
                putString(PlayerConstants.EXTRA_RESOLVED_HLS_URL, bundle.hlsManifestUrl)
            } else {
                remove(PlayerConstants.EXTRA_RESOLVED_HLS_URL)
            }
            if (bestAudio != null) {
                putString(PlayerConstants.EXTRA_RESOLVED_AUDIO_URL, bestAudio.url)
                putString(PlayerConstants.EXTRA_RESOLVED_AUDIO_MIME, bestAudio.mimeType)
            }
            if (bestVideo != null && targetMode == PlaybackMode.MUSIC_VIDEO_1080P) {
                putString(PlayerConstants.EXTRA_RESOLVED_VIDEO_URL, bestVideo.url)
                putString(PlayerConstants.EXTRA_RESOLVED_VIDEO_MIME, bestVideo.mimeType)
                putBoolean(PlayerConstants.EXTRA_RESOLVED_VIDEO_ONLY, bestVideo.isVideoOnly)
            } else {
                remove(PlayerConstants.EXTRA_RESOLVED_VIDEO_URL)
                remove(PlayerConstants.EXTRA_RESOLVED_VIDEO_MIME)
                remove(PlayerConstants.EXTRA_RESOLVED_VIDEO_ONLY)
            }
            if (subtitle != null) {
                putString(PlayerConstants.EXTRA_SUBTITLE_LANG, subtitle.languageTag)
                putString(PlayerConstants.EXTRA_SUBTITLE_URL, subtitle.url)
                putString(PlayerConstants.EXTRA_SUBTITLE_MIME, subtitle.mimeType)
                putString(PlayerConstants.EXTRA_SUBTITLE_LABEL, subtitle.displayName)
            } else {
                remove(PlayerConstants.EXTRA_SUBTITLE_LANG)
                remove(PlayerConstants.EXTRA_SUBTITLE_URL)
                remove(PlayerConstants.EXTRA_SUBTITLE_MIME)
                remove(PlayerConstants.EXTRA_SUBTITLE_LABEL)
            }
        }

        val updatedItem = current.buildUpon()
            .setUri(PlayerConstants.buildTrackUri(videoId, targetMode, subtitleLang))
            .setMediaMetadata(current.mediaMetadata.buildUpon().setExtras(updatedExtras).build())
            .build()

        withContext(mainDispatcher) {
            if (exo.currentMediaItemIndex == index && exo.currentMediaItem?.mediaId == videoId) {
                exo.replaceMediaItem(index, updatedItem)
                exo.seekTo(index, resumePosition)
                exo.prepare()
                exo.playWhenReady = wasPlaying
                if (wasPlaying) exo.play()
            }
        }
    }

    private data class Tuple5<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                PlayerConstants.NOTIFICATION_CHANNEL_ID,
                "Music Wallah Playback",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Active audio and music video controls"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }
}
