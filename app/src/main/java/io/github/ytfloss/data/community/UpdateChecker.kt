package io.github.ytfloss.data.community

import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request

data class ReleaseInfo(
    val tagName: String,
    val releaseUrl: String,
    val notes: String,
    val isUpdateAvailable: Boolean,
)

class UpdateChecker(
    private val client: OkHttpClient = OkHttpNewPipeDownloader.defaultClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(currentVersion: String): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/reehalrohit/YT-FLOSS-YOUTUBE-/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "YT-Floss/$currentVersion")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("GitHub API HTTP ${res.code}")
                val body = res.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                val tag = obj["tag_name"]?.jsonPrimitive?.content.orEmpty()
                val htmlUrl = obj["html_url"]?.jsonPrimitive?.content
                    ?: "https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/releases/latest"
                val notes = obj["body"]?.jsonPrimitive?.content.orEmpty()
                ReleaseInfo(
                    tagName = tag,
                    releaseUrl = htmlUrl,
                    notes = notes,
                    isUpdateAvailable = isNewerVersion(currentVersion, tag),
                )
            }
        }
    }

    companion object {
        fun isNewerVersion(current: String, latest: String): Boolean {
            val curParts = parseSemver(current)
            val latParts = parseSemver(latest)
            val maxLen = maxOf(curParts.size, latParts.size)
            for (i in 0 until maxLen) {
                val c = curParts.getOrElse(i) { 0 }
                val l = latParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        }

        private fun parseSemver(raw: String): List<Int> {
            return raw.trim()
                .removePrefix("v")
                .substringBefore("-")
                .split(".")
                .map { it.toIntOrNull() ?: 0 }
        }
    }
}
