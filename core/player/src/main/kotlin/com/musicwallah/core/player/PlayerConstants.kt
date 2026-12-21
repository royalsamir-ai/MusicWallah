package com.musicwallah.core.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.musicwallah.core.model.PlaybackMode
import com.musicwallah.core.model.Track

object PlayerConstants {
    const val NOTIFICATION_CHANNEL_ID = "music_wallah_playback"
    const val NOTIFICATION_ID = 4107

    const val SCHEME = "mw"
    const val HOST_TRACK = "track"

    const val ACTION_SWITCH_MODE = "com.musicwallah.action.SWITCH_MODE"
    const val ACTION_SET_SUBTITLE = "com.musicwallah.action.SET_SUBTITLE"
    const val ACTION_REFRESH_STREAM = "com.musicwallah.action.REFRESH_STREAM"

    const val EXTRA_VIDEO_ID = "mw_video_id"
    const val EXTRA_PLAYBACK_MODE = "mw_playback_mode"
    const val EXTRA_IS_LIVE = "mw_is_live"
    const val EXTRA_SUBTITLE_LANG = "mw_subtitle_lang"
    const val EXTRA_SUBTITLE_URL = "mw_subtitle_url"
    const val EXTRA_SUBTITLE_MIME = "mw_subtitle_mime"
    const val EXTRA_SUBTITLE_LABEL = "mw_subtitle_label"
    const val EXTRA_ARTWORK_URL = "mw_artwork_url"
    const val EXTRA_DURATION_MS = "mw_duration_ms"

    // Pre-resolved direct stream extras (populated asynchronously off the main thread for 1080p Video MergingMediaSource)
    const val EXTRA_RESOLVED_AUDIO_URL = "mw_resolved_audio_url"
    const val EXTRA_RESOLVED_AUDIO_MIME = "mw_resolved_audio_mime"
    const val EXTRA_RESOLVED_VIDEO_URL = "mw_resolved_video_url"
    const val EXTRA_RESOLVED_VIDEO_MIME = "mw_resolved_video_mime"
    const val EXTRA_RESOLVED_VIDEO_ONLY = "mw_resolved_video_only"
    const val EXTRA_RESOLVED_HLS_URL = "mw_resolved_hls_url"

    fun buildTrackUri(videoId: String, mode: PlaybackMode, subtitleLang: String? = null): Uri =
        Uri.Builder()
            .scheme(SCHEME)
            .authority(HOST_TRACK)
            .appendPath(videoId)
            .appendQueryParameter("mode", mode.name)
            .apply {
                if (!subtitleLang.isNullOrBlank()) {
                    appendQueryParameter("sub", subtitleLang)
                }
            }
            .build()

    fun Track.toMediaItem(
        mode: PlaybackMode,
        subtitleLang: String? = null,
        resolvedExtras: Bundle? = null,
    ): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_VIDEO_ID, id)
            putString(EXTRA_PLAYBACK_MODE, mode.name)
            putBoolean(EXTRA_IS_LIVE, isLive)
            putString(EXTRA_ARTWORK_URL, bestArtwork)
            putLong(EXTRA_DURATION_MS, durationMs)
            subtitleLang?.let { putString(EXTRA_SUBTITLE_LANG, it) }
            resolvedExtras?.let { putAll(it) }
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artistDisplay)
            .setAlbumTitle(album?.name)
            .setArtworkUri(bestArtwork?.let { Uri.parse(it) })
            .setIsPlayable(true)
            .setExtras(extras)
            .build()

        val trackUri = buildTrackUri(id, mode, subtitleLang)
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(trackUri)
            .setMediaMetadata(metadata)
            .setRequestMetadata(
                MediaItem.RequestMetadata.Builder()
                    .setMediaUri(trackUri)
                    .setExtras(extras)
                    .build(),
            )
            .build()
    }
}
