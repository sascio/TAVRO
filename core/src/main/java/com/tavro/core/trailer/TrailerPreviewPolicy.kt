package com.tavro.core.trailer

import com.tavro.core.security.PrivateHostPolicy
import java.util.Locale

/** Independent device-local settings per trailer preview surface. */
data class TrailerPreviewSettings(
    val enabled: Boolean = false,
    val startWithSound: Boolean = false,
    val delaySeconds: Int = 0
) {
    fun normalized() = copy(delaySeconds = delaySeconds.coerceIn(0, 10))
}

/** A source explicitly supplied by catalog metadata. Never derive a raw video URL from an embed. */
sealed interface TrailerPreviewSource {
    data class Direct(
        val url: String,
        /** Remaining explicit direct-media candidates, in priority order. */
        val fallbackUrls: List<String> = emptyList()
    ) : TrailerPreviewSource {
        fun next(): Direct? = fallbackUrls.firstOrNull()?.let { Direct(it, fallbackUrls.drop(1)) }
    }
    data class YouTube(
        val videoId: String,
        /** Next candidates to try when [videoId] turns out unplayable. */
        val fallbackVideoIds: List<String> = emptyList(),
        /** Explicit direct-media candidates to try when every YouTube candidate fails. */
        val fallbackDirectUrls: List<String> = emptyList(),
    ) : TrailerPreviewSource {
        fun directFallback(): Direct? =
            fallbackDirectUrls.firstOrNull()?.let { Direct(it, fallbackDirectUrls.drop(1)) }
    }
}
data class TrailerPreviewCandidate(val url: String?, val type: String? = null, val title: String? = null)

/** Eligibility and exact official video identification for hero trailer sources.
 *
 * Backport of the PR #32 shared-module host validation into the shipped
 * Android :core parser, so the fix reaches the app instead of only the
 * not-yet-consumed :shared copy. Keep the two parsers in parity until
 * :core itself becomes the KMP module.
 */
object TrailerPreviewPolicy {
    /**
     * Catalog-supplied trailer URLs longer than this are refused. 8192 is
     * the common proxy/server request-line limit and far beyond any real
     * signed CDN trailer URL; anything longer is abuse or corruption, and
     * refusing it here keeps unbounded strings out of the player seams.
     */
    private const val MAX_URL_LENGTH = 8192

    private val videoId = Regex("^[A-Za-z0-9_-]{11}$")
    private val youtubeHosts = setOf("youtube.com", "www.youtube.com", "m.youtube.com")

    fun youtubeId(value: String?): String? {
        val raw = value?.trim().orEmpty()
        if (videoId.matches(raw)) return raw
        val uri = parseHttpsUrl(raw) ?: return null
        val host = uri.host
        val path = uri.path
        val key = when {
            host == "youtu.be" -> path.removePrefix("/").substringBefore("/")
            host in youtubeHosts && path == "/watch" -> {
                val ids = uri.rawQuery.orEmpty().split('&').filter { it.substringBefore('=') == "v" }
                ids.singleOrNull()?.substringAfter('=', "")
            }
            (host in youtubeHosts || host == "www.youtube-nocookie.com") && path.startsWith("/embed/") ->
                path.removePrefix("/embed/").substringBefore("/")
            host in youtubeHosts && path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore("/")
            else -> null
        }
        return key?.takeIf(videoId::matches)
    }

    /** Only supported, explicit HTTPS video/manifest URLs. Never accept platform CDN extraction. */
    fun directMediaUrl(value: String?): String? {
        val raw = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val uri = parseHttpsUrl(raw) ?: return null
        val host = uri.host
        val blocked = listOf("youtube.com", "youtu.be", "youtube-nocookie.com", "googlevideo.com", "ytimg.com")
        if (blocked.any { host == it || host.endsWith(".$it") }) return null
        // Local/private-only names: the parser already guarantees a
        // public FQDN shape (no IP literals, no numeric IP forms, no
        // single-label or trailing-dot hosts), so this stops names that
        // resolve locally by convention or are reserved (mDNS .local,
        // .localhost, .internal/.arpa, router/LAN suffixes, .onion,
        // RFC 2606 .example/.test/.invalid, ...). The decision is
        // PrivateHostPolicy's, shared with every other network seam, so
        // the suffix list cannot drift between trailer and playback.
        // A public media CDN never uses these suffixes.
        if (PrivateHostPolicy.isPrivateOrLocalHost(host)) return null
        val extension = uri.path.substringAfterLast('.').lowercase(Locale.US)
        return raw.takeIf { extension in setOf("mp4", "webm", "m3u8", "mpd") }
    }

