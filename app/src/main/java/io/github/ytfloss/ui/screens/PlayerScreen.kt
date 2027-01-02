package io.github.ytfloss.ui.screens

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import io.github.ytfloss.data.community.SponsorSegment
import io.github.ytfloss.data.model.CommentItem
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.SubtitleOption
import io.github.ytfloss.data.model.UserControlHelpers
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.data.playback.PlaybackHelpers
import io.github.ytfloss.ui.components.ChannelAvatar
import io.github.ytfloss.ui.components.CompactVideoRow
import io.github.ytfloss.util.Formatters
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DRAG_ZONE_NONE = 0
private const val DRAG_ZONE_MINIMIZE = 1
private const val DRAG_ZONE_BRIGHTNESS = 2
private const val DRAG_ZONE_VOLUME = 3

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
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
    isPlaying: Boolean = exoPlayer.isPlaying,
    isBuffering: Boolean = false,
    bufferedProgress: Float = 0f,
    bufferedAheadMs: Long = 0L,
    showBufferIndicator: Boolean = true,
    isAtLiveEdge: Boolean = true,
    isLiveSeekable: Boolean = false,
    liveOffsetMs: Long = 0L,
    defaultPlaybackSpeed: Float = 1.0f,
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
    onSeekToLive: () -> Unit = {},
    onSeekBy: ((Long) -> Unit)? = null,
    onSeekTo: ((Long) -> Unit)? = null,
    onSwitchToAudio: () -> Unit = {},
    onSwitchEngine: (StreamEngine) -> Unit,
    onPlayNext: () -> Unit = {},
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
    val haptics = LocalHapticFeedback.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val scope = rememberCoroutineScope()

    var isFullscreen by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var unlockPillVisible by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var descriptionExpanded by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var showSubtitleMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showSleepMenu by remember { mutableStateOf(false) }

    var resizeModeIndex by remember { mutableIntStateOf(0) } // 0=FIT, 1=ZOOM, 2=FILL
    val resizeMode = when (resizeModeIndex) {
        1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
    val resizeLabel = when (resizeModeIndex) {
        1 -> "Zoom"
        2 -> "Fill"
        else -> "Fit"
    }

    var playbackSpeed by remember(video.id, defaultPlaybackSpeed) {
        mutableFloatStateOf(exoPlayer.playbackParameters.speed.takeIf { it > 0f && it != 1.0f } ?: defaultPlaybackSpeed)
    }
    var speedBeforeBoost by remember { mutableFloatStateOf(playbackSpeed) }
    var isHoldingSpeedBoost by remember { mutableStateOf(false) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

    var gestureHudText by remember { mutableStateOf<String?>(null) }
    var cumulativeSeekSeconds by remember { mutableIntStateOf(0) }
    val minimizeOffsetY = remember { Animatable(0f) }

    val anyMenuOpen = showQualityMenu || showSubtitleMenu || showSpeedMenu || showSleepMenu

    // Auto-hide unified controls overlay after 3.5s while playing
    LaunchedEffect(controlsVisible, isPlaying, isScrubbing, isLocked, anyMenuOpen, interactionTick, isLoading) {
        if (controlsVisible && isPlaying && !isScrubbing && !isLocked && !anyMenuOpen && !isLoading) {
            delay(3500L)
            controlsVisible = false
        }
    }

    // Auto-hide floating unlock pill when screen is locked
    LaunchedEffect(unlockPillVisible, isLocked) {
        if (isLocked && unlockPillVisible) {
            delay(2600L)
            unlockPillVisible = false
        }
    }

    // Clear temporary gesture/seek HUD and reset cumulative seek counter
    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(950L)
            gestureHudText = null
            cumulativeSeekSeconds = 0
        }
    }

    // Apply selected playback speed when not holding 2x boost
    LaunchedEffect(playbackSpeed) {
        if (!isHoldingSpeedBoost) {
            exoPlayer.setPlaybackSpeed(playbackSpeed)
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
            if (isHoldingSpeedBoost) {
                exoPlayer.setPlaybackSpeed(speedBeforeBoost)
            }
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(act.window, act.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val isLive = video.isLive || details?.isLive == true
    val displayTitle = details?.title?.ifBlank { video.title } ?: video.title
    val displayChannel = details?.channelName?.ifBlank { video.channelName } ?: video.channelName
    val displayChannelUrl = details?.channelUrl?.ifBlank { video.channelUrl } ?: video.channelUrl
    val displayAvatar = details?.channelAvatarUrl ?: video.channelAvatarUrl
    val displayViews = details?.viewCount?.takeIf { it >= 0L } ?: video.viewCount
    val displayUploaded = Formatters.formatUploadDate(details?.uploadedText?.ifBlank { video.uploadedText } ?: video.uploadedText)
    val bestAudioUrl = remember(details) {
        details?.audioStreams?.filter { !it.isHls && !it.isDash }?.maxByOrNull { it.bitrateKbps }?.url
    }
    val chapters = remember(details?.chapters, details?.description, details?.durationSeconds) {
        val explicit = details?.chapters.orEmpty()
        if (explicit.isNotEmpty()) {
            explicit
        } else {
            UserControlHelpers.parseDescriptionChapters(
                description = details?.description.orEmpty(),
                durationSeconds = details?.durationSeconds ?: 0L,
            )
        }
    }
    val relatedVideos = remember(details?.relatedVideos) {
        details?.relatedVideos.orEmpty().distinctBy { it.id }
    }

    val effectiveProgress = if (isScrubbing) {
        scrubProgress
    } else if (durationMs > 0L && (!isLive || isLiveSeekable)) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else if (isLive && isAtLiveEdge) {
        1f
    } else 0f

    val effectivePositionMs = if (isScrubbing && durationMs > 0L) {
        (scrubProgress * durationMs).toLong()
    } else positionMs

    val activeChapterSec = effectivePositionMs / 1000L
    val activeChapter = remember(chapters, activeChapterSec) {
        UserControlHelpers.findActiveChapter(chapters, activeChapterSec)
    }

    val liveBehindLabel = remember(isLive, isAtLiveEdge, liveOffsetMs) {
        if (isLive && !isAtLiveEdge) UserControlHelpers.formatLiveBehindLabel(liveOffsetMs) else ""
    }

    val seekByDelta: (Long) -> Unit = { deltaMs ->
        if (isLive && !isLiveSeekable) {
            gestureHudText = "DVR off for this live stream"
        } else if (onSeekBy != null) {
            onSeekBy(deltaMs)
        } else {
            val dur = exoPlayer.duration.takeIf { it > 0L }
            if (isLive) {
                val target = UserControlHelpers.computeLiveSeekTarget(exoPlayer.currentPosition, deltaMs, dur ?: 0L)
                if (target == null) onSeekToLive() else exoPlayer.seekTo(target)
            } else {
                val target = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
                exoPlayer.seekTo(if (dur != null) target.coerceAtMost(dur) else target)
            }
        }
        interactionTick++
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Unified Player Frame (single tap toggle, double tap seek, hold-to-2x, edge brightness/volume, center drag-to-minimize)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFullscreen) Modifier.fillMaxSize() else Modifier.aspectRatio(16f / 9f))
                .graphicsLayer {
                    translationY = if (!isFullscreen) minimizeOffsetY.value else 0f
                }
                .background(Color.Black)
                .pointerInput(isLocked, enableDoubleTapSeek, seekStepSeconds, playbackSpeed, isLive, isLiveSeekable, isAtLiveEdge) {
                    detectTapGestures(
                        onTap = {
                            if (isLocked) {
                                unlockPillVisible = !unlockPillVisible
                            } else {
                                controlsVisible = !controlsVisible
                                interactionTick++
                            }
                        },
                        onDoubleTap = { offset ->
                            if (isLocked || !enableDoubleTapSeek) return@detectTapGestures
                            if (isLive && !isLiveSeekable) {
                                gestureHudText = "DVR off"
                                return@detectTapGestures
                            }
                            val isRight = offset.x > size.width / 2f
                            val step = if (isRight) seekStepSeconds else -seekStepSeconds
                            val nextTotal = if ((isRight && cumulativeSeekSeconds > 0) || (!isRight && cumulativeSeekSeconds < 0)) {
                                cumulativeSeekSeconds + step
                            } else {
                                step
                            }
                            cumulativeSeekSeconds = nextTotal
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            seekByDelta(step * 1000L)
                            gestureHudText = if (isRight) "+${nextTotal}s »" else "« ${nextTotal}s"
                        },
                        onPress = {
                            if (isLocked || (isLive && isAtLiveEdge)) {
                                tryAwaitRelease()
                                return@detectTapGestures
                            }
                            var boosted = false
                            val boostJob = scope.launch {
                                delay(420L)
                                boosted = true
                                speedBeforeBoost = playbackSpeed
                                isHoldingSpeedBoost = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                exoPlayer.setPlaybackSpeed(2.0f)
                            }
                            tryAwaitRelease()
                            boostJob.cancel()
                            if (boosted) {
                                isHoldingSpeedBoost = false
                                exoPlayer.setPlaybackSpeed(speedBeforeBoost)
                            }
                        },
                    )
                }
                .pointerInput(isLocked, isFullscreen, enableSwipeGestures) {
                    var dragZone = DRAG_ZONE_NONE
                    detectVerticalDragGestures(
                        onDragStart = { startOffset ->
                            dragZone = when {
                                isLocked -> DRAG_ZONE_NONE
                                !isFullscreen && (!enableSwipeGestures || startOffset.x in (size.width * 0.32f)..(size.width * 0.68f)) ->
                                    DRAG_ZONE_MINIMIZE
                                enableSwipeGestures && startOffset.x < size.width * 0.5f ->
                                    DRAG_ZONE_BRIGHTNESS
                                enableSwipeGestures ->
                                    DRAG_ZONE_VOLUME
                                else -> DRAG_ZONE_NONE
                            }
                        },
                        onDragEnd = {
                            if (dragZone == DRAG_ZONE_MINIMIZE) {
                                if (minimizeOffsetY.value > 135f) {
                                    onBack()
                                }
                                scope.launch {
                                    minimizeOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                }
                            }
                            dragZone = DRAG_ZONE_NONE
                        },
                        onDragCancel = {
                            if (dragZone == DRAG_ZONE_MINIMIZE) {
                                scope.launch {
                                    minimizeOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                }
                            }
                            dragZone = DRAG_ZONE_NONE
                        },
                        onVerticalDrag = { change, dragAmount ->
                            when (dragZone) {
                                DRAG_ZONE_MINIMIZE -> {
                                    change.consume()
                                    val next = (minimizeOffsetY.value + dragAmount).coerceIn(0f, 340f)
                                    scope.launch { minimizeOffsetY.snapTo(next) }
                                }
                                DRAG_ZONE_BRIGHTNESS -> {
                                    val window = activity?.window ?: return@detectVerticalDragGestures
                                    val attrs = window.attributes
                                    val current = if (attrs.screenBrightness < 0f) 0.5f else attrs.screenBrightness
                                    val next = (current - dragAmount / 600f).coerceIn(0.05f, 1f)
                                    attrs.screenBrightness = next
                                    window.attributes = attrs
                                    gestureHudText = "Brightness ${(next * 100).toInt()}%"
                                }
                                DRAG_ZONE_VOLUME -> {
                                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    if (abs(dragAmount) > 14f) {
                                        val step = if (dragAmount < 0) 1 else -1
                                        val next = (curVol + step).coerceIn(0, maxVol)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                                        gestureHudText = "Volume ${(next * 100 / maxVol)}%"
                                    }
                                }
                            }
                        },
                    )
                },
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        this.resizeMode = resizeMode
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) view.player = exoPlayer
                    if (view.resizeMode != resizeMode) view.resizeMode = resizeMode
                },
                onRelease = { view ->
                    view.player = null
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Hold-to-2x speed indicator pill
            androidx.compose.animation.AnimatedVisibility(
                visible = isHoldingSpeedBoost,
                enter = fadeIn() + scaleIn(initialScale = 0.9f),
                exit = fadeOut() + scaleOut(targetScale = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.8f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "2x",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                        )
                        Icon(
                            imageVector = Icons.Outlined.FastForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // Unified Auto-Hiding Compose Controls Overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = controlsVisible && !isLocked,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.74f),
                                0.3f to Color.Black.copy(alpha = 0.22f),
                                0.7f to Color.Black.copy(alpha = 0.28f),
                                1f to Color.Black.copy(alpha = 0.84f),
                            ),
                        )
                        .then(if (isFullscreen) Modifier.displayCutoutPadding() else Modifier),
                ) {
                    // Top bar: minimize/back, fullscreen title, engine badge, aspect ratio, lock, CC, speed, quality
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { if (isFullscreen) isFullscreen = false else onBack() }) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.AutoMirrored.Outlined.ArrowBack else Icons.Outlined.KeyboardArrowDown,
                                contentDescription = if (isFullscreen) "Exit fullscreen" else "Minimize player",
                                tint = Color.White,
                                modifier = Modifier.size(if (isFullscreen) 24.dp else 28.dp),
                            )
                        }

                        if (isFullscreen) {
                            Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = displayChannel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }

                        if (details != null && !isFullscreen) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.55f),
                            ) {
                                Text(
                                    text = if (details.resolvedBy == StreamEngine.YTDLP) "yt-dlp" else "NewPipe",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }

                        // Aspect ratio / zoom toggle
                        IconButton(
                            onClick = {
                                resizeModeIndex = (resizeModeIndex + 1) % 3
                                val nextLabel = when (resizeModeIndex) {
                                    1 -> "Zoom"
                                    2 -> "Fill"
                                    else -> "Fit"
                                }
                                gestureHudText = "Screen: $nextLabel"
                                interactionTick++
                            },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AspectRatio,
                                contentDescription = "Aspect ratio: $resizeLabel",
                                tint = if (resizeModeIndex != 0) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        // Screen lock button
                        IconButton(
                            onClick = {
                                isLocked = true
                                controlsVisible = false
                                unlockPillVisible = true
                            },
                            modifier = Modifier.size(38.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LockOpen,
                                contentDescription = "Lock controls",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        // Captions/Subtitles picker
                        if (details != null && details.subtitles.isNotEmpty()) {
                            Box {
                                IconButton(
                                    onClick = {
                                        showSubtitleMenu = true
                                        interactionTick++
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ClosedCaption,
                                        contentDescription = "Captions",
                                        tint = if (activeSubtitle != null) Color(0xFFFF4154) else Color.White,
                                        modifier = Modifier.size(21.dp),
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
                            if (playbackSpeed != 1.0f) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            showSpeedMenu = true
                                            interactionTick++
                                        },
                                ) {
                                    Text(
                                        text = PlaybackHelpers.formatSpeedLabel(playbackSpeed),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = {
                                        showSpeedMenu = true
                                        interactionTick++
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Speed,
                                        contentDescription = "Playback speed",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            // Handled below via Spotify-style ruler speed slider sheet
                        }

                        // Quality selector (adaptive 1080p/1440p/2160p via MergingMediaSource)
                        if (details != null) {
                            Box {
                                IconButton(
                                    onClick = {
                                        showQualityMenu = true
                                        interactionTick++
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.HighQuality,
                                        contentDescription = "Quality",
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }
                                DropdownMenu(expanded = showQualityMenu, onDismissRequest = { showQualityMenu = false }) {
                                    details.videoStreams.distinctBy { "${it.height}_${it.isVideoOnly}" }.take(8).forEach { opt ->
                                        val pairAudio = if (opt.isVideoOnly) bestAudioUrl else null
                                        val displayLabel = if (opt.isVideoOnly && pairAudio != null) {
                                            opt.qualityLabel.replace(" (video only)", "")
                                        } else {
                                            opt.qualityLabel
                                        }
                                        DropdownMenuItem(
                                            text = { Text("$displayLabel (${opt.format})" + if (opt.url == activeStreamUrl) "  ✓" else "") },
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
                    }

                    // Center transport controls row
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isFullscreen) 32.dp else 18.dp),
                    ) {
                        val seekEnabled = !isLive || isLiveSeekable
                        IconButton(
                            onClick = {
                                seekByDelta(-seekStepSeconds * 1000L)
                                gestureHudText = if (seekEnabled) "« -${seekStepSeconds}s" else "DVR off"
                            },
                            enabled = seekEnabled,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = if (seekEnabled) 0.42f else 0.18f)),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FastRewind,
                                contentDescription = "Rewind ${seekStepSeconds}s",
                                tint = Color.White.copy(alpha = if (seekEnabled) 1f else 0.35f),
                                modifier = Modifier.size(28.dp),
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .clickable {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    interactionTick++
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isLoading || isBuffering) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 3.dp,
                                    modifier = Modifier.size(32.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(38.dp),
                                )
                            }
                        }

                        val forwardEnabled = !isLive || (isLiveSeekable && !isAtLiveEdge)
                        IconButton(
                            onClick = {
                                seekByDelta(seekStepSeconds * 1000L)
                                gestureHudText = if (forwardEnabled) "+${seekStepSeconds}s »" else "At live edge"
                            },
                            enabled = forwardEnabled,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = if (forwardEnabled) 0.42f else 0.18f)),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FastForward,
                                contentDescription = "Forward ${seekStepSeconds}s",
                                tint = Color.White.copy(alpha = if (forwardEnabled) 1f else 0.35f),
                                modifier = Modifier.size(28.dp),
                            )
                        }

                        if (relatedVideos.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    onPlayNext()
                                    interactionTick++
                                },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.42f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SkipNext,
                                    contentDescription = "Next video",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }

                    // Bottom bar: active chapter pill, timestamps / live DVR pills, PiP, fullscreen, scrubbable timeline
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isLive) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (isAtLiveEdge) Color.Transparent else Color.White.copy(alpha = 0.2f))
                                        .clickable(enabled = !isAtLiveEdge) {
                                            onSeekToLive()
                                            gestureHudText = "LIVE"
                                            interactionTick++
                                        }
                                        .padding(horizontal = if (isAtLiveEdge) 0.dp else 8.dp, vertical = 3.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (isAtLiveEdge) Color(0xFFE53935) else Color.White.copy(alpha = 0.7f)),
                                    )
                                    Text(
                                        text = when {
                                            isAtLiveEdge -> "LIVE"
                                            liveBehindLabel.isNotBlank() -> "GO LIVE $liveBehindLabel"
                                            else -> "GO LIVE"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                    )
                                }
                                if (!isLiveSeekable) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "DVR off",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.6f),
                                    )
                                }
                                if (showBufferIndicator) {
                                    val bufLabel = UserControlHelpers.formatBufferBadge(bufferedAheadMs, isBuffering)
                                    if (bufLabel.isNotBlank()) {
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (isBuffering) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f),
                                        ) {
                                            Text(
                                                text = bufLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "${Formatters.formatDuration(effectivePositionMs / 1000L)} / ${Formatters.formatDuration(durationMs / 1000L)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White,
                                )
                                if (showBufferIndicator) {
                                    val bufLabel = UserControlHelpers.formatBufferBadge(bufferedAheadMs, isBuffering)
                                    if (bufLabel.isNotBlank()) {
                                        Spacer(Modifier.width(6.dp))
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (isBuffering) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f),
                                        ) {
                                            Text(
                                                text = bufLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = Color.White,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (activeChapter != null) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "• ${activeChapter.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                Spacer(Modifier.weight(1f))
                            }

                            IconButton(
                                onClick = onEnterPip,
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureInPictureAlt,
                                    contentDescription = "PiP",
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    isFullscreen = !isFullscreen
                                    interactionTick++
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = if (isFullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                                    contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }

                        if (isLive && isLiveSeekable) {
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                listOf(
                                    "-1m" to -60_000L,
                                    "-${seekStepSeconds}s" to -(seekStepSeconds * 1000L),
                                    "+${seekStepSeconds}s" to (seekStepSeconds * 1000L),
                                    if (seekStepSeconds == 30) "+1m" to 60_000L else "+30s" to 30_000L,
                                ).forEach { (label, deltaMs) ->
                                    val pillEnabled = deltaMs < 0L || !isAtLiveEdge
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color.Black.copy(alpha = if (pillEnabled) 0.50f else 0.22f),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable(enabled = pillEnabled) {
                                                seekByDelta(deltaMs)
                                                gestureHudText = label
                                            },
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color.White.copy(alpha = if (pillEnabled) 0.95f else 0.35f),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                                if (!isAtLiveEdge) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = Color(0xFFE53935).copy(alpha = 0.85f),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable {
                                                onSeekToLive()
                                                gestureHudText = "LIVE"
                                                interactionTick++
                                            },
                                    ) {
                                        Text(
                                            text = "LIVE",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }

                        if ((!isLive || isLiveSeekable) && durationMs > 0L) {
                            val primaryColor = if (isLive) Color(0xFFE53935) else MaterialTheme.colorScheme.primary
                            val interactionSource = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(28.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                // Custom dual-track + SponsorBlock segment timeline underneath Slider
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                        .height(4.dp),
                                ) {
                                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = 0.28f),
                                        topLeft = Offset.Zero,
                                        size = size,
                                        cornerRadius = radius,
                                    )
                                    val buf = bufferedProgress.coerceIn(0f, 1f)
                                    if (buf > 0f) {
                                        drawRoundRect(
                                            color = Color.White.copy(alpha = 0.50f),
                                            topLeft = Offset.Zero,
                                            size = Size(size.width * buf, size.height),
                                            cornerRadius = radius,
                                        )
                                    }
                                    drawRoundRect(
                                        color = primaryColor,
                                        topLeft = Offset.Zero,
                                        size = Size(size.width * effectiveProgress.coerceIn(0f, 1f), size.height),
                                        cornerRadius = radius,
                                    )
                                    if (!isLive) {
                                        sponsorSegments.forEach { seg ->
                                            val startFrac = (seg.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                            val endFrac = (seg.endMs.toFloat() / durationMs.toFloat()).coerceIn(startFrac, 1f)
                                            drawRect(
                                                color = sponsorColorFor(seg.category),
                                                topLeft = Offset(size.width * startFrac, 0f),
                                                size = Size((size.width * (endFrac - startFrac)).coerceAtLeast(4f), size.height),
                                            )
                                        }
                                    }
                                }

                                Slider(
                                    value = effectiveProgress,
                                    onValueChange = { v ->
                                        isScrubbing = true
                                        scrubProgress = v
                                        interactionTick++
                                    },
                                    onValueChangeFinished = {
                                        if (durationMs > 0L) {
                                            val targetMs = (scrubProgress * durationMs).toLong()
                                            if (onSeekTo != null) {
                                                onSeekTo(targetMs)
                                            } else if (isLive && targetMs >= (durationMs - 4_000L)) {
                                                onSeekToLive()
                                            } else {
                                                exoPlayer.seekTo(targetMs)
                                            }
                                        }
                                        isScrubbing = false
                                        interactionTick++
                                    },
                                    interactionSource = interactionSource,
                                    colors = SliderDefaults.colors(
                                        thumbColor = primaryColor,
                                        activeTrackColor = Color.Transparent,
                                        inactiveTrackColor = Color.Transparent,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }

            // Locked-screen floating unlock pill
            androidx.compose.animation.AnimatedVisibility(
                visible = isLocked && unlockPillVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.78f),
                    modifier = Modifier.clickable {
                        isLocked = false
                        unlockPillVisible = false
                        controlsVisible = true
                        interactionTick++
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "Unlock",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Tap to unlock",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                    }
                }
            }

            // Center gesture HUD (Brightness / Volume / Seek / Aspect Ratio)
            if (gestureHudText != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.76f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 52.dp),
                ) {
                    Text(
                        text = gestureHudText.orEmpty(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    )
                }
            }

            // Floating manual SponsorBlock Skip button
            if (pendingManualSkip != null && !isLocked) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = sponsorColorFor(pendingManualSkip.category),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = if (controlsVisible) 58.dp else 14.dp)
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

            // Initial extraction or mid-stream rebuffering spinner when controls are hidden/locked
            if ((isLoading || isBuffering) && (!controlsVisible || isLocked)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (isLoading) 0.45f else 0.25f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        if (showBufferIndicator) {
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.65f),
                            ) {
                                Text(
                                    text = if (isLoading) "Loading stream…" else "Buffering…",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isFullscreen) return@Column

        // Always-on slim timeline + SponsorBlock markers directly below video frame when controls are auto-hidden
        if ((!isLive || isLiveSeekable) && durationMs > 0L && (!controlsVisible || isLocked)) {
            val primaryColor = if (isLive) Color(0xFFE53935) else MaterialTheme.colorScheme.primary
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color(0xFF1F1F1F)),
            ) {
                val bufFrac = bufferedProgress.coerceIn(0f, 1f)
                if (bufFrac > 0f) {
                    drawRect(
                        color = Color.White.copy(alpha = 0.35f),
                        topLeft = Offset.Zero,
                        size = Size(size.width * bufFrac, size.height),
                    )
                }
                drawRect(
                    color = primaryColor,
                    topLeft = Offset.Zero,
                    size = Size(size.width * effectiveProgress.coerceIn(0f, 1f), size.height),
                )
                if (!isLive) {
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
        }

        // Scrollable metadata, actions, chapters, comments preview, Up Next
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .navigationBarsPadding(),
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
                            if (errorMessage.contains("LOGIN_REQUIRED", ignoreCase = true) ||
                                errorMessage.contains("not a bot", ignoreCase = true) ||
                                errorMessage.contains("Sign in to confirm", ignoreCase = true)
                            ) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Tip: Sign in via Library → YouTube Account, then tap Retry or Try yt-dlp.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val fallbackEngine = if (details?.resolvedBy == StreamEngine.YTDLP) StreamEngine.NEWPIPE else StreamEngine.YTDLP
                                Button(onClick = onRetry) { Text("Retry") }
                                Button(
                                    onClick = { onSwitchEngine(fallbackEngine) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onBackground,
                                    ),
                                ) { Text("Try ${fallbackEngine.shortLabel}") }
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
                        val descText = details?.description.orEmpty()
                        val richDesc = rememberRichLinkedText(
                            text = descText,
                            maxDurationSeconds = details?.durationSeconds ?: 0L,
                            onTimestampClick = { sec ->
                                if (isLive && !isLiveSeekable) {
                                    gestureHudText = "DVR off for this live stream"
                                } else {
                                    exoPlayer.seekTo(sec * 1000L)
                                }
                            },
                        )
                        Text(
                            text = richDesc,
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
                        Text(
                            text = displayChannel,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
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
                            val likeAnimEnabled = io.github.ytfloss.ui.components.areSystemAnimationsEnabled()
                            val likePopScale = remember(video.id) { Animatable(1f) }
                            val likePopTilt = remember(video.id) { Animatable(0f) }
                            LaunchedEffect(isLiked) {
                                if (isLiked && likeAnimEnabled) {
                                    likePopScale.snapTo(0.84f)
                                    likePopTilt.snapTo(-14f)
                                    launch {
                                        likePopScale.animateTo(1.26f, spring(dampingRatio = 0.45f, stiffness = 500f))
                                        likePopScale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 400f))
                                    }
                                    launch {
                                        likePopTilt.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 360f))
                                    }
                                } else {
                                    likePopScale.snapTo(1f)
                                    likePopTilt.snapTo(0f)
                                }
                            }
                            Row(
                                modifier = Modifier.clickable(onClick = onToggleLike).padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (isLiked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                                    contentDescription = "Like",
                                    tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .graphicsLayer {
                                            scaleX = likePopScale.value
                                            scaleY = likePopScale.value
                                            rotationZ = likePopTilt.value
                                        },
                                )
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
                        icon = Icons.Outlined.Headphones,
                        label = "Audio",
                        onClick = onSwitchToAudio,
                    )
                    if (!isLive) {
                        PlayerActionPill(
                            icon = Icons.Outlined.Repeat,
                            label = if (loopVideo) "Loop: ON" else "Loop",
                            highlighted = loopVideo,
                            onClick = onToggleLoop,
                        )
                    }
                    Box {
                        PlayerActionPill(
                            icon = Icons.Outlined.Bedtime,
                            label = if (sleepTimerLabel.isNotBlank()) "Sleep $sleepTimerLabel" else "Sleep",
                            highlighted = sleepTimerLabel.isNotBlank(),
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
                        PlayerActionPill(Icons.Outlined.SkipNext, "SB (${sponsorSegments.size})", onClick = onSkipPendingSponsor)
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

            if (chapters.isNotEmpty()) {
                item(key = "chapters") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(chapters) { ch ->
                            val isActive = activeChapter?.startSeconds == ch.startSeconds
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { exoPlayer.seekTo(ch.startSeconds * 1000L) },
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        Formatters.formatDuration(ch.startSeconds),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        ch.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                    )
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
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                Text("Tap to load comments via NewPipeExtractor", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (!hideRelatedVideos && relatedVideos.isNotEmpty()) {
                item(key = "up_next_spacer") { Spacer(Modifier.height(6.dp)) }
                items(relatedVideos, key = { "rel_${it.id}" }) { rel ->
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
                            var expanded by remember(c) { mutableStateOf(false) }
                            var hasOverflow by remember(c) { mutableStateOf(false) }
                            val richComment = rememberRichLinkedText(
                                text = c.text,
                                maxDurationSeconds = details?.durationSeconds ?: 0L,
                                onTimestampClick = { sec ->
                                    showCommentsSheet = false
                                    if (isLive && !isLiveSeekable) {
                                        gestureHudText = "DVR off for this live stream"
                                    } else {
                                        exoPlayer.seekTo(sec * 1000L)
                                    }
                                },
                            )
                            Row(verticalAlignment = Alignment.Top) {
                                ChannelAvatar(url = c.authorAvatarUrl, name = c.author, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    if (c.isPinned) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 2.dp)) {
                                            Icon(Icons.Filled.PushPin, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Pinned", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Text("${c.author} • ${c.publishedText}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = richComment,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = if (expanded) Int.MAX_VALUE else 4,
                                        overflow = TextOverflow.Ellipsis,
                                        onTextLayout = { if (it.hasVisualOverflow) hasOverflow = true },
                                    )
                                    if (hasOverflow) {
                                        Text(
                                            text = if (expanded) "Show less" else "Read more",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clickable { expanded = !expanded }
                                                .padding(vertical = 4.dp),
                                        )
                                    }
                                    if (c.likeCount > 0L || c.isHearted) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                            if (c.likeCount > 0L) {
                                                Icon(Icons.Outlined.ThumbUp, contentDescription = "Likes", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Spacer(Modifier.width(4.dp))
                                                Text(Formatters.formatCount(c.likeCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            if (c.isHearted) {
                                                Spacer(Modifier.width(10.dp))
                                                Icon(Icons.Filled.Favorite, contentDescription = "Hearted by creator", modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSpeedMenu) {
        val startingSpeed = remember { playbackSpeed }
        var draftSpeed by remember { mutableFloatStateOf(playbackSpeed.coerceIn(0.5f, 2.0f)) }
        ModalBottomSheet(
            onDismissRequest = {
                playbackSpeed = startingSpeed
                showSpeedMenu = false
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Playback Speed", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                val isModified = abs(draftSpeed - 1.0f) >= 0.01f
                Text(
                    text = UserControlHelpers.formatSpeedRulerLabel(draftSpeed),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isModified) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(10.dp))
                // Ruler tick marks (0.5x to 2.0x in 0.05x steps = 31 ticks)
                Canvas(modifier = Modifier.fillMaxWidth().height(20.dp).padding(horizontal = 8.dp)) {
                    val tickCount = 30
                    for (i in 0..tickCount) {
                        val x = size.width * (i.toFloat() / tickCount.toFloat())
                        val isMajor = i % 5 == 0
                        val h = if (isMajor) size.height else size.height * 0.48f
                        drawLine(
                            color = if (isMajor) Color.Gray.copy(alpha = 0.85f) else Color.Gray.copy(alpha = 0.4f),
                            start = Offset(x, size.height - h),
                            end = Offset(x, size.height),
                            strokeWidth = if (isMajor) 3f else 1.5f,
                        )
                    }
                }
                Slider(
                    value = draftSpeed,
                    onValueChange = { raw ->
                        val snapped = UserControlHelpers.snapSpeed(raw)
                        draftSpeed = snapped
                        playbackSpeed = snapped
                    },
                    valueRange = 0.5f..2.0f,
                    steps = 29,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { snap ->
                        val active = abs(draftSpeed - snap) < 0.01f
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                                draftSpeed = snap
                                playbackSpeed = snap
                            },
                        ) {
                            Text(
                                text = UserControlHelpers.formatSpeedRulerLabel(snap),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            playbackSpeed = startingSpeed
                            showSpeedMenu = false
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onBackground,
                        ),
                        modifier = Modifier.weight(1f),
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            playbackSpeed = draftSpeed
                            showSpeedMenu = false
                            interactionTick++
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Apply") }
                }
            }
        }
    }
}

@Composable
private fun rememberRichLinkedText(
    text: String,
    maxDurationSeconds: Long,
    onTimestampClick: (Long) -> Unit,
): AnnotatedString {
    val context = LocalContext.current
    val linkColor = MaterialTheme.colorScheme.primary
    return remember(text, maxDurationSeconds, linkColor) {
        val spans = UserControlHelpers.findRichTextSpans(text, maxDurationSeconds)
        if (spans.isEmpty()) return@remember AnnotatedString(text)
        val styles = TextLinkStyles(
            style = SpanStyle(
                color = linkColor,
                fontWeight = FontWeight.Medium,
                textDecoration = TextDecoration.None,
            ),
        )
        buildAnnotatedString {
            append(text)
            for (span in spans) {
                when (span.kind) {
                    UserControlHelpers.RichSpanKind.URL -> {
                        addLink(
                            LinkAnnotation.Clickable("url", styles) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(span.value))
                                            .addCategory(Intent.CATEGORY_BROWSABLE),
                                    )
                                }.onFailure {
                                    Toast.makeText(context, "No app available to open link", Toast.LENGTH_SHORT).show()
                                }
                            },
                            start = span.start,
                            end = span.end,
                        )
                    }
                    UserControlHelpers.RichSpanKind.TIMESTAMP -> {
                        addLink(
                            LinkAnnotation.Clickable("ts", styles) {
                                onTimestampClick(span.timestampSeconds)
                            },
                            start = span.start,
                            end = span.end,
                        )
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
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val bgColor = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val fgColor = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor,
        modifier = Modifier.height(38.dp).clip(RoundedCornerShape(50)).clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = label, tint = fgColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = fgColor)
        }
    }
}
