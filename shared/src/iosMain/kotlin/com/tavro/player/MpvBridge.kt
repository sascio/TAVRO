package com.tavro.player

import com.tavro.player.mpv.MPV_EVENT_END_FILE
import com.tavro.player.mpv.MPV_EVENT_FILE_LOADED
import com.tavro.player.mpv.MPV_EVENT_LOG_MESSAGE
import com.tavro.player.mpv.MPV_EVENT_PLAYBACK_RESTART
import com.tavro.player.mpv.MPV_EVENT_PROPERTY_CHANGE
import com.tavro.player.mpv.MPV_EVENT_SHUTDOWN
import com.tavro.player.mpv.MPV_EVENT_VIDEO_RECONFIG
import com.tavro.player.mpv.MPV_FORMAT_DOUBLE
import com.tavro.player.mpv.MPV_FORMAT_FLAG
import com.tavro.player.mpv.MPV_FORMAT_INT64
import com.tavro.player.mpv.mpv_event_end_file
import com.tavro.player.mpv.mpv_command
import com.tavro.player.mpv.mpv_create
import com.tavro.player.mpv.mpv_error_string
import com.tavro.player.mpv.mpv_event
import com.tavro.player.mpv.mpv_event_property
import com.tavro.player.mpv.mpv_free
import com.tavro.player.mpv.mpv_get_property
import com.tavro.player.mpv.mpv_get_property_string
import com.tavro.player.mpv.mpv_handle
import com.tavro.player.mpv.mpv_initialize
import com.tavro.player.mpv.mpv_observe_property
import com.tavro.player.mpv.mpv_request_log_messages
import com.tavro.player.mpv.mpv_set_option_string
import com.tavro.player.mpv.mpv_set_property
import com.tavro.player.mpv.mpv_set_property_string
import com.tavro.player.mpv.mpv_terminate_destroy
import com.tavro.player.mpv.mpv_wait_event
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.LongVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cstr
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile

/**
 * Thin wrapper over libmpv's client API (MPVKit LGPL product), Phase 2
 * skeleton. One bridge = one mpv handle = one player surface.
 *
 * The event pump runs on a background dispatcher and blocks in
 * [mpv_wait_event] with a short timeout so [destroy] can stop it cleanly.
 * All callbacks arrive on that pump thread; [IosTavroPlayer] conflates them
 * into StateFlow updates.
 */
