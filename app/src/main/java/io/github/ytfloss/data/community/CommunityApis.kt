package io.github.ytfloss.data.community

import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class SponsorSegment(
    val category: String,
    val startMs: Long,
    val endMs: Long,
    val uuid: String = "",
) {
    val label: String
        get() = when (category) {
            "sponsor" -> "Sponsor"
            "selfpromo" -> "Self-promotion"
            "interaction" -> "Interaction reminder"
            "intro" -> "Intro"
            "outro" -> "Outro"
            "preview" -> "Preview / Recap"
            "music_offtopic" -> "Non-music section"
            "filler" -> "Filler tangent"
            else -> category.replace('_', ' ').replaceFirstChar { it.uppercase() }
        }
}

data class DislikeStats(
    val likes: Long = -1L,
    val dislikes: Long = -1L,
    val viewCount: Long = -1L,
)

data class DeArrowOverride(
    val title: String? = null,
    val thumbnailUrl: String? = null,
)

class CommunityApis(
    private val client: OkHttpClient = OkHttpNewPipeDownloader.sharedClient,
) {
    private data class DeArrowCacheEntry(val value: DeArrowOverride?)

    private val json = Json { ignoreUnknownKeys = true }
    private val deArrowCache = ConcurrentHashMap<String, DeArrowCacheEntry>()
    private val rydCache = ConcurrentHashMap<String, DislikeStats>()

    private fun <V : Any> putBounded(map: ConcurrentHashMap<String, V>, key: String, value: V, maxSize: Int = MAX_CACHE_ENTRIES) {
        if (map.size >= maxSize) {
            val iter = map.keys.iterator()
            var removed = 0
            while (iter.hasNext() && removed < maxSize / 4) {
                iter.next()
                iter.remove()
                removed++
            }
        }
        map[key] = value
    }

    fun clearCaches() {
        deArrowCache.clear()
        rydCache.clear()
    }

    suspend fun getSponsorSegments(
        videoId: String,
        categories: List<String> = DEFAULT_SPONSOR_CATEGORIES,
        baseUrl: String = "https://sponsor.ajay.app",
    ): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (videoId.length != 11) return@withContext emptyList()
        val host = io.github.ytfloss.data.model.UserControlHelpers.sanitizeBaseUrl(baseUrl, "https://sponsor.ajay.app")
        val catsParam = categories.joinToString(",") { "\"$it\"" }
        val url = "$host/api/skipSegments?videoID=$videoId&categories=[$catsParam]"
        runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use emptyList()
                val body = res.body?.string().orEmpty()
                parseSponsorSegments(body)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun getReturnYouTubeDislike(videoId: String): DislikeStats? = withContext(Dispatchers.IO) {
        if (videoId.length != 11) return@withContext null
        rydCache[videoId]?.let { return@withContext it }
        val url = "https://returnyoutubedislikeapi.com/votes?videoId=$videoId"
        runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string().orEmpty()
                val stats = parseDislikeStats(body)
                if (stats != null) putBounded(rydCache, videoId, stats)
                stats
            }
        }.getOrNull()
    }

    suspend fun getDeArrowOverride(videoId: String): DeArrowOverride? = withContext(Dispatchers.IO) {
        if (videoId.length != 11) return@withContext null
        deArrowCache[videoId]?.let { return@withContext it.value }
        val url = "https://sponsor.ajay.app/api/branding?videoID=$videoId"
        val result = runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string().orEmpty()
                parseDeArrow(body, videoId)
            }
        }.getOrNull()
        putBounded(deArrowCache, videoId, DeArrowCacheEntry(result))
        result
    }

    internal fun parseSponsorSegments(rawJson: String): List<SponsorSegment> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            json.parseToJsonElement(rawJson).jsonArray.mapNotNull { elem ->
                val obj = elem.jsonObject
                val segArr = obj["segment"]?.jsonArray ?: return@mapNotNull null
                if (segArr.size < 2) return@mapNotNull null
                val startSec = segArr[0].jsonPrimitive.content.toDoubleOrNull() ?: return@mapNotNull null
                val endSec = segArr[1].jsonPrimitive.content.toDoubleOrNull() ?: return@mapNotNull null
                val category = obj["category"]?.jsonPrimitive?.content ?: "sponsor"
                val uuid = obj["UUID"]?.jsonPrimitive?.content.orEmpty()
                SponsorSegment(
                    category = category,
                    startMs = (startSec * 1000.0).toLong(),
                    endMs = (endSec * 1000.0).toLong(),
                    uuid = uuid,
                )
            }.sortedBy { it.startMs }
        }.getOrDefault(emptyList())
    }

    internal fun parseDislikeStats(rawJson: String): DislikeStats? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            DislikeStats(
                likes = obj["likes"]?.jsonPrimitive?.content?.toLongOrNull() ?: -1L,
                dislikes = obj["dislikes"]?.jsonPrimitive?.content?.toLongOrNull() ?: -1L,
                viewCount = obj["viewCount"]?.jsonPrimitive?.content?.toLongOrNull() ?: -1L,
            )
        }.getOrNull()
    }

    internal fun parseDeArrow(rawJson: String, videoId: String): DeArrowOverride? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val title = obj["titles"]?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.get("title")?.jsonPrimitive?.content
                ?.replace(">", "")
                ?.trim()
                ?.takeIf { it.isNotBlank() }

            val thumbObj = obj["thumbnails"]?.jsonArray?.firstOrNull()?.jsonObject
            val thumbTimestamp = thumbObj?.get("timestamp")?.jsonPrimitive?.content?.toDoubleOrNull()
            val thumbnailUrl = if (thumbTimestamp != null) {
                "https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=$videoId&time=$thumbTimestamp"
            } else {
                null
            }

            if (title == null && thumbnailUrl == null) null
            else DeArrowOverride(title = title, thumbnailUrl = thumbnailUrl)
        }.getOrNull()
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 200
        val DEFAULT_SPONSOR_CATEGORIES = listOf(
            "sponsor",
            "selfpromo",
            "interaction",
            "intro",
            "outro",
            "preview",
            "music_offtopic",
        )
    }
}
