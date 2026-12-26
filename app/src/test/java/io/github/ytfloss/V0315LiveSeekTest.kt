package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.model.UserControlHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V0315LiveSeekTest {

    @Test
    fun `formatLiveBehindLabel formats seconds minutes and hours cleanly`() {
        assertEquals("", UserControlHelpers.formatLiveBehindLabel(0L))
        assertEquals("", UserControlHelpers.formatLiveBehindLabel(500L))
        assertEquals("-0:42", UserControlHelpers.formatLiveBehindLabel(42_000L))
        assertEquals("-2:15", UserControlHelpers.formatLiveBehindLabel(135_000L))
        assertEquals("-1:04:20", UserControlHelpers.formatLiveBehindLabel(3_860_000L))
    }

    @Test
    fun `isNearLiveEdge respects threshold`() {
        assertTrue(UserControlHelpers.isNearLiveEdge(0L))
        assertTrue(UserControlHelpers.isNearLiveEdge(12_000L))
        assertFalse(UserControlHelpers.isNearLiveEdge(12_001L))
        assertFalse(UserControlHelpers.isNearLiveEdge(90_000L))
    }

    @Test
    fun `computeLiveOffsetFromWindow calculates non-negative offset`() {
        assertEquals(0L, UserControlHelpers.computeLiveOffsetFromWindow(0L, 5_000L))
        assertEquals(30_000L, UserControlHelpers.computeLiveOffsetFromWindow(120_000L, 90_000L))
        assertEquals(0L, UserControlHelpers.computeLiveOffsetFromWindow(120_000L, 140_000L))
    }

    @Test
    fun `computeLiveSeekTarget clamps rewind and snaps near live edge`() {
        // Rewind within DVR window
        assertEquals(50_000L, UserControlHelpers.computeLiveSeekTarget(60_000L, -10_000L, 120_000L))
        // Rewind clamped at start of DVR window
        assertEquals(0L, UserControlHelpers.computeLiveSeekTarget(5_000L, -60_000L, 120_000L))
        // Forward within DVR window (still behind snap threshold)
        assertEquals(90_000L, UserControlHelpers.computeLiveSeekTarget(60_000L, 30_000L, 120_000L))
        // Forward into live edge threshold returns null to trigger seekToDefaultPosition()
        assertNull(UserControlHelpers.computeLiveSeekTarget(110_000L, 10_000L, 120_000L))
        assertNull(UserControlHelpers.computeLiveSeekTarget(115_000L, 30_000L, 120_000L))
    }

    @Test
    fun `AppChangelog lists v0_3_15 first with non-empty highlights`() {
        assertEquals("v0.3.15", AppChangelog.entries.first().version)
        assertTrue(AppChangelog.entries.first().highlights.isNotEmpty())
    }
}
