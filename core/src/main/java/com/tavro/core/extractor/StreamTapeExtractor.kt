package com.tavro.core.extractor

import com.tavro.core.model.AudioReleaseType
import com.tavro.core.model.StreamSource
import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpProfiles
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.createAndroidTavroHttp
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class StreamTapeExtractor(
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

    override val name: String = "StreamTape"
    override val mainUrl: String = "https://streamtape.com"
    override val requiresReferer: Boolean = true

    override fun isHostFor(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("streamtape.com") ||
                lower.contains("streamtape.to") ||
                lower.contains("streamtape.net") ||
                lower.contains("streamta.pe") ||
                lower.contains("streamtape.xyz")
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
        val streamUrl = parseStreamUrl(html) ?: return emptyList()

        return listOf(
            StreamSource(
                url = streamUrl,
                serverName = "StreamTape",
                resolutionLabel = "1080p",
                quality = "StreamTape (1080p)",
                isM3u8 = streamUrl.contains(".m3u8", ignoreCase = true),
                audioTracks = emptyList(),
                releaseType = AudioReleaseType.ORIGINAL,
                headers = mapOf(
                    "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
                    "Referer" to targetUrl
                )
            )
        )
    }

    private fun parseStreamUrl(html: String): String? {
        // Pattern 1: document.getElementById('robotlink').innerHTML = '...' + ('...').substring(...)
        val innerHtmlRegex = Regex(
            """document\.getElementById\(['"](?:robotlink|videolink|cairo)['"]\)\.innerHTML\s*=\s*(['"][^;]+);"""
        )
        val match = innerHtmlRegex.find(html)
        if (match != null) {
            val expr = match.groupValues[1]
            val resolved = evaluateConcatenation(expr)
            if (resolved.isNotBlank()) {
                return normalizeUrl(resolved)
            }
        }

        // Pattern 2: direct token & id pattern /get_video?id=...&token=...
        val directVideoRegex = Regex("""['"](//[^'"]*streamtape\.com/get_video\?[^'"]+)['"]""")
        val directMatch = directVideoRegex.find(html)
        if (directMatch != null) {
            return normalizeUrl(directMatch.groupValues[1])
        }

        // Pattern 3: <video id="video-stream" src="...">
        val videoTagRegex = Regex("""<video[^>]+src=["']([^"']+)["']""")
        val videoMatch = videoTagRegex.find(html)
        if (videoMatch != null) {
            return normalizeUrl(videoMatch.groupValues[1])
        }

        return null
    }

    private fun evaluateConcatenation(expr: String): String {
        val sb = StringBuilder()
        // Match string literals and possible (optional closing parenthesis) .substring(N) calls
        val tokenRegex = Regex("""['"]([^'"]*)['"](?:\s*\))?\s*(?:\.substring\((\d+)\))?""")
        for (m in tokenRegex.findAll(expr)) {
            val text = m.groupValues[1]
            val subStart = m.groupValues[2].toIntOrNull()
            if (subStart != null && subStart in 0..text.length) {
                sb.append(text.substring(subStart))
            } else {
                sb.append(text)
            }
        }
        return sb.toString()
    }

    private fun normalizeUrl(url: String): String {
        return when {
            url.startsWith("//") -> "https:$url"
            !url.startsWith("http") -> "https://$url"
            else -> url
        }
    }
}
