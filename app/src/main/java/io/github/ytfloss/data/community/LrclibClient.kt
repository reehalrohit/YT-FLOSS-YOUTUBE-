package io.github.ytfloss.data.community

import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import io.github.ytfloss.data.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class LyricsResult(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String = "",
    val trackName: String = "",
    val artistName: String = "",
)

class LrclibClient(
    private val client: OkHttpClient = OkHttpNewPipeDownloader.sharedClient,
) {
    private data class LyricsCacheEntry(val value: LyricsResult?)

    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, LyricsCacheEntry>()

    fun clearCache() {
        cache.clear()
    }

    suspend fun fetchLyrics(
        trackTitle: String,
        artistName: String,
        durationSeconds: Long = 0L,
    ): LyricsResult? = withContext(Dispatchers.IO) {
        val cleanTitle = cleanTrackTitle(trackTitle)
        val cacheKey = "${cleanTitle.lowercase()}|${artistName.lowercase()}"
        cache[cacheKey]?.let { return@withContext it.value }

        val encodedTrack = URLEncoder.encode(cleanTitle, "UTF-8")
        val encodedArtist = URLEncoder.encode(artistName.replace(" - Topic", "").trim(), "UTF-8")
        val durParam = if (durationSeconds > 0L) "&duration=$durationSeconds" else ""
        val url = "https://lrclib.net/api/get?track_name=$encodedTrack&artist_name=$encodedArtist$durParam"

        val result = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "YT-Floss/${io.github.ytfloss.BuildConfig.VERSION_NAME} (https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-)")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val body = res.body?.string().orEmpty()
                parseLyricsResponse(body)
            }
        }.getOrNull()

        if (cache.size >= MAX_LYRICS_CACHE_ENTRIES) {
            val iter = cache.keys.iterator()
            var removed = 0
            while (iter.hasNext() && removed < MAX_LYRICS_CACHE_ENTRIES / 4) {
                iter.next()
                iter.remove()
                removed++
            }
        }
        cache[cacheKey] = LyricsCacheEntry(result)
        result
    }

    internal fun parseLyricsResponse(rawJson: String): LyricsResult? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val obj = json.parseToJsonElement(rawJson).jsonObject
            val synced = obj["syncedLyrics"]?.jsonPrimitive?.content.orEmpty()
            val plain = obj["plainLyrics"]?.jsonPrimitive?.content.orEmpty()
            if (synced.isBlank() && plain.isBlank()) return@runCatching null
            LyricsResult(
                syncedLines = parseLrc(synced),
                plainLyrics = plain,
                trackName = obj["trackName"]?.jsonPrimitive?.content.orEmpty(),
                artistName = obj["artistName"]?.jsonPrimitive?.content.orEmpty(),
            )
        }.getOrNull()
    }

    companion object {
        private const val MAX_LYRICS_CACHE_ENTRIES = 120
        private val LRC_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")
        private val NOISE_REGEX = Regex(
            """\s*[\(\[](?:official|lyric|lyrics|audio|video|hd|4k|hq|visualizer|mv|remastered).*?[\)\]]""",
            RegexOption.IGNORE_CASE,
        )

        fun cleanTrackTitle(raw: String): String = raw.replace(NOISE_REGEX, "").trim().ifBlank { raw.trim() }

        fun parseLrc(lrc: String): List<LyricLine> {
            if (lrc.isBlank()) return emptyList()
            return lrc.lineSequence().mapNotNull { line ->
                val match = LRC_REGEX.find(line.trim()) ?: return@mapNotNull null
                val min = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                val sec = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                val fracRaw = match.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> fracRaw.toLong() * 100L
                    2 -> fracRaw.toLong() * 10L
                    else -> fracRaw.take(3).toLong()
                }
                val text = match.groupValues[4].trim()
                if (text.isBlank()) return@mapNotNull null
                LyricLine(timeMs = min * 60_000L + sec * 1_000L + ms, text = text)
            }.sortedBy { it.timeMs }.toList()
        }
    }
}
