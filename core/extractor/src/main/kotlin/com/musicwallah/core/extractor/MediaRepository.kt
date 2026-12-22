package com.musicwallah.core.extractor

import android.net.Uri
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.common.ParsedMediaLink
import com.musicwallah.core.common.YouTubeUrlParser
import com.musicwallah.core.network.ApiOkHttp
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class MediaStreamResult(
    val audioUri: Uri?,
    val videoUri: Uri?,
    val durationMs: Long,
    val title: String,
    val author: String,
)

/**
 * Clean repository exposing standard NewPipeExtractor + OkHttp stream resolution
 * for public media URLs and licensed catalogs.
 */
@Singleton
class MediaRepository @Inject constructor(
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val coordinator: StreamResolutionCoordinator,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val initialized = AtomicBoolean(false)

    private fun ensureNewPipeInitialized() {
        if (initialized.compareAndSet(false, true)) {
            NewPipe.init(
                NewPipeDownloader(okHttpClient),
                Localization("en", "IN"),
                ContentCountry("IN"),
            )
        }
    }

    suspend fun resolvePlayableMedia(mediaUrl: String): MediaStreamResult = withContext(ioDispatcher) {
        ensureNewPipeInitialized()

        val videoId = (YouTubeUrlParser.parse(mediaUrl) as? ParsedMediaLink.Video)?.videoId
            ?: mediaUrl.takeIf { !it.startsWith("http", ignoreCase = true) }

        if (videoId != null) {
            val bundle = coordinator.resolve(videoId).getOrNull()
            if (bundle != null) {
                val bestAudio = bundle.audioStreams.maxByOrNull { it.bitrateBps }?.url
                val bestVideo = bundle.videoStreams.maxByOrNull { it.height }?.url
                return@withContext MediaStreamResult(
                    audioUri = bestAudio?.let(Uri::parse),
                    videoUri = bestVideo?.let(Uri::parse),
                    durationMs = bundle.durationMs,
                    title = bundle.title,
                    author = bundle.author,
                )
            }
        }

        val info = StreamInfo.getInfo(ServiceList.YouTube, mediaUrl)
        val bestAudioUrl = info.audioStreams
            .filter { it.isUrl && it.content.isNotBlank() }
            .maxByOrNull { it.averageBitrate }
            ?.content
        val bestVideoUrl = (info.videoOnlyStreams + info.videoStreams)
            .filter { it.isUrl && it.content.isNotBlank() }
            .maxByOrNull { it.height }
            ?.content

        MediaStreamResult(
            audioUri = bestAudioUrl?.let(Uri::parse),
            videoUri = bestVideoUrl?.let(Uri::parse),
            durationMs = info.duration.coerceAtLeast(0L) * 1000L,
            title = info.name.orEmpty(),
            author = info.uploaderName.orEmpty(),
        )
    }
}
