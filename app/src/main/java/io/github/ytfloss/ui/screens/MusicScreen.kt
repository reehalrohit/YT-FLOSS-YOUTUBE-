package io.github.ytfloss.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.ui.components.EmptyStatePanel
import io.github.ytfloss.ui.components.FlowBrandTopBar
import io.github.ytfloss.ui.components.FlowFilterChipRow
import io.github.ytfloss.util.Formatters

private val MUSIC_CHIPS = listOf("Trending", "Local", "Lo-Fi", "Hip-Hop", "Electronic", "Rock", "Indie", "Classical")

@Composable
fun MusicScreen(
    tracks: List<VideoItem>,
    selectedMood: String,
    isLoading: Boolean,
    errorMessage: String?,
    localTracks: List<VideoItem> = emptyList(),
    isLoadingLocal: Boolean = false,
    onScanLocalMusic: () -> Unit = {},
    onMoodSelected: (String) -> Unit,
    onRefresh: () -> Unit,
    onTrackClick: (VideoItem) -> Unit,
    onLikeMusic: (VideoItem) -> Unit,
    onDownloadClick: (VideoItem) -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val context = LocalContext.current
    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    var hasAudioPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioPermission = granted
        if (granted) onScanLocalMusic()
    }

    val isLocalTab = selectedMood == "Local"
    val displayedTracks = if (isLocalTab) localTracks else tracks
    val animEnabled = io.github.ytfloss.ui.components.areSystemAnimationsEnabled()
    val moodTint = when (selectedMood) {
        "Lo-Fi" -> androidx.compose.ui.graphics.Color(0xFF4F46E5)
        "Hip-Hop" -> androidx.compose.ui.graphics.Color(0xFFD97706)
        "Electronic" -> androidx.compose.ui.graphics.Color(0xFF06B6D4)
        "Rock" -> androidx.compose.ui.graphics.Color(0xFFDC2626)
        "Indie" -> androidx.compose.ui.graphics.Color(0xFF10B981)
        "Classical" -> androidx.compose.ui.graphics.Color(0xFF9333EA)
        "Local" -> androidx.compose.ui.graphics.Color(0xFF0D9488)
        else -> MaterialTheme.colorScheme.primary
    }
    val ambientColor by androidx.compose.animation.animateColorAsState(
        targetValue = moodTint.copy(alpha = 0.22f),
        animationSpec = androidx.compose.animation.core.tween(if (animEnabled) 420 else 0),
        label = "musicMoodAmbient",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    colors = listOf(ambientColor, androidx.compose.ui.graphics.Color.Transparent),
                    startY = 0f,
                    endY = 560f,
                ),
            ),
    ) {
        FlowBrandTopBar(
            title = "Music",
            onSearchClick = onSearchClick,
            onSettingsClick = onSettingsClick,
        )

        FlowFilterChipRow(
            chips = MUSIC_CHIPS,
            selectedChip = selectedMood,
            onChipSelected = { chip ->
                onMoodSelected(chip)
                if (chip == "Local" && hasAudioPermission && localTracks.isEmpty()) {
                    onScanLocalMusic()
                }
            },
        )

        when {
            isLocalTab && !hasAudioPermission -> {
                EmptyStatePanel(
                    title = "Play your local music",
                    subtitle = "Grant audio permission to mix offline MP3, M4A, FLAC & OPUS files alongside YouTube streams.",
                    action = {
                        Button(onClick = { permLauncher.launch(audioPermission) }) {
                            Text("Allow Audio Access")
                        }
                    },
                )
            }

            isLocalTab && isLoadingLocal -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            isLocalTab && localTracks.isEmpty() -> {
                EmptyStatePanel(
                    title = "No local audio files found",
                    subtitle = "Add music files to your device or tap Rescan to refresh your library.",
                    action = {
                        OutlinedButton(onClick = onScanLocalMusic) {
                            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Rescan Device")
                        }
                    },
                )
            }

            !isLocalTab && isLoading && tracks.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            !isLocalTab && errorMessage != null && tracks.isEmpty() -> {
                EmptyStatePanel(
                    title = "Couldn't load music",
                    subtitle = errorMessage,
                    action = { Button(onClick = onRefresh) { Text("Retry") } },
                )
            }

            !isLocalTab && !isLoading && tracks.isEmpty() -> {
                EmptyStatePanel(
                    title = "No tracks loaded yet",
                    subtitle = "Tap Retry to fetch trending music for this mood.",
                    action = { Button(onClick = onRefresh) { Text("Retry") } },
                )
            }

            else -> {
                val uniqueTracks = remember(displayedTracks) { displayedTracks.distinctBy { it.id } }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 18.dp),
                ) {
                    if (!isLocalTab && uniqueTracks.isNotEmpty()) {
                        item(key = "quick_picks_header") {
                            Text(
                                text = "Quick picks",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                        item(key = "quick_picks_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(uniqueTracks.take(8), key = { "card_${it.id}" }) { track ->
                                    Column(
                                        modifier = Modifier
                                            .width(142.dp)
                                            .clickable { onTrackClick(track) },
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(142.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant),
                                        ) {
                                            AsyncImage(
                                                model = track.thumbnailUrl,
                                                contentDescription = track.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(8.dp)
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.8f)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.PlayArrow,
                                                    contentDescription = "Play",
                                                    tint = MaterialTheme.colorScheme.onBackground,
                                                    modifier = Modifier.size(20.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = track.channelName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "tracks_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isLocalTab) "On your device (${uniqueTracks.size})" else "Top tracks",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            if (isLocalTab) {
                                IconButton(onClick = onScanLocalMusic) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = "Rescan local music")
                                }
                            }
                        }
                    }

                    items(uniqueTracks, key = { "row_${it.id}" }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onTrackClick(track) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(22.dp),
                                )
                                AsyncImage(
                                    model = track.thumbnailUrl,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                                val sub = buildList {
                                    if (track.channelName.isNotBlank()) add(track.channelName)
                                    if (track.durationSeconds > 0L) add(Formatters.formatDuration(track.durationSeconds))
                                }.joinToString(" • ")
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (!isLocalTab) {
                                IconButton(onClick = { onLikeMusic(track) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.FavoriteBorder,
                                        contentDescription = "Like track",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { onDownloadClick(track) }) {
                                    Icon(
                                        imageVector = Icons.Outlined.Download,
                                        contentDescription = "Download audio",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
