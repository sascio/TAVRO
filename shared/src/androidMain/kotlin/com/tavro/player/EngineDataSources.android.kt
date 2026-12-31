@file:OptIn(UnstableApi::class)

package com.tavro.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifest
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.upstream.ParsingLoadable
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.TreeMap

/**
 * Android engine data-source lane (sascio, expert DM round29) — port of
 * :app's live Media3 chain (PlayerViewModel.buildMediaSource order):
 *
 *   upstream HTTP (caller-resolved) -> [ResponseHeaderOverridingDataSource]
 *   -> DefaultDataSource -> HLS: [DisguisedHlsDataSource] wrap /
 *   DASH: [SanitizingDashManifestParser]
 *
 * All decisions delegate to common [EngineDataSourcePolicy] (verbatim
 * app logic, unit-pinned in commonTest). Media3 types stay in
 * androidMain. Caller-resolved seams, all REQUIRED so wiring cannot
 * silently drop behaviour:
 *  - upstream HTTP factory (OkHttp data source is not a :shared dep;
 *    null in the assembly = DefaultHttpDataSource with headers here)
 *  - sequential-stream URL pinning ([pinnedUrlResolver] /
 *    [onResolvedUrl]) — the sequential engine itself is a later lane;
 *    bind conscious no-ops only if pinning is truly not wanted.
 *
 * NOT in this batch (later lanes, census in REPORT): sequential package,
 * SeekableExtractorsFactory, cache manager, AudioDsp, Cast,
 * YoutubeChunked. No quality/height cap is applied anywhere here.
 * Unwired: AndroidTavroPlayer still builds its plain factory; the
 * wiring round swaps it for [EngineDataSourceAssembly].
 * Compile/device UNVERIFIED — staging, CI gate is the lead's.
 */

/**
 * Response-header overrides + MIME normalisation + DASH manifest
 * sanitize intercept. App verbatim except pinning, which arrives via
 * the REQUIRED caller seams instead of a sequential-engine singleton.
 */
