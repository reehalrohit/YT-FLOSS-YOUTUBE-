package io.github.ytfloss.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Debug
import android.os.Process
import java.io.File
import java.security.MessageDigest
import kotlin.system.exitProcess

internal object AppGuard {

    private val KEY = byteArrayOf(
        90.toByte(), (-93).toByte(), 31.toByte(), (-57).toByte(),
        (-126).toByte(), 77.toByte(), (-111).toByte(), 110.toByte(),
    )

    private val PKG_ENC = byteArrayOf(
        51.toByte(), (-52).toByte(), 49.toByte(), (-96).toByte(), (-21).toByte(),
        57.toByte(), (-7).toByte(), 27.toByte(), 56.toByte(), (-115).toByte(),
        102.toByte(), (-77).toByte(), (-28).toByte(), 33.toByte(), (-2).toByte(),
        29.toByte(), 41.toByte(),
    )

    private val CERT_ENC = byteArrayOf(
        52.toByte(), (-95).toByte(), (-53).toByte(), 52.toByte(), 92.toByte(),
        91.toByte(), (-18).toByte(), 10.toByte(), 53.toByte(), (-94).toByte(),
        86.toByte(), 68.toByte(), 7.toByte(), 47.toByte(), 125.toByte(),
        (-19).toByte(), 81.toByte(), (-72).toByte(), 25.toByte(), 27.toByte(),
        (-70).toByte(), 17.toByte(), (-87).toByte(), (-31).toByte(), 80.toByte(),
        61.toByte(), 104.toByte(), (-111).toByte(), 62.toByte(), 111.toByte(),
        31.toByte(), 106.toByte(),
    )

    private val PATH_SEG_ENC = byteArrayOf(
        117.toByte(), (-54).toByte(), 112.toByte(), (-23).toByte(), (-27).toByte(),
        36.toByte(), (-27).toByte(), 6.toByte(), 47.toByte(), (-63).toByte(),
        49.toByte(), (-66).toByte(), (-10).toByte(), 43.toByte(), (-3).toByte(),
        1.toByte(), 41.toByte(), (-48).toByte(),
    )

    private val FRIDA_ENC = byteArrayOf(
        60.toByte(), (-47).toByte(), 118.toByte(), (-93).toByte(), (-29).toByte(),
        96.toByte(), (-16).toByte(), 9.toByte(), 63.toByte(), (-51).toByte(),
        107.toByte(),
    )

    private val GADGET_ENC = byteArrayOf(
        60.toByte(), (-47).toByte(), 118.toByte(), (-93).toByte(), (-29).toByte(),
        96.toByte(), (-10).toByte(), 15.toByte(), 62.toByte(), (-60).toByte(),
        122.toByte(), (-77).toByte(),
    )

    private val XPOSED_ENC = byteArrayOf(
        62.toByte(), (-58).toByte(), 49.toByte(), (-75).toByte(), (-19).toByte(),
        47.toByte(), (-25).toByte(), 64.toByte(), 59.toByte(), (-51).toByte(),
        123.toByte(), (-75).toByte(), (-19).toByte(), 36.toByte(), (-11).toByte(),
        64.toByte(), 34.toByte(), (-45).toByte(), 112.toByte(), (-76).toByte(),
        (-25).toByte(), 41.toByte(), (-65).toByte(), 54.toByte(), 42.toByte(),
        (-52).toByte(), 108.toByte(), (-94).toByte(), (-26).toByte(), 15.toByte(),
        (-29).toByte(), 7.toByte(), 62.toByte(), (-60).toByte(), 122.toByte(),
    )

    private val SUBSTRATE_ENC = byteArrayOf(
        54.toByte(), (-54).toByte(), 125.toByte(), (-76).toByte(), (-9).toByte(),
        47.toByte(), (-30).toByte(), 26.toByte(), 40.toByte(), (-62).toByte(),
        107.toByte(), (-94).toByte(),
    )

