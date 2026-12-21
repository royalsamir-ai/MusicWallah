package com.musicwallah.core.recognition

import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.database.PlaybackHistoryDao
import com.musicwallah.core.model.Track
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.executeString
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.CopyOnWriteArraySet
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Smart Discovery Engine:
 *  - AiSList AI-Artist Skip Filter (bundled + optional GitHub sync)
 *  - On-device AI Taste Reader & Replay Mix generator from local Room listening history
 *  - Radio Builder query generator
 */
@Singleton
class SmartDiscoveryEngine @Inject constructor(
    private val playbackHistoryDao: PlaybackHistoryDao,
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val aiArtistBlocklist = CopyOnWriteArraySet(
        setOf(
            "ai music generator",
            "suno ai",
            "udio ai",
            "boomy",
            "mubert",
            "soundraw",
        ),
    )

    @Volatile var aiFilterEnabled: Boolean = true

    fun isBlockedAiArtist(track: Track): Boolean {
        if (!aiFilterEnabled) return false
        val artist = track.artistDisplay.lowercase()
        val title = track.title.lowercase()
        return aiArtistBlocklist.any { blocked ->
            artist.contains(blocked) || title.contains("[ai cover]") || title.contains("(ai generated)")
        }
    }

    fun filterRadioTracks(tracks: List<Track>): List<Track> =
        if (!aiFilterEnabled) tracks else tracks.filterNot(::isBlockedAiArtist)

    suspend fun syncAiSList(listUrl: String = DEFAULT_AISLIST_URL): Result<Int> =
        withContext(ioDispatcher) {
            runCatching {
                val (code, body) = okHttpClient.executeString(Request.Builder().url(listUrl).get().build())
                if (code !in 200..299) error("AiSList HTTP $code")
                val entries = body.lineSequence()
                    .map { it.trim().lowercase() }
                    .filter { it.isNotBlank() && !it.startsWith("#") }
                    .toList()
                aiArtistBlocklist.addAll(entries)
                aiArtistBlocklist.size
            }
        }

    suspend fun buildReplayMixIds(limit: Int = 30): List<String> = withContext(ioDispatcher) {
        playbackHistoryDao.observeRecent(limit = 500).first()
            .filter { !it.skipped }
            .groupingBy { it.trackId }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }
    }

    suspend fun readTasteProfile(): String = withContext(ioDispatcher) {
        val recent = playbackHistoryDao.observeRecent(limit = 200).first()
        if (recent.isEmpty()) {
            return@withContext "Play a few tracks so Music Wallah can map your taste on-device."
        }
        val topArtist = recent.groupingBy { it.artistDisplay.ifBlank { "Independent" } }
            .eachCount().maxByOrNull { it.value }?.key ?: "Mixed"
        val peakHour = recent.groupingBy { it.hourOfDay }.eachCount().maxByOrNull { it.value }?.key ?: 21
        val vibeWindow = when (peakHour) {
            in 5..11 -> "Morning Focus Listener"
            in 12..17 -> "Afternoon Groove Seeker"
            in 18..22 -> "Prime-Time Sonic Explorer"
            else -> "Late-Night Audiophile"
        }
        "$vibeWindow • Heavy rotation: $topArtist • Peak hour: ${peakHour}:00"
    }

    companion object {
        private const val DEFAULT_AISLIST_URL =
            "https://raw.githubusercontent.com/MusicWallah/AiSList/main/artists.txt"
    }
}