class ResponseHeaderOverridingDataSource(
    private val upstream: DataSource,
    private val overriddenHeaders: Map<String, String> = emptyMap(),
    private val pinnedUrlResolver: (String) -> String?,
    private val onResolvedUrl: (originalUrl: String, resolvedUrl: String) -> Unit,
) : DataSource {

    private var currentDataSpec: DataSpec? = null
    private var interceptedStream: InputStream? = null
    private var cachedUpstreamUri: Uri? = null
    private var cachedUpstreamHeaders: Map<String, List<String>> = emptyMap()

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val originalUriStr = dataSpec.uri.toString()
        val pinnedUrl = pinnedUrlResolver(originalUriStr)
        val effectiveDataSpec = if (pinnedUrl != null && pinnedUrl != originalUriStr) {
            dataSpec.buildUpon().setUri(Uri.parse(pinnedUrl)).build()
        } else {
            dataSpec
        }

        currentDataSpec = effectiveDataSpec
        interceptedStream = null
        cachedUpstreamUri = null
        cachedUpstreamHeaders = emptyMap()

        val uriStr = effectiveDataSpec.uri.toString()
        val path = effectiveDataSpec.uri.path ?: ""
        val isDashManifestRequest = EngineDataSourcePolicy.isDashManifestRequest(uriStr, path)

        val openResult = if (isDashManifestRequest) {
            upstream.open(effectiveDataSpec)
            cachedUpstreamUri = upstream.uri ?: effectiveDataSpec.uri
            cachedUpstreamHeaders = upstream.responseHeaders
            val bytes = try {
                val buffer = ByteArrayOutputStream()
                val temp = ByteArray(8192)
                var bytesRead: Int
                while (upstream.read(temp, 0, temp.size).also { bytesRead = it } != -1) {
                    buffer.write(temp, 0, bytesRead)
                }
                buffer.toByteArray()
            } finally {
                upstream.close()
            }

            val text = String(bytes, Charsets.UTF_8)
            if (EngineDataSourcePolicy.looksLikeDashManifest(text)) {
                val sanitizedBytes = EngineDataSourcePolicy.sanitizeDashManifest(text)
                    .toByteArray(Charsets.UTF_8)
                interceptedStream = ByteArrayInputStream(sanitizedBytes)
                sanitizedBytes.size.toLong()
            } else {
                interceptedStream = ByteArrayInputStream(bytes)
                bytes.size.toLong()
            }
        } else {
            upstream.open(effectiveDataSpec)
        }

        val resolvedUri = (upstream.uri ?: cachedUpstreamUri)?.toString()
        if (!resolvedUri.isNullOrBlank() && resolvedUri != originalUriStr) {
            onResolvedUrl(originalUriStr, resolvedUri)
        }

        return openResult
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val stream = interceptedStream
        if (stream != null) {
            val readBytes = stream.read(buffer, offset, length)
            return if (readBytes == 0) -1 else readBytes
        }
        return upstream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = upstream.uri ?: cachedUpstreamUri ?: currentDataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> {
        val originalHeaders = upstream.responseHeaders.ifEmpty { cachedUpstreamHeaders }
        val headers = TreeMap<String, List<String>>(String.CASE_INSENSITIVE_ORDER)
        headers.putAll(originalHeaders)

        // 1. Explicitly configured response header overrides first —
        //    the MIME decision below reads the effective Content-Type.
        for ((key, value) in overriddenHeaders) {
            headers[key] = listOf(value)
        }

        // 2. MIME inference/normalisation (common policy, app verbatim).
        val uri = currentDataSpec?.uri ?: upstream.uri
        val decision = EngineDataSourcePolicy.responseHeaderContentType(
            url = uri?.toString() ?: "",
            path = uri?.path ?: "",
            rawContentType = headers["Content-Type"]?.firstOrNull() ?: "",
        )
        when (decision) {
            ContentTypeDecision.Keep -> Unit
            ContentTypeDecision.Remove -> headers.remove("Content-Type")
            is ContentTypeDecision.Replace -> headers["Content-Type"] = listOf(decision.mimeType)
        }
        return headers
    }

    override fun close() {
        try {
            interceptedStream?.close()
        } catch (_: Throwable) {
        }
        interceptedStream = null
        currentDataSpec = null
        cachedUpstreamUri = null
        cachedUpstreamHeaders = emptyMap()
        upstream.close()
    }

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        private val overriddenHeaders: Map<String, String> = emptyMap(),
        private val pinnedUrlResolver: (String) -> String?,
        private val onResolvedUrl: (originalUrl: String, resolvedUrl: String) -> Unit,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ResponseHeaderOverridingDataSource(
                upstream = upstreamFactory.createDataSource(),
                overriddenHeaders = overriddenHeaders,
                pinnedUrlResolver = pinnedUrlResolver,
                onResolvedUrl = onResolvedUrl,
            )
    }
}

/**
 * Disguised HLS segments: decoy-prefix strip before the TS sync byte,
 * master-playlist token query/header inheritance with one 401/403
 * retry, disguised Content-Type presented as MPEG-TS. App verbatim;
 * decisions delegate to [EngineDataSourcePolicy].
 */
