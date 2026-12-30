// TAVRO secrets S1 — JVM hashPin actual (sascio).
// Coordinator-added at S1 cross-check: shared has a jvm() target, so the
// commonMain expect needs a JVM actual or Shared JVM tests cannot compile.
// Body byte-identical to Android actual: SHA-256 UTF-8, lowercase hex, NO salt.
package com.tavro.core

actual fun hashPin(pin: String): String {
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest(pin.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}
