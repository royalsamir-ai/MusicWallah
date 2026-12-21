package com.musicwallah.feature.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import com.musicwallah.core.ui.LocalDownloadMotion
import com.musicwallah.core.ui.LocalGlassBottomPadding
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.SectionHeader
import com.musicwallah.core.ui.ShimmerFeedPlaceholder
import com.musicwallah.core.ui.liquidGlass
import com.musicwallah.core.ui.pressScale
import com.musicwallah.core.ui.rememberTapFeedback
import com.musicwallah.core.ui.spotlightCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenNowPlaying: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenStudio: () -> Unit = {},
    onOpenVault: () -> Unit = {},
    onOpenLyrics: () -> Unit = {},
    onOpenWrapped: () -> Unit = {},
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
        // Minimal OLED Dark Header — generous whitespace, zero clutter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .liquidGlass(
                        shape = RoundedCornerShape(16.dp),
                        cornerRadius = 16.dp,
                        tint = Color(0xECFEF5EC),
                        bottomTint = Color(0xE0FCE9EF),
                        elevation = 10.dp,
                        borderWidth = 1.25.dp,
                        sheenAlpha = 0.72f,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(com.musicwallah.core.ui.R.drawable.brand_mascot_logo),
                    contentDescription = "Music Wallah mascot",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp)),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Music Wallah",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MwColors.InkPrimary,
                )
                Text(
                    text = "AD-FREE • HI-RES • PURE AUDIO",
                    style = MaterialTheme.typography.labelMedium,
                    color = MwColors.InkMuted,
                )
            }
            LiquidGlassPillButton(
                onClick = {
                    val clip = clipboard.getText()?.text.orEmpty()
                    urlInput = clip
                    showPasteDialog = true
                },
                size = 40.dp,
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = "Paste URL to play",
                    tint = MwColors.InkPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            LiquidGlassPillButton(
                onClick = { viewModel.refresh() },
                size = 40.dp,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh feed",
                    tint = MwColors.InkPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        // Discovery Pills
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
                cornerRadius = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable { viewModel.clearPasteStatus() },
            ) {
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MwColors.Accent,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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
                        contentPadding = PaddingValues(top = 8.dp, bottom = LocalGlassBottomPadding.current),
                        verticalArrangement = Arrangement.spacedBy(22.dp),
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
                                        )
                                    }
                                }
                            }
                        }

                        // Featured Spotlight Bento Card (with direct Fly-to-Download trigger!)
                        if (heroSection != null && heroItem != null) {
                            item(key = "featured_hero_${heroItem.id}") {
                                EditorialHeroCard(
                                    item = heroItem,
                                    eyebrow = heroSection.title,
                                    onClick = { viewModel.onItemClick(heroItem, heroSection, onOpenNowPlaying) },
                                )
                            }
                        }

                        // Modern 2x2 Bento Grid Quick Studio Hub
                        if (state.selectedTab == DiscoveryTab.HOME) {
                            item(key = "bento_quick_hub") {
                                StudioBentoGrid(
                                    onOpenStudio = onOpenStudio,
                                    onOpenLyrics = onOpenLyrics,
                                    onOpenVault = onOpenVault,
                                    onOpenWrapped = onOpenWrapped,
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
            containerColor = MwColors.Card,
            title = { Text("Paste-to-Play URL", color = MwColors.InkPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste any YouTube, YouTube Music, Shorts, Live, or Playlist URL to stream instantly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MwColors.InkSecondary,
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
                    Icon(Icons.Rounded.PlayArrow, null, tint = MwColors.Accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play Now", color = MwColors.Accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("Cancel", color = MwColors.InkSecondary)
                }
            },
        )
    }
}

@Composable
private fun StudioBentoGrid(
    onOpenStudio: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenWrapped: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BentoTile(
                title = "DJ Studio",
                subtitle = "10-Band EQ & Mashup",
                icon = Icons.Rounded.Equalizer,
                accentBadge = true,
                onClick = onOpenStudio,
                modifier = Modifier.weight(1f),
            )
            BentoTile(
                title = "Lyrics & AI",
                subtitle = "Synced glow & reels",
                icon = Icons.Rounded.Lyrics,
                accentBadge = false,
                onClick = onOpenLyrics,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BentoTile(
                title = "Offline Vault",
                subtitle = "Smart cache & cuts",
                icon = Icons.Rounded.Download,
                accentBadge = false,
                onClick = onOpenVault,
                modifier = Modifier.weight(1f),
            )
            BentoTile(
                title = "Wrapped",
                subtitle = "Listening receipts",
                icon = Icons.Rounded.ReceiptLong,
                accentBadge = false,
                onClick = onOpenWrapped,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BentoTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tapFeedback = rememberTapFeedback()
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.95f)
            .liquidGlass(
                shape = shape,
                cornerRadius = 20.dp,
                tint = Color(0xDEFFFBF6),
                bottomTint = if (accentBadge) Color(0xD8FCE9EF) else Color(0xD8F0EAF8),
                elevation = 10.dp,
                borderWidth = 1.2.dp,
                sheenAlpha = 0.70f,
            )
            .spotlightCard(cornerRadius = 20.dp, accentColor = MwColors.BrandPinkDeep)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    tapFeedback()
                    onClick()
                },
            )
            .padding(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (accentBadge) MwColors.BrandBlush else MwColors.BrandLavenderSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (accentBadge) MwColors.BrandPinkDeep else MwColors.BrandLavenderDeep,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MwColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MwColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EditorialHeroCard(
    item: MediaShelfItem,
    eyebrow: String,
    onClick: () -> Unit,
) {
    val cardShape = RoundedCornerShape(24.dp)
    val tapFeedback = rememberTapFeedback()
    val downloadMotion = LocalDownloadMotion.current
    val interaction = remember { MutableInteractionSource() }
    var cardCenter by remember { mutableStateOf(Offset.Unspecified) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(216.dp)
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                cardCenter = Offset(p.x + coords.size.width / 2f, p.y + coords.size.height / 2f)
            }
            .pressScale(interaction, pressedScale = 0.96f)
            .shadow(
                elevation = 20.dp,
                shape = cardShape,
                ambientColor = MwColors.BrandInk.copy(alpha = 0.18f),
                spotColor = MwColors.BrandPinkDeep.copy(alpha = 0.28f),
            )
            .clip(cardShape)
            .background(MwColors.BrandInk)
            .spotlightCard(cornerRadius = 24.dp, accentColor = MwColors.BrandPink)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = {
                    tapFeedback()
                    if (cardCenter != Offset.Unspecified) {
                        downloadMotion?.morphOriginCenter = cardCenter
                    }
                    onClick()
                },
            ),
    ) {
        AsyncImage(
            model = item.thumbnailUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x28252A45),
                            Color(0x52252A45),
                            Color(0xDC252A45),
                        ),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.16f),
                    shape = cardShape,
                ),
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0x99252A45))
                .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(999.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = MwColors.Accent, modifier = Modifier.size(12.dp))
            Text(
                text = "FEATURED • ${eyebrow.uppercase()}",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
                    letterSpacing = (-0.5).sp,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            val trackForDownload = item.toTrackOrNull()
            if (trackForDownload != null && !item.isLive) {
                LiquidGlassPillButton(
                    onClick = { downloadMotion?.triggerDownloadWithFly(trackForDownload, cardCenter) },
                    size = 44.dp,
                    tint = Color(0xD8FFFBF6),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Download featured track",
                        tint = MwColors.BrandInk,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
            LiquidGlassPlayOrb(
                onClick = {
                    if (cardCenter != Offset.Unspecified) {
                        downloadMotion?.morphOriginCenter = cardCenter
                    }
                    onClick()
                },
                size = 52.dp,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play featured",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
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
    val tapFeedback = rememberTapFeedback()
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
                        val interaction = remember { MutableInteractionSource() }
                        val shape = RoundedCornerShape(20.dp)
                        val (tintTop, tintBottom, accent) = when ((idx + item.title.length) % 3) {
                            0 -> Triple(Color(0xE2FCE9EF), Color(0xDCF7D8E5), MwColors.BrandPinkDeep)
                            1 -> Triple(Color(0xE2F0EAF8), Color(0xDCE5DBF5), MwColors.BrandLavenderDeep)
                            else -> Triple(Color(0xE2FFF5D6), Color(0xDCFBE8B5), MwColors.BrandHoney)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(68.dp)
                                .pressScale(interaction, pressedScale = 0.95f)
                                .liquidGlass(
                                    shape = shape,
                                    cornerRadius = 20.dp,
                                    tint = tintTop,
                                    bottomTint = tintBottom,
                                    accentHighlight = accent,
                                    elevation = 8.dp,
                                    borderWidth = 1.2.dp,
                                    sheenAlpha = 0.72f,
                                )
                                .spotlightCard(cornerRadius = 20.dp, accentColor = accent)
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = {
                                        tapFeedback()
                                        onItemClick(item)
                                    },
                                )
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = accent.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(36.dp),
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MwColors.InkPrimary,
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