    private val MAPS_ENC = byteArrayOf(
        117.toByte(), (-45).toByte(), 109.toByte(), (-88).toByte(), (-31).toByte(),
        98.toByte(), (-30).toByte(), 11.toByte(), 54.toByte(), (-59).toByte(),
        48.toByte(), (-86).toByte(), (-29).toByte(), 61.toByte(), (-30).toByte(),
    )

    private val VIRTUAL_MARKERS = arrayOf(
        byteArrayOf(42.toByte(), (-62).toByte(), 109.toByte(), (-90).toByte(), (-18).toByte(), 33.toByte(), (-12).toByte(), 2.toByte()),
        byteArrayOf(62.toByte(), (-42).toByte(), 126.toByte(), (-85).toByte(), (-15).toByte(), 61.toByte(), (-16).toByte(), 13.toByte(), 63.toByte()),
        byteArrayOf(44.toByte(), (-54).toByte(), 109.toByte(), (-77).toByte(), (-9).toByte(), 44.toByte(), (-3).toByte(), 15.toByte(), 42.toByte(), (-45).toByte()),
        byteArrayOf(57.toByte(), (-52).toByte(), 114.toByte(), (-23).toByte(), (-18).toByte(), 47.toByte(), (-12).toByte(), 64.toByte()),
        byteArrayOf(62.toByte(), (-56).toByte(), 111.toByte(), (-85).toByte(), (-9).toByte(), 42.toByte(), (-8).toByte(), 0.toByte()),
        byteArrayOf(57.toByte(), (-49).toByte(), 112.toByte(), (-87).toByte(), (-25).toByte()),
    )

    internal fun decodeBytes(encoded: ByteArray): ByteArray {
        val out = ByteArray(encoded.size)
        for (i in encoded.indices) {
            out[i] = (encoded[i].toInt() xor KEY[i % KEY.size].toInt()).toByte()
        }
        return out
    }

    internal fun decodeString(encoded: ByteArray): String = String(decodeBytes(encoded), Charsets.UTF_8)

    internal fun expectedPackageName(): String = decodeString(PKG_ENC)

    internal fun expectedCertDigest(): ByteArray = decodeBytes(CERT_ENC)

    internal fun isDataDirValid(dataDir: String): Boolean {
        val lower = dataDir.lowercase()
        val expectedSeg = decodeString(PATH_SEG_ENC).lowercase()
        if (!lower.endsWith(expectedSeg) && !lower.contains("$expectedSeg/")) {
            return false
        }
        return VIRTUAL_MARKERS.none { lower.contains(decodeString(it)) }
    }

    internal fun isSignatureValid(certBytes: ByteArray): Boolean {
        val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
        return MessageDigest.isEqual(digest, expectedCertDigest())
    }

    internal fun isEnvironmentClean(context: Context): Boolean {
        if (context.packageName != expectedPackageName()) return false
        if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) return false
        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) return false
        val dataDir = context.applicationInfo.dataDir.orEmpty()
        val filesPath = runCatching { context.filesDir.absolutePath }.getOrDefault("")
        if (dataDir.isNotEmpty() && !isDataDirValid(dataDir)) return false
        if (filesPath.isNotEmpty() && !isDataDirValid(filesPath)) return false
        if (isRuntimeHooked()) return false
        return true
    }

    private fun isRuntimeHooked(): Boolean {
        val hasXposed = runCatching {
            Class.forName(decodeString(XPOSED_ENC))
            true
        }.getOrDefault(false)
        if (hasXposed) return true

        val needles = listOf(
            decodeString(FRIDA_ENC),
            decodeString(GADGET_ENC),
            decodeString(SUBSTRATE_ENC),
        )
        return runCatching {
            val maps = File(decodeString(MAPS_ENC))
            if (!maps.canRead()) return@runCatching false
            maps.useLines { lines ->
                lines.any { line ->
                    val lower = line.lowercase()
                    needles.any { lower.contains(it) }
                }
            }
        }.getOrDefault(false)
    }

    @Suppress("unused")
    internal fun terminateProcess() {
        Process.killProcess(Process.myPid())
        exitProcess(1)
    }
}
