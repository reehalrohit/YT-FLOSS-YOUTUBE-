package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V0316Android10To17Test {

    @Test
    fun `AppChangelog lists v0_3_16 first with non-empty highlights`() {
        assertEquals("v0.3.16", AppChangelog.entries.first().version)
        assertTrue(AppChangelog.entries.first().highlights.isNotEmpty())
    }

    @Test
    fun `v0_3_16 highlights document Android 10 to 17 range`() {
        val text = AppChangelog.entries.first().highlights.joinToString(" ")
        assertTrue(text.contains("minSdk 29"))
        assertTrue(text.contains("targetSdk 37"))
        assertTrue(text.contains("compileSdk 37"))
    }
}
