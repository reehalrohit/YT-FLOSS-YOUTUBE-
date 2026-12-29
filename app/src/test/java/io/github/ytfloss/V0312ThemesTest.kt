package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.model.ThemeOption
import io.github.ytfloss.ui.theme.colorSchemeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V0312ThemesTest {

    @Test
    fun `ThemeOption has unique ids, labels, and descriptions`() {
        val entries = ThemeOption.entries
        assertTrue(entries.size >= 29)
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
        assertEquals(entries.size, entries.map { it.label }.toSet().size)
        for (option in entries) {
            assertTrue("Blank id on $option", option.id.isNotBlank())
            assertTrue("Blank label on $option", option.label.isNotBlank())
            assertTrue("Blank description on $option", option.description.isNotBlank())
        }
    }

    @Test
    fun `ThemeOption preserves dark and light themes`() {
        val darkCount = ThemeOption.entries.count { !it.isLight }
        val lightCount = ThemeOption.entries.count { it.isLight }
        assertTrue(darkCount >= 21)
        assertTrue(lightCount >= 8)
        assertTrue(ThemeOption.LIGHT.isLight)
        assertTrue(ThemeOption.SEPIA_PAPER.isLight)
        assertTrue(ThemeOption.SKY_LIGHT.isLight)
        assertTrue(ThemeOption.SAKURA_LIGHT.isLight)
        assertTrue(ThemeOption.LAVENDER_LIGHT.isLight)
        assertTrue(ThemeOption.PEACH_LIGHT.isLight)
        assertTrue(ThemeOption.ROSE_GOLD_LIGHT.isLight)
        assertTrue(ThemeOption.MINT_BLOSSOM_LIGHT.isLight)
        assertFalse(ThemeOption.OLED_BLACK.isLight)
        assertFalse(ThemeOption.OLED_ROSE.isLight)
    }

    @Test
    fun `colorSchemeFor returns valid distinct palette for every theme`() {
        val backgroundsByPrimary = ThemeOption.entries.map { option ->
            val scheme = colorSchemeFor(option)
            assertNotEquals("Background equals primary for $option", scheme.background, scheme.primary)
            assertNotEquals("Background equals onBackground for $option", scheme.background, scheme.onBackground)
            Triple(option.id, scheme.background.value, scheme.primary.value)
        }
        assertEquals(ThemeOption.entries.size, backgroundsByPrimary.map { it.second to it.third }.toSet().size)
    }

    @Test
    fun `AppChangelog lists v0_3_12 with non-empty highlights`() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.12" }
        assertTrue(entry != null && entry.highlights.isNotEmpty())
    }
}
