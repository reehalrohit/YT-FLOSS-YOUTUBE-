package io.github.ytfloss.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.ui.components.ChannelAvatar
import io.github.ytfloss.ui.components.EmptyStatePanel
import io.github.ytfloss.util.Formatters
import android.content.Intent

@Composable
fun ShortsScreen(
    shorts: List<VideoItem>,
    isLoading: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onWatchClick: (VideoItem) -> Unit,
    onLikeShort: (VideoItem) -> Unit,
    onSaveShort: (VideoItem) -> Unit,
    onDownloadClick: (VideoItem) -> Unit,
) {
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            isLoading && shorts.isEmpty() -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                )
            }

            errorMessage != null && shorts.isEmpty() -> {
                EmptyStatePanel(
                    title = "Couldn't load Shorts",
                    subtitle = errorMessage,
                    modifier = Modifier.align(Alignment.Center),
                    action = { Button(onClick = onRefresh) { Text("Retry") } },
                )
            }

            shorts.isEmpty() -> {
                EmptyStatePanel(
                    title = "No Shorts available",
                    subtitle = "Tap refresh to fetch vertical videos.",
                    modifier = Modifier.align(Alignment.Center),
                    action = { Button(onClick = onRefresh) { Text("Refresh") } },
                )
            }

            else -> {
                val pagerState = rememberPagerState(pageCount = { shorts.size })
                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { index ->
                    val item = shorts[index]
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { onWatchClick(item) },
                    ) {
                        AsyncImage(
                            model = item.thumbnailUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Bottom gradient scrim for crisp readability
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.35f),
                                        0.35f to Color.Transparent,
                                        0.7f to Color.Black.copy(alpha = 0.35f),
                                        1f to Color.Black.copy(alpha = 0.88f),
                                    ),
                                ),
                        )

                        // Center play hint
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = "Play short",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp),
                            )
                        }

                        // Right action rail (matches Flow Shorts layout)
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 12.dp, bottom = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            ShortActionButton(
                                icon = Icons.Outlined.ThumbUp,
                                label = "Like",
                                onClick = { onLikeShort(item) },
                            )
                            ShortActionButton(
                                icon = Icons.Outlined.BookmarkBorder,
                                label = "Save",
                                onClick = { onSaveShort(item) },
                            )
                            ShortActionButton(
                                icon = Icons.Outlined.Download,
                                label = "Save file",
                                onClick = { onDownloadClick(item) },
                            )
                            ShortActionButton(
                                icon = Icons.Outlined.Share,
                                label = "Share",
                                onClick = {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, item.url)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Share Short"))
                                },
                            )
                        }

                        // Bottom info block
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth(0.8f)
                                .padding(start = 16.dp, bottom = 24.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ChannelAvatar(url = item.channelAvatarUrl, name = item.channelName, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = item.channelName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(6.dp))
                            val meta = listOfNotNull(
                                Formatters.formatViews(item.viewCount).takeIf { it.isNotBlank() },
                                item.uploadedText.takeIf { it.isNotBlank() },
                            ).joinToString(" • ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier.clickable { onWatchClick(item) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Watch in player",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = "Shorts",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        )
    }
}

@Composable
private fun ShortActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.42f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
        )
    }
}
