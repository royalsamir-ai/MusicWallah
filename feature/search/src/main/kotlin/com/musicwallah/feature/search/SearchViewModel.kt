package com.musicwallah.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musicwallah.core.common.ParsedMediaLink
import com.musicwallah.core.common.YouTubeUrlParser
import com.musicwallah.core.database.SearchHistoryDao
import com.musicwallah.core.database.SearchHistoryEntity
import com.musicwallah.core.domain.GetTrackForPlayUseCase
import com.musicwallah.core.domain.MusicCatalogRepository
import com.musicwallah.core.model.HomeSection
import com.musicwallah.core.model.MediaShelfItem
import com.musicwallah.core.model.SearchFilter
import com.musicwallah.core.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val selectedFilter: SearchFilter = SearchFilter.ALL,
    val suggestions: List<String> = emptyList(),
    val sections: List<HomeSection> = emptyList(),
    val isLoading: Boolean = false,
    val detectedUrl: Boolean = false,
    val errorMessage: String? = null,
)

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val catalogRepository: MusicCatalogRepository,
    private val getTrackForPlayUseCase: GetTrackForPlayUseCase,
    private val searchHistoryDao: SearchHistoryDao,
    private val playbackController: PlaybackController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val recentQueries: StateFlow<List<String>> = searchHistoryDao.observeRecent()
        .map { rows -> rows.map { it.query } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var suggestionJob: Job? = null

    fun onQueryChange(newQuery: String) {
        val isLink = YouTubeUrlParser.looksLikeYouTubeLink(newQuery)
        _uiState.update {
            it.copy(
                query = newQuery,
                detectedUrl = isLink,
                errorMessage = null,
                sections = if (newQuery.isBlank()) emptyList() else it.sections,
            )
        }
        suggestionJob?.cancel()
        if (newQuery.isBlank() || isLink) {
            _uiState.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(220L)
            catalogRepository.getSearchSuggestions(newQuery)
                .onSuccess { list ->
                    _uiState.update { it.copy(suggestions = list) }
                }
        }
    }

    fun selectFilter(filter: SearchFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
        val q = _uiState.value.query
        if (q.isNotBlank() && !YouTubeUrlParser.looksLikeYouTubeLink(q)) {
            executeSearch(q, filter)
        }
    }

    fun submit(rawQuery: String = _uiState.value.query, onOpenNowPlaying: () -> Unit = {}) {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) return
        val parsedLink = YouTubeUrlParser.parse(trimmed)
        if (parsedLink != null) {
            playParsedLink(parsedLink, onOpenNowPlaying)
            return
        }
        _uiState.update { it.copy(query = trimmed, suggestions = emptyList()) }
        viewModelScope.launch { searchHistoryDao.upsert(SearchHistoryEntity(query = trimmed)) }
        executeSearch(trimmed, _uiState.value.selectedFilter)
    }

    fun onItemClick(item: MediaShelfItem, section: HomeSection, onOpenNowPlaying: () -> Unit) {
        val track = item.toTrackOrNull()
        if (track != null) {
            val queue = section.items.mapNotNull { it.toTrackOrNull() }.ifEmpty { listOf(track) }
            playbackController.playTrack(track, queue, startRadio = true)
            onOpenNowPlaying()
            return
        }
        val browseId = item.browseId ?: item.playlistId?.let { if (it.startsWith("VL")) it else "VL$it" } ?: return
        viewModelScope.launch {
            catalogRepository.browse(browseId, item.params)
                .onSuccess { page ->
                    val first = page.tracks.firstOrNull()
                    if (first != null) {
                        playbackController.playTrack(first, page.tracks, startRadio = false)
                        onOpenNowPlaying()
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Could not open result") }
                }
        }
    }

    fun removeHistory(query: String) {
        viewModelScope.launch { searchHistoryDao.delete(query) }
    }

    private fun executeSearch(query: String, filter: SearchFilter) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            catalogRepository.search(query, filter)
                .onSuccess { page ->
                    _uiState.update { it.copy(sections = page.sections, isLoading = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Search failed. Please retry.",
                        )
                    }
                }
        }
    }

    private fun playParsedLink(link: ParsedMediaLink, onOpenNowPlaying: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (link) {
                is ParsedMediaLink.Video -> {
                    getTrackForPlayUseCase.resolveSingleTrack(link.videoId)
                        .onSuccess { track ->
                            _uiState.update { it.copy(isLoading = false) }
                            playbackController.playTrack(track, listOf(track), startRadio = true)
                            onOpenNowPlaying()
                        }
                        .onFailure { err ->
                            _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                        }
                }
                is ParsedMediaLink.Playlist -> {
                    getTrackForPlayUseCase.resolvePlaylist(link.playlistId)
                        .onSuccess { page ->
                            _uiState.update { it.copy(isLoading = false) }
                            page.tracks.firstOrNull()?.let { first ->
                                playbackController.playTrack(first, page.tracks, startRadio = false)
                                onOpenNowPlaying()
                            }
                        }
                        .onFailure { err ->
                            _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                        }
                }
                is ParsedMediaLink.Channel -> {
                    _uiState.update { it.copy(isLoading = false) }
                    executeSearch(link.channelIdOrHandle, SearchFilter.ARTISTS)
                }
            }
        }
    }
}
