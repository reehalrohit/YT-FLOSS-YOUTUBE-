package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.community.YouTubeInnerTubeClient
import io.github.ytfloss.security.YouTubeCookieStore
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class V0317Issue1SessionFixTest {

    private val loggedOutJson = """{ "responseContext": { "mainAppWebResponseContext": { "loggedOut": true } } }"""
    private val emptyLoggedInJson = """{ "responseContext": { "mainAppWebResponseContext": { "loggedOut": false } } }"""

    private fun fakeClient(responder: (okhttp3.Request) -> Pair<Int, String>): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val (code, body) = responder(req)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code in 200..299) "OK" else "Error")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

    @Test
    fun `fetchAccountPlaylists returns failure instead of throwing on logged-out response and skips fallback`() = runTest {
        val calls = AtomicInteger(0)
        val authCaptured = AtomicReference<String?>(null)
        val client = YouTubeInnerTubeClient(
            cookieHeaderProvider = { "SAPISID=s1; SID=sid1" },
            authorizationHeaderProvider = { "SAPISIDHASH 1_abc" },
            client = fakeClient { req ->
                calls.incrementAndGet()
                authCaptured.set(req.header("Authorization"))
                200 to loggedOutJson
            },
        )

        val result = client.fetchAccountPlaylists("IN")
        assertTrue(result.isFailure)
        assertTrue(YouTubeInnerTubeClient.isSessionExpiredError(result.exceptionOrNull()))
        assertEquals(1, calls.get())
        assertEquals("SAPISIDHASH 1_abc", authCaptured.get())
    }

    @Test
    fun `fetchAccountPlaylists returns failure instead of throwing when FElibrary fallback is logged out`() = runTest {
        val calls = AtomicInteger(0)
        val client = YouTubeInnerTubeClient(
            cookieHeaderProvider = { "SAPISID=s1; SID=sid1" },
            authorizationHeaderProvider = { null },
            client = fakeClient {
                val n = calls.incrementAndGet()
                200 to if (n == 1) emptyLoggedInJson else loggedOutJson
            },
        )

        val result = client.fetchAccountPlaylists("IN")
        assertTrue(result.isFailure)
        assertTrue(YouTubeInnerTubeClient.isSessionExpiredError(result.exceptionOrNull()))
        assertEquals(2, calls.get())
    }

    @Test
    fun `fetchAccountProfile returns failure instead of throwing on logged-out response`() = runTest {
        val client = YouTubeInnerTubeClient(
            cookieHeaderProvider = { "SAPISID=s1" },
            authorizationHeaderProvider = { null },
            client = fakeClient { 200 to loggedOutJson },
        )

        val result = client.fetchAccountProfile("IN")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is YouTubeInnerTubeClient.SessionExpiredException)
    }

    @Test
    fun `buildMultiSchemeAuthorizationHeader emits SAPISIDHASH, SAPISID1PHASH, and SAPISID3PHASH`() {
        val header = YouTubeCookieStore.buildMultiSchemeAuthorizationHeader(
            sapisid = "s_plain",
            secure1pSapisid = "s_1p",
            secure3pSapisid = "s_3p",
            origin = "https://www.youtube.com",
            timestampSec = 1700000000L,
        )
        requireNotNull(header)
        val parts = header.split(" ")
        assertEquals(6, parts.size)
        assertEquals("SAPISIDHASH", parts[0])
        assertTrue(parts[1].startsWith("1700000000_"))
        assertEquals("SAPISID1PHASH", parts[2])
        assertTrue(parts[3].startsWith("1700000000_"))
        assertEquals("SAPISID3PHASH", parts[4])
        assertTrue(parts[5].startsWith("1700000000_"))

        assertNull(YouTubeCookieStore.buildMultiSchemeAuthorizationHeader(null, "", "   "))
        assertFalse(YouTubeInnerTubeClient.isSessionExpiredError(IllegalStateException("Network timeout")))
    }

    @Test
    fun `AppChangelog lists v0_3_17`() {
        val entry = AppChangelog.entries.firstOrNull { it.version == "v0.3.17" }
        assertEquals("v0.3.17", entry?.version)
        assertTrue(entry?.highlights?.any { it.contains("Issue #1") } == true)
    }
}
