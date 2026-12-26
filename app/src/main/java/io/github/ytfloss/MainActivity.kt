package io.github.ytfloss

import android.app.PictureInPictureParams
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.ytfloss.data.extractor.MediaRepository
import io.github.ytfloss.ui.components.BottomTab
import io.github.ytfloss.ui.components.DownloadBottomSheet
import io.github.ytfloss.ui.components.FlowBottomNavigationBar
import io.github.ytfloss.ui.components.MiniPlayerBar
import io.github.ytfloss.ui.screens.BucketListScreen
import io.github.ytfloss.ui.screens.ChannelScreen
import io.github.ytfloss.ui.screens.DownloadsScreen
import io.github.ytfloss.ui.screens.HomeScreen
import io.github.ytfloss.ui.screens.LibraryScreen
import io.github.ytfloss.ui.screens.MusicScreen
import io.github.ytfloss.ui.screens.PlayerScreen
import io.github.ytfloss.ui.screens.PlaylistsScreen
import io.github.ytfloss.ui.screens.SaveToPlaylistDialog
import io.github.ytfloss.ui.screens.SearchScreen
import io.github.ytfloss.ui.screens.SettingsScreen
import io.github.ytfloss.ui.screens.ShortsScreen
import io.github.ytfloss.ui.screens.SubscriptionsScreen
import io.github.ytfloss.ui.theme.YtFlossTheme
import io.github.ytfloss.ui.viewmodel.MainViewModel

private sealed interface SubRoute {
    data object None : SubRoute
    data object Search : SubRoute
    data object Downloads : SubRoute
    data object Settings : SubRoute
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

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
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

    private fun enterPipMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { enterPictureInPictureMode(params) }
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isInPictureInPictureMode && !viewModel.settings.value.backgroundPlayback) {
            viewModel.exoPlayer.pause()
        }
    }
}

