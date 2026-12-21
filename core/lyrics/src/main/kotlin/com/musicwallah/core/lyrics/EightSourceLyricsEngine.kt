package com.musicwallah.core.lyrics

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.LyricsSourceId
import com.musicwallah.core.model.SubtitleOption
import com.musicwallah.core.model.SyncedLyrics
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.executeString
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 8-Source Synced Lyrics Engine with per-song source switching & local caching:
 *  1. SimpMusic Lyrics   2. LRCLIB         3. BetterLyrics   4. KuGou
 *  5. NetEase            6. lrc.red        7. Spotify Lyrics 8. YouTube Transcripts
 *  + Custom local .lrc file import via Android SAF.
 */
@Singleton
class EightSourceLyricsEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val cache = ConcurrentHashMap<String, SyncedLyrics>()

    suspend fun fetchLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        preferredSource: LyricsSourceId? = null,
        youtubeSubtitles: List<SubtitleOption> = emptyList(),
    ): Result<SyncedLyrics> = withContext(ioDispatcher) {
        val cacheKey = "$videoId:${preferredSource?.name ?: "auto"}"
        cache[cacheKey]?.let { return@withContext Result.success(it) }

        val order = if (preferredSource != null) {
            listOf(preferredSource)
        } else {
            listOf(
                LyricsSourceId.SIMPMUSIC,
                LyricsSourceId.LRCLIB,
                LyricsSourceId.BETTER_LYRICS,
                LyricsSourceId.NETEASE,
                LyricsSourceId.KUGOU,
                LyricsSourceId.LRC_RED,
                LyricsSourceId.SPOTIFY,
                LyricsSourceId.YOUTUBE_TRANSCRIPT,
            )
        }

        for (src in order) {
            val attempt = when (src) {
                LyricsSourceId.SIMPMUSIC -> fetchSimpMusic(videoId, title, artist)
                LyricsSourceId.LRCLIB -> fetchLrclib(videoId, title, artist, durationMs)
                LyricsSourceId.BETTER_LYRICS -> fetchBetterLyrics(videoId, title, artist)
                LyricsSourceId.KUGOU -> fetchKuGou(videoId, title, artist, durationMs)
                LyricsSourceId.NETEASE -> fetchNetEase(videoId, title, artist)
                LyricsSourceId.LRC_RED -> fetchLrcRed(videoId, title, artist)
                LyricsSourceId.SPOTIFY -> fetchSpotifyProxy(videoId, title, artist)
                LyricsSourceId.YOUTUBE_TRANSCRIPT -> fetchYouTubeTranscript(videoId, title, artist, youtubeSubtitles)
                LyricsSourceId.CUSTOM_LOCAL -> null
            }
            if (attempt != null && attempt.lines.isNotEmpty()) {
                val romanized = attempt.copy(
                    lines = attempt.lines.map { line ->
                        line.copy(romanizedText = Transliterator.romanize(line.text))
                    },
                )
                cache[cacheKey] = romanized
                return@withContext Result.success(romanized)
            }
        }
        Result.failure(NoSuchElementException("No synced lyrics found across 8 providers for \"$title\""))
    }

    suspend fun importCustomLrc(uri: Uri, videoId: String, title: String, artist: String): Result<SyncedLyrics> =
        withContext(ioDispatcher) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read selected .lrc file")
                val lines = LrcParser.parseLrc(raw).ifEmpty { LrcParser.parsePlainText(raw) }
                if (lines.isEmpty()) error("Selected .lrc file contains no lyrics")
                val lyrics = SyncedLyrics(
                    videoId = videoId,
                    title = title,
                    artist = artist,
                    source = LyricsSourceId.CUSTOM_LOCAL,
                    lines = lines.map { it.copy(romanizedText = Transliterator.romanize(it.text)) },
                    isSynced = raw.contains(Regex("\\[\\d{1,2}:\\d{2}")),
                    plainText = raw,
                )
                cache["$videoId:${LyricsSourceId.CUSTOM_LOCAL.name}"] = lyrics
                lyrics
            }
        }

    private suspend fun fetchSimpMusic(videoId: String, title: String, artist: String): SyncedLyrics? = runCatching {
        val (code, body) = okHttpClient.executeString(
            Request.Builder().url("https://api.simpmusic.org/v1/lyrics/$videoId").get().build(),
        )
        if (code !in 200..299) return@runCatching null
        val root = json.parseToJsonElement(body).jsonObject
        val data = root["data"]?.jsonArray?.firstOrNull()?.jsonObject ?: root
        val synced = data["syncedLyrics"]?.jsonPrimitive?.content
        val plain = data["plainLyrics"]?.jsonPrimitive?.content.orEmpty()
        buildSynced(videoId, title, artist, LyricsSourceId.SIMPMUSIC, synced, plain)
    }.getOrNull()

    private suspend fun fetchLrclib(videoId: String, title: String, artist: String, durationMs: Long): SyncedLyrics? = runCatching {
        val t = enc(title); val a = enc(artist); val dur = (durationMs / 1000L).coerceAtLeast(0L)
        val url = "https://lrclib.net/api/get?track_name=$t&artist_name=$a&duration=$dur"
        val (code, body) = okHttpClient.executeString(Request.Builder().url(url).get().build())
        val obj = if (code in 200..299) {
            json.parseToJsonElement(body).jsonObject
        } else {
            val (sCode, sBody) = okHttpClient.executeString(
                Request.Builder().url("https://lrclib.net/api/search?q=${enc("$title $artist")}").get().build(),
            )
            if (sCode !in 200..299) return@runCatching null
            json.parseToJsonElement(sBody).jsonArray.firstOrNull()?.jsonObject ?: return@runCatching null
        }
        buildSynced(
            videoId, title, artist, LyricsSourceId.LRCLIB,
            obj["syncedLyrics"]?.jsonPrimitive?.content,
            obj["plainLyrics"]?.jsonPrimitive?.content.orEmpty(),
        )
    }.getOrNull()

    private suspend fun fetchBetterLyrics(videoId: String, title: String, artist: String): SyncedLyrics? = runCatching {
        val url = "https://lyrics-api.boidu.dev/getLyrics?s=${enc(title)}&a=${enc(artist)}"
        val (code, body) = okHttpClient.executeString(Request.Builder().url(url).get().build())
        if (code !in 200..299) return@runCatching null
        val obj = json.parseToJsonElement(body).jsonObject
        val lrc = obj["ttml"]?.jsonPrimitive?.content ?: obj["lyrics"]?.jsonPrimitive?.content ?: return@runCatching null
        val lines = if (lrc.contains("<p ", true)) LrcParser.parseVttOrTtml(lrc) else LrcParser.parseLrc(lrc)
        if (lines.isEmpty()) null else SyncedLyrics(videoId, title, artist, LyricsSourceId.BETTER_LYRICS, lines, true, lrc)
    }.getOrNull()

    private suspend fun fetchKuGou(videoId: String, title: String, artist: String, durationMs: Long): SyncedLyrics? = runCatching {
        val searchUrl = "https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&keyword=${enc("$artist - $title")}&duration=$durationMs"
        val (code, body) = okHttpClient.executeString(Request.Builder().url(searchUrl).get().build())
        if (code !in 200..299) return@runCatching null
        val first = json.parseToJsonElement(body).jsonObject["candidates"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@runCatching null
        val id = first["id"]?.jsonPrimitive?.content ?: return@runCatching null
        val key = first["accesskey"]?.jsonPrimitive?.content ?: return@runCatching null
        val dlUrl = "https://lyrics.kugou.com/download?ver=1&client=pc&id=$id&accesskey=$key&fmt=lrc&charset=utf8"
        val (dCode, dBody) = okHttpClient.executeString(Request.Builder().url(dlUrl).get().build())
        if (dCode !in 200..299) return@runCatching null
        val b64 = json.parseToJsonElement(dBody).jsonObject["content"]?.jsonPrimitive?.content ?: return@runCatching null
        val decoded = String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8)
        buildSynced(videoId, title, artist, LyricsSourceId.KUGOU, decoded, decoded)
    }.getOrNull()

    private suspend fun fetchNetEase(videoId: String, title: String, artist: String): SyncedLyrics? = runCatching {
        val sUrl = "https://music.163.com/api/search/get?s=${enc("$title $artist")}&type=1&limit=1"
        val (code, body) = okHttpClient.executeString(Request.Builder().url(sUrl).header("Referer", "https://music.163.com/").get().build())
        if (code !in 200..299) return@runCatching null
        val songId = json.parseToJsonElement(body).jsonObject["result"]?.jsonObject?.get("songs")?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content ?: return@runCatching null
        val (lCode, lBody) = okHttpClient.executeString(
            Request.Builder().url("https://music.163.com/api/song/lyric?id=$songId&lv=1&kv=1&tv=-1").get().build(),
        )
        if (lCode !in 200..299) return@runCatching null
        val lrc = json.parseToJsonElement(lBody).jsonObject["lrc"]?.jsonObject?.get("lyric")?.jsonPrimitive?.content
        buildSynced(videoId, title, artist, LyricsSourceId.NETEASE, lrc, lrc.orEmpty())
    }.getOrNull()

    private suspend fun fetchLrcRed(videoId: String, title: String, artist: String): SyncedLyrics? = runCatching {
        val url = "https://lrc.red/api/lyrics?title=${enc(title)}&artist=${enc(artist)}"
        val (code, body) = okHttpClient.executeString(Request.Builder().url(url).get().build())
        if (code !in 200..299) return@runCatching null
        val obj = json.parseToJsonElement(body).jsonObject
        val synced = obj["lrc"]?.jsonPrimitive?.content ?: obj["syncedLyrics"]?.jsonPrimitive?.content
        buildSynced(videoId, title, artist, LyricsSourceId.LRC_RED, synced, obj["plain"]?.jsonPrimitive?.content.orEmpty())
    }.getOrNull()

    private suspend fun fetchSpotifyProxy(videoId: String, title: String, artist: String): SyncedLyrics? = runCatching {
        // Public LRCLIB/Spotify-mirrored fallback query endpoint (zero cookies required)
        val url = "https://spotify-lyric-api-984e7b4face0.herokuapp.com/?q=${enc("$title $artist")}"
        val (code, body) = okHttpClient.executeString(Request.Builder().url(url).get().build())
        if (code !in 200..299) return@runCatching null
        val linesArr = json.parseToJsonElement(body).jsonObject["lines"]?.jsonArray ?: return@runCatching null
        val lines = linesArr.mapNotNull { item ->
            val o = item.jsonObject
            val ms = o["startTimeMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: return@mapNotNull null
            val txt = o["words"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            com.musicwallah.core.model.LyricLine(timeMs = ms, text = txt)
        }
        if (lines.isEmpty()) null else SyncedLyrics(videoId, title, artist, LyricsSourceId.SPOTIFY, lines, true)
    }.getOrNull()

    private suspend fun fetchYouTubeTranscript(
        videoId: String,
        title: String,
        artist: String,
        subtitles: List<SubtitleOption>,
    ): SyncedLyrics? = runCatching {
        val chosen = subtitles.firstOrNull { !it.isAutoGenerated } ?: subtitles.firstOrNull() ?: return@runCatching null
        val (code, body) = okHttpClient.executeString(Request.Builder().url(chosen.url).get().build())
        if (code !in 200..299) return@runCatching null
        val lines = LrcParser.parseVttOrTtml(body)
        if (lines.isEmpty()) null else SyncedLyrics(videoId, title, artist, LyricsSourceId.YOUTUBE_TRANSCRIPT, lines, true, body)
    }.getOrNull()

    private fun buildSynced(
        videoId: String,
        title: String,
        artist: String,
        source: LyricsSourceId,
        syncedRaw: String?,
        plainRaw: String,
    ): SyncedLyrics? {
        val parsed = if (!syncedRaw.isNullOrBlank()) LrcParser.parseLrc(syncedRaw) else emptyList()
        return when {
            parsed.isNotEmpty() -> SyncedLyrics(videoId, title, artist, source, parsed, true, plainRaw.ifBlank { syncedRaw.orEmpty() })
            plainRaw.isNotBlank() -> SyncedLyrics(videoId, title, artist, source, LrcParser.parsePlainText(plainRaw), false, plainRaw)
            else -> null
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
