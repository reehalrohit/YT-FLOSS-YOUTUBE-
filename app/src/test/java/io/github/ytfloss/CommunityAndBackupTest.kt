package io.github.ytfloss

import io.github.ytfloss.data.community.CommunityApis
import io.github.ytfloss.data.community.NewPipeSubscriptionCodec
import io.github.ytfloss.data.db.SubscriptionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityAndBackupTest {

    @Test
    fun parseSponsorSegments_extractsSortedSegments() {
        val apis = CommunityApis()
        val raw = """
            [
              {"segment": [120.5, 150.0], "UUID": "u2", "category": "outro"},
              {"segment": [10.0, 25.5], "UUID": "u1", "category": "sponsor"}
            ]
        """.trimIndent()

        val segs = apis.parseSponsorSegments(raw)
        assertEquals(2, segs.size)
        assertEquals("sponsor", segs[0].category)
        assertEquals(10_000L, segs[0].startMs)
        assertEquals(25_500L, segs[0].endMs)
        assertEquals("outro", segs[1].category)
    }

    @Test
    fun parseDislikeStats_readsCounts() {
        val apis = CommunityApis()
        val raw = """{"likes": 110000, "dislikes": 19000, "viewCount": 23000000}"""
        val stats = apis.parseDislikeStats(raw)
        assertNotNull(stats)
        assertEquals(110_000L, stats!!.likes)
        assertEquals(19_000L, stats.dislikes)
        assertEquals(23_000_000L, stats.viewCount)
    }

    @Test
    fun parseDeArrow_cleansTitleAndBuildsThumbUrl() {
        val apis = CommunityApis()
        val raw = """
            {
              "titles": [{"title": ">Blender 4K Short Film"}],
              "thumbnails": [{"timestamp": 42.5}]
            }
        """.trimIndent()

        val res = apis.parseDeArrow(raw, "aqz-KE-bpKQ")
        assertNotNull(res)
        assertEquals("Blender 4K Short Film", res!!.title)
        assertTrue(res.thumbnailUrl!!.contains("aqz-KE-bpKQ"))
        assertTrue(res.thumbnailUrl!!.contains("42.5"))
    }

    @Test
    fun newPipeSubscriptionCodec_roundTripsYouTubeEntriesAndSkipsOtherServices() {
        val input = """
            {
              "app_version": "0.27.5",
              "app_version_int": 1005,
              "subscriptions": [
                {"service_id": 0, "url": "https://www.youtube.com/channel/UCSHZKyawb77ixDdsGog4iWA", "name": "Lex Fridman"},
                {"service_id": 1, "url": "https://soundcloud.com/example", "name": "SoundCloud Skip"}
              ]
            }
        """.trimIndent()

        val imported = NewPipeSubscriptionCodec.importFromJson(input).getOrThrow()
        assertEquals(1, imported.size)
        assertEquals("Lex Fridman", imported[0].name)

        val exported = NewPipeSubscriptionCodec.exportToJson(
            listOf(SubscriptionEntity("https://www.youtube.com/channel/UC123", "Blender", avatarUrl = null)),
        )
        val reimported = NewPipeSubscriptionCodec.importFromJson(exported).getOrThrow()
        assertEquals(1, reimported.size)
        assertEquals("Blender", reimported[0].name)
        assertEquals("https://www.youtube.com/channel/UC123", reimported[0].channelUrl)
    }
}
