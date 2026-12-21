package com.musicwallah.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.musicwallah.core.common.Formatters
import com.musicwallah.core.model.HomeSection
import com.musicwallah.core.model.MediaKind
import com.musicwallah.core.model.MediaShelfItem
import com.musicwallah.core.model.Track

@Composable
fun SectionHeader(
    title: String,
    strapline: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        if (!strapline.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MwColors.BrandLavenderSoft.copy(alpha = 0.85f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.8f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = strapline.uppercase(),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.7.sp,
                    color = MwColors.BrandLavenderDeep,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MwColors.BrandInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun HomeSectionCarousel(
    section: HomeSection,
    onItemClick: (MediaShelfItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = section.title, strapline = section.strapline)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(section.items, key = { "${section.id}_${it.id}" }) { item ->
                ShelfCard(item = item, onClick = { onItemClick(item) })
            }
        }
    }
}

@Composable
fun ShelfCard(
    item: MediaShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isVideo = item.kind == MediaKind.VIDEO || item.kind == MediaKind.LIVE_STATION
    val cardWidth = if (isVideo) 228.dp else 154.dp
    val ratio = if (isVideo) 16f / 9f else 1f
    val artShape = RoundedCornerShape(20.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "shelfCardScale",
    )

    Column(
        modifier = modifier
            .width(cardWidth)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .shadow(
                    elevation = 14.dp,
                    shape = artShape,
                    ambientColor = MwColors.BrandInk.copy(alpha = 0.14f),
                    spotColor = MwColors.BrandLavenderDeep.copy(alpha = 0.18f),
                )
                .clip(artShape)
                .background(MwColors.SurfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            if (!item.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = item.thumbnailUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MwColors.BrandLavenderDeep,
                    modifier = Modifier.size(38.dp),
                )
            }
            // Crystalline glass edge rim around every album card
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(
                        width = 1.25.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = 0.72f),
                                Color.Transparent,
                                MwColors.BrandPink.copy(alpha = 0.30f),
                            ),
                        ),
                        shape = artShape,
                    ),
            )
            if (item.isLive || item.kind == MediaKind.LIVE_STATION) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MwColors.LiveBadge.copy(alpha = 0.92f))
                        .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "LIVE",
                        fontSize = 9.5.sp,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = MwColors.BrandInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MwColors.BrandInkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun TrackRow(
    track: Track,
    isActive: Boolean = false,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "trackRowScale",
    )
    val rowShape = RoundedCornerShape(18.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (isActive) {
                    Modifier.liquidGlass(
                        shape = rowShape,
                        cornerRadius = 18.dp,
                        tint = Color(0xDCFCE9EF),
                        bottomTint = Color(0xD4F0EAF8),
                        accentHighlight = MwColors.BrandPinkDeep,
                        elevation = 8.dp,
                        borderWidth = 1.1.dp,
                        sheenAlpha = 0.72f,
                    )
                } else {
                    Modifier.clip(rowShape)
                },
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .shadow(
                    elevation = 7.dp,
                    shape = RoundedCornerShape(14.dp),
                    ambientColor = MwColors.BrandInk.copy(alpha = 0.12f),
                    spotColor = MwColors.BrandLavenderDeep.copy(alpha = 0.14f),
                )
                .clip(RoundedCornerShape(14.dp))
                .background(MwColors.SurfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            if (!track.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.thumbnailUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                Icon(Icons.Rounded.MusicNote, null, tint = MwColors.BrandLavenderDeep)
            }
            if (isActive) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color(0xA8252A45)),
                    contentAlignment = Alignment.Center,
                ) {
                    LiveMiniBars(
                        isPlaying = true,
                        color = Color.White,
                        modifier = Modifier.size(width = 18.dp, height = 16.dp),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (isActive) MwColors.BrandPinkDeep else MwColors.BrandInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(track.artistDisplay)
                    if (track.durationMs > 0L) {
                        append(" • ")
                        append(Formatters.formatDuration(track.durationMs))
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MwColors.BrandInkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun ShimmerFeedPlaceholder(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val shift by transition.animateFloat(
        initialValue = -300f,
        targetValue = 980f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerShift",
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            Color(0xB8FCE9EF),
            Color(0xD8FFFBF6),
            Color(0xB8F0EAF8),
            Color(0xB8FCE9EF),
        ),
        start = Offset(shift, 0f),
        end = Offset(shift + 320f, 180f),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Hero card placeholder
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(brush),
        )
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .width(168.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(brush),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .size(146.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(brush),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ErrorRetryCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidGlassCard(
        cornerRadius = 26.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MwColors.BrandInkSecondary,
            )
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentCrimson),
                shape = RoundedCornerShape(999.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry")
            }
        }
    }
}
