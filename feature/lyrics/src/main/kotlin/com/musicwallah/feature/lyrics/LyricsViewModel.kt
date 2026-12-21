package com.musicwallah.feature.lyrics

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musicwallah.core.domain.MusicCatalogRepository
import com.musicwallah.core.lyrics.EightSourceLyricsEngine
import com.musicwallah.core.lyrics.LyricMediaExporter
import com.musicwallah.core.lyrics.LyricsTranslator
import com.musicwallah.core.model.LyricsSourceId
import com.musicwallah.core.model.RecognitionResult
import com.musicwallah.core.model.SearchFilter
import com.musicwallah.core.model.SyncedLyrics
import com.musicwallah.core.model.VibeAnalysis
import com.musicwallah.core.player.PlaybackController
import com.musicwallah.core.recognition.AudioFingerprintEngine
import com.musicwallah.core.recognition.GhostDjController
import com.musicwallah.core.recognition.ImageToVibeAnalyzer
import com.musicwallah.core.recognition.SmartDiscoveryEngine
import com.musicwallah.core.remoteconfig.RemoteConfigManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LyricsUiState(
    val lyrics: SyncedLyrics? = null,
    val isLoading: Boolean = false,
    val showRomanized: Boolean = false,
    val showTranslated: Boolean = false,
    val selectedSource: LyricsSourceId? = null,
    val statusMessage: String? = null,
    val reelProgress: Float? = null,
    val recognitionResult: RecognitionResult? = null,
    val isRecognizing: Boolean = false,
    val vibeAnalysis: VibeAnalysis? = null,
    val ghostDjEnabled: Boolean = false,
    val aiFilterEnabled: Boolean = true,
    val tasteSummary: String = "",
)

