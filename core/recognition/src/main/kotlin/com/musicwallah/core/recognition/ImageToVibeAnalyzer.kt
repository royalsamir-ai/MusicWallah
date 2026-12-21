package com.musicwallah.core.recognition

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.palette.graphics.Palette
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.VibeAnalysis
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * On-device Image-to-Vibe mood analyzer:
 * Reads any gallery photo/screenshot locally, extracts dominant Palette colors + HSV warmth/energy,
 * and maps visual atmosphere straight to a curated music search query. Zero uploads.
 */
@Singleton
class ImageToVibeAnalyzer @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun analyzeImageUri(uri: Uri): Result<VibeAnalysis> = withContext(ioDispatcher) {
        runCatching {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bmp = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            } ?: error("Unable to decode selected image")

            val palette = Palette.from(bmp).maximumColorCount(16).generate()
            val swatches = listOfNotNull(
                palette.dominantSwatch,
                palette.vibrantSwatch,
                palette.mutedSwatch,
                palette.darkVibrantSwatch,
                palette.lightVibrantSwatch,
            )
            bmp.recycle()

            val colors = swatches.map { it.rgb }.ifEmpty { listOf(Color.DKGRAY) }
            val hexes = colors.map { String.format("#%06X", 0xFFFFFF and it) }

            val hsv = FloatArray(3)
            var totalSat = 0f
            var totalVal = 0f
            var warmCount = 0
            colors.forEach { rgb ->
                Color.colorToHSV(rgb, hsv)
                totalSat += hsv[1]
                totalVal += hsv[2]
                if (hsv[0] < 70f || hsv[0] > 300f) warmCount++
            }
            val avgSat = totalSat / colors.size
            val avgVal = totalVal / colors.size
            val warmth = warmCount.toFloat() / colors.size.toFloat()

            val (mood, query) = when {
                avgVal < 0.30f && avgSat < 0.45f -> "Midnight Noir" to "dark moody late night chill songs"
                avgVal < 0.38f && avgSat >= 0.45f -> "Cyber Neon Drive" to "synthwave phonk night drive bass"
                warmth > 0.6f && avgSat > 0.55f -> "Golden Sunset Energy" to "upbeat indie pop sunset dance hits"
                warmth > 0.55f && avgVal > 0.65f -> "Warm Acoustic Cafe" to "warm acoustic romantic coffeehouse songs"
                warmth <= 0.45f && avgVal > 0.65f -> "Skyline Breeze" to "dreamy chill pop lo-fi happy vibes"
                avgSat < 0.30f -> "Minimal Rain & Focus" to "calm piano lofi rain study instrumental"
                else -> "Electric Groove" to "trending alt indie electronic mix"
            }

            VibeAnalysis(
                paletteColorsHex = hexes,
                moodLabel = mood,
                searchQuery = query,
                energyScore = (avgSat * 0.6f + avgVal * 0.4f).coerceIn(0f, 1f),
                warmthScore = warmth.coerceIn(0f, 1f),
            )
        }
    }
}
