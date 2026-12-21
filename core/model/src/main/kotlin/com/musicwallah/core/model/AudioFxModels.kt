package com.musicwallah.core.model

import kotlinx.serialization.Serializable

val EQ_BAND_FREQUENCIES_HZ: List<Int> = listOf(
    31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000,
)

val EQ_BAND_LABELS: List<String> = listOf(
    "31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K",
)

@Serializable
enum class RemixPreset(
    val label: String,
    val speed: Float,
    val pitch: Float,
    val reverbMix: Float,
    val vocalMode: VocalMode = VocalMode.OFF,
) {
    OFF("Studio Flat", 1.0f, 1.0f, 0.0f),
    SLOWED_REVERB("Slowed + Reverb", 0.85f, 0.88f, 0.42f),
    NIGHTCORE("Nightcore", 1.25f, 1.22f, 0.0f),
    TUNING_432HZ("432Hz Tuning", 1.0f, 432f / 440f, 0.0f),
    VOCAL_REMOVER("Karaoke (No Vocals)", 1.0f, 1.0f, 0.05f, VocalMode.KARAOKE_REMOVER),
    VOCAL_BOOST("Vocal Boost", 1.0f, 1.0f, 0.0f, VocalMode.VOCAL_BOOST),
    CUSTOM("Custom DSP", 1.0f, 1.0f, 0.0f),
}

@Serializable
enum class VocalMode(val label: String) {
    OFF("Normal"),
    KARAOKE_REMOVER("Karaoke"),
    VOCAL_BOOST("Vocal Boost"),
}

@Serializable
enum class DeckFilterMode(val label: String) {
    FULL("Full Mix"),
    BEAT_ONLY("Beat Only"),
    VOCALS_ONLY("Vocals Only"),
    KARAOKE("Instrumental"),
}

@Serializable
data class AutoEqProfile(
    val id: String,
    val name: String,
    val source: String,
    val relativePath: String? = null,
    val preampDb: Float = 0f,
    val tenBandGainsDb: List<Float> = List(10) { 0f },
    val isBuiltIn: Boolean = false,
)

@Serializable
data class SponsorSegment(
    val segmentId: String,
    val startMs: Long,
    val endMs: Long,
    val category: String,
    val actionType: String = "skip",
) {
    fun displayCategory(): String = when (category) {
        "music_offtopic" -> "Non-music section"
        "intro" -> "Intro"
        "outro" -> "Outro"
        "sponsor" -> "Sponsor"
        "interaction" -> "Interaction reminder"
        "selfpromo" -> "Self-promo"
        "preview" -> "Preview"
        else -> category.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

@Serializable
data class AudioFxSettings(
    val eqEnabled: Boolean = true,
    val eqGainsDb: List<Float> = List(10) { 0f },
    val preampDb: Float = 0f,
    val activeAutoEqName: String? = null,
    val spatial8dEnabled: Boolean = false,
    val spatial8dOrbitHz: Float = 0.12f,
    val loudnessGainMb: Int = 0,
    val bassBoostStrength: Int = 0,
    val remixPreset: RemixPreset = RemixPreset.OFF,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val reverbMix: Float = 0f,
    val vocalMode: VocalMode = VocalMode.OFF,
    val vocalStrength: Float = 0.92f,
    val crossfadeDurationSec: Int = 6,
    val autoMixEnabled: Boolean = true,
    val sleepTimerFadeOutSec: Int = 15,
    val sponsorBlockEnabled: Boolean = true,
    val sponsorCategories: Set<String> = setOf("music_offtopic", "intro", "outro", "sponsor", "interaction", "selfpromo"),
    val noiseAdaptiveEnabled: Boolean = false,
    val noiseAdaptiveSensitivity: Float = 0.7f,
)

data class AudioFxRuntimeState(
    val settings: AudioFxSettings = AudioFxSettings(),
    val sleepTimerRemainingMs: Long = 0L,
    val sleepTimerActive: Boolean = false,
    val isFadingOutForSleep: Boolean = false,
    val ambientDbSpl: Float = 38f,
    val ambientNoiseOffsetDb: Float = 0f,
    val ambientBassBoostDb: Float = 0f,
    val micPermissionRequired: Boolean = false,
    val lastSkippedLabel: String? = null,
    val activeSponsorSegments: List<SponsorSegment> = emptyList(),
    val estimatedBpm: Float = 0f,
    val isCrossfading: Boolean = false,
)

data class MashupDeckState(
    val label: String,
    val track: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val estimatedBpm: Float = 120f,
    val playbackSpeed: Float = 1.0f,
    val pitchFactor: Float = 1.0f,
    val filterMode: DeckFilterMode = DeckFilterMode.FULL,
    val errorMessage: String? = null,
)

data class LiveMashupState(
    val deckA: MashupDeckState = MashupDeckState(label = "Deck A", filterMode = DeckFilterMode.VOCALS_ONLY),
    val deckB: MashupDeckState = MashupDeckState(label = "Deck B", filterMode = DeckFilterMode.BEAT_ONLY),
    val crossfader: Float = 0.0f, // -1f = full A, 0f = center blend, +1f = full B
    val syncEnabled: Boolean = false,
    val masterDeckIsA: Boolean = true,
)