class DisguisedHlsDataSource(
    private val upstream: DataSource,
    private val factory: Factory? = null,
    initialMasterQuery: String? = null,
    initialMasterHeaders: Map<String, String> = emptyMap(),
) : DataSource {

    var masterQuery: String? = initialMasterQuery
    var masterHeaders: Map<String, String> = initialMasterHeaders

    private var currentDataSpec: DataSpec? = null
    private var headerInspected = false
    private var prefixBuffer: ByteArray? = null
    private var prefixOffset = 0
    private var prefixLimit = 0

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        currentDataSpec = dataSpec
        headerInspected = false
        prefixBuffer = null
        prefixOffset = 0
        prefixLimit = 0

        val uri = dataSpec.uri
        val isPlaylist = EngineDataSourcePolicy.isHlsPlaylist(
            url = uri.toString(),
            path = uri.path ?: "",
        )
        val currentEncodedQuery = uri.encodedQuery
        if (isPlaylist && !currentEncodedQuery.isNullOrBlank()) {
            val existingShared = factory?.sharedMasterQuery ?: this.masterQuery
            if (EngineDataSourcePolicy.shouldAdoptMasterQuery(existingShared, currentEncodedQuery)) {
                factory?.sharedMasterQuery = currentEncodedQuery
                this.masterQuery = currentEncodedQuery
            }
            if (dataSpec.httpRequestHeaders.isNotEmpty()) {
                val existingHeaders = factory?.sharedMasterHeaders ?: this.masterHeaders
                if (existingHeaders.isEmpty() || !existingShared.isNullOrBlank()) {
                    factory?.sharedMasterHeaders = dataSpec.httpRequestHeaders
                    this.masterHeaders = dataSpec.httpRequestHeaders
                }
            }
        }

        val openResult = try {
            upstream.open(dataSpec)
        } catch (e: Throwable) {
            val queryToInherit = factory?.sharedMasterQuery ?: this.masterQuery
            val headersToInherit = factory?.sharedMasterHeaders ?: this.masterHeaders
            if (isHttp403(e) && !queryToInherit.isNullOrBlank()) {
                try {
                    upstream.close()
                } catch (_: Throwable) {
                }
                val combinedQuery = EngineDataSourcePolicy.appendQueryParameters(
                    targetEncodedQuery = dataSpec.uri.encodedQuery,
                    masterQuery = queryToInherit,
                )
                if (combinedQuery != null) {
                    val retriedUri = dataSpec.uri.buildUpon().encodedQuery(combinedQuery).build()
                    val mergedHeaders = EngineDataSourcePolicy.mergeHeadersCaseInsensitive(
                        base = headersToInherit,
                        overrides = dataSpec.httpRequestHeaders,
                    )
                    val retryDataSpec = dataSpec.buildUpon()
                        .setUri(retriedUri)
                        .setHttpRequestHeaders(mergedHeaders)
                        .build()
                    currentDataSpec = retryDataSpec
                    upstream.open(retryDataSpec)
                } else {
                    throw e
                }
            } else {
                throw e
            }
        }

        // Master playlist redirected to a CDN URL with query tokens:
        // record the resolved query for segment inheritance.
        val resolvedUri = upstream.uri
        if (isPlaylist && resolvedUri != null && !resolvedUri.encodedQuery.isNullOrBlank()) {
            val resEncodedQuery = resolvedUri.encodedQuery
            val existingShared = factory?.sharedMasterQuery ?: this.masterQuery
            if (EngineDataSourcePolicy.shouldAdoptMasterQuery(existingShared, resEncodedQuery)) {
                factory?.sharedMasterQuery = resEncodedQuery
                this.masterQuery = resEncodedQuery
            }
        }

        return openResult
    }

    private fun isHttp403(throwable: Throwable): Boolean {
        var current: Throwable? = throwable
        while (current != null) {
            if (current is HttpDataSource.InvalidResponseCodeException) {
                if (current.responseCode == 403 || current.responseCode == 401) return true
            }
            val msg = current.message?.lowercase() ?: ""
            if (msg.contains("403") || msg.contains("forbidden") || msg.contains("response code: 403") ||
                msg.contains("401") || msg.contains("unauthorized") || msg.contains("response code: 401")
            ) {
                return true
            }
            current = current.cause
        }
        return false
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!headerInspected) {
            headerInspected = true
            val uri = currentDataSpec?.uri ?: upstream.uri
            val uriStr = uri?.toString()?.lowercase() ?: ""
            val path = uri?.path?.lowercase() ?: ""
            val isExplicitFmp4 = path.endsWith(".m4s") || path.endsWith(".mp4") ||
                uriStr.contains(".m4s?") || uriStr.contains(".mp4?")

            val probeBuf = ByteArray(2048)
            val bytesRead = upstream.read(probeBuf, 0, probeBuf.size)
            if (bytesRead > 0) {
                prefixBuffer = probeBuf
                prefixOffset = EngineDataSourcePolicy.tsSyncOffset(
                    probe = probeBuf,
                    bytesRead = bytesRead,
                    isExplicitFmp4 = isExplicitFmp4,
                )
                prefixLimit = bytesRead
            }
        }

        val pBuf = prefixBuffer
        if (pBuf != null && prefixOffset < prefixLimit) {
            val available = prefixLimit - prefixOffset
            val bytesToCopy = minOf(length, available)
            System.arraycopy(pBuf, prefixOffset, buffer, offset, bytesToCopy)
            prefixOffset += bytesToCopy
            if (prefixOffset >= prefixLimit) {
                prefixBuffer = null
            }
            return bytesToCopy
        }

        return upstream.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = upstream.uri ?: currentDataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> {
        val headers = TreeMap<String, List<String>>(String.CASE_INSENSITIVE_ORDER)
        headers.putAll(upstream.responseHeaders)

        val uri = currentDataSpec?.uri ?: upstream.uri
        val decision = EngineDataSourcePolicy.disguisedHlsContentType(
            url = uri?.toString() ?: "",
            path = uri?.path ?: "",
            rawContentType = headers["Content-Type"]?.firstOrNull() ?: "",
        )
        if (decision is ContentTypeDecision.Replace) {
            headers["Content-Type"] = listOf(decision.mimeType)
        }
        return headers
    }

    override fun close() {
        prefixBuffer = null
        currentDataSpec = null
        upstream.close()
    }

    class Factory(
        private val upstreamFactory: DataSource.Factory,
        initialMasterUrl: String? = null,
        initialMasterHeaders: Map<String, String> = emptyMap(),
    ) : DataSource.Factory {
        @Volatile
        var sharedMasterQuery: String? =
            initialMasterUrl?.let { try { Uri.parse(it).encodedQuery } catch (_: Throwable) { null } }

        @Volatile
        var sharedMasterHeaders: Map<String, String> = initialMasterHeaders

        override fun createDataSource(): DataSource =
            DisguisedHlsDataSource(
                upstream = upstreamFactory.createDataSource(),
                factory = this,
                initialMasterQuery = sharedMasterQuery,
                initialMasterHeaders = sharedMasterHeaders,
            )
    }
}

