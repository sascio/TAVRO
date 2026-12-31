// Expert CD round20 (sascio): Help chain pure sanitizer, head 84cce23.
// Source: PR77 68c7dd0 core telemetry sanitizer lines 3-55 verbatim.
// The breadcrumb ring buffer from the same file is NOT staged: it relies
// on platform locking, so it stays caller/platform-side. This object is
// pure string policy only; it collects and sends nothing.
package com.tavro.core.telemetry

/**
 * Privacy-first sanitizer & screen-breadcrumb ring buffer for crash & feedback telemetry.
 *
 * Guarantees:
 * - Zero emails, Bearer/JWT tokens, query-param secrets, or local user paths leave the device.
 * - Navigation breadcrumbs strip dynamic media/user IDs so watch history is never captured.
 */
object TelemetrySanitizer {
    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val BEARER_REGEX = Regex("(?i)\\bBearer\\s+[A-Za-z0-9._~+/=-]+")
    private val QUERY_SECRET_REGEX = Regex(
        "(?i)([?&](?:api_key|apikey|token|access_token|refresh_token|key|secret|auth|password|sig|signature)=)[^&\\s]+"
    )
    private val DATA_PATH_REGEX = Regex("/data/user/\\d+/[^\\s/:]+")

    fun sanitize(raw: String?, maxLength: Int = 20_000): String {
        if (raw.isNullOrBlank()) return ""
        var cleaned = EMAIL_REGEX.replace(raw, "[email-redacted]")
        cleaned = BEARER_REGEX.replace(cleaned, "Bearer [redacted]")
        cleaned = QUERY_SECRET_REGEX.replace(cleaned, "$1[redacted]")
        cleaned = DATA_PATH_REGEX.replace(cleaned, "/app")
        val trimmed = cleaned.trim()
        return if (trimmed.length > maxLength) {
            trimmed.take(maxLength - 1) + "…"
        } else {
            trimmed
        }
    }

    /**
     * Converts a Jetpack Navigation route (e.g. `details/movie/550?title=Fight+Club`)
     * into a clean, privacy-safe screen name (`details`) with zero watch-history identifiers.
     */
    fun sanitizeRouteName(route: String?): String? {
        if (route.isNullOrBlank()) return null
        val withoutQuery = route.substringBefore('?').trim().trim('/')
        if (withoutQuery.isBlank()) return null
        val segments = withoutQuery.split('/').filter { it.isNotBlank() }
        if (segments.isEmpty()) return null
        return when (segments.first().lowercase()) {
            "settings" -> if (segments.size >= 2) "settings/${segments[1].take(32)}" else "settings"
            "player" -> "player"
            "details" -> "details"
            "home" -> "home"
            "search" -> "search"
            "library" -> "library"
            "profile" -> "profile"
            "recommender" -> "discover"
            "onboarding" -> "onboarding"
            else -> segments.first().take(32).replace(Regex("[^A-Za-z0-9_-]"), "")
        }.takeIf { it.isNotBlank() }
    }
}
