package io.github.ytfloss.data.extractor

import android.content.Context
import android.os.Environment
import io.github.ytfloss.data.db.AppDatabase
import io.github.ytfloss.data.db.DownloadEntity
import io.github.ytfloss.data.db.PlaylistEntity
import io.github.ytfloss.data.db.PlaylistItemEntity
import io.github.ytfloss.data.db.SavedVideoEntity
import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.db.WatchHistoryEntity
import io.github.ytfloss.data.model.ChannelItem
import io.github.ytfloss.data.model.CommentItem
import io.github.ytfloss.data.model.DownloadEngine
import io.github.ytfloss.data.model.DownloadMode
import io.github.ytfloss.data.model.DownloadStatus
import io.github.ytfloss.data.model.DownloadTask
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class MediaRepository(
    private val context: Context,
    val newPipeEngine: NewPipeEngine,
    val ytDlpEngine: YtDlpEngine,
    private val database: AppDatabase,
    private val okHttpClient: OkHttpClient = OkHttpNewPipeDownloader.defaultClient(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeDownloadJobs = ConcurrentHashMap<String, Job>()

    // --- Feeds, Search, Channels, Comments ---

    suspend fun getHomeFeed(category: String = "All"): Result<List<VideoItem>> = runCatching {
        newPipeEngine.getTrendingFeed(category)
    }

    suspend fun search(query: String, shortsOnly: Boolean = false, musicOnly: Boolean = false): Result<List<VideoItem>> =
        runCatching {
            newPipeEngine.search(query, shortsOnly = shortsOnly, musicOnly = musicOnly)
        }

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

    suspend fun getChannel(channelUrl: String): Result<ChannelItem> = runCatching {
        newPipeEngine.getChannel(channelUrl)
    }

    // --- Dual-engine stream resolution (NewPipe <-> yt-dlp automatic fallback) ---

    suspend fun resolveStream(url: String, preferredEngine: StreamEngine): Result<StreamDetails> {
        return when (preferredEngine) {
            StreamEngine.NEWPIPE -> runCatching { newPipeEngine.getStreamDetails(url) }
            StreamEngine.YTDLP -> {
                val ytResult = runCatching { ytDlpEngine.getStreamDetails(url) }
                if (ytResult.isSuccess) ytResult
                else runCatching { newPipeEngine.getStreamDetails(url) }
            }
            StreamEngine.AUTO -> {
                val npResult = runCatching { newPipeEngine.getStreamDetails(url) }
                if (npResult.isSuccess && (npResult.getOrNull()?.videoStreams?.isNotEmpty() == true || npResult.getOrNull()?.hlsUrl != null)) {
                    npResult
                } else {
                    val ytResult = runCatching { ytDlpEngine.getStreamDetails(url) }
                    if (ytResult.isSuccess) ytResult else npResult
                }
            }
        }
    }

    // --- Downloads (yt-dlp + FFmpeg OR NewPipe direct HTTP) ---

    fun observeDownloads(): Flow<List<DownloadTask>> =
        database.downloadDao().observeAll().map { list -> list.map { it.toModel() } }

    fun observeDownloadsCount(): Flow<Int> = database.downloadDao().observeCount()

    fun enqueueDownload(
        video: VideoItem,
        mode: DownloadMode,
        qualityLabel: String,
        engine: DownloadEngine,
        embedSubtitles: Boolean,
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

        val job = scope.launch {
            database.downloadDao().upsert(entity)
            database.downloadDao().updateState(
                id = taskId,
                status = DownloadStatus.RUNNING.name,
                progress = 0.02f,
                etaSeconds = -1L,
                outputPath = null,
                errorMessage = null,
            )
            try {
                val result = when (engine) {
                    DownloadEngine.YTDLP -> ytDlpEngine.download(
                        processId = taskId,
                        url = video.url,
                        title = video.title,
                        mode = mode,
                        qualityLabel = qualityLabel,
                        embedSubtitles = embedSubtitles,
                    ) { progress, eta ->
                        scope.launch {
                            database.downloadDao().updateState(
                                id = taskId,
                                status = DownloadStatus.RUNNING.name,
                                progress = progress,
                                etaSeconds = eta,
                                outputPath = null,
                                errorMessage = null,
                            )
                        }
                    }

                    DownloadEngine.NEWPIPE -> downloadViaNewPipe(
                        video = video,
                        mode = mode,
                        qualityLabel = qualityLabel,
                    ) { progress ->
                        scope.launch {
                            database.downloadDao().updateState(
                                id = taskId,
                                status = DownloadStatus.RUNNING.name,
                                progress = progress,
                                etaSeconds = -1L,
                                outputPath = null,
                                errorMessage = null,
                            )
                        }
                    }
                }

                result.onSuccess { path ->
                    database.downloadDao().updateState(
                        id = taskId,
                        status = DownloadStatus.COMPLETED.name,
                        progress = 1f,
                        etaSeconds = 0L,
                        outputPath = path,
                        errorMessage = null,
                    )
                }.onFailure { err ->
                    database.downloadDao().updateState(
                        id = taskId,
                        status = DownloadStatus.FAILED.name,
                        progress = 0f,
                        etaSeconds = -1L,
                        outputPath = null,
                        errorMessage = err.message ?: "Download failed",
                    )
                }
            } catch (_: CancellationException) {
                database.downloadDao().updateState(
                    id = taskId,
                    status = DownloadStatus.CANCELLED.name,
                    progress = 0f,
                    etaSeconds = -1L,
                    outputPath = null,
                    errorMessage = null,
                )
            } finally {
                activeDownloadJobs.remove(taskId)
            }
        }
        activeDownloadJobs[taskId] = job
        return taskId
    }

    fun cancelDownload(taskId: String) {
        ytDlpEngine.cancel(taskId)
        activeDownloadJobs[taskId]?.cancel()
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

    private suspend fun downloadViaNewPipe(
        video: VideoItem,
        mode: DownloadMode,
        qualityLabel: String,
        onProgress: (Float) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val details = newPipeEngine.getStreamDetails(video.url)
            val maxHeight = qualityLabel.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 720
            val stream = if (mode == DownloadMode.AUDIO) {
                details.audioStreams.maxByOrNull { it.bitrateKbps }
                    ?: error("No audio stream found by NewPipe")
            } else {
                val muxed = details.videoStreams.filter { !it.isVideoOnly }
                muxed.filter { it.height in 1..maxHeight }.maxByOrNull { it.height }
                    ?: muxed.maxByOrNull { it.height }
                    ?: error("No muxed video stream found; try yt-dlp + FFmpeg for adaptive HD merging")
            }

            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "YTFloss",
            ).apply { if (!exists() && !mkdirs()) error("Cannot create Downloads/YTFloss folder") }

            val ext = stream.format.lowercase().ifBlank { if (mode == DownloadMode.AUDIO) "m4a" else "mp4" }
            val outFile = File(dir, "${Formatters.sanitizeFileName(video.title)}.$ext")

            val req = Request.Builder()
                .url(stream.url)
                .header("User-Agent", OkHttpNewPipeDownloader.USER_AGENT)
                .build()

            okHttpClient.newCall(req).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body ?: error("Empty response body")
                val total = body.contentLength()
                var downloaded = 0L
                var lastReport = 0L
                body.byteStream().use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var read: Int
                        while (input.read(buffer).also { read = it } != -1) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0 && (downloaded - lastReport > 128 * 1024 || downloaded == total)) {
                                lastReport = downloaded
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            outFile.absolutePath
        }
    }

    // --- History ---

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
        subscriptionToggleInternal(channelUrl, name, avatarUrl, subscriberCount)
    }

    private suspend fun subscriptionToggleInternal(
        channelUrl: String,
        name: String,
        avatarUrl: String?,
        subscriberCount: Long,
    ) {
        // Check via snapshot flow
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

    private val subscriptionsSnapshot: MutableSet<String> = ConcurrentHashMap.newKeySet()

    init {
        scope.launch {
            database.subscriptionDao().observeAll().collect { subs ->
                subscriptionsSnapshot.clear()
                subscriptionsSnapshot.addAll(subs.map { it.channelUrl })
            }
        }
    }

    // --- Saved buckets (watch_later, liked_video, liked_music, saved_short) ---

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

    suspend fun importSubscriptions(items: List<SubscriptionEntity>): Int {
        items.forEach { sub ->
            database.subscriptionDao().upsert(sub)
            subscriptionsSnapshot.add(sub.channelUrl)
        }
        return items.size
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
    }
}
