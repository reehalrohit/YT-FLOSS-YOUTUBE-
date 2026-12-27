package io.github.ytfloss.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.DownloadStatus
import io.github.ytfloss.data.model.DownloadTask
import io.github.ytfloss.ui.components.EmptyStatePanel
import io.github.ytfloss.util.Formatters
import java.io.File

@Composable
fun DownloadsScreen(
    downloads: List<DownloadTask>,
    onBack: () -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (String) -> Unit,
    onRetry: (DownloadTask) -> Unit = {},
    onPlayLocal: (DownloadTask) -> Unit = {},
) {
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Downloads",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
        }

        if (downloads.isEmpty()) {
            EmptyStatePanel(
                title = "No downloads yet",
                subtitle = "Open any video or Short and tap Download to save via yt-dlp + FFmpeg or NewPipe Direct.",
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(downloads, key = { it.id }) { task ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = task.thumbnailUrl,
                                    contentDescription = task.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(96.dp)
                                        .height(54.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        ) {
                                            Text(
                                                text = if (task.engine == DownloadEngine.YTDLP) "yt-dlp" else "NewPipe",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                        Text(
                                            text = "${task.mode.label} • ${task.qualityLabel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.QUEUED) {
                                    IconButton(onClick = { onCancel(task.id) }) {
                                        Icon(Icons.Outlined.Close, contentDescription = "Cancel")
                                    }
                                } else {
                                    if (task.status == DownloadStatus.FAILED || task.status == DownloadStatus.CANCELLED) {
                                        IconButton(onClick = { onRetry(task) }) {
                                            Icon(Icons.Outlined.Refresh, contentDescription = "Retry download")
                                        }
                                    }
                                    if (task.status == DownloadStatus.COMPLETED && !task.outputPath.isNullOrBlank()) {
                                        IconButton(onClick = { onPlayLocal(task) }) {
                                            Icon(Icons.Outlined.PlayArrow, contentDescription = "Play in YT Floss")
                                        }
                                        IconButton(onClick = {
                                            val file = File(task.outputPath)
                                            if (file.exists()) {
                                                val uri = FileProvider.getUriForFile(
                                                    context,
                                                    "${context.packageName}.fileprovider",
                                                    file,
                                                )
                                                val mime = Formatters.mimeTypeForPath(task.outputPath)
                                                val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                                    setDataAndType(uri, mime)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                runCatching { context.startActivity(openIntent) }
                                            }
                                        }) {
                                            Icon(Icons.Outlined.FolderOpen, contentDescription = "Open externally")
                                        }
                                    }
                                    IconButton(onClick = { onDelete(task.id) }) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove")
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            when (task.status) {
                                DownloadStatus.QUEUED -> {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "Queued…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                DownloadStatus.RUNNING -> {
                                    if (task.progress <= 0.005f) {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = if (task.engine == DownloadEngine.YTDLP) {
                                                "Preparing / fetching stream info…"
                                            } else {
                                                "Connecting…"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            progress = { task.progress.coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        val pct = (task.progress * 100).toInt().coerceIn(0, 100)
                                        val eta = Formatters.formatEta(task.etaSeconds)
                                        val label = when {
                                            pct >= 100 -> "Merging & finalizing…"
                                            eta.isNotBlank() -> "$pct% • $eta"
                                            else -> "$pct%"
                                        }
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                DownloadStatus.COMPLETED -> {
                                    Text(
                                        text = "Completed • ${task.outputPath?.substringAfterLast('/') ?: "Saved to Downloads/YTFloss"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                DownloadStatus.FAILED -> {
                                    Text(
                                        text = "Failed: ${task.errorMessage ?: "Unknown error"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                DownloadStatus.CANCELLED -> {
                                    Text(
                                        text = "Cancelled",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
