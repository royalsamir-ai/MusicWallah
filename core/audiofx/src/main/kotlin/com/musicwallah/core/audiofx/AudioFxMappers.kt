package com.musicwallah.core.audiofx

import com.musicwallah.core.model.AudioFxSettings
import com.musicwallah.core.model.DeckFilterMode

fun AudioFxSettings.toDspSnapshot(
    dynamicBassBoostDb: Float = 0f,
    deckFilterMode: DeckFilterMode = DeckFilterMode.FULL,
): DspParamsSnapshot = DspParamsSnapshot(
    eqEnabled = eqEnabled,
    eqGainsDb = eqGainsDb.let { if (it.size == 10) it.toFloatArray() else FloatArray(10) },
    preampDb = preampDb,
    dynamicBassBoostDb = dynamicBassBoostDb,
    spatial8dEnabled = spatial8dEnabled,
    spatial8dOrbitHz = spatial8dOrbitHz,
    reverbMix = reverbMix,
    vocalMode = vocalMode,
    vocalStrength = vocalStrength,
    deckFilterMode = deckFilterMode,
)
