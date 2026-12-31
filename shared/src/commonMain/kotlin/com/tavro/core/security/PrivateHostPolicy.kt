// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
package com.tavro.core.security

/**
 * SSRF / LAN policy for plugin fetch (Networking Wave 6).
 *
 * Pure commonMain code so every network seam reuses the same decision:
 * plugin fetch (`httpRequestRaw`, including every redirect hop) today,
 * the headless-browser entry URL and trailer segment requests as those
 * migrate. The decision logic and its behaviour are the Security
 * engineer's redirect policy (local fix `2f4ee57` on
 * `kmp/security-ssrf`), moved here verbatim in behaviour so the
 * TavroHttp seam migration cannot silently drop the per-hop checks
 * behind a bare `followRedirects` flag. Integration note for Security:
 * this is the same policy, in commonMain instead of androidMain, with
 * two deliberate shape changes — [resolveRedirectLocation] and
 * [schemeOf] are public (the seam-side redirect loop needs the
 * resolved hop URL), and location resolution is a pure Kotlin
 * implementation instead of `java.net.URI` (commonMain has no JDK).
 * Keep ONE copy at integration; do not let the two drift.
 *
 * Host-as-written checks cannot stop DNS rebinding (a public name
 * whose answers point at a private address); the Android resolver
 * seam (DohDns) filters resolved answers through [isPrivateAddress].
 * Residual risk: clients that resolve outside DohDns (system DNS on
 * iOS, WebView subresources) are only covered by the host-as-written
 * checks at their own seams.
 */
object PrivateHostPolicy {

    /** Suffixes that only ever resolve locally / are reserved. */
    private val LOCAL_SUFFIXES = setOf(
        "localhost", "local", "lan", "internal", "home", "corp",
        "intranet", "localdomain", "arpa", "private", "router",
        "gateway", "invalid", "onion", "alt", "broadcasthost",
        // Reserved documentation/testing TLDs (RFC 2606/6761): never a
        // real public host, so blocking them costs nothing.
        "example", "test",
    )

