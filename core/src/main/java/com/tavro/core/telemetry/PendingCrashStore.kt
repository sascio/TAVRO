package com.tavro.core.telemetry

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicLong

@Serializable
data class PendingCrashReport(
    val platform: String = "mobile",
    @SerialName("exception_class") val exceptionClass: String,
    @SerialName("exception_message") val exceptionMessage: String = "",
    @SerialName("stack_trace") val stackTrace: String,
    @SerialName("app_version") val appVersion: String = "",
    @SerialName("version_code") val versionCode: Int? = null,
    @SerialName("device_model") val deviceModel: String = "",
    @SerialName("android_sdk") val androidSdk: Int? = null,
    val breadcrumbs: List<String> = emptyList(),
    @SerialName("install_hash") val installHash: String = "",
    @SerialName("captured_at_ms") val capturedAtMs: Long = System.currentTimeMillis(),
)

/**
 * Lightweight, synchronous disk queue for unhandled crash reports.
 * Designed to complete in < 3 ms on the crashing thread with zero network or coroutine allocations.
 */
class PendingCrashStore(
    private val directory: File,
    private val maxQueuedFiles: Int = 8,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    init {
        require(maxQueuedFiles > 0) { "Crash queue capacity must be positive" }
    }

    @Synchronized
    fun writeSync(report: PendingCrashReport): File? {
        return runCatching {
            if (!directory.exists()) directory.mkdirs()
            // Keep the full monotonic sequence; a 16-bit suffix wraps every 65 us.
            val sequence = nextSequence.updateAndGet { last -> maxOf(last + 1, System.nanoTime()) }
            val file = File(directory, "crash_${report.capturedAtMs}_${sequence}.json")
            file.writeText(json.encodeToString(report), Charsets.UTF_8)
            pruneOverflow()
            file
        }.getOrNull()
    }

    fun listPendingFiles(): List<File> {
        if (!directory.exists()) return emptyList()
        return directory.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            // File modification times can tie on fast writes. Stable capture
            // timestamp and numeric sequence keep retention and upload order aligned.
            ?.sortedWith(
                compareBy<File> { capturedAt(it) }
                    .thenBy { sequence(it) }
                    .thenBy { it.name }
            )
            .orEmpty()
    }

    fun read(file: File): PendingCrashReport? {
        return runCatching {
            json.decodeFromString<PendingCrashReport>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun delete(file: File) {
        runCatching { file.delete() }
    }

    fun count(): Int = listPendingFiles().size

    private fun capturedAt(file: File): Long =
        file.nameWithoutExtension.removePrefix("crash_").substringBefore('_').toLongOrNull()
            ?: file.lastModified()

    private fun sequence(file: File): Long =
        file.nameWithoutExtension.substringAfterLast('_').toLongOrNull() ?: 0L

    private fun pruneOverflow() {
        val existing = listPendingFiles()
        if (existing.size <= maxQueuedFiles) return
        val toRemove = existing.size - maxQueuedFiles
        existing.take(toRemove).forEach { runCatching { it.delete() } }
    }

    private companion object {
        val nextSequence = AtomicLong(System.nanoTime())
    }
}
