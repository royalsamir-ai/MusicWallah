package com.musicwallah.core.model

import kotlinx.serialization.Serializable

@Serializable
data class AccountSession(
    val accountId: String,
    val displayName: String,
    val email: String = "",
    val handle: String = "",
    val avatarUrl: String? = null,
    val cookieHeader: String,
    val sapisid: String,
    val dataSyncId: String? = null,
    val pageId: String? = null,
    val authUserIndex: Int = 0,
    val addedAtEpochMs: Long = System.currentTimeMillis(),
) {
    val isAuthenticated: Boolean
        get() = cookieHeader.isNotBlank() && sapisid.isNotBlank()
}

@Serializable
data class PlayerPreferences(
    val playbackMode: PlaybackMode = PlaybackMode.AUDIO_ONLY,
    val audioQuality: AudioQualityPreset = AudioQualityPreset.MAX_256,
    val videoQuality: VideoQualityPreset = VideoQualityPreset.P1080,
    val sendHistoryToGoogle: Boolean = false,
    val enableCanvasBackdrop: Boolean = true,
    val activeAccountId: String? = null,
    val countryCode: String = "IN",
    val languageCode: String = "en",
    val autoPlayRelated: Boolean = true,
)

@Serializable
data class YouTubeComment(
    val commentId: String,
    val authorName: String,
    val authorAvatarUrl: String? = null,
    val authorChannelId: String? = null,
    val text: String,
    val publishedTimeText: String = "",
    val likeCountText: String = "0",
    val replyCount: Int = 0,
    val isPinned: Boolean = false,
    val isHearted: Boolean = false,
)

@Serializable
data class CommentsPage(
    val videoId: String,
    val comments: List<YouTubeComment>,
    val totalCountText: String? = null,
    val continuation: String? = null,
    val createCommentParams: String? = null,
)

@Serializable
data class DislikeStats(
    val videoId: String,
    val likes: Long,
    val dislikes: Long,
    val rating: Double,
    val viewCount: Long,
)
