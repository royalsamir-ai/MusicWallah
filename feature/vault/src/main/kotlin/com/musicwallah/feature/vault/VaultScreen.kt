package com.musicwallah.feature.vault

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicwallah.core.model.AlternateVersionType
import com.musicwallah.core.model.DownloadStatus
import com.musicwallah.core.model.ExportFormat
import com.musicwallah.core.ui.MwColors

@Composable
fun VaultScreen(
    viewModel: VaultViewModel = hiltViewModel(),
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MwColors.Obsidian),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Offline Vault", style = MaterialTheme.typography.headlineMedium, color = MwColors.TextPrimary)
            Text(
                "Zero-Data Wi-Fi Auto-Download • Parallel Bulk • Power Tools",
                style = MaterialTheme.typography.labelMedium,
                color = MwColors.AccentGold,
            )
            ui.statusMessage?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = MwColors.AccentGold, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Predictive Wi-Fi Auto-Downloader + Smart Cache Cap
        item {
            Surface(color = MwColors.Surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MwColors.BrandBorder)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Wifi, null, tint = MwColors.AccentGold)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Zero-Data Wi-Fi Auto-Download", color = MwColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                            Text("Pre-downloads nightly Daily Mix (${ui.dailyMix.size} songs) on Wi-Fi only", color = MwColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(checked = ui.zeroDataWifiEnabled, onCheckedChange = viewModel::toggleZeroDataWifi)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Smart Cache:", color = MwColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        listOf(16, 32).forEach { gb ->
                            FilterChip(
                                selected = ui.cacheCapGb == gb,
                                onClick = { viewModel.setCacheCapGb(gb) },
                                label = { Text("${gb} GB") },
                                border = null,
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text("${ui.usedMb} MB used", color = MwColors.AccentGold, style = MaterialTheme.typography.labelLarge)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = viewModel::downloadCurrentTrack,
                            colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentCrimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save Current")
                        }
                        OutlinedButton(
                            onClick = viewModel::downloadDailyMixBulk,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Bulk Daily Mix", color = MwColors.AccentGold)
                        }
                    }
                }
            }
        }

        // Anti-Corporate Power Tools
        item {
            Surface(color = MwColors.Surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MwColors.BrandBorder)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Anti-Corporate Power Tools", style = MaterialTheme.typography.titleMedium, color = MwColors.TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = viewModel::jumpToHookChorus,
                            colors = ButtonDefaults.buttonColors(containerColor = MwColors.SurfaceElevated),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Bolt, null, tint = MwColors.AccentGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Jump to Hook", color = MwColors.TextPrimary)
                        }
                        Button(
                            onClick = viewModel::runTrueFisherYatesShuffle,
                            colors = ButtonDefaults.buttonColors(containerColor = MwColors.SurfaceElevated),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Shuffle, null, tint = MwColors.AccentCrimson, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("True Shuffle", color = MwColors.TextPrimary)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Underground \"Hidden Gems\" Filter", color = MwColors.TextPrimary, modifier = Modifier.weight(1f))
                        Switch(checked = ui.hiddenGemsOnly, onCheckedChange = viewModel::toggleHiddenGems)
                    }
                    Text("One-Tap Alternate Version Switcher", style = MaterialTheme.typography.bodyMedium, color = MwColors.TextSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AlternateVersionType.entries) { alt ->
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.switchAlternateVersion(alt) },
                                label = { Text(alt.label) },
                                border = null,
                            )
                        }
                    }
                }
            }
        }

        item {
            Text("Download Queue (${downloads.size})", style = MaterialTheme.typography.titleMedium, color = MwColors.TextPrimary)
        }

        items(downloads, key = { it.trackId }) { task ->
            Surface(color = MwColors.Surface, shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(task.title, color = MwColors.TextPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text("${task.artist} • ${task.status.name}", color = MwColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
                        }
                        if (task.status == DownloadStatus.DOWNLOADING) {
                            IconButton(onClick = { viewModel.pause(task.trackId) }) { Icon(Icons.Rounded.Pause, "Pause", tint = MwColors.TextPrimary) }
                        } else if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED) {
                            IconButton(onClick = { viewModel.resume(task.trackId) }) { Icon(Icons.Rounded.PlayArrow, "Resume", tint = MwColors.AccentGold) }
                        }
                        IconButton(onClick = { viewModel.remove(task.trackId) }) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = MwColors.TextMuted) }
                    }
                    if (task.status == DownloadStatus.DOWNLOADING) {
                        LinearProgressIndicator(progress = { task.progress }, modifier = Modifier.fillMaxWidth(), color = MwColors.AccentCrimson)
                    }
                    if (task.status == DownloadStatus.COMPLETED) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ExportFormat.entries) { fmt ->
                                TextButton(onClick = { viewModel.exportTrack(task.trackId, fmt) }) {
                                    Text("Export .${fmt.extension}", color = MwColors.AccentGold)
                                }
                            }
                            item {
                                TextButton(onClick = { viewModel.cutRingtoneFromCurrent(task, setAsDefault = true) }) {
                                    Icon(Icons.Rounded.ContentCut, null, tint = MwColors.AccentCrimson, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ringtone", color = MwColors.AccentCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
