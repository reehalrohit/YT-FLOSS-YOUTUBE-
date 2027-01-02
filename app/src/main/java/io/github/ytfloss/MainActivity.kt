package io.github.ytfloss

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.ytfloss.data.extractor.MediaRepository
import io.github.ytfloss.data.model.ThemeOption
import io.github.ytfloss.data.model.UserControlHelpers
import io.github.ytfloss.security.SignatureVerifier
import io.github.ytfloss.ui.components.BottomTab
import io.github.ytfloss.ui.components.ChangelogDialog
import io.github.ytfloss.ui.components.DownloadBottomSheet
import io.github.ytfloss.ui.components.FlowBottomNavigationBar
import io.github.ytfloss.ui.components.MiniPlayerBar
import io.github.ytfloss.ui.components.UpdateAvailableDialog
import io.github.ytfloss.ui.screens.AboutScreen
import io.github.ytfloss.ui.screens.AccountSignInScreen
import io.github.ytfloss.ui.screens.BucketListScreen
import io.github.ytfloss.ui.screens.ChannelScreen
import io.github.ytfloss.ui.screens.CrashRecoveryDialog
import io.github.ytfloss.ui.screens.CrashReportsScreen
import io.github.ytfloss.ui.screens.DownloadsScreen
import io.github.ytfloss.ui.screens.HomeScreen
import io.github.ytfloss.ui.screens.LibraryScreen
import io.github.ytfloss.ui.screens.MusicPlayerScreen
import io.github.ytfloss.ui.screens.MusicScreen
import io.github.ytfloss.ui.screens.PlayerScreen
import io.github.ytfloss.ui.screens.PlaylistsScreen
import io.github.ytfloss.ui.screens.SaveToPlaylistDialog
import io.github.ytfloss.ui.screens.SearchScreen
import io.github.ytfloss.ui.screens.SettingsScreen
import io.github.ytfloss.ui.screens.ShortsScreen
import io.github.ytfloss.ui.screens.SubscriptionsScreen
import io.github.ytfloss.ui.screens.TasteProfileScreen
import io.github.ytfloss.ui.screens.WhyThisVideoSheet
import io.github.ytfloss.ui.theme.YtFlossTheme
import io.github.ytfloss.ui.viewmodel.MainViewModel
import androidx.media3.common.C
import java.io.File
import kotlinx.coroutines.launch

private const val ACTION_PIP_CONTROL = "io.github.ytfloss.ACTION_PIP_CONTROL"
private const val EXTRA_PIP_CONTROL = "control"
private const val PIP_TOGGLE_PLAY = 1
private const val PIP_SEEK_FORWARD = 2
private const val PIP_AUDIO_ONLY = 3

private sealed interface SubRoute {
    data object None : SubRoute
    data object Search : SubRoute
    data object Downloads : SubRoute
    data object Settings : SubRoute
    data object Account : SubRoute
    data object CrashReports : SubRoute
    data object About : SubRoute
    data object TasteProfile : SubRoute
    data object History : SubRoute
    data object WatchLater : SubRoute
    data object LikedVideos : SubRoute
    data object LikedMusic : SubRoute
    data object SavedShorts : SubRoute
    data object Playlists : SubRoute
    data class Channel(val url: String) : SubRoute
}

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    private var signatureValid: Boolean = false
    private var pipReceiverRegistered: Boolean = false
    private var leftPipToAudio: Boolean = false

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!signatureValid || intent?.action != ACTION_PIP_CONTROL) return
            when (intent.getIntExtra(EXTRA_PIP_CONTROL, 0)) {
                PIP_TOGGLE_PLAY -> viewModel.togglePlayPause()
                PIP_SEEK_FORWARD -> viewModel.seekBy(10_000L)
                PIP_AUDIO_ONLY -> switchPipToAudioOnly()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        signatureValid = SignatureVerifier.isOfficialBuild(this)
        if (!signatureValid) {
            setContent {
                YtFlossTheme(themeOption = ThemeOption.OLED_BLACK) {
                    TamperedBuildScreen(onExit = { finishAndRemoveTask() })
                }
            }
            return
        }

        val filter = IntentFilter(ACTION_PIP_CONTROL)
        ContextCompat.registerReceiver(this, pipReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        pipReceiverRegistered = true

        handleIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val playerState by viewModel.playerState.collectAsState()
            val pendingInstallApk by viewModel.pendingInstallApk.collectAsState()

            LaunchedEffect(settings.secureScreenEnabled) {
                if (settings.secureScreenEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(playerState.isPlaying, playerState.isExpanded) {
                updatePipParams(isPlaying = playerState.isPlaying, isVideoExpanded = playerState.isExpanded)
            }

            LaunchedEffect(pendingInstallApk) {
                val apkFile = pendingInstallApk ?: return@LaunchedEffect
                viewModel.consumePendingInstallApk()
                installVerifiedApk(apkFile)
            }

            YtFlossTheme(themeOption = settings.theme) {
                YtFlossAppRoot(
                    viewModel = viewModel,
                    onEnterPip = { enterPipMode() },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!signatureValid) return
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val incomingText = when (intent.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }
        if (!incomingText.isNullOrBlank()) {
            viewModel.handleIncomingTextOrUrl(incomingText)
        }
    }

    private fun buildPipParams(isPlaying: Boolean, isVideoExpanded: Boolean): PictureInPictureParams? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val audioIntent = PendingIntent.getBroadcast(
            this,
            PIP_AUDIO_ONLY,
            Intent(ACTION_PIP_CONTROL).setPackage(packageName).putExtra(EXTRA_PIP_CONTROL, PIP_AUDIO_ONLY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val toggleIntent = PendingIntent.getBroadcast(
            this,
            PIP_TOGGLE_PLAY,
            Intent(ACTION_PIP_CONTROL).setPackage(packageName).putExtra(EXTRA_PIP_CONTROL, PIP_TOGGLE_PLAY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val forwardIntent = PendingIntent.getBroadcast(
            this,
            PIP_SEEK_FORWARD,
            Intent(ACTION_PIP_CONTROL).setPackage(packageName).putExtra(EXTRA_PIP_CONTROL, PIP_SEEK_FORWARD),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val audioAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.stat_sys_headset),
            "Audio",
            "Keep playing audio only in background",
            audioIntent,
        )
        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                this,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            ),
            if (isPlaying) "Pause" else "Play",
            if (isPlaying) "Pause video" else "Play video",
            toggleIntent,
        )
        val forwardAction = RemoteAction(
            Icon.createWithResource(this, android.R.drawable.ic_media_ff),
            "+10s",
            "Seek forward 10 seconds",
            forwardIntent,
        )
        val maxActions = maxNumPictureInPictureActions
        val actions = if (maxActions >= 3) {
            listOf(audioAction, playPauseAction, forwardAction)
        } else {
            listOf(playPauseAction, forwardAction).take(maxActions)
        }
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(actions)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(isPlaying && isVideoExpanded)
        }
        return builder.build()
    }

    private fun switchPipToAudioOnly() {
        leftPipToAudio = true
        val params = viewModel.exoPlayer.trackSelectionParameters
        if (C.TRACK_TYPE_VIDEO !in params.disabledTrackTypes) {
            viewModel.exoPlayer.trackSelectionParameters = params
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                .build()
        }
        if (!viewModel.exoPlayer.playWhenReady) {
            viewModel.exoPlayer.play()
        }
        if (!moveTaskToBack(false)) {
            finish()
        }
    }

    override fun onStart() {
        super.onStart()
        if (leftPipToAudio) {
            leftPipToAudio = false
            val params = viewModel.exoPlayer.trackSelectionParameters
            if (C.TRACK_TYPE_VIDEO in params.disabledTrackTypes) {
                viewModel.exoPlayer.trackSelectionParameters = params
                    .buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false)
                    .build()
            }
        }
    }

    private fun updatePipParams(isPlaying: Boolean, isVideoExpanded: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            buildPipParams(isPlaying, isVideoExpanded)?.let { params ->
                runCatching { setPictureInPictureParams(params) }
            }
        }
    }

    private fun enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val st = viewModel.playerState.value
            buildPipParams(isPlaying = st.isPlaying, isVideoExpanded = true)?.let { params ->
                runCatching { enterPictureInPictureMode(params) }
            }
        }
    }

    private fun installVerifiedApk(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, "Allow \"Install unknown apps\" for YT Floss to update", Toast.LENGTH_LONG).show()
            val permIntent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            runCatching { startActivity(permIntent) }
            return
        }
        val uri = runCatching {
            FileProvider.getUriForFile(this, "${packageName}.fileprovider", apkFile)
        }.getOrNull() ?: return
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(installIntent) }
            .onFailure { Toast.makeText(this, "Could not launch installer", Toast.LENGTH_SHORT).show() }
    }

    override fun onStop() {
        super.onStop()
        if (signatureValid && !isInPictureInPictureMode && !leftPipToAudio && !viewModel.settings.value.backgroundPlayback) {
            viewModel.exoPlayer.pause()
        }
    }

    override fun onDestroy() {
        if (pipReceiverRegistered) {
            runCatching { unregisterReceiver(pipReceiver) }
            pipReceiverRegistered = false
        }
        super.onDestroy()
    }
}

