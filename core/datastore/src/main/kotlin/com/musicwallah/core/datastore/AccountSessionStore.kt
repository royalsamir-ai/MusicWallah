package com.musicwallah.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.musicwallah.core.common.CryptoVault
import com.musicwallah.core.model.AccountSession
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

internal val Context.mwDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "music_wallah_secure_prefs",
)

/**
 * Multi-account YouTube cookie vault backed by Jetpack DataStore + Android Keystore AES-256-GCM.
 * Cookies are encrypted at rest and never leave the device except when calling YouTube endpoints.
 */
@Singleton
class AccountSessionStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cryptoVault: CryptoVault,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val accounts: Flow<List<AccountSession>> = context.mwDataStore.data.map { prefs ->
        val encrypted = prefs[KEY_ACCOUNTS_ENC] ?: return@map emptyList()
        val raw = cryptoVault.decryptOrNull(encrypted) ?: return@map emptyList()
        runCatching { json.decodeFromString<List<AccountSession>>(raw) }.getOrDefault(emptyList())
    }

    val activeAccountId: Flow<String?> = context.mwDataStore.data.map { prefs ->
        prefs[KEY_ACTIVE_ACCOUNT_ID]
    }

    val activeAccount: Flow<AccountSession?> = combine(accounts, activeAccountId) { list, activeId ->
        if (activeId.isNullOrBlank()) null else list.firstOrNull { it.accountId == activeId }
    }

    suspend fun getActiveAccountSnapshot(): AccountSession? = activeAccount.first()

    suspend fun saveAccount(session: AccountSession, setActive: Boolean = true) {
        val current = accounts.first().toMutableList()
        val existingIdx = current.indexOfFirst { it.accountId == session.accountId }
        if (existingIdx >= 0) {
            current[existingIdx] = session
        } else {
            current.add(session)
        }
        val encrypted = cryptoVault.encrypt(json.encodeToString(current))
        context.mwDataStore.edit { prefs ->
            prefs[KEY_ACCOUNTS_ENC] = encrypted
            if (setActive) {
                prefs[KEY_ACTIVE_ACCOUNT_ID] = session.accountId
            }
        }
    }

    suspend fun setActiveAccount(accountId: String?) {
        context.mwDataStore.edit { prefs ->
            if (accountId.isNullOrBlank()) {
                prefs.remove(KEY_ACTIVE_ACCOUNT_ID)
            } else {
                prefs[KEY_ACTIVE_ACCOUNT_ID] = accountId
            }
        }
    }

    suspend fun removeAccount(accountId: String) {
        val remaining = accounts.first().filterNot { it.accountId == accountId }
        val encrypted = cryptoVault.encrypt(json.encodeToString(remaining))
        context.mwDataStore.edit { prefs ->
            prefs[KEY_ACCOUNTS_ENC] = encrypted
            if (prefs[KEY_ACTIVE_ACCOUNT_ID] == accountId) {
                val fallback = remaining.firstOrNull()?.accountId
                if (fallback != null) {
                    prefs[KEY_ACTIVE_ACCOUNT_ID] = fallback
                } else {
                    prefs.remove(KEY_ACTIVE_ACCOUNT_ID)
                }
            }
        }
    }

    companion object {
        private val KEY_ACCOUNTS_ENC = stringPreferencesKey("accounts_aes_gcm_v1")
        private val KEY_ACTIVE_ACCOUNT_ID = stringPreferencesKey("active_account_id")
    }
}
