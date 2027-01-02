// CI round21 (sascio): ReentrantLock actual (reentrant, like the shipped
// `synchronized` monitors). Compile UNVERIFIED; exact-head CI is the gate.
package com.tavro.core.platform

import java.util.concurrent.locks.ReentrantLock

actual class TavroLock {
    private val delegate = ReentrantLock()

    actual fun lock() {
        delegate.lock()
    }

    actual fun unlock() {
        delegate.unlock()
    }
}
