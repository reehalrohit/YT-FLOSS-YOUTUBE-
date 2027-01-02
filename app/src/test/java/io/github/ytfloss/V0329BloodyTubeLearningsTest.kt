package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.model.UserControlHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V0329BloodyTubeLearningsTest {

    @Test
    fun parseTimestampSeconds_handlesValidAndInvalidTokens() {
        assertEquals(0L, UserControlHelpers.parseTimestampSeconds("0:00"))
        assertEquals(95L, UserControlHelpers.parseTimestampSeconds("1:35"))
        assertEquals(3725L, UserControlHelpers.parseTimestampSeconds("1:02:05"))
        assertNull(UserControlHelpers.parseTimestampSeconds("1:65"))
        assertNull(UserControlHelpers.parseTimestampSeconds("2:99:00"))
        assertNull(UserControlHelpers.parseTimestampSeconds("not:a:time"))
    }

    @Test
    fun findRichTextSpans_linksUrlsAndTimestampsSafely() {
        val text = "Docs: https://example.com/guide, truncated https://example.com/long... skip to 1:20 or 12:34."
        val spans = UserControlHelpers.findRichTextSpans(text, maxDurationSeconds = 600L)

        val urls = spans.filter { it.kind == UserControlHelpers.RichSpanKind.URL }
        assertEquals(1, urls.size)
        assertEquals("https://example.com/guide", urls[0].value)

        val ts = spans.filter { it.kind == UserControlHelpers.RichSpanKind.TIMESTAMP }
        assertEquals(1, ts.size)
        assertEquals(80L, ts[0].timestampSeconds)
        assertEquals("1:20", ts[0].value)
    }

    @Test
    fun findRichTextSpans_ignoresTimestampsInsideUrls() {
        val text = "See https://example.com/video/12:34 for details"
        val spans = UserControlHelpers.findRichTextSpans(text)
        assertEquals(1, spans.size)
        assertEquals(UserControlHelpers.RichSpanKind.URL, spans[0].kind)
    }

    @Test
    fun parseDescriptionChapters_extractsThreeOrMoreLines() {
        val desc = """
            Welcome to the tutorial!
            0:00 Intro
            1:45 - Setup Environment
            Build Demo 4:10
            99:00 Beyond Duration
        """.trimIndent()
        val chapters = UserControlHelpers.parseDescriptionChapters(desc, durationSeconds = 600L)
        assertEquals(3, chapters.size)
        assertEquals(listOf(0L, 105L, 250L), chapters.map { it.startSeconds })
        assertEquals("Intro", chapters[0].title)
        assertEquals("Setup Environment", chapters[1].title)
        assertEquals("Build Demo", chapters[2].title)

        val tooFew = "0:00 Intro\n1:00 Only Two"
        assertTrue(UserControlHelpers.parseDescriptionChapters(tooFew).isEmpty())
    }

    @Test
    fun changelogIncludesV0330() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.30" }
        assertTrue("Expected v0.3.30 entry in AppChangelog", entry != null && entry.highlights.isNotEmpty())
    }
}
