package com.musicwallah

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.musicwallah.core.downloads.BulkDownloadManager
import com.musicwallah.core.model.DownloadStatus
import com.musicwallah.core.player.PlaybackController
import com.musicwallah.core.recognition.GhostDjController
import com.musicwallah.core.ui.DownloadFlyOverlay
import com.musicwallah.core.ui.DownloadMotionCoordinator
import com.musicwallah.core.ui.DynamicIslandPill
import com.musicwallah.core.ui.GlassNavItem
import com.musicwallah.core.ui.LiquidGlassFloatingNavBar
import com.musicwallah.core.ui.LocalDownloadMotion
import com.musicwallah.core.ui.LocalGlassBottomPadding
import com.musicwallah.core.ui.LocalMwFeedback
import com.musicwallah.core.ui.MiniPlayer
import com.musicwallah.core.ui.MwAtmosphereCanvas
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.UiSoundKind
import com.musicwallah.core.ui.rememberMwFeedbackController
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
import kotlinx.coroutines.delay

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
    bulkDownloadManager: BulkDownloadManager,
    startInRecognizeMode: Boolean = false,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: RootTab.HOME.route
    val playbackState by playbackController.state.collectAsStateWithLifecycle()
    val downloadMap by bulkDownloadManager.tasks.collectAsStateWithLifecycle()
    var showNowPlaying by remember { mutableStateOf(false) }

    val feedbackController = rememberMwFeedbackController(context)
    val downloadMotion = remember { DownloadMotionCoordinator() }
    var seenCompletedIds by remember { mutableStateOf(setOf<String>()) }

    // Wire real download dispatch + haptics + futuristic UI chimes into the motion coordinator
    LaunchedEffect(bulkDownloadManager, feedbackController) {
        downloadMotion.onRequestDownload = { track ->
            bulkDownloadManager.enqueueTrack(track)
        }
        downloadMotion.onLaunchFeedback = {
            feedbackController.hapticTick()
            feedbackController.playUiSound(UiSoundKind.WHOOSH)
        }
        downloadMotion.onImpactFeedback = {
            feedbackController.hapticImpact()
            feedbackController.playUiSound(UiSoundKind.POP)
        }
    }

    // Track real active download progress + trigger emerald "Done ✓" burst on completion
    val activeTasks = remember(downloadMap) {
        downloadMap.values.filter {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
        }
    }
    val completedNow = remember(downloadMap) {
        downloadMap.values.filter { it.status == DownloadStatus.COMPLETED }
    }

    LaunchedEffect(activeTasks) {
        downloadMotion.activeDownloadCount = activeTasks.size
        downloadMotion.activeDownloadProgress = if (activeTasks.isEmpty()) 0f
        else activeTasks.map { it.progress }.average().toFloat().coerceIn(0f, 1f)
        downloadMotion.activeDownloadTitle = activeTasks.firstOrNull()?.title
    }

    LaunchedEffect(completedNow) {
        val newest = completedNow.firstOrNull { it.trackId !in seenCompletedIds }
        if (seenCompletedIds.isEmpty() && activeTasks.isEmpty()) {
            // Seed existing already-finished downloads on cold launch without flashing Done ✓
            seenCompletedIds = completedNow.map { it.trackId }.toSet()
        } else if (newest != null) {
            seenCompletedIds = seenCompletedIds + newest.trackId
            downloadMotion.completedTrackTitle = newest.title
            feedbackController.hapticSuccess()
            feedbackController.playUiSound(UiSoundKind.SUCCESS)
            delay(2_600L)
            if (downloadMotion.completedTrackTitle == newest.title) {
                downloadMotion.completedTrackTitle = null
            }
        }
    }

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

    val navigateTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(RootTab.HOME.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val bottomClearance = if (playbackState.hasActiveTrack) 196.dp else 118.dp
    val islandVisible = !showNowPlaying && (
        !downloadMotion.completedTrackTitle.isNullOrBlank() ||
            downloadMotion.activeDownloadCount > 0 ||
            playbackState.isPlaying ||
            playbackState.isBuffering
        )

    // Compute exact normalized TransformOrigin from whichever card or pill the user tapped
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenW = with(density) { config.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)
    val screenH = with(density) { config.screenHeightDp.dp.toPx() }.coerceAtLeast(1f)
    val morphOrigin = if (downloadMotion.morphOriginCenter != Offset.Unspecified) {
        TransformOrigin(
            pivotFractionX = (downloadMotion.morphOriginCenter.x / screenW).coerceIn(0.1f, 0.9f),
            pivotFractionY = (downloadMotion.morphOriginCenter.y / screenH).coerceIn(0.1f, 0.95f),
        )
    } else {
        TransformOrigin(0.5f, 0.88f)
    }

    CompositionLocalProvider(
        LocalGlassBottomPadding provides bottomClearance,
        LocalMwFeedback provides feedbackController,
        LocalDownloadMotion provides downloadMotion,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // 1. True OLED #000000 canvas with barely-visible breathing mesh gradient
            MwAtmosphereCanvas()

            // 2. Main navigation shell with generous spacing & Bento layouts
            NavHost(
                navController = navController,
                startDestination = if (startInRecognizeMode) ROUTE_LYRICS else RootTab.HOME.route,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = if (islandVisible) 42.dp else 0.dp),
            ) {
                composable(RootTab.HOME.route) {
                    HomeScreen(
                        onOpenNowPlaying = { showNowPlaying = true },
                        onOpenSearch = { navigateTab(RootTab.SEARCH.route) },
                        onOpenStudio = { navigateTab(RootTab.STUDIO.route) },
                        onOpenVault = { navigateTab(RootTab.VAULT.route) },
                        onOpenLyrics = { navController.navigate(ROUTE_LYRICS) { launchSingleTop = true } },
                        onOpenWrapped = { navController.navigate(ROUTE_WRAPPED) { launchSingleTop = true } },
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

            // 3. Soft OLED vignette mist beneath floating bottom dock
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(172.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                MwColors.BrandCream.copy(alpha = 0.45f),
                                MwColors.BrandCream.copy(alpha = 0.82f),
                            ),
                        ),
                    ),
            )

            // 4. Floating MiniPlayer + Tab Bar Dock (with Download Box target & glowing progress ring)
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
                    enter = fadeIn(tween(240)) + scaleIn(
                        initialScale = 0.92f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                    ) + slideInVertically(initialOffsetY = { it / 2 }),
                    exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.94f) + slideOutVertically(targetOffsetY = { it / 2 }),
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
                    onSelect = navigateTab,
                    downloadNavId = RootTab.VAULT.route,
                    downloadProgress = downloadMotion.activeDownloadProgress,
                    isDownloading = downloadMotion.activeDownloadCount > 0,
                    downloadCompleted = !downloadMotion.completedTrackTitle.isNullOrBlank(),
                    downloadBouncePulse = downloadMotion.bouncePulseCount,
                    onDownloadTargetPositioned = { target ->
                        downloadMotion.targetCenterInRoot = target
                    },
                )
            }

            // 5. Dynamic Island "Smart Floating Pill" (completely hidden when idle!)
            if (!showNowPlaying) {
                DynamicIslandPill(
                    isPlaying = playbackState.isPlaying,
                    isBuffering = playbackState.isBuffering,
                    trackTitle = playbackState.currentTrack?.title,
                    artworkUrl = playbackState.currentTrack?.thumbnailUrl ?: playbackState.currentTrack?.bestArtwork,
                    activeDownloadCount = downloadMotion.activeDownloadCount,
                    downloadProgress = downloadMotion.activeDownloadProgress,
                    downloadTitle = downloadMotion.activeDownloadTitle,
                    completedTitle = downloadMotion.completedTrackTitle,
                    onOpenPlayer = { showNowPlaying = true },
                    onOpenVault = { navigateTab(RootTab.VAULT.route) },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 6.dp),
                )
            }

            // 6. Full-screen Shared-Origin Morphing Now Playing Sheet
            AnimatedVisibility(
                visible = showNowPlaying,
                enter = scaleIn(
                    initialScale = 0.22f,
                    transformOrigin = morphOrigin,
                    animationSpec = spring(
                        dampingRatio = 0.78f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ) + fadeIn(tween(220, easing = FastOutSlowInEasing)),
                exit = scaleOut(
                    targetScale = 0.22f,
                    transformOrigin = morphOrigin,
                    animationSpec = spring(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMedium,
                    ),
                ) + fadeOut(tween(180)),
            ) {
                NowPlayingScreen(
                    onCollapse = { showNowPlaying = false },
                    onOpenStudio = {
                        showNowPlaying = false
                        navigateTab(RootTab.STUDIO.route)
                    },
                    onOpenLyrics = {
                        showNowPlaying = false
                        navController.navigate(ROUTE_LYRICS) { launchSingleTop = true }
                    },
                )
            }

            // 7. Top-most Fly-to-Download Bézier Arc Overlay (flies seamlessly over any screen!)
            DownloadFlyOverlay(coordinator = downloadMotion)
        }
    }
}
