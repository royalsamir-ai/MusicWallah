package com.musicwallah.core.extractor

import com.musicwallah.core.domain.AccountSyncRepository
import com.musicwallah.core.domain.BackdropRepository
import com.musicwallah.core.domain.CommentsRepository
import com.musicwallah.core.domain.DislikeRepository
import com.musicwallah.core.domain.MusicCatalogRepository
import com.musicwallah.core.domain.StreamResolverRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Single swap point for replacing media extraction backends with official APIs in the future.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ExtractorModule {

    @Binds
    @Singleton
    abstract fun bindMusicCatalogRepository(impl: MusicCatalogRepositoryImpl): MusicCatalogRepository

    @Binds
    @Singleton
    abstract fun bindStreamResolverRepository(impl: StreamResolverRepositoryImpl): StreamResolverRepository

    @Binds
    @Singleton
    abstract fun bindCommentsRepository(impl: CommentsRepositoryImpl): CommentsRepository

    @Binds
    @Singleton
    abstract fun bindDislikeRepository(impl: DislikeRepositoryImpl): DislikeRepository

    @Binds
    @Singleton
    abstract fun bindBackdropRepository(impl: BackdropRepositoryImpl): BackdropRepository

    @Binds
    @Singleton
    abstract fun bindAccountSyncRepository(impl: AccountSyncRepositoryImpl): AccountSyncRepository
}
