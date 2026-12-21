package com.musicwallah.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.musicwallah.core.alarm.SmartAlarmScheduler
import com.musicwallah.core.datastore.PlayerPreferencesStore
import com.musicwallah.core.domain.AccountSyncRepository
import com.musicwallah.core.featureflags.VipFeatureFlagManager
import com.musicwallah.core.model.AccountSession
import com.musicwallah.core.model.AudioQualityPreset
import com.musicwallah.core.model.MusicAlarmConfig
import com.musicwallah.core.model.PlayerPreferences
import com.musicwallah.core.model.PlaylistSummary
import com.musicwallah.core.model.VideoQualityPreset
import com.musicwallah.core.remoteconfig.RemoteConfigManager
import com.musicwallah.core.remoteconfig.SheetsAnalyticsClient
import com.musicwallah.core.widgets.FloatingBubbleService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val isSyncing: Boolean = false,
    val syncStatus: String? = null,
    val syncedLikedCount: Int? = null,
    val syncedPlaylists: List<PlaylistSummary> = emptyList(),
    val syncedSubsCount: Int? = null,
    val showWebViewLogin: Boolean = false,
    val showVipSheet: Boolean = false,
    val vipStatus: String? = null,
    val remoteConfigUrlInput: String = "",
    val anonUuid: String = "",
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val accountSyncRepository: AccountSyncRepository,
    private val preferencesStore: PlayerPreferencesStore,
    private val remoteConfigManager: RemoteConfigManager,
    private val analyticsClient: SheetsAnalyticsClient,
    private val vipFeatureFlagManager: VipFeatureFlagManager,
    private val alarmScheduler: SmartAlarmScheduler,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    val accounts: StateFlow<List<AccountSession>> = accountSyncRepository.accounts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeAccount: StateFlow<AccountSession?> = accountSyncRepository.activeAccount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val preferences: StateFlow<PlayerPreferences> = preferencesStore.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerPreferences())

    val remoteConfig = remoteConfigManager.config
    val vipEntitlement = vipFeatureFlagManager.entitlement
    val alarmConfig: StateFlow<MusicAlarmConfig> = alarmScheduler.alarmConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MusicAlarmConfig())

    init {
        viewModelScope.launch {
            val uuid = analyticsClient.getOrCreateAnonymousUuid()
            val url = remoteConfigManager.getRemoteUrl()
            _uiState.update { it.copy(anonUuid = uuid, remoteConfigUrlInput = url) }
        }
    }

    fun openWebViewLogin() = _uiState.update { it.copy(showWebViewLogin = true, syncStatus = null) }
    fun closeWebViewLogin() = _uiState.update { it.copy(showWebViewLogin = false) }
    fun openVipSheet() = _uiState.update { it.copy(showVipSheet = true, vipStatus = null) }
    fun closeVipSheet() = _uiState.update { it.copy(showVipSheet = false) }

    fun onCookiesCaptured(cookieHeader: String, sapisid: String, dataSyncId: String?, pageId: String?) {
        _uiState.update { it.copy(showWebViewLogin = false, isSyncing = true, syncStatus = "Verifying YouTube session…") }
        viewModelScope.launch {
            val authIndex = accounts.value.size
            accountSyncRepository.fetchAccountIdentity(cookieHeader, sapisid, authIndex)
                .onSuccess { identity ->
                    val enriched = identity.copy(dataSyncId = dataSyncId, pageId = pageId)
                    accountSyncRepository.saveAccount(enriched, setActive = true)
                    _uiState.update {
                        it.copy(isSyncing = false, syncStatus = "Connected as ${enriched.displayName}.")
                    }
                    syncAllLibrary()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isSyncing = false, syncStatus = "Identity fetch failed: ${err.message}")
                    }
                }
        }
    }

    fun switchAccount(accountId: String?) {
        viewModelScope.launch {
            accountSyncRepository.switchAccount(accountId)
            _uiState.update { it.copy(syncStatus = if (accountId == null) "Guest Mode active" else "Account switched") }
        }
    }

    fun removeAccount(accountId: String) {
        viewModelScope.launch {
            accountSyncRepository.removeAccount(accountId)
            _uiState.update { it.copy(syncStatus = "Account removed") }
        }
    }

    fun syncAllLibrary() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncStatus = "Syncing library…") }
            val liked = accountSyncRepository.syncLikedSongs()
            val playlists = accountSyncRepository.syncPlaylists()
            val subs = accountSyncRepository.syncSubscriptions()
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    syncedLikedCount = liked.getOrNull()?.size,
                    syncedPlaylists = playlists.getOrDefault(emptyList()),
                    syncedSubsCount = subs.getOrNull()?.size,
                    syncStatus = "Synced: ${liked.getOrNull()?.size ?: 0} liked • ${playlists.getOrNull()?.size ?: 0} playlists • ${subs.getOrNull()?.size ?: 0} subs",
                )
            }
        }
    }

    fun setAudioQuality(preset: AudioQualityPreset) { viewModelScope.launch { preferencesStore.setAudioQuality(preset) } }
    fun setVideoQuality(preset: VideoQualityPreset) { viewModelScope.launch { preferencesStore.setVideoQuality(preset) } }
    fun setSendHistoryToGoogle(enabled: Boolean) { viewModelScope.launch { preferencesStore.setSendHistoryToGoogle(enabled) } }
    fun setEnableCanvasBackdrop(enabled: Boolean) { viewModelScope.launch { preferencesStore.setEnableCanvasBackdrop(enabled) } }

    fun openExternalUrl(url: String) {
        if (!url.startsWith("https://")) return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(intent) }
    }

    fun updateRemoteConfigUrl(url: String) = _uiState.update { it.copy(remoteConfigUrlInput = url) }

    fun saveAndRefreshRemoteConfig() {
        viewModelScope.launch {
            remoteConfigManager.setRemoteUrl(_uiState.value.remoteConfigUrlInput)
            _uiState.update { it.copy(syncStatus = "Remote live config refreshed") }
        }
    }

    fun launchUpiPayment() {
        val intent = vipFeatureFlagManager.buildUpiPaymentIntent()
        if (intent != null) {
            runCatching { context.startActivity(intent) }
                .onFailure { _uiState.update { it.copy(vipStatus = "No UPI app found on device") } }
        } else {
            _uiState.update { it.copy(vipStatus = "UPI VPA is not configured yet in Remote Config") }
        }
    }

    fun verifyUpiUtr(utr: String) {
        viewModelScope.launch {
            val uuid = analyticsClient.getOrCreateAnonymousUuid()
            vipFeatureFlagManager.verifyUpiTransaction(utr, uuid)
                .onSuccess { ok ->
                    _uiState.update { it.copy(vipStatus = if (ok) "Music Wallah Pro activated!" else "Transaction not verified yet") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(vipStatus = err.message) }
                }
        }
    }

    fun toggleSmartAlarm(enabled: Boolean, hour: Int, minute: Int) {
        viewModelScope.launch {
            alarmScheduler.saveAndSchedule(
                alarmConfig.value.copy(enabled = enabled, hour = hour, minute = minute),
            )
            _uiState.update {
                it.copy(syncStatus = if (enabled) "Smart fade-in alarm set for %02d:%02d".format(hour, minute) else "Alarm cancelled")
            }
        }
    }

    fun launchFloatingBubble() {
        if (!Settings.canDrawOverlays(context)) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } else {
            context.startService(Intent(context, FloatingBubbleService::class.java))
            _uiState.update { it.copy(syncStatus = "Floating Mini-Player Bubble launched") }
        }
    }
}
