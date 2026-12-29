package com.tavro.core.network

/**
 * Pure stream-URL cleanup, extracted verbatim from
 * `PlayerPlaybackNetworking.sanitizeHttpStreamUrl` (which now delegates
 * here) so common code — the matcher first — can use it without dragging
 * the Android networking stack into commonMain. Behaviour is identical
 * to the original: only the part after the authority is escaped, and
 * non-http(s) input is returned trimmed but otherwise untouched.
 */
object StreamUrlSanitizer {

    fun sanitizeHttpStreamUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd < 0) return trimmed
        val pathStart = trimmed.indexOf('/', schemeEnd + 3).let { idx ->
            if (idx >= 0) idx else trimmed.indexOf('?', schemeEnd + 3)
        }
        if (pathStart < 0) return trimmed.replace(" ", "%20")
        val prefix = trimmed.substring(0, pathStart)
        val suffix = trimmed.substring(pathStart)
            .replace(" ", "%20")
            .replace("[", "%5B")
            .replace("]", "%5D")
            .replace("\t", "%09")
            .replace("\r", "")
            .replace("\n", "")
        return prefix + suffix
    }
}
