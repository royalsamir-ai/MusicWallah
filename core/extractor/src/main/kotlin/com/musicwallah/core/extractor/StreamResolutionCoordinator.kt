package com.musicwallah.core.extractor

import android.net.Uri
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.database.CachedStreamEntity
import com.musicwallah.core.database.StreamCacheDao
import com.musicwallah.core.model.StreamBundle
import com.musicwallah.core.model.StreamSourceEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multi-tier on-device stream resolver with single-flight deduplication and
 * on-device WebView BotGuard PoToken harvesting so streams never hit YouTube's
 * 1 MiB 403 cutoff.
 */
@Singleton
class StreamResolutionCoordinator @Inject constructor(
    private val newPipeResolver: NewPipeStreamResolver,
    private val innerTubeClient: InnerTubeClient,
    private val pipedFallbackResolver: PipedFallbackResolver,
    private val poTokenHarvester: WebViewPoTokenHarvester,
    private val streamCacheDao: StreamCacheDao,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val memoryCache = ConcurrentHashMap<String, StreamBundle>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Result<StreamBundle>>>()

    suspend fun resolve(videoId: String, forceRefresh: Boolean = false): Result<StreamBundle> =
        withContext(ioDispatcher) {
            if (!forceRefresh) {
                memoryCache[videoId]?.takeIf { !it.isExpired() }?.let {
                    return@withContext Result.success(it)
                }
                readRoomCache(videoId)?.takeIf { !it.isExpired() }?.let { cached ->
                    memoryCache[videoId] = cached
                    return@withContext Result.success(cached.copy(engine = StreamSourceEngine.ROOM_CACHE))
                }
            }

            // Single-flight dedupe if ExoPlayer & UI request the same track concurrently
            val newDeferred = CompletableDeferred<Result<StreamBundle>>()
            val existing = inFlight.putIfAbsent(videoId, newDeferred)
            if (existing != null) {
                return@withContext existing.await()
            }

            try {
                val result = resolveFresh(videoId, forcePoHarvest = forceRefresh)
                result.onSuccess { bundle ->
                    memoryCache[videoId] = bundle
                    writeRoomCache(bundle)
                }
                newDeferred.complete(result)
                result
            } catch (t: Throwable) {
                val fail = Result.failure<StreamBundle>(t)
                newDeferred.complete(fail)
                fail
            } finally {
                inFlight.remove(videoId, newDeferred)
            }
        }

    suspend fun invalidate(videoId: String) = withContext(ioDispatcher) {
        memoryCache.remove(videoId)
        streamCacheDao.delete(videoId)
    }

    private suspend fun resolveFresh(videoId: String, forcePoHarvest: Boolean): Result<StreamBundle> {
        val errors = mutableListOf<String>()

        // 1. Harvest or reuse cached on-device BotGuard PoToken so googlevideo serves full tracks (>1 MiB)
        val pot = poTokenHarvester.getOrHarvestToken(videoId, forceRefresh = forcePoHarvest)
        if (pot != null) {
            runCatching {
                val raw = innerTubeClient.playerAndroid(
                    videoId = videoId,
                    poToken = pot.poToken,
                    visitorData = pot.visitorData,
                )
                InnerTubeParser.parsePlayerStreamBundle(raw, videoId)
                    ?: error("ANDROID+poToken returned no playable formats")
            }.onSuccess { bundle ->
                return Result.success(attachPoToken(bundle, pot.poToken))
            }.onFailure { errors.add("InnerTube(Android+PoT): ${it.message}") }
        }

        // 2. NewPipeExtractor (on-device cipher decoding)
        newPipeResolver.resolve(videoId)
            .onSuccess { bundle ->
                if (bundle.audioStreams.isNotEmpty() || bundle.videoStreams.isNotEmpty() || !bundle.hlsManifestUrl.isNullOrBlank()) {
                    return Result.success(attachPoToken(bundle, pot?.poToken))
                }
            }
            .onFailure { errors.add("NewPipe: ${it.message}") }

        // 3. Direct InnerTube ANDROID player
        runCatching {
            val raw = innerTubeClient.playerAndroid(videoId)
            InnerTubeParser.parsePlayerStreamBundle(raw, videoId)
                ?: error("ANDROID returned no playable formats")
        }.onSuccess { return Result.success(attachPoToken(it, pot?.poToken)) }
            .onFailure { errors.add("InnerTube(Android): ${it.message}") }

        // 4. Direct InnerTube ANDROID_VR player
        runCatching {
            val raw = innerTubeClient.playerAndroidVr(videoId)
            InnerTubeParser.parsePlayerStreamBundle(raw, videoId)
                ?: error("ANDROID_VR returned no playable formats")
        }.onSuccess { return Result.success(attachPoToken(it, pot?.poToken)) }
            .onFailure { errors.add("InnerTube(VR): ${it.message}") }

        // 5. Direct InnerTube IOS_MUSIC player
        runCatching {
            val raw = innerTubeClient.playerIosMusic(videoId)
            InnerTubeParser.parsePlayerStreamBundle(raw, videoId)
                ?: error("IOS_MUSIC returned no playable formats")
        }.onSuccess { return Result.success(attachPoToken(it, pot?.poToken)) }
            .onFailure { errors.add("InnerTube(iOS): ${it.message}") }

        // 6. Failover: Public Piped API instances
        pipedFallbackResolver.resolve(videoId)
            .onSuccess { return Result.success(it) }
            .onFailure { errors.add("Piped: ${it.message}") }

        return Result.failure(
            IllegalStateException("Unable to resolve playable streams for $videoId [${errors.joinToString(" | ")}]"),
        )
    }

    private fun attachPoToken(bundle: StreamBundle, poToken: String?): StreamBundle {
        if (poToken.isNullOrBlank()) return bundle
        fun appendPot(url: String): String {
            if (url.contains("pot=")) return url
            val sep = if (url.contains('?')) '&' else '?'
            return "$url${sep}pot=${Uri.encode(poToken)}"
        }
        return bundle.copy(
            audioStreams = bundle.audioStreams.map { it.copy(url = appendPot(it.url)) },
            videoStreams = bundle.videoStreams.map { it.copy(url = appendPot(it.url)) },
        )
    }

    private suspend fun readRoomCache(videoId: String): StreamBundle? = runCatching {
        val entity = streamCacheDao.get(videoId) ?: return@runCatching null
        json.decodeFromString<StreamBundle>(entity.payloadJson)
    }.getOrNull()

    private suspend fun writeRoomCache(bundle: StreamBundle) = runCatching {
        streamCacheDao.upsert(
            CachedStreamEntity(
                videoId = bundle.videoId,
                payloadJson = json.encodeToString(bundle),
                engine = bundle.engine.name,
                resolvedAtEpochMs = bundle.resolvedAtEpochMs,
                expiresAtEpochMs = bundle.expiresAtEpochMs,
            ),
        )
        streamCacheDao.pruneExpired()
    }
}
