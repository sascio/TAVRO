// Expert DI round28 (sascio): brightness policy pins (app
// PlayerBrightnessHelperTest verbatim cases) + platform assembly
// delegation pins. Compile UNVERIFIED; CI gate lead ke paas.
package com.tavro.ui.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerPlatformServicesTest {

    private val now = 1_700_000_000_000L

    @Test
    fun resolveReturnsNullWhenUnsetOrNegative() {
        assertNull(
            PlayerBrightnessPolicy.resolveInitialPlayerBrightness(-1f, now - 1000L, now),
        )
        assertNull(
            PlayerBrightnessPolicy.resolveInitialPlayerBrightness(0.6f, 0L, now),
        )
        assertNull(
            PlayerBrightnessPolicy.resolveInitialPlayerBrightness(
                Float.NaN, now - 1000L, now,
            ),
        )
    }

    @Test
    fun resolveRestoresWithinSlidingTtl() {
        assertEquals(
            0.78f,
            PlayerBrightnessPolicy.resolveInitialPlayerBrightness(
                0.78f, now - 30L * 60L * 1000L, now,
            )!!,
            0.0001f,
        )
        assertEquals(
            0.42f,
            PlayerBrightnessPolicy.resolveInitialPlayerBrightness(
                0.42f,
                now - PlayerBrightnessPolicy.BRIGHTNESS_MEMORY_TTL_MS,
                now,
            )!!,
            0.0001f,
        )
    }

    @Test
    fun resolveExpiresAfterTtlOrClockRollback() {
        assertNull(
            PlayerBrightnessPolicy.resolveInitialPlayerBrightness(
                0.85f,
                now - PlayerBrightnessPolicy.BRIGHTNESS_MEMORY_TTL_MS - 1L,
                now,
            ),
        )
        assertNull(
            PlayerBrightnessPolicy.resolveInitialPlayerBrightness(
                0.85f, now + 60_000L, now,
            ),
        )
    }

    @Test
    fun resolveClampsExtremeBounds() {
        assertEquals(
            PlayerGestureBrightness.MIN_OVERRIDE_BRIGHTNESS,
            PlayerBrightnessPolicy.resolveInitialPlayerBrightness(
                0.0f, now - 1000L, now,
            )!!,
            0.0001f,
        )
        assertEquals(
            1.0f,
            PlayerBrightnessPolicy.resolveInitialPlayerBrightness(
                1.4f, now - 1000L, now,
            )!!,
            0.0001f,
        )
    }

    @Test
    fun normalizeHandlesOemScales() {
        assertEquals(
            0.50f,
            PlayerBrightnessPolicy.normalizeSystemBrightnessInt(128, 255),
            0.01f,
        )
        assertEquals(
            0.50f,
            PlayerBrightnessPolicy.normalizeSystemBrightnessInt(512, 1023),
            0.01f,
        )
        assertEquals(
            0.50f,
            PlayerBrightnessPolicy.normalizeSystemBrightnessInt(2048, 4095),
            0.01f,
        )
        // OEM max query fail (255) par 4095 scale infer, saturate nahi.
        assertEquals(
            0.75f,
            PlayerBrightnessPolicy.normalizeSystemBrightnessInt(3071, 255),
            0.01f,
        )
        assertEquals(
            0.50f,
            PlayerBrightnessPolicy.normalizeSystemBrightnessInt(-1, 255),
            0.001f,
        )
    }

    @Test
    fun volumeStepsFromFractionClampsAndRounds() {
        assertEquals(0, PlayerBrightnessPolicy.volumeStepsFromFraction(0f, 100))
        assertEquals(50, PlayerBrightnessPolicy.volumeStepsFromFraction(0.5f, 100))
        assertEquals(100, PlayerBrightnessPolicy.volumeStepsFromFraction(1.4f, 100))
        assertEquals(0, PlayerBrightnessPolicy.volumeStepsFromFraction(Float.NaN, 100))
        assertEquals(1, PlayerBrightnessPolicy.volumeStepsFromFraction(1f, 0))
    }

    private class FakePort(
        var pipSupported: Boolean = true,
        var enterPipResult: Boolean = true,
    ) {
        var brightness = 0.4f
        var volume = 7
        var enterPipCalls = 0
        val port = PlayerPlatformPort(
            capabilities = {
                PlayerPlatformCapabilities(
                    volumeWritable = true,
                    pipSupported = pipSupported,
                    immersiveHidesSystemBars = true,
                    brightnessIsWindowOverride = true,
                )
            },
            nowMs = { 1234L },
            readBrightnessFraction = { brightness },
            applyBrightness = { brightness = it; true },
            clearBrightnessOverride = { brightness = 0.5f; true },
            maxVolume = { 15 },
            readVolume = { volume },
            applyVolume = { volume = it; true },
            isPipSupported = { pipSupported },
            isInPip = { false },
            enterPip = { enterPipCalls++; enterPipResult },
            updatePipActions = { true },
            disableAutoPip = { true },
            enterImmersive = { true },
            exitImmersive = { true },
        )
    }

    @Test
    fun gestureSeamsDelegateToPort() {
        val fake = FakePort()
        var adjusted: Float? = null
        val seams = playerGestureSeams(
            onBrightnessAdjusted = { adjusted = it },
            port = fake.port,
        )
        assertEquals(0.4f, seams.readBrightnessFraction())
        seams.applyBrightness(0.9f)
        assertEquals(0.9f, fake.brightness)
        seams.onBrightnessAdjusted(0.9f)
        assertEquals(0.9f, adjusted)
        assertEquals(15, seams.maxVolume())
        assertEquals(7, seams.readVolume())
        seams.applyVolume(11)
        assertEquals(11, fake.volume)
        assertEquals(1234L, seams.nowMs())
    }

    @Test
    fun enterPipGatedOnSupport() {
        val supported = FakePort(pipSupported = true)
        assertTrue(playerEnterPip(supported.port))
        assertEquals(1, supported.enterPipCalls)

        val unsupported = FakePort(pipSupported = false)
        assertFalse(playerEnterPip(unsupported.port))
        assertEquals(0, unsupported.enterPipCalls)
    }

    @Test
    fun brightnessSessionWithoutPreferencesTracksOverrideOnly() = runTest {
        val fake = FakePort()
        val session = PlayerBrightnessSession(
            preferences = null,
            scope = CoroutineScope(Dispatchers.Unconfined),
            port = fake.port,
        )
        session.restore()
        assertNull(session.activeOverride)
        session.onBrightnessAdjusted(0.66f)
        assertEquals(0.66f, session.activeOverride)
        // Null preferences: persist paths no-op, crash nahi.
        session.persistOnExit()
        assertEquals(0.66f, session.activeOverride)
    }
}
