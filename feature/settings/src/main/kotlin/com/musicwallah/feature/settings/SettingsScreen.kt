package com.musicwallah.feature.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.musicwallah.core.model.AudioQualityPreset
import com.musicwallah.core.model.VideoQualityPreset
import com.musicwallah.core.ui.LiquidGlassCard
import com.musicwallah.core.ui.LiquidGlassChip
import com.musicwallah.core.ui.LocalMwFeedback
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.liquidGlass

@Composable
fun SettingsScreen(
    onOpenWrapped: () -> Unit = {},
    onOpenSocial: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val activeAccount by viewModel.activeAccount.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val remoteCfg by viewModel.remoteConfig.collectAsStateWithLifecycle()
    val vip by viewModel.vipEntitlement.collectAsStateWithLifecycle()
    val alarm by viewModel.alarmConfig.collectAsStateWithLifecycle()
    val feedback = LocalMwFeedback.current

    if (state.showWebViewLogin) {
        YouTubeAuthWebViewScreen(
            onCookiesCaptured = viewModel::onCookiesCaptured,
            onDismiss = viewModel::closeWebViewLogin,
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Transparent),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = MwColors.BrandInk)
            Text("PRIVATE • AD-FREE • STUDIO AUDIO", style = MaterialTheme.typography.labelMedium, color = MwColors.BrandLavenderDeep)
        }

        // Quick Hub shortcuts for Wrapped & Social/P2P
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onOpenWrapped,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier
                        .weight(1f)
                        .liquidGlass(shape = RoundedCornerShape(20.dp), cornerRadius = 20.dp, tint = Color(0xDCFCE9EF), bottomTint = Color(0xCCF0EAF8), elevation = 10.dp),
                ) {
                    Icon(Icons.Rounded.ReceiptLong, null, tint = MwColors.Accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Wrapped", color = MwColors.InkPrimary)
                }
                Button(
                    onClick = onOpenSocial,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .weight(1f)
                        .liquidGlass(shape = RoundedCornerShape(20.dp), cornerRadius = 20.dp, tint = Color(0xDCFCE9EF), bottomTint = Color(0xCCF0EAF8), elevation = 10.dp),
                ) {
                    Text("P2P & Rooms", color = MwColors.InkPrimary)
                }
            }
        }

        // Tactile Haptics & Futuristic UI Sound Effects (with Mute Toggle)
        if (feedback != null) {
            item {
                LiquidGlassCard(cornerRadius = 22.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Tactile Feel & UI Audio", style = MaterialTheme.typography.titleMedium, color = MwColors.InkPrimary)
                        SettingToggle(
                            title = "Micro-Haptic Vibration",
                            subtitle = "Subtle tick & impact pulses on press and download",
                            checked = feedback.hapticsEnabled,
                            onChange = feedback::updateHapticsEnabled,
                        )
                        SettingToggle(
                            title = "Soft Futuristic UI Sounds",
                            subtitle = if (feedback.soundEnabled) "Audio feedback ON" else "Muted (silent mode)",
                            checked = feedback.soundEnabled,
                            onChange = feedback::updateSoundEnabled,
                        )
                    }
                }
            }
        }

        // Phase 7: Cross-Promotion "Explore Study Wallah" Banner
        item {
            LiquidGlassCard(
                cornerRadius = 22.dp,
                tint = Color(0xCCFCE9EF),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.openExternalUrl(remoteCfg.studyWallahUrl) },
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.School, null, tint = MwColors.BrandLavenderDeep, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(remoteCfg.studyWallahBannerTitle, style = MaterialTheme.typography.titleMedium, color = MwColors.BrandInk)
                        Text(remoteCfg.studyWallahBannerSubtitle, style = MaterialTheme.typography.bodyMedium, color = MwColors.BrandInkSecondary)
                    }
                    Icon(Icons.Rounded.OpenInNew, null, tint = MwColors.BrandLavenderDeep)
                }
            }
        }

        // Phase 1: Optional Multi-Account YouTube Sync
        item {
            LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null, tint = MwColors.AccentGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Optional YouTube Sync (Multi-Account)", style = MaterialTheme.typography.titleMedium, color = MwColors.TextPrimary)
                    }
                    if (state.isSyncing) LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = MwColors.AccentCrimson)
                    state.syncStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MwColors.AccentGold) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (activeAccount == null) MwColors.BrandBlush else MwColors.SurfaceElevated)
                            .clickable { viewModel.switchAccount(null) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Guest Mode (Zero Login)", color = MwColors.TextPrimary, modifier = Modifier.weight(1f))
                        if (activeAccount == null) Icon(Icons.Rounded.CheckCircle, null, tint = MwColors.AccentCrimson)
                    }

                    accounts.forEach { acc ->
                        val isActive = activeAccount?.accountId == acc.accountId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isActive) MwColors.BrandBlush else MwColors.SurfaceElevated)
                                .clickable { viewModel.switchAccount(acc.accountId) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(
                                model = acc.avatarUrl, contentDescription = acc.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(34.dp).clip(CircleShape).background(MwColors.Obsidian),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(acc.displayName, color = MwColors.TextPrimary)
                                if (acc.handle.isNotBlank()) Text(acc.handle, color = MwColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
                            }
                            if (isActive) Icon(Icons.Rounded.CheckCircle, null, tint = MwColors.AccentCrimson)
                            IconButton(onClick = { viewModel.removeAccount(acc.accountId) }) {
                                Icon(Icons.Rounded.DeleteOutline, "Remove", tint = MwColors.TextMuted)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = viewModel::openWebViewLogin,
                            colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentCrimson),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (accounts.isEmpty()) "Sign In" else "Add Account")
                        }
                        if (activeAccount != null) {
                            Button(
                                onClick = viewModel::syncAllLibrary,
                                colors = ButtonDefaults.buttonColors(containerColor = MwColors.SurfaceElevated),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sync", color = MwColors.TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        // Streaming Quality & Preferences
        item {
            LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Streaming & Ecosystem", style = MaterialTheme.typography.titleMedium, color = MwColors.BrandInk)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AudioQualityPreset.entries) { preset ->
                            LiquidGlassChip(
                                label = preset.label,
                                selected = prefs.audioQuality == preset,
                                onClick = { viewModel.setAudioQuality(preset) },
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(VideoQualityPreset.entries) { preset ->
                            LiquidGlassChip(
                                label = preset.label,
                                selected = prefs.videoQuality == preset,
                                onClick = { viewModel.setVideoQuality(preset) },
                                selectedPrimary = MwColors.BrandLavenderDeep,
                                selectedSecondary = MwColors.BrandPinkDeep,
                            )
                        }
                    }
                    SettingToggle("Send playback history to Google", "Optional when signed in", prefs.sendHistoryToGoogle, viewModel::setSendHistoryToGoogle)
                    SettingToggle("Canvas & Animated Backdrops", "Looping artwork in Audio Mode", prefs.enableCanvasBackdrop, viewModel::setEnableCanvasBackdrop)
                    SettingToggle(
                        "Smart Fade-In Music Alarm (07:00 AM)",
                        "Gentle 30s volume fade-in wake-up",
                        alarm.enabled,
                        { en -> viewModel.toggleSmartAlarm(en, alarm.hour, alarm.minute) },
                    )
                    OutlinedButton(onClick = viewModel::launchFloatingBubble, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.BubbleChart, null, tint = MwColors.AccentGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Launch Floating Mini-Player Bubble", color = MwColors.TextPrimary)
                    }
                }
            }
        }

        // Phase 7 & 8: Remote Live Config + Hidden ₹9 VIP Preview Toggle
        item {
            LiquidGlassCard(cornerRadius = 26.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Live Remote Config", style = MaterialTheme.typography.titleMedium, color = MwColors.TextPrimary)
                    Text("Anon UUID: ${state.anonUuid.take(12)}…", style = MaterialTheme.typography.labelMedium, color = MwColors.TextMuted)
                    OutlinedTextField(
                        value = state.remoteConfigUrlInput,
                        onValueChange = viewModel::updateRemoteConfigUrl,
                        label = { Text("GitHub Gist / Apps Script JSON URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = viewModel::saveAndRefreshRemoteConfig,
                        colors = ButtonDefaults.buttonColors(containerColor = MwColors.SurfaceElevated),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Save & Refresh Live Config", color = MwColors.AccentGold) }

                    // Visible only when remote gate is ON, OR accessible for testing when tapped
                    if (vip.isVipGateEnabled) {
                        Button(
                            onClick = viewModel::openVipSheet,
                            colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentGold, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.WorkspacePremium, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (vip.isProUnlocked) "Music Wallah Pro Active" else "Unlock Pro (₹${vip.monthlyPriceInr}/Month)")
                        }
                    } else {
                        Text(
                            "All Pro features unlocked FREE (VIP gate: OFF)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MwColors.AccentGold,
                            modifier = Modifier.clickable { viewModel.openVipSheet() },
                        )
                    }
                }
            }
        }
    }

    // Phase 8: Ready-to-Activate ₹9/Month UPI VIP Unlock Dialog
    if (state.showVipSheet) {
        var utrInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = viewModel::closeVipSheet,
            containerColor = MwColors.SurfaceElevated,
            title = { Text("Music Wallah Pro (₹${vip.monthlyPriceInr}/mo)", color = MwColors.AccentGold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (vip.isVipGateEnabled) "Unlock Bulk Vault, 1080p Video & Live Mashup via UPI."
                        else "Preview mode: VIP gate is currently OFF globally (100% free at launch).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MwColors.TextSecondary,
                    )
                    state.vipStatus?.let { Text(it, color = MwColors.AccentGold, style = MaterialTheme.typography.bodyMedium) }
                    Button(
                        onClick = viewModel::launchUpiPayment,
                        colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentCrimson),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Pay ₹${vip.monthlyPriceInr} via UPI") }
                    OutlinedTextField(
                        value = utrInput,
                        onValueChange = { utrInput = it },
                        label = { Text("Enter UPI UTR / Reference ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.verifyUpiUtr(utrInput) }) {
                    Text("Verify", color = MwColors.AccentGold)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::closeVipSheet) { Text("Close", color = MwColors.TextSecondary) }
            },
        )
    }
}

@Composable
private fun SettingToggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MwColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MwColors.TextSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = MwColors.AccentCrimson))
    }
}
