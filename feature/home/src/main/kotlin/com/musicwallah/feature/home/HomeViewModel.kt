package com.musicwallah.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musicwallah.core.common.ParsedMediaLink
import com.musicwallah.core.common.YouTubeUrlParser
import com.musicwallah.core.domain.GetTrackForPlayUseCase
import com.musicwallah.core.domain.MusicCatalogRepository
import com.musicwallah.core.model.HomeChip
import com.musicwallah.core.model.HomeSection
import com.musicwallah.core.model.MediaShelfItem
import com.musicwallah.core.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class DiscoveryTab(val label: String) {
    HOME("For You"),
    MOODS("Moods"),
    CHARTS("Charts"),
    PODCASTS("Podcasts"),
    LIVE("Live"),
}

data class HomeUiState(
    val selectedTab: DiscoveryTab = DiscoveryTab.HOME,
    val chips: List<HomeChip> = emptyList(),
    val selectedChipParams: String? = null,
    val sections: List<HomeSection> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val pasteStatusMessage: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val catalogRepository: MusicCatalogRepository,
    private val getTrackForPlayUseCase: GetTrackForPlayUseCase,
    private val playbackController: PlaybackController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    val playbackState = playbackController.state

    init {
        // Zero-friction launch: immediately load live Home Feed without any login gate
        loadTab(DiscoveryTab.HOME, forceRefresh = false)
    }

    fun selectTab(tab: DiscoveryTab) {
        if (_uiState.value.selectedTab == tab && _uiState.value.sections.isNotEmpty()) return
        _uiState.update { it.copy(selectedTab = tab, selectedChipParams = null) }
        loadTab(tab, forceRefresh = false)
    }

    fun selectChip(chip: HomeChip) {
        val nextParams = if (_uiState.value.selectedChipParams == chip.params) null else chip.params
        _uiState.update { it.copy(selectedChipParams = nextParams) }
        loadHome(params = nextParams, forceRefresh = true)
    }

    fun refresh() {
        _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        loadTab(_uiState.value.selectedTab, forceRefresh = true)
    }

    fun onItemClick(item: MediaShelfItem, parentSection: HomeSection, onOpenPlayer: () -> Unit) {
        val playable = item.toTrackOrNull()
        if (playable != null) {
            val sectionQueue = parentSection.items.mapNotNull { it.toTrackOrNull() }
            playbackController.playTrack(
                track = playable,
                newQueue = sectionQueue.ifEmpty { listOf(playable) },
                startRadio = true,
            )
            onOpenPlayer()
            return
        }

        val browseId = item.browseId ?: item.playlistId?.let { if (it.startsWith("VL")) it else "VL$it" } ?: return
        viewModelScope.launch {
            catalogRepository.browse(browseId, item.params)
                .onSuccess { page ->
                    val first = page.tracks.firstOrNull()
                    if (first != null) {
                        playbackController.playTrack(first, page.tracks, startRadio = false)
                        onOpenPlayer()
                    } else {
                        _uiState.update { it.copy(pasteStatusMessage = "No playable tracks inside \"${item.title}\"") }
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(pasteStatusMessage = err.message ?: "Could not open collection") }
                }
        }
    }

    fun playFromUrl(rawInput: String, onOpenPlayer: () -> Unit) {
        val parsed = YouTubeUrlParser.parse(rawInput)
        if (parsed == null) {
            _uiState.update { it.copy(pasteStatusMessage = "Paste a valid YouTube or YouTube Music link") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(pasteStatusMessage = "Resolving link…") }
            when (parsed) {
                is ParsedMediaLink.Video -> {
                    getTrackForPlayUseCase.resolveSingleTrack(parsed.videoId)
                        .onSuccess { track ->
                            playbackController.playTrack(track, listOf(track), startRadio = true)
                            _uiState.update { it.copy(pasteStatusMessage = null) }
                            onOpenPlayer()
                        }
                        .onFailure { err ->
                            _uiState.update { it.copy(pasteStatusMessage = err.message ?: "Failed to resolve video") }
                        }
                }
                is ParsedMediaLink.Playlist -> {
                    getTrackForPlayUseCase.resolvePlaylist(parsed.playlistId)
                        .onSuccess { page ->
                            val first = page.tracks.firstOrNull()
                            if (first != null) {
                                playbackController.playTrack(first, page.tracks, startRadio = false)
                                _uiState.update { it.copy(pasteStatusMessage = null) }
                                onOpenPlayer()
                            } else {
                                _uiState.update { it.copy(pasteStatusMessage = "Playlist has no playable songs") }
                            }
                        }
                        .onFailure { err ->
                            _uiState.update { it.copy(pasteStatusMessage = err.message ?: "Failed to load playlist") }
                        }
                }
                is ParsedMediaLink.Channel -> {
                    _uiState.update { it.copy(pasteStatusMessage = "Channel links can be opened via Search") }
                }
            }
        }
    }

    fun clearPasteStatus() {
        _uiState.update { it.copy(pasteStatusMessage = null) }
    }

    private fun loadTab(tab: DiscoveryTab, forceRefresh: Boolean) {
        when (tab) {
            DiscoveryTab.HOME -> loadHome(_uiState.value.selectedChipParams, forceRefresh)
            DiscoveryTab.MOODS -> fetchFeed { catalogRepository.getMoodsAndGenres() }
            DiscoveryTab.CHARTS -> fetchFeed { catalogRepository.getCharts() }
            DiscoveryTab.PODCASTS -> fetchFeed { catalogRepository.getPodcasts() }
            DiscoveryTab.LIVE -> fetchFeed { catalogRepository.getLiveStations() }
        }
    }

    private fun loadHome(params: String?, forceRefresh: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.sections.isEmpty(), errorMessage = null) }
            catalogRepository.getHomeFeed(params = params, forceRefresh = forceRefresh)
                .onSuccess { feed ->
                    _uiState.update {
                        it.copy(
                            sections = feed.sections,
                            chips = feed.chips.ifEmpty { it.chips },
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = err.message ?: "Unable to fetch Music feed. Check internet connection.",
                        )
                    }
                }
        }
    }

    private fun fetchFeed(loader: suspend () -> Result<com.musicwallah.core.model.HomeFeed>) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            loader()
                .onSuccess { feed ->
                    _uiState.update {
                        it.copy(
                            sections = feed.sections,
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = err.message ?: "Could not load section.",
                        )
                    }
                }
        }
    }
}
