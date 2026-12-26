package io.github.ytfloss.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import io.github.ytfloss.data.community.SponsorSegment
import io.github.ytfloss.data.model.CommentItem
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.SubtitleOption
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.ui.components.ChannelAvatar
import io.github.ytfloss.ui.components.CompactVideoRow
import io.github.ytfloss.util.Formatters
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    video: VideoItem,
    details: StreamDetails?,
    exoPlayer: ExoPlayer,
    activeStreamUrl: String?,
    activeSubtitle: SubtitleOption?,
    positionMs: Long,
    durationMs: Long,
    isLoading: Boolean,
    errorMessage: String?,
    isLiked: Boolean,
    isWatchLater: Boolean,
    isSubscribed: Boolean,
    sponsorSegments: List<SponsorSegment> = emptyList(),
    pendingManualSkip: SponsorSegment? = null,
    rydDislikeCount: Long = -1L,
    seekStepSeconds: Int = 10,
    enableDoubleTapSeek: Boolean = true,
    enableSwipeGestures: Boolean = true,
    hideComments: Boolean = false,
    hideRelatedVideos: Boolean = false,
    loopVideo: Boolean = false,
    sleepTimerLabel: String = "",
    comments: List<CommentItem>,
    isLoadingComments: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onSelectQuality: (videoUrl: String, audioUrl: String?) -> Unit,
    onSelectSubtitle: (SubtitleOption?) -> Unit,
    onSkipPendingSponsor: () -> Unit,
    onSwitchEngine: (StreamEngine) -> Unit,
    onToggleLoop: () -> Unit = {},
    onSetSleepTimer: (minutes: Int) -> Unit = {},
    onSetSleepEndOfMedia: () -> Unit = {},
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
    val activity = context as? Activity
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var isFullscreen by remember { mutableStateOf(false) }
    var descriptionExpanded by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var showSubtitleMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showSleepMenu by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(playbackSpeed) {
        exoPlayer.setPlaybackSpeed(playbackSpeed)
    }

    // Clear temporary gesture/seek HUD
    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(950L)
            gestureHudText = null
        }
    }

    // Manage landscape orientation & immersive system bars for fullscreen
    LaunchedEffect(isFullscreen) {
        val act = activity ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(act.window, act.window.decorView)
        if (isFullscreen) {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(act.window, act.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val displayTitle = details?.title?.ifBlank { video.title } ?: video.title
    val displayChannel = details?.channelName?.ifBlank { video.channelName } ?: video.channelName
    val displayChannelUrl = details?.channelUrl?.ifBlank { video.channelUrl } ?: video.channelUrl
    val displayAvatar = details?.channelAvatarUrl ?: video.channelAvatarUrl
    val displayViews = details?.viewCount?.takeIf { it >= 0L } ?: video.viewCount
    val displayUploaded = details?.uploadedText?.ifBlank { video.uploadedText } ?: video.uploadedText
    val bestAudioUrl = details?.audioStreams?.maxByOrNull { it.bitrateKbps }?.url

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Player frame with double-tap seek & vertical brightness/volume swipe gestures
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFullscreen) Modifier.fillMaxSize() else Modifier.aspectRatio(16f / 9f))
                .background(Color.Black)
                .pointerInput(enableDoubleTapSeek, seekStepSeconds) {
                    if (!enableDoubleTapSeek) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            val isRight = offset.x > size.width / 2f
                            val deltaMs = if (isRight) seekStepSeconds * 1000L else -seekStepSeconds * 1000L
                            val target = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            gestureHudText = if (isRight) "+${seekStepSeconds}s »" else "« -${seekStepSeconds}s"
                        },
                    )
                }
                .pointerInput(enableSwipeGestures) {
                    if (!enableSwipeGestures) return@pointerInput
                    detectVerticalDragGestures { change, dragAmount ->
                        val isLeft = change.position.x < size.width / 2f
                        if (isLeft) {
                            // Brightness adjustment
                            val window = activity?.window ?: return@detectVerticalDragGestures
                            val attrs = window.attributes
                            val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                            val next = (current - dragAmount / 600f).coerceIn(0.05f, 1f)
                            attrs.screenBrightness = next
                            window.attributes = attrs
                            gestureHudText = "Brightness ${(next * 100).toInt()}%"
                        } else {
                            // Volume adjustment
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            if (kotlin.math.abs(dragAmount) > 14f) {
                                val step = if (dragAmount < 0) 1 else -1
                                val next = (curVol + step).coerceIn(0, maxVol)
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                gestureHudText = "Volume ${(next * 100 / maxVol)}%"
                            }
                        }
                    }
                },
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

            // Top overlay controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { if (isFullscreen) isFullscreen = false else onBack() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(Modifier.weight(1f))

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
                }

                // Captions/Subtitles picker
                if (details != null && details.subtitles.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { showSubtitleMenu = true }) {
                            Icon(
                                imageVector = Icons.Outlined.ClosedCaption,
                                contentDescription = "Captions",
                                tint = if (activeSubtitle != null) Color(0xFFFF4154) else Color.White,
                            )
                        }
                        DropdownMenu(expanded = showSubtitleMenu, onDismissRequest = { showSubtitleMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Off" + if (activeSubtitle == null) "  ✓" else "") },
                                onClick = {
                                    onSelectSubtitle(null)
                                    showSubtitleMenu = false
                                },
                            )
                            details.subtitles.take(12).forEach { sub ->
                                val tag = if (sub.isAutoGenerated) " (auto)" else ""
                                DropdownMenuItem(
                                    text = { Text("${sub.languageName}$tag" + if (activeSubtitle?.url == sub.url) "  ✓" else "") },
                                    onClick = {
                                        onSelectSubtitle(sub)
                                        showSubtitleMenu = false
                                    },
                                )
                            }
                        }
                    }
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

                // Quality selector including adaptive 1080p/1440p/2160p via MergingMediaSource
                if (details != null) {
                    Box {
                        IconButton(onClick = { showQualityMenu = true }) {
                            Icon(Icons.Outlined.HighQuality, contentDescription = "Quality", tint = Color.White)
                        }
                        DropdownMenu(expanded = showQualityMenu, onDismissRequest = { showQualityMenu = false }) {
                            details.videoStreams.distinctBy { "${it.height}_${it.isVideoOnly}" }.take(8).forEach { opt ->
                                val pairAudio = if (opt.isVideoOnly) bestAudioUrl else null
                                DropdownMenuItem(
                                    text = { Text("${opt.qualityLabel} (${opt.format})" + if (opt.url == activeStreamUrl) "  ✓" else "") },
                                    onClick = {
                                        onSelectQuality(opt.url, pairAudio)
                                        showQualityMenu = false
                                    },
                                )
                            }
                            if (!details.hlsUrl.isNullOrBlank()) {
                                DropdownMenuItem(
                                    text = { Text("Adaptive HLS" + if (details.hlsUrl == activeStreamUrl) "  ✓" else "") },
                                    onClick = {
                                        onSelectQuality(details.hlsUrl, null)
                                        showQualityMenu = false
                                    },
                                )
                            }
                        }
                    }
                }

                IconButton(onClick = onEnterPip) {
                    Icon(Icons.Outlined.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White)
                }

                IconButton(onClick = { isFullscreen = !isFullscreen }) {
                    Icon(
                        imageVector = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                        contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                        tint = Color.White,
                    )
                }
            }

            // Center gesture HUD (Brightness / Volume / ±10s Seek)
            if (gestureHudText != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Text(
                        text = gestureHudText.orEmpty(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            // Floating manual SponsorBlock Skip button
            if (pendingManualSkip != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = sponsorColorFor(pendingManualSkip.category),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 52.dp)
                        .clickable(onClick = onSkipPendingSponsor),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.SkipNext, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Skip ${pendingManualSkip.label}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.Black,
                        )
                    }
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

        if (isFullscreen) return@Column

        // Thin SponsorBlock color-coded timeline markers directly below the video frame
        if (durationMs > 0L && sponsorSegments.isNotEmpty()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color(0xFF1F1F1F)),
            ) {
                val progressFrac = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                drawRect(
                    color = Color.White.copy(alpha = 0.65f),
                    topLeft = Offset.Zero,
                    size = Size(size.width * progressFrac, size.height),
                )
                sponsorSegments.forEach { seg ->
                    val startFrac = (seg.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    val endFrac = (seg.endMs.toFloat() / durationMs.toFloat()).coerceIn(startFrac, 1f)
                    drawRect(
                        color = sponsorColorFor(seg.category),
                        topLeft = Offset(size.width * startFrac, 0f),
                        size = Size((size.width * (endFrac - startFrac)).coerceAtLeast(3f), size.height),
                    )
                }
            }
        }

        // Scrollable metadata, actions, chapters, comments preview, Up Next
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (errorMessage != null) {
                item(key = "error") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Stream error: $errorMessage", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onRetry) { Text("Retry") }
                                Button(
                                    onClick = { onSwitchEngine(StreamEngine.YTDLP) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onBackground,
                                    ),
                                ) { Text("Try yt-dlp") }
                            }
                        }
                    }
                }
            }

            item(key = "title_meta") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { descriptionExpanded = !descriptionExpanded }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Text(text = displayTitle, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                    Spacer(Modifier.height(4.dp))
                    val stats = buildList {
                        Formatters.formatViews(displayViews).takeIf { it.isNotBlank() }?.let(::add)
                        if (displayUploaded.isNotBlank()) add(displayUploaded)
                        add(if (descriptionExpanded) "less" else "...more")
                    }.joinToString(" • ")
                    Text(stats, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

            item(key = "channel_row") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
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
                        Text(displayChannel, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val subs = Formatters.formatCount(details?.subscriberCount ?: -1L)
                        if (subs.isNotBlank()) {
                            Text(subs, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Button(
                        onClick = onToggleSubscribe,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                            contentColor = if (isSubscribed) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        Text(if (isSubscribed) "Subscribed" else "Subscribe", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            item(key = "action_pills") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Row(modifier = Modifier.height(38.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier.clickable(onClick = onToggleLike).padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, "Like", modifier = Modifier.size(18.dp))
                                val likes = Formatters.formatCount(details?.likeCount ?: -1L)
                                if (likes.isNotBlank()) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(likes, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            VerticalDivider(modifier = Modifier.height(20.dp), color = MaterialTheme.colorScheme.outline)
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.ThumbDown, "Dislike", modifier = Modifier.size(18.dp))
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
                    PlayerActionPill(
                        icon = Icons.Outlined.SwapHoriz,
                        label = if (loopVideo) "Loop: ON" else "Loop",
                        onClick = onToggleLoop,
                    )
                    Box {
                        PlayerActionPill(
                            icon = Icons.Outlined.Speed,
                            label = if (sleepTimerLabel.isNotBlank()) "Sleep $sleepTimerLabel" else "Sleep",
                            onClick = { showSleepMenu = true },
                        )
                        DropdownMenu(expanded = showSleepMenu, onDismissRequest = { showSleepMenu = false }) {
                            listOf(15, 30, 45, 60).forEach { mins ->
                                DropdownMenuItem(
                                    text = { Text("${mins} minutes") },
                                    onClick = {
                                        onSetSleepTimer(mins)
                                        showSleepMenu = false
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("End of video") },
                                onClick = {
                                    onSetSleepEndOfMedia()
                                    showSleepMenu = false
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Off") },
                                onClick = {
                                    onSetSleepTimer(0)
                                    showSleepMenu = false
                                },
                            )
                        }
                    }
                    if (sponsorSegments.isNotEmpty()) {
                        PlayerActionPill(Icons.Outlined.SkipNext, "SB (${sponsorSegments.size})", onSkipPendingSponsor)
                    }
                    PlayerActionPill(Icons.Outlined.Download, "Download") {
                        onOpenDownload(video.copy(title = displayTitle, channelName = displayChannel))
                    }
                    PlayerActionPill(Icons.Outlined.Share, "Share") {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, video.url)
                        }
                        context.startActivity(Intent.createChooser(send, "Share video"))
                    }
                    val nextEngine = if (details?.resolvedBy == StreamEngine.YTDLP) StreamEngine.NEWPIPE else StreamEngine.YTDLP
                    PlayerActionPill(Icons.Outlined.SwapHoriz, "Use ${nextEngine.shortLabel}") { onSwitchEngine(nextEngine) }
                }
            }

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
                                modifier = Modifier.clickable { exoPlayer.seekTo(ch.startSeconds * 1000L) },
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(Formatters.formatDuration(ch.startSeconds), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(6.dp))
                                    Text(ch.title, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            if (!hideComments) {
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
                            )
                            Spacer(Modifier.height(6.dp))
                            val preview = comments.firstOrNull()
                            if (preview != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    ChannelAvatar(url = preview.authorAvatarUrl, name = preview.author, size = 24.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text(preview.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            } else {
                                Text("Tap to load comments via NewPipeExtractor", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            val related = details?.relatedVideos.orEmpty()
            if (!hideRelatedVideos && related.isNotEmpty()) {
                item(key = "up_next_spacer") { Spacer(Modifier.height(6.dp)) }
                items(related, key = { "rel_${it.id}" }) { rel ->
                    CompactVideoRow(video = rel, onClick = { onRelatedClick(rel) }, onDownloadClick = { onOpenDownload(rel) })
                }
            }
        }
    }

    if (showCommentsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCommentsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Text("Comments", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                when {
                    isLoadingComments -> Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    comments.isEmpty() -> Text("No comments found or comments are disabled.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                        items(comments) { c ->
                            Row(verticalAlignment = Alignment.Top) {
                                ChannelAvatar(url = c.authorAvatarUrl, name = c.author, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${c.author} • ${c.publishedText}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(3.dp))
                                    Text(c.text, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sponsorColorFor(category: String): Color = when (category) {
    "sponsor" -> Color(0xFF00D400)
    "selfpromo" -> Color(0xFFFFFF00)
    "interaction" -> Color(0xFFCC00FF)
    "intro" -> Color(0xFF00FFFF)
    "outro" -> Color(0xFF0202ED)
    "preview" -> Color(0xFF008FD6)
    "music_offtopic" -> Color(0xFFFF9900)
    else -> Color(0xFFFF4154)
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
        modifier = Modifier.height(38.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
