package com.musicwallah.core.extractor

import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.datastore.AccountSessionStore
import com.musicwallah.core.datastore.PlayerPreferencesStore
import com.musicwallah.core.model.AccountSession
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.AuthHeaderBuilder
import com.musicwallah.core.network.executeString
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Direct on-device InnerTube client executing against music.youtube.com & www.youtube.com.
 * Zero proxy servers. Supports optional authenticated multi-account SAPISIDHASH signing.
 */
@Singleton
class InnerTubeClient @Inject constructor(
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val accountSessionStore: AccountSessionStore,
    private val preferencesStore: PlayerPreferencesStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun browse(
        browseId: String,
        params: String? = null,
        continuation: String? = null,
        useAuth: Boolean = true,
    ): JsonObject {
        val payload = buildJsonObject {
            put("context", buildMusicContext())
            put("browseId", browseId)
            params?.let { put("params", it) }
        }
        val url = buildString {
            append("$MUSIC_API_BASE/browse?prettyPrint=false")
            if (!continuation.isNullOrBlank()) {
                append("&ctoken=$continuation&continuation=$continuation&type=next")
            }
        }
        return postJson(url, payload, useMusicOrigin = true, useAuth = useAuth)
    }

    suspend fun search(
        query: String,
        params: String? = null,
        continuation: String? = null,
    ): JsonObject {
        val payload = buildJsonObject {
            put("context", buildMusicContext())
            put("query", query)
            params?.let { put("params", it) }
        }
        val url = buildString {
            append("$MUSIC_API_BASE/search?prettyPrint=false")
            if (!continuation.isNullOrBlank()) {
                append("&ctoken=$continuation&continuation=$continuation&type=next")
            }
        }
        return postJson(url, payload, useMusicOrigin = true, useAuth = true)
    }

    suspend fun searchSuggestions(query: String): JsonObject {
        val payload = buildJsonObject {
            put("context", buildMusicContext())
            put("input", query)
        }
        return postJson(
            url = "$MUSIC_API_BASE/music/get_search_suggestions?prettyPrint=false",
            payload = payload,
            useMusicOrigin = true,
            useAuth = true,
        )
    }

    suspend fun nextMusic(videoId: String, playlistId: String? = null): JsonObject {
        val payload = buildJsonObject {
            put("context", buildMusicContext())
            put("videoId", videoId)
            playlistId?.let { put("playlistId", it) }
            put("enablePersistentPlaylistPanel", true)
            put("isAudioOnly", true)
        }
        return postJson(
            url = "$MUSIC_API_BASE/next?prettyPrint=false",
            payload = payload,
            useMusicOrigin = true,
            useAuth = true,
        )
    }

    suspend fun playerAndroid(
        videoId: String,
        poToken: String? = null,
        visitorData: String? = null,
    ): JsonObject {
        val prefs = preferencesStore.snapshot()
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "ANDROID")
                    put("clientVersion", ANDROID_CLIENT_VERSION)
                    put("androidSdkVersion", 35)
                    put("hl", prefs.languageCode)
                    put("gl", prefs.countryCode)
                    if (!visitorData.isNullOrBlank()) {
                        put("visitorData", visitorData)
                    }
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            if (!poToken.isNullOrBlank()) {
                putJsonObject("serviceIntegrityDimensions") {
                    put("poToken", poToken)
                }
            }
        }
        val extraHeaders = buildMap {
            put("User-Agent", ANDROID_USER_AGENT)
            put("X-YouTube-Client-Name", "3")
            put("X-YouTube-Client-Version", ANDROID_CLIENT_VERSION)
            if (!visitorData.isNullOrBlank()) put("X-Goog-Visitor-Id", visitorData)
        }
        return postJson(
            url = "$YOUTUBE_API_BASE/player?prettyPrint=false",
            payload = payload,
            useMusicOrigin = false,
            useAuth = false,
            includeWebHeaders = false,
            extraHeaders = extraHeaders,
        )
    }

    suspend fun fetchFreshVisitorData(): String? = withContext(ioDispatcher) {
        runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/sw.js_data")
                .header("User-Agent", ANDROID_VR_USER_AGENT)
                .get()
                .build()
            val (code, body) = okHttpClient.executeString(req)
            if (code !in 200..299) return@runCatching null
            val match = Regex("\"(Cg[A-Za-z0-9%_-]{20,})\"").find(body)
                ?: return@runCatching null
            java.net.URLDecoder.decode(match.groupValues[1], "UTF-8")
        }.getOrNull()
    }

    suspend fun playerAndroidVr(videoId: String, visitorData: String? = null): JsonObject {
        val prefs = preferencesStore.snapshot()
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "ANDROID_VR")
                    put("clientVersion", "1.61.48")
                    put("deviceMake", "Oculus")
                    put("deviceModel", "Quest 3")
                    put("osName", "Android")
                    put("osVersion", "12L")
                    put("androidSdkVersion", 32)
                    put("hl", prefs.languageCode)
                    put("gl", prefs.countryCode)
                    if (!visitorData.isNullOrBlank()) {
                        put("visitorData", visitorData)
                    }
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        val headers = buildMap {
            put("User-Agent", ANDROID_VR_USER_AGENT)
            put("X-YouTube-Client-Name", "28")
            put("X-YouTube-Client-Version", "1.61.48")
            if (!visitorData.isNullOrBlank()) put("X-Goog-Visitor-Id", visitorData)
        }
        return postJson(
            url = "$YOUTUBE_API_BASE/player?prettyPrint=false",
            payload = payload,
            useMusicOrigin = false,
            useAuth = false,
            includeWebHeaders = false,
            extraHeaders = headers,
        )
    }

    suspend fun playerMweb(
        videoId: String,
        poToken: String,
        visitorData: String?,
        signatureTimestamp: Int,
        clientVersion: String? = null,
    ): JsonObject {
        val prefs = preferencesStore.snapshot()
        val ver = clientVersion?.takeIf { it.isNotBlank() } ?: MWEB_CLIENT_VERSION
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "MWEB")
                    put("clientVersion", ver)
                    put("hl", prefs.languageCode)
                    put("gl", prefs.countryCode)
                    if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            putJsonObject("playbackContext") {
                putJsonObject("contentPlaybackContext") {
                    put("signatureTimestamp", signatureTimestamp)
                }
            }
            putJsonObject("serviceIntegrityDimensions") {
                put("poToken", poToken)
            }
        }
        val headers = buildMap {
            put("User-Agent", WebViewPoTokenHarvester.MWEB_USER_AGENT)
            put("Origin", "https://m.youtube.com")
            put("X-Origin", "https://m.youtube.com")
            put("Referer", "https://m.youtube.com/watch?v=$videoId")
            put("X-YouTube-Client-Name", "2")
            put("X-YouTube-Client-Version", ver)
            if (!visitorData.isNullOrBlank()) put("X-Goog-Visitor-Id", visitorData)
        }
        return postJson(
            url = "https://m.youtube.com/youtubei/v1/player?prettyPrint=false",
            payload = payload,
            useMusicOrigin = false,
            useAuth = false,
            includeWebHeaders = false,
            extraHeaders = headers,
        )
    }

    suspend fun playerWebRemix(
        videoId: String,
        poToken: String,
        visitorData: String?,
        signatureTimestamp: Int,
        clientVersion: String? = null,
    ): JsonObject {
        val prefs = preferencesStore.snapshot()
        val ver = clientVersion?.takeIf { it.isNotBlank() } ?: WEB_REMIX_VERSION
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", ver)
                    put("hl", prefs.languageCode)
                    put("gl", prefs.countryCode)
                    if (!visitorData.isNullOrBlank()) put("visitorData", visitorData)
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            putJsonObject("playbackContext") {
                putJsonObject("contentPlaybackContext") {
                    put("signatureTimestamp", signatureTimestamp)
                }
            }
            putJsonObject("serviceIntegrityDimensions") {
                put("poToken", poToken)
            }
        }
        val headers = buildMap {
            put("User-Agent", WebViewPoTokenHarvester.MWEB_USER_AGENT)
            put("Origin", AuthHeaderBuilder.MUSIC_ORIGIN)
            put("X-Origin", AuthHeaderBuilder.MUSIC_ORIGIN)
            put("Referer", "${AuthHeaderBuilder.MUSIC_ORIGIN}/watch?v=$videoId")
            put("X-YouTube-Client-Name", "67")
            put("X-YouTube-Client-Version", ver)
            if (!visitorData.isNullOrBlank()) put("X-Goog-Visitor-Id", visitorData)
        }
        return postJson(
            url = "$MUSIC_API_BASE/player?prettyPrint=false",
            payload = payload,
            useMusicOrigin = true,
            useAuth = true,
            includeWebHeaders = false,
            extraHeaders = headers,
        )
    }

    suspend fun playerIos(videoId: String): JsonObject {
        val prefs = preferencesStore.snapshot()
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "IOS")
                    put("clientVersion", IOS_CLIENT_VERSION)
                    put("deviceMake", "Apple")
                    put("deviceModel", "iPhone16,2")
                    put("osName", "iPhone")
                    put("osVersion", "18.3.2.22D82")
                    put("hl", prefs.languageCode)
                    put("gl", prefs.countryCode)
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        return postJson(
            url = "$YOUTUBE_API_BASE/player?prettyPrint=false",
            payload = payload,
            useMusicOrigin = false,
            useAuth = false,
            includeWebHeaders = false,
            extraHeaders = mapOf(
                "User-Agent" to IOS_USER_AGENT,
                "X-YouTube-Client-Name" to "5",
                "X-YouTube-Client-Version" to IOS_CLIENT_VERSION,
            ),
        )
    }

    suspend fun playerTvEmbedded(videoId: String): JsonObject {
        val prefs = preferencesStore.snapshot()
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "TVHTML5_SIMPLY_EMBEDDED_PLAYER")
                    put("clientVersion", "2.0")
                    put("hl", prefs.languageCode)
                    put("gl", prefs.countryCode)
                }
                putJsonObject("thirdParty") {
                    put("embedUrl", "https://www.youtube.com/")
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        return postJson(
            url = "$YOUTUBE_API_BASE/player?prettyPrint=false",
            payload = payload,
            useMusicOrigin = false,
            useAuth = false,
            includeWebHeaders = false,
            extraHeaders = mapOf(
                "User-Agent" to "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version",
                "X-YouTube-Client-Name" to "85",
                "X-YouTube-Client-Version" to "2.0",
            ),
        )
    }

    suspend fun playerIosMusic(videoId: String): JsonObject {
        val prefs = preferencesStore.snapshot()
        val payload = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "IOS_MUSIC")
                    put("clientVersion", "7.21.50")
                    put("deviceMake", "Apple")
                    put("deviceModel", "iPhone16,2")
                    put("hl", prefs.languageCode)
                    put("gl", prefs.countryCode)
                }
            }
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
        return postJson(
            url = "$MUSIC_API_BASE/player?prettyPrint=false",
            payload = payload,
            useMusicOrigin = true,
            useAuth = false,
            includeWebHeaders = false,
            extraHeaders = mapOf(
                "User-Agent" to IOS_MUSIC_USER_AGENT,
                "X-YouTube-Client-Name" to "26",
                "X-YouTube-Client-Version" to "7.21.50",
            ),
        )
    }

    suspend fun fetchComments(videoId: String, continuation: String? = null): JsonObject {
        val payload = buildJsonObject {
            put("context", buildWebYouTubeContext())
            if (continuation.isNullOrBlank()) {
                put("videoId", videoId)
            } else {
                put("continuation", continuation)
            }
        }
        return postJson(
            url = "$YOUTUBE_API_BASE/next?prettyPrint=false",
            payload = payload,
            useMusicOrigin = false,
            useAuth = true,
        )
    }

    suspend fun createComment(commentText: String, createCommentParams: String): JsonObject {
        val payload = buildJsonObject {
            put("context", buildWebYouTubeContext())
            put("commentText", commentText)
            put("createCommentParams", createCommentParams)
        }
        return postJson(
            url = "$YOUTUBE_API_BASE/comment/create_comment?prettyPrint=false",
            payload = payload,
            useMusicOrigin = false,
            useAuth = true,
        )
    }

    suspend fun fetchAccountMenu(sessionOverride: AccountSession? = null): JsonObject {
        val payload = buildJsonObject {
            put("context", buildMusicContext())
            put("deviceTheme", "DEVICE_THEME_SUPPORTED")
        }
        return postJson(
            url = "$MUSIC_API_BASE/account/account_menu?prettyPrint=false",
            payload = payload,
            useMusicOrigin = true,
            useAuth = true,
            sessionOverride = sessionOverride,
        )
    }

    /**
     * Optional "Send back to Google" playback history ping.
     * Fires strictly when the user has enabled sendHistoryToGoogle and signed into an account.
     */
    suspend fun pingPlaybackHistory(trackingUrl: String): Result<Unit> = withContext(ioDispatcher) {
        val prefs = preferencesStore.snapshot()
        if (!prefs.sendHistoryToGoogle) return@withContext Result.success(Unit)
        val account = accountSessionStore.getActiveAccountSnapshot()
            ?: return@withContext Result.success(Unit)

        runCatching {
            val separator = if (trackingUrl.contains('?')) '&' else '?'
            val url = "${trackingUrl}${separator}ver=2&c=WEB_REMIX&cver=$WEB_REMIX_VERSION"
            val req = Request.Builder()
                .url(url)
                .header("Cookie", account.cookieHeader)
                .header("Authorization", AuthHeaderBuilder.buildSapisidHash(account.sapisid, AuthHeaderBuilder.MUSIC_ORIGIN))
                .header("Origin", AuthHeaderBuilder.MUSIC_ORIGIN)
                .header("X-Origin", AuthHeaderBuilder.MUSIC_ORIGIN)
                .get()
                .build()
            okHttpClient.executeString(req)
            Unit
        }
    }

    private suspend fun buildMusicContext(): JsonObject {
        val prefs = preferencesStore.snapshot()
        return buildJsonObject {
            putJsonObject("client") {
                put("clientName", "WEB_REMIX")
                put("clientVersion", WEB_REMIX_VERSION)
                put("hl", prefs.languageCode)
                put("gl", prefs.countryCode)
                put("platform", "DESKTOP")
            }
            putJsonObject("user") {
                put("lockedSafetyMode", false)
            }
        }
    }

    private suspend fun buildWebYouTubeContext(): JsonObject {
        val prefs = preferencesStore.snapshot()
        return buildJsonObject {
            putJsonObject("client") {
                put("clientName", "WEB")
                put("clientVersion", "2.20261201.00.00")
                put("hl", prefs.languageCode)
                put("gl", prefs.countryCode)
            }
        }
    }

    private suspend fun postJson(
        url: String,
        payload: JsonObject,
        useMusicOrigin: Boolean,
        useAuth: Boolean,
        sessionOverride: AccountSession? = null,
        includeWebHeaders: Boolean = true,
        extraHeaders: Map<String, String> = emptyMap(),
    ): JsonObject = withContext(ioDispatcher) {
        val origin = if (useMusicOrigin) AuthHeaderBuilder.MUSIC_ORIGIN else AuthHeaderBuilder.YOUTUBE_ORIGIN
        val session = if (useAuth) sessionOverride ?: accountSessionStore.getActiveAccountSnapshot() else null

        val builder = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("Accept", "*/*")
            .apply {
                if (includeWebHeaders) {
                    header("Origin", origin)
                    header("X-Origin", origin)
                    header("Referer", "$origin/")
                    header("X-YouTube-Client-Name", if (useMusicOrigin) "67" else "1")
                    header("X-YouTube-Client-Version", if (useMusicOrigin) WEB_REMIX_VERSION else "2.20261201.00.00")
                }
                extraHeaders.forEach { (k, v) -> header(k, v) }
            }
            .post(payload.toString().toRequestBody(jsonMediaType))

        if (session != null && session.isAuthenticated) {
            builder.header("Cookie", session.cookieHeader)
            builder.header("Authorization", AuthHeaderBuilder.buildSapisidHash(session.sapisid, origin))
            builder.header("X-Goog-AuthUser", session.authUserIndex.toString())
            session.pageId?.takeIf { it.isNotBlank() }?.let {
                builder.header("X-Goog-PageId", it)
            }
        }

        val (code, body) = okHttpClient.executeString(builder.build())
        if (code !in 200..299) {
            error("InnerTube HTTP $code for $url")
        }
        json.parseToJsonElement(body).jsonObject
    }

    companion object {
        private const val MUSIC_API_BASE = "https://music.youtube.com/youtubei/v1"
        private const val YOUTUBE_API_BASE = "https://www.youtube.com/youtubei/v1"
        private const val WEB_REMIX_VERSION = "1.20261201.01.00"
        private const val MWEB_CLIENT_VERSION = "2.20261218.00.00"
        private const val ANDROID_CLIENT_VERSION = "20.10.38"
        private const val ANDROID_USER_AGENT =
            "com.google.android.youtube/20.10.38 (Linux; U; Android 15; en_US) gzip"
        private const val ANDROID_VR_USER_AGENT =
            "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        private const val IOS_CLIENT_VERSION = "20.10.4"
        private const val IOS_USER_AGENT =
            "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        private const val IOS_MUSIC_USER_AGENT =
            "com.google.ios.youtubemusic/7.21.50 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X)"
    }
}