@Composable
private fun YtFlossAppRoot(
    viewModel: MainViewModel,
    onEnterPip: () -> Unit,
) {
    var activeTab by remember { mutableStateOf(BottomTab.HOME) }
    var subRoute by remember { mutableStateOf<SubRoute>(SubRoute.None) }

    val settings by viewModel.settings.collectAsState()
    val homeState by viewModel.homeState.collectAsState()
    val shortsState by viewModel.shortsState.collectAsState()
    val musicState by viewModel.musicState.collectAsState()
    val continueWatching by viewModel.continueWatching.collectAsState()
    val subscriptions by viewModel.subscriptions.collectAsState()
    val subsFeed by viewModel.subsFeed.collectAsState()
    val subsLoading by viewModel.subsLoading.collectAsState()
    val subsFilter by viewModel.subsFilter.collectAsState()
    val searchState by viewModel.searchState.collectAsState()
    val playerState by viewModel.playerState.collectAsState()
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
    val ytDlpVersion by viewModel.ytDlpVersion.collectAsState()
    val ytDlpUpdateStatus by viewModel.ytDlpUpdateStatus.collectAsState()
    val isUpdatingYtDlp by viewModel.isUpdatingYtDlp.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    var showSaveDialog by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current

    val importSubsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { jsonText ->
                viewModel.importNewPipeSubscriptionsJson(jsonText)
            }
        }
    }

    val exportSubsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            val payload = viewModel.exportNewPipeSubscriptionsJson()
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
                Toast.makeText(context, "Exported NewPipe subscriptions", Toast.LENGTH_SHORT).show()
            }
        }
    }
    LaunchedEffect(toastMessage) {
        if (!toastMessage.isNullOrBlank()) {
            Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
            viewModel.clearToast()
        }
    }

    // Back gesture handling: Player -> SubRoute -> Home tab
    BackHandler(enabled = playerState.isExpanded || subRoute != SubRoute.None || activeTab != BottomTab.HOME) {
        when {
            playerState.isExpanded -> viewModel.collapsePlayer()
            subRoute != SubRoute.None -> subRoute = SubRoute.None
            else -> activeTab = BottomTab.HOME
        }
    }

    val openChannel: (String) -> Unit = { url ->
        viewModel.collapsePlayer()
        viewModel.loadChannel(url)
        subRoute = SubRoute.Channel(url)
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
                if (!playerState.isExpanded) {
                    Column {
                        val activeVideo = playerState.video
                        if (activeVideo != null) {
                            MiniPlayerBar(
                                video = activeVideo,
                                isPlaying = playerState.isPlaying,
                                progress = playerState.progress,
                                onExpand = { viewModel.expandPlayer() },
                                onTogglePlay = { viewModel.togglePlayPause() },
                                onClose = { viewModel.closePlayer() },
                            )
                        }
                        if (subRoute == SubRoute.None) {
                            FlowBottomNavigationBar(
                                currentRoute = activeTab.route,
                                onSelect = { tab ->
                                    activeTab = tab
                                    if (tab == BottomTab.SUBS && subsFeed.isEmpty() && subscriptions.isNotEmpty()) {
                                        viewModel.refreshSubscriptionsFeed()
                                    }
                                },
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
                                selectedFilter = searchState.filter,
                                isLoading = searchState.isLoading,
                                errorMessage = searchState.errorMessage,
                                onQueryChange = viewModel::updateSearchQuery,
                                onSearch = viewModel::performSearch,
                                onFilterChange = viewModel::updateSearchFilter,
                                onBack = { subRoute = SubRoute.None },
                                onVideoClick = { viewModel.playVideo(it) },
                                onDownloadClick = viewModel::openDownloadSheet,
                            )

                            SubRoute.Downloads -> DownloadsScreen(
                                downloads = downloads,
                                onBack = { subRoute = SubRoute.None },
                                onCancel = viewModel::cancelDownload,
                                onDelete = viewModel::deleteDownload,
                            )

                            SubRoute.Settings -> SettingsScreen(
                                settings = settings,
                                ytDlpVersion = ytDlpVersion,
                                ytDlpUpdateStatus = ytDlpUpdateStatus,
                                isUpdatingYtDlp = isUpdatingYtDlp,
                                onBack = { subRoute = SubRoute.None },
                                onThemeSelected = viewModel::setTheme,
                                onStreamEngineSelected = viewModel::setStreamEngine,
                                onDownloadEngineSelected = viewModel::setDownloadEngine,
                                onPreferredQualitySelected = viewModel::setPreferredQuality,
                                onEmbedSubsChanged = viewModel::setEmbedSubtitles,
                                onBackgroundPlaybackChanged = viewModel::setBackgroundPlayback,
                                onAutoPlayNextChanged = viewModel::setAutoPlayNext,
                                onSponsorBlockChanged = viewModel::setSponsorBlockEnabled,
                                onRydChanged = viewModel::setRydEnabled,
                                onDeArrowChanged = viewModel::setDeArrowEnabled,
                                onImportNewPipeSubs = {
                                    importSubsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                onExportNewPipeSubs = {
                                    exportSubsLauncher.launch("yt-floss-newpipe-subscriptions.json")
                                },
                                onUpdateYtDlp = viewModel::updateYtDlp,
                                onClearHistory = viewModel::clearHistory,
                            )

                            SubRoute.History -> BucketListScreen(
                                title = "History",
                                videos = history,
                                emptySubtitle = "Videos you stream will appear here locally.",
                                onBack = { subRoute = SubRoute.None },
                                onVideoClick = { viewModel.playVideo(it) },
                                onDownloadClick = viewModel::openDownloadSheet,
                                onClearAll = viewModel::clearHistory,
                            )

                            SubRoute.WatchLater -> BucketListScreen(
                                title = "Watch Later",
                                videos = watchLater,
                                emptySubtitle = "Save videos from any menu or player to watch later.",
                                onBack = { subRoute = SubRoute.None },
                                onVideoClick = { viewModel.playVideo(it) },
                                onDownloadClick = viewModel::openDownloadSheet,
                            )

                            SubRoute.LikedVideos -> BucketListScreen(
                                title = "Liked videos",
                                videos = likedVideos,
                                emptySubtitle = "Videos you like are stored privately on your device.",
                                onBack = { subRoute = SubRoute.None },
                                onVideoClick = { viewModel.playVideo(it) },
                                onDownloadClick = viewModel::openDownloadSheet,
                            )

                            SubRoute.LikedMusic -> BucketListScreen(
                                title = "Liked music",
                                videos = likedMusic,
                                emptySubtitle = "Heart songs in the Music tab to save them here.",
                                onBack = { subRoute = SubRoute.None },
                                onVideoClick = { viewModel.playVideo(it, audioOnly = true) },
                                onDownloadClick = viewModel::openDownloadSheet,
                            )

                            SubRoute.SavedShorts -> BucketListScreen(
                                title = "Saved Shorts",
                                videos = savedShorts,
                                emptySubtitle = "Bookmark Shorts to watch them anytime.",
                                onBack = { subRoute = SubRoute.None },
                                onVideoClick = { viewModel.playVideo(it) },
                                onDownloadClick = viewModel::openDownloadSheet,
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
                                onDownloadClick = viewModel::openDownloadSheet,
                            )

                            is SubRoute.Channel -> ChannelScreen(
                                channel = channelState.channel,
                                isSubscribed = channelState.isSubscribed,
                                isLoading = channelState.isLoading,
                                errorMessage = channelState.errorMessage,
                                onBack = { subRoute = SubRoute.None },
                                onRetry = { viewModel.loadChannel(route.url) },
                                onToggleSubscribe = viewModel::toggleSubscribeChannel,
                                onVideoClick = { viewModel.playVideo(it) },
                                onWatchLaterClick = {
                                    viewModel.toggleSaved(
                                        it,
                                        MediaRepository.BUCKET_WATCH_LATER,
                                        "Saved to Watch Later",
                                        "Removed from Watch Later",
                                    )
                                },
                                onDownloadClick = viewModel::openDownloadSheet,
                            )

                            SubRoute.None -> when (activeTab) {
                                BottomTab.HOME -> HomeScreen(
                                    videos = homeState.items,
                                    continueWatching = continueWatching,
                                    selectedCategory = homeState.selectedCategory,
                                    isLoading = homeState.isLoading,
                                    errorMessage = homeState.errorMessage,
                                    onCategorySelected = viewModel::loadHomeFeed,
                                    onRefresh = { viewModel.loadHomeFeed(homeState.selectedCategory) },
                                    onVideoClick = { viewModel.playVideo(it) },
                                    onChannelClick = openChannel,
                                    onWatchLaterClick = {
                                        viewModel.toggleSaved(
                                            it,
                                            MediaRepository.BUCKET_WATCH_LATER,
                                            "Saved to Watch Later",
                                            "Removed from Watch Later",
                                        )
                                    },
                                    onDownloadClick = viewModel::openDownloadSheet,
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
                                    onRefresh = viewModel::loadShortsFeed,
                                    onWatchClick = { viewModel.playVideo(it) },
                                    onLikeShort = {
                                        viewModel.toggleSaved(
                                            it,
                                            MediaRepository.BUCKET_LIKED_VIDEO,
                                            "Liked Short",
                                            "Removed like",
                                        )
                                    },
                                    onSaveShort = {
                                        viewModel.toggleSaved(
                                            it,
                                            MediaRepository.BUCKET_SAVED_SHORT,
                                            "Saved Short",
                                            "Removed Short",
                                        )
                                    },
                                    onDownloadClick = viewModel::openDownloadSheet,
                                )

                                BottomTab.MUSIC -> MusicScreen(
                                    tracks = musicState.items,
                                    selectedMood = musicState.selectedCategory,
                                    isLoading = musicState.isLoading,
                                    errorMessage = musicState.errorMessage,
                                    onMoodSelected = viewModel::loadMusicFeed,
                                    onRefresh = { viewModel.loadMusicFeed(musicState.selectedCategory) },
                                    onTrackClick = { viewModel.playVideo(it, audioOnly = true) },
                                    onLikeMusic = {
                                        viewModel.toggleSaved(
                                            it,
                                            MediaRepository.BUCKET_LIKED_MUSIC,
                                            "Added to Liked music",
                                            "Removed from Liked music",
                                        )
                                    },
                                    onDownloadClick = viewModel::openDownloadSheet,
                                    onSearchClick = { subRoute = SubRoute.Search },
                                    onSettingsClick = { subRoute = SubRoute.Settings },
                                )

                                BottomTab.SUBS -> SubscriptionsScreen(
                                    subscriptions = subscriptions,
                                    feedVideos = subsFeed,
                                    selectedChannelFilter = subsFilter,
                                    isLoading = subsLoading,
                                    onFilterSelected = viewModel::setSubsFilter,
                                    onRefresh = viewModel::refreshSubscriptionsFeed,
                                    onChannelClick = openChannel,
                                    onVideoClick = { viewModel.playVideo(it) },
                                    onWatchLaterClick = {
                                        viewModel.toggleSaved(
                                            it,
                                            MediaRepository.BUCKET_WATCH_LATER,
                                            "Saved to Watch Later",
                                            "Removed from Watch Later",
                                        )
                                    },
                                    onDownloadClick = viewModel::openDownloadSheet,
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
                                    onHistoryClick = { subRoute = SubRoute.History },
                                    onPlaylistsClick = { subRoute = SubRoute.Playlists },
                                    onWatchLaterClick = { subRoute = SubRoute.WatchLater },
                                    onLikedVideosClick = { subRoute = SubRoute.LikedVideos },
                                    onLikedMusicClick = { subRoute = SubRoute.LikedMusic },
                                    onDownloadsClick = { subRoute = SubRoute.Downloads },
                                    onSavedShortsClick = { subRoute = SubRoute.SavedShorts },
                                    onSettingsClick = { subRoute = SubRoute.Settings },
                                )
                            }
                        }
            }
        }

        // Full-screen expandable Video Player overlay
        val activeVideo = playerState.video
        if (playerState.isExpanded && activeVideo != null) {
            PlayerScreen(
                video = activeVideo,
                details = playerState.details,
                exoPlayer = viewModel.exoPlayer,
                activeStreamUrl = playerState.activeStreamUrl,
                isLoading = playerState.isLoading,
                errorMessage = playerState.errorMessage,
                isLiked = playerState.isLiked,
                isWatchLater = playerState.isWatchLater,
                isSubscribed = playerState.isSubscribed,
                comments = playerState.comments,
                isLoadingComments = playerState.isLoadingComments,
                onBack = viewModel::collapsePlayer,
                onEnterPip = onEnterPip,
                onSelectStreamUrl = viewModel::selectStreamUrl,
                onSwitchEngine = { eng -> viewModel.playVideo(activeVideo, expand = true, overrideEngine = eng) },
                onToggleLike = {
                    val bucket = if (activeVideo.isMusic) MediaRepository.BUCKET_LIKED_MUSIC else MediaRepository.BUCKET_LIKED_VIDEO
                    viewModel.toggleSaved(activeVideo, bucket, "Added to liked", "Removed like")
                },
                onToggleWatchLater = {
                    viewModel.toggleSaved(activeVideo, MediaRepository.BUCKET_WATCH_LATER, "Saved to Watch Later", "Removed from Watch Later")
                },
                onToggleSubscribe = viewModel::toggleSubscribeCurrentVideo,
                onOpenDownload = viewModel::openDownloadSheet,
                onLoadComments = viewModel::loadCommentsForCurrentVideo,
                onChannelClick = openChannel,
                onRelatedClick = { viewModel.playVideo(it) },
                onRetry = { viewModel.playVideo(activeVideo) },
            )
        }

        // Dual-engine Download Modal Sheet (yt-dlp + FFmpeg / NewPipe Direct)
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
    }
}
