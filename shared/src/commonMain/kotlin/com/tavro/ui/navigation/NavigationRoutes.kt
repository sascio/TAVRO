// Expert W round6 navigation/home (sascio): EXTRACTION of PR77 AppNavHost.kt
// lines 2103-2158 (rfc3986Encode/safeDoubleEncode/safeDecode/buildDetailsRoute/
// buildPlayerRoute). Builders verbatim; only java.net URLEncoder/URLDecoder
// rebound to pure-Kotlin percent codec below (URLEncoder semantics: alphanumerics
// and - . _ * literal, space -> %20 via original + replacement, everything else
// UTF-8 %XX uppercase; URLDecoder semantics preserved incl. safeDecode's +
// pre-escape and catch-returns-input). shared has no :core dep, so landed
// core FormEncoding (different set: * encoded there, literal here) not reused.
// When AppNavHost lands, its duplicate route builders MUST be deleted (canonical
// here, NavigationCommon precedent). Compile UNVERIFIED (lead push + CI gate).
package com.tavro.ui.navigation

private const val ROUTE_HEX = "0123456789ABCDEF"

internal fun rfc3986Encode(value: String): String {
    val out = StringBuilder(value.length)
    for (byte in value.encodeToByteArray()) {
        val b = byte.toInt() and 0xFF
        val c = b.toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '-' || c == '.' || c == '_' || c == '*') {
            out.append(c)
        } else if (c == ' ') {
            out.append("%20")
        } else {
            out.append('%').append(ROUTE_HEX[b shr 4]).append(ROUTE_HEX[b and 0x0F])
        }
    }
    return out.toString()
}

internal fun safeDoubleEncode(value: String): String {
    return rfc3986Encode(rfc3986Encode(value))
}

internal fun safeDecode(value: String): String {
    return try {
        val sanitized = value.replace("+", "%2B")
        percentDecode(sanitized)
    } catch (_: Exception) {
        value
    }
}

private fun percentDecode(value: String): String {
    val bytes = mutableListOf<Byte>()
    var i = 0
    while (i < value.length) {
        val c = value[i]
        when {
            c == '%' -> {
                require(i + 2 < value.length) { "Truncated percent escape" }
                val hi = ROUTE_HEX.indexOf(value[i + 1].uppercaseChar())
                val lo = ROUTE_HEX.indexOf(value[i + 2].uppercaseChar())
                require(hi >= 0 && lo >= 0) { "Invalid percent escape" }
                bytes.add(((hi shl 4) or lo).toByte())
                i += 3
            }
            c == '+' -> { bytes.add(' '.code.toByte()); i++ }
            else -> {
                // Copy the full char as UTF-8 (surrogate pairs stay intact).
                val end = if (c.isHighSurrogate() && i + 1 < value.length) i + 2 else i + 1
                value.substring(i, end).encodeToByteArray().forEach { bytes.add(it) }
                i = end
            }
        }
    }
    return bytes.toByteArray().decodeToString()
}

internal fun buildDetailsRoute(
    mediaId: String,
    provider: String? = null,
    type: String? = null,
    depth: Int = 1,
    title: String? = null,
    posterUrl: String? = null,
    logoUrl: String? = null
): String {
    val safeId = mediaId.trim().ifBlank { "unknown" }
    val encodedId = safeDoubleEncode(safeId)
    val prov = if (provider.isNullOrBlank()) "tmdb" else provider
    val encodedProv = rfc3986Encode(prov)
    val typeStr = type ?: "MOVIE"
    val encodedTitle = title?.let { rfc3986Encode(it) } ?: ""
    val posterQuery = if (!posterUrl.isNullOrBlank()) "&posterUrl=${rfc3986Encode(posterUrl)}" else ""
    val logoQuery = if (!logoUrl.isNullOrBlank()) "&logoUrl=${rfc3986Encode(logoUrl)}" else ""
    return "details/$encodedId?provider=$encodedProv&type=$typeStr&depth=$depth&title=$encodedTitle$posterQuery$logoQuery"
}

internal fun buildPlayerRoute(
    mediaId: String,
    provider: String? = null,
    type: String? = null,
    episodeData: String? = null,
    mediaTitle: String? = null,
    episodeTitle: String? = null,
    season: Int = 0,
    episode: Int = 0
): String {
    val safeId = mediaId.trim().ifBlank { "unknown" }
    val encodedMediaId = safeDoubleEncode(safeId)
    val prov = if (provider.isNullOrBlank()) "tmdb" else provider
    val encodedProv = rfc3986Encode(prov)
    val typeStr = type ?: "MOVIE"
    val encodedEpData = episodeData?.let { rfc3986Encode(it) } ?: ""
    val encodedTitle = mediaTitle?.let { rfc3986Encode(it) } ?: ""
    val encodedEpTitle = episodeTitle?.let { rfc3986Encode(it) } ?: ""
    return "player/$encodedMediaId?provider=$encodedProv&type=$typeStr&episodeData=$encodedEpData&mediaTitle=$encodedTitle&episodeTitle=$encodedEpTitle&season=$season&episode=$episode"
}
