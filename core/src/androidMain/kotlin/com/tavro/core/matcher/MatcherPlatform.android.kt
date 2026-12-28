package com.tavro.core.matcher

import java.net.URI
import java.net.URLDecoder
import java.text.Normalizer

internal actual fun normalizeNfd(input: String): String =
    Normalizer.normalize(input, Normalizer.Form.NFD)

internal actual fun urlDecodeUtf8(input: String): String =
    URLDecoder.decode(input, "UTF-8")

internal actual fun uriPathOrNull(url: String): String? =
    URI(url).path
