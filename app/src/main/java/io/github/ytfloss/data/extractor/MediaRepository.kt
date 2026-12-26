package io.github.ytfloss.data.extractor

import android.content.Context
import io.github.ytfloss.data.community.BackupHistoryItem
import io.github.ytfloss.data.community.BackupPlaylist
import io.github.ytfloss.data.community.BackupSavedVideo
import io.github.ytfloss.data.community.BackupSubscription
import io.github.ytfloss.data.community.FullBackupCodec
import io.github.ytfloss.data.community.FullBackupPayload
import io.github.ytfloss.data.db.AppDatabase
import io.github.ytfloss.data.db.DownloadEntity
import io.github.ytfloss.data.db.PlaylistEntity
import io.github.ytfloss.data.db.PlaylistItemEntity
import io.github.ytfloss.data.db.SavedVideoEntity
import io.github.ytfloss.data.db.SearchHistoryEntity
import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.db.WatchHistoryEntity
import io.github.ytfloss.data.download.DownloadWorker
import io.github.ytfloss.data.model.ChannelItem
import io.github.ytfloss.data.model.CommentItem
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.DownloadMode
import io.github.ytfloss.data.model.DownloadStatus
import io.github.ytfloss.data.model.DownloadTask
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class MediaRepository(
    private val context: Context,
    val newPipeEngine: NewPipeEngine,
    val ytDlpEngine: YtDlpEngine,
    private val database: AppDatabase,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val subscriptionsSnapshot: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private data class CachedStream(
        val details: StreamDetails,
        val fetchedAtMs: Long,
    )

    // Short TTL in-memory cache for VOD stream URLs (live streams are never cached so manifests stay fresh)
    private val streamCache = ConcurrentHashMap<String, CachedStream>()

    init {
        scope.launch {
            database.subscriptionDao().observeAll().collect { subs ->
                subscriptionsSnapshot.clear()
                subscriptionsSnapshot.addAll(subs.map { it.channelUrl })
            }
        }
    }

    fun clearStreamCache() {
        streamCache.clear()
    }

    // --- Feeds, Search, Suggestions, Channels, Comments ---

    suspend fun getHomeFeed(category: String = "All"): Result<List<VideoItem>> = runCatching {
        newPipeEngine.getTrendingFeed(category)
    }

    suspend fun search(
        query: String,
        shortsOnly: Boolean = false,
        musicOnly: Boolean = false,
        liveOnly: Boolean = false,
    ): Result<List<VideoItem>> = runCatching {
        newPipeEngine.search(query, shortsOnly = shortsOnly, musicOnly = musicOnly, liveOnly = liveOnly)
    }

    suspend fun searchPaged(
        query: String,
        shortsOnly: Boolean = false,
        musicOnly: Boolean = false,
        liveOnly: Boolean = false,
        page: org.schabi.newpipe.extractor.Page? = null,
    ): Result<PagedVideoResult> = runCatching {
        newPipeEngine.searchPaged(query, shortsOnly = shortsOnly, musicOnly = musicOnly, liveOnly = liveOnly, page = page)
    }

    suspend fun getPlaylistVideos(playlistUrl: String): Result<Pair<String, List<VideoItem>>> = runCatching {
        newPipeEngine.getPlaylistVideos(playlistUrl)
    }

    suspend fun getSearchSuggestions(query: String): List<String> =
        newPipeEngine.getSearchSuggestions(query)

    suspend fun getShortsFeed(): Result<List<VideoItem>> = runCatching {
        newPipeEngine.search("trending viral", shortsOnly = true).ifEmpty {
            newPipeEngine.getTrendingFeed("All").filter { it.isShort }
        }
    }

    suspend fun getMusicFeed(query: String = "top hits 2026"): Result<List<VideoItem>> = runCatching {
        newPipeEngine.search(query, musicOnly = true)
    }

    suspend fun getComments(videoUrl: String): Result<List<CommentItem>> = runCatching {
        newPipeEngine.getComments(videoUrl)
    }

    suspend fun getChannel(channelUrl: String, tabFilter: String = "Videos"): Result<ChannelItem> = runCatching {
        newPipeEngine.getChannel(channelUrl, tabFilter = tabFilter)
    }

    // --- Dual-engine stream resolution (NewPipe <-> yt-dlp automatic fallback) ---

    suspend fun resolveStream(
        url: String,
        preferredEngine: StreamEngine,
        bypassCache: Boolean = false,
    ): Result<StreamDetails> {
        val cacheKey = "${preferredEngine.name}|$url"
        if (!bypassCache) {
            val cached = streamCache[cacheKey]
            if (cached != null && !cached.details.isLive &&
                (System.currentTimeMillis() - cached.fetchedAtMs) < STREAM_CACHE_TTL_MS
            ) {
                return Result.success(cached.details)
            }
        }
        return resolveWithFallback(
            preferredEngine = preferredEngine,
            fetchNewPipe = { newPipeEngine.getStreamDetails(url) },
            fetchYtDlp = { ytDlpEngine.getStreamDetails(url) },
        ).onSuccess { details ->
            if (!details.isLive && details.hasPlayableStream) {
                if (streamCache.size >= MAX_STREAM_CACHE_ENTRIES) {
                    val oldest = streamCache.entries.minByOrNull { it.value.fetchedAtMs }?.key
                    if (oldest != null) streamCache.remove(oldest)
                }
                streamCache[cacheKey] = CachedStream(details, System.currentTimeMillis())
            }
        }
    }

    // --- Search History ---

    fun observeSearchHistory(): Flow<List<String>> =
        database.searchHistoryDao().observeRecent().map { rows -> rows.map { it.query } }

    suspend fun recordSearchQuery(query: String) {
        val trimmed = query.trim()
        if (trimmed.isNotBlank()) {
            database.searchHistoryDao().upsert(SearchHistoryEntity(query = trimmed))
        }
    }

    suspend fun deleteSearchQuery(query: String) {
        database.searchHistoryDao().delete(query)
    }

    suspend fun clearSearchHistory() {
        database.searchHistoryDao().clearAll()
    }

    // --- Resilient WorkManager Foreground Downloads ---

    fun observeDownloads(): Flow<List<DownloadTask>> =
        database.downloadDao().observeAll().map { list -> list.map { it.toModel() } }

    fun observeDownloadsCount(): Flow<Int> = database.downloadDao().observeCount()

    fun enqueueDownload(
        video: VideoItem,
        mode: DownloadMode,
        qualityLabel: String,
        engine: DownloadEngine,
        embedSubtitles: Boolean,
        embedThumbnail: Boolean = true,
        includeChannelName: Boolean = false,
        customArgs: String = "",
    ): String {
        val taskId = UUID.randomUUID().toString()
        val entity = DownloadEntity(
            id = taskId,
            videoId = video.id,
            url = video.url,
            title = video.title,
            channelName = video.channelName,
            thumbnailUrl = video.thumbnailUrl,
            mode = mode.name,
            qualityLabel = qualityLabel,
            engine = engine.name,
            status = DownloadStatus.QUEUED.name,
            progress = 0f,
            etaSeconds = -1L,
        )
        scope.launch {
            database.downloadDao().upsert(entity)
        }
        DownloadWorker.enqueue(
            context = context,
            taskId = taskId,
            url = video.url,
            title = video.title,
            mode = mode,
            qualityLabel = qualityLabel,
            engine = engine,
            embedSubs = embedSubtitles,
            embedThumb = embedThumbnail,
            channelName = if (includeChannelName) video.channelName else "",
            customArgs = customArgs,
        )
        return taskId
    }

    fun cancelDownload(taskId: String) {
        ytDlpEngine.cancel(taskId)
        DownloadWorker.cancel(context, taskId)
        scope.launch {
            database.downloadDao().updateState(
                id = taskId,
                status = DownloadStatus.CANCELLED.name,
                progress = 0f,
                etaSeconds = -1L,
                outputPath = null,
                errorMessage = null,
            )
        }
    }

    fun deleteDownload(taskId: String) {
        scope.launch {
            database.downloadDao().deleteById(taskId)
        }
    }

    // --- History & Resume Position ---

    fun observeHistory(): Flow<List<VideoItem>> =
        database.watchHistoryDao().observeAll().map { rows ->
            rows.map {
                VideoItem(
                    id = it.videoId,
                    url = it.url,
                    title = it.title,
                    channelName = it.channelName,
                    channelUrl = it.channelUrl,
                    channelAvatarUrl = it.channelAvatarUrl,
                    thumbnailUrl = it.thumbnailUrl,
                    durationSeconds = it.durationSeconds,
                    viewCount = it.viewCount,
                    uploadedText = it.uploadedText,
                    isMusic = it.isMusic,
                )
            }
        }

    fun observeContinueWatching(): Flow<List<Pair<VideoItem, Long>>> =
        database.watchHistoryDao().observeContinueWatching().map { rows ->
            rows.map {
                VideoItem(
                    id = it.videoId,
                    url = it.url,
                    title = it.title,
                    channelName = it.channelName,
                    channelUrl = it.channelUrl,
                    channelAvatarUrl = it.channelAvatarUrl,
                    thumbnailUrl = it.thumbnailUrl,
                    durationSeconds = it.durationSeconds,
                    viewCount = it.viewCount,
                    uploadedText = it.uploadedText,
                    isMusic = it.isMusic,
                ) to it.positionMs
            }
        }

    fun observeHistoryCount(): Flow<Int> = database.watchHistoryDao().observeCount()

    suspend fun getSavedPositionMs(videoId: String): Long {
        return database.watchHistoryDao().getById(videoId)?.positionMs ?: 0L
    }

    suspend fun recordWatch(video: VideoItem, positionMs: Long = 0L) {
        val existing = database.watchHistoryDao().getById(video.id)
        database.watchHistoryDao().upsert(
            WatchHistoryEntity(
                videoId = video.id,
                url = video.url,
                title = video.title,
                channelName = video.channelName,
                channelUrl = video.channelUrl,
                channelAvatarUrl = video.channelAvatarUrl,
                thumbnailUrl = video.thumbnailUrl,
                durationSeconds = video.durationSeconds,
                viewCount = video.viewCount,
                uploadedText = video.uploadedText,
                positionMs = if (positionMs > 0L) positionMs else (existing?.positionMs ?: 0L),
                isMusic = video.isMusic,
                watchedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun updateWatchPosition(videoId: String, positionMs: Long) {
        database.watchHistoryDao().updatePosition(videoId, positionMs)
    }

    suspend fun removeFromContinueWatching(videoId: String) {
        database.watchHistoryDao().updatePosition(videoId, 0L)
    }

    suspend fun clearHistory() {
        database.watchHistoryDao().clearAll()
    }

    // --- Subscriptions ---

    fun observeSubscriptions(): Flow<List<SubscriptionEntity>> = database.subscriptionDao().observeAll()

    fun observeIsSubscribed(channelUrl: String): Flow<Boolean> =
        database.subscriptionDao().observeIsSubscribed(channelUrl)

    suspend fun toggleSubscription(channelUrl: String, name: String, avatarUrl: String?, subscriberCount: Long) {
        if (channelUrl.isBlank()) return
        val current = subscriptionsSnapshot.contains(channelUrl)
        if (current) {
            database.subscriptionDao().delete(channelUrl)
            subscriptionsSnapshot.remove(channelUrl)
        } else {
            database.subscriptionDao().upsert(
                SubscriptionEntity(
                    channelUrl = channelUrl,
                    name = name,
                    avatarUrl = avatarUrl,
                    subscriberCount = subscriberCount,
                ),
            )
            subscriptionsSnapshot.add(channelUrl)
        }
    }

    suspend fun importSubscriptions(items: List<SubscriptionEntity>): Int {
        items.forEach { sub ->
            database.subscriptionDao().upsert(sub)
            subscriptionsSnapshot.add(sub.channelUrl)
        }
        return items.size
    }

    // --- Saved buckets ---

    fun observeBucket(bucket: String): Flow<List<VideoItem>> =
        database.savedVideoDao().observeBucket(bucket).map { rows ->
            rows.map {
                VideoItem(
                    id = it.videoId,
                    url = it.url,
                    title = it.title,
                    channelName = it.channelName,
                    channelUrl = it.channelUrl,
                    channelAvatarUrl = it.channelAvatarUrl,
                    thumbnailUrl = it.thumbnailUrl,
                    durationSeconds = it.durationSeconds,
                    viewCount = it.viewCount,
                    uploadedText = it.uploadedText,
                    isShort = bucket == BUCKET_SAVED_SHORT,
                    isMusic = bucket == BUCKET_LIKED_MUSIC,
                )
            }
        }

    fun observeBucketCount(bucket: String): Flow<Int> = database.savedVideoDao().observeBucketCount(bucket)

    fun observeIsSaved(videoId: String, bucket: String): Flow<Boolean> =
        database.savedVideoDao().observeIsSaved(videoId, bucket)

    suspend fun toggleSaved(video: VideoItem, bucket: String): Boolean {
        val existing = database.savedVideoDao().find(video.id, bucket)
        return if (existing != null) {
            database.savedVideoDao().delete(video.id, bucket)
            false
        } else {
            database.savedVideoDao().insert(
                SavedVideoEntity(
                    videoId = video.id,
                    bucket = bucket,
                    url = video.url,
                    title = video.title,
                    channelName = video.channelName,
                    channelUrl = video.channelUrl,
                    channelAvatarUrl = video.channelAvatarUrl,
                    thumbnailUrl = video.thumbnailUrl,
                    durationSeconds = video.durationSeconds,
                    viewCount = video.viewCount,
                    uploadedText = video.uploadedText,
                ),
            )
            true
        }
    }

    // --- Playlists ---

    fun observePlaylists(): Flow<List<PlaylistEntity>> = database.playlistDao().observePlaylists()
    fun observePlaylistCount(): Flow<Int> = database.playlistDao().observePlaylistCount()

    fun observePlaylistVideos(playlistId: Long): Flow<List<VideoItem>> =
        database.playlistDao().observeItems(playlistId).map { rows ->
            rows.map {
                VideoItem(
                    id = it.videoId,
                    url = it.url,
                    title = it.title,
                    channelName = it.channelName,
                    channelUrl = it.channelUrl,
                    thumbnailUrl = it.thumbnailUrl,
                    durationSeconds = it.durationSeconds,
                    viewCount = it.viewCount,
                )
            }
        }

    suspend fun createPlaylist(name: String, description: String = ""): Long {
        return database.playlistDao().createPlaylist(PlaylistEntity(name = name, description = description))
    }

    suspend fun deletePlaylist(playlistId: Long) {
        database.playlistDao().deletePlaylist(playlistId)
    }

    suspend fun addToPlaylist(playlistId: Long, video: VideoItem) {
        database.playlistDao().addItem(
            PlaylistItemEntity(
                playlistId = playlistId,
                videoId = video.id,
                url = video.url,
                title = video.title,
                channelName = video.channelName,
                channelUrl = video.channelUrl,
                thumbnailUrl = video.thumbnailUrl,
                durationSeconds = video.durationSeconds,
                viewCount = video.viewCount,
            ),
        )
    }

    suspend fun removeFromPlaylist(playlistId: Long, videoId: String) {
        database.playlistDao().removeItem(playlistId, videoId)
    }

    // --- Non-destructive YouTube Account Sync merges ---

    suspend fun syncSubscribedChannels(channels: List<SubscriptionEntity>): Int {
        if (channels.isEmpty()) return 0
        var added = 0
        channels.forEach { ch ->
            if (!subscriptionsSnapshot.contains(ch.channelUrl)) {
                database.subscriptionDao().upsert(ch)
                subscriptionsSnapshot.add(ch.channelUrl)
                added++
            }
        }
        return added
    }

    suspend fun syncAccountHistory(items: List<VideoItem>): Int {
        if (items.isEmpty()) return 0
        val baseTime = System.currentTimeMillis()
        var merged = 0
        items.forEachIndexed { idx, video ->
            val existing = database.watchHistoryDao().getById(video.id)
            if (existing == null) {
                database.watchHistoryDao().upsert(
                    WatchHistoryEntity(
                        videoId = video.id,
                        url = video.url,
                        title = video.title,
                        channelName = video.channelName,
                        channelUrl = video.channelUrl,
                        channelAvatarUrl = video.channelAvatarUrl,
                        thumbnailUrl = video.thumbnailUrl,
                        durationSeconds = video.durationSeconds,
                        viewCount = video.viewCount,
                        uploadedText = video.uploadedText,
                        positionMs = 0L,
                        isMusic = video.isMusic,
                        watchedAt = baseTime - idx * 1000L,
                    ),
                )
                merged++
            }
        }
        return merged
    }

    suspend fun syncSavedBucket(bucket: String, items: List<VideoItem>): Int {
        if (items.isEmpty()) return 0
        var added = 0
        items.forEach { video ->
            if (database.savedVideoDao().find(video.id, bucket) == null) {
                database.savedVideoDao().insert(
                    SavedVideoEntity(
                        videoId = video.id,
                        bucket = bucket,
                        url = video.url,
                        title = video.title,
                        channelName = video.channelName,
                        channelUrl = video.channelUrl,
                        channelAvatarUrl = video.channelAvatarUrl,
                        thumbnailUrl = video.thumbnailUrl,
                        durationSeconds = video.durationSeconds,
                        viewCount = video.viewCount,
                        uploadedText = video.uploadedText,
                    ),
                )
                added++
            }
        }
        return added
    }

    suspend fun syncAccountPlaylist(name: String, items: List<VideoItem>): Int {
        val cleanName = name.trim()
        if (cleanName.isBlank() || items.isEmpty()) return 0
        val existingPlaylist = database.playlistDao().getPlaylistsSnapshot()
            .firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
        val playlistId = existingPlaylist?.id
            ?: database.playlistDao().createPlaylist(
                PlaylistEntity(name = cleanName, description = "Synced from YouTube"),
            )
        val existingIds = database.playlistDao().getItemsSnapshot(playlistId)
            .map { it.videoId }
            .toHashSet()
        var added = 0
        items.forEach { video ->
            if (existingIds.add(video.id)) {
                database.playlistDao().addItem(
                    PlaylistItemEntity(
                        playlistId = playlistId,
                        videoId = video.id,
                        url = video.url,
                        title = video.title,
                        channelName = video.channelName,
                        channelUrl = video.channelUrl,
                        thumbnailUrl = video.thumbnailUrl,
                        durationSeconds = video.durationSeconds,
                        viewCount = video.viewCount,
                    ),
                )
                added++
            }
        }
        return added
    }

    // --- Full local backup export/import ---

    suspend fun exportFullBackupJson(): String {
        val subs = database.subscriptionDao().getAllSnapshot().map {
            BackupSubscription(it.channelUrl, it.name, it.avatarUrl, it.subscriberCount)
        }
        val hist = database.watchHistoryDao().getAllSnapshot().map {
            BackupHistoryItem(
                videoId = it.videoId,
                url = it.url,
                title = it.title,
                channelName = it.channelName,
                channelUrl = it.channelUrl,
                channelAvatarUrl = it.channelAvatarUrl,
                thumbnailUrl = it.thumbnailUrl,
                durationSeconds = it.durationSeconds,
                viewCount = it.viewCount,
                uploadedText = it.uploadedText,
                positionMs = it.positionMs,
                isMusic = it.isMusic,
                watchedAt = it.watchedAt,
            )
        }
        val saved = database.savedVideoDao().getAllSnapshot().map {
            BackupSavedVideo(
                videoId = it.videoId,
                bucket = it.bucket,
                url = it.url,
                title = it.title,
                channelName = it.channelName,
                channelUrl = it.channelUrl,
                channelAvatarUrl = it.channelAvatarUrl,
                thumbnailUrl = it.thumbnailUrl,
                durationSeconds = it.durationSeconds,
                viewCount = it.viewCount,
                uploadedText = it.uploadedText,
            )
        }
        val playlists = database.playlistDao().getPlaylistsSnapshot().map { pl ->
            val items = database.playlistDao().getItemsSnapshot(pl.id).map {
                BackupSavedVideo(
                    videoId = it.videoId,
                    bucket = "playlist",
                    url = it.url,
                    title = it.title,
                    channelName = it.channelName,
                    channelUrl = it.channelUrl,
                    thumbnailUrl = it.thumbnailUrl,
                    durationSeconds = it.durationSeconds,
                    viewCount = it.viewCount,
                )
            }
            BackupPlaylist(pl.name, pl.description, items)
        }
        return FullBackupCodec.encode(
            FullBackupPayload(
                subscriptions = subs,
                savedVideos = saved,
                history = hist,
                playlists = playlists,
            ),
        )
    }

    suspend fun importFullBackupJson(rawJson: String): Result<String> = runCatching {
        val payload = FullBackupCodec.decode(rawJson).getOrThrow()
        val (subs, hist, saved) = FullBackupCodec.toEntities(payload)
        importSubscriptions(subs)
        hist.forEach { database.watchHistoryDao().upsert(it) }
        saved.forEach { database.savedVideoDao().insert(it) }
        payload.playlists.forEach { pl ->
            val newId = database.playlistDao().createPlaylist(PlaylistEntity(name = pl.name, description = pl.description))
            pl.items.forEach { item ->
                database.playlistDao().addItem(
                    PlaylistItemEntity(
                        playlistId = newId,
                        videoId = item.videoId,
                        url = item.url,
                        title = item.title,
                        channelName = item.channelName,
                        channelUrl = item.channelUrl,
                        thumbnailUrl = item.thumbnailUrl,
                        durationSeconds = item.durationSeconds,
                        viewCount = item.viewCount,
                    ),
                )
            }
        }
        "Restored ${subs.size} subs, ${hist.size} history, ${saved.size} saved & ${payload.playlists.size} playlists"
    }

    private fun DownloadEntity.toModel() = DownloadTask(
        id = id,
        videoId = videoId,
        url = url,
        title = title,
        channelName = channelName,
        thumbnailUrl = thumbnailUrl,
        mode = runCatching { DownloadMode.valueOf(mode) }.getOrDefault(DownloadMode.VIDEO),
        qualityLabel = qualityLabel,
        engine = runCatching { DownloadEngine.valueOf(engine) }.getOrDefault(DownloadEngine.YTDLP),
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED),
        progress = progress,
        etaSeconds = etaSeconds,
        outputPath = outputPath,
        errorMessage = errorMessage,
        createdAt = createdAt,
    )

    companion object {
        const val BUCKET_WATCH_LATER = "watch_later"
        const val BUCKET_LIKED_VIDEO = "liked_video"
        const val BUCKET_LIKED_MUSIC = "liked_music"
        const val BUCKET_SAVED_SHORT = "saved_short"
        private const val STREAM_CACHE_TTL_MS = 5 * 60_000L
        private const val MAX_STREAM_CACHE_ENTRIES = 32

        /**
         * Pure testable dual-engine fallback resolver.
         */
        suspend fun resolveWithFallback(
            preferredEngine: StreamEngine,
            fetchNewPipe: suspend () -> StreamDetails,
            fetchYtDlp: suspend () -> StreamDetails,
        ): Result<StreamDetails> = when (preferredEngine) {
            StreamEngine.NEWPIPE -> runCatching { fetchNewPipe() }
            StreamEngine.YTDLP -> {
                val ytResult = runCatching { fetchYtDlp() }
                if (ytResult.isSuccess && ytResult.getOrNull()?.hasPlayableStream == true) {
                    ytResult
                } else {
                    val npResult = runCatching { fetchNewPipe() }
                    if (npResult.isSuccess && npResult.getOrNull()?.hasPlayableStream == true) npResult else ytResult
                }
            }
            StreamEngine.AUTO -> {
                val npResult = runCatching { fetchNewPipe() }
                val npPlayable = npResult.getOrNull()?.hasPlayableStream == true
                if (npPlayable) npResult
                else {
                    val ytResult = runCatching { fetchYtDlp() }
                    if (ytResult.isSuccess && ytResult.getOrNull()?.hasPlayableStream == true) ytResult else npResult
                }
            }
        }
    }
}
