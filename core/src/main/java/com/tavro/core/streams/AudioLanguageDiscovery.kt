package com.tavro.core.streams

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Pre-Playback Audio Language Discovery Engine (3 Tiers).
 *
 * Tier 1 (Zero-IO, 0ms): Parse Unicode flag emojis, scene tokens (DUAL, MULTI, HIN, LAT, TAM, TEL, VOSTFR),
 * and expand DUAL using TMDB original_language.
 * Tier 2 (HLS Master Playlist Probe): Fetch .m3u8 master playlist (<32KB text), parse #EXT-X-MEDIA:TYPE=AUDIO,
 * and cache in-memory for 60s.
 * Tier 3 (Range Probe): For direct progressive MP4/MKV streams, probe Range 0-65535 parsing MKV EBML tracks or MP4 moov/mdhd.
 */
object AudioLanguageDiscovery {

    private val hlsCache = ConcurrentHashMap<String, Pair<Long, List<String>>>()
    private const val HLS_CACHE_TTL_MS = 60_000L

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * Tier 1 (Zero-IO, 0ms): Parses metadata (name, title, description) for language cues.
     * Implementation lives in commonMain (AudioLanguageMetadataParser);
     * this stays as the entry point existing callers already use.
     */
    fun parseAudioLanguagesFromMetadata(
        text: String,
        originalLanguage: String? = null
    ): List<String> =
        AudioLanguageMetadataParser.parseAudioLanguagesFromMetadata(text, originalLanguage)

    /**
     * Tier 2 (HLS Master Playlist Probe): Fetches master playlist (<32KB text) in background,
     * parses #EXT-X-MEDIA:TYPE=AUDIO, and caches for 60s.
     */
    suspend fun probeHlsAudioTracks(
        m3u8Url: String,
        headers: Map<String, String> = emptyMap()
    ): List<String> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cached = hlsCache[m3u8Url]
        if (cached != null && now - cached.first < HLS_CACHE_TTL_MS) {
            return@withContext cached.second
        }

        try {
            val reqBuilder = Request.Builder().url(m3u8Url)
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            val req = reqBuilder.build()

            val response = httpClient.newCall(req).execute()
            if (!response.isSuccessful) {
                response.close()
                return@withContext emptyList()
            }

            val body = response.body ?: return@withContext emptyList()
            val text = body.string()
            if (!text.contains("#EXTM3U")) {
                return@withContext emptyList()
            }

            val languages = linkedSetOf<String>()
            val regex = Regex("""#EXT-X-MEDIA:TYPE=AUDIO.*?LANGUAGE="([^"]+)"""", RegexOption.IGNORE_CASE)
            regex.findAll(text).forEach { match ->
                val rawLang = match.groupValues.getOrNull(1)?.lowercase()?.trim()
                if (!rawLang.isNullOrBlank()) {
                    val norm = AudioLanguageMetadataParser.iso2ToIso3[rawLang] ?: rawLang.uppercase()
                    languages.add(norm)
                }
            }

            val list = languages.toList()
            hlsCache[m3u8Url] = now to list
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Tier 3 (Range Probe): For direct progressive MP4/MKV streams.
     * Executes Range: bytes=0-65535 probe parsing MKV EBML tracks or MP4 moov -> trak -> mdhd.
     * Never probes unresolved torrent magnets or Debrid links.
     */
    suspend fun probeContainerAudioTracks(
        url: String,
        headers: Map<String, String> = emptyMap()
    ): List<String> = withContext(Dispatchers.IO) {
        val urlLower = url.lowercase()
        // Safety guard: Never probe unresolved torrent magnets or Debrid unrestrict links
        if (urlLower.startsWith("magnet:") || urlLower.startsWith("torrent:") ||
            urlLower.contains("real-debrid.com") || urlLower.contains("alldebrid.com") ||
            urlLower.contains("torbox.app") || urlLower.contains("127.0.0.1") || urlLower.contains("localhost")
        ) {
            return@withContext emptyList()
        }

        val isMp4 = urlLower.endsWith(".mp4") || urlLower.contains(".mp4?")
        val isMkv = urlLower.endsWith(".mkv") || urlLower.contains(".mkv?") || urlLower.contains("matroska")
        if (!isMp4 && !isMkv) {
            return@withContext emptyList()
        }

        try {
            val reqBuilder = Request.Builder()
                .url(url)
                .header("Range", "bytes=0-65535")
            headers.forEach { (k, v) -> if (!k.equals("Range", ignoreCase = true)) reqBuilder.header(k, v) }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 206) {
                    val bytes = resp.body?.bytes() ?: return@withContext emptyList()
                    if (isMkv) {
                        return@withContext parseMkvAudioLanguages(bytes)
                    } else if (isMp4) {
                        return@withContext parseMp4AudioLanguages(bytes)
                    }
                }
            }
        } catch (_: Exception) {}

        emptyList()
    }

