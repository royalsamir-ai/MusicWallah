package com.musicwallah.feature.studio

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicwallah.core.common.Formatters
import com.musicwallah.core.model.AudioFxRuntimeState
import com.musicwallah.core.model.DeckFilterMode
import com.musicwallah.core.model.EQ_BAND_LABELS
import com.musicwallah.core.model.MashupDeckState
import com.musicwallah.core.model.RemixPreset
import com.musicwallah.core.model.VocalMode
import com.musicwallah.core.ui.LiquidGlassCard
import com.musicwallah.core.ui.LiquidGlassSegmentedCapsule
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.TrackRow
import com.musicwallah.core.ui.liquidGlass
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    viewModel: StudioViewModel = hiltViewModel(),
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val fx by viewModel.fxState.collectAsStateWithLifecycle()
    val mashup by viewModel.mashupState.collectAsStateWithLifecycle()
    val remoteCfg by viewModel.remoteConfig.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current

    val autoEqFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> uri?.let(viewModel::importAutoEqFile) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            viewModel.setNoiseAdaptive(true)
            viewModel.onMicPermissionGranted()
        } else {
            viewModel.setNoiseAdaptive(false)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("DJ Audio Studio", style = MaterialTheme.typography.headlineMedium, color = MwColors.BrandInk, modifier = Modifier.weight(1f))
                if (fx.estimatedBpm > 0f) {
                    Box(
                        modifier = Modifier
                            .liquidGlass(shape = RoundedCornerShape(999.dp), cornerRadius = 999.dp, tint = Color(0xDCFFF5D6), bottomTint = Color(0xCCFCE9EF), elevation = 6.dp)
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "${fx.estimatedBpm.roundToInt()} BPM",
                            style = MaterialTheme.typography.labelMedium,
                            color = MwColors.BrandLavenderDeep,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            }
            Text(
                "10-BAND EQ • AUTOEQ • 8D • LIVE MASHUP • SPONSORBLOCK",
                style = MaterialTheme.typography.labelMedium,
                color = MwColors.BrandLavenderDeep,
            )
        }

        // Studio Sub-Tabs — Spring-Sliding Liquid Glass Capsule
        LiquidGlassSegmentedCapsule(
            labels = StudioTab.entries.map { it.label },
            selectedIndex = StudioTab.entries.indexOf(ui.selectedTab).coerceAtLeast(0),
            onSelect = { idx -> viewModel.selectTab(StudioTab.entries[idx]) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            height = 44.dp,
        )

        when (ui.selectedTab) {
            StudioTab.FX_EQ -> SoundFxAndEqTab(
                fx = fx,
                autoEqStatus = ui.autoEqStatus,
                audioGearItems = remoteCfg.audioGearItems,
                onGearClick = { url ->
                    if (url.startsWith("https://")) {
                        runCatching {
                            ctx.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }
                },
                viewModel = viewModel,
                onOpenAutoEq = viewModel::openAutoEqSheet,
                onImportAutoEq = { autoEqFilePicker.launch(arrayOf("text/*", "application/octet-stream")) },
            )
            StudioTab.MASHUP -> LiveMashupTab(
                deckA = mashup.deckA,
                deckB = mashup.deckB,
                crossfader = mashup.crossfader,
                viewModel = viewModel,
            )
            StudioTab.AUTOMIX -> AutoMixAndSmartTab(
                fx = fx,
                viewModel = viewModel,
                onRequestMicAndEnable = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
            )
        }
    }

    if (ui.showAutoEqSheet) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closeAutoEqSheet,
            containerColor = MwColors.Surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "AutoEq Profiles (~8,850+)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MwColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::syncFullAutoEqCatalog, enabled = !ui.isSyncingAutoEq) {
                        Icon(Icons.Rounded.CloudDownload, null, tint = MwColors.AccentGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sync All", color = MwColors.AccentGold)
                    }
                }
                ui.autoEqStatus?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MwColors.AccentGold)
                }
                if (ui.isSyncingAutoEq) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = MwColors.AccentCrimson)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = ui.autoEqSearchQuery,
                    onValueChange = viewModel::searchAutoEq,
                    singleLine = true,
                    placeholder = { Text("Search Sony, Sennheiser, Moondrop, KZ…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(ui.autoEqResults, key = { it.id }) { profile ->
                        Surface(
                            color = MwColors.SurfaceElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.selectAutoEqProfile(profile) },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Headphones, null, tint = MwColors.AccentGold, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(profile.name, color = MwColors.TextPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${profile.source}${if (profile.isBuiltIn) " • Offline Ready" else " • AutoEq"}",
                                        color = MwColors.TextSecondary,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (ui.deckPickerTargetIsA != null) {
        val label = if (ui.deckPickerTargetIsA == true) "Deck A (Vocals)" else "Deck B (Beats)"
        ModalBottomSheet(
            onDismissRequest = viewModel::closeDeckTrackPicker,
            containerColor = MwColors.Surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Text("Load Track into $label", style = MaterialTheme.typography.titleLarge, color = MwColors.TextPrimary)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = ui.deckSearchQuery,
                    onValueChange = viewModel::updateDeckSearchQuery,
                    singleLine = true,
                    placeholder = { Text("Search song for $label") },
                    trailingIcon = {
                        IconButton(onClick = viewModel::runDeckSearch) {
                            Icon(Icons.Rounded.Search, "Search", tint = MwColors.AccentCrimson)
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { viewModel.runDeckSearch() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                if (ui.isSearchingDeck) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MwColors.AccentCrimson)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().height(360.dp)) {
                        items(ui.deckSearchResults, key = { it.id }) { track ->
                            TrackRow(track = track, onClick = { viewModel.pickDeckTrack(track) })
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SoundFxAndEqTab(
    fx: AudioFxRuntimeState,
    autoEqStatus: String?,
    audioGearItems: List<com.musicwallah.core.model.AudioGearItem>,
    onGearClick: (String) -> Unit,
    viewModel: StudioViewModel,
    onOpenAutoEq: () -> Unit,
    onImportAutoEq: () -> Unit,
) {
    val s = fx.settings
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Real-Time Remix Presets
        item {
            StudioCard(title = "Real-Time DSP & Remix Presets", icon = Icons.Rounded.AutoAwesome) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RemixPreset.entries.filter { it != RemixPreset.CUSTOM }) { preset ->
                        FilterChip(
                            selected = s.remixPreset == preset,
                            onClick = { viewModel.applyRemixPreset(preset) },
                            label = { Text(preset.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MwColors.AccentGold,
                                selectedLabelColor = Color.White,
                                containerColor = MwColors.SurfaceElevated,
                                labelColor = MwColors.TextPrimary,
                            ),
                            border = null,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Speed",
                    valueText = String.format(Locale.US, "%.2fx", s.playbackSpeed),
                    value = s.playbackSpeed,
                    range = 0.6f..1.6f,
                    onValueChange = { viewModel.setPitchAndSpeed(it, s.playbackPitch) },
                )
                LabeledSlider(
                    label = "Pitch / Tuning",
                    valueText = if (kotlin.math.abs(s.playbackPitch - 432f / 440f) < 0.006f) "432 Hz" else String.format(Locale.US, "%.2fx", s.playbackPitch),
                    value = s.playbackPitch,
                    range = 0.7f..1.4f,
                    onValueChange = { viewModel.setPitchAndSpeed(s.playbackSpeed, it) },
                )
                LabeledSlider(
                    label = "Schroeder Reverb Mix",
                    valueText = "${(s.reverbMix * 100).roundToInt()}%",
                    value = s.reverbMix,
                    range = 0f..0.7f,
                    onValueChange = viewModel::setReverbMix,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VocalMode.entries.forEach { vm ->
                        FilterChip(
                            selected = s.vocalMode == vm,
                            onClick = { viewModel.setVocalMode(vm) },
                            label = { Text(vm.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MwColors.AccentCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = MwColors.SurfaceElevated,
                                labelColor = MwColors.TextSecondary,
                            ),
                            border = null,
                        )
                    }
                }
            }
        }

        // 10-Band Draggable EQ + AutoEq
        item {
            StudioCard(
                title = "10-Band Equalizer",
                icon = Icons.Rounded.Equalizer,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = viewModel::resetEqFlat) {
                            Icon(Icons.Rounded.Refresh, "Reset Flat", tint = MwColors.TextSecondary, modifier = Modifier.size(20.dp))
                        }
                        Switch(
                            checked = s.eqEnabled,
                            onCheckedChange = viewModel::setEqEnabled,
                            colors = SwitchDefaults.colors(checkedTrackColor = MwColors.AccentCrimson, checkedThumbColor = Color.White),
                        )
                    }
                },
            ) {
                EqCurveCanvas(gains = s.eqGainsDb, enabled = s.eqEnabled)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    EQ_BAND_LABELS.forEachIndexed { idx, freq ->
                        val gain = s.eqGainsDb.getOrElse(idx) { 0f }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = String.format(Locale.US, "%+.0f", gain),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (s.eqEnabled) MwColors.AccentGold else MwColors.TextMuted,
                            )
                            Box(
                                modifier = Modifier
                                    .height(132.dp)
                                    .width(34.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Slider(
                                    value = gain,
                                    enabled = s.eqEnabled,
                                    onValueChange = { viewModel.setEqBand(idx, it) },
                                    valueRange = -12f..12f,
                                    modifier = Modifier
                                        .width(124.dp)
                                        .graphicsLayer { rotationZ = -90f },
                                    colors = SliderDefaults.colors(
                                        thumbColor = MwColors.AccentCrimson,
                                        activeTrackColor = MwColors.AccentCrimson,
                                        inactiveTrackColor = MwColors.BrandBorder,
                                    ),
                                )
                            }
                            Text(freq, style = MaterialTheme.typography.labelMedium, color = MwColors.TextSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                s.activeAutoEqName?.let {
                    Text("Active AutoEq: $it", style = MaterialTheme.typography.labelLarge, color = MwColors.AccentGold)
                }
                autoEqStatus?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MwColors.TextSecondary)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenAutoEq,
                        colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentCrimson),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Headphones, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("AutoEq (~8,850+)")
                    }
                    OutlinedButton(
                        onClick = onImportAutoEq,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MwColors.AccentGold),
                    ) {
                        Icon(Icons.Rounded.UploadFile, null, tint = MwColors.AccentGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import .txt", color = MwColors.AccentGold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                LabeledSlider(
                    label = "Preamp Gain",
                    valueText = String.format(Locale.US, "%+.1f dB", s.preampDb),
                    value = s.preampDb,
                    range = -12f..6f,
                    onValueChange = viewModel::setPreampDb,
                )
            }
        }

        // 8D Spatial Audio + Loudness Enhancer + Bass Boost
        item {
            StudioCard(title = "8D Spatial Audio & Power", icon = Icons.Rounded.SurroundSound) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("8D Headphone Orbit Audio", color = MwColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
                        Text("Azimuthal panner + Haas interaural micro-delay", color = MwColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = s.spatial8dEnabled,
                        onCheckedChange = { viewModel.setSpatial8d(it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = MwColors.AccentCrimson, checkedThumbColor = Color.White),
                    )
                }
                if (s.spatial8dEnabled) {
                    LabeledSlider(
                        label = "Orbit Speed",
                        valueText = String.format(Locale.US, "%.2f Hz", s.spatial8dOrbitHz),
                        value = s.spatial8dOrbitHz,
                        range = 0.05f..0.40f,
                        onValueChange = { viewModel.setSpatial8d(true, it) },
                    )
                }
                LabeledSlider(
                    label = "Loudness Enhancer",
                    valueText = "+${s.loudnessGainMb} mB",
                    value = s.loudnessGainMb.toFloat(),
                    range = 0f..1500f,
                    onValueChange = { viewModel.setLoudnessGainMb(it.roundToInt()) },
                )
                LabeledSlider(
                    label = "Hardware Bass Boost",
                    valueText = "${(s.bassBoostStrength / 10f).roundToInt()}%",
                    value = s.bassBoostStrength.toFloat(),
                    range = 0f..1000f,
                    onValueChange = { viewModel.setBassBoost(it.roundToInt()) },
                )
            }
        }

        // Phase 7: Smart Audio Gear Matcher (Affiliate cards driven by Remote JSON Config)
        if (audioGearItems.isNotEmpty()) {
            item {
                StudioCard(title = "Best Tuned Earphones & Gear (AutoEq)", icon = Icons.Rounded.Headphones) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(audioGearItems, key = { it.id }) { gear ->
                            Surface(
                                color = MwColors.SurfaceElevated,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, MwColors.BrandButterSoft),
                                modifier = Modifier
                                    .width(176.dp)
                                    .clickable { onGearClick(gear.affiliateUrl) },
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(gear.brand.uppercase(), style = MaterialTheme.typography.labelMedium, color = MwColors.AccentGold)
                                    Text(gear.name, style = MaterialTheme.typography.bodyLarge, color = MwColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(gear.autoEqRating, style = MaterialTheme.typography.labelMedium, color = MwColors.TextSecondary)
                                    Text(gear.priceDisplay, style = MaterialTheme.typography.titleMedium, color = MwColors.AccentCrimson, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveMashupTab(
    deckA: MashupDeckState,
    deckB: MashupDeckState,
    crossfader: Float,
    viewModel: StudioViewModel,
) {
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = viewModel::playBothDecks,
                    colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentCrimson),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.PlayArrow, null)
                    Spacer(Modifier.width(4.dp))
                    Text("Drop Both")
                }
                OutlinedButton(
                    onClick = viewModel::pauseBothDecks,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Pause, null, tint = MwColors.TextPrimary)
                    Spacer(Modifier.width(4.dp))
                    Text("Stop", color = MwColors.TextPrimary)
                }
                OutlinedButton(
                    onClick = { viewModel.syncMashupBpm(masterIsA = false) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MwColors.AccentGold),
                ) {
                    Icon(Icons.Rounded.Sync, null, tint = MwColors.AccentGold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Sync BPM", color = MwColors.AccentGold)
                }
            }
        }

        item {
            DeckConsoleCard(
                deck = deckA,
                accentColor = MwColors.AccentCrimson,
                onPickTrack = { viewModel.openDeckTrackPicker(true) },
                onUseCurrent = { viewModel.loadCurrentTrackIntoDeck(true) },
                onTogglePlay = { viewModel.toggleDeckPlay(true) },
                onNudge = { delta -> viewModel.nudgeDeck(true, delta) },
                onFilterChange = { viewModel.setDeckFilter(true, it) },
                onVolumeChange = { viewModel.setDeckVolume(true, it) },
                onSpeedChange = { viewModel.setDeckSpeed(true, it) },
            )
        }

        // Equal-Power A <-> B Crossfader
        item {
            StudioCard(title = "Equal-Power Crossfader (A ↔ B)", icon = Icons.Rounded.GraphicEq) {
                Slider(
                    value = crossfader,
                    onValueChange = viewModel::setCrossfader,
                    valueRange = -1f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = MwColors.AccentGold,
                        inactiveTrackColor = MwColors.BrandBorder,
                    ),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("DECK A (Vocals)", style = MaterialTheme.typography.labelMedium, color = MwColors.AccentCrimson)
                    Text("BLEND", style = MaterialTheme.typography.labelMedium, color = MwColors.AccentGold)
                    Text("DECK B (Beats)", style = MaterialTheme.typography.labelMedium, color = MwColors.BrandLavenderDeep)
                }
            }
        }

        item {
            DeckConsoleCard(
                deck = deckB,
                accentColor = MwColors.BrandLavenderDeep,
                onPickTrack = { viewModel.openDeckTrackPicker(false) },
                onUseCurrent = { viewModel.loadCurrentTrackIntoDeck(false) },
                onTogglePlay = { viewModel.toggleDeckPlay(false) },
                onNudge = { delta -> viewModel.nudgeDeck(false, delta) },
                onFilterChange = { viewModel.setDeckFilter(false, it) },
                onVolumeChange = { viewModel.setDeckVolume(false, it) },
                onSpeedChange = { viewModel.setDeckSpeed(false, it) },
            )
        }
    }
}

@Composable
private fun DeckConsoleCard(
    deck: MashupDeckState,
    accentColor: Color,
    onPickTrack: () -> Unit,
    onUseCurrent: () -> Unit,
    onTogglePlay: () -> Unit,
    onNudge: (Long) -> Unit,
    onFilterChange: (DeckFilterMode) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSpeedChange: (Float) -> Unit,
) {
    Surface(
        color = MwColors.Surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${deck.label} • ${deck.estimatedBpm.roundToInt()} BPM",
                        style = MaterialTheme.typography.labelLarge,
                        color = accentColor,
                    )
                    Text(
                        deck.track?.title ?: "No track loaded",
                        style = MaterialTheme.typography.titleMedium,
                        color = MwColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = onUseCurrent) { Text("Use Now", color = MwColors.AccentGold) }
                Button(
                    onClick = onPickTrack,
                    colors = ButtonDefaults.buttonColors(containerColor = MwColors.SurfaceElevated),
                    shape = RoundedCornerShape(10.dp),
                ) { Text("Load", color = MwColors.TextPrimary) }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(DeckFilterMode.entries) { mode ->
                    FilterChip(
                        selected = deck.filterMode == mode,
                        onClick = { onFilterChange(mode) },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor,
                            selectedLabelColor = Color.White,
                            containerColor = MwColors.SurfaceElevated,
                            labelColor = MwColors.TextSecondary,
                        ),
                        border = null,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = { onNudge(-50L) }) { Icon(Icons.Rounded.FastRewind, "Nudge back 50ms", tint = MwColors.TextPrimary) }
                Button(
                    onClick = onTogglePlay,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(if (deck.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White)
                    Text(if (deck.isPlaying) "Pause" else "Play", color = Color.White)
                }
                IconButton(onClick = { onNudge(50L) }) { Icon(Icons.Rounded.FastForward, "Nudge forward 50ms", tint = MwColors.TextPrimary) }
                Spacer(Modifier.weight(1f))
                Text(Formatters.formatDuration(deck.positionMs), style = MaterialTheme.typography.labelMedium, color = MwColors.TextSecondary)
            }

            LabeledSlider("Deck Volume", "${(deck.volume * 100).roundToInt()}%", deck.volume, 0f..1f, onVolumeChange)
            LabeledSlider("Tempo / Pitch Ratio", String.format(Locale.US, "%.2fx", deck.playbackSpeed), deck.playbackSpeed, 0.7f..1.4f, onSpeedChange)
        }
    }
}

@Composable
private fun AutoMixAndSmartTab(
    fx: AudioFxRuntimeState,
    viewModel: StudioViewModel,
    onRequestMicAndEnable: () -> Unit,
) {
    val s = fx.settings
    val categories = listOf(
        "music_offtopic" to "Non-music",
        "intro" to "Intro",
        "outro" to "Outro",
        "sponsor" to "Sponsor",
        "interaction" to "Interaction",
        "selfpromo" to "Self-Promo",
    )

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // DJ Crossfade & AutoMix
        item {
            StudioCard(title = "DJ Crossfade & AutoMix", icon = Icons.Rounded.GraphicEq) {
                LabeledSlider(
                    label = "Crossfade Overlap",
                    valueText = if (s.crossfadeDurationSec == 0) "Off" else "${s.crossfadeDurationSec}s",
                    value = s.crossfadeDurationSec.toFloat(),
                    range = 0f..15f,
                    onValueChange = { viewModel.setCrossfade(it.roundToInt()) },
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AutoMix Energy/Drop Transitions", color = MwColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
                        Text("Dual-player ExoPlayer preloads next song on outro dips.", color = MwColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    }
                    Switch(
                        checked = s.autoMixEnabled,
                        onCheckedChange = { viewModel.setCrossfade(s.crossfadeDurationSec, it) },
                        colors = SwitchDefaults.colors(checkedTrackColor = MwColors.AccentCrimson, checkedThumbColor = Color.White),
                    )
                }
                if (fx.isCrossfading) {
                    Text("Crossfading live…", color = MwColors.AccentGold, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Sleep Timer with Smooth Fade-Out
        item {
            StudioCard(title = "Sleep Timer (Smooth Fade-Out)", icon = Icons.Rounded.Bedtime) {
                if (fx.sleepTimerActive) {
                    Text(
                        text = if (fx.isFadingOutForSleep) {
                            "Fading out gently… ${Formatters.formatDuration(fx.sleepTimerRemainingMs)}"
                        } else {
                            "Stops in ${Formatters.formatDuration(fx.sleepTimerRemainingMs)}"
                        },
                        color = MwColors.AccentGold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(0 to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m", 90 to "90m")) { (mins, label) ->
                        FilterChip(
                            selected = mins == 0 && !fx.sleepTimerActive,
                            onClick = { viewModel.startSleepTimer(mins) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MwColors.AccentCrimson,
                                selectedLabelColor = Color.White,
                                containerColor = MwColors.SurfaceElevated,
                                labelColor = MwColors.TextPrimary,
                            ),
                            border = null,
                        )
                    }
                }
                LabeledSlider(
                    label = "Fade-Out Curve Duration",
                    valueText = "${s.sleepTimerFadeOutSec}s",
                    value = s.sleepTimerFadeOutSec.toFloat(),
                    range = 5f..45f,
                    onValueChange = { viewModel.setSleepFadeOutSec(it.roundToInt()) },
                )
            }
        }

        // SponsorBlock Smart Skip
        item {
            StudioCard(
                title = "SponsorBlock Smart Skip",
                icon = Icons.Rounded.FastForward,
                trailing = {
                    Switch(
                        checked = s.sponsorBlockEnabled,
                        onCheckedChange = viewModel::setSponsorBlockEnabled,
                        colors = SwitchDefaults.colors(checkedTrackColor = MwColors.AccentCrimson, checkedThumbColor = Color.White),
                    )
                },
            ) {
                Text(
                    "Auto-skips non-music intros, outros, and sponsor reads via community SponsorBlock.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MwColors.TextSecondary,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { (key, label) ->
                        val active = key in s.sponsorCategories
                        FilterChip(
                            selected = active,
                            onClick = { viewModel.toggleSponsorCategory(key) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MwColors.AccentGold,
                                selectedLabelColor = Color.White,
                                containerColor = MwColors.SurfaceElevated,
                                labelColor = MwColors.TextSecondary,
                            ),
                            border = null,
                        )
                    }
                }
                fx.lastSkippedLabel?.let {
                    Text(it, color = MwColors.AccentGold, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Noise-Adaptive Ambient Volume
        item {
            StudioCard(
                title = "Noise-Adaptive Volume & Bass",
                icon = Icons.Rounded.Mic,
                trailing = {
                    Switch(
                        checked = s.noiseAdaptiveEnabled,
                        onCheckedChange = { enable ->
                            if (enable) onRequestMicAndEnable() else viewModel.setNoiseAdaptive(false)
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = MwColors.AccentCrimson, checkedThumbColor = Color.White),
                    )
                },
            ) {
                Text(
                    "Privacy guarantee: mic RMS energy is sampled in a single RAM buffer and zeroed immediately. Zero recording, zero disk writes, zero uploads.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MwColors.TextSecondary,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Ambient: ${fx.ambientDbSpl.roundToInt()} dB SPL", color = MwColors.TextPrimary, style = MaterialTheme.typography.labelLarge)
                    Text(
                        String.format(Locale.US, "Vol %+.1fdB • Bass %+.1fdB", fx.ambientNoiseOffsetDb, fx.ambientBassBoostDb),
                        color = MwColors.AccentGold,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                LinearProgressIndicator(
                    progress = { ((fx.ambientDbSpl - 25f) / 75f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = if (fx.ambientDbSpl > 70f) MwColors.AccentCrimson else MwColors.AccentGold,
                    trackColor = MwColors.BrandBorder,
                )
                LabeledSlider(
                    label = "Sensitivity",
                    valueText = "${(s.noiseAdaptiveSensitivity * 100).roundToInt()}%",
                    value = s.noiseAdaptiveSensitivity,
                    range = 0.2f..1.2f,
                    onValueChange = { viewModel.setNoiseAdaptive(s.noiseAdaptiveEnabled, it) },
                )
            }
        }
    }
}

@Composable
private fun StudioCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(MwColors.BrandBlush, MwColors.BrandLavenderSoft))),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, tint = MwColors.BrandLavenderDeep, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = MwColors.BrandInk, modifier = Modifier.weight(1f))
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MwColors.TextSecondary)
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = MwColors.AccentGold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MwColors.AccentCrimson,
                activeTrackColor = MwColors.AccentCrimson,
                inactiveTrackColor = MwColors.BrandBorder,
            ),
        )
    }
}

@Composable
private fun EqCurveCanvas(gains: List<Float>, enabled: Boolean) {
    val primary = if (enabled) MwColors.BrandPinkDeep else MwColors.BrandInkMuted
    val secondary = if (enabled) MwColors.BrandLavenderDeep else MwColors.BrandInkMuted
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(82.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xD8FFFBF6), Color(0xC8F0EAF8)),
                ),
            ),
    ) {
        val midY = size.height / 2f
        val padX = 12.dp.toPx()
        // Subtle mastering dB reference gridlines
        listOf(0.20f, 0.50f, 0.80f).forEach { frac ->
            val gy = size.height * frac
            drawLine(
                color = MwColors.BrandInk.copy(alpha = if (frac == 0.50f) 0.16f else 0.07f),
                start = Offset(0f, gy),
                end = Offset(size.width, gy),
                strokeWidth = if (frac == 0.50f) 1.5f else 1f,
            )
        }
        if (gains.isEmpty()) return@Canvas
        val path = Path()
        val fillPath = Path()
        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
        val stepX = usableW / (gains.size - 1).coerceAtLeast(1)
        val points = gains.mapIndexed { idx, db ->
            val x = padX + idx * stepX
            val y = midY - (db / 12f) * (size.height * 0.36f)
            Offset(x, y)
        }
        points.forEachIndexed { idx, pt ->
            if (idx == 0) {
                path.moveTo(pt.x, pt.y)
                fillPath.moveTo(pt.x, size.height)
                fillPath.lineTo(pt.x, pt.y)
            } else {
                val prev = points[idx - 1]
                val cx = (prev.x + pt.x) * 0.5f
                path.cubicTo(cx, prev.y, cx, pt.y, pt.x, pt.y)
                fillPath.cubicTo(cx, prev.y, cx, pt.y, pt.x, pt.y)
            }
        }
        fillPath.lineTo(points.last().x, size.height)
        fillPath.close()

        // Luminous gradient fill under response curve
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(primary.copy(alpha = 0.28f), secondary.copy(alpha = 0.08f), Color.Transparent),
            ),
        )
        // Smooth spline mastering curve
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(listOf(primary, secondary)),
            style = Stroke(width = 5f, cap = StrokeCap.Round),
        )
        // Glowing band node dots
        points.forEach { pt ->
            drawCircle(color = Color.White, radius = 6.5f, center = pt)
            drawCircle(color = primary, radius = 4f, center = pt)
        }
    }
}
