package com.musicwallah.core.database

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MusicWallahDatabase =
        Room.databaseBuilder(
            context,
            MusicWallahDatabase::class.java,
            "music_wallah.db",
        )
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides fun provideTrackDao(db: MusicWallahDatabase): TrackDao = db.trackDao()
    @Provides fun provideStreamCacheDao(db: MusicWallahDatabase): StreamCacheDao = db.streamCacheDao()
    @Provides fun provideHomeFeedCacheDao(db: MusicWallahDatabase): HomeFeedCacheDao = db.homeFeedCacheDao()
    @Provides fun providePlaylistDao(db: MusicWallahDatabase): PlaylistDao = db.playlistDao()
    @Provides fun provideSearchHistoryDao(db: MusicWallahDatabase): SearchHistoryDao = db.searchHistoryDao()
    @Provides fun providePlaybackHistoryDao(db: MusicWallahDatabase): PlaybackHistoryDao = db.playbackHistoryDao()
}
