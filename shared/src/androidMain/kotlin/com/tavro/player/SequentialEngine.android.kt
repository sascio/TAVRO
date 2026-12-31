@file:OptIn(UnstableApi::class)

package com.tavro.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.TsExtractor
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/**
 * Sequential-stream engine, androidMain actuals (sascio, expert DS
 * round30). Port of :app `DynamicClusterSeekMap`,
 * `Sequential/LoopbackMatroskaExtractorsFactory` (+ safe seek maps) and
 * `SequentialStreamDataSource`; every decision delegates to common
 * [SequentialSeekPolicy]/[SequentialStreamPolicy].
 *
 * The download/disk session is NOT in this slice: it arrives through
 * the [SequentialSessionPort] caller seam, so no manager singleton is
 * bound and nothing here starts a download. Pinning and user-agent are
 * REQUIRED seams (bind conscious no-ops only if truly unwanted — a
 * no-op pin loses redirect pinning on cloud streams, see DM report).
 * Unwired: AndroidTavroPlayer does not construct these yet.
 * Compile/device UNVERIFIED — staging, CI gate is the lead's.
 */

/**
 * What the seek maps / data source need from a live sequential
 * session. The next lane implements this over the ported session;
 * until then the app session can adapt to it at the wiring round.
 */
interface SequentialSessionPort {
    val url: String
    val headers: Map<String, String>
    var resolvedUrl: String
    val clusterIndex: MatroskaClusterIndex
    val totalContentLength: Long
    val highWaterMark: Long
    var acceptsRanges: Boolean
    var pendingTargetTimeUs: Long
    val okHttpClient: OkHttpClient

    fun isOffsetAvailable(offset: Long): Boolean
    fun isOffsetBuffered(offset: Long): Boolean

    @Throws(IOException::class, InterruptedException::class)
    fun awaitOffsetOrCluster(requestedOffset: Long): Long

    @Throws(IOException::class, InterruptedException::class)
    fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int

    fun notifySeekClamped(maxAvailableTimeUs: Long, reason: String)
    fun clearSeekClamped()
}

private fun SequentialSessionPort.applyDecision(decision: SequentialSeekDecision): SeekMap.SeekPoints {
    decision.pendingTargetTimeUs?.let { pendingTargetTimeUs = it }
    when (val effect = decision.effect) {
        SequentialSeekEffect.None -> Unit
        SequentialSeekEffect.ClearClamped -> clearSeekClamped()
        is SequentialSeekEffect.NotifyClamped ->
            notifySeekClamped(effect.maxAvailableTimeUs, effect.reason)
    }
    return SeekMap.SeekPoints(SeekPoint(decision.point.timeUs, decision.point.position))
}

class DynamicClusterSeekMap(
    private val durationUs: Long,
    private val session: SequentialSessionPort
) : SeekMap {

    override fun isSeekable(): Boolean = true

    override fun getDurationUs(): Long = durationUs

    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (timeUs <= 0L) {
            return SeekMap.SeekPoints(SeekPoint.START)
        }
        val decision = SequentialSeekPolicy.dynamicSeekPoints(
            timeUs = timeUs,
            durationUs = durationUs,
            index = session.clusterIndex,
            totalContentLength = session.totalContentLength,
            highWaterMark = session.highWaterMark,
            isOffsetAvailable = session::isOffsetAvailable
        )
        return session.applyDecision(decision)
    }
}

class SequentialMatroskaExtractorsFactory(
    private val session: SequentialSessionPort
) : ExtractorsFactory {

    override fun createExtractors(): Array<Extractor> {
        val extractors = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setMatroskaExtractorFlags(MatroskaExtractor.FLAG_DISABLE_SEEK_FOR_CUES)
            .createExtractors()

        return extractors.map { delegate ->
            object : Extractor {
                override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

                override fun init(output: ExtractorOutput) {
                    delegate.init(object : ExtractorOutput {
                        override fun track(id: Int, type: Int): TrackOutput = output.track(id, type)

                        override fun endTracks() = output.endTracks()

                        override fun seekMap(seekMap: SeekMap) {
                            output.seekMap(SafeSeekMap(seekMap, session))
                        }
                    })
                }

                override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int =
                    delegate.read(input, seekPosition)

                override fun seek(position: Long, timeUs: Long) = delegate.seek(position, timeUs)

                override fun release() = delegate.release()
            }
        }.toTypedArray()
    }
}

