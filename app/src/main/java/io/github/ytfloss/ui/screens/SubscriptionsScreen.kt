package io.github.ytfloss.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ytfloss.data.community.DeArrowOverride
import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.ui.components.ChannelAvatar
import io.github.ytfloss.ui.components.EmptyStatePanel
import io.github.ytfloss.ui.components.FlowBrandTopBar
import io.github.ytfloss.ui.components.FlowFilterChipRow
import io.github.ytfloss.ui.components.VideoFeedCard

@Composable
fun SubscriptionsScreen(
    subscriptions: List<SubscriptionEntity>,
    feedVideos: List<VideoItem>,
    deArrowOverrides: Map<String, DeArrowOverride> = emptyMap(),
    selectedChannelFilter: String,
    isLoading: Boolean,
    onFilterSelected: (String) -> Unit,
    onRefresh: () -> Unit,
    onChannelClick: (String) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onWatchLaterClick: (VideoItem) -> Unit,
    onDownloadClick: (VideoItem) -> Unit,
    onSearchClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        FlowBrandTopBar(
            title = "Subscriptions",
            onSearchClick = onSearchClick,
            onDownloadsClick = onDownloadsClick,
            onSettingsClick = onSettingsClick,
        )

        if (subscriptions.isEmpty()) {
            EmptyStatePanel(
                title = "No subscriptions yet",
                subtitle = "Subscribe to channels while watching videos — everything stays local with no Google account.",
                action = {
                    Button(onClick = onSearchClick) {
                        Text("Find channels")
                    }
                },
            )
            return
        }

        val filteredFeed = androidx.compose.runtime.remember(feedVideos, selectedChannelFilter) {
            val base = if (selectedChannelFilter == "All") {
                feedVideos
            } else {
                feedVideos.filter { it.channelName.equals(selectedChannelFilter, ignoreCase = true) }
            }
            base.distinctBy { it.id }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item(key = "quick_access_header") {
                Text(
                    text = "Quick access",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
            }

            item(key = "quick_access_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(subscriptions, key = { it.channelUrl }) { sub ->
                        Column(
                            modifier = Modifier
                                .width(64.dp)
                                .clickable { onChannelClick(sub.channelUrl) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ChannelAvatar(
                                url = sub.avatarUrl,
                                name = sub.name,
                                size = 56.dp,
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = sub.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            item(key = "sub_filters") {
                val chips = listOf("All") + subscriptions.map { it.name }.take(12)
                FlowFilterChipRow(
                    chips = chips,
                    selectedChip = selectedChannelFilter,
                    onChipSelected = onFilterSelected,
                )
            }

            if (isLoading && feedVideos.isEmpty()) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                if (filteredFeed.isEmpty()) {
                    item(key = "empty_feed") {
                        EmptyStatePanel(
                            title = "Feed is empty",
                            subtitle = "Tap refresh to pull latest uploads from your subscribed channels.",
                            action = { Button(onClick = onRefresh) { Text("Refresh") } },
                        )
                    }
                } else {
                    items(filteredFeed, key = { it.id }) { raw ->
                        val ov = deArrowOverrides[raw.id]
                        val video = if (ov != null) {
                            raw.copy(title = ov.title ?: raw.title, thumbnailUrl = ov.thumbnailUrl ?: raw.thumbnailUrl)
                        } else raw
                        VideoFeedCard(
                            video = video,
                            onClick = { onVideoClick(video) },
                            onChannelClick = if (video.channelUrl.isNotBlank()) {
                                { onChannelClick(video.channelUrl) }
                            } else null,
                            onWatchLaterClick = { onWatchLaterClick(video) },
                            onDownloadClick = { onDownloadClick(video) },
                        )
                    }
                }
            }
        }
    }
}
