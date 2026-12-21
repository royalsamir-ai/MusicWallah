package com.musicwallah.core.auto

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Android Auto browse tree definitions & hands-free voice command parser.
 */
@Singleton
class AutoAndVoiceController @Inject constructor() {

    fun buildRootBrowseItems(): List<MediaItem> = listOf(
        folderItem(ROOT_FOR_YOU, "For You"),
        folderItem(ROOT_LIKED, "Liked Songs"),
        folderItem(ROOT_VAULT, "Offline Vault"),
        folderItem(ROOT_DAILY_MIX, "Daily Mix"),
    )

    fun parseVoiceCommand(transcript: String): VoiceCommand {
        val cmd = transcript.trim().lowercase()
        return when {
            cmd.contains("next") || cmd.contains("skip") -> VoiceCommand.Next
            cmd.contains("previous") || cmd.contains("back") -> VoiceCommand.Previous
            cmd.contains("pause") || cmd.contains("stop") -> VoiceCommand.Pause
            cmd.contains("play") && cmd.length <= 10 -> VoiceCommand.Resume
            cmd.contains("like") || cmd.contains("favorite") -> VoiceCommand.LikeCurrent
            cmd.contains("slowed") -> VoiceCommand.ApplySlowedReverb
            cmd.startsWith("play ") -> VoiceCommand.SearchAndPlay(cmd.removePrefix("play ").trim())
            cmd.startsWith("search ") -> VoiceCommand.SearchAndPlay(cmd.removePrefix("search ").trim())
            else -> VoiceCommand.SearchAndPlay(cmd)
        }
    }

    private fun folderItem(id: String, title: String): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build(),
        )
        .build()

    companion object {
        const val ROOT_ID = "mw_root"
        const val ROOT_FOR_YOU = "mw_for_you"
        const val ROOT_LIKED = "mw_liked"
        const val ROOT_VAULT = "mw_vault"
        const val ROOT_DAILY_MIX = "mw_daily_mix"
    }
}

sealed interface VoiceCommand {
    data object Next : VoiceCommand
    data object Previous : VoiceCommand
    data object Pause : VoiceCommand
    data object Resume : VoiceCommand
    data object LikeCurrent : VoiceCommand
    data object ApplySlowedReverb : VoiceCommand
    data class SearchAndPlay(val query: String) : VoiceCommand
}