/** Never returns SeekPoint.START for a non-zero seek. App verbatim. */
class SafeSeekMap(
    private val delegate: SeekMap,
    private val session: SequentialSessionPort
) : SeekMap {

    override fun isSeekable(): Boolean = true

    override fun getDurationUs(): Long =
        SequentialSeekPolicy.safeDurationUs(delegate.durationUs, session.clusterIndex)

    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (timeUs <= 0L) {
            return delegate.getSeekPoints(0L)
        }
        val delegatePoints = delegate.getSeekPoints(timeUs)
        val p1 = delegatePoints.first
        val decision = SequentialSeekPolicy.safeSeekPoints(
            timeUs = timeUs,
            delegateSeekable = delegate.isSeekable,
            delegateFirst = SequentialSeekPoint(p1.timeUs, p1.position),
            durationUs = getDurationUs(),
            index = session.clusterIndex,
            totalContentLength = session.totalContentLength,
            highWaterMark = session.highWaterMark,
            isOffsetAvailable = session::isOffsetAvailable
        )
        if (decision.useDelegate) return delegatePoints
        return session.applyDecision(decision)
    }
}

/**
 * Loopback (127.0.0.1) P2P extraction: MatroskaExtractor parses tail
 * Cues naturally; [LoopbackSafeSeekMap] stops seeks snapping to 00:00
 * when Cues are missing/corrupt. App verbatim.
 */
class LoopbackMatroskaExtractorsFactory(
    private val totalContentLengthProvider: () -> Long,
    private val durationMsProvider: () -> Long
) : ExtractorsFactory {

    override fun createExtractors(): Array<Extractor> {
        val extractors = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS or
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES or
                DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
            )
            .setTsExtractorTimestampSearchBytes(1500 * TsExtractor.TS_PACKET_SIZE)
            .createExtractors()

        return extractors.map { delegate ->
            object : Extractor {
                override fun sniff(input: ExtractorInput): Boolean = delegate.sniff(input)

                override fun init(output: ExtractorOutput) {
                    delegate.init(object : ExtractorOutput {
                        override fun track(id: Int, type: Int): TrackOutput = output.track(id, type)

                        override fun endTracks() = output.endTracks()

                        override fun seekMap(seekMap: SeekMap) {
                            output.seekMap(
                                LoopbackSafeSeekMap(
                                    delegate = seekMap,
                                    totalContentLengthProvider = totalContentLengthProvider,
                                    durationMsProvider = durationMsProvider
                                )
                            )
                        }
                    })
                }

                override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int =
                    delegate.read(input, seekPosition)

                override fun seek(position: Long, timeUs: Long) = delegate.seek(position, timeUs)

                override fun release() = delegate.release()
            }
        }.toTypedArray()
    }
}

class LoopbackSafeSeekMap(
    private val delegate: SeekMap,
    private val totalContentLengthProvider: () -> Long,
    private val durationMsProvider: () -> Long
) : SeekMap {

    override fun isSeekable(): Boolean = true

    override fun getDurationUs(): Long =
        SequentialSeekPolicy.loopbackDurationUs(delegate.durationUs, durationMsProvider())

    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        if (timeUs <= 0L) {
            return delegate.getSeekPoints(0L)
        }
        val delegatePoints = delegate.getSeekPoints(timeUs)
        val p1 = delegatePoints.first
        val decision = SequentialSeekPolicy.loopbackSeekPoints(
            timeUs = timeUs,
            delegateSeekable = delegate.isSeekable,
            delegateFirst = SequentialSeekPoint(p1.timeUs, p1.position),
            durationUs = getDurationUs(),
            totalContentLength = totalContentLengthProvider()
        )
        if (decision.useDelegate) return delegatePoints
        return SeekMap.SeekPoints(SeekPoint(decision.point.timeUs, decision.point.position))
    }
}

/**
 * Reads from the sequential session when buffered; otherwise probes
 * the pinned CDN URL with an HTTP Range request and falls back to
 * bridging. App verbatim except pinning/user-agent arrive via the
 * REQUIRED caller seams instead of a manager singleton / app helper.
 */
