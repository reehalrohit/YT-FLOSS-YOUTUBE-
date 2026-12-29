package io.github.ytfloss.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.github.ytfloss.BuildConfig
import io.github.ytfloss.data.community.TasteProfileSummary
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.ThemeOption
import io.github.ytfloss.security.YouTubeAccountState
import io.github.ytfloss.ui.components.FlowBrandTopBar
import io.github.ytfloss.ui.viewmodel.AccountSyncState

@Composable
fun LibraryScreen(
    historyCount: Int,
    playlistCount: Int,
    watchLaterCount: Int,
    likedVideosCount: Int,
    likedMusicCount: Int,
    downloadsCount: Int,
    savedShortsCount: Int,
    activeEngine: StreamEngine,
    ytDlpVersion: String?,
    tasteProfile: TasteProfileSummary = TasteProfileSummary(emptyList(), emptyList(), 0),
    crashReportsCount: Int = 0,
    accountState: YouTubeAccountState = YouTubeAccountState(),
    accountSyncState: AccountSyncState = AccountSyncState(),
    onHistoryClick: () -> Unit,
    onPlaylistsClick: () -> Unit,
    onWatchLaterClick: () -> Unit,
    onLikedVideosClick: () -> Unit,
    onLikedMusicClick: () -> Unit,
    onDownloadsClick: () -> Unit,
    onSavedShortsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onAccountClick: () -> Unit = {},
    onSyncAccountClick: () -> Unit = {},
    onCrashReportsClick: () -> Unit = {},
    onAboutClick: () -> Unit = {},
    onTasteProfileClick: () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxSize()) {
        FlowBrandTopBar(
            title = "Library",
            onDownloadsClick = onDownloadsClick,
            onSettingsClick = onSettingsClick,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        ) {
            item(key = "engine_banner") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onSettingsClick),
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onBackground),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoGraph,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.background,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dual Engine Ready", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Stream: ${activeEngine.shortLabel} • NewPipe ${BuildConfig.NEWPIPE_VERSION} • yt-dlp ${ytDlpVersion ?: BuildConfig.YOUTUBEDL_VERSION}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item(key = "your_taste_card") {
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onTasteProfileClick),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Your Taste Profile (100% On-Device)", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            if (tasteProfile.totalSignals > 0) {
                                val channels = tasteProfile.topChannels.take(3).joinToString(", ") { it.first }
                                val topics = tasteProfile.topTopics.take(5).joinToString(" • ") { it.first }
                                if (channels.isNotBlank()) {
                                    Text("Top channels: $channels", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (topics.isNotBlank()) {
                                    Text("Topics: $topics", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            } else {
                                Text(
                                    "Inspect weights, tune For You sources, pause learning, export/import",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Icon(Icons.Outlined.ChevronRight, contentDescription = "Open Taste Profile", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            item(key = "section_content") {
                Text(
                    text = "Your Content",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 24.dp, bottom = 10.dp),
                )
            }

            item(key = "row_history") {
                LibraryRow(
                    icon = Icons.Outlined.History,
                    title = "History",
                    subtitle = "$historyCount items",
                    onClick = onHistoryClick,
                )
            }
            item(key = "row_playlists") {
                LibraryRow(
                    icon = Icons.AutoMirrored.Outlined.PlaylistPlay,
                    title = "Playlists",
                    subtitle = "$playlistCount playlists",
                    onClick = onPlaylistsClick,
                )
            }
            item(key = "row_watch_later") {
                LibraryRow(
                    icon = Icons.Outlined.WatchLater,
                    title = "Watch Later",
                    subtitle = "$watchLaterCount videos",
                    onClick = onWatchLaterClick,
                )
            }
            item(key = "row_liked_videos") {
                LibraryRow(
                    icon = Icons.Outlined.ThumbUp,
                    title = "Liked videos",
                    subtitle = "$likedVideosCount videos",
                    onClick = onLikedVideosClick,
                )
            }
            item(key = "row_liked_music") {
                LibraryRow(
                    icon = Icons.Outlined.FavoriteBorder,
                    title = "Liked music",
                    subtitle = "$likedMusicCount songs",
                    onClick = onLikedMusicClick,
                )
            }
            item(key = "row_downloads") {
                LibraryRow(
                    icon = Icons.Outlined.Download,
                    title = "Downloads",
                    subtitle = if (downloadsCount == 0) "No downloads yet" else "$downloadsCount items",
                    onClick = onDownloadsClick,
                )
            }
            item(key = "row_saved_shorts") {
                LibraryRow(
                    icon = Icons.Outlined.Whatshot,
                    title = "Saved Shorts",
                    subtitle = "$savedShortsCount Shorts",
                    onClick = onSavedShortsClick,
                )
            }

            item(key = "section_settings") {
                Text(
                    text = "Settings & Data",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 24.dp, bottom = 10.dp),
                )
            }
            item(key = "row_appearance") {
                LibraryRow(
                    icon = Icons.Outlined.Palette,
                    title = "Appearance & Themes",
                    subtitle = "${ThemeOption.entries.size} themes (AMOLED, dark & light)",
                    onClick = onSettingsClick,
                )
            }
            item(key = "row_account") {
                val accountSubtitle = when {
                    accountState.isSignedIn && accountSyncState.isSyncing -> "Syncing playlists, channels, history & recs…"
                    accountState.isSignedIn && accountSyncState.accountName.isNotBlank() ->
                        "${accountSyncState.accountName} • ${accountSyncState.lastSummary.ifBlank { "Tap to manage" }}"
                    accountState.isSignedIn ->
                        "Signed in (${accountState.methodLabel} • ${accountState.cookieCount} cookies)"
                    else -> "Optional Google sign-in or cookies.txt"
                }
                LibraryRow(
                    icon = Icons.Outlined.AccountCircle,
                    title = "YouTube Account",
                    subtitle = accountSubtitle,
                    onClick = onAccountClick,
                )
            }
            if (accountState.isSignedIn && accountState.hasAuthCookies) {
                item(key = "row_sync_account") {
                    LibraryRow(
                        icon = Icons.Outlined.AutoGraph,
                        title = if (accountSyncState.isSyncing) "Syncing Account…" else "Sync YouTube Data Now",
                        subtitle = accountSyncState.errorMessage ?: "Playlists, History, Watch Later, Liked, Channels & Recs",
                        onClick = { if (!accountSyncState.isSyncing) onSyncAccountClick() },
                    )
                }
            }
            item(key = "row_settings") {
                LibraryRow(
                    icon = Icons.Outlined.Settings,
                    title = "Engine & Downloads",
                    subtitle = "NewPipeExtractor, yt-dlp, FFmpeg updater",
                    onClick = onSettingsClick,
                )
            }
            item(key = "row_crash_reports") {
                LibraryRow(
                    icon = Icons.Outlined.BugReport,
                    title = "Crash Reports",
                    subtitle = if (crashReportsCount == 0) "No local crash logs" else "$crashReportsCount local report(s)",
                    onClick = onCrashReportsClick,
                )
            }
            item(key = "row_about") {
                LibraryRow(
                    icon = Icons.Outlined.Info,
                    title = "About YT Floss",
                    subtitle = "v${BuildConfig.VERSION_NAME} • GPLv3 • Cert fingerprint",
                    onClick = onAboutClick,
                )
            }
            item(key = "spacer_bottom") {
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun LibraryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