@OptIn(ExperimentalForeignApi::class)
internal class MpvBridge(
    private val onProperty: (name: String, doubleValue: Double?, flagValue: Boolean?) -> Unit,
    private val onEvent: (eventId: Int, endFileReason: Int, endFileError: Int) -> Unit,
) {
    private var handle: CPointer<mpv_handle>? = null

    @Volatile
    private var destroyed: Boolean = false
    private var pumpJob: Job? = null

    val isCreated: Boolean get() = handle != null && !destroyed

    /** Create + initialize. Options must be set before initialize via [setOption]. */
    fun create(configure: MpvBridge.() -> Unit): Boolean {
        if (handle != null) return true
        val created = mpv_create() ?: return false
        handle = created
        configure()
        mpv_request_log_messages(created, "warn")
        val rc = mpv_initialize(created)
        if (rc < 0) {
            mpv_terminate_destroy(created)
            handle = null
            return false
        }
        startPump(created)
        return true
    }

    fun setOption(name: String, value: String) {
        handle?.let { mpv_set_option_string(it, name, value) }
    }

    fun setOptionInt64(name: String, value: Long) {
        val h = handle ?: return
        memScoped {
            val v = alloc<LongVar>()
            v.value = value
            mpv_set_property(h, name, MPV_FORMAT_INT64, v.ptr)
        }
    }

    fun command(vararg args: String): Int {
        val h = handle ?: return -1
        return memScoped {
            val argv = allocArray<CPointer<kotlinx.cinterop.ByteVar>>(args.size + 1)
            args.forEachIndexed { index, arg -> argv[index] = arg.cstr.ptr }
            argv[args.size] = null
            mpv_command(h, argv)
        }
    }

    fun setPropertyString(name: String, value: String) {
        handle?.let { mpv_set_property_string(it, name, value) }
    }

    fun setPropertyFlag(name: String, value: Boolean) {
        val h = handle ?: return
        memScoped {
            val v = alloc<IntVar>()
            v.value = if (value) 1 else 0
            mpv_set_property(h, name, MPV_FORMAT_FLAG, v.ptr)
        }
    }

    fun setPropertyDouble(name: String, value: Double) {
        val h = handle ?: return
        memScoped {
            val v = alloc<DoubleVar>()
            v.value = value
            mpv_set_property(h, name, MPV_FORMAT_DOUBLE, v.ptr)
        }
    }

    fun getPropertyDouble(name: String): Double? {
        val h = handle ?: return null
        return memScoped {
            val v = alloc<DoubleVar>()
            if (mpv_get_property(h, name, MPV_FORMAT_DOUBLE, v.ptr) < 0) null else v.value
        }
    }

    fun getPropertyString(name: String): String? {
        val h = handle ?: return null
        val raw = mpv_get_property_string(h, name) ?: return null
        val value = raw.toKString()
        mpv_free(raw)
        return value
    }

    fun observe(name: String, format: Int) {
        handle?.let { mpv_observe_property(it, 0uL, name, format) }
    }

    fun errorString(code: Int): String =
        mpv_error_string(code)?.toKString() ?: "mpv error $code"

    fun destroy() {
        destroyed = true
        pumpJob?.cancel()
        pumpJob = null
        handle?.let { mpv_terminate_destroy(it) }
        handle = null
    }

    private fun startPump(h: CPointer<mpv_handle>) {
        pumpJob = CoroutineScope(Dispatchers.Default).launch {
            while (!destroyed) {
                val event: CPointer<mpv_event> = mpv_wait_event(h, 0.25) ?: continue
                val pointed = event.pointed
                when (pointed.event_id) {
                    MPV_EVENT_SHUTDOWN -> break
                    MPV_EVENT_PROPERTY_CHANGE -> {
                        val data = pointed.data?.reinterpret<mpv_event_property>()?.pointed
                        val name = data?.name?.toKString() ?: continue
                        val doubleValue = if (data.format == MPV_FORMAT_DOUBLE) {
                            data.data?.reinterpret<DoubleVar>()?.pointed?.value
                        } else {
                            null
                        }
                        val flagValue = if (data.format == MPV_FORMAT_FLAG) {
                            data.data?.reinterpret<IntVar>()?.pointed?.value?.let { it != 0 }
                        } else {
                            null
                        }
                        onProperty(name, doubleValue, flagValue)
                    }
                    MPV_EVENT_END_FILE -> {
                        val data = pointed.data?.reinterpret<mpv_event_end_file>()?.pointed
                        onEvent(
                            pointed.event_id.toInt(),
                            data?.reason?.toInt() ?: -1,
                            data?.error ?: 0,
                        )
                    }
                    MPV_EVENT_FILE_LOADED,
                    MPV_EVENT_PLAYBACK_RESTART,
                    MPV_EVENT_VIDEO_RECONFIG,
                    MPV_EVENT_LOG_MESSAGE,
                    -> onEvent(pointed.event_id.toInt(), -1, pointed.error)
                }
            }
        }
    }

    companion object {
        // mpv_event_end_file reasons (mpv/client.h).
        const val END_FILE_REASON_EOF: Int = 0
        const val END_FILE_REASON_STOP: Int = 2
        const val END_FILE_REASON_QUIT: Int = 3
        const val END_FILE_REASON_ERROR: Int = 4
        const val END_FILE_REASON_REDIRECT: Int = 5
    }
}
