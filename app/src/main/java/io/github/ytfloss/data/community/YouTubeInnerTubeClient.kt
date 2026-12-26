package io.github.ytfloss.data.community

import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.security.YouTubeCookieStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Locale

data class AccountPlaylistSummary(
    val playlistId: String,
    val title: String,
    val itemCountHint: Int = 0,
)

/**
 * Authenticated, HTTPS-only YouTube Web InnerTube client used strictly when the user
 * opts into signing in with their Google/YouTube account cookies.
 *
 * Fetches personalized Home recommendations (FEwhat_to_watch), Watch History (FEhistory),
 * Subscriptions feed (FEsubscriptions), saved Playlists (FEplaylist_aggregation / FElibrary),
 * Watch Later (VLWL), and Liked Videos (VLLL). Cookies & SAPISID are never logged.
 */
class YouTubeInnerTubeClient(
    private val cookieStore: YouTubeCookieStore,
    private val client: OkHttpClient = OkHttpNewPipeDownloader.sharedClient,
) {
    suspend fun fetchHomeRecommendations(regionCode: String = "IN"): Result<List<VideoItem>> =
        browseVideos("FEwhat_to_watch", regionCode, maxItems = 60)

    suspend fun fetchWatchHistory(regionCode: String = "IN"): Result<List<VideoItem>> =
        browseVideos("FEhistory", regionCode, maxItems = 80)

    suspend fun fetchSubscriptionsFeed(regionCode: String = "IN"): Result<List<VideoItem>> =
        browseVideos("FEsubscriptions", regionCode, maxItems = 60)

    suspend fun fetchPlaylistVideos(playlistId: String, regionCode: String = "IN"): Result<List<VideoItem>> {
        val cleanId = playlistId.trim().removePrefix("VL")
        if (cleanId.isBlank()) return Result.success(emptyList())
        return browseVideos("VL$cleanId", regionCode, maxItems = 120)
    }

    suspend fun fetchAccountPlaylists(regionCode: String = "IN"): Result<List<AccountPlaylistSummary>> {
        val first = browseJson("FEplaylist_aggregation", regionCode)
            .map { parsePlaylists(it) }
        if (first.isSuccess && !first.getOrNull().isNullOrEmpty()) {
            return first
        }
        return browseJson("FElibrary", regionCode).map { parsePlaylists(it) }
    }

    private suspend fun browseVideos(
        browseId: String,
        regionCode: String,
        maxItems: Int,
    ): Result<List<VideoItem>> = browseJson(browseId, regionCode).map { root ->
        parseVideos(root, maxItems = maxItems)
    }

    private suspend fun browseJson(
        browseId: String,
        regionCode: String,
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        runCatching {
            val cookieHeader = cookieStore.cookieHeaderForUrl(BROWSE_URL)
            require(!cookieHeader.isNullOrBlank()) { "Sign in to sync YouTube account data" }

            val gl = regionCode.trim().uppercase(Locale.ROOT).ifBlank { "IN" }
            val bodyJson = buildJsonObject {
                putJsonObject("context") {
                    putJsonObject("client") {
                        put("clientName", "WEB")
                        put("clientVersion", WEB_CLIENT_VERSION)
                        put("hl", "en")
                        put("gl", gl)
                    }
                }
                put("browseId", browseId)
            }.toString()

            val reqBuilder = Request.Builder()
                .url(BROWSE_URL)
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", OkHttpNewPipeDownloader.USER_AGENT)
                .header("Accept", "application/json")
                .header("Origin", ORIGIN)
                .header("X-Origin", ORIGIN)
                .header("X-Goog-AuthUser", "0")
                .header("Cookie", cookieHeader)

            cookieStore.getSapisid()?.takeIf { it.isNotBlank() }?.let { sapisid ->
                reqBuilder.header("Authorization", YouTubeCookieStore.buildSapisidHashHeader(sapisid, ORIGIN))
            }

            client.newCall(reqBuilder.build()).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    error("YouTube sync failed (HTTP ${res.code}) for $browseId")
                }
                json.parseToJsonElement(text).jsonObject
            }
        }
    }

    companion object {
        private const val ORIGIN = "https://www.youtube.com"
        private const val BROWSE_URL = "https://www.youtube.com/youtubei/v1/browse?prettyPrint=false"
        private const val WEB_CLIENT_VERSION = "2.20250301.00.00"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val json = Json { ignoreUnknownKeys = true }

        private val VIDEO_RENDERER_KEYS = setOf(
            "videoRenderer",
            "compactVideoRenderer",
            "gridVideoRenderer",
            "playlistVideoRenderer",
            "videoWithContextRenderer",
        )

        private val PLAYLIST_RENDERER_KEYS = setOf(
            "playlistRenderer",
            "gridPlaylistRenderer",
        )

        private val BUILTIN_PLAYLIST_IDS = setOf("WL", "LL", "LM", "RDMM")

        fun parseVideos(root: JsonObject, maxItems: Int = 100): List<VideoItem> {
            val out = linkedMapOf<String, VideoItem>()
            fun walk(node: JsonElement) {
                if (out.size >= maxItems) return
                when (node) {
                    is JsonObject -> {
                        for ((k, v) in node) {
                            if (out.size >= maxItems) return
                            if (k in VIDEO_RENDERER_KEYS && v is JsonObject) {
                                parseVideoRenderer(v)?.let { item ->
                                    out.putIfAbsent(item.id, item)
                                }
                            } else {
                                walk(v)
                            }
                        }
                    }
                    is JsonArray -> {
                        for (child in node) {
                            if (out.size >= maxItems) return
                            walk(child)
                        }
                    }
                    else -> Unit
                }
            }
            walk(root)
            return out.values.toList()
        }

        fun parsePlaylists(root: JsonObject, maxItems: Int = 30): List<AccountPlaylistSummary> {
            val out = linkedMapOf<String, AccountPlaylistSummary>()
            fun walk(node: JsonElement) {
                if (out.size >= maxItems) return
                when (node) {
                    is JsonObject -> {
                        for ((k, v) in node) {
                            if (out.size >= maxItems) return
                            when {
                                k in PLAYLIST_RENDERER_KEYS && v is JsonObject -> {
                                    parsePlaylistRenderer(v)?.let { pl ->
                                        if (pl.playlistId !in BUILTIN_PLAYLIST_IDS) {
                                            out.putIfAbsent(pl.playlistId, pl)
                                        }
                                    }
                                }
                                k == "lockupViewModel" && v is JsonObject -> {
                                    parseLockupPlaylist(v)?.let { pl ->
                                        if (pl.playlistId !in BUILTIN_PLAYLIST_IDS) {
                                            out.putIfAbsent(pl.playlistId, pl)
                                        }
                                    }
                                }
                                else -> walk(v)
                            }
                        }
                    }
                    is JsonArray -> {
                        for (child in node) {
                            if (out.size >= maxItems) return
                            walk(child)
                        }
                    }
                    else -> Unit
                }
            }
            walk(root)
            return out.values.toList()
        }

        private fun parseVideoRenderer(obj: JsonObject): VideoItem? {
            val videoId = obj.str("videoId")?.takeIf { it.length >= 6 } ?: return null
            val title = extractText(obj["title"] ?: obj["headline"]).ifBlank { return null }
            val channel = extractText(
                obj["ownerText"] ?: obj["shortBylineText"] ?: obj["longBylineText"],
            )
            val channelUrl = extractBrowseUrl(
                obj["ownerText"] ?: obj["shortBylineText"] ?: obj["longBylineText"],
            )
            val durationText = extractText(obj["lengthText"])
            val durationSec = obj.str("lengthSeconds")?.toLongOrNull()
                ?: parseDurationText(durationText)
            val viewText = extractText(obj["viewCountText"] ?: obj["shortViewCountText"])
            val uploaded = extractText(obj["publishedTimeText"])
            val isLive = hasLiveBadge(obj) || viewText.contains("watching", ignoreCase = true)
            val thumb = extractLargestThumbnail(obj["thumbnail"])
                ?: if (videoId.length == 11) "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" else null
            return VideoItem(
                id = videoId,
                url = "https://www.youtube.com/watch?v=$videoId",
                title = title,
                channelName = channel,
                channelUrl = channelUrl,
                thumbnailUrl = thumb,
                durationSeconds = if (isLive) 0L else durationSec,
                viewCount = if (isLive) -1L else parseViewCountText(viewText),
                uploadedText = uploaded,
                isLive = isLive,
            )
        }

        private fun parsePlaylistRenderer(obj: JsonObject): AccountPlaylistSummary? {
            val id = obj.str("playlistId")?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val title = extractText(obj["title"]).ifBlank { return null }
            val count = obj.str("videoCount")?.filter { it.isDigit() }?.toIntOrNull()
                ?: extractText(obj["videoCountText"]).filter { it.isDigit() }.toIntOrNull()
                ?: 0
            return AccountPlaylistSummary(playlistId = id, title = title, itemCountHint = count)
        }

        private fun parseLockupPlaylist(obj: JsonObject): AccountPlaylistSummary? {
            val contentType = obj.str("contentType").orEmpty()
            val id = obj.str("contentId")?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val looksLikePlaylist = contentType.contains("PLAYLIST", ignoreCase = true) ||
                id.startsWith("PL") || id.startsWith("FL") || id.startsWith("OLAK")
            if (!looksLikePlaylist) return null
            val title = obj["metadata"]?.objOrNull()
                ?.get("lockupMetadataViewModel")?.objOrNull()
                ?.get("title")?.objOrNull()
                ?.str("content")
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: return null
            return AccountPlaylistSummary(playlistId = id, title = title, itemCountHint = 0)
        }

        private fun extractText(elem: JsonElement?): String {
            val obj = elem as? JsonObject ?: return ""
            obj.str("simpleText")?.takeIf { it.isNotBlank() }?.let { return it }
            obj.str("content")?.takeIf { it.isNotBlank() }?.let { return it }
            val runs = obj["runs"] as? JsonArray ?: return ""
            return runs.mapNotNull { (it as? JsonObject)?.str("text") }.joinToString("").trim()
        }

        private fun extractBrowseUrl(elem: JsonElement?): String {
            val runs = (elem as? JsonObject)?.get("runs") as? JsonArray ?: return ""
            val nav = (runs.firstOrNull() as? JsonObject)?.get("navigationEndpoint") as? JsonObject ?: return ""
            val browseId = (nav["browseEndpoint"] as? JsonObject)?.str("browseId").orEmpty()
            return if (browseId.startsWith("UC")) "https://www.youtube.com/channel/$browseId" else ""
        }

        private fun extractLargestThumbnail(elem: JsonElement?): String? {
            val thumbs = (elem as? JsonObject)?.get("thumbnails") as? JsonArray ?: return null
            var bestUrl: String? = null
            var bestWidth = -1
            for (item in thumbs) {
                val obj = item as? JsonObject ?: continue
                val url = obj.str("url")?.takeIf { it.isNotBlank() } ?: continue
                val width = obj.str("width")?.toIntOrNull() ?: 0
                if (width >= bestWidth) {
                    bestWidth = width
                    bestUrl = if (url.startsWith("//")) "https:$url" else url
                }
            }
            return bestUrl
        }

        private fun hasLiveBadge(obj: JsonObject): Boolean {
            val badges = obj["badges"] as? JsonArray ?: return false
            return badges.any { badge ->
                val text = badge.toString()
                text.contains("BADGE_STYLE_TYPE_LIVE_NOW") || text.contains("\"LIVE\"")
            }
        }

        fun parseDurationText(raw: String): Long {
            val clean = raw.trim()
            if (clean.isEmpty() || !clean.contains(":")) return 0L
            val parts = clean.split(":").mapNotNull { it.trim().toLongOrNull() }
            if (parts.isEmpty()) return 0L
            return when (parts.size) {
                2 -> parts[0] * 60L + parts[1]
                3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
                else -> 0L
            }
        }

        fun parseViewCountText(raw: String): Long {
            val clean = raw.trim().uppercase(Locale.ROOT)
                .replace("VIEWS", "")
                .replace("VIEW", "")
                .replace(",", "")
                .trim()
            if (clean.isEmpty()) return -1L
            val mult = when {
                clean.endsWith("B") -> 1_000_000_000.0
                clean.endsWith("M") -> 1_000_000.0
                clean.endsWith("K") -> 1_000.0
                else -> 1.0
            }
            val numStr = clean.trimEnd('B', 'M', 'K').trim()
            val value = numStr.toDoubleOrNull() ?: return -1L
            return (value * mult).toLong().coerceAtLeast(0L)
        }

        private fun JsonObject.str(key: String): String? =
            runCatching { this[key]?.jsonPrimitive?.content }.getOrNull()

        private fun JsonElement.objOrNull(): JsonObject? = this as? JsonObject
    }
}
