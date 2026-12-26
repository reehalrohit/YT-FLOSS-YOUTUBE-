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

    @Test
    fun `parseAccountProfile extracts name, handle, and avatar`() {
        val payload = """
            {
              "actions": [{
                "openPopupAction": {
                  "popup": {
                    "multiPageMenuRenderer": {
                      "header": {
                        "activeAccountHeaderRenderer": {
                          "accountName": { "simpleText": "Rohit Reehal" },
                          "channelHandle": { "simpleText": "@rohit" },
                          "accountPhoto": { "thumbnails": [{ "url": "https://yt3.ggpht.com/avatar=s88", "width": 88 }, { "url": "https://yt3.ggpht.com/avatar=s176", "width": 176 }] }
                        }
                      }
                    }
                  }
                }
              }]
            }
        """.trimIndent()
        val profile = YouTubeInnerTubeClient.parseAccountProfile(json.parseToJsonElement(payload).jsonObject)
        assertEquals("Rohit Reehal", profile?.name)
        assertEquals("@rohit", profile?.handle)
        assertEquals("https://yt3.ggpht.com/avatar=s176", profile?.avatarUrl)
    }

    @Test
    fun `parseChannels extracts channelRenderer and subscriber counts`() {
        val payload = """
            {
              "contents": [
                {
                  "channelRenderer": {
                    "channelId": "UCabcDEF1234",
                    "title": { "simpleText": "Tech Channel" },
                    "subscriberCountText": { "simpleText": "1.5M subscribers" },
                    "thumbnail": { "thumbnails": [{ "url": "//yt3.ggpht.com/ch1.jpg", "width": 176 }] }
                  }
                },
                {
                  "gridChannelRenderer": {
                    "channelId": "UCxyz9876",
                    "title": { "runs": [{ "text": "Music Hub" }] },
                    "subscriberCountText": { "simpleText": "42K subscribers" }
                  }
                }
              ]
            }
        """.trimIndent()
        val channels = YouTubeInnerTubeClient.parseChannels(json.parseToJsonElement(payload).jsonObject)
        assertEquals(2, channels.size)
        assertEquals("https://www.youtube.com/channel/UCabcDEF1234", channels[0].channelUrl)
        assertEquals("Tech Channel", channels[0].name)
        assertEquals(1_500_000L, channels[0].subscriberCount)
        assertEquals("https://yt3.ggpht.com/ch1.jpg", channels[0].avatarUrl)
        assertEquals(42_000L, channels[1].subscriberCount)
    }

    @Test
    fun `parseVideos handles modern lockupViewModel video cards`() {
        val payload = """
            {
              "richItemRenderer": {
                "content": {
                  "lockupViewModel": {
                    "contentType": "LOCKUP_CONTENT_TYPE_VIDEO",
                    "contentId": "abc123DEF45",
                    "metadata": {
                      "lockupMetadataViewModel": {
                        "title": { "content": "Modern Rec Video" },
                        "metadata": {
                          "contentMetadataViewModel": {
                            "metadataRows": [
                              { "metadataParts": [{ "text": { "content": "Creator Name" } }] },
                              { "metadataParts": [{ "text": { "content": "250K views" } }, { "text": { "content": "1 day ago" } }] }
                            ]
                          }
                        }
                      }
                    },
                    "contentImage": {
                      "thumbnailViewModel": {
                        "image": { "sources": [{ "url": "https://i.ytimg.com/vi/abc123DEF45/hq720.jpg", "width": 720 }] }
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val items = YouTubeInnerTubeClient.parseVideos(json.parseToJsonElement(payload).jsonObject)
        assertEquals(1, items.size)
        assertEquals("abc123DEF45", items[0].id)
        assertEquals("Modern Rec Video", items[0].title)
        assertEquals("Creator Name", items[0].channelName)
        assertEquals(250_000L, items[0].viewCount)
        assertEquals("1 day ago", items[0].uploadedText)
        assertEquals("https://i.ytimg.com/vi/abc123DEF45/hq720.jpg", items[0].thumbnailUrl)
    }

    @Test
    fun `extractContinuationToken and isLoggedOutResponse detect pagination and expired sessions`() {
        val contPayload = """
            { "continuationItemRenderer": { "continuationEndpoint": { "continuationCommand": { "token": "CONT_TOKEN_123" } } } }
        """.trimIndent()
        assertEquals("CONT_TOKEN_123", YouTubeInnerTubeClient.extractContinuationToken(json.parseToJsonElement(contPayload).jsonObject))

        val loggedOutPayload = """
            { "responseContext": { "mainAppWebResponseContext": { "loggedOut": true } } }
        """.trimIndent()
        assertTrue(YouTubeInnerTubeClient.isLoggedOutResponse(json.parseToJsonElement(loggedOutPayload).jsonObject))

        val loggedInPayload = """
            { "responseContext": { "mainAppWebResponseContext": { "loggedOut": false } } }
        """.trimIndent()
        assertFalse(YouTubeInnerTubeClient.isLoggedOutResponse(json.parseToJsonElement(loggedInPayload).jsonObject))
    }
}
