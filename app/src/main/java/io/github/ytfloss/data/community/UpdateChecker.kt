package io.github.ytfloss.data.community

import io.github.ytfloss.data.extractor.OkHttpNewPipeDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class ReleaseInfo(
    val tagName: String,
    val releaseUrl: String,
    val notes: String,
    val isUpdateAvailable: Boolean,
    val apkDownloadUrl: String? = null,
    val checksumsUrl: String? = null,
    val isMandatory: Boolean = false,
    val minRequiredVersion: String? = null,
)

class UpdateChecker(
    private val client: OkHttpClient = OkHttpNewPipeDownloader.sharedClient,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(currentVersion: String, preferredAbi: String = "arm64-v8a"): Result<ReleaseInfo> =
        withContext(Dispatchers.IO) {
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
                    val assets = runCatching {
                        kotlinx.serialization.json.Json.parseToJsonElement(
                            obj["assets"]?.toString().orEmpty(),
                        )
                    }.getOrNull()
                    var matchedApk: String? = null
                    var universalApk: String? = null
                    var checksumsUrl: String? = null
                    if (assets is kotlinx.serialization.json.JsonArray) {
                        for (elem in assets) {
                            val assetObj = runCatching { elem.jsonObject }.getOrNull() ?: continue
                            val name = assetObj["name"]?.jsonPrimitive?.content.orEmpty()
                            val url = assetObj["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
                            if (url.isBlank()) continue
                            when {
                                name == "checksums.txt" -> checksumsUrl = url
                                name.contains("-$preferredAbi.apk") -> matchedApk = url
                                name == "yt-floss-$tag.apk" -> universalApk = url
                            }
                        }
                    }
                    val minReq = parseMinRequiredVersion(notes)
                    val updateAvailable = isNewerVersion(currentVersion, tag)
                    val mandatory = updateAvailable && isMandatoryUpdate(currentVersion, tag, notes)
                    ReleaseInfo(
                        tagName = tag,
                        releaseUrl = htmlUrl,
                        notes = notes,
                        isUpdateAvailable = updateAvailable,
                        apkDownloadUrl = matchedApk ?: universalApk,
                        checksumsUrl = checksumsUrl,
                        isMandatory = mandatory,
                        minRequiredVersion = minReq,
                    )
                }
            }
        }

    suspend fun downloadAndVerifyApk(
        info: ReleaseInfo,
        destFile: File,
        onProgress: (Float) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val apkUrl = info.apkDownloadUrl?.takeIf { it.startsWith("https://") }
                ?: error("No HTTPS APK asset found for this release")
            val checksumsUrl = info.checksumsUrl?.takeIf { it.startsWith("https://") }
                ?: error("Missing checksums.txt for SHA-256 verification")
            val expectedFileName = apkUrl.substringAfterLast('/')

            val checksumsText = client.newCall(Request.Builder().url(checksumsUrl).get().build()).execute().use { res ->
                if (!res.isSuccessful) error("Failed to fetch checksums.txt (HTTP ${res.code})")
                res.body?.string().orEmpty()
            }
            val expectedHash = parseChecksumForFile(checksumsText, expectedFileName)
                ?: error("SHA-256 entry for $expectedFileName not found in checksums.txt")

            destFile.parentFile?.mkdirs()
            val hasher = MessageDigest.getInstance("SHA-256")
            client.newCall(Request.Builder().url(apkUrl).get().build()).execute().use { res ->
                if (!res.isSuccessful) error("APK download failed (HTTP ${res.code})")
                val body = res.body ?: error("Empty APK response")
                val total = body.contentLength()
                var downloaded = 0L
                var lastReport = 0L
                body.byteStream().use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buf = ByteArray(32 * 1024)
                        var read: Int
                        while (input.read(buf).also { read = it } != -1) {
                            hasher.update(buf, 0, read)
                            output.write(buf, 0, read)
                            downloaded += read
                            if (total > 0 && (downloaded - lastReport > 256 * 1024 || downloaded == total)) {
                                lastReport = downloaded
                                onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }

            val actualHash = hasher.digest().joinToString("") { "%02x".format(it) }
            if (!MessageDigest.isEqual(expectedHash.lowercase().toByteArray(), actualHash.toByteArray())) {
                destFile.delete()
                error("SHA-256 verification failed! Expected $expectedHash but got $actualHash")
            }
            destFile
        }
    }

    companion object {
        private val MANDATORY_TAG_REGEX = Regex("""\[(MANDATORY|REQUIRED)]""", RegexOption.IGNORE_CASE)
        private val MIN_VERSION_REGEX = Regex("""\[MIN_VERSION:\s*(v?\d+(?:\.\d+)*)]""", RegexOption.IGNORE_CASE)

        fun parseMinRequiredVersion(notes: String): String? =
            MIN_VERSION_REGEX.find(notes)?.groupValues?.getOrNull(1)?.trim()

        fun isMandatoryUpdate(currentVersion: String, latestTag: String, notes: String): Boolean {
            if (!isNewerVersion(currentVersion, latestTag)) return false
            if (MANDATORY_TAG_REGEX.containsMatchIn(notes)) return true
            val minVer = parseMinRequiredVersion(notes)
            return minVer != null && isNewerVersion(currentVersion, minVer)
        }

        fun stripControlTags(notes: String): String =
            notes.replace(MANDATORY_TAG_REGEX, "")
                .replace(MIN_VERSION_REGEX, "")
                .replace(Regex("""\n{3,}"""), "\n\n")
                .trim()

        fun parseChecksumForFile(checksumsText: String, fileName: String): String? {
            return checksumsText.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.endsWith(" $fileName") || it.endsWith("*$fileName") }
                ?.substringBefore(' ')
                ?.trim()
                ?.takeIf { it.length == 64 }
        }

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
