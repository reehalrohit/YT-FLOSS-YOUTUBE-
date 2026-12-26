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
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.comments.CommentsInfo
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.SubtitlesStream
import org.schabi.newpipe.extractor.stream.VideoStream
import java.util.Locale

data class PagedVideoResult(
    val items: List<VideoItem>,
    val nextPage: Page? = null,
)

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
                NewPipe.init(OkHttpNewPipeDownloader.sharedDownloader, localization, country)
                initialized = true
            }
        }
    }

    fun setContentCountry(countryCode: String) {
        val normalized = countryCode.trim().uppercase(Locale.ROOT).ifBlank { "IN" }
        synchronized(this) {
            val localization = Localization.fromLocale(Locale.getDefault())
            NewPipe.init(OkHttpNewPipeDownloader.sharedDownloader, localization, ContentCountry(normalized))
            initialized = true
        }
    }

    suspend fun getTrendingFeed(categoryQuery: String? = null): List<VideoItem> = withContext(Dispatchers.IO) {
        ensureInitialized()
        if (categoryQuery.equals("Live", ignoreCase = true)) {
            return@withContext search("live", liveOnly = true)
        }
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

    suspend fun search(
        query: String,
        shortsOnly: Boolean = false,
        musicOnly: Boolean = false,
        liveOnly: Boolean = false,
    ): List<VideoItem> = searchPaged(query, shortsOnly, musicOnly, liveOnly, null).items

    suspend fun searchPaged(
        query: String,
        shortsOnly: Boolean = false,
        musicOnly: Boolean = false,
        liveOnly: Boolean = false,
        page: Page? = null,
    ): PagedVideoResult = withContext(Dispatchers.IO) {
        ensureInitialized()
        val adjustedQuery = when {
            shortsOnly -> "$query #shorts"
            musicOnly -> "$query music"
            liveOnly && !query.contains("live", ignoreCase = true) -> "$query live"
            else -> query
        }
        val filter = when {
            musicOnly -> listOf("music_songs")
            else -> listOf("videos")
        }
        val handler = runCatching {
            youtubeService.searchQHFactory.fromQuery(adjustedQuery, filter, "")
        }.getOrElse {
            youtubeService.searchQHFactory.fromQuery(adjustedQuery)
        }
        if (page == null) {
            val primaryInfo = if (musicOnly) {
                runCatching { SearchInfo.getInfo(youtubeService, handler) }.getOrNull()
            } else {
                SearchInfo.getInfo(youtubeService, handler)
            }
            val primaryItems = primaryInfo?.relatedItems
                ?.filterIsInstance<StreamInfoItem>()
                ?.map { it.toVideoItem(forceShort = shortsOnly, forceMusic = musicOnly) }
                ?.let { list -> if (liveOnly) list.filter { it.isLive }.ifEmpty { list } else list }
                .orEmpty()
            if (musicOnly && primaryItems.isEmpty()) {
                val fallbackHandler = runCatching {
                    youtubeService.searchQHFactory.fromQuery(adjustedQuery, listOf("videos"), "")
                }.getOrElse {
                    youtubeService.searchQHFactory.fromQuery(adjustedQuery)
                }
                val fallbackInfo = SearchInfo.getInfo(youtubeService, fallbackHandler)
                val fallbackItems = fallbackInfo.relatedItems
                    .filterIsInstance<StreamInfoItem>()
                    .map { it.toVideoItem(forceShort = false, forceMusic = true) }
                PagedVideoResult(items = fallbackItems, nextPage = fallbackInfo.nextPage)
            } else {
                PagedVideoResult(items = primaryItems, nextPage = primaryInfo?.nextPage)
            }
        } else {
            val more = SearchInfo.getMoreItems(youtubeService, handler, page)
            val items = more.items
                .filterIsInstance<StreamInfoItem>()
                .map { it.toVideoItem(forceShort = shortsOnly, forceMusic = musicOnly) }
                .let { list -> if (liveOnly) list.filter { it.isLive }.ifEmpty { list } else list }
            PagedVideoResult(items = items, nextPage = more.nextPage)
        }
    }

    suspend fun getPlaylistVideos(playlistUrl: String): Pair<String, List<VideoItem>> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = PlaylistInfo.getInfo(youtubeService, playlistUrl)
        val videos = info.relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { it.toVideoItem() }
        info.name.orEmpty().ifBlank { "Playlist" } to videos
    }

    suspend fun getStreamDetails(url: String): StreamDetails = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = StreamInfo.getInfo(youtubeService, url)
        val muxed = info.videoStreams
            .filter { it.isUrl && it.content.isNotBlank() }
            .map { it.toStreamOption(isVideoOnly = false) }
        val videoOnly = info.videoOnlyStreams
            .filter { it.isUrl && it.content.isNotBlank() }
            .map { it.toStreamOption(isVideoOnly = true) }
        val audio = info.audioStreams
            .filter { it.isUrl && it.content.isNotBlank() }
            .map { it.toStreamOption() }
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
        val allVideo = (muxed + videoOnly).sortedByDescending { it.height }
        val allAudio = audio.sortedByDescending { it.bitrateKbps }
        val hlsUrl = info.hlsUrl?.takeIf { it.isNotBlank() }
            ?: allVideo.firstOrNull { it.isHls }?.url
            ?: allAudio.firstOrNull { it.isHls }?.url
        val dashUrl = info.dashMpdUrl?.takeIf { it.isNotBlank() }
            ?: allVideo.firstOrNull { it.isDash }?.url
            ?: allAudio.firstOrNull { it.isDash }?.url
        val isLive = isLiveStreamType(info.streamType)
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
            durationSeconds = if (isLive && info.duration < 0L) 0L else info.duration,
            isLive = isLive,
            hlsUrl = hlsUrl,
            dashUrl = dashUrl,
            videoStreams = allVideo,
            audioStreams = allAudio,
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

    suspend fun getChannel(channelUrl: String, tabFilter: String = "Videos"): ChannelItem = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = ChannelInfo.getInfo(youtubeService, channelUrl)
        val targetFilter = when (tabFilter.lowercase(Locale.ROOT)) {
            "shorts" -> ChannelTabs.SHORTS
            "live", "livestreams" -> ChannelTabs.LIVESTREAMS
            "playlists" -> ChannelTabs.PLAYLISTS
            else -> ChannelTabs.VIDEOS
        }
        val chosenTab = info.tabs.firstOrNull { tab ->
            tab.contentFilters.any { it.equals(targetFilter, ignoreCase = true) }
        } ?: info.tabs.firstOrNull()

        val videos = if (chosenTab != null) {
            runCatching {
                val tabInfo = ChannelTabInfo.getInfo(youtubeService, chosenTab)
                tabInfo.relatedItems.filterIsInstance<StreamInfoItem>().map {
                    it.toVideoItem(forceShort = targetFilter == ChannelTabs.SHORTS)
                }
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
            isLive = isLiveStreamType(streamType),
            isShort = forceShort || isShortFormContent || (duration in 1..60),
            isMusic = forceMusic,
            description = shortDescription.orEmpty(),
        )
    }

    private fun VideoStream.toStreamOption(isVideoOnly: Boolean): StreamOption {
        val h = if (height > 0) height else runCatching { getResolution() }.getOrNull()
            ?.replace(Regex("[^0-9]"), "")?.toIntOrNull() ?: 0
        val label = if (h > 0) "${h}p" else "Video"
        val isHls = deliveryMethod == DeliveryMethod.HLS ||
            StreamDetails.inferStreamMimeType(content) == StreamDetails.MIME_HLS
        val isDash = deliveryMethod == DeliveryMethod.DASH ||
            StreamDetails.inferStreamMimeType(content) == StreamDetails.MIME_DASH
        return StreamOption(
            url = content,
            qualityLabel = when {
                isHls -> if (h > 0) "$label (HLS)" else "HLS"
                isDash -> if (h > 0) "$label (DASH)" else "DASH"
                isVideoOnly -> "$label (adaptive)"
                else -> label
            },
            format = format?.suffix?.uppercase(Locale.ROOT) ?: if (isHls) "HLS" else "MP4",
            height = h,
            isVideoOnly = isVideoOnly,
            isAudioOnly = false,
            sourceEngine = StreamEngine.NEWPIPE,
            isHls = isHls,
            isDash = isDash,
            codec = codec.orEmpty(),
        )
    }

    private fun AudioStream.toStreamOption(): StreamOption {
        val kbps = averageBitrate.coerceAtLeast(bitrate / 1000)
        val isHls = deliveryMethod == DeliveryMethod.HLS ||
            StreamDetails.inferStreamMimeType(content) == StreamDetails.MIME_HLS
        val isDash = deliveryMethod == DeliveryMethod.DASH ||
            StreamDetails.inferStreamMimeType(content) == StreamDetails.MIME_DASH
        return StreamOption(
            url = content,
            qualityLabel = if (kbps > 0) "${kbps} kbps" else "Audio",
            format = format?.suffix?.uppercase(Locale.ROOT) ?: "M4A",
            bitrateKbps = kbps,
            isVideoOnly = false,
            isAudioOnly = true,
            sourceEngine = StreamEngine.NEWPIPE,
            isHls = isHls,
            isDash = isDash,
        )
    }

    private fun isLiveStreamType(type: StreamType?): Boolean =
        type == StreamType.LIVE_STREAM ||
            type == StreamType.AUDIO_LIVE_STREAM ||
            type == StreamType.POST_LIVE_STREAM ||
            type == StreamType.POST_LIVE_AUDIO_STREAM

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
