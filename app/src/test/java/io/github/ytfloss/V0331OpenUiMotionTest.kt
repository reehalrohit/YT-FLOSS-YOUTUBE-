package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.model.UserControlHelpers
import io.github.ytfloss.data.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V0331OpenUiMotionTest {

    @Test
    fun sortChannelVideos_handlesLatestPopularAndOldest() {
        val videos = listOf(
            VideoItem(id = "a", url = "https://youtu.be/a", title = "A", channelName = "Ch", viewCount = 100L),
            VideoItem(id = "b", url = "https://youtu.be/b", title = "B", channelName = "Ch", viewCount = 5000L),
            VideoItem(id = "c", url = "https://youtu.be/c", title = "C", channelName = "Ch", viewCount = 500L),
        )
        assertEquals(listOf("a", "b", "c"), UserControlHelpers.sortChannelVideos(videos, UserControlHelpers.ChannelSortOrder.LATEST).map { it.id })
        assertEquals(listOf("b", "c", "a"), UserControlHelpers.sortChannelVideos(videos, UserControlHelpers.ChannelSortOrder.POPULAR).map { it.id })
        assertEquals(listOf("c", "b", "a"), UserControlHelpers.sortChannelVideos(videos, UserControlHelpers.ChannelSortOrder.OLDEST).map { it.id })
    }

    @Test
    fun snapSpeedAndFormatLabel_clampsAndRoundsToFiveHundredths() {
        assertEquals(0.5f, UserControlHelpers.snapSpeed(0.1f), 0.0001f)
        assertEquals(2.0f, UserControlHelpers.snapSpeed(3.0f), 0.0001f)
        assertEquals(1.25f, UserControlHelpers.snapSpeed(1.23f), 0.0001f)
        assertEquals("1x", UserControlHelpers.formatSpeedRulerLabel(1.0f))
        assertEquals("1.25x", UserControlHelpers.formatSpeedRulerLabel(1.23f))
        assertEquals("1.5x", UserControlHelpers.formatSpeedRulerLabel(1.50f))
    }

    @Test
    fun changelogIncludesV0331() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.31" }
        assertTrue("Expected v0.3.31 entry in AppChangelog", entry != null && entry.highlights.isNotEmpty())
    }
}
