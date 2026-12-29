package com.tavro.core.trailer

import java.net.URI
import java.util.Locale

/**
 * Android actual for the trailer URL seam: `java.net.URI`, byte-for-byte
 * the checks the shipped Android code made before TrailerPreviewPolicy
 * moved to commonMain (dedup S0-2). Do not "improve" this to match the
 * iOS hardened parser without a separate behaviour-change decision —
 * Android trailer eligibility must not shift in a dedup slice.
 */
internal actual fun parseTrailerHttpsUrl(raw: String): TrailerHttpsUrl? {
    val uri = runCatching { URI(raw) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", true) || uri.userInfo != null || uri.port !in listOf(-1, 443)) return null
    val host = uri.host?.lowercase(Locale.US) ?: return null
    return TrailerHttpsUrl(host = host, path = uri.path.orEmpty(), rawQuery = uri.rawQuery)
}

/** The original Android local-host checks, verbatim. */
internal actual fun isLocalOnlyTrailerHost(host: String): Boolean =
    host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") ||
        host.all { it.isDigit() || it == '.' } || host.contains(':')