@Composable
private fun TamperedBuildScreen(onExit: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Unofficial or Modified APK",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "This app's signing certificate does not match the official YT Floss release. Please install an official build from GitHub Releases.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onExit) {
                Text("Close app")
            }
        }
    }
}

@Composable
private fun YtFlossAppRoot(
    viewModel: MainViewModel,
    onEnterPip: () -> Unit,
) {
    val settings by viewModel.settings.collectAsState()
    var activeTab by remember { mutableStateOf(BottomTab.HOME) }
    var appliedDefaultTab by remember { mutableStateOf(false) }
    LaunchedEffect(settings.defaultStartTab) {
        if (!appliedDefaultTab) {
            appliedDefaultTab = true
            BottomTab.entries.firstOrNull { it.route == settings.defaultStartTab }?.let { activeTab = it }
        }
    }

    val visibleTabs = remember(settings.hideShortsTab, settings.hideMusicTab) {
        BottomTab.entries.filter { tab ->
            !(settings.hideShortsTab && tab == BottomTab.SHORTS) &&
                !(settings.hideMusicTab && tab == BottomTab.MUSIC)
        }
    }
    LaunchedEffect(visibleTabs) {
        if (activeTab !in visibleTabs) {
            activeTab = BottomTab.HOME
        }
    }
    LaunchedEffect(activeTab) {
        when (activeTab) {
            BottomTab.SHORTS -> viewModel.ensureShortsLoaded()
            BottomTab.MUSIC -> viewModel.ensureMusicLoaded()
            else -> Unit
        }
    }

    var subRoute by remember { mutableStateOf<SubRoute>(SubRoute.None) }
    val uiScope = rememberCoroutineScope()

    val homeState by viewModel.homeState.collectAsState()
    val shortsState by viewModel.shortsState.collectAsState()
    val musicState by viewModel.musicState.collectAsState()
    val continueWatching by viewModel.continueWatching.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val subsFeed by viewModel.subsFeed.collectAsState()
    val subsLoading by viewModel.subsLoading.collectAsState()
    val subsFilter by viewModel.subsFilter.collectAsState()
    val searchState by viewModel.searchState.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
    val queueState by viewModel.queueState.collectAsState()
    val channelState by viewModel.channelState.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val downloadsCount by viewModel.downloadsCount.collectAsState()
    val history by viewModel.history.collectAsState()
    val historyCount by viewModel.historyCount.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val playlistCount by viewModel.playlistCount.collectAsState()
    val selectedPlaylist by viewModel.selectedPlaylist.collectAsState()
    val selectedPlaylistVideos by viewModel.selectedPlaylistVideos.collectAsState()
    val watchLater by viewModel.watchLater.collectAsState()
    val watchLaterCount by viewModel.watchLaterCount.collectAsState()
    val likedVideos by viewModel.likedVideos.collectAsState()
    val likedVideosCount by viewModel.likedVideosCount.collectAsState()
    val likedMusic by viewModel.likedMusic.collectAsState()
    val likedMusicCount by viewModel.likedMusicCount.collectAsState()
    val savedShorts by viewModel.savedShorts.collectAsState()
    val savedShortsCount by viewModel.savedShortsCount.collectAsState()
    val downloadSheetVideo by viewModel.downloadSheetVideo.collectAsState()
    val deArrowOverrides by viewModel.deArrowOverrides.collectAsState()
    val tasteProfile by viewModel.tasteProfile.collectAsState()
    val localTasteProfile by viewModel.localTasteProfile.collectAsState()
    val recommendationReasons by viewModel.recommendationReasons.collectAsState()
    val discoveryQueries by viewModel.discoveryQueries.collectAsState()
    var whyThisVideo by remember { mutableStateOf<io.github.ytfloss.data.model.VideoItem?>(null) }
    val ytDlpVersion by viewModel.ytDlpVersion.collectAsState()
    val ytDlpUpdateStatus by viewModel.ytDlpUpdateStatus.collectAsState()
    val isUpdatingYtDlp by viewModel.isUpdatingYtDlp.collectAsState()
    val latestRelease by viewModel.latestRelease.collectAsState()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsState()
    val showUpdatePopup by viewModel.showUpdatePopup.collectAsState()
    val updateDownloadProgress by viewModel.updateDownloadProgress.collectAsState()
    val crashReports by viewModel.crashReports.collectAsState()
    val pendingCrashDialog by viewModel.pendingCrashDialog.collectAsState()
    val isUploadingCrashes by viewModel.isUploadingCrashes.collectAsState()
    val crashUploadStatus by viewModel.crashUploadStatus.collectAsState()
    val accountState by viewModel.accountState.collectAsState()
    val accountSyncState by viewModel.accountSyncState.collectAsState()
    val localTracks by viewModel.localTracks.collectAsState()
    val isLoadingLocalMusic by viewModel.isLoadingLocalMusic.collectAsState()
    val eqState by viewModel.eqState.collectAsState()
    val lastFmPendingCount by viewModel.lastFmPendingCount.collectAsState()
    val streamCacheUsedBytes by viewModel.streamCacheUsedBytes.collectAsState()
    val pendingChannelUrl by viewModel.pendingChannelUrl.collectAsState()
    val sleepTimerRemainingMs by viewModel.sleepTimerRemainingMs.collectAsState()
    val sleepAtEndOfMedia by viewModel.sleepAtEndOfMedia.collectAsState()
    val loopVideo by viewModel.loopVideo.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    var showSaveDialog by remember { mutableStateOf(false) }
    var showChangelogDialog by remember { mutableStateOf(false) }

    val sleepTimerLabel = when {
        sleepAtEndOfMedia -> "End"
        sleepTimerRemainingMs > 0L -> UserControlHelpers.formatSleepCountdown(sleepTimerRemainingMs)
        else -> ""
    }

    // Apply user's Shorts filter & blocked keyword/channel list cleanly on feeds
    val filteredHomeVideos = remember(homeState.items, settings.filterShortsFromFeeds, settings.blockedKeywords) {
        UserControlHelpers.filterFeedVideos(homeState.items, settings.filterShortsFromFeeds, settings.blockedKeywords)
    }
    val filteredSubsVideos = remember(subsFeed, settings.filterShortsFromFeeds, settings.blockedKeywords) {
        UserControlHelpers.filterFeedVideos(subsFeed, settings.filterShortsFromFeeds, settings.blockedKeywords)
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var canInstallPackages by remember {
        mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls())
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstallPackages = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                    context.packageManager.canRequestPackageInstalls()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requestInstallPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            runCatching { context.startActivity(intent) }
                .onFailure { Toast.makeText(context, "Could not open install permission settings", Toast.LENGTH_SHORT).show() }
        }
    }

    val openNotificationSettings: () -> Unit = {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }
        runCatching { context.startActivity(intent) }
    }

    val openBatterySettings: () -> Unit = {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        runCatching { context.startActivity(intent) }
            .onFailure {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                    )
                }
            }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    val importSubsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let(viewModel::importNewPipeSubscriptionsJson)
        }
    }

    val exportSubsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val payload = viewModel.exportNewPipeSubscriptionsJson()
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
                Toast.makeText(context, "Exported NewPipe subscriptions", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importFullBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let(viewModel::importFullBackupJson)
        }
    }

    val exportFullBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            uiScope.launch {
                val payload = viewModel.exportFullBackupJson()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
                    Toast.makeText(context, "Full backup saved", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val importTasteProfileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let(viewModel::importTasteProfileJson)
        }
    }

    val exportTasteProfileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val payload = viewModel.exportTasteProfileJson()
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
                Toast.makeText(context, "Taste profile exported", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(toastMessage) {
        if (!toastMessage.isNullOrBlank()) {
            Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    val anyPlayerExpanded = playerState.isExpanded || playerState.isMusicExpanded
    BackHandler(enabled = anyPlayerExpanded || subRoute != SubRoute.None || activeTab != BottomTab.HOME) {
        when {
            anyPlayerExpanded -> viewModel.collapsePlayer()
            subRoute != SubRoute.None -> subRoute = SubRoute.None
            else -> activeTab = BottomTab.HOME
        }
    }

    val openChannel: (String) -> Unit = { url ->
        viewModel.collapsePlayer()
        viewModel.loadChannel(url)
        subRoute = SubRoute.Channel(url)
    }

    LaunchedEffect(pendingChannelUrl) {
        val url = pendingChannelUrl ?: return@LaunchedEffect
        viewModel.consumePendingChannelUrl()
        openChannel(url)
    }

    val openDownloadWithPermission: (io.github.ytfloss.data.model.VideoItem) -> Unit = { vid ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        viewModel.openDownloadSheet(vid)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!anyPlayerExpanded) {
                    Column(
                        modifier = if (subRoute != SubRoute.None) Modifier.navigationBarsPadding() else Modifier,
                    ) {
                        val activeVideo = playerState.video
                        AnimatedVisibility(
                            visible = activeVideo != null,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                        ) {
                            if (activeVideo != null) {
                                MiniPlayerOverlay(
                                    video = activeVideo,
                                    viewModel = viewModel,
                                    isAudioMode = playerState.isAudioMode,
                                    isPlaying = playerState.isPlaying,
                                    isLoading = playerState.isLoading,
                                    isBuffering = playerState.isBuffering,
                                    seekStepSeconds = settings.seekStepSeconds,
                                )
                            }
                        }
                        if (subRoute == SubRoute.None) {
                            FlowBottomNavigationBar(
                                currentRoute = activeTab.route,
                                visibleTabs = visibleTabs,
                                onSelect = { tab -> activeTab = tab },
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(bottom = innerPadding.calculateBottomPadding()),
            ) {
                when (val route = subRoute) {
                    SubRoute.Search -> SearchScreen(
                        query = searchState.query,
                        results = searchState.results,
                        suggestions = searchState.suggestions,
                        searchHistory = searchHistory,
                        selectedFilter = searchState.filter,
                        isLoading = searchState.isLoading,
                        errorMessage = searchState.errorMessage,
                        onQueryChange = viewModel::updateSearchQuery,
                        onSearch = viewModel::performSearch,
                        onFilterChange = viewModel::updateSearchFilter,
                        onDeleteHistoryItem = viewModel::deleteSearchHistoryItem,
                        onClearHistory = viewModel::clearSearchHistory,
                        onBack = { subRoute = SubRoute.None },
                        onVideoClick = { viewModel.playVideo(it) },
                        onDownloadClick = openDownloadWithPermission,
                        canLoadMore = searchState.canLoadMore,
                        isLoadingMore = searchState.isLoadingMore,
                        onLoadMore = viewModel::loadMoreSearchResults,
                    )

                    SubRoute.Downloads -> DownloadsScreen(
                        downloads = downloads,
                        onBack = { subRoute = SubRoute.None },
                        onCancel = viewModel::cancelDownload,
                        onDelete = viewModel::deleteDownload,
                        onRetry = viewModel::retryDownload,
                        onPlayLocal = viewModel::playLocalDownload,
                    )

                    SubRoute.Settings -> {
                        LaunchedEffect(Unit) { viewModel.refreshStreamCacheSize() }
                        SettingsScreen(
                        settings = settings,
                        ytDlpVersion = ytDlpVersion,
                        ytDlpUpdateStatus = ytDlpUpdateStatus,
                        isUpdatingYtDlp = isUpdatingYtDlp,
                        latestRelease = latestRelease,
                        isCheckingUpdate = isCheckingUpdate,
                        updateDownloadProgress = updateDownloadProgress,
                        canInstallPackages = canInstallPackages,
                        crashReportsCount = crashReports.size,
                        accountState = accountState,
                        accountSyncState = accountSyncState,
                        lastFmPendingCount = lastFmPendingCount,
                        streamCacheUsedBytes = streamCacheUsedBytes,
                        onBack = { subRoute = SubRoute.None },
                        onThemeSelected = viewModel::setTheme,
                        onStartTabSelected = viewModel::setDefaultStartTab,
                        onContentCountrySelected = viewModel::setContentCountry,
                        onHideShortsTabChanged = viewModel::setHideShortsTab,
                        onHideMusicTabChanged = viewModel::setHideMusicTab,
                        onFilterShortsFromFeedsChanged = viewModel::setFilterShortsFromFeeds,
                        onShowContinueWatchingChanged = viewModel::setShowContinueWatching,
                        onCompactFeedCardsChanged = viewModel::setCompactFeedCards,
                        onHideCommentsChanged = viewModel::setHideComments,
                        onHideRelatedVideosChanged = viewModel::setHideRelatedVideos,
                        onStreamEngineSelected = viewModel::setStreamEngine,
                        onDownloadEngineSelected = viewModel::setDownloadEngine,
                        onPreferredQualitySelected = viewModel::setPreferredQuality,
                        onMobileQualitySelected = viewModel::setMobileQuality,
                        onPreferredCodecSelected = viewModel::setPreferredCodec,
                        onPreferredCaptionSelected = viewModel::setPreferredCaptionLang,
                        onStreamBufferPresetSelected = viewModel::setStreamBufferPreset,
                        onStreamCacheEnabledChanged = viewModel::setStreamCacheEnabled,
                        onShowBufferIndicatorChanged = viewModel::setShowBufferIndicator,
                        onClearStreamCache = viewModel::clearStreamCache,
                        onWifiOnlyDownloadsChanged = viewModel::setWifiOnlyDownloads,
                        onEmbedSubsChanged = viewModel::setEmbedSubtitles,
                        onDownloadEmbedThumbChanged = viewModel::setDownloadEmbedThumbnail,
                        onDownloadIncludeChannelChanged = viewModel::setDownloadIncludeChannel,
                        onYtDlpCustomArgsSaved = viewModel::setYtDlpCustomArgs,
                        onBackgroundPlaybackChanged = viewModel::setBackgroundPlayback,
                        onOpenBatterySettings = openBatterySettings,
                        onOpenNotificationSettings = openNotificationSettings,
                        onAutoPlayNextChanged = viewModel::setAutoPlayNext,
                        onAutoResumeChanged = viewModel::setAutoResumeEnabled,
                        onSkipSilenceChanged = viewModel::setSkipSilenceEnabled,
                        onDefaultSpeedSelected = viewModel::setDefaultPlaybackSpeed,
                        onSeekStepSelected = viewModel::setSeekStepSeconds,
                        onDoubleTapSeekChanged = viewModel::setEnableDoubleTapSeek,
                        onSwipeGesturesChanged = viewModel::setEnableSwipeGestures,
                        onCrossfadeSelected = viewModel::setCrossfadeSeconds,
                        onSmartReplaceChanged = viewModel::setSmartReplaceEnabled,
                        onLastFmEnabledChanged = viewModel::setLastFmEnabled,
                        onConnectLastFm = viewModel::connectLastFm,
                        onDisconnectLastFm = viewModel::disconnectLastFm,
                        onSponsorBlockChanged = viewModel::setSponsorBlockEnabled,
                        onSponsorBlockBaseUrlSaved = viewModel::setSponsorBlockBaseUrl,
                        onSponsorActionModeChanged = viewModel::setSponsorActionMode,
                        onSponsorIntroActionChanged = viewModel::setSponsorIntroAction,
                        onSponsorFillerActionChanged = viewModel::setSponsorFillerAction,
                        onRydChanged = viewModel::setRydEnabled,
                        onDeArrowChanged = viewModel::setDeArrowEnabled,
                        onPauseWatchHistoryChanged = viewModel::setPauseWatchHistory,
                        onPauseSearchHistoryChanged = viewModel::setPauseSearchHistory,
                        onAccountSyncEnabledChanged = viewModel::setAccountSyncEnabled,
                        onSyncAccountNow = { viewModel.syncYouTubeAccountData(silent = false) },
                        onSecureScreenChanged = viewModel::setSecureScreenEnabled,
                        onBlockedKeywordsSaved = viewModel::setBlockedKeywords,
                        onAutoCheckUpdatesChanged = viewModel::setAutoCheckUpdates,
                        onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                        onDownloadUpdate = viewModel::downloadAndInstallUpdate,
                        onRequestInstallPermission = requestInstallPermission,
                        onOpenChangelog = { showChangelogDialog = true },
                        onOpenAccount = { subRoute = SubRoute.Account },
                        onSignOutAccount = viewModel::signOutAccount,
                        onOpenCrashReports = {
                            viewModel.refreshCrashReports()
                            subRoute = SubRoute.CrashReports
                        },
                        onOpenAbout = {
                            viewModel.refreshCrashReports()
                            subRoute = SubRoute.About
                        },
                        onImportNewPipeSubs = { importSubsLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        onExportNewPipeSubs = { exportSubsLauncher.launch("yt-floss-newpipe-subscriptions.json") },
                        onImportFullBackup = { importFullBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        onExportFullBackup = { exportFullBackupLauncher.launch("yt-floss-full-backup.json") },
                        onUpdateYtDlp = viewModel::updateYtDlp,
                        onClearHistory = viewModel::clearHistory,
                        onClearSearchHistory = viewModel::clearSearchHistory,
                        onClearCaches = viewModel::clearAllCaches,
                        onResetDefaults = viewModel::resetAllSettings,
                    )
                    }

                    SubRoute.Account -> AccountSignInScreen(
                        accountState = accountState,
                        accountSyncState = accountSyncState,
                        accountSyncEnabled = settings.accountSyncEnabled,
                        onAccountSyncEnabledChanged = viewModel::setAccountSyncEnabled,
                        onSyncNow = { viewModel.syncYouTubeAccountData(silent = false) },
                        onBack = { subRoute = SubRoute.None },
                        onSaveCookiesRaw = viewModel::saveAccountCookiesFromRaw,
                        onSignOut = viewModel::signOutAccount,
                    )

                    SubRoute.CrashReports -> CrashReportsScreen(
                        reports = crashReports,
                        autoSendEnabled = settings.autoSendCrashReports,
                        webhookUrl = settings.crashReportWebhookUrl,
                        promptOnLaunch = settings.crashPromptOnLaunch,
                        isUploading = isUploadingCrashes,
                        uploadStatus = crashUploadStatus,
                        onAutoSendChanged = viewModel::setAutoSendCrashReports,
                        onWebhookUrlSaved = viewModel::setCrashReportWebhookUrl,
                        onPromptOnLaunchChanged = viewModel::setCrashPromptOnLaunch,
                        onTestWebhook = viewModel::sendTestCrashReport,
                        onUploadPendingNow = viewModel::uploadPendingCrashReportsNow,
                        onBack = { subRoute = SubRoute.None },
                        onDeleteReport = viewModel::deleteCrashReport,
                        onClearAll = viewModel::clearCrashReports,
                    )

                    SubRoute.About -> AboutScreen(
                        crashReportsCount = crashReports.size,
                        ytDlpVersion = ytDlpVersion,
                        isCheckingUpdate = isCheckingUpdate,
                        onBack = { subRoute = SubRoute.None },
                        onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                        onOpenChangelog = { showChangelogDialog = true },
                        onOpenCrashReports = {
                            viewModel.refreshCrashReports()
                            subRoute = SubRoute.CrashReports
                        },
                    )

                    SubRoute.History -> BucketListScreen(
                        title = "History",
                        videos = history,
                        emptySubtitle = "Videos you stream will appear here locally.",
                        onBack = { subRoute = SubRoute.None },
                        onVideoClick = { viewModel.playVideo(it) },
                        onDownloadClick = openDownloadWithPermission,
                        onClearAll = viewModel::clearHistory,
                    )

                    SubRoute.WatchLater -> BucketListScreen(
                        title = "Watch Later",
                        videos = watchLater,
                        emptySubtitle = "Save videos from any menu or player to watch later.",
                        onBack = { subRoute = SubRoute.None },
                        onVideoClick = { viewModel.playVideo(it) },
                        onDownloadClick = openDownloadWithPermission,
                    )

                    SubRoute.LikedVideos -> BucketListScreen(
                        title = "Liked videos",
                        videos = likedVideos,
                        emptySubtitle = "Videos you like are stored privately on your device.",
                        onBack = { subRoute = SubRoute.None },
                        onVideoClick = { viewModel.playVideo(it) },
                        onDownloadClick = openDownloadWithPermission,
                    )

                    SubRoute.LikedMusic -> BucketListScreen(
                        title = "Liked music",
                        videos = likedMusic,
                        emptySubtitle = "Heart songs in the Music tab to save them here.",
                        onBack = { subRoute = SubRoute.None },
                        onVideoClick = { viewModel.playVideo(it, audioOnly = true, queueTracks = likedMusic) },
                        onDownloadClick = openDownloadWithPermission,
                    )

                    SubRoute.SavedShorts -> BucketListScreen(
                        title = "Saved Shorts",
                        videos = savedShorts,
                        emptySubtitle = "Bookmark Shorts to watch them anytime.",
                        onBack = { subRoute = SubRoute.None },
                        onVideoClick = { viewModel.playVideo(it) },
                        onDownloadClick = openDownloadWithPermission,
                    )

                    SubRoute.Playlists -> PlaylistsScreen(
                        playlists = playlists,
                        selectedPlaylist = selectedPlaylist,
                        selectedPlaylistVideos = selectedPlaylistVideos,
                        onBack = {
                            viewModel.selectPlaylist(null)
                            subRoute = SubRoute.None
                        },
                        onSelectPlaylist = viewModel::selectPlaylist,
                        onCreatePlaylist = viewModel::createPlaylist,
                        onDeletePlaylist = viewModel::deletePlaylist,
                        onRemoveVideo = viewModel::removeFromPlaylist,
                        onVideoClick = { viewModel.playVideo(it) },
                        onDownloadClick = openDownloadWithPermission,
                    )

                    is SubRoute.Channel -> ChannelScreen(
                        channel = channelState.channel,
                        isSubscribed = channelState.isSubscribed,
                        isLoading = channelState.isLoading,
                        errorMessage = channelState.errorMessage,
                        onBack = { subRoute = SubRoute.None },
                        onRetry = { viewModel.loadChannel(route.url, tab = channelState.selectedTab) },
                        onToggleSubscribe = viewModel::toggleSubscribeChannel,
                        onVideoClick = { viewModel.playVideo(it) },
                        onWatchLaterClick = {
                            viewModel.toggleSaved(it, MediaRepository.BUCKET_WATCH_LATER, "Saved to Watch Later", "Removed from Watch Later")
                        },
                        onDownloadClick = openDownloadWithPermission,
                        selectedTab = channelState.selectedTab,
                        onTabSelected = viewModel::selectChannelTab,
                    )

                    SubRoute.TasteProfile -> TasteProfileScreen(
                        profile = localTasteProfile,
                        discoveryQueries = discoveryQueries,
                        onBack = { subRoute = SubRoute.None },
                        onTogglePaused = viewModel::toggleTasteLearningPaused,
                        onUpdateSources = viewModel::updateTasteSourceConfig,
                        onToggleMutedTopic = viewModel::toggleMutedTopic,
                        onToggleMutedChannel = viewModel::toggleMutedChannel,
                        onRunDiscoveryQuery = { q ->
                            subRoute = SubRoute.Search
                            viewModel.performSearch(q)
                        },
                        onClearDismissed = viewModel::clearDismissedVideos,
                        onRefreshForYou = {
                            subRoute = SubRoute.None
                            activeTab = BottomTab.HOME
                            viewModel.loadHomeFeed("For You")
                        },
                        onExportJson = { exportTasteProfileLauncher.launch("yt-floss-taste-profile.json") },
                        onImportJson = { importTasteProfileLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        onResetProfile = viewModel::resetTasteProfile,
                    )

                    SubRoute.None -> when (activeTab) {
                        BottomTab.HOME -> HomeScreen(
                            videos = filteredHomeVideos,
                            continueWatching = continueWatching,
                            deArrowOverrides = deArrowOverrides,
                            showContinueWatching = settings.showContinueWatching,
                            compactFeedCards = settings.compactFeedCards,
                            selectedCategory = homeState.selectedCategory,
                            isLoading = homeState.isLoading,
                            errorMessage = homeState.errorMessage,
                            onCategorySelected = viewModel::loadHomeFeed,
                            onRefresh = { viewModel.loadHomeFeed(homeState.selectedCategory) },
                            onVideoClick = { viewModel.playVideo(it) },
                            onChannelClick = openChannel,
                            onWatchLaterClick = {
                                viewModel.toggleSaved(it, MediaRepository.BUCKET_WATCH_LATER, "Saved to Watch Later", "Removed from Watch Later")
                            },
                            onDownloadClick = openDownloadWithPermission,
                            onWhyThisClick = { whyThisVideo = it },
                            onNotInterestedClick = viewModel::markNotInterested,
                            onOpenTasteProfile = { subRoute = SubRoute.TasteProfile },
                            onDismissContinueWatching = viewModel::removeFromContinueWatching,
                            onHistoryClick = { subRoute = SubRoute.History },
                            onSearchClick = { subRoute = SubRoute.Search },
                            onDownloadsClick = { subRoute = SubRoute.Downloads },
                            onSettingsClick = { subRoute = SubRoute.Settings },
                        )

                        BottomTab.SHORTS -> ShortsScreen(
                            shorts = shortsState.items,
                            isLoading = shortsState.isLoading,
                            errorMessage = shortsState.errorMessage,
                            resolveStreamUrl = viewModel::resolveDirectShortUrl,
                            onRefresh = viewModel::loadShortsFeed,
                            onWatchClick = { viewModel.playVideo(it) },
                            onLikeShort = { viewModel.toggleSaved(it, MediaRepository.BUCKET_LIKED_VIDEO, "Liked Short", "Removed like") },
                            onSaveShort = { viewModel.toggleSaved(it, MediaRepository.BUCKET_SAVED_SHORT, "Saved Short", "Removed Short") },
                            onDownloadClick = openDownloadWithPermission,
                        )

                        BottomTab.MUSIC -> MusicScreen(
                            tracks = musicState.items,
                            selectedMood = musicState.selectedCategory,
                            isLoading = musicState.isLoading,
                            errorMessage = musicState.errorMessage,
                            localTracks = localTracks,
                            isLoadingLocal = isLoadingLocalMusic,
                            onScanLocalMusic = viewModel::scanLocalMusic,
                            onMoodSelected = viewModel::loadMusicFeed,
                            onRefresh = { viewModel.loadMusicFeed(musicState.selectedCategory) },
                            onTrackClick = { track ->
                                val activeQueue = if (musicState.selectedCategory == "Local") localTracks else musicState.items
                                viewModel.playVideo(track, expand = true, audioOnly = true, queueTracks = activeQueue)
                            },
                            onLikeMusic = { viewModel.toggleSaved(it, MediaRepository.BUCKET_LIKED_MUSIC, "Added to Liked music", "Removed from Liked music") },
                            onDownloadClick = openDownloadWithPermission,
                            onSearchClick = { subRoute = SubRoute.Search },
                            onSettingsClick = { subRoute = SubRoute.Settings },
                        )

                        BottomTab.SUBS -> SubscriptionsScreen(
                            subscriptions = subscriptions,
                            feedVideos = filteredSubsVideos,
                            deArrowOverrides = deArrowOverrides,
                            selectedChannelFilter = subsFilter,
                            isLoading = subsLoading,
                            onFilterSelected = viewModel::setSubsFilter,
                            onRefresh = viewModel::refreshSubscriptionsFeed,
                            onChannelClick = openChannel,
                            onVideoClick = { viewModel.playVideo(it) },
                            onWatchLaterClick = {
                                viewModel.toggleSaved(it, MediaRepository.BUCKET_WATCH_LATER, "Saved to Watch Later", "Removed from Watch Later")
                            },
                            onDownloadClick = openDownloadWithPermission,
                            onSearchClick = { subRoute = SubRoute.Search },
                            onDownloadsClick = { subRoute = SubRoute.Downloads },
                            onSettingsClick = { subRoute = SubRoute.Settings },
                        )

                        BottomTab.LIBRARY -> LibraryScreen(
                            historyCount = historyCount,
                            playlistCount = playlistCount,
                            watchLaterCount = watchLaterCount,
                            likedVideosCount = likedVideosCount,
                            likedMusicCount = likedMusicCount,
                            downloadsCount = downloadsCount,
                            savedShortsCount = savedShortsCount,
                            activeEngine = settings.streamEngine,
                            ytDlpVersion = ytDlpVersion,
                            tasteProfile = tasteProfile,
                            crashReportsCount = crashReports.size,
                            accountState = accountState,
                            accountSyncState = accountSyncState,
                            onHistoryClick = { subRoute = SubRoute.History },
                            onPlaylistsClick = { subRoute = SubRoute.Playlists },
                            onWatchLaterClick = { subRoute = SubRoute.WatchLater },
                            onLikedVideosClick = { subRoute = SubRoute.LikedVideos },
                            onLikedMusicClick = { subRoute = SubRoute.LikedMusic },
                            onDownloadsClick = { subRoute = SubRoute.Downloads },
                            onSavedShortsClick = { subRoute = SubRoute.SavedShorts },
                            onSettingsClick = { subRoute = SubRoute.Settings },
                            onAccountClick = { subRoute = SubRoute.Account },
                            onSyncAccountClick = { viewModel.syncYouTubeAccountData(silent = false) },
                            onCrashReportsClick = {
                                viewModel.refreshCrashReports()
                                subRoute = SubRoute.CrashReports
                            },
                            onAboutClick = {
                                viewModel.refreshCrashReports()
                                subRoute = SubRoute.About
                            },
                            onTasteProfileClick = { subRoute = SubRoute.TasteProfile },
                        )
                    }
                }
            }
        }

        // Full-screen Video Player overlay (progress ticks isolated inside PlayerScreenOverlay)
        val activeVideo = playerState.video
        if (playerState.isExpanded && activeVideo != null) {
            PlayerScreenOverlay(
                video = activeVideo,
                playerState = playerState,
                viewModel = viewModel,
                settings = settings,
                loopVideo = loopVideo,
                sleepTimerLabel = sleepTimerLabel,
                onEnterPip = onEnterPip,
                onOpenSaveDialog = { showSaveDialog = true },
                onOpenDownload = openDownloadWithPermission,
                onChannelClick = openChannel,
            )
        }

        // Dedicated full-screen Music Player with Queue, Karaoke Lyrics & EQ
        if (playerState.isMusicExpanded && activeVideo != null) {
            MusicPlayerScreenOverlay(
                track = activeVideo,
                playerState = playerState,
                queueState = queueState,
                settings = settings,
                eqState = eqState,
                viewModel = viewModel,
                onDownload = { openDownloadWithPermission(activeVideo) },
            )
        }

        if (showSaveDialog && activeVideo != null) {
            SaveToPlaylistDialog(
                video = activeVideo,
                playlists = playlists,
                isWatchLater = playerState.isWatchLater,
                onToggleWatchLater = {
                    viewModel.toggleSaved(activeVideo, MediaRepository.BUCKET_WATCH_LATER, "Saved to Watch Later", "Removed from Watch Later")
                },
                onAddToPlaylist = { pl -> viewModel.addToPlaylist(pl, activeVideo) },
                onCreatePlaylist = viewModel::createPlaylist,
                onDismiss = { showSaveDialog = false },
            )
        }

        downloadSheetVideo?.let { vid ->
            DownloadBottomSheet(
                video = vid,
                defaultEngine = settings.downloadEngine,
                defaultQuality = settings.defaultDownloadQuality,
                defaultEmbedSubs = settings.embedSubtitles,
                onDismiss = viewModel::dismissDownloadSheet,
                onStartDownload = { mode, quality, engine, embedSubs ->
                    viewModel.startDownload(vid, mode, quality, engine, embedSubs)
                },
            )
        }

        val releaseForPopup = latestRelease
        if (showUpdatePopup && releaseForPopup != null && releaseForPopup.isUpdateAvailable) {
            UpdateAvailableDialog(
                release = releaseForPopup,
                downloadProgress = updateDownloadProgress,
                canInstallPackages = canInstallPackages,
                onGrantInstallPermission = requestInstallPermission,
                onDownloadAndInstall = {
                    if (!canInstallPackages) {
                        requestInstallPermission()
                    } else {
                        viewModel.downloadAndInstallUpdate(releaseForPopup)
                    }
                },
                onOpenGitHub = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releaseForPopup.releaseUrl)))
                    }
                },
                onSkipVersion = { viewModel.skipUpdateRelease(releaseForPopup.tagName) },
                onDismiss = viewModel::dismissUpdatePopup,
            )
        }

        if (showChangelogDialog) {
            ChangelogDialog(
                onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                onDismiss = { showChangelogDialog = false },
            )
        }

        whyThisVideo?.let { targetVideo ->
            WhyThisVideoSheet(
                video = targetVideo,
                reason = recommendationReasons[targetVideo.id],
                onNotInterested = { viewModel.markNotInterested(targetVideo) },
                onOpenProfile = { subRoute = SubRoute.TasteProfile },
                onDismiss = { whyThisVideo = null },
            )
        }

        val crashEntryForDialog = pendingCrashDialog
        if (crashEntryForDialog != null) {
            CrashRecoveryDialog(
                entry = crashEntryForDialog,
                autoUploadAttempted = settings.autoSendCrashReports &&
                    io.github.ytfloss.security.CrashReporter.validateWebhookUrl(settings.crashReportWebhookUrl) != null,
                onSendToGitHub = {
                    viewModel.dismissPendingCrashDialog()
                    val url = io.github.ytfloss.security.CrashReporter.buildGitHubIssueUrl(crashEntryForDialog)
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        .onFailure {
                            Toast.makeText(context, "Could not open browser", Toast.LENGTH_SHORT).show()
                        }
                },
                onCopy = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                    val sanitized = io.github.ytfloss.security.CrashReporter.sanitizeForUpload(crashEntryForDialog.content)
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("YT Floss Crash Report", sanitized))
                    Toast.makeText(context, "Sanitized crash report copied", Toast.LENGTH_SHORT).show()
                },
                onViewAll = {
                    viewModel.dismissPendingCrashDialog()
                    viewModel.refreshCrashReports()
                    subRoute = SubRoute.CrashReports
                },
                onDismiss = viewModel::dismissPendingCrashDialog,
            )
        }
    }
}

