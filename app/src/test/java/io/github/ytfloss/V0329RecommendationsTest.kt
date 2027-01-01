package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.community.LocalRecommendationEngine
import io.github.ytfloss.data.community.LocalTasteProfile
import io.github.ytfloss.data.community.RecommendationSource
import io.github.ytfloss.data.community.SourcedCandidate
import io.github.ytfloss.data.community.TasteProfileStore
import io.github.ytfloss.data.model.VideoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V0329RecommendationsTest {

    @Test
    fun negativeWeightsPersistAndDecaySmoothlyTowardZero() {
        val t0 = 1_700_000_000_000L
        val twentyOneDays = 21L * 86_400_000L
        val decayed = TasteProfileStore.decayedWeight(-4.0, t0, t0 + twentyOneDays)
        assertEquals(-2.0, decayed, 0.05)

        val spam = VideoItem("s1", "u1", "Crypto Pump Signals", "Spam Channel")
        val afterFirst = TasteProfileStore.recordNotInterested(LocalTasteProfile(), spam, nowMs = t0)
        val afterSecond = TasteProfileStore.recordNotInterested(afterFirst, spam, nowMs = t0 + 86_400_000L)
        assertTrue((afterFirst.channels["spam channel"]?.affinity ?: 0.0) < 0.0)
        assertTrue(
            (afterSecond.channels["spam channel"]?.affinity ?: 0.0) <
                (afterFirst.channels["spam channel"]?.affinity ?: 0.0),
        )
    }

    @Test
    fun computeWatchRatioHandlesVodLiveAndUnknownDurations() {
        assertEquals(0.05f, TasteProfileStore.computeWatchRatio(5_000L, 100_000L, isLive = false, sessionElapsedMs = 5_000L), 0.001f)
        assertEquals(0.85f, TasteProfileStore.computeWatchRatio(85_000L, 100_000L, isLive = false, sessionElapsedMs = 85_000L), 0.001f)
        assertEquals(1.0f, TasteProfileStore.computeWatchRatio(120_000L, 100_000L, isLive = false, sessionElapsedMs = 120_000L), 0.001f)

        assertEquals(0.08f, TasteProfileStore.computeWatchRatio(0L, 0L, isLive = true, sessionElapsedMs = 10_000L), 0.001f)
        assertEquals(0.25f, TasteProfileStore.computeWatchRatio(0L, 0L, isLive = true, sessionElapsedMs = 40_000L), 0.001f)
        assertEquals(0.50f, TasteProfileStore.computeWatchRatio(0L, 0L, isLive = true, sessionElapsedMs = 120_000L), 0.001f)
        assertEquals(0.80f, TasteProfileStore.computeWatchRatio(0L, 0L, isLive = true, sessionElapsedMs = 300_000L), 0.001f)
    }

    @Test
    fun discoveryQueriesDoNotMashUnrelatedTopicsTogether() {
        val now = 1_700_000_000_000L
        var profile = LocalTasteProfile()
        repeat(3) { i ->
            profile = TasteProfileStore.recordWatch(
                profile,
                VideoItem("r$i", "ur$i", "Rust Systems Guide $i", "Systems Lab"),
                watchRatio = 0.85f,
                nowMs = now,
            )
            profile = TasteProfileStore.recordWatch(
                profile,
                VideoItem("c$i", "uc$i", "Pasta Recipe Kitchen $i", "Chef Home"),
                watchRatio = 0.85f,
                nowMs = now,
            )
        }
        val queries = LocalRecommendationEngine.generateDiscoveryQueries(profile, emptyList(), emptyList(), nowMs = now)
        assertTrue(queries.isNotEmpty())
        assertFalse(queries.any { it.contains("rust") && it.contains("pasta") })
        assertFalse(queries.any { it.contains("rust") && it.contains("recipe") })
    }

    @Test
    fun freshnessScoringAndBestSourceDeduplicationWork() {
        assertTrue(LocalRecommendationEngine.computeFreshnessScore("3 hours ago") > 1.0)
        assertTrue(LocalRecommendationEngine.computeFreshnessScore("2 days ago") > 0.5)
        assertTrue(LocalRecommendationEngine.computeFreshnessScore("5 years ago") < 0.0)
        assertEquals(0.0, LocalRecommendationEngine.computeFreshnessScore(""), 0.001)

        val sharedVideo = VideoItem("dup", "u", "Kotlin Deep Dive", "Dev Hub", uploadedText = "5 hours ago")
        val oldVideo = VideoItem("old", "u2", "Kotlin Deep Dive", "Dev Hub", uploadedText = "4 years ago")
        val (ranked, traces) = LocalRecommendationEngine.rankSourcedCandidates(
            candidates = listOf(
                SourcedCandidate(sharedVideo, RecommendationSource.TRENDING),
                SourcedCandidate(sharedVideo, RecommendationSource.SUBSCRIPTIONS, "Dev Hub"),
                SourcedCandidate(oldVideo, RecommendationSource.TRENDING),
            ),
            history = emptyList(),
            likedVideos = emptyList(),
            subscriptions = emptyList(),
            profile = LocalTasteProfile(),
        )
        assertEquals(2, ranked.size)
        assertEquals("dup", ranked.first().id)
        assertEquals(RecommendationSource.SUBSCRIPTIONS, traces["dup"]?.source)
        assertTrue(traces["dup"]?.summary?.contains("fresh upload") == true)
    }

    @Test
    fun changelogIncludesV0329Entry() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.29" }
        assertTrue("v0.3.29 entry missing from AppChangelog", entry != null)
        assertTrue(entry!!.highlights.size >= 4)
    }
}
