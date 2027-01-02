// Expert CD round20 (sascio): Help chain pure-type tests, head 84cce23.
// kotlin-test only; no network, identity or telemetry collection.
package com.tavro.core.telemetry

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeedbackModelsTest {

    @Test
    fun feedbackKindWireNamesAreStable() {
        assertEquals("bug", FeedbackKind.BUG.wireName)
        assertEquals("feature", FeedbackKind.FEATURE.wireName)
        assertEquals("ticket", FeedbackKind.TICKET.wireName)
    }

    @Test
    fun submitRequestDefaultsMatchOriginalClient() {
        val request = FeedbackSubmitRequest(kind = "bug", title = "t", body = "b")
        assertEquals("mobile", request.platform)
        assertEquals("", request.appVersion)
        assertNull(request.versionCode)
        assertNull(request.stepsToReproduce)
        assertTrue(request.activePlugins.isEmpty())
        assertTrue(request.breadcrumbs.isEmpty())
    }

    @Test
    fun ticketAndReplyDefaultsMatchOriginalClient() {
        val ticket = UserSupportTicket()
        assertEquals("ticket", ticket.kind)
        assertEquals("open", ticket.status)
        assertTrue(ticket.replies.isEmpty())
        val reply = TicketReplyItem()
        assertEquals("admin", reply.senderRole)
        assertEquals("Tavro Support", reply.senderLabel)
    }

    @Test
    fun ecosystemLinksDefaultToProjectUrls() {
        val links = EcosystemLinks()
        assertEquals(EcosystemLinks.DEFAULT_GITHUB_ISSUES_URL, links.githubIssues)
        assertTrue(links.discord.startsWith("https://"))
        assertTrue(links.website.startsWith("https://"))
    }

    @Test
    fun ecosystemConfigResolutionKeepsHttpsAndFallsBackOtherwise() {
        val resolved = EcosystemLinks.fromConfig(
            EcosystemConfigEnvelope(
                links = EcosystemLinksNode(
                    discord = " https://example.com/discord ",
                    telegram = "http://insecure.example.com",
                    website = null,
                ),
                community = EcosystemCommunityNode(
                    telegram = "https://example.com/telegram",
                    bugReportUrl = "https://example.com/issues",
                ),
            ),
        )
        assertEquals("https://example.com/discord", resolved.discord)
        // Community node wins over links node, as in the original client.
        assertEquals("https://example.com/telegram", resolved.telegram)
        assertEquals("https://example.com/issues", resolved.githubIssues)
        assertEquals(EcosystemLinks.DEFAULT_WEBSITE_URL, resolved.website)
        assertEquals(EcosystemLinks(), EcosystemLinks.fromConfig(null))
    }

    @Test
    fun sanitizerRedactsEmailBearerQuerySecretAndDataPath() {
        val raw = "mail a@b.com Bearer abc.def https://x.test/?token=sekret&ok=1 /data/user/0/com.tavro/files"
        val cleaned = TelemetrySanitizer.sanitize(raw)
        assertTrue("[email-redacted]" in cleaned)
        assertTrue("Bearer [redacted]" in cleaned)
        assertTrue("token=[redacted]" in cleaned)
        assertTrue("ok=1" in cleaned)
        assertTrue("/app/files" in cleaned)
        assertTrue("sekret" !in cleaned)
    }

    @Test
    fun sanitizerBlankAndTruncation() {
        assertEquals("", TelemetrySanitizer.sanitize(null))
        assertEquals("", TelemetrySanitizer.sanitize("  "))
        val truncated = TelemetrySanitizer.sanitize("x".repeat(50), maxLength = 10)
        assertEquals(10, truncated.length)
        assertTrue(truncated.endsWith("…"))
    }

    @Test
    fun routeSanitizerStripsDynamicSegments() {
        assertEquals("details", TelemetrySanitizer.sanitizeRouteName("details/movie/550?title=X"))
        assertEquals("player", TelemetrySanitizer.sanitizeRouteName("/player/abc"))
        assertEquals("settings/help", TelemetrySanitizer.sanitizeRouteName("settings/help/extra"))
        assertEquals("discover", TelemetrySanitizer.sanitizeRouteName("recommender"))
        assertNull(TelemetrySanitizer.sanitizeRouteName(null))
        assertNull(TelemetrySanitizer.sanitizeRouteName("?only=query"))
    }
}
