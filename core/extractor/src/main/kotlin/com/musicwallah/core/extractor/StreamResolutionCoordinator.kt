package com.musicwallah.core.extractor

import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.database.CachedStreamEntity
import com.musicwallah.core.database.StreamCacheDao
import com.musicwallah.core.model.StreamBundle
import com.musicwallah.core.model.StreamSourceEngine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fast, deadlock-free SimpMusic-style on-device stream resolver chain.
 * Every tier is strictly bounded by an 8-second timeout and catches Throwable:
 *  (a) Direct NewPipeExtractor v0.27.2 StreamInfo.getInfo()
 *  (b) Direct InnerTube ANDROID_VR client
 *  (c) Direct InnerTube IOS client
 *  (d) Direct InnerTube TVHTML5_SIMPLY_EMBEDDED_PLAYER / ANDROID client
 */
@Singleton
class StreamResolutionCoordinator @Inject constructor(
    private val newPipeResolver: NewPipeStreamResolver,
    private val innerTubeClient: InnerTubeClient,
    private val streamCacheDao: StreamCacheDao,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val memoryCache = ConcurrentHashMap<String, StreamBundle>()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Result<StreamBundle>>>()

    @Volatile
    private var cachedVisitorData: String? = null

    suspend fun resolve(videoId: String, forceRefresh: Boolean = false): Result<StreamBundle> =
        withContext(ioDispatcher) {
            if (!forceRefresh) {
                memoryCache[videoId]?.takeIf { !it.isExpired() }?.let {
                    return@withContext Result.success(it)
                }
                readRoomCache(videoId)
                    ?.takeIf { !it.isExpired() && it.resolvedAtEpochMs >= MIN_VALID_CACHE_EPOCH_MS }
                    ?.let { cached ->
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
                val result = resolveFresh(videoId)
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

    private suspend fun resolveFresh(videoId: String): Result<StreamBundle> {
        val errors = mutableListOf<String>()

        // (a) Direct NewPipeExtractor v0.27.2 StreamInfo.getInfo()
        try {
            val bundle = withTimeout(STEP_TIMEOUT_MS) {
                newPipeResolver.resolve(videoId).getOrThrow()
            }
            if (bundle.audioStreams.isNotEmpty() || bundle.videoStreams.isNotEmpty() || !bundle.hlsManifestUrl.isNullOrBlank()) {
                return Result.success(bundle.copy(debugSourceLabel = "NewPipeExtractor v0.27.2"))
            }
            errors.add("NewPipe: empty streams")
        } catch (t: Throwable) {
            errors.add("NewPipe: ${t.message ?: t.javaClass.simpleName}")
        }

        // (b) Direct InnerTube ANDROID_VR client
        try {
            val bundle = withTimeout(STEP_TIMEOUT_MS) {
                val vd = cachedVisitorData ?: innerTubeClient.fetchFreshVisitorData()?.also { cachedVisitorData = it }
                val raw = innerTubeClient.playerAndroidVr(videoId, visitorData = vd)
                InnerTubeParser.parsePlayerStreamBundle(raw, videoId)
                    ?.copy(debugSourceLabel = "InnerTube ANDROID_VR")
                    ?: error("ANDROID_VR returned no playable formats")
            }
            return Result.success(bundle)
        } catch (t: Throwable) {
            cachedVisitorData = null
            errors.add("ANDROID_VR: ${t.message ?: t.javaClass.simpleName}")
        }

        // (c) Direct InnerTube IOS client
        try {
            val bundle = withTimeout(STEP_TIMEOUT_MS) {
                val raw = innerTubeClient.playerIos(videoId)
                InnerTubeParser.parsePlayerStreamBundle(raw, videoId)
                    ?.copy(debugSourceLabel = "InnerTube IOS")
                    ?: error("IOS returned no playable formats")
            }
            return Result.success(bundle)
        } catch (t: Throwable) {
            errors.add("IOS: ${t.message ?: t.javaClass.simpleName}")
        }

        // (d) Direct InnerTube TVHTML5_SIMPLY_EMBEDDED_PLAYER / ANDROID client
        try {
            val bundle = withTimeout(STEP_TIMEOUT_MS) {
                val raw = innerTubeClient.playerTvEmbedded(videoId)
                InnerTubeParser.parsePlayerStreamBundle(raw, videoId)
                    ?.copy(debugSourceLabel = "InnerTube TV_EMBED")
                    ?: error("TV_EMBED returned no playable formats")
            }
            return Result.success(bundle)
        } catch (t: Throwable) {
            errors.add("TV_EMBED: ${t.message ?: t.javaClass.simpleName}")
        }

        try {
            val bundle = withTimeout(STEP_TIMEOUT_MS) {
                val raw = innerTubeClient.playerAndroid(videoId)
                InnerTubeParser.parsePlayerStreamBundle(raw, videoId)
                    ?.copy(debugSourceLabel = "InnerTube ANDROID")
                    ?: error("ANDROID returned no playable formats")
            }
            return Result.success(bundle)
        } catch (t: Throwable) {
            errors.add("ANDROID: ${t.message ?: t.javaClass.simpleName}")
        }

        return Result.failure(
            IllegalStateException("All resolvers failed for $videoId [${errors.joinToString(" | ")}]"),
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

    companion object {
        private const val STEP_TIMEOUT_MS = 8_000L
        private const val MIN_VALID_CACHE_EPOCH_MS = 1_797_867_000_000L
    }
}
