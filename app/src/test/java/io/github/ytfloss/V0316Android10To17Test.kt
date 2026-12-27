package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V0316Android10To17Test {

    @Test
    fun `AppChangelog lists v0_3_16 with non-empty highlights`() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.16" }
        assertEquals("v0.3.16", entry?.version)
        assertTrue(entry?.highlights?.isNotEmpty() == true)
    }

    @Test
    fun `v0_3_16 highlights document Android 10 to 17 range`() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.16" }
        val text = entry?.highlights?.joinToString(" ").orEmpty()
        assertTrue(text.contains("minSdk 29"))
        assertTrue(text.contains("targetSdk 37"))
        assertTrue(text.contains("compileSdk 37"))
    }
}