@Composable
private fun MiniPlayerOverlay(
    video: io.github.ytfloss.data.model.VideoItem,
    viewModel: MainViewModel,
    isAudioMode: Boolean,
    isPlaying: Boolean,
    isLoading: Boolean,
    isBuffering: Boolean,
    seekStepSeconds: Int,
) {
    val progress by viewModel.playbackProgress.collectAsState()
    MiniPlayerBar(
        video = video,
        exoPlayer = viewModel.exoPlayer,
        isAudioMode = isAudioMode,
        isPlaying = isPlaying,
        isLoading = isLoading,
        isBuffering = isBuffering,
        progress = progress.progress,
        bufferedProgress = progress.bufferedProgress,
        positionMs = progress.positionMs,
        durationMs = progress.durationMs,
        seekStepSeconds = seekStepSeconds,
        onExpand = { viewModel.expandPlayer() },
        onTogglePlay = { viewModel.togglePlayPause() },
        onSeekForward = { viewModel.seekBy(seekStepSeconds * 1000L) },
        onNext = { viewModel.playNextInQueue() },
        onClose = { viewModel.closePlayer() },
    )
}

@Composable
private fun PlayerScreenOverlay(
    video: io.github.ytfloss.data.model.VideoItem,
    playerState: io.github.ytfloss.ui.viewmodel.PlayerState,
    viewModel: MainViewModel,
    settings: io.github.ytfloss.data.preferences.UserSettings,
    loopVideo: Boolean,
    sleepTimerLabel: String,
    onEnterPip: () -> Unit,
    onOpenSaveDialog: () -> Unit,
    onOpenDownload: (io.github.ytfloss.data.model.VideoItem) -> Unit,
    onChannelClick: (String) -> Unit,
) {
    val progress by viewModel.playbackProgress.collectAsState()
    PlayerScreen(
        video = video,
        details = playerState.details,
        exoPlayer = viewModel.exoPlayer,
        activeStreamUrl = playerState.activeStreamUrl,
        activeSubtitle = playerState.activeSubtitle,
        positionMs = progress.positionMs,
        durationMs = progress.durationMs,
        isLoading = playerState.isLoading,
        errorMessage = playerState.errorMessage,
        isLiked = playerState.isLiked,
        isWatchLater = playerState.isWatchLater,
        isSubscribed = playerState.isSubscribed,
        isPlaying = playerState.isPlaying,
        isBuffering = playerState.isBuffering,
        bufferedProgress = progress.bufferedProgress,
        bufferedAheadMs = progress.bufferedAheadMs,
        showBufferIndicator = settings.showBufferIndicator,
        isAtLiveEdge = progress.isAtLiveEdge,
        isLiveSeekable = progress.isLiveSeekable,
        liveOffsetMs = progress.liveOffsetMs,
        defaultPlaybackSpeed = settings.defaultPlaybackSpeed,
        sponsorSegments = playerState.sponsorSegments,
        pendingManualSkip = progress.pendingManualSkip,
        rydDislikeCount = playerState.rydDislikeCount,
        seekStepSeconds = settings.seekStepSeconds,
        enableDoubleTapSeek = settings.enableDoubleTapSeek,
        enableSwipeGestures = settings.enableSwipeGestures,
        hideComments = settings.hideComments,
        hideRelatedVideos = settings.hideRelatedVideos,
        loopVideo = loopVideo,
        sleepTimerLabel = sleepTimerLabel,
        comments = playerState.comments,
        isLoadingComments = playerState.isLoadingComments,
        onBack = viewModel::collapsePlayer,
        onEnterPip = onEnterPip,
        onSelectQuality = viewModel::selectStreamQuality,
        onSelectSubtitle = viewModel::selectSubtitle,
        onSkipPendingSponsor = viewModel::skipPendingSponsor,
        onSeekToLive = viewModel::seekToLiveEdge,
        onSeekBy = viewModel::seekBy,
        onSeekTo = viewModel::seekTo,
        onSwitchToAudio = viewModel::switchCurrentVideoToAudio,
        onSwitchEngine = { eng -> viewModel.playVideo(video, expand = true, overrideEngine = eng, bypassCache = true) },
        onPlayNext = viewModel::playNextRelated,
        onToggleLoop = viewModel::toggleLoopVideo,
        onSetSleepTimer = viewModel::setSleepTimerMinutes,
        onSetSleepEndOfMedia = viewModel::setSleepTimerEndOfMedia,
        onToggleLike = {
            val bucket = if (video.isMusic) MediaRepository.BUCKET_LIKED_MUSIC else MediaRepository.BUCKET_LIKED_VIDEO
            viewModel.toggleSaved(video, bucket, "Added to liked", "Removed like")
        },
        onToggleWatchLater = {
            viewModel.toggleSaved(video, MediaRepository.BUCKET_WATCH_LATER, "Saved to Watch Later", "Removed from Watch Later")
        },
        onOpenSaveDialog = onOpenSaveDialog,
        onToggleSubscribe = viewModel::toggleSubscribeCurrentVideo,
        onOpenDownload = onOpenDownload,
        onLoadComments = viewModel::loadCommentsForCurrentVideo,
        onChannelClick = onChannelClick,
        onRelatedClick = { viewModel.playVideo(it) },
        onRetry = { viewModel.playVideo(video, bypassCache = true) },
    )
}

