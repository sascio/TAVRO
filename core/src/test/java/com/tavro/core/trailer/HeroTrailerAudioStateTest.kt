package com.tavro.core.trailer

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Pins the mute-state logic behind the home/details hero tap-to-toggle.
 * This is state logic only; whether a tap on the real hero reaches it, and
 * whether audio actually starts/stops, is device behaviour for the owner
 * to confirm — nothing here proves that.
 *
 * The state holder is a process-wide singleton, so every test resets both
 * surfaces to muted before and after itself. Tests must stay sequential
 * (the default) for that reset to be meaningful.
 */
class HeroTrailerAudioStateTest {

    @Before
    fun resetToMuted() {
        HeroTrailerSurface.entries.forEach { surface ->
            HeroTrailerAudioState.applyStartMuted(surface, muted = true)
        }
    }

    @After
    fun restoreMuted() = resetToMuted()

    @Test
    fun `both surfaces report muted after start-muted is applied`() {
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).value)
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)
    }

    @Test
    fun `toggle unmutes then mutes again on the same surface`() {
        HeroTrailerAudioState.toggleMuted(HeroTrailerSurface.Details)
        assertFalse(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)

        HeroTrailerAudioState.toggleMuted(HeroTrailerSurface.Details)
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)
    }

    @Test
    fun `home and details mute states are independent`() {
        HeroTrailerAudioState.toggleMuted(HeroTrailerSurface.Home)

        assertFalse(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).value)
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)
    }

    @Test
    fun `applyStartMuted sets an explicit state instead of toggling`() {
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Home, muted = false)
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Home, muted = false)
        assertFalse(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).value)

        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Home, muted = true)
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).value)
    }

    @Test
    fun `applyStartMuted on one surface leaves the other untouched`() {
        HeroTrailerAudioState.toggleMuted(HeroTrailerSurface.Details)
        HeroTrailerAudioState.applyStartMuted(HeroTrailerSurface.Home, muted = true)

        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).value)
        assertFalse(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).value)
    }

    @Test
    fun `muted flow replays the current value to a new collector`() = runBlocking {
        HeroTrailerAudioState.toggleMuted(HeroTrailerSurface.Home)

        assertFalse(HeroTrailerAudioState.muted(HeroTrailerSurface.Home).first())
        assertTrue(HeroTrailerAudioState.muted(HeroTrailerSurface.Details).first())
    }
}
