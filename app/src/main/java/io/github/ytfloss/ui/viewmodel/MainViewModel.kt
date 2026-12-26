package io.github.ytfloss.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import io.github.ytfloss.YtFlossApplication
import io.github.ytfloss.data.community.NewPipeSubscriptionCodec
import io.github.ytfloss.data.community.SponsorSegment
import io.github.ytfloss.data.db.PlaylistEntity
import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.extractor.MediaRepository
import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import io.github.ytfloss.data.model.ChannelItem
import io.github.ytfloss.data.model.CommentItem
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.DownloadMode
import io.github.ytfloss.data.model.DownloadTask
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.ThemeOption
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.data.preferences.UserSettings
import io.github.ytfloss.util.Formatters
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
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
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

data class PlayerState(
    val video: VideoItem? = null,
    val details: StreamDetails? = null,
    val activeStreamUrl: String? = null,
    val isExpanded: Boolean = false,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val comments: List<CommentItem> = emptyList(),
    val isLoadingComments: Boolean = false,
    val isLiked: Boolean = false,
    val isWatchLater: Boolean = false,
    val isSubscribed: Boolean = false,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val rydDislikeCount: Long = -1L,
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
    private var lastSkippedSegmentUuid: String? = null

    val exoPlayer: ExoPlayer = run {
        val dataSourceFactory = OkHttpDataSource.Factory(OkHttpNewPipeDownloader.defaultClient())
            .setUserAgent(OkHttpNewPipeDownloader.USER_AGENT)
        ExoPlayer.Builder(application)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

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

    private val _channelState = MutableStateFlow(ChannelState())
    val channelState: StateFlow<ChannelState> = _channelState.asStateFlow()

    private val _downloadSheetVideo = MutableStateFlow<VideoItem?>(null)
    val downloadSheetVideo: StateFlow<VideoItem?> = _downloadSheetVideo.asStateFlow()

    private val _ytDlpVersion = MutableStateFlow<String?>(null)
    val ytDlpVersion: StateFlow<String?> = _ytDlpVersion.asStateFlow()

    private val _ytDlpUpdateStatus = MutableStateFlow<String?>(null)
    val ytDlpUpdateStatus: StateFlow<String?> = _ytDlpUpdateStatus.asStateFlow()

    private val _isUpdatingYtDlp = MutableStateFlow(false)
    val isUpdatingYtDlp: StateFlow<Boolean> = _isUpdatingYtDlp.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _selectedPlaylist = MutableStateFlow<PlaylistEntity?>(null)
    val selectedPlaylist: StateFlow<PlaylistEntity?> = _selectedPlaylist.asStateFlow()

    private val _selectedPlaylistVideos = MutableStateFlow<List<VideoItem>>(emptyList())
    val selectedPlaylistVideos: StateFlow<List<VideoItem>> = _selectedPlaylistVideos.asStateFlow()
    private var playlistVideosJob: Job? = null

    private var playerFlagsJob: Job? = null

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _playerState.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && settings.value.autoPlayNext) {
                    val next = _playerState.value.details?.relatedVideos?.firstOrNull()
                    if (next != null) {
                        playVideo(next, expand = _playerState.value.isExpanded)
                    }
                }
            }
        })

        // Periodically sync progress bar, resume timestamp, and SponsorBlock auto-skip
        viewModelScope.launch {
            while (isActive) {
                val state = _playerState.value
                val activeVideo = state.video
                if (activeVideo != null && exoPlayer.duration > 0L) {
                    val pos = exoPlayer.currentPosition
                    val progress = (pos.toFloat() / exoPlayer.duration.toFloat()).coerceIn(0f, 1f)
                    _playerState.update { it.copy(progress = progress) }
                    if (pos > 5000L && exoPlayer.isPlaying) {
                        repo.updateWatchPosition(activeVideo.id, pos)
                    }
                    if (settings.value.sponsorBlockEnabled && exoPlayer.isPlaying && state.sponsorSegments.isNotEmpty()) {
                        val hit = state.sponsorSegments.firstOrNull { pos in it.startMs..(it.endMs - 400L) }
                        if (hit != null && hit.uuid != lastSkippedSegmentUuid) {
                            lastSkippedSegmentUuid = hit.uuid
                            exoPlayer.seekTo(hit.endMs)
                            _toastMessage.value = "SponsorBlock: skipped ${hit.label}"
                        }
                    }
                }
                delay(750L)
            }
        }

        loadHomeFeed("All")
        loadShortsFeed()
        loadMusicFeed("Trending")
    }

    // --- Feeds ---

    fun loadHomeFeed(category: String = _homeState.value.selectedCategory) {
        viewModelScope.launch {
            _homeState.update { it.copy(selectedCategory = category, isLoading = true, errorMessage = null) }
            val result = repo.getHomeFeed(category)
            result.onSuccess { list ->
                _homeState.update { it.copy(items = list, isLoading = false) }
            }.onFailure { err ->
                _homeState.update { it.copy(isLoading = false, errorMessage = err.message ?: "Network error") }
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
            val aggregated = mutableListOf<VideoItem>()
            subs.take(8).forEach { sub ->
                repo.getChannel(sub.channelUrl).onSuccess { ch ->
                    aggregated.addAll(ch.videos.take(5))
                }
            }
            _subsFeed.value = aggregated
            _subsLoading.value = false
        }
    }

    fun setSubsFilter(filter: String) {
        _subsFilter.value = filter
    }

    // --- Search ---

    fun updateSearchQuery(query: String) {
        _searchState.update { it.copy(query = query) }
    }

    fun updateSearchFilter(filter: String) {
        _searchState.update { it.copy(filter = filter) }
    }

    fun performSearch(query: String, filter: String = _searchState.value.filter) {
        if (query.isBlank()) return
        viewModelScope.launch {
            _searchState.update { it.copy(query = query, filter = filter, isLoading = true, errorMessage = null) }
            val result = repo.search(
                query = query,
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

    // --- Player ---

    fun playVideo(
        video: VideoItem,
        expand: Boolean = true,
        audioOnly: Boolean = false,
        overrideEngine: StreamEngine? = null,
    ) {
        lastSkippedSegmentUuid = null
        _playerState.update {
            PlayerState(
                video = video,
                isExpanded = expand,
                isLoading = true,
            )
        }
        observePlayerFlags(video)

        // Fetch SponsorBlock, Return YouTube Dislike, and DeArrow in parallel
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

        viewModelScope.launch {
            repo.recordWatch(video)
            val engineToUse = overrideEngine ?: settings.value.streamEngine
            val res = repo.resolveStream(video.url, engineToUse)
            res.onSuccess { details ->
                val url = details.bestStreamUrl(
                    preferredHeight = settings.value.preferredQualityHeight,
                    audioOnly = audioOnly,
                )
                if (url.isNullOrBlank()) {
                    _playerState.update {
                        it.copy(
                            details = details,
                            isLoading = false,
                            errorMessage = "No playable stream URL returned by ${details.resolvedBy.shortLabel}",
                        )
                    }
                    return@onSuccess
                }
                _playerState.update {
                    it.copy(
                        video = video.copy(
                            title = details.title.ifBlank { video.title },
                            channelName = details.channelName.ifBlank { video.channelName },
                            channelUrl = details.channelUrl.ifBlank { video.channelUrl },
                            channelAvatarUrl = details.channelAvatarUrl ?: video.channelAvatarUrl,
                            thumbnailUrl = details.thumbnailUrl ?: video.thumbnailUrl,
                            durationSeconds = if (details.durationSeconds > 0L) details.durationSeconds else video.durationSeconds,
                        ),
                        details = details,
                        activeStreamUrl = url,
                        isLoading = false,
                        errorMessage = null,
                    )
                }
                observePlayerFlags(video.copy(channelUrl = details.channelUrl.ifBlank { video.channelUrl }))
                startExoPlayback(url)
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

    private fun startExoPlayback(url: String) {
        exoPlayer.setMediaItem(MediaItem.fromUri(url))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    fun selectStreamUrl(url: String) {
        val pos = exoPlayer.currentPosition
        _playerState.update { it.copy(activeStreamUrl = url) }
        exoPlayer.setMediaItem(MediaItem.fromUri(url))
        exoPlayer.prepare()
        exoPlayer.seekTo(pos)
        exoPlayer.playWhenReady = true
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun expandPlayer() {
        _playerState.update { it.copy(isExpanded = true) }
    }

    fun collapsePlayer() {
        _playerState.update { it.copy(isExpanded = false) }
    }

    fun closePlayer() {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _playerState.value = PlayerState()
    }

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

    // --- Actions (Like, Save, Subscribe, Playlists, Downloads) ---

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
        _toastMessage.value = "Download started via ${if (engine == DownloadEngine.YTDLP) "yt-dlp" else "NewPipe"}"
    }

    fun cancelDownload(taskId: String) {
        repo.cancelDownload(taskId)
    }

    fun deleteDownload(taskId: String) {
        repo.deleteDownload(taskId)
    }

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
        viewModelScope.launch {
            repo.removeFromPlaylist(playlistId, videoId)
        }
    }

    // --- NewPipe subscription backup import/export ---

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

    fun exportNewPipeSubscriptionsJson(): String {
        return NewPipeSubscriptionCodec.exportToJson(subscriptions.value)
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
    fun setRydEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setRydEnabled(enabled) }
    fun setDeArrowEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepo.setDeArrowEnabled(enabled) }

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
        exoPlayer.release()
        super.onCleared()
    }
}
