package com.musicwallah.core.network

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class StreamOkHttp

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApiOkHttp

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }

    @Provides
    @Singleton
    @ApiOkHttp
    fun provideApiOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .apply {
                    if (chain.request().header("User-Agent") == null) {
                        header("User-Agent", DEFAULT_USER_AGENT)
                    }
                    if (chain.request().header("Accept-Language") == null) {
                        header("Accept-Language", "en-US,en;q=0.9")
                    }
                }
                .build()
            chain.proceed(req)
        }
        .build()

    @Provides
    @Singleton
    @StreamOkHttp
    fun provideStreamOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(10, 5, TimeUnit.MINUTES))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .apply {
                    if (chain.request().header("User-Agent") == null) {
                        header("User-Agent", DEFAULT_USER_AGENT)
                    }
                }
                .build()
            chain.proceed(req)
        }
        .build()
}
