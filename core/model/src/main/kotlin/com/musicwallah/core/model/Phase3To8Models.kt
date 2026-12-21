package com.musicwallah.core.model

import kotlinx.serialization.Serializable

// ==================== PHASE 3: Lyrics & On-Device AI ====================

@Serializable
enum class LyricsSourceId(val displayName: String) {
    SIMPMUSIC("SimpMusic Lyrics"),
    LRCLIB("LRCLIB"),
    BETTER_LYRICS("BetterLyrics"),
    KUGOU("KuGou"),
    NETEASE("NetEase"),
    LRC_RED("lrc.red"),
    SPOTIFY("Spotify Lyrics"),
    YOUTUBE_TRANSCRIPT("YouTube Transcript"),
    CUSTOM_LOCAL("Custom .lrc"),
}

@Serializable
data class LyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

@Serializable
data class LyricLine(
    val timeMs: Long,
    val endTimeMs: Long = 0L,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val romanizedText: String? = null,
    val translatedText: String? = null,
)

@Serializable
data class SyncedLyrics(
    val videoId: String,
    val title: String,
    val artist: String,
    val source: LyricsSourceId,
    val lines: List<LyricLine>,
    val isSynced: Boolean = true,
    val plainText: String = "",
)

@Serializable
data class RecognitionResult(
    val title: String,
    val artist: String,
    val album: String? = null,
    val fingerprintHash: String,
    val confidence: Float,
    val source: String,
)

@Serializable
data class VibeAnalysis(
    val paletteColorsHex: List<String>,
    val moodLabel: String,
    val searchQuery: String,
    val energyScore: Float,
    val warmthScore: Float,
)

// ==================== PHASE 4: Vault, Downloads & Power Tools ====================

@Serializable
enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
}

@Serializable
enum class ExportFormat(val extension: String, val mimeType: String) {
    M4A("m4a", "audio/mp4"),
    OPUS("opus", "audio/opus"),
    MP3("mp3", "audio/mpeg"),
}

@Serializable
data class DownloadTask(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val thumbnailUrl: String? = null,
    val localPath: String? = null,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val isDailyMixAuto: Boolean = false,
    val errorMessage: String? = null,
) {
    val progress: Float
        get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

@Serializable
enum class AlternateVersionType(val label: String, val querySuffix: String) {
    SLOWED_REVERB("Slowed + Reverb", "slowed reverb"),
    LOFI("Lofi", "lofi remix"),
    LIVE_ACOUSTIC("Live Acoustic", "live acoustic"),
    INSTRUMENTAL("Instrumental", "instrumental"),
}

// ==================== PHASE 5: P2P Social, Capsules & Analytics ====================

@Serializable
data class ListenRoomState(
    val isHost: Boolean = false,
    val isConnected: Boolean = false,
    val roomCode: String = "",
    val hostAddress: String = "",
    val port: Int = 41890,
    val peerCount: Int = 0,
    val lastEmoji: String? = null,
    val syncedVideoId: String? = null,
    val syncedPositionMs: Long = 0L,
    val syncedIsPlaying: Boolean = false,
)

@Serializable
data class SoundCapsule(
    val version: Int = 1,
    val name: String,
    val creatorName: String = "Music Wallah Listener",
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val voiceIntroBase64: String? = null,
    val voiceIntroMimeType: String = "audio/mp4",
    val tracks: List<Track>,
    val brandBadge: String = "Music Wallah",
    val communityLink: String = "https://github.com/MusicWallah",
)

@Serializable
data class WrappedSummary(
    val periodLabel: String,
    val totalMinutes: Long,
    val totalPlays: Int,
    val uniqueTracks: Int,
    val streakDays: Int,
    val peakHour: Int,
    val topTracks: List<Pair<String, Int>>,
    val topArtists: List<Pair<String, Int>>,
    val activeDayCounts: Map<String, Int> = emptyMap(),
)

// ==================== PHASE 6: Liquid Glass Styles & Smart Alarm ====================

@Serializable
enum class PlayerStyle(val label: String) {
    CLASSIC("Classic"),
    MATERIAL_EXPRESSIVE("M3 Expressive"),
    APPLE_MUSIC("Apple Music"),
    SOUNDCLOUD("SoundCloud"),
}

@Serializable
data class MusicAlarmConfig(
    val alarmId: Int = 1001,
    val hour: Int = 7,
    val minute: Int = 0,
    val enabled: Boolean = false,
    val fadeInSeconds: Int = 30,
    val trackQuery: String = "morning acoustic calm music",
    val repeatDays: Set<Int> = setOf(2, 3, 4, 5, 6), // Mon–Fri Calendar constants
)

// ==================== PHASE 7: Remote Live Config & Affiliate ====================

@Serializable
data class AudioGearItem(
    val id: String,
    val name: String,
    val brand: String,
    val autoEqRating: String,
    val priceDisplay: String,
    val imageUrl: String,
    val affiliateUrl: String,
)

@Serializable
data class RemoteLiveConfig(
    val configVersion: Int = 1,
    val audioGearItems: List<AudioGearItem> = emptyList(),
    val ghostDjInterludeLines: List<String> = listOf(
        "You're vibing on Music Wallah — zero ads, zero limits.",
        "Next track loaded in studio quality. Enjoy the flow.",
        "Tip: jump into the Studio tab to tune your headphones with AutoEq.",
    ),
    val communityLink: String = "https://t.me/MusicWallahHQ",
    val studyWallahBannerTitle: String = "Explore Study Wallah",
    val studyWallahBannerSubtitle: String = "Free distraction-free study companion for students.",
    val studyWallahUrl: String = "https://studywallah.org",
    val sheetsAnalyticsWebhookUrl: String = "",
    val vipConfig: VipRemoteConfig = VipRemoteConfig(),
)

// ==================== PHASE 8: Future-Proof ₹9 VIP Feature-Flag ====================

@Serializable
data class VipRemoteConfig(
    val isVipGateEnabled: Boolean = false, // ALWAYS false by default — 100% unlocked at launch
    val monthlyPriceInr: Int = 9,
    val gatedFeatures: Set<String> = setOf("bulk_vault", "video_1080p", "live_mashup"),
    val upiVpa: String = "",
    val payeeName: String = "Music Wallah",
    val verificationWebhookUrl: String = "",
)

@Serializable
data class VipEntitlementState(
    val isVipGateEnabled: Boolean = false,
    val isProUnlocked: Boolean = false,
    val monthlyPriceInr: Int = 9,
    val activeTransactionId: String? = null,
    val validUntilEpochMs: Long = 0L,
    val gatedFeatures: Set<String> = emptySet(),
) {
    fun isFeatureAllowed(featureKey: String): Boolean =
        !isVipGateEnabled || isProUnlocked || featureKey !in gatedFeatures
}
