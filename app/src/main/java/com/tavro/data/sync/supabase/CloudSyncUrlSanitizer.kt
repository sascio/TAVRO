package com.tavro.data.sync.supabase

/**
 * Sanitizes artwork/avatar URLs before they are written to cloud sync
 * rows, and redacts repository URLs for log lines.
 *
 * Artwork URLs have no legitimate need for embedded credentials, so any
 * user-info (`scheme://user:pass@host/...`) is stripped before upload:
 * a credential must never land in a plaintext cloud row or in a log.
 * Query strings are kept as-is because signed artwork URLs use them.
 * Manifest/repository URLs are NOT passed through [sanitizeCloudUrl]:
 * their path/query can carry functional addon configuration, so
 * stripping there is a product decision, not a silent rewrite.
 */
internal object CloudSyncUrlSanitizer {

    fun sanitizeCloudUrl(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val trimmed = url.trim()
        if (trimmed.startsWith("data:", ignoreCase = true) || trimmed.length > 500) {
            return null
        }
        return stripUserInfo(trimmed)
    }

    /** Host-only form of [url] for logs; never includes user-info, path or query. */
    fun redactedHostForLog(url: String): String {
        val afterScheme = url.substringAfter("://", missingDelimiterValue = "")
        if (afterScheme.isEmpty()) return "<invalid-url>"
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = authority.substringAfterLast('@')
        return host.ifBlank { "<invalid-url>" }
    }

    private fun stripUserInfo(url: String): String {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd < 0) return url
        val authorityStart = schemeEnd + 3
        val authorityEnd = url.indexOfAny(charArrayOf('/', '?', '#'), authorityStart)
            .let { if (it < 0) url.length else it }
        val at = url.lastIndexOf('@', authorityEnd - 1)
        if (at < authorityStart) return url
        return url.substring(0, authorityStart) + url.substring(at + 1)
    }
}
