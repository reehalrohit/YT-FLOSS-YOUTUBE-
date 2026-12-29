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
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ytfloss.BuildConfig
import io.github.ytfloss.data.community.ReleaseInfo
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.SponsorAction
import io.github.ytfloss.data.model.StreamBufferPreset
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.ThemeCategory
import io.github.ytfloss.data.model.ThemeOption
import io.github.ytfloss.data.model.UserControlHelpers
import io.github.ytfloss.data.model.VideoCodecPreference
import io.github.ytfloss.data.preferences.UserSettings
import io.github.ytfloss.security.YouTubeAccountState
import io.github.ytfloss.ui.components.FlowFilterChipRow
import io.github.ytfloss.ui.theme.colorSchemeFor
import io.github.ytfloss.ui.viewmodel.AccountSyncState

@Composable
fun SettingsScreen(
    settings: UserSettings,
    ytDlpVersion: String?,
    ytDlpUpdateStatus: String?,
    isUpdatingYtDlp: Boolean,
    latestRelease: ReleaseInfo? = null,
    isCheckingUpdate: Boolean = false,
    updateDownloadProgress: Float? = null,
    canInstallPackages: Boolean = true,
    crashReportsCount: Int = 0,
    accountState: YouTubeAccountState = YouTubeAccountState(),
    accountSyncState: AccountSyncState = AccountSyncState(),
    lastFmPendingCount: Int = 0,
    streamCacheUsedBytes: Long = 0L,
    onBack: () -> Unit,
    onThemeSelected: (ThemeOption) -> Unit,
    onStartTabSelected: (String) -> Unit = {},
    onContentCountrySelected: (String) -> Unit = {},
    onHideShortsTabChanged: (Boolean) -> Unit = {},
    onHideMusicTabChanged: (Boolean) -> Unit = {},
    onFilterShortsFromFeedsChanged: (Boolean) -> Unit = {},
    onShowContinueWatchingChanged: (Boolean) -> Unit = {},
    onCompactFeedCardsChanged: (Boolean) -> Unit = {},
    onHideCommentsChanged: (Boolean) -> Unit = {},
    onHideRelatedVideosChanged: (Boolean) -> Unit = {},
    onStreamEngineSelected: (StreamEngine) -> Unit,
    onDownloadEngineSelected: (DownloadEngine) -> Unit,
    onPreferredQualitySelected: (Int) -> Unit,
    onMobileQualitySelected: (Int) -> Unit = {},
    onPreferredCodecSelected: (VideoCodecPreference) -> Unit = {},
    onPreferredCaptionSelected: (String) -> Unit = {},
    onStreamBufferPresetSelected: (StreamBufferPreset) -> Unit = {},
    onStreamCacheEnabledChanged: (Boolean) -> Unit = {},
    onShowBufferIndicatorChanged: (Boolean) -> Unit = {},
    onClearStreamCache: () -> Unit = {},
    onWifiOnlyDownloadsChanged: (Boolean) -> Unit = {},
    onEmbedSubsChanged: (Boolean) -> Unit,
    onDownloadEmbedThumbChanged: (Boolean) -> Unit = {},
    onDownloadIncludeChannelChanged: (Boolean) -> Unit = {},
    onYtDlpCustomArgsSaved: (String) -> Unit = {},
    onBackgroundPlaybackChanged: (Boolean) -> Unit,
    onOpenBatterySettings: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onAutoPlayNextChanged: (Boolean) -> Unit,
    onAutoResumeChanged: (Boolean) -> Unit = {},
    onSkipSilenceChanged: (Boolean) -> Unit = {},
    onDefaultSpeedSelected: (Float) -> Unit = {},
    onSeekStepSelected: (Int) -> Unit = {},
    onDoubleTapSeekChanged: (Boolean) -> Unit = {},
    onSwipeGesturesChanged: (Boolean) -> Unit = {},
    onCrossfadeSelected: (Int) -> Unit = {},
    onSmartReplaceChanged: (Boolean) -> Unit = {},
    onLastFmEnabledChanged: (Boolean) -> Unit = {},
    onConnectLastFm: (apiKey: String, apiSecret: String, username: String, password: String, onDone: (Boolean) -> Unit) -> Unit = { _, _, _, _, _ -> },
    onDisconnectLastFm: () -> Unit = {},
    onSponsorBlockChanged: (Boolean) -> Unit,
    onSponsorBlockBaseUrlSaved: (String) -> Unit = {},
    onSponsorActionModeChanged: (SponsorAction) -> Unit = {},
    onSponsorIntroActionChanged: (SponsorAction) -> Unit = {},
    onSponsorFillerActionChanged: (SponsorAction) -> Unit = {},
    onRydChanged: (Boolean) -> Unit,
    onDeArrowChanged: (Boolean) -> Unit,
    onPauseWatchHistoryChanged: (Boolean) -> Unit = {},
    onPauseSearchHistoryChanged: (Boolean) -> Unit = {},
    onAccountSyncEnabledChanged: (Boolean) -> Unit = {},
    onSyncAccountNow: () -> Unit = {},
    onSecureScreenChanged: (Boolean) -> Unit = {},
    onBlockedKeywordsSaved: (String) -> Unit = {},
    onAutoCheckUpdatesChanged: (Boolean) -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    onDownloadUpdate: (ReleaseInfo) -> Unit = {},
    onRequestInstallPermission: () -> Unit = {},
    onOpenChangelog: () -> Unit = {},
    onOpenAccount: () -> Unit = {},
    onSignOutAccount: () -> Unit = {},
    onOpenCrashReports: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onImportNewPipeSubs: () -> Unit,
    onExportNewPipeSubs: () -> Unit,
    onImportFullBackup: () -> Unit = {},
    onExportFullBackup: () -> Unit = {},
    onUpdateYtDlp: () -> Unit,
    onClearHistory: () -> Unit,
    onClearSearchHistory: () -> Unit = {},
    onClearCaches: () -> Unit = {},
    onResetDefaults: () -> Unit = {},
) {
    val context = LocalContext.current
    var keywordsDraft by remember(settings.blockedKeywords) { mutableStateOf(settings.blockedKeywords) }
    var sbUrlDraft by remember(settings.sponsorBlockBaseUrl) { mutableStateOf(settings.sponsorBlockBaseUrl) }
    var ytDlpArgsDraft by remember(settings.ytDlpCustomArgs) { mutableStateOf(settings.ytDlpCustomArgs) }
    var lfmApiKey by remember { mutableStateOf("") }
    var lfmApiSecret by remember { mutableStateOf("") }
    var lfmUser by remember { mutableStateOf("") }
    var lfmPass by remember { mutableStateOf("") }
    var isConnectingLfm by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Text("Settings & Controls", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. Appearance, Tabs & Layout Control
            item(key = "themes_layout") {
                var themeFilter by remember { mutableStateOf("All") }
                val allCount = ThemeOption.entries.size
                val amoledCount = ThemeOption.entries.count { it.category == ThemeCategory.AMOLED }
                val darkCount = ThemeOption.entries.count { it.category == ThemeCategory.DARK }
                val lightCount = ThemeOption.entries.count { it.category == ThemeCategory.LIGHT }
                val themeFilterOptions = listOf(
                    "All" to "All ($allCount)",
                    "AMOLED" to "AMOLED ($amoledCount)",
                    "Dark" to "Dark ($darkCount)",
                    "Light" to "Light ($lightCount)",
                )
                val filteredThemes = remember(themeFilter) {
                    when (themeFilter) {
                        "AMOLED" -> ThemeOption.entries.filter { it.category == ThemeCategory.AMOLED }
                        "Dark" -> ThemeOption.entries.filter { it.category == ThemeCategory.DARK }
                        "Light" -> ThemeOption.entries.filter { it.category == ThemeCategory.LIGHT }
                        else -> ThemeOption.entries
                    }
                }
                SettingsSection(title = "Appearance & Layout") {
                    FlowFilterChipRow(
                        chips = themeFilterOptions.map { it.second },
                        selectedChip = themeFilterOptions.firstOrNull { it.first == themeFilter }?.second ?: "All ($allCount)",
                        onChipSelected = { label ->
                            themeFilterOptions.firstOrNull { it.second == label }?.let { themeFilter = it.first }
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(filteredThemes, key = { it.id }) { option ->
                            val preview = colorSchemeFor(option)
                            val selected = option == settings.theme
                            Column(
                                modifier = Modifier
                                    .width(104.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(14.dp),
                                    )
                                    .clickable { onThemeSelected(option) }
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                // Mini app palette preview (background + surface bar + primary/secondary/tertiary dots)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(preview.background)
                                        .border(1.dp, preview.outline.copy(alpha = 0.7f), RoundedCornerShape(9.dp))
                                        .padding(6.dp),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(Modifier.size(10.dp).clip(CircleShape).background(preview.primary))
                                            Box(Modifier.size(10.dp).clip(CircleShape).background(preview.secondary))
                                            Box(Modifier.size(10.dp).clip(CircleShape).background(preview.tertiary))
                                        }
                                        if (selected) {
                                            Icon(Icons.Outlined.Check, null, tint = preview.primary, modifier = Modifier.size(13.dp))
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(preview.surfaceContainerHigh),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(0.45f)
                                                .height(14.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(preview.primaryContainer),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${settings.theme.label} (${settings.theme.category.label}) — ${settings.theme.description}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Default start tab", style = MaterialTheme.typography.titleSmall)
                    val tabOptions = listOf("home" to "Home", "subs" to "Subs", "music" to "Music", "library" to "Library")
                    FlowFilterChipRow(
                        chips = tabOptions.map { it.second },
                        selectedChip = tabOptions.firstOrNull { it.first == settings.defaultStartTab }?.second ?: "Home",
                        onChipSelected = { label -> tabOptions.firstOrNull { it.second == label }?.let { onStartTabSelected(it.first) } },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Content region", style = MaterialTheme.typography.titleSmall)
                    FlowFilterChipRow(
                        chips = listOf("IN", "US", "GB", "CA", "AU", "DE", "JP", "BR"),
                        selectedChip = settings.contentCountry,
                        onChipSelected = onContentCountrySelected,
                    )
                    Spacer(Modifier.height(6.dp))
                    ToggleRow("Hide Shorts tab", settings.hideShortsTab, onHideShortsTabChanged)
                    ToggleRow("Hide Music tab", settings.hideMusicTab, onHideMusicTabChanged)
                    ToggleRow("Hide Shorts from feeds", settings.filterShortsFromFeeds, onFilterShortsFromFeedsChanged)
                    ToggleRow("Show Continue Watching shelf", settings.showContinueWatching, onShowContinueWatchingChanged)
                    ToggleRow("Compact feed cards", settings.compactFeedCards, onCompactFeedCardsChanged)
                    ToggleRow("Hide comments in player", settings.hideComments, onHideCommentsChanged)
                    ToggleRow("Hide related videos in player", settings.hideRelatedVideos, onHideRelatedVideosChanged)
                }
            }

            // 2. Network & Streaming Engine
            item(key = "network_stream") {
                SettingsSection(title = "Network & Streaming") {
                    FlowFilterChipRow(
                        chips = StreamEngine.entries.map { it.shortLabel },
                        selectedChip = settings.streamEngine.shortLabel,
                        onChipSelected = { label -> StreamEngine.entries.firstOrNull { it.shortLabel == label }?.let(onStreamEngineSelected) },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Wi-Fi quality cap", style = MaterialTheme.typography.titleSmall)
                    FlowFilterChipRow(
                        chips = listOf(360, 480, 720, 1080, 1440, 2160).map { "${it}p" },
                        selectedChip = "${settings.preferredQualityHeight}p",
                        onChipSelected = { label -> label.removeSuffix("p").toIntOrNull()?.let(onPreferredQualitySelected) },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Mobile data quality cap", style = MaterialTheme.typography.titleSmall)
                    FlowFilterChipRow(
                        chips = listOf(240, 360, 480, 720, 1080).map { "${it}p" },
                        selectedChip = "${settings.mobileQualityHeight}p",
                        onChipSelected = { label -> label.removeSuffix("p").toIntOrNull()?.let(onMobileQualitySelected) },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Preferred video codec", style = MaterialTheme.typography.titleSmall)
                    FlowFilterChipRow(
                        chips = VideoCodecPreference.entries.map { it.shortLabel },
                        selectedChip = settings.preferredCodec.shortLabel,
                        onChipSelected = { lbl ->
                            VideoCodecPreference.entries.firstOrNull { it.shortLabel == lbl }?.let(onPreferredCodecSelected)
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Video / stream buffer", style = MaterialTheme.typography.titleSmall)
                    FlowFilterChipRow(
                        chips = StreamBufferPreset.entries.map { it.shortLabel },
                        selectedChip = settings.streamBufferPreset.shortLabel,
                        onChipSelected = { lbl ->
                            StreamBufferPreset.entries.firstOrNull { it.shortLabel == lbl }?.let(onStreamBufferPresetSelected)
                        },
                    )
                    Text(
                        text = "${settings.streamBufferPreset.detailLabel} (RAM size applies on restart)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    ToggleRow("Disk stream cache (256 MB LRU)", settings.streamCacheEnabled, onStreamCacheEnabledChanged)
                    ToggleRow("Show buffer indicator in player", settings.showBufferIndicator, onShowBufferIndicatorChanged)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Cached: ${UserControlHelpers.formatBytesCompact(streamCacheUsedBytes)} / 256 MB",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(onClick = onClearStreamCache) {
                            Text("Clear buffer")
                        }
                    }
                    ToggleRow("Wi-Fi only downloads", settings.wifiOnlyDownloads, onWifiOnlyDownloadsChanged)
                }
            }

            // 3. Playback, Speed & Gestures
            item(key = "playback_gestures") {
                SettingsSection(title = "Playback & Gestures") {
                    Text("Default playback speed", style = MaterialTheme.typography.titleSmall)
                    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                    FlowFilterChipRow(
                        chips = speeds.map { "${it}x" },
                        selectedChip = "${settings.defaultPlaybackSpeed}x",
                        onChipSelected = { lbl -> lbl.removeSuffix("x").toFloatOrNull()?.let(onDefaultSpeedSelected) },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Double-tap seek step", style = MaterialTheme.typography.titleSmall)
                    FlowFilterChipRow(
                        chips = listOf(5, 10, 15, 20, 30).map { "${it}s" },
                        selectedChip = "${settings.seekStepSeconds}s",
                        onChipSelected = { lbl -> lbl.removeSuffix("s").toIntOrNull()?.let(onSeekStepSelected) },
                    )
                    Spacer(Modifier.height(8.dp))
                    Text("Preferred captions language", style = MaterialTheme.typography.titleSmall)
                    val captionOptions = listOf("" to "Off", "en" to "EN", "hi" to "HI", "es" to "ES", "fr" to "FR", "de" to "DE", "ja" to "JA")
                    FlowFilterChipRow(
                        chips = captionOptions.map { it.second },
                        selectedChip = captionOptions.firstOrNull { it.first == settings.preferredCaptionLang.lowercase() }?.second ?: "Off",
                        onChipSelected = { lbl ->
                            captionOptions.firstOrNull { it.second == lbl }?.let { onPreferredCaptionSelected(it.first) }
                        },
                    )
                    ToggleRow("Double-tap left/right to seek", settings.enableDoubleTapSeek, onDoubleTapSeekChanged)
                    ToggleRow("Swipe for brightness & volume", settings.enableSwipeGestures, onSwipeGesturesChanged)
                    ToggleRow("Auto-resume from last position", settings.autoResumeEnabled, onAutoResumeChanged)
                    ToggleRow("Skip silence (great for podcasts)", settings.skipSilenceEnabled, onSkipSilenceChanged)
                    ToggleRow("Background audio playback", settings.backgroundPlayback, onBackgroundPlaybackChanged)
                    if (settings.backgroundPlayback) {
                        Text(
                            "Keep audio running with screen off by allowing notifications and unrestricted battery.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onOpenNotificationSettings, modifier = Modifier.weight(1f)) {
                                Text("Notifications", maxLines = 1)
                            }
                            OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.weight(1f)) {
                                Text("Battery", maxLines = 1)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    ToggleRow("Auto-play next video", settings.autoPlayNext, onAutoPlayNextChanged)
                }
            }

            // 3b. Music, Crossfade, Smart Replace & Optional Last.fm
            item(key = "music_lastfm") {
                SettingsSection(title = "Music & Last.fm") {
                    Text("Crossfade between Music tracks", style = MaterialTheme.typography.titleSmall)
                    val cfOptions = listOf(0 to "Off", 2 to "2s", 4 to "4s", 6 to "6s", 8 to "8s", 10 to "10s")
                    FlowFilterChipRow(
                        chips = cfOptions.map { it.second },
                        selectedChip = cfOptions.firstOrNull { it.first == settings.crossfadeSeconds }?.second ?: "Off",
                        onChipSelected = { lbl -> cfOptions.firstOrNull { it.second == lbl }?.let { onCrossfadeSelected(it.first) } },
                    )
                    Spacer(Modifier.height(4.dp))
                    ToggleRow("Smart Replace for unavailable tracks", settings.smartReplaceEnabled, onSmartReplaceChanged)
                    Spacer(Modifier.height(10.dp))
                    Text("Last.fm Scrobbling (Optional)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(2.dp))
                    if (settings.lastFmUsername.isNotBlank()) {
                        Text(
                            text = if (lastFmPendingCount > 0) {
                                "Signed in as ${settings.lastFmUsername} • $lastFmPendingCount queued offline"
                            } else {
                                "Signed in as ${settings.lastFmUsername}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        ToggleRow("Enable scrobbling", settings.lastFmEnabled, onLastFmEnabledChanged)
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = onDisconnectLastFm, modifier = Modifier.fillMaxWidth()) {
                            Text("Disconnect Last.fm")
                        }
                    } else {
                        Text(
                            "Off by default. Uses HTTPS only and stores your session key locally in noBackupFilesDir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = lfmApiKey,
                            onValueChange = { lfmApiKey = it },
                            label = { Text("Last.fm API Key") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = lfmApiSecret,
                            onValueChange = { lfmApiSecret = it },
                            label = { Text("Last.fm API Secret") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = lfmUser,
                            onValueChange = { lfmUser = it },
                            label = { Text("Last.fm Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = lfmPass,
                            onValueChange = { lfmPass = it },
                            label = { Text("Last.fm Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                isConnectingLfm = true
                                val p = lfmPass
                                onConnectLastFm(lfmApiKey, lfmApiSecret, lfmUser, p) { ok ->
                                    isConnectingLfm = false
                                    if (ok) {
                                        lfmPass = ""
                                        lfmApiSecret = ""
                                    }
                                }
                            },
                            enabled = !isConnectingLfm && lfmApiKey.isNotBlank() && lfmApiSecret.isNotBlank() && lfmUser.isNotBlank() && lfmPass.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (isConnectingLfm) "Connecting…" else "Connect Last.fm")
                        }
                    }
                }
            }

            // 4. Downloads & yt-dlp Power Options
            item(key = "downloads_power") {
                SettingsSection(title = "Downloads & yt-dlp") {
                    DownloadEngine.entries.forEach { engine ->
                        val selected = engine == settings.downloadEngine
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onDownloadEngineSelected(engine) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(engine.label, style = MaterialTheme.typography.titleSmall)
                                Text(engine.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (selected) Icon(Icons.Outlined.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    ToggleRow("Embed English subtitles", settings.embedSubtitles, onEmbedSubsChanged)
                    ToggleRow("Embed thumbnail art (FFmpeg)", settings.downloadEmbedThumbnail, onDownloadEmbedThumbChanged)
                    ToggleRow("Include channel name in filename", settings.downloadIncludeChannel, onDownloadIncludeChannelChanged)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = ytDlpArgsDraft,
                        onValueChange = { ytDlpArgsDraft = it },
                        label = { Text("Custom yt-dlp CLI flags (optional)") },
                        placeholder = { Text("--concurrent-fragments 4") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { onYtDlpCustomArgsSaved(ytDlpArgsDraft.trim()) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Save custom yt-dlp flags")
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("yt-dlp version: ${ytDlpVersion ?: "Initialized on first use"}", style = MaterialTheme.typography.bodySmall)
                    if (!ytDlpUpdateStatus.isNullOrBlank()) {
                        Text(ytDlpUpdateStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = onUpdateYtDlp, enabled = !isUpdatingYtDlp, modifier = Modifier.fillMaxWidth()) {
                        if (isUpdatingYtDlp) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Updating yt-dlp…")
                        } else {
                            Icon(Icons.Outlined.SystemUpdateAlt, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Update yt-dlp binary")
                        }
                    }
                }
            }

            // 5. Community Enhancements & Custom Instance URL
            item(key = "community_enhancements") {
                SettingsSection(title = "Community Enhancements") {
                    ToggleRow("SponsorBlock enabled", settings.sponsorBlockEnabled, onSponsorBlockChanged)
                    if (settings.sponsorBlockEnabled) {
                        Text("Sponsors & self-promo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowFilterChipRow(
                            chips = SponsorAction.entries.map { it.label },
                            selectedChip = settings.sponsorActionMode.label,
                            onChipSelected = { lbl -> SponsorAction.entries.firstOrNull { it.label == lbl }?.let(onSponsorActionModeChanged) },
                        )
                        Text("Intros, outros & reminders", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowFilterChipRow(
                            chips = SponsorAction.entries.map { it.label },
                            selectedChip = settings.sponsorIntroAction.label,
                            onChipSelected = { lbl -> SponsorAction.entries.firstOrNull { it.label == lbl }?.let(onSponsorIntroActionChanged) },
                        )
                        Text("Filler & non-music sections", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowFilterChipRow(
                            chips = SponsorAction.entries.map { it.label },
                            selectedChip = settings.sponsorFillerAction.label,
                            onChipSelected = { lbl -> SponsorAction.entries.firstOrNull { it.label == lbl }?.let(onSponsorFillerActionChanged) },
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = sbUrlDraft,
                            onValueChange = { sbUrlDraft = it },
                            label = { Text("SponsorBlock server URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = { onSponsorBlockBaseUrlSaved(sbUrlDraft.trim()) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Save server URL")
                        }
                    }
                    ToggleRow("Return YouTube Dislike", settings.rydEnabled, onRydChanged)
                    ToggleRow("DeArrow titles & thumbnails", settings.deArrowEnabled, onDeArrowChanged)
                }
            }

            // 6. Privacy, Keyword Filter & Data Control
            item(key = "privacy_filters") {
                SettingsSection(title = "Privacy, Filters & Data") {
                    Text("YouTube / Google Account (Optional)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (accountState.isSignedIn) {
                            "Signed in via ${accountState.methodLabel} (${accountState.cookieCount} encrypted cookies)"
                        } else {
                            "Not signed in — sign in via Google WebView or cookies.txt"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (accountState.isSignedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onOpenAccount, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.AccountCircle, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (accountState.isSignedIn) "Manage" else "Sign In / Cookies", maxLines = 1)
                        }
                        if (accountState.isSignedIn) {
                            OutlinedButton(onClick = onSignOutAccount, modifier = Modifier.weight(1f)) {
                                Text("Sign Out", maxLines = 1)
                            }
                        }
                    }
                    if (accountState.isSignedIn && accountState.hasAuthCookies) {
                        Spacer(Modifier.height(6.dp))
                        ToggleRow("Sync recs, history & playlists", settings.accountSyncEnabled, onAccountSyncEnabledChanged)
                        if (accountSyncState.lastSummary.isNotBlank()) {
                            Text(
                                text = "Last sync: ${accountSyncState.lastSummary}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onSyncAccountNow,
                            enabled = !accountSyncState.isSyncing,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (accountSyncState.isSyncing) "Syncing YouTube data…" else "Sync YouTube Data Now")
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    ToggleRow("Incognito: pause watch history", settings.pauseWatchHistory, onPauseWatchHistoryChanged)
                    ToggleRow("Pause search history", settings.pauseSearchHistory, onPauseSearchHistoryChanged)
                    ToggleRow("Block screenshots & recents preview", settings.secureScreenEnabled, onSecureScreenChanged)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = keywordsDraft,
                        onValueChange = { keywordsDraft = it },
                        label = { Text("Blocked keywords / channels (comma-separated)") },
                        placeholder = { Text("clickbait, prank, spoilers") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = { onBlockedKeywordsSaved(keywordsDraft) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Apply keyword filter")
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("NewPipe Subscriptions (JSON)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onImportNewPipeSubs, modifier = Modifier.weight(1f)) { Text("Import NewPipe") }
                        OutlinedButton(onClick = onExportNewPipeSubs, modifier = Modifier.weight(1f)) { Text("Export NewPipe") }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Full YT Floss Backup", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onImportFullBackup, modifier = Modifier.weight(1f)) { Text("Restore All") }
                        OutlinedButton(onClick = onExportFullBackup, modifier = Modifier.weight(1f)) { Text("Backup All") }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onClearHistory, modifier = Modifier.weight(1f)) { Text("Clear Watch") }
                        OutlinedButton(onClick = onClearSearchHistory, modifier = Modifier.weight(1f)) { Text("Clear Search") }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onClearCaches, modifier = Modifier.weight(1f)) { Text("Clear Caches") }
                        OutlinedButton(onClick = onResetDefaults, modifier = Modifier.weight(1f)) { Text("Reset Settings") }
                    }
                }
            }

            // 7. Updates, Diagnostics & About
            item(key = "app_updates") {
                SettingsSection(title = "App Updates, Diagnostics & About") {
                    Text("Current version: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodyMedium)
                    if (latestRelease != null) {
                        Text(
                            text = if (latestRelease.isUpdateAvailable) "New release: ${latestRelease.tagName}" else "Up to date (${latestRelease.tagName})",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (latestRelease.isUpdateAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ToggleRow("Check for updates on startup", settings.autoCheckUpdates, onAutoCheckUpdatesChanged)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Install unknown apps permission", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (canInstallPackages) "Allowed — in-app updates enabled" else "Not allowed — tap Allow to enable updates",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (canInstallPackages) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        OutlinedButton(onClick = onRequestInstallPermission) {
                            Text(if (canInstallPackages) "Manage" else "Allow")
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    if (updateDownloadProgress != null) {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { updateDownloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Downloading & verifying SHA-256… ${(updateDownloadProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onCheckUpdates, enabled = !isCheckingUpdate && updateDownloadProgress == null, modifier = Modifier.weight(1f)) {
                            Text(if (isCheckingUpdate) "Checking…" else "Check Updates", maxLines = 1)
                        }
                        if (latestRelease?.isUpdateAvailable == true) {
                            if (latestRelease.apkDownloadUrl != null && latestRelease.checksumsUrl != null) {
                                Button(
                                    onClick = { onDownloadUpdate(latestRelease) },
                                    enabled = updateDownloadProgress == null,
                                    modifier = Modifier.weight(1f),
                                ) { Text("Install", maxLines = 1) }
                            } else {
                                OutlinedButton(
                                    onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestRelease.releaseUrl))) } },
                                    modifier = Modifier.weight(1f),
                                ) { Text("Download", maxLines = 1) }
                            }
                        }
                    }
                    if (latestRelease?.isUpdateAvailable == true && latestRelease.apkDownloadUrl != null) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(latestRelease.releaseUrl))) } },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("View Release Notes on GitHub") }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onOpenChangelog, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.History, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View Changelog")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onOpenCrashReports, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.BugReport, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (crashReportsCount > 0) "Crashes ($crashReportsCount)" else "Crashes", maxLines = 1)
                        }
                        OutlinedButton(onClick = onOpenAbout, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Info, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("About", maxLines = 1)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "GPLv3 open source. No Google account, ads, or telemetry. Powered by NewPipeExtractor, yt-dlp, FFmpeg, Media3, SponsorBlock, RYD, DeArrow & LRCLIB.",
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
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
