package io.github.ytfloss.util

import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val YOUTUBE_ID_REGEX = Regex(
        """(?:youtube\.com/(?:watch\?v=|embed/|shorts/|live/|music\?v=)|youtu\.be/)([A-Za-z0-9_-]{11})"""
    )

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.length == 11 && trimmed.matches(Regex("^[A-Za-z0-9_-]{11}$"))) {
            return trimmed
        }
        return YOUTUBE_ID_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
    }

    fun isYouTubeUrl(input: String): Boolean {
        val lower = input.lowercase(Locale.ROOT)
        return lower.contains("youtube.com") ||
            lower.contains("youtu.be") ||
            lower.contains("music.youtube.com")
    }

    fun formatDuration(totalSeconds: Long): String {
        if (totalSeconds <= 0L) return "0:00"
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatCount(count: Long): String {
        if (count < 0L) return ""
        val value = abs(count)
        return when {
            value >= 1_000_000_000L -> trimDecimal(value / 1_000_000_000.0) + "B"
            value >= 1_000_000L -> trimDecimal(value / 1_000_000.0) + "M"
            value >= 1_000L -> trimDecimal(value / 1_000.0) + "K"
            else -> value.toString()
        }
    }

    fun formatViews(count: Long): String {
        if (count < 0L) return ""
        return "${formatCount(count)} views"
    }

    fun formatSubscribers(count: Long): String {
        if (count < 0L) return ""
        return "${formatCount(count)} subscribers"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes >= 1_073_741_824L -> String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
            bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
            bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }

    fun formatMetadataLine(channel: String, viewCount: Long, uploadedText: String): String {
        return buildList {
            if (channel.isNotBlank()) add(channel)
            val views = formatViews(viewCount)
            if (views.isNotBlank()) add(views)
            if (uploadedText.isNotBlank()) add(uploadedText)
        }.joinToString(" • ")
    }

    fun formatEta(etaSeconds: Long): String {
        if (etaSeconds <= 0L) return ""
        return if (etaSeconds >= 60) {
            "${etaSeconds / 60}m ${etaSeconds % 60}s left"
        } else {
            "${etaSeconds}s left"
        }
    }

    fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(80).ifBlank { "video" }
    }

    private fun trimDecimal(v: Double): String {
        val formatted = String.format(Locale.US, "%.1f", v)
        return formatted.removeSuffix(".0")
    }
}
