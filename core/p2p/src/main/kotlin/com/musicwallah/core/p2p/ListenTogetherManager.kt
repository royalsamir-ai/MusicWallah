package com.musicwallah.core.p2p

import com.musicwallah.core.common.ApplicationScope
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.ListenRoomState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

@Serializable
data class RoomSyncPacket(
    val type: String, // "state", "emoji", "chat", "join"
    val roomCode: String = "",
    val videoId: String? = null,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val emoji: String? = null,
    val sentAtEpochMs: Long = System.currentTimeMillis(),
)

/**
 * Serverless Local Hotspot / Wi-Fi Direct / LAN "Listen Together" room engine.
 * Host spins up an embedded TCP line-delimited JSON broadcast server (zero cloud cost).
 * Guests join with a 6-digit code or `musicwallah://room?host=IP&port=PORT&code=CODE` QR URI.
 */
@Singleton
class ListenTogetherManager @Inject constructor(
    private val json: Json,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @ApplicationScope private val appScope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ListenRoomState())
    val state: StateFlow<ListenRoomState> = _state.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    private var serverJob: Job? = null
    private var clientJob: Job? = null
    private val connectedClients = CopyOnWriteArrayList<PrintWriter>()

    var onRemotePlaybackCommand: ((videoId: String?, positionMs: Long, isPlaying: Boolean) -> Unit)? = null

    fun hostRoom(port: Int = 41890): String {
        leaveRoom()
        val code = Random.nextInt(100_000, 999_999).toString()
        val localIp = findLocalIpv4Address() ?: "192.168.43.1"
        _state.value = ListenRoomState(
            isHost = true,
            isConnected = true,
            roomCode = code,
            hostAddress = localIp,
            port = port,
            peerCount = 0,
        )

        serverJob = appScope.launch(ioDispatcher) {
            runCatching {
                val ss = ServerSocket(port)
                serverSocket = ss
                while (isActive && !ss.isClosed) {
                    val sock = ss.accept()
                    val writer = PrintWriter(sock.getOutputStream(), true)
                    connectedClients.add(writer)
                    _state.update { it.copy(peerCount = connectedClients.size) }
                    launch { handlePeerSocket(sock, writer, expectedCode = code) }
                }
            }
        }
        return "musicwallah://room?host=$localIp&port=$port&code=$code"
    }

    fun joinRoom(hostIp: String, port: Int, code: String) {
        leaveRoom()
        _state.value = ListenRoomState(
            isHost = false,
            isConnected = false,
            roomCode = code.trim(),
            hostAddress = hostIp.trim(),
            port = port,
        )

        clientJob = appScope.launch(ioDispatcher) {
            runCatching {
                val socket = Socket(hostIp.trim(), port)
                clientSocket = socket
                val writer = PrintWriter(socket.getOutputStream(), true)
                writer.println(json.encodeToString(RoomSyncPacket(type = "join", roomCode = code.trim())))
                _state.update { it.copy(isConnected = true) }

                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                while (isActive) {
                    val line = reader.readLine() ?: break
                    val packet = runCatching { json.decodeFromString<RoomSyncPacket>(line) }.getOrNull() ?: continue
                    processIncomingPacket(packet)
                }
            }
            _state.update { it.copy(isConnected = false) }
        }
    }

    fun broadcastPlaybackState(videoId: String?, positionMs: Long, isPlaying: Boolean) {
        val packet = RoomSyncPacket(
            type = "state",
            roomCode = _state.value.roomCode,
            videoId = videoId,
            positionMs = positionMs,
            isPlaying = isPlaying,
        )
        _state.update { it.copy(syncedVideoId = videoId, syncedPositionMs = positionMs, syncedIsPlaying = isPlaying) }
        sendPacket(packet)
    }

    fun sendEmojiReaction(emoji: String) {
        _state.update { it.copy(lastEmoji = emoji) }
        sendPacket(RoomSyncPacket(type = "emoji", roomCode = _state.value.roomCode, emoji = emoji))
    }

    private fun sendPacket(packet: RoomSyncPacket) {
        val encoded = json.encodeToString(packet)
        appScope.launch(ioDispatcher) {
            if (_state.value.isHost) {
                connectedClients.forEach { writer ->
                    runCatching { writer.println(encoded) }
                }
            } else {
                runCatching {
                    clientSocket?.getOutputStream()?.let { out ->
                        PrintWriter(out, true).println(encoded)
                    }
                }
            }
        }
    }

    private suspend fun handlePeerSocket(socket: Socket, writer: PrintWriter, expectedCode: String) =
        withContext(ioDispatcher) {
            try {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                var authorized = false
                while (true) {
                    val line = reader.readLine() ?: break
                    val packet = runCatching { json.decodeFromString<RoomSyncPacket>(line) }.getOrNull() ?: continue
                    if (!authorized) {
                        if (packet.roomCode != expectedCode) break
                        authorized = true
                        val cur = _state.value
                        writer.println(
                            json.encodeToString(
                                RoomSyncPacket(
                                    type = "state",
                                    roomCode = expectedCode,
                                    videoId = cur.syncedVideoId,
                                    positionMs = cur.syncedPositionMs,
                                    isPlaying = cur.syncedIsPlaying,
                                ),
                            ),
                        )
                        continue
                    }
                    processIncomingPacket(packet)
                    val encoded = json.encodeToString(packet)
                    connectedClients.filter { it !== writer }.forEach { runCatching { it.println(encoded) } }
                }
            } finally {
                connectedClients.remove(writer)
                runCatching { socket.close() }
                _state.update { it.copy(peerCount = connectedClients.size) }
            }
        }

    private fun processIncomingPacket(packet: RoomSyncPacket) {
        when (packet.type) {
            "state" -> {
                _state.update {
                    it.copy(
                        syncedVideoId = packet.videoId,
                        syncedPositionMs = packet.positionMs,
                        syncedIsPlaying = packet.isPlaying,
                    )
                }
                onRemotePlaybackCommand?.invoke(packet.videoId, packet.positionMs, packet.isPlaying)
            }
            "emoji" -> _state.update { it.copy(lastEmoji = packet.emoji) }
        }
    }

    fun leaveRoom() {
        serverJob?.cancel(); serverJob = null
        clientJob?.cancel(); clientJob = null
        connectedClients.clear()
        runCatching { serverSocket?.close() }; serverSocket = null
        runCatching { clientSocket?.close() }; clientSocket = null
        _state.value = ListenRoomState()
    }

    fun findLocalIpv4Address(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { addr -> !addr.isLoopbackAddress && addr is Inet4Address }
            ?.hostAddress
    }.getOrNull()
}
