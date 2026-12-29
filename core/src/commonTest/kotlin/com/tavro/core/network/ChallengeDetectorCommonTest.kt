package com.tavro.core.network

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChallengeDetectorCommonTest {

    @Test
    fun onlyChallengeStatusCodesCount() {
        val headers = mapOf("cf-mitigated" to "challenge")
        assertTrue(ChallengeDetector.isChallenge(403, headers, ""))
        assertTrue(ChallengeDetector.isChallenge(503, headers, ""))
        assertFalse(ChallengeDetector.isChallenge(200, headers, "<title>Just a moment"))
        assertFalse(ChallengeDetector.isChallenge(404, headers, ""))
        assertFalse(ChallengeDetector.isChallenge(500, headers, "cf-browser-verification"))
    }

    @Test
    fun headerLookupIsCaseInsensitiveLikeOkHttp() {
        assertTrue(ChallengeDetector.isChallenge(403, mapOf("CF-Mitigated" to "Challenge"), ""))
        assertTrue(ChallengeDetector.isChallenge(403, mapOf("cf-MITIGATED" to "CHALLENGE"), ""))
        assertFalse(ChallengeDetector.isChallenge(403, mapOf("cf-mitigated" to "other"), "plain body"))
        assertFalse(ChallengeDetector.isChallenge(403, emptyMap(), "plain body"))
    }

    @Test
    fun bodyMarkersDetectedOnChallengeCodes() {
        assertTrue(ChallengeDetector.isChallenge(503, emptyMap(), "<html><title>Just a moment...</title>"))
        assertTrue(ChallengeDetector.isChallenge(403, emptyMap(), "<title>Attention Required! | Cloudflare"))
        assertTrue(ChallengeDetector.isChallenge(403, emptyMap(), "src=\"https://challenges.cloudflare.com/turnstile/v0/api.js\""))
        assertTrue(ChallengeDetector.isChallenge(503, emptyMap(), "class=\"cf-browser-verification\""))
        assertFalse(ChallengeDetector.isChallenge(403, emptyMap(), "<title>Just a second</title>"))
    }
}
