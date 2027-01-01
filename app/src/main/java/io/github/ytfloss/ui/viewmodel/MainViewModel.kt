package io.github.ytfloss.ui.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebStorage
import coil.imageLoader
import io.github.ytfloss.data.model.UserControlHelpers
import io.github.ytfloss.security.YouTubeAccountState
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import io.github.ytfloss.BuildConfig
import io.github.ytfloss.YtFlossApplication
import io.github.ytfloss.data.community.DeArrowOverride
import io.github.ytfloss.data.community.HomeFeedCache
import io.github.ytfloss.data.community.LocalMusicScanner
import io.github.ytfloss.data.community.LocalRecommendationEngine
import io.github.ytfloss.data.community.LocalTasteProfile
import io.github.ytfloss.data.community.LyricsResult
import io.github.ytfloss.data.community.NewPipeSubscriptionCodec
import io.github.ytfloss.data.community.RecommendationReason
import io.github.ytfloss.data.community.RecommendationSource
import io.github.ytfloss.data.community.ReleaseInfo
import io.github.ytfloss.data.community.SourcedCandidate
import io.github.ytfloss.data.community.SponsorSegment
import io.github.ytfloss.data.community.TasteProfileStore
import io.github.ytfloss.data.community.TasteProfileSummary
import io.github.ytfloss.data.community.TasteSourceConfig
import io.github.ytfloss.data.db.PlaylistEntity
import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.extractor.MediaRepository
import io.github.ytfloss.data.model.ChannelItem
import io.github.ytfloss.data.model.CommentItem
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.DownloadMode
import io.github.ytfloss.data.model.DownloadTask
import io.github.ytfloss.data.model.RepeatMode
import io.github.ytfloss.data.model.SponsorAction
import io.github.ytfloss.data.model.StreamBufferPreset
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.SubtitleOption
import io.github.ytfloss.data.model.ThemeOption
import io.github.ytfloss.data.model.VideoCodecPreference
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.data.playback.AudioEqState
import io.github.ytfloss.data.playback.PlaybackService
import io.github.ytfloss.data.playback.SharedPlayerHolder
import io.github.ytfloss.data.playback.StreamCacheHolder
import io.github.ytfloss.data.preferences.UserSettings
import io.github.ytfloss.security.CrashReportEntry
import io.github.ytfloss.security.CrashReporter
import io.github.ytfloss.util.Formatters
import java.io.File
import org.schabi.newpipe.extractor.Page
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FeedState(
    val items: List<VideoItem> = emptyList(),
    val selectedCategory: String = "All",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

data class SearchState(
    val query: String = "",
    val filter: String = "Videos",
    val results: List<VideoItem> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val nextPage: Page? = null,
    val errorMessage: String? = null,
) {
    val canLoadMore: Boolean get() = nextPage != null
}

/**
 * Isolated high-frequency playback progress state so ticking positionMs
 * never recomposes the entire Compose root tree.
 */
data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progress: Float = 0f,
    val bufferedProgress: Float = 0f,
    val bufferedAheadMs: Long = 0L,
    val pendingManualSkip: SponsorSegment? = null,
    val isAtLiveEdge: Boolean = true,
    val isLiveSeekable: Boolean = false,
    val liveOffsetMs: Long = 0L,
)

data class PlayerState(
    val video: VideoItem? = null,
    val details: StreamDetails? = null,
    val activeStreamUrl: String? = null,
    val activeAudioUrl: String? = null,
    val activeSubtitle: SubtitleOption? = null,
    val isExpanded: Boolean = false,
    val isMusicExpanded: Boolean = false,
    val isAudioMode: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val comments: List<CommentItem> = emptyList(),
    val isLoadingComments: Boolean = false,
    val isLiked: Boolean = false,
    val isWatchLater: Boolean = false,
    val isSubscribed: Boolean = false,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val rydDislikeCount: Long = -1L,
    val lyrics: LyricsResult? = null,
    val isLoadingLyrics: Boolean = false,
)

data class MusicQueueState(
    val items: List<VideoItem> = emptyList(),
    val currentIndex: Int = -1,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
)

