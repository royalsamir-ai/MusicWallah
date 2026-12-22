package com.musicwallah.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musicwallah.core.domain.CommentsRepository
import com.musicwallah.core.domain.DislikeRepository
import com.musicwallah.core.model.CommentsPage
import com.musicwallah.core.model.DislikeStats
import com.musicwallah.core.model.PlaybackMode
import com.musicwallah.core.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlayerExtraUiState(
    val dislikeStats: DislikeStats? = null,
    val commentsPage: CommentsPage? = null,
    val isLoadingComments: Boolean = false,
    val isPostingComment: Boolean = false,
    val commentStatus: String? = null,
    val showCommentsSheet: Boolean = false,
    val showQueueSheet: Boolean = false,
    val showSubtitleSheet: Boolean = false,
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val playbackController: PlaybackController,
    private val dislikeRepository: DislikeRepository,
    private val commentsRepository: CommentsRepository,
) : ViewModel() {

    val playbackState = playbackController.state
    val mediaController = playbackController.playerInstance
    val audioFxState = playbackController.audioFxEngine.runtimeState

    private val _extraState = MutableStateFlow(PlayerExtraUiState())
    val extraState: StateFlow<PlayerExtraUiState> = _extraState.asStateFlow()

    init {
        viewModelScope.launch {
            playbackController.state
                .map { it.currentTrack?.id }
                .distinctUntilChanged()
                .collect { videoId ->
                    _extraState.update {
                        it.copy(
                            dislikeStats = null,
                            commentsPage = null,
                            commentStatus = null,
                        )
                    }
                    if (!videoId.isNullOrBlank()) {
                        fetchDislikes(videoId)
                    }
                }
        }
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun setPlaybackSpeed(speed: Float) = playbackController.setPlaybackSpeed(speed)
    fun switchPlaybackMode(mode: PlaybackMode) = playbackController.switchPlaybackMode(mode)
    fun selectSubtitle(lang: String?) {
        playbackController.selectSubtitle(lang)
        _extraState.update { it.copy(showSubtitleSheet = false) }
    }
    fun playQueueIndex(index: Int) = playbackController.playQueueIndex(index)
    fun retryStream() = playbackController.retryCurrentStream()
    fun attachIFrameView(container: android.widget.FrameLayout) =
        playbackController.iFrameEngine.attachTo(container)

    fun openComments() {
        val videoId = playbackController.state.value.currentTrack?.id ?: return
        _extraState.update { it.copy(showCommentsSheet = true, commentStatus = null) }
        if (_extraState.value.commentsPage?.videoId != videoId) {
            loadComments(videoId, continuation = null)
        }
    }

    fun closeComments() = _extraState.update { it.copy(showCommentsSheet = false) }
    fun openQueue() = _extraState.update { it.copy(showQueueSheet = true) }
    fun closeQueue() = _extraState.update { it.copy(showQueueSheet = false) }
    fun openSubtitles() = _extraState.update { it.copy(showSubtitleSheet = true) }
    fun closeSubtitles() = _extraState.update { it.copy(showSubtitleSheet = false) }

    fun loadMoreComments() {
        val page = _extraState.value.commentsPage ?: return
        val token = page.continuation ?: return
        loadComments(page.videoId, continuation = token)
    }

    fun postComment(text: String) {
        val videoId = playbackController.state.value.currentTrack?.id ?: return
        val createParams = _extraState.value.commentsPage?.createCommentParams
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            _extraState.update { it.copy(isPostingComment = true, commentStatus = null) }
            commentsRepository.postComment(videoId, trimmed, createParams)
                .onSuccess { ok ->
                    _extraState.update {
                        it.copy(
                            isPostingComment = false,
                            commentStatus = if (ok) "Comment posted" else "Could not confirm comment post",
                        )
                    }
                    if (ok) loadComments(videoId, continuation = null)
                }
                .onFailure { err ->
                    _extraState.update {
                        it.copy(
                            isPostingComment = false,
                            commentStatus = err.message ?: "Sign in inside Settings to post comments",
                        )
                    }
                }
        }
    }

    private fun fetchDislikes(videoId: String) {
        viewModelScope.launch {
            dislikeRepository.getStats(videoId).onSuccess { stats ->
                if (playbackController.state.value.currentTrack?.id == videoId) {
                    _extraState.update { it.copy(dislikeStats = stats) }
                }
            }
        }
    }

    private fun loadComments(videoId: String, continuation: String?) {
        viewModelScope.launch {
            _extraState.update { it.copy(isLoadingComments = true, commentStatus = null) }
            commentsRepository.getComments(videoId, continuation)
                .onSuccess { page ->
                    _extraState.update { current ->
                        val merged = if (continuation != null && current.commentsPage?.videoId == videoId) {
                            page.copy(
                                comments = (current.commentsPage.comments + page.comments).distinctBy { it.commentId },
                                createCommentParams = page.createCommentParams ?: current.commentsPage.createCommentParams,
                                totalCountText = page.totalCountText ?: current.commentsPage.totalCountText,
                            )
                        } else {
                            page
                        }
                        current.copy(commentsPage = merged, isLoadingComments = false)
                    }
                }
                .onFailure { err ->
                    _extraState.update {
                        it.copy(
                            isLoadingComments = false,
                            commentStatus = err.message ?: "Unable to load comments",
                        )
                    }
                }
        }
    }
}
