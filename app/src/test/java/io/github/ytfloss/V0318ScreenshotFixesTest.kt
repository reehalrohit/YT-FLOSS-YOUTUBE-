package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V0318ScreenshotFixesTest {

    @Test
    fun `formatUploadDate converts YYYYMMDD to readable date and preserves relative text`() {
        assertEquals("Aug 12, 2026", Formatters.formatUploadDate("20260812"))
        assertEquals("Jan 5, 2025", Formatters.formatUploadDate("20250105"))
        assertEquals("Dec 31, 2024", Formatters.formatUploadDate(" 20241231 "))
        assertEquals("Nov 26, 2026", Formatters.formatUploadDate("2026-11-26T06:00:07-08:00"))
        assertEquals("Nov 26, 2026", Formatters.formatUploadDate("2026-11-26"))
        assertEquals("2 days ago", Formatters.formatUploadDate("2 days ago"))
        assertEquals("20261345", Formatters.formatUploadDate("20261345"))
        assertEquals("", Formatters.formatUploadDate(""))
    }

    @Test
    fun `AppChangelog lists v0_3_18 with screenshot fix highlights`() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.18" }
        assertEquals("v0.3.18", entry?.version)
        val text = entry?.highlights?.joinToString(" ").orEmpty()
        assertTrue(text.contains("yt-dlp"))
        assertTrue(text.contains("navigation bar"))
        assertTrue(text.contains("MergingMediaSource"))
    }
}
