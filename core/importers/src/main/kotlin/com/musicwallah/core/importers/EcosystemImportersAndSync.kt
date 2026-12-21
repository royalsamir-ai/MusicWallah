package com.musicwallah.core.importers

import android.content.Context
import android.net.Uri
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.database.MusicWallahDatabase
import com.musicwallah.core.model.ArtistRef
import com.musicwallah.core.model.MediaKind
import com.musicwallah.core.model.Track
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.executeString
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * External playlist importers (Spotify & Apple Music public URLs — zero API keys),
 * Last.fm / ListenBrainz scrobbling, Discord Rich Presence payload builder, and
 * 100% local JSON/SQLite backup & restore.
 */
@Singleton
class EcosystemImportersAndSync @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val database: MusicWallahDatabase,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    /**
     * Parses public Spotify playlist URL via embed HTML meta extraction (no OAuth token needed).
     */
    suspend fun importPublicSpotifyPlaylist(playlistUrl: String): Result<List<Pair<String, String>>> =
        withContext(ioDispatcher) {
            runCatching {
                val id = Regex("playlist/([a-zA-Z0-9]+)").find(playlistUrl)?.groupValues?.getOrNull(1)
                    ?: error("Invalid Spotify playlist URL")
                val embedUrl = "https://open.spotify.com/embed/playlist/$id"
                val (code, html) = okHttpClient.executeString(Request.Builder().url(embedUrl).get().build())
                if (code !in 200..299) error("Spotify embed HTTP $code")
                val titles = Regex("\"title\":\"([^\"]+)\",\"subtitle\":\"([^\"]+)\"").findAll(html)
                    .map { it.groupValues[1] to it.groupValues[2].replace("\\u00A0", " ") }
                    .distinct()
                    .toList()
                if (titles.isEmpty()) error("No tracks extracted from Spotify playlist")
                titles
            }
        }

    /**
     * Parses public Apple Music playlist URL via schema.org JSON-LD blocks (no token needed).
     */
    suspend fun importPublicAppleMusicPlaylist(playlistUrl: String): Result<List<Pair<String, String>>> =
        withContext(ioDispatcher) {
            runCatching {
                val (code, html) = okHttpClient.executeString(Request.Builder().url(playlistUrl).get().build())
                if (code !in 200..299) error("Apple Music HTTP $code")
                val pairs = Regex("\"name\":\"([^\"]+)\",\"byArtist\":\\[\\{\"name\":\"([^\"]+)\"").findAll(html)
                    .map { it.groupValues[1] to it.groupValues[2] }
                    .distinct()
                    .toList()
                if (pairs.isEmpty()) error("No tracks found in Apple Music link")
                pairs
            }
        }

    suspend fun scrobbleListenBrainz(token: String, track: Track): Result<Boolean> = withContext(ioDispatcher) {
        runCatching {
            val payload = """
                {"listen_type":"single","payload":[{"listened_at":${System.currentTimeMillis() / 1000},"track_metadata":{"artist_name":"${escapeJson(track.artistDisplay)}","track_name":"${escapeJson(track.title)}"}}]}
            """.trimIndent()
            val req = Request.Builder()
                .url("https://api.listenbrainz.org/1/submit-listens")
                .header("Authorization", "Token ${token.trim()}")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            val (code, _) = okHttpClient.executeString(req)
            code in 200..299
        }
    }

    suspend fun scrobbleLastFm(
        apiKey: String,
        apiSecret: String,
        sessionKey: String,
        track: Track,
    ): Result<Boolean> = withContext(ioDispatcher) {
        runCatching {
            val ts = (System.currentTimeMillis() / 1000L).toString()
            val params = sortedMapOf(
                "api_key" to apiKey,
                "artist" to track.artistDisplay,
                "method" to "track.scrobble",
                "sk" to sessionKey,
                "timestamp" to ts,
                "track" to track.title,
            )
            val sigRaw = params.entries.joinToString("") { "${it.key}${it.value}" } + apiSecret
            val apiSig = md5Hex(sigRaw)
            val form = params.entries.joinToString("&") {
                "${it.key}=${java.net.URLEncoder.encode(it.value, "UTF-8")}"
            } + "&api_sig=$apiSig&format=json"
            val req = Request.Builder()
                .url("https://ws.audioscrobbler.com/2.0/")
                .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                .build()
            val (code, _) = okHttpClient.executeString(req)
            code in 200..299
        }
    }

    fun buildDiscordPresencePayload(track: Track): String = buildJsonObject {
        put("op", 3)
        put("d", buildJsonObject {
            put("since", System.currentTimeMillis())
            put("status", "online")
            put("afk", false)
            put("activities", kotlinx.serialization.json.buildJsonArray {
                add(buildJsonObject {
                    put("name", "Music Wallah")
                    put("type", 2) // LISTENING
                    put("details", track.title)
                    put("state", track.artistDisplay)
                })
            })
        })
    }.toString()

    suspend fun exportLocalSqliteBackup(): Result<File> = withContext(ioDispatcher) {
        runCatching {
            database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
            val dbFile = context.getDatabasePath("music_wallah.db")
            val backupDir = File(context.filesDir, "backups").apply { mkdirs() }
            val out = File(backupDir, "music_wallah_backup_${System.currentTimeMillis()}.db")
            dbFile.copyTo(out, overwrite = true)
            out
        }
    }

    suspend fun restoreLocalSqliteBackup(sourceUri: Uri): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            val dbFile = context.getDatabasePath("music_wallah.db")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                dbFile.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Could not read backup file")
            Unit
        }
    }

    private fun md5Hex(input: String): String =
        MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun escapeJson(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")
}