@HiltViewModel
class LyricsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lyricsEngine: EightSourceLyricsEngine,
    private val translator: LyricsTranslator,
    private val mediaExporter: LyricMediaExporter,
    private val fingerprintEngine: AudioFingerprintEngine,
    private val imageToVibeAnalyzer: ImageToVibeAnalyzer,
    private val smartDiscovery: SmartDiscoveryEngine,
    private val ghostDj: GhostDjController,
    private val remoteConfig: RemoteConfigManager,
    private val catalogRepository: MusicCatalogRepository,
    private val playbackController: PlaybackController,
) : ViewModel() {

    val playbackState = playbackController.state

    private val _uiState = MutableStateFlow(
        LyricsUiState(
            ghostDjEnabled = ghostDj.enabled,
            aiFilterEnabled = smartDiscovery.aiFilterEnabled,
        ),
    )
    val uiState: StateFlow<LyricsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            playbackController.state
                .map { it.currentTrack?.id }
                .distinctUntilChanged()
                .collect { vid ->
                    if (!vid.isNullOrBlank()) fetchLyrics(source = null)
                    _uiState.update { it.copy(tasteSummary = smartDiscovery.readTasteProfile()) }
                }
        }
    }

    fun fetchLyrics(source: LyricsSourceId?) {
        val track = playbackController.state.value.currentTrack ?: return
        _uiState.update { it.copy(isLoading = true, selectedSource = source, statusMessage = null) }
        viewModelScope.launch {
            lyricsEngine.fetchLyrics(
                videoId = track.id,
                title = track.title,
                artist = track.artistDisplay,
                durationMs = playbackController.state.value.durationMs.takeIf { it > 0L } ?: track.durationMs,
                preferredSource = source,
                youtubeSubtitles = playbackController.state.value.availableSubtitles,
            ).onSuccess { lyr ->
                _uiState.update { it.copy(lyrics = lyr, isLoading = false, statusMessage = "Source: ${lyr.source.displayName}") }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, statusMessage = err.message) }
            }
        }
    }

    fun seekToLine(timeMs: Long) = playbackController.seekTo(timeMs)

    fun toggleRomanized() = _uiState.update { it.copy(showRomanized = !it.showRomanized) }

    fun toggleTranslation() {
        val next = !_uiState.value.showTranslated
        _uiState.update { it.copy(showTranslated = next) }
        val current = _uiState.value.lyrics ?: return
        if (next && current.lines.any { it.translatedText.isNullOrBlank() }) {
            viewModelScope.launch {
                _uiState.update { it.copy(statusMessage = "Translating lyrics…") }
                translator.translateLines(current.lines, "en")
                    .onSuccess { updated ->
                        _uiState.update { it.copy(lyrics = current.copy(lines = updated), statusMessage = "Translation ready") }
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(statusMessage = err.message ?: "Translation failed") }
                    }
            }
        }
    }

    fun importCustomLrc(uri: Uri) {
        val track = playbackController.state.value.currentTrack ?: return
        viewModelScope.launch {
            lyricsEngine.importCustomLrc(uri, track.id, track.title, track.artistDisplay)
                .onSuccess { lyr -> _uiState.update { it.copy(lyrics = lyr, statusMessage = "Imported custom .lrc") } }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun shareLyricCard() {
        val track = playbackController.state.value.currentTrack ?: return
        val lines = _uiState.value.lyrics?.lines ?: return
        val activeIdx = lines.indexOfLast { it.timeMs <= playbackController.state.value.positionMs }.coerceAtLeast(0)
        val snippet = lines.drop(activeIdx).take(4).map { it.text }
        viewModelScope.launch {
            mediaExporter.exportLyricCardUri(
                title = track.title,
                artist = track.artistDisplay,
                lines = snippet,
                communityLink = remoteConfig.config.value.communityLink,
            ).onSuccess { uri ->
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(share, "Share Lyric Card").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun exportVerticalReelMp4() {
        val track = playbackController.state.value.currentTrack ?: return
        val lyr = _uiState.value.lyrics ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(reelProgress = 0.01f, statusMessage = "Rendering 9:16 Lyric Reel MP4…") }
            mediaExporter.exportVerticalReelMp4(
                title = track.title,
                artist = track.artistDisplay,
                lines = lyr.lines,
                startMs = playbackController.state.value.positionMs,
                durationSec = 10,
                communityLink = remoteConfig.config.value.communityLink,
                onProgress = { p -> _uiState.update { it.copy(reelProgress = p) } },
            ).onSuccess { uri ->
                _uiState.update { it.copy(reelProgress = null, statusMessage = "Saved 9:16 Reel to Movies/MusicWallah ($uri)") }
            }.onFailure { err ->
                _uiState.update { it.copy(reelProgress = null, statusMessage = err.message ?: "Reel export failed") }
            }
        }
    }

    fun recognizeSongNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRecognizing = true, recognitionResult = null, statusMessage = "Listening (5s)…") }
            fingerprintEngine.captureAndRecognize(5)
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(isRecognizing = false, recognitionResult = res, statusMessage = "${res.title} — ${res.artist}")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isRecognizing = false, statusMessage = err.message) }
                }
        }
    }

    fun analyzeImageForVibe(uri: Uri) {
        viewModelScope.launch {
            imageToVibeAnalyzer.analyzeImageUri(uri)
                .onSuccess { vibe ->
                    _uiState.update { it.copy(vibeAnalysis = vibe, statusMessage = "Vibe: ${vibe.moodLabel} — Building playlist…") }
                    catalogRepository.search(vibe.searchQuery, SearchFilter.SONGS).onSuccess { page ->
                        val tracks = smartDiscovery.filterRadioTracks(
                            page.sections.flatMap { it.items }.mapNotNull { it.toTrackOrNull() },
                        )
                        tracks.firstOrNull()?.let { playbackController.playTrack(it, tracks, startRadio = false) }
                    }
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun toggleGhostDj(enabled: Boolean) {
        ghostDj.enabled = enabled
        _uiState.update { it.copy(ghostDjEnabled = enabled) }
        if (enabled) ghostDj.speakPreview("Ghost DJ online on Music Wallah.")
    }

    fun toggleAiArtistFilter(enabled: Boolean) {
        smartDiscovery.aiFilterEnabled = enabled
        _uiState.update { it.copy(aiFilterEnabled = enabled) }
    }
}