data class ChannelState(
    val channel: ChannelItem? = null,
    val selectedTab: String = "Videos",
    val isSubscribed: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

data class AccountSyncState(
    val isSyncing: Boolean = false,
    val lastSyncedAtMs: Long = 0L,
    val lastSummary: String = "",
    val accountName: String = "",
    val accountHandle: String = "",
    val accountAvatarUrl: String? = null,
    val errorMessage: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as YtFlossApplication
    private val repo = app.mediaRepository
    private val settingsRepo = app.settingsRepository
    private val communityApis = app.communityApis
    private val lrclibClient = app.lrclibClient
    private val lastFmClient = app.lastFmClient
    private val audioEffectsManager = app.audioEffectsManager
    private val innerTubeClient = app.innerTubeClient
    private val updateChecker = app.updateChecker

    private var lastSkippedSegmentUuid: String? = null
    private var suggestionJob: Job? = null
    private var playVideoJob: Job? = null
    private var channelLoadJob: Job? = null
    private var channelSubJob: Job? = null
    private var fadeInJob: Job? = null
    private var currentChannelUrl: String = ""
    private var lastWatchPositionSavedMs: Long = 0L
    private var tasteRecordedForVideoId: String? = null
    private var watchSessionStartedAtMs: Long = 0L
    private var lastAutoFallbackVideoId: String? = null
    private var triedAltManifestForVideoId: String? = null
    private var lastHttpRefreshVideoId: String? = null
    private var lastCacheBypassVideoId: String? = null
    private var lastTransientRetryVideoId: String? = null
    private var lastMuxedFallbackVideoId: String? = null
    private var scrobbledVideoId: String? = null
    private var nowPlayingSentVideoId: String? = null
    private var currentTrackStartedSec: Long = 0L
    private var pendingFadeInOnNext: Boolean = false
    private val smartReplacedVideoIds = mutableSetOf<String>()

    val exoPlayer: ExoPlayer = SharedPlayerHolder.getOrCreate(application)

    val settings: StateFlow<UserSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val continueWatching: StateFlow<List<Pair<VideoItem, Long>>> = repo.observeContinueWatching()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<VideoItem>> = repo.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val historyCount: StateFlow<Int> = repo.observeHistoryCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val subscriptions: StateFlow<List<SubscriptionEntity>> = repo.observeSubscriptions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistEntity>> = repo.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val playlistCount: StateFlow<Int> = repo.observePlaylistCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val watchLater: StateFlow<List<VideoItem>> = repo.observeBucket(MediaRepository.BUCKET_WATCH_LATER)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val watchLaterCount: StateFlow<Int> = repo.observeBucketCount(MediaRepository.BUCKET_WATCH_LATER)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val likedVideos: StateFlow<List<VideoItem>> = repo.observeBucket(MediaRepository.BUCKET_LIKED_VIDEO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val likedVideosCount: StateFlow<Int> = repo.observeBucketCount(MediaRepository.BUCKET_LIKED_VIDEO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val likedMusic: StateFlow<List<VideoItem>> = repo.observeBucket(MediaRepository.BUCKET_LIKED_MUSIC)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val likedMusicCount: StateFlow<Int> = repo.observeBucketCount(MediaRepository.BUCKET_LIKED_MUSIC)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val savedShorts: StateFlow<List<VideoItem>> = repo.observeBucket(MediaRepository.BUCKET_SAVED_SHORT)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val savedShortsCount: StateFlow<Int> = repo.observeBucketCount(MediaRepository.BUCKET_SAVED_SHORT)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val downloads: StateFlow<List<DownloadTask>> = repo.observeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val downloadsCount: StateFlow<Int> = repo.observeDownloadsCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val searchHistory: StateFlow<List<String>> = repo.observeSearchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tasteProfile: StateFlow<TasteProfileSummary> = combine(
        history,
        likedVideos,
        subscriptions,
    ) { hist, liked, subs ->
        LocalRecommendationEngine.buildTasteProfile(hist, liked, subs)
    }.flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            TasteProfileSummary(emptyList(), emptyList(), 0),
        )

    private val _localTasteProfile = MutableStateFlow(LocalTasteProfile())
    val localTasteProfile: StateFlow<LocalTasteProfile> = _localTasteProfile.asStateFlow()

    private val _recommendationReasons = MutableStateFlow<Map<String, RecommendationReason>>(emptyMap())
    val recommendationReasons: StateFlow<Map<String, RecommendationReason>> = _recommendationReasons.asStateFlow()

    private val _discoveryQueries = MutableStateFlow<List<String>>(emptyList())
    val discoveryQueries: StateFlow<List<String>> = _discoveryQueries.asStateFlow()

    private var discoveryRotationSeed = 0

    private val _homeState = MutableStateFlow(FeedState())
    val homeState: StateFlow<FeedState> = _homeState.asStateFlow()

    private val _shortsState = MutableStateFlow(FeedState())
    val shortsState: StateFlow<FeedState> = _shortsState.asStateFlow()

    private val _musicState = MutableStateFlow(FeedState(selectedCategory = "Trending"))
    val musicState: StateFlow<FeedState> = _musicState.asStateFlow()

    private val _subsFeed = MutableStateFlow<List<VideoItem>>(emptyList())
    val subsFeed: StateFlow<List<VideoItem>> = _subsFeed.asStateFlow()
    private val _subsLoading = MutableStateFlow(false)
    val subsLoading: StateFlow<Boolean> = _subsLoading.asStateFlow()
    private val _subsFilter = MutableStateFlow("All")
    val subsFilter: StateFlow<String> = _subsFilter.asStateFlow()

    private val _searchState = MutableStateFlow(SearchState())
    val searchState: StateFlow<SearchState> = _searchState.asStateFlow()

    private val _playerState = MutableStateFlow(PlayerState())
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private val _playbackProgress = MutableStateFlow(PlaybackProgress())
    val playbackProgress: StateFlow<PlaybackProgress> = _playbackProgress.asStateFlow()

    private val _queueState = MutableStateFlow(MusicQueueState())
    val queueState: StateFlow<MusicQueueState> = _queueState.asStateFlow()

    private val _channelState = MutableStateFlow(ChannelState())
    val channelState: StateFlow<ChannelState> = _channelState.asStateFlow()

    private val _downloadSheetVideo = MutableStateFlow<VideoItem?>(null)
    val downloadSheetVideo: StateFlow<VideoItem?> = _downloadSheetVideo.asStateFlow()

    private val _deArrowOverrides = MutableStateFlow<Map<String, DeArrowOverride>>(emptyMap())
    val deArrowOverrides: StateFlow<Map<String, DeArrowOverride>> = _deArrowOverrides.asStateFlow()

    private val _ytDlpVersion = MutableStateFlow<String?>(null)
    val ytDlpVersion: StateFlow<String?> = _ytDlpVersion.asStateFlow()

    private val _ytDlpUpdateStatus = MutableStateFlow<String?>(null)
    val ytDlpUpdateStatus: StateFlow<String?> = _ytDlpUpdateStatus.asStateFlow()

    private val _isUpdatingYtDlp = MutableStateFlow(false)
    val isUpdatingYtDlp: StateFlow<Boolean> = _isUpdatingYtDlp.asStateFlow()

    private val _latestRelease = MutableStateFlow<ReleaseInfo?>(null)
    val latestRelease: StateFlow<ReleaseInfo?> = _latestRelease.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _showUpdatePopup = MutableStateFlow(false)
    val showUpdatePopup: StateFlow<Boolean> = _showUpdatePopup.asStateFlow()

    private val _updateDownloadProgress = MutableStateFlow<Float?>(null)
    val updateDownloadProgress: StateFlow<Float?> = _updateDownloadProgress.asStateFlow()

    private val _pendingInstallApk = MutableStateFlow<File?>(null)
    val pendingInstallApk: StateFlow<File?> = _pendingInstallApk.asStateFlow()

    private val _pendingChannelUrl = MutableStateFlow<String?>(null)
    val pendingChannelUrl: StateFlow<String?> = _pendingChannelUrl.asStateFlow()

    private val _crashReports = MutableStateFlow<List<CrashReportEntry>>(emptyList())
    val crashReports: StateFlow<List<CrashReportEntry>> = _crashReports.asStateFlow()

    private val _pendingCrashDialog = MutableStateFlow<CrashReportEntry?>(null)
    val pendingCrashDialog: StateFlow<CrashReportEntry?> = _pendingCrashDialog.asStateFlow()

    private val _isUploadingCrashes = MutableStateFlow(false)
    val isUploadingCrashes: StateFlow<Boolean> = _isUploadingCrashes.asStateFlow()

    private val _crashUploadStatus = MutableStateFlow<String?>(null)
    val crashUploadStatus: StateFlow<String?> = _crashUploadStatus.asStateFlow()

    val accountState: StateFlow<YouTubeAccountState> = app.cookieStore.accountState

    private val _accountSyncState = MutableStateFlow(AccountSyncState())
    val accountSyncState: StateFlow<AccountSyncState> = _accountSyncState.asStateFlow()

    private val _localTracks = MutableStateFlow<List<VideoItem>>(emptyList())
    val localTracks: StateFlow<List<VideoItem>> = _localTracks.asStateFlow()

    private val _isLoadingLocalMusic = MutableStateFlow(false)
    val isLoadingLocalMusic: StateFlow<Boolean> = _isLoadingLocalMusic.asStateFlow()

    val eqState: StateFlow<AudioEqState> = audioEffectsManager.state

    private val _lastFmPendingCount = MutableStateFlow(lastFmClient.pendingQueueSize())
    val lastFmPendingCount: StateFlow<Int> = _lastFmPendingCount.asStateFlow()

    private val _streamCacheUsedBytes = MutableStateFlow(0L)
    val streamCacheUsedBytes: StateFlow<Long> = _streamCacheUsedBytes.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _selectedPlaylist = MutableStateFlow<PlaylistEntity?>(null)
    val selectedPlaylist: StateFlow<PlaylistEntity?> = _selectedPlaylist.asStateFlow()

    private val _selectedPlaylistVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    val selectedPlaylistVideos: StateFlow<List<VideoItem>> = _selectedPlaylistVideos.asStateFlow()

    private val _sleepTimerEndMs = MutableStateFlow(0L)
    private val _sleepTimerRemainingMs = MutableStateFlow(0L)
    val sleepTimerRemainingMs: StateFlow<Long> = _sleepTimerRemainingMs.asStateFlow()

    private val _sleepAtEndOfMedia = MutableStateFlow(false)
    val sleepAtEndOfMedia: StateFlow<Boolean> = _sleepAtEndOfMedia.asStateFlow()

    private val _loopVideo = MutableStateFlow(false)
    val loopVideo: StateFlow<Boolean> = _loopVideo.asStateFlow()

    private var playlistVideosJob: Job? = null
    private var playerFlagsJob: Job? = null
    private var shortsLoadedOnce = false
    private var musicLoadedOnce = false

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playerState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) {
                persistCurrentWatchPositionIfNeeded(force = true)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _playerState.update {
                it.copy(isBuffering = playbackState == Player.STATE_BUFFERING)
            }
            if (playbackState == Player.STATE_READY) {
                val st = settings.value
                audioEffectsManager.attach(
                    audioSessionId = exoPlayer.audioSessionId,
                    enabled = st.eqEnabled,
                    presetName = st.eqPreset,
                    customLevelsCsv = st.eqBandLevels,
                    bassBoostStrength = st.bassBoostStrength,
                )
                val pState = _playerState.value
                val vid = pState.video
                if (vid != null &&
                    pState.isAudioMode &&
                    !isCurrentVideoLive() &&
                    !vid.id.startsWith("local_") &&
                    st.lastFmEnabled &&
                    lastFmClient.isConnected() &&
                    nowPlayingSentVideoId != vid.id
                ) {
                    nowPlayingSentVideoId = vid.id
                    val durSec = (exoPlayer.duration.takeIf { it > 0L } ?: (vid.durationSeconds * 1000L)) / 1000L
                    viewModelScope.launch {
                        lastFmClient.updateNowPlaying(vid.channelName, vid.title, durSec)
                    }
                }
            }
            if (playbackState == Player.STATE_ENDED) {
                flushPendingWatchTasteSignal(forceCompleted = true)
                if (_sleepAtEndOfMedia.value) {
                    _sleepAtEndOfMedia.value = false
                    exoPlayer.pause()
                    _toastMessage.value = "Sleep timer paused playback"
                    return
                }
                if (_loopVideo.value && !isCurrentVideoLive()) {
                    exoPlayer.seekTo(0L)
                    exoPlayer.playWhenReady = true
                    return
                }
                val q = _queueState.value
                when {
                    q.repeatMode == RepeatMode.ONE && !isCurrentVideoLive() -> {
                        exoPlayer.seekTo(0L)
                        exoPlayer.playWhenReady = true
                    }
                    _playerState.value.isAudioMode && q.items.isNotEmpty() -> {
                        if (settings.value.crossfadeSeconds > 0 && q.items.size > 1) {
                            pendingFadeInOnNext = true
                        }
                        playNextInQueue()
                    }
                    settings.value.autoPlayNext && !isCurrentVideoLive() -> {
                        val next = _playerState.value.details?.relatedVideos?.firstOrNull()
                        if (next != null) {
                            playVideo(next, expand = _playerState.value.isExpanded)
                        }
                    }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val state = _playerState.value
            val video = state.video
            val details = state.details

            // 1. Live stream fell behind DVR window → jump seamlessly back to the live edge
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                exoPlayer.seekToDefaultPosition()
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
                _toastMessage.value = "Reconnected to live stream"
                return
            }

            // 2. Alternate adaptive manifest fallback (HLS <-> DASH) before re-extracting
            if (video != null && details != null && triedAltManifestForVideoId != video.id) {
                val activeUrl = state.activeStreamUrl
                val altUrl = when {
                    !details.hlsUrl.isNullOrBlank() && activeUrl != details.hlsUrl -> details.hlsUrl
                    !details.dashUrl.isNullOrBlank() && activeUrl != details.dashUrl -> details.dashUrl
                    else -> null
                }
                if (!altUrl.isNullOrBlank()) {
                    triedAltManifestForVideoId = video.id
                    _playerState.update { it.copy(activeStreamUrl = altUrl, activeAudioUrl = null, errorMessage = null, isBuffering = true) }
                    startExoPlayback(
                        video = video,
                        videoOrAudioUrl = altUrl,
                        pairedAudioUrl = null,
                        subtitle = state.activeSubtitle,
                        isLive = isCurrentVideoLive(),
                        seekToMs = 0L,
                        hlsUrlHint = details.hlsUrl,
                        dashUrlHint = details.dashUrl,
                    )
                    return
                }
            }

            // 2b. Expired googlevideo URL (HTTP 403/410) → re-resolve once bypassing cache and keep position
            val httpCode = findInvalidResponseCode(error)
            if (video != null && io.github.ytfloss.data.playback.PlaybackHelpers.isExpiredStreamHttpCode(httpCode) && lastHttpRefreshVideoId != video.id) {
                lastHttpRefreshVideoId = video.id
                val resumePos = if (isCurrentVideoLive()) 0L else exoPlayer.currentPosition.coerceAtLeast(0L)
                _toastMessage.value = "Refreshing expired stream link…"
                playVideo(
                    video = video,
                    expand = state.isExpanded || state.isMusicExpanded,
                    audioOnly = state.isAudioMode,
                    overrideEngine = details?.resolvedBy,
                    bypassCache = true,
                    overrideResumePositionMs = resumePos,
                )
                return
            }

            // 2c. Transient network timeout/drop or HTTP 5xx → retry current stream once at same position
            if (video != null &&
                !state.activeStreamUrl.isNullOrBlank() &&
                lastTransientRetryVideoId != video.id &&
                io.github.ytfloss.data.playback.PlaybackHelpers.isTransientNetworkError(error.errorCodeName, httpCode)
            ) {
                lastTransientRetryVideoId = video.id
                val resumePos = if (isCurrentVideoLive()) 0L else exoPlayer.currentPosition.coerceAtLeast(0L)
                _toastMessage.value = "Connection interrupted, retrying…"
                _playerState.update { it.copy(errorMessage = null, isBuffering = true) }
                startExoPlayback(
                    video = video,
                    videoOrAudioUrl = state.activeStreamUrl,
                    pairedAudioUrl = state.activeAudioUrl,
                    subtitle = state.activeSubtitle,
                    isLive = isCurrentVideoLive(),
                    seekToMs = resumePos,
                    hlsUrlHint = details?.hlsUrl,
                    dashUrlHint = details?.dashUrl,
                )
                return
            }

            // 3. Automatic yt-dlp retry if NewPipe's URL failed to play
            if (video != null &&
                details?.resolvedBy == StreamEngine.NEWPIPE &&
                lastAutoFallbackVideoId != video.id
            ) {
                lastAutoFallbackVideoId = video.id
                val resumePos = if (isCurrentVideoLive()) 0L else exoPlayer.currentPosition.coerceAtLeast(0L)
                _toastMessage.value = "Retrying stream via yt-dlp…"
                playVideo(
                    video = video,
                    expand = state.isExpanded || state.isMusicExpanded,
                    audioOnly = state.isAudioMode,
                    overrideEngine = StreamEngine.YTDLP,
                    bypassCache = true,
                    overrideResumePositionMs = resumePos,
                )
                return
            }

            // 3b. Smart Replace for unavailable Music tracks
            if (video != null &&
                state.isAudioMode &&
                settings.value.smartReplaceEnabled &&
                !video.id.startsWith("local_") &&
                video.id !in smartReplacedVideoIds
            ) {
                trySmartReplace(video, expand = state.isMusicExpanded)
                return
            }

            // 3c. Cache-bypass retry (handles SimpleCache contention/eviction errors on multi-hour VODs)
            if (video != null &&
                !isCurrentVideoLive() &&
                settings.value.streamCacheEnabled &&
                !state.activeStreamUrl.isNullOrBlank() &&
                lastCacheBypassVideoId != video.id &&
                io.github.ytfloss.data.playback.PlaybackHelpers.isCacheRelatedError(
                    error.errorCodeName,
                    error.cause?.javaClass?.simpleName,
                )
            ) {
                lastCacheBypassVideoId = video.id
                val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                _playerState.update { it.copy(errorMessage = null, isBuffering = true) }
                startExoPlayback(
                    video = video,
                    videoOrAudioUrl = state.activeStreamUrl,
                    pairedAudioUrl = state.activeAudioUrl,
                    subtitle = state.activeSubtitle,
                    isLive = false,
                    seekToMs = resumePos,
                    hlsUrlHint = details?.hlsUrl,
                    dashUrlHint = details?.dashUrl,
                    forceBypassDiskCache = true,
                )
                return
            }

            // 3d. Fallback from MergingMediaSource (adaptive video+audio) to best muxed stream on runtime errors
            if (video != null &&
                details != null &&
                !state.activeAudioUrl.isNullOrBlank() &&
                lastMuxedFallbackVideoId != video.id
            ) {
                val muxedFallback = details.videoStreams
                    .filter { !it.isVideoOnly && !it.isHls && !it.isDash && it.url.isNotBlank() }
                    .maxByOrNull { it.height }
                if (muxedFallback != null) {
                    lastMuxedFallbackVideoId = video.id
                    val resumePos = if (isCurrentVideoLive()) 0L else exoPlayer.currentPosition.coerceAtLeast(0L)
                    _toastMessage.value = "Switched to ${muxedFallback.qualityLabel} for stable playback"
                    _playerState.update {
                        it.copy(
                            activeStreamUrl = muxedFallback.url,
                            activeAudioUrl = null,
                            errorMessage = null,
                            isBuffering = true,
                        )
                    }
                    startExoPlayback(
                        video = video,
                        videoOrAudioUrl = muxedFallback.url,
                        pairedAudioUrl = null,
                        subtitle = state.activeSubtitle,
                        isLive = isCurrentVideoLive(),
                        seekToMs = resumePos,
                        hlsUrlHint = details.hlsUrl,
                        dashUrlHint = details.dashUrl,
                        forceBypassDiskCache = true,
                    )
                    return
                }
            }

            // 4. Surface a clear error (with root cause hint if generic) instead of a silent black frame
            val msg = io.github.ytfloss.data.playback.PlaybackHelpers.formatPlaybackErrorMessage(
                baseMessage = error.localizedMessage,
                errorCodeName = error.errorCodeName,
                causeClassName = error.cause?.javaClass?.simpleName,
                causeMessage = error.cause?.message,
            )
            _playerState.update {
                it.copy(
                    isLoading = false,
                    isBuffering = false,
                    isPlaying = false,
                    errorMessage = "Playback failed: $msg",
                )
            }
        }
    }

    init {
        exoPlayer.addListener(playerListener)

        // Apply skipSilence & EQ/BassBoost reactively when settings load/change
        viewModelScope.launch {
            settings.collect { st ->
                exoPlayer.skipSilenceEnabled = st.skipSilenceEnabled
                if (exoPlayer.audioSessionId > 0) {
                    audioEffectsManager.attach(
                        audioSessionId = exoPlayer.audioSessionId,
                        enabled = st.eqEnabled,
                        presetName = st.eqPreset,
                        customLevelsCsv = st.eqBandLevels,
                        bassBoostStrength = st.bassBoostStrength,
                    )
                }
            }
        }

        // Idle-aware periodic sync: only updates isolated PlaybackProgress flow while active,
        // and throttles SQLite watch-position writes to every 10s (and skips live streams).
        viewModelScope.launch {
            while (isActive) {
                val endMs = _sleepTimerEndMs.value
                val hasTimer = endMs > 0L
                if (hasTimer) {
                    val left = endMs - System.currentTimeMillis()
                    if (left <= 0L) {
                        _sleepTimerEndMs.value = 0L
                        _sleepTimerRemainingMs.value = 0L
                        exoPlayer.pause()
                        _toastMessage.value = "Sleep timer expired — paused"
                    } else {
                        _sleepTimerRemainingMs.value = left
                    }
                }

                val state = _playerState.value
                val activeVideo = state.video
                val isPlaying = exoPlayer.isPlaying
                val isBuffering = state.isBuffering

                if (activeVideo != null && (isPlaying || isBuffering)) {
                    val isLive = activeVideo.isLive || state.details?.isLive == true || exoPlayer.isCurrentMediaItemLive
                    val isLiveSeekable = isLive && exoPlayer.isCurrentMediaItemSeekable
                    val rawDur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                    val dur = if (isLive && !isLiveSeekable) 0L else rawDur
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val bufferedPos = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                    val progress = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else if (isLive) 1f else 0f
                    val bufferedProgress = if (dur > 0L) UserControlHelpers.computeBufferedProgress(bufferedPos, dur) else 0f
                    val bufferedAheadMs = UserControlHelpers.computeBufferedAheadMs(bufferedPos, pos)
                    val liveOffsetMs = if (isLive) {
                        val offset = exoPlayer.currentLiveOffset
                        if (offset != C.TIME_UNSET && offset >= 0L) {
                            offset
                        } else if (dur > 0L) {
                            UserControlHelpers.computeLiveOffsetFromWindow(dur, pos)
                        } else {
                            0L
                        }
                    } else {
                        0L
                    }
                    val atLiveEdge = if (isLive) {
                        UserControlHelpers.isNearLiveEdge(liveOffsetMs)
                    } else true

                    // Crossfade fade-out approaching end of Music track
                    val cfMs = settings.value.crossfadeSeconds * 1000L
                    if (state.isAudioMode && !isLive && isPlaying && cfMs > 0L && dur > cfMs * 2L && _queueState.value.items.size > 1) {
                        val remaining = dur - pos
                        if (remaining in 1L..cfMs) {
                            exoPlayer.volume = (remaining.toFloat() / cfMs.toFloat()).coerceIn(0.08f, 1f)
                        } else if (fadeInJob?.isActive != true && exoPlayer.volume < 0.99f) {
                            exoPlayer.volume = 1f
                        }
                    } else if (fadeInJob?.isActive != true && exoPlayer.volume < 0.99f) {
                        exoPlayer.volume = 1f
                    }

                    // Last.fm scrobble trigger (standard rule: >= 30s track, 50% or 4 min played)
                    if (settings.value.lastFmEnabled &&
                        lastFmClient.isConnected() &&
                        state.isAudioMode &&
                        !isLive &&
                        isPlaying &&
                        !activeVideo.id.startsWith("local_") &&
                        scrobbledVideoId != activeVideo.id &&
                        dur > 30_000L &&
                        (pos >= dur / 2L || pos >= 240_000L)
                    ) {
                        scrobbledVideoId = activeVideo.id
                        val startedAt = currentTrackStartedSec.takeIf { it > 0L } ?: (System.currentTimeMillis() / 1000L)
                        viewModelScope.launch {
                            lastFmClient.scrobble(activeVideo.channelName, activeVideo.title, startedAt, dur / 1000L)
                            _lastFmPendingCount.value = lastFmClient.pendingQueueSize()
                        }
                    }

                    var manualPrompt: SponsorSegment? = null
                    if (!isLive && settings.value.sponsorBlockEnabled && state.sponsorSegments.isNotEmpty()) {
                        val hit = state.sponsorSegments.firstOrNull { pos in it.startMs..(it.endMs - 400L) }
                        if (hit != null) {
                            when (settings.value.actionForCategory(hit.category)) {
                                SponsorAction.AUTO_SKIP -> {
                                    if (isPlaying && hit.uuid != lastSkippedSegmentUuid) {
                                        lastSkippedSegmentUuid = hit.uuid
                                        exoPlayer.seekTo(hit.endMs)
                                        _toastMessage.value = "SponsorBlock: skipped ${hit.label}"
                                    }
                                }
                                SponsorAction.MANUAL_PROMPT -> manualPrompt = hit
                                SponsorAction.OFF -> Unit
                            }
                        }
                    }

                    val nextProgress = PlaybackProgress(
                        positionMs = pos,
                        durationMs = dur,
                        progress = progress,
                        bufferedProgress = bufferedProgress,
                        bufferedAheadMs = bufferedAheadMs,
                        pendingManualSkip = manualPrompt,
                        isAtLiveEdge = atLiveEdge,
                        isLiveSeekable = isLiveSeekable,
                        liveOffsetMs = liveOffsetMs,
                    )
                    if (_playbackProgress.value != nextProgress) {
                        _playbackProgress.value = nextProgress
                    }

                    if (!isLive && isPlaying) {
                        persistCurrentWatchPositionIfNeeded(force = false)
                    }
                    delay(if (state.isAudioMode && cfMs > 0L) 200L else 500L)
                } else {
                    // Calmly idle when paused / stopped with no active player work
                    delay(if (hasTimer) 1000L else 1200L)
                }
            }
        }

        // Check for unread local crash reports from a prior session & auto-send if configured
        viewModelScope.launch(Dispatchers.IO) {
            val reports = CrashReporter.listReports(app)
            _crashReports.value = reports
            val unread = CrashReporter.consumeUnreadCrashFlag(app)
            val currentSettings = runCatching { settingsRepo.settingsFlow.first() }.getOrDefault(UserSettings())
            if (!unread.isNullOrBlank()) {
                val entry = CrashReporter.readReportByName(app, unread) ?: reports.firstOrNull()
                if (entry != null && currentSettings.crashPromptOnLaunch) {
                    _pendingCrashDialog.value = entry
                } else {
                    _toastMessage.value = "Previous crash saved — view in Settings → Crash Reports"
                }
            }
            if (currentSettings.autoSendCrashReports &&
                CrashReporter.validateWebhookUrl(currentSettings.crashReportWebhookUrl) != null &&
                reports.any { !it.isUploaded }
            ) {
                uploadPendingCrashReportsInternal(currentSettings.crashReportWebhookUrl, silent = true)
            }
        }

        // Load Flow-inspired on-device Taste Profile & compute initial discovery queries
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = TasteProfileStore.load(app)
            _localTasteProfile.value = loaded
            _discoveryQueries.value = loaded.lastDiscoveryQueries.ifEmpty {
                LocalRecommendationEngine.generateDiscoveryQueries(loaded, history.value, likedVideos.value)
            }
        }

        // Stale-while-revalidate Home feed cache for instant cold starts
        viewModelScope.launch(Dispatchers.IO) {
            val cached = HomeFeedCache.load(app)
            if (cached.isNotEmpty() && _homeState.value.items.isEmpty()) {
                _homeState.update { it.copy(items = cached) }
            }
        }

        // Only load the Home feed eagerly on startup; Shorts and Music load lazily when opened
        loadHomeFeed("All")

        viewModelScope.launch {
            delay(2800L)
            if (accountState.value.isSignedIn && accountState.value.hasAuthCookies && settings.value.accountSyncEnabled) {
                syncYouTubeAccountData(silent = true)
            }
        }

        viewModelScope.launch {
            delay(3500L)
            if (settings.value.autoCheckUpdates) {
                checkForUpdates(silent = true)
            }
        }
    }

    private fun findInvalidResponseCode(error: PlaybackException): Int? {
        var cur: Throwable? = error.cause
        var depth = 0
        while (cur != null && depth < 6) {
            if (cur is HttpDataSource.InvalidResponseCodeException) {
                return cur.responseCode
            }
            cur = cur.cause
            depth++
        }
        return null
    }

    private fun isCurrentVideoLive(): Boolean {
        val st = _playerState.value
        return st.video?.isLive == true || st.details?.isLive == true || exoPlayer.isCurrentMediaItemLive
    }

    private fun persistCurrentWatchPositionIfNeeded(force: Boolean) {
        if (settings.value.pauseWatchHistory || isCurrentVideoLive()) return
        val activeVideo = _playerState.value.video ?: return
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        if (pos <= 5_000L) return
        val now = System.currentTimeMillis()
        if (!force && (now - lastWatchPositionSavedMs) < 10_000L) return
        lastWatchPositionSavedMs = now
        viewModelScope.launch {
            repo.updateWatchPosition(activeVideo.id, pos)
        }
    }

    /**
     * Records the user's real attention-aware watch ratio into TasteProfileStore once per session
     * (so quick bounces register as light skips while deep watches carry strong positive weight).
     */
    private fun flushPendingWatchTasteSignal(forceCompleted: Boolean = false) {
        if (settings.value.pauseWatchHistory) return
        val activeVideo = _playerState.value.video ?: return
        if (activeVideo.id.isBlank() || activeVideo.id.startsWith("local_")) return
        if (tasteRecordedForVideoId == activeVideo.id) return
        val startedAt = watchSessionStartedAtMs
        if (startedAt <= 0L && !forceCompleted) return
        val elapsedMs = if (startedAt > 0L) (System.currentTimeMillis() - startedAt).coerceAtLeast(0L) else 0L
        val posMs = exoPlayer.currentPosition.coerceAtLeast(0L)
        val durMs = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET }
            ?: (activeVideo.durationSeconds * 1000L).coerceAtLeast(0L)
        val isLive = isCurrentVideoLive()
        val ratio = if (forceCompleted) {
            1.0f
        } else {
            TasteProfileStore.computeWatchRatio(
                positionMs = posMs,
                durationMs = durMs,
                isLive = isLive,
                sessionElapsedMs = elapsedMs,
            )
        }
        // Only lock in the session score when switching/ending/closing so partial opens are captured accurately
        tasteRecordedForVideoId = activeVideo.id
        updateTasteProfile { TasteProfileStore.recordWatch(it, activeVideo, watchRatio = ratio) }
    }

    // --- Feeds + DeArrow lazy enrichment + On-Device Recommendations ---

    fun loadHomeFeed(category: String = _homeState.value.selectedCategory) {
        viewModelScope.launch {
            _homeState.update { it.copy(selectedCategory = category, isLoading = true, errorMessage = null) }
            val profile = _localTasteProfile.value
            val useAccountRecs = accountState.value.isSignedIn &&
                accountState.value.hasAuthCookies &&
                settings.value.accountSyncEnabled &&
                (category == "All" || category == "For You")

            if (category == "For You") {
                val seed = discoveryRotationSeed++
                val queries = if (profile.sources.useDiscoverySearches) {
                    LocalRecommendationEngine.generateDiscoveryQueries(
                        profile = profile,
                        history = history.value,
                        likedVideos = likedVideos.value,
                        rotationSeed = seed,
                        maxQueries = 3,
                    )
                } else emptyList()
                _discoveryQueries.value = queries

                val baseExplorationTopics = listOf("Science", "Documentaries", "Tech", "Music", "Podcasts", "Linux", "History", "Engineering", "Nature")
                val allowedExplore = baseExplorationTopics.filter { it.lowercase(java.util.Locale.ROOT) !in profile.mutedTopics }
                val exploreTopic = if (allowedExplore.isNotEmpty()) {
                    allowedExplore[seed % allowedExplore.size]
                } else null

                val sourcedPool = coroutineScope {
                    val accountJob = if (useAccountRecs) {
                        async {
                            innerTubeClient.fetchHomeRecommendations(settings.value.contentCountry)
                                .getOrNull()
                                .orEmpty()
                                .map { SourcedCandidate(it, RecommendationSource.ACCOUNT_RECS) }
                        }
                    } else null

                    val trendingJob = if (profile.sources.useTrending) {
                        async {
                            repo.getHomeFeed("All")
                                .getOrNull()
                                .orEmpty()
                                .map { SourcedCandidate(it, RecommendationSource.TRENDING) }
                        }
                    } else null

                    val subsJob = if (profile.sources.useSubscriptions && subscriptions.value.isNotEmpty()) {
                        async {
                            val allSubs = subscriptions.value
                            val rotatedSubs = if (allSubs.size > 6) {
                                val offset = (seed * 3) % allSubs.size
                                (allSubs.drop(offset) + allSubs.take(offset)).take(6)
                            } else {
                                allSubs
                            }
                            coroutineScope {
                                rotatedSubs.map { sub ->
                                    async {
                                        repo.getChannel(sub.channelUrl)
                                            .getOrNull()?.videos?.take(4)
                                            .orEmpty()
                                            .map { SourcedCandidate(it, RecommendationSource.SUBSCRIPTIONS, sub.name) }
                                    }
                                }.awaitAll().flatten()
                            }
                        }
                    } else null

                    val discoveryJobs = queries.map { q ->
                        async {
                            repo.search(q)
                                .getOrNull()
                                .orEmpty()
                                .take(8)
                                .map { SourcedCandidate(it, RecommendationSource.DISCOVERY_SEARCH, q) }
                        }
                    }

                    val exploreJob = if (profile.sources.useExploration && exploreTopic != null) {
                        async {
                            repo.search(exploreTopic)
                                .getOrNull()
                                .orEmpty()
                                .take(6)
                                .map { SourcedCandidate(it, RecommendationSource.EXPLORATION, exploreTopic) }
                        }
                    } else null

                    buildList {
                        accountJob?.await()?.let(::addAll)
                        subsJob?.await()?.let(::addAll)
                        discoveryJobs.awaitAll().flatten().let(::addAll)
                        trendingJob?.await()?.let(::addAll)
                        exploreJob?.await()?.let(::addAll)
                    }
                }

                if (sourcedPool.isNotEmpty()) {
                    val (ranked, traces) = withContext(Dispatchers.Default) {
                        LocalRecommendationEngine.rankSourcedCandidates(
                            candidates = sourcedPool,
                            history = history.value,
                            likedVideos = likedVideos.value,
                            subscriptions = subscriptions.value,
                            profile = profile,
                        )
                    }
                    _recommendationReasons.value = traces
                    if (queries.isNotEmpty() && !profile.paused) {
                        updateTasteProfile { it.copy(lastDiscoveryQueries = queries) }
                    }
                    _homeState.update { it.copy(items = ranked, isLoading = false, errorMessage = null) }
                    enrichDeArrowForFeed(ranked.take(12))
                    return@launch
                } else {
                    _homeState.update { it.copy(isLoading = false, errorMessage = "No sources available — check connection or enable a source in Taste Profile") }
                    return@launch
                }
            }

            if (useAccountRecs) {
                val recs = innerTubeClient.fetchHomeRecommendations(settings.value.contentCountry).getOrNull()
                if (!recs.isNullOrEmpty()) {
                    val (ranked, traces) = withContext(Dispatchers.Default) {
                        LocalRecommendationEngine.rankSourcedCandidates(
                            candidates = recs.map { SourcedCandidate(it, RecommendationSource.ACCOUNT_RECS) },
                            history = history.value,
                            likedVideos = likedVideos.value,
                            subscriptions = subscriptions.value,
                            profile = profile,
                        )
                    }
                    val finalList = ranked.ifEmpty { recs }
                    _recommendationReasons.value = traces
                    viewModelScope.launch(Dispatchers.IO) { HomeFeedCache.save(app, finalList) }
                    _homeState.update { it.copy(items = finalList, isLoading = false, errorMessage = null) }
                    enrichDeArrowForFeed(finalList.take(12))
                    return@launch
                }
            }

            val result = repo.getHomeFeed(category)
            result.onSuccess { rawList ->
                val hasTasteFilters = profile.dismissedVideoIds.isNotEmpty() ||
                    profile.mutedTopics.isNotEmpty() ||
                    profile.mutedChannels.isNotEmpty() ||
                    profile.topics.isNotEmpty() ||
                    profile.channels.isNotEmpty()
                val finalList = if (category == "All" && hasTasteFilters && rawList.isNotEmpty()) {
                    val (ranked, traces) = withContext(Dispatchers.Default) {
                        LocalRecommendationEngine.rankSourcedCandidates(
                            candidates = rawList.map { SourcedCandidate(it, RecommendationSource.TRENDING) },
                            history = history.value,
                            likedVideos = likedVideos.value,
                            subscriptions = subscriptions.value,
                            profile = profile,
                        )
                    }
                    _recommendationReasons.value = traces
                    ranked
                } else {
                    rawList
                }
                if (category == "All" && finalList.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) { HomeFeedCache.save(app, finalList) }
                }
                _homeState.update { it.copy(items = finalList, isLoading = false) }
                enrichDeArrowForFeed(finalList.take(12))
            }.onFailure { err ->
                _homeState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Network error") }
            }
        }
    }

    // --- Flow-inspired On-Device Taste Profile Management ---

    private fun updateTasteProfile(transform: (LocalTasteProfile) -> LocalTasteProfile) {
        val next = transform(_localTasteProfile.value)
        _localTasteProfile.value = next
        viewModelScope.launch(Dispatchers.IO) {
            TasteProfileStore.save(app, next)
        }
    }

    fun toggleTasteLearningPaused() {
        updateTasteProfile { it.copy(paused = !it.paused) }
        _toastMessage.value = if (_localTasteProfile.value.paused) {
            "Profile learning paused (Deep Flow)"
        } else {
            "Profile learning resumed"
        }
    }

    fun updateTasteSourceConfig(transform: (TasteSourceConfig) -> TasteSourceConfig) {
        updateTasteProfile { it.copy(sources = transform(it.sources)) }
    }

    fun toggleMutedTopic(topic: String) {
        updateTasteProfile { TasteProfileStore.toggleMutedTopic(it, topic) }
    }

    fun toggleMutedChannel(channelName: String) {
        updateTasteProfile { TasteProfileStore.toggleMutedChannel(it, channelName) }
    }

    fun clearDismissedVideos() {
        updateTasteProfile { TasteProfileStore.clearDismissed(it) }
        _toastMessage.value = "Cleared hidden videos"
    }

    fun markNotInterested(video: VideoItem) {
        updateTasteProfile { TasteProfileStore.recordNotInterested(it, video) }
        _homeState.update { st -> st.copy(items = st.items.filterNot { it.id == video.id }) }
        _toastMessage.value = "Hidden from For You"
    }

    fun exportTasteProfileJson(): String = TasteProfileStore.exportJson(_localTasteProfile.value)

    fun importTasteProfileJson(raw: String) {
        TasteProfileStore.importJson(raw).onSuccess { imported ->
            _localTasteProfile.value = imported
            _discoveryQueries.value = imported.lastDiscoveryQueries.ifEmpty {
                LocalRecommendationEngine.generateDiscoveryQueries(imported, history.value, likedVideos.value)
            }
            viewModelScope.launch(Dispatchers.IO) { TasteProfileStore.save(app, imported) }
            _toastMessage.value = "Imported taste profile (${imported.topics.size} topics)"
        }.onFailure { err ->
            _toastMessage.value = "Import failed: ${err.message ?: "Invalid JSON"}"
        }
    }

    fun resetTasteProfile() {
        viewModelScope.launch {
            val fresh = TasteProfileStore.reset(app)
            _localTasteProfile.value = fresh
            _recommendationReasons.value = emptyMap()
            _discoveryQueries.value = emptyList()
            _toastMessage.value = "Taste profile reset"
        }
    }

    private fun enrichDeArrowForFeed(videos: List<VideoItem>) {
        if (!settings.value.deArrowEnabled) return
        viewModelScope.launch {
            val missing = videos.filter { it.id.length == 11 && !_deArrowOverrides.value.containsKey(it.id) }
            if (missing.isEmpty()) return@launch
            val fetched = coroutineScope {
                missing.take(10).map { vid ->
                    async {
                        val ov = communityApis.getDeArrowOverride(vid.id)
                        if (ov != null) vid.id to ov else null
                    }
                }.awaitAll().filterNotNull()
            }
            if (fetched.isNotEmpty()) {
                _deArrowOverrides.update { cur -> cur + fetched.toMap() }
            }
        }
    }

    fun ensureShortsLoaded() {
        if (!shortsLoadedOnce && _shortsState.value.items.isEmpty() && !_shortsState.value.isLoading) {
            loadShortsFeed()
        }
    }

    fun loadShortsFeed() {
        shortsLoadedOnce = true
        viewModelScope.launch {
            _shortsState.update { it.copy(isLoading = true, errorMessage = null) }
            repo.getShortsFeed().onSuccess { list ->
                _shortsState.update { it.copy(items = list, isLoading = false) }
            }.onFailure { err ->
                _shortsState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Network error") }
            }
        }
    }

    fun ensureMusicLoaded() {
        if (!musicLoadedOnce && _musicState.value.items.isEmpty() && !_musicState.value.isLoading) {
            loadMusicFeed(_musicState.value.selectedCategory)
        }
    }

    fun loadMusicFeed(mood: String = _musicState.value.selectedCategory) {
        musicLoadedOnce = true
        if (mood == "Local") {
            _musicState.update { it.copy(selectedCategory = mood, isLoading = false, errorMessage = null) }
            return
        }
        viewModelScope.launch {
            _musicState.update { it.copy(selectedCategory = mood, isLoading = true, errorMessage = null) }
            val q = if (mood == "Trending") "top songs hits" else "$mood music"
            repo.getMusicFeed(q).onSuccess { list ->
                _musicState.update { it.copy(items = list, isLoading = false) }
            }.onFailure { err ->
                _musicState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Network error") }
            }
        }
    }

    fun refreshSubscriptionsFeed() {
        viewModelScope.launch {
            val useAccountSubs = accountState.value.isSignedIn &&
                accountState.value.hasAuthCookies &&
                settings.value.accountSyncEnabled
            val subs = subscriptions.value
            if (!useAccountSubs && subs.isEmpty()) {
                _subsFeed.value = emptyList()
                return@launch
            }
            _subsLoading.value = true
            val accountFeed = if (useAccountSubs) {
                innerTubeClient.fetchSubscriptionsFeed(settings.value.contentCountry).getOrDefault(emptyList())
            } else {
                emptyList()
            }
            val localFeed = if (subs.isNotEmpty()) {
                coroutineScope {
                    subs.take(12).map { sub ->
                        async {
                            repo.getChannel(sub.channelUrl).getOrNull()?.videos?.take(5).orEmpty()
                        }
                    }.awaitAll().flatten()
                }
            } else {
                emptyList()
            }
            val aggregated = (accountFeed + localFeed).distinctBy { it.id }
            _subsFeed.value = aggregated
            _subsLoading.value = false
            enrichDeArrowForFeed(aggregated.take(10))
        }
    }

    fun setSubsFilter(filter: String) {
        _subsFilter.value = filter
    }

    // --- Search + Live Suggestions + Local History ---

    fun updateSearchQuery(query: String) {
        _searchState.update { it.copy(query = query) }
        suggestionJob?.cancel()
        if (query.trim().length < 2 || Formatters.extractVideoId(query) != null) {
            _searchState.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(250L)
            val list = repo.getSearchSuggestions(query.trim())
            _searchState.update { it.copy(suggestions = list) }
        }
    }

    fun updateSearchFilter(filter: String) {
        _searchState.update { it.copy(filter = filter) }
    }

    fun performSearch(query: String, filter: String = _searchState.value.filter) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        suggestionJob?.cancel()
        viewModelScope.launch {
            if (!settings.value.pauseSearchHistory) {
                repo.recordSearchQuery(trimmed)
                updateTasteProfile { TasteProfileStore.recordSearch(it, trimmed) }
            }
            _searchState.update {
                it.copy(
                    query = trimmed,
                    filter = filter,
                    suggestions = emptyList(),
                    isLoading = true,
                    isLoadingMore = false,
                    nextPage = null,
                    errorMessage = null,
                )
            }
            val result = repo.searchPaged(
                query = trimmed,
                shortsOnly = filter == "Shorts",
                musicOnly = filter == "Music",
                liveOnly = filter == "Live",
                page = null,
            )
            result.onSuccess { paged ->
                _searchState.update {
                    it.copy(
                        results = paged.items.distinctBy { v -> v.id },
                        nextPage = paged.nextPage,
                        isLoading = false,
                    )
                }
            }.onFailure { err ->
                _searchState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Search failed") }
            }
        }
    }

    fun loadMoreSearchResults() {
        val st = _searchState.value
        val page = st.nextPage ?: return
        if (st.isLoading || st.isLoadingMore || st.query.isBlank()) return
        viewModelScope.launch {
            _searchState.update { it.copy(isLoadingMore = true) }
            val result = repo.searchPaged(
                query = st.query,
                shortsOnly = st.filter == "Shorts",
                musicOnly = st.filter == "Music",
                liveOnly = st.filter == "Live",
                page = page,
            )
            result.onSuccess { paged ->
                _searchState.update { cur ->
                    cur.copy(
                        results = (cur.results + paged.items).distinctBy { v -> v.id },
                        nextPage = paged.nextPage,
                        isLoadingMore = false,
                    )
                }
            }.onFailure {
                _searchState.update { it.copy(isLoadingMore = false) }
                _toastMessage.value = "Could not load more results"
            }
        }
    }

    fun deleteSearchHistoryItem(query: String) {
        viewModelScope.launch { repo.deleteSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { repo.clearSearchHistory() }
    }

    // --- Player (Shared MediaSession + MergingMediaSource 1080p/4K + Subtitles + Resume) ---

    fun playVideo(
        video: VideoItem,
        expand: Boolean = true,
        audioOnly: Boolean = false,
        overrideEngine: StreamEngine? = null,
        queueTracks: List<VideoItem>? = null,
        bypassCache: Boolean = false,
        overrideResumePositionMs: Long? = null,
        isSmartReplace: Boolean = false,
    ) {
        // Persist previous video's position & real watch-ratio taste signal before switching
        persistCurrentWatchPositionIfNeeded(force = true)
        if (_playerState.value.video?.id != video.id) {
            flushPendingWatchTasteSignal()
            tasteRecordedForVideoId = null
            watchSessionStartedAtMs = System.currentTimeMillis()
        }
        playVideoJob?.cancel()
        if (overrideEngine == null && !bypassCache && !isSmartReplace) {
            lastAutoFallbackVideoId = null
            triedAltManifestForVideoId = null
            lastHttpRefreshVideoId = null
            lastCacheBypassVideoId = null
            lastTransientRetryVideoId = null
            lastMuxedFallbackVideoId = null
        }

        startPlaybackService()
        lastSkippedSegmentUuid = null
        lastWatchPositionSavedMs = 0L
        scrobbledVideoId = null
        nowPlayingSentVideoId = null
        currentTrackStartedSec = System.currentTimeMillis() / 1000L

        if (audioOnly && queueTracks != null && queueTracks.isNotEmpty()) {
            val idx = queueTracks.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
            _queueState.update { it.copy(items = queueTracks, currentIndex = idx) }
        } else if (audioOnly) {
            val cur = _queueState.value.items
            val idx = cur.indexOfFirst { it.id == video.id }
            if (idx >= 0) {
                _queueState.update { it.copy(currentIndex = idx) }
            } else {
                _queueState.update { it.copy(items = cur + video, currentIndex = cur.size) }
            }
        }

        val isLocalUri = video.url.startsWith("content://", ignoreCase = true) ||
            video.url.startsWith("file://", ignoreCase = true)

        _playbackProgress.value = PlaybackProgress()
        _playerState.update {
            PlayerState(
                video = video,
                activeStreamUrl = if (isLocalUri) video.url else null,
                isExpanded = expand && !audioOnly,
                isMusicExpanded = expand && audioOnly,
                isAudioMode = audioOnly,
                isLoading = !isLocalUri,
            )
        }
        if (audioOnly) {
            loadLyricsForTrack(video)
        }

        if (isLocalUri) {
            SharedPlayerHolder.applyMaxVideoHeight(0)
            exoPlayer.setPlaybackSpeed(1.0f)
            startExoPlayback(
                video = video,
                videoOrAudioUrl = video.url,
                pairedAudioUrl = null,
                subtitle = null,
                isLive = false,
                seekToMs = overrideResumePositionMs ?: 0L,
                hlsUrlHint = null,
                dashUrlHint = null,
            )
            return
        }

        observePlayerFlags(video)

        // Parallel SponsorBlock (VOD only), RYD, DeArrow
        if (!video.isLive && settings.value.sponsorBlockEnabled) {
            viewModelScope.launch {
                val segs = communityApis.getSponsorSegments(
                    videoId = video.id,
                    baseUrl = settings.value.sponsorBlockBaseUrl,
                )
                if (segs.isNotEmpty() && _playerState.value.video?.id == video.id && !isCurrentVideoLive()) {
                    _playerState.update { it.copy(sponsorSegments = segs) }
                }
            }
        }
        if (settings.value.rydEnabled) {
            viewModelScope.launch {
                val stats = communityApis.getReturnYouTubeDislike(video.id)
                if (stats != null && _playerState.value.video?.id == video.id) {
                    _playerState.update { it.copy(rydDislikeCount = stats.dislikes) }
                }
            }
        }
        if (settings.value.deArrowEnabled) {
            viewModelScope.launch {
                val deArrow = communityApis.getDeArrowOverride(video.id)
                if (deArrow != null && _playerState.value.video?.id == video.id) {
                    _playerState.update { st ->
                        val cur = st.video ?: return@update st
                        st.copy(
                            video = cur.copy(
                                title = deArrow.title ?: cur.title,
                                thumbnailUrl = deArrow.thumbnailUrl ?: cur.thumbnailUrl,
                            ),
                        )
                    }
                }
            }
        }

        playVideoJob = viewModelScope.launch {
            val savedPosMs = if (!video.isLive && settings.value.autoResumeEnabled) repo.getSavedPositionMs(video.id) else 0L
            if (!settings.value.pauseWatchHistory) {
                repo.recordWatch(video)
            }
            val engineToUse = overrideEngine ?: settings.value.streamEngine
            val res = repo.resolveStream(video.url, engineToUse, bypassCache = bypassCache)
            if (_playerState.value.video?.id != video.id) return@launch
            res.onSuccess { details ->
                val isLive = details.isLive || video.isLive
                val targetHeight = UserControlHelpers.resolveNetworkAwareHeight(
                    isMetered = isMeteredNetwork(),
                    wifiHeight = settings.value.preferredQualityHeight,
                    mobileHeight = settings.value.mobileQualityHeight,
                )
                val (primaryUrl, pairedAudioUrl) = details.bestPlaybackSource(
                    preferredHeight = targetHeight,
                    audioOnly = audioOnly,
                    preferredCodec = settings.value.preferredCodec,
                )
                if (primaryUrl.isNullOrBlank()) {
                    if (audioOnly && settings.value.smartReplaceEnabled && !video.id.startsWith("local_") && video.id !in smartReplacedVideoIds) {
                        trySmartReplace(video, expand = expand)
                        return@onSuccess
                    }
                    _playerState.update {
                        it.copy(
                            details = details,
                            isLoading = false,
                            errorMessage = "No playable stream URL returned by ${details.resolvedBy.shortLabel}",
                        )
                    }
                    return@onSuccess
                }
                val prefLang = settings.value.preferredCaptionLang.trim().lowercase()
                val autoSubtitle = if (prefLang.isNotBlank() && details.subtitles.isNotEmpty()) {
                    details.subtitles.firstOrNull { it.languageCode.lowercase() == prefLang }
                        ?: details.subtitles.firstOrNull { it.languageCode.lowercase().startsWith(prefLang) }
                } else null
                val enrichedVideo = video.copy(
                    title = details.title.ifBlank { video.title },
                    channelName = details.channelName.ifBlank { video.channelName },
                    channelUrl = details.channelUrl.ifBlank { video.channelUrl },
                    channelAvatarUrl = details.channelAvatarUrl ?: video.channelAvatarUrl,
                    thumbnailUrl = details.thumbnailUrl ?: video.thumbnailUrl,
                    durationSeconds = if (isLive) 0L else if (details.durationSeconds > 0L) details.durationSeconds else video.durationSeconds,
                    isLive = isLive,
                )
                _playerState.update {
                    it.copy(
                        video = enrichedVideo,
                        details = details,
                        activeStreamUrl = primaryUrl,
                        activeAudioUrl = pairedAudioUrl,
                        activeSubtitle = autoSubtitle,
                        isLoading = false,
                        errorMessage = null,
                        sponsorSegments = if (isLive) emptyList() else it.sponsorSegments,
                    )
                }
                observePlayerFlags(enrichedVideo)
                val durationMs = if (isLive) 0L else details.durationSeconds * 1000L
                val resumeMs = when {
                    isLive -> 0L
                    overrideResumePositionMs != null -> overrideResumePositionMs.coerceAtLeast(0L)
                    !audioOnly && settings.value.autoResumeEnabled &&
                        savedPosMs > 5_000L && (durationMs <= 0L || savedPosMs < durationMs - 10_000L) -> savedPosMs
                    else -> 0L
                }

                // Respect Wi-Fi/mobile quality cap for adaptive HLS/DASH live & VOD streams
                SharedPlayerHolder.applyMaxVideoHeight(if (audioOnly) 0 else targetHeight)
                exoPlayer.setPlaybackSpeed(if (isLive) 1.0f else settings.value.defaultPlaybackSpeed)
                startExoPlayback(
                    video = enrichedVideo,
                    videoOrAudioUrl = primaryUrl,
                    pairedAudioUrl = pairedAudioUrl,
                    subtitle = autoSubtitle,
                    isLive = isLive,
                    seekToMs = resumeMs,
                    hlsUrlHint = details.hlsUrl,
                    dashUrlHint = details.dashUrl,
                )
                if (overrideResumePositionMs == null && resumeMs > 0L) {
                    _toastMessage.value = "Resumed from ${Formatters.formatDuration(resumeMs / 1000L)}"
                }
            }.onFailure { err ->
                if (audioOnly && settings.value.smartReplaceEnabled && !video.id.startsWith("local_") && video.id !in smartReplacedVideoIds) {
                    trySmartReplace(video, expand = expand)
                    return@onFailure
                }
                val readableError = generateSequence(err) { it.cause }
                    .mapNotNull { it.message?.trim() }
                    .firstOrNull { it.length > 6 }
                    ?: err.message
                    ?: "Failed to extract stream"
                _playerState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = readableError,
                    )
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun startExoPlayback(
        video: VideoItem,
        videoOrAudioUrl: String,
        pairedAudioUrl: String?,
        subtitle: SubtitleOption?,
        isLive: Boolean = video.isLive,
        seekToMs: Long = 0L,
        hlsUrlHint: String? = _playerState.value.details?.hlsUrl,
        dashUrlHint: String? = _playerState.value.details?.dashUrl,
        forceBypassDiskCache: Boolean = false,
    ) {
        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.channelName)
            .setArtworkUri(video.thumbnailUrl?.let(Uri::parse))
            .build()

        val durationSec = _playerState.value.details?.durationSeconds?.takeIf { it > 0L } ?: video.durationSeconds
        val isLongMergedVod = !isLive && !pairedAudioUrl.isNullOrBlank() && durationSec > 3600L

        val source = SharedPlayerHolder.buildMediaSource(
            primaryUrl = videoOrAudioUrl,
            pairedAudioUrl = pairedAudioUrl,
            subtitle = subtitle,
            isLive = isLive,
            metadata = metadata,
            hlsUrlHint = hlsUrlHint,
            dashUrlHint = dashUrlHint,
            context = app,
            useDiskCache = settings.value.streamCacheEnabled && !forceBypassDiskCache && !isLongMergedVod,
        )

        fadeInJob?.cancel()
        val doFadeIn = pendingFadeInOnNext && _playerState.value.isAudioMode && !isLive && settings.value.crossfadeSeconds > 0
        pendingFadeInOnNext = false
        if (doFadeIn) {
            exoPlayer.volume = 0.08f
            val totalMs = (settings.value.crossfadeSeconds.coerceAtMost(4) * 500L).coerceAtLeast(600L)
            fadeInJob = viewModelScope.launch {
                val steps = 12
                val stepMs = totalMs / steps
                for (i in 1..steps) {
                    delay(stepMs)
                    exoPlayer.volume = (0.08f + (0.92f * i / steps)).coerceIn(0.08f, 1f)
                }
                exoPlayer.volume = 1f
            }
        } else {
            exoPlayer.volume = 1f
        }

        exoPlayer.setMediaSource(source)
        exoPlayer.prepare()
        if (!isLive && seekToMs > 0L) exoPlayer.seekTo(seekToMs)
        exoPlayer.playWhenReady = true
    }

    fun selectStreamQuality(videoOrAudioUrl: String, pairedAudioUrl: String? = null) {
        val state = _playerState.value
        val video = state.video ?: return
        val isLive = isCurrentVideoLive()
        val pos = if (isLive) 0L else exoPlayer.currentPosition
        // Clear adaptive height cap when the user explicitly selects a quality/manifest
        SharedPlayerHolder.applyMaxVideoHeight(0)
        _playerState.update { it.copy(activeStreamUrl = videoOrAudioUrl, activeAudioUrl = pairedAudioUrl, errorMessage = null) }
        startExoPlayback(
            video = video,
            videoOrAudioUrl = videoOrAudioUrl,
            pairedAudioUrl = pairedAudioUrl,
            subtitle = state.activeSubtitle,
            isLive = isLive,
            seekToMs = pos,
            hlsUrlHint = state.details?.hlsUrl,
            dashUrlHint = state.details?.dashUrl,
        )
    }

    fun selectSubtitle(subtitle: SubtitleOption?) {
        val state = _playerState.value
        val video = state.video ?: return
        val url = state.activeStreamUrl ?: return
        val isLive = isCurrentVideoLive()
        val pos = if (isLive) 0L else exoPlayer.currentPosition
        _playerState.update { it.copy(activeSubtitle = subtitle) }
        viewModelScope.launch {
            settingsRepo.setPreferredCaptionLang(subtitle?.languageCode.orEmpty())
        }
        startExoPlayback(
            video = video,
            videoOrAudioUrl = url,
            pairedAudioUrl = state.activeAudioUrl,
            subtitle = subtitle,
            isLive = isLive,
            seekToMs = pos,
            hlsUrlHint = state.details?.hlsUrl,
            dashUrlHint = state.details?.dashUrl,
        )
        _toastMessage.value = if (subtitle != null) "Captions: ${subtitle.languageName}" else "Captions off"
    }

    fun skipPendingSponsor() {
        val hit = _playbackProgress.value.pendingManualSkip ?: return
        lastSkippedSegmentUuid = hit.uuid
        exoPlayer.seekTo(hit.endMs)
        _playbackProgress.update { it.copy(pendingManualSkip = null) }
    }

    fun seekToLiveEdge() {
        exoPlayer.seekToDefaultPosition()
        exoPlayer.play()
        val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
        _playbackProgress.update {
            it.copy(
                positionMs = dur,
                durationMs = dur,
                progress = 1f,
                isAtLiveEdge = true,
                liveOffsetMs = 0L,
            )
        }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun seekTo(positionMs: Long) {
        val isLive = isCurrentVideoLive()
        if (isLive && !exoPlayer.isCurrentMediaItemSeekable) return
        val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        if (isLive && dur > 0L && clamped >= (dur - 4_000L)) {
            seekToLiveEdge()
            return
        }
        exoPlayer.seekTo(clamped)
        val liveOffsetMs = if (isLive && dur > 0L) UserControlHelpers.computeLiveOffsetFromWindow(dur, clamped) else 0L
        _playbackProgress.update {
            it.copy(
                positionMs = clamped,
                durationMs = dur,
                progress = if (dur > 0L) (clamped.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else it.progress,
                isLiveSeekable = isLive && exoPlayer.isCurrentMediaItemSeekable,
                liveOffsetMs = liveOffsetMs,
                isAtLiveEdge = if (isLive) UserControlHelpers.isNearLiveEdge(liveOffsetMs) else true,
            )
        }
    }

    fun seekBy(deltaMs: Long) {
        val isLive = isCurrentVideoLive()
        if (isLive && !exoPlayer.isCurrentMediaItemSeekable) return
        val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
        if (isLive) {
            val target = UserControlHelpers.computeLiveSeekTarget(
                currentPosMs = exoPlayer.currentPosition,
                deltaMs = deltaMs,
                dvrDurationMs = dur,
            )
            if (target == null) {
                seekToLiveEdge()
                return
            }
            exoPlayer.seekTo(target)
            val liveOffsetMs = if (dur > 0L) UserControlHelpers.computeLiveOffsetFromWindow(dur, target) else 0L
            _playbackProgress.update {
                it.copy(
                    positionMs = target,
                    durationMs = dur,
                    progress = if (dur > 0L) (target.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else it.progress,
                    isLiveSeekable = true,
                    liveOffsetMs = liveOffsetMs,
                    isAtLiveEdge = UserControlHelpers.isNearLiveEdge(liveOffsetMs),
                )
            }
            return
        }
        val target = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
        exoPlayer.seekTo(if (dur > 0L) target.coerceAtMost(dur) else target)
    }

    fun playNextRelated() {
        val state = _playerState.value
        if (state.isAudioMode) {
            playNextInQueue()
            return
        }
        val next = state.details?.relatedVideos?.firstOrNull() ?: return
        playVideo(next, expand = state.isExpanded)
    }

    fun switchCurrentVideoToAudio() {
        val st = _playerState.value
        val video = st.video ?: return
        val cur = _queueState.value.items
        val idx = cur.indexOfFirst { it.id == video.id }
        if (idx >= 0) {
            _queueState.update { it.copy(currentIndex = idx) }
        } else {
            _queueState.update { it.copy(items = cur + video, currentIndex = cur.size) }
        }
        _playerState.update {
            it.copy(isAudioMode = true, isMusicExpanded = true, isExpanded = false)
        }
        if (st.lyrics == null && !st.isLoadingLyrics) {
            loadLyricsForTrack(video)
        }
        _toastMessage.value = "Switched to audio mode"
    }

    fun expandPlayer() {
        val st = _playerState.value
        if (st.isAudioMode) {
            _playerState.update { it.copy(isMusicExpanded = true, isExpanded = false) }
        } else {
            _playerState.update { it.copy(isExpanded = true, isMusicExpanded = false) }
        }
    }

    fun collapsePlayer() {
        _playerState.update { it.copy(isExpanded = false, isMusicExpanded = false) }
    }

    fun closePlayer() {
        persistCurrentWatchPositionIfNeeded(force = true)
        flushPendingWatchTasteSignal()
        tasteRecordedForVideoId = null
        watchSessionStartedAtMs = 0L
        playVideoJob?.cancel()
        fadeInJob?.cancel()
        pendingFadeInOnNext = false
        exoPlayer.volume = 1f
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _playbackProgress.value = PlaybackProgress()
        _playerState.value = PlayerState()
    }

    private var controllerFuture: ListenableFuture<MediaController>? = null

    private fun startPlaybackService() {
        runCatching {
            val existing = controllerFuture
            if (existing != null && !existing.isCancelled) {
                if (existing.isDone) {
                    val controller = runCatching { existing.get() }.getOrNull()
                    if (controller != null && controller.isConnected) return
                    controllerFuture = null
                } else {
                    return
                }
            }
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            val future = MediaController.Builder(app, token).buildAsync()
            controllerFuture = future
            future.addListener(
                { runCatching { future.get() } },
                ContextCompat.getMainExecutor(app),
            )
        }
    }

    // --- Music Queue & LRCLIB Lyrics ---

    fun playNextInQueue() {
        val q = _queueState.value
        if (q.items.isEmpty()) return
        val nextIndex = if (q.shuffleEnabled && q.items.size > 1) {
            (q.items.indices.filter { it != q.currentIndex }).random()
        } else if (q.currentIndex + 1 < q.items.size) {
            q.currentIndex + 1
        } else if (q.repeatMode == RepeatMode.ALL) {
            0
        } else {
            return
        }
        _queueState.update { it.copy(currentIndex = nextIndex) }
        playVideo(q.items[nextIndex], expand = _playerState.value.isMusicExpanded, audioOnly = true)
    }

    fun playPreviousInQueue() {
        val q = _queueState.value
        if (q.items.isEmpty()) return
        if (exoPlayer.currentPosition > 3500L) {
            exoPlayer.seekTo(0L)
            return
        }
        val prevIndex = if (q.currentIndex - 1 >= 0) q.currentIndex - 1 else q.items.lastIndex
        _queueState.update { it.copy(currentIndex = prevIndex) }
        playVideo(q.items[prevIndex], expand = _playerState.value.isMusicExpanded, audioOnly = true)
    }

    fun toggleShuffle() {
        _queueState.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
    }

    fun cycleRepeatMode() {
        _queueState.update {
            val next = when (it.repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
            it.copy(repeatMode = next)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        _queueState.update { st ->
            if (fromIndex !in st.items.indices || toIndex !in st.items.indices) return@update st
            val mutable = st.items.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            val newIdx = when (st.currentIndex) {
                fromIndex -> toIndex
                in toIndex until fromIndex -> st.currentIndex + 1
                in (fromIndex + 1)..toIndex -> st.currentIndex - 1
                else -> st.currentIndex
            }
            st.copy(items = mutable, currentIndex = newIdx)
        }
    }

    fun removeFromQueue(index: Int) {
        _queueState.update { st ->
            if (index !in st.items.indices) return@update st
            val mutable = st.items.toMutableList()
            mutable.removeAt(index)
            val newIdx = when {
                mutable.isEmpty() -> -1
                index < st.currentIndex -> st.currentIndex - 1
                index == st.currentIndex -> st.currentIndex.coerceAtMost(mutable.lastIndex)
                else -> st.currentIndex
            }
            st.copy(items = mutable, currentIndex = newIdx)
        }
    }

    fun loadLyricsForTrack(video: VideoItem) {
        viewModelScope.launch {
            _playerState.update { it.copy(isLoadingLyrics = true, lyrics = null) }
            val result = lrclibClient.fetchLyrics(video.title, video.channelName, video.durationSeconds)
            if (_playerState.value.video?.id == video.id) {
                _playerState.update { it.copy(lyrics = result, isLoadingLyrics = false) }
            }
        }
    }

    fun scanLocalMusic() {
        if (_isLoadingLocalMusic.value) return
        viewModelScope.launch {
            _isLoadingLocalMusic.value = true
            val tracks = LocalMusicScanner.scanDeviceMusic(app)
            _localTracks.value = tracks
            _isLoadingLocalMusic.value = false
            _toastMessage.value = if (tracks.isEmpty()) {
                "No local audio files found on device"
            } else {
                "Found ${tracks.size} local track${if (tracks.size == 1) "" else "s"}"
            }
        }
    }

    private fun trySmartReplace(failedVideo: VideoItem, expand: Boolean) {
        smartReplacedVideoIds.add(failedVideo.id)
        if (smartReplacedVideoIds.size > 50) {
            smartReplacedVideoIds.iterator().let { it.next(); it.remove() }
        }
        viewModelScope.launch {
            _playerState.update { it.copy(isLoading = true, errorMessage = null) }
            val query = "${failedVideo.title} ${failedVideo.channelName}".trim()
            val candidate = repo.searchPaged(query = query, musicOnly = true)
                .getOrNull()
                ?.items
                ?.firstOrNull { it.id != failedVideo.id && it.id !in smartReplacedVideoIds }
            if (candidate != null) {
                smartReplacedVideoIds.add(candidate.id)
                _toastMessage.value = "Smart Replace: playing alternate version"
                playVideo(
                    video = candidate,
                    expand = expand,
                    audioOnly = true,
                    bypassCache = true,
                    isSmartReplace = true,
                )
            } else {
                _playerState.update {
                    it.copy(
                        isLoading = false,
                        isBuffering = false,
                        isPlaying = false,
                        errorMessage = "Track unavailable and no alternate found",
                    )
                }
            }
        }
    }

    // --- Comments, Flags, Channels ---

    fun loadCommentsForCurrentVideo() {
        val url = _playerState.value.video?.url ?: return
        if (_playerState.value.comments.isNotEmpty()) return
        viewModelScope.launch {
            _playerState.update { it.copy(isLoadingComments = true) }
            repo.getComments(url).onSuccess { list ->
                _playerState.update { it.copy(comments = list, isLoadingComments = false) }
            }.onFailure {
                _playerState.update { it.copy(isLoadingComments = false) }
            }
        }
    }

    private fun observePlayerFlags(video: VideoItem) {
        playerFlagsJob?.cancel()
        playerFlagsJob = viewModelScope.launch {
            val likedBucket = if (video.isMusic) MediaRepository.BUCKET_LIKED_MUSIC else MediaRepository.BUCKET_LIKED_VIDEO
            launch {
                repo.observeIsSaved(video.id, likedBucket).collect { liked ->
                    _playerState.update { it.copy(isLiked = liked) }
                }
            }
            launch {
                repo.observeIsSaved(video.id, MediaRepository.BUCKET_WATCH_LATER).collect { saved ->
                    _playerState.update { it.copy(isWatchLater = saved) }
                }
            }
            if (video.channelUrl.isNotBlank()) {
                launch {
                    repo.observeIsSubscribed(video.channelUrl).collect { sub ->
                        _playerState.update { it.copy(isSubscribed = sub) }
                    }
                }
            }
        }
    }

    fun toggleSaved(video: VideoItem, bucket: String, addedMessage: String, removedMessage: String) {
        viewModelScope.launch {
            val added = repo.toggleSaved(video, bucket)
            if (added) {
                val isLike = bucket == MediaRepository.BUCKET_LIKED_VIDEO || bucket == MediaRepository.BUCKET_LIKED_MUSIC
                updateTasteProfile { TasteProfileStore.recordLikeOrSave(it, video, isLike = isLike) }
            }
            _toastMessage.value = if (added) addedMessage else removedMessage
        }
    }

    fun toggleSubscribeCurrentVideo() {
        val details = _playerState.value.details
        val video = _playerState.value.video ?: return
        val channelUrl = details?.channelUrl?.ifBlank { video.channelUrl } ?: video.channelUrl
        val name = details?.channelName?.ifBlank { video.channelName } ?: video.channelName
        val avatar = details?.channelAvatarUrl ?: video.channelAvatarUrl
        val subs = details?.subscriberCount ?: -1L
        if (channelUrl.isBlank()) {
            _toastMessage.value = "Channel URL unavailable"
            return
        }
        viewModelScope.launch {
            repo.toggleSubscription(channelUrl, name, avatar, subs)
            refreshSubscriptionsFeed()
        }
    }

    fun loadChannel(channelUrl: String, tab: String = "Videos") {
        currentChannelUrl = channelUrl
        channelLoadJob?.cancel()
        channelSubJob?.cancel()
        _channelState.value = ChannelState(selectedTab = tab, isLoading = true)
        channelSubJob = viewModelScope.launch {
            repo.observeIsSubscribed(channelUrl).collect { sub ->
                _channelState.update { it.copy(isSubscribed = sub) }
            }
        }
        channelLoadJob = viewModelScope.launch {
            repo.getChannel(channelUrl, tabFilter = tab).onSuccess { ch ->
                _channelState.update { it.copy(channel = ch, selectedTab = tab, isLoading = false, errorMessage = null) }
            }.onFailure { err ->
                _channelState.update { it.copy(selectedTab = tab, isLoading = false, errorMessage = err.message ?: "Failed to load channel") }
            }
        }
    }

    fun selectChannelTab(tab: String) {
        val url = currentChannelUrl.ifBlank { _channelState.value.channel?.url.orEmpty() }
        if (url.isBlank() || _channelState.value.selectedTab == tab) return
        loadChannel(url, tab = tab)
    }

    fun toggleSubscribeChannel() {
        val ch = _channelState.value.channel ?: return
        viewModelScope.launch {
            repo.toggleSubscription(ch.url, ch.name, ch.avatarUrl, ch.subscriberCount)
            refreshSubscriptionsFeed()
        }
    }

    fun removeFromContinueWatching(videoId: String) {
        viewModelScope.launch { repo.removeFromContinueWatching(videoId) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repo.clearHistory()
            _toastMessage.value = "Watch history cleared"
        }
    }

    fun openDownloadSheet(video: VideoItem) {
        _downloadSheetVideo.value = video
    }

    fun dismissDownloadSheet() {
        _downloadSheetVideo.value = null
    }

    fun startDownload(
        video: VideoItem,
        mode: DownloadMode,
        qualityLabel: String,
        engine: DownloadEngine,
        embedSubs: Boolean,
    ) {
        if (settings.value.wifiOnlyDownloads && isMeteredNetwork()) {
            _toastMessage.value = "Wi-Fi only downloads enabled — connect to Wi-Fi or turn it off in Settings"
            return
        }
        repo.enqueueDownload(
            video = video,
            mode = mode,
            qualityLabel = qualityLabel,
            engine = engine,
            embedSubtitles = embedSubs,
            embedThumbnail = settings.value.downloadEmbedThumbnail,
            includeChannelName = settings.value.downloadIncludeChannel,
            customArgs = settings.value.ytDlpCustomArgs,
        )
        _downloadSheetVideo.value = null
        _toastMessage.value = "Download queued via ${if (engine == DownloadEngine.YTDLP) "yt-dlp" else "NewPipe"}"
    }

    fun retryDownload(task: DownloadTask) {
        val video = VideoItem(
            id = task.videoId,
            url = task.url,
            title = task.title,
            channelName = task.channelName,
            thumbnailUrl = task.thumbnailUrl,
        )
        startDownload(
            video = video,
            mode = task.mode,
            qualityLabel = task.qualityLabel,
            engine = task.engine,
            embedSubs = settings.value.embedSubtitles,
        )
    }

    @OptIn(UnstableApi::class)
    fun playLocalDownload(task: DownloadTask) {
        val path = task.outputPath ?: return
        val file = File(path)
        if (!file.exists()) {
            _toastMessage.value = "Downloaded file not found on device"
            return
        }
        val audioOnly = task.mode == DownloadMode.AUDIO || Formatters.isAudioPath(path)
        val localUri = Uri.fromFile(file).toString()
        val video = VideoItem(
            id = "local_${task.id}",
            url = localUri,
            title = task.title,
            channelName = task.channelName.ifBlank { "Offline Download" },
            thumbnailUrl = task.thumbnailUrl,
            isMusic = audioOnly,
        )
        playVideoJob?.cancel()
        startPlaybackService()
        _playbackProgress.value = PlaybackProgress()
        _playerState.value = PlayerState(
            video = video,
            activeStreamUrl = localUri,
            isExpanded = !audioOnly,
            isMusicExpanded = audioOnly,
            isAudioMode = audioOnly,
            isLoading = false,
        )
        startExoPlayback(
            video = video,
            videoOrAudioUrl = localUri,
            pairedAudioUrl = null,
            subtitle = null,
            isLive = false,
            seekToMs = 0L,
            hlsUrlHint = null,
            dashUrlHint = null,
        )
    }

    private fun isMeteredNetwork(): Boolean {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return runCatching { cm.isActiveNetworkMetered }.getOrDefault(false)
    }

    fun cancelDownload(taskId: String) = repo.cancelDownload(taskId)
    fun deleteDownload(taskId: String) = repo.deleteDownload(taskId)

    fun handleIncomingTextOrUrl(text: String) {
        val videoId = Formatters.extractVideoId(text)
        if (videoId != null) {
            val url = "https://www.youtube.com/watch?v=$videoId"
            playVideo(
                VideoItem(
                    id = videoId,
                    url = url,
                    title = "Loading video…",
                    channelName = "",
                    thumbnailUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                ),
                expand = true,
            )
            return
        }
        val playlistId = Formatters.extractPlaylistId(text)
        if (playlistId != null) {
            val playlistUrl = "https://www.youtube.com/playlist?list=$playlistId"
            viewModelScope.launch {
                _toastMessage.value = "Loading playlist…"
                repo.getPlaylistVideos(playlistUrl)
                    .onSuccess { (title, items) ->
                        if (items.isEmpty()) {
                            _toastMessage.value = "Playlist is empty"
                        } else {
                            _toastMessage.value = "Queued ${items.size} items from \"$title\""
                            playVideo(items.first(), expand = true, audioOnly = false, queueTracks = items)
                        }
                    }
                    .onFailure { err ->
                        _toastMessage.value = "Playlist load failed: ${err.message}"
                    }
            }
            return
        }
        val channelUrl = Formatters.extractChannelUrl(text)
        if (channelUrl != null) {
            _pendingChannelUrl.value = channelUrl
        }
    }

    fun consumePendingChannelUrl() {
        _pendingChannelUrl.value = null
    }

    suspend fun resolveDirectShortUrl(video: VideoItem): String? {
        return repo.resolveStream(video.url, StreamEngine.NEWPIPE)
            .getOrNull()
            ?.bestPlaybackSource(preferredHeight = 480, audioOnly = false)
            ?.first
    }

    // --- Playlists ---

    fun selectPlaylist(playlist: PlaylistEntity?) {
        _selectedPlaylist.value = playlist
        playlistVideosJob?.cancel()
        if (playlist == null) {
            _selectedPlaylistVideos.value = emptyList()
            return
        }
        playlistVideosJob = viewModelScope.launch {
            repo.observePlaylistVideos(playlist.id).collect { list ->
                _selectedPlaylistVideos.value = list
            }
        }
    }

    fun createPlaylist(name: String, description: String = "") {
        viewModelScope.launch {
            repo.createPlaylist(name, description)
            _toastMessage.value = "Created playlist \"$name\""
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repo.deletePlaylist(playlistId)
            _toastMessage.value = "Playlist deleted"
        }
    }

    fun addToPlaylist(playlist: PlaylistEntity, video: VideoItem) {
        viewModelScope.launch {
            repo.addToPlaylist(playlist.id, video)
            _toastMessage.value = "Added to \"${playlist.name}\""
        }
    }

    fun removeFromPlaylist(playlistId: Long, videoId: String) {
        viewModelScope.launch { repo.removeFromPlaylist(playlistId, videoId) }
    }

    // --- Backups (NewPipe Subscriptions & Full App Backup) ---

    fun importNewPipeSubscriptionsJson(rawJson: String) {
        viewModelScope.launch {
            NewPipeSubscriptionCodec.importFromJson(rawJson).onSuccess { parsed ->
                val count = repo.importSubscriptions(parsed)
                _toastMessage.value = "Imported $count NewPipe subscriptions"
                refreshSubscriptionsFeed()
            }.onFailure { err ->
                _toastMessage.value = "Import failed: ${err.message}"
            }
        }
    }

    fun exportNewPipeSubscriptionsJson(): String =
        NewPipeSubscriptionCodec.exportToJson(subscriptions.value)

    suspend fun exportFullBackupJson(): String = repo.exportFullBackupJson()

    fun importFullBackupJson(rawJson: String) {
        viewModelScope.launch {
            repo.importFullBackupJson(rawJson).onSuccess { msg ->
                _toastMessage.value = msg
                refreshSubscriptionsFeed()
            }.onFailure { err ->
                _toastMessage.value = "Restore failed: ${err.message}"
            }
        }
    }

    // --- GitHub Release Update Checker (with SHA-256 Verified Download) ---

    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            val preferredAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
            updateChecker.checkLatestRelease(BuildConfig.VERSION_NAME, preferredAbi = preferredAbi)
                .onSuccess { info ->
                    _latestRelease.value = info
                    val isSkipped = settings.value.skippedUpdateTag.equals(info.tagName, ignoreCase = true)
                    if (info.isUpdateAvailable && (info.isMandatory || !silent || !isSkipped)) {
                        _showUpdatePopup.value = true
                    }
                    if (!silent) {
                        _toastMessage.value = if (info.isUpdateAvailable) {
                            if (info.isMandatory) {
                                "Required update available: ${info.tagName}"
                            } else {
                                "Update available: ${info.tagName}"
                            }
                        } else {
                            "You're on the latest version (${BuildConfig.VERSION_NAME})"
                        }
                    }
                }
                .onFailure { err ->
                    if (!silent) _toastMessage.value = "Update check failed: ${err.message}"
                }
            _isCheckingUpdate.value = false
        }
    }

    fun dismissUpdatePopup() {
        if (_latestRelease.value?.isMandatory == true) return
        _showUpdatePopup.value = false
    }

    fun skipUpdateRelease(tagName: String) {
        if (_latestRelease.value?.isMandatory == true) return
        _showUpdatePopup.value = false
        viewModelScope.launch {
            settingsRepo.setSkippedUpdateTag(tagName)
            _toastMessage.value = "Skipped update $tagName"
        }
    }

    fun downloadAndInstallUpdate(info: ReleaseInfo) {
        if (_updateDownloadProgress.value != null) return
        val fileName = info.apkDownloadUrl?.substringAfterLast('/')
            ?.takeIf { it.endsWith(".apk") }
            ?: "yt-floss-update.apk"
        val destFile = File(app.cacheDir, "updates/$fileName")
        viewModelScope.launch {
            _updateDownloadProgress.value = 0f
            _toastMessage.value = "Downloading & verifying update…"
            val res = updateChecker.downloadAndVerifyApk(
                info = info,
                destFile = destFile,
                onProgress = { pct -> _updateDownloadProgress.value = pct },
            )
            _updateDownloadProgress.value = null
            res.onSuccess { verifiedApk ->
                _showUpdatePopup.value = false
                _toastMessage.value = "SHA-256 verified! Opening installer…"
                _pendingInstallApk.value = verifiedApk
            }.onFailure { err ->
                _toastMessage.value = "Update failed: ${err.message}"
            }
        }
    }

    fun consumePendingInstallApk() {
        _pendingInstallApk.value = null
    }

    // --- Crash Reports (Local + Optional HTTPS Auto-Send + Recovery Dialog) ---

    fun refreshCrashReports() {
        viewModelScope.launch(Dispatchers.IO) {
            _crashReports.value = CrashReporter.listReports(app)
        }
    }

    fun dismissPendingCrashDialog() {
        _pendingCrashDialog.value = null
    }

    fun setAutoSendCrashReports(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setAutoSendCrashReports(enabled)
            if (enabled) {
                val url = settings.value.crashReportWebhookUrl
                if (CrashReporter.validateWebhookUrl(url) == null) {
                    _crashUploadStatus.value = "Enter and save an HTTPS webhook URL to enable auto-send"
                } else {
                    uploadPendingCrashReportsInternal(url, silent = false)
                }
            } else {
                _crashUploadStatus.value = "Auto-send disabled"
            }
        }
    }

    fun setCrashReportWebhookUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            viewModelScope.launch {
                settingsRepo.setCrashReportWebhookUrl("")
                settingsRepo.setAutoSendCrashReports(false)
                _crashUploadStatus.value = "Webhook URL cleared"
            }
            return
        }
        val validated = CrashReporter.validateWebhookUrl(trimmed)
        if (validated == null) {
            _crashUploadStatus.value = "Invalid URL — must start with https://"
            _toastMessage.value = "Enter a valid HTTPS webhook URL"
            return
        }
        viewModelScope.launch {
            settingsRepo.setCrashReportWebhookUrl(validated)
            _crashUploadStatus.value = "Saved HTTPS webhook URL"
            _toastMessage.value = "Webhook URL saved"
        }
    }

    fun setCrashPromptOnLaunch(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setCrashPromptOnLaunch(enabled)
        }
    }

    fun uploadPendingCrashReportsNow() {
        val url = settings.value.crashReportWebhookUrl
        viewModelScope.launch(Dispatchers.IO) {
            uploadPendingCrashReportsInternal(url, silent = false)
        }
    }

    private suspend fun uploadPendingCrashReportsInternal(webhookUrl: String, silent: Boolean) {
        if (_isUploadingCrashes.value) return
        val safeUrl = CrashReporter.validateWebhookUrl(webhookUrl)
        if (safeUrl == null) {
            if (!silent) _crashUploadStatus.value = "Invalid HTTPS webhook URL"
            return
        }
        _isUploadingCrashes.value = true
        val result = CrashReporter.uploadPendingReports(
            context = app,
            client = io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader.sharedClient,
            webhookUrl = safeUrl,
        )
        _crashReports.value = CrashReporter.listReports(app)
        _isUploadingCrashes.value = false
        when {
            result.sent > 0 && result.failed == 0 -> {
                _crashUploadStatus.value = "Sent ${result.sent} crash report(s)"
                _toastMessage.value = "Auto-sent ${result.sent} crash report(s)"
            }
            result.sent > 0 && result.failed > 0 -> {
                _crashUploadStatus.value = "Sent ${result.sent}, ${result.failed} failed (${result.lastError ?: "network"})"
            }
            result.failed > 0 -> {
                _crashUploadStatus.value = "Upload failed: ${result.lastError ?: "network error"} (will retry next launch)"
                if (!silent) _toastMessage.value = "Crash report upload failed"
            }
            !silent -> {
                _crashUploadStatus.value = "All crash reports are already uploaded"
            }
        }
    }

    fun sendTestCrashReport(rawUrl: String) {
        if (_isUploadingCrashes.value) return
        val validated = CrashReporter.validateWebhookUrl(rawUrl)
        if (validated == null) {
            _crashUploadStatus.value = "Invalid URL — must start with https://"
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _isUploadingCrashes.value = true
            _crashUploadStatus.value = "Sending test report…"
            val res = CrashReporter.sendTestReport(
                client = io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader.sharedClient,
                webhookUrl = validated,
            )
            _isUploadingCrashes.value = false
            res.onSuccess { code ->
                _crashUploadStatus.value = "Test succeeded (HTTP $code)"
                _toastMessage.value = "Test crash report sent (HTTP $code)"
            }.onFailure { err ->
                _crashUploadStatus.value = "Test failed: ${err.message ?: "error"}"
                _toastMessage.value = "Webhook test failed"
            }
        }
    }

    fun deleteCrashReport(fileName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            CrashReporter.deleteReport(app, fileName)
            _crashReports.value = CrashReporter.listReports(app)
        }
    }

    fun clearCrashReports() {
        viewModelScope.launch(Dispatchers.IO) {
            CrashReporter.clearAll(app)
            _crashReports.value = emptyList()
            _crashUploadStatus.value = null
            _toastMessage.value = "Crash reports cleared"
        }
    }

    // --- Optional YouTube / Google Account (Encrypted Local Cookies) ---

    fun saveAccountCookiesFromRaw(raw: String, methodLabel: String = "Cookies"): Boolean {
        val result = app.cookieStore.saveFromRawInput(raw, methodLabel)
        return result.fold(
            onSuccess = { state ->
                repo.clearStreamCache()
                HomeFeedCache.clear(app)
                if (state.hasAuthCookies) {
                    _toastMessage.value = "Signed in — syncing YouTube data…"
                    if (settings.value.accountSyncEnabled) {
                        syncYouTubeAccountData(silent = false)
                    } else {
                        loadHomeFeed(_homeState.value.selectedCategory)
                    }
                } else {
                    _toastMessage.value = "Saved ${state.cookieCount} cookies (no auth session cookie found)"
                }
                true
            },
            onFailure = { err ->
                _toastMessage.value = err.message ?: "Invalid cookies"
                false
            },
        )
    }

    fun syncYouTubeAccountData(silent: Boolean = false) {
        if (_accountSyncState.value.isSyncing) return
        if (!accountState.value.isSignedIn || !accountState.value.hasAuthCookies) {
            if (!silent) _toastMessage.value = "Sign in with authenticated YouTube cookies first"
            return
        }
        viewModelScope.launch {
            _accountSyncState.update { it.copy(isSyncing = true, errorMessage = null) }
            val region = settings.value.contentCountry
            var profileName = _accountSyncState.value.accountName
            var profileHandle = _accountSyncState.value.accountHandle
            var profileAvatar = _accountSyncState.value.accountAvatarUrl
            var recsCount = 0
            var histAdded = 0
            var subsAdded = 0
            var wlAdded = 0
            var likedAdded = 0
            var likedMusicAdded = 0
            var playlistsSynced = 0
            var firstError: String? = null
            var sessionExpired = false

            fun recordError(err: Throwable) {
                if (firstError == null) firstError = err.message
                if (io.github.ytfloss.data.community.YouTubeInnerTubeClient.isSessionExpiredError(err)) {
                    sessionExpired = true
                }
            }

            // 0. Account profile (display name / handle / avatar)
            innerTubeClient.fetchAccountProfile(region)
                .onSuccess { profile ->
                    if (profile != null) {
                        profileName = profile.name
                        profileHandle = profile.handle
                        profileAvatar = profile.avatarUrl
                    }
                }
                .onFailure { err ->
                    if (io.github.ytfloss.data.community.YouTubeInnerTubeClient.isSessionExpiredError(err)) {
                        recordError(err)
                    }
                }

            // 1. Personalized Home recommendations
            if (!sessionExpired) {
                innerTubeClient.fetchHomeRecommendations(region)
                    .onSuccess { recs ->
                        if (recs.isNotEmpty()) {
                            recsCount = recs.size
                            withContext(Dispatchers.IO) { HomeFeedCache.save(app, recs) }
                            if (_homeState.value.selectedCategory == "All" || _homeState.value.selectedCategory == "For You") {
                                _homeState.update { it.copy(items = recs, isLoading = false, errorMessage = null) }
                            }
                        }
                    }
                    .onFailure { recordError(it) }
            }

            // 2. Watch History (respect local Incognito / pauseWatchHistory setting)
            if (!sessionExpired && !settings.value.pauseWatchHistory) {
                innerTubeClient.fetchWatchHistory(region)
                    .onSuccess { hist ->
                        histAdded = repo.syncAccountHistory(hist)
                    }
                    .onFailure { recordError(it) }
            }

            // 3. Subscribed channels list (FEchannels)
            if (!sessionExpired) {
                innerTubeClient.fetchSubscribedChannels(region)
                    .onSuccess { channels ->
                        subsAdded = repo.syncSubscribedChannels(channels)
                    }
                    .onFailure { recordError(it) }
            }

            // 4. Watch Later (WL), Liked Videos (LL), and Liked Music (LM)
            if (!sessionExpired) {
                innerTubeClient.fetchPlaylistVideos("WL", region)
                    .onSuccess { wl -> wlAdded = repo.syncSavedBucket(MediaRepository.BUCKET_WATCH_LATER, wl) }
                    .onFailure { recordError(it) }
            }
            if (!sessionExpired) {
                innerTubeClient.fetchPlaylistVideos("LL", region)
                    .onSuccess { ll -> likedAdded = repo.syncSavedBucket(MediaRepository.BUCKET_LIKED_VIDEO, ll) }
                    .onFailure { recordError(it) }
            }
            if (!sessionExpired) {
                innerTubeClient.fetchPlaylistVideos("LM", region)
                    .onSuccess { lm -> likedMusicAdded = repo.syncSavedBucket(MediaRepository.BUCKET_LIKED_MUSIC, lm.map { it.copy(isMusic = true) }) }
                    .onFailure { recordError(it) }
            }

            // 5. Custom user Playlists (cap at 20 to stay polite with rate limits)
            if (!sessionExpired) {
                innerTubeClient.fetchAccountPlaylists(region)
                    .onSuccess { summaries ->
                        for (pl in summaries.take(20)) {
                            val videos = innerTubeClient.fetchPlaylistVideos(pl.playlistId, region).getOrNull().orEmpty()
                            if (videos.isNotEmpty()) {
                                repo.syncAccountPlaylist(pl.title, videos)
                                playlistsSynced++
                            }
                        }
                    }
                    .onFailure { recordError(it) }
            }

            // 6. Refresh account subscriptions video feed
            if (!sessionExpired) {
                innerTubeClient.fetchSubscriptionsFeed(region)
                    .onSuccess { subFeed ->
                        if (subFeed.isNotEmpty()) {
                            _subsFeed.value = (subFeed + _subsFeed.value).distinctBy { it.id }
                        }
                    }
            }

            val summaryParts = buildList {
                if (recsCount > 0) add("$recsCount recs")
                if (subsAdded > 0) add("+$subsAdded channels")
                if (playlistsSynced > 0) add("$playlistsSynced playlists")
                if (histAdded > 0) add("+$histAdded history")
                if (wlAdded > 0) add("+$wlAdded Watch Later")
                if (likedAdded > 0) add("+$likedAdded liked")
                if (likedMusicAdded > 0) add("+$likedMusicAdded music")
            }
            val summary = if (summaryParts.isNotEmpty()) {
                summaryParts.joinToString(" · ")
            } else if (firstError == null) {
                "Already up to date"
            } else {
                ""
            }
            val fatalError = if (recsCount == 0 && subsAdded == 0 && playlistsSynced == 0 && histAdded == 0 && wlAdded == 0 && likedAdded == 0 && likedMusicAdded == 0) {
                firstError
            } else {
                null
            }
            _accountSyncState.value = AccountSyncState(
                isSyncing = false,
                lastSyncedAtMs = if (fatalError == null) System.currentTimeMillis() else _accountSyncState.value.lastSyncedAtMs,
                lastSummary = summary,
                accountName = profileName,
                accountHandle = profileHandle,
                accountAvatarUrl = profileAvatar,
                errorMessage = fatalError,
            )
            if (!silent) {
                _toastMessage.value = when {
                    fatalError != null -> "Sync failed: $fatalError"
                    summaryParts.isNotEmpty() -> "Synced: $summary"
                    else -> "YouTube data already up to date"
                }
            }
        }
    }

    fun signOutAccount() {
        app.cookieStore.signOut()
        runCatching {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
        }
        _accountSyncState.value = AccountSyncState()
        repo.clearStreamCache()
        HomeFeedCache.clear(app)
        loadHomeFeed(_homeState.value.selectedCategory)
        _toastMessage.value = "Signed out & cookies wiped"
    }

    fun setAccountSyncEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setAccountSyncEnabled(enabled)
        if (enabled && accountState.value.isSignedIn && accountState.value.hasAuthCookies) {
            syncYouTubeAccountData(silent = false)
        }
    }

    // --- Sleep Timer & Loop ---

    fun setSleepTimerMinutes(minutes: Int) {
        _sleepAtEndOfMedia.value = false
        if (minutes <= 0) {
            _sleepTimerEndMs.value = 0L
            _sleepTimerRemainingMs.value = 0L
            _toastMessage.value = "Sleep timer off"
        } else {
            val end = System.currentTimeMillis() + minutes * 60_000L
            _sleepTimerEndMs.value = end
            _sleepTimerRemainingMs.value = minutes * 60_000L
            _toastMessage.value = "Sleep timer set for ${minutes}m"
        }
    }

    fun setSleepTimerEndOfMedia() {
        _sleepTimerEndMs.value = 0L
        _sleepTimerRemainingMs.value = 0L
        _sleepAtEndOfMedia.value = true
        _toastMessage.value = "Will pause at end of video/track"
    }

    fun cancelSleepTimer() {
        _sleepTimerEndMs.value = 0L
        _sleepTimerRemainingMs.value = 0L
        _sleepAtEndOfMedia.value = false
    }

    fun toggleLoopVideo() {
        val next = !_loopVideo.value
        _loopVideo.value = next
        _toastMessage.value = if (next) "Loop video ON" else "Loop video OFF"
    }

    // --- Settings, Caches & Reset ---

    fun setTheme(theme: ThemeOption) = viewModelScope.launch { settingsRepo.setTheme(theme) }
    fun setStreamEngine(engine: StreamEngine) = viewModelScope.launch { settingsRepo.setStreamEngine(engine) }
    fun setDownloadEngine(engine: DownloadEngine) = viewModelScope.launch { settingsRepo.setDownloadEngine(engine) }
    fun setPreferredQuality(height: Int) = viewModelScope.launch { settingsRepo.setPreferredQuality(height) }
    fun setMobileQuality(height: Int) = viewModelScope.launch { settingsRepo.setMobileQuality(height) }
    fun setPreferredCodec(codec: VideoCodecPreference) = viewModelScope.launch { settingsRepo.setPreferredCodec(codec) }
    fun setPreferredCaptionLang(lang: String) = viewModelScope.launch { settingsRepo.setPreferredCaptionLang(lang) }
    fun setStreamBufferPreset(preset: StreamBufferPreset) = viewModelScope.launch {
        settingsRepo.setStreamBufferPreset(preset)
        val restartNote = if (preset != SharedPlayerHolder.currentBufferPreset()) " (restart app to resize RAM buffer)" else ""
        _toastMessage.value = "Buffer preset: ${preset.shortLabel}$restartNote"
    }
    fun setStreamCacheEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setStreamCacheEnabled(enabled)
        _toastMessage.value = if (enabled) "Disk stream cache ON (256 MB LRU)" else "Disk stream cache OFF"
    }
    fun setShowBufferIndicator(enabled: Boolean) = viewModelScope.launch { settingsRepo.setShowBufferIndicator(enabled) }
    fun refreshStreamCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            _streamCacheUsedBytes.value = StreamCacheHolder.getUsedBytes(app)
        }
    }
    fun clearStreamCache() {
        viewModelScope.launch(Dispatchers.IO) {
            StreamCacheHolder.clear(app)
            _streamCacheUsedBytes.value = StreamCacheHolder.getUsedBytes(app)
            _toastMessage.value = "Stream buffer cache cleared"
        }
    }
    fun setWifiOnlyDownloads(enabled: Boolean) = viewModelScope.launch { settingsRepo.setWifiOnlyDownloads(enabled) }
    fun setEmbedSubtitles(enabled: Boolean) = viewModelScope.launch { settingsRepo.setEmbedSubtitles(enabled) }
    fun setDownloadEmbedThumbnail(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDownloadEmbedThumbnail(enabled) }
    fun setDownloadIncludeChannel(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDownloadIncludeChannel(enabled) }
    fun setYtDlpCustomArgs(args: String) = viewModelScope.launch {
        val (safe, blocked) = UserControlHelpers.sanitizeCustomArgs(args)
        settingsRepo.setYtDlpCustomArgs(safe.joinToString(" "))
        _toastMessage.value = if (blocked.isNotEmpty()) {
            "Saved (removed unsafe flags: ${blocked.distinct().joinToString(", ")})"
        } else {
            "Custom yt-dlp flags saved"
        }
    }

    fun setBackgroundPlayback(enabled: Boolean) = viewModelScope.launch { settingsRepo.setBackgroundPlayback(enabled) }
    fun setAutoPlayNext(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoPlayNext(enabled) }
    fun setAutoResumeEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoResumeEnabled(enabled) }
    fun setSkipSilenceEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setSkipSilenceEnabled(enabled) }
    fun setDefaultPlaybackSpeed(speed: Float) = viewModelScope.launch {
        settingsRepo.setDefaultPlaybackSpeed(speed)
        exoPlayer.setPlaybackSpeed(speed)
    }
    fun setSeekStepSeconds(seconds: Int) = viewModelScope.launch { settingsRepo.setSeekStepSeconds(seconds) }
    fun setEnableDoubleTapSeek(enabled: Boolean) = viewModelScope.launch { settingsRepo.setEnableDoubleTapSeek(enabled) }
    fun setEnableSwipeGestures(enabled: Boolean) = viewModelScope.launch { settingsRepo.setEnableSwipeGestures(enabled) }

    fun setDefaultStartTab(tab: String) = viewModelScope.launch { settingsRepo.setDefaultStartTab(tab) }
    fun setContentCountry(code: String) = viewModelScope.launch {
        settingsRepo.setContentCountry(code)
        app.newPipeEngine.setContentCountry(code)
        _toastMessage.value = "Region set to $code"
        loadHomeFeed(_homeState.value.selectedCategory)
    }
    fun setHideShortsTab(enabled: Boolean) = viewModelScope.launch { settingsRepo.setHideShortsTab(enabled) }
    fun setHideMusicTab(enabled: Boolean) = viewModelScope.launch { settingsRepo.setHideMusicTab(enabled) }
    fun setFilterShortsFromFeeds(enabled: Boolean) = viewModelScope.launch { settingsRepo.setFilterShortsFromFeeds(enabled) }
    fun setShowContinueWatching(enabled: Boolean) = viewModelScope.launch { settingsRepo.setShowContinueWatching(enabled) }
    fun setCompactFeedCards(enabled: Boolean) = viewModelScope.launch { settingsRepo.setCompactFeedCards(enabled) }
    fun setHideComments(enabled: Boolean) = viewModelScope.launch { settingsRepo.setHideComments(enabled) }
    fun setHideRelatedVideos(enabled: Boolean) = viewModelScope.launch { settingsRepo.setHideRelatedVideos(enabled) }

    fun setSponsorBlockEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setSponsorBlockEnabled(enabled) }
    fun setSponsorBlockBaseUrl(url: String) = viewModelScope.launch { settingsRepo.setSponsorBlockBaseUrl(url) }
    fun setSponsorActionMode(action: SponsorAction) = viewModelScope.launch { settingsRepo.setSponsorActionMode(action) }
    fun setSponsorIntroAction(action: SponsorAction) = viewModelScope.launch { settingsRepo.setSponsorIntroAction(action) }
    fun setSponsorFillerAction(action: SponsorAction) = viewModelScope.launch { settingsRepo.setSponsorFillerAction(action) }
    fun setRydEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setRydEnabled(enabled) }
    fun setDeArrowEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setDeArrowEnabled(enabled)
        if (enabled) enrichDeArrowForFeed(_homeState.value.items.take(12))
    }

    fun setPauseWatchHistory(enabled: Boolean) = viewModelScope.launch { settingsRepo.setPauseWatchHistory(enabled) }
    fun setPauseSearchHistory(enabled: Boolean) = viewModelScope.launch { settingsRepo.setPauseSearchHistory(enabled) }
    fun setSecureScreenEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setSecureScreenEnabled(enabled) }
    fun setBlockedKeywords(raw: String) = viewModelScope.launch { settingsRepo.setBlockedKeywords(raw) }
    fun setAutoCheckUpdates(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoCheckUpdates(enabled) }

    // --- Music Audio Effects, Crossfade, Lyrics Offset, Smart Replace & Last.fm ---

    fun setEqEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setEqEnabled(enabled)
        val st = settings.value
        audioEffectsManager.applyConfig(enabled, st.eqPreset, st.eqBandLevels, st.bassBoostStrength)
    }

    fun setEqPreset(preset: String) = viewModelScope.launch {
        settingsRepo.setEqPreset(preset)
        val st = settings.value
        audioEffectsManager.applyConfig(st.eqEnabled, preset, st.eqBandLevels, st.bassBoostStrength)
    }

    fun setEqBandLevel(bandIndex: Short, levelMb: Short) = viewModelScope.launch {
        val csv = audioEffectsManager.setBandLevel(bandIndex, levelMb)
        settingsRepo.setEqPreset("Custom")
        settingsRepo.setEqBandLevels(csv)
    }

    fun setBassBoostStrength(strength: Int) = viewModelScope.launch {
        val clamped = strength.coerceIn(0, 1000)
        audioEffectsManager.setBassBoost(clamped)
        settingsRepo.setBassBoostStrength(clamped)
    }

    fun setCrossfadeSeconds(seconds: Int) = viewModelScope.launch {
        val clamped = seconds.coerceIn(0, 12)
        settingsRepo.setCrossfadeSeconds(clamped)
        if (clamped == 0) {
            fadeInJob?.cancel()
            exoPlayer.volume = 1f
        }
    }

    fun adjustLyricsOffset(deltaMs: Long) = viewModelScope.launch {
        val next = (settings.value.lyricsOffsetMs + deltaMs).coerceIn(-15_000L, 15_000L)
        settingsRepo.setLyricsOffsetMs(next)
    }

    fun resetLyricsOffset() = viewModelScope.launch {
        settingsRepo.setLyricsOffsetMs(0L)
    }

    fun setSmartReplaceEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setSmartReplaceEnabled(enabled)
    }

    fun setLastFmEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setLastFmEnabled(enabled)
    }

    fun connectLastFm(
        apiKey: String,
        apiSecret: String,
        username: String,
        password: String,
        onResult: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val res = lastFmClient.authenticate(apiKey, apiSecret, username, password)
            res.onSuccess { resolvedName ->
                settingsRepo.setLastFmUsername(resolvedName)
                settingsRepo.setLastFmEnabled(true)
                _lastFmPendingCount.value = lastFmClient.pendingQueueSize()
                _toastMessage.value = "Connected Last.fm as $resolvedName"
                onResult(true)
            }.onFailure { err ->
                _toastMessage.value = err.message ?: "Last.fm sign-in failed"
                onResult(false)
            }
        }
    }

    fun disconnectLastFm() = viewModelScope.launch {
        lastFmClient.disconnect()
        settingsRepo.setLastFmEnabled(false)
        settingsRepo.setLastFmUsername("")
        _lastFmPendingCount.value = 0
        _toastMessage.value = "Disconnected Last.fm"
    }

    @kotlin.OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearAllCaches() {
        viewModelScope.launch(Dispatchers.IO) {
            repo.clearStreamCache()
            StreamCacheHolder.clear(app)
            _streamCacheUsedBytes.value = StreamCacheHolder.getUsedBytes(app)
            HomeFeedCache.clear(app)
            communityApis.clearCaches()
            lrclibClient.clearCache()
            _deArrowOverrides.value = emptyMap()
            runCatching { app.imageLoader.memoryCache?.clear() }
            runCatching { app.imageLoader.diskCache?.clear() }
            _toastMessage.value = "Caches cleared"
        }
    }

    fun resetAllSettings() {
        viewModelScope.launch {
            settingsRepo.resetAllDefaults()
            _toastMessage.value = "All settings reset to defaults"
        }
    }

    fun updateYtDlp() {
        viewModelScope.launch {
            _isUpdatingYtDlp.value = true
            _ytDlpUpdateStatus.value = "Checking for updates…"
            val res = app.ytDlpEngine.updateBinary()
            res.onSuccess { msg ->
                _ytDlpUpdateStatus.value = msg
                _ytDlpVersion.value = app.ytDlpEngine.getVersion()
            }.onFailure { err ->
                _ytDlpUpdateStatus.value = "Update failed: ${err.message}"
            }
            _isUpdatingYtDlp.value = false
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    override fun onCleared() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        exoPlayer.removeListener(playerListener)
        super.onCleared()
    }
}
