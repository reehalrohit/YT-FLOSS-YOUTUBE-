package io.github.ytfloss.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.ytfloss.BuildConfig
import io.github.ytfloss.data.community.ReleaseInfo
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.SponsorAction
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.ThemeOption
import io.github.ytfloss.data.preferences.UserSettings
import io.github.ytfloss.ui.components.FlowFilterChipRow
import io.github.ytfloss.ui.theme.colorSchemeFor

@Composable
fun SettingsScreen(
    settings: UserSettings,
    ytDlpVersion: String?,
    ytDlpUpdateStatus: String?,
    isUpdatingYtDlp: Boolean,
    latestRelease: ReleaseInfo? = null,
    isCheckingUpdate: Boolean = false,
    onBack: () -> Unit,
    onThemeSelected: (ThemeOption) -> Unit,
    onStreamEngineSelected: (StreamEngine) -> Unit,
    onDownloadEngineSelected: (DownloadEngine) -> Unit,
    onPreferredQualitySelected: (Int) -> Unit,
    onEmbedSubsChanged: (Boolean) -> Unit,
    onBackgroundPlaybackChanged: (Boolean) -> Unit,
    onAutoPlayNextChanged: (Boolean) -> Unit,
    onSponsorBlockChanged: (Boolean) -> Unit,
    onSponsorActionModeChanged: (SponsorAction) -> Unit = {},
    onSponsorIntroActionChanged: (SponsorAction) -> Unit = {},
    onRydChanged: (Boolean) -> Unit,
    onDeArrowChanged: (Boolean) -> Unit,
    onAutoCheckUpdatesChanged: (Boolean) -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    onImportNewPipeSubs: () -> Unit,
    onExportNewPipeSubs: () -> Unit,
    onImportFullBackup: () -> Unit = {},
    onExportFullBackup: () -> Unit = {},
    onUpdateYtDlp: () -> Unit,
    onClearHistory: () -> Unit,
) {
    val context = LocalContext.current

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Text("Settings", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "themes") {
                SettingsSection(title = "Appearance") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(ThemeOption.entries) { option ->
                            val preview = colorSchemeFor(option)
                            val selected = option == settings.theme
                            Column(
                                modifier = Modifier
                                    .width(86.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (selected) 1f else 0.35f))
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .clickable { onThemeSelected(option) }
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(preview.background)
                                        .border(2.dp, preview.primary, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Icon(Icons.Outlined.Check, null, tint = preview.primary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(option.label.substringBefore(" "), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }

            item(key = "stream_engine") {
                SettingsSection(title = "Streaming Engine") {
                    Text(
                        "Auto uses fast NewPipeExtractor first and falls back to yt-dlp automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowFilterChipRow(
                        chips = StreamEngine.entries.map { it.shortLabel },
                        selectedChip = settings.streamEngine.shortLabel,
                        onChipSelected = { label -> StreamEngine.entries.firstOrNull { it.shortLabel == label }?.let(onStreamEngineSelected) },
                    )
                }
            }

            item(key = "download_engine") {
                SettingsSection(title = "Default Download Engine") {
                    DownloadEngine.entries.forEach { engine ->
                        val selected = engine == settings.downloadEngine
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onDownloadEngineSelected(engine) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(engine.label, style = MaterialTheme.typography.titleSmall)
                                Text(engine.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (selected) {
                                Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }

            item(key = "quality_playback") {
                SettingsSection(title = "Playback & Subtitles") {
                    Text("Preferred streaming resolution (supports adaptive 1080p/1440p/4K)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    FlowFilterChipRow(
                        chips = listOf(360, 480, 720, 1080, 1440, 2160).map { "${it}p" },
                        selectedChip = "${settings.preferredQualityHeight}p",
                        onChipSelected = { label -> label.removeSuffix("p").toIntOrNull()?.let(onPreferredQualitySelected) },
                    )
                    Spacer(Modifier.height(8.dp))
                    ToggleRow("Embed English subtitles", settings.embedSubtitles, onEmbedSubsChanged)
                    ToggleRow("Background audio playback", settings.backgroundPlayback, onBackgroundPlaybackChanged)
                    ToggleRow("Auto-play next video", settings.autoPlayNext, onAutoPlayNextChanged)
                }
            }

            item(key = "community_enhancements") {
                SettingsSection(title = "Community Enhancements") {
                    ToggleRow("SponsorBlock enabled", settings.sponsorBlockEnabled, onSponsorBlockChanged)
                    if (settings.sponsorBlockEnabled) {
                        Spacer(Modifier.height(4.dp))
                        Text("Sponsors & self-promo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowFilterChipRow(
                            chips = SponsorAction.entries.map { it.label },
                            selectedChip = settings.sponsorActionMode.label,
                            onChipSelected = { lbl -> SponsorAction.entries.firstOrNull { it.label == lbl }?.let(onSponsorActionModeChanged) },
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("Intros, outros & reminders", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowFilterChipRow(
                            chips = SponsorAction.entries.map { it.label },
                            selectedChip = settings.sponsorIntroAction.label,
                            onChipSelected = { lbl -> SponsorAction.entries.firstOrNull { it.label == lbl }?.let(onSponsorIntroActionChanged) },
                        )
                    }
                    ToggleRow("Return YouTube Dislike", settings.rydEnabled, onRydChanged)
                    ToggleRow("DeArrow titles & thumbnails (player + feeds)", settings.deArrowEnabled, onDeArrowChanged)
                }
            }

            item(key = "backups") {
                SettingsSection(title = "Backups & Imports") {
                    Text("NewPipe Subscriptions (JSON)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onImportNewPipeSubs, modifier = Modifier.weight(1f)) { Text("Import NewPipe") }
                        OutlinedButton(onClick = onExportNewPipeSubs, modifier = Modifier.weight(1f)) { Text("Export NewPipe") }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Full YT Floss Backup (subs, history, likes, playlists)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onImportFullBackup, modifier = Modifier.weight(1f)) { Text("Restore All") }
                        OutlinedButton(onClick = onExportFullBackup, modifier = Modifier.weight(1f)) { Text("Backup All") }
                    }
                }
            }

            item(key = "ytdlp_updater") {
                SettingsSection(title = "yt-dlp Binary") {
                    Text("Installed version: ${ytDlpVersion ?: "Initialized on first use"}", style = MaterialTheme.typography.bodyMedium)
                    if (!ytDlpUpdateStatus.isNullOrBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(ytDlpUpdateStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onUpdateYtDlp, enabled = !isUpdatingYtDlp, modifier = Modifier.fillMaxWidth()) {
                        if (isUpdatingYtDlp) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Updating yt-dlp…")
                        } else {
                            Icon(Icons.Outlined.SystemUpdateAlt, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Update yt-dlp to latest stable")
                        }
                    }
                }
            }

            item(key = "app_updates") {
                SettingsSection(title = "App Updates") {
                    Text("Current version: v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium)
                    if (latestRelease != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (latestRelease.isUpdateAvailable) "New release available: ${latestRelease.tagName}" else "Up to date (${latestRelease.tagName})",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (latestRelease.isUpdateAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ToggleRow("Check for updates on startup", settings.autoCheckUpdates, onAutoCheckUpdatesChanged)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onCheckUpdates, enabled = !isCheckingUpdate, modifier = Modifier.weight(1f)) {
                            Text(if (isCheckingUpdate) "Checking…" else "Check Updates")
                        }
                        if (latestRelease?.isUpdateAvailable == true) {
                            OutlinedButton(
                                onClick = {
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestRelease.releaseUrl))) }
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Download") }
                        }
                    }
                }
            }

            item(key = "privacy_about") {
                SettingsSection(title = "Privacy & Open Source") {
                    OutlinedButton(onClick = onClearHistory, modifier = Modifier.fillMaxWidth()) {
                        Text("Clear local watch history")
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "YT Floss is free & open-source software (GPLv3). No Google account, no ads, no analytics, no telemetry. Powered by NewPipeExtractor (v0.26.5), yt-dlp (youtubedl-android 0.18.1), FFmpeg, AndroidX Media3, SponsorBlock, Return YouTube Dislike, DeArrow, and LRCLIB. UI inspired by Flow-Tube/Flow.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
