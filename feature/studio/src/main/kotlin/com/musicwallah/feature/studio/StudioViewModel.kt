package com.musicwallah.feature.studio

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musicwallah.core.audiofx.AutoEqRepository
import com.musicwallah.core.domain.MusicCatalogRepository
import com.musicwallah.core.model.AutoEqProfile
import com.musicwallah.core.model.DeckFilterMode
import com.musicwallah.core.model.RemixPreset
import com.musicwallah.core.model.SearchFilter
import com.musicwallah.core.model.Track
import com.musicwallah.core.model.VocalMode
import com.musicwallah.core.player.AudioFxEngineController
import com.musicwallah.core.player.DualDeckMashupEngine
import com.musicwallah.core.player.PlaybackController
import com.musicwallah.core.remoteconfig.RemoteConfigManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class StudioTab(val label: String) {
    FX_EQ("Sound FX"),
    MASHUP("Live Mashup"),
    AUTOMIX("AutoMix & Smart"),
}

data class StudioUiState(
    val selectedTab: StudioTab = StudioTab.FX_EQ,
    val showAutoEqSheet: Boolean = false,
    val autoEqSearchQuery: String = "",
    val autoEqResults: List<AutoEqProfile> = emptyList(),
    val isSyncingAutoEq: Boolean = false,
    val autoEqStatus: String? = null,
    val deckPickerTargetIsA: Boolean? = null,
    val deckSearchQuery: String = "",
    val deckSearchResults: List<Track> = emptyList(),
    val isSearchingDeck: Boolean = false,
)

