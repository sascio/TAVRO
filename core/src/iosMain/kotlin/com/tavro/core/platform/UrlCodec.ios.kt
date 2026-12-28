package com.tavro.core.platform

import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.stringByRemovingPercentEncoding

internal actual fun urlDecodeUtf8(input: String): String {
    // URLDecoder semantics: '+' is a space, then %XX decodes as UTF-8.
    val plusAsSpace = input.replace('+', ' ')
    return (plusAsSpace as NSString).stringByRemovingPercentEncoding
        ?: throw IllegalArgumentException("Malformed percent-encoding")
}

internal actual fun uriPathOrNull(url: String): String? =
    NSURL.URLWithString(url)?.path

internal actual fun parseUrlOrNull(url: String): ParsedUrl? {
    val components = platform.Foundation.NSURLComponents(string = url) ?: return null
    val userInfo = components.user?.let { user ->
        components.password?.let { password -> "$user:$password" } ?: user
    }
    return ParsedUrl(
        scheme = components.scheme,
        userInfo = userInfo,
        port = components.port?.intValue ?: -1,
        host = components.host,
        path = components.path,
        rawQuery = components.percentEncodedQuery,
    )
}
