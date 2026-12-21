package com.musicwallah.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.musicwallah.core.player.PlaybackUiState

/**
 * Floating glossy OLED dark Liquid Glass MiniPlayer capsule.
 * Reports its center coordinate on tap so Now Playing morphs straight out of this pill.
 */
@Composable
fun MiniPlayer(
    state: PlaybackUiState,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    val downloadMotion = LocalDownloadMotion.current
    val tapFeedback = rememberTapFeedback()
    val interaction = remember { MutableInteractionSource() }
    var pillCenter by remember { mutableStateOf(Offset.Unspecified) }
    val pillShape = RoundedCornerShape(22.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                pillCenter = Offset(p.x + coords.size.width / 2f, p.y + coords.size.height / 2f)
            }
            .pressScale(interaction, pressedScale = 0.96f)
            .liquidGlass(
                shape = pillShape,
                cornerRadius = 22.dp,
                tint = Color(0xDC1C1C1E),
                bottomTint = Color(0xEE121214),
                accentHighlight = MwColors.Accent,
                elevation = 20.dp,
                borderWidth = 1.dp,
                sheenAlpha = 0.14f,
                ambientShadowAlpha = 0.65f,
            )
            .spotlightCard(cornerRadius = 22.dp)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    tapFeedback()
                    if (pillCenter != Offset.Unspecified) {
                        downloadMotion?.morphOriginCenter = pillCenter
                    }
                    onOpenNowPlaying()
                },
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(elevation = 8.dp, shape = RoundedCornerShape(14.dp), ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MwColors.CardElevated),
                ) {
                    AsyncImage(
                        model = track.thumbnailUrl ?: track.bestArtwork,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MwColors.InkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (state.isPlaying) {
                            Spacer(modifier = Modifier.width(6.dp))
                            LiveMiniBars(
                                isPlaying = true,
                                color = MwColors.Accent,
                                modifier = Modifier.size(width = 12.dp, height = 11.dp),
                            )
                        }
                    }
                    Text(
                        text = track.artistDisplay,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MwColors.InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = {
                        tapFeedback()
                        onTogglePlayPause()
                    },
                ) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MwColors.Accent,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play or pause",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                IconButton(
                    onClick = {
                        tapFeedback()
                        onSkipNext()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = MwColors.InkSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            // Sleek single-accent liquid progress hairline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 5.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.12f)),
            ) {
                val frac = state.progress.coerceIn(0f, 1f)
                if (frac > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(frac)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MwColors.Accent),
                    )
                }
            }
        }
    }
}
