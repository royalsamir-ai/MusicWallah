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
 * Multi-tier on-device stream resolver with single-flight deduplication:
 *  1. InnerTube ANDROID_VR (fastest, zero WebView, full track when not bot-challenged).
 *  2. On-device WebView BotGuard PoToken + MWEB/WEB_REMIX + NewPipe JS signature/n decoder
 *     (bypasses 1 MiB 403 cutoff on bot-challenged music videos like "Gehra Hua").
 *  3. InnerTube ANDROID (served via ChunkedRangeDataSource).
 *  4. NewPipeExtractor full page extractor.
 *  5. Piped public fallback.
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

        // 1. Fastest path: InnerTube ANDROID_VR (no WebView needed, full track when allowed)
        runCatching {
            val vd = cachedVisitorData ?: innerTubeClient.fetchFreshVisitorData()?.also { cachedVisitorData = it }
            val raw = innerTubeClient.playerAndroidVr(videoId, visitorData = vd)
            InnerTubeParser.parsePlayerStreamBundle(raw, videoId)
                ?.copy(debugSourceLabel = "InnerTube ANDROID_VR")
                ?: error("ANDROID_VR returned no playable formats")
        }.onSuccess { return Result.success(it) }
            .onFailure {
                cachedVisitorData = null
                errors.add("InnerTube(VR): ${it.message}")
            }

        // 2. On-device WebView BotGuard PoToken + MWEB/WEB_REMIX + JS sig/n decoder
        val pot = poTokenHarvester.getOrHarvestToken(videoId, forceRefresh = forcePoHarvest)
        if (pot != null) {
            runCatching {
                val sts = newPipeResolver.getSignatureTimestamp(videoId)
                val raw = if (pot.clientName.equals("WEB_REMIX", ignoreCase = true)) {
                    innerTubeClient.playerWebRemix(
                        videoId = videoId,
                        poToken = pot.poToken,
                        visitorData = pot.visitorData,
                        signatureTimestamp = sts,
                        clientVersion = pot.clientVersion,
                    )
                } else {
                    innerTubeClient.playerMweb(
                        videoId = videoId,
                        poToken = pot.poToken,
                        visitorData = pot.visitorData,
                        signatureTimestamp = sts,
                        clientVersion = pot.clientVersion,
                    )
                }
                InnerTubeParser.parsePlayerStreamBundle(raw, videoId) { rawUrl, cipher ->
                    newPipeResolver.decodeHtml5StreamUrl(videoId, rawUrl, cipher)
                }?.copy(debugSourceLabel = "InnerTube ${pot.clientName}+PoT")
                    ?: error("${pot.clientName}+poToken returned no playable formats")
            }.onSuccess { bundle ->
                return Result.success(attachPoToken(bundle, pot.poToken))
            }.onFailure { errors.add("InnerTube(${pot.clientName}+PoT): ${it.message}") }
        } else {
            errors.add("WebViewPoToken: timed out")
        }

        // 3. Direct InnerTube ANDROID player (paired with ChunkedRangeDataSource)
        runCatching {
            val raw = innerTubeClient.playerAndroid(videoId)
            InnerTubeParser.parsePlayerStreamBundle(raw, videoId)
                ?.copy(debugSourceLabel = "InnerTube ANDROID")
                ?: error("ANDROID returned no playable formats")
        }.onSuccess { return Result.success(it) }
            .onFailure { errors.add("InnerTube(Android): ${it.message}") }

        // 4. NewPipeExtractor v0.27.2 (on-device cipher decoding)
        newPipeResolver.resolve(videoId)
            .onSuccess { bundle ->
                if (bundle.audioStreams.isNotEmpty() || bundle.videoStreams.isNotEmpty() || !bundle.hlsManifestUrl.isNullOrBlank()) {
                    return Result.success(bundle.copy(debugSourceLabel = "NewPipeExtractor v0.27.2"))
                }
            }
            .onFailure { errors.add("NewPipe: ${it.message}") }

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

    companion object {
        // Invalidates any broken pre-Run-18 cached stream URLs on APK upgrade
        private const val MIN_VALID_CACHE_EPOCH_MS = 1_797_862_500_000L
    }
}
