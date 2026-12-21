package com.musicwallah.feature.search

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicwallah.core.model.SearchFilter
import com.musicwallah.core.ui.ErrorRetryCard
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.SectionHeader
import com.musicwallah.core.ui.TrackRow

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
            .background(MwColors.Obsidian)
            .padding(top = 12.dp),
    ) {
        OutlinedTextField(
            value = state.query,
            onValueChange = viewModel::onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = {
                Text("Songs, artists, podcasts or paste URL", color = MwColors.TextMuted)
            },
            leadingIcon = {
                Icon(
                    imageVector = if (state.detectedUrl) Icons.Rounded.Link else Icons.Rounded.Search,
                    contentDescription = null,
                    tint = if (state.detectedUrl) MwColors.AccentGold else MwColors.TextSecondary,
                )
            },
            trailingIcon = {
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, "Clear", tint = MwColors.TextSecondary)
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MwColors.BrandPinkDeep,
                unfocusedBorderColor = MwColors.BrandBorder,
                focusedContainerColor = MwColors.BrandCard,
                unfocusedContainerColor = MwColors.BrandCard,
                focusedTextColor = MwColors.BrandInk,
                unfocusedTextColor = MwColors.BrandInk,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { viewModel.submit(onOpenNowPlaying = onOpenNowPlaying) }),
        )

        if (state.detectedUrl) {
            Button(
                onClick = { viewModel.submit(onOpenNowPlaying = onOpenNowPlaying) },
                colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentGold, contentColor = Color.White),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Rounded.Link, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Stream pasted YouTube link now")
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(SearchFilter.entries) { filter ->
                val selected = state.selectedFilter == filter
                FilterChip(
                    selected = selected,
                    onClick = { viewModel.selectFilter(filter) },
                    label = { Text(filter.label) },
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

        when {
            state.isLoading -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = MwColors.AccentCrimson)
                }
            }
            state.errorMessage != null -> ErrorRetryCard(
                message = state.errorMessage.orEmpty(),
                onRetry = { viewModel.submit(onOpenNowPlaying = onOpenNowPlaying) },
            )
            state.sections.isNotEmpty() -> {
                LazyColumn(contentPadding = PaddingValues(bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current)) {
                    state.sections.forEach { section ->
                        item(key = "hdr_${section.id}") {
                            SectionHeader(title = section.title)
                        }
                        items(section.items, key = { "${section.id}_${it.id}" }) { item ->
                            val track = item.toTrackOrNull() ?: com.musicwallah.core.model.Track(
                                id = item.id,
                                title = item.title,
                                artists = listOf(com.musicwallah.core.model.ArtistRef(null, item.subtitle)),
                                thumbnailUrl = item.thumbnailUrl,
                                kind = item.kind,
                            )
                            TrackRow(
                                track = track,
                                onClick = { viewModel.onItemClick(item, section, onOpenNowPlaying) },
                            )
                        }
                    }
                }
            }
            state.suggestions.isNotEmpty() -> {
                LazyColumn(contentPadding = PaddingValues(bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current)) {
                    items(state.suggestions) { suggestion ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.submit(suggestion, onOpenNowPlaying) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = MwColors.TextMuted, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(suggestion, color = MwColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
            else -> {
                LazyColumn(contentPadding = PaddingValues(bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current)) {
                    if (history.isNotEmpty()) {
                        item { SectionHeader(title = "Recent Searches") }
                        items(history) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.submit(entry, onOpenNowPlaying) }
                                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.History, null, tint = MwColors.TextMuted, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = entry,
                                    color = MwColors.TextPrimary,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { viewModel.removeHistory(entry) }) {
                                    Icon(Icons.Rounded.Close, "Remove", tint = MwColors.TextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    item {
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
