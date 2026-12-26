package io.github.ytfloss.data.extractor

import io.github.ytfloss.data.model.ChannelItem
import io.github.ytfloss.data.model.ChapterItem
import io.github.ytfloss.data.model.CommentItem
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.StreamOption
import io.github.ytfloss.data.model.SubtitleOption
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.extractor.stream.VideoStream
import java.util.Locale

class NewPipeEngine {
    private val youtubeService get() = ServiceList.YouTube

    @Volatile
    private var initialized = false

    fun ensureInitialized(countryCode: String = Locale.getDefault().country.ifBlank { "IN" }) {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                val localization = Localization.fromLocale(Locale.getDefault())
                val country = ContentCountry(countryCode.uppercase(Locale.ROOT))
                NewPipe.init(OkHttpNewPipeDownloader(), localization, country)
                initialized = true
            }
        }
    }

    fun setContentCountry(countryCode: String) {
        val normalized = countryCode.trim().uppercase(Locale.ROOT).ifBlank { "IN" }
        synchronized(this) {
            val localization = Localization.fromLocale(Locale.getDefault())
            NewPipe.init(OkHttpNewPipeDownloader(), localization, ContentCountry(normalized))
            initialized = true
        }
    }

    suspend fun getTrendingFeed(categoryQuery: String? = null): List<VideoItem> = withContext(Dispatchers.IO) {
        ensureInitialized()
        if (!categoryQuery.isNullOrBlank() && !categoryQuery.equals("All", ignoreCase = true)) {
            return@withContext search(categoryQuery)
        }
        runCatching {
            val kioskList = youtubeService.kioskList
            val kioskExtractor = kioskList.defaultKioskExtractor
            kioskExtractor.fetchPage()
            kioskExtractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
                .map { it.toVideoItem() }
        }.getOrElse {
            search("popular tech science music documentaries")
        }
    }

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        ensureInitialized()
        runCatching {
            youtubeService.suggestionExtractor.suggestionList(query).take(8)
        }.getOrDefault(emptyList())
    }

    suspend fun search(query: String, shortsOnly: Boolean = false, musicOnly: Boolean = false): List<VideoItem> =
        withContext(Dispatchers.IO) {
            ensureInitialized()
            val adjustedQuery = when {
                shortsOnly -> "$query #shorts"
                musicOnly -> "$query music"
                else -> query
            }
            val filter = when {
                musicOnly -> listOf("music_songs")
                else -> listOf("videos")
            }
            val info = runCatching {
                val handler = youtubeService.searchQHFactory.fromQuery(adjustedQuery, filter, "")
                SearchInfo.getInfo(youtubeService, handler)
            }.getOrElse {
                SearchInfo.getInfo(youtubeService, youtubeService.searchQHFactory.fromQuery(adjustedQuery))
            }
            info.relatedItems
                .filterIsInstance<StreamInfoItem>()
                .map { it.toVideoItem(forceShort = shortsOnly, forceMusic = musicOnly) }
        }

    suspend fun getStreamDetails(url: String): StreamDetails = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = StreamInfo.getInfo(youtubeService, url)
        val muxed = info.videoStreams.map { it.toStreamOption(isVideoOnly = false) }
        val videoOnly = info.videoOnlyStreams.map { it.toStreamOption(isVideoOnly = true) }
        val audio = info.audioStreams.map { it.toStreamOption() }
        val subtitles = info.subtitles.mapNotNull { it.toSubtitleOption() }
        val related = info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { it.toVideoItem() }
        val chapters = info.streamSegments.map {
            ChapterItem(
                title = it.title.orEmpty(),
                startSeconds = it.startTimeSeconds.toLong(),
                thumbnailUrl = it.previewUrl,
            )
        }
        val videoId = Formatters.extractVideoId(info.url) ?: info.id.orEmpty()
        StreamDetails(
            id = videoId,
            url = info.url,
            title = info.name.orEmpty(),
            description = info.description?.content.orEmpty(),
            channelName = info.uploaderName.orEmpty(),
            channelUrl = info.uploaderUrl.orEmpty(),
            channelAvatarUrl = info.uploaderAvatars.maxByOrNull { it.width }?.url,
            subscriberCount = info.uploaderSubscriberCount,
            thumbnailUrl = info.thumbnails.maxByOrNull { it.width }?.url,
            viewCount = info.viewCount,
            likeCount = info.likeCount,
            dislikeCount = info.dislikeCount,
            uploadedText = info.textualUploadDate.orEmpty(),
            durationSeconds = info.duration,
            isLive = info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM,
            hlsUrl = info.hlsUrl?.takeIf { it.isNotBlank() },
            dashUrl = info.dashMpdUrl?.takeIf { it.isNotBlank() },
            videoStreams = (muxed + videoOnly).sortedByDescending { it.height },
            audioStreams = audio.sortedByDescending { it.bitrateKbps },
            subtitles = subtitles,
            relatedVideos = related,
            chapters = chapters,
            resolvedBy = StreamEngine.NEWPIPE,
        )
    }

    suspend fun getComments(videoUrl: String): List<CommentItem> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = CommentsInfo.getInfo(youtubeService, videoUrl)
        info.relatedItems
            .filterIsInstance<CommentsInfoItem>()
            .map {
                CommentItem(
                    author = it.uploaderName.orEmpty(),
                    authorAvatarUrl = it.uploaderAvatars.maxByOrNull { img -> img.width }?.url,
                    text = it.commentText?.content.orEmpty(),
                    publishedText = it.textualUploadDate.orEmpty(),
                    likeCount = it.likeCount.toLong(),
                    isPinned = it.isPinned,
                    isHearted = it.isHeartedByUploader,
                )
            }
    }

    suspend fun getChannel(channelUrl: String): ChannelItem = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = ChannelInfo.getInfo(youtubeService, channelUrl)
        val videosTab = info.tabs.firstOrNull { tab ->
            tab.contentFilters.any { it.equals(ChannelTabs.VIDEOS, ignoreCase = true) }
        } ?: info.tabs.firstOrNull()

        val videos = if (videosTab != null) {
            runCatching {
                val tabInfo = ChannelTabInfo.getInfo(youtubeService, videosTab)
                tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().map { it.toVideoItem() }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        ChannelItem(
            url = info.url,
            name = info.name.orEmpty(),
            avatarUrl = info.avatars.maxByOrNull { it.width }?.url,
            bannerUrl = info.banners.maxByOrNull { it.width }?.url,
            subscriberCount = info.subscriberCount,
            description = info.description.orEmpty(),
            isVerified = info.isVerified,
            videos = videos,
        )
    }

    private fun StreamInfoItem.toVideoItem(
        forceShort: Boolean = false,
        forceMusic: Boolean = false,
    ): VideoItem {
        val vid = Formatters.extractVideoId(url.orEmpty()) ?: url.orEmpty().hashCode().toString()
        val thumb = thumbnails.maxByOrNull { it.width }?.url
            ?: if (vid.length == 11) "https://i.ytimg.com/vi/$vid/hqdefault.jpg" else null
        return VideoItem(
            id = vid,
            url = url.orEmpty(),
            title = name.orEmpty(),
            channelName = uploaderName.orEmpty(),
            channelUrl = uploaderUrl.orEmpty(),
            channelAvatarUrl = uploaderAvatars.maxByOrNull { it.width }?.url,
            thumbnailUrl = thumb,
            durationSeconds = duration,
            viewCount = viewCount,
            uploadedText = textualUploadDate.orEmpty(),
            isLive = streamType == StreamType.LIVE_STREAM || streamType == StreamType.AUDIO_LIVE_STREAM,
            isShort = forceShort || isShortFormContent || (duration in 1..60),
            isMusic = forceMusic,
            description = shortDescription.orEmpty(),
        )
    }

    private fun VideoStream.toStreamOption(isVideoOnly: Boolean): StreamOption {
        val h = if (height > 0) height else runCatching { getResolution() }.getOrNull()
            ?.replace(Regex("[^0-9]"), "")?.toIntOrNull() ?: 0
        val label = if (h > 0) "${h}p" else "Video"
        return StreamOption(
            url = content,
            qualityLabel = if (isVideoOnly) "$label (adaptive)" else label,
            format = format?.suffix?.uppercase(Locale.ROOT) ?: "MP4",
            height = h,
            isVideoOnly = isVideoOnly,
            isAudioOnly = false,
            sourceEngine = StreamEngine.NEWPIPE,
        )
    }

    private fun AudioStream.toStreamOption(): StreamOption {
        val kbps = averageBitrate.coerceAtLeast(bitrate / 1000)
        return StreamOption(
            url = content,
            qualityLabel = if (kbps > 0) "${kbps} kbps" else "Audio",
            format = format?.suffix?.uppercase(Locale.ROOT) ?: "M4A",
            bitrateKbps = kbps,
            isVideoOnly = false,
            isAudioOnly = true,
            sourceEngine = StreamEngine.NEWPIPE,
        )
    }

    private fun SubtitlesStream.toSubtitleOption(): SubtitleOption? {
        val url = content.takeIf { it.isNotBlank() } ?: return null
        val mime = when (format?.suffix?.lowercase(Locale.ROOT)) {
            "ttml" -> "application/ttml+xml"
            "srt" -> "application/x-subrip"
            else -> "text/vtt"
        }
        return SubtitleOption(
            url = url,
            languageCode = languageTag.orEmpty().ifBlank { "en" },
            languageName = displayLanguageName.orEmpty().ifBlank { languageTag.orEmpty() },
            isAutoGenerated = isAutoGenerated,
            mimeType = mime,
        )
    }
}
