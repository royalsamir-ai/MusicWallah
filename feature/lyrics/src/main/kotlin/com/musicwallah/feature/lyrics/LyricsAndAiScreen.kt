package com.musicwallah.feature.lyrics

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicwallah.core.model.LyricsSourceId
import com.musicwallah.core.ui.MwColors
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
            .background(MwColors.Obsidian)
            .padding(top = 12.dp),
    ) {
        // Header actions: Share Card, 9:16 Reel, Import .lrc, Recognize Song, Image-to-Vibe
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Lyrics & AI", style = MaterialTheme.typography.headlineMedium, color = MwColors.TextPrimary)
                Text(
                    playback.currentTrack?.title ?: "8-Source Karaoke • Ghost DJ • Vibe AI",
                    style = MaterialTheme.typography.labelMedium,
                    color = MwColors.AccentGold,
                    maxLines = 1,
                )
            }
            IconButton(onClick = { lrcPicker.launch(arrayOf("*/*")) }) {
                Icon(Icons.Rounded.UploadFile, "Import .lrc", tint = MwColors.TextPrimary)
            }
            IconButton(onClick = viewModel::shareLyricCard) {
                Icon(Icons.Rounded.Share, "Share Lyric Card", tint = MwColors.TextPrimary)
            }
            IconButton(onClick = viewModel::exportVerticalReelMp4) {
                Icon(Icons.Rounded.Movie, "Export 9:16 Reel MP4", tint = MwColors.AccentGold)
            }
        }

        // 8-Source Lyrics Switcher + Romanize + Translate
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = ui.showRomanized,
                    onClick = viewModel::toggleRomanized,
                    label = { Text("Romanize (12x)") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MwColors.AccentGold, selectedLabelColor = Color.White),
                    border = null,
                )
            }
            item {
                FilterChip(
                    selected = ui.showTranslated,
                    onClick = viewModel::toggleTranslation,
                    leadingIcon = { Icon(Icons.Rounded.Translate, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Translate") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MwColors.AccentCrimson, selectedLabelColor = Color.White),
                    border = null,
                )
            }
            items(LyricsSourceId.entries.filter { it != LyricsSourceId.CUSTOM_LOCAL }) { src ->
                FilterChip(
                    selected = ui.lyrics?.source == src,
                    onClick = { viewModel.fetchLyrics(src) },
                    label = { Text(src.displayName) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MwColors.BrandBlush,
                        selectedLabelColor = MwColors.AccentCrimson,
                        containerColor = MwColors.SurfaceElevated,
                        labelColor = MwColors.TextSecondary,
                    ),
                    border = null,
                )
            }
        }

        // On-Device AI Strip (Shazam, Image-to-Vibe, Ghost DJ, AiSList)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Button(
                    onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    colors = ButtonDefaults.buttonColors(containerColor = MwColors.SurfaceElevated),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = MwColors.AccentCrimson, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (ui.isRecognizing) "Listening…" else "Identify Song", color = MwColors.TextPrimary)
                }
            }
            item {
                Button(
                    onClick = { imagePicker.launch("image/*") },
                    colors = ButtonDefaults.buttonColors(containerColor = MwColors.SurfaceElevated),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Image, null, tint = MwColors.AccentGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Image-to-Vibe", color = MwColors.TextPrimary)
                }
            }
            item {
                Surface(color = MwColors.SurfaceElevated, shape = RoundedCornerShape(14.dp)) {
                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.RecordVoiceOver, null, tint = MwColors.AccentGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ghost DJ", color = MwColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(4.dp))
                        Switch(checked = ui.ghostDjEnabled, onCheckedChange = viewModel::toggleGhostDj)
                    }
                }
            }
            item {
                Surface(color = MwColors.SurfaceElevated, shape = RoundedCornerShape(14.dp)) {
                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = MwColors.AccentCrimson, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Skip AI Artists", color = MwColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.width(4.dp))
                        Switch(checked = ui.aiFilterEnabled, onCheckedChange = viewModel::toggleAiArtistFilter)
                    }
                }
            }
        }

        ui.reelProgress?.let { p ->
            LinearProgressIndicator(
                progress = { p },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                color = MwColors.AccentGold,
            )
        }
        ui.statusMessage?.let { msg ->
            Text(
                msg,
                color = MwColors.AccentGold,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        if (ui.tasteSummary.isNotBlank() && lines.isEmpty()) {
            Surface(
                color = MwColors.Surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                Text(ui.tasteSummary, color = MwColors.TextSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(14.dp))
            }
        }

        if (ui.isLoading) {
            Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = MwColors.AccentCrimson)
            }
        } else {
            // Apple Music-style Karaoke Glow with Distance Depth Blur
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(lines, key = { idx, l -> "${idx}_${l.timeMs}" }) { idx, line ->
                    val distance = abs(idx - activeIdx)
                    val isActive = distance == 0
                    val scale by animateFloatAsState(if (isActive) 1.04f else 0.96f, label = "lyricScale")
                    val alpha = when {
                        isActive -> 1f
                        distance == 1 -> 0.62f
                        distance == 2 -> 0.38f
                        else -> 0.22f
                    }
                    val blurDp = when {
                        isActive -> 0.dp
                        distance == 1 -> 0.6.dp
                        distance == 2 -> 1.8.dp
                        else -> 3.dp
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .alpha(alpha)
                            .blur(blurDp)
                            .clickable { viewModel.seekToLine(line.timeMs) },
                    ) {
                        Text(
                            text = line.text,
                            fontSize = if (isActive) 26.sp else 20.sp,
                            lineHeight = if (isActive) 34.sp else 26.sp,
                            fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isActive) MwColors.BrandInk else MwColors.BrandInkSecondary,
                        )
                        if (ui.showRomanized && !line.romanizedText.isNullOrBlank() && line.romanizedText != line.text) {
                            Text(
                                text = line.romanizedText.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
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
                item { Spacer(Modifier.height(com.musicwallah.core.ui.LocalGlassBottomPadding.current)) }
            }
        }
    }
}
