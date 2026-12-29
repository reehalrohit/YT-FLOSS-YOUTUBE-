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

enum class ThemeCategory(val label: String) {
    AMOLED("AMOLED"),
    DARK("Dark"),
    LIGHT("Light"),
}

enum class ThemeOption(
    val id: String,
    val label: String,
    val description: String,
    val isLight: Boolean = false,
    val category: ThemeCategory = if (isLight) ThemeCategory.LIGHT else ThemeCategory.DARK,
) {
    // AMOLED (True Black) — 7 themes
    OLED_BLACK("oled_black", "OLED Black", "Pure black AMOLED surface like Flow", category = ThemeCategory.AMOLED),
    OLED_CRIMSON("oled_crimson", "OLED Red", "True black AMOLED with YouTube red accent", category = ThemeCategory.AMOLED),
    OLED_CYAN("oled_cyan", "OLED Cyan", "True black AMOLED with electric cyan accent", category = ThemeCategory.AMOLED),
    OLED_GOLD("oled_gold", "OLED Gold", "True black AMOLED with rich gold accent", category = ThemeCategory.AMOLED),
    OLED_EMERALD("oled_emerald", "OLED Emerald", "True black AMOLED with vivid emerald accent", category = ThemeCategory.AMOLED),
    OLED_VIOLET("oled_violet", "OLED Violet", "True black AMOLED with luminous violet accent", category = ThemeCategory.AMOLED),
    OLED_ROSE("oled_rose", "OLED Rose", "True black AMOLED with rose quartz accent", category = ThemeCategory.AMOLED),

    // Dark — 23 themes
    YOUTUBE_DARK("youtube_dark", "YouTube Dark", "Classic dark neutral canvas with crisp red accent"),
    MIDNIGHT("midnight", "Dark Slate", "Soft charcoal surface with crisp contrast"),
    OCEAN_BLUE("ocean_blue", "Ocean Blue", "Deep navy canvas with cyan accents"),
    CRIMSON("crimson", "Crimson", "Obsidian dark with warm crimson highlights"),
    FOREST("forest", "Forest", "Deep pine dark theme with emerald accent"),
    SUNSET("sunset", "Sunset", "Dark espresso surface with amber accent"),
    AMETHYST("amethyst", "Amethyst", "Deep plum-black canvas with violet accent"),
    VELVET_PLUM("velvet_plum", "Velvet Plum", "Deep aubergine canvas with orchid accent"),
    BERRY_DARK("berry_dark", "Berry Noir", "Rich mulberry dark theme with raspberry accent"),
    MAUVE_NIGHT("mauve_night", "Mauve Dusk", "Smoky mauve dark canvas with dusty rose"),
    DRACULA("dracula", "Dracula", "Classic dark purple-gray with pink & cyan accents"),
    CATPPUCCIN_MOCHA("catppuccin_mocha", "Catppuccin", "Cozy Mocha dark palette with mauve & teal"),
    NORD("nord", "Nord", "Arctic blue-gray palette with frost cyan"),
    GRUVBOX("gruvbox", "Gruvbox", "Retro warm dark theme with orange & yellow"),
    TOKYO_NIGHT("tokyo_night", "Tokyo Night", "Midnight indigo canvas with neon blue & violet"),
    ROSE_PINE("rose_pine", "Rosé Pine", "Muted twilight dark theme with soft rose"),
    ONE_DARK("one_dark", "One Dark", "Balanced slate dark palette with sky blue & coral"),
    SOLARIZED_DARK("solarized_dark", "Solarized Dark", "Deep ocean teal canvas with warm amber highlights"),
    EVERFOREST_DARK("everforest_dark", "Everforest", "Warm muted woodland dark with sage green"),
    KANAGAWA("kanagawa", "Kanagawa", "Japanese ink indigo with wave blue & sakura"),
    CYBERPUNK("cyberpunk", "Cyberpunk", "Deep neon night with electric magenta & cyan"),
    COFFEE("coffee", "Espresso", "Cozy roasted brown canvas with caramel accent"),
    MONOCHROME_INK("monochrome_ink", "Graphite", "Calm minimal dark gray monochrome"),

    // Light — 12 themes
    LIGHT("light", "Clean Light", "Bright minimalist light theme", isLight = true),
    YOUTUBE_LIGHT("youtube_light", "YouTube Light", "Pure crisp white with classic red accent", isLight = true),
    SEPIA_PAPER("sepia_paper", "Sepia", "Warm paper-tone reading theme", isLight = true),
    SKY_LIGHT("sky_light", "Frost Light", "Cool crisp light theme with blue accent", isLight = true),
    SAKURA_LIGHT("sakura_light", "Sakura", "Soft blush light theme with rose accent", isLight = true),
    LAVENDER_LIGHT("lavender_light", "Lavender", "Soft lilac light theme with wisteria accent", isLight = true),
    PEACH_LIGHT("peach_light", "Peach Cream", "Warm apricot light theme with coral accent", isLight = true),
    ROSE_GOLD_LIGHT("rose_gold_light", "Rose Gold", "Ivory blush light theme with rose gold accent", isLight = true),
    MINT_BLOSSOM_LIGHT("mint_blossom_light", "Mint Sage", "Airy pastel sage light theme with teal accent", isLight = true),
    CATPPUCCIN_LATTE("catppuccin_latte", "Latte", "Soft Catppuccin Latte daylight palette with mauve", isLight = true),
    SOLARIZED_LIGHT("solarized_light", "Solarized Light", "Warm cream reading canvas with calm ocean blue", isLight = true),
    MATCHA_LIGHT("matcha_light", "Matcha", "Fresh sage cream theme with botanical green", isLight = true),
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

enum class VideoCodecPreference(val label: String, val shortLabel: String) {
    AUTO("Auto (Best Available)", "Auto"),
    AVC("H.264 / AVC (Compatibility)", "H.264"),
    VP9("VP9 (Balanced)", "VP9"),
    AV1("AV1 (Data Saver)", "AV1"),
}

enum class StreamBufferPreset(
    val shortLabel: String,
    val detailLabel: String,
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val bufferForPlaybackMs: Int,
    val bufferForPlaybackAfterRebufferMs: Int,
    val backBufferDurationMs: Int,
    val targetBufferBytes: Int,
) {
    DATA_SAVER(
        shortLabel = "Data Saver",
        detailLabel = "10–25s ahead · 5s back · 24 MB cap",
        minBufferMs = 10_000,
        maxBufferMs = 25_000,
        bufferForPlaybackMs = 1_500,
        bufferForPlaybackAfterRebufferMs = 3_000,
        backBufferDurationMs = 5_000,
        targetBufferBytes = 24 * 1024 * 1024,
    ),
    BALANCED(
        shortLabel = "Balanced",
        detailLabel = "15–50s ahead · 15s back · 48 MB cap",
        minBufferMs = 15_000,
        maxBufferMs = 50_000,
        bufferForPlaybackMs = 1_500,
        bufferForPlaybackAfterRebufferMs = 3_000,
        backBufferDurationMs = 15_000,
        targetBufferBytes = 48 * 1024 * 1024,
    ),
    HIGH(
        shortLabel = "High",
        detailLabel = "30s–2m ahead · 30s back · 96 MB cap",
        minBufferMs = 30_000,
        maxBufferMs = 120_000,
        bufferForPlaybackMs = 2_500,
        bufferForPlaybackAfterRebufferMs = 5_000,
        backBufferDurationMs = 30_000,
        targetBufferBytes = 96 * 1024 * 1024,
    ),
    ULTRA(
        shortLabel = "Max",
        detailLabel = "1–5m ahead · 60s back · 192 MB cap",
        minBufferMs = 60_000,
        maxBufferMs = 300_000,
        bufferForPlaybackMs = 3_000,
        bufferForPlaybackAfterRebufferMs = 6_000,
        backBufferDurationMs = 60_000,
        targetBufferBytes = 192 * 1024 * 1024,
    ),
}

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
    val isHls: Boolean = false,
    val isDash: Boolean = false,
    val codec: String = "",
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

data class SubtitleOption(
    val url: String,
    val languageCode: String,
    val languageName: String,
    val isAutoGenerated: Boolean = false,
    val mimeType: String = "text/vtt",
)

enum class SponsorAction(val label: String) {
    AUTO_SKIP("Auto-skip"),
    MANUAL_PROMPT("Ask to skip"),
    OFF("Off"),
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

data class LyricLine(
    val timeMs: Long,
    val text: String,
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
    val subtitles: List<SubtitleOption> = emptyList(),
    val relatedVideos: List<VideoItem> = emptyList(),
    val chapters: List<ChapterItem> = emptyList(),
    val resolvedBy: StreamEngine = StreamEngine.NEWPIPE,
) {
    val hasPlayableStream: Boolean
        get() = !hlsUrl.isNullOrBlank() ||
            !dashUrl.isNullOrBlank() ||
            videoStreams.isNotEmpty() ||
            audioStreams.isNotEmpty()

    /**
     * Resolves either a single muxed/HLS/DASH/audio URL or a (progressive videoOnly, progressive bestAudio)
     * pair for crisp 1080p/1440p/4K adaptive playback via Media3 MergingMediaSource.
     *
     * Live streams ALWAYS prefer adaptive HLS/DASH manifests over individual segments.
     */
    fun bestPlaybackSource(
        preferredHeight: Int = 720,
        audioOnly: Boolean = false,
        preferredCodec: VideoCodecPreference = VideoCodecPreference.AUTO,
    ): Pair<String?, String?> {
        // Live streams must use HLS/DASH manifests; progressive segment merging breaks live playback.
        if (isLive) {
            val liveManifest = hlsUrl?.takeIf { it.isNotBlank() }
                ?: dashUrl?.takeIf { it.isNotBlank() }
                ?: videoStreams.firstOrNull { it.isHls }?.url
                ?: videoStreams.firstOrNull { it.isDash }?.url
            if (audioOnly) {
                val liveAudio = audioStreams.firstOrNull { it.isHls }?.url
                    ?: audioStreams.maxByOrNull { it.bitrateKbps }?.url
                    ?: liveManifest
                    ?: videoStreams.firstOrNull { !it.isVideoOnly }?.url
                return liveAudio to null
            }
            if (!liveManifest.isNullOrBlank()) {
                return liveManifest to null
            }
            val liveFallback = videoStreams.firstOrNull { !it.isVideoOnly }?.url
                ?: videoStreams.firstOrNull()?.url
                ?: audioStreams.maxByOrNull { it.bitrateKbps }?.url
            return liveFallback to null
        }

        val progressiveVideo = videoStreams.filter { !it.isHls && !it.isDash }
        val progressiveAudio = audioStreams.filter { !it.isHls && !it.isDash }

        if (audioOnly) {
            val audio = progressiveAudio.maxByOrNull { it.bitrateKbps }?.url
                ?: audioStreams.maxByOrNull { it.bitrateKbps }?.url
                ?: progressiveVideo.firstOrNull { !it.isVideoOnly }?.url
                ?: hlsUrl?.takeIf { it.isNotBlank() }
                ?: dashUrl?.takeIf { it.isNotBlank() }
            return audio to null
        }

        val bestAudio = progressiveAudio.maxByOrNull { it.bitrateKbps }
        // Prefer adaptive video-only + best audio when height > best muxed or preferred codec matches
        val bestMuxed = progressiveVideo
            .filter { !it.isVideoOnly && it.height in 1..preferredHeight }
            .maxWithOrNull(compareBy<StreamOption> { it.height }.thenBy { codecRank(it, preferredCodec) })
            ?: progressiveVideo.filter { !it.isVideoOnly }.maxByOrNull { it.height }

        val bestVideoOnly = progressiveVideo
            .filter { it.isVideoOnly && it.height in 1..preferredHeight }
            .maxWithOrNull(compareBy<StreamOption> { it.height }.thenBy { codecRank(it, preferredCodec) })

        val preferCodecOverMuxed = preferredCodec != VideoCodecPreference.AUTO &&
            bestVideoOnly != null &&
            bestMuxed != null &&
            bestVideoOnly.height == bestMuxed.height &&
            codecRank(bestVideoOnly, preferredCodec) > codecRank(bestMuxed, preferredCodec)

        if (bestVideoOnly != null && bestAudio != null &&
            (bestMuxed == null || bestVideoOnly.height > bestMuxed.height || preferCodecOverMuxed)
        ) {
            return bestVideoOnly.url to bestAudio.url
        }

        val fallbackUrl = bestMuxed?.url
            ?: hlsUrl?.takeIf { it.isNotBlank() }
            ?: dashUrl?.takeIf { it.isNotBlank() }
            ?: videoStreams.firstOrNull()?.url
            ?: bestAudio?.url
        return fallbackUrl to null
    }

    private fun codecRank(option: StreamOption, preferred: VideoCodecPreference): Int {
        if (preferred == VideoCodecPreference.AUTO) return 0
        val c = option.codec.lowercase()
        val f = option.format.lowercase()
        return when (preferred) {
            VideoCodecPreference.AVC -> if (c.contains("avc") || c.contains("h264") || f == "mp4") 2 else 0
            VideoCodecPreference.VP9 -> if (c.contains("vp9") || c.contains("vp09") || f == "webm") 2 else 0
            VideoCodecPreference.AV1 -> if (c.contains("av01") || c.contains("av1")) 2 else 0
            VideoCodecPreference.AUTO -> 0
        }
    }

    fun bestStreamUrl(preferredHeight: Int = 720, audioOnly: Boolean = false): String? =
        bestPlaybackSource(preferredHeight = preferredHeight, audioOnly = audioOnly).first

    fun inferMimeTypeForUrl(targetUrl: String): String? =
        inferStreamMimeType(targetUrl, hlsUrlHint = hlsUrl, dashUrlHint = dashUrl)

    companion object {
        const val MIME_HLS = "application/x-mpegURL"
        const val MIME_DASH = "application/dash+xml"

        /**
         * Detects HLS/DASH manifest MIME types even when YouTube manifest URLs
         * omit .m3u8/.mpd file extensions (e.g. manifest.googlevideo.com/api/manifest/hls_playlist/...).
         */
        fun inferStreamMimeType(
            url: String,
            hlsUrlHint: String? = null,
            dashUrlHint: String? = null,
        ): String? {
            if (url.isBlank()) return null
            if (!hlsUrlHint.isNullOrBlank() && url == hlsUrlHint) return MIME_HLS
            if (!dashUrlHint.isNullOrBlank() && url == dashUrlHint) return MIME_DASH
            val lower = url.lowercase()
            return when {
                lower.contains(".m3u8") ||
                    lower.contains("/hls_playlist") ||
                    lower.contains("/hls_variant") ||
                    lower.contains("manifest/hls") ||
                    lower.contains("mime=application%2fx-mpegurl") -> MIME_HLS
                lower.contains(".mpd") ||
                    lower.contains("/dash/") ||
                    lower.contains("manifest/dash") ||
                    lower.contains("mime=application%2fdash%2bxml") -> MIME_DASH
                else -> null
            }
        }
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
