package com.musicwallah.core.featureflags

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.VipEntitlementState
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.executeString
import com.musicwallah.core.remoteconfig.RemoteConfigManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

private val Context.vipPrefs: DataStore<Preferences> by preferencesDataStore(
    name = "music_wallah_vip_state",
)

/**
 * Phase 8 Future-Proof Remote "₹9 VIP" Feature-Flag Manager.
 * Default state: isVipGateEnabled = false (100% of features unlocked and free at launch).
 * Can be switched ON remotely via RemoteConfig JSON without shipping an app update.
 */
@Singleton
class VipFeatureFlagManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val remoteConfigManager: RemoteConfigManager,
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    val entitlement: StateFlow<VipEntitlementState> = combine(
        remoteConfigManager.config,
        context.vipPrefs.data,
    ) { remote, prefs ->
        val vip = remote.vipConfig
        val validUntil = prefs[KEY_VALID_UNTIL_MS] ?: 0L
        val txnId = prefs[KEY_TXN_ID]
        val isActive = validUntil > System.currentTimeMillis() && !txnId.isNullOrBlank()
        VipEntitlementState(
            isVipGateEnabled = vip.isVipGateEnabled,
            isProUnlocked = isActive,
            monthlyPriceInr = vip.monthlyPriceInr,
            activeTransactionId = txnId,
            validUntilEpochMs = validUntil,
            gatedFeatures = vip.gatedFeatures,
        )
    }.stateIn(appScope, SharingStarted.Eagerly, VipEntitlementState(isVipGateEnabled = false))

    fun canUseFeature(featureKey: String): Boolean = entitlement.value.isFeatureAllowed(featureKey)

    fun buildUpiPaymentIntent(): Intent? {
        val cfg = remoteConfigManager.config.value.vipConfig
        if (cfg.upiVpa.isBlank()) return null
        val uri = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", cfg.upiVpa)
            .appendQueryParameter("pn", cfg.payeeName)
            .appendQueryParameter("am", cfg.monthlyPriceInr.toString())
            .appendQueryParameter("cu", "INR")
            .appendQueryParameter("tn", "Music Wallah Pro Monthly")
            .build()
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Verifies a UPI UTR / Transaction Reference ID against the remote webhook (e.g., Google Apps Script)
     * and caches a 30-day entitlement locally.
     */
    suspend fun verifyUpiTransaction(utrReference: String, deviceUuid: String): Result<Boolean> =
        withContext(ioDispatcher) {
            val clean = utrReference.trim()
            if (clean.length < 8) {
                return@withContext Result.failure(IllegalArgumentException("Enter a valid UPI UTR / reference number"))
            }
            val cfg = remoteConfigManager.config.value.vipConfig
            if (cfg.verificationWebhookUrl.isBlank()) {
                return@withContext Result.failure(IllegalStateException("VIP verification endpoint not configured"))
            }

            runCatching {
                val payload = buildJsonObject {
                    put("deviceUuid", deviceUuid)
                    put("utr", clean)
                    put("amountInr", cfg.monthlyPriceInr)
                    put("timestampMs", System.currentTimeMillis())
                }
                val req = Request.Builder()
                    .url(cfg.verificationWebhookUrl)
                    .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                val (code, body) = okHttpClient.executeString(req)
                if (code !in 200..299) error("Verification server HTTP $code")
                val obj = json.parseToJsonElement(body).jsonObject
                val verified = obj["verified"]?.jsonPrimitive?.booleanOrNull == true
                if (verified) {
                    val expiry = System.currentTimeMillis() + THIRTY_DAYS_MS
                    context.vipPrefs.edit {
                        it[KEY_TXN_ID] = clean
                        it[KEY_VALID_UNTIL_MS] = expiry
                    }
                }
                verified
            }
        }

    companion object {
        private val KEY_TXN_ID = stringPreferencesKey("vip_txn_id")
        private val KEY_VALID_UNTIL_MS = longPreferencesKey("vip_valid_until_ms")
        private const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000L

        const val FEATURE_BULK_VAULT = "bulk_vault"
        const val FEATURE_VIDEO_1080P = "video_1080p"
        const val FEATURE_LIVE_MASHUP = "live_mashup"
    }
}
