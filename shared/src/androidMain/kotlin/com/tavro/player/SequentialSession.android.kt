@file:OptIn(UnstableApi::class)

package com.tavro.player

import android.content.Context
import android.os.Build
import android.os.storage.StorageManager
import android.util.Log
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Sequential session + manager, androidMain actuals (sascio, expert EA
 * round31). Port of :app `SequentialStreamSession` (506L) +
 * `SequentialStreamManager` (224L) on the DS round30 seam: the session
 * implements [SequentialSessionPort] for the DS seek maps / data source,
 * every pure decision delegates to [SequentialSessionPolicy] /
 * [SequentialStreamPolicy].
 *
 * NOT a singleton: [SequentialStreamManager] is a caller-owned instance
 * (app `object` dropped), redirect pinning goes through the shared
 * caller-owned [SequentialPinStore] (bind the SAME store into the DM
 * engine pin seams and the DS data source, or pins diverge), and the
 * user-agent is a REQUIRED seam — no app user-agent helper is bound.
 * Container detection reports the shared [PlayerContainer] mirror.
 * Held models / entry / DI / secrets untouched, no quality cap.
 * Unwired: AndroidTavroPlayer / PlayerViewModel still use :app.
 * Compile/device UNVERIFIED — staging, CI gate is the lead's.
 */

