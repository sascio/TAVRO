// Addon/plugin metadata policy (sascio, 2026-12-31, expert BW round18). Compile UNVERIFIED; exact-head CI is gate.
// Verbatim move from :core commonMain @8946019, unwired: :app/:core stay sole owners until rewire deletes originals. No secret handling.
package com.tavro.core.network

/**
 * Pure URL-parts parser for the plugin `URL` polyfill (Networking
 * Wave 6). Replaces OkHttp's `HttpUrl` in UrlBridge so the bridge has
 * no OkHttp type left; the shape matches what the polyfill consumed
 * before: protocol with trailing colon, host with non-default port,
 * hostname, port (empty when default/absent), pathname, search and
 * hash with their leading `?`/`#`.
 *
 * Only http/https URLs parse (OkHttp `toHttpUrlOrNull` behaviour);
 * anything else returns null and the caller serves the empty-parts
 * fallback. Deliberate deltas from OkHttp canonicalisation, noted
 * for the board: no IDN/punycode conversion, no percent-encoding
 * normalisation of existing escapes, host kept as written apart from
 * lowercasing (trailing dot kept). Spaces in path/query/fragment are
 * encoded as `%20` and backslashes in the path become `/`, matching
 * what OkHttp did with those inputs instead of failing the parse.
 */
data class PluginUrlParts(
    val protocol: String,
    val host: String,
    val hostname: String,
    val port: String,
    val pathname: String,
    val search: String,
    val hash: String,
)

fun parsePluginUrl(urlString: String): PluginUrlParts? {
    val raw = urlString.trim()
    if (raw.isEmpty() || raw.any { it.code < 0x20 || it.code == 0x7F }) return null
    val schemeEnd = raw.indexOf("://")
    if (schemeEnd <= 0) return null
    val scheme = raw.substring(0, schemeEnd).lowercase()
    if (scheme != "http" && scheme != "https") return null
    val defaultPort = if (scheme == "https") 443 else 80

    val rest = raw.substring(schemeEnd + 3)
    val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' || it == '\\' }
        .let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, authorityEnd)
    if (authority.isEmpty() || authority.any { it == ' ' }) return null
    val hostPort = authority.substringAfterLast('@')
    if (hostPort.isEmpty()) return null

    val hostname: String
    val portText: String?
    if (hostPort.startsWith("[")) {
        val close = hostPort.indexOf(']')
        if (close <= 0) return null
        hostname = hostPort.substring(1, close).lowercase()
        val tail = hostPort.substring(close + 1)
        portText = when {
            tail.isEmpty() -> null
            tail.startsWith(":") -> tail.substring(1)
            else -> return null
        }
    } else {
        val colon = hostPort.lastIndexOf(':')
        if (colon >= 0) {
            hostname = hostPort.substring(0, colon).lowercase()
            portText = hostPort.substring(colon + 1)
        } else {
            hostname = hostPort.lowercase()
            portText = null
        }
    }
    if (hostname.isEmpty()) return null
    val port = when {
        portText.isNullOrEmpty() -> null
        portText.all { it in '0'..'9' } -> portText.toIntOrNull()
            ?.takeIf { it in 1..65535 } ?: return null
        else -> return null
    }
    val effectivePort = port?.takeIf { it != defaultPort }
    val host = if (effectivePort != null) "$hostname:$effectivePort" else hostname

    var tail = rest.substring(authorityEnd).replace('\\', '/')
    val hashIdx = tail.indexOf('#')
    val hash = if (hashIdx >= 0) "#" + tail.substring(hashIdx + 1).encodeSpaces() else ""
    if (hashIdx >= 0) tail = tail.substring(0, hashIdx)
    val queryIdx = tail.indexOf('?')
    val search = if (queryIdx >= 0) "?" + tail.substring(queryIdx + 1).encodeSpaces() else ""
    val rawPath = if (queryIdx >= 0) tail.substring(0, queryIdx) else tail
    val pathname = normalizePluginPath(rawPath).encodeSpaces().ifBlank { "/" }

    return PluginUrlParts(
        protocol = "$scheme:",
        host = host,
        hostname = hostname,
        port = effectivePort?.toString() ?: "",
        pathname = pathname,
        search = search,
        hash = hash,
    )
}

private fun String.encodeSpaces(): String = replace(" ", "%20")

/** Dot-segment normalisation for an absolute path (OkHttp did this). */
private fun normalizePluginPath(path: String): String {
    if (path.isEmpty()) return "/"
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
