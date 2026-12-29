package com.tavro.core.platform

import java.net.URI
import java.net.URLDecoder

internal actual fun urlDecodeUtf8(input: String): String =
    URLDecoder.decode(input, "UTF-8")

internal actual fun uriPathOrNull(url: String): String? =
    URI(url).path

internal actual fun parseUrlOrNull(url: String): ParsedUrl? =
    runCatching { URI(url) }.getOrNull()?.let { uri ->
        ParsedUrl(
            scheme = uri.scheme,
            userInfo = uri.userInfo,
            port = uri.port,
            host = uri.host,
            path = uri.path,
            rawQuery = uri.rawQuery,
        )
    }
