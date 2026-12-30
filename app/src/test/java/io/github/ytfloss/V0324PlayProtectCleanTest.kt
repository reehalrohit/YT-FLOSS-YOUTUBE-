package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.community.UpdateChecker
import io.github.ytfloss.security.SignatureVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V0324PlayProtectCleanTest {

    @Test
    fun `SignatureVerifier retains exact package name and release cert fingerprint`() {
        assertEquals("io.github.ytfloss", SignatureVerifier.EXPECTED_PACKAGE_NAME)
        assertEquals(
            "6e02d4f3de167f646f0149838562ec830b1b06dc385c388f0a9e7756bc228e04",
            SignatureVerifier.EXPECTED_CERT_SHA256,
        )
        assertTrue(
            SignatureVerifier.matchesExpectedFingerprint(
                listOf("6E:02:D4:F3:DE:16:7F:64:6F:01:49:83:85:62:EC:83:0B:1B:06:DC:38:5C:38:8F:0A:9E:77:56:BC:22:8E:04"),
            ),
        )
        assertFalse(SignatureVerifier.matchesExpectedFingerprint(emptyList()))
        assertFalse(SignatureVerifier.matchesExpectedFingerprint(listOf("deadbeef")))
    }

    @Test
    fun `UpdateChecker parses MANDATORY, REQUIRED, and MIN_VERSION control tags`() {
        assertTrue(UpdateChecker.isMandatoryUpdate("0.3.23", "v0.3.24", "> **REQUIRED UPDATE [MANDATORY]**"))
        assertTrue(UpdateChecker.isMandatoryUpdate("0.3.23", "v0.3.24", "Critical security fix [REQUIRED]"))
        assertFalse(UpdateChecker.isMandatoryUpdate("0.3.24", "v0.3.24", "[MANDATORY]"))
        assertFalse(UpdateChecker.isMandatoryUpdate("0.3.23", "v0.3.24", "Regular optional bug fixes"))

        assertEquals("v0.3.24", UpdateChecker.parseMinRequiredVersion("Notes\n[MIN_VERSION: v0.3.24]\nMore"))
        assertNull(UpdateChecker.parseMinRequiredVersion("No version tag here"))
        assertTrue(UpdateChecker.isMandatoryUpdate("0.3.23", "v0.3.25", "[MIN_VERSION: v0.3.24]"))
        assertFalse(UpdateChecker.isMandatoryUpdate("0.3.24", "v0.3.25", "[MIN_VERSION: v0.3.24]"))

        val cleaned = UpdateChecker.stripControlTags("> [MANDATORY]\n[MIN_VERSION: v0.3.24]\n- Clean build")
        assertFalse(cleaned.contains("[MANDATORY]"))
        assertFalse(cleaned.contains("[MIN_VERSION"))
        assertTrue(cleaned.contains("Clean build"))
    }

    @Test
    fun `AppChangelog lists v0_3_24 with Play Protect and mandatory update notes`() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.24" }
        assertTrue("v0.3.24 entry missing from AppChangelog", entry != null)
        val text = entry!!.highlights.joinToString(" ")
        assertTrue(text.contains("Play Protect"))
        assertTrue(text.contains("mandatory"))
    }
}
