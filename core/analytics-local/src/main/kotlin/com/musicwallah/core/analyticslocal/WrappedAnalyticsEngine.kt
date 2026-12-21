package com.musicwallah.core.analyticslocal

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.FileProvider
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.database.PlaybackHistoryDao
import com.musicwallah.core.model.WrappedSummary
import com.musicwallah.core.remoteconfig.RemoteConfigManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 100% On-Device Listening Calendar, Monthly Recap, Annual Music Wallah Wrapped,
 * and shareable Bill-Style "Listening Receipt" PNG renderer.
 */
@Singleton
class WrappedAnalyticsEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playbackHistoryDao: PlaybackHistoryDao,
    private val remoteConfigManager: RemoteConfigManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun buildSummary(daysBack: Int = 365, periodLabel: String = "Wrapped 2026"): WrappedSummary =
        withContext(ioDispatcher) {
            val cutoff = System.currentTimeMillis() - (daysBack * 24L * 60L * 60L * 1000L)
            val rows = playbackHistoryDao.observeRecent(limit = 2000).first()
                .filter { it.playedAtMs >= cutoff }
            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

            val totalMs = rows.sumOf { if (it.playedMs > 0L) it.playedMs else it.durationMs.coerceAtMost(240_000L) }
            val dayCounts = rows.groupingBy { dateFmt.format(Date(it.playedAtMs)) }.eachCount()
            val peakHour = rows.groupingBy { it.hourOfDay }.eachCount().maxByOrNull { it.value }?.key ?: 21

            val topTracks = rows.groupingBy { it.title.ifBlank { it.trackId } }
                .eachCount().entries.sortedByDescending { it.value }.take(8).map { it.key to it.value }
            val topArtists = rows.groupingBy { it.artistDisplay.ifBlank { "Independent" } }
                .eachCount().entries.sortedByDescending { it.value }.take(6).map { it.key to it.value }

            WrappedSummary(
                periodLabel = periodLabel,
                totalMinutes = totalMs / 60_000L,
                totalPlays = rows.size,
                uniqueTracks = rows.map { it.trackId }.distinct().size,
                streakDays = computeStreakDays(dayCounts.keys),
                peakHour = peakHour,
                topTracks = topTracks,
                topArtists = topArtists,
                activeDayCounts = dayCounts,
            )
        }

    suspend fun exportListeningReceiptPng(summary: WrappedSummary): Result<Uri> =
        withContext(ioDispatcher) {
            runCatching {
                val width = 1080
                val height = 1600
                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.drawColor(Color.parseColor("#FEF5EC")) // Exact Music Wallah brand cream

                val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#252A45") // Exact bunny outline berry-navy ink
                    typeface = Typeface.MONOSPACE
                }

                val accentPink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#ED9BB0")
                }
                canvas.drawRect(0f, 0f, width.toFloat(), 18f, accentPink)

                ink.textSize = 48f; ink.isFakeBoldText = true; ink.textAlign = Paint.Align.CENTER
                canvas.drawText("MUSIC WALLAH", width / 2f, 110f, ink)
                ink.textSize = 26f; ink.isFakeBoldText = false; ink.color = Color.parseColor("#7B66B0")
                canvas.drawText("LISTENING RECEIPT • ${summary.periodLabel.uppercase()}", width / 2f, 160f, ink)
                canvas.drawText("--------------------------------------------", width / 2f, 208f, ink)
                ink.color = Color.parseColor("#252A45")

                ink.textAlign = Paint.Align.LEFT; ink.textSize = 28f
                var y = 265f
                canvas.drawText("TOTAL MINUTES", 72f, y, ink)
                ink.textAlign = Paint.Align.RIGHT
                canvas.drawText("${summary.totalMinutes} MIN", width - 72f, y, ink)
                y += 46f
                ink.textAlign = Paint.Align.LEFT
                canvas.drawText("TOTAL PLAYS", 72f, y, ink)
                ink.textAlign = Paint.Align.RIGHT
                canvas.drawText("${summary.totalPlays}", width - 72f, y, ink)
                y += 46f
                ink.textAlign = Paint.Align.LEFT
                canvas.drawText("STREAK / PEAK HOUR", 72f, y, ink)
                ink.textAlign = Paint.Align.RIGHT
                canvas.drawText("${summary.streakDays}d / ${summary.peakHour}:00", width - 72f, y, ink)

                y += 60f; ink.textAlign = Paint.Align.CENTER
                canvas.drawText("--------------------------------------------", width / 2f, y, ink)
                y += 50f; ink.textAlign = Paint.Align.LEFT; ink.isFakeBoldText = true
                canvas.drawText("TOP TRACKS", 72f, y, ink)
                ink.isFakeBoldText = false; y += 44f
                summary.topTracks.take(8).forEachIndexed { idx, (title, plays) ->
                    ink.textAlign = Paint.Align.LEFT
                    canvas.drawText("${idx + 1}. ${title.take(26)}", 72f, y, ink)
                    ink.textAlign = Paint.Align.RIGHT
                    canvas.drawText("x$plays", width - 72f, y, ink)
                    y += 42f
                }

                y += 30f; ink.textAlign = Paint.Align.CENTER
                canvas.drawText("--------------------------------------------", width / 2f, y, ink)
                y += 50f; ink.textAlign = Paint.Align.LEFT; ink.isFakeBoldText = true
                canvas.drawText("TOP ARTISTS", 72f, y, ink)
                ink.isFakeBoldText = false; y += 44f
                summary.topArtists.take(5).forEach { (artist, plays) ->
                    ink.textAlign = Paint.Align.LEFT
                    canvas.drawText(artist.take(28), 72f, y, ink)
                    ink.textAlign = Paint.Align.RIGHT
                    canvas.drawText("$plays plays", width - 72f, y, ink)
                    y += 42f
                }

                val community = remoteConfigManager.config.value.communityLink
                ink.textAlign = Paint.Align.CENTER; ink.textSize = 24f; ink.color = Color.parseColor("#5C5E78")
                canvas.drawText("AD-FREE • PRIVATE LISTENING RECEIPT", width / 2f, height - 110f, ink)
                canvas.drawText("♪ Music Wallah • $community", width / 2f, height - 70f, ink)

                val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                val outFile = File(dir, "mw_receipt_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
                bmp.recycle()
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            }
        }

    private fun computeStreakDays(days: Set<String>): Int {
        if (days.isEmpty()) return 0
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        var streak = 0
        var cursor = System.currentTimeMillis()
        while (days.contains(fmt.format(Date(cursor)))) {
            streak++
            cursor -= 24L * 60L * 60L * 1000L
        }
        return streak
    }
}
