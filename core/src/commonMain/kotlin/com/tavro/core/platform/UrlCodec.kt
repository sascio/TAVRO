package com.tavro.core.platform

/**
 * URL text codec seam for common code that used `java.net.URLDecoder`,
 * `java.net.URLEncoder` and `java.net.URI` inline (matcher, stream and
 * P2P models). Android actuals are the exact JDK calls, so Android
 * behaviour is unchanged; iOS actuals mirror the semantics with
 * Foundation and are compile-checked once the macOS workflow covers
 * `:core`.
 */

/**
 * `application/x-www-form-urlencoded` decoding as UTF-8: `+` means
 * space, `%XX` sequences decode as UTF-8 bytes. Throws on malformed
 * input, like `java.net.URLDecoder.decode` — callers already catch
 * and fall back.
 */
internal expect fun urlDecodeUtf8(input: String): String

/**
 * The decoded path component of [url], or null when it has none.
 * Throws on a syntactically invalid URL, like `java.net.URI` —
 * callers already catch and treat it as "no filename hint".
 */
internal expect fun uriPathOrNull(url: String): String?

private const val URL_CODEC_HEX = "0123456789ABCDEF"

/**
 * `application/x-www-form-urlencoded` encoding as UTF-8 with exactly
 * `java.net.URLEncoder` semantics: alphanumerics and `. - * _` pass
 * through, space becomes `+`, everything else is `%XX` of its UTF-8
 * bytes. Pure common code — no platform seam needed, and the common
 * test pins the byte output.
 */
internal fun urlEncodeUtf8(input: String): String = buildString {
    for (byte in input.encodeToByteArray()) {
        val value = byte.toInt() and 0xFF
        val char = value.toChar()
        when {
            char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' ||
                char == '.' || char == '-' || char == '*' || char == '_' ->
                append(char)
            char == ' ' -> append('+')
            else -> {
                append('%')
                append(URL_CODEC_HEX[value shr 4])
                append(URL_CODEC_HEX[value and 0x0F])
            }
        }
    }
}

/**
 * The URL components common policy code needs, with `java.net.URI`
 * semantics: [host] is null for registry-based authorities, [port] is
 * -1 when absent, [path] is decoded, [rawQuery] is not. This is the
 * seam the trailer preview policy's exact-host validation runs on —
 * Android actual is `java.net.URI` verbatim, so the shipped host
 * checks behave identically.
 */
internal data class ParsedUrl(
    val scheme: String?,
    val userInfo: String?,
    val port: Int,
    val host: String?,
    val path: String?,
    val rawQuery: String?,
)

/** Parses [url], or null when it is not a syntactically valid URI. */
internal expect fun parseUrlOrNull(url: String): ParsedUrl?
