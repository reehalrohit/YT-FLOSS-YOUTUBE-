package io.github.ytfloss

import io.github.ytfloss.security.YouTubeCookieStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountCookiesTest {

    @Test
    fun parseNetscapeCookies_handlesHttpOnlyCommentsAndFiltersDomains() {
        val raw = """
            # Netscape HTTP Cookie File
            # Comment line
            .youtube.com	TRUE	/	TRUE	1893456000	SAPISID	abc123
            #HttpOnly_.youtube.com	TRUE	/	TRUE	1893456000	__Secure-3PSID	xyz789
            .google.com	TRUE	/	TRUE	1893456000	SID	sidval
            .evil.com	TRUE	/	TRUE	1893456000	TRACKER	bad
            sponsor.ajay.app	FALSE	/	TRUE	1893456000	NOPE	bad2
        """.trimIndent()

        val parsed = YouTubeCookieStore.parseAnyCookieInput(raw)
        assertEquals(3, parsed.size)
        assertTrue(YouTubeCookieStore.hasYouTubeAuthCookies(parsed))
        assertTrue(parsed.none { it.domain.contains("evil.com") || it.domain.contains("ajay.app") })

        val header = YouTubeCookieStore.buildYouTubeCookieHeader(parsed)
        assertTrue(header.contains("SAPISID=abc123"))
        assertTrue(header.contains("__Secure-3PSID=xyz789"))
        assertTrue(header.contains("SID=sidval"))
        assertFalse(header.contains("TRACKER="))
    }

    @Test
    fun parseJsonCookies_supportsCookieEditorFormat() {
        val raw = """
            [
              {"domain": ".youtube.com", "name": "LOGIN_INFO", "value": "token123", "path": "/", "secure": true, "hostOnly": false, "expirationDate": 1893456000.5},
              {"domain": ".example.org", "name": "ignore", "value": "nope", "path": "/", "secure": true}
            ]
        """.trimIndent()

        val parsed = YouTubeCookieStore.parseAnyCookieInput(raw)
        assertEquals(1, parsed.size)
        assertEquals("LOGIN_INFO", parsed.first().name)
        assertEquals(1893456000L, parsed.first().expires)
        assertTrue(YouTubeCookieStore.hasYouTubeAuthCookies(parsed))
    }

    @Test
    fun parseCookieHeader_stripsPrefixAndRejectsCrLf() {
        val raw = "Cookie: SAPISID=s1; PREF=f4=4000000\r\nEvil: 1"
        val parsed = YouTubeCookieStore.parseAnyCookieInput(raw)
        assertEquals(1, parsed.size)
        assertEquals("SAPISID", parsed.first().name)
        assertEquals("s1", parsed.first().value)
        assertEquals(".youtube.com", parsed.first().domain)
    }

    @Test
    fun toNetscapeCookiesTxt_outputsSevenTabSeparatedColumns() {
        val parsed = YouTubeCookieStore.parseAnyCookieInput("SAPISID=abc; VISITOR_INFO1_LIVE=v1")
        val txt = YouTubeCookieStore.toNetscapeCookiesTxt(parsed)
        val dataLines = txt.lines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertEquals(2, dataLines.size)
        dataLines.forEach { line ->
            assertEquals(7, line.split("\t").size)
        }
    }

    @Test
    fun shouldAttachCookiesToUrl_onlyAllowsHttpsYouTubeHosts() {
        assertTrue(YouTubeCookieStore.shouldAttachCookiesToUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(YouTubeCookieStore.shouldAttachCookiesToUrl("https://m.youtube.com/"))
        assertTrue(YouTubeCookieStore.shouldAttachCookiesToUrl("https://music.youtube.com/"))
        assertTrue(YouTubeCookieStore.shouldAttachCookiesToUrl("https://youtu.be/dQw4w9WgXcQ"))

        assertFalse(YouTubeCookieStore.shouldAttachCookiesToUrl("http://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertFalse(YouTubeCookieStore.shouldAttachCookiesToUrl("https://sponsor.ajay.app/api/skipSegments"))
        assertFalse(YouTubeCookieStore.shouldAttachCookiesToUrl("https://returnyoutubedislikeapi.com/votes"))
        assertFalse(YouTubeCookieStore.shouldAttachCookiesToUrl("https://api.github.com/repos/reehalrohit/YT-FLOSS-YOUTUBE-"))
        assertFalse(YouTubeCookieStore.shouldAttachCookiesToUrl("https://lrclib.net/api/get"))
        assertFalse(YouTubeCookieStore.shouldAttachCookiesToUrl("https://notyoutube.com/watch"))
    }
}
