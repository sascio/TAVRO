package com.tavro.ui.components

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * Home hero metadata join contract: advancing to a slide whose
 * next-slide prefetch is still running joins that load instead of
 * cancelling and restarting it; failure/timeout keep the old null
 * fallback; orphaned loads stay bounded.
 */
class InFlightJoinerTest {

    private fun joiner(
        timeoutMs: Long = 5_000L,
        maxOrphaned: Int = 2,
    ): InFlightJoiner<String> =
        InFlightJoiner(CoroutineScope(SupervisorJob() + Dispatchers.Default), timeoutMs, maxOrphaned)

    @Test
    fun `concurrent callers for one key share a single load`(): Unit = runBlocking {
        val joiner = joiner()
        val loads = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()
        val loader: suspend () -> String? = {
            loads.incrementAndGet()
            gate.await()
            "detail"
        }
        val first = async { joiner.join("slide-1", loader) }
        val second = async { joiner.join("slide-1", loader) }
        delay(100)
        gate.complete(Unit)
        assertEquals("detail", withTimeout(5_000) { first.await() })
        assertEquals("detail", withTimeout(5_000) { second.await() })
        assertEquals(1, loads.get())
    }

    @Test
    fun `different keys load independently`(): Unit = runBlocking {
        val joiner = joiner()
        val loads = AtomicInteger(0)
        val loader: suspend () -> String? = { "detail-${loads.incrementAndGet()}" }
        val a = async { joiner.join("a", loader) }
        val b = async { joiner.join("b", loader) }
        assertEquals(setOf("detail-1", "detail-2"), setOf(a.await(), b.await()))
        assertEquals(2, loads.get())
    }

    @Test
    fun `awaiter cancelling its wait does not cancel the load`(): Unit = runBlocking {
        val joiner = joiner()
        val loads = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()
        val loader: suspend () -> String? = {
            loads.incrementAndGet()
            gate.await()
            "detail"
        }
        // Next-slide prefetch starts, then the slide advance cancels
        // that effect's wait; the now-current slide joins the same load.
        val prefetchWait = async { joiner.join("slide-2", loader) }
        delay(100)
        prefetchWait.cancel()
        val currentWait = async { joiner.join("slide-2", loader) }
        delay(100)
        gate.complete(Unit)
        assertEquals("detail", withTimeout(5_000) { currentWait.await() })
        assertEquals(1, loads.get())
    }

    @Test
    fun `caller cancellation propagates instead of returning null`(): Unit = runBlocking {
        val joiner = joiner()
        val gate = CompletableDeferred<Unit>()
        val wait = async {
            joiner.join("slide-3") {
                gate.await()
                "detail"
            }
        }
        delay(100)
        wait.cancel()
        try {
            withTimeout(5_000) { wait.await() }
            fail("cancelled caller must see CancellationException")
        } catch (_: kotlinx.coroutines.CancellationException) {
            // expected
        }
        gate.complete(Unit)
    }

    @Test
    fun `load failure yields null for every awaiter and a later call retries`(): Unit = runBlocking {
        val joiner = joiner()
        val loads = AtomicInteger(0)
        val failing: suspend () -> String? = {
            loads.incrementAndGet()
            delay(50)
            error("metadata failed")
        }
        val first = async { joiner.join("slide-4", failing) }
        val second = async { joiner.join("slide-4", failing) }
        assertNull(withTimeout(5_000) { first.await() })
        assertNull(withTimeout(5_000) { second.await() })
        assertEquals(1, loads.get())
        // Failure is not cached by the joiner: the next visit retries.
        assertEquals("recovered", joiner.join("slide-4") { "recovered" })
    }

    @Test
    fun `load timeout yields null`(): Unit = runBlocking {
        val joiner = joiner(timeoutMs = 150)
        val result = withTimeout(5_000) {
            joiner.join("slide-5") {
                delay(10_000)
                "too late"
            }
        }
        assertNull(result)
    }

    @Test
    fun `orphaned loads are evicted oldest first, awaited loads never`(): Unit = runBlocking {
        val joiner = joiner(maxOrphaned = 1)
        val cancelled = mutableListOf<String>()
        fun hangingLoader(name: String): suspend () -> String? = {
            try {
                delay(10_000)
                name
            } catch (e: kotlinx.coroutines.CancellationException) {
                synchronized(cancelled) { cancelled += name }
                throw e
            }
        }
        // Two loads whose awaiters leave (fast swipe past both slides).
        val orphanA = async { joiner.join("a", hangingLoader("a")) }
        delay(50)
        orphanA.cancel()
        val orphanB = async { joiner.join("b", hangingLoader("b")) }
        delay(50)
        orphanB.cancel()
        delay(50)
        // Starting a third load evicts the oldest orphan beyond the cap.
        val current = async { joiner.join("c") { "current" } }
        assertEquals("current", withTimeout(5_000) { current.await() })
        delay(100)
        synchronized(cancelled) {
            assertTrue("oldest orphan evicted, got $cancelled", cancelled.contains("a"))
            assertTrue("newest orphan kept, got $cancelled", !cancelled.contains("b"))
        }
    }
}