@Composable
private fun MusicPlayerScreenOverlay(
    track: io.github.ytfloss.data.model.VideoItem,
    playerState: io.github.ytfloss.ui.viewmodel.PlayerState,
    queueState: io.github.ytfloss.ui.viewmodel.MusicQueueState,
    settings: io.github.ytfloss.data.preferences.UserSettings,
    eqState: io.github.ytfloss.data.playback.AudioEqState,
    viewModel: MainViewModel,
    onDownload: () -> Unit,
) {
    val progress by viewModel.playbackProgress.collectAsState()
    MusicPlayerScreen(
        track = track,
        isPlaying = playerState.isPlaying,
        isLoading = playerState.isLoading,
        positionMs = progress.positionMs,
        durationMs = progress.durationMs,
        isLiked = playerState.isLiked,
        queueState = queueState,
        lyrics = playerState.lyrics,
        isLoadingLyrics = playerState.isLoadingLyrics,
        lyricsOffsetMs = settings.lyricsOffsetMs,
        eqState = eqState,
        crossfadeSeconds = settings.crossfadeSeconds,
        onAdjustLyricsOffset = viewModel::adjustLyricsOffset,
        onResetLyricsOffset = viewModel::resetLyricsOffset,
        onEqEnabledChanged = viewModel::setEqEnabled,
        onEqPresetSelected = viewModel::setEqPreset,
        onEqBandChanged = viewModel::setEqBandLevel,
        onBassBoostChanged = viewModel::setBassBoostStrength,
        onCrossfadeChanged = viewModel::setCrossfadeSeconds,
        onCollapse = viewModel::collapsePlayer,
        onTogglePlay = viewModel::togglePlayPause,
        onSeek = viewModel::seekTo,
        onNext = viewModel::playNextInQueue,
        onPrevious = viewModel::playPreviousInQueue,
        onToggleShuffle = viewModel::toggleShuffle,
        onCycleRepeat = viewModel::cycleRepeatMode,
        onToggleLike = {
            viewModel.toggleSaved(track, MediaRepository.BUCKET_LIKED_MUSIC, "Added to Liked music", "Removed from Liked music")
        },
        onDownload = onDownload,
        onSelectQueueTrack = { viewModel.playVideo(it, expand = true, audioOnly = true) },
        onMoveQueueItem = viewModel::moveQueueItem,
        onRemoveQueueItem = viewModel::removeFromQueue,
    )
}
