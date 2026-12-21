package com.musicwallah

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.musicwallah.core.player.PlaybackController
import com.musicwallah.core.recognition.GhostDjController
import com.musicwallah.core.ui.MiniPlayer
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.widgets.TurntableWidgetProvider
import com.musicwallah.feature.home.HomeScreen
import com.musicwallah.feature.lyrics.LyricsAndAiScreen
import com.musicwallah.feature.player.NowPlayingScreen
import com.musicwallah.feature.search.SearchScreen
import com.musicwallah.feature.settings.SettingsScreen
import com.musicwallah.feature.social.SocialScreen
import com.musicwallah.feature.studio.StudioScreen
import com.musicwallah.feature.vault.VaultScreen
import com.musicwallah.feature.wrapped.WrappedScreen

private enum class RootTab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "Home", Icons.Rounded.Home),
    SEARCH("search", "Search", Icons.Rounded.Search),
    STUDIO("studio", "Studio", Icons.Rounded.Equalizer),
    VAULT("vault", "Vault", Icons.Rounded.Download),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings),
}

private const val ROUTE_LYRICS = "lyrics"
private const val ROUTE_SOCIAL = "social"
private const val ROUTE_WRAPPED = "wrapped"

@Composable
fun MusicWallahRoot(
    playbackController: PlaybackController,
    ghostDjController: GhostDjController,
    startInRecognizeMode: Boolean = false,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: RootTab.HOME.route
    val playbackState by playbackController.state.collectAsStateWithLifecycle()
    var showNowPlaying by remember { mutableStateOf(false) }

    // Keep Home Turntable widget & Ghost DJ TTS automatically synced on every track change
    LaunchedEffect(playbackState.currentTrack?.id, playbackState.isPlaying) {
        val track = playbackState.currentTrack ?: return@LaunchedEffect
        TurntableWidgetProvider.updateNowPlaying(
            context = context,
            title = track.title,
            artist = track.artistDisplay,
            isPlaying = playbackState.isPlaying,
        )
    }
    LaunchedEffect(playbackState.currentTrack?.id) {
        val track = playbackState.currentTrack ?: return@LaunchedEffect
        ghostDjController.onTrackTransition(track)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MwColors.Obsidian),
    ) {
        Scaffold(
            containerColor = MwColors.Obsidian,
            bottomBar = {
                Column(modifier = Modifier.background(MwColors.BrandCard)) {
                    if (playbackState.hasActiveTrack) {
                        MiniPlayer(
                            state = playbackState,
                            onOpenNowPlaying = { showNowPlaying = true },
                            onTogglePlayPause = playbackController::togglePlayPause,
                            onSkipNext = playbackController::skipNext,
                        )
                    }
                    NavigationBar(containerColor = MwColors.BrandCard) {
                        RootTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(RootTab.HOME.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MwColors.BrandInk,
                                    selectedTextColor = MwColors.BrandPinkDeep,
                                    unselectedIconColor = MwColors.BrandInkSecondary,
                                    unselectedTextColor = MwColors.BrandInkSecondary,
                                    indicatorColor = MwColors.BrandBlush,
                                ),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = if (startInRecognizeMode) ROUTE_LYRICS else RootTab.HOME.route,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                composable(RootTab.HOME.route) {
                    HomeScreen(
                        onOpenNowPlaying = { showNowPlaying = true },
                        onOpenSearch = { navController.navigate(RootTab.SEARCH.route) },
                    )
                }
                composable(RootTab.SEARCH.route) {
                    SearchScreen(onOpenNowPlaying = { showNowPlaying = true })
                }
                composable(RootTab.STUDIO.route) { StudioScreen() }
                composable(RootTab.VAULT.route) { VaultScreen() }
                composable(RootTab.SETTINGS.route) {
                    SettingsScreen(
                        onOpenWrapped = { navController.navigate(ROUTE_WRAPPED) },
                        onOpenSocial = { navController.navigate(ROUTE_SOCIAL) },
                    )
                }
                composable(ROUTE_LYRICS) { LyricsAndAiScreen() }
                composable(ROUTE_SOCIAL) { SocialScreen() }
                composable(ROUTE_WRAPPED) { WrappedScreen() }
            }
        }

        AnimatedVisibility(
            visible = showNowPlaying,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
        ) {
            NowPlayingScreen(
                onCollapse = { showNowPlaying = false },
                onOpenStudio = {
                    showNowPlaying = false
                    navController.navigate(RootTab.STUDIO.route) {
                        popUpTo(RootTab.HOME.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                onOpenLyrics = {
                    showNowPlaying = false
                    navController.navigate(ROUTE_LYRICS) { launchSingleTop = true }
                },
            )
        }
    }
}
