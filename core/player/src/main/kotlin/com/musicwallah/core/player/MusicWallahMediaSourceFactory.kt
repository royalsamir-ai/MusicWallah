package com.musicwallah.core.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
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

data class StreamDebugSnapshot(
    val sourceApi: String = "Idle",
    val streamUrl: String = "NULL",
    val httpStatus: String = "—",
    val resolverError: String? = null,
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

    private val rawOkHttpFactory: DataSource.Factory = OkHttpDataSource.Factory(okHttpClient)
        .setDefaultRequestProperties(
            mapOf(
                "Accept" to "*/*",
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/",
            ),
        )

    private val _lastDebugEvent = MutableStateFlow(StreamDebugSnapshot())
    val lastDebugEvent: StateFlow<StreamDebugSnapshot> = _lastDebugEvent.asStateFlow()

    private val baseHttpFactory: DataSource.Factory = DataSource.Factory {
        ChunkedRangeDataSource(rawOkHttpFactory.createDataSource()) { url, status ->
            _lastDebugEvent.value = _lastDebugEvent.value.copy(
                streamUrl = url,
                httpStatus = status,
            )
        }
    }

    private fun headersForStreamUrl(url: String): Map<String, String> {
        val client = runCatching { Uri.parse(url).getQueryParameter("c").orEmpty() }.getOrDefault("")
        return when {
            client.startsWith("ANDROID_VR", ignoreCase = true) -> mapOf(
                "User-Agent" to "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            )
            client.startsWith("ANDROID", ignoreCase = true) -> mapOf(
                "User-Agent" to "com.google.android.youtube/20.10.38 (Linux; U; Android 15; en_US) gzip",
            )
            client.startsWith("IOS_MUSIC", ignoreCase = true) -> mapOf(
                "User-Agent" to "com.google.ios.youtubemusic/7.21.50 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X)",
            )
            client.startsWith("IOS", ignoreCase = true) -> mapOf(
                "User-Agent" to "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            )
            client.equals("MWEB", ignoreCase = true) -> mapOf(
                "User-Agent" to "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
                "Origin" to "https://m.youtube.com",
                "Referer" to "https://m.youtube.com/",
            )
            client.equals("WEB_REMIX", ignoreCase = true) -> mapOf(
                "User-Agent" to "Mozilla/5.0 (Linux; Android 14; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36",
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/",
            )
            else -> mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/",
            )
        }
    }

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
                _lastDebugEvent.value = StreamDebugSnapshot(
                    sourceApi = "Resolving $videoId...",
                    streamUrl = "NULL",
                    httpStatus = "Pending",
                    resolverError = null,
                )
                val p = preferencesStore.snapshot()
                val b = streamResolverRepository.resolveStreams(videoId)
                    .getOrElse { err ->
                        _lastDebugEvent.value = StreamDebugSnapshot(
                            sourceApi = "Resolver Failed ($videoId)",
                            streamUrl = "NULL",
                            httpStatus = "ERR",
                            resolverError = err.message ?: "Unknown resolution failure",
                        )
                        throw IOException("Stream resolution failed for $videoId: ${err.message}", err)
                    }
                p to b
            }

            val bestAudio = bundle.selectBestAudio(prefs.audioQuality)
            val fallbackMuxed = bundle.videoStreams.firstOrNull { !it.isVideoOnly }
            val resolvedUrl = bestAudio?.url
                ?: fallbackMuxed?.url
                ?: bundle.hlsManifestUrl
                ?: run {
                    _lastDebugEvent.value = StreamDebugSnapshot(
                        sourceApi = bundle.debugSourceLabel.ifBlank { bundle.engine.name },
                        streamUrl = "NULL",
                        httpStatus = "NO_STREAM",
                        resolverError = "No playable audio stream found for $videoId",
                    )
                    throw IOException("No playable audio stream found for $videoId")
                }

            _lastDebugEvent.value = StreamDebugSnapshot(
                sourceApi = bundle.debugSourceLabel.ifBlank { bundle.engine.name },
                streamUrl = resolvedUrl,
                httpStatus = "Opening...",
                resolverError = null,
            )

            _lastResolvedStream.value = ActiveStreamSnapshot(
                bundle = bundle,
                mode = PlaybackMode.AUDIO_ONLY,
                audioBitrateKbps = bestAudio?.averageBitrateKbps ?: 0,
                videoHeight = null,
            )

            dataSpec.buildUpon()
                .setUri(Uri.parse(resolvedUrl))
                .setHttpRequestHeaders(headersForStreamUrl(resolvedUrl))
                .build()
        },
    )

    private fun directFactoryForUrl(url: String): ProgressiveMediaSource.Factory {
        val dsFactory = ResolvingDataSource.Factory(
            baseHttpFactory,
            ResolvingDataSource.Resolver { dataSpec ->
                dataSpec.buildUpon()
                    .setHttpRequestHeaders(headersForStreamUrl(dataSpec.uri.toString()))
                    .build()
            },
        )
        return ProgressiveMediaSource.Factory(dsFactory)
    }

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
        val url = if (snapshot.mode == PlaybackMode.MUSIC_VIDEO_1080P) {
            snapshot.bundle.videoStreams.firstOrNull { it.height == snapshot.videoHeight }?.url
                ?: snapshot.bundle.audioStreams.firstOrNull()?.url
                ?: snapshot.bundle.hlsManifestUrl
        } else {
            snapshot.bundle.audioStreams.firstOrNull()?.url ?: snapshot.bundle.hlsManifestUrl
        }
        _lastDebugEvent.value = _lastDebugEvent.value.copy(
            sourceApi = snapshot.bundle.debugSourceLabel.ifBlank { snapshot.bundle.engine.name },
            streamUrl = url ?: "NULL",
            resolverError = null,
        )
    }

    fun publishDebugError(sourceApi: String, streamUrl: String = "NULL", httpStatus: String = "ERR", error: String) {
        _lastDebugEvent.value = StreamDebugSnapshot(
            sourceApi = sourceApi,
            streamUrl = streamUrl,
            httpStatus = httpStatus,
            resolverError = error,
        )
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
                directFactoryForUrl(videoUrl).createMediaSource(
                    MediaItem.Builder()
                        .setUri(Uri.parse(videoUrl))
                        .setMimeType(videoMime)
                        .build(),
                ),
            )

            if (isVideoOnly && !audioUrl.isNullOrBlank()) {
                sources.add(
                    directFactoryForUrl(audioUrl).createMediaSource(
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
            return directFactoryForUrl(audioUrl).createMediaSource(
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

/**
 * Wraps OkHttpDataSource to split unbounded Range requests (Range: bytes=0-) into bounded
 * 512 KiB chunks for googlevideo.com ANDROID/IOS URLs, which reject unbounded Range headers
 * with HTTP 403.
 */
@OptIn(UnstableApi::class)
private class ChunkedRangeDataSource(
    private val upstream: DataSource,
    private val onHttpStatus: (url: String, status: String) -> Unit,
) : DataSource {

    private var baseSpec: DataSpec? = null
    private var chunkedMode: Boolean = false
    private var currentPos: Long = 0L
    private var requestedEnd: Long = Long.MAX_VALUE
    private var totalContentLength: Long = C.LENGTH_UNSET.toLong()
    private var chunkBytesRead: Long = 0L
    private var currentChunkLimit: Long = 0L

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val urlStr = dataSpec.uri.toString()
        val host = dataSpec.uri.host.orEmpty()
        val client = runCatching { dataSpec.uri.getQueryParameter("c").orEmpty() }.getOrDefault("")
        val needsChunking = host.contains("googlevideo.com", ignoreCase = true) &&
            (client.equals("ANDROID", ignoreCase = true) || client.equals("IOS", ignoreCase = true)) &&
            (dataSpec.length == C.LENGTH_UNSET.toLong() || dataSpec.length > CHUNK_SIZE)

        if (!needsChunking) {
            chunkedMode = false
            return try {
                val len = upstream.open(dataSpec)
                val statusLabel = if (upstream.responseHeaders.containsKey("Content-Range") ||
                    upstream.responseHeaders.containsKey("content-range")
                ) "HTTP 206" else "HTTP 200"
                onHttpStatus(urlStr, statusLabel)
                len
            } catch (e: HttpDataSource.InvalidResponseCodeException) {
                if (e.responseCode == 403 && host.contains("googlevideo.com", ignoreCase = true) &&
                    (dataSpec.length == C.LENGTH_UNSET.toLong() || dataSpec.length > CHUNK_SIZE)
                ) {
                    runCatching { upstream.close() }
                    return openChunked(dataSpec)
                }
                onHttpStatus(urlStr, "HTTP ${e.responseCode}")
                throw e
            } catch (e: Throwable) {
                onHttpStatus(urlStr, "ERR: ${e.javaClass.simpleName}")
                throw e
            }
        }

        return openChunked(dataSpec)
    }

    private fun openChunked(dataSpec: DataSpec): Long {
        chunkedMode = true
        baseSpec = dataSpec
        currentPos = dataSpec.position
        requestedEnd = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
            Long.MAX_VALUE
        } else {
            dataSpec.position + dataSpec.length
        }
        totalContentLength = C.LENGTH_UNSET.toLong()
        openNextChunk()

        return if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else if (totalContentLength > 0L) {
            (totalContentLength - dataSpec.position).coerceAtLeast(0L)
        } else {
            C.LENGTH_UNSET.toLong()
        }
    }

    private fun openNextChunk(): Long {
        val spec = baseSpec ?: throw IOException("ChunkedRangeDataSource missing baseSpec")
        val remainingRequested = if (requestedEnd == Long.MAX_VALUE) CHUNK_SIZE else (requestedEnd - currentPos)
        val remainingTotal = if (totalContentLength > 0L) (totalContentLength - currentPos) else CHUNK_SIZE
        val len = minOf(CHUNK_SIZE, remainingRequested, remainingTotal)
        if (len <= 0L) return 0L

        currentChunkLimit = len
        chunkBytesRead = 0L
        val chunkSpec = spec.buildUpon()
            .setPosition(currentPos)
            .setLength(len)
            .build()
        return try {
            val openedLen = upstream.open(chunkSpec)
            parseTotalFromHeaders()
            onHttpStatus(spec.uri.toString(), "HTTP 206 (chunk)")
            openedLen
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            onHttpStatus(spec.uri.toString(), "HTTP ${e.responseCode}")
            throw e
        } catch (e: Throwable) {
            onHttpStatus(spec.uri.toString(), "ERR: ${e.javaClass.simpleName}")
            throw e
        }
    }

    private fun parseTotalFromHeaders() {
        val contentRange = upstream.responseHeaders["Content-Range"]?.firstOrNull()
            ?: upstream.responseHeaders["content-range"]?.firstOrNull()
            ?: return
        val totalStr = contentRange.substringAfter('/', "").trim()
        val parsed = totalStr.toLongOrNull()
        if (parsed != null && parsed > 0L) {
            totalContentLength = parsed
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!chunkedMode) return upstream.read(buffer, offset, length)
        if (length == 0) return 0

        var read = upstream.read(buffer, offset, length)
        if (read == C.RESULT_END_OF_INPUT) {
            runCatching { upstream.close() }
            if (currentPos >= requestedEnd) return C.RESULT_END_OF_INPUT
            if (totalContentLength > 0L && currentPos >= totalContentLength) return C.RESULT_END_OF_INPUT
            if (chunkBytesRead < currentChunkLimit) return C.RESULT_END_OF_INPUT

            val nextLen = openNextChunk()
            if (nextLen == 0L) return C.RESULT_END_OF_INPUT
            read = upstream.read(buffer, offset, length)
        }

        if (read > 0) {
            currentPos += read
            chunkBytesRead += read
        }
        return read
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        chunkedMode = false
        baseSpec = null
        upstream.close()
    }

    companion object {
        private const val CHUNK_SIZE = 512L * 1024L
    }
}
