package com.musicwallah.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.musicwallah.core.model.AudioQualityPreset
import com.musicwallah.core.model.PlaybackMode
import com.musicwallah.core.model.PlayerPreferences
import com.musicwallah.core.model.VideoQualityPreset
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlayerPreferencesStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val preferences: Flow<PlayerPreferences> = context.mwDataStore.data.map { prefs ->
        PlayerPreferences(
            playbackMode = prefs[KEY_PLAYBACK_MODE]
                ?.let { runCatching { PlaybackMode.valueOf(it) }.getOrNull() }
                ?: PlaybackMode.AUDIO_ONLY,
            audioQuality = prefs[KEY_AUDIO_QUALITY]
                ?.let { runCatching { AudioQualityPreset.valueOf(it) }.getOrNull() }
                ?: AudioQualityPreset.MAX_256,
            videoQuality = prefs[KEY_VIDEO_QUALITY]
                ?.let { runCatching { VideoQualityPreset.valueOf(it) }.getOrNull() }
                ?: VideoQualityPreset.P1080,
            sendHistoryToGoogle = prefs[KEY_SEND_HISTORY] ?: false,
            enableCanvasBackdrop = prefs[KEY_ENABLE_CANVAS] ?: true,
            activeAccountId = prefs[KEY_ACTIVE_ACCOUNT],
            countryCode = prefs[KEY_COUNTRY_CODE] ?: "IN",
            languageCode = prefs[KEY_LANGUAGE_CODE] ?: "en",
            autoPlayRelated = prefs[KEY_AUTOPLAY_RELATED] ?: true,
        )
    }

    suspend fun snapshot(): PlayerPreferences = preferences.first()

    suspend fun setPlaybackMode(mode: PlaybackMode) {
        context.mwDataStore.edit { it[KEY_PLAYBACK_MODE] = mode.name }
    }

    suspend fun setAudioQuality(preset: AudioQualityPreset) {
        context.mwDataStore.edit { it[KEY_AUDIO_QUALITY] = preset.name }
    }

    suspend fun setVideoQuality(preset: VideoQualityPreset) {
        context.mwDataStore.edit { it[KEY_VIDEO_QUALITY] = preset.name }
    }

    suspend fun setSendHistoryToGoogle(enabled: Boolean) {
        context.mwDataStore.edit { it[KEY_SEND_HISTORY] = enabled }
    }

    suspend fun setEnableCanvasBackdrop(enabled: Boolean) {
        context.mwDataStore.edit { it[KEY_ENABLE_CANVAS] = enabled }
    }

    suspend fun setRegion(countryCode: String, languageCode: String) {
        context.mwDataStore.edit {
            it[KEY_COUNTRY_CODE] = countryCode.uppercase()
            it[KEY_LANGUAGE_CODE] = languageCode.lowercase()
        }
    }

    suspend fun setAutoPlayRelated(enabled: Boolean) {
        context.mwDataStore.edit { it[KEY_AUTOPLAY_RELATED] = enabled }
    }

    companion object {
        private val KEY_PLAYBACK_MODE = stringPreferencesKey("playback_mode")
        private val KEY_AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        private val KEY_VIDEO_QUALITY = stringPreferencesKey("video_quality")
        private val KEY_SEND_HISTORY = booleanPreferencesKey("send_history_to_google")
        private val KEY_ENABLE_CANVAS = booleanPreferencesKey("enable_canvas_backdrop")
        private val KEY_ACTIVE_ACCOUNT = stringPreferencesKey("active_account_id")
        private val KEY_COUNTRY_CODE = stringPreferencesKey("country_code")
        private val KEY_LANGUAGE_CODE = stringPreferencesKey("language_code")
        private val KEY_AUTOPLAY_RELATED = booleanPreferencesKey("autoplay_related")
    }
}
