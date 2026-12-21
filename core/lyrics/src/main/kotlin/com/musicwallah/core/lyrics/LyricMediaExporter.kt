package com.musicwallah.core.lyrics

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.LyricLine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sin

/**
 * Generates:
 *  1. High-resolution shareable Lyric Card PNG with subtle "Music Wallah" badge + community link.
 *  2. On-device 9:16 Vertical Lyric Video Reel MP4 (1080x1920 H.264 via MediaCodec + MediaMuxer + Canvas).
 */
@Singleton
class LyricMediaExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun exportLyricCardUri(
        title: String,
        artist: String,
        lines: List<String>,
        accentColor: Int = Color.parseColor("#ED9BB0"),
        communityLink: String = "Music Wallah",
    ): Result<Uri> = withContext(ioDispatcher) {
        runCatching {
            val width = 1080
            val height = 1350
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val bgPaint = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, width.toFloat(), height.toFloat(),
                    intArrayOf(Color.parseColor("#FEF5EC"), Color.parseColor("#FCE9EF"), Color.parseColor("#F0EAF8")),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFBF6") }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#252A45")
                style = Paint.Style.STROKE
                strokeWidth = 6f
            }
            canvas.drawRoundRect(RectF(64f, 160f, width - 64f, height - 160f), 48f, 48f, cardPaint)
            canvas.drawRoundRect(RectF(64f, 160f, width - 64f, height - 160f), 48f, 48f, borderPaint)

            val lyricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#252A45")
                textSize = 58f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            var y = 330f
            lines.take(6).forEach { line ->
                y = drawWrappedText(canvas, line, 120f, y, width - 240f, 76f, lyricPaint) + 28f
            }

            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D86B8B")
                textSize = 36f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText(title, 120f, height - 290f, metaPaint)

            metaPaint.color = Color.parseColor("#5C5E78")
            metaPaint.textSize = 30f
            metaPaint.typeface = Typeface.DEFAULT
            canvas.drawText(artist, 120f, height - 240f, metaPaint)

            // Subtle viral badge
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#7B66B0")
                textSize = 26f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            canvas.drawText("♪ Music Wallah  •  $communityLink", 120f, height - 92f, badgePaint)

            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val outFile = File(dir, "mw_lyric_card_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }
            bmp.recycle()

            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }
    }

    suspend fun exportVerticalReelMp4(
        title: String,
        artist: String,
        lines: List<LyricLine>,
        startMs: Long,
        durationSec: Int = 12,
        accentColor: Int = Color.parseColor("#ED9BB0"),
        communityLink: String = "Music Wallah",
        onProgress: (Float) -> Unit = {},
    ): Result<Uri> = withContext(ioDispatcher) {
        runCatching {
            val width = 720
            val height = 1280 // 9:16 vertical reel (fast on-device H.264 encode)
            val fps = 24
            val totalFrames = (durationSec.coerceIn(5, 30) * fps)
            val bitRate = 4_000_000

            val tempFile = File(context.cacheDir, "mw_reel_${System.currentTimeMillis()}.mp4")
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val inputSurface = codec.createInputSurface()
            codec.start()

            val muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D86B8B"); textSize = 34f; typeface = Typeface.DEFAULT_BOLD
            }
            val lyricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#252A45"); textSize = 46f; typeface = Typeface.DEFAULT_BOLD
            }
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#7B66B0"); textSize = 24f; typeface = Typeface.DEFAULT_BOLD
            }

            try {
                for (frameIdx in 0 until totalFrames) {
                    val tSec = frameIdx.toFloat() / fps.toFloat()
                    val currentTimeMs = startMs + (tSec * 1000f).toLong()

                    val canvas = inputSurface.lockCanvas(null)
                    val pulse = (0.5f + 0.5f * sin(tSec * 2.4f))
                    val bgShader = LinearGradient(
                        0f, 0f, width.toFloat(), height.toFloat(),
                        intArrayOf(
                            Color.parseColor("#FEF5EC"),
                            blendAlpha(accentColor, 0.25f + pulse * 0.20f),
                            Color.parseColor("#F0EAF8"),
                        ),
                        floatArrayOf(0f, 0.5f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                    val bgPaint = Paint().apply { shader = bgShader }
                    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

                    canvas.drawText(title.take(28), 54f, 140f, titlePaint)
                    titlePaint.color = Color.parseColor("#5C5E78")
                    titlePaint.textSize = 26f
                    canvas.drawText(artist.take(36), 54f, 182f, titlePaint)
                    titlePaint.color = Color.parseColor("#D86B8B")
                    titlePaint.textSize = 34f

                    val activeIdx = lines.indexOfLast { it.timeMs <= currentTimeMs }.coerceAtLeast(0)
                    var y = 480f
                    for (offset in -1..2) {
                        val line = lines.getOrNull(activeIdx + offset) ?: continue
                        val isActive = offset == 0
                        lyricPaint.alpha = if (isActive) 255 else 105
                        lyricPaint.textSize = if (isActive) 48f else 36f
                        y = drawWrappedText(canvas, line.text, 54f, y, width - 108f, if (isActive) 62f else 48f, lyricPaint) + 26f
                    }
                    lyricPaint.alpha = 255

                    canvas.drawText("♪ Music Wallah • $communityLink", 54f, height - 76f, badgePaint)
                    inputSurface.unlockCanvasAndPost(canvas)

                    drainEncoder(codec, muxer, bufferInfo, endOfStream = false, trackIndex, muxerStarted) { idx, started ->
                        trackIndex = idx; muxerStarted = started
                    }
                    onProgress((frameIdx + 1).toFloat() / totalFrames.toFloat())
                }

                codec.signalEndOfInputStream()
                drainEncoder(codec, muxer, bufferInfo, endOfStream = true, trackIndex, muxerStarted) { idx, started ->
                    trackIndex = idx; muxerStarted = started
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
                runCatching { inputSurface.release() }
                if (muxerStarted) runCatching { muxer.stop() }
                runCatching { muxer.release() }
            }

            saveVideoToGallery(tempFile)
        }
    }

    private fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        currentTrackIndex: Int,
        currentlyStarted: Boolean,
        onState: (Int, Boolean) -> Unit,
    ) {
        var trackIndex = currentTrackIndex
        var started = currentlyStarted
        while (true) {
            val status = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
            when {
                status == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) break
                status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    started = true
                    onState(trackIndex, started)
                }
                status >= 0 -> {
                    val data = codec.getOutputBuffer(status)
                    if (data != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && started) {
                        data.position(bufferInfo.offset)
                        data.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, data, bufferInfo)
                    }
                    codec.releaseOutputBuffer(status, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    private fun saveVideoToGallery(file: File): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/MusicWallah")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        }
        file.delete()
        return uri
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        lineHeight: Float,
        paint: Paint,
    ): Float {
        var y = startY
        val words = text.split(" ")
        var line = ""
        for (w in words) {
            val test = if (line.isEmpty()) w else "$line $w"
            if (paint.measureText(test) > maxWidth && line.isNotEmpty()) {
                canvas.drawText(line, x, y, paint)
                line = w
                y += lineHeight
            } else {
                line = test
            }
        }
        if (line.isNotEmpty()) {
            canvas.drawText(line, x, y, paint)
            y += lineHeight
        }
        return y
    }

    private fun blendAlpha(color: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255).toInt()
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }
}
