package com.musicwallah.core.player

import com.musicwallah.core.model.AudioStreamOption
import com.musicwallah.core.model.BackdropMedia
import com.musicwallah.core.model.PlaybackMode
import com.musicwallah.core.model.StreamSourceEngine
import com.musicwallah.core.model.SubtitleOption
import com.musicwallah.core.model.Track
import com.musicwallah.core.model.VideoStreamOption

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackMode: PlaybackMode = PlaybackMode.AUDIO_ONLY,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val activeEngine: StreamSourceEngine? = null,
    val activeAudioStream: AudioStreamOption? = null,
    val activeVideoStream: VideoStreamOption? = null,
    val availableSubtitles: List<SubtitleOption> = emptyList(),
    val selectedSubtitleLang: String? = null,
    val backdrop: BackdropMedia? = null,
    val errorMessage: String? = null,
    val debugSourceApi: String = "Idle",
    val debugStreamUrl: String = "NULL",
    val debugHttpStatus: String = "—",
    val debugPlayerError: String = "None",
    val playerStatusLabel: String = "Idle",
) {
    val hasActiveTrack: Boolean get() = currentTrack != null
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
