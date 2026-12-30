// TAVRO secrets Slice B — iOS Keychain actual (LOCAL staging, sascio).
// Compile/device UNVERIFIED (no Mac gate here). Replaces the plaintext
// IosSecretStore (NSUserDefaults "secret_$key") which must not ship.
// Requires: Security framework linked in iosApp target + keychain-access-
// groups entitlement verified on device (default group = app id).
package com.tavro.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDataCreate
import platform.CoreFoundation.CFDataGetBytePtr
import platform.CoreFoundation.CFDataGetLength
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringCreateWithCString
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFAllocatorDefault
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFStringEncodingUTF8
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/**
 * One kSecClassGenericPassword item per key: service [SERVICE], account=key.
 *
 * Accessibility = AfterFirstUnlockThisDeviceOnly, deliberately:
 * - AfterFirstUnlock: background sync/download token refresh must work while
 *   the device is locked after first unlock; WhenUnlocked would fail those.
 * - ThisDeviceOnly: tokens never migrate via iCloud Keychain / encrypted
 *   backup to another device; a restored device re-authenticates.
 * Fail loud: any OSStatus other than success/not-found throws
 * [SecretStoreException] with the status only — no key, no value, and NO
 * NSUserDefaults fallback under any circumstance.
 */
@OptIn(ExperimentalForeignApi::class)
class KeychainSecretStore : SecretStore {

    override suspend fun get(key: String): String? = memScoped {
        val query = baseQuery(key)
        try {
            CFDictionarySetValue(query.dict, kSecReturnData, kCFBooleanTrue)
            CFDictionarySetValue(query.dict, kSecMatchLimit, kSecMatchLimitOne)
            val result = alloc<CFTypeRefVar>()
            when (val status = SecItemCopyMatching(query.dict, result.ptr)) {
                errSecSuccess -> {
                    val data = result.value
                        ?: throw SecretStoreException("keychain get: empty result")
                    try {
                        val length = CFDataGetLength(data.reinterpret()).toInt()
                        if (length == 0) {
                            // put(key, "") round-trips: empty CFData may have
                            // a null byte pointer, that is not corruption.
                            ""
                        } else {
                            val bytes = CFDataGetBytePtr(data.reinterpret())
                                ?.readBytes(length)
                                ?: throw SecretStoreException("keychain get: unreadable data")
                            try {
                                bytes.decodeToString()
                            } catch (e: CharacterCodingException) {
                                // Corrupt secret: S1 contract exception type,
                                // never CharacterCodingException, no key/value.
                                throw SecretStoreException("keychain get: corrupt data")
                            }
                        }
                    } finally {
                        CFRelease(data)
                    }
                }
                errSecItemNotFound -> null
                else -> throw SecretStoreException("keychain get OSStatus=$status")
            }
        } finally {
            query.release()
        }
    }

    override suspend fun put(key: String, value: String?) {
        if (value == null) {
            val query = baseQuery(key)
            try {
                val status = SecItemDelete(query.dict)
                if (status != errSecSuccess && status != errSecItemNotFound) {
                    throw SecretStoreException("keychain delete OSStatus=$status")
                }
            } finally {
                query.release()
            }
            return
        }
        val bytes = value.encodeToByteArray()
        // Empty value: addressOf(0) on an empty array is invalid; create a
        // zero-length CFData instead so put(key, "") round-trips via get.
        val data = if (bytes.isEmpty()) {
            CFDataCreate(kCFAllocatorDefault, null, 0)
        } else {
            bytes.usePinned { pinned ->
                CFDataCreate(
                    kCFAllocatorDefault,
                    pinned.addressOf(0).reinterpret(),
                    bytes.size.toLong(),
                )
            }
        } ?: throw SecretStoreException("keychain put: data create failed")
        try {
            val query = baseQuery(key)
            try {
                val attrs = CFDictionaryCreateMutable(kCFAllocatorDefault, 2, null, null)
                    ?: throw SecretStoreException("keychain put: attrs create failed")
                try {
                    CFDictionarySetValue(attrs, kSecValueData, data)
                    // Keep accessibility pinned on update too, so an item
                    // created by an older build with a weaker class is
                    // tightened, not kept.
                    CFDictionarySetValue(
                        attrs, kSecAttrAccessible,
                        kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
                    )
                    // Update first, add if missing: avoids delete+add window
                    // where a crash loses the secret entirely.
                    when (val updateStatus = SecItemUpdate(query.dict, attrs)) {
                        errSecSuccess -> Unit
                        errSecItemNotFound -> {
                            CFDictionarySetValue(query.dict, kSecValueData, data)
                            CFDictionarySetValue(
                                query.dict, kSecAttrAccessible,
                                kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
                            )
                            val addStatus = SecItemAdd(query.dict, null)
                            if (addStatus != errSecSuccess) {
                                throw SecretStoreException(
                                    "keychain add OSStatus=$addStatus"
                                )
                            }
                        }
                        else -> throw SecretStoreException(
                            "keychain update OSStatus=$updateStatus"
                        )
                    }
                } finally {
                    CFRelease(attrs)
                }
            } finally {
                query.release()
            }
        } finally {
            CFRelease(data)
        }
    }

    /**
     * A query dictionary plus the CFStrings it references. The dictionary
     * is created with null callbacks on purpose: it must not retain/release
     * the immortal kSec* constants, and SecItem* copies what it needs
     * synchronously. The two created strings (service + account) are owned
     * here and released by [release] after the SecItem* call returns —
     * releasing them earlier would dangle, never releasing them leaked
     * 2 CFStrings per get/put/delete.
     */
    private class Query(
        val dict: CFMutableDictionaryRef,
        private val ownedStrings: List<CFStringRef>,
    ) {
        fun release() {
            CFRelease(dict)
            ownedStrings.forEach { CFRelease(it) }
        }
    }

    private fun baseQuery(key: String): Query {
        val dict = CFDictionaryCreateMutable(kCFAllocatorDefault, 5, null, null)
            ?: throw SecretStoreException("keychain query create failed")
        try {
            val service = cfString(SERVICE)
            try {
                val account = cfString(key)
                try {
                    CFDictionarySetValue(dict, kSecClass, kSecClassGenericPassword)
                    CFDictionarySetValue(dict, kSecAttrService, service)
                    CFDictionarySetValue(dict, kSecAttrAccount, account)
                    return Query(dict, listOf(service, account))
                } catch (t: Throwable) {
                    CFRelease(account)
                    throw t
                }
            } catch (t: Throwable) {
                CFRelease(service)
                throw t
            }
        } catch (t: Throwable) {
            CFRelease(dict)
            throw t
        }
    }

    private fun cfString(value: String) =
        CFStringCreateWithCString(kCFAllocatorDefault, value, kCFStringEncodingUTF8)
            ?: throw SecretStoreException("keychain string create failed")

    companion object {
        // FROZEN (sascio): Keychain namespace only, need not equal the
        // bundle id. Changing it after the first shipped write orphans
        // every stored item — do not rename.
        const val SERVICE = "com.tavro.secrets"
    }
}
