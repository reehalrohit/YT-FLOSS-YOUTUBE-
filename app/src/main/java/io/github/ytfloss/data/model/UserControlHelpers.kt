package io.github.ytfloss.data.model

import java.util.Locale

object UserControlHelpers {

    fun parseBlockedKeywords(raw: String): List<String> {
        return raw.split(",", "\n", ";")
            .map { it.trim().lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun filterFeedVideos(
        videos: List<VideoItem>,
        hideShorts: Boolean,
        blockedKeywordsRaw: String,
    ): List<VideoItem> {
        val keywords = parseBlockedKeywords(blockedKeywordsRaw)
        return videos.filter { video ->
            if (hideShorts && video.isShort) return@filter false
            if (keywords.isNotEmpty()) {
                val haystack = "${video.title} ${video.channelName}".lowercase(Locale.ROOT)
                if (keywords.any { kw -> haystack.contains(kw) }) return@filter false
            }
            true
        }
    }

    private val BLOCKED_YTDLP_FLAGS = setOf(
        "--exec",
        "--exec-before-download",
        "--config-location",
        "--config-locations",
        "--plugin-dirs",
        "--batch-file",
        "-a",
        "--load-info-json",
        "--cookies",
        "--cookies-from-browser",
        "--paths",
        "-p",
        "--output",
        "-o",
        "--write-pages",
        "--print-to-file",
    )

    /**
     * Splits user-entered yt-dlp CLI arguments safely (handling simple quoted strings)
     * and strips dangerous flags that could execute commands or read arbitrary files.
     */
    fun parseCustomArgs(rawArgs: String): List<String> = sanitizeCustomArgs(rawArgs).first

    fun sanitizeCustomArgs(rawArgs: String): Pair<List<String>, List<String>> {
        if (rawArgs.isBlank()) return emptyList<String>() to emptyList()
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inQuote: Char? = null
        for (ch in rawArgs.trim()) {
            when {
                inQuote != null -> {
                    if (ch == inQuote) inQuote = null else current.append(ch)
                }
                ch == '"' || ch == '\'' -> inQuote = ch
                ch.isWhitespace() -> {
                    if (current.isNotEmpty()) {
                        tokens.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) tokens.add(current.toString())

        val safe = mutableListOf<String>()
        val blocked = mutableListOf<String>()
        var skipNextValue = false
        for (token in tokens) {
            if (skipNextValue) {
                skipNextValue = false
                continue
            }
            val flagName = token.substringBefore("=").lowercase(Locale.ROOT)
            if (flagName in BLOCKED_YTDLP_FLAGS) {
                blocked.add(flagName)
                if (!token.contains("=")) skipNextValue = true
            } else {
                safe.add(token)
            }
        }
        return safe to blocked
    }

    fun sanitizeBaseUrl(raw: String, fallback: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return fallback
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.startsWith("https://")) return trimmed
        if (lower.startsWith("http://")) {
            val host = trimmed.substringAfter("://")
                .substringBefore("/")
                .substringBefore("?")
                .substringBefore(":")
                .lowercase(Locale.ROOT)
            return if (host == "localhost" || host == "127.0.0.1") {
                trimmed
            } else {
                "https://" + trimmed.substringAfter("://")
            }
        }
        return "https://$trimmed"
    }

    fun resolveNetworkAwareHeight(
        isMetered: Boolean,
        wifiHeight: Int,
        mobileHeight: Int,
    ): Int = if (isMetered) mobileHeight else wifiHeight

    fun formatSleepCountdown(remainingMs: Long): String {
        if (remainingMs <= 0L) return ""
        val totalSec = (remainingMs / 1000L).coerceAtLeast(0L)
        val mins = totalSec / 60
        val secs = totalSec % 60
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun computeBufferedProgress(bufferedPositionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L || bufferedPositionMs <= 0L) return 0f
        return (bufferedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun computeBufferedAheadMs(bufferedPositionMs: Long, positionMs: Long): Long {
        if (bufferedPositionMs <= 0L) return 0L
        return (bufferedPositionMs - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    fun formatBufferBadge(bufferedAheadMs: Long, isBuffering: Boolean): String {
        if (isBuffering) return "Buffering…"
        val secs = (bufferedAheadMs / 1000L).coerceAtLeast(0L)
        if (secs <= 0L) return ""
        return if (secs >= 60L) {
            val m = secs / 60L
            val s = secs % 60L
            if (s == 0L) "+${m}m buf" else "+${m}m ${s}s buf"
        } else {
            "+${secs}s buf"
        }
    }

    fun formatBytesCompact(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            safe >= 1024L -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
            else -> "$safe B"
        }
    }

    fun findActiveChapter(chapters: List<ChapterItem>, positionSeconds: Long): ChapterItem? {
        if (chapters.isEmpty() || positionSeconds < 0L) return null
        return chapters
            .filter { it.startSeconds <= positionSeconds }
            .maxByOrNull { it.startSeconds }
    }

    /**
     * Formats how far behind the live edge the viewer is (e.g. "-0:42", "-2:15", "-1:04:20").
     */
    fun formatLiveBehindLabel(liveOffsetMs: Long): String {
        val secs = (liveOffsetMs / 1000L).coerceAtLeast(0L)
        if (secs < 1L) return ""
        val h = secs / 3600L
        val m = (secs % 3600L) / 60L
        val s = secs % 60L
        return if (h > 0L) {
            String.format(Locale.US, "-%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "-%d:%02d", m, s)
        }
    }

    fun isNearLiveEdge(liveOffsetMs: Long, thresholdMs: Long = 12_000L): Boolean =
        liveOffsetMs <= thresholdMs

    fun computeLiveOffsetFromWindow(dvrDurationMs: Long, currentPosMs: Long): Long {
        if (dvrDurationMs <= 0L) return 0L
        return (dvrDurationMs - currentPosMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    }

    /**
     * Computes a clamped live DVR seek target. Returns null if seeking forward
     * into the live edge threshold so callers can snap cleanly with seekToDefaultPosition().
     */
    fun computeLiveSeekTarget(
        currentPosMs: Long,
        deltaMs: Long,
        dvrDurationMs: Long,
        liveSnapThresholdMs: Long = 4_000L,
    ): Long? {
        val rawTarget = (currentPosMs + deltaMs).coerceAtLeast(0L)
        if (dvrDurationMs > 0L && deltaMs > 0L && rawTarget >= (dvrDurationMs - liveSnapThresholdMs)) {
            return null
        }
        return if (dvrDurationMs > 0L) rawTarget.coerceAtMost(dvrDurationMs) else rawTarget
    }
}
