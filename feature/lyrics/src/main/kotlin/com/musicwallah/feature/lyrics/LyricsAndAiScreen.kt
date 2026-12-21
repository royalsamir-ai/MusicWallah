package com.musicwallah.feature.lyrics

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicwallah.core.model.LyricsSourceId
import com.musicwallah.core.ui.LiquidGlassCard
import com.musicwallah.core.ui.LiquidGlassChip
import com.musicwallah.core.ui.LiquidGlassPillButton
import com.musicwallah.core.ui.LocalGlassBottomPadding
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.liquidGlass
import kotlin.math.abs

@Composable
fun LyricsAndAiScreen(
    viewModel: LyricsViewModel = hiltViewModel(),
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    val lrcPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importCustomLrc)
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(viewModel::analyzeImageForVibe)
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.recognizeSongNow()
    }

    val lines = ui.lyrics?.lines.orEmpty()
    val activeIdx = lines.indexOfLast { it.timeMs <= playback.positionMs }.coerceAtLeast(0)

    LaunchedEffect(activeIdx) {
        if (lines.isNotEmpty()) {
            listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(top = 12.dp),
    ) {
        // Glass Header Bar with circular Liquid Glass action orbs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Lyrics & AI", style = MaterialTheme.typography.headlineMedium, color = MwColors.BrandInk)
                Text(
                    playback.currentTrack?.title ?: "8-SOURCE KARAOKE • GHOST DJ • VIBE AI",
                    style = MaterialTheme.typography.labelMedium,
                    color = MwColors.BrandLavenderDeep,
                    maxLines = 1,
                )
            }
            LiquidGlassPillButton(onClick = { lrcPicker.launch(arrayOf("*/*")) }, size = 40.dp) {
                Icon(Icons.Rounded.UploadFile, "Import .lrc", tint = MwColors.BrandInk, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(7.dp))
            LiquidGlassPillButton(onClick = viewModel::shareLyricCard, size = 40.dp) {
                Icon(Icons.Rounded.Share, "Share Lyric Card", tint = MwColors.BrandInk, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(7.dp))
            LiquidGlassPillButton(
                onClick = viewModel::exportVerticalReelMp4,
                size = 40.dp,
                accentHighlight = MwColors.BrandPinkDeep,
            ) {
                Icon(Icons.Rounded.Movie, "Export 9:16 Reel MP4", tint = MwColors.BrandPinkDeep, modifier = Modifier.size(19.dp))
            }
        }

        Spacer(Modifier.height(6.dp))

        // 8-Source Liquid Glass Lyrics Switcher + Romanize + Translate
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                LiquidGlassChip(
                    label = "Romanize (12x)",
                    selected = ui.showRomanized,
                    onClick = viewModel::toggleRomanized,
                    selectedPrimary = MwColors.BrandLavenderDeep,
                    selectedSecondary = MwColors.BrandPinkDeep,
                )
            }
            item {
                LiquidGlassChip(
                    label = "Translate",
                    icon = Icons.Rounded.Translate,
                    selected = ui.showTranslated,
                    onClick = viewModel::toggleTranslation,
                )
            }
            items(LyricsSourceId.entries.filter { it != LyricsSourceId.CUSTOM_LOCAL }) { src ->
                LiquidGlassChip(
                    label = src.displayName,
                    selected = ui.lyrics?.source == src,
                    onClick = { viewModel.fetchLyrics(src) },
                )
            }
        }

        // On-Device AI Liquid Glass Controls Strip
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                LiquidGlassChip(
                    label = if (ui.isRecognizing) "Listening…" else "Identify Song",
                    icon = Icons.Rounded.GraphicEq,
                    selected = ui.isRecognizing,
                    onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                )
            }
            item {
                LiquidGlassChip(
                    label = "Image-to-Vibe",
                    icon = Icons.Rounded.Image,
                    selected = false,
                    onClick = { imagePicker.launch("image/*") },
                )
            }
            item {
                Row(
                    modifier = Modifier
                        .liquidGlass(shape = RoundedCornerShape(999.dp), cornerRadius = 999.dp, elevation = 6.dp)
                        .padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.RecordVoiceOver, null, tint = MwColors.BrandLavenderDeep, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Ghost DJ", color = MwColors.BrandInk, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                    Switch(
                        checked = ui.ghostDjEnabled,
                        onCheckedChange = viewModel::toggleGhostDj,
                        colors = SwitchDefaults.colors(checkedTrackColor = MwColors.BrandLavenderDeep, checkedThumbColor = Color.White),
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .liquidGlass(shape = RoundedCornerShape(999.dp), cornerRadius = 999.dp, elevation = 6.dp)
                        .padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = MwColors.BrandPinkDeep, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Skip AI Artists", color = MwColors.BrandInk, style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(4.dp))
                    Switch(
                        checked = ui.aiFilterEnabled,
                        onCheckedChange = viewModel::toggleAiArtistFilter,
                        colors = SwitchDefaults.colors(checkedTrackColor = MwColors.BrandPinkDeep, checkedThumbColor = Color.White),
                    )
                }
            }
        }

        ui.reelProgress?.let { p ->
            LinearProgressIndicator(
                progress = { p },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MwColors.BrandPinkDeep,
                trackColor = MwColors.BrandLavenderSoft,
            )
        }
        ui.statusMessage?.let { msg ->
            Text(
                msg,
                color = MwColors.BrandLavenderDeep,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        if (ui.tasteSummary.isNotBlank() && lines.isEmpty()) {
            LiquidGlassCard(
                cornerRadius = 22.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                Text(
                    ui.tasteSummary,
                    color = MwColors.BrandInkSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        if (ui.isLoading) {
            Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MwColors.BrandPinkDeep)
            }
        } else {
            // Apple Music Sing-grade Karaoke Glow with Radiant Active Pill & Distance Depth Blur
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(lines, key = { idx, l -> "${idx}_${l.timeMs}" }) { idx, line ->
                    val distance = abs(idx - activeIdx)
                    val isActive = distance == 0
                    val scale by animateFloatAsState(
                        targetValue = if (isActive) 1.03f else 0.96f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
                        label = "lyricScale",
                    )
                    val alpha = when {
                        isActive -> 1f
                        distance == 1 -> 0.64f
                        distance == 2 -> 0.40f
                        else -> 0.22f
                    }
                    val blurDp = when {
                        isActive -> 0.dp
                        distance == 1 -> 0.7.dp
                        distance == 2 -> 1.8.dp
                        else -> 3.dp
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .then(
                                if (isActive) {
                                    Modifier
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(
                                                    Color(0xD8FFFBF6),
                                                    Color(0xCCFCE9EF),
                                                    Color(0xCCF0EAF8),
                                                ),
                                            ),
                                        )
                                        .border(
                                            1.2.dp,
                                            Brush.linearGradient(
                                                listOf(Color.White.copy(alpha = 0.9f), MwColors.BrandPink.copy(alpha = 0.45f)),
                                            ),
                                            RoundedCornerShape(22.dp),
                                        )
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                } else {
                                    Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                },
                            )
                            .alpha(alpha)
                            .blur(blurDp)
                            .clickable { viewModel.seekToLine(line.timeMs) },
                    ) {
                        Text(
                            text = line.text,
                            fontSize = if (isActive) 25.sp else 20.sp,
                            lineHeight = if (isActive) 33.sp else 26.sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                            letterSpacing = if (isActive) (-0.4).sp else 0.sp,
                            color = if (isActive) MwColors.BrandInk else MwColors.BrandInkSecondary,
                        )
                        if (ui.showRomanized && !line.romanizedText.isNullOrBlank() && line.romanizedText != line.text) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = line.romanizedText.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MwColors.BrandPinkDeep,
                            )
                        }
                        if (ui.showTranslated && !line.translatedText.isNullOrBlank()) {
                            Text(
                                text = line.translatedText.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MwColors.BrandLavenderDeep,
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(LocalGlassBottomPadding.current)) }
            }
        }
    }
}
