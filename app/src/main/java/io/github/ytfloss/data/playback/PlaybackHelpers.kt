package io.github.ytfloss.data.playback

import java.util.Locale

/**
 * Pure JVM-testable playback helpers for error classification, retry decisions,
 * and UI formatting shared by MainViewModel, PlaybackService, and PlayerScreen.
 */
object PlaybackHelpers {

    private val TRANSIENT_IO_ERROR_NAMES = setOf(
        "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED",
        "ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT",
        "ERROR_CODE_TIMEOUT",
    )

    fun isExpiredStreamHttpCode(httpCode: Int?): Boolean =
        httpCode == 403 || httpCode == 410

    fun isTransientServerHttpCode(httpCode: Int?): Boolean =
        httpCode == 408 || httpCode == 429 || (httpCode != null && httpCode in 500..599)

    fun isTransientNetworkError(errorCodeName: String, httpCode: Int? = null): Boolean =
        errorCodeName in TRANSIENT_IO_ERROR_NAMES || isTransientServerHttpCode(httpCode)

    fun isCacheRelatedError(errorCodeName: String, causeClassName: String?): Boolean {
        if (errorCodeName == "ERROR_CODE_UNSPECIFIED" || errorCodeName == "ERROR_CODE_IO_UNSPECIFIED") {
            return true
        }
        return causeClassName?.contains("Cache", ignoreCase = true) == true
    }

    fun formatPlaybackErrorMessage(
        baseMessage: String?,
        errorCodeName: String,
        causeClassName: String?,
        causeMessage: String?,
    ): String {
        val base = baseMessage?.takeIf { it.isNotBlank() } ?: errorCodeName
        val causeHint = causeClassName?.takeIf { it.isNotBlank() }?.let { cls ->
            val detail = causeMessage?.takeIf { it.isNotBlank() }?.take(80)
            if (detail != null) "$cls: $detail" else cls
        }
        return if (causeHint != null && base.contains("Unexpected runtime error", ignoreCase = true)) {
            "$base ($causeHint)"
        } else {
            base
        }
    }

    fun formatSpeedLabel(speed: Float): String {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        val rounded = (clamped * 100f).toInt()
        return when {
            rounded % 100 == 0 -> "${rounded / 100}x"
            rounded % 10 == 0 -> String.format(Locale.US, "%.1fx", clamped)
            else -> String.format(Locale.US, "%.2fx", clamped)
        }
    }

    fun resolveSeekStepProgress(currentProgress: Float, deltaMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return currentProgress.coerceIn(0f, 1f)
        val deltaFrac = deltaMs.toFloat() / durationMs.toFloat()
        return (currentProgress + deltaFrac).coerceIn(0f, 1f)
    }
}
