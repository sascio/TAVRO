package com.tavro.player

import com.tavro.player.mpv.mpv_client_api_version
import com.tavro.player.mpv.mpv_create
import com.tavro.player.mpv.mpv_destroy
import kotlinx.cinterop.ExperimentalForeignApi

/**
 * Phase 1 linking spike (throwaway-quality, isolated on purpose).
 *
 * Proves only that Kotlin/Native cinterop can see libmpv's client API
 * (MPVKit LGPL product) and that the final binary links against the
 * fetched XCFrameworks: create a handle, read the client API version,
 * destroy the handle. No playback, no surface, no TavroPlayer
 * implementation yet — that is Phase 2+.
 */
@OptIn(ExperimentalForeignApi::class)
object MpvLinkingSpike {

    /** Client API version as (major shl 16) or minor, per mpv/client.h. */
    fun clientApiVersion(): ULong = mpv_client_api_version()

    /** True if mpv_create() returned a handle that destroyed cleanly. */
    fun canCreateAndDestroyHandle(): Boolean {
        val handle = mpv_create() ?: return false
        mpv_destroy(handle)
        return true
    }
}
