// CI round21 (sascio): NSRecursiveLock actual (reentrant, like the shipped
// `synchronized` monitors; same primitive MpvBridge uses in iosMain).
// Compile UNVERIFIED; exact-head CI is the gate.
package com.tavro.core.platform

import platform.Foundation.NSRecursiveLock

actual class TavroLock {
    private val delegate = NSRecursiveLock()

    actual fun lock() {
        delegate.lock()
    }

    actual fun unlock() {
        delegate.unlock()
    }
}
