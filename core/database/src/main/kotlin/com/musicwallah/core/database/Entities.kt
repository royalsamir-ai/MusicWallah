package com.musicwallah.core.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tracks",
    indices = [Index(value = ["isLiked"]), Index(value = ["lastPlayedAtMs"])],
)
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artistsJson: String,
    val albumId: String?,
    val albumName: String?,
    val durationMs: Long,
    val thumbnailUrl: String?,
    val highResThumbnailUrl: String?,
    val isExplicit: Boolean,
    val isVideo: Boolean,
    val isLive: Boolean,
    val kind: String,
    val isLiked: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAtMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cached_streams")
data class CachedStreamEntity(
    @PrimaryKey val videoId: String,
    val payloadJson: String,
    val engine: String,
    val resolvedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
)

@Entity(tableName = "home_feed_cache")
data class HomeFeedCacheEntity(
    @PrimaryKey val cacheKey: String,
    val payloadJson: String,
    val fetchedAtEpochMs: Long,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val trackCountText: String,
    val thumbnailUrl: String?,
    val isEditable: Boolean,
    val isFromCloudSync: Boolean,
    val syncedAccountId: String?,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "search_history",
    indices = [Index(value = ["timestampMs"])],
)
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playback_history",
    indices = [Index(value = ["playedAtMs"]), Index(value = ["trackId"])],
)
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0L,
    val trackId: String,
    val title: String,
    val artistDisplay: String,
    val thumbnailUrl: String?,
    val durationMs: Long,
    val playedMs: Long = 0L,
    val skipped: Boolean = false,
    val hourOfDay: Int,
    val dayOfWeek: Int,
    val playedAtMs: Long = System.currentTimeMillis(),
)
