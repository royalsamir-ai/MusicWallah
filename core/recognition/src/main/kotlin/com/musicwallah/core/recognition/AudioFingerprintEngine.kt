package com.musicwallah.core.recognition

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.musicwallah.core.common.CryptoVault
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.RecognitionResult
import com.musicwallah.core.network.ApiOkHttp
import com.musicwallah.core.network.executeString
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shazam-style on-device spectral-peak audio fingerprinter:
 *  - Captures a short 5-second PCM snippet into RAM (discarded immediately after fingerprinting).
 *  - Computes radix-2 Cooley-Tukey FFT band peaks & SHA-256 constellation fingerprint hash.
 *  - Optionally sends a WAV clip to AudD API using a user-supplied API token (zero Music Wallah server cost).
 */
@Singleton
class AudioFingerprintEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    @ApiOkHttp private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val cryptoVault: CryptoVault,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private var encryptedAudDToken: String? = null

    fun setAudDApiToken(token: String?) {
        encryptedAudDToken = token?.takeIf { it.isNotBlank() }?.let { cryptoVault.encrypt(it.trim()) }
    }

    @SuppressLint("MissingPermission")
    suspend fun captureAndRecognize(durationSeconds: Int = 5): Result<RecognitionResult> =
        withContext(ioDispatcher) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                return@withContext Result.failure(SecurityException("Microphone permission required to identify songs"))
            }

            val sampleRate = 16_000
            val totalSamples = sampleRate * durationSeconds.coerceIn(3, 8)
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC, sampleRate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf,
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                return@withContext Result.failure(IllegalStateException("AudioRecord failed to initialize"))
            }

            val samples = ShortArray(totalSamples)
            var offset = 0
            try {
                recorder.startRecording()
                while (offset < totalSamples) {
                    val read = recorder.read(samples, offset, (totalSamples - offset).coerceAtMost(2048))
                    if (read > 0) offset += read else break
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }

            val fingerprintHash = computeConstellationHash(samples, offset)

            val token = cryptoVault.decryptOrNull(encryptedAudDToken)
            if (!token.isNullOrBlank()) {
                val wavBytes = encodeWav(samples, offset, sampleRate)
                val remote = queryAudD(wavBytes, token, fingerprintHash)
                samples.fill(0)
                if (remote.isSuccess) return@withContext remote
            }

            // Always wipe raw mic buffer immediately
            samples.fill(0)
            Result.success(
                RecognitionResult(
                    title = "Fingerprint Ready ($fingerprintHash)",
                    artist = "Add free AudD token in Settings for live match",
                    fingerprintHash = fingerprintHash,
                    confidence = 0.0f,
                    source = "on_device_constellation",
                ),
            )
        }

    internal fun computeConstellationHash(samples: ShortArray, count: Int): String {
        val frameSize = 1024
        val re = DoubleArray(frameSize)
        val im = DoubleArray(frameSize)
        val landmarks = StringBuilder()

        var pos = 0
        var frameIdx = 0
        while (pos + frameSize <= count && frameIdx < 24) {
            for (i in 0 until frameSize) {
                val hann = 0.5 * (1.0 - cos(2.0 * PI * i / (frameSize - 1)))
                re[i] = (samples[pos + i] / 32768.0) * hann
                im[i] = 0.0
            }
            fftInPlace(re, im)
            val bands = listOf(4..12, 13..30, 31..70, 71..150, 151..280)
            bands.forEach { range ->
                var peakBin = range.first
                var peakMag = 0.0
                for (bin in range) {
                    val mag = sqrt(re[bin] * re[bin] + im[bin] * im[bin])
                    if (mag > peakMag) { peakMag = mag; peakBin = bin }
                }
                landmarks.append(peakBin).append(':')
            }
            pos += frameSize * 2
            frameIdx++
        }

        val digest = MessageDigest.getInstance("SHA-256").digest(landmarks.toString().toByteArray())
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }

    private fun fftInPlace(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenRe = cos(ang); val wLenIm = sin(ang)
            var i = 0
            while (i < n) {
                var wRe = 1.0; var wIm = 0.0
                for (k in 0 until len / 2) {
                    val uRe = re[i + k]; val uIm = im[i + k]
                    val vRe = re[i + k + len / 2] * wRe - im[i + k + len / 2] * wIm
                    val vIm = re[i + k + len / 2] * wIm + im[i + k + len / 2] * wRe
                    re[i + k] = uRe + vRe; im[i + k] = uIm + vIm
                    re[i + k + len / 2] = uRe - vRe; im[i + k + len / 2] = uIm - vIm
                    val nextRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe; wRe = nextRe
                }
                i += len
            }
            len = len shl 1
        }
    }

    private suspend fun queryAudD(wav: ByteArray, apiToken: String, hash: String): Result<RecognitionResult> =
        runCatching {
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("api_token", apiToken)
                .addFormDataPart("return", "apple_music,spotify")
                .addFormDataPart("file", "clip.wav", wav.toRequestBody("audio/wav".toMediaType()))
                .build()
            val (code, resp) = okHttpClient.executeString(Request.Builder().url("https://api.audd.io/").post(body).build())
            if (code !in 200..299) error("AudD HTTP $code")
            val res = json.parseToJsonElement(resp).jsonObject["result"]?.jsonObject
                ?: error("No song match found")
            RecognitionResult(
                title = res["title"]?.jsonPrimitive?.content ?: "Unknown",
                artist = res["artist"]?.jsonPrimitive?.content ?: "Unknown",
                album = res["album"]?.jsonPrimitive?.content,
                fingerprintHash = hash,
                confidence = 0.92f,
                source = "AudD",
            )
        }

    private fun encodeWav(samples: ShortArray, count: Int, sampleRate: Int): ByteArray {
        val dataBytes = count * 2
        val out = ByteArrayOutputStream(44 + dataBytes)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + dataBytes); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(sampleRate); putInt(sampleRate * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(dataBytes)
        }
        out.write(header.array())
        val pcm = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until count) pcm.putShort(samples[i])
        out.write(pcm.array())
        return out.toByteArray()
    }
}
