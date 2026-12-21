package com.musicwallah.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks WHERE isLiked = 1 ORDER BY updatedAtMs DESC")
    fun observeLikedTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE id = :trackId LIMIT 1")
    suspend fun getTrack(trackId: String): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: TrackEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("UPDATE tracks SET isLiked = :liked, updatedAtMs = :now WHERE id = :trackId")
    suspend fun setLiked(trackId: String, liked: Boolean, now: Long = System.currentTimeMillis())

    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAtMs = :now WHERE id = :trackId")
    suspend fun incrementPlayCount(trackId: String, now: Long = System.currentTimeMillis())
}

@Dao
interface StreamCacheDao {
    @Query("SELECT * FROM cached_streams WHERE videoId = :videoId LIMIT 1")
    suspend fun get(videoId: String): CachedStreamEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedStreamEntity)

    @Query("DELETE FROM cached_streams WHERE videoId = :videoId")
    suspend fun delete(videoId: String)

    @Query("DELETE FROM cached_streams WHERE expiresAtEpochMs < :now")
    suspend fun pruneExpired(now: Long = System.currentTimeMillis())
}

@Dao
interface HomeFeedCacheDao {
    @Query("SELECT * FROM home_feed_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun get(cacheKey: String): HomeFeedCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: HomeFeedCacheEntity)

    @Query("DELETE FROM home_feed_cache")
    suspend fun clear()
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(playlists: List<PlaylistEntity>)

    @Query("DELETE FROM playlists WHERE isFromCloudSync = 1 AND syncedAccountId = :accountId")
    suspend fun deleteSyncedForAccount(accountId: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestampMs DESC LIMIT 20")
    fun observeRecent(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface PlaybackHistoryDao {
    @Insert
    suspend fun insert(entry: PlaybackHistoryEntity)

    @Query("SELECT * FROM playback_history ORDER BY playedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<PlaybackHistoryEntity>>

    @Query("DELETE FROM playback_history")
    suspend fun clearAll()
}
