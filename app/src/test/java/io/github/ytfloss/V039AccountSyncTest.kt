package io.github.ytfloss

import io.github.ytfloss.data.community.YouTubeInnerTubeClient
import io.github.ytfloss.security.YouTubeCookieStore
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V039AccountSyncTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `buildSapisidHashHeader matches exact SHA-1 digest vector`() {
        val header = YouTubeCookieStore.buildSapisidHashHeader(
            sapisid = "test_sapisid",
            origin = "https://www.youtube.com",
            timestampSec = 1700000000L,
        )
        assertEquals("SAPISIDHASH 1700000000_34562bc6921a7e4218ebf0fdb6bd88a734cd8ae8", header)
    }

    @Test
    fun `parseVideos extracts videoRenderer, playlistVideoRenderer, live badges, and deduplicates`() {
        val payload = """
            {
              "contents": {
                "items": [
                  {
                    "videoRenderer": {
                      "videoId": "dQw4w9WgXcQ",
                      "title": { "runs": [{ "text": "Sample VOD" }] },
                      "ownerText": {
                        "runs": [{
                          "text": "Test Channel",
                          "navigationEndpoint": { "browseEndpoint": { "browseId": "UC1234567890" } }
                        }]
                      },
                      "lengthText": { "simpleText": "12:34" },
                      "viewCountText": { "simpleText": "1.2M views" },
                      "publishedTimeText": { "simpleText": "2 days ago" },
                      "thumbnail": { "thumbnails": [{ "url": "//i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg", "width": 320 }, { "url": "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", "width": 480 }] }
                    }
                  },
                  {
                    "playlistVideoRenderer": {
                      "videoId": "dQw4w9WgXcQ",
                      "title": { "simpleText": "Duplicate Should Be Ignored" }
                    }
                  },
                  {
                    "compactVideoRenderer": {
                      "videoId": "live1234567",
                      "title": { "simpleText": "Live Stream Now" },
                      "shortBylineText": { "runs": [{ "text": "News Live" }] },
                      "badges": [{ "metadataBadgeRenderer": { "style": "BADGE_STYLE_TYPE_LIVE_NOW", "label": "LIVE" } }],
                      "viewCountText": { "simpleText": "4,200 watching" }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val items = YouTubeInnerTubeClient.parseVideos(json.parseToJsonElement(payload).jsonObject)
        assertEquals(2, items.size)

        val vod = items[0]
        assertEquals("dQw4w9WgXcQ", vod.id)
        assertEquals("Sample VOD", vod.title)
        assertEquals("Test Channel", vod.channelName)
        assertEquals("https://www.youtube.com/channel/UC1234567890", vod.channelUrl)
        assertEquals(754L, vod.durationSeconds)
        assertEquals(1_200_000L, vod.viewCount)
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", vod.thumbnailUrl)
        assertFalse(vod.isLive)

        val live = items[1]
        assertEquals("live1234567", live.id)
        assertTrue(live.isLive)
        assertEquals(0L, live.durationSeconds)
    }

    @Test
    fun `parsePlaylists parses playlistRenderer and lockupViewModel while skipping built-ins`() {
        val payload = """
            {
              "tabs": [
                { "playlistRenderer": { "playlistId": "WL", "title": { "simpleText": "Watch later" }, "videoCount": "10" } },
                { "gridPlaylistRenderer": { "playlistId": "PLabc123", "title": { "runs": [{ "text": "Coding Mix" }] }, "videoCountText": { "simpleText": "14 videos" } } },
                {
                  "lockupViewModel": {
                    "contentType": "LOCKUP_CONTENT_TYPE_PLAYLIST",
                    "contentId": "PLxyz789",
                    "metadata": {
                      "lockupMetadataViewModel": {
                        "title": { "content": "Favorites 2026" }
                      }
                    }
                  }
                },
                {
                  "lockupViewModel": {
                    "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                    "contentId": "dQw4w9WgXcQ",
                    "metadata": { "lockupMetadataViewModel": { "title": { "content": "Not a playlist" } } }
                  }
                }
              ]
            }
        """.trimIndent()

        val playlists = YouTubeInnerTubeClient.parsePlaylists(json.parseToJsonElement(payload).jsonObject)
        assertEquals(2, playlists.size)
        assertEquals("PLabc123", playlists[0].playlistId)
        assertEquals("Coding Mix", playlists[0].title)
        assertEquals(14, playlists[0].itemCountHint)
        assertEquals("PLxyz789", playlists[1].playlistId)
        assertEquals("Favorites 2026", playlists[1].title)
    }

    @Test
    fun `duration and view count parsers handle common formats`() {
        assertEquals(0L, YouTubeInnerTubeClient.parseDurationText(""))
        assertEquals(245L, YouTubeInnerTubeClient.parseDurationText("4:05"))
        assertEquals(5025L, YouTubeInnerTubeClient.parseDurationText("1:23:45"))

        assertEquals(-1L, YouTubeInnerTubeClient.parseViewCountText(""))
        assertEquals(3421L, YouTubeInnerTubeClient.parseViewCountText("3,421 views"))
        assertEquals(45_000L, YouTubeInnerTubeClient.parseViewCountText("45K views"))
        assertEquals(1_250_000L, YouTubeInnerTubeClient.parseViewCountText("1.25M views"))
        assertEquals(2_000_000_000L, YouTubeInnerTubeClient.parseViewCountText("2B"))
    }
}
