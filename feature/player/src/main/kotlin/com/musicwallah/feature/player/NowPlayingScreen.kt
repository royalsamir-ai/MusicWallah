package com.musicwallah.feature.player

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.musicwallah.core.common.Formatters
import com.musicwallah.core.model.PlaybackMode
import com.musicwallah.core.model.PlayerStyle
import com.musicwallah.core.model.RemixPreset
import com.musicwallah.core.player.RepeatMode
import com.musicwallah.core.ui.AnimatedBackdropView
import com.musicwallah.core.ui.AppleMusicGlassScrubber
import com.musicwallah.core.ui.BeatSpectrumVisualizer
import com.musicwallah.core.ui.LiquidGlassCard
import com.musicwallah.core.ui.LiquidGlassPillButton
import com.musicwallah.core.ui.LiquidGlassPlayOrb
import com.musicwallah.core.ui.LiquidGlassSegmentedCapsule
import com.musicwallah.core.ui.LocalDownloadMotion
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.liquidGlass

@OptIn(UnstableApi::class)
@Composable
fun NowPlayingScreen(
    onCollapse: () -> Unit,
    onOpenStudio: () -> Unit = {},
    onOpenLyrics: () -> Unit = {},
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.playbackState.collectAsStateWithLifecycle()
    val extra by viewModel.extraState.collectAsStateWithLifecycle()
    val controller by viewModel.mediaController.collectAsStateWithLifecycle()
    val fx by viewModel.audioFxState.collectAsStateWithLifecycle()

    val downloadMotion = LocalDownloadMotion.current
    val track = state.currentTrack
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var playerStyle by remember { mutableStateOf(PlayerStyle.APPLE_MUSIC) }

    var dynamicPrimary by remember(track?.id) { mutableStateOf(MwColors.BrandPinkDeep) }
    var dynamicSecondary by remember(track?.id) { mutableStateOf(MwColors.BrandLavenderDeep) }
    val accentPrimary by animateColorAsState(
        targetValue = dynamicPrimary,
        animationSpec = tween(900),
        label = "npAccentPrimary",
    )
    val accentSecondary by animateColorAsState(
        targetValue = dynamicSecondary,
        animationSpec = tween(900),
        label = "npAccentSecondary",
    )

    val artworkCorner by animateDpAsState(
        targetValue = when (playerStyle) {
            PlayerStyle.CLASSIC -> 14.dp
            PlayerStyle.MATERIAL_EXPRESSIVE -> 38.dp
            PlayerStyle.APPLE_MUSIC -> 28.dp
            PlayerStyle.SOUNDCLOUD -> 8.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "artworkCorner",
    )

    // Apple Music breathing artwork scale when playing vs paused
    val artScale by animateFloatAsState(
        targetValue = when {
            playerStyle == PlayerStyle.APPLE_MUSIC && state.isPlaying -> 1.0f
            playerStyle == PlayerStyle.APPLE_MUSIC && !state.isPlaying -> 0.88f
            else -> 0.96f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow,
        ),
        label = "artworkBreathScale",
    )

    val isAppleGlass = playerStyle == PlayerStyle.APPLE_MUSIC

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MwColors.Obsidian),
    ) {
        // Edge-to-edge Canvas MP4 / GPU-blurred Palette Mesh Backdrop
        if (state.playbackMode == PlaybackMode.AUDIO_ONLY) {
            AnimatedBackdropView(
                canvasVideoUrl = state.backdrop?.canvasVideoUrl,
                artworkUrl = state.backdrop?.animatedCoverUrl ?: track?.bestArtwork,
                isPlaying = state.isPlaying,
                onPaletteColorsExtracted = { p, s ->
                    dynamicPrimary = p
                    dynamicSecondary = s
                },
            )
        }

        if (track == null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LiquidGlassCard(cornerRadius = 32.dp) {
                    Column(
                        modifier = Modifier.padding(horizontal = 32.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        androidx.compose.foundation.Image(
                            painter = androidx.compose.ui.res.painterResource(com.musicwallah.core.ui.R.drawable.brand_mascot_logo),
                            contentDescription = "Music Wallah",
                            modifier = Modifier.size(116.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Select a track from Home or Search",
                            color = MwColors.BrandInkSecondary,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(6.dp))
                        TextButton(onClick = onCollapse) {
                            Text("Back to Music", color = MwColors.BrandPinkDeep, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            return@Box
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
        ) {
            // Subtle iOS-style glass drag handle indicator
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 8.dp)
                    .width(42.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MwColors.BrandInk.copy(alpha = 0.22f)),
            )

            // Top Chrome: Circular Liquid Glass Collapse + Sliding Song/Video Capsule + Queue
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                LiquidGlassPillButton(
                    onClick = onCollapse,
                    size = 44.dp,
                    accentHighlight = accentPrimary,
                ) {
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse player",
                        tint = MwColors.BrandInk,
                        modifier = Modifier.size(26.dp),
                    )
                }

                LiquidGlassSegmentedCapsule(
                    labels = listOf("Song", "Video"),
                    icons = listOf(Icons.Rounded.MusicNote, Icons.Rounded.Videocam),
                    selectedIndex = if (state.playbackMode == PlaybackMode.AUDIO_ONLY) 0 else 1,
                    onSelect = { idx ->
                        viewModel.switchPlaybackMode(
                            if (idx == 0) PlaybackMode.AUDIO_ONLY else PlaybackMode.MUSIC_VIDEO_1080P,
                        )
                    },
                    activeColor = accentPrimary,
                    modifier = Modifier.width(188.dp),
                    height = 42.dp,
                )

                LiquidGlassPillButton(
                    onClick = viewModel::openQueue,
                    size = 44.dp,
                    accentHighlight = accentSecondary,
                ) {
                    Icon(
                        Icons.Rounded.QueueMusic,
                        contentDescription = "Up next queue",
                        tint = MwColors.BrandInk,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Quick Glass Style Switcher Pills — all 4 fit cleanly on one row with zero clipping
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerStyle.entries.forEach { styleOption ->
                    val selected = playerStyle == styleOption
                    val chipShape = RoundedCornerShape(999.dp)
                    val shortLabel = when (styleOption) {
                        PlayerStyle.CLASSIC -> "Classic"
                        PlayerStyle.MATERIAL_EXPRESSIVE -> "M3"
                        PlayerStyle.APPLE_MUSIC -> "Glass"
                        PlayerStyle.SOUNDCLOUD -> "Wave"
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .then(
                                if (selected) {
                                    Modifier.liquidGlass(
                                        shape = chipShape,
                                        cornerRadius = 999.dp,
                                        tint = accentPrimary.copy(alpha = 0.24f),
                                        bottomTint = MwColors.BrandLavenderSoft.copy(alpha = 0.88f),
                                        accentHighlight = accentPrimary,
                                        elevation = 6.dp,
                                        borderWidth = 1.dp,
                                        sheenAlpha = 0.16f,
                                    )
                                } else {
                                    Modifier
                                        .clip(chipShape)
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, Color.White.copy(alpha = 0.14f), chipShape)
                                },
                            )
                            .clickable { playerStyle = styleOption }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = shortLabel,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else MwColors.InkSecondary,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Artwork or Live 1080p Music Video Surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (state.playbackMode == PlaybackMode.MUSIC_VIDEO_1080P) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .shadow(
                                elevation = 24.dp,
                                shape = RoundedCornerShape(22.dp),
                                ambientColor = accentPrimary.copy(alpha = 0.34f),
                                spotColor = accentSecondary.copy(alpha = 0.34f),
                            )
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                width = 1.5.dp,
                                brush = Brush.linearGradient(
                                    listOf(Color.White.copy(alpha = 0.85f), accentSecondary.copy(alpha = 0.45f)),
                                ),
                                shape = RoundedCornerShape(22.dp),
                            )
                            .background(Color.Black),
                    ) {
                        // Preview artwork beneath IFrame/PlayerView so the video box never flashes black while buffering
                        AsyncImage(
                            model = state.backdrop?.animatedCoverUrl ?: track.bestArtwork,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        AndroidView(
                            factory = { ctx ->
                                android.widget.FrameLayout(ctx).also { container ->
                                    viewModel.attachIFrameView(container)
                                }
                            },
                            update = { container ->
                                viewModel.attachIFrameView(container)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (controller != null && state.activeVideoStream != null) {
                            AndroidView(
                                factory = { ctx ->
                                    (android.view.LayoutInflater.from(ctx).inflate(
                                        R.layout.mw_texture_player_view,
                                        null,
                                        false,
                                    ) as PlayerView).apply {
                                        useController = false
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        player = controller
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                    }
                                },
                                update = { view ->
                                    if (view.player !== controller) view.player = controller
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        if (state.isBuffering) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0x66000000)),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = MwColors.Accent,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(34.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = viewModel::openSubtitles,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .background(Color(0x99000000), CircleShape),
                        ) {
                            Icon(
                                Icons.Rounded.ClosedCaption,
                                "Subtitles",
                                tint = if (state.selectedSubtitleLang != null) MwColors.BrandButter else Color.White,
                            )
                        }
                    }
                } else {
                    val artShape = RoundedCornerShape(artworkCorner)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (isAppleGlass) 0.90f else 0.86f)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                scaleX = artScale
                                scaleY = artScale
                            }
                            .shadow(
                                elevation = if (state.isPlaying) 30.dp else 14.dp,
                                shape = artShape,
                                ambientColor = accentPrimary.copy(alpha = 0.36f),
                                spotColor = accentSecondary.copy(alpha = 0.40f),
                            )
                            .clip(artShape)
                            .background(MwColors.SurfaceElevated)
                            .clickable {
                                val all = PlayerStyle.entries
                                playerStyle = all[(all.indexOf(playerStyle) + 1) % all.size]
                            },
                    ) {
                        // Hidden IFrame WebView beneath album artwork in Song Mode (zero UI change)
                        AndroidView(
                            factory = { ctx ->
                                android.widget.FrameLayout(ctx).also { container ->
                                    viewModel.attachIFrameView(container)
                                }
                            },
                            update = { container ->
                                viewModel.attachIFrameView(container)
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                        AsyncImage(
                            model = state.backdrop?.animatedCoverUrl ?: track.bestArtwork,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        // Subtle crystalline glass rim around hero artwork
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .border(
                                    width = if (isAppleGlass) 1.5.dp else 1.dp,
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = if (isAppleGlass) 0.72f else 0.40f),
                                            Color.Transparent,
                                            accentPrimary.copy(alpha = 0.35f),
                                        ),
                                    ),
                                    shape = artShape,
                                ),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Quality / DSP Pill Badge
            val streamBadge = buildString {
                state.activeAudioStream?.let { a ->
                    append(if (a.isOpus) "OPUS" else "AAC")
                    append(" • ${a.averageBitrateKbps} kbps")
                }
                if (state.playbackMode == PlaybackMode.MUSIC_VIDEO_1080P) {
                    state.activeVideoStream?.let { v -> append(" • ${v.height}p") }
                }
                if (fx.estimatedBpm > 0f) append(" • ${fx.estimatedBpm.toInt()} BPM")
                if (fx.settings.spatial8dEnabled) append(" • 8D")
                if (fx.settings.remixPreset != RemixPreset.OFF) {
                    append(" • ${fx.settings.remixPreset.label}")
                }
                if (fx.isCrossfading) append(" • CROSSFADING")
            }

            val controlDeck: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (isAppleGlass) 16.dp else 4.dp,
                            vertical = if (isAppleGlass) 14.dp else 4.dp,
                        ),
                ) {
                    if (streamBadge.isNotBlank() || fx.lastSkippedLabel != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (streamBadge.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color(0xCC2C2C2E),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                ) {
                                    Text(
                                        text = streamBadge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = accentSecondary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            fx.lastSkippedLabel?.let { skipMsg ->
                                Surface(color = MwColors.BrandButterSoft, shape = RoundedCornerShape(999.dp)) {
                                    Text(
                                        text = skipMsg,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MwColors.BrandHoney,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    // Track Metadata + Quick Likes Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.headlineMedium,
                                color = MwColors.BrandInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artistDisplay,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MwColors.BrandInkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        // Subtle translucent Likes & Dislikes micro-pill
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color(0xCC2C2C2E))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ThumbUp, null, tint = accentPrimary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    extra.dislikeStats?.let { Formatters.formatCompactCount(it.likes) } ?: "—",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MwColors.BrandInk,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ThumbDown, null, tint = MwColors.BrandInkSecondary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    extra.dislikeStats?.let { Formatters.formatCompactCount(it.dislikes) } ?: "—",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MwColors.BrandInkSecondary,
                                )
                            }
                        }
                    }

                    state.errorMessage?.let { err ->
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = MwColors.BrandBlush,
                            border = BorderStroke(1.dp, MwColors.BrandPinkDeep),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    err,
                                    color = MwColors.BrandInk,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = viewModel::retryStream) {
                                    Icon(Icons.Rounded.Refresh, "Retry", tint = MwColors.BrandPinkDeep)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    // Beat-Synced Spectrum Visualizer tinted by song Palette
                    BeatSpectrumVisualizer(
                        isPlaying = state.isPlaying,
                        bpm = fx.estimatedBpm.takeIf { it > 0f } ?: 120f,
                        accentPrimary = accentPrimary.copy(alpha = 0.85f),
                        accentSecondary = accentSecondary.copy(alpha = 0.85f),
                        barCount = if (playerStyle == PlayerStyle.SOUNDCLOUD) 40 else 30,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (playerStyle == PlayerStyle.SOUNDCLOUD) 40.dp else 28.dp),
                    )

                    Spacer(Modifier.height(4.dp))

                    Text(
                        text = state.playerStatusLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (state.errorMessage != null) Color(0xFFF87171) else MwColors.BrandInkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )

                    // Elastic Apple Music Fluid Capsule Scrubber
                    val shownProgress = if (isDraggingSlider) dragFraction else state.progress
                    AppleMusicGlassScrubber(
                        progress = shownProgress,
                        activePrimary = accentPrimary,
                        activeSecondary = accentSecondary,
                        onSeekStart = { isDraggingSlider = true },
                        onSeekChange = {
                            isDraggingSlider = true
                            dragFraction = it
                        },
                        onSeekFinish = { frac ->
                            isDraggingSlider = false
                            viewModel.seekTo((frac * state.durationMs).toLong())
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            Formatters.formatDuration(
                                if (isDraggingSlider) (dragFraction * state.durationMs).toLong() else state.positionMs,
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MwColors.BrandInkSecondary,
                        )
                        Text(
                            if (track.isLive) "LIVE" else Formatters.formatDuration(state.durationMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (track.isLive) MwColors.LiveBadge else MwColors.BrandInkSecondary,
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    // Floating Glass Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        IconButton(onClick = viewModel::toggleShuffle) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                "Shuffle",
                                tint = if (state.shuffleEnabled) accentPrimary else MwColors.BrandInkSecondary,
                            )
                        }
                        if (isAppleGlass) {
                            LiquidGlassPillButton(
                                onClick = viewModel::skipPrevious,
                                size = 50.dp,
                                accentHighlight = accentPrimary,
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = MwColors.BrandInk, modifier = Modifier.size(30.dp))
                            }
                            LiquidGlassPlayOrb(
                                onClick = viewModel::togglePlayPause,
                                size = 74.dp,
                                accentPrimary = accentPrimary,
                                accentSecondary = accentSecondary,
                            ) {
                                if (state.isBuffering) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(30.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = "Play/Pause",
                                        tint = Color.White,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                            LiquidGlassPillButton(
                                onClick = viewModel::skipNext,
                                size = 50.dp,
                                accentHighlight = accentSecondary,
                            ) {
                                Icon(Icons.Rounded.SkipNext, "Next", tint = MwColors.BrandInk, modifier = Modifier.size(30.dp))
                            }
                        } else {
                            IconButton(onClick = viewModel::skipPrevious) {
                                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = MwColors.BrandInk, modifier = Modifier.size(38.dp))
                            }
                            Surface(
                                shape = if (playerStyle == PlayerStyle.MATERIAL_EXPRESSIVE) RoundedCornerShape(24.dp) else CircleShape,
                                color = accentPrimary,
                                border = BorderStroke(2.dp, MwColors.BrandInk),
                                modifier = Modifier
                                    .size(70.dp)
                                    .clickable { viewModel.togglePlayPause() },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    if (state.isBuffering) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 3.dp,
                                            modifier = Modifier.size(30.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = "Play/Pause",
                                            tint = Color.White,
                                            modifier = Modifier.size(38.dp),
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = viewModel::skipNext) {
                                Icon(Icons.Rounded.SkipNext, "Next", tint = MwColors.BrandInk, modifier = Modifier.size(38.dp))
                            }
                        }
                        IconButton(onClick = viewModel::cycleRepeatMode) {
                            Icon(
                                imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                tint = if (state.repeatMode != RepeatMode.OFF) accentPrimary else MwColors.BrandInkSecondary,
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Bottom Liquid Glass Action Pills: crisp icon + short label (zero ellipsis on any phone width!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassActionChip(
                            label = "Lyrics",
                            icon = Icons.Rounded.MusicNote,
                            onClick = onOpenLyrics,
                            accent = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        GlassActionChip(
                            label = "Save",
                            icon = Icons.Rounded.Download,
                            onClick = {
                                downloadMotion?.triggerDownloadWithFly(track, androidx.compose.ui.geometry.Offset.Unspecified)
                            },
                            accent = MwColors.Accent,
                            modifier = Modifier.weight(1f),
                        )
                        GlassActionChip(
                            label = "Chat",
                            icon = Icons.Rounded.ChatBubbleOutline,
                            onClick = viewModel::openComments,
                            accent = MwColors.InkSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        GlassActionChip(
                            label = "Studio",
                            icon = Icons.Rounded.Equalizer,
                            onClick = onOpenStudio,
                            accent = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        GlassActionChip(
                            label = "${state.playbackSpeed}x",
                            icon = Icons.Rounded.Refresh,
                            onClick = {
                                val nextSpeed = when {
                                    state.playbackSpeed < 1.0f -> 1.0f
                                    state.playbackSpeed < 1.25f -> 1.25f
                                    state.playbackSpeed < 1.5f -> 1.5f
                                    state.playbackSpeed < 2.0f -> 2.0f
                                    else -> 0.75f
                                }
                                viewModel.setPlaybackSpeed(nextSpeed)
                            },
                            accent = MwColors.InkSecondary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (isAppleGlass) {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 24.dp,
                    tint = Color(0xCC1C1C1E),
                    borderAlpha = 0.22f,
                    content = controlDeck,
                )
            } else {
                controlDeck()
            }
        }

        // Temporary floating red debug banner — ONLY shown when an actual error occurs, auto-hides on playback
        val showDebugBanner = !state.isPlaying && (state.debugPlayerError != "None" || state.errorMessage != null)
        if (showDebugBanner) {
            Surface(
                color = Color(0xE6991B1B),
                border = BorderStroke(1.dp, Color(0xFFF87171)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Text(
                        text = "${state.debugSourceApi} | ${state.debugHttpStatus} | ${if (state.debugStreamUrl == "NULL") "URL: NULL" else "URL: OK"}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "ERR: ${state.debugPlayerError}",
                        color = Color(0xFFFECACA),
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    if (extra.showCommentsSheet) {
        CommentsBottomSheet(
            page = extra.commentsPage,
            isLoading = extra.isLoadingComments,
            isPosting = extra.isPostingComment,
            statusMessage = extra.commentStatus,
            onDismiss = viewModel::closeComments,
            onLoadMore = viewModel::loadMoreComments,
            onPostComment = viewModel::postComment,
        )
    }

    if (extra.showQueueSheet) {
        QueueBottomSheet(
            queue = state.queue,
            currentIndex = state.currentIndex,
            onTrackClick = { idx ->
                viewModel.playQueueIndex(idx)
                viewModel.closeQueue()
            },
            onDismiss = viewModel::closeQueue,
        )
    }

    if (extra.showSubtitleSheet) {
        AlertDialog(
            onDismissRequest = viewModel::closeSubtitles,
            containerColor = MwColors.SurfaceElevated,
            title = { Text("Subtitles / Captions", color = MwColors.TextPrimary) },
            text = {
                Column {
                    Text(
                        "Off",
                        color = if (state.selectedSubtitleLang == null) MwColors.AccentCrimson else MwColors.TextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectSubtitle(null) }
                            .padding(vertical = 10.dp),
                    )
                    state.availableSubtitles.forEach { sub ->
                        val active = state.selectedSubtitleLang == sub.languageTag
                        Text(
                            text = if (sub.isAutoGenerated) "${sub.displayName} (Auto)" else sub.displayName,
                            color = if (active) MwColors.AccentCrimson else MwColors.TextPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.selectSubtitle(sub.languageTag) }
                                .padding(vertical = 10.dp),
                        )
                    }
                    if (state.availableSubtitles.isEmpty()) {
                        Text("No subtitles available for this stream.", color = MwColors.TextMuted)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::closeSubtitles) { Text("Close", color = MwColors.AccentGold) }
            },
        )
    }
}

@Composable
private fun GlassActionChip(
    label: String,
    onClick: () -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color(0x992C2C2E))
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.14f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(16.dp))
        }
        Text(
            text = label,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
        )
    }
}
