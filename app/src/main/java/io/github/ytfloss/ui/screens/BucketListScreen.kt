package io.github.ytfloss.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.ui.components.CompactVideoRow
import io.github.ytfloss.ui.components.EmptyStatePanel

@Composable
fun BucketListScreen(
    title: String,
    videos: List<VideoItem>,
    emptySubtitle: String,
    onBack: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onDownloadClick: (VideoItem) -> Unit,
    onClearAll: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (onClearAll != null && videos.isNotEmpty()) {
                IconButton(onClick = onClearAll) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear all")
                }
            }
        }

        if (videos.isEmpty()) {
            EmptyStatePanel(
                title = "Nothing here yet",
                subtitle = emptySubtitle,
            )
        } else {
            val uniqueVideos = androidx.compose.runtime.remember(videos) { videos.distinctBy { it.id } }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(uniqueVideos, key = { it.id }) { video ->
                    CompactVideoRow(
                        video = video,
                        onClick = { onVideoClick(video) },
                        onDownloadClick = { onDownloadClick(video) },
                    )
                }
            }
        }
    }
}
