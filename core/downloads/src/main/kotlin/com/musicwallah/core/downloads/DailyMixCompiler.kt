package com.musicwallah.core.downloads

import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.database.PlaybackHistoryDao
import com.musicwallah.core.database.TrackDao
import com.musicwallah.core.model.ArtistRef
import com.musicwallah.core.model.Track
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks local listening habits, time-of-day routines, and skip rates in Room DB
 * to auto-compile a nightly "Daily Mix" for Zero-Data Mode Wi-Fi pre-downloading.
 */
@Singleton
class DailyMixCompiler @Inject constructor(
    private val playbackHistoryDao: PlaybackHistoryDao,
    private val trackDao: TrackDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun compileDailyMix(maxTracks: Int = 25): List<Track> = withContext(ioDispatcher) {
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val history = playbackHistoryDao.observeRecent(limit = 500).first()
        val liked = trackDao.observeLikedTracks().first().map { e ->
            Track(
                id = e.id,
                title = e.title,
                artists = listOf(ArtistRef(null, e.albumName ?: "Liked Track")),
                durationMs = e.durationMs,
                thumbnailUrl = e.thumbnailUrl,
                highResThumbnailUrl = e.highResThumbnailUrl,
            )
        }

        val scored = history.groupBy { it.trackId }.map { (trackId, entries) ->
            val plays = entries.count { !it.skipped }
            val skips = entries.count { it.skipped }
            val timeAffinity = entries.count { kotlin.math.abs(it.hourOfDay - currentHour) <= 2 }
            val score = plays * 2.0 + timeAffinity * 1.5 - skips * 2.5
            val latest = entries.maxByOrNull { it.playedAtMs }!!
            score to Track(
                id = trackId,
                title = latest.title,
                artists = listOf(ArtistRef(null, latest.artistDisplay.ifBlank { "Artist" })),
                durationMs = latest.durationMs,
                thumbnailUrl = latest.thumbnailUrl,
                highResThumbnailUrl = latest.thumbnailUrl,
            )
        }.filter { it.first > 0.0 }
            .sortedByDescending { it.first }
            .map { it.second }

        (liked + scored).distinctBy { it.id }.take(maxTracks)
    }
}
