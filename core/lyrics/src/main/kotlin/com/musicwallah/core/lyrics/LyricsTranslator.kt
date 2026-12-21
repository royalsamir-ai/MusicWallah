package com.musicwallah.core.lyrics

import com.musicwallah.core.common.CryptoVault
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.LyricLine
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.executeString
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Live lyrics translation supporting:
 *  - Optional user-supplied Gemini / OpenAI API key (stored encrypted via CryptoVault)
 *  - Zero-cost MyMemory public translation API fallback
 */
@Singleton
class LyricsTranslator @Inject constructor(
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val cryptoVault: CryptoVault,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private var encryptedUserGeminiKey: String? = null

    fun setUserGeminiApiKey(rawKey: String?) {
        encryptedUserGeminiKey = rawKey?.takeIf { it.isNotBlank() }?.let { cryptoVault.encrypt(it.trim()) }
    }

    suspend fun translateLines(lines: List<LyricLine>, targetLang: String = "en"): Result<List<LyricLine>> =
        withContext(ioDispatcher) {
            if (lines.isEmpty()) return@withContext Result.success(emptyList())
            val userKey = cryptoVault.decryptOrNull(encryptedUserGeminiKey)
            if (!userKey.isNullOrBlank()) {
                translateWithGemini(lines, targetLang, userKey).onSuccess { return@withContext Result.success(it) }
            }
            translateWithMyMemory(lines, targetLang)
        }

    private suspend fun translateWithGemini(
        lines: List<LyricLine>,
        targetLang: String,
        apiKey: String,
    ): Result<List<LyricLine>> = runCatching {
        val joined = lines.joinToString("\n") { it.text }
        val payload = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    putJsonArray("parts") {
                        addJsonObject {
                            put("text", "Translate each lyric line into $targetLang preserving exact line count and poetic meaning. Return ONLY translated lines separated by newlines:\n$joined")
                        }
                    }
                }
            }
        }
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val (code, body) = okHttpClient.executeString(req)
        if (code !in 200..299) error("Gemini HTTP $code")
        val text = json.parseToJsonElement(body).jsonObject["candidates"]?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("text")?.jsonPrimitive?.content.orEmpty()
        val outLines = text.lines().map { it.trim() }
        lines.mapIndexed { idx, line -> line.copy(translatedText = outLines.getOrNull(idx) ?: line.text) }
    }

    private suspend fun translateWithMyMemory(
        lines: List<LyricLine>,
        targetLang: String,
    ): Result<List<LyricLine>> = runCatching {
        lines.mapIndexed { idx, line ->
            if (idx > 40) return@mapIndexed line
            val q = URLEncoder.encode(line.text, "UTF-8")
            val url = "https://api.mymemory.translated.net/get?q=$q&langpair=autodetect|$targetLang"
            val translated = runCatching {
                val (code, body) = okHttpClient.executeString(Request.Builder().url(url).get().build())
                if (code !in 200..299) null
                else json.parseToJsonElement(body).jsonObject["responseData"]?.jsonObject?.get("translatedText")?.jsonPrimitive?.content
            }.getOrNull()
            line.copy(translatedText = translated?.takeIf { it.isNotBlank() } ?: line.text)
        }
    }
}