    fun select(candidates: List<TrailerPreviewCandidate>): TrailerPreviewSource? {
        val ranked = candidates.mapNotNull { candidate ->
            val source = directMediaUrl(candidate.url)?.let { TrailerPreviewSource.Direct(it) }
                ?: youtubeId(candidate.url)?.let { TrailerPreviewSource.YouTube(it) }
                ?: return@mapNotNull null
            val label = "${candidate.type.orEmpty()} ${candidate.title.orEmpty()}".lowercase(Locale.US)
            val score = when {
                listOf("fan-made", "fan made", "fan trailer", "unofficial", "mirror", "concept trailer").any { it in label } -> -20
                Regex("\\bofficial\\b").containsMatchIn(label) && "trailer" in label -> 40
                "trailer" in label -> 30
                "teaser" in label -> 20
                "clip" in label || "featurette" in label -> 0
                else -> 10
            }
            source to score
        }.sortedByDescending { it.second }
        val best = ranked.firstOrNull()?.first ?: return null
        val directUrls = ranked.mapNotNull { (it.first as? TrailerPreviewSource.Direct)?.url }.distinct()
        return when (best) {
            is TrailerPreviewSource.Direct ->
                best.copy(fallbackUrls = directUrls.filterNot { it == best.url })
            is TrailerPreviewSource.YouTube -> best.copy(
                fallbackVideoIds = ranked.mapNotNull { (it.first as? TrailerPreviewSource.YouTube)?.videoId }
                    .filterNot { it == best.videoId }.distinct(),
                fallbackDirectUrls = directUrls,
            )
        }
    }

    /** Device-only opt-in; cellular is allowed when explicitly enabled. */
    fun mayPreview(enabled: Boolean, resumed: Boolean, online: Boolean, powerSaver: Boolean, reduceMotion: Boolean): Boolean =
        enabled && resumed && online && !powerSaver && !reduceMotion

    /** Prevent preview playback while the user is touching, scrolling, or transitioning. */
    fun atSettledArtworkTop(scrollOffsetPx: Float, scrolling: Boolean, touching: Boolean = false): Boolean =
        !scrolling && !touching && scrollOffsetPx in 0f..2f

    fun canMount(eligible: Boolean, focused: Boolean, fullyVisible: Boolean, widthPx: Int, heightPx: Int): Boolean =
        eligible && focused && fullyVisible && widthPx >= 200 && heightPx >= 200

    private data class HttpsUrl(val host: String, val path: String, val rawQuery: String?)

