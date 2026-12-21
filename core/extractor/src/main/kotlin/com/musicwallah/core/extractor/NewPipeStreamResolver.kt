package com.musicwallah.core.extractor

import android.net.Uri
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.AudioStreamOption
import com.musicwallah.core.model.StreamBundle
import com.musicwallah.core.model.StreamSourceEngine
import com.musicwallah.core.model.SubtitleOption
import com.musicwallah.core.model.VideoStreamOption
import com.musicwallah.core.model.upgradeYouTubeThumbnail
import com.musicwallah.core.network.ApiOkHttp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.services.youtube.YoutubeJavaScriptPlayerManager
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-device NewPipeExtractor v0.27.1 resolver with local Rhino JS cipher decoding.
 * Extracts up to 256kbps Opus/M4A audio streams, 1080p adaptive video, and subtitles.
 */
@Singleton
class NewPipeStreamResolver @Inject constructor(
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val initialized = AtomicBoolean(false)

    private fun ensureInitialized() {
        if (initialized.compareAndSet(false, true)) {
            NewPipe.init(
                NewPipeDownloader(okHttpClient),
                Localization("en", "IN"),
                ContentCountry("IN"),
            )
        }
    }

    suspend fun resolve(videoId: String): Result<StreamBundle> = withContext(ioDispatcher) {
        runCatching {
            ensureInitialized()
            val url = "https://www.youtube.com/watch?v=$videoId"
            val info = StreamInfo.getInfo(ServiceList.YouTube, url)

            val isLive = info.streamType == StreamType.LIVE_STREAM ||
                info.streamType == StreamType.AUDIO_LIVE_STREAM

            val audioStreams = info.audioStreams
                .filter { it.isUrl && it.content.isNotBlank() }
                .map { stream ->
                    val mime = stream.format?.mimeType ?: "audio/webm"
                    AudioStreamOption(
                        itag = stream.itag,
                        url = stream.content,
                        mimeType = mime,
                        codec = stream.codec.orEmpty(),
                        bitrateBps = stream.bitrate.coerceAtLeast(0),
                        averageBitrateKbps = stream.averageBitrate.takeIf { it > 0 }
                            ?: (stream.bitrate / 1000).coerceAtLeast(1),
                    )
                }
                .sortedWith(
                    compareByDescending<AudioStreamOption> { it.isOpus }
                        .thenByDescending { it.averageBitrateKbps },
                )

            val videoOnlyStreams = info.videoOnlyStreams
                .filter { it.isUrl && it.content.isNotBlank() }
                .map { stream ->
                    VideoStreamOption(
                        itag = stream.itag,
                        url = stream.content,
                        mimeType = stream.format?.mimeType ?: "video/mp4",
                        codec = stream.codec.orEmpty(),
                        width = stream.width,
                        height = stream.height,
                        fps = stream.fps,
                        bitrateBps = stream.bitrate.coerceAtLeast(0),
                        isVideoOnly = true,
                    )
                }

            val muxedStreams = info.videoStreams
                .filter { it.isUrl && it.content.isNotBlank() }
                .map { stream ->
                    VideoStreamOption(
                        itag = stream.itag,
                        url = stream.content,
                        mimeType = stream.format?.mimeType ?: "video/mp4",
                        codec = stream.codec.orEmpty(),
                        width = stream.width,
                        height = stream.height,
                        fps = stream.fps,
                        bitrateBps = stream.bitrate.coerceAtLeast(0),
                        isVideoOnly = false,
                    )
                }

            val subtitles = runCatching {
                info.subtitles
            }.getOrDefault(emptyList())
                .filter { it.isUrl && it.content.isNotBlank() }
                .map { sub ->
                    SubtitleOption(
                        languageTag = sub.languageTag.orEmpty().ifBlank { "en" },
                        displayName = sub.displayLanguageName.orEmpty().ifBlank { sub.languageTag ?: "Subtitles" },
                        url = sub.content,
                        mimeType = sub.format?.mimeType ?: "text/vtt",
                        isAutoGenerated = sub.isAutoGenerated,
                    )
                }

            val bestThumb = info.thumbnails
                .maxByOrNull { it.width * it.height }
                ?.url

            val expiryEpochMs = extractExpiryFromStreamUrl(
                audioStreams.firstOrNull()?.url ?: videoOnlyStreams.firstOrNull()?.url ?: muxedStreams.firstOrNull()?.url,
            )

            StreamBundle(
                videoId = videoId,
                title = info.name.orEmpty().ifBlank { "Unknown Track" },
                author = info.uploaderName.orEmpty().ifBlank { "Unknown Artist" },
                durationMs = info.duration.coerceAtLeast(0L) * 1000L,
                thumbnailUrl = upgradeYouTubeThumbnail(bestThumb),
                isLive = isLive,
                hlsManifestUrl = info.hlsUrl.takeIf { !it.isNullOrBlank() },
                audioStreams = audioStreams,
                videoStreams = (videoOnlyStreams + muxedStreams).sortedByDescending { it.height },
                subtitles = subtitles,
                engine = StreamSourceEngine.NEWPIPE_EXTRACTOR,
                expiresAtEpochMs = expiryEpochMs,
            )
        }
    }

    suspend fun getSignatureTimestamp(videoId: String): Int = withContext(ioDispatcher) {
        ensureInitialized()
        YoutubeJavaScriptPlayerManager.getSignatureTimestamp(videoId)
    }

    fun decodeHtml5StreamUrl(
        videoId: String,
        rawUrl: String?,
        signatureCipher: String?,
    ): String? {
        ensureInitialized()
        val resolvedBase = if (!rawUrl.isNullOrBlank()) {
            rawUrl
        } else if (!signatureCipher.isNullOrBlank()) {
            val params = parseQueryParams(signatureCipher)
            val baseUrl = params["url"] ?: return null
            val obfSig = params["s"] ?: return null
            val sp = params["sp"] ?: "signature"
            val sig = runCatching {
                YoutubeJavaScriptPlayerManager.deobfuscateSignature(videoId, obfSig)
            }.getOrNull() ?: return null
            val sep = if (baseUrl.contains('?')) '&' else '?'
            "$baseUrl$sep${Uri.encode(sp)}=${Uri.encode(sig)}"
        } else {
            return null
        }
        return runCatching {
            YoutubeJavaScriptPlayerManager.getUrlWithThrottlingParameterDeobfuscated(videoId, resolvedBase)
        }.getOrDefault(resolvedBase)
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        query.split('&').forEach { part ->
            val eq = part.indexOf('=')
            if (eq > 0) {
                val key = Uri.decode(part.substring(0, eq))
                val value = Uri.decode(part.substring(eq + 1))
                map[key] = value
            }
        }
        return map
    }

    private fun extractExpiryFromStreamUrl(url: String?): Long {
        if (url.isNullOrBlank()) return System.currentTimeMillis() + StreamBundle.DEFAULT_TTL_MS
        val match = Regex("[?&]expire=(\\d+)").find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()
        return if (match != null && match > 1_000_000_000L) {
            match * 1000L
        } else {
            System.currentTimeMillis() + StreamBundle.DEFAULT_TTL_MS
        }
    }
}
