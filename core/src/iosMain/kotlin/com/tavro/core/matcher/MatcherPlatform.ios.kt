package com.tavro.core.matcher

import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.decomposedStringWithCanonicalMapping
import platform.Foundation.stringByRemovingPercentEncoding

internal actual fun normalizeNfd(input: String): String =
    (input as NSString).decomposedStringWithCanonicalMapping

internal actual fun urlDecodeUtf8(input: String): String {
    // URLDecoder semantics: '+' is a space, then %XX decodes as UTF-8.
    val plusAsSpace = input.replace('+', ' ')
    return (plusAsSpace as NSString).stringByRemovingPercentEncoding
        ?: throw IllegalArgumentException("Malformed percent-encoding")
}

internal actual fun uriPathOrNull(url: String): String? =
    NSURL.URLWithString(url)?.path
