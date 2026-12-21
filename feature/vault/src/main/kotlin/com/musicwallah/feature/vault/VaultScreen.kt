package com.musicwallah.feature.vault

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicwallah.core.model.AlternateVersionType
import com.musicwallah.core.model.DownloadStatus
import com.musicwallah.core.model.ExportFormat
import com.musicwallah.core.ui.LiquidGlassCard
import com.musicwallah.core.ui.LiquidGlassChip
import com.musicwallah.core.ui.LocalDownloadMotion
import com.musicwallah.core.ui.LocalGlassBottomPadding
import com.musicwallah.core.ui.MwColors

@Composable
fun VaultScreen(
    viewModel: VaultViewModel = hiltViewModel(),
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloadMotion = LocalDownloadMotion.current

    val capMb = (ui.cacheCapGb * 1024f).coerceAtLeast(1024f)
    val usedFraction = (ui.usedMb / capMb).coerceIn(0f, 1f)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = LocalGlassBottomPadding.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text("Offline Vault", style = MaterialTheme.typography.headlineMedium, color = MwColors.BrandInk)
            Text(
                "WI-FI AUTO-DOWNLOAD • BULK QUEUE • POWER TOOLS",
                style = MaterialTheme.typography.labelMedium,
                color = MwColors.BrandLavenderDeep,
            )
            ui.statusMessage?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = MwColors.BrandPinkDeep, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        }

        // Predictive Wi-Fi Auto-Downloader + Visual Smart Cache Meter
        item {
            LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MwColors.BrandLavenderSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Wifi, null, tint = MwColors.BrandLavenderDeep, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Zero-Data Wi-Fi Auto-Download", color = MwColors.BrandInk, style = MaterialTheme.typography.titleMedium)
                            Text("Pre-downloads nightly Daily Mix (${ui.dailyMix.size} songs) on Wi-Fi only", color = MwColors.BrandInkSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(
                            checked = ui.zeroDataWifiEnabled,
                            onCheckedChange = viewModel::toggleZeroDataWifi,
                            colors = SwitchDefaults.colors(checkedTrackColor = MwColors.BrandPinkDeep, checkedThumbColor = Color.White),
                        )
                    }

                    // Gradient Smart Cache Capacity Bar
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Smart Cache Usage", color = MwColors.BrandInkSecondary, style = MaterialTheme.typography.labelLarge)
                            Text("${ui.usedMb} MB / ${ui.cacheCapGb} GB", color = MwColors.BrandLavenderDeep, style = MaterialTheme.typography.labelLarge)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(MwColors.BrandInk.copy(alpha = 0.08f)),
                        ) {
                            if (usedFraction > 0.005f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(usedFraction.coerceAtLeast(0.03f))
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Brush.horizontalGradient(listOf(MwColors.BrandPinkDeep, MwColors.BrandLavenderDeep))),
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(16, 32).forEach { gb ->
                            LiquidGlassChip(
                                label = "$gb GB Cap",
                                selected = ui.cacheCapGb == gb,
                                onClick = { viewModel.setCacheCapGb(gb) },
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                viewModel.downloadCurrentTrack()
                                downloadMotion?.onImpactFeedback?.invoke()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MwColors.Accent),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Save Current", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = viewModel::downloadDailyMixBulk,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Bulk Daily Mix", color = MwColors.BrandLavenderDeep, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Anti-Corporate Power Tools
        item {
            LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Power Tools", style = MaterialTheme.typography.titleMedium, color = MwColors.BrandInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = viewModel::jumpToHookChorus,
                            colors = ButtonDefaults.buttonColors(containerColor = MwColors.BrandButterSoft),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Bolt, null, tint = MwColors.BrandHoney, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Jump to Hook", color = MwColors.BrandInk, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = viewModel::runTrueFisherYatesShuffle,
                            colors = ButtonDefaults.buttonColors(containerColor = MwColors.BrandBlush),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Shuffle, null, tint = MwColors.BrandPinkDeep, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("True Shuffle", color = MwColors.BrandInk, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Underground \"Hidden Gems\" Filter", color = MwColors.BrandInk, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = ui.hiddenGemsOnly,
                            onCheckedChange = viewModel::toggleHiddenGems,
                            colors = SwitchDefaults.colors(checkedTrackColor = MwColors.BrandLavenderDeep, checkedThumbColor = Color.White),
                        )
                    }
                    Text("One-Tap Alternate Version Switcher", style = MaterialTheme.typography.bodyMedium, color = MwColors.BrandInkSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AlternateVersionType.entries) { alt ->
                            LiquidGlassChip(
                                label = alt.label,
                                selected = false,
                                onClick = { viewModel.switchAlternateVersion(alt) },
                            )
                        }
                    }
                }
            }
        }

        item {
            Text("Download Queue (${downloads.size})", style = MaterialTheme.typography.titleLarge, color = MwColors.BrandInk)
        }

        items(downloads, key = { it.trackId }) { task ->
            LiquidGlassCard(cornerRadius = 20.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(task.title, color = MwColors.BrandInk, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text("${task.artist} • ${task.status.name}", color = MwColors.BrandInkSecondary, style = MaterialTheme.typography.labelMedium)
                        }
                        if (task.status == DownloadStatus.DOWNLOADING) {
                            IconButton(onClick = { viewModel.pause(task.trackId) }) { Icon(Icons.Rounded.Pause, "Pause", tint = MwColors.BrandInk) }
                        } else if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED) {
                            IconButton(onClick = { viewModel.resume(task.trackId) }) { Icon(Icons.Rounded.PlayArrow, "Resume", tint = MwColors.BrandLavenderDeep) }
                        }
                        IconButton(onClick = { viewModel.remove(task.trackId) }) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = MwColors.BrandInkMuted) }
                    }
                    if (task.status == DownloadStatus.DOWNLOADING) {
                        LinearProgressIndicator(
                            progress = { task.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(999.dp)),
                            color = MwColors.BrandPinkDeep,
                            trackColor = MwColors.BrandLavenderSoft,
                        )
                    }
                    if (task.status == DownloadStatus.COMPLETED) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(ExportFormat.entries) { fmt ->
                                TextButton(onClick = { viewModel.exportTrack(task.trackId, fmt) }) {
                                    Text("Export .${fmt.extension}", color = MwColors.BrandLavenderDeep, fontWeight = FontWeight.Bold)
                                }
                            }
                            item {
                                TextButton(onClick = { viewModel.cutRingtoneFromCurrent(task, setAsDefault = true) }) {
                                    Icon(Icons.Rounded.ContentCut, null, tint = MwColors.BrandPinkDeep, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ringtone", color = MwColors.BrandPinkDeep, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
