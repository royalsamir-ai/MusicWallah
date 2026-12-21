package com.musicwallah.feature.search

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicwallah.core.model.ArtistRef
import com.musicwallah.core.model.SearchFilter
import com.musicwallah.core.model.Track
import com.musicwallah.core.ui.ErrorRetryCard
import com.musicwallah.core.ui.FriendlyEmptyState
import com.musicwallah.core.ui.LiquidGlassCard
import com.musicwallah.core.ui.LiquidGlassChip
import com.musicwallah.core.ui.ListShimmerSkeleton
import com.musicwallah.core.ui.LocalGlassBottomPadding
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.SectionHeader
import com.musicwallah.core.ui.TrackRow
import com.musicwallah.core.ui.liquidGlass

@Composable
fun SearchScreen(
    onOpenNowPlaying: () -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.recentQueries.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(top = 12.dp),
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            color = MwColors.BrandInk,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(6.dp))

        // Floating Apple Music Liquid Glass Search Pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .liquidGlass(
                    shape = RoundedCornerShape(999.dp),
                    cornerRadius = 999.dp,
                    tint = Color(0xEC1C1C1E),
                    bottomTint = Color(0xF2141416),
                    accentHighlight = if (state.detectedUrl) MwColors.Accent else Color.White,
                    elevation = 12.dp,
                    borderWidth = 1.dp,
                ),
        ) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                placeholder = {
                    Text("Songs, artists, podcasts or paste URL", color = MwColors.BrandInkMuted)
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (state.detectedUrl) Icons.Rounded.Link else Icons.Rounded.Search,
                        contentDescription = null,
                        tint = if (state.detectedUrl) MwColors.BrandLavenderDeep else MwColors.BrandPinkDeep,
                    )
                },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, "Clear", tint = MwColors.BrandInkSecondary)
                        }
                    } else {
                        item {
                            FriendlyEmptyState(
                                title = "Find your next obsession",
                                subtitle = "Search any song, artist, album, or paste a YouTube link to stream instantly.",
                                icon = Icons.Rounded.Search,
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedTextColor = MwColors.BrandInk,
                    unfocusedTextColor = MwColors.BrandInk,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.submit(onOpenNowPlaying = onOpenNowPlaying) }),
            )
        }

        if (state.detectedUrl) {
            Button(
                onClick = { viewModel.submit(onOpenNowPlaying = onOpenNowPlaying) },
                colors = ButtonDefaults.buttonColors(containerColor = MwColors.BrandLavenderDeep, contentColor = Color.White),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Rounded.Link, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Stream pasted YouTube link now", fontWeight = FontWeight.Bold)
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(SearchFilter.entries) { filter ->
                LiquidGlassChip(
                    label = filter.label,
                    selected = state.selectedFilter == filter,
                    onClick = { viewModel.selectFilter(filter) },
                )
            }
        }

        when {
            state.isLoading -> ListShimmerSkeleton(rowCount = 8)
            state.errorMessage != null -> ErrorRetryCard(
                message = state.errorMessage.orEmpty(),
                onRetry = { viewModel.submit(onOpenNowPlaying = onOpenNowPlaying) },
            )
            state.sections.isNotEmpty() -> {
                LazyColumn(contentPadding = PaddingValues(bottom = LocalGlassBottomPadding.current)) {
                    state.sections.forEach { section ->
                        item(key = "hdr_${section.id}") {
                            SectionHeader(title = section.title)
                        }
                        items(section.items, key = { "${section.id}_${it.id}" }) { item ->
                            val track = item.toTrackOrNull() ?: Track(
                                id = item.id,
                                title = item.title,
                                artists = listOf(ArtistRef(null, item.subtitle)),
                                thumbnailUrl = item.thumbnailUrl,
                                kind = item.kind,
                            )
                            TrackRow(
                                track = track,
                                onClick = { viewModel.onItemClick(item, section, onOpenNowPlaying) },
                            )
                        }
                    } else {
                        item {
                            FriendlyEmptyState(
                                title = "Find your next obsession",
                                subtitle = "Search any song, artist, album, or paste a YouTube link to stream instantly.",
                                icon = Icons.Rounded.Search,
                            )
                        }
                    }
                }
            }
            state.suggestions.isNotEmpty() -> {
                LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalGlassBottomPadding.current)) {
                    item {
                        LiquidGlassCard(cornerRadius = 24.dp, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                state.suggestions.forEach { suggestion ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { viewModel.submit(suggestion, onOpenNowPlaying) }
                                            .padding(horizontal = 16.dp, vertical = 13.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(MwColors.BrandBlush),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.Search, null, tint = MwColors.BrandPinkDeep, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text(suggestion, color = MwColors.BrandInk, style = MaterialTheme.typography.bodyLarge)
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            FriendlyEmptyState(
                                title = "Find your next obsession",
                                subtitle = "Search any song, artist, album, or paste a YouTube link to stream instantly.",
                                icon = Icons.Rounded.Search,
                            )
                        }
                    }
                }
            }
            else -> {
                LazyColumn(contentPadding = PaddingValues(bottom = LocalGlassBottomPadding.current)) {
                    if (history.isNotEmpty()) {
                        item { SectionHeader(title = "Recent Searches") }
                        item {
                            LiquidGlassCard(
                                cornerRadius = 24.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                            ) {
                                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                    history.forEach { entry ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { viewModel.submit(entry, onOpenNowPlaying) }
                                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(MwColors.BrandLavenderSoft),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(Icons.Rounded.History, null, tint = MwColors.BrandLavenderDeep, modifier = Modifier.size(17.dp))
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                text = entry,
                                                color = MwColors.BrandInk,
                                                style = MaterialTheme.typography.bodyLarge,
                                                modifier = Modifier.weight(1f),
                                            )
                                            IconButton(onClick = { viewModel.removeHistory(entry) }) {
                                                Icon(Icons.Rounded.Close, "Remove", tint = MwColors.BrandInkMuted, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            FriendlyEmptyState(
                                title = "Find your next obsession",
                                subtitle = "Search any song, artist, album, or paste a YouTube link to stream instantly.",
                                icon = Icons.Rounded.Search,
                            )
                        }
                    }
                }
            }
        }
    }
}
