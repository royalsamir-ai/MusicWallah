package com.musicwallah.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicwallah.core.model.HomeSection
import com.musicwallah.core.ui.ErrorRetryCard
import com.musicwallah.core.ui.HomeSectionCarousel
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.SectionHeader
import com.musicwallah.core.ui.ShimmerFeedPlaceholder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenNowPlaying: () -> Unit,
    onOpenSearch: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showPasteDialog by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(MwColors.BrandBlush, MwColors.BrandCream, MwColors.BrandCream),
                    endY = 480f,
                ),
            ),
    ) {
        // Brand Header (Zero-login, Zero-ads, Official Bunny Mascot)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(com.musicwallah.core.ui.R.drawable.brand_mascot_logo),
                contentDescription = "Music Wallah mascot",
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MwColors.BrandCream),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Music Wallah",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MwColors.BrandInk,
                )
                Text(
                    text = "Lossless-grade • Ad-free • Pure Music",
                    style = MaterialTheme.typography.labelMedium,
                    color = MwColors.BrandLavenderDeep,
                )
            }
            IconButton(
                onClick = {
                    val clip = clipboard.getText()?.text.orEmpty()
                    urlInput = clip
                    showPasteDialog = true
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = "Paste URL to play",
                    tint = MwColors.TextPrimary,
                )
            }
            IconButton(onClick = { viewModel.refresh() }) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh feed",
                    tint = MwColors.TextPrimary,
                )
            }
        }

        // Discovery Tabs: For You, Moods, Charts, Podcasts, Live
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(DiscoveryTab.entries) { tab ->
                val selected = state.selectedTab == tab
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.selectTab(tab) },
                    label = {
                        Text(
                            text = tab.label,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MwColors.AccentCrimson,
                        selectedLabelColor = Color.White,
                        containerColor = MwColors.SurfaceElevated,
                        labelColor = MwColors.TextSecondary,
                    ),
                    border = null,
                    shape = RoundedCornerShape(20.dp),
                )
            }
        }

        state.pasteStatusMessage?.let { status ->
            Surface(
                color = MwColors.SurfaceElevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clickable { viewModel.clearPasteStatus() },
            ) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MwColors.AccentGold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                state.isLoading && state.sections.isEmpty() -> ShimmerFeedPlaceholder()
                state.errorMessage != null && state.sections.isEmpty() -> ErrorRetryCard(
                    message = state.errorMessage.orEmpty(),
                    onRetry = { viewModel.refresh() },
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 4.dp, bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    if (state.selectedTab == DiscoveryTab.HOME && state.chips.isNotEmpty()) {
                        item(key = "home_mood_chips") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(state.chips, key = { it.params }) { chip ->
                                    val active = state.selectedChipParams == chip.params || chip.isSelected
                                    Surface(
                                        color = if (active) MwColors.BrandButterSoft else MwColors.BrandCard,
                                        shape = RoundedCornerShape(14.dp),
                                        border = androidx.compose.foundation.BorderStroke(
                                            1.dp,
                                            if (active) MwColors.BrandInk else MwColors.BrandBorder,
                                        ),
                                        modifier = Modifier.clickable { viewModel.selectChip(chip) },
                                    ) {
                                        Text(
                                            text = chip.title,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (active) MwColors.BrandInk else MwColors.BrandInkSecondary,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(state.sections, key = { it.id }) { section ->
                        if (section.isGrid) {
                            MoodGridSection(
                                section = section,
                                onItemClick = { item ->
                                    viewModel.onItemClick(item, section, onOpenNowPlaying)
                                },
                            )
                        } else {
                            HomeSectionCarousel(
                                section = section,
                                onItemClick = { item ->
                                    viewModel.onItemClick(item, section, onOpenNowPlaying)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            containerColor = MwColors.SurfaceElevated,
            title = { Text("Paste-to-Play URL", color = MwColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste any YouTube, YouTube Music, Shorts, Live, or Playlist URL to stream instantly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MwColors.TextSecondary,
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        placeholder = { Text("https://music.youtube.com/watch?v=…") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPasteDialog = false
                        viewModel.playFromUrl(urlInput, onOpenNowPlaying)
                    },
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play Now", color = MwColors.AccentCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("Cancel", color = MwColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun MoodGridSection(
    section: HomeSection,
    onItemClick: (com.musicwallah.core.model.MediaShelfItem) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(title = section.title, strapline = section.strapline)
        val rows = section.items.chunked(2)
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEachIndexed { idx, item ->
                        val tint = when ((idx + item.title.length) % 3) {
                            0 -> MwColors.BrandBlush
                            1 -> MwColors.BrandLavenderSoft
                            else -> MwColors.BrandButterSoft
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(62.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(tint)
                                .clickable { onItemClick(item) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MwColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
