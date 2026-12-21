package com.musicwallah.feature.social

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musicwallah.core.importers.EcosystemImportersAndSync
import com.musicwallah.core.p2p.ListenTogetherManager
import com.musicwallah.core.p2p.SoundCapsuleManager
import com.musicwallah.core.p2p.WalkieTalkieEngine
import com.musicwallah.core.player.PlaybackController
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SocialUiState(
    val hostIpInput: String = "",
    val roomCodeInput: String = "",
    val importUrlInput: String = "",
    val inviteUri: String? = null,
    val statusMessage: String? = null,
    val importedTrackTitles: List<Pair<String, String>> = emptyList(),
)

@HiltViewModel
class SocialViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val listenTogether: ListenTogetherManager,
    private val walkieTalkie: WalkieTalkieEngine,
    private val soundCapsule: SoundCapsuleManager,
    private val importers: EcosystemImportersAndSync,
    private val playbackController: PlaybackController,
) : ViewModel() {

    val roomState = listenTogether.state
    val isTransmitting = walkieTalkie.isTransmitting
    val isListening = walkieTalkie.isListening

    private val _uiState = MutableStateFlow(SocialUiState())
    val uiState: StateFlow<SocialUiState> = _uiState.asStateFlow()

    fun updateHostIp(v: String) = _uiState.update { it.copy(hostIpInput = v) }
    fun updateRoomCode(v: String) = _uiState.update { it.copy(roomCodeInput = v) }
    fun updateImportUrl(v: String) = _uiState.update { it.copy(importUrlInput = v) }

    fun hostRoom() {
        val uri = listenTogether.hostRoom()
        walkieTalkie.startReceiver()
        _uiState.update { it.copy(inviteUri = uri, statusMessage = "Room hosted! Share code ${roomState.value.roomCode} or link.") }
        val cur = playbackController.state.value
        listenTogether.broadcastPlaybackState(cur.currentTrack?.id, cur.positionMs, cur.isPlaying)
    }

    fun joinRoom() {
        val ip = _uiState.value.hostIpInput.trim()
        val code = _uiState.value.roomCodeInput.trim()
        if (ip.isBlank() || code.length < 4) {
            _uiState.update { it.copy(statusMessage = "Enter host IP & 6-digit room code") }
            return
        }
        listenTogether.joinRoom(ip, 41890, code)
        walkieTalkie.startReceiver()
        _uiState.update { it.copy(statusMessage = "Connecting to $ip…") }
    }

    fun leaveRoom() {
        listenTogether.leaveRoom()
        walkieTalkie.stopAll()
        _uiState.update { it.copy(inviteUri = null, statusMessage = "Left room") }
    }

    fun sendEmoji(emoji: String) = listenTogether.sendEmojiReaction(emoji)

    fun toggleWalkieTalkie(start: Boolean) {
        val peer = if (roomState.value.isHost) "255.255.255.255" else roomState.value.hostAddress
        if (start && peer.isNotBlank()) walkieTalkie.startPushToTalk(peer)
        else walkieTalkie.stopPushToTalk()
    }

    fun exportSoundCapsule() {
        val queue = playbackController.state.value.queue
        if (queue.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "Play or queue songs first to create a Sound Capsule") }
            return
        }
        viewModelScope.launch {
            soundCapsule.exportCapsuleJsonUri("MusicWallah_Mix", queue)
                .onSuccess { uri ->
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(share, "Share Sound Capsule").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun importSoundCapsule(uri: Uri) {
        viewModelScope.launch {
            soundCapsule.importCapsuleFromUri(uri)
                .onSuccess { (capsule, _) ->
                    capsule.tracks.firstOrNull()?.let { first ->
                        playbackController.playTrack(first, capsule.tracks, startRadio = false)
                    }
                    _uiState.update { it.copy(statusMessage = "Imported \"${capsule.name}\" (${capsule.tracks.size} tracks)") }
                }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun importExternalPlaylist() {
        val url = _uiState.value.importUrlInput.trim()
        if (url.isBlank()) return
        viewModelScope.launch {
            val res = if (url.contains("apple.com", true)) {
                importers.importPublicAppleMusicPlaylist(url)
            } else {
                importers.importPublicSpotifyPlaylist(url)
            }
            res.onSuccess { list ->
                _uiState.update { it.copy(importedTrackTitles = list, statusMessage = "Imported ${list.size} tracks!") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message) }
            }
        }
    }

    fun backupLocalDatabase() {
        viewModelScope.launch {
            importers.exportLocalSqliteBackup()
                .onSuccess { file -> _uiState.update { it.copy(statusMessage = "Backup saved: ${file.name}") } }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }

    fun restoreLocalDatabase(uri: Uri) {
        viewModelScope.launch {
            importers.restoreLocalSqliteBackup(uri)
                .onSuccess { _uiState.update { it.copy(statusMessage = "SQLite Backup restored. Restart app to apply.") } }
                .onFailure { err -> _uiState.update { it.copy(statusMessage = err.message) } }
        }
    }
}
