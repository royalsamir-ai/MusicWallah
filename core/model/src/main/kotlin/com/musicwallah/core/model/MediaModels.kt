package com.musicwallah.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaKind {
    SONG,
    VIDEO,
    ALBUM,
    ARTIST,
    PLAYLIST,
    PODCAST,
    PODCAST_EPISODE,
    LIVE_STATION,
}

@Serializable
data class ArtistRef(
    val id: String?,
    val name: String,
)

@Serializable
data class AlbumRef(
    val id: String?,
    val name: String,
)

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val album: AlbumRef? = null,
    val durationMs: Long = 0L,
    val thumbnailUrl: String? = null,
    val highResThumbnailUrl: String? = null,
    val isExplicit: Boolean = false,
    val isVideo: Boolean = false,
    val isLive: Boolean = false,
    val viewCountText: String? = null,
    val year: String? = null,
    val setVideoId: String? = null,
    val kind: MediaKind = MediaKind.SONG,
    val animatedArtworkUrl: String? = null,
    val canvasVideoUrl: String? = null,
    val likesCount: Long? = null,
) {
    val artistDisplay: String
        get() = artists.joinToString(", ") { it.name }.ifBlank { "Unknown Artist" }

    val bestArtwork: String?
        get() = highResThumbnailUrl ?: thumbnailUrl
}

@Serializable
data class MediaShelfItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val kind: MediaKind,
    val browseId: String? = null,
    val params: String? = null,
    val playlistId: String? = null,
    val videoId: String? = null,
    val isLive: Boolean = false,
    val isExplicit: Boolean = false,
    val durationMs: Long = 0L,
) {
    fun toTrackOrNull(): Track? {
        val vid = videoId ?: if (kind == MediaKind.SONG || kind == MediaKind.VIDEO || kind == MediaKind.LIVE_STATION || kind == MediaKind.PODCAST_EPISODE) id else return null
        return Track(
            id = vid,
            title = title,
            artists = subtitle.split("•", ",")
                .map { it.trim() }
                .filter { it.isNotBlank() && !it.contains("views", ignoreCase = true) && !it.contains("plays", ignoreCase = true) }
                .take(3)
                .map { ArtistRef(id = null, name = it) },
            durationMs = durationMs,
            thumbnailUrl = thumbnailUrl,
            highResThumbnailUrl = upgradeYouTubeThumbnail(thumbnailUrl),
            isExplicit = isExplicit,
            isVideo = kind == MediaKind.VIDEO,
            isLive = isLive || kind == MediaKind.LIVE_STATION,
            kind = kind,
        )
    }
}

@Serializable
data class HomeSection(
    val id: String,
    val title: String,
    val strapline: String? = null,
    val items: List<MediaShelfItem>,
    val isGrid: Boolean = false,
    val browseId: String? = null,
    val params: String? = null,
)

@Serializable
data class HomeChip(
    val title: String,
    val params: String,
    val isSelected: Boolean = false,
)

@Serializable
data class HomeFeed(
    val sections: List<HomeSection>,
    val chips: List<HomeChip> = emptyList(),
    val continuation: String? = null,
    val fetchedAtEpochMs: Long = System.currentTimeMillis(),
)

@Serializable
enum class SearchFilter(val label: String, val innerTubeParams: String?) {
    ALL("All", null),
    SONGS("Songs", "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"),
    VIDEOS("Videos", "EgWKAQIQAWoKEAkQChAFEAMQBA%3D%3D"),
    ALBUMS("Albums", "EgWKAQIYAWoKEAkQChAFEAMQBA%3D%3D"),
    ARTISTS("Artists", "EgWKAQIgAWoKEAkQChAFEAMQBA%3D%3D"),
    PLAYLISTS("Playlists", "EgWKAQIoAWoKEAkQChAFEAMQBA%3D%3D"),
    PODCASTS("Podcasts", "EgWKAQJQAWoKEAkQChAFEAMQBA%3D%3D"),
}

@Serializable
data class SearchResultPage(
    val query: String,
    val filter: SearchFilter,
    val sections: List<HomeSection>,
    val continuation: String? = null,
)

@Serializable
data class PlaylistSummary(
    val id: String,
    val title: String,
    val author: String = "",
    val trackCountText: String = "",
    val thumbnailUrl: String? = null,
    val isEditable: Boolean = false,
    val isFromCloudSync: Boolean = false,
)

@Serializable
data class BrowsePage(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val description: String? = null,
    val thumbnailUrl: String? = null,
    val tracks: List<Track> = emptyList(),
    val relatedSections: List<HomeSection> = emptyList(),
    val continuation: String? = null,
)

fun upgradeYouTubeThumbnail(url: String?): String? {
    if (url.isNullOrBlank()) return null
    val normalized = if (url.startsWith("//")) "https:$url" else url
    return when {
        normalized.contains("lh3.googleusercontent.com") || normalized.contains("yt3.ggpht.com") -> {
            normalized.replace(Regex("=w\\d+-h\\d+[^?]*"), "=w1080-h1080-l90-rj")
                .replace(Regex("=s\\d+[^?]*"), "=s1080-c-k-c0x00ffffff-no-rj")
        }
        normalized.contains("i.ytimg.com/vi/") -> {
            normalized.replace(Regex("/(default|mqdefault|hqdefault|sddefault)\\.jpg"), "/maxresdefault.jpg")
        }
        else -> normalized
    }
}
