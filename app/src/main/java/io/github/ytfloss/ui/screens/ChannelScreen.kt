package io.github.ytfloss.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.ytfloss.data.model.ChannelItem
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.ui.components.ChannelAvatar
import io.github.ytfloss.ui.components.EmptyStatePanel
import io.github.ytfloss.ui.components.FlowFilterChipRow
import io.github.ytfloss.ui.components.VideoFeedCard
import io.github.ytfloss.util.Formatters

@Composable
fun ChannelScreen(
    channel: ChannelItem?,
    isSubscribed: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToggleSubscribe: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onWatchLaterClick: (VideoItem) -> Unit,
    onDownloadClick: (VideoItem) -> Unit,
    selectedTab: String = "Videos",
    onTabSelected: (String) -> Unit = {},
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
                text = channel?.name ?: "Channel",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            errorMessage != null || channel == null -> {
                EmptyStatePanel(
                    title = "Couldn't load channel",
                    subtitle = errorMessage ?: "Unknown error",
                    action = { Button(onClick = onRetry) { Text("Retry") } },
                )
            }

            else -> {
                var sortOrder by androidx.compose.runtime.remember(selectedTab) {
                    androidx.compose.runtime.mutableStateOf(io.github.ytfloss.data.model.UserControlHelpers.ChannelSortOrder.LATEST)
                }
                val uniqueChannelVideos = androidx.compose.runtime.remember(channel.videos, sortOrder) {
                    io.github.ytfloss.data.model.UserControlHelpers.sortChannelVideos(
                        channel.videos.distinctBy { it.id },
                        sortOrder,
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    if (!channel.bannerUrl.isNullOrBlank()) {
                        item(key = "banner") {
                            AsyncImage(
                                model = channel.bannerUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(110.dp)
                                    .padding(horizontal = 14.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                        }
                    }

                    item(key = "header") {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ChannelAvatar(url = channel.avatarUrl, name = channel.name, size = 64.dp)
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = channel.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (channel.isVerified) {
                                            Spacer(Modifier.width(5.dp))
                                            Icon(
                                                imageVector = Icons.Outlined.Verified,
                                                contentDescription = "Verified",
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onBackground,
                                            )
                                        }
                                    }
                                    val subs = Formatters.formatSubscribers(channel.subscriberCount)
                                    if (subs.isNotBlank()) {
                                        Text(
                                            text = subs,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            if (channel.description.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = channel.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = onToggleSubscribe,
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceContainerHigh
                                    else MaterialTheme.colorScheme.primary,
                                    contentColor = if (isSubscribed) MaterialTheme.colorScheme.onBackground
                                    else MaterialTheme.colorScheme.onPrimary,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (isSubscribed) "Subscribed" else "Subscribe")
                            }
                        }
                    }

                    item(key = "channel_tabs") {
                        FlowFilterChipRow(
                            chips = listOf("Videos", "Shorts", "Live", "Playlists"),
                            selectedChip = selectedTab,
                            onChipSelected = onTabSelected,
                        )
                    }

                    if (selectedTab != "Playlists" && channel.videos.size > 1) {
                        item(key = "channel_sort_pills") {
                            FlowFilterChipRow(
                                chips = io.github.ytfloss.data.model.UserControlHelpers.ChannelSortOrder.entries.map { it.label },
                                selectedChip = sortOrder.label,
                                onChipSelected = { label ->
                                    sortOrder = io.github.ytfloss.data.model.UserControlHelpers.ChannelSortOrder.entries
                                        .firstOrNull { it.label == label }
                                        ?: io.github.ytfloss.data.model.UserControlHelpers.ChannelSortOrder.LATEST
                                },
                            )
                        }
                    }

                    if (uniqueChannelVideos.isEmpty()) {
                        item(key = "empty_tab") {
                            EmptyStatePanel(
                                title = "No items in $selectedTab",
                                subtitle = "Try switching to another tab above.",
                            )
                        }
                    } else {
                        items(uniqueChannelVideos, key = { it.id }) { video ->
                            VideoFeedCard(
                                video = video,
                                onClick = { onVideoClick(video) },
                                onWatchLaterClick = { onWatchLaterClick(video) },
                                onDownloadClick = { onDownloadClick(video) },
                            )
                        }
                    }
                }
            }
        }
    }
}
