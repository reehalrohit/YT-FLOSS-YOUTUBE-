package io.github.ytfloss.data.community

import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import io.github.ytfloss.data.model.VideoItem
import io.github.ytfloss.security.YouTubeCookieStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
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

data class AccountProfile(
    val name: String,
    val handle: String = "",
    val avatarUrl: String? = null,
)

/**
 * Authenticated, HTTPS-only YouTube Web InnerTube client used strictly when the user
 * opts into signing in with their Google/YouTube account cookies.
 *
 * Syncs:
 * - Account profile name / handle / avatar (account/account_menu)
 * - Personalized Home recommendations (FEwhat_to_watch)
 * - Watch History (FEhistory, up to 2 pages)
 * - Subscribed channels list (FEchannels, up to 2 pages) & feed (FEsubscriptions)
 * - Saved custom playlists (FEplaylist_aggregation / FElibrary -> VL<id>)
 * - Watch Later (VLWL), Liked Videos (VLLL), and Liked Music (VLLM)
 *
 * Cookies & SAPISID are never logged or sent outside https://www.youtube.com.
 */
class YouTubeInnerTubeClient internal constructor(
    private val cookieHeaderProvider: (url: String) -> String?,
    private val authorizationHeaderProvider: (origin: String) -> String?,
    private val client: OkHttpClient,
) {
    constructor(
        cookieStore: YouTubeCookieStore,
        client: OkHttpClient = OkHttpNewPipeDownloader.sharedClient,
    ) : this(
        cookieHeaderProvider = { url -> cookieStore.cookieHeaderForUrl(url) },
        authorizationHeaderProvider = { origin -> cookieStore.buildAuthorizationHeader(origin) },
        client = client,
    )

    class SessionExpiredException(message: String = SESSION_EXPIRED_MESSAGE) : IllegalStateException(message)

    suspend fun fetchAccountProfile(regionCode: String = "IN"): Result<AccountProfile?> =
        postInnerTube(ACCOUNT_MENU_URL, browseId = null, continuation = null, regionCode = regionCode)
            .mapCatching {
                ensureLoggedIn(it)
                parseAccountProfile(it)
            }

    suspend fun fetchHomeRecommendations(regionCode: String = "IN"): Result<List<VideoItem>> =
        browseVideos("FEwhat_to_watch", regionCode, maxItems = 80, followPages = 1)

    suspend fun fetchWatchHistory(regionCode: String = "IN"): Result<List<VideoItem>> =
        browseVideos("FEhistory", regionCode, maxItems = 150, followPages = 2)

    suspend fun fetchSubscriptionsFeed(regionCode: String = "IN"): Result<List<VideoItem>> =
        browseVideos("FEsubscriptions", regionCode, maxItems = 80, followPages = 1)

    suspend fun fetchSubscribedChannels(regionCode: String = "IN"): Result<List<SubscriptionEntity>> =
        runCatching {
            val out = linkedMapOf<String, SubscriptionEntity>()
            val first = browseJson("FEchannels", regionCode).getOrThrow()
            ensureLoggedIn(first)
            parseChannels(first).forEach { out.putIfAbsent(it.channelUrl, it) }

            val nextToken = extractContinuationToken(first)
            if (!nextToken.isNullOrBlank() && out.size < 200) {
                browseContinuationJson(nextToken, regionCode).getOrNull()?.let { page2 ->
                    parseChannels(page2).forEach { out.putIfAbsent(it.channelUrl, it) }
                }
            }
            out.values.toList()
        }

    suspend fun fetchPlaylistVideos(playlistId: String, regionCode: String = "IN"): Result<List<VideoItem>> {
        val cleanId = playlistId.trim().removePrefix("VL")
        if (cleanId.isBlank()) return Result.success(emptyList())
        return browseVideos("VL$cleanId", regionCode, maxItems = 200, followPages = 2)
    }

    suspend fun fetchAccountPlaylists(regionCode: String = "IN"): Result<List<AccountPlaylistSummary>> {
        val first = browseJson("FEplaylist_aggregation", regionCode)
            .mapCatching { root ->
                ensureLoggedIn(root)
                parsePlaylists(root)
            }
        if (first.isSuccess && !first.getOrNull().isNullOrEmpty()) {
            return first
        }
        val firstError = first.exceptionOrNull()
        if (firstError != null && isSessionExpiredError(firstError)) {
            return Result.failure(firstError)
        }
        return browseJson("FElibrary", regionCode).mapCatching { root ->
            ensureLoggedIn(root)
            parsePlaylists(root)
        }
    }

    private suspend fun browseVideos(
        browseId: String,
        regionCode: String,
        maxItems: Int,
        followPages: Int = 1,
    ): Result<List<VideoItem>> = runCatching {
        val out = linkedMapOf<String, VideoItem>()
        var current = browseJson(browseId, regionCode).getOrThrow()
        ensureLoggedIn(current)
        parseVideos(current, maxItems = maxItems).forEach { out.putIfAbsent(it.id, it) }

        var pagesFetched = 1
        while (pagesFetched < followPages && out.size < maxItems) {
            val token = extractContinuationToken(current) ?: break
            val nextPage = browseContinuationJson(token, regionCode).getOrNull() ?: break
            val before = out.size
            parseVideos(nextPage, maxItems = maxItems - before).forEach { out.putIfAbsent(it.id, it) }
            if (out.size == before) break
            current = nextPage
            pagesFetched++
        }
        out.values.toList()
    }

    private suspend fun browseJson(browseId: String, regionCode: String): Result<JsonObject> =
        postInnerTube(BROWSE_URL, browseId = browseId, continuation = null, regionCode = regionCode)

    private suspend fun browseContinuationJson(token: String, regionCode: String): Result<JsonObject> =
        postInnerTube(BROWSE_URL, browseId = null, continuation = token, regionCode = regionCode)

    private suspend fun postInnerTube(
        url: String,
        browseId: String?,
        continuation: String?,
        regionCode: String,
    ): Result<JsonObject> = withContext(Dispatchers.IO) {
        runCatching {
            val cookieHeader = cookieHeaderProvider(url)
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
                if (!browseId.isNullOrBlank()) put("browseId", browseId)
                if (!continuation.isNullOrBlank()) put("continuation", continuation)
            }.toString()

            val reqBuilder = Request.Builder()
                .url(url)
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .header("User-Agent", OkHttpNewPipeDownloader.USER_AGENT)
                .header("Accept", "application/json")
                .header("Origin", ORIGIN)
                .header("X-Origin", ORIGIN)
                .header("X-Youtube-Client-Name", "1")
                .header("X-Youtube-Client-Version", WEB_CLIENT_VERSION)
                .header("X-Goog-AuthUser", "0")
                .header("Cookie", cookieHeader)

            authorizationHeaderProvider(ORIGIN)?.takeIf { it.isNotBlank() }?.let { authHeader ->
                reqBuilder.header("Authorization", authHeader)
            }

            client.newCall(reqBuilder.build()).execute().use { res ->
                val text = res.body?.string().orEmpty()
                if (res.code == 401 || res.code == 403) {
                    throw SessionExpiredException("YouTube session expired (HTTP ${res.code}) — sign in again")
                }
                if (!res.isSuccessful) {
                    error("YouTube sync failed (HTTP ${res.code})")
                }
                json.parseToJsonElement(text).jsonObject
            }
        }
    }

    private fun ensureLoggedIn(root: JsonObject) {
        if (isLoggedOutResponse(root)) {
            throw SessionExpiredException()
        }
    }

    companion object {
        const val SESSION_EXPIRED_MESSAGE = "YouTube session expired — please sign in again in YouTube Account"
        private const val ORIGIN = "https://www.youtube.com"
        private const val BROWSE_URL = "https://www.youtube.com/youtubei/v1/browse?prettyPrint=false"
        private const val ACCOUNT_MENU_URL = "https://www.youtube.com/youtubei/v1/account/account_menu?prettyPrint=false"
        private const val WEB_CLIENT_VERSION = "2.20250301.00.00"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val json = Json { ignoreUnknownKeys = true }

        fun isSessionExpiredError(err: Throwable?): Boolean =
            err is SessionExpiredException ||
                err?.message?.contains("session expired", ignoreCase = true) == true

        private val VIDEO_RENDERER_KEYS = setOf(
            "videoRenderer",
            "compactVideoRenderer",
            "gridVideoRenderer",
            "playlistVideoRenderer",
            "videoWithContextRenderer",
        )

        private val CHANNEL_RENDERER_KEYS = setOf(
            "channelRenderer",
            "gridChannelRenderer",
        )

        private val PLAYLIST_RENDERER_KEYS = setOf(
            "playlistRenderer",
            "gridPlaylistRenderer",
        )

        private val BUILTIN_PLAYLIST_IDS = setOf("WL", "LL", "LM", "RDMM")

        fun isLoggedOutResponse(root: JsonObject): Boolean {
            val responseCtx = root["responseContext"]?.objOrNull() ?: return false
            if (responseCtx["mainAppWebResponseContext"]?.objOrNull()?.get("loggedOut")?.jsonPrimitive?.booleanOrNull == true) {
                return true
            }
            val serviceParams = responseCtx["serviceTrackingParams"] as? JsonArray ?: return false
            return serviceParams.any { entry ->
                val params = entry.objOrNull()?.get("params") as? JsonArray ?: return@any false
                params.any { p ->
                    val po = p.objOrNull() ?: return@any false
                    po.str("key") == "logged_in" && po.str("value") == "0"
                }
            }
        }

        fun extractContinuationToken(root: JsonObject): String? {
            var found: String? = null
            fun walk(node: JsonElement) {
                if (found != null) return
                when (node) {
                    is JsonObject -> {
                        val contItem = node["continuationItemRenderer"]?.objOrNull()
                        if (contItem != null) {
                            val token = contItem["continuationEndpoint"]?.objOrNull()
                                ?.get("continuationCommand")?.objOrNull()
                                ?.str("token")
                                ?.takeIf { it.isNotBlank() }
                            if (token != null) {
                                found = token
                                return
                            }
                        }
                        for ((_, v) in node) {
                            if (found != null) return
                            walk(v)
                        }
                    }
                    is JsonArray -> for (child in node) {
                        if (found != null) return
                        walk(child)
                    }
                    else -> Unit
                }
            }
            walk(root)
            return found
        }

        fun parseAccountProfile(root: JsonObject): AccountProfile? {
            var result: AccountProfile? = null
            fun walk(node: JsonElement) {
                if (result != null) return
                when (node) {
                    is JsonObject -> {
                        val header = node["activeAccountHeaderRenderer"]?.objOrNull()
                        if (header != null) {
                            val name = extractText(header["accountName"]).trim()
                            val handle = extractText(header["channelHandle"]).trim()
                            val avatar = extractLargestThumbnail(header["accountPhoto"])
                            if (name.isNotBlank()) {
                                result = AccountProfile(name = name, handle = handle, avatarUrl = avatar)
                                return
                            }
                        }
                        for ((_, v) in node) {
                            if (result != null) return
                            walk(v)
                        }
                    }
                    is JsonArray -> for (child in node) {
                        if (result != null) return
                        walk(child)
                    }
                    else -> Unit
                }
            }
            walk(root)
            return result
        }

        fun parseVideos(root: JsonObject, maxItems: Int = 100): List<VideoItem> {
            val out = linkedMapOf<String, VideoItem>()
            fun walk(node: JsonElement) {
                if (out.size >= maxItems) return
                when (node) {
                    is JsonObject -> {
                        for ((k, v) in node) {
                            if (out.size >= maxItems) return
                            when {
                                k in VIDEO_RENDERER_KEYS && v is JsonObject -> {
                                    parseVideoRenderer(v)?.let { item ->
                                        out.putIfAbsent(item.id, item)
                                    }
                                }
                                k == "lockupViewModel" && v is JsonObject -> {
                                    parseLockupVideo(v)?.let { item ->
                                        out.putIfAbsent(item.id, item)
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

        fun parseChannels(root: JsonObject, maxItems: Int = 200): List<SubscriptionEntity> {
            val out = linkedMapOf<String, SubscriptionEntity>()
            fun walk(node: JsonElement) {
                if (out.size >= maxItems) return
                when (node) {
                    is JsonObject -> {
                        for ((k, v) in node) {
                            if (out.size >= maxItems) return
                            if (k in CHANNEL_RENDERER_KEYS && v is JsonObject) {
                                parseChannelRenderer(v)?.let { ch ->
                                    out.putIfAbsent(ch.channelUrl, ch)
                                }
                            } else {
                                walk(v)
                            }
                        }
                    }
                    is JsonArray -> for (child in node) {
                        if (out.size >= maxItems) return
                        walk(child)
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

        private fun parseLockupVideo(obj: JsonObject): VideoItem? {
            val contentType = obj.str("contentType").orEmpty()
            if (!contentType.contains("VIDEO", ignoreCase = true)) return null
            val videoId = obj.str("contentId")?.trim()?.takeIf { it.length == 11 } ?: return null
            val meta = obj["metadata"]?.objOrNull()?.get("lockupMetadataViewModel")?.objOrNull() ?: return null
            val title = meta["title"]?.objOrNull()?.str("content")?.trim()?.takeIf { it.isNotBlank() } ?: return null
            val rows = meta["metadata"]?.objOrNull()
                ?.get("contentMetadataViewModel")?.objOrNull()
                ?.get("metadataRows") as? JsonArray
            val channel = rows?.firstOrNull()?.objOrNull()
                ?.get("metadataParts")?.let { it as? JsonArray }
                ?.firstOrNull()?.objOrNull()
                ?.get("text")?.objOrNull()
                ?.str("content").orEmpty()
            val statsParts = rows?.getOrNull(1)?.objOrNull()
                ?.get("metadataParts") as? JsonArray
            val viewText = statsParts?.getOrNull(0)?.objOrNull()?.get("text")?.objOrNull()?.str("content").orEmpty()
            val uploaded = statsParts?.getOrNull(1)?.objOrNull()?.get("text")?.objOrNull()?.str("content").orEmpty()
            val thumb = extractLargestThumbnail(
                obj["contentImage"]?.objOrNull()?.get("thumbnailViewModel")?.objOrNull()?.get("image"),
            ) ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
            val isLive = viewText.contains("watching", ignoreCase = true)
            return VideoItem(
                id = videoId,
                url = "https://www.youtube.com/watch?v=$videoId",
                title = title,
                channelName = channel,
                thumbnailUrl = thumb,
                viewCount = if (isLive) -1L else parseViewCountText(viewText),
                uploadedText = uploaded,
                isLive = isLive,
            )
        }

        private fun parseChannelRenderer(obj: JsonObject): SubscriptionEntity? {
            val channelId = obj.str("channelId")?.trim()?.takeIf { it.startsWith("UC") } ?: return null
            val name = extractText(obj["title"]).trim().ifBlank { return null }
            val avatar = extractLargestThumbnail(obj["thumbnail"])
            val subText = extractText(obj["subscriberCountText"]).ifBlank { extractText(obj["videoCountText"]) }
            val subCount = parseSubscriberCountText(subText)
            return SubscriptionEntity(
                channelUrl = "https://www.youtube.com/channel/$channelId",
                name = name,
                avatarUrl = avatar,
                subscriberCount = subCount,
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
            val obj = elem as? JsonObject ?: return null
            val thumbs = (obj["thumbnails"] ?: obj["sources"]) as? JsonArray ?: return null
            var bestUrl: String? = null
            var bestWidth = -1
            for (item in thumbs) {
                val thumbObj = item as? JsonObject ?: continue
                val url = thumbObj.str("url")?.takeIf { it.isNotBlank() } ?: continue
                val width = thumbObj.str("width")?.toIntOrNull() ?: 0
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

        fun parseSubscriberCountText(raw: String): Long {
            val clean = raw.trim().uppercase(Locale.ROOT)
                .replace("SUBSCRIBERS", "")
                .replace("SUBSCRIBER", "")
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
