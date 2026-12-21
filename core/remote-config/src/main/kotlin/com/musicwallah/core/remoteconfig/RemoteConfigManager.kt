package com.musicwallah.core.remoteconfig

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.AudioGearItem
import com.musicwallah.core.model.RemoteLiveConfig
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.executeString
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

private val Context.remoteConfigStore: DataStore<Preferences> by preferencesDataStore(
    name = "music_wallah_remote_config",
)

/**
 * ₹0-cost Remote JSON Live Config (hosted on GitHub Gist or Google Apps Script).
 * Drives:
 *  - Smart Audio Gear Matcher (affiliate cards in AutoEq/Studio)
 *  - Sponsored Ghost DJ TTS interlude lines
 *  - Community link / viral badge + Study Wallah cross-promo banner
 *  - Google Sheets admin analytics webhook URL
 *  - Phase 8 Remote ₹9 VIP feature-flag toggle (defaults to isVipGateEnabled = false)
 */
@Singleton
class RemoteConfigManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val _config = MutableStateFlow(DEFAULT_CONFIG)
    val config: StateFlow<RemoteLiveConfig> = _config.asStateFlow()

    init {
        appScope.launch(ioDispatcher) {
            loadCachedConfig()
            refreshFromRemote()
        }
    }

    suspend fun getRemoteUrl(): String =
        context.remoteConfigStore.data.first()[KEY_CONFIG_URL].orEmpty().ifBlank { DEFAULT_REMOTE_JSON_URL }

    suspend fun setRemoteUrl(url: String) {
        context.remoteConfigStore.edit { it[KEY_CONFIG_URL] = url.trim() }
        refreshFromRemote()
    }

    suspend fun refreshFromRemote(): Result<RemoteLiveConfig> = runCatching {
        val url = getRemoteUrl()
        if (url.isBlank() || !url.startsWith("https://")) return@runCatching _config.value
        val (code, body) = okHttpClient.executeString(Request.Builder().url(url).get().build())
        if (code !in 200..299) error("Remote config HTTP $code")
        val parsed = json.decodeFromString<RemoteLiveConfig>(body)
        _config.value = parsed
        context.remoteConfigStore.edit { it[KEY_CACHED_JSON] = json.encodeToString(parsed) }
        parsed
    }

    private suspend fun loadCachedConfig() {
        val raw = context.remoteConfigStore.data.first()[KEY_CACHED_JSON] ?: return
        runCatching { json.decodeFromString<RemoteLiveConfig>(raw) }.getOrNull()?.let {
            _config.value = it
        }
    }

    companion object {
        private val KEY_CONFIG_URL = stringPreferencesKey("remote_config_url")
        private val KEY_CACHED_JSON = stringPreferencesKey("cached_remote_config_json")

        // Replace with your live GitHub Gist raw URL or Google Apps Script JSON endpoint
        const val DEFAULT_REMOTE_JSON_URL = ""

        val DEFAULT_CONFIG = RemoteLiveConfig(
            audioGearItems = listOf(
                AudioGearItem(
                    id = "gear_chu2",
                    name = "Moondrop Chu II",
                    brand = "Moondrop",
                    autoEqRating = "9.4 / 10 Harman",
                    priceDisplay = "₹1,890",
                    imageUrl = "",
                    affiliateUrl = "https://www.headphonezone.in/search?q=Moondrop+Chu+II",
                ),
                AudioGearItem(
                    id = "gear_kz_zsn",
                    name = "KZ ZSN Pro X",
                    brand = "KZ",
                    autoEqRating = "8.8 / 10 V-Tune",
                    priceDisplay = "₹1,499",
                    imageUrl = "",
                    affiliateUrl = "https://www.headphonezone.in/search?q=KZ+ZSN+Pro+X",
                ),
                AudioGearItem(
                    id = "gear_xm5",
                    name = "Sony WH-1000XM5",
                    brand = "Sony",
                    autoEqRating = "9.7 / 10 Studio",
                    priceDisplay = "₹26,990",
                    imageUrl = "",
                    affiliateUrl = "https://www.amazon.in/s?k=Sony+WH-1000XM5",
                ),
                AudioGearItem(
                    id = "gear_op_buds",
                    name = "OnePlus Buds Pro 2",
                    brand = "OnePlus",
                    autoEqRating = "9.1 / 10 Bass",
                    priceDisplay = "₹8,999",
                    imageUrl = "",
                    affiliateUrl = "https://www.amazon.in/s?k=OnePlus+Buds+Pro+2",
                ),
            ),
        )
    }
}
