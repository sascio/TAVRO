package com.tavro.ui.details

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * S3 pre-build ownership contract: build overlaps extraction, claim
 * hands ownership to the surface, discard releases only an unclaimed
 * instance, and no instance is ever released twice or handed out
 * after claim/discard.
 */
class HeroPlayerPrebuildTest {

    private class FakePlayer(val id: Int)

    private class Harness {
        var builds = 0
        val released = mutableListOf<FakePlayer>()
        var failNextBuild = false
        var failRelease = false

        val prebuild = HeroPlayerPrebuild(
            build = {
                if (failNextBuild) {
                    failNextBuild = false
                    error("build failed")
                }
                FakePlayer(++builds)
            },
            release = { player ->
                released += player
                if (failRelease) error("release failed")
            },
        )
    }

    @Test
    fun `prebuild builds once and claim returns that instance`() {
        val h = Harness()
        val built = h.prebuild.prebuild()
        assertSame(built, h.prebuild.prebuild())
        assertEquals(1, h.builds)
        assertTrue(h.prebuild.hasPrebuilt)

        val claim = h.prebuild.claim()
        assertSame(built, claim.player)
        assertTrue(claim.wasPrebuilt)
        assertFalse(h.prebuild.hasPrebuilt)
        assertEquals(1, h.builds)
    }

    @Test
    fun `discard after claim does not release the surface-owned instance`() {
        val h = Harness()
        h.prebuild.prebuild()
        h.prebuild.claim()

        h.prebuild.discard()
        assertTrue(h.released.isEmpty())
    }

    @Test
    fun `discard releases an unclaimed instance exactly once`() {
        val h = Harness()
        val built = h.prebuild.prebuild()

        h.prebuild.discard()
        h.prebuild.discard()
        assertEquals(listOf(built), h.released)
        assertFalse(h.prebuild.hasPrebuilt)
    }

    @Test
    fun `claim without prebuild builds fresh and reports not prebuilt`() {
        val h = Harness()
        val claim = h.prebuild.claim()
        assertFalse(claim.wasPrebuilt)
        assertEquals(1, h.builds)

        h.prebuild.discard()
        assertTrue(h.released.isEmpty())
    }

    @Test
    fun `second claim builds fresh instead of reusing the claimed instance`() {
        val h = Harness()
        h.prebuild.prebuild()
        val first = h.prebuild.claim()
        val second = h.prebuild.claim()

        assertNotSame(first.player, second.player)
        assertFalse(second.wasPrebuilt)
        assertEquals(2, h.builds)
    }

    @Test
    fun `prebuild after discard builds a new instance, never the released one`() {
        val h = Harness()
        val first = h.prebuild.prebuild()
        h.prebuild.discard()
        val second = h.prebuild.prebuild()

        assertNotSame(first, second)
        assertEquals(listOf(first), h.released)
        assertTrue(h.prebuild.claim().wasPrebuilt)
    }

    @Test
    fun `claim after discard builds fresh`() {
        val h = Harness()
        val built = h.prebuild.prebuild()
        h.prebuild.discard()

        val claim = h.prebuild.claim()
        assertNotSame(built, claim.player)
        assertFalse(claim.wasPrebuilt)
    }

    @Test
    fun `build failure leaves holder empty and retryable`() {
        val h = Harness()
        h.failNextBuild = true
        try {
            h.prebuild.prebuild()
            fail("expected build failure")
        } catch (_: IllegalStateException) {
            // expected
        }
        assertFalse(h.prebuild.hasPrebuilt)

        val claim = h.prebuild.claim()
        assertFalse(claim.wasPrebuilt)
        assertEquals(1, h.builds)
    }

    @Test
    fun `throwing release cannot double-release on a later discard`() {
        val h = Harness()
        val built = h.prebuild.prebuild()
        h.failRelease = true
        try {
            h.prebuild.discard()
            fail("expected release failure")
        } catch (_: IllegalStateException) {
            // expected
        }

        h.failRelease = false
        h.prebuild.discard()
        assertEquals(listOf(built), h.released)
    }
}
