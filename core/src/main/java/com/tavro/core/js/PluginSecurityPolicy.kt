package com.tavro.core.js

import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/**
 * Pure, testable security policy for the JS plugin surface.
 *
 * Rules enforced here (security review HIGH-1 / HIGH-2 / MEDIUM-3):
 * - API keys are never handed to plugin JS. The host injects the TMDB key
 *   only into requests whose parsed URL is HTTPS on an exact allowlisted
 *   host, and scrubs the key back out of every URL shown to the plugin.
 * - Plugin manifests and scripts are HTTPS-only, including redirects
 *   (enforced with [com.tavro.core.js.network.httpRequestRaw] httpsOnly).
 * - The official repository identity is an exact scheme + host + path
 *   match, never a substring.
 * - Plugin / repository ids can never escape their storage directory:
 *   anything outside a strict allowlist is replaced by a hash name.
 */
object PluginSecurityPolicy {

    /**
     * Exact hosts a plugin may address to receive host-side TMDB key
     * injection. The legacy vault host is supplied by FetchBridge (the
     * one neutralization context allowed to name it) via
     * [prepareTmdbFetch]'s extra hosts.
     */
    val TMDB_HOSTS = setOf("api.themoviedb.org")

    private const val OFFICIAL_HOST = "raw.githubusercontent.com"
    private const val OFFICIAL_PATH = "/thearcreactorguy/plugins/main/manifest.json"

    // ------------------------------------------------------------------ URLs

