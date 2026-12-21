package com.musicwallah.core.audiofx

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.musicwallah.core.model.AudioFxSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.audioFxDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "music_wallah_audiofx_prefs",
)

@Singleton
class AudioFxPreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    val settings: Flow<AudioFxSettings> = context.audioFxDataStore.data.map { prefs ->
        val raw = prefs[KEY_FX_JSON] ?: return@map AudioFxSettings()
        runCatching { json.decodeFromString<AudioFxSettings>(raw) }.getOrDefault(AudioFxSettings())
    }

    suspend fun snapshot(): AudioFxSettings = settings.first()

    suspend fun update(transform: (AudioFxSettings) -> AudioFxSettings) {
        context.audioFxDataStore.edit { prefs ->
            val current = prefs[KEY_FX_JSON]
                ?.let { runCatching { json.decodeFromString<AudioFxSettings>(it) }.getOrNull() }
                ?: AudioFxSettings()
            prefs[KEY_FX_JSON] = json.encodeToString(transform(current))
        }
    }

    companion object {
        private val KEY_FX_JSON = stringPreferencesKey("audio_fx_settings_v1")
    }
}
