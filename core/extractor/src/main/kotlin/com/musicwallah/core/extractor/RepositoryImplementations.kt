package com.musicwallah.core.extractor

import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.database.HomeFeedCacheDao
import com.musicwallah.core.database.HomeFeedCacheEntity
import com.musicwallah.core.database.PlaylistDao
import com.musicwallah.core.database.PlaylistEntity
import com.musicwallah.core.datastore.AccountSessionStore
import com.musicwallah.core.domain.AccountSyncRepository
import com.musicwallah.core.domain.BackdropRepository
import com.musicwallah.core.domain.CommentsRepository
import com.musicwallah.core.domain.DislikeRepository
import com.musicwallah.core.domain.MusicCatalogRepository
import com.musicwallah.core.domain.StreamResolverRepository
import com.musicwallah.core.model.AccountSession
import com.musicwallah.core.model.BackdropMedia
import com.musicwallah.core.model.BrowsePage
import com.musicwallah.core.model.CommentsPage
import com.musicwallah.core.model.DislikeStats
import com.musicwallah.core.model.HomeFeed
import com.musicwallah.core.model.MediaShelfItem
import com.musicwallah.core.model.PlaylistSummary
import com.musicwallah.core.model.SearchFilter
import com.musicwallah.core.model.SearchResultPage
import com.musicwallah.core.model.StreamBundle
import com.musicwallah.core.model.Track
import com.musicwallah.core.network.BackdropResolverClient
import com.musicwallah.core.network.ReturnYouTubeDislikeClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicCatalogRepositoryImpl @Inject constructor(
    private val innerTubeClient: InnerTubeClient,
    private val homeFeedCacheDao: HomeFeedCacheDao,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : MusicCatalogRepository {

    override suspend fun getHomeFeed(params: String?, forceRefresh: Boolean): Result<HomeFeed> =
        withContext(ioDispatcher) {
            val cacheKey = "home_${params.orEmpty()}"
            if (!forceRefresh) {
                readCachedFeed(cacheKey)?.takeIf {
                    System.currentTimeMillis() - it.fetchedAtEpochMs < HOME_CACHE_TTL_MS
                }?.let { return@withContext Result.success(it) }
            }

            val remote = runCatching {
                val root = innerTubeClient.browse(browseId = "FEmusic_home", params = params)
                val parsed = InnerTubeParser.parseHomeFeed(root)
                if (parsed.sections.isEmpty()) error("Empty home feed returned")
                homeFeedCacheDao.upsert(
                    HomeFeedCacheEntity(
                        cacheKey = cacheKey,
                        payloadJson = json.encodeToString(parsed),
                        fetchedAtEpochMs = parsed.fetchedAtEpochMs,
                    ),
                )
                parsed
            }

            // Graceful offline-first fallback to last cached feed on network error
            remote.recoverCatching { err ->
                readCachedFeed(cacheKey) ?: throw err
            }
        }

    override suspend fun getMoodsAndGenres(): Result<HomeFeed> = withContext(ioDispatcher) {
        runCatching {
            val root = innerTubeClient.browse("FEmusic_moods_and_genres")
            InnerTubeParser.parseMoodsAndGenres(root)
        }
    }

    override suspend fun getCharts(countryCode: String): Result<HomeFeed> = withContext(ioDispatcher) {
        runCatching {
            val root = innerTubeClient.browse("FEmusic_charts")
            InnerTubeParser.parseHomeFeed(root)
        }
    }

    override suspend fun getPodcasts(): Result<HomeFeed> = withContext(ioDispatcher) {
        runCatching {
            val root = innerTubeClient.browse("FEmusic_podcasts")
            InnerTubeParser.parseHomeFeed(root)
        }
    }

    override suspend fun getLiveStations(): Result<HomeFeed> = withContext(ioDispatcher) {
        runCatching {
            val root = innerTubeClient.search(query = "live music radio 24/7", params = SearchFilter.VIDEOS.innerTubeParams)
            val page = InnerTubeParser.parseSearchResults(root, "live music radio 24/7", SearchFilter.VIDEOS)
            HomeFeed(sections = page.sections)
        }
    }

    override suspend fun getSearchSuggestions(query: String): Result<List<String>> = withContext(ioDispatcher) {
        if (query.isBlank()) return@withContext Result.success(emptyList())
        runCatching {
            val root = innerTubeClient.searchSuggestions(query)
            InnerTubeParser.parseSearchSuggestions(root)
        }
    }

    override suspend fun search(
        query: String,
        filter: SearchFilter,
        continuation: String?,
    ): Result<SearchResultPage> = withContext(ioDispatcher) {
        runCatching {
            val root = innerTubeClient.search(
                query = query,
                params = filter.innerTubeParams,
                continuation = continuation,
            )
            InnerTubeParser.parseSearchResults(root, query, filter)
        }
    }

    override suspend fun browse(browseId: String, params: String?): Result<BrowsePage> =
        withContext(ioDispatcher) {
            runCatching {
                val root = innerTubeClient.browse(browseId = browseId, params = params)
                InnerTubeParser.parseBrowsePage(root, browseId)
            }
        }

    override suspend fun getUpNextQueue(videoId: String, playlistId: String?): Result<List<Track>> =
        withContext(ioDispatcher) {
            runCatching {
                val root = innerTubeClient.nextMusic(videoId = videoId, playlistId = playlistId)
                InnerTubeParser.parseUpNextQueue(root)
            }
        }

    private suspend fun readCachedFeed(cacheKey: String): HomeFeed? = runCatching {
        val entity = homeFeedCacheDao.get(cacheKey) ?: return@runCatching null
        json.decodeFromString<HomeFeed>(entity.payloadJson)
    }.getOrNull()

    companion object {
        private const val HOME_CACHE_TTL_MS = 20 * 60 * 1000L
    }
}

@Singleton
class StreamResolverRepositoryImpl @Inject constructor(
    private val coordinator: StreamResolutionCoordinator,
    private val innerTubeClient: InnerTubeClient,
) : StreamResolverRepository {

    override suspend fun resolveStreams(videoId: String, forceRefresh: Boolean): Result<StreamBundle> =
        coordinator.resolve(videoId, forceRefresh)

    override suspend fun reportPlaybackStarted(videoId: String, playbackTrackingUrl: String?): Result<Unit> {
        if (playbackTrackingUrl.isNullOrBlank()) return Result.success(Unit)
        return innerTubeClient.pingPlaybackHistory(playbackTrackingUrl)
    }

    override suspend fun invalidateCache(videoId: String) = coordinator.invalidate(videoId)
}

@Singleton
class CommentsRepositoryImpl @Inject constructor(
    private val innerTubeClient: InnerTubeClient,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : CommentsRepository {

    override suspend fun getComments(videoId: String, continuation: String?): Result<CommentsPage> =
        withContext(ioDispatcher) {
            runCatching {
                val initial = innerTubeClient.fetchComments(videoId = videoId, continuation = continuation)
                val firstPass = InnerTubeParser.parseCommentsFromNext(initial, videoId)
                // YouTube /next returns a continuation token inside engagementPanels on the first call
                if (continuation == null && firstPass.comments.isEmpty() && !firstPass.continuation.isNullOrBlank()) {
                    val secondCall = innerTubeClient.fetchComments(videoId = videoId, continuation = firstPass.continuation)
                    InnerTubeParser.parseCommentsFromNext(secondCall, videoId)
                } else {
                    firstPass
                }
            }
        }

    override suspend fun postComment(videoId: String, text: String, createParams: String?): Result<Boolean> =
        withContext(ioDispatcher) {
            if (createParams.isNullOrBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Sign in to YouTube inside Settings to post comments"),
                )
            }
            runCatching {
                val response = innerTubeClient.createComment(commentText = text, createCommentParams = createParams)
                response.arr("actions")?.isNotEmpty() == true || response.obj("actionResult") != null
            }
        }
}

@Singleton
class DislikeRepositoryImpl @Inject constructor(
    private val client: ReturnYouTubeDislikeClient,
) : DislikeRepository {
    override suspend fun getStats(videoId: String): Result<DislikeStats> = client.fetchVotes(videoId)
}

@Singleton
class BackdropRepositoryImpl @Inject constructor(
    private val client: BackdropResolverClient,
) : BackdropRepository {
    override suspend fun resolveBackdrop(track: Track): BackdropMedia = client.resolveBackdrop(track)
}

@Singleton
class AccountSyncRepositoryImpl @Inject constructor(
    private val accountSessionStore: AccountSessionStore,
    private val innerTubeClient: InnerTubeClient,
    private val playlistDao: PlaylistDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AccountSyncRepository {

    override val accounts: Flow<List<AccountSession>> = accountSessionStore.accounts
    override val activeAccount: Flow<AccountSession?> = accountSessionStore.activeAccount

    override suspend fun saveAccount(session: AccountSession, setActive: Boolean) {
        accountSessionStore.saveAccount(session, setActive)
    }

    override suspend fun switchAccount(accountId: String?) {
        accountSessionStore.setActiveAccount(accountId)
    }

    override suspend fun removeAccount(accountId: String) {
        playlistDao.deleteSyncedForAccount(accountId)
        accountSessionStore.removeAccount(accountId)
    }

    override suspend fun fetchAccountIdentity(
        cookieHeader: String,
        sapisid: String,
        authUserIndex: Int,
    ): Result<AccountSession> = withContext(ioDispatcher) {
        runCatching {
            val temp = AccountSession(
                accountId = UUID.randomUUID().toString(),
                displayName = "YouTube User",
                cookieHeader = cookieHeader,
                sapisid = sapisid,
                authUserIndex = authUserIndex,
            )
            val menu = innerTubeClient.fetchAccountMenu(sessionOverride = temp)
            val (name, handle, avatar) = InnerTubeParser.parseAccountIdentity(menu)
                ?: Triple("YouTube Account", "", null)
            val stableId = handle.ifBlank { name }.lowercase().replace(Regex("[^a-z0-9]"), "_")
                .ifBlank { UUID.randomUUID().toString() }
            temp.copy(
                accountId = stableId,
                displayName = name,
                handle = handle,
                avatarUrl = avatar,
            )
        }
    }

    override suspend fun syncLikedSongs(): Result<List<Track>> = withContext(ioDispatcher) {
        runCatching {
            val active = accountSessionStore.getActiveAccountSnapshot()
                ?: error("No YouTube account connected")
            check(active.isAuthenticated) { "Account session expired" }
            val root = innerTubeClient.browse("FEmusic_liked_videos", useAuth = true)
            InnerTubeParser.parseBrowsePage(root, "FEmusic_liked_videos").tracks
        }
    }

    override suspend fun syncPlaylists(): Result<List<PlaylistSummary>> = withContext(ioDispatcher) {
        runCatching {
            val active = accountSessionStore.getActiveAccountSnapshot()
                ?: error("No YouTube account connected")
            val root = innerTubeClient.browse("FEmusic_liked_playlists", useAuth = true)
            val playlists = InnerTubeParser.parseLibraryPlaylists(root)
            playlistDao.deleteSyncedForAccount(active.accountId)
            playlistDao.upsertAll(
                playlists.map { p ->
                    PlaylistEntity(
                        id = p.id,
                        title = p.title,
                        author = p.author,
                        trackCountText = p.trackCountText,
                        thumbnailUrl = p.thumbnailUrl,
                        isEditable = false,
                        isFromCloudSync = true,
                        syncedAccountId = active.accountId,
                    )
                },
            )
            playlists
        }
    }

    override suspend fun syncSubscriptions(): Result<List<MediaShelfItem>> = withContext(ioDispatcher) {
        runCatching {
            accountSessionStore.getActiveAccountSnapshot() ?: error("No YouTube account connected")
            val root = innerTubeClient.browse("FEmusic_library_corpus_artists", useAuth = true)
            InnerTubeParser.parseHomeFeed(root).sections.flatMap { it.items }
        }
    }
}
