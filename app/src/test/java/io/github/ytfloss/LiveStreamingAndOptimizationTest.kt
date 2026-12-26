package io.github.ytfloss

import io.github.ytfloss.data.extractor.MediaRepository
import io.github.ytfloss.data.extractor.YtDlpEngine
import io.github.ytfloss.data.model.StreamDetails
import io.github.ytfloss.data.model.StreamEngine
import io.github.ytfloss.data.model.StreamOption
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveStreamingAndOptimizationTest {

    @Test
    fun inferStreamMimeType_detectsYouTubeManifestsWithoutFileExtension() {
        assertEquals(
            StreamDetails.MIME_HLS,
            StreamDetails.inferStreamMimeType("https://manifest.googlevideo.com/api/manifest/hls_playlist/expire/123/index"),
        )
        assertEquals(
            StreamDetails.MIME_HLS,
            StreamDetails.inferStreamMimeType("https://manifest.googlevideo.com/api/manifest/hls_variant/id/abc"),
        )
        assertEquals(
            StreamDetails.MIME_HLS,
            StreamDetails.inferStreamMimeType("https://example.com/live/master.m3u8?token=xyz"),
        )
        assertEquals(
            StreamDetails.MIME_DASH,
            StreamDetails.inferStreamMimeType("https://manifest.googlevideo.com/api/manifest/dash/id/abc/mpd_version/7"),
        )
        assertEquals(
            StreamDetails.MIME_DASH,
            StreamDetails.inferStreamMimeType("https://example.com/stream.mpd"),
        )
        assertEquals(
            StreamDetails.MIME_HLS,
            StreamDetails.inferStreamMimeType(
                url = "https://custom.cdn/stream",
                hlsUrlHint = "https://custom.cdn/stream",
            ),
        )
        assertNull(StreamDetails.inferStreamMimeType("https://rr1.googlevideo.com/videoplayback?itag=22&mime=video%2Fmp4"))
    }

    @Test
    fun bestPlaybackSource_liveStreamPrefersHlsOverMuxedOrVideoOnly() {
        val liveDetails = StreamDetails(
            id = "live1234567",
            url = "https://www.youtube.com/watch?v=live1234567",
            title = "24/7 Live News",
            description = "",
            channelName = "News",
            channelUrl = "",
            channelAvatarUrl = null,
            subscriberCount = -1L,
            thumbnailUrl = null,
            viewCount = 5000L,
            likeCount = 100L,
            uploadedText = "",
            durationSeconds = 0L,
            isLive = true,
            hlsUrl = "https://manifest.googlevideo.com/api/manifest/hls_variant/live",
            dashUrl = "https://manifest.googlevideo.com/api/manifest/dash/live",
            videoStreams = listOf(
                StreamOption("https://seg/1080", "1080p", "MP4", height = 1080, isVideoOnly = true),
                StreamOption("https://seg/720", "720p", "MP4", height = 720, isVideoOnly = false),
            ),
            audioStreams = listOf(
                StreamOption("https://seg/audio", "128 kbps", "M4A", bitrateKbps = 128, isAudioOnly = true),
            ),
            resolvedBy = StreamEngine.NEWPIPE,
        )

        val (primary, pairedAudio) = liveDetails.bestPlaybackSource(preferredHeight = 720, audioOnly = false)
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/live", primary)
        assertNull(pairedAudio)

        // Falls back to DASH when HLS is absent
        val dashOnly = liveDetails.copy(hlsUrl = null)
        val (dashPrimary, dashPaired) = dashOnly.bestPlaybackSource(preferredHeight = 720, audioOnly = false)
        assertEquals("https://manifest.googlevideo.com/api/manifest/dash/live", dashPrimary)
        assertNull(dashPaired)
    }

    @Test
    fun bestPlaybackSource_vodIgnoresHlsForProgressivePairing() {
        val vod = StreamDetails(
            id = "vod12345678",
            url = "https://www.youtube.com/watch?v=vod12345678",
            title = "4K Documentary",
            description = "",
            channelName = "Docs",
            channelUrl = "",
            channelAvatarUrl = null,
            subscriberCount = -1L,
            thumbnailUrl = null,
            viewCount = 1000L,
            likeCount = 50L,
            uploadedText = "",
            durationSeconds = 600L,
            isLive = false,
            hlsUrl = "https://manifest.googlevideo.com/api/manifest/hls_variant/vod",
            videoStreams = listOf(
                StreamOption("https://hls/1080", "1080p (HLS)", "HLS", height = 1080, isVideoOnly = true, isHls = true),
                StreamOption("https://prog/720", "720p", "MP4", height = 720, isVideoOnly = false),
            ),
            audioStreams = listOf(
                StreamOption("https://prog/a128", "128 kbps", "M4A", bitrateKbps = 128, isAudioOnly = true),
            ),
            resolvedBy = StreamEngine.NEWPIPE,
        )

        val (primary, paired) = vod.bestPlaybackSource(preferredHeight = 1080, audioOnly = false)
        assertEquals("https://prog/720", primary)
        assertNull(paired)
    }

    @Test
    fun parseYtDlpJson_extractsLiveStatusAndHlsManifest() {
        val raw = """
            {
              "id": "jfKfPfyJRdk",
              "title": "lofi hip hop radio - beats to relax/study to",
              "uploader": "Lofi Girl",
              "channel_url": "https://www.youtube.com/@LofiGirl",
              "is_live": true,
              "live_status": "is_live",
              "duration": null,
              "concurrent_view_count": 24000,
              "thumbnail": "https://i.ytimg.com/vi/jfKfPfyJRdk/maxresdefault.jpg",
              "formats": [
                {
                  "format_id": "95",
                  "ext": "mp4",
                  "protocol": "m3u8_native",
                  "vcodec": "avc1.4d401f",
                  "acodec": "mp4a.40.2",
                  "height": 720,
                  "tbr": 2500,
                  "url": "https://manifest.googlevideo.com/api/manifest/hls_playlist/95",
                  "manifest_url": "https://manifest.googlevideo.com/api/manifest/hls_variant/master"
                }
              ]
            }
        """.trimIndent()

        val parsed = YtDlpEngine.parseYtDlpJson(raw, "https://www.youtube.com/watch?v=jfKfPfyJRdk")
        assertTrue(parsed.isLive)
        assertEquals(0L, parsed.durationSeconds)
        assertEquals(24_000L, parsed.viewCount)
        assertEquals("https://www.youtube.com/@LofiGirl", parsed.channelUrl)
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/master", parsed.hlsUrl)
        assertTrue(parsed.videoStreams.first().isHls)

        val (bestUrl, paired) = parsed.bestPlaybackSource(preferredHeight = 720, audioOnly = false)
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/master", bestUrl)
        assertNull(paired)
    }

    @Test
    fun parseYtDlpJson_handlesRegularVodCorrectly() {
        val raw = """
            {
              "id": "aqz-KE-bpKQ",
              "title": "Big Buck Bunny",
              "channel": "Blender",
              "is_live": false,
              "live_status": "not_live",
              "duration": 596,
              "view_count": 23000000,
              "formats": [
                {
                  "format_id": "137",
                  "ext": "mp4",
                  "protocol": "https",
                  "vcodec": "avc1.640028",
                  "acodec": "none",
                  "height": 1080,
                  "url": "https://rr1.googlevideo.com/videoplayback?itag=137"
                },
                {
                  "format_id": "140",
                  "ext": "m4a",
                  "protocol": "https",
                  "vcodec": "none",
                  "acodec": "mp4a.40.2",
                  "abr": 128,
                  "url": "https://rr1.googlevideo.com/videoplayback?itag=140"
                }
              ]
            }
        """.trimIndent()

        val parsed = YtDlpEngine.parseYtDlpJson(raw, "https://www.youtube.com/watch?v=aqz-KE-bpKQ")
        assertFalse(parsed.isLive)
        assertEquals(596L, parsed.durationSeconds)
        val (videoUrl, audioUrl) = parsed.bestPlaybackSource(preferredHeight = 1080, audioOnly = false)
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=137", videoUrl)
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=140", audioUrl)
    }

    @Test
    fun resolveWithFallback_treatsDashOnlyLiveStreamAsPlayable() = runTest {
        val dashLive = StreamDetails(
            id = "liveDash123",
            url = "https://youtube.com/watch?v=liveDash123",
            title = "Live DASH",
            description = "",
            channelName = "Channel",
            channelUrl = "",
            channelAvatarUrl = null,
            subscriberCount = -1L,
            thumbnailUrl = null,
            viewCount = 100L,
            likeCount = 10L,
            uploadedText = "",
            durationSeconds = 0L,
            isLive = true,
            dashUrl = "https://manifest.googlevideo.com/api/manifest/dash/live",
            resolvedBy = StreamEngine.NEWPIPE,
        )

        var ytCalled = false
        val result = MediaRepository.resolveWithFallback(
            preferredEngine = StreamEngine.AUTO,
            fetchNewPipe = { dashLive },
            fetchYtDlp = {
                ytCalled = true
                error("should not be called")
            },
        )
        assertTrue(result.isSuccess)
        assertFalse(ytCalled)
        assertEquals(StreamEngine.NEWPIPE, result.getOrNull()?.resolvedBy)
    }
}
