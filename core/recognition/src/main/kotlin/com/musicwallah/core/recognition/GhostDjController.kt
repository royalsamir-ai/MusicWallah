package com.musicwallah.core.recognition

import android.content.Context
import android.speech.tts.TextToSpeech
import com.musicwallah.core.model.Track
import com.musicwallah.core.remoteconfig.RemoteConfigManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional AI "Ghost DJ" spoken Android TTS radio host interludes every 3–4 tracks.
 * Dynamically pulls remotely updatable sponsored shoutout lines from Phase 7 RemoteConfigManager.
 */
@Singleton
class GhostDjController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val remoteConfigManager: RemoteConfigManager,
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var tracksSinceInterlude = 0
    @Volatile var enabled: Boolean = false
    @Volatile var intervalTracks: Int = 3

    private fun ensureInitialized() {
        if (tts == null) {
            tts = TextToSpeech(context, this)
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.getDefault()
            tts?.setSpeechRate(0.95f)
            tts?.setPitch(0.92f)
            ready = true
        }
    }

    fun onTrackTransition(nextTrack: Track) {
        if (!enabled) return
        ensureInitialized()
        tracksSinceInterlude++
        if (tracksSinceInterlude < intervalTracks.coerceAtLeast(2)) return
        tracksSinceInterlude = 0
        if (!ready) return

        val remoteLines = remoteConfigManager.config.value.ghostDjInterludeLines
        val shoutout = if (remoteLines.isNotEmpty()) remoteLines.random() else ""
        val script = "Up next on Music Wallah: ${nextTrack.title}, by ${nextTrack.artistDisplay}. $shoutout"
        tts?.speak(script, TextToSpeech.QUEUE_FLUSH, null, "mw_ghost_dj_${System.currentTimeMillis()}")
    }

    fun speakPreview(customLine: String) {
        ensureInitialized()
        if (ready) {
            tts?.speak(customLine, TextToSpeech.QUEUE_FLUSH, null, "mw_ghost_dj_preview")
        }
    }

    fun shutdown() {
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
    }
}
