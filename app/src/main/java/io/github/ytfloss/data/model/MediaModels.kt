package io.github.ytfloss.data.model

enum class StreamEngine(val label: String, val shortLabel: String) {
    AUTO("Auto (NewPipe → yt-dlp)", "Auto"),
    NEWPIPE("NewPipe Extractor", "NewPipe"),
    YTDLP("yt-dlp Engine", "yt-dlp"),
}

enum class DownloadEngine(val label: String, val description: String) {
    YTDLP("yt-dlp + FFmpeg", "Best quality merging, MP3/M4A audio, subtitles, playlists"),
    NEWPIPE("NewPipe Direct", "Fast lightweight HTTP download for direct muxed/audio streams"),
}

enum class DownloadMode(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio Only"),
}

enum class DownloadStatus {
    QUEUED,
    RUNNING,
    COMPLETED,
    FAILED,
    CANCELLED,
}

enum class ThemeOption(
    val id: String,
    val label: String,
    val description: String,
) {
    OLED_BLACK("oled_black", "OLED Black", "Pure black AMOLED surface like Flow"),
    MIDNIGHT("midnight", "Dark Slate", "Soft charcoal surface with crisp contrast"),
    OCEAN_BLUE("ocean_blue", "Ocean Blue", "Deep navy canvas with cyan accents"),
    CRIMSON("crimson", "Crimson Dark", "Obsidian black with warm red highlights"),
    FOREST("forest", "Forest Night", "Deep pine dark theme with emerald accent"),
    SUNSET("sunset", "Sunset Ember", "Dark espresso surface with amber accent"),
    LIGHT("light", "Clean Light", "Bright minimalist light theme"),
}

data class VideoItem(
    val id: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String = "",
    val channelAvatarUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long = 0L,
    val viewCount: Long = -1L,
    val uploadedText: String = "",
    val isLive: Boolean = false,
    val isShort: Boolean = false,
    val isMusic: Boolean = false,
    val description: String = "",
)

data class ChannelItem(
    val url: String,
    val name: String,
    val avatarUrl: String? = null,
    val bannerUrl: String? = null,
    val subscriberCount: Long = -1L,
    val description: String = "",
    val isVerified: Boolean = false,
    val videos: List<VideoItem> = emptyList(),
)

data class StreamOption(
    val url: String,
    val qualityLabel: String,
    val format: String,
    val height: Int = 0,
    val bitrateKbps: Int = 0,
    val isVideoOnly: Boolean = false,
    val isAudioOnly: Boolean = false,
    val fileSizeBytes: Long = -1L,
    val sourceEngine: StreamEngine = StreamEngine.NEWPIPE,
)

data class ChapterItem(
    val title: String,
    val startSeconds: Long,
    val thumbnailUrl: String? = null,
)

data class CommentItem(
    val author: String,
    val authorAvatarUrl: String? = null,
    val text: String,
    val publishedText: String = "",
    val likeCount: Long = 0L,
    val isPinned: Boolean = false,
    val isHearted: Boolean = false,
)

data class StreamDetails(
    val id: String,
    val url: String,
    val title: String,
    val description: String,
    val channelName: String,
    val channelUrl: String,
    val channelAvatarUrl: String?,
    val subscriberCount: Long,
    val thumbnailUrl: String?,
    val viewCount: Long,
    val likeCount: Long,
    val dislikeCount: Long = -1L,
    val uploadedText: String,
    val durationSeconds: Long,
    val isLive: Boolean,
    val hlsUrl: String? = null,
    val dashUrl: String? = null,
    val videoStreams: List<StreamOption> = emptyList(),
    val audioStreams: List<StreamOption> = emptyList(),
    val relatedVideos: List<VideoItem> = emptyList(),
    val chapters: List<ChapterItem> = emptyList(),
    val resolvedBy: StreamEngine = StreamEngine.NEWPIPE,
) {
    fun bestStreamUrl(preferredHeight: Int = 720, audioOnly: Boolean = false): String? {
        if (audioOnly) {
            return audioStreams.maxByOrNull { it.bitrateKbps }?.url
                ?: videoStreams.firstOrNull { !it.isVideoOnly }?.url
                ?: hlsUrl
        }
        val muxed = videoStreams.filter { !it.isVideoOnly }
        val targetMuxed = muxed
            .filter { it.height in 1..preferredHeight }
            .maxByOrNull { it.height }
            ?: muxed.maxByOrNull { it.height }
        return targetMuxed?.url
            ?: hlsUrl
            ?: videoStreams.firstOrNull()?.url
            ?: audioStreams.maxByOrNull { it.bitrateKbps }?.url
    }
}

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val description: String = "",
    val itemCount: Int = 0,
    val thumbnailUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

data class DownloadTask(
    val id: String,
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val mode: DownloadMode,
    val qualityLabel: String,
    val engine: DownloadEngine,
    val status: DownloadStatus,
    val progress: Float = 0f,
    val etaSeconds: Long = -1L,
    val outputPath: String? = null,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)
