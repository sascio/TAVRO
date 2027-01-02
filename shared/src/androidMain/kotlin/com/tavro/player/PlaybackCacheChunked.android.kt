// Expert EJ round33 cache lane (sascio): app StreamingPlaybackCache-
// Manager + YoutubeChunkedDataSourceFactory actuals. Instances and
// upstream factories are caller-owned; no singleton or trailer-client
// identity is bound here. Unwired, compile/device UNVERIFIED.
package com.tavro.player

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * App StreamingPlaybackCacheManager as a caller-owned instance.
 * NOTE for wiring: in the app only configure/release/isCacheOpen have
 * callers; getCache/createCacheDataSourceFactory are never called, so
 * this cache is never actually opened on the live path today. Ported
 * faithfully anyway; opening it is a wiring-round decision.
 */
@OptIn(UnstableApi::class)
class StreamingPlaybackCache {

    @Volatile
    private var configuredMaxCacheSizeBytes: Long =
        CastCachePolicy.CACHE_DEFAULT_BYTES

    @Volatile
    private var simpleCache: SimpleCache? = null

    @Volatile
    private var databaseProvider: StandaloneDatabaseProvider? = null

    fun configureMaxSizeBytes(bytes: Long) {
        configuredMaxCacheSizeBytes = CastCachePolicy.coerceCacheSizeBytes(bytes)
    }

    fun isCacheOpen(): Boolean = simpleCache != null

    @Synchronized
    fun getCache(context: Context): SimpleCache {
        return simpleCache ?: synchronized(this) {
            simpleCache ?: run {
                val cacheDir = File(
                    context.applicationContext.cacheDir,
                    CastCachePolicy.CACHE_DIR_NAME
                )
                if (!cacheDir.exists()) {
                    cacheDir.mkdirs()
                }
                val dbProvider = databaseProvider
                    ?: StandaloneDatabaseProvider(context.applicationContext).also {
                        databaseProvider = it
                    }
                val evictor =
                    LeastRecentlyUsedCacheEvictor(configuredMaxCacheSizeBytes)
                SimpleCache(cacheDir, evictor, dbProvider).also {
                    simpleCache = it
                }
            }
        }
    }

    @Synchronized
    fun createCacheDataSourceFactory(
        context: Context,
        upstreamFactory: DataSource.Factory
    ): CacheDataSource.Factory {
        val cache = getCache(context)
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    @Synchronized
    fun release() {
        try {
            simpleCache?.release()
        } catch (_: Exception) {
        }
        simpleCache = null
        databaseProvider = null
    }
}

/**
 * App YoutubeChunkedDataSourceFactory with the upstream as a REQUIRED
 * caller seam: shared androidMain has no media3 datasource-okhttp and
 * the app trailer HTTP client (app DNS, no call timeout, 15s connect/
 * read, cross-protocol redirects) must not be bound by identity here.
 * The provider is invoked per createDataSource, mirroring the app
 * building a fresh upstream factory each time, so applying
 * [defaultRequestHeaders] never mutates a shared factory.
 *
 * Only activates for googlevideo.com URLs; others pass through.
 */
@UnstableApi
class YoutubeChunkedDataSourceFactory(
    private val upstreamFactoryProvider: () -> HttpDataSource.Factory,
    private val defaultRequestHeaders: Map<String, String> = emptyMap(),
    private val chunkSizeBytes: Long = CastCachePolicy.YOUTUBE_CHUNK_SIZE_BYTES
) : DataSource.Factory {

    override fun createDataSource(): DataSource {
        val upstreamFactory = upstreamFactoryProvider()
        if (defaultRequestHeaders.isNotEmpty()) {
            upstreamFactory.setDefaultRequestProperties(defaultRequestHeaders)
        }
        return YoutubeChunkedDataSource(
            upstreamFactory.createDataSource(), chunkSizeBytes
        )
    }

    private class YoutubeChunkedDataSource(
        private val upstream: HttpDataSource,
        private val chunkSize: Long
    ) : DataSource {

        // App quirk kept: currentUri is never assigned, so getUri is
        // effectively upstream.uri. Do not "fix" silently.
        private var currentUri: Uri? = null
        private var isYouTubeStream = false
        private var totalContentLength = C.LENGTH_UNSET.toLong()
        private var currentChunkStart = 0L
        private var currentChunkEnd = 0L
        private var bytesReadInChunk = 0L
        private var originalDataSpec: DataSpec? = null

        override fun addTransferListener(transferListener: TransferListener) {
            upstream.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val host = dataSpec.uri.host.orEmpty()
            isYouTubeStream = CastCachePolicy.isYouTubeStreamHost(host)

            if (!isYouTubeStream) {
                return upstream.open(dataSpec)
            }

            originalDataSpec = dataSpec
            currentChunkStart = dataSpec.position
            totalContentLength = dataSpec.length

            return openNextChunk()
        }

        private fun openNextChunk(): Long {
            val spec = originalDataSpec
                ?: throw IllegalStateException("Unable to play trailer stream")
            val plan = CastCachePolicy.chunkPlan(
                chunkStart = currentChunkStart,
                remainingLength = totalContentLength,
                chunkSizeBytes = chunkSize
            )
            currentChunkEnd = plan.chunkEnd

            // YouTube's own range query param, not an HTTP Range header.
            val rangedUri = spec.uri.buildUpon()
                .appendQueryParameter("range", plan.rangeValue)
                .build()

            val chunkedSpec = spec.buildUpon()
                .setUri(rangedUri)
                .setPosition(0)
                .setLength(C.LENGTH_UNSET.toLong())
                .build()

            bytesReadInChunk = 0
            upstream.open(chunkedSpec)
            return plan.reportedLength
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (!isYouTubeStream) {
                return upstream.read(buffer, offset, length)
            }

            val bytesRead = upstream.read(buffer, offset, length)
            if (bytesRead == C.RESULT_END_OF_INPUT) {
                val chunkBytesReceived = bytesReadInChunk
                upstream.close()

                return when (val advance = CastCachePolicy.advanceChunk(
                    chunkStart = currentChunkStart,
                    chunkEnd = currentChunkEnd,
                    bytesReadInChunk = chunkBytesReceived,
                    remainingLength = totalContentLength
                )) {
                    CastCachePolicy.ChunkAdvance.EndOfInput ->
                        C.RESULT_END_OF_INPUT
                    is CastCachePolicy.ChunkAdvance.Next -> {
                        currentChunkStart = advance.nextStart
                        totalContentLength = advance.remainingLength
                        try {
                            openNextChunk()
                            upstream.read(buffer, offset, length)
                        } catch (e: Exception) {
                            Log.w(
                                TAG,
                                "Failed to open next chunk at " +
                                    "$currentChunkStart: ${e.message}"
                            )
                            C.RESULT_END_OF_INPUT
                        }
                    }
                }
            }

            bytesReadInChunk += bytesRead
            return bytesRead
        }

        override fun getUri(): Uri? = upstream.uri ?: currentUri

        override fun close() {
            upstream.close()
            currentUri = null
            originalDataSpec = null
        }
    }

    private companion object {
        const val TAG = "YTChunkedDS"
    }
}
