package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.playback.PlaybackHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V0328PlaybackUiTest {

    @Test
    fun errorClassificationCoversExpiredTransientAndCacheErrors() {
        assertTrue(PlaybackHelpers.isExpiredStreamHttpCode(403))
        assertTrue(PlaybackHelpers.isExpiredStreamHttpCode(410))
        assertFalse(PlaybackHelpers.isExpiredStreamHttpCode(null))
        assertFalse(PlaybackHelpers.isExpiredStreamHttpCode(404))
        assertFalse(PlaybackHelpers.isExpiredStreamHttpCode(500))

        assertTrue(PlaybackHelpers.isTransientNetworkError("ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT"))
        assertTrue(PlaybackHelpers.isTransientNetworkError("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"))
        assertTrue(PlaybackHelpers.isTransientNetworkError("ERROR_CODE_IO_BAD_HTTP_STATUS", httpCode = 503))
        assertFalse(PlaybackHelpers.isTransientNetworkError("ERROR_CODE_IO_BAD_HTTP_STATUS", httpCode = 403))
        assertFalse(PlaybackHelpers.isTransientNetworkError("ERROR_CODE_DECODING_FAILED", httpCode = null))

        assertTrue(PlaybackHelpers.isCacheRelatedError("ERROR_CODE_IO_UNSPECIFIED", null))
        assertTrue(PlaybackHelpers.isCacheRelatedError("ERROR_CODE_UNSPECIFIED", null))
        assertTrue(PlaybackHelpers.isCacheRelatedError("ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE", "CacheException"))
        assertFalse(PlaybackHelpers.isCacheRelatedError("ERROR_CODE_IO_BAD_HTTP_STATUS", "InvalidResponseCodeException"))
    }

    @Test
    fun playbackErrorFormatterIncludesCauseHintOnlyForGenericRuntimeErrors() {
        val generic = PlaybackHelpers.formatPlaybackErrorMessage(
            baseMessage = "Unexpected runtime error",
            errorCodeName = "ERROR_CODE_UNSPECIFIED",
            causeClassName = "IllegalStateException",
            causeMessage = "Decoder dropped frame",
        )
        assertEquals("Unexpected runtime error (IllegalStateException: Decoder dropped frame)", generic)

        val specific = PlaybackHelpers.formatPlaybackErrorMessage(
            baseMessage = "Source error",
            errorCodeName = "ERROR_CODE_IO_BAD_HTTP_STATUS",
            causeClassName = "InvalidResponseCodeException",
            causeMessage = "Response code: 403",
        )
        assertEquals("Source error", specific)

        val blank = PlaybackHelpers.formatPlaybackErrorMessage(
            baseMessage = "   ",
            errorCodeName = "ERROR_CODE_TIMEOUT",
            causeClassName = null,
            causeMessage = null,
        )
        assertEquals("ERROR_CODE_TIMEOUT", blank)
    }

    @Test
    fun speedLabelAndSeekStepFormattingStayClean() {
        assertEquals("1x", PlaybackHelpers.formatSpeedLabel(1.0f))
        assertEquals("2x", PlaybackHelpers.formatSpeedLabel(2.0f))
        assertEquals("1.5x", PlaybackHelpers.formatSpeedLabel(1.5f))
        assertEquals("1.25x", PlaybackHelpers.formatSpeedLabel(1.25f))
        assertEquals("0.75x", PlaybackHelpers.formatSpeedLabel(0.75f))
        assertEquals("0.25x", PlaybackHelpers.formatSpeedLabel(0.1f))
        assertEquals("4x", PlaybackHelpers.formatSpeedLabel(9.0f))

        assertEquals(0.6f, PlaybackHelpers.resolveSeekStepProgress(0.5f, 10_000L, 100_000L), 0.0001f)
        assertEquals(0.0f, PlaybackHelpers.resolveSeekStepProgress(0.05f, -20_000L, 100_000L), 0.0001f)
        assertEquals(1.0f, PlaybackHelpers.resolveSeekStepProgress(0.95f, 20_000L, 100_000L), 0.0001f)
        assertEquals(0.4f, PlaybackHelpers.resolveSeekStepProgress(0.4f, 10_000L, 0L), 0.0001f)
    }

    @Test
    fun changelogIncludesV0328ReleaseEntry() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.28" }
        assertTrue("v0.3.28 entry missing from AppChangelog", entry != null)
        assertTrue(entry!!.highlights.size >= 4)
    }
}
