package com.tavro.core.util

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Baseline-comparison semantics used by the Search/Details ViewModels. */
class StaleDataTrackerTest {

    @BeforeTest
    fun setUp() = StaleDataTracker.clearAll()

    @AfterTest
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
        val markMs = StaleDataTracker.lastMarkMs("details") ?: 0L
        assertFalse(StaleDataTracker.servedStaleSince("details", markMs + 50))
        // A mark exactly at the baseline is not newer than it either.
        assertFalse(StaleDataTracker.servedStaleSince("details", markMs))
    }

    @Test
    fun clearRemovesTheSignal() {
        StaleDataTracker.mark("search")
        StaleDataTracker.clear("search")
        assertFalse(StaleDataTracker.servedStaleSince("search", 0L))
    }
}
