package io.github.ytfloss.data.community

import android.content.Context
import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.TreeMap

@Serializable
data class PendingScrobble(
    val artist: String,
    val track: String,
    val timestampSec: Long,
    val durationSec: Long = 0L,
)

/**
 * Optional, HTTPS-only Last.fm scrobbler with offline retry queue.
 * Credentials are stored strictly locally in noBackupFilesDir and never logged.
 */
class LastFmClient(
    private val context: Context,
    private val client: OkHttpClient = OkHttpNewPipeDownloader.sharedClient,
) {
    private val prefsFile = File(context.noBackupFilesDir, CREDS_FILE)
    private val queueFile = File(context.noBackupFilesDir, QUEUE_FILE)
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Creds(
        val apiKey: String = "",
        val apiSecret: String = "",
        val sessionKey: String = "",
        val username: String = "",
    )

    @Volatile
    private var creds: Creds? = null

    fun isConnected(): Boolean {
        val c = loadCreds()
        return c.apiKey.isNotBlank() && c.apiSecret.isNotBlank() && c.sessionKey.isNotBlank()
    }

    fun connectedUsername(): String = loadCreds().username

    suspend fun authenticate(
        apiKey: String,
        apiSecret: String,
        username: String,
        password: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val k = apiKey.trim()
            val s = apiSecret.trim()
            val u = username.trim()
            val p = password
            require(k.isNotBlank() && s.isNotBlank() && u.isNotBlank() && p.isNotBlank()) {
                "All Last.fm fields are required"
            }
            val params = linkedMapOf(
                "method" to "auth.getMobileSession",
                "api_key" to k,
                "username" to u,
                "password" to p,
            )
            val sig = computeApiSig(params, s)
            val body = FormBody.Builder()
                .add("method", "auth.getMobileSession")
                .add("api_key", k)
                .add("username", u)
                .add("password", p)
                .add("api_sig", sig)
                .add("format", "json")
                .build()
            val req = Request.Builder().url(LASTFM_API_URL).post(body).build()
            client.newCall(req).execute().use { res ->
                val text = res.body?.string().orEmpty()
                val obj = json.parseToJsonElement(text).jsonObject
                if (!res.isSuccessful || obj.containsKey("error")) {
                    val msg = obj["message"]?.jsonPrimitive?.content ?: "HTTP ${res.code}"
                    error("Last.fm auth failed: $msg")
                }
                val sessionObj = obj["session"]?.jsonObject ?: error("Missing Last.fm session")
                val key = sessionObj["key"]?.jsonPrimitive?.content.orEmpty()
                val name = sessionObj["name"]?.jsonPrimitive?.content ?: u
                require(key.isNotBlank()) { "Empty session key returned" }
                saveCreds(Creds(apiKey = k, apiSecret = s, sessionKey = key, username = name))
                name
            }
        }
    }

    fun disconnect() {
        creds = null
        runCatching { if (prefsFile.exists()) prefsFile.delete() }
        runCatching { if (queueFile.exists()) queueFile.delete() }
    }

    suspend fun updateNowPlaying(artist: String, track: String, durationSec: Long) = withContext(Dispatchers.IO) {
        val c = loadCreds()
        if (c.sessionKey.isBlank() || c.apiKey.isBlank() || c.apiSecret.isBlank()) return@withContext
        val cleanArtist = artist.replace(" - Topic", "").trim()
        val cleanTrack = LrclibClient.cleanTrackTitle(track)
        if (cleanArtist.isBlank() || cleanTrack.isBlank()) return@withContext
        runCatching {
            val params = linkedMapOf(
                "method" to "track.updateNowPlaying",
                "api_key" to c.apiKey,
                "sk" to c.sessionKey,
                "artist" to cleanArtist,
                "track" to cleanTrack,
            )
            if (durationSec > 0L) params["duration"] = durationSec.toString()
            val sig = computeApiSig(params, c.apiSecret)
            val fb = FormBody.Builder()
            params.forEach { (k, v) -> fb.add(k, v) }
            fb.add("api_sig", sig)
            fb.add("format", "json")
            client.newCall(Request.Builder().url(LASTFM_API_URL).post(fb.build()).build()).execute().close()
        }
    }

    suspend fun scrobble(artist: String, track: String, timestampSec: Long, durationSec: Long) =
        withContext(Dispatchers.IO) {
            val c = loadCreds()
            if (c.sessionKey.isBlank() || c.apiKey.isBlank() || c.apiSecret.isBlank()) return@withContext
            val cleanArtist = artist.replace(" - Topic", "").trim()
            val cleanTrack = LrclibClient.cleanTrackTitle(track)
            if (cleanArtist.isBlank() || cleanTrack.isBlank()) return@withContext

            val item = PendingScrobble(cleanArtist, cleanTrack, timestampSec, durationSec)
            val sent = postScrobble(c, item)
            if (sent) {
                flushQueue(c)
            } else {
                enqueueOffline(item)
            }
        }

    fun pendingQueueSize(): Int = loadQueue().size

    private fun postScrobble(c: Creds, item: PendingScrobble): Boolean {
        return runCatching {
            val params = linkedMapOf(
                "method" to "track.scrobble",
                "api_key" to c.apiKey,
                "sk" to c.sessionKey,
                "artist" to item.artist,
                "track" to item.track,
                "timestamp" to item.timestampSec.toString(),
            )
            if (item.durationSec > 0L) params["duration"] = item.durationSec.toString()
            val sig = computeApiSig(params, c.apiSecret)
            val fb = FormBody.Builder()
            params.forEach { (k, v) -> fb.add(k, v) }
            fb.add("api_sig", sig)
            fb.add("format", "json")
            client.newCall(Request.Builder().url(LASTFM_API_URL).post(fb.build()).build()).execute().use { res ->
                res.isSuccessful
            }
        }.getOrDefault(false)
    }

    private fun flushQueue(c: Creds) {
        val queued = loadQueue()
        if (queued.isEmpty()) return
        val remaining = mutableListOf<PendingScrobble>()
        var keepGoing = true
        for (item in queued) {
            if (keepGoing && postScrobble(c, item)) {
                continue
            } else {
                keepGoing = false
                remaining.add(item)
            }
        }
        saveQueue(remaining)
    }

    private fun enqueueOffline(item: PendingScrobble) {
        val next = (loadQueue() + item).takeLast(MAX_QUEUE)
        saveQueue(next)
    }

    private fun loadQueue(): List<PendingScrobble> {
        if (!queueFile.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<PendingScrobble>>(queueFile.readText()) }.getOrDefault(emptyList())
    }

    private fun saveQueue(list: List<PendingScrobble>) {
        runCatching {
            queueFile.parentFile?.mkdirs()
            queueFile.writeText(json.encodeToString(list))
        }
    }

    private fun loadCreds(): Creds {
        creds?.let { return it }
        if (!prefsFile.exists()) return Creds()
        return runCatching { json.decodeFromString<Creds>(prefsFile.readText()) }
            .getOrDefault(Creds())
            .also { creds = it }
    }

    private fun saveCreds(c: Creds) {
        creds = c
        runCatching {
            prefsFile.parentFile?.mkdirs()
            prefsFile.writeText(json.encodeToString(c))
            prefsFile.setReadable(false, false)
            prefsFile.setReadable(true, true)
            prefsFile.setWritable(false, false)
            prefsFile.setWritable(true, true)
        }
    }

    companion object {
        const val LASTFM_API_URL = "https://ws.audioscrobbler.com/2.0/"
        private const val CREDS_FILE = "lastfm_creds.json"
        private const val QUEUE_FILE = "lastfm_queue.json"
        private const val MAX_QUEUE = 200

        /**
         * Standard Last.fm API signature: sorted key+value concatenation + secret, MD5 lowercase hex.
         */
        fun computeApiSig(params: Map<String, String>, secret: String): String {
            val sorted = TreeMap(params)
            val raw = buildString {
                sorted.forEach { (k, v) ->
                    if (k != "format" && k != "callback") {
                        append(k).append(v)
                    }
                }
                append(secret)
            }
            val digest = MessageDigest.getInstance("MD5").digest(raw.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
