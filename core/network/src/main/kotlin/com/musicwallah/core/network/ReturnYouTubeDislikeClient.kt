package com.musicwallah.core.network

import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.DislikeStats
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
private data class RydApiResponse(
    val id: String = "",
    val likes: Long = 0L,
    val dislikes: Long = 0L,
    val rating: Double = 0.0,
    @SerialName("viewCount") val viewCount: Long = 0L,
)

@Singleton
class ReturnYouTubeDislikeClient @Inject constructor(
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun fetchVotes(videoId: String): Result<DislikeStats> = withContext(ioDispatcher) {
        runCatching {
            val request = Request.Builder()
                .url("https://returnyoutubedislikeapi.com/votes?videoId=$videoId")
                .header("Accept", "application/json")
                .get()
                .build()
            val (code, body) = okHttpClient.executeString(request)
            if (code !in 200..299) {
                error("ReturnYouTubeDislike returned HTTP $code")
            }
            val parsed = json.decodeFromString<RydApiResponse>(body)
            DislikeStats(
                videoId = videoId,
                likes = parsed.likes,
                dislikes = parsed.dislikes,
                rating = parsed.rating,
                viewCount = parsed.viewCount,
            )
        }
    }
}
