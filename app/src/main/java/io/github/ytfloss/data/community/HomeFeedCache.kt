package io.github.ytfloss.data.community

import android.content.Context
import io.github.ytfloss.data.model.VideoItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class CachedVideoJson(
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
)

/**
 * Lightweight stale-while-revalidate disk cache for the Home feed so cold starts
 * display cards immediately while fresh data fetches in the background.
 */
object HomeFeedCache {
    private const val CACHE_FILE = "home_feed_cache.json"
    private val json = Json { ignoreUnknownKeys = true }

    fun save(context: Context, videos: List<VideoItem>) {
        if (videos.isEmpty()) return
        runCatching {
            val payload = videos.take(30).map {
                CachedVideoJson(
                    id = it.id,
                    url = it.url,
                    title = it.title,
                    channelName = it.channelName,
                    channelUrl = it.channelUrl,
                    channelAvatarUrl = it.channelAvatarUrl,
                    thumbnailUrl = it.thumbnailUrl,
                    durationSeconds = it.durationSeconds,
                    viewCount = it.viewCount,
                    uploadedText = it.uploadedText,
                    isLive = it.isLive,
                    isShort = it.isShort,
                    isMusic = it.isMusic,
                )
            }
            File(context.filesDir, CACHE_FILE).writeText(json.encodeToString(payload))
        }
    }

    fun load(context: Context): List<VideoItem> {
        val file = File(context.filesDir, CACHE_FILE)
        if (!file.exists()) return emptyList()
        return runCatching {
            json.decodeFromString<List<CachedVideoJson>>(file.readText()).map {
                VideoItem(
                    id = it.id,
                    url = it.url,
                    title = it.title,
                    channelName = it.channelName,
                    channelUrl = it.channelUrl,
                    channelAvatarUrl = it.channelAvatarUrl,
                    thumbnailUrl = it.thumbnailUrl,
                    durationSeconds = it.durationSeconds,
                    viewCount = it.viewCount,
                    uploadedText = it.uploadedText,
                    isLive = it.isLive,
                    isShort = it.isShort,
                    isMusic = it.isMusic,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, CACHE_FILE).delete() }
    }
}
