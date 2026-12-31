// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
package com.tavro.core.network

/**
 * Detects Cloudflare Turnstile, Bot Fight Mode, and anti-bot mitigation challenges.
 *
 * Moved to commonMain (expert AA, round 6): the only platform coupling was
 * OkHttp `Headers`, replaced by the transport-neutral header map the
 * [TavroHttp] seam already exposes ([TavroHttpResponse.headers]). Lookup
 * stays case-insensitive, matching OkHttp `Headers.get` and
 * [TavroHttpResponse.header]. Zero callers at e428e5c, so no call-site
 * rebind is needed; future callers pass `response.headers` directly.
 */
object ChallengeDetector {

    fun isChallenge(code: Int, headers: Map<String, List<String>>, bodyHead: String): Boolean {
        if (code != 403 && code != 503) return false

        val cfMitigated = headers.entries
            .firstOrNull { it.key.equals("cf-mitigated", ignoreCase = true) }
            ?.value?.firstOrNull()
        if (cfMitigated.equals("challenge", ignoreCase = true)) return true

        return "<title>Just a moment" in bodyHead ||
                "<title>Attention Required" in bodyHead ||
                "challenges.cloudflare.com/turnstile" in bodyHead ||
                "cf-browser-verification" in bodyHead
    }
}
