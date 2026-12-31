// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
package com.tavro.core.network

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChallengeDetectorTest {

    @Test
    fun cfMitigatedHeaderDetectsChallengeCaseInsensitively() {
        assertTrue(
            ChallengeDetector.isChallenge(
                403,
                mapOf("CF-Mitigated" to listOf("Challenge")),
                "",
            ),
        )
        assertTrue(
            ChallengeDetector.isChallenge(
                503,
                mapOf("cf-mitigated" to listOf("challenge")),
                "<html></html>",
            ),
        )
    }

    @Test
    fun bodyMarkersDetectChallengeOn403And503() {
        for (code in listOf(403, 503)) {
            assertTrue(ChallengeDetector.isChallenge(code, emptyMap(), "<title>Just a moment...</title>"))
            assertTrue(ChallengeDetector.isChallenge(code, emptyMap(), "<title>Attention Required! | Cloudflare</title>"))
            assertTrue(ChallengeDetector.isChallenge(code, emptyMap(), "src=\"https://challenges.cloudflare.com/turnstile/v0/api.js\""))
            assertTrue(ChallengeDetector.isChallenge(code, emptyMap(), "cf-browser-verification"))
        }
    }

    @Test
    fun otherStatusCodesAreNeverChallenges() {
        val headers = mapOf("cf-mitigated" to listOf("challenge"))
        for (code in listOf(200, 301, 401, 404, 429, 500)) {
            assertFalse(ChallengeDetector.isChallenge(code, headers, "<title>Just a moment</title>"))
        }
    }

    @Test
    fun plain403And503WithoutMarkersAreNotChallenges() {
        assertFalse(ChallengeDetector.isChallenge(403, emptyMap(), "Forbidden"))
        assertFalse(ChallengeDetector.isChallenge(503, mapOf("cf-mitigated" to listOf("other")), "Service Unavailable"))
        assertFalse(ChallengeDetector.isChallenge(403, mapOf("cf-mitigated" to emptyList()), ""))
    }
}
