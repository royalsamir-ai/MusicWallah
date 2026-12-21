package com.musicwallah.core.audiofx

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.musicwallah.core.model.DeckFilterMode
import com.musicwallah.core.model.EQ_BAND_FREQUENCIES_HZ
import com.musicwallah.core.model.VocalMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

data class DspParamsSnapshot(
    val eqEnabled: Boolean = true,
    val eqGainsDb: FloatArray = FloatArray(10),
    val preampDb: Float = 0f,
    val dynamicBassBoostDb: Float = 0f,
    val spatial8dEnabled: Boolean = false,
    val spatial8dOrbitHz: Float = 0.12f,
    val reverbMix: Float = 0f,
    val vocalMode: VocalMode = VocalMode.OFF,
    val vocalStrength: Float = 0.92f,
    val deckFilterMode: DeckFilterMode = DeckFilterMode.FULL,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DspParamsSnapshot) return false
        return eqEnabled == other.eqEnabled &&
            eqGainsDb.contentEquals(other.eqGainsDb) &&
            preampDb == other.preampDb &&
            dynamicBassBoostDb == other.dynamicBassBoostDb &&
            spatial8dEnabled == other.spatial8dEnabled &&
            spatial8dOrbitHz == other.spatial8dOrbitHz &&
            reverbMix == other.reverbMix &&
            vocalMode == other.vocalMode &&
            vocalStrength == other.vocalStrength &&
            deckFilterMode == other.deckFilterMode
    }

    override fun hashCode(): Int {
        var r = eqEnabled.hashCode()
        r = 31 * r + eqGainsDb.contentHashCode()
        r = 31 * r + preampDb.hashCode()
        r = 31 * r + dynamicBassBoostDb.hashCode()
        r = 31 * r + spatial8dEnabled.hashCode()
        r = 31 * r + spatial8dOrbitHz.hashCode()
        r = 31 * r + reverbMix.hashCode()
        r = 31 * r + vocalMode.hashCode()
        r = 31 * r + vocalStrength.hashCode()
        r = 31 * r + deckFilterMode.hashCode()
        return r
    }
}

/**
 * Production real-time Media3 PCM AudioProcessor implementing:
 *  - Preamp + 10-band RBJ Biquad Equalizer (31 Hz – 16 kHz)
 *  - Noise-adaptive dynamic low-shelf bass boost
 *  - Phase-cancellation Vocal Remover (bass-preserving crossover) / Vocal Boost
 *  - Live Mashup Deck Frequency Isolation (Full / Beat Only / Vocals Only / Karaoke)
 *  - 8D Spatial Audio azimuthal panner with Haas interaural micro-delay
 *  - Schroeder Comb+AllPass Stereo Reverb (Slowed + Reverb preset)
 *  - Real-time onset energy BPM estimator (for AutoMix & Dual-Deck Beat Sync)
 *  - Soft cubic/tanh limiter against clipping
 */
@OptIn(UnstableApi::class)
class MusicWallahDspAudioProcessor : BaseAudioProcessor() {

    private val desiredParams = AtomicReference(DspParamsSnapshot())
    private val configVersion = AtomicInteger(1)
    private var appliedVersion = 0

    @Volatile private var estimatedBpmValue: Float = 120f
    @Volatile private var lowEnergyLevel: Float = 0f

    val estimatedBpm: Float get() = estimatedBpmValue
    val currentBassEnergy: Float get() = lowEnergyLevel

    private var sampleRate = 48_000.0
    private var channelCount = 2

    // 10-band EQ filters + dynamic bass shelf
    private val eqFilters = Array(10) { StereoBiquadFilter() }
    private val dynamicBassFilter = StereoBiquadFilter()
    private val preampLinearRef = AtomicReference(1.0)

    // Vocal remover / boost crossovers (preserves sub-bass punch below 140Hz!)
    private val bassPreserveLp = StereoBiquadFilter()
    private val midVocalHp = StereoBiquadFilter()
    private val vocalBandLp = StereoBiquadFilter()
    private val vocalBandHp = StereoBiquadFilter()

    // Deck beat-only notch/cut filters
    private val beatLowLp = StereoBiquadFilter()
    private val beatHighHp = StereoBiquadFilter()

    // 8D Spatial Audio state (azimuthal LFO + Haas delay lines)
    private var lfoPhaseRad = 0.0
    private val haasBufferL = FloatArray(HAAS_MAX_SAMPLES)
    private val haasBufferR = FloatArray(HAAS_MAX_SAMPLES)
    private var haasWriteIdx = 0

