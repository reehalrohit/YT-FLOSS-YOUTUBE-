package io.github.ytfloss

import io.github.ytfloss.data.community.LastFmClient
import io.github.ytfloss.data.playback.AudioEffectsManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V037MusicFeaturesTest {

    @Test
    fun `presetGainLevels returns all zeros for Flat`() {
        val five = AudioEffectsManager.presetGainLevels("Flat", 5, -1500, 1500)
        assertEquals(listOf<Short>(0, 0, 0, 0, 0), five)
    }

    @Test
    fun `presetGainLevels scales smoothly for 5 and 10 bands within range`() {
        val five = AudioEffectsManager.presetGainLevels("Bass Boost", 5, -1500, 1500)
        assertEquals(5, five.size)
        assertTrue(five[0] > five[4])
        assertTrue(five.all { it in -1500..1500 })

        val ten = AudioEffectsManager.presetGainLevels("Rock", 10, -1000, 1000)
        assertEquals(10, ten.size)
        assertTrue(ten.all { it in -1000..1000 })
        assertTrue(ten[0] > ten[5])
        assertTrue(ten[9] > ten[5])
    }

    @Test
    fun `presetGainLevels handles edge band counts safely`() {
        assertEquals(emptyList<Short>(), AudioEffectsManager.presetGainLevels("Pop", 0, -1500, 1500))
        val single = AudioEffectsManager.presetGainLevels("Vocal", 1, -1500, 1500)
        assertEquals(1, single.size)
        assertTrue(single[0] in -1500..1500)
    }

    @Test
    fun `parseLevelsCsv skips blank and invalid tokens`() {
        assertEquals(emptyList<Int>(), AudioEffectsManager.parseLevelsCsv(""))
        assertEquals(emptyList<Int>(), AudioEffectsManager.parseLevelsCsv("   "))
        assertEquals(listOf(300, -150, 0, 450), AudioEffectsManager.parseLevelsCsv("300, -150, bad, 0, , 450"))
    }

    @Test
    fun `computeApiSig is deterministic, sorted, and ignores format and callback`() {
        val paramsA = linkedMapOf(
            "username" to "alice",
            "method" to "auth.getMobileSession",
            "api_key" to "testkey",
            "format" to "json",
            "callback" to "cb",
        )
        val paramsB = linkedMapOf(
            "api_key" to "testkey",
            "username" to "alice",
            "method" to "auth.getMobileSession",
        )
        val sigA = LastFmClient.computeApiSig(paramsA, "mysecret")
        val sigB = LastFmClient.computeApiSig(paramsB, "mysecret")
        assertEquals(sigA, sigB)
        assertEquals(32, sigA.length)
        // MD5("api_keytestkeymethodauth.getMobileSessionusernamealicemysecret")
        assertEquals("7fb109c15e2bf42f4fcb60c7d38aa355", sigA)
    }
}
