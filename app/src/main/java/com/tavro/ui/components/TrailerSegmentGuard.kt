package com.tavro.ui.components

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.tavro.core.security.LocalNetworkAccessSettings
import com.tavro.core.security.PrivateHostPolicy
import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Trailer segment policy (SSRF/LAN block, MEDIUM-2).
 *
 * The initial trailer URL is already validated as public HTTPS, but a
 * manifest (.m3u8/.mpd) or a redirect could point segments at a LAN
 * host over cleartext. Every trailer data-source open therefore
 * re-checks scheme + host, and [trailerSegmentGuardInterceptor] checks
 * every OkHttp hop (redirects included) on the clients that follow
 * them internally. The owner local-network opt-in lifts both.
 */
@UnstableApi
class TrailerSegmentGuardDataSourceFactory(
    private val upstream: DataSource.Factory,
) : DataSource.Factory {
    override fun createDataSource(): DataSource =
        TrailerSegmentGuardDataSource(upstream.createDataSource())

    private class TrailerSegmentGuardDataSource(
        private val upstream: DataSource,
    ) : DataSource {
        override fun addTransferListener(transferListener: TransferListener) =
            upstream.addTransferListener(transferListener)

        override fun open(dataSpec: DataSpec): Long {
            checkTrailerSegmentUrl(dataSpec.uri.toString())
            return upstream.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            upstream.read(buffer, offset, length)

        override fun getUri(): Uri? = upstream.uri

        override fun getResponseHeaders(): Map<String, List<String>> =
            upstream.responseHeaders

        override fun close() = upstream.close()
    }
}

/** Throws [IOException] when a trailer request must not leave the device. */
fun checkTrailerSegmentUrl(url: String) {
    if (LocalNetworkAccessSettings.isAllowed()) return
    val scheme = url.substringBefore("://", "").lowercase()
    if (scheme != "https" || PrivateHostPolicy.isBlockedUrl(url, allowLocalNetwork = false)) {
        throw IOException("Blocked trailer segment URL (local/private or cleartext)")
    }
}

/**
 * Network interceptor for trailer OkHttp clients: runs on every hop,
 * so a public manifest host redirecting a segment into the LAN (or
 * down to cleartext) is stopped before the request is sent.
 */
val trailerSegmentGuardInterceptor = Interceptor { chain ->
    checkTrailerSegmentUrl(chain.request().url.toString())
    val response: Response = chain.proceed(chain.request())
    response
}
