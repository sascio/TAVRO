package com.tavro.core.network

/**
 * Detects Cloudflare Turnstile, Bot Fight Mode, and anti-bot mitigation challenges.
 *
 * Headers arrive as a plain map so this stays in commonMain; the lookup is
 * case-insensitive, matching the OkHttp `Headers` behaviour this replaced.
 * Callers on the networking seam pass their response headers through.
 */
object ChallengeDetector {

    fun isChallenge(code: Int, headers: Map<String, String>, bodyHead: String): Boolean {
        if (code != 403 && code != 503) return false

        val cfMitigated = headers.entries
            .firstOrNull { it.key.equals("cf-mitigated", ignoreCase = true) }?.value
        if (cfMitigated.equals("challenge", ignoreCase = true)) return true

        return "<title>Just a moment" in bodyHead ||
                "<title>Attention Required" in bodyHead ||
                "challenges.cloudflare.com/turnstile" in bodyHead ||
                "cf-browser-verification" in bodyHead
    }
}