    /**
     * Hand-rolled strict parser (shared with the KMP copy, where
     * java.net.URI does not exist) replacing the checks the old Android
     * original made:
     * https scheme only, no user-info, port absent or 443, a real host.
     *
     * Host validation is deliberately at least as strict as URI.getHost()
     * was, and stricter where the original was weak, because this check is
     * what keeps catalog-supplied URLs off local/private hosts:
     * - ASCII only. Raw unicode/IDN hosts are rejected (URI.getHost() was
     *   null for them); legitimate IDNs must arrive as punycode (xn--…).
     *   ASCII is checked before lowercasing so lookalike code points that
     *   fold to ASCII letters cannot sneak through.
     * - A public FQDN shape: at least two labels, each 1–63 chars of
     *   [a-z0-9-] not starting or ending with '-', total ≤ 253. That
     *   rejects underscores, leading/double/trailing dots (a trailing dot
     *   used to bypass the exact-match blocklists, e.g. "localhost." and
     *   "youtube.com."), and single-label intranet names.
     * - The last label must be letters (≥ 2) or a punycode label, and no
     *   all-numeric host is accepted, so IP forms that resolvers accept —
     *   127.0.0.1, 127.1, 0177.0.0.1, 2130706433, 0x7f000001, 0x7f.1 —
     *   are all rejected, not just dotted quads.
     * - Bracketed IP literals ([::1], [::ffff:127.0.0.1], IPvFuture
     *   [v1.…]) are rejected outright. The original rejected every IP
     *   literal for direct media and no YouTube host is a literal, so this
     *   loses nothing and removes a whole parser-confusion surface.
     * - Backslash anywhere is rejected, as URI did; some downstream
     *   players treat it as a path separator, which would let the URL
     *   mean something different to them than it meant here.
     *
     * Percent-escapes are left raw, so an encoded dot in the path does not
     * fake a media extension. The conversion phase should still swap in a
     * proper KMP URL type and re-check these cases against it. Note this
     * validates the name's shape only; it cannot stop a public name whose
     * DNS answers point at a private address.
     */
    private fun parseHttpsUrl(raw: String): HttpsUrl? {
        if (raw.length > MAX_URL_LENGTH) return null
        if (raw.any { it.code <= 0x20 || it.code == 0x7F || it == '\\' }) return null
        val schemeEnd = raw.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = raw.substring(0, schemeEnd)
        // ASCII-only before the case-insensitive compare: some non-ASCII
        // letters case-fold onto ASCII ones and must not pass as "https".
        if (scheme.any { it.code >= 0x80 } || !scheme.equals("https", ignoreCase = true)) return null
        val rest = raw.substring(schemeEnd + 3)
        if (rest.isEmpty()) return null
        val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            .let { if (it == -1) rest.length else it }
        val authority = rest.substring(0, authorityEnd)
        if (authority.isEmpty() || '@' in authority) return null // no user-info
        if ('[' in authority || ']' in authority) return null // no IP literals
        val colon = authority.lastIndexOf(':')
        val rawHost: String
        if (colon >= 0) {
            if (authority.substring(colon + 1) != "443") return null
            rawHost = authority.substring(0, colon)
        } else {
            rawHost = authority
        }
        if (rawHost.any { it.code >= 0x80 }) return null // raw IDN: punycode only
        val host = rawHost.lowercase(Locale.US)
        if (!isPublicHostName(host)) return null
        val afterAuthority = rest.substring(authorityEnd)
        val pathEnd = afterAuthority.indexOfFirst { it == '?' || it == '#' }
            .let { if (it == -1) afterAuthority.length else it }
        val path = afterAuthority.substring(0, pathEnd)
        val rawQuery = if (pathEnd < afterAuthority.length && afterAuthority[pathEnd] == '?') {
            afterAuthority.substring(pathEnd + 1).substringBefore('#')
        } else {
            null
        }
        return HttpsUrl(host = host, path = path, rawQuery = rawQuery)
    }

    /** Strict public-FQDN shape for an already-lowercased ASCII [host]. */
    private fun isPublicHostName(host: String): Boolean {
        if (host.length !in 4..253) return false
        val labels = host.split('.')
        if (labels.size < 2) return false // single-label names are local by nature
        for (label in labels) {
            if (label.length !in 1..63) return false
            if (!label.first().isAsciiLetterOrDigit() || !label.last().isAsciiLetterOrDigit()) return false
            if (label.any { !(it.isAsciiLetterOrDigit() || it == '-') }) return false
        }
        // Every label numeric (decimal/octal digits or 0x-hex) means an IP
        // address in one of the forms resolvers accept, however many parts.
        if (labels.all { it.isNumericIpPart() }) return false
        val topLabel = labels.last()
        val isPunycode = topLabel.length > 4 && topLabel.startsWith("xn--")
        return isPunycode || (topLabel.length >= 2 && topLabel.all { it in 'a'..'z' })
    }

    private fun Char.isAsciiLetterOrDigit(): Boolean =
        this in 'a'..'z' || this in '0'..'9'

    /** A label an IP parser would read as a number: digits, or 0x-prefixed hex. */
    private fun String.isNumericIpPart(): Boolean =
        all { it in '0'..'9' } ||
            (length > 2 && startsWith("0x") && substring(2).all { it in '0'..'9' || it in 'a'..'f' })
}
