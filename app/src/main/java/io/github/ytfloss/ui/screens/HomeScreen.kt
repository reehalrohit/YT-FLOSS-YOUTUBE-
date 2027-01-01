package io.github.ytfloss.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ytfloss.data.community.DeArrowOverride
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.ui.components.CompactVideoRow
import io.github.ytfloss.ui.components.ContinueWatchingCard
import io.github.ytfloss.ui.components.EmptyStatePanel
import io.github.ytfloss.ui.components.FlowBrandTopBar
import io.github.ytfloss.ui.components.FlowFilterChipRow
import io.github.ytfloss.ui.components.LoadingShimmerCard
import io.github.ytfloss.ui.components.VideoFeedCard

private val HOME_CHIPS = listOf(
    "All",
    "For You",
    "Live",
    "Tech",
    "AI",
    "Music",
    "Gaming",
    "Science",
    "Podcasts",
    "Documentaries",
    "Linux",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    videos: List<VideoItem>,
    continueWatching: List<Pair<VideoItem, Long>>,
    deArrowOverrides: Map<String, DeArrowOverride> = emptyMap(),
    showContinueWatching: Boolean = true,
    compactFeedCards: Boolean = false,
    selectedCategory: String,
    isLoading: Boolean,
    errorMessage: String?,
    onCategorySelected: (String) -> Unit,
    onRefresh: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onChannelClick: (String) -> Unit,
    onWatchLaterClick: (VideoItem) -> Unit,
    onDownloadClick: (VideoItem) -> Unit,
    onWhyThisClick: ((VideoItem) -> Unit)? = null,
    onNotInterestedClick: ((VideoItem) -> Unit)? = null,
    onOpenTasteProfile: (() -> Unit)? = null,
    onDismissContinueWatching: (String) -> Unit,
    onHistoryClick: () -> Unit,
    onSearchClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        FlowBrandTopBar(
            onSearchClick = onSearchClick,
            onDownloadsClick = onDownloadsClick,
            onSettingsClick = onSettingsClick,
        )

        FlowFilterChipRow(
            chips = HOME_CHIPS,
            selectedChip = selectedCategory,
            onChipSelected = onCategorySelected,
        )

        PullToRefreshBox(
            isRefreshing = isLoading && videos.isNotEmpty(),
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f),
        ) {
            when {
                isLoading && videos.isEmpty() -> {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(4) { LoadingShimmerCard() }
                    }
                }

                errorMessage != null && videos.isEmpty() -> {
                    EmptyStatePanel(
                        title = "Couldn't load feed",
                        subtitle = errorMessage,
                        action = {
                            Button(onClick = onRefresh) {
                                Text("Retry")
                            }
                        },
                    )
                }

                videos.isEmpty() -> {
                    EmptyStatePanel(
                        title = "No videos yet",
                        subtitle = "Pull down to refresh or adjust your feed filters in Settings.",
                        action = {
                            Button(onClick = onRefresh) {
                                Text("Refresh")
                            }
                        },
                    )
                }

                else -> {
                    val uniqueVideos = androidx.compose.runtime.remember(videos) { videos.distinctBy { it.id } }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        if (selectedCategory == "For You" && onOpenTasteProfile != null) {
                            item(key = "for_you_profile_bar") {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp)
                                        .clickable(onClick = onOpenTasteProfile),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Personalized from your on-device Taste Profile",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                        ) {
                                            Text(
                                                text = "Tune",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val firstRaw = uniqueVideos.firstOrNull()
                        if (firstRaw != null) {
                            val ov = deArrowOverrides[firstRaw.id]
                            val firstVideo = if (ov != null) {
                                firstRaw.copy(title = ov.title ?: firstRaw.title, thumbnailUrl = ov.thumbnailUrl ?: firstRaw.thumbnailUrl)
                            } else firstRaw
                            item(key = "hero_${firstVideo.id}") {
                                if (compactFeedCards) {
                                    CompactVideoRow(
                                        video = firstVideo,
                                        onClick = { onVideoClick(firstVideo) },
                                        onDownloadClick = { onDownloadClick(firstVideo) },
                                    )
                                } else {
                                    VideoFeedCard(
                                        video = firstVideo,
                                        onClick = { onVideoClick(firstVideo) },
                                        onChannelClick = if (firstVideo.channelUrl.isNotBlank()) {
                                            { onChannelClick(firstVideo.channelUrl) }
                                        } else null,
                                        onWatchLaterClick = { onWatchLaterClick(firstVideo) },
                                        onDownloadClick = { onDownloadClick(firstVideo) },
                                        onWhyThisClick = onWhyThisClick?.let { cb -> ({ cb(firstVideo) }) },
                                        onNotInterestedClick = onNotInterestedClick?.let { cb -> ({ cb(firstVideo) }) },
                                    )
                                }
                            }
                        }

                        if (showContinueWatching && continueWatching.isNotEmpty()) {
                            item(key = "continue_watching_shelf") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(onClick = onHistoryClick)
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(24.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.PlayArrow,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            text = "Continue Watching",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.ChevronRight,
                                            contentDescription = "See all history",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(continueWatching, key = { it.first.id }) { (vid, posMs) ->
                                            ContinueWatchingCard(
                                                video = vid,
                                                positionMs = posMs,
                                                onClick = { onVideoClick(vid) },
                                                onDismiss = { onDismissContinueWatching(vid.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        items(uniqueVideos.drop(1), key = { it.id }) { raw ->
                            val ov = deArrowOverrides[raw.id]
                            val video = if (ov != null) {
                                raw.copy(title = ov.title ?: raw.title, thumbnailUrl = ov.thumbnailUrl ?: raw.thumbnailUrl)
                            } else raw
                            if (compactFeedCards) {
                                CompactVideoRow(
                                    video = video,
                                    onClick = { onVideoClick(video) },
                                    onDownloadClick = { onDownloadClick(video) },
                                )
                            } else {
                                VideoFeedCard(
                                    video = video,
                                    onClick = { onVideoClick(video) },
                                    onChannelClick = if (video.channelUrl.isNotBlank()) {
                                        { onChannelClick(video.channelUrl) }
                                    } else null,
                                    onWatchLaterClick = { onWatchLaterClick(video) },
                                    onDownloadClick = { onDownloadClick(video) },
                                    onWhyThisClick = onWhyThisClick?.let { cb -> ({ cb(video) }) },
                                    onNotInterestedClick = onNotInterestedClick?.let { cb -> ({ cb(video) }) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
