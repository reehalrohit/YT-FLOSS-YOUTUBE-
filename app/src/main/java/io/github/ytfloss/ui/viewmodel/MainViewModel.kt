package io.github.ytfloss.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import io.github.ytfloss.BuildConfig
import io.github.ytfloss.YtFlossApplication
import io.github.ytfloss.data.community.DeArrowOverride
import io.github.ytfloss.data.community.LocalRecommendationEngine
import io.github.ytfloss.data.community.LyricsResult
import io.github.ytfloss.data.community.NewPipeSubscriptionCodec
import io.github.ytfloss.data.community.ReleaseInfo
import io.github.ytfloss.data.community.SponsorSegment
import io.github.ytfloss.data.community.TasteProfileSummary
import io.github.ytfloss.data.db.PlaylistEntity
import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.extractor.MediaRepository
import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import io.github.ytfloss.data.model.ChannelItem
import io.github.ytfloss.data.model.CommentItem
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.DownloadMode
import io.github.ytfloss.data.model.DownloadTask
import io.github.ytfloss.data.model.RepeatMode
import io.github.ytfloss.data.model.SponsorAction
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.SubtitleOption
import io.github.ytfloss.data.model.ThemeOption
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.data.playback.PlaybackService
import io.github.ytfloss.data.playback.SharedPlayerHolder
import io.github.ytfloss.data.preferences.UserSettings
import io.github.ytfloss.util.Formatters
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    val errorMessage: String? = null,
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
    val isLoading: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val comments: List<CommentItem> = emptyList(),
    val isLoadingComments: Boolean = false,
    val isLiked: Boolean = false,
    val isWatchLater: Boolean = false,
    val isSubscribed: Boolean = false,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val pendingManualSkip: SponsorSegment? = null,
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
    val isSubscribed: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as YtFlossApplication
    private val repo = app.mediaRepository
    private val settingsRepo = app.settingsRepository
    private val communityApis = app.communityApis
    private val lrclibClient = app.lrclibClient
    private val updateChecker = app.updateChecker
    private val okHttpDataSourceFactory = OkHttpDataSource.Factory(OkHttpNewPipeDownloader.defaultClient())
        .setUserAgent(OkHttpNewPipeDownloader.USER_AGENT)

    private var lastSkippedSegmentUuid: String? = null
    private var suggestionJob: Job? = null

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
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        TasteProfileSummary(emptyList(), emptyList(), 0),
    )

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

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _selectedPlaylist = MutableStateFlow<PlaylistEntity?>(null)
    val selectedPlaylist: StateFlow<PlaylistEntity?> = _selectedPlaylist.asStateFlow()

    private val _selectedPlaylistVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    val selectedPlaylistVideos: StateFlow<List<VideoItem>> = _selectedPlaylistVideos.asStateFlow()
    private var playlistVideosJob: Job? = null
    private var playerFlagsJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playerState.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                val q = _queueState.value
                when {
                    q.repeatMode == RepeatMode.ONE -> {
                        exoPlayer.seekTo(0L)
                        exoPlayer.playWhenReady = true
                    }
                    _playerState.value.isAudioMode && q.items.isNotEmpty() -> playNextInQueue()
                    settings.value.autoPlayNext -> {
                        val next = _playerState.value.details?.relatedVideos?.firstOrNull()
                        if (next != null) {
                            playVideo(next, expand = _playerState.value.isExpanded)
                        }
                    }
                }
            }
        }
    }

    init {
        exoPlayer.addListener(playerListener)

        // Periodic sync: progress bar, resume position, and per-category SponsorBlock handler
        viewModelScope.launch {
            while (isActive) {
                val state = _playerState.value
                val activeVideo = state.video
                val dur = exoPlayer.duration.takeIf { it > 0L } ?: 0L
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                if (activeVideo != null) {
                    val progress = if (dur > 0L) (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
                    var manualPrompt: SponsorSegment? = null

                    if (settings.value.sponsorBlockEnabled && state.sponsorSegments.isNotEmpty()) {
                        val hit = state.sponsorSegments.firstOrNull { pos in it.startMs..(it.endMs - 400L) }
                        if (hit != null) {
                            when (settings.value.actionForCategory(hit.category)) {
                                SponsorAction.AUTO_SKIP -> {
                                    if (exoPlayer.isPlaying && hit.uuid != lastSkippedSegmentUuid) {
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

                    _playerState.update {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            progress = progress,
                            pendingManualSkip = manualPrompt,
                        )
                    }

                    if (pos > 5000L && exoPlayer.isPlaying) {
                        repo.updateWatchPosition(activeVideo.id, pos)
                    }
                }
                delay(650L)
            }
        }

        loadHomeFeed("All")
        loadShortsFeed()
        loadMusicFeed("Trending")

        viewModelScope.launch {
            delay(2500L)
            if (settings.value.autoCheckUpdates) {
                checkForUpdates(silent = true)
            }
        }
    }

    // --- Feeds + DeArrow lazy enrichment + On-Device Recommendations ---

    fun loadHomeFeed(category: String = _homeState.value.selectedCategory) {
        viewModelScope.launch {
            _homeState.update { it.copy(selectedCategory = category, isLoading = true, errorMessage = null) }
            val queryCat = if (category == "For You") "All" else category
            val result = repo.getHomeFeed(queryCat)
            result.onSuccess { rawList ->
                val list = if (category == "For You") {
                    LocalRecommendationEngine.rankVideos(
                        candidates = rawList,
                        history = history.value,
                        likedVideos = likedVideos.value,
                        subscriptions = subscriptions.value,
                    )
                } else {
                    rawList
                }
                _homeState.update { it.copy(items = list, isLoading = false) }
                enrichDeArrowForFeed(list.take(12))
            }.onFailure { err ->
                _homeState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Network error") }
            }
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

    fun loadShortsFeed() {
        viewModelScope.launch {
            _shortsState.update { it.copy(isLoading = true, errorMessage = null) }
            repo.getShortsFeed().onSuccess { list ->
                _shortsState.update { it.copy(items = list, isLoading = false) }
            }.onFailure { err ->
                _shortsState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Network error") }
            }
        }
    }

    fun loadMusicFeed(mood: String = _musicState.value.selectedCategory) {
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
            val subs = subscriptions.value
            if (subs.isEmpty()) {
                _subsFeed.value = emptyList()
                return@launch
            }
            _subsLoading.value = true
            val aggregated = coroutineScope {
                subs.take(12).map { sub ->
                    async {
                        repo.getChannel(sub.channelUrl).getOrNull()?.videos?.take(5).orEmpty()
                    }
                }.awaitAll().flatten()
            }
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
            repo.recordSearchQuery(trimmed)
            _searchState.update {
                it.copy(query = trimmed, filter = filter, suggestions = emptyList(), isLoading = true, errorMessage = null)
            }
            val result = repo.search(
                query = trimmed,
                shortsOnly = filter == "Shorts",
                musicOnly = filter == "Music",
            )
            result.onSuccess { list ->
                _searchState.update { it.copy(results = list, isLoading = false) }
            }.onFailure { err ->
                _searchState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Search failed") }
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
    ) {
        startPlaybackService()
        lastSkippedSegmentUuid = null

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

        _playerState.update {
            PlayerState(
                video = video,
                isExpanded = expand && !audioOnly,
                isMusicExpanded = expand && audioOnly,
                isAudioMode = audioOnly,
                isLoading = true,
            )
        }
        observePlayerFlags(video)

        // Parallel SponsorBlock, RYD, DeArrow, and Lyrics (for audio mode)
        if (settings.value.sponsorBlockEnabled) {
            viewModelScope.launch {
                val segs = communityApis.getSponsorSegments(video.id)
                if (segs.isNotEmpty() && _playerState.value.video?.id == video.id) {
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
        if (audioOnly) {
            loadLyricsForTrack(video)
        }

        viewModelScope.launch {
            val savedPosMs = repo.getSavedPositionMs(video.id)
            repo.recordWatch(video)
            val engineToUse = overrideEngine ?: settings.value.streamEngine
            val res = repo.resolveStream(video.url, engineToUse)
            res.onSuccess { details ->
                val (primaryUrl, pairedAudioUrl) = details.bestPlaybackSource(
                    preferredHeight = settings.value.preferredQualityHeight,
                    audioOnly = audioOnly,
                )
                if (primaryUrl.isNullOrBlank()) {
                    _playerState.update {
                        it.copy(
                            details = details,
                            isLoading = false,
                            errorMessage = "No playable stream URL returned by ${details.resolvedBy.shortLabel}",
                        )
                    }
                    return@onSuccess
                }
                val enrichedVideo = video.copy(
                    title = details.title.ifBlank { video.title },
                    channelName = details.channelName.ifBlank { video.channelName },
                    channelUrl = details.channelUrl.ifBlank { video.channelUrl },
                    channelAvatarUrl = details.channelAvatarUrl ?: video.channelAvatarUrl,
                    thumbnailUrl = details.thumbnailUrl ?: video.thumbnailUrl,
                    durationSeconds = if (details.durationSeconds > 0L) details.durationSeconds else video.durationSeconds,
                )
                _playerState.update {
                    it.copy(
                        video = enrichedVideo,
                        details = details,
                        activeStreamUrl = primaryUrl,
                        activeAudioUrl = pairedAudioUrl,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
                observePlayerFlags(enrichedVideo)
                val durationMs = details.durationSeconds * 1000L
                val resumeMs = if (!audioOnly && savedPosMs > 5_000L && (durationMs <= 0L || savedPosMs < durationMs - 10_000L)) {
                    savedPosMs
                } else 0L
                startExoPlayback(
                    video = enrichedVideo,
                    videoOrAudioUrl = primaryUrl,
                    pairedAudioUrl = pairedAudioUrl,
                    subtitle = null,
                    seekToMs = resumeMs,
                )
                if (resumeMs > 0L) {
                    _toastMessage.value = "Resumed from ${Formatters.formatDuration(resumeMs / 1000L)}"
                }
            }.onFailure { err ->
                _playerState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Failed to extract stream",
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
        seekToMs: Long = 0L,
    ) {
        val metadata = MediaMetadata.Builder()
            .setTitle(video.title)
            .setArtist(video.channelName)
            .setArtworkUri(video.thumbnailUrl?.let(Uri::parse))
            .build()

        val mediaItemBuilder = MediaItem.Builder()
            .setUri(videoOrAudioUrl)
            .setMediaMetadata(metadata)

        if (subtitle != null) {
            val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(subtitle.url))
                .setMimeType(subtitle.mimeType)
                .setLanguage(subtitle.languageCode)
                .setLabel(subtitle.languageName)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            mediaItemBuilder.setSubtitleConfigurations(listOf(subConfig))
        }

        val primaryItem = mediaItemBuilder.build()

        if (!pairedAudioUrl.isNullOrBlank()) {
            val videoSource = ProgressiveMediaSource.Factory(okHttpDataSourceFactory)
                .createMediaSource(primaryItem)
            val audioSource = ProgressiveMediaSource.Factory(okHttpDataSourceFactory)
                .createMediaSource(MediaItem.fromUri(pairedAudioUrl))
            val merged = MergingMediaSource(videoSource, audioSource)
            exoPlayer.setMediaSource(merged)
        } else {
            val source = DefaultMediaSourceFactory(okHttpDataSourceFactory).createMediaSource(primaryItem)
            exoPlayer.setMediaSource(source)
        }

        exoPlayer.prepare()
        if (seekToMs > 0L) exoPlayer.seekTo(seekToMs)
        exoPlayer.playWhenReady = true
    }

    fun selectStreamQuality(videoOrAudioUrl: String, pairedAudioUrl: String? = null) {
        val video = _playerState.value.video ?: return
        val pos = exoPlayer.currentPosition
        _playerState.update { it.copy(activeStreamUrl = videoOrAudioUrl, activeAudioUrl = pairedAudioUrl) }
        startExoPlayback(video, videoOrAudioUrl, pairedAudioUrl, _playerState.value.activeSubtitle, seekToMs = pos)
    }

    fun selectSubtitle(subtitle: SubtitleOption?) {
        val state = _playerState.value
        val video = state.video ?: return
        val url = state.activeStreamUrl ?: return
        val pos = exoPlayer.currentPosition
        _playerState.update { it.copy(activeSubtitle = subtitle) }
        startExoPlayback(video, url, state.activeAudioUrl, subtitle, seekToMs = pos)
        _toastMessage.value = if (subtitle != null) "Captions: ${subtitle.languageName}" else "Captions off"
    }

    fun skipPendingSponsor() {
        val hit = _playerState.value.pendingManualSkip ?: return
        lastSkippedSegmentUuid = hit.uuid
        exoPlayer.seekTo(hit.endMs)
        _playerState.update { it.copy(pendingManualSkip = null) }
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs.coerceAtLeast(0L))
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
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _playerState.value = PlayerState()
    }

    private fun startPlaybackService() {
        runCatching {
            val intent = Intent(app, PlaybackService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                app.startService(intent)
            } else {
                app.startService(intent)
            }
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

    fun loadChannel(channelUrl: String) {
        viewModelScope.launch {
            _channelState.value = ChannelState(isLoading = true)
            launch {
                repo.observeIsSubscribed(channelUrl).collect { sub ->
                    _channelState.update { it.copy(isSubscribed = sub) }
                }
            }
            repo.getChannel(channelUrl).onSuccess { ch ->
                _channelState.update { it.copy(channel = ch, isLoading = false) }
            }.onFailure { err ->
                _channelState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Failed to load channel") }
            }
        }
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
        repo.enqueueDownload(
            video = video,
            mode = mode,
            qualityLabel = qualityLabel,
            engine = engine,
            embedSubtitles = embedSubs,
        )
        _downloadSheetVideo.value = null
        _toastMessage.value = "Download queued via ${if (engine == DownloadEngine.YTDLP) "yt-dlp" else "NewPipe"}"
    }

    fun cancelDownload(taskId: String) = repo.cancelDownload(taskId)
    fun deleteDownload(taskId: String) = repo.deleteDownload(taskId)

    fun handleIncomingTextOrUrl(text: String) {
        val id = Formatters.extractVideoId(text) ?: return
        val url = "https://www.youtube.com/watch?v=$id"
        playVideo(
            VideoItem(
                id = id,
                url = url,
                title = "Loading video…",
                channelName = "",
                thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
            ),
            expand = true,
        )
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

    // --- GitHub Release Update Checker ---

    fun checkForUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            updateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)
                .onSuccess { info ->
                    _latestRelease.value = info
                    if (!silent) {
                        _toastMessage.value = if (info.isUpdateAvailable) {
                            "Update available: ${info.tagName}"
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

    // --- Settings & yt-dlp updater ---

    fun setTheme(theme: ThemeOption) = viewModelScope.launch { settingsRepo.setTheme(theme) }
    fun setStreamEngine(engine: StreamEngine) = viewModelScope.launch { settingsRepo.setStreamEngine(engine) }
    fun setDownloadEngine(engine: DownloadEngine) = viewModelScope.launch { settingsRepo.setDownloadEngine(engine) }
    fun setPreferredQuality(height: Int) = viewModelScope.launch { settingsRepo.setPreferredQuality(height) }
    fun setEmbedSubtitles(enabled: Boolean) = viewModelScope.launch { settingsRepo.setEmbedSubtitles(enabled) }
    fun setBackgroundPlayback(enabled: Boolean) = viewModelScope.launch { settingsRepo.setBackgroundPlayback(enabled) }
    fun setAutoPlayNext(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoPlayNext(enabled) }
    fun setSponsorBlockEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setSponsorBlockEnabled(enabled) }
    fun setSponsorActionMode(action: SponsorAction) = viewModelScope.launch { settingsRepo.setSponsorActionMode(action) }
    fun setSponsorIntroAction(action: SponsorAction) = viewModelScope.launch { settingsRepo.setSponsorIntroAction(action) }
    fun setRydEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setRydEnabled(enabled) }
    fun setDeArrowEnabled(enabled: Boolean) = viewModelScope.launch {
        settingsRepo.setDeArrowEnabled(enabled)
        if (enabled) enrichDeArrowForFeed(_homeState.value.items.take(12))
    }
    fun setAutoCheckUpdates(enabled: Boolean) = viewModelScope.launch { settingsRepo.setAutoCheckUpdates(enabled) }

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
        exoPlayer.removeListener(playerListener)
        super.onCleared()
    }
}
