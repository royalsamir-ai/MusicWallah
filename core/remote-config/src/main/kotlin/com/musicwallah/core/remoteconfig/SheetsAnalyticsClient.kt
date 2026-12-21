package com.musicwallah.core.remoteconfig

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.executeString
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.analyticsPrefs: DataStore<Preferences> by preferencesDataStore(
    name = "music_wallah_anon_ping",
)

/**
 * ₹0-cost anonymous Google Sheets Admin Analytics via Google Apps Script Webhook.
 * Generates a random anonymous UUID on first open — zero PII, zero Google/Firebase SDKs.
 * Sends at most one lightweight DAU ping per day when a webhook URL is configured remotely.
 */
@Singleton
class SheetsAnalyticsClient @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val remoteConfigManager: RemoteConfigManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun getOrCreateAnonymousUuid(): String {
        val prefs = context.analyticsPrefs.data.first()
        prefs[KEY_UUID]?.let { return it }
        val generated = UUID.randomUUID().toString()
        context.analyticsPrefs.edit { it[KEY_UUID] = generated }
        return generated
    }

    fun sendDailyActivePingIfDue(
        appVersion: String,
        topGenre: String = "",
        topTrack: String = "",
    ) {
        appScope.launch(ioDispatcher) {
            val webhook = remoteConfigManager.config.value.sheetsAnalyticsWebhookUrl
            if (webhook.isBlank() || !webhook.startsWith("https://")) return@launch

            val now = System.currentTimeMillis()
            val lastPing = context.analyticsPrefs.data.first()[KEY_LAST_PING_MS] ?: 0L
            if (now - lastPing < DAY_MS) return@launch

            val uuid = getOrCreateAnonymousUuid()
            val payload = buildJsonObject {
                put("uuid", uuid)
                put("event", "daily_active")
                put("appVersion", appVersion)
                put("androidApi", Build.VERSION.SDK_INT)
                put("topGenre", topGenre)
                put("topTrack", topTrack)
                put("timestampMs", now)
            }

            runCatching {
                val req = Request.Builder()
                    .url(webhook)
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
                val (code, _) = okHttpClient.executeString(req)
                if (code in 200..299) {
                    context.analyticsPrefs.edit { it[KEY_LAST_PING_MS] = now }
                }
            }
        }
    }

    companion object {
        private val KEY_UUID = stringPreferencesKey("anon_device_uuid")
        private val KEY_LAST_PING_MS = longPreferencesKey("last_dau_ping_ms")
        private const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
