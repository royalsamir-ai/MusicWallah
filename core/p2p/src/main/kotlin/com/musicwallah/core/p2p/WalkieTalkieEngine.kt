package com.musicwallah.core.p2p

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.common.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline Push-to-Talk Walkie-Talkie over Local Hotspot / Wi-Fi Direct UDP multicast/unicast.
 * Lets friends talk over headphones while listening together with zero internet required.
 */
@Singleton
class WalkieTalkieEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val _isTransmitting = MutableStateFlow(false)
    val isTransmitting: StateFlow<Boolean> = _isTransmitting.asStateFlow()

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private var txJob: Job? = null
    private var rxJob: Job? = null

    fun startReceiver(port: Int = DEFAULT_PORT) {
        if (rxJob?.isActive == true) return
        _isListening.value = true
        rxJob = appScope.launch(ioDispatcher) {
            val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minBuf.coerceAtLeast(2048))
                .build()

            val socket = runCatching { DatagramSocket(port) }.getOrNull() ?: run {
                _isListening.value = false
                track.release()
                return@launch
            }
            val recvBuf = ByteArray(1280)
            try {
                track.play()
                while (isActive && !socket.isClosed) {
                    val packet = DatagramPacket(recvBuf, recvBuf.size)
                    socket.receive(packet)
                    track.write(packet.data, 0, packet.length)
                }
            } finally {
                runCatching { socket.close() }
                runCatching { track.stop() }
                runCatching { track.release() }
                _isListening.value = false
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startPushToTalk(peerIp: String, port: Int = DEFAULT_PORT) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        if (txJob?.isActive == true) return
        _isTransmitting.value = true

        txJob = appScope.launch(ioDispatcher) {
            val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf.coerceAtLeast(2048),
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                _isTransmitting.value = false
                return@launch
            }
            val socket = DatagramSocket()
            val target = InetAddress.getByName(peerIp)
            val sendBuf = ByteArray(1024)
            try {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(sendBuf, 0, sendBuf.size)
                    if (read > 0) {
                        socket.send(DatagramPacket(sendBuf, read, target, port))
                    }
                }
            } finally {
                sendBuf.fill(0)
                runCatching { socket.close() }
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
                _isTransmitting.value = false
            }
        }
    }

    fun stopPushToTalk() {
        txJob?.cancel(); txJob = null
        _isTransmitting.value = false
    }

    fun stopAll() {
        stopPushToTalk()
        rxJob?.cancel(); rxJob = null
        _isListening.value = false
    }

    companion object {
        const val DEFAULT_PORT = 41895
        private const val SAMPLE_RATE = 16_000
    }
}