class SequentialStreamSession(
    val context: Context,
    override val url: String,
    override val headers: Map<String, String>,
    override val okHttpClient: OkHttpClient,
    private val pinStore: SequentialPinStore,
    private val userAgent: () -> String,
    val sessionId: String = UUID.randomUUID().toString()
) : SequentialSessionPort {

    @Volatile
    override var resolvedUrl: String = url

    companion object {
        private const val TAG = "SequentialStreamSession"

        /** Quarter of allocatable cache space, clamped; 512 MB fallback. */
        fun calculateDynamicCacheBudget(context: Context): Long {
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val storageManager = context.getSystemService(StorageManager::class.java)
                    val uuid = storageManager?.getUuidForPath(context.cacheDir)
                    if (storageManager != null && uuid != null) {
                        SequentialStreamPolicy.cacheBudgetBytes(
                            storageManager.getAllocatableBytes(uuid)
                        )
                    } else {
                        SequentialStreamPolicy.cacheBudgetBytes(context.cacheDir.usableSpace)
                    }
                } else {
                    SequentialStreamPolicy.cacheBudgetBytes(context.cacheDir.usableSpace)
                }
            } catch (_: Throwable) {
                SequentialStreamPolicy.CACHE_BUDGET_FALLBACK_BYTES
            }
        }
    }

    private val maxDiskCacheBytes: Long = calculateDynamicCacheBudget(context)
    private val maxForwardBridgeBytes: Long =
        SequentialStreamPolicy.maxForwardBridgeBytes(maxDiskCacheBytes)

    private val sessionDir = File(context.cacheDir, SequentialStreamPolicy.sessionDirName(sessionId))

    fun getSessionDirectoryName(): String = sessionDir.name

    override val clusterIndex = MatroskaClusterIndex()
    private val scanner = EbmlClusterStreamScanner(clusterIndex)

    private val lock = ReentrantLock()
    private val dataArrived = lock.newCondition()
    private val spaceAvailable = lock.newCondition()

    @Volatile
    override var totalContentLength: Long = -1L
        private set

    @Volatile
    override var highWaterMark: Long = 0L
        private set

    @Volatile
    var evictionFloorOffset: Long = 0L
        private set

    @Volatile
    var currentReadOffset: Long = 0L

    @Volatile
    override var pendingTargetTimeUs: Long = -1L

    @Volatile
    var pendingTargetByteOffset: Long = -1L

    @Volatile
    override var acceptsRanges: Boolean = false

    @Volatile
    var isEof: Boolean = false

    @Volatile
    var isClosed: Boolean = false
        private set

    @Volatile
    var streamError: IOException? = null
        private set

    @Volatile
    var detectedContainer: PlayerContainer = PlayerContainer.AUTO
        private set

    private val containerCompletable = CompletableDeferred<PlayerContainer>()

    suspend fun awaitDetectedContainer(
        timeoutMs: Long = SequentialSessionPolicy.CONTAINER_DETECT_TIMEOUT_MS
    ): PlayerContainer {
        return try {
            withTimeout(timeoutMs) {
                containerCompletable.await()
            }
        } catch (_: Throwable) {
            detectedContainer
        }
    }

    private val _bridgeState = MutableStateFlow<BridgeState>(BridgeState.Idle)
    val bridgeState: StateFlow<BridgeState> = _bridgeState

    override fun notifySeekClamped(maxAvailableTimeUs: Long, reason: String) {
        _bridgeState.value = BridgeState.SeekClamped(maxAvailableTimeUs, reason)
    }

    override fun clearSeekClamped() {
        if (_bridgeState.value is BridgeState.SeekClamped) {
            _bridgeState.value = BridgeState.Idle
        }
    }

    private val chunkFiles = ConcurrentHashMap<Long, File>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val maxRewindWindowBytes = SequentialStreamPolicy.maxRewindWindowBytes(maxDiskCacheBytes)
    private val maxReadAheadBytes = SequentialStreamPolicy.maxReadAheadBytes(maxDiskCacheBytes)

    init {
        sessionDir.mkdirs()
        startSinglePipeDownload()
    }

    private fun inspectInitialBytesForContainer(bytes: ByteArray, length: Int) {
        if (containerCompletable.isCompleted || length < 4) return
        val detected = SequentialStreamPolicy.detectContainer(bytes, length)
        detectedContainer = detected
        containerCompletable.complete(detected)
    }

    private fun startSinglePipeDownload() {
        scope.launch {
            var retryCount = 0

            while (isActive && !isClosed) {
                val targetUrl = SequentialSessionPolicy.downloadTargetUrl(url, pinStore.get(url))
                val requestBuilder = Request.Builder().url(targetUrl)
                headers.forEach { (k, v) -> requestBuilder.addHeader(k, v) }
                if (SequentialSessionPolicy.needsUserAgent(headers)) {
                    requestBuilder.header("User-Agent", userAgent())
                }
                SequentialSessionPolicy.downloadRangeHeader(highWaterMark, headers)?.let {
                    requestBuilder.header("Range", it)
                }

                val currentHwm = highWaterMark
                var activeChunkIndex = -1L
                var activeRaf: RandomAccessFile? = null

                try {
                    okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                        val code = response.code
                        SequentialSessionPolicy.downloadResponseError(
                            currentHwm, code, response.isSuccessful, response.message
                        )?.let { throw IOException(it) }

                        val finalUrl = response.request.url.toString()
                        resolvedUrl = finalUrl
                        pinStore.pin(url, finalUrl)

                        acceptsRanges = SequentialStreamPolicy.acceptsRanges(
                            code, response.header("Accept-Ranges")
                        )

                        totalContentLength = if (currentHwm == 0L) {
                            SequentialSessionPolicy.initialTotalContentLength(
                                response.body?.contentLength() ?: -1L,
                                response.header("Content-Range")
                            )
                        } else {
                            SequentialSessionPolicy.resumedTotalContentLength(
                                totalContentLength, response.header("Content-Range")
                            )
                        }

                        val inputStream = response.body?.byteStream()
                            ?: throw IOException("Empty response body from sequential stream")

                        val netBuffer = ByteArray(SequentialSessionPolicy.NETWORK_BUFFER_BYTES)
                        retryCount = 0 // Reset retries on successful connection
                        var firstChunkProcessed = (currentHwm > 0L)

                        while (isActive && !isClosed) {
                            // Backpressure: pause pulling if buffered far ahead
                            lock.withLock {
                                while (SequentialSessionPolicy.shouldPauseDownload(
                                        isClosed, pendingTargetTimeUs, pendingTargetByteOffset,
                                        highWaterMark, currentReadOffset, maxReadAheadBytes
                                    )
                                ) {
                                    spaceAvailable.await()
                                }
                            }

                            val read = inputStream.read(netBuffer)
                            if (read == -1) {
                                lock.withLock {
                                    isEof = true
                                    dataArrived.signalAll()
                                }
                                if (!containerCompletable.isCompleted) {
                                    containerCompletable.complete(detectedContainer)
                                }
                                return@launch
                            }

                            if (!firstChunkProcessed) {
                                inspectInitialBytesForContainer(netBuffer, read)
                                firstChunkProcessed = true
                            }

                            // 1. Scan for Matroska Clusters in-flight
                            scanner.onBytesReceived(netBuffer, 0, read, highWaterMark)

                            // 2. Write across fixed chunk boundaries
                            for (write in SequentialSessionPolicy.chunkWrites(highWaterMark, read)) {
                                if (write.chunkIndex != activeChunkIndex) {
                                    activeRaf?.close()
                                    val file = getOrCreateChunkFile(write.chunkIndex)
                                    activeRaf = RandomAccessFile(file, "rw")
                                    activeChunkIndex = write.chunkIndex
                                }
                                activeRaf!!.seek(write.chunkOffset)
                                activeRaf.write(netBuffer, write.bufferOffset, write.byteCount)
                            }

                            // 3. Advance High-Water Mark & wake readers
                            lock.withLock {
                                highWaterMark += read
                                evictOldChunksIfNeededLocked()
                                dataArrived.signalAll()
                            }
                        }
                    }
                } catch (e: IOException) {
                    try { activeRaf?.close() } catch (_: Throwable) {}
                    if (isClosed) return@launch

                    val isTransient = e is SocketTimeoutException ||
                        e is SocketException ||
                        SequentialStreamPolicy.isTransientErrorMessage(e.message)

                    if (SequentialSessionPolicy.shouldRetryDownload(
                            highWaterMark, retryCount, isTransient
                        )
                    ) {
                        retryCount++
                        Log.w(
                            TAG,
                            "Transient error on sequential stream at hwm=$highWaterMark, " +
                                "retry $retryCount/${SequentialSessionPolicy.MAX_RETRIES}: ${e.message}"
                        )
                        delay(SequentialSessionPolicy.retryDelayMs(retryCount))
                        continue
                    }

                    if (!containerCompletable.isCompleted) {
                        containerCompletable.complete(detectedContainer)
                    }
                    lock.withLock {
                        if (!isClosed) {
                            streamError = e
                            dataArrived.signalAll()
                        }
                    }
                    return@launch
                } finally {
                    try { activeRaf?.close() } catch (_: Throwable) {}
                }
            }
        }
    }

    /**
     * Blocks until [requestedOffset] is downloaded or until a Cluster
     * covering the pending target time is indexed. Returns the aligned
     * byte offset to read from.
     */
    @Throws(IOException::class, InterruptedException::class)
    override fun awaitOffsetOrCluster(requestedOffset: Long): Long {
        lock.withLock {
            val targetTime = pendingTargetTimeUs
            pendingTargetByteOffset = requestedOffset
            spaceAvailable.signalAll()

            try {
                while (!isClosed) {
                    streamError?.let { throw it }

                    val floor = if (targetTime > 0) {
                        clusterIndex.findFloorCluster(targetTime)
                    } else {
                        null
                    }
                    when (val decision = SequentialSessionPolicy.awaitDecision(
                        requestedOffset = requestedOffset,
                        targetTimeUs = targetTime,
                        highWaterMark = highWaterMark,
                        isEof = isEof,
                        totalContentLength = totalContentLength,
                        maxIndexedTimeUs = clusterIndex.getMaxIndexedTimeUs(),
                        floorPosition = floor?.position
                    )) {
                        SequentialAwaitDecision.WaitForHeaders -> dataArrived.await()
                        is SequentialAwaitDecision.ClusterFloor -> {
                            _bridgeState.value = BridgeState.Idle
                            currentReadOffset = decision.position
                            return decision.position
                        }
                        is SequentialAwaitDecision.ByteOffset -> {
                            _bridgeState.value = BridgeState.Idle
                            currentReadOffset = decision.position
                            return decision.position
                        }
                        is SequentialAwaitDecision.EndOfStream -> {
                            _bridgeState.value = BridgeState.Idle
                            currentReadOffset = decision.position
                            return decision.position
                        }
                        is SequentialAwaitDecision.FastForward -> {
                            _bridgeState.value = BridgeState.FastForwarding(
                                currentOffset = highWaterMark,
                                targetOffset = decision.targetOffset,
                                speedBytesPerSec = 0L
                            )
                            dataArrived.await()
                        }
                    }
                }
                throw IOException("Sequential stream session closed")
            } finally {
                pendingTargetTimeUs = -1L
                pendingTargetByteOffset = -1L
                spaceAvailable.signalAll()
            }
        }
    }

    private val readLock = Any()
    private var cachedChunkIdx: Long = -1L
    private var cachedRaf: RandomAccessFile? = null

    /** Reads from the chunked disk store, waiting at [highWaterMark]. */
    @Throws(IOException::class, InterruptedException::class)
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
        lock.withLock {
            currentReadOffset = position
            spaceAvailable.signalAll()

            while (highWaterMark <= position && !isClosed) {
                streamError?.let { throw it }
                if (SequentialSessionPolicy.readIsEof(isEof, totalContentLength, position)) {
                    return -1
                }
                dataArrived.await()
            }
            if (isClosed) throw IOException("Sequential stream session closed")
        }

        val chunkIdx = SequentialStreamPolicy.chunkIndexOf(position)
        val chunkOffset = SequentialStreamPolicy.chunkOffsetOf(position)
        val chunkFile = chunkFiles[chunkIdx]
            ?: throw IOException("Requested offset $position was evicted (floor=$evictionFloorOffset)")

        val toRead = SequentialSessionPolicy.readLength(length, highWaterMark, position)

        // Reuse cached RandomAccessFile across sequential block reads
        synchronized(readLock) {
            if (isClosed) throw IOException("Sequential stream session closed")
            val raf = if (cachedChunkIdx == chunkIdx && cachedRaf != null) {
                cachedRaf!!
            } else {
                try { cachedRaf?.close() } catch (_: Throwable) {}
                val newRaf = RandomAccessFile(chunkFile, "r")
                cachedRaf = newRaf
                cachedChunkIdx = chunkIdx
                newRaf
            }
            raf.seek(chunkOffset)
            return raf.read(buffer, offset, toRead)
        }
    }

    override fun isOffsetAvailable(offset: Long): Boolean =
        SequentialStreamPolicy.isOffsetAvailable(
            offset, acceptsRanges, totalContentLength,
            evictionFloorOffset, highWaterMark, maxForwardBridgeBytes
        )

    override fun isOffsetBuffered(offset: Long): Boolean =
        SequentialStreamPolicy.isOffsetBuffered(offset, evictionFloorOffset, highWaterMark)

    private fun getOrCreateChunkFile(chunkIdx: Long): File {
        return chunkFiles.getOrPut(chunkIdx) {
            File(sessionDir, SequentialStreamPolicy.chunkFileName(chunkIdx))
        }
    }

    private fun evictOldChunksIfNeededLocked() {
        // Never evict Chunk 0 (EBML header, tracks, codec config)
        val range = SequentialStreamPolicy.evictableChunkRange(
            pendingTargetByteOffset, pendingTargetTimeUs, highWaterMark,
            currentReadOffset, maxRewindWindowBytes, evictionFloorOffset
        ) ?: return

        for (idx in range) {
            val f = chunkFiles.remove(idx)
            try { f?.delete() } catch (_: Throwable) {}
            evictionFloorOffset = (idx + 1) * SequentialStreamPolicy.CHUNK_SIZE
        }

        synchronized(readLock) {
            if (cachedChunkIdx in range) {
                try { cachedRaf?.close() } catch (_: Throwable) {}
                cachedRaf = null
                cachedChunkIdx = -1L
            }
        }
    }

    fun release() {
        lock.withLock {
            isClosed = true
            dataArrived.signalAll()
            spaceAvailable.signalAll()
        }
        if (!containerCompletable.isCompleted) {
            containerCompletable.complete(detectedContainer)
        }
        scope.cancel()
        synchronized(readLock) {
            try { cachedRaf?.close() } catch (_: Throwable) {}
            cachedRaf = null
            cachedChunkIdx = -1L
        }
        chunkFiles.values.forEach {
            try { it.delete() } catch (_: Throwable) {}
        }
        chunkFiles.clear()
        try {
            sessionDir.deleteRecursively()
        } catch (_: Throwable) {}
    }
}

