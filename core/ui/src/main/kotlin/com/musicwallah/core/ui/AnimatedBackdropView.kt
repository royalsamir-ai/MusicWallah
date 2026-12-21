package com.musicwallah.core.ui

import android.graphics.Bitmap
import android.os.Build
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap

/**
 * True OLED Dark atmospheric artwork canvas: GPU-blurred album art + subtle breathing
 * mesh halo softly dissolved into #000000 so controls remain razor-crisp.
 */
@OptIn(UnstableApi::class)
@Composable
fun AnimatedBackdropView(
    canvasVideoUrl: String?,
    artworkUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    onPaletteColorsExtracted: (primary: Color, secondary: Color) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    var rawPrimary by remember(artworkUrl) { mutableStateOf(MwColors.Accent) }

    val primaryOrb by animateColorAsState(
        targetValue = lerp(rawPrimary, MwColors.Accent, 0.55f),
        animationSpec = tween(1200),
        label = "darkOrbPrimary",
    )

    val meshTransition = rememberInfiniteTransition(label = "darkMeshOrbs")
    val driftA by meshTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "darkDriftA",
    )
    val driftB by meshTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "darkDriftB",
    )

    Box(modifier = modifier.fillMaxSize().background(MwColors.Background)) {
        if (!canvasVideoUrl.isNullOrBlank()) {
            val canvasPlayer = remember(canvasVideoUrl) {
                ExoPlayer.Builder(context).build().apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ONE
                    setMediaItem(MediaItem.fromUri(canvasVideoUrl))
                    prepare()
                    playWhenReady = isPlaying
                }
            }
            DisposableEffect(canvasPlayer) { onDispose { canvasPlayer.release() } }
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
                modifier = Modifier.fillMaxSize().alpha(0.45f),
            )
        } else if (!artworkUrl.isNullOrBlank()) {
            val infinite = rememberInfiniteTransition(label = "darkKenBurns")
            val scale by infinite.animateFloat(
                initialValue = 1.12f,
                targetValue = 1.26f,
                animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Reverse),
                label = "scale",
            )
            val translateX by infinite.animateFloat(
                initialValue = -18f,
                targetValue = 18f,
                animationSpec = infiniteRepeatable(tween(22_000, easing = LinearEasing), RepeatMode.Reverse),
                label = "tx",
            )
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(radius = 56.dp)
            } else {
                Modifier
            }
            val request = remember(artworkUrl, context) {
                ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .allowHardware(false)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { success ->
                    runCatching {
                        val bmp = success.result.image.toBitmap()
                        val softBmp = if (bmp.config == Bitmap.Config.ARGB_8888) {
                            bmp
                        } else {
                            bmp.copy(Bitmap.Config.ARGB_8888, false)
                        }
                        Palette.from(softBmp).maximumColorCount(12).generate { palette ->
                            if (palette != null) {
                                val p = palette.getVibrantColor(
                                    palette.getDominantColor(0xFFFF4F8B.toInt()),
                                )
                                rawPrimary = Color(p)
                                // Always harmonize into single vibrant Music Wallah accent family
                                onPaletteColorsExtracted(MwColors.Accent, MwColors.Accent)
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.36f else 0.16f)
                    .then(blurModifier)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = translateX
                    },
            )
        }

        // Barely-visible breathing ambient glow behind OLED player artwork
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (isPlaying) 0.28f else 0.16f),
        ) {
            val w = size.width
            val h = size.height
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(primaryOrb.copy(alpha = 0.65f), Color.Transparent),
                    center = Offset(w * (0.28f + 0.22f * driftA), h * (0.26f + 0.12f * driftB)),
                    radius = w * 0.90f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(MwColors.Accent.copy(alpha = 0.32f), Color.Transparent),
                    center = Offset(w * (0.76f - 0.22f * driftA), h * (0.68f + 0.10f * driftA)),
                    radius = w * 0.85f,
                ),
            )
        }

        // Smooth dark OLED vignette keeping typography high-contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xA6000000),
                            Color(0x52000000),
                            Color(0xCC000000),
                            Color(0xFF000000),
                        ),
                    ),
                ),
        )
    }
}
