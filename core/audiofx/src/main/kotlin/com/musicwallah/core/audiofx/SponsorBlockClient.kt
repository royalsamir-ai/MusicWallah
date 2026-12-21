package com.musicwallah.core.audiofx

import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.SponsorSegment
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.executeString
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class RawSponsorSegment(
    @SerialName("UUID") val uuid: String = "",
    val segment: List<Double> = emptyList(),
    val category: String = "",
    @SerialName("actionType") val actionType: String = "skip",
)

/**
 * Privacy-safe, cookie-free SponsorBlock client for auto-skipping non-music intros/outros/sponsors.
 */
@Singleton
class SponsorBlockClient @Inject constructor(
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val cache = ConcurrentHashMap<String, List<SponsorSegment>>()

    suspend fun getSegments(videoId: String, categories: Set<String>): List<SponsorSegment> =
        withContext(ioDispatcher) {
            if (videoId.isBlank() || categories.isEmpty()) return@withContext emptyList()
            val cacheKey = "$videoId:${categories.sorted().joinToString(",")}"
            cache[cacheKey]?.let { return@withContext it }

            val result = runCatching {
                val catsJson = categories.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }
                val encodedCats = URLEncoder.encode(catsJson, "UTF-8")
                val url = "https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=$encodedCats"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .get()
                    .build()
                val (code, body) = okHttpClient.executeString(request)
                if (code == 404) return@runCatching emptyList<SponsorSegment>()
                if (code !in 200..299) return@runCatching emptyList<SponsorSegment>()

                json.decodeFromString<List<RawSponsorSegment>>(body)
                    .filter { it.segment.size >= 2 && it.actionType == "skip" }
                    .map { raw ->
                        SponsorSegment(
                            segmentId = raw.uuid,
                            startMs = (raw.segment[0] * 1000.0).toLong(),
                            endMs = (raw.segment[1] * 1000.0).toLong(),
                            category = raw.category,
                            actionType = raw.actionType,
                        )
                    }
                    .filter { it.endMs > it.startMs + 500L }
                    .sortedBy { it.startMs }
            }.getOrDefault(emptyList())

            cache[cacheKey] = result
            result
        }
}
