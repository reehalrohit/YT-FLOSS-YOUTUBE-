package io.github.ytfloss

import io.github.ytfloss.security.AppGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppGuardTest {

    @Test
    fun expectedPackageAndCertDigest_decodeCorrectly() {
        assertEquals("io.github.ytfloss", AppGuard.expectedPackageName())
        val hex = AppGuard.expectedCertDigest().joinToString(":") { "%02X".format(it) }
        assertEquals(
            "6E:02:D4:F3:DE:16:7F:64:6F:01:49:83:85:62:EC:83:0B:1B:06:DC:38:5C:38:8F:0A:9E:77:56:BC:22:8E:04",
            hex,
        )
    }

    @Test
    fun isDataDirValid_acceptsStandardAndSystemMultiUser_rejectsCloners() {
        assertTrue(AppGuard.isDataDirValid("/data/user/0/io.github.ytfloss"))
        assertTrue(AppGuard.isDataDirValid("/data/user/999/io.github.ytfloss"))
        assertTrue(AppGuard.isDataDirValid("/data/user/0/io.github.ytfloss/files"))

        assertFalse(AppGuard.isDataDirValid("/data/user/0/io.github.ytfloss.clone"))
        assertFalse(AppGuard.isDataDirValid("/data/user/0/com.lbe.parallel.intl/virtual/io.github.ytfloss"))
        assertFalse(AppGuard.isDataDirValid("/data/data/com.excelliance.dualaid/dualspace/io.github.ytfloss"))
        assertFalse(AppGuard.isDataDirValid("/data/user/0/com.other.app"))
    }
}
