package com.tavro.core.js

import com.dokar.quickjs.QuickJs

/**
 * Measure-only QuickJS memory observation (no limit is enforced here).
 *
 * Samples are taken at execution boundaries (start, after the polyfill,
 * after the plugin module, after the call bundle, and at the end), so the
 * recorded peak is a lower bound: a synchronous allocation spike that is
 * freed before the next boundary is not visible. Limit values must be
 * chosen from these numbers plus headroom, never from the peak alone.
 *
 * The summary line carries only the sanitized plugin id and numbers.
 * Plugin code, URLs, titles, settings and tokens never enter this class.
 */
class PluginMemoryMeasure(
    pluginId: String,
    private val isOfficial: Boolean,
) {
    val sanitizedPluginId: String = sanitizePluginId(pluginId)

    var sampleCount: Int = 0
        private set
    var peakMallocBytes: Long = 0L
        private set
    var peakUsedBytes: Long = 0L
        private set
    var peakBinaryBytes: Long = 0L
        private set
    var mallocLimitBytes: Long = 0L
        private set

    fun record(
        mallocSizeBytes: Long,
        memoryUsedSizeBytes: Long,
        binaryObjectSizeBytes: Long,
        mallocLimitBytes: Long,
    ) {
        sampleCount++
        peakMallocBytes = maxOf(peakMallocBytes, mallocSizeBytes.coerceAtLeast(0L))
        peakUsedBytes = maxOf(peakUsedBytes, memoryUsedSizeBytes.coerceAtLeast(0L))
        peakBinaryBytes = maxOf(peakBinaryBytes, binaryObjectSizeBytes.coerceAtLeast(0L))
        this.mallocLimitBytes = mallocLimitBytes.coerceAtLeast(0L)
    }

    fun summaryLine(): String =
        "plugin=$sanitizedPluginId official=$isOfficial samples=$sampleCount " +
            "peakMallocBytes=$peakMallocBytes peakUsedBytes=$peakUsedBytes " +
            "peakBinaryBytes=$peakBinaryBytes mallocLimitBytes=$mallocLimitBytes " +
            "boundaryPeak=lower-bound"

    companion object {
        private const val MAX_PLUGIN_ID_LENGTH = 64

        /** Log-safe id: identifier characters only, length-capped. */
        fun sanitizePluginId(pluginId: String): String {
            val cleaned = pluginId
                .filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' || it == ':' }
                .take(MAX_PLUGIN_ID_LENGTH)
            return cleaned.ifEmpty { "plugin" }
        }
    }
}

/**
 * Records one boundary sample. Measurement failure must never change
 * plugin behaviour, so every failure is swallowed here.
 */
internal fun QuickJs.recordMemorySample(measure: PluginMemoryMeasure?) {
    if (measure == null) return
    runCatching {
        val usage = memoryUsage
        measure.record(
            mallocSizeBytes = usage.mallocSize,
            memoryUsedSizeBytes = usage.memoryUsedSize,
            binaryObjectSizeBytes = usage.binaryObjectSize,
            mallocLimitBytes = usage.mallocLimit,
        )
    }
}
