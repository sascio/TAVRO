package com.tavro.core.trailer

/**
 * iOS actual for the trailer URL seam: the hardened hand-rolled parser
 * from PR #32 (`kmp/url-host-validation`), ported verbatim. iOS has no
 * `java.net.URI`; this parser is deliberately at least as strict as the
 * Android original and stricter where that was weak. Android keeps its
 * `java.net.URI` actual unchanged, so the platforms differ on purpose —
 * the strict cases are pinned in iosTest
 * (TrailerPreviewPolicyHostValidationTest).
 */

/**
 * KMP spike: java.net.URI does not exist in common Kotlin, so this is a
 * hand-rolled replacement for the checks the Android original made:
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
internal actual fun parseTrailerHttpsUrl(raw: String): TrailerHttpsUrl? {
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
    val host = rawHost.lowercase()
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
    return TrailerHttpsUrl(host = host, path = path, rawQuery = rawQuery)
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

/**
 * Local/private-only suffixes (PR #32 list, verbatim). The parser already
 * guarantees a public FQDN shape (no IP literals, no numeric IP forms, no
 * single-label or trailing-dot hosts), so this only has to stop names
 * that resolve locally by convention: mDNS (.local), loopback
 * (.localhost), the reserved .internal/.arpa trees, and common router/LAN
 * suffixes. A public media CDN never uses these.
 */
internal actual fun isLocalOnlyTrailerHost(host: String): Boolean {
    val localOnlySuffixes = setOf(
        "localhost", "local", "internal", "arpa",
        "lan", "home", "corp", "intranet", "localdomain",
    )
    return host.substringAfterLast('.') in localOnlySuffixes
}
