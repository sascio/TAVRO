package com.tavro.core.extractor

import com.tavro.core.model.AudioReleaseType
import com.tavro.core.model.StreamSource
import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpProfiles
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.createAndroidTavroHttp
import kotlinx.coroutines.CancellationException
import com.tavro.core.util.JsUnpacker
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class FilemoonExtractor(
    // Networking Wave 5: TavroHttp seam over the same plain OkHttpClient
    // (connect 10s / read 10s / redirects, deliberately no DohDns/DoH —
    // embed hosts are fetched as-is, exactly as before). Tests inject a
    // fake transport to pin the request shape.
    private val http: TavroHttp = createAndroidTavroHttp(
        TavroHttpProfiles.extractor,
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build(),
    )
) : ExtractorApi {

    override val name: String = "Filemoon"
    override val mainUrl: String = "https://filemoon.sx"
    override val requiresReferer: Boolean = true

    override fun isHostFor(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("filemoon.sx") ||
                lower.contains("filemoon.to") ||
                lower.contains("filemoon.in") ||
                lower.contains("filemoon.top") ||
                lower.contains("filemoon.nl") ||
                lower.contains("moonmov.")
    }

    override suspend fun extract(
        embedUrl: String,
        referer: String?,
        headers: Map<String, String>
    ): List<StreamSource> {
        return try {
            // Same header set and override order as the old Request.Builder
            // chain: User-Agent, then Referer, then caller headers win.
            val requestHeaders = linkedMapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            )
            if (referer != null) {
                requestHeaders["Referer"] = referer
            }
            headers.forEach { (k, v) -> requestHeaders[k] = v }

            val response = http.execute(
                TavroHttpRequest(method = "GET", url = embedUrl, headers = requestHeaders)
            )
            if (!response.isSuccessful) return emptyList()
            // UTF-8 decode (seam bodyText); the old OkHttp body.string()
            // honoured the response charset. Extraction only regex-matches
            // ASCII stream URLs, so a non-UTF-8 embed page cannot change
            // the result — noted as a deliberate Wave 5 delta.
            extractFromHtml(response.bodyText(), embedUrl)
        } catch (e: CancellationException) {
            // The seam is cancellable where OkHttp execute() was not;
            // never fold cancellation into an empty result.
            throw e
        } catch (_: Exception) {
            // Transport failures arrive sanitized (host only) from the
            // seam; embed URLs can carry tokens, so nothing is logged.
            emptyList()
        }
    }

    fun extractFromHtml(html: String, targetUrl: String): List<StreamSource> {
        val scriptSource = if (JsUnpacker.isPacked(html)) {
            JsUnpacker.unpack(html).orEmpty()
        } else {
            html
        }

        val m3u8Url = parseM3u8Url(scriptSource) ?: parseM3u8Url(html) ?: return emptyList()

        return listOf(
            StreamSource(
                url = m3u8Url,
                serverName = "Filemoon",
                resolutionLabel = "Auto",
                quality = "Filemoon (Auto)",
                isM3u8 = true,
                audioTracks = emptyList(),
                releaseType = AudioReleaseType.ORIGINAL,
                headers = mapOf(
                    "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
                    "Referer" to targetUrl,
                    "Origin" to "https://${getHost(targetUrl)}"
                )
            )
        )
    }

    private fun parseM3u8Url(content: String): String? {
        // Pattern 1: {file: "https://...m3u8..."} or file:"..."
        val fileRegex = Regex("""(?:file|sources|src)\s*:\s*["'](https?://[^"']+\.m3u8[^"']*)["']""")
        val fileMatch = fileRegex.find(content)
        if (fileMatch != null) return fileMatch.groupValues[1]

        // Pattern 2: direct quotes around any m3u8 url
        val directM3u8Regex = Regex("""["'](https?://[^"'\s]+\.m3u8[^"'\s]*)["']""")
        val directMatch = directM3u8Regex.find(content)
        if (directMatch != null) return directMatch.groupValues[1]

        return null
    }

    private fun getHost(url: String): String {
        return try {
            java.net.URI(url).host ?: "filemoon.sx"
        } catch (_: Exception) {
            "filemoon.sx"
        }
    }
}
