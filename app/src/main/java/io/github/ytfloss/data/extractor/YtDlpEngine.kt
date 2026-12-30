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
import io.github.ytfloss.data.model.SubtitleOption
import io.github.ytfloss.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.util.Locale

class YtDlpEngine(
    private val context: Context,
    private val cookiesFileProvider: (() -> File?)? = null,
) {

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
        ensureInitialized().onFailure { err ->
            val msg = err.cause?.message?.takeIf { it.isNotBlank() }
                ?: err.message?.takeIf { it.isNotBlank() && it.length > 6 }
                ?: "Failed to initialize yt-dlp runtime"
            return@withContext Result.failure(IllegalStateException(msg, err))
        }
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
        }.recoverCatching { err ->
            val readable = generateSequence(err) { it.cause }
                .mapNotNull { it.message?.trim()?.takeIf { m -> m.length > 6 && !m.matches(Regex("[a-z0-9]+\\.[a-z0-9]+")) } }
                .firstOrNull()
                ?: "Could not update yt-dlp (check internet connection or try again)"
            throw IllegalStateException(readable, err)
        }
    }

    suspend fun getStreamDetails(url: String): StreamDetails = withContext(Dispatchers.IO) {
        ensureInitialized().getOrThrow()

        // Use --dump-single-json directly so we keep is_live, live_status, manifest_url,
        // protocol, channel_url, and subtitles that youtubedl-android's VideoInfo mapper drops.
        var rawError: Throwable? = null
        val cookiesFile = cookiesFileProvider?.invoke()?.takeIf { it.exists() && it.length() > 0L }
        val rawParsed = runCatching {
            val req = YoutubeDLRequest(url).apply {
                addOption("--dump-single-json")
                addOption("--no-playlist")
                addOption("--no-warnings")
                cookiesFile?.let { addOption("--cookies", it.absolutePath) }
            }
            val resp = YoutubeDL.getInstance().execute(req, null, null)
            parseYtDlpJson(resp.out, url)
        }.onFailure { rawError = it }.getOrNull()

        if (rawParsed != null && rawParsed.hasPlayableStream) {
            return@withContext rawParsed
        }

        // If YouTube explicitly demanded login/bot-verification, surface that real error
        // instead of masking it with a second failing call.
        val rawMsg = rawError?.message.orEmpty()
        if (rawMsg.contains("Sign in to confirm", ignoreCase = true) ||
            rawMsg.contains("LOGIN_REQUIRED", ignoreCase = true) ||
            rawMsg.contains("not a bot", ignoreCase = true)
        ) {
            throw rawError!!
        }

        // Fallback to standard mapper (passing cookies when available)
        val infoReq = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-warnings")
            cookiesFile?.let { addOption("--cookies", it.absolutePath) }
        }
        val info = runCatching {
            YoutubeDL.getInstance().getInfo(infoReq)
        }.getOrElse { fallbackErr ->
            throw (rawError?.takeIf { !it.message.isNullOrBlank() } ?: fallbackErr)
        }
        val formats = info.formats.orEmpty()

        var hlsUrl: String? = info.manifestUrl?.takeIf {
            StreamDetails.inferStreamMimeType(it) == StreamDetails.MIME_HLS
        }
        var dashUrl: String? = info.manifestUrl?.takeIf {
            StreamDetails.inferStreamMimeType(it) == StreamDetails.MIME_DASH
        }

        val videoOptions = formats
            .filter { it.url != null && it.vcodec != null && it.vcodec != "none" }
            .map { f ->
                val fUrl = f.url.orEmpty()
                val manifest = f.manifestUrl?.takeIf { it.isNotBlank() }
                val isHls = f.ext.equals("m3u8", ignoreCase = true) ||
                    StreamDetails.inferStreamMimeType(fUrl) == StreamDetails.MIME_HLS
                val isDash = f.ext.equals("mpd", ignoreCase = true) ||
                    StreamDetails.inferStreamMimeType(fUrl) == StreamDetails.MIME_DASH
                if (hlsUrl == null && manifest != null &&
                    StreamDetails.inferStreamMimeType(manifest) == StreamDetails.MIME_HLS
                ) {
                    hlsUrl = manifest
                }
                if (hlsUrl == null && isHls && fUrl.isNotBlank()) hlsUrl = fUrl
                if (dashUrl == null && manifest != null &&
                    StreamDetails.inferStreamMimeType(manifest) == StreamDetails.MIME_DASH
                ) {
                    dashUrl = manifest
                }
                if (dashUrl == null && isDash && fUrl.isNotBlank()) dashUrl = fUrl

                val isVideoOnly = f.acodec == null || f.acodec == "none"
                val height = f.height
                val label = when {
                    isHls && height > 0 -> "${height}p (HLS)"
                    isDash && height > 0 -> "${height}p (DASH)"
                    height > 0 && isVideoOnly -> "${height}p (video only)"
                    height > 0 -> "${height}p"
                    else -> f.formatNote?.takeIf { it.isNotBlank() } ?: "Video"
                }
                StreamOption(
                    url = fUrl,
                    qualityLabel = label,
                    format = f.ext?.uppercase(Locale.ROOT) ?: "MP4",
                    height = height,
                    isVideoOnly = isVideoOnly,
                    isAudioOnly = false,
                    fileSizeBytes = f.fileSize,
                    sourceEngine = StreamEngine.YTDLP,
                    isHls = isHls,
                    isDash = isDash,
                )
            }
            .sortedByDescending { it.height }

        val audioOptions = formats
            .filter { it.url != null && (it.vcodec == null || it.vcodec == "none") && it.acodec != "none" }
            .map { f ->
                val fUrl = f.url.orEmpty()
                val kbps = f.abr.toInt()
                val isHls = f.ext.equals("m3u8", ignoreCase = true) ||
                    StreamDetails.inferStreamMimeType(fUrl) == StreamDetails.MIME_HLS
                val isDash = f.ext.equals("mpd", ignoreCase = true) ||
                    StreamDetails.inferStreamMimeType(fUrl) == StreamDetails.MIME_DASH
                StreamOption(
                    url = fUrl,
                    qualityLabel = if (kbps > 0) "${kbps} kbps" else f.formatNote ?: "Audio",
                    format = f.ext?.uppercase(Locale.ROOT) ?: "M4A",
                    bitrateKbps = kbps,
                    isVideoOnly = false,
                    isAudioOnly = true,
                    fileSizeBytes = f.fileSize,
                    sourceEngine = StreamEngine.YTDLP,
                    isHls = isHls,
                    isDash = isDash,
                )
            }
            .sortedByDescending { it.bitrateKbps }

        val inferredLive = info.duration <= 0 && (!hlsUrl.isNullOrBlank() || !dashUrl.isNullOrBlank())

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
            uploadedText = Formatters.formatUploadDate(info.uploadDate.orEmpty()),
            durationSeconds = info.duration.toLong().coerceAtLeast(0L),
            isLive = inferredLive,
            hlsUrl = hlsUrl,
            dashUrl = dashUrl,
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
            request.addOption("--concurrent-fragments", "4")
            request.addOption("-o", template)
            cookiesFileProvider?.invoke()?.takeIf { it.exists() && it.length() > 0L }?.let { cookiesFile ->
                request.addOption("--cookies", cookiesFile.absolutePath)
            }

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
                if (progress > 0f) {
                    onProgress((progress / 100f).coerceIn(0f, 1f), etaInSeconds)
                }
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

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Pure, unit-testable parser for raw `yt-dlp --dump-single-json` output.
         * Preserves live stream flags, HLS/DASH manifests, per-format protocol,
         * channel URL, and subtitle tracks dropped by youtubedl-android's mapper.
         */
        fun parseYtDlpJson(rawJson: String, fallbackUrl: String): StreamDetails {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val id = obj.str("id").ifBlank { Formatters.extractVideoId(fallbackUrl).orEmpty() }
            val liveStatus = obj.str("live_status").lowercase(Locale.ROOT)
            val isLive = obj.bool("is_live") == true ||
                liveStatus == "is_live" ||
                liveStatus == "post_live"

            val topManifest = obj.str("manifest_url").takeIf { it.isNotBlank() }
            val topProtocol = obj.str("protocol").lowercase(Locale.ROOT)
            val topUrl = obj.str("url").takeIf { it.isNotBlank() }

            var hlsUrl: String? = null
            var dashUrl: String? = null

            fun recordManifest(candidate: String?, protocol: String = "", ext: String = "") {
                if (candidate.isNullOrBlank()) return
                val mime = StreamDetails.inferStreamMimeType(candidate)
                val isHlsHint = protocol.contains("m3u8") || ext.equals("m3u8", ignoreCase = true) || mime == StreamDetails.MIME_HLS
                val isDashHint = protocol.contains("dash") || ext.equals("mpd", ignoreCase = true) || mime == StreamDetails.MIME_DASH
                if (hlsUrl == null && isHlsHint) hlsUrl = candidate
                if (dashUrl == null && isDashHint) dashUrl = candidate
            }

            recordManifest(topManifest, topProtocol, obj.str("ext"))
            recordManifest(topUrl, topProtocol, obj.str("ext"))

            val videoOptions = mutableListOf<StreamOption>()
            val audioOptions = mutableListOf<StreamOption>()

            obj["formats"]?.let { fmtElem ->
                runCatching { fmtElem.jsonArray }.getOrNull()?.forEach { entry ->
                    val f = runCatching { entry.jsonObject }.getOrNull() ?: return@forEach
                    val fUrl = f.str("url")
                    if (fUrl.isBlank()) return@forEach
                    val protocol = f.str("protocol").lowercase(Locale.ROOT)
                    val ext = f.str("ext").lowercase(Locale.ROOT)
                    val manifest = f.str("manifest_url").takeIf { it.isNotBlank() }
                    val vcodec = f.str("vcodec")
                    val acodec = f.str("acodec")
                    val height = f.int("height") ?: 0
                    val abr = f.double("abr")?.toInt() ?: f.double("tbr")?.toInt() ?: 0
                    val fileSize = f.long("filesize") ?: f.long("filesize_approx") ?: -1L
                    val note = f.str("format_note")

                    val mime = StreamDetails.inferStreamMimeType(fUrl)
                    val isHls = protocol.contains("m3u8") || ext == "m3u8" || mime == StreamDetails.MIME_HLS
                    val isDash = protocol.contains("dash") || ext == "mpd" || mime == StreamDetails.MIME_DASH

                    recordManifest(manifest, protocol, ext)
                    if (isHls && hlsUrl == null) hlsUrl = manifest ?: fUrl
                    if (isDash && dashUrl == null) dashUrl = manifest ?: fUrl

                    val hasVideo = vcodec.isNotBlank() && vcodec != "none"
                    val hasAudio = acodec.isNotBlank() && acodec != "none"

                    when {
                        hasVideo -> {
                            val isVideoOnly = !hasAudio
                            val label = when {
                                isHls && height > 0 -> "${height}p (HLS)"
                                isDash && height > 0 -> "${height}p (DASH)"
                                height > 0 && isVideoOnly -> "${height}p (video only)"
                                height > 0 -> "${height}p"
                                note.isNotBlank() -> note
                                else -> "Video"
                            }
                            videoOptions.add(
                                StreamOption(
                                    url = fUrl,
                                    qualityLabel = label,
                                    format = ext.uppercase(Locale.ROOT).ifBlank { if (isHls) "HLS" else "MP4" },
                                    height = height,
                                    bitrateKbps = abr,
                                    isVideoOnly = isVideoOnly,
                                    isAudioOnly = false,
                                    fileSizeBytes = fileSize,
                                    sourceEngine = StreamEngine.YTDLP,
                                    isHls = isHls,
                                    isDash = isDash,
                                    codec = vcodec,
                                ),
                            )
                        }
                        hasAudio -> {
                            audioOptions.add(
                                StreamOption(
                                    url = fUrl,
                                    qualityLabel = if (abr > 0) "${abr} kbps" else note.ifBlank { "Audio" },
                                    format = ext.uppercase(Locale.ROOT).ifBlank { "M4A" },
                                    bitrateKbps = abr,
                                    isVideoOnly = false,
                                    isAudioOnly = true,
                                    fileSizeBytes = fileSize,
                                    sourceEngine = StreamEngine.YTDLP,
                                    isHls = isHls,
                                    isDash = isDash,
                                ),
                            )
                        }
                    }
                }
            }

            // Parse subtitles (manual + automatic) lightly
            val subtitles = mutableListOf<SubtitleOption>()
            fun parseSubsObj(key: String, isAuto: Boolean) {
                val subsObj = runCatching { obj[key]?.jsonObject }.getOrNull() ?: return
                subsObj.entries.take(15).forEach { (lang, arrElem) ->
                    val arr = runCatching { arrElem.jsonArray }.getOrNull() ?: return@forEach
                    val chosen = arr.mapNotNull { runCatching { it.jsonObject }.getOrNull() }
                        .firstOrNull { it.str("ext") in setOf("vtt", "srt", "ttml") && it.str("url").isNotBlank() }
                        ?: return@forEach
                    val mime = when (chosen.str("ext").lowercase(Locale.ROOT)) {
                        "ttml" -> "application/ttml+xml"
                        "srt" -> "application/x-subrip"
                        else -> "text/vtt"
                    }
                    subtitles.add(
                        SubtitleOption(
                            url = chosen.str("url"),
                            languageCode = lang,
                            languageName = chosen.str("name").ifBlank { lang },
                            isAutoGenerated = isAuto,
                            mimeType = mime,
                        ),
                    )
                }
            }
            parseSubsObj("subtitles", isAuto = false)
            if (subtitles.isEmpty()) parseSubsObj("automatic_captions", isAuto = true)

            val durationSec = obj.double("duration")?.toLong()?.coerceAtLeast(0L) ?: 0L
            val channelUrl = obj.str("channel_url").ifBlank { obj.str("uploader_url") }
            val viewCount = obj.long("view_count") ?: obj.long("concurrent_view_count") ?: -1L
            val likeCount = obj.long("like_count") ?: -1L
            val subscriberCount = obj.long("channel_follower_count") ?: -1L

            return StreamDetails(
                id = id,
                url = obj.str("webpage_url").ifBlank { fallbackUrl },
                title = obj.str("title").ifBlank { obj.str("fulltitle") },
                description = obj.str("description"),
                channelName = obj.str("channel").ifBlank { obj.str("uploader") },
                channelUrl = channelUrl,
                channelAvatarUrl = null,
                subscriberCount = subscriberCount,
                thumbnailUrl = obj.str("thumbnail").takeIf { it.isNotBlank() },
                viewCount = viewCount,
                likeCount = likeCount,
                uploadedText = Formatters.formatUploadDate(obj.str("upload_date")),
                durationSeconds = if (isLive) 0L else durationSec,
                isLive = isLive || (durationSec <= 0L && (!hlsUrl.isNullOrBlank() || !dashUrl.isNullOrBlank())),
                hlsUrl = hlsUrl,
                dashUrl = dashUrl,
                videoStreams = videoOptions.sortedByDescending { it.height },
                audioStreams = audioOptions.sortedByDescending { it.bitrateKbps },
                subtitles = subtitles,
                resolvedBy = StreamEngine.YTDLP,
            )
        }

        private fun JsonObject.str(key: String): String {
            val prim = runCatching { this[key]?.jsonPrimitive }.getOrNull() ?: return ""
            return if (prim.isString) prim.content else runCatching { prim.content }.getOrDefault("").takeUnless { it == "null" }.orEmpty()
        }

        private fun JsonObject.bool(key: String): Boolean? =
            runCatching { this[key]?.jsonPrimitive?.booleanOrNull }.getOrNull()

        private fun JsonObject.int(key: String): Int? =
            runCatching { this[key]?.jsonPrimitive?.intOrNull ?: this[key]?.jsonPrimitive?.doubleOrNull?.toInt() }.getOrNull()

        private fun JsonObject.long(key: String): Long? =
            runCatching { this[key]?.jsonPrimitive?.longOrNull ?: this[key]?.jsonPrimitive?.doubleOrNull?.toLong() }.getOrNull()

        private fun JsonObject.double(key: String): Double? =
            runCatching { this[key]?.jsonPrimitive?.doubleOrNull }.getOrNull()
    }
}
