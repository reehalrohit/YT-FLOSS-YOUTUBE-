package io.github.ytfloss.ui.screens

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lyrics
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import io.github.ytfloss.data.community.LyricsResult
import io.github.ytfloss.data.model.RepeatMode
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.data.playback.AudioEffectsManager
import io.github.ytfloss.data.playback.AudioEqState
import io.github.ytfloss.ui.components.FlowFilterChipRow
import io.github.ytfloss.ui.viewmodel.MusicQueueState
import io.github.ytfloss.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun MusicPlayerScreen(
    track: VideoItem,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMs: Long,
    durationMs: Long,
    isLiked: Boolean,
    queueState: MusicQueueState,
    lyrics: LyricsResult?,
    isLoadingLyrics: Boolean,
    lyricsOffsetMs: Long = 0L,
    eqState: AudioEqState = AudioEqState(),
    crossfadeSeconds: Int = 0,
    onAdjustLyricsOffset: (deltaMs: Long) -> Unit = {},
    onResetLyricsOffset: () -> Unit = {},
    onEqEnabledChanged: (Boolean) -> Unit = {},
    onEqPresetSelected: (String) -> Unit = {},
    onEqBandChanged: (bandIndex: Short, levelMb: Short) -> Unit = { _, _ -> },
    onBassBoostChanged: (Int) -> Unit = {},
    onCrossfadeChanged: (Int) -> Unit = {},
    onCollapse: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onSelectQueueTrack: (VideoItem) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
) {
    val context = LocalContext.current
    // 0 = Artwork, 1 = Karaoke Lyrics, 2 = Queue, 3 = EQ & Crossfade
    var activePane by remember { mutableIntStateOf(0) }

    val baseBg = MaterialTheme.colorScheme.background
    var rawDominantColor by remember(track.thumbnailUrl) { mutableStateOf(baseBg) }
    LaunchedEffect(track.thumbnailUrl) {
        val url = track.thumbnailUrl
        if (url.isNullOrBlank()) {
            rawDominantColor = baseBg
            return@LaunchedEffect
        }
        val sampled = withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .size(32, 32)
                    .allowHardware(false)
                    .build()
                val res = context.imageLoader.execute(req)
                val bmp = ((res as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                bmp?.let { sampleDominantColor(it) }
            }.getOrNull()
        }
        rawDominantColor = sampled ?: baseBg
    }

    val animatedTint by animateColorAsState(
        targetValue = rawDominantColor,
        animationSpec = tween(durationMillis = 650),
        label = "art_tint",
    )

    val bgBrush = remember(animatedTint, baseBg) {
        Brush.verticalGradient(
            0f to animatedTint.copy(alpha = 0.42f),
            0.48f to animatedTint.copy(alpha = 0.14f),
            1f to baseBg,
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(baseBg)
            .background(bgBrush)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCollapse) {
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Collapse")
            }
            Text(
                text = when (activePane) {
                    1 -> "Lyrics"
                    2 -> "Up Next"
                    3 -> "Equalizer & Crossfade"
                    else -> if (track.id.startsWith("local_")) "Local Audio" else "Now Playing"
                },
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
            )
            if (!track.id.startsWith("local_")) {
                IconButton(onClick = onDownload) {
                    Icon(Icons.Outlined.Download, contentDescription = "Download audio")
                }
            } else {
                Spacer(Modifier.size(48.dp))
            }
        }

        Spacer(Modifier.height(10.dp))

        // Main center content: Art / Karaoke Lyrics / Queue / EQ
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            when (activePane) {
                0 -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = track.thumbnailUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (isLoading) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                1 -> {
                    val listState = rememberLazyListState()
                    val synced = lyrics?.syncedLines.orEmpty()
                    val effectivePos = (positionMs + lyricsOffsetMs).coerceAtLeast(0L)
                    val activeLineIdx = remember(effectivePos, synced) {
                        synced.indexOfLast { it.timeMs <= effectivePos }
                    }
                    LaunchedEffect(activeLineIdx) {
                        if (activeLineIdx >= 0) {
                            runCatching { listState.animateScrollToItem((activeLineIdx - 2).coerceAtLeast(0)) }
                        }
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Manual lyrics timing offset controls (BloomeeTunes-inspired)
                        if (synced.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "-2s",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier
                                            .clickable { onAdjustLyricsOffset(-2000L) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                    )
                                    Text(
                                        text = "-0.5s",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier
                                            .clickable { onAdjustLyricsOffset(-500L) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                    )
                                    val offsetLabel = String.format(Locale.US, "%+.1fs", lyricsOffsetMs / 1000f)
                                    Text(
                                        text = offsetLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (lyricsOffsetMs != 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .clickable { onResetLyricsOffset() }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                    )
                                    Text(
                                        text = "+0.5s",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier
                                            .clickable { onAdjustLyricsOffset(500L) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                    )
                                    Text(
                                        text = "+2s",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier
                                            .clickable { onAdjustLyricsOffset(2000L) }
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            when {
                                isLoadingLyrics -> CircularProgressIndicator()
                                synced.isNotEmpty() -> {
                                    LazyColumn(
                                        state = listState,
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(vertical = 32.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp),
                                    ) {
                                        itemsIndexed(synced) { idx, line ->
                                            val active = idx == activeLineIdx
                                            val scale by animateFloatAsState(
                                                targetValue = if (active) 1.05f else 0.96f,
                                                animationSpec = tween(220),
                                                label = "lyric_scale",
                                            )
                                            val alpha by animateFloatAsState(
                                                targetValue = if (active) 1f else 0.45f,
                                                animationSpec = tween(220),
                                                label = "lyric_alpha",
                                            )
                                            Text(
                                                text = line.text,
                                                style = if (active) {
                                                    MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold)
                                                } else {
                                                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                                                },
                                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = alpha),
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .graphicsLayer {
                                                        scaleX = scale
                                                        scaleY = scale
                                                    }
                                                    .clickable {
                                                        onSeek((line.timeMs - lyricsOffsetMs).coerceAtLeast(0L))
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                                !lyrics?.plainLyrics.isNullOrBlank() -> {
                                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                                        item {
                                            Text(
                                                text = lyrics!!.plainLyrics,
                                                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 26.sp),
                                                color = MaterialTheme.colorScheme.onBackground,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                            )
                                        }
                                    }
                                }
                                else -> Text(
                                    text = "No lyrics found on LRCLIB for this track.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }

                2 -> {
                    if (queueState.items.isEmpty()) {
                        Text(
                            text = "Queue is empty",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            itemsIndexed(queueState.items, key = { idx, item -> "${item.id}_$idx" }) { idx, item ->
                                val active = idx == queueState.currentIndex
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) MaterialTheme.colorScheme.surfaceContainerHigh
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelectQueueTrack(item) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AsyncImage(
                                            model = item.thumbnailUrl,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                item.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                item.channelName,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (idx > 0) {
                                            IconButton(
                                                onClick = { onMoveQueueItem(idx, idx - 1) },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        if (idx < queueState.items.lastIndex) {
                                            IconButton(
                                                onClick = { onMoveQueueItem(idx, idx + 1) },
                                                modifier = Modifier.size(30.dp),
                                            ) {
                                                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        IconButton(
                                            onClick = { onRemoveQueueItem(idx) },
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(Icons.Outlined.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        item(key = "eq_toggle") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Equalizer & Bass Boost", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = if (eqState.available) "Preset: ${eqState.selectedPreset}" else "Starts when audio plays",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(checked = eqState.enabled, onCheckedChange = onEqEnabledChanged)
                                }
                            }
                        }

                        item(key = "eq_presets") {
                            FlowFilterChipRow(
                                chips = AudioEffectsManager.PRESETS,
                                selectedChip = eqState.selectedPreset,
                                onChipSelected = onEqPresetSelected,
                            )
                        }

                        if (eqState.bands.isNotEmpty()) {
                            item(key = "eq_bands") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        eqState.bands.forEach { band ->
                                            val freqLabel = if (band.centerFreqHz >= 1000) {
                                                String.format(Locale.US, "%.1f kHz", band.centerFreqHz / 1000f)
                                            } else {
                                                "${band.centerFreqHz} Hz"
                                            }
                                            val dbLabel = String.format(Locale.US, "%+.1f dB", band.levelMb / 100f)
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(freqLabel, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp))
                                                Slider(
                                                    value = band.levelMb.toFloat(),
                                                    onValueChange = { v -> onEqBandChanged(band.index, v.toInt().toShort()) },
                                                    valueRange = eqState.minLevelMb.toFloat()..eqState.maxLevelMb.toFloat(),
                                                    enabled = eqState.enabled,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                Text(dbLabel, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(54.dp), textAlign = TextAlign.End)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "bass_boost") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text("Bass Boost", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                        Text("${eqState.bassBoostStrength / 10}%", style = MaterialTheme.typography.labelMedium)
                                    }
                                    Slider(
                                        value = eqState.bassBoostStrength.toFloat(),
                                        onValueChange = { onBassBoostChanged(it.toInt()) },
                                        valueRange = 0f..1000f,
                                        enabled = eqState.enabled,
                                    )
                                }
                            }
                        }

                        item(key = "crossfade") {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = if (crossfadeSeconds <= 0) "Crossfade: Off" else "Crossfade: ${crossfadeSeconds}s",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    val opts = listOf(0, 2, 4, 6, 8, 10)
                                    FlowFilterChipRow(
                                        chips = opts.map { if (it == 0) "Off" else "${it}s" },
                                        selectedChip = if (crossfadeSeconds == 0) "Off" else "${crossfadeSeconds}s",
                                        onChipSelected = { lbl ->
                                            val secs = if (lbl == "Off") 0 else lbl.removeSuffix("s").toIntOrNull() ?: 0
                                            onCrossfadeChanged(secs)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Track title + artist + like button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = track.channelName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onToggleLike) {
                Icon(
                    imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "Like track",
                    tint = if (isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Seek bar
        val effectiveDuration = durationMs.coerceAtLeast(1L)
        Slider(
            value = (positionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f),
            onValueChange = { frac -> onSeek((frac * effectiveDuration).toLong()) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = Formatters.formatDuration(positionMs / 1000L),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = Formatters.formatDuration(durationMs / 1000L),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(10.dp))

        // Playback controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Outlined.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (queueState.shuffleEnabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(34.dp))
            }
            Box(
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(34.dp),
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.SkipNext, contentDescription = "Next", modifier = Modifier.size(34.dp))
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(
                    imageVector = if (queueState.repeatMode == RepeatMode.ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                    contentDescription = "Repeat",
                    tint = if (queueState.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Bottom pane switcher: Lyrics, Queue, and EQ
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            PanePill(
                icon = Icons.Outlined.Lyrics,
                label = "Lyrics",
                active = activePane == 1,
                onClick = { activePane = if (activePane == 1) 0 else 1 },
            )
            PanePill(
                icon = Icons.Outlined.Equalizer,
                label = "EQ",
                active = activePane == 3,
                onClick = { activePane = if (activePane == 3) 0 else 3 },
            )
            PanePill(
                icon = Icons.AutoMirrored.Outlined.QueueMusic,
                label = "Queue (${queueState.items.size})",
                active = activePane == 2,
                onClick = { activePane = if (activePane == 2) 0 else 2 },
            )
        }
    }
}

@Composable
private fun PanePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (active) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

private fun sampleDominantColor(bitmap: Bitmap): Color? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null
    val hsv = FloatArray(3)
    var bestScore = -1f
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0L

    var bestColor: Int? = null
    val stepX = (w / 16).coerceAtLeast(1)
    val stepY = (h / 16).coerceAtLeast(1)
    for (y in 0 until h step stepY) {
        for (x in 0 until w step stepX) {
            val px = bitmap.getPixel(x, y)
            val a = (px ushr 24) and 0xFF
            if (a < 180) continue
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            rSum += r
            gSum += g
            bSum += b
            count++
            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val valBright = hsv[2]
            if (valBright in 0.18f..0.92f) {
                val score = sat * 1.8f + (0.5f - kotlin.math.abs(valBright - 0.55f))
                if (score > bestScore) {
                    bestScore = score
                    bestColor = px
                }
            }
        }
    }
    if (bestColor != null && bestScore > 0.45f) return Color(bestColor)
    if (count > 0L) {
        return Color((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
    }
    return null
}
