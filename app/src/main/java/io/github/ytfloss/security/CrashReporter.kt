package io.github.ytfloss.security

import android.content.Context
import android.os.Build
import io.github.ytfloss.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CrashReportEntry(
    val fileName: String,
    val timestampMs: Long,
    val summary: String,
    val content: String,
    val isUploaded: Boolean = false,
)

data class CrashUploadResult(
    val sent: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
    val lastError: String? = null,
)

/**
 * Privacy-first crash report recorder with optional automatic HTTPS webhook upload
 * (Discord, Slack, ntfy, or generic JSON collector) and one-tap GitHub Issue reporting.
 * Captures uncaught exceptions into filesDir/crash_reports/ capped at the latest 15 logs.
 */
object CrashReporter {
    private const val CRASH_DIR = "crash_reports"
    private const val MAX_REPORTS = 15
    private const val MAX_UPLOADED_TRACKED = 60
    private const val PREF_NAME = "crash_reporter_prefs"
    private const val KEY_UNREAD_CRASH = "unread_crash_file"
    private const val KEY_UPLOADED_FILES = "uploaded_crash_files"

    private val REDACT_COOKIE_HEADER = Regex(
        """(?i)(cookie|set-cookie|authorization|x-goog-authuser|sapisidhash)\s*[:=]\s*[^\r\n]+""",
    )
    private val REDACT_SENSITIVE_PARAM = Regex(
        """(?i)([?&](?:sig|signature|lsig|pot|token|access_token|key|api_key|sapisid|hsid|ssid|apisid)=)[^&\s]+""",
    )
    private val REDACT_GOOGLEVIDEO_URL = Regex(
        """https?://[a-z0-9.\-]*googlevideo\.com/[^\s"'<>]+""",
        RegexOption.IGNORE_CASE,
    )

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appContext = context.applicationContext
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val reportFile = saveCrashReport(appContext, thread.name, throwable)
                    appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(KEY_UNREAD_CRASH, reportFile.name)
                        .commit()
                }
                previous?.uncaughtException(thread, throwable)
            }
            installed = true
        }
    }

    fun consumeUnreadCrashFlag(context: Context): String? {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val fileName = prefs.getString(KEY_UNREAD_CRASH, null)
        if (!fileName.isNullOrBlank()) {
            prefs.edit().remove(KEY_UNREAD_CRASH).apply()
        }
        return fileName
    }

    private fun saveCrashReport(context: Context, threadName: String, throwable: Throwable): File {
        val dir = crashDir(context)
        dir.mkdirs()
        val now = System.currentTimeMillis()
        val fileName = "crash_$now.txt"
        val body = formatCrashReport(
            appVersion = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            androidRelease = Build.VERSION.RELEASE ?: "unknown",
            sdkInt = Build.VERSION.SDK_INT,
            device = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            threadName = threadName,
            throwable = throwable,
            timestampMs = now,
        )
        val outFile = File(dir, fileName)
        outFile.writeText(body)
        pruneOldReports(dir)
        return outFile
    }

    fun listReports(context: Context): List<CrashReportEntry> {
        val dir = crashDir(context)
        if (!dir.exists()) return emptyList()
        val uploaded = getUploadedFiles(context)
        return dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("crash_") && it.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { file ->
                readFileEntry(file, uploaded)
            }
            .orEmpty()
    }

    fun readReportByName(context: Context, fileName: String): CrashReportEntry? {
        val safeName = File(fileName).name
        if (!safeName.startsWith("crash_") || !safeName.endsWith(".txt")) return null
        val file = File(crashDir(context), safeName)
        if (!file.exists() || !file.isFile) return null
        return readFileEntry(file, getUploadedFiles(context))
    }

    private fun readFileEntry(file: File, uploaded: Set<String>): CrashReportEntry? = runCatching {
        val text = file.readText()
        val ts = file.name.removePrefix("crash_").removeSuffix(".txt").toLongOrNull()
            ?: file.lastModified()
        CrashReportEntry(
            fileName = file.name,
            timestampMs = ts,
            summary = extractSummary(text),
            content = text,
            isUploaded = file.name in uploaded,
        )
    }.getOrNull()

    fun deleteReport(context: Context, fileName: String) {
        val safeName = File(fileName).name
        if (!safeName.startsWith("crash_") || !safeName.endsWith(".txt")) return
        runCatching { File(crashDir(context), safeName).delete() }
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val updated = prefs.getStringSet(KEY_UPLOADED_FILES, emptySet()).orEmpty() - safeName
        prefs.edit().putStringSet(KEY_UPLOADED_FILES, updated).apply()
    }

    fun clearAll(context: Context) {
        runCatching {
            crashDir(context).listFiles()?.forEach { it.delete() }
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_UPLOADED_FILES)
            .apply()
    }

    private fun getUploadedFiles(context: Context): Set<String> =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_UPLOADED_FILES, emptySet())
            .orEmpty()
            .toSet()

    private fun markUploaded(context: Context, fileName: String) {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(KEY_UPLOADED_FILES, emptySet()).orEmpty().toMutableList()
        if (fileName !in current) {
            current.add(fileName)
            val trimmed = if (current.size > MAX_UPLOADED_TRACKED) {
                current.takeLast(MAX_UPLOADED_TRACKED)
            } else {
                current
            }
            prefs.edit().putStringSet(KEY_UPLOADED_FILES, trimmed.toSet()).apply()
        }
    }

    /**
     * Validates an optional crash-report webhook URL. Requires HTTPS and rejects
     * embedded userInfo credentials or malformed URLs.
     */
    fun validateWebhookUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        if (uri.host.isNullOrBlank()) return null
        if (!uri.rawUserInfo.isNullOrBlank()) return null
        return trimmed
    }

    /**
     * Scrubs potential secrets, cookies, tokens, and signed googlevideo URLs before
     * sending crash reports off-device or pre-filling a public GitHub issue.
     */
    fun sanitizeForUpload(rawText: String): String = rawText
        .replace(REDACT_COOKIE_HEADER) { m -> "${m.groupValues[1]}: [REDACTED]" }
        .replace(REDACT_SENSITIVE_PARAM) { m -> "${m.groupValues[1]}[REDACTED]" }
        .replace(REDACT_GOOGLEVIDEO_URL, "[REDACTED_STREAM_URL]")

    /**
     * Formats a crash report payload to match Discord webhooks, Slack webhooks,
     * ntfy topics, or generic JSON HTTPS collectors.
     */
    fun buildWebhookPayload(entry: CrashReportEntry, endpointUrl: String): Pair<String, String> {
        val uri = runCatching { URI(endpointUrl) }.getOrNull()
        val host = uri?.host?.lowercase(Locale.ROOT).orEmpty()
        val path = uri?.path?.lowercase(Locale.ROOT).orEmpty()
        val sanitized = sanitizeForUpload(entry.content)

        return when {
            (host == "discord.com" || host == "discordapp.com" || host.endsWith(".discord.com")) &&
                path.contains("/webhooks/") -> {
                val snippet = sanitized.take(1850)
                val body = buildJsonObject {
                    put("content", "**YT Floss Crash Report**\n```\n$snippet\n```")
                }.toString()
                "application/json; charset=utf-8" to body
            }

            host == "hooks.slack.com" -> {
                val snippet = sanitized.take(2800)
                val body = buildJsonObject {
                    put("text", "*YT Floss Crash Report*\n```\n$snippet\n```")
                }.toString()
                "application/json; charset=utf-8" to body
            }

            host == "ntfy.sh" || host.startsWith("ntfy.") || path.contains("/ntfy") -> {
                "text/plain; charset=utf-8" to sanitized.take(4000)
            }

            else -> {
                val body = buildJsonObject {
                    put("app", "YT Floss")
                    put("fileName", entry.fileName)
                    put("timestampMs", entry.timestampMs)
                    put("summary", sanitizeForUpload(entry.summary))
                    put("report", sanitized.take(8000))
                }.toString()
                "application/json; charset=utf-8" to body
            }
        }
    }

    suspend fun uploadPendingReports(
        context: Context,
        client: OkHttpClient,
        webhookUrl: String,
    ): CrashUploadResult = withContext(Dispatchers.IO) {
        val safeUrl = validateWebhookUrl(webhookUrl)
            ?: return@withContext CrashUploadResult(lastError = "Invalid HTTPS webhook URL")
        val reports = listReports(context)
        val pending = reports.filter { !it.isUploaded }
        if (pending.isEmpty()) {
            return@withContext CrashUploadResult(skipped = reports.size)
        }

        var sent = 0
        var failed = 0
        var lastErr: String? = null

        for (entry in pending) {
            val res = postReport(client, safeUrl, entry)
            res.onSuccess {
                markUploaded(context, entry.fileName)
                sent++
            }.onFailure { err ->
                failed++
                lastErr = err.message ?: err::class.java.simpleName
            }
        }
        CrashUploadResult(
            sent = sent,
            failed = failed,
            skipped = reports.size - pending.size,
            lastError = lastErr,
        )
    }

    suspend fun sendTestReport(
        client: OkHttpClient,
        webhookUrl: String,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val safeUrl = validateWebhookUrl(webhookUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid HTTPS webhook URL"))
        val testEntry = CrashReportEntry(
            fileName = "crash_test.txt",
            timestampMs = System.currentTimeMillis(),
            summary = "TestReport: Webhook verification",
            content = buildString {
                appendLine("YT Floss Crash Report (Test)")
                appendLine("============================")
                appendLine("App: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                appendLine("Android: ${Build.VERSION.RELEASE ?: "unknown"} (API ${Build.VERSION.SDK_INT})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}".trim())
                appendLine("Exception: TestReport: Webhook verification succeeded")
            },
        )
        postReport(client, safeUrl, testEntry)
    }

    private fun postReport(
        client: OkHttpClient,
        safeUrl: String,
        entry: CrashReportEntry,
    ): Result<Int> = runCatching {
        val (contentType, payload) = buildWebhookPayload(entry, safeUrl)
        val builder = Request.Builder()
            .url(safeUrl)
            .header("User-Agent", "YT-Floss/${BuildConfig.VERSION_NAME}")
            .post(payload.toRequestBody(contentType.toMediaType()))
        val host = runCatching { URI(safeUrl).host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        if (host == "ntfy.sh" || host.startsWith("ntfy.")) {
            builder.header("Title", "YT Floss Crash: ${entry.summary.take(60)}")
            builder.header("Tags", "warning")
        }
        client.newCall(builder.build()).execute().use { res ->
            if (!res.isSuccessful) {
                throw IllegalStateException("HTTP ${res.code} ${res.message}".trim())
            }
            res.code
        }
    }

    fun buildGitHubIssueUrl(entry: CrashReportEntry): String {
        val safeSummary = sanitizeForUpload(entry.summary).take(80)
        val title = URLEncoder.encode("[Crash] $safeSummary", "UTF-8")
        val truncatedBody = sanitizeForUpload(entry.content).take(3500)
        val body = URLEncoder.encode(
            "### Crash Report\n```\n$truncatedBody\n```\n\n### Steps to reproduce\n1. ",
            "UTF-8",
        )
        return "https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/issues/new?title=$title&body=$body"
    }

    fun formatCrashReport(
        appVersion: String,
        versionCode: Int,
        androidRelease: String,
        sdkInt: Int,
        device: String,
        threadName: String,
        throwable: Throwable,
        timestampMs: Long = System.currentTimeMillis(),
    ): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date(timestampMs))
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val summaryLine = "${throwable::class.java.simpleName}: ${throwable.message.orEmpty().trim()}"
            .trimEnd(':', ' ')
        return buildString {
            appendLine("YT Floss Crash Report")
            appendLine("=====================")
            appendLine("Time: $dateStr")
            appendLine("App: v$appVersion ($versionCode)")
            appendLine("Android: $androidRelease (API $sdkInt)")
            appendLine("Device: $device")
            appendLine("Thread: $threadName")
            appendLine("Exception: $summaryLine")
            appendLine()
            appendLine("Stack Trace:")
            append(sw.toString().trim())
            appendLine()
        }
    }

    fun extractSummary(reportText: String): String {
        return reportText.lineSequence()
            .firstOrNull { it.startsWith("Exception:") }
            ?.removePrefix("Exception:")
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "Unexpected crash"
    }

    private fun pruneOldReports(dir: File) {
        val files = dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("crash_") && it.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        files.drop(MAX_REPORTS).forEach { runCatching { it.delete() } }
    }

    private fun crashDir(context: Context): File = File(context.filesDir, CRASH_DIR)
}
