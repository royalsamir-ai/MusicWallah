package com.musicwallah.core.extractor

import com.musicwallah.core.database.StreamCacheDao
import com.musicwallah.core.datastore.AccountSessionStore
import com.musicwallah.core.datastore.PlayerPreferencesStore
import com.musicwallah.core.model.AudioQualityPreset
import com.musicwallah.core.model.PlayerPreferences
import com.musicwallah.core.model.VideoQualityPreset
import com.musicwallah.core.network.NetworkModule
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

class LiveStreamResolutionTest {

    private fun userAgentForStreamUrl(url: String): String {
        val query = runCatching { URI(url).rawQuery.orEmpty() }.getOrDefault("")
        val client = query.split('&')
            .firstOrNull { it.startsWith("c=") }
            ?.substringAfter("c=")
            .orEmpty()
        return when {
            client.startsWith("ANDROID_VR", ignoreCase = true) ->
                "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
            client.startsWith("ANDROID", ignoreCase = true) ->
                "com.google.android.youtube/20.10.38 (Linux; U; Android 15; en_US) gzip"
            client.startsWith("IOS_MUSIC", ignoreCase = true) ->
                "com.google.ios.youtubemusic/7.21.50 (iPhone16,2; U; CPU iOS 17_5_1 like Mac OS X)"
            client.startsWith("IOS", ignoreCase = true) ->
                "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            else ->
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        }
    }

    @Test
    fun `resolve and fetch real audio and video bytes for i1o1p_DD6TU and zdz8swOQUqw under 10s`() = runBlocking {
        val json = NetworkModule.provideJson()
        val apiClient = NetworkModule.provideApiOkHttpClient()
        val streamClient = NetworkModule.provideStreamOkHttpClient()

        val prefsStore = mockk<PlayerPreferencesStore>()
        coEvery { prefsStore.snapshot() } returns PlayerPreferences()

        val accountStore = mockk<AccountSessionStore>()
        coEvery { accountStore.getActiveAccountSnapshot() } returns null

        val cacheDao = mockk<StreamCacheDao>(relaxed = true)
        coEvery { cacheDao.get(any()) } returns null

        val newPipe = NewPipeStreamResolver(apiClient, Dispatchers.IO)
        val innerTube = InnerTubeClient(apiClient, json, accountStore, prefsStore, Dispatchers.IO)
        val coordinator = StreamResolutionCoordinator(
            newPipeResolver = newPipe,
            innerTubeClient = innerTube,
            streamCacheDao = cacheDao,
            json = json,
            ioDispatcher = Dispatchers.IO,
        )

        val videoIds = listOf("i1o1p_DD6TU", "zdz8swOQUqw")
        for (vid in videoIds) {
            val startNs = System.nanoTime()
            val result = coordinator.resolve(vid, forceRefresh = true)
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

            assertTrue("Resolution failed for $vid: ${result.exceptionOrNull()?.message}", result.isSuccess)
            val bundle = result.getOrThrow()
            assertTrue("Resolution for $vid took ${elapsedMs}ms (>= 10000ms)", elapsedMs < 10_000L)
            assertTrue("Expected durationMs > 0 for $vid, got ${bundle.durationMs}", bundle.durationMs > 0L)

            val audio = bundle.selectBestAudio(AudioQualityPreset.MAX_256)
            val video = bundle.selectBestVideo(VideoQualityPreset.P1080)
            assertTrue("No playable audio URL for $vid", audio != null && audio.url.isNotBlank())
            assertTrue("No playable video URL for $vid", video != null && video.url.isNotBlank())

            val audioUa = userAgentForStreamUrl(audio!!.url)
            val audioReq = Request.Builder()
                .url(audio.url)
                .header("User-Agent", audioUa)
                .header("Range", "bytes=0-65535")
                .get()
                .build()
            val (audioCode, audioBytes) = streamClient.newCall(audioReq).execute().use { resp ->
                resp.code to (resp.body?.bytes()?.size ?: 0)
            }
            assertTrue("Audio HTTP failed for $vid: code=$audioCode", audioCode == 200 || audioCode == 206)
            assertTrue("Audio bytes == 0 for $vid", audioBytes > 0)

            val videoUa = userAgentForStreamUrl(video!!.url)
            val videoReq = Request.Builder()
                .url(video.url)
                .header("User-Agent", videoUa)
                .header("Range", "bytes=0-65535")
                .get()
                .build()
            val (videoCode, videoBytes) = streamClient.newCall(videoReq).execute().use { resp ->
                resp.code to (resp.body?.bytes()?.size ?: 0)
            }
            assertTrue("Video HTTP failed for $vid: code=$videoCode", videoCode == 200 || videoCode == 206)
            assertTrue("Video bytes == 0 for $vid", videoBytes > 0)

            println(
                "[LIVE TEST] videoId=$vid source=${bundle.debugSourceLabel} " +
                    "resolvedMs=${elapsedMs}ms durationMs=${bundle.durationMs} " +
                    "audioHTTP=$audioCode (${audioBytes}B) videoHTTP=$videoCode (${videoBytes}B)",
            )
        }
    }
}
