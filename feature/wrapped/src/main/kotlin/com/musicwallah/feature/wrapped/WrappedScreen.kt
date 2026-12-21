package com.musicwallah.feature.wrapped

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicwallah.core.ui.MwColors

@Composable
fun WrappedScreen(
    viewModel: WrappedViewModel = hiltViewModel(),
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val s = ui.summary

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MwColors.Obsidian),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Wrapped & Receipts", style = MaterialTheme.typography.headlineMedium, color = MwColors.TextPrimary)
            Text("Your Private Listening Calendar & Highlights", style = MaterialTheme.typography.labelMedium, color = MwColors.AccentGold)
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = ui.selectedDays == 30,
                    onClick = { viewModel.load(30, "Monthly Recap") },
                    label = { Text("Monthly") },
                    border = null,
                )
                FilterChip(
                    selected = ui.selectedDays == 365,
                    onClick = { viewModel.load(365, "Wrapped 2026") },
                    label = { Text("Annual Wrapped") },
                    border = null,
                )
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = viewModel::shareReceipt,
                    colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentCrimson),
                ) {
                    Icon(Icons.Rounded.ReceiptLong, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Receipt PNG")
                }
            }
        }

        if (s != null) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatCard("MINUTES", "${s.totalMinutes}", Modifier.weight(1f))
                    StatCard("PLAYS", "${s.totalPlays}", Modifier.weight(1f))
                    StatCard("STREAK", "${s.streakDays}d", Modifier.weight(1f))
                }
            }

            // Active Listening Calendar Heatmap
            item {
                Surface(color = MwColors.Surface, shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Activity Heatmap (Peak Hour: ${s.peakHour}:00)", color = MwColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                        val values = s.activeDayCounts.entries.sortedBy { it.key }.takeLast(28)
                        if (values.isEmpty()) {
                            Text("Start playing tracks to populate your calendar.", color = MwColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(values) { (_, count) ->
                                    val alpha = (count / 10f).coerceIn(0.2f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .background(MwColors.AccentCrimson.copy(alpha = alpha), RoundedCornerShape(5.dp)),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Surface(color = MwColors.Surface, shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Top Tracks", color = MwColors.AccentGold, style = MaterialTheme.typography.titleMedium)
                        s.topTracks.forEachIndexed { idx, (name, count) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${idx + 1}. $name", color = MwColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1)
                                Text("x$count", color = MwColors.AccentGold, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                Surface(color = MwColors.Surface, shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Top Artists", color = MwColors.AccentCrimson, style = MaterialTheme.typography.titleMedium)
                        s.topArtists.forEach { (artist, count) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(artist, color = MwColors.TextPrimary, modifier = Modifier.weight(1f), maxLines = 1)
                                Text("$count plays", color = MwColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(color = MwColors.SurfaceElevated, shape = RoundedCornerShape(14.dp), modifier = modifier) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = MwColors.AccentGold, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MwColors.TextSecondary)
        }
    }
}
