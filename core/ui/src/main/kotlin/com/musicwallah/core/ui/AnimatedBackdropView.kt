package com.musicwallah.core.ui

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage

/**
 * Renders either a looping silent Spotify Canvas MP4 backdrop or an animated Ken Burns
 * high-resolution album artwork layer beneath the Now Playing controls.
 */
@OptIn(UnstableApi::class)
@Composable
fun AnimatedBackdropView(
    canvasVideoUrl: String?,
    artworkUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        if (!canvasVideoUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val canvasPlayer = remember(canvasVideoUrl) {
                ExoPlayer.Builder(context).build().apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ONE
                    setMediaItem(MediaItem.fromUri(canvasVideoUrl))
                    prepare()
                    playWhenReady = isPlaying
                }
            }
            DisposableEffect(canvasPlayer) {
                onDispose { canvasPlayer.release() }
            }
            DisposableEffect(isPlaying, canvasPlayer) {
                canvasPlayer.playWhenReady = isPlaying
                onDispose { }
            }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        player = canvasPlayer
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.65f),
            )
        } else if (!artworkUrl.isNullOrBlank()) {
            val infinite = rememberInfiniteTransition(label = "kenBurns")
            val scale by infinite.animateFloat(
                initialValue = 1.06f,
                targetValue = 1.18f,
                animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse),
                label = "scale",
            )
            val translateX by infinite.animateFloat(
                initialValue = -16f,
                targetValue = 16f,
                animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Reverse),
                label = "tx",
            )
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.32f)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = translateX
                    },
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xDDFEF5EC),
                            Color(0xB8FCE9EF),
                            Color(0xE6F0EAF8),
                            MwColors.BrandCream,
                        ),
                    ),
                ),
        )
    }
}