class SequentialStreamDataSource(
    private val session: SequentialSessionPort,
    listener: TransferListener? = null,
    private val pinnedUrlResolver: (String) -> String?,
    private val onResolvedUrl: (originalUrl: String, resolvedUrl: String) -> Unit,
    private val userAgentProvider: () -> String
) : BaseDataSource(/* isNetwork = */ true) {

    init {
        listener?.let { addTransferListener(it) }
    }

    private var uri: Uri? = null
    private var readPosition: Long = 0L
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened = false

    private var useRangeRequest: Boolean = false
    private var rangeResponse: Response? = null
    private var rangeInputStream: InputStream? = null

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        this.uri = dataSpec.uri

        val targetOffset = dataSpec.position
        val isAvailableInSession = (targetOffset == 0L) || session.isOffsetBuffered(targetOffset)

        if (isAvailableInSession) {
            useRangeRequest = false
            cleanupRangeStream()
            this.readPosition = awaitSession(targetOffset)
            this.bytesRemaining = SequentialStreamPolicy.bytesRemaining(
                dataSpec.length, session.totalContentLength, readPosition
            )
        } else {
            val targetUrl = pinnedUrlResolver(session.url) ?: session.resolvedUrl
            val reqBuilder = Request.Builder().url(targetUrl)
            session.headers.forEach { (k, v) -> reqBuilder.addHeader(k, v) }
            if (session.headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                reqBuilder.header("User-Agent", userAgentProvider())
            }
            reqBuilder.header(
                "Range",
                SequentialStreamPolicy.rangeHeader(targetOffset, dataSpec.length)
            )

            var rangeOpened = false
            try {
                val response = session.okHttpClient.newCall(reqBuilder.build()).execute()
                if (SequentialStreamPolicy.rangeProbeAccepted(response.code, targetOffset)) {
                    session.acceptsRanges = true
                    val finalUrl = response.request.url.toString()
                    session.resolvedUrl = finalUrl
                    onResolvedUrl(session.url, finalUrl)

                    val body = response.body
                    if (body != null) {
                        this.rangeResponse = response
                        this.rangeInputStream = body.byteStream()
                        this.readPosition = targetOffset
                        this.bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                            dataSpec.length
                        } else {
                            val cl = body.contentLength()
                            if (cl >= 0L) cl else C.LENGTH_UNSET.toLong()
                        }
                        this.useRangeRequest = true
                        rangeOpened = true
                    } else {
                        session.acceptsRanges = false
                        response.close()
                    }
                } else {
                    if (SequentialStreamPolicy.rangeProbeRefused(response.code)) {
                        session.acceptsRanges = false
                    }
                    response.close()
                }
            } catch (_: Exception) {
                session.acceptsRanges = false
            }

            if (!rangeOpened) {
                useRangeRequest = false
                cleanupRangeStream()
                this.readPosition = awaitSession(targetOffset)
                this.bytesRemaining = SequentialStreamPolicy.bytesRemaining(
                    dataSpec.length, session.totalContentLength, readPosition
                )
            }
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    private fun awaitSession(targetOffset: Long): Long = try {
        session.awaitOffsetOrCluster(targetOffset)
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        throw InterruptedIOException("Interrupted while bridging sequential seek")
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }

        val bytesRead = if (useRangeRequest) {
            val stream = rangeInputStream ?: return C.RESULT_END_OF_INPUT
            try {
                val read = stream.read(buffer, offset, toRead)
                if (read == -1) C.RESULT_END_OF_INPUT else read
            } catch (e: InterruptedIOException) {
                Thread.currentThread().interrupt()
                throw e
            } catch (e: IOException) {
                throw e
            }
        } else {
            try {
                session.readAt(readPosition, buffer, offset, toRead)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Read interrupted")
            }
        }

        if (bytesRead == -1 || bytesRead == C.RESULT_END_OF_INPUT) return C.RESULT_END_OF_INPUT

        readPosition += bytesRead
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= bytesRead
        }
        bytesTransferred(bytesRead)
        return bytesRead
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        cleanupRangeStream()
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun cleanupRangeStream() {
        try { rangeInputStream?.close() } catch (_: Throwable) {}
        try { rangeResponse?.close() } catch (_: Throwable) {}
        rangeInputStream = null
        rangeResponse = null
        useRangeRequest = false
    }

    class Factory(
        private val session: SequentialSessionPort,
        private val listener: TransferListener? = null,
        private val pinnedUrlResolver: (String) -> String?,
        private val onResolvedUrl: (originalUrl: String, resolvedUrl: String) -> Unit,
        private val userAgentProvider: () -> String
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = SequentialStreamDataSource(
            session, listener, pinnedUrlResolver, onResolvedUrl, userAgentProvider
        )
    }
}
