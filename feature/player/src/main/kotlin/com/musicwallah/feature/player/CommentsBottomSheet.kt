package com.musicwallah.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.musicwallah.core.model.CommentsPage
import com.musicwallah.core.ui.MwColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsBottomSheet(
    page: CommentsPage?,
    isLoading: Boolean,
    isPosting: Boolean,
    statusMessage: String?,
    onDismiss: () -> Unit,
    onLoadMore: () -> Unit,
    onPostComment: (String) -> Unit,
) {
    var draft by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MwColors.Surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = page?.totalCountText?.let { "Comments ($it)" } ?: "YouTube Comments",
                style = MaterialTheme.typography.titleLarge,
                color = MwColors.TextPrimary,
            )
            statusMessage?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MwColors.AccentGold)
            }
            Spacer(Modifier.height(10.dp))

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Add a comment (requires YouTube login)") },
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    enabled = draft.isNotBlank() && !isPosting,
                    onClick = {
                        onPostComment(draft)
                        draft = ""
                    },
                ) {
                    if (isPosting) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = MwColors.AccentCrimson)
                    } else {
                        Icon(Icons.Rounded.Send, "Post comment", tint = MwColors.AccentCrimson)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(page?.comments.orEmpty(), key = { it.commentId }) { c ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        AsyncImage(
                            model = c.authorAvatarUrl,
                            contentDescription = c.authorName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MwColors.SurfaceElevated),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    c.authorName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MwColors.TextPrimary,
                                )
                                if (c.publishedTimeText.isNotBlank()) {
                                    Text(
                                        " • ${c.publishedTimeText}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MwColors.TextMuted,
                                    )
                                }
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(c.text, style = MaterialTheme.typography.bodyMedium, color = MwColors.TextPrimary)
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ThumbUp, null, tint = MwColors.TextMuted, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(c.likeCountText, style = MaterialTheme.typography.labelMedium, color = MwColors.TextMuted)
                            }
                        }
                    }
                }

                if (isLoading) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(color = MwColors.AccentCrimson)
                        }
                    }
                } else if (!page?.continuation.isNullOrBlank()) {
                    item {
                        TextButton(onClick = onLoadMore, modifier = Modifier.fillMaxWidth()) {
                            Text("Load more comments", color = MwColors.AccentGold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
