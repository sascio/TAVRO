package com.tavro.player

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Phase 1 linking spike test: runs on the iOS simulator in CI
 * (:shared:iosSimulatorArm64Test), which forces a real link of the test
 * executable against the MPVKit LGPL XCFrameworks. Passing means Route A
 * (cinterop against libmpv's C API) links; it proves nothing about
 * playback or device behaviour.
 */
class MpvLinkingSpikeTest {

    @Test
    fun libmpvHandleCreatesAndDestroys() {
        assertTrue(
            MpvLinkingSpike.canCreateAndDestroyHandle(),
            "mpv_create() returned null or mpv_destroy() crashed",
        )
    }

    @Test
    fun libmpvClientApiVersionIsSane() {
        val version = MpvLinkingSpike.clientApiVersion()
        val major = (version shr 16).toInt()
        assertTrue(major >= 1, "Unexpected libmpv client API version: $version")
    }
}
