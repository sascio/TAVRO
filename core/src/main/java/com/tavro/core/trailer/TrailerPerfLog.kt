package com.tavro.core.trailer

import android.util.Log

/**
 * Measurement-only timing logs for trailer start latency.
 *
 * One stable tag so a device session can be captured with a single
 * logcat filter (`TavroPerf`) and each stage of trailer start can be
 * compared across cold/warm and home/details runs. This object only
 * observes: it never changes extraction, caching, or playback
 * behaviour, and it deliberately logs no URLs, video ids, or titles.
 * Event names, line shape, and budgets are pinned in
 * [TrailerPerfContract] so iOS emits identical logs.
 */
object TrailerPerfLog {
    const val TAG = TrailerPerfContract.TAG

    /** Monotonic clock for durations; wall-clock changes cannot skew it. */
    fun nowMs(): Long = System.nanoTime() / 1_000_000L

    fun log(event: String, durationMs: Long, detail: String = "") {
        Log.i(TAG, format(event, durationMs, detail))
    }

    internal fun format(event: String, durationMs: Long, detail: String = ""): String =
        TrailerPerfContract.format(event, durationMs, detail)
}
