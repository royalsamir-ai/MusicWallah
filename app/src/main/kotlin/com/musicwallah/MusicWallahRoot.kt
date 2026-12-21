package com.musicwallah

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.musicwallah.core.player.PlaybackController
import com.musicwallah.core.recognition.GhostDjController
import com.musicwallah.core.ui.GlassNavItem
import com.musicwallah.core.ui.LiquidGlassFloatingNavBar
import com.musicwallah.core.ui.LocalGlassBottomPadding
import com.musicwallah.core.ui.MiniPlayer
import com.musicwallah.core.ui.MwAtmosphereCanvas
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

    val glassNavItems = remember {
        RootTab.entries.map { GlassNavItem(id = it.route, label = it.label, icon = it.icon) }
    }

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

    val bottomClearance = if (playbackState.hasActiveTrack) 196.dp else 118.dp

    CompositionLocalProvider(LocalGlassBottomPadding provides bottomClearance) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Living ambient pastel glow canvas refracting through every Liquid Glass surface
            MwAtmosphereCanvas()

            // Full edge-to-edge scrolling screens pass gracefully beneath the floating glass dock
            NavHost(
                navController = navController,
                startDestination = if (startInRecognizeMode) ROUTE_LYRICS else RootTab.HOME.route,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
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

            // Soft feathered mist scrim so content dissolves optically beneath the Liquid Glass dock
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(172.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MwColors.BrandCream.copy(alpha = 0.36f),
                                MwColors.BrandCream.copy(alpha = 0.72f),
                            ),
                        ),
                    ),
            )

            // Floating Apple Music iOS 26 Liquid Glass Chrome (MiniPlayer + Tab Bar)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedVisibility(
                    visible = playbackState.hasActiveTrack,
                    enter = fadeIn(tween(240)) + slideInVertically(
                        initialOffsetY = { it / 2 },
                        animationSpec = tween(320, easing = FastOutSlowInEasing),
                    ),
                    exit = fadeOut(tween(180)) + slideOutVertically(
                        targetOffsetY = { it / 2 },
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                    ),
                ) {
                    MiniPlayer(
                        state = playbackState,
                        onOpenNowPlaying = { showNowPlaying = true },
                        onTogglePlayPause = playbackController::togglePlayPause,
                        onSkipNext = playbackController::skipNext,
                    )
                }

                LiquidGlassFloatingNavBar(
                    items = glassNavItems,
                    selectedId = currentRoute,
                    onSelect = { route ->
                        navController.navigate(route) {
                            popUpTo(RootTab.HOME.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }

            // Full-screen Apple Music Liquid Glass Now Playing Sheet
            AnimatedVisibility(
                visible = showNowPlaying,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(380, easing = FastOutSlowInEasing),
                ) + fadeIn(tween(240)),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(300, easing = FastOutSlowInEasing),
                ) + fadeOut(tween(200)),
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
}
