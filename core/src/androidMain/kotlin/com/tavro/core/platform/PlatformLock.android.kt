package com.tavro.core.platform

internal actual class PlatformLock {
    private val lock = Any()

    actual fun <T> withLock(block: () -> T): T = synchronized(lock, block)
}
