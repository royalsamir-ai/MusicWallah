package com.musicwallah.core.domain

import com.musicwallah.core.model.AccountSession
import com.musicwallah.core.model.BackdropMedia
import com.musicwallah.core.model.BrowsePage
import com.musicwallah.core.model.CommentsPage
import com.musicwallah.core.model.DislikeStats
import com.musicwallah.core.model.HomeFeed
import com.musicwallah.core.model.PlaylistSummary
import com.musicwallah.core.model.SearchFilter
import com.musicwallah.core.model.SearchResultPage
import com.musicwallah.core.model.StreamBundle
import com.musicwallah.core.model.Track
import kotlinx.coroutines.flow.Flow

/**
 * Completely decoupled repository contracts.
 * Swap underlying extractors to official APIs by replacing Hilt bindings in :core:extractor.
 */
interface MusicCatalogRepository {
    suspend fun getHomeFeed(params: String? = null, forceRefresh: Boolean = false): Result<HomeFeed>
    suspend fun getMoodsAndGenres(): Result<HomeFeed>
    suspend fun getCharts(countryCode: String = "IN"): Result<HomeFeed>
    suspend fun getPodcasts(): Result<HomeFeed>
    suspend fun getLiveStations(): Result<HomeFeed>
    suspend fun getSearchSuggestions(query: String): Result<List<String>>
    suspend fun search(query: String, filter: SearchFilter, continuation: String? = null): Result<SearchResultPage>
    suspend fun browse(browseId: String, params: String? = null): Result<BrowsePage>
    suspend fun getUpNextQueue(videoId: String, playlistId: String? = null): Result<List<Track>>
}

interface StreamResolverRepository {
    suspend fun resolveStreams(videoId: String, forceRefresh: Boolean = false): Result<StreamBundle>
    suspend fun reportPlaybackStarted(videoId: String, playbackTrackingUrl: String?): Result<Unit>
    suspend fun invalidateCache(videoId: String)
}

interface CommentsRepository {
    suspend fun getComments(videoId: String, continuation: String? = null): Result<CommentsPage>
    suspend fun postComment(videoId: String, text: String, createParams: String?): Result<Boolean>
}

interface DislikeRepository {
    suspend fun getStats(videoId: String): Result<DislikeStats>
}

interface BackdropRepository {
    suspend fun resolveBackdrop(track: Track): BackdropMedia
}

interface AccountSyncRepository {
    val accounts: Flow<List<AccountSession>>
    val activeAccount: Flow<AccountSession?>
    suspend fun saveAccount(session: AccountSession, setActive: Boolean = true)
    suspend fun switchAccount(accountId: String?)
    suspend fun removeAccount(accountId: String)
    suspend fun fetchAccountIdentity(cookieHeader: String, sapisid: String, authUserIndex: Int = 0): Result<AccountSession>
    suspend fun syncLikedSongs(): Result<List<Track>>
    suspend fun syncPlaylists(): Result<List<PlaylistSummary>>
    suspend fun syncSubscriptions(): Result<List<com.musicwallah.core.model.MediaShelfItem>>
}