    /**
     * True when [host] (as written in a URL authority, brackets and
     * trailing dot tolerated) is loopback, private, link-local, CGNAT,
     * multicast, reserved, a numeric IP form of any of those, a
     * single-label intranet name, or a local/reserved suffix.
     * Unparseable/empty hosts are treated as private (fail closed).
     */
    fun isPrivateOrLocalHost(rawHost: String?): Boolean {
        var host = rawHost?.trim()?.lowercase().orEmpty()
        if (host.isEmpty()) return true
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length - 1)
        }
        // IPv6 zone id (fe80::1%25eth0 / fe80::1%eth0).
        host = host.substringBefore('%')
        host = host.trimEnd('.')
        if (host.isEmpty()) return true
        if (host == "localhost") return true

        if (':' in host) {
            val v6 = parseIpv6(host) ?: return true
            return isPrivateIpv6(v6)
        }

        parseNumericIpv4(host)?.let { return isPrivateIpv4(it) }
        // All-numeric labels that did not parse as a valid inet_aton
        // address are still IP-shaped; never treat them as public DNS.
        val labels = host.split('.')
        if (labels.all { it.isNumericIpPart() }) return true
        if (labels.size < 2) return true // single-label = intranet name
        if (labels.any { it.isEmpty() }) return true
        return labels.last() in LOCAL_SUFFIXES
    }

    /**
     * True when [url] must not be fetched because its host is
     * private/local and the owner has not opted in to local-network
     * access. Schemeless forms are checked by their first segment so
     * `192.168.1.1/x` cannot slip past a scheme check.
     */
    fun isBlockedUrl(url: String?, allowLocalNetwork: Boolean): Boolean {
        if (allowLocalNetwork) return false
        val host = hostOf(url) ?: return true
        return isPrivateOrLocalHost(host)
    }

    /**
     * Redirect policy hook: the per-hop decision every redirect loop
     * must apply, transport-independent so the TavroHttp seam reuses it
     * verbatim (a bare `followRedirects` flag there would silently
     * drop these checks).
     *
     * The owner local-network opt-in ([allowLocalNetwork]) lifts ONLY
     * the private-host block. Everything else holds in both states:
     * an HTTPS -> HTTP downgrade hop is always refused (even when the
     * initial cleartext URL was allowed, and even into the LAN), a
     * non-HTTP(S) hop is refused, [httpsOnly] hops must stay HTTPS,
     * and cross-host hops strip credentials
     * ([shouldStripCredentialsOnRedirect]). Hop count is bounded by
     * [MAX_REDIRECTS] in both states.
     *
     * Returns the block reason, or null when the hop may proceed.
     * [location] is resolved against [currentUrl] first, so a relative
     * hop keeps the current (already checked) host.
     */
    fun redirectBlockReason(
        currentUrl: String,
        location: String,
        httpsOnly: Boolean,
        allowLocalNetwork: Boolean,
    ): String? {
        val next = resolveRedirectLocation(currentUrl, location)
            ?: return "Blocked unparseable redirect"
        val currentScheme = schemeOf(currentUrl)
        val nextScheme = schemeOf(next)
        if (nextScheme != "http" && nextScheme != "https") {
            return "Blocked redirect to non-HTTP URL"
        }
        if (currentScheme == "https" && nextScheme == "http") {
            return "Blocked HTTPS-to-HTTP redirect downgrade"
        }
        if (httpsOnly && nextScheme != "https") {
            return "Blocked redirect to non-HTTPS URL"
        }
        if (isBlockedUrl(next, allowLocalNetwork)) {
            return "Blocked redirect to local/private network URL"
        }
        return null
    }

    /**
     * True when a redirect hop crosses to a different host and the
     * caller must strip credential headers (`Authorization`, `Cookie`)
     * and the `api_key` query parameter before following it. Applies
     * in both local-network opt-in states and whether or not the
     * request is [redirectBlockReason]'s httpsOnly kind: credentials
     * must not ride to a host they were not addressed to. Same-host
     * hops (relative locations included) keep them. Unparseable hosts
     * fail closed (strip).
     */
    fun shouldStripCredentialsOnRedirect(currentUrl: String, location: String): Boolean {
        val next = resolveRedirectLocation(currentUrl, location) ?: return true
        val currentHost = hostOf(currentUrl)?.lowercase()?.trimEnd('.')
        val nextHost = hostOf(next)?.lowercase()?.trimEnd('.')
        if (currentHost.isNullOrEmpty() || nextHost.isNullOrEmpty()) return true
        return currentHost != nextHost
    }

    /** Manual redirect loops follow at most this many hops, opt-in or not. */
    const val MAX_REDIRECTS = 10

    /** True when [redirectsFollowed] has passed [MAX_REDIRECTS]. */
    fun exceedsRedirectLimit(redirectsFollowed: Int): Boolean =
        redirectsFollowed > MAX_REDIRECTS

    /** Lowercase scheme of [url], or null when it has no `scheme://`. */
    fun schemeOf(url: String): String? {
        val raw = url.trim()
        val idx = raw.indexOf("://")
        if (idx <= 0) return null
        return raw.substring(0, idx).lowercase()
    }

    /**
     * True when a resolved address (raw bytes, 4 for IPv4 / 16 for
     * IPv6, as from `InetAddress.address`) is private/local by the
     * same ranges as [isPrivateOrLocalHost]. This is the DNS-answer
     * half of the policy: a public name must not resolve into the
     * LAN (DNS rebinding). Unrecognised lengths fail closed.
     */
    fun isPrivateAddress(bytes: ByteArray): Boolean = when (bytes.size) {
        4 -> isPrivateIpv4(
            ((bytes[0].toLong() and 0xFF) shl 24) or
                ((bytes[1].toLong() and 0xFF) shl 16) or
                ((bytes[2].toLong() and 0xFF) shl 8) or
                (bytes[3].toLong() and 0xFF)
        )
        16 -> isPrivateIpv6(
            IntArray(8) { i ->
                ((bytes[2 * i].toInt() and 0xFF) shl 8) or (bytes[2 * i + 1].toInt() and 0xFF)
            }
        )
        else -> true
    }

    /**
     * True when [host] is an IP literal as written (numeric IPv4 in
     * any inet_aton form, or an IPv6 literal). Literals are judged by
     * the host-as-written checks at each seam; the DNS-answer filter
     * leaves them alone so an explicitly configured literal address
     * keeps working where a seam allows it.
     */
    fun isIpLiteralHost(rawHost: String?): Boolean {
        var host = rawHost?.trim()?.lowercase().orEmpty()
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length - 1)
        }
        host = host.substringBefore('%').trimEnd('.')
        if (host.isEmpty()) return false
        if (':' in host) return parseIpv6(host) != null
        return parseNumericIpv4(host) != null
    }

    /** Host as written in [url]'s authority, or null when there is none. */
    fun hostOf(url: String?): String? {
        val raw = url?.trim().orEmpty()
        if (raw.isEmpty()) return null
        if (raw.any { it.code <= 0x20 || it.code == 0x7F || it == '\\' }) return null
        val afterScheme = when {
            raw.contains("://") -> raw.substringAfter("://")
            raw.startsWith("//") -> raw.removePrefix("//")
            else -> raw
        }
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isEmpty()) return null
        val hostPort = authority.substringAfterLast('@')
        if (hostPort.startsWith("[")) {
            val end = hostPort.indexOf(']')
            if (end <= 0) return null
            return hostPort.substring(0, end + 1)
        }
        return hostPort.substringBefore(':').takeIf { it.isNotEmpty() }
    }

    /**
     * Resolve a redirect [location] against [currentUrl] (RFC 3986
     * subset: absolute, protocol-relative, absolute-path, query-only,
     * fragment-only and relative-path locations, with dot-segment
     * normalisation). Returns null when either side is unparseable —
     * callers fail closed. Pure Kotlin replacement for the
     * `java.net.URI.resolve` the Android-only policy used; the cases
     * the Security tests pin (relative, protocol-relative, case and
     * trailing-dot host differences, unparseable locations) behave
     * the same.
     */
    fun resolveRedirectLocation(currentUrl: String, location: String): String? {
        val loc = location.trim()
        if (loc.isEmpty()) return null
        if (loc.any { it.code <= 0x20 || it.code == 0x7F || it == '\\' }) return null
        val current = parseAbsolute(currentUrl.trim()) ?: return null

        // Absolute URI (scheme present): take as written. A scheme
        // without "//" (mailto:, data:) resolves to itself so the
        // caller's scheme check refuses it, matching URI.resolve.
        val schemeMatch = SCHEME_PREFIX.find(loc)
        if (schemeMatch != null) return loc
        // Protocol-relative: keep the current scheme.
        if (loc.startsWith("//")) return current.scheme + ":" + loc

        val (locPath, locQuery, locFragment) = splitPathQueryFragment(loc)
        val path: String
        val query: String?
        when {
            locPath.startsWith("/") -> {
                path = normalizeDotSegments(locPath)
                query = locQuery
            }
            locPath.isEmpty() -> {
                path = current.path
                query = locQuery ?: current.query
            }
            else -> {
                val baseDir = current.path.substringBeforeLast('/', "")
                path = normalizeDotSegments("$baseDir/$locPath")
                query = locQuery
            }
        }
        return buildString {
            append(current.scheme).append("://").append(current.authority).append(path)
            if (query != null) append('?').append(query)
            if (locFragment != null) append('#').append(locFragment)
        }
    }

    private val SCHEME_PREFIX = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

    private class AbsoluteParts(
        val scheme: String,
        val authority: String,
        val path: String,
        val query: String?,
    )

    private fun parseAbsolute(url: String): AbsoluteParts? {
        if (url.any { it.code <= 0x20 || it.code == 0x7F || it == '\\' }) return null
        val schemeEnd = url.indexOf("://")
        if (schemeEnd <= 0) return null
        val scheme = url.substring(0, schemeEnd).lowercase()
        if (!SCHEME_PREFIX.matches("$scheme:")) return null
        val rest = url.substring(schemeEnd + 3)
        val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
            .let { if (it < 0) rest.length else it }
        val authority = rest.substring(0, authorityEnd)
        if (authority.isEmpty()) return null
        val (path, query, _) = splitPathQueryFragment(rest.substring(authorityEnd))
        return AbsoluteParts(scheme, authority, path, query)
    }

    /** Splits `path?query#fragment`; query/fragment null when absent. */
    private fun splitPathQueryFragment(text: String): Triple<String, String?, String?> {
        val hashIdx = text.indexOf('#')
        val fragment = if (hashIdx >= 0) text.substring(hashIdx + 1) else null
        val beforeFragment = if (hashIdx >= 0) text.substring(0, hashIdx) else text
        val queryIdx = beforeFragment.indexOf('?')
        val query = if (queryIdx >= 0) beforeFragment.substring(queryIdx + 1) else null
        val path = if (queryIdx >= 0) beforeFragment.substring(0, queryIdx) else beforeFragment
        return Triple(path, query, fragment)
    }

    private fun normalizeDotSegments(path: String): String {
        if (!path.contains('.')) return path
        val trailingSlash = path.endsWith("/") || path.endsWith("/.") || path.endsWith("/..")
        val segments = mutableListOf<String>()
        for (segment in path.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.size - 1)
                else -> segments += segment
            }
        }
        val joined = "/" + segments.joinToString("/")
        return if (trailingSlash && !joined.endsWith("/")) "$joined/" else joined
    }

    // ------------------------------------------------------------- IPv4

    /**
     * inet_aton-style numeric IPv4: 1–4 parts, each decimal, octal
     * (leading 0), or hex (0x). Returns the 32-bit address, or null
     * when [host] is not a numeric form.
     */
    private fun parseNumericIpv4(host: String): Long? {
        val parts = host.split('.')
        if (parts.size > 4 || parts.any { it.isEmpty() }) return null
        if (!parts.all { it.isNumericIpPart() }) return null
        val values = parts.map { part ->
            val parsed = when {
                part.startsWith("0x") -> part.substring(2).toLongOrNull(16)
                part.length > 1 && part.startsWith("0") -> part.toLongOrNull(8)
                else -> part.toLongOrNull(10)
            } ?: return null
            if (parsed < 0) return null
            parsed
        }
        // inet_aton: all but the last part are single bytes; the last
        // part fills the remaining bytes.
        for (i in 0 until values.size - 1) {
            if (values[i] > 0xFF) return null
        }
        val lastMax = (1L shl (8 * (5 - values.size))) - 1
        if (values.last() > lastMax) return null
        var addr = values.last()
        for (i in 0 until values.size - 1) {
            addr = addr or (values[i] shl (8 * (3 - i)))
        }
        return addr
    }

    private fun isPrivateIpv4(addr: Long): Boolean {
        val a = (addr shr 24) and 0xFF
        val b = (addr shr 16) and 0xFF
        val c = (addr shr 8) and 0xFF
        return when {
            a == 0L -> true // 0.0.0.0/8 "this host"
            a == 10L -> true // RFC1918
            a == 100L && b in 64..127 -> true // CGNAT 100.64.0.0/10
            a == 127L -> true // loopback
            a == 169L && b == 254L -> true // link-local
            a == 172L && b in 16..31 -> true // RFC1918
            a == 192L && b == 0L && c == 0L -> true // 192.0.0.0/24
            a == 192L && b == 0L && c == 2L -> true // TEST-NET-1
            a == 192L && b == 88L && c == 99L -> true // 6to4 relay (deprecated)
            a == 192L && b == 168L -> true // RFC1918
            a == 198L && b in 18..19 -> true // benchmarking 198.18.0.0/15
            a == 198L && b == 51L && c == 100L -> true // TEST-NET-2
            a == 203L && b == 0L && c == 113L -> true // TEST-NET-3
            a >= 224L -> true // multicast + reserved + broadcast
            else -> false
        }
    }

    // ------------------------------------------------------------- IPv6

    /** 8 groups of 16 bits, or null when [host] is not a valid IPv6 literal. */
    private fun parseIpv6(host: String): IntArray? {
        var text = host
        // Embedded IPv4 tail (::ffff:127.0.0.1) becomes two hex groups.
        if ('.' in text) {
            val colon = text.lastIndexOf(':')
            if (colon < 0) return null
            val v4 = parseNumericIpv4(text.substring(colon + 1)) ?: return null
            val hi = ((v4 shr 16) and 0xFFFF).toString(16)
            val lo = (v4 and 0xFFFF).toString(16)
            text = text.substring(0, colon + 1) + hi + ":" + lo
        }
        val halves = text.split("::")
        if (halves.size > 2) return null
        fun groups(part: String): List<Int>? {
            if (part.isEmpty()) return emptyList()
            return part.split(':').map { piece ->
                if (piece.isEmpty() || piece.length > 4) return null
                piece.toIntOrNull(16) ?: return null
            }
        }
        val head = groups(halves[0]) ?: return null
        val tail = if (halves.size == 2) groups(halves[1]) ?: return null else emptyList()
        val total = head.size + tail.size
        if (halves.size == 1 && total != 8) return null
        if (halves.size == 2 && total > 7) return null
        val result = IntArray(8)
        head.forEachIndexed { i, v -> result[i] = v }
        tail.forEachIndexed { i, v -> result[8 - tail.size + i] = v }
        return result
    }

    private fun isPrivateIpv6(g: IntArray): Boolean {
        val allZero = g.all { it == 0 }
        if (allZero) return true // :: unspecified
        if (g.copyOfRange(0, 7).all { it == 0 } && g[7] == 1) return true // ::1
        // IPv4-mapped ::ffff:a.b.c.d and NAT64 64:ff9b::a.b.c.d embed
        // an IPv4 address; judge that address.
        val mapped = g.copyOfRange(0, 5).all { it == 0 } && g[5] == 0xFFFF
        val nat64 = g[0] == 0x0064 && g[1] == 0xFF9B && g.copyOfRange(2, 6).all { it == 0 }
        if (mapped || nat64) {
            val v4 = (g[6].toLong() shl 16) or g[7].toLong()
            return isPrivateIpv4(v4)
        }
        return when {
            g[0] in 0xFE80..0xFEBF -> true // link-local fe80::/10
            g[0] in 0xFC00..0xFDFF -> true // unique-local fc00::/7
            g[0] in 0xFF00..0xFFFF -> true // multicast ff00::/8
            g[0] == 0x2001 && g[1] == 0x0DB8 -> true // documentation
            g[0] == 0x0100 && g[1] in 0..0x00FF && g[2] == 0 && g[3] == 0 -> true // discard 100::/64-ish
            else -> false
        }
    }

    private fun String.isNumericIpPart(): Boolean =
        isNotEmpty() && (all { it in '0'..'9' } ||
            (length > 2 && startsWith("0x") && substring(2).all { it in '0'..'9' || it in 'a'..'f' }))
}