@HiltViewModel
class StudioViewModel @Inject constructor(
    private val audioFxEngine: AudioFxEngineController,
    private val autoEqRepository: AutoEqRepository,
    private val mashupEngine: DualDeckMashupEngine,
    private val playbackController: PlaybackController,
    private val catalogRepository: MusicCatalogRepository,
    private val remoteConfigManager: RemoteConfigManager,
) : ViewModel() {

    val fxState = audioFxEngine.runtimeState
    val mashupState = mashupEngine.state
    val currentPlayback = playbackController.state
    val remoteConfig = remoteConfigManager.config

    private val _uiState = MutableStateFlow(
        StudioUiState(autoEqResults = autoEqRepository.builtInProfiles()),
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    fun selectTab(tab: StudioTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    // ---- Sound FX & 10-Band EQ ----
    fun setEqEnabled(enabled: Boolean) = audioFxEngine.setEqEnabled(enabled)
    fun setEqBand(index: Int, gainDb: Float) = audioFxEngine.setEqBand(index, gainDb)
    fun resetEqFlat() = audioFxEngine.resetEqFlat()
    fun setPreampDb(db: Float) = audioFxEngine.setPreampDb(db)
    fun setSpatial8d(enabled: Boolean, orbitHz: Float? = null) = audioFxEngine.setSpatial8d(enabled, orbitHz)
    fun setLoudnessGainMb(mb: Int) = audioFxEngine.setLoudnessGainMb(mb)
    fun setBassBoost(strength: Int) = audioFxEngine.setBassBoostStrength(strength)
    fun applyRemixPreset(preset: RemixPreset) = audioFxEngine.applyRemixPreset(preset)

    fun setReverbMix(mix: Float) {
        val s = fxState.value.settings
        audioFxEngine.setCustomDsp(s.playbackSpeed, s.playbackPitch, mix, s.vocalMode, s.vocalStrength)
    }

    fun setPitchAndSpeed(speed: Float, pitch: Float) {
        val s = fxState.value.settings
        audioFxEngine.setCustomDsp(speed, pitch, s.reverbMix, s.vocalMode, s.vocalStrength)
    }

    fun setVocalMode(mode: VocalMode, strength: Float? = null) {
        val s = fxState.value.settings
        audioFxEngine.setCustomDsp(s.playbackSpeed, s.playbackPitch, s.reverbMix, mode, strength ?: s.vocalStrength)
    }

    // ---- AutoEq (~8,850+ profiles + local import) ----
    fun openAutoEqSheet() {
        _uiState.update { it.copy(showAutoEqSheet = true) }
        searchAutoEq(_uiState.value.autoEqSearchQuery)
    }

    fun closeAutoEqSheet() = _uiState.update { it.copy(showAutoEqSheet = false) }

    fun searchAutoEq(query: String) {
        _uiState.update { it.copy(autoEqSearchQuery = query) }
        viewModelScope.launch {
            val results = autoEqRepository.searchProfiles(query)
            _uiState.update { it.copy(autoEqResults = results) }
        }
    }

    fun syncFullAutoEqCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingAutoEq = true, autoEqStatus = "Downloading ~8,850+ AutoEq index…") }
            autoEqRepository.syncFullAutoEqIndex(forceRefresh = true)
                .onSuccess { count ->
                    val results = autoEqRepository.searchProfiles(_uiState.value.autoEqSearchQuery)
                    _uiState.update {
                        it.copy(
                            isSyncingAutoEq = false,
                            autoEqResults = results,
                            autoEqStatus = "Cached $count profiles offline",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isSyncingAutoEq = false, autoEqStatus = "Index sync failed: ${err.message}")
                    }
                }
        }
    }

    fun selectAutoEqProfile(profile: AutoEqProfile) {
        audioFxEngine.applyAutoEqProfile(profile)
        _uiState.update { it.copy(showAutoEqSheet = false, autoEqStatus = "Applied: ${profile.name}") }
    }

    fun importAutoEqFile(uri: Uri) {
        viewModelScope.launch {
            autoEqRepository.importFromUri(uri)
                .onSuccess { profile ->
                    audioFxEngine.applyAutoEqProfile(profile)
                    _uiState.update { it.copy(autoEqStatus = "Imported ${profile.name}", showAutoEqSheet = false) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(autoEqStatus = err.message ?: "Import failed") }
                }
        }
    }

    // ---- Dual-Deck Live Mashup ----
    fun loadCurrentTrackIntoDeck(isDeckA: Boolean) {
        val track = currentPlayback.value.currentTrack ?: return
        mashupEngine.loadTrack(isDeckA, track, autoPlay = false)
    }

    fun openDeckTrackPicker(isDeckA: Boolean) {
        _uiState.update { it.copy(deckPickerTargetIsA = isDeckA, deckSearchResults = emptyList()) }
    }

    fun closeDeckTrackPicker() = _uiState.update { it.copy(deckPickerTargetIsA = null) }

    fun updateDeckSearchQuery(query: String) {
        _uiState.update { it.copy(deckSearchQuery = query) }
    }

    fun runDeckSearch() {
        val q = _uiState.value.deckSearchQuery.trim()
        if (q.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingDeck = true) }
            catalogRepository.search(q, SearchFilter.SONGS)
                .onSuccess { page ->
                    val tracks = page.sections.flatMap { it.items }.mapNotNull { it.toTrackOrNull() }
                    _uiState.update { it.copy(deckSearchResults = tracks, isSearchingDeck = false) }
                }
                .onFailure {
                    _uiState.update { it.copy(isSearchingDeck = false) }
                }
        }
    }

    fun pickDeckTrack(track: Track) {
        val targetIsA = _uiState.value.deckPickerTargetIsA ?: return
        mashupEngine.loadTrack(targetIsA, track, autoPlay = false)
        _uiState.update { it.copy(deckPickerTargetIsA = null) }
    }

    fun toggleDeckPlay(isDeckA: Boolean) = mashupEngine.togglePlayPause(isDeckA)
    fun playBothDecks() = mashupEngine.playBothSynced()
    fun pauseBothDecks() = mashupEngine.pauseBoth()
    fun nudgeDeck(isDeckA: Boolean, deltaMs: Long) = mashupEngine.nudgeBeat(isDeckA, deltaMs)
    fun setDeckFilter(isDeckA: Boolean, mode: DeckFilterMode) = mashupEngine.setFilterMode(isDeckA, mode)
    fun setDeckVolume(isDeckA: Boolean, vol: Float) = mashupEngine.setDeckVolume(isDeckA, vol)
    fun setCrossfader(value: Float) = mashupEngine.setCrossfader(value)
    fun setDeckSpeed(isDeckA: Boolean, speed: Float) = mashupEngine.setSpeedAndPitch(isDeckA, speed)
    fun syncMashupBpm(masterIsA: Boolean) = mashupEngine.setSyncEnabled(enabled = true, masterIsA = masterIsA)

    // ---- Crossfade / AutoMix / Sleep Timer / SponsorBlock / Noise-Adaptive ----
    fun setCrossfade(sec: Int, autoMix: Boolean? = null) = audioFxEngine.setCrossfade(sec, autoMix)
    fun startSleepTimer(minutes: Int) = audioFxEngine.startSleepTimer(minutes)
    fun setSleepFadeOutSec(sec: Int) = audioFxEngine.setSleepTimerFadeOutSec(sec)
    fun setSponsorBlockEnabled(enabled: Boolean) = audioFxEngine.setSponsorBlockEnabled(enabled)
    fun toggleSponsorCategory(category: String) = audioFxEngine.toggleSponsorCategory(category)
    fun setNoiseAdaptive(enabled: Boolean, sensitivity: Float? = null) = audioFxEngine.setNoiseAdaptive(enabled, sensitivity)
    fun onMicPermissionGranted() = audioFxEngine.retryNoiseAdaptiveAfterPermission()
}
