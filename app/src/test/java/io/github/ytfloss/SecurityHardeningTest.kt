package io.github.ytfloss

import io.github.ytfloss.data.model.UserControlHelpers
import io.github.ytfloss.security.SignatureVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityHardeningTest {

    @Test
    fun sanitizeBaseUrl_upgradesRemoteHttpToHttpsAndKeepsLoopbackHttp() {
        assertEquals(
            "https://sponsor.example.org",
            UserControlHelpers.sanitizeBaseUrl("http://sponsor.example.org/", "https://sponsor.ajay.app"),
        )
        assertEquals(
            "https://sponsor.example.org:8443/sb",
            UserControlHelpers.sanitizeBaseUrl("http://sponsor.example.org:8443/sb/", "https://sponsor.ajay.app"),
        )
        assertEquals(
            "http://localhost:8080",
            UserControlHelpers.sanitizeBaseUrl("http://localhost:8080/", "https://sponsor.ajay.app"),
        )
        assertEquals(
            "http://127.0.0.1:9000",
            UserControlHelpers.sanitizeBaseUrl("http://127.0.0.1:9000/", "https://sponsor.ajay.app"),
        )
        assertEquals(
            "https://sponsor.ajay.app",
            UserControlHelpers.sanitizeBaseUrl("https://sponsor.ajay.app/", "https://sponsor.ajay.app"),
        )
    }

    @Test
    fun signatureVerifier_acceptsExactFingerprintAndRejectsTamperedOrMultiSigner() {
        val official = SignatureVerifier.EXPECTED_CERT_SHA256
        val officialWithColons = official.chunked(2).joinToString(":").uppercase()
        val tampered = "00".repeat(32)

        assertTrue(SignatureVerifier.matchesExpectedFingerprint(listOf(official)))
        assertTrue(SignatureVerifier.matchesExpectedFingerprint(listOf(officialWithColons)))
        assertFalse(SignatureVerifier.matchesExpectedFingerprint(emptyList()))
        assertFalse(SignatureVerifier.matchesExpectedFingerprint(listOf(tampered)))
        assertFalse(SignatureVerifier.matchesExpectedFingerprint(listOf(official, tampered)))
        assertFalse(SignatureVerifier.matchesExpectedFingerprint(listOf("not-a-sha256")))
    }
}
