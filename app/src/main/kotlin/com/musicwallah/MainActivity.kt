package com.musicwallah

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.musicwallah.core.common.ParsedMediaLink
import com.musicwallah.core.common.YouTubeUrlParser
import com.musicwallah.core.domain.GetTrackForPlayUseCase
import com.musicwallah.core.downloads.BulkDownloadManager
import com.musicwallah.core.player.PlaybackController
import com.musicwallah.core.recognition.GhostDjController
import com.musicwallah.core.remoteconfig.SheetsAnalyticsClient
import com.musicwallah.core.ui.MusicWallahTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var playbackController: PlaybackController
    @Inject lateinit var getTrackForPlayUseCase: GetTrackForPlayUseCase
    @Inject lateinit var analyticsClient: SheetsAnalyticsClient
    @Inject lateinit var ghostDjController: GhostDjController
    @Inject lateinit var bulkDownloadManager: BulkDownloadManager

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Playback works regardless; permission enables notification controls on API 33+ */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        analyticsClient.sendDailyActivePingIfDue(appVersion = BuildConfig.VERSION_NAME)

        val openRecognize = intent?.dataString == "musicwallah://recognize"
        setContent {
            MusicWallahTheme {
                MusicWallahRoot(
                    playbackController = playbackController,
                    ghostDjController = ghostDjController,
                    bulkDownloadManager = bulkDownloadManager,
                    startInRecognizeMode = openRecognize,
                )
            }
        }

        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val rawText = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> null
        } ?: return

        val parsed = YouTubeUrlParser.parse(rawText) ?: return
        lifecycleScope.launch {
            when (parsed) {
                is ParsedMediaLink.Video -> {
                    getTrackForPlayUseCase.resolveSingleTrack(parsed.videoId).onSuccess { track ->
                        playbackController.playTrack(track, listOf(track), startRadio = true)
                    }
                }
                is ParsedMediaLink.Playlist -> {
                    getTrackForPlayUseCase.resolvePlaylist(parsed.playlistId).onSuccess { page ->
                        page.tracks.firstOrNull()?.let { first ->
                            playbackController.playTrack(first, page.tracks, startRadio = false)
                        }
                    }
                }
                is ParsedMediaLink.Channel -> Unit
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
