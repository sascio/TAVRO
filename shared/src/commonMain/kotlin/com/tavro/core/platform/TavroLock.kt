// CI round21 (sascio): reentrant lock seam for common code that shipped
// with JVM `synchronized` blocks (first user: CatalogMetadataMediator).
// Compile UNVERIFIED; exact-head CI is the gate. Unwired beyond that file.
package com.tavro.core.platform

/**
 * Reentrant mutual-exclusion lock, the commonMain stand-in for a JVM
 * monitor (`synchronized(lock) { ... }`):
 * - Android/JVM actuals delegate to `ReentrantLock`, so reentry and
 *   happens-before semantics match the shipped code.
 * - iOS actual wraps `NSRecursiveLock` (same primitive MpvBridge uses).
 *
 * Use [withLock] instead of calling [lock]/[unlock] directly so the
 * unlock always runs, including on throw / non-local return.
 */
expect class TavroLock() {
    fun lock()
    fun unlock()
}

/** Runs [block] under this lock; always unlocks, even on throw. */
inline fun <T> TavroLock.withLock(block: () -> T): T {
    lock()
    try {
        return block()
    } finally {
        unlock()
    }
}
