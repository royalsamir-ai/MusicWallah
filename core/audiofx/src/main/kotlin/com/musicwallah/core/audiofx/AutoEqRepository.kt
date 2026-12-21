package com.musicwallah.core.audiofx

import android.content.Context
import android.net.Uri
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.AutoEqProfile
import com.musicwallah.core.model.EQ_BAND_FREQUENCIES_HZ
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.executeString
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Provides ~8,850+ AutoEq headphone profiles on-device with zero paid backend:
 *  - Ships 12 popular offline built-in profiles immediately on install.
 *  - Downloads & caches AutoEq's public GitHub INDEX.md locally for instant offline search.
 *  - Evaluates exact ParametricEQ peaking/shelf responses or resamples GraphicEQ curves to 10 bands.
 *  - Supports importing any local ParametricEQ.txt / GraphicEQ.txt file via Android Storage Access Framework.
 */
@Singleton
class AutoEqRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val indexCacheFile: File get() = File(context.filesDir, "autoeq_index_v1.json")
    private var inMemoryIndex: List<AutoEqProfile>? = null

    fun builtInProfiles(): List<AutoEqProfile> = BUILT_IN_PROFILES

    suspend fun searchProfiles(query: String, limit: Int = 80): List<AutoEqProfile> =
        withContext(ioDispatcher) {
            val all = loadIndexOrBuiltIn()
            val q = query.trim().lowercase()
            if (q.isEmpty()) {
                return@withContext (BUILT_IN_PROFILES + all.filterNot { it.isBuiltIn }).take(limit)
            }
            val tokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
            all.filter { profile ->
                val haystack = "${profile.name} ${profile.source}".lowercase()
                tokens.all { haystack.contains(it) }
            }.take(limit)
        }

    suspend fun syncFullAutoEqIndex(forceRefresh: Boolean = false): Result<Int> =
        withContext(ioDispatcher) {
            if (!forceRefresh && indexCacheFile.exists()) {
                val cached = readCachedIndex()
                if (cached.size > 1000) {
                    inMemoryIndex = cached
                    return@withContext Result.success(cached.size)
                }
            }
            runCatching {
                val req = Request.Builder()
                    .url(AUTOEQ_INDEX_URL)
                    .get()
                    .build()
                val (code, body) = okHttpClient.executeString(req)
                if (code !in 200..299) error("AutoEq index HTTP $code")
                val parsed = parseIndexMarkdown(body)
                if (parsed.isEmpty()) error("No AutoEq entries parsed")
                val merged = BUILT_IN_PROFILES + parsed
                indexCacheFile.writeText(json.encodeToString(merged))
                inMemoryIndex = merged
                merged.size
            }
        }

    suspend fun fetchAndResolveProfile(profile: AutoEqProfile): Result<AutoEqProfile> =
        withContext(ioDispatcher) {
            val relPath = profile.relativePath
            if (profile.isBuiltIn || relPath.isNullOrBlank()) {
                return@withContext Result.success(profile)
            }
            runCatching {
                val safeName = profile.name.replace("/", "_")
                val encodedRel = relPath.split("/")
                    .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
                val parametricUrl = "$AUTOEQ_RESULTS_BASE/$encodedRel/${URLEncoder.encode("$safeName ParametricEQ.txt", "UTF-8").replace("+", "%20")}"
                val (pCode, pBody) = okHttpClient.executeString(Request.Builder().url(parametricUrl).get().build())
                if (pCode in 200..299 && pBody.contains("Filter", ignoreCase = true)) {
                    return@runCatching parseAutoEqText(pBody, profile.name, profile.source)
                        ?: error("Could not parse ParametricEQ profile")
                }

                val graphicUrl = "$AUTOEQ_RESULTS_BASE/$encodedRel/${URLEncoder.encode("$safeName GraphicEQ.txt", "UTF-8").replace("+", "%20")}"
                val (gCode, gBody) = okHttpClient.executeString(Request.Builder().url(graphicUrl).get().build())
                if (gCode in 200..299 && gBody.contains("GraphicEQ:", ignoreCase = true)) {
                    return@runCatching parseAutoEqText(gBody, profile.name, profile.source)
                        ?: error("Could not parse GraphicEQ profile")
                }
                error("AutoEq profile files unavailable (HTTP $pCode / $gCode)")
            }
        }

    suspend fun importFromUri(uri: Uri, fallbackName: String = "Imported AutoEq"): Result<AutoEqProfile> =
        withContext(ioDispatcher) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not open selected AutoEq file")
                parseAutoEqText(text, fallbackName, "Local Import")
                    ?: error("Unsupported EQ format. Use AutoEq ParametricEQ.txt or GraphicEQ.txt")
            }
        }

    internal fun parseAutoEqText(text: String, name: String, source: String): AutoEqProfile? {
        if (text.contains("GraphicEQ:", ignoreCase = true)) {
            val data = text.substringAfter("GraphicEQ:").trim()
            val points = data.split(";").mapNotNull { entry ->
                val parts = entry.trim().split(Regex("\\s+"))
                val f = parts.getOrNull(0)?.toDoubleOrNull() ?: return@mapNotNull null
                val g = parts.getOrNull(1)?.toDoubleOrNull() ?: return@mapNotNull null
                f to g
            }.sortedBy { it.first }
            if (points.isEmpty()) return null
            val sampled = EQ_BAND_FREQUENCIES_HZ.map { targetHz ->
                interpolateLogFreq(points, targetHz.toDouble()).toFloat().coerceIn(-12f, 12f)
            }
            val maxPositive = sampled.maxOrNull()?.coerceAtLeast(0f) ?: 0f
            return AutoEqProfile(
                id = "custom_${name.hashCode()}",
                name = name,
                source = source,
                preampDb = (-maxPositive * 0.65f).coerceIn(-12f, 0f),
                tenBandGainsDb = sampled,
                isBuiltIn = true,
            )
        }

        // ParametricEQ parser: Preamp: -6.4 dB / Filter 1: ON PK Fc 105 Hz Gain 2.3 dB Q 0.70
        val preampMatch = Regex("Preamp:\\s*([+-]?\\d+(?:\\.\\d+)?)\\s*dB", RegexOption.IGNORE_CASE).find(text)
        val preampDb = preampMatch?.groupValues?.getOrNull(1)?.toFloatOrNull()?.coerceIn(-15f, 6f) ?: 0f

        val filterRegex = Regex(
            "Filter\\s+\\d+:\\s*ON\\s+(PK|LSC|HSC|LS|HS)\\s+Fc\\s+(\\d+(?:\\.\\d+)?)\\s*Hz\\s+Gain\\s+([+-]?\\d+(?:\\.\\d+)?)\\s*dB(?:\\s+Q\\s+(\\d+(?:\\.\\d+)?))?",
            RegexOption.IGNORE_CASE,
        )
        val filters = filterRegex.findAll(text).mapNotNull { m ->
            val type = m.groupValues[1].uppercase()
            val fc = m.groupValues[2].toDoubleOrNull() ?: return@mapNotNull null
            val gain = m.groupValues[3].toDoubleOrNull() ?: return@mapNotNull null
            val q = m.groupValues.getOrNull(4)?.toDoubleOrNull() ?: 0.707
            ParametricFilterSpec(type, fc, gain, q)
        }.toList()

        if (filters.isEmpty()) return null

        val tenBand = EQ_BAND_FREQUENCIES_HZ.map { centerHz ->
            val totalDb = filters.sumOf { spec -> evaluateFilterDbAt(spec, centerHz.toDouble()) }
            totalDb.toFloat().coerceIn(-12f, 12f)
        }

        return AutoEqProfile(
            id = "peq_${name.hashCode()}",
            name = name,
            source = source,
            preampDb = preampDb,
            tenBandGainsDb = tenBand,
            isBuiltIn = true,
        )
    }

    private fun parseIndexMarkdown(md: String): List<AutoEqProfile> {
        // Matches lines like: - [Sony WH-1000XM5](./oratory1990/over-ear/Sony%20WH-1000XM5) by oratory1990
        val regex = Regex("^-\\s*\\[([^\\]]+)]\\(\\./([^)]+)\\)(?:\\s+by\\s+(.+))?$")
        return md.lineSequence().mapNotNull { line ->
            val m = regex.find(line.trim()) ?: return@mapNotNull null
            val modelName = m.groupValues[1].trim()
            val relPath = java.net.URLDecoder.decode(m.groupValues[2].trim(), "UTF-8")
            val source = m.groupValues.getOrNull(3)?.trim().orEmpty().ifBlank { "AutoEq" }
            AutoEqProfile(
                id = "${source}_${modelName}".lowercase().replace(Regex("[^a-z0-9]+"), "_"),
                name = modelName,
                source = source,
                relativePath = relPath,
                isBuiltIn = false,
            )
        }.distinctBy { it.id }.toList()
    }

    private fun loadIndexOrBuiltIn(): List<AutoEqProfile> {
        inMemoryIndex?.let { return it }
        if (indexCacheFile.exists()) {
            val cached = readCachedIndex()
            if (cached.isNotEmpty()) {
                inMemoryIndex = cached
                return cached
            }
        }
        return BUILT_IN_PROFILES
    }

    private fun readCachedIndex(): List<AutoEqProfile> = runCatching {
        json.decodeFromString<List<AutoEqProfile>>(indexCacheFile.readText())
    }.getOrDefault(emptyList())

    private fun interpolateLogFreq(points: List<Pair<Double, Double>>, targetHz: Double): Double {
        if (targetHz <= points.first().first) return points.first().second
        if (targetHz >= points.last().first) return points.last().second
        val targetLog = ln(targetHz)
        for (i in 0 until points.lastIndex) {
            val (f0, g0) = points[i]
            val (f1, g1) = points[i + 1]
            if (targetHz in f0..f1) {
                val l0 = ln(f0)
                val l1 = ln(f1)
                val t = if (abs(l1 - l0) < 1e-6) 0.0 else (targetLog - l0) / (l1 - l0)
                return g0 + t * (g1 - g0)
            }
        }
        return 0.0
    }

    private fun evaluateFilterDbAt(spec: ParametricFilterSpec, freqHz: Double): Double {
        val sr = 48_000.0
        val w0 = 2.0 * PI * spec.fc.coerceIn(18.0, 20_000.0) / sr
        val w = 2.0 * PI * freqHz.coerceIn(18.0, 20_000.0) / sr
        val a = 10.0.pow(spec.gainDb / 40.0)
        val alpha = sin(w0) / (2.0 * spec.q.coerceAtLeast(0.1))
        val cs = cos(w0)

        val b0: Double; val b1: Double; val b2: Double; val a0: Double; val a1: Double; val a2: Double
        when (spec.type) {
            "LS", "LSC" -> {
                val s = 2.0 * sqrt(a) * alpha
                a0 = (a + 1.0) + (a - 1.0) * cs + s
                b0 = a * ((a + 1.0) - (a - 1.0) * cs + s) / a0
                b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cs) / a0
                b2 = a * ((a + 1.0) - (a - 1.0) * cs - s) / a0
                a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cs) / a0
                a2 = ((a + 1.0) + (a - 1.0) * cs - s) / a0
            }
            "HS", "HSC" -> {
                val s = 2.0 * sqrt(a) * alpha
                a0 = (a + 1.0) - (a - 1.0) * cs + s
                b0 = a * ((a + 1.0) + (a - 1.0) * cs + s) / a0
                b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cs) / a0
                b2 = a * ((a + 1.0) + (a - 1.0) * cs - s) / a0
                a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cs) / a0
                a2 = ((a + 1.0) - (a - 1.0) * cs - s) / a0
            }
            else -> {
                a0 = 1.0 + alpha / a
                b0 = (1.0 + alpha * a) / a0
                b1 = (-2.0 * cs) / a0
                b2 = (1.0 - alpha * a) / a0
                a1 = (-2.0 * cs) / a0
                a2 = (1.0 - alpha / a) / a0
            }
        }
        val cosW = cos(w); val sinW = sin(w)
        val cos2W = cos(2.0 * w); val sin2W = sin(2.0 * w)
        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = -b1 * sinW - b2 * sin2W
        val denRe = 1.0 + a1 * cosW + a2 * cos2W
        val denIm = -a1 * sinW - a2 * sin2W
        val magSq = (numRe * numRe + numIm * numIm) / (denRe * denRe + denIm * denIm).coerceAtLeast(1e-18)
        return 10.0 * log10(magSq.coerceAtLeast(1e-12))
    }

    private data class ParametricFilterSpec(val type: String, val fc: Double, val gainDb: Double, val q: Double)

    companion object {
        private const val AUTOEQ_INDEX_URL =
            "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/INDEX.md"
        private const val AUTOEQ_RESULTS_BASE =
            "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"

        private val BUILT_IN_PROFILES = listOf(
            AutoEqProfile("mw_flat", "Flat Studio Reference", "Music Wallah", preampDb = 0f, tenBandGainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f), isBuiltIn = true),
            AutoEqProfile("mw_xm5", "Sony WH-1000XM5 (Harman)", "oratory1990", preampDb = -4.2f, tenBandGainsDb = listOf(1.5f, -0.5f, -3.2f, -2.1f, 0.8f, 2.2f, 3.0f, 1.8f, 0.5f, 2.4f), isBuiltIn = true),
            AutoEqProfile("mw_xm4", "Sony WF-1000XM4 (Harman)", "oratory1990", preampDb = -3.8f, tenBandGainsDb = listOf(1.2f, -1.0f, -2.4f, -0.8f, 0.4f, 1.6f, 2.8f, 3.4f, 2.0f, 1.5f), isBuiltIn = true),
            AutoEqProfile("mw_app2", "Apple AirPods Pro 2", "oratory1990", preampDb = -2.4f, tenBandGainsDb = listOf(1.6f, 0.5f, -0.8f, -0.4f, 0.2f, 0.6f, 1.2f, 0.9f, -0.5f, 1.2f), isBuiltIn = true),
            AutoEqProfile("mw_hd600", "Sennheiser HD 600", "oratory1990", preampDb = -5.5f, tenBandGainsDb = listOf(5.2f, 3.8f, 1.0f, -1.2f, -0.6f, -0.4f, 0.2f, 0.8f, 1.5f, 2.2f), isBuiltIn = true),
            AutoEqProfile("mw_m50x", "Audio-Technica ATH-M50x", "oratory1990", preampDb = -4.0f, tenBandGainsDb = listOf(0.8f, -0.6f, -2.2f, -1.4f, 0.9f, 1.8f, 2.4f, 1.1f, -1.2f, 1.6f), isBuiltIn = true),
            AutoEqProfile("mw_chu2", "Moondrop Chu II (IEM)", "crinacle", preampDb = -2.8f, tenBandGainsDb = listOf(1.0f, 0.2f, -0.6f, -0.2f, 0.5f, 1.1f, 0.8f, -0.4f, 0.6f, 1.5f), isBuiltIn = true),
            AutoEqProfile("mw_kz", "KZ ZSN Pro X (IEM)", "crinacle", preampDb = -4.5f, tenBandGainsDb = listOf(0.5f, -1.5f, -2.6f, -1.0f, 1.2f, 1.8f, 0.4f, -3.5f, -2.8f, 0.2f), isBuiltIn = true),
            AutoEqProfile("mw_op2", "OnePlus Buds Pro 2", "AutoEq Community", preampDb = -3.4f, tenBandGainsDb = listOf(0.4f, -1.2f, -2.4f, -1.0f, 0.6f, 1.4f, 2.1f, 1.6f, 0.2f, 1.2f), isBuiltIn = true),
            AutoEqProfile("mw_buds2p", "Samsung Galaxy Buds2 Pro", "oratory1990", preampDb = -2.5f, tenBandGainsDb = listOf(1.1f, 0.3f, -0.9f, -0.4f, 0.3f, 0.5f, 0.8f, -1.0f, -0.6f, 1.4f), isBuiltIn = true),
            AutoEqProfile("mw_jbl760", "JBL Tune 760NC", "rtings", preampDb = -3.6f, tenBandGainsDb = listOf(2.0f, 0.8f, -1.5f, -1.0f, 0.6f, 1.5f, 2.2f, 1.8f, 0.4f, 1.0f), isBuiltIn = true),
            AutoEqProfile("mw_dt770", "Beyerdynamic DT 770 Pro", "oratory1990", preampDb = -5.2f, tenBandGainsDb = listOf(4.2f, 2.4f, -1.8f, 0.6f, 1.2f, 2.0f, 1.4f, -2.8f, -3.4f, 0.8f), isBuiltIn = true),
        )
    }
}
