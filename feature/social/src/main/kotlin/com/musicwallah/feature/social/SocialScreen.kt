package com.musicwallah.feature.social

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicwallah.core.ui.MwColors

@Composable
fun SocialScreen(
    viewModel: SocialViewModel = hiltViewModel(),
) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val room by viewModel.roomState.collectAsStateWithLifecycle()
    val tx by viewModel.isTransmitting.collectAsStateWithLifecycle()

    val capsuleImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importSoundCapsule)
    }
    val backupRestore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::restoreLocalDatabase)
    }
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.toggleWalkieTalkie(true)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(MwColors.Obsidian),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = com.musicwallah.core.ui.LocalGlassBottomPadding.current),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("Social & P2P", style = MaterialTheme.typography.headlineMedium, color = MwColors.TextPrimary)
            Text("Listen Together • Walkie-Talkie • Sound Capsules • Importers", style = MaterialTheme.typography.labelMedium, color = MwColors.AccentGold)
            ui.statusMessage?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = MwColors.AccentGold, style = MaterialTheme.typography.bodyMedium)
            }
        }

        // Listen Together & Walkie-Talkie
        item {
            Surface(color = MwColors.Surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MwColors.BrandBorder)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row {
                        Icon(Icons.Rounded.Group, null, tint = MwColors.AccentGold)
                        Spacer(Modifier.width(8.dp))
                        Text("Listen Together (Local Hotspot / LAN)", color = MwColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                    }
                    if (room.isConnected || room.isHost) {
                        Text(
                            "Room ${room.roomCode} • Host ${room.hostAddress}:${room.port} • ${room.peerCount} peers",
                            color = MwColors.AccentGold,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("🔥", "❤️", "🎧", "💃", "⚡", "👑")) { emoji ->
                                FilterChip(selected = false, onClick = { viewModel.sendEmoji(emoji) }, label = { Text(emoji) }, border = null)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (tx) viewModel.toggleWalkieTalkie(false)
                                    else micPerm.launch(Manifest.permission.RECORD_AUDIO)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = if (tx) MwColors.AccentCrimson else MwColors.SurfaceElevated),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Mic, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (tx) "Talking… (Tap Stop)" else "Walkie-Talkie PTT")
                            }
                            OutlinedButton(onClick = viewModel::leaveRoom) { Text("Leave", color = MwColors.TextPrimary) }
                        }
                    } else {
                        Button(
                            onClick = viewModel::hostRoom,
                            colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentCrimson),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Host Listening Room (6-Digit Code)") }

                        OutlinedTextField(
                            value = ui.hostIpInput,
                            onValueChange = viewModel::updateHostIp,
                            label = { Text("Host LAN/Hotspot IP (e.g. 192.168.43.1)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = ui.roomCodeInput,
                            onValueChange = viewModel::updateRoomCode,
                            label = { Text("6-Digit Room Code") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(onClick = viewModel::joinRoom, modifier = Modifier.fillMaxWidth()) {
                            Text("Join Room", color = MwColors.AccentGold)
                        }
                    }
                }
            }
        }

        // Sound Capsules (.json playlist + optional voice intro)
        item {
            Surface(color = MwColors.Surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MwColors.BrandBorder)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sound Capsules (.json + Voice Intro)", color = MwColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = viewModel::exportSoundCapsule,
                            colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentGold, contentColor = Color.White),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export")
                        }
                        OutlinedButton(
                            onClick = { capsuleImport.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Import Capsule", color = MwColors.TextPrimary) }
                    }
                }
            }
        }

        // Spotify / Apple Music Importer + Local SQLite Backup
        item {
            Surface(color = MwColors.Surface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, MwColors.BrandBorder)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Spotify & Apple Music Importer", color = MwColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = ui.importUrlInput,
                        onValueChange = viewModel::updateImportUrl,
                        label = { Text("Public playlist URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = viewModel::importExternalPlaylist,
                        colors = ButtonDefaults.buttonColors(containerColor = MwColors.AccentCrimson),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Import Tracks (No API Key)") }

                    if (ui.importedTrackTitles.isNotEmpty()) {
                        ui.importedTrackTitles.take(6).forEach { (title, artist) ->
                            Text("• $title — $artist", color = MwColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = viewModel::backupLocalDatabase, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Backup, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Backup DB", color = MwColors.TextPrimary)
                        }
                        OutlinedButton(
                            onClick = { backupRestore.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Restore, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Restore", color = MwColors.AccentGold)
                        }
                    }
                }
            }
        }
    }
}
