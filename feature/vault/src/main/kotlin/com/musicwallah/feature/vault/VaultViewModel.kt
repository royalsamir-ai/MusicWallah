package com.musicwallah.feature.vault

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musicwallah.core.domain.MusicCatalogRepository
import com.musicwallah.core.downloads.BulkDownloadManager
import com.musicwallah.core.downloads.DailyMixCompiler
import com.musicwallah.core.downloads.PowerToolsEngine
import com.musicwallah.core.downloads.PredictiveWifiDownloadWorker
import com.musicwallah.core.featureflags.VipFeatureFlagManager
import com.musicwallah.core.model.AlternateVersionType
import com.musicwallah.core.model.DownloadTask
import com.musicwallah.core.model.ExportFormat
import com.musicwallah.core.model.SearchFilter
import com.musicwallah.core.model.Track
import com.musicwallah.core.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class VaultUiState(
    val zeroDataWifiEnabled: Boolean = false,
    val cacheCapGb: Int = 16,
    val usedMb: Long = 0L,
    val dailyMix: List<Track> = emptyList(),
    val hiddenGemsOnly: Boolean = false,
    val statusMessage: String? = null,
    val vipBlockedFeature: Boolean = false,
)

@HiltViewModel
class VaultViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val bulkDownloadManager: BulkDownloadManager,
    private val dailyMixCompiler: DailyMixCompiler,
    private val powerTools: PowerToolsEngine,
    private val vipFlags: VipFeatureFlagManager,
    private val catalogRepository: MusicCatalogRepository,
    private val playbackController: PlaybackController,
) : ViewModel() {

    val downloads: StateFlow<List<DownloadTask>> = bulkDownloadManager.tasks
        .map { it.values.toList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(VaultUiState(usedMb = bulkDownloadManager.getUsedVaultBytes() / (1024L * 1024L)))
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    init {
        refreshDailyMix()
    }

    fun refreshDailyMix() {
        viewModelScope.launch {
            val mix = dailyMixCompiler.compileDailyMix(25)
            _uiState.update { it.copy(dailyMix = mix, usedMb = bulkDownloadManager.getUsedVaultBytes() / (1024L * 1024L)) }
        }
    }

    fun toggleZeroDataWifi(enabled: Boolean) {
        if (enabled) PredictiveWifiDownloadWorker.scheduleNightly(context)
        else PredictiveWifiDownloadWorker.cancel(context)
        _uiState.update {
            it.copy(
                zeroDataWifiEnabled = enabled,
                statusMessage = if (enabled) "Zero-Data Mode ON: nightly Wi-Fi auto-download scheduled" else "Zero-Data Mode OFF",
            )
        }
    }

    fun setCacheCapGb(gb: Int) {
        bulkDownloadManager.setCacheLimitGb(gb)
        _uiState.update { it.copy(cacheCapGb = gb, statusMessage = "Smart cache cap set to ${gb}GB") }
    }

    fun downloadCurrentTrack() {
        if (!vipFlags.canUseFeature(VipFeatureFlagManager.FEATURE_BULK_VAULT)) {
            _uiState.update { it.copy(vipBlockedFeature = true, statusMessage = "Music Wallah Pro required") }
            return
        }
        val track = playbackController.state.value.currentTrack ?: return
        bulkDownloadManager.enqueueTrack(track)
        _uiState.update { it.copy(statusMessage = "Queued \"${track.title}\" in Offline Vault") }
    }

    fun downloadDailyMixBulk() {
        if (!vipFlags.canUseFeature(VipFeatureFlagManager.FEATURE_BULK_VAULT)) {
            _uiState.update { it.copy(vipBlockedFeature = true) }
            return
        }
        val mix = _uiState.value.dailyMix
        if (mix.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "Listen to a few tracks first to compile your Daily Mix") }
            return
        }
        bulkDownloadManager.enqueueBulk(mix, isDailyMixAuto = true)
        _uiState.update { it.copy(statusMessage = "Downloading ${mix.size} Daily Mix tracks in parallel…") }
    }

    fun pause(trackId: String) = bulkDownloadManager.pause(trackId)
    fun resume(trackId: String) = bulkDownloadManager.resume(trackId)
    fun remove(trackId: String) {
        bulkDownloadManager.remove(trackId)
        _uiState.update { it.copy(usedMb = bulkDownloadManager.getUsedVaultBytes() / (1024L * 1024L)) }
    }

    fun exportTrack(trackId: String, format: ExportFormat) {
        bulkDownloadManager.exportToMusicLibrary(trackId, format)
            .onSuccess { uri -> _uiState.update { it.copy(statusMessage = "Exported .${format.extension} with tags to Music/MusicWallah") } }
            .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
    }

    fun jumpToHookChorus() {
        val dur = playbackController.state.value.durationMs
        val target = powerTools.estimateHookStartMs(dur)
        playbackController.seekTo(target)
        _uiState.update { it.copy(statusMessage = "Jumped straight to Hook/Drop (${target / 1000}s)") }
    }

    fun cutRingtoneFromCurrent(task: DownloadTask, setAsDefault: Boolean) {
        val path = task.localPath ?: return
        val file = File(path)
        if (!file.exists()) return
        viewModelScope.launch {
            val start = powerTools.estimateHookStartMs(playbackController.state.value.durationMs.takeIf { it > 0 } ?: 180_000L)
            powerTools.trimToClipAndOptionallySetRingtone(file, start, 25, task.title, setAsDefault)
                .onSuccess { _uiState.update { it.copy(statusMessage = if (setAsDefault) "Ringtone set!" else "Saved 25s clip to Ringtones/MusicWallah") } }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun runTrueFisherYatesShuffle() {
        val q = playbackController.state.value.queue
        if (q.isEmpty()) return
        val shuffled = powerTools.trueFisherYatesShuffle(q, playbackController.state.value.currentTrack?.id)
        val filtered = if (_uiState.value.hiddenGemsOnly) powerTools.filterHiddenGems(shuffled) else shuffled
        filtered.firstOrNull()?.let { playbackController.playTrack(it, filtered, startRadio = false) }
        _uiState.update { it.copy(statusMessage = "Applied 100% True Fisher-Yates Shuffle (${filtered.size} tracks, 0 repeats)") }
    }

    fun toggleHiddenGems(enabled: Boolean) {
        _uiState.update { it.copy(hiddenGemsOnly = enabled) }
    }

    fun switchAlternateVersion(variant: AlternateVersionType) {
        val track = playbackController.state.value.currentTrack ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Finding ${variant.label} version…") }
            catalogRepository.search("${track.title} ${track.artistDisplay} ${variant.querySuffix}", SearchFilter.SONGS)
                .onSuccess { page ->
                    val hit = page.sections.flatMap { it.items }.mapNotNull { it.toTrackOrNull() }.firstOrNull()
                    if (hit != null) {
                        playbackController.playTrack(hit, listOf(hit), startRadio = true)
                        _uiState.update { it.copy(statusMessage = "Switched to ${variant.label}: ${hit.title}") }
                    } else {
                        _uiState.update { it.copy(statusMessage = "No ${variant.label} match found") }
                    }
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }
}
