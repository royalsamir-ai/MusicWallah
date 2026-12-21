package com.musicwallah.core.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.musicwallah.core.datastore.PlayerPreferencesStore
import com.musicwallah.core.domain.StreamResolverRepository
import com.musicwallah.core.model.PlaybackMode
import com.musicwallah.core.model.StreamBundle
import com.musicwallah.core.network.StreamOkHttp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveStreamSnapshot(
    val bundle: StreamBundle,
    val mode: PlaybackMode,
    val audioBitrateKbps: Int,
    val videoHeight: Int?,
)

/**
 * Non-blocking (zero ANR / zero NetworkOnMainThreadException) Media3 MediaSource.Factory:
 *  - For Audio Mode and auto-advancing queue tracks (`mw://track/{id}`), wraps OkHttpDataSource
 *    inside ResolvingDataSource so stream extraction runs strictly on ExoPlayer's background loader thread.
 *  - For 1080p Music Video Mode (and HLS Live), reads pre-resolved direct URLs attached asynchronously
 *    by PlaybackController / MusicWallahPlaybackService and builds MergingMediaSource(videoOnly + audio + subtitle).
 */
@OptIn(UnstableApi::class)
@Singleton
class MusicWallahMediaSourceFactory @Inject constructor(
    @StreamOkHttp okHttpClient: OkHttpClient,
    private val streamResolverRepository: StreamResolverRepository,
    private val preferencesStore: PlayerPreferencesStore,
) : MediaSource.Factory {

    private val baseHttpFactory: DataSource.Factory = OkHttpDataSource.Factory(okHttpClient)
        .setDefaultRequestProperties(
            mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                "Accept" to "*/*",
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/",
            ),
        )

    private val _lastResolvedStream = MutableStateFlow<ActiveStreamSnapshot?>(null)
    val lastResolvedStream: StateFlow<ActiveStreamSnapshot?> = _lastResolvedStream.asStateFlow()

    /**
     * Executed strictly by ExoPlayer's background IO loader thread (never the main thread).
     */
    private val resolvingDataSourceFactory: DataSource.Factory = ResolvingDataSource.Factory(
        baseHttpFactory,
        ResolvingDataSource.Resolver { dataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme != PlayerConstants.SCHEME || uri.host != PlayerConstants.HOST_TRACK) {
                return@Resolver dataSpec
            }
            val videoId = uri.lastPathSegment
                ?: throw IOException("Missing videoId in URI: $uri")

            val (prefs, bundle) = runBlocking {
                val p = preferencesStore.snapshot()
                val b = streamResolverRepository.resolveStreams(videoId)
                    .getOrElse { err -> throw IOException("Stream resolution failed for $videoId: ${err.message}", err) }
                p to b
            }

            val bestAudio = bundle.selectBestAudio(prefs.audioQuality)
            val fallbackMuxed = bundle.videoStreams.firstOrNull { !it.isVideoOnly }
            val resolvedUrl = bestAudio?.url
                ?: fallbackMuxed?.url
                ?: bundle.hlsManifestUrl
                ?: throw IOException("No playable audio stream found for $videoId")

            _lastResolvedStream.value = ActiveStreamSnapshot(
                bundle = bundle,
                mode = PlaybackMode.AUDIO_ONLY,
                audioBitrateKbps = bestAudio?.averageBitrateKbps ?: 0,
                videoHeight = null,
            )

            dataSpec.buildUpon()
                .setUri(Uri.parse(resolvedUrl))
                .build()
        },
    )

    private val defaultDelegate = DefaultMediaSourceFactory(resolvingDataSourceFactory)
    private val directProgressiveFactory = ProgressiveMediaSource.Factory(baseHttpFactory)
    private val lazyProgressiveFactory = ProgressiveMediaSource.Factory(resolvingDataSourceFactory)
    private val hlsFactory = HlsMediaSource.Factory(baseHttpFactory)
    private val dashFactory = DashMediaSource.Factory(baseHttpFactory)

    override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
        defaultDelegate.setDrmSessionManagerProvider(drmSessionManagerProvider)
        directProgressiveFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
        lazyProgressiveFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
        hlsFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
        dashFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
        defaultDelegate.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        directProgressiveFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        lazyProgressiveFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        hlsFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        dashFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    override fun getSupportedTypes(): IntArray = intArrayOf(
        C.CONTENT_TYPE_HLS,
        C.CONTENT_TYPE_DASH,
        C.CONTENT_TYPE_OTHER,
    )

    fun publishSnapshot(snapshot: ActiveStreamSnapshot) {
        _lastResolvedStream.value = snapshot
    }

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val extras = mediaItem.mediaMetadata.extras
        val hlsUrl = extras?.getString(PlayerConstants.EXTRA_RESOLVED_HLS_URL)
        if (!hlsUrl.isNullOrBlank()) {
            return hlsFactory.createMediaSource(MediaItem.fromUri(Uri.parse(hlsUrl)))
        }

        val modeName = extras?.getString(PlayerConstants.EXTRA_PLAYBACK_MODE)
        val mode = modeName?.let { runCatching { PlaybackMode.valueOf(it) }.getOrNull() } ?: PlaybackMode.AUDIO_ONLY
        val videoUrl = extras?.getString(PlayerConstants.EXTRA_RESOLVED_VIDEO_URL)
        val audioUrl = extras?.getString(PlayerConstants.EXTRA_RESOLVED_AUDIO_URL)

        // 1080p Music Video Mode using asynchronously pre-resolved direct URLs
        if (mode == PlaybackMode.MUSIC_VIDEO_1080P && !videoUrl.isNullOrBlank()) {
            val videoMime = extras.getString(PlayerConstants.EXTRA_RESOLVED_VIDEO_MIME)
            val isVideoOnly = extras.getBoolean(PlayerConstants.EXTRA_RESOLVED_VIDEO_ONLY, true)
            val sources = mutableListOf<MediaSource>()

            sources.add(
                directProgressiveFactory.createMediaSource(
                    MediaItem.Builder()
                        .setUri(Uri.parse(videoUrl))
                        .setMimeType(videoMime)
                        .build(),
                ),
            )

            if (isVideoOnly && !audioUrl.isNullOrBlank()) {
                sources.add(
                    directProgressiveFactory.createMediaSource(
                        MediaItem.Builder()
                            .setUri(Uri.parse(audioUrl))
                            .setMimeType(extras.getString(PlayerConstants.EXTRA_RESOLVED_AUDIO_MIME))
                            .build(),
                    ),
                )
            }

            val subUrl = extras.getString(PlayerConstants.EXTRA_SUBTITLE_URL)
            if (!subUrl.isNullOrBlank()) {
                val subMimeRaw = extras.getString(PlayerConstants.EXTRA_SUBTITLE_MIME).orEmpty()
                val mime = if (subMimeRaw.contains("ttml", true)) MimeTypes.APPLICATION_TTML else MimeTypes.TEXT_VTT
                val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subUrl))
                    .setMimeType(mime)
                    .setLanguage(extras.getString(PlayerConstants.EXTRA_SUBTITLE_LANG) ?: "en")
                    .setLabel(extras.getString(PlayerConstants.EXTRA_SUBTITLE_LABEL) ?: "Subtitles")
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
                sources.add(
                    SingleSampleMediaSource.Factory(baseHttpFactory)
                        .createMediaSource(subConfig, C.TIME_UNSET),
                )
            }

            return if (sources.size == 1) sources.first() else MergingMediaSource(*sources.toTypedArray())
        }

        // Fast-path if pre-resolved audio URL is attached
        if (!audioUrl.isNullOrBlank()) {
            return directProgressiveFactory.createMediaSource(
                MediaItem.Builder()
                    .setMediaId(mediaItem.mediaId)
                    .setUri(Uri.parse(audioUrl))
                    .setMimeType(extras.getString(PlayerConstants.EXTRA_RESOLVED_AUDIO_MIME))
                    .build(),
            )
        }

        // Lazy background-thread resolution via ResolvingDataSource (zero main-thread blocking!)
        val uri = mediaItem.localConfiguration?.uri
        return if (uri?.scheme == PlayerConstants.SCHEME && uri.host == PlayerConstants.HOST_TRACK) {
            lazyProgressiveFactory.createMediaSource(mediaItem)
        } else {
            defaultDelegate.createMediaSource(mediaItem)
        }
    }
}
