package io.github.ytfloss.security

import android.content.Context
import android.os.Build
import io.github.ytfloss.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CrashReportEntry(
    val fileName: String,
    val timestampMs: Long,
    val summary: String,
    val content: String,
)

/**
 * Local-only, privacy-first crash report recorder (zero automatic uploads or telemetry).
 * Captures uncaught exceptions into filesDir/crash_reports/ capped at the latest 15 logs
 * so users can inspect, copy, share, or voluntarily open a GitHub issue.
 */
object CrashReporter {
    private const val CRASH_DIR = "crash_reports"
    private const val MAX_REPORTS = 15
    private const val PREF_NAME = "crash_reporter_prefs"
    private const val KEY_UNREAD_CRASH = "unread_crash_file"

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
        return dir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("crash_") && it.name.endsWith(".txt") }
            ?.sortedByDescending { it.lastModified() }
            ?.mapNotNull { file ->
                runCatching {
                    val text = file.readText()
                    val ts = file.name.removePrefix("crash_").removeSuffix(".txt").toLongOrNull()
                        ?: file.lastModified()
                    val summary = extractSummary(text)
                    CrashReportEntry(
                        fileName = file.name,
                        timestampMs = ts,
                        summary = summary,
                        content = text,
                    )
                }.getOrNull()
            }
            .orEmpty()
    }

    fun deleteReport(context: Context, fileName: String) {
        val safeName = File(fileName).name
        if (!safeName.startsWith("crash_") || !safeName.endsWith(".txt")) return
        runCatching { File(crashDir(context), safeName).delete() }
    }

    fun clearAll(context: Context) {
        runCatching {
            crashDir(context).listFiles()?.forEach { it.delete() }
        }
    }

    fun buildGitHubIssueUrl(entry: CrashReportEntry): String {
        val title = URLEncoder.encode("[Crash] ${entry.summary.take(80)}", "UTF-8")
        val truncatedBody = entry.content.take(3500)
        val body = URLEncoder.encode(
            "### Local Crash Report\n```\n$truncatedBody\n```\n\n### Steps to reproduce\n1. ",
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