    // Schroeder stereo reverb (4 parallel damped comb + 2 series all-pass per side)
    private val combL = Array(4) { i -> CombLine(COMB_DELAYS_L[i]) }
    private val combR = Array(4) { i -> CombLine(COMB_DELAYS_R[i]) }
    private val allPassL = Array(2) { i -> AllPassLine(ALLPASS_DELAYS[i]) }
    private val allPassR = Array(2) { i -> AllPassLine(ALLPASS_DELAYS[i] + 23) }

    // Lightweight onset beat/BPM tracker (zero allocation)
    private val bpmEnergyFilter = StereoBiquadFilter()
    private var envFast = 0.0
    private var envSlow = 0.0
    private var samplesSinceBeat = 0L
    private var lastOnsetCoolDown = 0L
    private var beatIntervalAvgMs = 500.0

    fun updateParams(snapshot: DspParamsSnapshot) {
        desiredParams.set(snapshot)
        configVersion.incrementAndGet()
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.toDouble().coerceAtLeast(8000.0)
        channelCount = inputAudioFormat.channelCount.coerceIn(1, 2)
        reconfigureFilters(desiredParams.get())
        appliedVersion = configVersion.get()
        return inputAudioFormat
    }

    private fun reconfigureFilters(p: DspParamsSnapshot) {
        val sr = sampleRate
        val preampLin = if (p.preampDb == 0f) 1.0 else 10.0.pow(p.preampDb / 20.0)
        preampLinearRef.set(preampLin)

        for (i in 0 until 10) {
            val gain = if (p.eqEnabled) p.eqGainsDb.getOrElse(i) { 0f }.toDouble().coerceIn(-15.0, 15.0) else 0.0
            when (i) {
                0 -> eqFilters[i].setLowShelf(sr, EQ_BAND_FREQUENCIES_HZ[i].toDouble(), gain)
                9 -> eqFilters[i].setHighShelf(sr, EQ_BAND_FREQUENCIES_HZ[i].toDouble(), gain)
                else -> eqFilters[i].setPeakingEq(sr, EQ_BAND_FREQUENCIES_HZ[i].toDouble(), gain, q = 1.41)
            }
        }
        dynamicBassFilter.setLowShelf(sr, 110.0, p.dynamicBassBoostDb.toDouble().coerceIn(0.0, 8.0))

        // Crossovers
        bassPreserveLp.setLowPass(sr, 145.0)
        midVocalHp.setHighPass(sr, 145.0)
        vocalBandHp.setHighPass(sr, 260.0)
        vocalBandLp.setLowPass(sr, 4200.0)

        // Beat-only crossover (keeps <280Hz kick/bass and >3800Hz hats/percussion)
        beatLowLp.setLowPass(sr, 280.0)
        beatHighHp.setHighPass(sr, 3800.0)

        bpmEnergyFilter.setLowPass(sr, 160.0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val p = desiredParams.get()
        val currentVer = configVersion.get()
        if (currentVer != appliedVersion) {
            reconfigureFilters(p)
            appliedVersion = currentVer
        }

        val outBuffer = replaceOutputBuffer(remaining)
        outBuffer.order(ByteOrder.LITTLE_ENDIAN)
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val preamp = preampLinearRef.get()
        val frames = remaining / (2 * channelCount)
        val lfoStep = (2.0 * PI * p.spatial8dOrbitHz.coerceIn(0.04f, 0.5f)) / sampleRate
        val wetReverb = p.reverbMix.coerceIn(0f, 0.75f).toDouble()
        val dryReverb = 1.0 - (wetReverb * 0.35)
        val strength = p.vocalStrength.coerceIn(0f, 1.0f).toDouble()
        val maxHaasSamples = (sampleRate * 0.00065).toInt().coerceIn(4, HAAS_MAX_SAMPLES - 2)

        val isBypassed = !p.eqEnabled &&
            p.preampDb == 0f &&
            p.dynamicBassBoostDb == 0f &&
            !p.spatial8dEnabled &&
            wetReverb < 0.005 &&
            p.vocalMode == VocalMode.OFF &&
            p.deckFilterMode == DeckFilterMode.FULL

        for (frame in 0 until frames) {
            var left = inputBuffer.short.toDouble() / 32768.0
            var right = if (channelCount == 2) inputBuffer.short.toDouble() / 32768.0 else left

            // Lightweight BPM onset tracking (runs continuously even when DSP bypassed)
            updateBeatTracker((left + right) * 0.5)

            if (!isBypassed) {
                left *= preamp
                right *= preamp

                // 1. Live Mashup Deck Frequency Isolation (or Vocal Mode)
                val effectiveVocalMode = when (p.deckFilterMode) {
                    DeckFilterMode.KARAOKE -> VocalMode.KARAOKE_REMOVER
                    DeckFilterMode.VOCALS_ONLY -> VocalMode.VOCAL_BOOST
                    else -> p.vocalMode
                }

                if (p.deckFilterMode == DeckFilterMode.BEAT_ONLY) {
                    // Punchy low kick/bass + crisp hi-hats + stereo side groove (drops center vocal band)
                    val lowL = beatLowLp.processSample(left, 0)
                    val lowR = beatLowLp.processSample(right, 1)
                    val highL = beatHighHp.processSample(left, 2)
                    val highR = beatHighHp.processSample(right, 3)
                    val side = (left - right) * 0.5
                    left = lowL * 1.12 + highL * 0.95 + side * 0.65
                    right = lowR * 1.12 + highR * 0.95 - side * 0.65
                } else if (effectiveVocalMode == VocalMode.KARAOKE_REMOVER && channelCount == 2) {
                    // Bass-preserving phase-cancellation karaoke vocal remover
                    val lowL = bassPreserveLp.processSample(left, 0)
                    val lowR = bassPreserveLp.processSample(right, 1)
                    val highL = midVocalHp.processSample(left, 0)
                    val highR = midVocalHp.processSample(right, 1)
                    val side = (highL - highR) * 0.5
                    val mid = (highL + highR) * 0.5
                    val cancelledMid = mid * (1.0 - strength)
                    left = lowL + (cancelledMid + side * 1.25)
                    right = lowR + (cancelledMid - side * 1.25)
                } else if (effectiveVocalMode == VocalMode.VOCAL_BOOST) {
                    val mid = (left + right) * 0.5
                    val vocalBand = vocalBandLp.processSample(vocalBandHp.processSample(mid, 0), 0)
                    if (p.deckFilterMode == DeckFilterMode.VOCALS_ONLY) {
                        left = vocalBand * 1.35
                        right = vocalBand * 1.35
                    } else {
                        left = left * (1.0 - strength * 0.35) + vocalBand * (0.95 * strength)
                        right = right * (1.0 - strength * 0.35) + vocalBand * (0.95 * strength)
                    }
                }

                // 2. 10-Band Biquad EQ
                if (p.eqEnabled) {
                    for (b in 0 until 10) {
                        left = eqFilters[b].processSample(left, 0)
                        right = eqFilters[b].processSample(right, 1)
                    }
                }

                // 3. Noise-adaptive dynamic low-shelf bass boost
                if (p.dynamicBassBoostDb > 0.05f) {
                    left = dynamicBassFilter.processSample(left, 0)
                    right = dynamicBassFilter.processSample(right, 1)
                }

                // 4. Schroeder Stereo Reverb (Slowed + Reverb)
                if (wetReverb >= 0.005) {
                    val monoIn = (left + right) * 0.25
                    var revL = 0.0
                    var revR = 0.0
                    for (c in 0 until 4) {
                        revL += combL[c].process(monoIn)
                        revR += combR[c].process(monoIn)
                    }
                    for (ap in 0 until 2) {
                        revL = allPassL[ap].process(revL)
                        revR = allPassR[ap].process(revR)
                    }
                    left = left * dryReverb + revL * wetReverb
                    right = right * dryReverb + revR * wetReverb
                }

                // 5. 8D Spatial Audio (equal-power azimuthal pan + Haas micro-delay)
                if (p.spatial8dEnabled && channelCount == 2) {
                    haasBufferL[haasWriteIdx] = left.toFloat()
                    haasBufferR[haasWriteIdx] = right.toFloat()

                    val pan = sin(lfoPhaseRad) // -1 (left) to +1 (right)
                    val angle = (pan + 1.0) * (PI / 4.0) // 0..pi/2
                    val gainL = cos(angle) * 0.92 + 0.14
                    val gainR = sin(angle) * 0.92 + 0.14

                    val delayL = ((1.0 + pan) * 0.5 * maxHaasSamples).toInt().coerceIn(0, HAAS_MAX_SAMPLES - 1)
                    val delayR = ((1.0 - pan) * 0.5 * maxHaasSamples).toInt().coerceIn(0, HAAS_MAX_SAMPLES - 1)
                    val readL = (haasWriteIdx - delayL + HAAS_MAX_SAMPLES) % HAAS_MAX_SAMPLES
                    val readR = (haasWriteIdx - delayR + HAAS_MAX_SAMPLES) % HAAS_MAX_SAMPLES

                    val mono = (left + right) * 0.5
                    left = (haasBufferL[readL] * 0.65 + mono * 0.35) * gainL
                    right = (haasBufferR[readR] * 0.65 + mono * 0.35) * gainR

                    haasWriteIdx = (haasWriteIdx + 1) % HAAS_MAX_SAMPLES
                    lfoPhaseRad += lfoStep
                    if (lfoPhaseRad >= 2.0 * PI) lfoPhaseRad -= 2.0 * PI
                }

                // 6. Soft tanh limiter to prevent harsh digital clipping
                left = softLimit(left)
                right = softLimit(right)
            }

            outBuffer.putShort((left * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
            if (channelCount == 2) {
                outBuffer.putShort((right * 32767.0).toInt().coerceIn(-32768, 32767).toShort())
            }
        }

        outBuffer.flip()
    }

    private fun updateBeatTracker(monoSample: Double) {
        val low = bpmEnergyFilter.processSample(monoSample, 4)
        val absLow = abs(low)
        envFast = envFast * 0.985 + absLow * 0.015
        envSlow = envSlow * 0.9992 + absLow * 0.0008
        lowEnergyLevel = envFast.toFloat().coerceIn(0f, 1f)

        samplesSinceBeat++
        if (lastOnsetCoolDown > 0) {
            lastOnsetCoolDown--
            return
        }
        val minIntervalSamples = (sampleRate * 0.30).toLong() // max 200 BPM
        val maxIntervalSamples = (sampleRate * 1.10).toLong() // min ~55 BPM
        if (envFast > envSlow * 1.55 && envFast > 0.06 && samplesSinceBeat in minIntervalSamples..maxIntervalSamples) {
            val intervalMs = (samplesSinceBeat / sampleRate) * 1000.0
            beatIntervalAvgMs = beatIntervalAvgMs * 0.80 + intervalMs * 0.20
            estimatedBpmValue = (60_000.0 / beatIntervalAvgMs).toFloat().coerceIn(60f, 190f)
            samplesSinceBeat = 0L
            lastOnsetCoolDown = (sampleRate * 0.25).toLong()
        } else if (samplesSinceBeat > maxIntervalSamples * 2) {
            samplesSinceBeat = 0L
        }
    }

    private fun softLimit(x: Double): Double =
        if (abs(x) <= 0.88) x else tanh(x * 1.05) * 0.98

    override fun onFlush() {
        eqFilters.forEach { it.reset() }
        dynamicBassFilter.reset()
        bassPreserveLp.reset()
        midVocalHp.reset()
        vocalBandHp.reset()
        vocalBandLp.reset()
        beatLowLp.reset()
        beatHighHp.reset()
        bpmEnergyFilter.reset()
        haasBufferL.fill(0f)
        haasBufferR.fill(0f)
        haasWriteIdx = 0
        combL.forEach { it.reset() }
        combR.forEach { it.reset() }
        allPassL.forEach { it.reset() }
        allPassR.forEach { it.reset() }
    }

    private class CombLine(size: Int) {
        private val buf = FloatArray(size)
        private var idx = 0
        private var filterStore = 0.0
        fun process(input: Double): Double {
            val out = buf[idx].toDouble()
            filterStore = out * 0.68 + filterStore * 0.32
            buf[idx] = (input + filterStore * 0.78).toFloat()
            idx = (idx + 1) % buf.size
            return out
        }
        fun reset() { buf.fill(0f); idx = 0; filterStore = 0.0 }
    }

    private class AllPassLine(size: Int) {
        private val buf = FloatArray(size)
        private var idx = 0
        fun process(input: Double): Double {
            val bufOut = buf[idx].toDouble()
            val out = -input + bufOut
            buf[idx] = (input + bufOut * 0.5).toFloat()
            idx = (idx + 1) % buf.size
            return out
        }
        fun reset() { buf.fill(0f); idx = 0 }
    }

    companion object {
        private const val HAAS_MAX_SAMPLES = 96
        private val COMB_DELAYS_L = intArrayOf(1116, 1188, 1277, 1356)
        private val COMB_DELAYS_R = intArrayOf(1139, 1211, 1300, 1379)
        private val ALLPASS_DELAYS = intArrayOf(556, 441)
    }
}
