package com.musicwallah.core.player

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.common.MainDispatcher
import com.musicwallah.core.datastore.PlayerPreferencesStore
import com.musicwallah.core.domain.BackdropRepository
import com.musicwallah.core.domain.MusicCatalogRepository
import com.musicwallah.core.domain.StreamResolverRepository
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

@OptIn(UnstableApi::class)
@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaSourceFactory: MusicWallahMediaSourceFactory,
    private val streamResolverRepository: StreamResolverRepository,
    private val catalogRepository: MusicCatalogRepository,
    private val backdropRepository: BackdropRepository,
    private val preferencesStore: PlayerPreferencesStore,
    val audioFxEngine: AudioFxEngineController,
    val iFrameEngine: YouTubeIFrameEngine,
    @ApplicationScope private val appScope: CoroutineScope,
    @MainDispatcher private val mainDispatcher: CoroutineDispatcher,
) {
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private val _mediaControllerFlow = MutableStateFlow<MediaController?>(null)
    val playerInstance: StateFlow<MediaController?> = _mediaControllerFlow.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var queueSnapshot: MutableList<Track> = mutableListOf()
    private var pendingPlayRequest: Triple<Track, List<Track>?, Boolean>? = null
    @Volatile private var isResolvingStream: Boolean = false
    @Volatile private var useIFrameForCurrentTrack: Boolean = false
    private var lastHandledEndedVideoId: String? = null

    init {
        connect()
        observeResolvedStreams()
        observePreferences()
        observeIFrameState()
    }

    private fun connect() {
        val token = SessionToken(context, ComponentName(context, MusicWallahPlaybackService::class.java))
        controllerFuture = MediaController.Builder(context, token).buildAsync().also { future ->
            future.addListener(
                {
                    val mc = runCatching { future.get() }.getOrNull() ?: return@addListener
                    controller = mc
                    _mediaControllerFlow.value = mc
                    mc.addListener(listener)
                    syncFromController(mc)
                    startProgressTicker()
                    pendingPlayRequest?.let { (t, q, radio) ->
                        pendingPlayRequest = null
                        playTrack(t, q, radio)
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
        }
    }

    private fun observeResolvedStreams() {
        appScope.launch {
            mediaSourceFactory.lastResolvedStream.collect { snap ->
                snap ?: return@collect
                _state.update { current ->
                    current.copy(
                        activeEngine = snap.bundle.engine,
                        availableSubtitles = snap.bundle.subtitles,
                        activeAudioStream = snap.bundle.audioStreams.firstOrNull {
                            it.averageBitrateKbps == snap.audioBitrateKbps
                        } ?: snap.bundle.audioStreams.firstOrNull(),
                        activeVideoStream = snap.videoHeight?.let { h ->
                            snap.bundle.videoStreams.firstOrNull { it.height == h }
                        },
                        durationMs = if (current.durationMs <= 0L) snap.bundle.durationMs else current.durationMs,
                    )
                }
            }
        }
        appScope.launch {
            mediaSourceFactory.lastDebugEvent.collect { dbg ->
                _state.update { current ->
                    current.copy(
                        debugSourceApi = dbg.sourceApi,
                        debugStreamUrl = dbg.streamUrl,
                        debugHttpStatus = dbg.httpStatus,
                        debugPlayerError = dbg.resolverError ?: current.debugPlayerError,
                        playerStatusLabel = when {
                            dbg.resolverError != null -> dbg.resolverError
                            current.isPlaying -> "Playing (${dbg.httpStatus})"
                            current.isBuffering && dbg.httpStatus.startsWith("HTTP") -> "Buffering (${dbg.httpStatus})..."
                            else -> current.playerStatusLabel
                        },
                    )
                }
            }
        }
    }

    private fun observePreferences() {
        appScope.launch {
            preferencesStore.preferences.collect { prefs ->
                _state.update { it.copy(playbackMode = prefs.playbackMode) }
            }
        }
    }

    private fun observeIFrameState() {
        appScope.launch {
            iFrameEngine.state.collect { iframe ->
                if (!useIFrameForCurrentTrack) return@collect
                val curTrack = _state.value.currentTrack ?: return@collect
                if (iframe.videoId != null && iframe.videoId != curTrack.id) return@collect

                if (iframe.errorCode != null) {
                    // Embed restricted (101/150/153) or failed: fall back automatically to ExoPlayer stream
                    useIFrameForCurrentTrack = false
                    _state.update {
                        it.copy(
                            playerStatusLabel = "IFrame ${iframe.errorCode} -> ExoPlayer fallback...",
                            isBuffering = true,
                        )
                    }
                    playViaExoPlayer(curTrack, _state.value.playbackMode)
                    return@collect
                }

                val modeLabel = if (_state.value.playbackMode == PlaybackMode.MUSIC_VIDEO_1080P) {
                    "Playing • HD Video"
                } else {
                    "Playing • HQ Audio"
                }
                _state.update { cur ->
                    cur.copy(
                        isPlaying = iframe.isPlaying,
                        isBuffering = iframe.isBuffering,
                        positionMs = iframe.positionMs,
                        durationMs = if (iframe.durationMs > 0L) iframe.durationMs else cur.durationMs,
                        errorMessage = null,
                        debugPlayerError = "None",
                        playerStatusLabel = when {
                            iframe.isPlaying -> modeLabel
                            iframe.isBuffering -> "Buffering..."
                            iframe.isEnded -> "Ended"
                            iframe.isReady -> "Paused"
                            else -> "Buffering..."
                        },
                    )
                }

                if (iframe.isEnded && lastHandledEndedVideoId != curTrack.id) {
                    lastHandledEndedVideoId = curTrack.id
                    withContext(mainDispatcher) { skipNext() }
                }
            }
        }
    }

    private fun isLocalOrDirectMedia(track: Track): Boolean {
        val id = track.id
        return id.startsWith("file://", ignoreCase = true) ||
            id.startsWith("content://", ignoreCase = true) ||
            id.startsWith("/") ||
            id.endsWith(".mp3", ignoreCase = true) ||
            id.endsWith(".m4a", ignoreCase = true) ||
            id.endsWith(".opus", ignoreCase = true)
    }

    fun playTrack(track: Track, newQueue: List<Track>? = null, startRadio: Boolean = true) {
        val mode = _state.value.playbackMode
        val list = if (!newQueue.isNullOrEmpty()) newQueue else listOf(track)
        val startIndex = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        queueSnapshot = list.toMutableList()

        _state.update {
            it.copy(
                currentTrack = track,
                queue = queueSnapshot.toList(),
                currentIndex = startIndex,
                durationMs = track.durationMs.coerceAtLeast(0L),
                positionMs = 0L,
                isBuffering = true,
                errorMessage = null,
                debugSourceApi = "Resolving ${track.id}...",
                debugStreamUrl = "NULL",
                debugHttpStatus = "Pending",
                debugPlayerError = "None",
                playerStatusLabel = "Buffering...",
            )
        }

        lastHandledEndedVideoId = null
        if (!isLocalOrDirectMedia(track)) {
            useIFrameForCurrentTrack = true
            controller?.pause()
            iFrameEngine.loadVideo(track.id)
        } else {
            useIFrameForCurrentTrack = false
            iFrameEngine.pause()
            playViaExoPlayer(track, mode)
        }

        loadBackdropFor(track)

        if (startRadio && queueSnapshot.size == 1) {
            appScope.launch {
                catalogRepository.getUpNextQueue(track.id).onSuccess { related ->
                    val filtered = related.filterNot { rel -> queueSnapshot.any { it.id == rel.id } }
                    if (filtered.isNotEmpty() && _state.value.currentTrack?.id == track.id) {
                        withContext(mainDispatcher) {
                            queueSnapshot.addAll(filtered)
                            controller?.addMediaItems(
                                filtered.map { it.toMediaItem(_state.value.playbackMode, _state.value.selectedSubtitleLang) },
                            )
                            _state.update { it.copy(queue = queueSnapshot.toList()) }
                        }
                    }
                }
            }
        }
    }

    private fun playViaExoPlayer(track: Track, mode: PlaybackMode) {
        val list = queueSnapshot.ifEmpty { listOf(track) }
        val startIndex = list.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        val mc = controller
        if (mc == null) {
            pendingPlayRequest = Triple(track, list, false)
            return
        }
        isResolvingStream = true
        appScope.launch {
            try {
                val extras = resolveExtrasForMode(track.id, mode, _state.value.selectedSubtitleLang)
                    ?: return@launch
                if (_state.value.currentTrack?.id != track.id) return@launch

                val resolvedDirectUri = (
                    extras.getString(PlayerConstants.EXTRA_RESOLVED_HLS_URL)
                        ?: if (mode == PlaybackMode.MUSIC_VIDEO_1080P) {
                            extras.getString(PlayerConstants.EXTRA_RESOLVED_VIDEO_URL)
                        } else {
                            null
                        }
                        ?: extras.getString(PlayerConstants.EXTRA_RESOLVED_AUDIO_URL)
                    )?.let { android.net.Uri.parse(it) }

                withContext(mainDispatcher) {
                    val mediaItems = queueSnapshot.mapIndexed { idx, t ->
                        val baseItem = t.toMediaItem(
                            mode = mode,
                            subtitleLang = _state.value.selectedSubtitleLang,
                            resolvedExtras = if (idx == startIndex) extras else null,
                        )
                        if (idx == startIndex && resolvedDirectUri != null) {
                            baseItem.buildUpon()
                                .setUri(resolvedDirectUri)
                                .setRequestMetadata(
                                    androidx.media3.common.MediaItem.RequestMetadata.Builder()
                                        .setMediaUri(resolvedDirectUri)
                                        .setExtras(baseItem.requestMetadata.extras)
                                        .build(),
                                )
                                .build()
                        } else {
                            baseItem
                        }
                    }
                    mc.setMediaItems(mediaItems, startIndex, 0L)
                    mc.prepare()
                    mc.playWhenReady = true
                    mc.play()
                }
            } finally {
                isResolvingStream = false
            }
        }
    }

    private suspend fun resolveExtrasForMode(
        videoId: String,
        mode: PlaybackMode,
        subtitleLang: String?,
    ): Bundle? {
        val prefs = preferencesStore.snapshot()
        val result = streamResolverRepository.resolveStreams(videoId)
        val bundle = result.getOrNull()
        if (bundle == null) {
            val msg = result.exceptionOrNull()?.message ?: "Unable to resolve playable stream. Tap Retry."
            mediaSourceFactory.publishDebugError(
                sourceApi = "Resolver Failed ($videoId)",
                streamUrl = "NULL",
                httpStatus = "ERR",
                error = msg,
            )
            _state.update {
                it.copy(
                    isBuffering = false,
                    errorMessage = msg,
                    debugPlayerError = msg,
                )
            }
            return null
        }
        val bestAudio = bundle.selectBestAudio(prefs.audioQuality)
        val bestVideo = if (mode == PlaybackMode.MUSIC_VIDEO_1080P) bundle.selectBestVideo(prefs.videoQuality) else null
        val subtitle = subtitleLang?.let { lang ->
            bundle.subtitles.firstOrNull { it.languageTag.equals(lang, ignoreCase = true) }
        }

        mediaSourceFactory.publishSnapshot(
            ActiveStreamSnapshot(
                bundle = bundle,
                mode = mode,
                audioBitrateKbps = bestAudio?.averageBitrateKbps ?: 0,
                videoHeight = bestVideo?.height,
            ),
        )

        return Bundle().apply {
            if (bundle.isLive && !bundle.hlsManifestUrl.isNullOrBlank()) {
                putString(PlayerConstants.EXTRA_RESOLVED_HLS_URL, bundle.hlsManifestUrl)
            }
            if (bestAudio != null) {
                putString(PlayerConstants.EXTRA_RESOLVED_AUDIO_URL, bestAudio.url)
                putString(PlayerConstants.EXTRA_RESOLVED_AUDIO_MIME, bestAudio.mimeType)
            }
            if (bestVideo != null && mode == PlaybackMode.MUSIC_VIDEO_1080P) {
                putString(PlayerConstants.EXTRA_RESOLVED_VIDEO_URL, bestVideo.url)
                putString(PlayerConstants.EXTRA_RESOLVED_VIDEO_MIME, bestVideo.mimeType)
                putBoolean(PlayerConstants.EXTRA_RESOLVED_VIDEO_ONLY, bestVideo.isVideoOnly)
            }
            if (subtitle != null) {
                putString(PlayerConstants.EXTRA_SUBTITLE_URL, subtitle.url)
                putString(PlayerConstants.EXTRA_SUBTITLE_MIME, subtitle.mimeType)
                putString(PlayerConstants.EXTRA_SUBTITLE_LABEL, subtitle.displayName)
            }
        }
    }

    fun playQueueIndex(index: Int) {
        if (index !in queueSnapshot.indices) return
        val track = queueSnapshot[index]
        playTrack(track, queueSnapshot.toList(), startRadio = false)
    }

    fun addToQueue(track: Track) {
        if (queueSnapshot.none { it.id == track.id }) {
            queueSnapshot.add(track)
            controller?.addMediaItem(track.toMediaItem(_state.value.playbackMode, _state.value.selectedSubtitleLang))
            _state.update { it.copy(queue = queueSnapshot.toList()) }
        }
    }

    fun togglePlayPause() {
        if (useIFrameForCurrentTrack) {
            if (_state.value.isPlaying) {
                iFrameEngine.pause()
            } else {
                iFrameEngine.play()
            }
            return
        }
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.playbackState == Player.STATE_IDLE && mc.mediaItemCount > 0) {
                mc.prepare()
            }
            mc.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        if (useIFrameForCurrentTrack) {
            iFrameEngine.seekTo(clamped)
            _state.update { it.copy(positionMs = clamped) }
            return
        }
        controller?.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun skipNext() {
        val nextIdx = _state.value.currentIndex + 1
        if (nextIdx in queueSnapshot.indices) {
            playQueueIndex(nextIdx)
        } else {
            controller?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() }
        }
    }

    fun skipPrevious() {
        if (_state.value.positionMs > 3_500L) {
            seekTo(0L)
            return
        }
        val prevIdx = _state.value.currentIndex - 1
        if (prevIdx in queueSnapshot.indices) {
            playQueueIndex(prevIdx)
        } else {
            controller?.let { if (it.hasPreviousMediaItem()) it.seekToPreviousMediaItem() }
        }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        val next = !mc.shuffleModeEnabled
        mc.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        val next = when (_state.value.repeatMode) {
            RepeatMode.OFF -> { mc.repeatMode = Player.REPEAT_MODE_ALL; RepeatMode.ALL }
            RepeatMode.ALL -> { mc.repeatMode = Player.REPEAT_MODE_ONE; RepeatMode.ONE }
            RepeatMode.ONE -> { mc.repeatMode = Player.REPEAT_MODE_OFF; RepeatMode.OFF }
        }
        _state.update { it.copy(repeatMode = next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        if (useIFrameForCurrentTrack) {
            iFrameEngine.setPlaybackRate(clamped)
        }
        val cur = audioFxEngine.runtimeState.value.settings
        audioFxEngine.setCustomDsp(
            speed = clamped,
            pitch = cur.playbackPitch,
            reverbMix = cur.reverbMix,
            vocalMode = cur.vocalMode,
            vocalStrength = cur.vocalStrength,
        )
        _state.update { it.copy(playbackSpeed = clamped) }
    }

    /**
     * Seamlessly toggles between Audio Mode and Music Video Mode while preserving
     * exact playback position.
     */
    fun switchPlaybackMode(targetMode: PlaybackMode) {
        if (_state.value.playbackMode == targetMode) return
        if (useIFrameForCurrentTrack) {
            _state.update {
                it.copy(
                    playbackMode = targetMode,
                    playerStatusLabel = if (it.isPlaying) {
                        if (targetMode == PlaybackMode.MUSIC_VIDEO_1080P) "Playing • HD Video" else "Playing • HQ Audio"
                    } else {
                        it.playerStatusLabel
                    },
                )
            }
            appScope.launch { preferencesStore.setPlaybackMode(targetMode) }
            return
        }
        _state.update { it.copy(playbackMode = targetMode, isBuffering = true) }
        appScope.launch { preferencesStore.setPlaybackMode(targetMode) }
        val args = Bundle().apply {
            putString(PlayerConstants.EXTRA_PLAYBACK_MODE, targetMode.name)
            _state.value.selectedSubtitleLang?.let { putString(PlayerConstants.EXTRA_SUBTITLE_LANG, it) }
        }
        controller?.sendCustomCommand(SessionCommand(PlayerConstants.ACTION_SWITCH_MODE, Bundle.EMPTY), args)
    }

    fun selectSubtitle(languageTag: String?) {
        _state.update { it.copy(selectedSubtitleLang = languageTag) }
        val args = Bundle().apply {
            putString(PlayerConstants.EXTRA_SUBTITLE_LANG, languageTag)
        }
        controller?.sendCustomCommand(SessionCommand(PlayerConstants.ACTION_SET_SUBTITLE, Bundle.EMPTY), args)
    }

    fun retryCurrentStream() {
        _state.update { it.copy(errorMessage = null, isBuffering = true) }
        controller?.sendCustomCommand(SessionCommand(PlayerConstants.ACTION_REFRESH_STREAM, Bundle.EMPTY), Bundle.EMPTY)
    }

    private fun loadBackdropFor(track: Track) {
        appScope.launch {
            val prefs = preferencesStore.snapshot()
            if (!prefs.enableCanvasBackdrop) {
                _state.update { it.copy(backdrop = null) }
                return@launch
            }
            val backdrop = backdropRepository.resolveBackdrop(track)
            if (_state.value.currentTrack?.id == track.id) {
                _state.update { it.copy(backdrop = backdrop) }
            }
        }
    }

    private fun startProgressTicker() {
        progressJob?.cancel()
        progressJob = appScope.launch {
            while (isActive) {
                val mc = controller
                if (!useIFrameForCurrentTrack && mc != null && _state.value.hasActiveTrack) {
                    withContext(mainDispatcher) {
                        val dur = mc.duration.takeIf { it > 0L } ?: _state.value.durationMs
                        _state.update {
                            it.copy(
                                positionMs = mc.currentPosition.coerceAtLeast(0L),
                                bufferedPositionMs = mc.bufferedPosition.coerceAtLeast(0L),
                                durationMs = dur,
                                isPlaying = mc.isPlaying,
                                isBuffering = isResolvingStream || mc.playbackState == Player.STATE_BUFFERING,
                            )
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun syncFromController(mc: MediaController) {
        val idx = mc.currentMediaItemIndex
        val track = queueSnapshot.getOrNull(idx)
        _state.update {
            it.copy(
                currentTrack = track ?: it.currentTrack,
                currentIndex = idx,
                isPlaying = mc.isPlaying,
                isBuffering = mc.playbackState == Player.STATE_BUFFERING,
                durationMs = mc.duration.takeIf { d -> d > 0L } ?: it.durationMs,
                shuffleEnabled = mc.shuffleModeEnabled,
            )
        }
    }

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (useIFrameForCurrentTrack) return
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    playerStatusLabel = when {
                        isPlaying -> "Playing"
                        it.errorMessage != null -> it.errorMessage!!
                        it.isBuffering -> "Buffering..."
                        else -> it.playerStatusLabel
                    },
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (useIFrameForCurrentTrack) return
            val statusText = when (playbackState) {
                Player.STATE_BUFFERING -> "Buffering..."
                Player.STATE_READY -> {
                    controller?.let { mc ->
                        if (mc.playWhenReady && !mc.isPlaying) mc.play()
                    }
                    if (controller?.isPlaying == true) "Playing" else "Ready"
                }
                Player.STATE_ENDED -> "Ended"
                else -> _state.value.playerStatusLabel
            }
            _state.update {
                it.copy(
                    isBuffering = isResolvingStream || playbackState == Player.STATE_BUFFERING,
                    errorMessage = if (playbackState == Player.STATE_READY) null else it.errorMessage,
                    playerStatusLabel = if (_state.value.errorMessage != null && playbackState == Player.STATE_IDLE) {
                        _state.value.errorMessage!!
                    } else {
                        statusText
                    },
                )
            }
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            val mediaId = mediaItem?.mediaId
            val matchedIdx = if (!mediaId.isNullOrBlank()) {
                queueSnapshot.indexOfFirst { it.id == mediaId }
            } else {
                -1
            }
            val idx = if (matchedIdx >= 0) matchedIdx else (controller?.currentMediaItemIndex ?: -1)
            val track = queueSnapshot.getOrNull(idx) ?: return
            val isSameTrack = _state.value.currentTrack?.id == track.id
            _state.update {
                it.copy(
                    currentTrack = track,
                    currentIndex = idx,
                    durationMs = if (track.durationMs > 0L) track.durationMs else it.durationMs,
                    positionMs = if (isSameTrack) it.positionMs else 0L,
                    errorMessage = if (isSameTrack) it.errorMessage else null,
                    backdrop = if (isSameTrack) it.backdrop else null,
                )
            }
            if (!isSameTrack) loadBackdropFor(track)
        }

        override fun onPlayerError(error: PlaybackException) {
            var cause: Throwable? = error
            var httpCode: Int? = null
            var rootMsg: String? = error.localizedMessage
            while (cause != null) {
                if (cause is HttpDataSource.InvalidResponseCodeException) {
                    httpCode = cause.responseCode
                }
                if (!cause.message.isNullOrBlank()) {
                    rootMsg = cause.message
                }
                cause = cause.cause
            }
            val fullErr = "${error.errorCodeName}: ${rootMsg ?: "Unknown ExoPlayer error"}"
            _state.update {
                it.copy(
                    isBuffering = false,
                    errorMessage = fullErr,
                    debugHttpStatus = httpCode?.let { code -> "HTTP $code" } ?: it.debugHttpStatus,
                    debugPlayerError = fullErr,
                    playerStatusLabel = fullErr,
                )
            }
        }
    }

    fun release() {
        progressJob?.cancel()
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }
}
