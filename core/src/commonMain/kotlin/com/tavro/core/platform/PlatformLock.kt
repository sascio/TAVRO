package com.tavro.core.platform

/**
 * Mutual-exclusion seam for common code that used JVM `synchronized`
 * inline (the crash-breadcrumb ring buffer). The Android actual is the
 * exact `synchronized` block the code used before, so Android
 * behaviour is unchanged; the iOS actual is an `NSLock` and is
 * compile-checked once the macOS workflow covers `:core`.
 *
 * Not reentrant on either platform in practice for this use: callers
 * must not nest [withLock] on the same instance.
 */
internal expect class PlatformLock() {
    fun <T> withLock(block: () -> T): T
}