/**
 * DASH manifest parser that sanitizes unescaped ampersands / hev1
 * before Media3 parses (app verbatim; transform in common policy).
 * Note the app also sanitizes in the data-source intercept above —
 * both layers kept, exactly as shipped.
 */
class SanitizingDashManifestParser(
    delegate: ParsingLoadable.Parser<DashManifest>? = null,
) : ParsingLoadable.Parser<DashManifest> {
    private val delegate: ParsingLoadable.Parser<DashManifest> by lazy {
        delegate ?: DashManifestParser()
    }

    override fun parse(uri: Uri, inputStream: InputStream): DashManifest {
        val rawXml = inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        val sanitizedXml = EngineDataSourcePolicy.sanitizeDashManifest(rawXml)
        val sanitizedStream = ByteArrayInputStream(sanitizedXml.toByteArray(StandardCharsets.UTF_8))
        return delegate.parse(uri, sanitizedStream)
    }
}

/**
 * Assembly mirroring PlayerViewModel.buildMediaSource's data-source
 * order for a [PlaybackRequest]. Caller-resolved seams REQUIRED:
 * [upstreamHttpFactoryProvider] receives the request headers and may
 * return the app's OkHttp-backed factory (null = plain
 * DefaultHttpDataSource with headers + cross-protocol redirects,
 * matching AndroidTavroPlayer today); pinning seams as above.
 * Local files bypass the HTTP chain exactly as in :app.
 */
object EngineDataSourceAssembly {

    fun dataSourceFactory(
        context: Context,
        request: PlaybackRequest,
        upstreamHttpFactoryProvider: ((Map<String, String>) -> DataSource.Factory)?,
        pinnedUrlResolver: (String) -> String?,
        onResolvedUrl: (originalUrl: String, resolvedUrl: String) -> Unit,
    ): DataSource.Factory {
        if (request.isLocalFile) return DefaultDataSource.Factory(context)
        val upstreamFactory = upstreamHttpFactoryProvider?.invoke(request.headers)
            ?: DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .also { http ->
                    if (request.headers.isNotEmpty()) {
                        http.setDefaultRequestProperties(request.headers)
                    }
                }
        val overridingFactory = ResponseHeaderOverridingDataSource.Factory(
            upstreamFactory = upstreamFactory,
            overriddenHeaders = request.responseHeaders,
            pinnedUrlResolver = pinnedUrlResolver,
            onResolvedUrl = onResolvedUrl,
        )
        return DefaultDataSource.Factory(context, overridingFactory)
    }

    /** HLS media-source factory with the disguised-segment wrap (:app order). */
    fun hlsMediaSourceFactory(
        dataSourceFactory: DataSource.Factory,
        request: PlaybackRequest,
    ): HlsMediaSource.Factory =
        HlsMediaSource.Factory(
            DisguisedHlsDataSource.Factory(dataSourceFactory, request.url, request.headers),
        )

    /** DASH media-source factory with the sanitizing manifest parser (:app order). */
    fun dashMediaSourceFactory(
        dataSourceFactory: DataSource.Factory,
    ): DashMediaSource.Factory =
        DashMediaSource.Factory(dataSourceFactory)
            .setManifestParser(SanitizingDashManifestParser())
}
