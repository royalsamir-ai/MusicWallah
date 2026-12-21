package com.musicwallah.feature.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.musicwallah.core.model.HomeSection
import com.musicwallah.core.model.MediaShelfItem
import com.musicwallah.core.ui.ErrorRetryCard
import com.musicwallah.core.ui.HomeSectionCarousel
import com.musicwallah.core.ui.LiquidGlassCard
import com.musicwallah.core.ui.LiquidGlassChip
import com.musicwallah.core.ui.LiquidGlassPillButton
import com.musicwallah.core.ui.LiquidGlassPlayOrb
import com.musicwallah.core.ui.LocalGlassBottomPadding
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.SectionHeader
import com.musicwallah.core.ui.ShimmerFeedPlaceholder
import com.musicwallah.core.ui.liquidGlass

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
            .background(Color.Transparent),
    ) {
        // Flagship Brand Header (Mascot inside frosted Liquid Glass emblem + Glass actions)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(17.dp),
                        cornerRadius = 17.dp,
                        tint = Color(0xECFEF5EC),
                        bottomTint = Color(0xE0FCE9EF),
                        elevation = 10.dp,
                        borderWidth = 1.3.dp,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(com.musicwallah.core.ui.R.drawable.brand_mascot_logo),
                    contentDescription = "Music Wallah mascot",
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Music Wallah",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MwColors.BrandInk,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MwColors.BrandPinkDeep),
                    )
                    Text(
                        text = "HI-RES • AD-FREE • PURE MUSIC",
                        style = MaterialTheme.typography.labelMedium,
                        color = MwColors.BrandLavenderDeep,
                    )
                }
            }
            LiquidGlassPillButton(
                onClick = {
                    val clip = clipboard.getText()?.text.orEmpty()
                    urlInput = clip
                    showPasteDialog = true
                },
                size = 42.dp,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = "Paste URL to play",
                    tint = MwColors.BrandInk,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            LiquidGlassPillButton(
                onClick = { viewModel.refresh() },
                size = 42.dp,
                accentHighlight = MwColors.BrandPink,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh feed",
                    tint = MwColors.BrandInk,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Frosted Liquid Glass Discovery Tabs
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(DiscoveryTab.entries) { tab ->
                LiquidGlassChip(
                    label = tab.label,
                    selected = state.selectedTab == tab,
                    onClick = { viewModel.selectTab(tab) },
                )
            }
        }

        state.pasteStatusMessage?.let { status ->
            LiquidGlassCard(
                cornerRadius = 14.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .clickable { viewModel.clearPasteStatus() },
            ) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MwColors.BrandLavenderDeep,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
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
                else -> {
                    val heroSection = state.sections.firstOrNull { !it.isGrid && it.items.isNotEmpty() }
                    val heroItem = heroSection?.items?.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 6.dp, bottom = LocalGlassBottomPadding.current),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (state.selectedTab == DiscoveryTab.HOME && state.chips.isNotEmpty()) {
                            item(key = "home_mood_chips") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    items(state.chips, key = { it.params }) { chip ->
                                        val active = state.selectedChipParams == chip.params || chip.isSelected
                                        LiquidGlassChip(
                                            label = chip.title,
                                            selected = active,
                                            onClick = { viewModel.selectChip(chip) },
                                            selectedPrimary = MwColors.BrandLavenderDeep,
                                            selectedSecondary = MwColors.BrandPinkDeep,
                                        )
                                    }
                                }
                            }
                        }

                        // Editorial Featured Spotlight Hero Card (Apple Music / Tidal signature)
                        if (heroSection != null && heroItem != null) {
                            item(key = "featured_hero_${heroItem.id}") {
                                EditorialHeroCard(
                                    item = heroItem,
                                    eyebrow = heroSection.title,
                                    onClick = { viewModel.onItemClick(heroItem, heroSection, onOpenNowPlaying) },
                                )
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
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            containerColor = MwColors.BrandCard,
            title = { Text("Paste-to-Play URL", color = MwColors.BrandInk, fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste any YouTube, YouTube Music, Shorts, Live, or Playlist URL to stream instantly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MwColors.BrandInkSecondary,
                    )
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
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
                    Icon(Icons.Rounded.PlayArrow, null, tint = MwColors.BrandPinkDeep, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play Now", color = MwColors.BrandPinkDeep, fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("Cancel", color = MwColors.BrandInkSecondary)
                }
            },
        )
    }
}

@Composable
private fun EditorialHeroCard(
    item: MediaShelfItem,
    eyebrow: String,
    onClick: () -> Unit,
) {
    val cardShape = RoundedCornerShape(28.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "heroScale",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(216.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 22.dp,
                shape = cardShape,
                ambientColor = MwColors.BrandInk.copy(alpha = 0.20f),
                spotColor = MwColors.BrandPinkDeep.copy(alpha = 0.26f),
            )
            .clip(cardShape)
            .background(MwColors.BrandInk)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        AsyncImage(
            model = item.thumbnailUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // Lush editorial gradient scrim for crystal-clear typography
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x28252A45),
                            Color(0x52252A45),
                            Color(0xD8252A45),
                        ),
                    ),
                ),
        )
        // Optical glass inner frame rim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.78f),
                            Color.White.copy(alpha = 0.16f),
                            MwColors.BrandPink.copy(alpha = 0.55f),
                        ),
                    ),
                    shape = cardShape,
                ),
        )
        // Top-left frosted "FEATURED" pill
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.White.copy(alpha = 0.24f))
                .border(1.dp, Color.White.copy(alpha = 0.58f), RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(MwColors.BrandButter),
            )
            Text(
                text = "FEATURED • ${eyebrow.uppercase()}",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Bottom metadata + floating Liquid Glass Play Orb
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    fontSize = 23.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            LiquidGlassPlayOrb(
                onClick = onClick,
                size = 54.dp,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play featured",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
private fun MoodGridSection(
    section: HomeSection,
    onItemClick: (MediaShelfItem) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(title = section.title, strapline = section.strapline)
        val rows = section.items.chunked(2)
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEachIndexed { idx, item ->
                        val (tintTop, tintBottom, accent) = when ((idx + item.title.length) % 3) {
                            0 -> Triple(Color(0xE0FCE9EF), Color(0xDCF7D8E5), MwColors.BrandPinkDeep)
                            1 -> Triple(Color(0xE0F0EAF8), Color(0xDCE5DBF5), MwColors.BrandLavenderDeep)
                            else -> Triple(Color(0xE0FFF5D6), Color(0xDCFBE8B5), MwColors.BrandHoney)
                        }
                        val shape = RoundedCornerShape(20.dp)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(68.dp)
                                .liquidGlass(
                                    shape = shape,
                                    cornerRadius = 20.dp,
                                    tint = tintTop,
                                    bottomTint = tintBottom,
                                    accentHighlight = accent,
                                    elevation = 9.dp,
                                    borderWidth = 1.2.dp,
                                    sheenAlpha = 0.72f,
                                )
                                .clickable { onItemClick(item) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = accent.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(38.dp),
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MwColors.BrandInk,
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
