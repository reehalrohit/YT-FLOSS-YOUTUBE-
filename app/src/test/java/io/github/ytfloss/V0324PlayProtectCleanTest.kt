package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.security.SignatureVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `AppChangelog lists v0_3_24 first with Play Protect cleanup notes`() {
        assertEquals("v0.3.24", AppChangelog.entries.first().version)
        assertTrue(AppChangelog.entries.first().highlights.any { it.contains("Play Protect") })
    }
}
