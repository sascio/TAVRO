package com.tavro.core.matcher

import platform.Foundation.NSString
import platform.Foundation.decomposedStringWithCanonicalMapping

internal actual fun normalizeNfd(input: String): String =
    (input as NSString).decomposedStringWithCanonicalMapping
