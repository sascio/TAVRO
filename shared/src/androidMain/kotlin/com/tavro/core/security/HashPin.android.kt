// TAVRO secrets Slice B — Android hashPin actual (LOCAL staging, sascio).
// Compile UNVERIFIED in shared module; body is byte-identical to core
// UserProfile.kt:111-115 (SHA-256 UTF-8, lowercase hex, NO salt).
package com.tavro.core

actual fun hashPin(pin: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest(pin.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}
