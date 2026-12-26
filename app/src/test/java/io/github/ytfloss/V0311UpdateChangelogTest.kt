package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.community.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V0311UpdateChangelogTest {

    @Test
    fun `AppChangelog contains latest version first with non-empty highlights`() {
        assertTrue(AppChangelog.entries.isNotEmpty())
        assertEquals("v0.3.11", AppChangelog.entries.first().version)
        for (entry in AppChangelog.entries) {
            assertTrue(entry.version.startsWith("v"))
            assertTrue(entry.title.isNotBlank())
            assertTrue(entry.highlights.isNotEmpty())
        }
    }

    @Test
    fun `AppChangelog formatMarkdown produces clean bullet output`() {
        val md = AppChangelog.formatMarkdown(AppChangelog.entries.first())
        assertTrue(md.contains("v0.3.11"))
        assertTrue(md.contains("• "))
    }

    @Test
    fun `UpdateChecker compares double-digit minor versions correctly`() {
        assertTrue(UpdateChecker.isNewerVersion("0.3.9", "0.3.10"))
        assertTrue(UpdateChecker.isNewerVersion("0.3.10", "v0.3.11"))
        assertFalse(UpdateChecker.isNewerVersion("0.3.11", "0.3.11"))
        assertFalse(UpdateChecker.isNewerVersion("0.3.11", "0.3.10"))
    }
}
