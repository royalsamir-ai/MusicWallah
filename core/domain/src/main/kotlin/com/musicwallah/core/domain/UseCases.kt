package com.musicwallah.core.domain

import com.musicwallah.core.model.BrowsePage
import com.musicwallah.core.model.HomeFeed
import com.musicwallah.core.model.SearchFilter
import com.musicwallah.core.model.SearchResultPage
import com.musicwallah.core.model.StreamBundle
import com.musicwallah.core.model.Track
import javax.inject.Inject

class GetHomeFeedUseCase @Inject constructor(
    private val catalogRepository: MusicCatalogRepository,
) {
    suspend operator fun invoke(params: String? = null, forceRefresh: Boolean = false): Result<HomeFeed> =
        catalogRepository.getHomeFeed(params = params, forceRefresh = forceRefresh)
}

class SearchMusicUseCase @Inject constructor(
    private val catalogRepository: MusicCatalogRepository,
) {
    suspend operator fun invoke(
        query: String,
        filter: SearchFilter,
        continuation: String? = null,
    ): Result<SearchResultPage> = catalogRepository.search(query, filter, continuation)
}

class ResolveStreamUseCase @Inject constructor(
    private val streamResolverRepository: StreamResolverRepository,
) {
    suspend operator fun invoke(videoId: String, forceRefresh: Boolean = false): Result<StreamBundle> =
        streamResolverRepository.resolveStreams(videoId, forceRefresh)
}

class GetTrackForPlayUseCase @Inject constructor(
    private val streamResolverRepository: StreamResolverRepository,
    private val catalogRepository: MusicCatalogRepository,
) {
    suspend fun resolveSingleTrack(videoId: String): Result<Track> {
        val bundle = streamResolverRepository.resolveStreams(videoId).getOrElse { return Result.failure(it) }
        return Result.success(
            Track(
                id = bundle.videoId,
                title = bundle.title,
                artists = listOf(com.musicwallah.core.model.ArtistRef(id = null, name = bundle.author)),
                durationMs = bundle.durationMs,
                thumbnailUrl = bundle.thumbnailUrl,
                highResThumbnailUrl = bundle.thumbnailUrl,
                isLive = bundle.isLive,
            ),
        )
    }

    suspend fun resolvePlaylist(playlistId: String): Result<BrowsePage> =
        catalogRepository.browse(
            browseId = if (playlistId.startsWith("VL")) playlistId else "VL$playlistId",
        )
}