/**
 * Caller-owned sequential manager (app `object` -> instance, EA
 * round31). One active session at a time, redirect pinning through
 * [pinStore] — expose it so wiring binds the same store everywhere.
 */
class SequentialStreamManager(
    val pinStore: SequentialPinStore = SequentialPinStore(),
    private val userAgent: () -> String
) {
    @Volatile
    private var activeSession: SequentialStreamSession? = null

    /** Recognition delegates to DS common policy. App signature, mirror container. */
    fun isSequentialStream(
        url: String,
        container: PlayerContainer? = null,
        responseHeaders: Map<String, String> = emptyMap(),
        isLive: Boolean = false
    ): Boolean = SequentialStreamPolicy.isSequentialStream(url, container, responseHeaders, isLive)

    fun isKnownSequentialCloudHost(url: String): Boolean =
        SequentialStreamPolicy.isKnownSequentialCloudHost(url)

    /** Backward-compatible overload for (url, responseHeaders) callers. */
    fun isSequentialStream(url: String, responseHeaders: Map<String, String>): Boolean =
        isSequentialStream(url, null, responseHeaders)

    /**
     * Pins the resolved redirect URL; also updates the live session when
     * it is the same stream. Blank/unchanged never pin (pin store rule).
     */
    fun pinResolvedUrl(originalUrl: String, resolvedUrl: String) {
        if (pinStore.pin(originalUrl, resolvedUrl)) {
            val session = activeSession
            if (session != null && session.url == originalUrl) {
                session.resolvedUrl = resolvedUrl
            }
        }
    }

    fun getPinnedUrl(originalUrl: String): String? = pinStore.get(originalUrl)

    fun clearPinnedUrls() {
        pinStore.clear()
    }

    /**
     * Proactively resolves redirects and pins the target CDN URL so
     * range requests don't hit redirect gateways repeatedly.
     */
    suspend fun preResolveAndPinUrl(
        okHttpClient: OkHttpClient,
        url: String,
        headers: Map<String, String> = emptyMap()
    ): String = withContext(Dispatchers.IO) {
        SequentialSessionPolicy.preResolveShortCircuit(url, getPinnedUrl(url))?.let {
            return@withContext it
        }

        try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-0")
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            val req = reqBuilder.build()

            okHttpClient.newCall(req).execute().use { resp ->
                val redirectLoc = if (resp.isRedirect || resp.code in 300..399) {
                    resp.header("Location")?.let { loc ->
                        resp.request.url.resolve(loc)?.toString() ?: loc
                    }
                } else {
                    null
                }

                val finalUrl = SequentialSessionPolicy.preResolveFinalUrl(
                    redirectLoc, resp.request.url.toString(), url
                )
                if (finalUrl != null) {
                    pinResolvedUrl(url, finalUrl)
                    return@withContext finalUrl
                }
            }
        } catch (e: Exception) {
            Log.w("SequentialStreamManager", "Failed to pre-resolve redirect for $url: ${e.message}")
        }
        url
    }

    @Synchronized
    fun getOrCreateSession(
        context: Context,
        url: String,
        headers: Map<String, String>,
        okHttpClient: OkHttpClient
    ): SequentialStreamSession {
        val current = activeSession
        if (current != null && SequentialSessionPolicy.shouldReuseSession(
                current.url, current.isClosed, url
            )
        ) {
            return current
        }
        releaseActiveSession()
        return SequentialStreamSession(
            context = context.applicationContext,
            url = url,
            headers = headers,
            okHttpClient = okHttpClient,
            pinStore = pinStore,
            userAgent = userAgent
        ).also {
            activeSession = it
        }
    }

    fun getActiveSession(): SequentialStreamSession? = activeSession

    fun getSession(url: String): SequentialStreamSession? {
        val current = activeSession
        return if (current != null && SequentialSessionPolicy.sessionMatches(
                current.url, current.resolvedUrl, current.isClosed, url
            )
        ) {
            current
        } else {
            null
        }
    }

    fun activeSessionDirName(): String? {
        val current = activeSession
        return if (current != null && !current.isClosed) current.getSessionDirectoryName() else null
    }

    @Synchronized
    fun releaseActiveSession() {
        try {
            activeSession?.release()
        } catch (_: Throwable) {}
        activeSession = null
    }

    fun cleanOrphanedCache(context: Context) {
        try {
            val activeDir = activeSessionDirName()
            val cacheDir = context.applicationContext.cacheDir
            cacheDir.listFiles()?.forEach { file ->
                if (file.isDirectory &&
                    SequentialStreamPolicy.isOrphanedSessionDir(file.name, activeDir)
                ) {
                    file.deleteRecursively()
                }
            }
        } catch (_: Throwable) {}
    }
}
