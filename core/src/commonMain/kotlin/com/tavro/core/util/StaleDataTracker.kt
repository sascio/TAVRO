package com.tavro.core.util

import com.tavro.core.platform.PlatformLock
import com.tavro.core.platform.currentTimeMillis

/**
 * Marks when a failure path served stale (disk) data instead of failing, so
 * UIs can distinguish a fresh fetch from "cached — may be outdated".
 *
 * Keyed by surface ("search", "details", "seasons") so one surface's stale
 * mark never leaks into another's decision. The ViewModels take a baseline
 * before each fetch and compare afterwards — a mark newer than the baseline
 * means *this* fetch fell back to stale data.
 *
 * Pure bookkeeping: serving stale itself is unchanged (stale-on-failure in
 * TmdbBridge keeps cached content usable offline).
 *
 * Common code: the map is guarded by [PlatformLock] (each method takes it
 * once, never nested) and the clock is the [currentTimeMillis] seam, so
 * Android behaviour is exactly the ConcurrentHashMap + wall clock this
 * replaced.
 */
object StaleDataTracker {
    private val lock = PlatformLock()
    private val marks = HashMap<String, Long>()

    /** Record that [surface] just served stale data. */
    fun mark(surface: String) {
        lock.withLock { marks[surface] = currentTimeMillis() }
    }

    /** Last stale mark for [surface], or null if it never served stale. */
    fun lastMarkMs(surface: String): Long? = lock.withLock { marks[surface] }

    /** True when [surface] served stale data after [baselineMs]. */
    fun servedStaleSince(surface: String, baselineMs: Long): Boolean {
        val mark = lastMarkMs(surface) ?: return false
        return mark > baselineMs
    }

    fun clear(surface: String) {
        lock.withLock { marks.remove(surface) }
    }

    fun clearAll() {
        lock.withLock { marks.clear() }
    }
}
