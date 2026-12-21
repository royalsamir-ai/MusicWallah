package com.musicwallah.feature.player

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.ClosedCaption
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.musicwallah.core.common.Formatters
import com.musicwallah.core.model.PlaybackMode
import com.musicwallah.core.player.RepeatMode
import com.musicwallah.core.ui.AnimatedBackdropView
import com.musicwallah.core.ui.MwColors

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

    val track = state.currentTrack
    var isDraggingSlider by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var playerStyle by remember { mutableStateOf(com.musicwallah.core.model.PlayerStyle.APPLE_MUSIC) }

    val artworkCorner = when (playerStyle) {
        com.musicwallah.core.model.PlayerStyle.CLASSIC -> 12.dp
        com.musicwallah.core.model.PlayerStyle.MATERIAL_EXPRESSIVE -> 34.dp
        com.musicwallah.core.model.PlayerStyle.APPLE_MUSIC -> 24.dp
        com.musicwallah.core.model.PlayerStyle.SOUNDCLOUD -> 8.dp
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MwColors.Obsidian),
    ) {
        // Canvas / Animated Artwork Backdrop (active only in Audio Mode so zero duplicate video decoders)
        if (state.playbackMode == PlaybackMode.AUDIO_ONLY) {
            AnimatedBackdropView(
                canvasVideoUrl = state.backdrop?.canvasVideoUrl,
                artworkUrl = state.backdrop?.animatedCoverUrl ?: track?.bestArtwork,
                isPlaying = state.isPlaying,
            )
        }

        if (track == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(com.musicwallah.core.ui.R.drawable.brand_mascot_logo),
                    contentDescription = "Music Wallah",
                    modifier = Modifier.size(120.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text("Select a track from Home or Search", color = MwColors.BrandInkSecondary, style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onCollapse) { Text("Back to Music", color = MwColors.BrandPinkDeep) }
            }
            return@Box
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            // Top Bar: Collapse + Audio/Video Segmented Pill + Queue
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onCollapse) {
                    Icon(Icons.Rounded.KeyboardArrowDown, "Collapse player", tint = MwColors.BrandInk, modifier = Modifier.size(30.dp))
                }

                // Seamless Audio ↔ 1080p Music Video Switcher
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MwColors.GlassFill,
                    border = BorderStroke(1.dp, MwColors.GlassBorder),
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        ModeChip(
                            label = "Song",
                            icon = Icons.Rounded.MusicNote,
                            selected = state.playbackMode == PlaybackMode.AUDIO_ONLY,
                            onClick = { viewModel.switchPlaybackMode(PlaybackMode.AUDIO_ONLY) },
                        )
                        ModeChip(
                            label = "Video",
                            icon = Icons.Rounded.Videocam,
                            selected = state.playbackMode == PlaybackMode.MUSIC_VIDEO_1080P,
                            onClick = { viewModel.switchPlaybackMode(PlaybackMode.MUSIC_VIDEO_1080P) },
                        )
                    }
                }

                IconButton(onClick = viewModel::openQueue) {
                    Icon(Icons.Rounded.QueueMusic, "Up next queue", tint = MwColors.BrandInk)
                }
            }

            Spacer(Modifier.height(18.dp))

            // Artwork or Live 1080p Music Video Surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (state.playbackMode == PlaybackMode.MUSIC_VIDEO_1080P && controller != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MwColors.BrandInk),
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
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
                        IconButton(
                            onClick = viewModel::openSubtitles,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(6.dp)
                                .background(Color(0x99000000), CircleShape),
                        ) {
                            Icon(
                                Icons.Rounded.ClosedCaption,
                                "Subtitles",
                                tint = if (state.selectedSubtitleLang != null) MwColors.AccentGold else Color.White,
                            )
                        }
                    }
                } else {
                    AsyncImage(
                        model = state.backdrop?.animatedCoverUrl ?: track.bestArtwork,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                            .shadow(24.dp, RoundedCornerShape(artworkCorner))
                            .clip(RoundedCornerShape(artworkCorner))
                            .background(MwColors.SurfaceElevated)
                            .clickable {
                                val all = com.musicwallah.core.model.PlayerStyle.entries
                                playerStyle = all[(all.indexOf(playerStyle) + 1) % all.size]
                            },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Quality / Resolver Badge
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
                if (fx.settings.remixPreset != com.musicwallah.core.model.RemixPreset.OFF) {
                    append(" • ${fx.settings.remixPreset.label}")
                }
                if (fx.isCrossfading) append(" • CROSSFADING")
                append(" • ${playerStyle.label}")
            }
            if (streamBadge.isNotBlank()) {
                Text(
                    text = streamBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = MwColors.AccentGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
            }
            fx.lastSkippedLabel?.let { skipMsg ->
                Surface(color = MwColors.BrandButterSoft, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = skipMsg,
                        style = MaterialTheme.typography.labelMedium,
                        color = MwColors.AccentGold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.height(4.dp))
            }

            // Track Metadata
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
                color = MwColors.BrandInkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            state.errorMessage?.let { err ->
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = MwColors.BrandBlush,
                    border = BorderStroke(1.dp, MwColors.BrandPinkDeep),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(err, color = MwColors.BrandInk, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = viewModel::retryStream) {
                            Icon(Icons.Rounded.Refresh, "Retry", tint = MwColors.BrandPinkDeep)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Phase 6: Beat-Synced Spectrum Visualizer
            com.musicwallah.core.ui.BeatSpectrumVisualizer(
                isPlaying = state.isPlaying,
                bpm = fx.estimatedBpm.takeIf { it > 0f } ?: 120f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
            )

            // Seek Slider
            val shownProgress = if (isDraggingSlider) dragFraction else state.progress
            Slider(
                value = shownProgress,
                onValueChange = {
                    isDraggingSlider = true
                    dragFraction = it
                },
                onValueChangeFinished = {
                    isDraggingSlider = false
                    viewModel.seekTo((dragFraction * state.durationMs).toLong())
                },
                colors = SliderDefaults.colors(
                    thumbColor = MwColors.BrandInk,
                    activeTrackColor = MwColors.BrandPinkDeep,
                    inactiveTrackColor = MwColors.BrandLavenderSoft,
                ),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    Formatters.formatDuration(if (isDraggingSlider) (dragFraction * state.durationMs).toLong() else state.positionMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MwColors.TextSecondary,
                )
                Text(
                    if (track.isLive) "LIVE" else Formatters.formatDuration(state.durationMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (track.isLive) MwColors.LiveBadge else MwColors.TextSecondary,
                )
            }

            Spacer(Modifier.height(8.dp))

            // Transport Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = viewModel::toggleShuffle) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        "Shuffle",
                        tint = if (state.shuffleEnabled) MwColors.AccentCrimson else MwColors.TextSecondary,
                    )
                }
                IconButton(onClick = viewModel::skipPrevious) {
                    Icon(Icons.Rounded.SkipPrevious, "Previous", tint = MwColors.BrandInk, modifier = Modifier.size(38.dp))
                }
                Surface(
                    shape = CircleShape,
                    color = MwColors.BrandPinkDeep,
                    border = BorderStroke(2.dp, MwColors.BrandInk),
                    modifier = Modifier
                        .size(70.dp)
                        .clickable { viewModel.togglePlayPause() },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (state.isBuffering) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(30.dp))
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
                IconButton(onClick = viewModel::cycleRepeatMode) {
                    Icon(
                        imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.repeatMode != RepeatMode.OFF) MwColors.AccentCrimson else MwColors.TextSecondary,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // ReturnYouTubeDislike Stats + Comments + Speed
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ThumbUp, null, tint = MwColors.TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        extra.dislikeStats?.let { Formatters.formatCompactCount(it.likes) } ?: "—",
                        style = MaterialTheme.typography.labelLarge,
                        color = MwColors.TextSecondary,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ThumbDown, null, tint = MwColors.TextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        extra.dislikeStats?.let { Formatters.formatCompactCount(it.dislikes) } ?: "—",
                        style = MaterialTheme.typography.labelLarge,
                        color = MwColors.TextSecondary,
                    )
                }
                TextButton(onClick = onOpenLyrics) {
                    Text("Lyrics", color = MwColors.AccentGold, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = viewModel::openComments) {
                    Icon(Icons.Rounded.ChatBubbleOutline, null, tint = MwColors.TextPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Comments", color = MwColors.TextPrimary)
                }
                IconButton(onClick = onOpenStudio) {
                    Icon(Icons.Rounded.Equalizer, "Open DJ Studio", tint = MwColors.AccentGold)
                }
                TextButton(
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
                ) {
                    Text("${state.playbackSpeed}x", color = MwColors.AccentGold, fontWeight = FontWeight.Bold)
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
private fun ModeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MwColors.AccentCrimson else Color.Transparent,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = if (selected) Color.White else MwColors.TextSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) Color.White else MwColors.TextSecondary,
            )
        }
    }
}
