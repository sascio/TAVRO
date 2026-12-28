package com.tavro.core.util

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Baseline-comparison semantics used by the Search/Details ViewModels. */
class StaleDataTrackerTest {

    @Before
    fun setUp() = StaleDataTracker.clearAll()

    @After
    fun tearDown() = StaleDataTracker.clearAll()

    @Test
    fun markIsNewerThanPreviousBaseline() {
        val baseline = StaleDataTracker.lastMarkMs("search") ?: 0L
        StaleDataTracker.mark("search")
        assertTrue(StaleDataTracker.servedStaleSince("search", baseline))
    }

    @Test
    fun noMarkMeansNotStaleSinceAnyBaseline() {
        assertFalse(StaleDataTracker.servedStaleSince("details", 0L))
        assertFalse(StaleDataTracker.servedStaleSince("seasons", Long.MIN_VALUE))
    }

    @Test
    fun surfacesAreIsolatedFromEachOther() {
        val searchBaseline = StaleDataTracker.lastMarkMs("search") ?: 0L
        StaleDataTracker.mark("seasons")
        // A seasons stale mark must never make the search fetch look stale.
        assertFalse(StaleDataTracker.servedStaleSince("search", searchBaseline))
        assertTrue(StaleDataTracker.servedStaleSince("seasons", 0L))
    }

    @Test
    fun markFromBeforeBaselineDoesNotCountAsStale() {
        StaleDataTracker.mark("details")
        val laterBaseline = System.currentTimeMillis() + 50
        assertFalse(StaleDataTracker.servedStaleSince("details", laterBaseline))
    }

    @Test
    fun clearRemovesTheSignal() {
        StaleDataTracker.mark("search")
        StaleDataTracker.clear("search")
        assertFalse(StaleDataTracker.servedStaleSince("search", 0L))
    }
}
