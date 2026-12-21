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
 * Renders either a looping silent Spotify Canvas MP4 backdrop or an Apple Music-style
 * GPU-blurred Ken Burns album artwork canvas with slowly breathing Palette mesh orbs
 * harmonized to Music Wallah's cream/blush/lavender/butter brand palette.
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
    var rawPrimary by remember(artworkUrl) { mutableStateOf(MwColors.BrandPink) }
    var rawSecondary by remember(artworkUrl) { mutableStateOf(MwColors.BrandLavender) }
    var rawTertiary by remember(artworkUrl) { mutableStateOf(MwColors.BrandButter) }

    val primaryOrb by animateColorAsState(
        targetValue = lerp(rawPrimary, MwColors.BrandPink, 0.42f),
        animationSpec = tween(1200),
        label = "orbPrimary",
    )
    val secondaryOrb by animateColorAsState(
        targetValue = lerp(rawSecondary, MwColors.BrandLavender, 0.46f),
        animationSpec = tween(1200),
        label = "orbSecondary",
    )
    val tertiaryOrb by animateColorAsState(
        targetValue = lerp(rawTertiary, MwColors.BrandButter, 0.50f),
        animationSpec = tween(1200),
        label = "orbTertiary",
    )

    val meshTransition = rememberInfiniteTransition(label = "appleGlassMesh")
    val driftA by meshTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(11_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "driftA",
    )
    val driftB by meshTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(15_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "driftB",
    )

    Box(modifier = modifier.fillMaxSize()) {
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
                    .alpha(0.60f),
            )
        } else if (!artworkUrl.isNullOrBlank()) {
            val infinite = rememberInfiniteTransition(label = "kenBurns")
            val scale by infinite.animateFloat(
                initialValue = 1.12f,
                targetValue = 1.28f,
                animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Reverse),
                label = "scale",
            )
            val translateX by infinite.animateFloat(
                initialValue = -22f,
                targetValue = 22f,
                animationSpec = infiniteRepeatable(tween(20_000, easing = LinearEasing), RepeatMode.Reverse),
                label = "tx",
            )
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur(radius = 52.dp)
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
                                    palette.getDominantColor(0xFFED9BB0.toInt()),
                                )
                                val s = palette.getLightVibrantColor(
                                    palette.getMutedColor(0xFFAA98CF.toInt()),
                                )
                                val t = palette.getLightMutedColor(0xFFFAE19A.toInt())
                                rawPrimary = Color(p)
                                rawSecondary = Color(s)
                                rawTertiary = Color(t)
                                onPaletteColorsExtracted(
                                    lerp(Color(p), MwColors.BrandPinkDeep, 0.35f),
                                    lerp(Color(s), MwColors.BrandLavenderDeep, 0.40f),
                                )
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.56f else 0.30f)
                    .then(blurModifier)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = translateX
                    },
            )
        }

        // Apple Music-style animated ambient pastel mesh glow orbs
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (isPlaying) 0.72f else 0.50f),
        ) {
            val w = size.width
            val h = size.height
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(primaryOrb.copy(alpha = 0.58f), Color.Transparent),
                    center = Offset(w * (0.20f + 0.24f * driftA), h * (0.22f + 0.14f * driftB)),
                    radius = w * 0.92f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(secondaryOrb.copy(alpha = 0.56f), Color.Transparent),
                    center = Offset(w * (0.82f - 0.26f * driftA), h * (0.46f + 0.18f * driftA)),
                    radius = w * 0.96f,
                ),
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(tertiaryOrb.copy(alpha = 0.44f), Color.Transparent),
                    center = Offset(w * (0.35f + 0.30f * driftB), h * (0.84f - 0.14f * driftA)),
                    radius = w * 0.85f,
                ),
            )
        }

        // Soft brand veil so dark berry-navy ink stays effortlessly legible
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x9EFEEFE6),
                            Color(0x78FCE9EF),
                            Color(0xB8F0EAF8),
                            Color(0xE8FEF5EC),
                        ),
                    ),
                ),
        )
    }
}
