package com.musicwallah.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.musicwallah.core.model.Track
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Snapshot of an active thumbnail flying along a curved arc to the Download Box icon.
 */
data class FlyingDownloadItem(
    val id: Long,
    val imageUrl: String?,
    val startOffset: Offset,
    val endOffset: Offset,
)

/**
 * App-wide coordinator connecting:
 *  - Fly-to-Download thumbnail curved Bézier arc flights from any card/screen
 *  - Vault/Download Box icon target coordinates & spring impact bounce
 *  - Glowing progress ring & emerald "Done ✓" glow in both Tab Bar and Dynamic Island
 *  - Shared-element origin card rect capture for morphing transitions into Now Playing
 */
@Stable
class DownloadMotionCoordinator {
    var targetCenterInRoot by mutableStateOf(Offset.Unspecified)
    var bouncePulseCount by mutableIntStateOf(0)
        private set
    var activeDownloadCount by mutableIntStateOf(0)
    var activeDownloadProgress by mutableFloatStateOf(0f)
    var activeDownloadTitle by mutableStateOf<String?>(null)
    var completedTrackTitle by mutableStateOf<String?>(null)
    var morphOriginCenter by mutableStateOf(Offset.Unspecified)
    var onRequestDownload: ((Track) -> Unit)? = null
    var onImpactFeedback: (() -> Unit)? = null
    var onLaunchFeedback: (() -> Unit)? = null

    val flights = mutableStateListOf<FlyingDownloadItem>()
    private var nextFlightId = 1L

    fun triggerDownloadWithFly(track: Track, startCenterInRoot: Offset) {
        onRequestDownload?.invoke(track)
        onLaunchFeedback?.invoke()

        val end = targetCenterInRoot
        if (startCenterInRoot != Offset.Unspecified && end != Offset.Unspecified) {
            flights += FlyingDownloadItem(
                id = nextFlightId++,
                imageUrl = track.thumbnailUrl ?: track.bestArtwork,
                startOffset = startCenterInRoot,
                endOffset = end,
            )
        } else {
            // Even without a measured origin, still bounce the Download Box softly
            bouncePulseCount++
        }
    }

    internal fun onFlightLanded(id: Long) {
        flights.removeAll { it.id == id }
        bouncePulseCount++
        onImpactFeedback?.invoke()
    }
}

val LocalDownloadMotion = compositionLocalOf<DownloadMotionCoordinator?> { null }

/**
 * Renders every in-flight mini thumbnail arcing smoothly via quadratic Bézier physics
 * straight into the Download Box / Vault tab icon.
 */
@Composable
fun DownloadFlyOverlay(
    coordinator: DownloadMotionCoordinator,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        coordinator.flights.forEach { item ->
            androidx.compose.runtime.key(item.id) {
                FlyingThumbnailArc(
                    item = item,
                    onLanded = { coordinator.onFlightLanded(item.id) },
                )
            }
        }
    }
}

@Composable
private fun FlyingThumbnailArc(
    item: FlyingDownloadItem,
    onLanded: () -> Unit,
) {
    val density = LocalDensity.current
    val progress = remember { Animatable(0f) }

    LaunchedEffect(item.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 640, easing = FastOutSlowInEasing),
        )
        onLanded()
    }

    val t = progress.value
    val inv = 1f - t

    // Elevated quadratic Bézier control point creates an organic upward toss arc
    val controlX = (item.startOffset.x + item.endOffset.x) * 0.5f +
        ((item.endOffset.x - item.startOffset.x) * 0.14f)
    val arcLiftPx = with(density) { 150.dp.toPx() }
    val controlY = min(item.startOffset.y, item.endOffset.y) - arcLiftPx

    val x = inv * inv * item.startOffset.x + 2f * inv * t * controlX + t * t * item.endOffset.x
    val y = inv * inv * item.startOffset.y + 2f * inv * t * controlY + t * t * item.endOffset.y

    val thumbSize = 54.dp
    val halfPx = with(density) { (thumbSize / 2f).toPx() }
    val scale = 1f - 0.64f * t
    val rotation = 16f * t
    val alpha = if (t > 0.88f) (1f - (t - 0.88f) / 0.12f).coerceIn(0f, 1f) else 1f

    Box(
        modifier = Modifier
            .offset { IntOffset((x - halfPx).roundToInt(), (y - halfPx).roundToInt()) }
            .size(thumbSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationZ = rotation
                this.alpha = alpha
            }
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = MwColors.Accent.copy(alpha = 0.65f),
                spotColor = MwColors.Accent.copy(alpha = 0.72f),
            )
            .clip(RoundedCornerShape(16.dp))
            .background(MwColors.SurfaceElevated)
            .border(1.5.dp, MwColors.Accent, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (!item.imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = item.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MwColors.Accent)
        }
    }
}

/**
 * Helper spring scale pulse state for the Vault/Download Box icon on impact.
 */
@Composable
fun rememberDownloadBoxBounce(pulseCount: Int): Float {
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pulseCount) {
        if (pulseCount > 0) {
            scale.snapTo(0.84f)
            scale.animateTo(
                targetValue = 1.24f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessHigh,
                ),
            )
            scale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
    }
    return scale.value
}