    private fun parseUri(raw: String): URI? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.any { it.code <= 0x20 || it.code == 0x7F || it == '\\' }) return null
        return runCatching { URI(trimmed) }.getOrNull()
    }

    /** True only for an absolute HTTPS URL with a real host and no user-info. */
    fun isHttpsUrl(raw: String?): Boolean {
        val uri = parseUri(raw ?: return false) ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.userInfo != null) return false
        if (uri.port !in listOf(-1, 443)) return false
        val host = uri.host ?: return false
        return host.isNotBlank()
    }

    /**
     * Exact official-repository identity: HTTPS, the raw GitHub host, and
     * the exact owner/repo/branch/manifest path (case-insensitive, as
     * GitHub paths are). Query/fragment, user-info, non-443 ports, and
     * lookalike hosts or paths are all rejected.
     */
    fun isOfficialRepoUrl(raw: String?): Boolean {
        val uri = parseUri(raw ?: return false) ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.userInfo != null || uri.port !in listOf(-1, 443)) return false
        if (uri.rawQuery != null || uri.rawFragment != null) return false
        val host = uri.host?.lowercase(Locale.US) ?: return false
        if (host != OFFICIAL_HOST) return false
        return uri.rawPath?.lowercase(Locale.US) == OFFICIAL_PATH
    }

    /**
     * Resolves a manifest `filename` to the script URL to download, or
     * null when it must not be fetched. Absolute URLs must be HTTPS;
     * protocol-relative URLs are upgraded to HTTPS; relative paths are
     * resolved against the (HTTPS) manifest URL. Cleartext, other
     * schemes, user-info, and non-443 ports are rejected.
     */
    fun resolvePluginScriptUrl(manifestUrl: String, filename: String): String? {
        val name = filename.trim()
        if (name.isEmpty()) return null
        if (name.any { it.code <= 0x20 || it.code == 0x7F || it == '\\' }) return null
        // An absolute HTTPS script URL stands on its own; relative and
        // protocol-relative names need an HTTPS manifest to resolve against.
        if (name.contains("://")) return name.takeIf { isHttpsUrl(it) }
        if (!isHttpsUrl(manifestUrl)) return null
        val resolved = when {
            name.startsWith("//") -> "https:$name"
            name.contains("://") -> name
            else -> runCatching { URI(manifestUrl.trim()).resolve(name).toString() }.getOrNull()
                ?: return null
        }
        return resolved.takeIf { isHttpsUrl(it) }
    }

    // ------------------------------------------------------------- TMDB fetch

    data class PreparedTmdbFetch(
        /** URL to actually request (key injected when [isTmdb]). */
        val requestUrl: String,
        /** True when the plugin addressed an exact TMDB/vault/base host over HTTPS. */
        val isTmdb: Boolean,
        /** [requestUrl] with any api_key removed — safe to show the plugin. */
        val publicUrl: String,
    )

    /**
     * Normalizes a plugin-supplied fetch URL and decides TMDB treatment by
     * parsed exact host + HTTPS scheme — never by substring, so
     * `api.themoviedb.org.evil.example`, `api.themoviedb.org@evil.example`,
     * or a query string merely mentioning the host receive no key and no
     * routing rewrite.
     *
     * Schemeless / protocol-relative forms are accepted only when the
     * authority is exactly an allowlisted host, matching the forms
     * existing plugins already use; they are upgraded to HTTPS.
     * TMDB/vault `/3/...` paths are routed to [baseUrl]; any plugin
     * supplied `api_key` (undefined/null/empty/stale) is replaced by the
     * host key, or removed entirely when the host key is blank.
     */
    fun prepareTmdbFetch(
        rawUrl: String,
        apiKey: String,
        baseUrl: String,
        extraTmdbHosts: Set<String> = emptySet(),
    ): PreparedTmdbFetch {
        val tmdbHosts = TMDB_HOSTS + extraTmdbHosts.map { it.lowercase(Locale.US) }
        val normalized = normalizePluginFetchUrl(rawUrl, tmdbHosts)
        val uri = parseUri(normalized)
        val host = uri?.host?.lowercase(Locale.US)
        val baseUri = parseUri(baseUrl)
        val baseHost = baseUri?.host?.lowercase(Locale.US)
        val basePath = baseUri?.rawPath?.trimEnd('/').orEmpty()

        val isTmdb = uri != null &&
            uri.scheme.equals("https", ignoreCase = true) &&
            uri.userInfo == null &&
            uri.port in listOf(-1, 443) &&
            host != null &&
            (host in tmdbHosts ||
                (baseHost != null && host == baseHost &&
                    baseUri.scheme.equals("https", ignoreCase = true) &&
                    (basePath.isEmpty() || uri.rawPath == basePath ||
                        uri.rawPath.orEmpty().startsWith("$basePath/"))))

        if (!isTmdb || uri == null) {
            return PreparedTmdbFetch(normalized, isTmdb = false, publicUrl = scrubApiKey(normalized, apiKey))
        }

        val path = uri.rawPath.orEmpty()
        val routed = if (host in tmdbHosts && (path == "/3" || path.startsWith("/3/")) &&
            baseUri != null && baseUri.scheme.equals("https", ignoreCase = true)
        ) {
            // Replace scheme+authority+"/3" with the configured base,
            // preserving the remainder of path, query, and fragment.
            val suffix = normalized.substringAfterAuthority()
            val afterThree = suffix.removePrefix("/3")
            baseUrl.trim().trimEnd('/') + afterThree
        } else {
            normalized
        }

        val withoutKey = stripQueryParam(routed, "api_key")
        val requestUrl = if (apiKey.isBlank()) {
            withoutKey
        } else {
            val fragment = withoutKey.substringAfter('#', "")
            val beforeFragment = withoutKey.substringBefore('#')
            val sep = if (beforeFragment.contains('?')) "&" else "?"
            beforeFragment + sep + "api_key=" + apiKey +
                if (fragment.isEmpty()) "" else "#$fragment"
        }
        return PreparedTmdbFetch(requestUrl, isTmdb = true, publicUrl = scrubApiKey(requestUrl, apiKey))
    }

    private fun normalizePluginFetchUrl(rawUrl: String, tmdbHosts: Set<String>): String {
        val trimmed = rawUrl.trim()
        if (trimmed.startsWith("//")) {
            val authority = trimmed.removePrefix("//").substringBefore('/').substringBefore('?').substringBefore('#')
            val host = authority.substringBefore(':').lowercase(Locale.US)
            // Only upgrade when the authority is exactly an allowlisted
            // host; anything else is left for the HTTP layer to reject.
            return if (host in tmdbHosts && '@' !in authority) "https:$trimmed" else trimmed
        }
        if (!trimmed.contains("://")) {
            val authority = trimmed.substringBefore('/').substringBefore('?').substringBefore('#')
            val host = authority.substringBefore(':').lowercase(Locale.US)
            if (host in tmdbHosts && '@' !in authority) return "https://$trimmed"
        }
        return trimmed
    }

    private fun String.substringAfterAuthority(): String {
        val schemeEnd = indexOf("://")
        if (schemeEnd < 0) return this
        val rest = substring(schemeEnd + 3)
        val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }
        return if (authorityEnd < 0) "" else rest.substring(authorityEnd)
    }

    /** Removes every `api_key` query parameter and any literal key value. */
    fun scrubApiKey(url: String, apiKey: String = ""): String {
        var scrubbed = stripQueryParam(url, "api_key")
        if (apiKey.length >= 8) {
            scrubbed = scrubbed.replace(apiKey, "REDACTED")
        }
        return scrubbed
    }

    /** Scrubs key material from arbitrary plugin-visible text (headers, errors). */
    fun scrubSecretText(text: String, apiKey: String): String {
        var scrubbed = text.replace(
            Regex("""(?i)(api_key=)[^&\s"'#]+"""),
            "$1REDACTED",
        )
        if (apiKey.length >= 8) {
            scrubbed = scrubbed.replace(apiKey, "REDACTED")
        }
        return scrubbed
    }

    private fun stripQueryParam(url: String, param: String): String {
        val fragment = url.substringAfter('#', "")
        val beforeFragment = url.substringBefore('#')
        val queryStart = beforeFragment.indexOf('?')
        if (queryStart < 0) return url
        val base = beforeFragment.substring(0, queryStart)
        val kept = beforeFragment.substring(queryStart + 1)
            .split('&')
            .filter { it.isNotEmpty() && !it.substringBefore('=').equals(param, ignoreCase = true) }
        val rebuilt = if (kept.isEmpty()) base else base + "?" + kept.joinToString("&")
        return if (fragment.isEmpty()) rebuilt else "$rebuilt#$fragment"
    }

    // ------------------------------------------------------------- storage ids

    private val SAFE_ID = Regex("""^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$""")

    /**
     * A filesystem-safe name for a plugin/repository id. Ids inside the
     * strict allowlist (no separators, no `..`, no leading dot) keep
     * their name so existing installs keep working; anything else —
     * including path-traversal attempts like `../../other` — becomes a
     * stable hash name inside the intended directory.
     */
    fun safeStorageName(rawId: String): String {
        val clean = rawId.substringAfter(":").trim()
        if (SAFE_ID.matches(clean) && ".." !in clean && !clean.endsWith('.')) {
            return clean
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(clean.toByteArray(Charsets.UTF_8))
        return "plugin_" + digest.take(16).joinToString("") { "%02x".format(it) }
    }
}
