package com.musicwallah.core.p2p

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.musicwallah.core.common.IoDispatcher
import com.musicwallah.core.model.SoundCapsule
import com.musicwallah.core.model.Track
import com.musicwallah.core.remoteconfig.RemoteConfigManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Exports/imports shareable "Sound Capsules" (.json playlists with an optional recorded
 * short voice-note intro that plays before the first track) plus P2P zero-internet file push.
 */
@Singleton
class SoundCapsuleManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
    private val remoteConfigManager: RemoteConfigManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    suspend fun exportCapsuleJsonUri(
        name: String,
        tracks: List<Track>,
        voiceNoteFile: File? = null,
    ): Result<Uri> = withContext(ioDispatcher) {
        runCatching {
            val encodedVoice = voiceNoteFile?.takeIf { it.exists() && it.length() < 1_200_000L }?.let {
                Base64.encodeToString(it.readBytes(), Base64.NO_WRAP)
            }
            val capsule = SoundCapsule(
                name = name,
                tracks = tracks,
                voiceIntroBase64 = encodedVoice,
                brandBadge = "Music Wallah",
                communityLink = remoteConfigManager.config.value.communityLink,
            )
            val dir = File(context.filesDir, "capsules").apply { mkdirs() }
            val safe = name.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
            val file = File(dir, "mw_capsule_${safe}.json")
            file.writeText(json.encodeToString(capsule))
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    }

    suspend fun importCapsuleFromUri(uri: Uri): Result<Pair<SoundCapsule, File?>> =
        withContext(ioDispatcher) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read capsule JSON")
                val capsule = json.decodeFromString<SoundCapsule>(raw)
                val voiceFile = capsule.voiceIntroBase64?.takeIf { it.isNotBlank() }?.let { b64 ->
                    val bytes = Base64.decode(b64, Base64.NO_WRAP)
                    File(context.cacheDir, "capsule_intro_${System.currentTimeMillis()}.m4a").apply {
                        writeBytes(bytes)
                    }
                }
                capsule to voiceFile
            }
        }

    suspend fun sendFileOverLan(file: File, peerIp: String, port: Int = 41899): Result<Unit> =
        withContext(ioDispatcher) {
            runCatching {
                Socket(peerIp, port).use { sock ->
                    val header = "${file.name}\n${file.length()}\n".toByteArray(Charsets.UTF_8)
                    val out = sock.getOutputStream()
                    out.write(header)
                    file.inputStream().use { it.copyTo(out) }
                    out.flush()
                }
            }
        }

    suspend fun receiveFileOverLan(port: Int = 41899): Result<File> = withContext(ioDispatcher) {
        runCatching {
            ServerSocket(port).use { server ->
                server.accept().use { sock ->
                    val input = sock.getInputStream().bufferedReader()
                    val name = input.readLine()?.replace(Regex("[^a-zA-Z0-9._-]"), "_") ?: "received_item"
                    val outFile = File(context.filesDir, "p2p_received/$name").apply { parentFile?.mkdirs() }
                    sock.getInputStream().use { stream -> outFile.outputStream().use { stream.copyTo(it) } }
                    outFile
                }
            }
        }
    }
}
