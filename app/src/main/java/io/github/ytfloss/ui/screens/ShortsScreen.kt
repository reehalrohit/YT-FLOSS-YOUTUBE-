package io.github.ytfloss.ui.screens

import android.content.Intent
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
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import kotlinx.coroutines.launch
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.ui.components.ChannelAvatar
import io.github.ytfloss.ui.components.EmptyStatePanel
import io.github.ytfloss.util.Formatters
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun ShortsScreen(
    shorts: List<VideoItem>,
    isLoading: Boolean,
    errorMessage: String?,
    resolveStreamUrl: suspend (VideoItem) -> String?,
    onRefresh: () -> Unit,
    onWatchClick: (VideoItem) -> Unit,
    onLikeShort: (VideoItem) -> Unit,
    onSaveShort: (VideoItem) -> Unit,
    onDownloadClick: (VideoItem) -> Unit,
    isBlockedByOverlay: Boolean = false,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isMuted by remember { mutableStateOf(false) }

    // Recycled lightweight inline ExoPlayer sharing the app's OkHttp connection pool
    val shortPlayer = remember {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 5_000,
                /* maxBufferMs = */ 15_000,
                /* bufferForPlaybackMs = */ 1_000,
                /* bufferForPlaybackAfterRebufferMs = */ 2_000,
            )
            .build()
        ExoPlayer.Builder(context.applicationContext)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(OkHttpNewPipeDownloader.sharedPlaybackDataSourceFactory))
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
            }
    }

    LaunchedEffect(isMuted) {
        shortPlayer.volume = if (isMuted) 0f else 1f
    }

    // Pause inline Short player immediately when full-screen player/music overlay opens
    LaunchedEffect(isBlockedByOverlay) {
        if (isBlockedByOverlay) {
            shortPlayer.pause()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                shortPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            shortPlayer.release()
        }
    }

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
                var pausedManually by remember(pagerState.currentPage) { mutableStateOf(false) }
                var activeStreamLoaded by remember(pagerState.currentPage) { mutableStateOf(false) }

                LaunchedEffect(pagerState.currentPage, shorts, isBlockedByOverlay) {
                    val active = shorts.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
                    if (isBlockedByOverlay) {
                        shortPlayer.pause()
                        return@LaunchedEffect
                    }
                    shortPlayer.stop()
                    activeStreamLoaded = false
                    // Debounce rapid swipes so we don't fire wasted extractions
                    delay(180L)
                    val url = resolveStreamUrl(active)
                    if (!url.isNullOrBlank() && !isBlockedByOverlay) {
                        val itemBuilder = MediaItem.Builder().setUri(url)
                        when (StreamDetails.inferStreamMimeType(url)) {
                            StreamDetails.MIME_HLS -> itemBuilder.setMimeType(MimeTypes.APPLICATION_M3U8)
                            StreamDetails.MIME_DASH -> itemBuilder.setMimeType(MimeTypes.APPLICATION_MPD)
                        }
                        shortPlayer.setMediaItem(itemBuilder.build())
                        shortPlayer.prepare()
                        shortPlayer.playWhenReady = !pausedManually
                        activeStreamLoaded = true
                        // Warm the repository cache for the next Short so swiping feels instant
                        shorts.getOrNull(pagerState.currentPage + 1)?.let { nextShort ->
                            runCatching { resolveStreamUrl(nextShort) }
                        }
                    }
                }

                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { index ->
                    val item = shorts[index]
                    val isCurrent = index == pagerState.currentPage

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable {
                                if (isCurrent && activeStreamLoaded) {
                                    pausedManually = !pausedManually
                                    if (pausedManually) shortPlayer.pause() else shortPlayer.play()
                                } else {
                                    onWatchClick(item)
                                }
                            },
                    ) {
                        AsyncImage(
                            model = item.thumbnailUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )

                        if (isCurrent && activeStreamLoaded) {
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        useController = false
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        player = shortPlayer
                                    }
                                },
                                update = { view ->
                                    if (view.player !== shortPlayer) view.player = shortPlayer
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.35f),
                                        0.35f to Color.Transparent,
                                        0.72f to Color.Black.copy(alpha = 0.3f),
                                        1f to Color.Black.copy(alpha = 0.88f),
                                    ),
                                ),
                        )

                        if (pausedManually && isCurrent) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.5f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = "Resume",
                                    tint = Color.White,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }

                        // Right action rail
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 12.dp, bottom = 26.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            var shortLiked by remember(item.id) { mutableStateOf(false) }
                            val animEnabled = io.github.ytfloss.ui.components.areSystemAnimationsEnabled()
                            val likeScale = remember(item.id) { androidx.compose.animation.core.Animatable(1f) }
                            val likeTilt = remember(item.id) { androidx.compose.animation.core.Animatable(0f) }
                            val likeScope = androidx.compose.runtime.rememberCoroutineScope()
                            ShortActionButton(
                                icon = if (shortLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                label = if (shortLiked) "Liked" else "Like",
                                tint = if (shortLiked) MaterialTheme.colorScheme.primary else Color.White,
                                iconModifier = androidx.compose.ui.graphics.graphicsLayer {
                                    scaleX = likeScale.value
                                    scaleY = likeScale.value
                                    rotationZ = likeTilt.value
                                },
                            ) {
                                shortLiked = !shortLiked
                                onLikeShort(item)
                                if (animEnabled && shortLiked) {
                                    likeScope.launch {
                                        likeScale.snapTo(0.85f)
                                        likeTilt.snapTo(-14f)
                                        likeScale.animateTo(1.25f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 500f))
                                        likeScale.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 400f))
                                    }
                                    likeScope.launch {
                                        likeTilt.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 360f))
                                    }
                                }
                            }
                            ShortActionButton(Icons.Outlined.BookmarkBorder, "Save") { onSaveShort(item) }
                            ShortActionButton(Icons.Outlined.Download, "Save file") { onDownloadClick(item) }
                            ShortActionButton(Icons.Outlined.Share, "Share") {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, item.url)
                                }
                                context.startActivity(Intent.createChooser(send, "Share Short"))
                            }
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
                                    Icon(Icons.Outlined.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Full player", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top overlay with title and mute toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Shorts",
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { isMuted = !isMuted },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
private fun ShortActionButton(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    iconModifier: Modifier = Modifier,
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
            Icon(icon, contentDescription = label, tint = tint, modifier = iconModifier.size(22.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}
