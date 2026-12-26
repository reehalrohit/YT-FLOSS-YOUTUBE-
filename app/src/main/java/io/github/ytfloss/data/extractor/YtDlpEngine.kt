package io.github.ytfloss.data.extractor

import android.content.Context
import android.os.Environment
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import io.github.ytfloss.data.model.DownloadMode
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.StreamOption
import io.github.ytfloss.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class YtDlpEngine(private val context: Context) {

    @Volatile
    private var initialized = false

    @Volatile
    private var ffmpegReady = false

    @Synchronized
    fun ensureInitialized(): Result<Unit> {
        if (initialized) return Result.success(Unit)
        return runCatching {
            YoutubeDL.getInstance().init(context.applicationContext)
            initialized = true
            runCatching {
                FFmpeg.getInstance().init(context.applicationContext)
                ffmpegReady = true
            }
            Unit
        }
    }

    suspend fun getVersion(): String? = withContext(Dispatchers.IO) {
        ensureInitialized().getOrNull() ?: return@withContext null
        runCatching { YoutubeDL.getInstance().version(context.applicationContext) }.getOrNull()
    }

    suspend fun updateBinary(): Result<String> = withContext(Dispatchers.IO) {
        ensureInitialized().onFailure { return@withContext Result.failure(it) }
        runCatching {
            val status = YoutubeDL.getInstance().updateYoutubeDL(
                context.applicationContext,
                YoutubeDL.UpdateChannel.STABLE,
            )
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "yt-dlp updated to latest stable release"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp is already up to date"
                else -> "yt-dlp update status: ${status?.name ?: "unknown"}"
            }
        }
    }

    suspend fun getStreamDetails(url: String): StreamDetails = withContext(Dispatchers.IO) {
        ensureInitialized().getOrThrow()
        val info = YoutubeDL.getInstance().getInfo(url)
        val formats = info.formats.orEmpty()

        val videoOptions = formats
            .filter { it.url != null && it.vcodec != null && it.vcodec != "none" }
            .map { f ->
                val isVideoOnly = f.acodec == null || f.acodec == "none"
                val height = f.height
                val label = when {
                    height > 0 && isVideoOnly -> "${height}p (video only)"
                    height > 0 -> "${height}p"
                    else -> f.formatNote?.takeIf { it.isNotBlank() } ?: "Video"
                }
                StreamOption(
                    url = f.url.orEmpty(),
                    qualityLabel = label,
                    format = f.ext?.uppercase(Locale.ROOT) ?: "MP4",
                    height = height,
                    isVideoOnly = isVideoOnly,
                    isAudioOnly = false,
                    fileSizeBytes = f.fileSize,
                    sourceEngine = StreamEngine.YTDLP,
                )
            }
            .sortedByDescending { it.height }

        val audioOptions = formats
            .filter { it.url != null && (it.vcodec == null || it.vcodec == "none") && it.acodec != "none" }
            .map { f ->
                val kbps = f.abr.toInt()
                StreamOption(
                    url = f.url.orEmpty(),
                    qualityLabel = if (kbps > 0) "${kbps} kbps" else f.formatNote ?: "Audio",
                    format = f.ext?.uppercase(Locale.ROOT) ?: "M4A",
                    bitrateKbps = kbps,
                    isVideoOnly = false,
                    isAudioOnly = true,
                    fileSizeBytes = f.fileSize,
                    sourceEngine = StreamEngine.YTDLP,
                )
            }
            .sortedByDescending { it.bitrateKbps }

        StreamDetails(
            id = info.id ?: Formatters.extractVideoId(url).orEmpty(),
            url = url,
            title = info.title.orEmpty(),
            description = info.description.orEmpty(),
            channelName = info.uploader.orEmpty(),
            channelUrl = "",
            channelAvatarUrl = null,
            subscriberCount = -1L,
            thumbnailUrl = info.thumbnail,
            viewCount = info.viewCount?.toLongOrNull() ?: -1L,
            likeCount = info.likeCount?.toLongOrNull() ?: -1L,
            uploadedText = info.uploadDate.orEmpty(),
            durationSeconds = info.duration.toLong(),
            isLive = false,
            videoStreams = videoOptions,
            audioStreams = audioOptions,
            resolvedBy = StreamEngine.YTDLP,
        )
    }

    suspend fun download(
        processId: String,
        url: String,
        title: String,
        mode: DownloadMode,
        qualityLabel: String,
        embedSubtitles: Boolean,
        embedThumbnail: Boolean = true,
        channelName: String = "",
        customArgs: String = "",
        onProgress: (progress: Float, etaSeconds: Long) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        ensureInitialized().onFailure { return@withContext Result.failure(it) }
        runCatching {
            val outputDir = defaultDownloadDirectory()
            outputDir.mkdirs()

            val baseTitle = if (channelName.isNotBlank()) "$channelName - $title" else title
            val safeName = Formatters.sanitizeFileName(baseTitle)
            val template = File(outputDir, "$safeName.%(ext)s").absolutePath

            val request = YoutubeDLRequest(url)
            request.addOption("--no-mtime")
            request.addOption("--newline")
            request.addOption("-o", template)

            if (mode == DownloadMode.AUDIO) {
                if (ffmpegReady) {
                    request.addOption("-x")
                    val fmt = when {
                        qualityLabel.contains("MP3", ignoreCase = true) -> "mp3"
                        qualityLabel.contains("OPUS", ignoreCase = true) -> "opus"
                        else -> "m4a"
                    }
                    request.addOption("--audio-format", fmt)
                    request.addOption("--audio-quality", "0")
                    if (embedThumbnail) request.addOption("--embed-thumbnail")
                } else {
                    request.addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
                }
            } else {
                val maxHeight = qualityLabel.replace(Regex("[^0-9]"), "").toIntOrNull()
                val selector = when {
                    maxHeight != null && ffmpegReady ->
                        "bestvideo[height<=$maxHeight][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=$maxHeight]+bestaudio/best[height<=$maxHeight]/best"
                    maxHeight != null ->
                        "best[height<=$maxHeight][ext=mp4]/best[height<=$maxHeight]/best"
                    ffmpegReady ->
                        "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best"
                    else ->
                        "best[ext=mp4]/best"
                }
                request.addOption("-f", selector)
                if (ffmpegReady) {
                    request.addOption("--merge-output-format", "mp4")
                    if (embedThumbnail) request.addOption("--embed-thumbnail")
                }
                if (embedSubtitles && ffmpegReady) {
                    request.addOption("--write-auto-subs")
                    request.addOption("--sub-langs", "en.*")
                    request.addOption("--embed-subs")
                }
            }

            // Append power-user custom yt-dlp CLI flags
            io.github.ytfloss.data.model.UserControlHelpers.parseCustomArgs(customArgs).forEach { token ->
                request.addOption(token)
            }

            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, _ ->
                onProgress((progress / 100f).coerceIn(0f, 1f), etaInSeconds)
            }

            // Locate the most recently written output matching safeName
            outputDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith(safeName) }
                ?.maxByOrNull { it.lastModified() }
                ?.absolutePath
                ?: outputDir.absolutePath
        }
    }

    fun cancel(processId: String): Boolean {
        return runCatching {
            YoutubeDL.getInstance().destroyProcessById(processId)
        }.getOrDefault(false)
    }

    fun defaultDownloadDirectory(): File {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val dir = File(publicDownloads, "YTFloss")
        if (dir.exists() || dir.mkdirs()) return dir
        return File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "YTFloss")
    }
}
