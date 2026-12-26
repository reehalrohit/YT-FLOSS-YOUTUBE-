package io.github.ytfloss.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import io.github.ytfloss.data.model.CommentItem
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.ui.components.ChannelAvatar
import io.github.ytfloss.ui.components.CompactVideoRow
import io.github.ytfloss.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    video: VideoItem,
    details: StreamDetails?,
    exoPlayer: ExoPlayer,
    activeStreamUrl: String?,
    isLoading: Boolean,
    errorMessage: String?,
    isLiked: Boolean,
    isWatchLater: Boolean,
    isSubscribed: Boolean,
    sponsorSegmentsCount: Int = 0,
    rydDislikeCount: Long = -1L,
    comments: List<CommentItem>,
    isLoadingComments: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onSelectStreamUrl: (String) -> Unit,
    onSwitchEngine: (StreamEngine) -> Unit,
    onToggleLike: () -> Unit,
    onToggleWatchLater: () -> Unit,
    onOpenSaveDialog: () -> Unit = onToggleWatchLater,
    onToggleSubscribe: () -> Unit,
    onOpenDownload: (VideoItem) -> Unit,
    onLoadComments: () -> Unit,
    onChannelClick: (String) -> Unit,
    onRelatedClick: (VideoItem) -> Unit,
    onRetry: () -> Unit,
) {
    val context = LocalContext.current
    var descriptionExpanded by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }

    LaunchedEffect(playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed)
    }

    val displayTitle = details?.title?.ifBlank { video.title } ?: video.title
    val displayChannel = details?.channelName?.ifBlank { video.channelName } ?: video.channelName
    val displayChannelUrl = details?.channelUrl?.ifBlank { video.channelUrl } ?: video.channelUrl
    val displayAvatar = details?.channelAvatarUrl ?: video.channelAvatarUrl
    val displayViews = details?.viewCount?.takeIf { it >= 0L } ?: video.viewCount
    val displayUploaded = details?.uploadedText?.ifBlank { video.uploadedText } ?: video.uploadedText

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Edge-to-edge 16:9 Media3 Player
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = true
                        setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) view.player = exoPlayer
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Top bar overlay inside player frame
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                    )
                }
                Spacer(Modifier.weight(1f))

                // Active engine badge
                if (details != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.65f),
                    ) {
                        Text(
                            text = if (details.resolvedBy == StreamEngine.YTDLP) "yt-dlp" else "NewPipe",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }

                // Speed selector
                Box {
                    IconButton(onClick = { showSpeedMenu = true }) {
                        Icon(Icons.Outlined.Speed, contentDescription = "Playback speed", tint = Color.White)
                    }
                    DropdownMenu(expanded = showSpeedMenu, onDismissRequest = { showSpeedMenu = false }) {
                        listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                            DropdownMenuItem(
                                text = { Text("${spd}x" + if (spd == playbackSpeed) "  ✓" else "") },
                                onClick = {
                                    playbackSpeed = spd
                                    showSpeedMenu = false
                                },
                            )
                        }
                    }
                }

                // Quality selector
                if (details != null) {
                    Box {
                        IconButton(onClick = { showQualityMenu = true }) {
                            Icon(Icons.Outlined.HighQuality, contentDescription = "Quality", tint = Color.White)
                        }
                        DropdownMenu(expanded = showQualityMenu, onDismissRequest = { showQualityMenu = false }) {
                            val muxed = details.videoStreams.filter { !it.isVideoOnly }
                            muxed.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text("${opt.qualityLabel} (${opt.format})" + if (opt.url == activeStreamUrl) "  ✓" else "") },
                                    onClick = {
                                        onSelectStreamUrl(opt.url)
                                        showQualityMenu = false
                                    },
                                )
                            }
                            if (!details.hlsUrl.isNullOrBlank()) {
                                DropdownMenuItem(
                                    text = { Text("Adaptive HLS" + if (details.hlsUrl == activeStreamUrl) "  ✓" else "") },
                                    onClick = {
                                        onSelectStreamUrl(details.hlsUrl)
                                        showQualityMenu = false
                                    },
                                )
                            }
                            details.audioStreams.take(2).forEach { aud ->
                                DropdownMenuItem(
                                    text = { Text("Audio only ${aud.qualityLabel}" + if (aud.url == activeStreamUrl) "  ✓" else "") },
                                    onClick = {
                                        onSelectStreamUrl(aud.url)
                                        showQualityMenu = false
                                    },
                                )
                            }
                        }
                    }
                }

                IconButton(onClick = onEnterPip) {
                    Icon(Icons.Outlined.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = Color.White)
                }
            }

            if (isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }

        // Scrollable metadata, pill actions, comments preview, chapters & Up Next
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (errorMessage != null) {
                item(key = "error") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Stream error: $errorMessage",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onRetry) { Text("Retry") }
                                Button(
                                    onClick = { onSwitchEngine(StreamEngine.YTDLP) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onBackground,
                                    ),
                                ) {
                                    Text("Try yt-dlp")
                                }
                            }
                        }
                    }
                }
            }

            // Title + views/date + expandable description
            item(key = "title_meta") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { descriptionExpanded = !descriptionExpanded }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(4.dp))
                    val stats = buildList {
                        val v = Formatters.formatViews(displayViews)
                        if (v.isNotBlank()) add(v)
                        if (displayUploaded.isNotBlank()) add(displayUploaded)
                        add(if (descriptionExpanded) "less" else "...more")
                    }.joinToString(" • ")
                    Text(
                        text = stats,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AnimatedVisibility(visible = descriptionExpanded && !details?.description.isNullOrBlank()) {
                        Text(
                            text = details?.description.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }

            // Channel row with pill Subscribe/Subscribed button (matches Flow VideoPlayer)
            item(key = "channel_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ChannelAvatar(
                        url = displayAvatar,
                        name = displayChannel,
                        size = 40.dp,
                        onClick = if (displayChannelUrl.isNotBlank()) ({ onChannelClick(displayChannelUrl) }) else null,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable(enabled = displayChannelUrl.isNotBlank()) { onChannelClick(displayChannelUrl) },
                    ) {
                        Text(
                            text = displayChannel,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subs = Formatters.formatCount(details?.subscriberCount ?: -1L)
                        if (subs.isNotBlank()) {
                            Text(
                                text = subs,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Button(
                        onClick = onToggleSubscribe,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceContainerHigh
                            else MaterialTheme.colorScheme.primary,
                            contentColor = if (isSubscribed) MaterialTheme.colorScheme.onBackground
                            else MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = if (isSubscribed) "Subscribed" else "Subscribe",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            // Action pills row: split Like | Dislike, Save, Download, Share, Switch Engine
            item(key = "action_pills") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Split Like | Dislike pill
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Row(
                            modifier = Modifier.height(38.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .clickable(onClick = onToggleLike)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                    contentDescription = "Like",
                                    modifier = Modifier.size(18.dp),
                                )
                                val likes = Formatters.formatCount(details?.likeCount ?: -1L)
                                if (likes.isNotBlank()) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(likes, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            VerticalDivider(
                                modifier = Modifier.height(20.dp),
                                color = MaterialTheme.colorScheme.outline,
                            )
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ThumbDown,
                                    contentDescription = "Dislike",
                                    modifier = Modifier.size(18.dp),
                                )
                                val dislikesVal = if (rydDislikeCount >= 0L) rydDislikeCount else (details?.dislikeCount ?: -1L)
                                val dislikes = Formatters.formatCount(dislikesVal)
                                if (dislikes.isNotBlank()) {
                                    Spacer(Modifier.width(5.dp))
                                    Text(dislikes, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    PlayerActionPill(
                        icon = if (isWatchLater) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        label = if (isWatchLater) "Saved" else "Save",
                        onClick = onOpenSaveDialog,
                    )

                    if (sponsorSegmentsCount > 0) {
                        PlayerActionPill(
                            icon = Icons.Outlined.SwapHoriz,
                            label = "SponsorBlock ($sponsorSegmentsCount)",
                            onClick = {},
                        )
                    }

                    PlayerActionPill(
                        icon = Icons.Outlined.Download,
                        label = "Download",
                        onClick = { onOpenDownload(video.copy(title = displayTitle, channelName = displayChannel)) },
                    )

                    PlayerActionPill(
                        icon = Icons.Outlined.Share,
                        label = "Share",
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, video.url)
                            }
                            context.startActivity(Intent.createChooser(send, "Share video"))
                        },
                    )

                    val nextEngine = if (details?.resolvedBy == StreamEngine.YTDLP) StreamEngine.NEWPIPE else StreamEngine.YTDLP
                    PlayerActionPill(
                        icon = Icons.Outlined.SwapHoriz,
                        label = "Use ${nextEngine.shortLabel}",
                        onClick = { onSwitchEngine(nextEngine) },
                    )
                }
            }

            // Chapters horizontal strip
            val chapters = details?.chapters.orEmpty()
            if (chapters.isNotEmpty()) {
                item(key = "chapters") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(chapters) { ch ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    exoPlayer.seekTo(ch.startSeconds * 1000L)
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = Formatters.formatDuration(ch.startSeconds),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = ch.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Flow-style rounded Comments preview card
            item(key = "comments_preview") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .clickable {
                            showCommentsSheet = true
                            onLoadComments()
                        },
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (comments.isNotEmpty()) "Comments • ${comments.size}+" else "Comments",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(6.dp))
                        val preview = comments.firstOrNull()
                        if (preview != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ChannelAvatar(url = preview.authorAvatarUrl, name = preview.author, size = 24.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = preview.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Text(
                                text = "Tap to load comments via NewPipeExtractor",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Related Up Next videos
            val related = details?.relatedVideos.orEmpty()
            if (related.isNotEmpty()) {
                item(key = "up_next_spacer") { Spacer(Modifier.height(6.dp)) }
                items(related, key = { "rel_${it.id}" }) { rel ->
                    CompactVideoRow(
                        video = rel,
                        onClick = { onRelatedClick(rel) },
                        onDownloadClick = { onOpenDownload(rel) },
                    )
                }
            }
        }
    }

    if (showCommentsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCommentsSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text("Comments", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                when {
                    isLoadingComments -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                    comments.isEmpty() -> Text(
                        text = "No comments found or comments are disabled.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                    else -> LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(comments) { c ->
                            Row(verticalAlignment = Alignment.Top) {
                                ChannelAvatar(url = c.authorAvatarUrl, name = c.author, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${c.author} • ${c.publishedText}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = c.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { }
    }
}

@Composable
private fun PlayerActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
