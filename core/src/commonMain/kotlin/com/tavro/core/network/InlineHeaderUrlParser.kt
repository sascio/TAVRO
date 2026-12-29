package com.tavro.core.network

import com.tavro.core.platform.urlDecodeUtf8

/**
 * Pure inline-header URL parsing, extracted verbatim from
 * `PlayerPlaybackNetworking.extractUrlAndInlineHeaders` (which now
 * delegates here) so common code — the stream parser first — can use
 * it without dragging the Android networking stack into commonMain.
 * Header canonicalisation, case-insensitive de-duplication (later
 * value wins) and the URL-decoding fallback are unchanged; decoding
 * runs on the existing `urlDecodeUtf8` seam whose Android actual is
 * the exact JDK call the original used.
 */
object InlineHeaderUrlParser {

    private fun canonicalHeaderName(name: String): String {
        return when (name.lowercase()) {
            "user-agent" -> "User-Agent"
            "referer" -> "Referer"
            "origin" -> "Origin"
            "cookie" -> "Cookie"
            "authorization" -> "Authorization"
            "accept" -> "Accept"
            "range" -> "Range"
            "content-type" -> "Content-Type"
            else -> name.trim()
        }
    }


    fun extractUrlAndInlineHeaders(
        rawUrl: String,
        existingHeaders: Map<String, String> = emptyMap()
    ): Pair<String, Map<String, String>> {
        val rawCleanUrl = if (rawUrl.contains('|')) rawUrl.substringBefore('|').trim() else rawUrl.trim()
        val cleanUrl = StreamUrlSanitizer.sanitizeHttpStreamUrl(rawCleanUrl)
        val inlineHeadersString = if (rawUrl.contains('|')) rawUrl.substringAfter('|').trim() else ""

        val normalized = LinkedHashMap<String, Pair<String, String>>()
        for ((k, v) in existingHeaders) {
            val trimmedKey = k.trim()
            if (trimmedKey.isNotBlank() && v.isNotBlank()) {
                val canonicalKey = canonicalHeaderName(trimmedKey)
                normalized[canonicalKey.lowercase()] = canonicalKey to v.trim()
            }
        }

        if (inlineHeadersString.isNotEmpty()) {
            inlineHeadersString.split('&').forEach { param ->
                val idx = param.indexOf('=')
                if (idx > 0) {
                    val rawK = param.substring(0, idx).trim()
                    val rawV = param.substring(idx + 1).trim()
                    val k = try { urlDecodeUtf8(rawK) } catch (_: Exception) { rawK }
                    val v = try { urlDecodeUtf8(rawV) } catch (_: Exception) { rawV }
                    if (k.isNotBlank() && v.isNotBlank()) {
                        val canonicalKey = canonicalHeaderName(k)
                        normalized[canonicalKey.lowercase()] = canonicalKey to v
                    }
                }
            }
        }

        val resultHeaders = normalized.values.associate { it.first to it.second }
        return Pair(cleanUrl, resultHeaders)
    }

}