    private fun parseMkvAudioLanguages(data: ByteArray): List<String> {
        val found = linkedSetOf<String>()
        // Search for Matroska Track Language EBML tag 0x22 0xB5 0x9C
        for (i in 0 until data.size - 6) {
            if (data[i] == 0x22.toByte() && data[i + 1] == 0xB5.toByte() && data[i + 2] == 0x9C.toByte()) {
                val len = data[i + 3].toInt() and 0x7F
                if (len in 2..4 && i + 4 + len <= data.size) {
                    val langStr = String(data, i + 4, len, Charsets.US_ASCII).trim().lowercase()
                    val norm = AudioLanguageMetadataParser.iso2ToIso3[langStr] ?: langStr.uppercase()
                    if (norm.length == 3 && norm.all { it in 'A'..'Z' }) {
                        found.add(norm)
                    }
                }
            }
        }
        return found.toList()
    }

    private fun parseMp4AudioLanguages(data: ByteArray): List<String> {
        val found = linkedSetOf<String>()
        // Search for 'mdhd' box
        for (i in 0 until data.size - 32) {
            if (data[i] == 'm'.code.toByte() && data[i + 1] == 'd'.code.toByte() &&
                data[i + 2] == 'h'.code.toByte() && data[i + 3] == 'd'.code.toByte()
            ) {
                val version = data[i + 4].toInt() and 0xFF
                val langOffset = if (version == 1) i + 28 else i + 20
                if (langOffset + 2 <= data.size) {
                    val b1 = data[langOffset].toInt() and 0xFF
                    val b2 = data[langOffset + 1].toInt() and 0xFF
                    val packed = (b1 shl 8) or b2
                    val c1 = ((packed shr 10) and 0x1F) + 0x60
                    val c2 = ((packed shr 5) and 0x1F) + 0x60
                    val c3 = (packed and 0x1F) + 0x60
                    if (c1 in 'a'.code..'z'.code && c2 in 'a'.code..'z'.code && c3 in 'a'.code..'z'.code) {
                        val langCode = "${c1.toChar()}${c2.toChar()}${c3.toChar()}"
                        val norm = AudioLanguageMetadataParser.iso2ToIso3[langCode] ?: langCode.uppercase()
                        if (norm != "UND") {
                            found.add(norm)
                        }
                    }
                }
            }
        }
        return found.toList()
    }

    /**
     * Formats discovered languages into clean text badge notation:
     * e.g. [ENG · JPN] or [MULTI] or [ENG] • [MULTI]
     */
    fun formatLanguageBadges(languages: List<String>): String? {
        if (languages.isEmpty()) return null
        val distinct = languages.distinct()
        val hasMulti = distinct.contains("MULTI")
        val cleanLangs = distinct.filterNot { it == "MULTI" || it == "DUAL" }

        val parts = mutableListOf<String>()
        if (cleanLangs.isNotEmpty()) {
            parts.add("[${cleanLangs.joinToString(" · ")}]")
        }
        if (hasMulti || (distinct.contains("DUAL") && cleanLangs.isEmpty())) {
            parts.add(if (hasMulti) "[MULTI]" else "[DUAL]")
        }
        return if (parts.isNotEmpty()) parts.joinToString(" • ") else null
    }

    fun buildFullBadge(resolutionLabel: String, languages: List<String>): String {
        val langBadge = formatLanguageBadges(languages)
        return if (langBadge != null) {
            "$resolutionLabel • $langBadge"
        } else {
            resolutionLabel
        }
    }
}
