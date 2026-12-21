package com.musicwallah.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        TrackEntity::class,
        CachedStreamEntity::class,
        HomeFeedCacheEntity::class,
        PlaylistEntity::class,
        SearchHistoryEntity::class,
        PlaybackHistoryEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class MusicWallahDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun streamCacheDao(): StreamCacheDao
    abstract fun homeFeedCacheDao(): HomeFeedCacheDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
}
