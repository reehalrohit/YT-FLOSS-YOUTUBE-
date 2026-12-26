package io.github.ytfloss.security

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import io.github.ytfloss.BuildConfig
import java.security.MessageDigest
import java.util.Locale

/**
 * Verifies the APK signing certificate SHA-256 fingerprint and package name in release builds.
 * Debug builds are bypassed so local development and unit tests continue to work normally.
 */
object SignatureVerifier {

    const val EXPECTED_PACKAGE_NAME = "io.github.ytfloss"
    const val EXPECTED_CERT_SHA256 = "6e02d4f3de167f646f0149838562ec830b1b06dc385c388f0a9e7756bc228e04"

    fun isOfficialBuild(context: Context): Boolean {
        if (BuildConfig.DEBUG) return true
        return verifyReleaseIntegrity(context)
    }

    private fun verifyReleaseIntegrity(context: Context): Boolean {
        if (context.packageName != EXPECTED_PACKAGE_NAME) return false
        val digests = getSigningCertSha256List(context)
        return matchesExpectedFingerprint(digests, EXPECTED_CERT_SHA256)
    }

    @Suppress("DEPRECATION")
    private fun getSigningCertSha256List(context: Context): List<String> {
        return runCatching {
            val pm = context.packageManager
            val signatures: Array<out Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = pkgInfo.signingInfo ?: return emptyList()
                signingInfo.apkContentsSigners?.takeIf { it.isNotEmpty() }
                    ?: signingInfo.signingCertificateHistory
            } else {
                val pkgInfo = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                pkgInfo.signatures
            }
            signatures
                ?.map { sig -> sha256Hex(sig.toByteArray()) }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            hex.append(HEX_CHARS[v ushr 4])
            hex.append(HEX_CHARS[v and 0x0F])
        }
        return hex.toString()
    }

    /**
     * Pure testable check: every active APK signer digest must match the expected SHA-256 fingerprint
     * (rejects empty lists and multi-signer certificate injection).
     */
    fun matchesExpectedFingerprint(
        actualDigests: List<String>,
        expectedHex: String = EXPECTED_CERT_SHA256,
    ): Boolean {
        if (actualDigests.isEmpty()) return false
        val normalizedExpected = normalizeHex(expectedHex)
        if (normalizedExpected.length != 64) return false
        val expectedBytes = normalizedExpected.toByteArray(Charsets.US_ASCII)
        return actualDigests.all { raw ->
            val normalizedActual = normalizeHex(raw)
            if (normalizedActual.length != 64) {
                false
            } else {
                MessageDigest.isEqual(expectedBytes, normalizedActual.toByteArray(Charsets.US_ASCII))
            }
        }
    }

    private fun normalizeHex(raw: String): String =
        raw.trim().replace(":", "").replace(" ", "").lowercase(Locale.ROOT)

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}
