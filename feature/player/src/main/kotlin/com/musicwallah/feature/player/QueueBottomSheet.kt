package com.musicwallah.feature.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.musicwallah.core.model.Track
import com.musicwallah.core.ui.MwColors
import com.musicwallah.core.ui.TrackRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    queue: List<Track>,
    currentIndex: Int,
    onTrackClick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MwColors.Surface,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Up Next (${queue.size})",
                style = MaterialTheme.typography.titleLarge,
                color = MwColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp),
            ) {
                itemsIndexed(queue, key = { idx, t -> "${idx}_${t.id}" }) { index, track ->
                    TrackRow(
                        track = track,
                        isActive = index == currentIndex,
                        onClick = { onTrackClick(index) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
