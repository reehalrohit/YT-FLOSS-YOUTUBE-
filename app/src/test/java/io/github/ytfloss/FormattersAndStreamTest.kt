package io.github.ytfloss

import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.StreamOption
import io.github.ytfloss.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersAndStreamTest {

    @Test
    fun extractVideoId_handlesAllCommonYouTubeUrls() {
        assertEquals("aqz-KE-bpKQ", Formatters.extractVideoId("https://www.youtube.com/watch?v=aqz-KE-bpKQ"))
        assertEquals("aqz-KE-bpKQ", Formatters.extractVideoId("https://youtu.be/aqz-KE-bpKQ?t=12"))
        assertEquals("aqz-KE-bpKQ", Formatters.extractVideoId("https://youtube.com/shorts/aqz-KE-bpKQ"))
        assertEquals("aqz-KE-bpKQ", Formatters.extractVideoId("https://music.youtube.com/watch?v=aqz-KE-bpKQ"))
        assertEquals("aqz-KE-bpKQ", Formatters.extractVideoId("aqz-KE-bpKQ"))
        assertNull(Formatters.extractVideoId("not a youtube link"))
    }

    @Test
    fun formatDuration_handlesMinutesAndHours() {
        assertEquals("0:00", Formatters.formatDuration(0))
        assertEquals("0:45", Formatters.formatDuration(45))
        assertEquals("10:26", Formatters.formatDuration(626))
        assertEquals("1:05:03", Formatters.formatDuration(3903))
    }

    @Test
    fun formatCount_compactsThousandsMillionsBillions() {
        assertEquals("950", Formatters.formatCount(950))
        assertEquals("8.6K", Formatters.formatCount(8600))
        assertEquals("23M", Formatters.formatCount(23_000_000))
        assertEquals("1.2B", Formatters.formatCount(1_200_000_000))
    }

    @Test
    fun formatMetadataLine_skipsBlankFields() {
        assertEquals(
            "Blender • 23M views • 11 years ago",
            Formatters.formatMetadataLine("Blender", 23_000_000, "11 years ago"),
        )
        assertEquals(
            "Channel Only",
            Formatters.formatMetadataLine("Channel Only", -1, ""),
        )
    }

    @Test
    fun sanitizeFileName_removesIllegalChars() {
        val cleaned = Formatters.sanitizeFileName("My: Video / Test? *2026* <HD>")
        assertTrue(!cleaned.contains("/"))
        assertTrue(!cleaned.contains(":"))
        assertTrue(!cleaned.contains("?"))
        assertTrue(!cleaned.contains("*"))
    }

    @Test
    fun bestStreamUrl_prefersMuxedMatchingHeightAndAudioOnlyWhenRequested() {
        val details = StreamDetails(
            id = "test",
            url = "https://youtube.com/watch?v=aqz-KE-bpKQ",
            title = "Big Buck Bunny",
            description = "",
            channelName = "Blender",
            channelUrl = "",
            channelAvatarUrl = null,
            subscriberCount = -1L,
            thumbnailUrl = null,
            viewCount = 100L,
            likeCount = 10L,
            uploadedText = "",
            durationSeconds = 60L,
            isLive = false,
            hlsUrl = "https://example.com/master.m3u8",
            videoStreams = listOf(
                StreamOption("https://example.com/1080_vo.mp4", "1080p", "MP4", height = 1080, isVideoOnly = true),
                StreamOption("https://example.com/720.mp4", "720p", "MP4", height = 720, isVideoOnly = false),
                StreamOption("https://example.com/360.mp4", "360p", "MP4", height = 360, isVideoOnly = false),
            ),
            audioStreams = listOf(
                StreamOption("https://example.com/128.m4a", "128 kbps", "M4A", bitrateKbps = 128, isAudioOnly = true),
                StreamOption("https://example.com/256.m4a", "256 kbps", "M4A", bitrateKbps = 256, isAudioOnly = true),
            ),
            resolvedBy = StreamEngine.NEWPIPE,
        )

        assertEquals("https://example.com/720.mp4", details.bestStreamUrl(preferredHeight = 720, audioOnly = false))
        assertEquals("https://example.com/360.mp4", details.bestStreamUrl(preferredHeight = 480, audioOnly = false))
        assertEquals("https://example.com/256.m4a", details.bestStreamUrl(preferredHeight = 720, audioOnly = true))
    }
}
