package io.github.ytfloss

import io.github.ytfloss.data.model.UserControlHelpers
import io.github.ytfloss.data.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Test

class UserControlHelpersTest {

    @Test
    fun filterFeedVideos_hidesShortsAndBlockedKeywordsCaseInsensitive() {
        val videos = listOf(
            VideoItem("1", "u1", "Kotlin Compose Tutorial", "Android Dev", isShort = false),
            VideoItem("2", "u2", "Quick Hack", "Short Creator", isShort = true),
            VideoItem("3", "u3", "BIG CLICKBAIT PRANK!", "Spam Channel", isShort = false),
            VideoItem("4", "u4", "Linux Kernel Deep Dive", "Tech Talk", isShort = false),
        )

        val filtered = UserControlHelpers.filterFeedVideos(
            videos = videos,
            hideShorts = true,
            blockedKeywordsRaw = "clickbait, Spam Channel",
        )
        assertEquals(listOf("1", "4"), filtered.map { it.id })
    }

    @Test
    fun parseCustomArgs_handlesQuotedAndUnquotedFlags() {
        val args = UserControlHelpers.parseCustomArgs("--concurrent-fragments 4 --proxy \"http://127.0.0.1:8080\" --no-playlist")
        assertEquals(
            listOf("--concurrent-fragments", "4", "--proxy", "http://127.0.0.1:8080", "--no-playlist"),
            args,
        )
    }

    @Test
    fun sanitizeBaseUrl_addsHttpsAndTrimsTrailingSlash() {
        assertEquals(
            "https://sponsor.example.org",
            UserControlHelpers.sanitizeBaseUrl("sponsor.example.org/", "https://sponsor.ajay.app"),
        )
        assertEquals(
            "http://localhost:8080",
            UserControlHelpers.sanitizeBaseUrl("http://localhost:8080/", "https://sponsor.ajay.app"),
        )
        assertEquals(
            "https://sponsor.ajay.app",
            UserControlHelpers.sanitizeBaseUrl("   ", "https://sponsor.ajay.app"),
        )
    }

    @Test
    fun resolveNetworkAwareHeight_respectsMeteredFlag() {
        assertEquals(1080, UserControlHelpers.resolveNetworkAwareHeight(isMetered = false, wifiHeight = 1080, mobileHeight = 480))
        assertEquals(480, UserControlHelpers.resolveNetworkAwareHeight(isMetered = true, wifiHeight = 1080, mobileHeight = 480))
    }

    @Test
    fun formatSleepCountdown_formatsMinutesAndSeconds() {
        assertEquals("", UserControlHelpers.formatSleepCountdown(0L))
        assertEquals("14:05", UserControlHelpers.formatSleepCountdown((14 * 60 + 5) * 1000L))
        assertEquals("0:45", UserControlHelpers.formatSleepCountdown(45_000L))
    }
}
