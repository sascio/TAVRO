package com.tavro.core.security

import java.util.Locale

/**
 * SSRF / LAN policy (security review MEDIUM-2, first slice).
 *
 * Pure and testable so every network seam can reuse the same decision:
 * plugin fetch ([com.tavro.core.js.network.httpRequestRaw], including
 * every redirect hop), the headless-browser entry URL and its sniffed
 * media, and trailer segment requests. When the Ktor seam
 * (`TavroHttp`) lands, the same check belongs in its request
 * interceptor/plugin so no caller can bypass it by choosing a
 * different client.
 *
 * This validates the host as written. It cannot stop DNS rebinding
 * (a public name whose answers point at a private address); filtering
 * DoH answers is the next slice and the residual risk stays noted
 * until then.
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
        var host = rawHost?.trim()?.lowercase(Locale.US).orEmpty()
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
     * Redirect-hop decision shared by the manual redirect loops:
     * returns the block reason, or null when the hop may proceed.
     * [location] is resolved against [currentUrl] first, so a relative
     * hop keeps the current (already checked) host.
     */
    fun redirectBlockReason(
        currentUrl: String,
        location: String,
        httpsOnly: Boolean,
        allowLocalNetwork: Boolean,
    ): String? {
        val next = resolveLocation(currentUrl, location) ?: return "Blocked unparseable redirect"
        if (httpsOnly && !next.startsWith("https://", ignoreCase = true)) {
            return "Blocked redirect to non-HTTPS URL"
        }
        if (isBlockedUrl(next, allowLocalNetwork)) {
            return "Blocked redirect to local/private network URL"
        }
        return null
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

    private fun resolveLocation(currentUrl: String, location: String): String? {
        val loc = location.trim()
        if (loc.isEmpty()) return null
        return runCatching {
            java.net.URI(currentUrl).resolve(loc).toString()
        }.getOrNull()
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
