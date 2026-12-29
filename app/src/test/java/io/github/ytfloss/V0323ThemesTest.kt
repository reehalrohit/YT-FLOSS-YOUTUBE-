package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.model.ThemeCategory
import io.github.ytfloss.data.model.ThemeOption
import io.github.ytfloss.ui.theme.colorSchemeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V0323ThemesTest {

    @Test
    fun `ThemeOption has 42 themes across AMOLED, Dark, and Light categories`() {
        val entries = ThemeOption.entries
        assertEquals(42, entries.size)
        assertEquals(7, entries.count { it.category == ThemeCategory.AMOLED })
        assertEquals(23, entries.count { it.category == ThemeCategory.DARK })
        assertEquals(12, entries.count { it.category == ThemeCategory.LIGHT })
        assertEquals(entries.size, entries.map { it.id }.toSet().size)
        assertEquals(entries.size, entries.map { it.label }.toSet().size)
    }

    @Test
    fun `every theme defines opaque, distinct Material 3 semantic roles`() {
        val defaultM3DarkTertiary = 0xFFEFB8C8L
        val defaultM3LightTertiary = 0xFF7D5260L
        for (option in ThemeOption.entries) {
            val s = colorSchemeFor(option)
            // No translucent containers
            assertEquals("primaryContainer alpha on $option", 1f, s.primaryContainer.alpha, 0.001f)
            assertEquals("secondaryContainer alpha on $option", 1f, s.secondaryContainer.alpha, 0.001f)
            assertEquals("tertiaryContainer alpha on $option", 1f, s.tertiaryContainer.alpha, 0.001f)
            assertEquals("surfaceContainerHighest alpha on $option", 1f, s.surfaceContainerHighest.alpha, 0.001f)
            assertEquals("errorContainer alpha on $option", 1f, s.errorContainer.alpha, 0.001f)
            assertEquals("secondary alpha on $option", 1f, s.secondary.alpha, 0.001f)

            // No Compose default purple/pink tertiary leak
            val tRgb = ((s.tertiary.red * 255).toInt() shl 16) or
                ((s.tertiary.green * 255).toInt() shl 8) or
                (s.tertiary.blue * 255).toInt()
            assertNotEquals("Default M3 dark tertiary leaked on $option", defaultM3DarkTertiary and 0xFFFFFF, tRgb.toLong())
            assertNotEquals("Default M3 light tertiary leaked on $option", defaultM3LightTertiary and 0xFFFFFF, tRgb.toLong())

            // Foreground/background separation
            assertNotEquals("background == onBackground on $option", s.background, s.onBackground)
            assertNotEquals("primary == onPrimary on $option", s.primary, s.onPrimary)
            assertNotEquals("primaryContainer == onPrimaryContainer on $option", s.primaryContainer, s.onPrimaryContainer)
            assertNotEquals("error == onError on $option", s.error, s.onError)

            // AMOLED themes must have true black background
            if (option.category == ThemeCategory.AMOLED) {
                assertEquals("AMOLED background must be pure black on $option", 0f, s.background.red, 0.001f)
                assertEquals("AMOLED background must be pure black on $option", 0f, s.background.green, 0.001f)
                assertEquals("AMOLED background must be pure black on $option", 0f, s.background.blue, 0.001f)
            }
        }
    }

    @Test
    fun `AppChangelog lists v0_3_23`() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.23" }
        assertEquals("v0.3.23", entry?.version)
        assertTrue(entry?.highlights?.any { it.contains("42") } == true)
    }
}
