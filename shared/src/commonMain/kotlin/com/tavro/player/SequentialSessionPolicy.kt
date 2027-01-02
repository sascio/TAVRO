package com.tavro.player

/**
 * Sequential session/manager decisions, common policy lane (sascio,
 * expert EA round31). Pure port of the remaining :app
 * `SequentialStreamSession` (506L) + `SequentialStreamManager` (224L)
 * branches that need no platform type; DS round30 already landed the
 * recognition/seek/byte-math/pin-store half in
 * [SequentialStreamPolicy], so nothing here duplicates it.
 *
 * The live download/disk session and the manager are androidMain
 * instances in `SequentialSession.android.kt` implementing the DS
 * [SequentialSessionPort] seam — no singleton/object manager, pinning
 * goes through a caller-owned [SequentialPinStore], user-agent is a
 * required caller seam. Container is the shared [PlayerContainer]
 * mirror; no held model, no quality/height cap. Unwired.
 * Compile/device UNVERIFIED — staging, CI gate is the lead's.
 */

/** One chunk-file write slice of a network buffer. App verbatim loop. */
data class SequentialChunkWrite(
    val chunkIndex: Long,
    val chunkOffset: Long,
    val bufferOffset: Int,
    val byteCount: Int
)

/** What one `awaitOffsetOrCluster` loop pass decides. App order verbatim. */
sealed interface SequentialAwaitDecision {
    /** Headers/initial data not in yet: wait, then re-decide. */
    data object WaitForHeaders : SequentialAwaitDecision

    /** Indexed cluster covers the pending target time: read from [position]. */
    data class ClusterFloor(val position: Long) : SequentialAwaitDecision

    /** Requested byte offset is downloaded: read from it. */
    data class ByteOffset(val position: Long) : SequentialAwaitDecision

    /** EOF / past total length: read from [position] (may equal HWM). */
    data class EndOfStream(val position: Long) : SequentialAwaitDecision

    /** Still chasing: publish FastForwarding toward [targetOffset], wait. */
    data class FastForward(val targetOffset: Long) : SequentialAwaitDecision
}

object SequentialSessionPolicy {

    const val MAX_RETRIES: Int = 3
    const val NETWORK_BUFFER_BYTES: Int = 256 * 1024
    const val CONTAINER_DETECT_TIMEOUT_MS: Long = 8000L

    // ---- Download request plan (app startSinglePipeDownload verbatim) ----

    /** Pinned redirect target wins over the original URL. */
    fun downloadTargetUrl(url: String, pinnedUrl: String?): String = pinnedUrl ?: url

    /** True when caller headers carry no User-Agent (case-insensitive). */
    fun needsUserAgent(headers: Map<String, String>): Boolean =
        headers.keys.none { it.equals("User-Agent", ignoreCase = true) }

    /**
     * Range header to SET (replacing any caller value), or null to keep
     * the caller's own Range header untouched. Resume always re-ranges
     * from the high-water mark; a fresh pipe asks `bytes=0-` only when
     * the caller set no Range.
     */
    fun downloadRangeHeader(highWaterMark: Long, headers: Map<String, String>): String? = when {
        highWaterMark > 0L -> "bytes=$highWaterMark-"
        headers.keys.none { it.equals("Range", ignoreCase = true) } -> "bytes=0-"
        else -> null
    }

    /**
     * Fatal-response message, or null when the body may be consumed.
     * Resume demands exactly 206; a fresh pipe accepts any success/206.
     * Message text verbatim (surfaced through `streamError`).
     */
    fun downloadResponseError(
        highWaterMark: Long,
        code: Int,
        isSuccessful: Boolean,
        message: String
    ): String? = when {
        highWaterMark > 0L && code != 206 ->
            "Sequential stream resume failed: expected 206 Partial Content, got $code"
        highWaterMark == 0L && !isSuccessful && code != 206 ->
            "Sequential stream HTTP $code: $message"
        else -> null
    }

    /**
     * Total length on a fresh pipe: body length, else Content-Range
     * total, else the (non-positive) body length unchanged. App verbatim.
     */
    fun initialTotalContentLength(bodyContentLength: Long, contentRangeHeader: String?): Long {
        if (bodyContentLength > 0L) return bodyContentLength
        return SequentialStreamPolicy.contentRangeTotal(contentRangeHeader) ?: bodyContentLength
    }

    /** Total length on resume: fill only while still unknown. App verbatim. */
    fun resumedTotalContentLength(existing: Long, contentRangeHeader: String?): Long =
        if (existing <= 0L) {
            SequentialStreamPolicy.contentRangeTotal(contentRangeHeader) ?: existing
        } else {
            existing
        }

    // ---- Backpressure / retry (app verbatim) ----

    /** Pause pulling while buffered past read-ahead and no seek pending. */
    fun shouldPauseDownload(
        isClosed: Boolean,
        pendingTargetTimeUs: Long,
        pendingTargetByteOffset: Long,
        highWaterMark: Long,
        currentReadOffset: Long,
        maxReadAheadBytes: Long
    ): Boolean =
        !isClosed &&
            pendingTargetTimeUs == -1L &&
            pendingTargetByteOffset == -1L &&
            highWaterMark - currentReadOffset > maxReadAheadBytes

