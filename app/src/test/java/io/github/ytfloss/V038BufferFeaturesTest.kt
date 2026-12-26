package io.github.ytfloss

import io.github.ytfloss.data.model.StreamBufferPreset
import io.github.ytfloss.data.model.UserControlHelpers
import io.github.ytfloss.data.playback.StreamCacheKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V038BufferFeaturesTest {

    @Test
    fun `StreamBufferPreset invariants hold for every profile`() {
        for (preset in StreamBufferPreset.entries) {
            assertTrue("${preset.name}: playback <= min", preset.bufferForPlaybackMs <= preset.minBufferMs)
            assertTrue("${preset.name}: rebuffer <= min", preset.bufferForPlaybackAfterRebufferMs <= preset.minBufferMs)
            assertTrue("${preset.name}: min <= max", preset.minBufferMs <= preset.maxBufferMs)
            assertTrue("${preset.name}: back >= 0", preset.backBufferDurationMs >= 0)
            assertTrue("${preset.name}: targetBytes > 0", preset.targetBufferBytes > 0)
        }
        assertTrue(StreamBufferPreset.DATA_SAVER.maxBufferMs < StreamBufferPreset.BALANCED.maxBufferMs)
        assertTrue(StreamBufferPreset.BALANCED.maxBufferMs < StreamBufferPreset.HIGH.maxBufferMs)
        assertTrue(StreamBufferPreset.HIGH.maxBufferMs < StreamBufferPreset.ULTRA.maxBufferMs)
    }

    @Test
    fun `computeBufferedAheadMs clamps negative values to zero`() {
        assertEquals(0L, UserControlHelpers.computeBufferedAheadMs(0L, 10_000L))
        assertEquals(0L, UserControlHelpers.computeBufferedAheadMs(5_000L, 10_000L))
        assertEquals(24_500L, UserControlHelpers.computeBufferedAheadMs(34_500L, 10_000L))
    }

    @Test
    fun `formatBufferBadge formats buffering, seconds, and minutes cleanly`() {
        assertEquals("Buffering…", UserControlHelpers.formatBufferBadge(12_000L, isBuffering = true))
        assertEquals("", UserControlHelpers.formatBufferBadge(0L, isBuffering = false))
        assertEquals("", UserControlHelpers.formatBufferBadge(900L, isBuffering = false))
        assertEquals("+24s buf", UserControlHelpers.formatBufferBadge(24_400L, isBuffering = false))
        assertEquals("+1m buf", UserControlHelpers.formatBufferBadge(60_000L, isBuffering = false))
        assertEquals("+2m 15s buf", UserControlHelpers.formatBufferBadge(135_000L, isBuffering = false))
    }

    @Test
    fun `formatBytesCompact handles B, KB, and MB`() {
        assertEquals("0 B", UserControlHelpers.formatBytesCompact(-10L))
        assertEquals("512 B", UserControlHelpers.formatBytesCompact(512L))
        assertEquals("4 KB", UserControlHelpers.formatBytesCompact(4096L))
        assertEquals("12.5 MB", UserControlHelpers.formatBytesCompact((12.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `StreamCacheKey strips ephemeral googlevideo params while keeping media identity`() {
        val urlA = "https://rr3---sn-abc.googlevideo.com/videoplayback?itag=251&id=abc123&lmt=999&expire=111&sig=AAA&pot=xyz&n=123"
        val urlB = "https://rr3---sn-abc.googlevideo.com/videoplayback?lmt=999&expire=222&sig=BBB&id=abc123&itag=251&pot=uvw&n=456"
        assertEquals(StreamCacheKey.buildKey(urlA), StreamCacheKey.buildKey(urlB))

        val diffItag = "https://rr3---sn-abc.googlevideo.com/videoplayback?itag=140&id=abc123&lmt=999&expire=222&sig=BBB"
        assertTrue(StreamCacheKey.buildKey(urlA) != StreamCacheKey.buildKey(diffItag))

        val nonGoogle = "https://example.com/stream.m3u8?token=abc"
        assertEquals(nonGoogle, StreamCacheKey.buildKey(nonGoogle))
    }
}
