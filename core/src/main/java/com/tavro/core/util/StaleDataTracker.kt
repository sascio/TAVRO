package com.tavro.core.util

import java.util.concurrent.ConcurrentHashMap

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
 */
object StaleDataTracker {
    private val marks = ConcurrentHashMap<String, Long>()

    /** Record that [surface] just served stale data. */
    fun mark(surface: String) {
        marks[surface] = System.currentTimeMillis()
    }

    /** Last stale mark for [surface], or null if it never served stale. */
    fun lastMarkMs(surface: String): Long? = marks[surface]

    /** True when [surface] served stale data after [baselineMs]. */
    fun servedStaleSince(surface: String, baselineMs: Long): Boolean {
        val mark = marks[surface] ?: return false
        return mark > baselineMs
    }

    fun clear(surface: String) {
        marks.remove(surface)
    }

    fun clearAll() {
        marks.clear()
    }
}
