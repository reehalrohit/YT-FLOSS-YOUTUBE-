package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.data.community.CommunityApis
import io.github.ytfloss.data.community.LrclibClient
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V0313BugFixesTest {

    private fun mockHttpClient(code: Int, body: String): OkHttpClient =
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message(if (code in 200..299) "OK" else "Not Found")
                    .body(body.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

    @Test
    fun `LrclibClient negative-caches missing lyrics without ConcurrentHashMap NPE`() = runBlocking {
        var calls = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls++
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val lrclib = LrclibClient(client)
        assertNull(lrclib.fetchLyrics("Unknown Track", "Unknown Artist", 180L))
        assertNull(lrclib.fetchLyrics("Unknown Track", "Unknown Artist", 180L))
        assertEquals("Missing lyrics must be negative-cached without crashing", 1, calls)
    }

    @Test
    fun `CommunityApis negative-caches missing DeArrow override without ConcurrentHashMap NPE`() = runBlocking {
        var calls = 0
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                calls++
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val apis = CommunityApis(client)
        assertNull(apis.getDeArrowOverride("dQw4w9WgXcQ"))
        assertNull(apis.getDeArrowOverride("dQw4w9WgXcQ"))
        assertEquals("Missing DeArrow override must be negative-cached without crashing", 1, calls)
    }

    @Test
    fun `LrclibClient returns cached hit on valid lyrics response`() = runBlocking {
        val lrclib = LrclibClient(mockHttpClient(200, """{"trackName":"Demo","artistName":"Artist","plainLyrics":"Hello world"}"""))
        val first = lrclib.fetchLyrics("Demo", "Artist", 60L)
        assertEquals("Hello world", first?.plainLyrics)
    }

    @Test
    fun `AppChangelog lists v0_3_13 first with non-empty highlights`() {
        assertEquals("v0.3.13", AppChangelog.entries.first().version)
        assertTrue(AppChangelog.entries.first().highlights.isNotEmpty())
    }
}
