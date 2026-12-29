package com.tavro.ui.components

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Joins concurrent requests for the same key into one in-flight load.
 *
 * Home hero case: the next slide's metadata fetch is already running
 * when the user swipes/auto-advances to that slide. Without joining,
 * the next-slide effect is cancelled by the key change and the
 * current-slide effect restarts the same `getDetails` from zero —
 * the prefetch work is thrown away exactly when it was about to pay
 * off. With joining, the current slide awaits the load that is
 * already in flight.
 *
 * Contract:
 * - One load per key at a time; later callers for the same key await
 *   the same [Deferred] and receive the same result.
 * - A caller cancelling its wait does not cancel the load (the load
 *   runs in [scope], not in the caller's job), so a swipe away and
 *   back still joins instead of restarting. Caller cancellation
 *   itself propagates as [CancellationException].
 * - Load failure or timeout yields null for every awaiter — the same
 *   fallback the home hero already used (no trailer, artwork stays,
 *   nothing cached, a later visit retries).
 * - The timeout bounds the load from its start, not from each
 *   awaiter's start: joining a load that has been running for a
 *   while leaves it that much less time. That is deliberate — the
 *   alternative is a second full-length load for the same slide.
 * - Orphaned loads (no awaiter left, e.g. fast swiping past slides)
 *   are bounded: starting a new load while [maxOrphaned] orphans are
 *   already running cancels the oldest orphan, so abandoned metadata
 *   fetches cannot pile up and compete with the visible hero. Loads
 *   with a live awaiter are never evicted.
 *
 * Platform-free (coroutines only) so it can move to commonMain with
 * the home UI conversion unchanged.
 */
internal class InFlightJoiner<T>(
    private val scope: CoroutineScope,
    private val timeoutMs: Long = 9_000L,
    private val maxOrphaned: Int = 2,
) {
    private class Entry<T>(val deferred: Deferred<T?>) {
        var awaiters: Int = 0
    }

    private val lock = Any()
    // Insertion order = load start order, used for oldest-orphan eviction.
    private val inFlight = linkedMapOf<String, Entry<T>>()

    suspend fun join(key: String, loader: suspend () -> T?): T? {
        val entry = synchronized(lock) {
            inFlight[key]?.takeUnless { it.deferred.isCompleted }?.also { it.awaiters++ }
                ?: startLocked(key, loader).also { it.awaiters++ }
        }
        try {
            return entry.deferred.await()
        } catch (e: CancellationException) {
            // Our own cancellation propagates. Cancellation of the load
            // itself (orphan eviction, or the owning scope going away
            // while this caller is still active) is a failed load:
            // same null fallback as any other failure.
            if (currentCoroutineContext().isActive) return null
            throw e
        } finally {
            synchronized(lock) { entry.awaiters-- }
        }
    }

    private fun startLocked(key: String, loader: suspend () -> T?): Entry<T> {
        evictOrphansLocked()
        val deferred = scope.async {
            try {
                withTimeoutOrNull(timeoutMs) { loader() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
        val entry = Entry(deferred)
        inFlight[key] = entry
        deferred.invokeOnCompletion {
            synchronized(lock) {
                if (inFlight[key] === entry) inFlight.remove(key)
            }
        }
        return entry
    }

    private fun evictOrphansLocked() {
        val orphans = inFlight.entries.filter { it.value.awaiters == 0 && !it.value.deferred.isCompleted }
        var excess = orphans.size - maxOrphaned
        for ((orphanKey, orphan) in orphans) {
            if (excess <= 0) break
            orphan.deferred.cancel()
            if (inFlight[orphanKey] === orphan) inFlight.remove(orphanKey)
            excess--
        }
    }
}