    /** Transient failures retry only after some bytes landed. App verbatim. */
    fun shouldRetryDownload(highWaterMark: Long, retryCount: Int, isTransient: Boolean): Boolean =
        highWaterMark > 0L && retryCount < MAX_RETRIES && isTransient

    /** Linear backoff after incrementing the retry count. App verbatim. */
    fun retryDelayMs(retryCount: Int): Long = 500L * retryCount

    // ---- Chunk writes (app verbatim loop, as data) ----

    /** Slices of one network buffer across fixed chunk boundaries. */
    fun chunkWrites(startPosition: Long, length: Int): List<SequentialChunkWrite> {
        val writes = mutableListOf<SequentialChunkWrite>()
        var bytesWritten = 0
        while (bytesWritten < length) {
            val writePos = startPosition + bytesWritten
            val chunkIdx = SequentialStreamPolicy.chunkIndexOf(writePos)
            val chunkOffset = SequentialStreamPolicy.chunkOffsetOf(writePos)
            val toWrite = minOf(
                (length - bytesWritten).toLong(),
                SequentialStreamPolicy.CHUNK_SIZE - chunkOffset
            ).toInt()
            writes += SequentialChunkWrite(chunkIdx, chunkOffset, bytesWritten, toWrite)
            bytesWritten += toWrite
        }
        return writes
    }

    // ---- Await / read decisions (app verbatim order) ----

    /**
     * One `awaitOffsetOrCluster` pass. Caller checks closed/streamError
     * first (throws), applies the decision, and clears the pending
     * target in a finally. [floorPosition] is the indexed floor cluster
     * position for [targetTimeUs], null when none.
     */
    fun awaitDecision(
        requestedOffset: Long,
        targetTimeUs: Long,
        highWaterMark: Long,
        isEof: Boolean,
        totalContentLength: Long,
        maxIndexedTimeUs: Long,
        floorPosition: Long?
    ): SequentialAwaitDecision {
        if (highWaterMark == 0L && !isEof) return SequentialAwaitDecision.WaitForHeaders

        if (targetTimeUs > 0 && maxIndexedTimeUs >= targetTimeUs && floorPosition != null) {
            return SequentialAwaitDecision.ClusterFloor(floorPosition)
        }

        if (targetTimeUs <= 0 && highWaterMark >= requestedOffset &&
            (highWaterMark > 0L || isEof)
        ) {
            return SequentialAwaitDecision.ByteOffset(requestedOffset)
        }

        if (isEof || (totalContentLength in 1..requestedOffset)) {
            val resolved =
                if (totalContentLength in 1..requestedOffset) requestedOffset else highWaterMark
            return SequentialAwaitDecision.EndOfStream(resolved)
        }

        return SequentialAwaitDecision.FastForward(requestedOffset.coerceAtLeast(highWaterMark))
    }

    /**
     * `readAt` wait-loop exit: true when the reader must stop waiting
     * with EOF (-1) instead of awaiting more data. App verbatim.
     */
    fun readIsEof(isEof: Boolean, totalContentLength: Long, position: Long): Boolean =
        isEof || (totalContentLength in 1..position)

    /** Bytes one `readAt` may return: request ∩ downloaded ∩ chunk. */
    fun readLength(length: Int, highWaterMark: Long, position: Long): Int = minOf(
        length.toLong(),
        highWaterMark - position,
        SequentialStreamPolicy.CHUNK_SIZE - SequentialStreamPolicy.chunkOffsetOf(position)
    ).toInt()

    // ---- Manager decisions (app SequentialStreamManager verbatim) ----

    /** Reuse the live session only for the same, still-open URL. */
    fun shouldReuseSession(activeUrl: String?, activeIsClosed: Boolean, url: String): Boolean =
        activeUrl != null && activeUrl == url && !activeIsClosed

    /** Session lookup matches original or resolved URL, open only. */
    fun sessionMatches(
        activeUrl: String?,
        activeResolvedUrl: String?,
        activeIsClosed: Boolean,
        url: String
    ): Boolean =
        activeUrl != null && (activeUrl == url || activeResolvedUrl == url) && !activeIsClosed

    /** Pre-resolve short-circuit: pinned hit or loopback returns as-is. */
    fun preResolveShortCircuit(url: String, pinnedUrl: String?): String? = when {
        pinnedUrl != null -> pinnedUrl
        SequentialStreamPolicy.isLoopbackUrl(url) -> url
        else -> null
    }

    /**
     * Pre-resolve outcome: the final URL to pin and return, or null to
     * fall through to the original URL. Redirect Location (already
     * resolved against the request URL by the caller) wins over the
     * final request URL; unchanged/blank never pins. App verbatim.
     */
    fun preResolveFinalUrl(redirectLocation: String?, finalRequestUrl: String, url: String): String? {
        val finalUrl = redirectLocation ?: finalRequestUrl
        return if (finalUrl.isNotBlank() && finalUrl != url) finalUrl else null
    }
}
