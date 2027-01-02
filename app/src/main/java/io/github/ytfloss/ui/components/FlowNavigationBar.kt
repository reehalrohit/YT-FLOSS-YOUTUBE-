package io.github.ytfloss.ui.components

import android.view.LayoutInflater
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import io.github.ytfloss.R
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.util.Formatters
import kotlin.math.abs
import kotlinx.coroutines.launch

enum class BottomTab(
    val route: String,
    val label: String,
    val iconOutlined: ImageVector,
    val iconFilled: ImageVector,
) {
    HOME("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    SHORTS("shorts", "Shorts", Icons.Outlined.Whatshot, Icons.Filled.Whatshot),
    MUSIC("music", "Music", Icons.Outlined.MusicNote, Icons.Filled.MusicNote),
    SUBS("subs", "Subs", Icons.Outlined.Subscriptions, Icons.Filled.Subscriptions),
    LIBRARY("library", "Library", Icons.Outlined.VideoLibrary, Icons.Filled.VideoLibrary),
}

@Composable
fun FlowBottomNavigationBar(
    currentRoute: String,
    visibleTabs: List<BottomTab> = BottomTab.entries,
    onSelect: (BottomTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f), thickness = 0.5.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            visibleTabs.forEach { tab ->
                val selected = currentRoute == tab.route
                val pillColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    animationSpec = tween(durationMillis = 180),
                    label = "navPillColor",
                )
                val iconTint by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = 180),
                    label = "navIconTint",
                )
                val labelTint by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = 180),
                    label = "navLabelTint",
                )
                val pillScale by animateFloatAsState(
                    targetValue = if (selected) 1f else 0.9f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "navPillScale",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelect(tab) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = pillScale
                                scaleY = pillScale
                            }
                            .clip(RoundedCornerShape(50))
                            .background(pillColor)
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) tab.iconFilled else tab.iconOutlined,
                            contentDescription = tab.label,
                            tint = iconTint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = labelTint,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun MiniPlayerBar(
    video: VideoItem,
    isPlaying: Boolean,
    progress: Float,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    exoPlayer: ExoPlayer? = null,
    isAudioMode: Boolean = false,
    isLoading: Boolean = false,
    isBuffering: Boolean = false,
    bufferedProgress: Float = 0f,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    seekStepSeconds: Int = 10,
    onSeekForward: () -> Unit = {},
    onNext: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    var dragAxis by remember { mutableFloatStateOf(0f) } // 0 = undecided, 1 = horiz, 2 = vert

    val dismissAlpha = (1f - (abs(offsetX.value) / 420f)).coerceIn(0.25f, 1f) *
        (1f - (offsetY.value.coerceAtLeast(0f) / 260f)).coerceIn(0.35f, 1f)

    val timeLabel = remember(positionMs, durationMs, video.isLive, isLoading) {
        when {
            isLoading -> "Loading…"
            video.isLive -> "LIVE"
            durationMs > 0L -> "${Formatters.formatDuration(positionMs / 1000L)} / ${Formatters.formatDuration(durationMs / 1000L)}"
            else -> ""
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        tonalElevation = 4.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .graphicsLayer {
                translationX = offsetX.value
                translationY = offsetY.value
                alpha = dismissAlpha
            }
            .pointerInput(onExpand, onClose) {
                detectDragGestures(
                    onDragStart = { dragAxis = 0f },
                    onDragEnd = {
                        when {
                            dragAxis == 1f && abs(offsetX.value) > 190f -> onClose()
                            dragAxis == 2f && offsetY.value < -65f -> onExpand()
                            dragAxis == 2f && offsetY.value > 70f -> onClose()
                        }
                        scope.launch {
                            offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                        }
                        scope.launch {
                            offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                        }
                        dragAxis = 0f
                    },
                    onDragCancel = {
                        scope.launch { offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                        scope.launch { offsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                        dragAxis = 0f
                    },
                    onDrag = { change, dragAmount ->
                        if (dragAxis == 0f) {
                            dragAxis = if (abs(dragAmount.x) > abs(dragAmount.y)) 1f else 2f
                        }
                        change.consume()
                        if (dragAxis == 1f) {
                            scope.launch { offsetX.snapTo(offsetX.value + dragAmount.x) }
                        } else {
                            scope.launch { offsetY.snapTo((offsetY.value + dragAmount.y).coerceIn(-110f, 130f)) }
                        }
                    },
                )
            }
            .clickable(onClick = onExpand),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Live TextureView video surface preview (with smooth rounded clipping & thumbnail fallback)
                Box(
                    modifier = Modifier
                        .width(if (isAudioMode) 46.dp else 82.dp)
                        .height(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = video.thumbnailUrl,
                        contentDescription = video.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (!isAudioMode && exoPlayer != null && !isLoading) {
                        AndroidView(
                            factory = { ctx ->
                                (LayoutInflater.from(ctx).inflate(R.layout.mini_player_view, null) as PlayerView).apply {
                                    player = exoPlayer
                                }
                            },
                            update = { view ->
                                if (view.player !== exoPlayer) view.player = exoPlayer
                            },
                            onRelease = { view ->
                                view.player = null
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (video.isLive && !isAudioMode) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(3.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFFE53935))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        ) {
                            Text(
                                text = "LIVE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isPlaying && !isLoading) {
                            SoundWaveIndicator(
                                isPlaying = true,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = video.channelName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (timeLabel.isNotEmpty()) {
                            Text(
                                text = "• $timeLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (video.isLive) Color(0xFFFF4154) else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }

                IconButton(onClick = onTogglePlay, modifier = Modifier.size(36.dp)) {
                    if (isLoading || isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }

                IconButton(
                    onClick = if (isAudioMode) onNext else onSeekForward,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = if (isAudioMode) Icons.Outlined.SkipNext else Icons.Outlined.FastForward,
                        contentDescription = if (isAudioMode) "Next track" else "Forward ${seekStepSeconds}s",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Dismiss player",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Dual-track bottom progress bar (buffered + played) with smooth interpolation
            val primaryColor = MaterialTheme.colorScheme.primary
            val bufferedColor = primaryColor.copy(alpha = 0.36f)
            val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            val animatedProgress by animateFloatAsState(
                targetValue = progress.coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 220),
                label = "miniProgress",
            )
            val animatedBuffered by animateFloatAsState(
                targetValue = bufferedProgress.coerceIn(0f, 1f),
                animationSpec = tween(durationMillis = 260),
                label = "miniBuffered",
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
            ) {
                drawRect(color = trackColor, topLeft = Offset.Zero, size = size)
                if (animatedBuffered > 0f) {
                    drawRect(
                        color = bufferedColor,
                        topLeft = Offset.Zero,
                        size = Size(size.width * animatedBuffered, size.height),
                    )
                }
                if (animatedProgress > 0f) {
                    drawRect(
                        color = primaryColor,
                        topLeft = Offset.Zero,
                        size = Size(size.width * animatedProgress, size.height),
                    )
                }
            }
        }
    }
}
