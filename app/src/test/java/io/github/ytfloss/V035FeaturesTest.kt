package io.github.ytfloss

import io.github.ytfloss.data.community.UpdateChecker
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.StreamOption
import io.github.ytfloss.data.model.UserControlHelpers
import io.github.ytfloss.data.model.VideoCodecPreference
import io.github.ytfloss.security.CrashReportEntry
import io.github.ytfloss.security.CrashReporter
import io.github.ytfloss.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V035FeaturesTest {

    @Test
    fun sanitizeCustomArgs_blocksDangerousFlagsAndKeepsSafeOnes() {
        val (safe, blocked) = UserControlHelpers.sanitizeCustomArgs(
            "--concurrent-fragments 4 --exec 'echo pwn' --config-location=/tmp/cfg --cookies cookies.txt -o /sdcard/x --proxy socks5://127.0.0.1:9050",
        )
        assertEquals(listOf("--concurrent-fragments", "4", "--proxy", "socks5://127.0.0.1:9050"), safe)
        assertTrue(blocked.contains("--exec"))
        assertTrue(blocked.contains("--config-location"))
        assertTrue(blocked.contains("--cookies"))
        assertTrue(blocked.contains("-o"))
    }

    @Test
    fun formatters_extractPlaylistAndChannelUrls() {
        assertEquals(
            "PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf",
            Formatters.extractPlaylistId("https://www.youtube.com/playlist?list=PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf"),
        )
        assertEquals(
            "PL1234567890abcd",
            Formatters.extractPlaylistId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1234567890abcd"),
        )
        assertNull(Formatters.extractPlaylistId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))

        assertEquals(
            "https://www.youtube.com/@mkbhd",
            Formatters.extractChannelUrl("https://www.youtube.com/@mkbhd/videos"),
        )
        assertEquals(
            "https://m.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ",
            Formatters.extractChannelUrl("Check https://m.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ now"),
        )
    }

    @Test
    fun formatters_mimeTypeForPath_matchesAudioAndVideoContainers() {
        assertEquals("audio/ogg", Formatters.mimeTypeForPath("/tmp/song.opus"))
        assertEquals("audio/ogg", Formatters.mimeTypeForPath("/tmp/song.ogg"))
        assertEquals("audio/flac", Formatters.mimeTypeForPath("/tmp/song.flac"))
        assertEquals("audio/mpeg", Formatters.mimeTypeForPath("/tmp/song.mp3"))
        assertEquals("audio/mp4", Formatters.mimeTypeForPath("/tmp/song.m4a"))
        assertEquals("video/mp4", Formatters.mimeTypeForPath("/tmp/clip.mp4"))
        assertEquals("video/x-matroska", Formatters.mimeTypeForPath("/tmp/clip.mkv"))
        assertTrue(Formatters.isAudioPath("/tmp/song.opus"))
        assertFalse(Formatters.isAudioPath("/tmp/clip.mp4"))
    }

    @Test
    fun bestPlaybackSource_respectsPreferredCodecAtEqualHeight() {
        val avc = StreamOption(
            url = "https://example.com/avc.mp4",
            qualityLabel = "1080p",
            format = "mp4",
            height = 1080,
            isVideoOnly = true,
            codec = "avc1.640028",
        )
        val vp9 = StreamOption(
            url = "https://example.com/vp9.webm",
            qualityLabel = "1080p",
            format = "webm",
            height = 1080,
            isVideoOnly = true,
            codec = "vp09.00.40.08",
        )
        val av1 = StreamOption(
            url = "https://example.com/av1.mp4",
            qualityLabel = "1080p",
            format = "mp4",
            height = 1080,
            isVideoOnly = true,
            codec = "av01.0.08M.08",
        )
        val audio = StreamOption(
            url = "https://example.com/audio.m4a",
            qualityLabel = "128k",
            format = "m4a",
            bitrateKbps = 128,
            isAudioOnly = true,
        )
        val details = StreamDetails(
            id = "test1234567",
            url = "https://www.youtube.com/watch?v=test1234567",
            title = "Codec test",
            description = "",
            channelName = "Test",
            channelUrl = "",
            channelAvatarUrl = null,
            subscriberCount = -1L,
            thumbnailUrl = null,
            viewCount = 0L,
            likeCount = 0L,
            uploadedText = "",
            durationSeconds = 60L,
            isLive = false,
            videoStreams = listOf(avc, vp9, av1),
            audioStreams = listOf(audio),
            resolvedBy = StreamEngine.NEWPIPE,
        )

        assertEquals(avc.url to audio.url, details.bestPlaybackSource(1080, false, VideoCodecPreference.AVC))
        assertEquals(vp9.url to audio.url, details.bestPlaybackSource(1080, false, VideoCodecPreference.VP9))
        assertEquals(av1.url to audio.url, details.bestPlaybackSource(1080, false, VideoCodecPreference.AV1))
    }

    @Test
    fun crashReporter_formatsExtractsSummaryAndBuildsGitHubIssueUrl() {
        val text = CrashReporter.formatCrashReport(
            appVersion = "0.3.5",
            versionCode = 10,
            androidRelease = "15",
            sdkInt = 35,
            device = "Google Pixel 9",
            threadName = "main",
            throwable = IllegalStateException("Sample boom"),
            timestampMs = 1_700_000_000_000L,
        )
        assertTrue(text.contains("App: v0.3.5 (10)"))
        assertTrue(text.contains("Android: 15 (API 35)"))
        val summary = CrashReporter.extractSummary(text)
        assertEquals("IllegalStateException: Sample boom", summary)

        val url = CrashReporter.buildGitHubIssueUrl(
            CrashReportEntry("crash_1.txt", 1_700_000_000_000L, summary, text),
        )
        assertTrue(url.startsWith("https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/issues/new?title="))
        assertTrue(url.contains("Sample+boom"))
    }

    @Test
    fun updateChecker_parseChecksumForFile_matchesExactAsset() {
        val hashA = "a".repeat(64)
        val hashB = "b".repeat(64)
        val checksums = """
            $hashA  yt-floss-v0.3.5-arm64-v8a.apk
            $hashB *yt-floss-v0.3.5.apk
        """.trimIndent()
        assertEquals(hashA, UpdateChecker.parseChecksumForFile(checksums, "yt-floss-v0.3.5-arm64-v8a.apk"))
        assertEquals(hashB, UpdateChecker.parseChecksumForFile(checksums, "yt-floss-v0.3.5.apk"))
        assertNull(UpdateChecker.parseChecksumForFile(checksums, "yt-floss-v0.3.5-x86.apk"))
        assertNotNull(UpdateChecker.parseChecksumForFile(checksums, "yt-floss-v0.3.5-arm64-v8a.apk"))
    }
}
