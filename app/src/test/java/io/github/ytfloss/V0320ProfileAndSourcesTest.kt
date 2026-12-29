package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.community.LocalRecommendationEngine
import io.github.ytfloss.data.community.LocalTasteProfile
import io.github.ytfloss.data.community.RecommendationSource
import io.github.ytfloss.data.community.SourcedCandidate
import io.github.ytfloss.data.community.TasteProfileStore
import io.github.ytfloss.data.db.SubscriptionEntity
import io.github.ytfloss.data.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V0320ProfileAndSourcesTest {

    @Test
    fun `attention-aware watch ratio penalizes quick skips and rewards deep watches`() {
        val now = 1_700_000_000_000L
        val v = VideoItem("v1", "u1", "Kotlin Coroutines Deep Dive", "Android Dev")

        val afterSkip = TasteProfileStore.recordWatch(LocalTasteProfile(), v, watchRatio = 0.08f, nowMs = now)
        assertEquals(0, afterSkip.totalWatches)
        assertEquals(1, afterSkip.totalSkips)
        assertTrue((afterSkip.channels["android dev"]?.affinity ?: 0.0) < 0.0)

        val afterDeep = TasteProfileStore.recordWatch(LocalTasteProfile(), v, watchRatio = 0.85f, nowMs = now)
        assertEquals(1, afterDeep.totalWatches)
        assertEquals(0, afterDeep.totalSkips)
        assertTrue((afterDeep.channels["android dev"]?.affinity ?: 0.0) > 1.5)
    }

    @Test
    fun `pause learning mode ignores watches likes and searches`() {
        val paused = LocalTasteProfile(paused = true)
        val v = VideoItem("v2", "u2", "Rust Systems Programming", "Systems Lab")
        val after = TasteProfileStore.recordSearch(
            TasteProfileStore.recordLikeOrSave(
                TasteProfileStore.recordWatch(paused, v, 0.9f),
                v,
                isLike = true,
            ),
            "rust async",
        )
        assertEquals(0, after.totalWatches)
        assertEquals(0, after.totalLikes)
        assertEquals(0, after.totalSearches)
        assertTrue(after.topics.isEmpty())
        assertTrue(after.channels.isEmpty())
    }

    @Test
    fun `exponential decay halves topic weight after half-life period`() {
        val t0 = 1_700_000_000_000L
        val twentyOneDays = 21L * 86_400_000L
        val decayed = TasteProfileStore.decayedWeight(10.0, t0, t0 + twentyOneDays)
        assertEquals(5.0, decayed, 0.05)

        val tenDays = 10L * 86_400_000L
        val searchDecayed = TasteProfileStore.decayedSearchWeight(8.0, t0, t0 + tenDays)
        assertEquals(4.0, searchDecayed, 0.05)
    }

    @Test
    fun `export and import JSON round-trip preserves profile data`() {
        val v = VideoItem("v3", "u3", "Linux Kernel Debugging", "Kernel Talk")
        var p = TasteProfileStore.recordWatch(LocalTasteProfile(), v, 0.8f, nowMs = 1_700_000_000_000L)
        p = TasteProfileStore.recordNotInterested(p, VideoItem("bad", "ub", "Clickbait Prank", "Spam"))
        p = TasteProfileStore.toggleMutedTopic(p, "prank")

        val json = TasteProfileStore.exportJson(p)
        val restored = TasteProfileStore.importJson(json).getOrThrow()
        assertEquals(1, restored.totalWatches)
        assertTrue("bad" in restored.dismissedVideoIds)
        assertTrue("prank" in restored.mutedTopics)
        assertEquals(p.topics.keys, restored.topics.keys)
    }

    @Test
    fun `generateDiscoveryQueries avoids rare one-off words in favor of repeated interests`() {
        val now = 1_700_000_000_000L
        var p = LocalTasteProfile()
        repeat(4) { i ->
            p = TasteProfileStore.recordWatch(
                p,
                VideoItem("k$i", "u$i", "Minecraft Redstone Build $i", "Block Craft"),
                0.85f,
                nowMs = now,
            )
        }
        p = TasteProfileStore.recordWatch(
            p,
            VideoItem("rare", "ur", "Minecraft Tournament Finale", "Block Craft"),
            0.5f,
            nowMs = now,
        )
        val queries = LocalRecommendationEngine.generateDiscoveryQueries(p, emptyList(), emptyList(), nowMs = now)
        assertTrue(queries.isNotEmpty())
        assertTrue(queries.first().contains("minecraft"))
        assertFalse(queries.first().contains("tournament"))
    }

    @Test
    fun `multi-source ranking applies diversity filtering dismissals and produces traces`() {
        val now = 1_700_000_000_000L
        val subs = listOf(SubscriptionEntity("ch_url", "Kotlin Lab", null, 1000L))
        var p = TasteProfileStore.recordLikeOrSave(
            LocalTasteProfile(),
            VideoItem("liked", "ul", "Kotlin Compose Animation", "Kotlin Lab"),
            isLike = true,
            nowMs = now,
        )
        p = TasteProfileStore.recordNotInterested(
            p,
            VideoItem("dismissed", "ud", "Kotlin Spam Video", "Kotlin Lab"),
            nowMs = now,
        )
        p = TasteProfileStore.toggleMutedTopic(p, "crypto")

        val candidates = listOf(
            SourcedCandidate(VideoItem("k1", "u1", "Kotlin Flows Guide", "Kotlin Lab"), RecommendationSource.SUBSCRIPTIONS),
            SourcedCandidate(VideoItem("k2", "u2", "Kotlin Coroutines Tips", "Kotlin Lab"), RecommendationSource.DISCOVERY_SEARCH, "kotlin"),
            SourcedCandidate(VideoItem("k3", "u3", "Kotlin Multiplatform", "Dev Bytes"), RecommendationSource.TRENDING),
            SourcedCandidate(VideoItem("d1", "u4", "Documentary Deep Sea", "Nature Docs"), RecommendationSource.EXPLORATION),
            SourcedCandidate(VideoItem("dismissed", "ud", "Kotlin Spam Video", "Kotlin Lab"), RecommendationSource.TRENDING),
            SourcedCandidate(VideoItem("muted", "um", "Crypto Market Crash", "Finance"), RecommendationSource.TRENDING),
        )

        val (ranked, traces) = LocalRecommendationEngine.rankSourcedCandidates(
            candidates = candidates,
            history = emptyList(),
            likedVideos = emptyList(),
            subscriptions = subs,
            profile = p,
            nowMs = now,
        )

        assertTrue(ranked.none { it.id == "dismissed" })
        assertTrue(ranked.none { it.id == "muted" })
        assertEquals(4, ranked.size)
        // Diversity interleaving prevents back-to-back Kotlin Lab when another relevant creator is available
        assertFalse(ranked[0].channelName == "Kotlin Lab" && ranked[1].channelName == "Kotlin Lab")
        val topTrace = traces[ranked[0].id]
        assertNotNull(topTrace)
        assertTrue(topTrace!!.summary.isNotBlank())
    }

    @Test
    fun `AppChangelog lists v0_3_20 entry`() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.20" }
        assertEquals("v0.3.20", entry?.version)
        assertTrue(entry?.highlights?.isNotEmpty() == true)
    }
}
