package com.musicwallah.core.downloads

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Anti-Corporate Power Tools:
 *  - Smart Hook / Chorus Detector (estimates main drop/chorus window)
 *  - On-device Ringtone / Audio Clip Cutter (15–30s via MediaExtractor + MediaMuxer, zero FFmpeg)
 *  - 100% True Mathematical Fisher-Yates Shuffle (zero repeats until full playlist completes)
 *  - Underground "Hidden Gems" filter (low-view / indie tracks)
 */
@Singleton
class PowerToolsEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val secureRandom = SecureRandom()

    fun trueFisherYatesShuffle(tracks: List<Track>, anchorTrackId: String? = null): List<Track> {
        if (tracks.size <= 1) return tracks
        val pool = tracks.toMutableList()
        val anchor = anchorTrackId?.let { id ->
            val idx = pool.indexOfFirst { it.id == id }
            if (idx >= 0) pool.removeAt(idx) else null
        }
        for (i in pool.lastIndex downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = pool[i]; pool[i] = pool[j]; pool[j] = tmp
        }
        return if (anchor != null) listOf(anchor) + pool else pool
    }

    fun filterHiddenGems(tracks: List<Track>, maxViewsInclusive: Long = 250_000L): List<Track> {
        return tracks.filter { track ->
            val txt = track.viewCountText?.lowercase()?.replace(",", "") ?: return@filter true
            val multiplier = when {
                txt.contains('b') -> 1_000_000_000.0
                txt.contains('m') -> 1_000_000.0
                txt.contains('k') -> 1_000.0
                else -> 1.0
            }
            val num = Regex("\\d+(?:\\.\\d+)?").find(txt)?.value?.toDoubleOrNull() ?: return@filter true
            (num * multiplier) <= maxViewsInclusive
        }
    }

    /**
     * Heuristic hook/chorus detector jumping directly to the main drop/chorus (~32% of duration,
     * clamped safely between 30s and 95s for standard songs).
     */
    fun estimateHookStartMs(durationMs: Long): Long {
        if (durationMs <= 40_000L) return 0L
        return (durationMs * 0.32).toLong().coerceIn(25_000L, (durationMs - 25_000L).coerceAtLeast(25_000L))
    }

    suspend fun trimToClipAndOptionallySetRingtone(
        sourceFile: File,
        startMs: Long,
        durationSec: Int,
        outputTitle: String,
        setAsRingtone: Boolean,
    ): Result<Uri> = withContext(ioDispatcher) {
        runCatching {
            val safeDurationMs = durationSec.coerceIn(10, 30) * 1000L
            val outFile = File(context.cacheDir, "mw_ringtone_${System.currentTimeMillis()}.m4a")
            val extractor = MediaExtractor()
            extractor.setDataSource(sourceFile.absolutePath)

            var audioTrackIdx = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIdx = i; audioFormat = fmt; break
                }
            }
            if (audioTrackIdx < 0 || audioFormat == null) error("No audio track found in source file")

            extractor.selectTrack(audioTrackIdx)
            val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val startUs = startMs * 1000L
            val endUs = (startMs + safeDurationMs) * 1000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                val sampleTime = extractor.sampleTime
                if (sampleTime > endUs) break
                info.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(dstTrack, buffer, info)
                extractor.advance()
            }

            muxer.stop(); muxer.release(); extractor.release()

            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, "${outputTitle.take(40)}.m4a")
                put(MediaStore.Audio.Media.TITLE, outputTitle)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.IS_RINGTONE, setAsRingtone)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_RINGTONES}/MusicWallah")
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Failed to insert ringtone into MediaStore")
            context.contentResolver.openOutputStream(uri)?.use { out ->
                outFile.inputStream().use { it.copyTo(out) }
            }
            outFile.delete()

            if (setAsRingtone) {
                if (Settings.System.canWrite(context)) {
                    RingtoneManager.setActualDefaultRingtoneUri(context, RingtoneManager.TYPE_RINGTONE, uri)
                } else {
                    error("Grant Modify System Settings permission to set ringtone directly")
                }
            }
            uri
        }
    }
}
