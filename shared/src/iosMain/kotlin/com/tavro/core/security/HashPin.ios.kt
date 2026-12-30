// TAVRO secrets Slice B — iOS hashPin actual (LOCAL staging, sascio).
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

// TODO(combine): Kotlin/Native has no guaranteed platform.CommonCrypto
// binding in the pinned toolchain. If the import below does not resolve,
// add a cinterop def to the shared module (staged as commoncrypto.def
// beside this file) and import from that generated package instead:
//   headers = CommonCrypto/CommonDigest.h
//   package = com.tavro.core.commoncrypto
// Do NOT substitute a hand-rolled SHA-256 or a salted variant.
import platform.CommonCrypto.CC_SHA256
import platform.CommonCrypto.CC_SHA256_DIGEST_LENGTH

@OptIn(ExperimentalForeignApi::class)
actual fun hashPin(pin: String): String {
    val input = pin.encodeToByteArray()
    val digest = memScoped {
        val out = allocArray<uint8_tVar>(CC_SHA256_DIGEST_LENGTH)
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
        out.readBytes(CC_SHA256_DIGEST_LENGTH)
    }
    return digest.joinToString("") { byte ->
        val v = byte.toInt() and 0xFF
        "0123456789abcdef"[v shr 4].toString() + "0123456789abcdef"[v and 0xF]
    }
}
