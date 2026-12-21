package com.musicwallah.core.network

import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.BackdropMedia
import com.musicwallah.core.model.Track
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves looping visual backdrops (Spotify Canvas community endpoint + Apple Music animated artwork
 * metadata fallback) entirely client-side with zero Music Wallah backend cost.
 * Never leaks YouTube cookies — strictly unauthenticated public metadata lookups.
 */
@Singleton
class BackdropResolverClient @Inject constructor(
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun resolveBackdrop(track: Track): BackdropMedia = withContext(ioDispatcher) {
        val canvasUrl = fetchCommunityCanvas(track.title, track.artistDisplay)
        if (!canvasUrl.isNullOrBlank()) {
            return@withContext BackdropMedia(
                videoId = track.id,
                canvasVideoUrl = canvasUrl,
                animatedCoverUrl = track.bestArtwork,
                source = "canvas",
            )
        }

        val appleArtwork = fetchItunesHighResArtwork(track.title, track.artistDisplay)
        BackdropMedia(
            videoId = track.id,
            canvasVideoUrl = null,
            animatedCoverUrl = appleArtwork ?: track.bestArtwork,
            source = if (appleArtwork != null) "itunes_artwork" else "thumbnail",
        )
    }

    private suspend fun fetchCommunityCanvas(title: String, artist: String): String? = runCatching {
        val encodedTitle = URLEncoder.encode(title, "UTF-8")
        val encodedArtist = URLEncoder.encode(artist, "UTF-8")
        val url = "https://api.simpmusic.org/v1/canvas?title=$encodedTitle&artist=$encodedArtist"
        val request = Request.Builder().url(url).get().build()
        val (code, body) = okHttpClient.executeString(request)
        if (code !in 200..299 || body.isBlank()) return@runCatching null
        val root = json.parseToJsonElement(body).jsonObject
        val canvasUrl = root["canvasUrl"]?.jsonPrimitive?.content
            ?: root["data"]?.jsonObject?.get("canvasUrl")?.jsonPrimitive?.content
            ?: root["url"]?.jsonPrimitive?.content
        canvasUrl?.takeIf { it.startsWith("https://") && (it.endsWith(".mp4") || it.contains("canvaz")) }
    }.getOrNull()

    private suspend fun fetchItunesHighResArtwork(title: String, artist: String): String? = runCatching {
        val term = URLEncoder.encode("$title $artist", "UTF-8")
        val url = "https://itunes.apple.com/search?term=$term&media=music&entity=song&limit=1"
        val request = Request.Builder().url(url).get().build()
        val (code, body) = okHttpClient.executeString(request)
        if (code !in 200..299) return@runCatching null
        val results = json.parseToJsonElement(body).jsonObject["results"]?.jsonArray ?: return@runCatching null
        val artwork100 = results.firstOrNull()?.jsonObject?.get("artworkUrl100")?.jsonPrimitive?.content
        artwork100?.replace("100x100bb.jpg", "1200x1200bb.jpg")
    }.getOrNull()
}
