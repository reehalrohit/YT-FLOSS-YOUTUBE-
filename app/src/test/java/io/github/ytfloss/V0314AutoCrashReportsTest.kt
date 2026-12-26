package io.github.ytfloss

import io.github.ytfloss.data.community.AppChangelog
import io.github.ytfloss.security.CrashReportEntry
import io.github.ytfloss.security.CrashReporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V0314AutoCrashReportsTest {

    private fun sampleEntry(extra: String = ""): CrashReportEntry = CrashReportEntry(
        fileName = "crash_1700000000000.txt",
        timestampMs = 1700000000000L,
        summary = "NullPointerException: boom",
        content = """
            YT Floss Crash Report
            =====================
            App: v0.3.14 (19)
            Exception: NullPointerException: boom
            $extra
        """.trimIndent(),
    )

    @Test
    fun `validateWebhookUrl accepts HTTPS and rejects HTTP or credentials`() {
        assertNotNull(CrashReporter.validateWebhookUrl("https://ntfy.sh/ytfloss-test"))
        assertNotNull(CrashReporter.validateWebhookUrl("  https://discord.com/api/webhooks/123/abc  "))
        assertNull(CrashReporter.validateWebhookUrl(""))
        assertNull(CrashReporter.validateWebhookUrl("http://example.com/hook"))
        assertNull(CrashReporter.validateWebhookUrl("https://user:pass@example.com/hook"))
        assertNull(CrashReporter.validateWebhookUrl("not a url"))
    }

    @Test
    fun `sanitizeForUpload redacts cookies tokens and signed googlevideo URLs`() {
        val raw = """
            Cookie: SAPISID=secret123; SID=xyz
            Authorization: Bearer super_secret
            https://rr1---sn.googlevideo.com/videoplayback?expire=123&sig=abcdef
            https://example.com/api?token=my_tok&ok=1
        """.trimIndent()
        val clean = CrashReporter.sanitizeForUpload(raw)
        assertFalse(clean.contains("secret123"))
        assertFalse(clean.contains("super_secret"))
        assertFalse(clean.contains("abcdef"))
        assertFalse(clean.contains("my_tok"))
        assertTrue(clean.contains("[REDACTED]"))
        assertTrue(clean.contains("[REDACTED_STREAM_URL]"))
    }

    @Test
    fun `buildWebhookPayload formats Discord Slack ntfy and generic JSON properly`() {
        val entry = sampleEntry("Cookie: SID=leak")

        val (discordType, discordBody) = CrashReporter.buildWebhookPayload(
            entry,
            "https://discord.com/api/webhooks/1234/token",
        )
        assertTrue(discordType.contains("application/json"))
        assertTrue(discordBody.contains("\"content\""))
        assertFalse(discordBody.contains("SID=leak"))

        val (slackType, slackBody) = CrashReporter.buildWebhookPayload(
            entry,
            "https://hooks.slack.com/services/T000/B000/XXX",
        )
        assertTrue(slackType.contains("application/json"))
        assertTrue(slackBody.contains("\"text\""))

        val (ntfyType, ntfyBody) = CrashReporter.buildWebhookPayload(
            entry,
            "https://ntfy.sh/my-topic",
        )
        assertTrue(ntfyType.contains("text/plain"))
        assertTrue(ntfyBody.contains("NullPointerException"))

        val (jsonType, jsonBody) = CrashReporter.buildWebhookPayload(
            entry,
            "https://collector.example.org/crash",
        )
        assertTrue(jsonType.contains("application/json"))
        assertTrue(jsonBody.contains("\"summary\""))
        assertTrue(jsonBody.contains("\"fileName\""))
    }

    @Test
    fun `buildGitHubIssueUrl redacts sensitive strings`() {
        val entry = sampleEntry("Cookie: SID=topsecret")
        val url = CrashReporter.buildGitHubIssueUrl(entry)
        assertTrue(url.startsWith("https://github.com/reehalrohit/YT-FLOSS-YOUTUBE-/issues/new"))
        assertFalse(url.contains("topsecret"))
    }

    @Test
    fun `AppChangelog lists v0_3_14 first with non-empty highlights`() {
        assertEquals("v0.3.14", AppChangelog.entries.first().version)
        assertTrue(AppChangelog.entries.first().highlights.isNotEmpty())
    }
}
