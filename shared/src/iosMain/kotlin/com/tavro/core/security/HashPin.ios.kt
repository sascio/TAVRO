// TAVRO secrets Slice B — iOS hashPin actual (sascio).
// Compile/device UNVERIFIED. Replaces the throwing stub in
// core-extraction/impl/ios/PlatformStores.ios.kt.
// Must byte-match Android: SHA-256(pin UTF-8) lowercase hex, NO salt.
package com.tavro.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.posix.uint8_tVar

// CC_SHA256 comes from the module's own cinterop binding, NOT a
// platform.* library: shared/src/nativeInterop/cinterop/commoncrypto.def
// (headers = CommonCrypto/CommonDigest.h), wired for both iOS targets in
// shared/build.gradle.kts next to the libmpv cinterop. The generated
// package is com.tavro.core.commoncrypto (def `package` + Gradle
// `packageName` agree). Do NOT substitute a hand-rolled SHA-256 or a
// salted variant.
import com.tavro.core.commoncrypto.CC_SHA256
import com.tavro.core.commoncrypto.CC_SHA256_DIGEST_LENGTH

@OptIn(ExperimentalForeignApi::class)
actual fun hashPin(pin: String): String {
    val input = pin.encodeToByteArray()
    // Normalise the generated macro constant's type (Int/Long/UInt
    // depending on cinterop generation) once, for allocArray/readBytes.
    val digestLength = CC_SHA256_DIGEST_LENGTH.toInt()
    val digest = memScoped {
        val out = allocArray<uint8_tVar>(digestLength)
        input.usePinned { pinned ->
            // Empty pin: addressOf(0) on empty array is invalid; CC_SHA256
            // with length 0 still needs a non-null data pointer, so pass
            // the output buffer as a harmless stand-in.
            val dataPtr = if (input.isEmpty()) {
                out.reinterpret()
            } else {
                pinned.addressOf(0).reinterpret()
            }
            CC_SHA256(dataPtr, input.size.toUInt(), out)
                ?: throw SecretStoreException("hashPin: CC_SHA256 failed")
        }
        out.readBytes(digestLength)
    }
    return digest.joinToString("") { byte ->
        val v = byte.toInt() and 0xFF
        "0123456789abcdef"[v shr 4].toString() + "0123456789abcdef"[v and 0xF]
    }
}
