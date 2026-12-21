package com.musicwallah.core.audiofx

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * RBJ Audio EQ Cookbook stereo biquad filter with zero GC allocation during sample processing.
 */
class StereoBiquadFilter {
    private var b0 = 1.0
    private var b1 = 0.0
    private var b2 = 0.0
    private var a1 = 0.0
    private var a2 = 0.0

    // Independent stereo delay lines (max 8 channels supported)
    private val x1 = DoubleArray(MAX_CHANNELS)
    private val x2 = DoubleArray(MAX_CHANNELS)
    private val y1 = DoubleArray(MAX_CHANNELS)
    private val y2 = DoubleArray(MAX_CHANNELS)

    fun setPeakingEq(sampleRate: Double, freqHz: Double, gainDb: Double, q: Double = 1.41) {
        if (kotlin.math.abs(gainDb) < 0.05) {
            setBypass()
            return
        }
        val clampedFreq = freqHz.coerceIn(18.0, sampleRate * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * clampedFreq / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / (2.0 * q)

        val a0 = 1.0 + alpha / a
        b0 = (1.0 + alpha * a) / a0
        b1 = (-2.0 * cs) / a0
        b2 = (1.0 - alpha * a) / a0
        a1 = (-2.0 * cs) / a0
        a2 = (1.0 - alpha / a) / a0
    }

    fun setLowShelf(sampleRate: Double, freqHz: Double, gainDb: Double, slope: Double = 0.9) {
        if (kotlin.math.abs(gainDb) < 0.05) {
            setBypass()
            return
        }
        val clampedFreq = freqHz.coerceIn(20.0, sampleRate * 0.4)
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * clampedFreq / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val sqrtA2Alpha = 2.0 * sqrt(a) * alpha

        val a0 = (a + 1.0) + (a - 1.0) * cs + sqrtA2Alpha
        b0 = (a * ((a + 1.0) - (a - 1.0) * cs + sqrtA2Alpha)) / a0
        b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cs)) / a0
        b2 = (a * ((a + 1.0) - (a - 1.0) * cs - sqrtA2Alpha)) / a0
        a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cs)) / a0
        a2 = ((a + 1.0) + (a - 1.0) * cs - sqrtA2Alpha) / a0
    }

    fun setHighShelf(sampleRate: Double, freqHz: Double, gainDb: Double, slope: Double = 0.9) {
        if (kotlin.math.abs(gainDb) < 0.05) {
            setBypass()
            return
        }
        val clampedFreq = freqHz.coerceIn(400.0, sampleRate * 0.45)
        val a = 10.0.pow(gainDb / 40.0)
        val omega = 2.0 * PI * clampedFreq / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / 2.0 * sqrt((a + 1.0 / a) * (1.0 / slope - 1.0) + 2.0)
        val sqrtA2Alpha = 2.0 * sqrt(a) * alpha

        val a0 = (a + 1.0) - (a - 1.0) * cs + sqrtA2Alpha
        b0 = (a * ((a + 1.0) + (a - 1.0) * cs + sqrtA2Alpha)) / a0
        b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cs)) / a0
        b2 = (a * ((a + 1.0) + (a - 1.0) * cs - sqrtA2Alpha)) / a0
        a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cs)) / a0
        a2 = ((a + 1.0) - (a - 1.0) * cs - sqrtA2Alpha) / a0
    }

    fun setLowPass(sampleRate: Double, freqHz: Double, q: Double = 0.707) {
        val clampedFreq = freqHz.coerceIn(30.0, sampleRate * 0.45)
        val omega = 2.0 * PI * clampedFreq / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / (2.0 * q)

        val a0 = 1.0 + alpha
        b0 = ((1.0 - cs) / 2.0) / a0
        b1 = (1.0 - cs) / a0
        b2 = ((1.0 - cs) / 2.0) / a0
        a1 = (-2.0 * cs) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun setHighPass(sampleRate: Double, freqHz: Double, q: Double = 0.707) {
        val clampedFreq = freqHz.coerceIn(20.0, sampleRate * 0.45)
        val omega = 2.0 * PI * clampedFreq / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / (2.0 * q)

        val a0 = 1.0 + alpha
        b0 = ((1.0 + cs) / 2.0) / a0
        b1 = (-(1.0 + cs)) / a0
        b2 = ((1.0 + cs) / 2.0) / a0
        a1 = (-2.0 * cs) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun setBandPass(sampleRate: Double, centerHz: Double, q: Double = 0.85) {
        val clampedFreq = centerHz.coerceIn(80.0, sampleRate * 0.42)
        val omega = 2.0 * PI * clampedFreq / sampleRate
        val sn = sin(omega)
        val cs = cos(omega)
        val alpha = sn / (2.0 * q)

        val a0 = 1.0 + alpha
        b0 = alpha / a0
        b1 = 0.0
        b2 = -alpha / a0
        a1 = (-2.0 * cs) / a0
        a2 = (1.0 - alpha) / a0
    }

    fun setBypass() {
        b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
    }

    fun processSample(input: Double, channel: Int): Double {
        val ch = channel.coerceIn(0, MAX_CHANNELS - 1)
        val out = b0 * input + b1 * x1[ch] + b2 * x2[ch] - a1 * y1[ch] - a2 * y2[ch]
        val safeOut = if (kotlin.math.abs(out) < 1e-18) 0.0 else out
        x2[ch] = x1[ch]
        x1[ch] = input
        y2[ch] = y1[ch]
        y1[ch] = safeOut
        return safeOut
    }

    fun reset() {
        x1.fill(0.0); x2.fill(0.0); y1.fill(0.0); y2.fill(0.0)
    }

    companion object {
        private const val MAX_CHANNELS = 8
    }
}
