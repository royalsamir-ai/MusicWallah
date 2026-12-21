package com.musicwallah.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
            Text(
                text = strapline.uppercase(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp,
                color = MwColors.Accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MwColors.InkPrimary,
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
    val cardWidth = if (isVideo) 232.dp else 156.dp
    val ratio = if (isVideo) 16f / 9f else 1f
    val artShape = RoundedCornerShape(20.dp)
    val tapFeedback = rememberTapFeedback()
    val downloadMotion = LocalDownloadMotion.current
    val interaction = remember { MutableInteractionSource() }
    var cardCenter by remember { mutableStateOf(Offset.Unspecified) }

    Column(
        modifier = modifier
            .width(cardWidth)
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                cardCenter = Offset(p.x + coords.size.width / 2f, p.y + coords.size.height / 2f)
            }
            .pressScale(interaction, pressedScale = 0.95f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    tapFeedback()
                    if (cardCenter != Offset.Unspecified) {
                        downloadMotion?.morphOriginCenter = cardCenter
                    }
                    onClick()
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .shadow(
                    elevation = 14.dp,
                    shape = artShape,
                    ambientColor = MwColors.BrandInk.copy(alpha = 0.14f),
                    spotColor = MwColors.BrandLavenderDeep.copy(alpha = 0.16f),
                )
                .clip(artShape)
                .background(MwColors.BrandBlush)
                .spotlightCard(cornerRadius = 20.dp, accentColor = MwColors.BrandPinkDeep),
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
                    tint = MwColors.InkMuted,
                    modifier = Modifier.size(38.dp),
                )
            }
            // Hairline edge sheen on every squircle cover
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.14f),
                        shape = artShape,
                    ),
            )
            // One-tap Download button firing the curved Fly-to-Download arc animation!
            val trackForDownload = item.toTrackOrNull()
            if (trackForDownload != null && !item.isLive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xB8252A45))
                        .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                        .clickable {
                            downloadMotion?.triggerDownloadWithFly(trackForDownload, cardCenter)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download track",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (item.isLive || item.kind == MediaKind.LIVE_STATION) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(MwColors.Accent)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(Color.White))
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
            fontWeight = FontWeight.SemiBold,
            color = MwColors.InkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MwColors.InkMuted,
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
    showDownloadAction: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tapFeedback = rememberTapFeedback()
    val downloadMotion = LocalDownloadMotion.current
    val interaction = remember { MutableInteractionSource() }
    var rowCenter by remember { mutableStateOf(Offset.Unspecified) }
    val rowShape = RoundedCornerShape(18.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 3.dp)
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                rowCenter = Offset(p.x + 36f, p.y + coords.size.height / 2f)
            }
            .pressScale(interaction, pressedScale = 0.96f)
            .then(
                if (isActive) {
                    Modifier.liquidGlass(
                        shape = rowShape,
                        cornerRadius = 18.dp,
                        tint = Color(0xE0FCE9EF),
                        bottomTint = Color(0xD8F0EAF8),
                        accentHighlight = MwColors.BrandPinkDeep,
                        elevation = 8.dp,
                        borderWidth = 1.15.dp,
                        sheenAlpha = 0.72f,
                    )
                } else {
                    Modifier
                        .clip(rowShape)
                        .background(Color(0xAAFFFBF6))
                        .border(1.dp, MwColors.BrandBorder.copy(alpha = 0.65f), rowShape)
                },
            )
            .spotlightCard(cornerRadius = 18.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    tapFeedback()
                    if (rowCenter != Offset.Unspecified) {
                        downloadMotion?.morphOriginCenter = rowCenter
                    }
                    onClick()
                },
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MwColors.CardElevated),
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
                Icon(Icons.Rounded.MusicNote, null, tint = MwColors.InkMuted)
            }
            if (isActive) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color(0xAA252A45)),
                    contentAlignment = Alignment.Center,
                ) {
                    LiveMiniBars(
                        isPlaying = true,
                        color = MwColors.BrandPink,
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
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isActive) MwColors.Accent else MwColors.InkPrimary,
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
                color = MwColors.InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            trailing()
        } else if (showDownloadAction && !track.isLive) {
            IconButton(
                onClick = {
                    downloadMotion?.triggerDownloadWithFly(track, rowCenter)
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Download",
                    tint = MwColors.InkSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun rememberOledShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "oledShimmer")
    val shift by transition.animateFloat(
        initialValue = -320f,
        targetValue = 1040f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "oledShimmerShift",
    )
    return Brush.linearGradient(
        colors = listOf(
            Color(0xC8FCE9EF),
            Color(0xE8FFFBF6),
            Color(0xC8F0EAF8),
            Color(0xC8FCE9EF),
        ),
        start = Offset(shift, 0f),
        end = Offset(shift + 300f, 180f),
    )
}

@Composable
fun ShimmerFeedPlaceholder(modifier: Modifier = Modifier) {
    val brush = rememberOledShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(brush),
        )
        // Bento skeleton row
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(82.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(brush),
                )
            }
        }
        repeat(2) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .width(160.dp)
                        .height(20.dp)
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

/**
 * Shimmering skeleton loader for Search, Lyrics, and queue lists (zero boring spinners!).
 */
@Composable
fun ListShimmerSkeleton(
    rowCount: Int = 7,
    modifier: Modifier = Modifier,
) {
    val brush = rememberOledShimmerBrush()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        repeat(rowCount) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(brush),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(brush),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(brush),
                    )
                }
            }
        }
    }
}

/**
 * Friendly, gently animated empty / offline state card replacing raw technical error strings.
 */
@Composable
fun FriendlyEmptyState(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Rounded.MusicNote,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val pulse = rememberInfiniteTransition(label = "emptyPulse")
    val ringScale by pulse.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
        label = "emptyRingScale",
    )
    val tapFeedback = rememberTapFeedback()
    val interaction = remember { MutableInteractionSource() }

    LiquidGlassCard(
        cornerRadius = 24.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(68.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .graphicsLayer {
                            scaleX = ringScale
                            scaleY = ringScale
                        }
                        .clip(CircleShape)
                        .background(MwColors.AccentSoft),
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MwColors.Accent,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MwColors.InkPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MwColors.InkSecondary,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = {
                        tapFeedback()
                        onAction()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MwColors.Accent),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.pressScale(interaction, pressedScale = 0.95f),
                    interactionSource = interaction,
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(actionLabel, fontWeight = FontWeight.Bold)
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
    val friendlySubtitle = if (message.length > 90 || message.contains("Exception") || message.contains("HTTP")) {
        "Looks like the connection hiccupped for a second. Check your internet and try again."
    } else {
        message
    }
    FriendlyEmptyState(
        title = "Signal slipped away",
        subtitle = friendlySubtitle,
        icon = Icons.Rounded.WifiOff,
        actionLabel = "Try Again",
        onAction = onRetry,
        modifier = modifier,
    )
}
