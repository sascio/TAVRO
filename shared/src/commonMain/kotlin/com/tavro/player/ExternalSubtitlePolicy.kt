// Expert EG round32 (sascio): pure decisions from app ExternalSubtitleEngine.kt
// (429L). cleanSearchTitle/iso6392ToBcp47/bcp47ToLanguageName verbatim
// (lines 323-428); curation, fallback gating, request-shape builders extracted
// verbatim from searchSubtitles/queryInstalledSubtitleAddons/resolveImdbId/
// queryOpenSubtitlesRest. No platform type, no singleton, no secret: HTTP,
// addon registry, TMDB and SubDL stay REQUIRED caller seams in the android
// actual. Note: cleanSearchTitle strips release-tag tokens from a search
// title only; it is not a rendition/quality cap and applies none.
// Unwired, compile UNVERIFIED (CI gate lead).
package com.tavro.player

import com.tavro.core.model.SubtitleTrack
import com.tavro.ui.player.PlaybackLanguageOptions

object ExternalSubtitlePolicy {

    /** App: blank/off/auto preferred language falls back to English. */
    fun normalizePreferredLanguage(preferredLanguage: String): String =
        preferredLanguage.trim().lowercase()
            .takeIf { it.isNotBlank() && it != "off" && it != "auto" } ?: "en"

    /** App: OpenSubtitles REST and SubDL fallbacks run only below 2 results. */
    fun needsFallback(currentResultCount: Int): Boolean = currentResultCount < 2

    fun targetType(season: Int?, episode: Int?): String =
        if (season != null && episode != null) "series" else "movie"

    fun targetId(imdbId: String, season: Int?, episode: Int?): String =
        if (season != null && episode != null) "$imdbId:$season:$episode" else imdbId

    /**
     * Addon extra path segment, app-verbatim. [encodeFilename] is the caller
     * seam for platform URL encoding; a throwing encoder drops the filename
     * part exactly as the app try/catch does.
     */
    fun extraPathSegment(
        videoHash: String?,
        videoSize: Long?,
        filename: String?,
        encodeFilename: (String) -> String
    ): String? {
        val extraParts = mutableListOf<String>()
        if (!videoHash.isNullOrBlank()) extraParts.add("videoHash=$videoHash")
        if (videoSize != null && videoSize > 0) extraParts.add("videoSize=$videoSize")
        if (!filename.isNullOrBlank()) {
            try {
                extraParts.add("filename=${encodeFilename(filename)}")
            } catch (_: Exception) {
            }
        }
        return if (extraParts.isNotEmpty()) extraParts.joinToString("&") else null
    }

    /** Direct IMDb id: explicit tt-id wins, else first tt-id inside the title. */
    fun directImdbId(title: String, imdbId: String?): String? =
        imdbId?.trim()?.takeIf { it.startsWith("tt") }
            ?: Regex("""tt\d+""").find(title)?.value

    fun cinemetaSearchUrl(cleanTitle: String, season: Int?, episode: Int?, encodeQuery: (String) -> String): String {
        val cat = if (season != null && episode != null) "series" else "movie"
        return "https://v3-cinemeta.strem.io/catalog/$cat/top/search=${encodeQuery(cleanTitle)}.json"
    }

    /** OpenSubtitles REST path, app-verbatim; [encodedQuery] is caller-encoded. */
    fun openSubtitlesPath(
        encodedQuery: String,
        season: Int?,
        episode: Int?,
        year: Int?,
        imdbId: String?
    ): String {
        val cleanImdb = imdbId?.replace("tt", "")?.trim()
            ?.takeIf { it.isNotBlank() && it.all { c -> c.isDigit() } }
        return when {
            cleanImdb != null && season != null && episode != null ->
                "imdbid-$cleanImdb/season-$season/episode-$episode/sublanguageid-all"
            cleanImdb != null ->
                "imdbid-$cleanImdb/sublanguageid-all"
            season != null && episode != null ->
                "query-$encodedQuery/season-$season/episode-$episode/sublanguageid-all"
            year != null ->
                "query-$encodedQuery/year-$year/sublanguageid-all"
            else ->
                "query-$encodedQuery/sublanguageid-all"
        }
    }

    /** Addon subtitle admission: http(s) URL only, app-verbatim. */
    fun isAdmissibleAddonSubtitleUrl(url: String): Boolean =
        url.isNotBlank() && (url.startsWith("http://") || url.startsWith("https://"))

    /** First non-blank of lang/language/languageCode/locale, else "eng". */
    fun pickRawLanguage(fields: List<String?>): String =
        fields.firstNotNullOfOrNull { it?.takeIf { s -> s.isNotBlank() } } ?: "eng"

    /**
     * Per-source cap: at most 2 tracks per language, second labelled
     * "(Alt)". Input is (url, languageName) in source order; app applies
     * this inside each addon response and the OpenSubtitles response.
     */
    fun capPerLanguage(candidates: List<Pair<String, String>>): List<SubtitleTrack> {
        val tracks = mutableListOf<SubtitleTrack>()
        val langCounts = mutableMapOf<String, Int>()
        for ((url, language) in candidates) {
            // commonMain: Map.getOrDefault is JVM-only; index + elvis is exact here (non-null Int values).
            val count = langCounts[language.lowercase()] ?: 0
            if (count < 2) {
                langCounts[language.lowercase()] = count + 1
                val label = if (count == 0) language else "$language (Alt)"
                tracks.add(SubtitleTrack(url = url, language = label))
            }
        }
        return tracks
    }

    /**
     * Final curation, app-verbatim: dedupe by URL, strip existing "(Alt)",
     * cap 2 per language with "(Alt)" relabel, sort preferred language
     * first, then English, then language name.
     */
    fun curate(results: List<SubtitleTrack>, normalizedPreferred: String): List<SubtitleTrack> {
        val finalTracks = mutableListOf<SubtitleTrack>()
        val langCounts = mutableMapOf<String, Int>()
        for (track in results.distinctBy { it.url }) {
            val baseLang = track.language
                .replace(Regex("""\s*\(Alt\)""", RegexOption.IGNORE_CASE), "").trim()
            val key = baseLang.lowercase()
            val count = langCounts[key] ?: 0
            if (count < 2) {
                langCounts[key] = count + 1
                val label = if (count == 0) baseLang else "$baseLang (Alt)"
                finalTracks.add(track.copy(language = label))
            }
        }
        return finalTracks.sortedWith(
            compareByDescending<SubtitleTrack> {
                PlaybackLanguageOptions.matchesLanguage(it.language, normalizedPreferred)
            }.thenByDescending {
                it.language.contains("english", ignoreCase = true)
            }.thenBy { it.language }
        )
    }

    fun cleanSearchTitle(raw: String): String {
        var s = raw.replace(Regex("(?i)\\(.*?\\)|\\[.*?\\]"), " ")
        s = s.replace(Regex("""(?i)\b(?:4k|2160p|1080p|720p|480p|uhd|fhd|hd|bluray|blu-ray|web-dl|webrip|brrip|dvdrip|hdtv|remux|hevc|x265|x264|avc|10bit|hdr|dovi|sdr|aac|atmos|ddp|truehd|multi|dual\s*audio|hindi|english|season\s*\d+|s\d+e\d+|series)\b"""), " ")
        s = s.replace(Regex("[^a-zA-Z0-9 ]"), " ")
        return s.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Maps ISO 639-2 three-letter language codes to standard BCP-47 two-letter codes.
     */
    fun iso6392ToBcp47(code: String): String {
        val clean = code.lowercase().trim().replace('_', '-')
        return when (clean) {
            "eng", "en" -> "en"
            "spa", "es" -> "es"
            "spl", "es-419", "es-la", "es-lat" -> "es-419"
            "fre", "fra", "fr" -> "fr"
            "ger", "deu", "de" -> "de"
            "ita", "it" -> "it"
            "por", "pt" -> "pt"
            "pob", "pt-br", "pt_br" -> "pt-br"
            "rus", "ru" -> "ru"
            "ara", "ar" -> "ar"
            "hin", "hi" -> "hi"
            "chi", "zho", "zh" -> "zh"
            "zht", "zh-tw" -> "zh-tw"
            "zhs", "zh-cn" -> "zh-cn"
            "jpn", "ja" -> "ja"
            "kor", "ko" -> "ko"
            "tur", "tr" -> "tr"
            "ind", "id" -> "id"
            "vie", "vi" -> "vi"
            "pol", "pl" -> "pl"
            "dut", "nld", "nl" -> "nl"
            "swe", "sv" -> "sv"
            "dan", "da" -> "da"
            "fin", "fi" -> "fi"
            "nor", "no" -> "no"
            "ell", "gre", "el" -> "el"
            "heb", "he" -> "he"
            "tha", "th" -> "th"
            "ces", "cze", "cs" -> "cs"
            "hun", "hu" -> "hu"
            "ron", "rum", "ro" -> "ro"
            "ukr", "uk" -> "uk"
            "tam", "ta" -> "ta"
            "tel", "te" -> "te"
            "kan", "kn" -> "kn"
            "mal", "ml" -> "ml"
            "mar", "mr" -> "mr"
            "ben", "bn" -> "bn"
            "urd", "ur" -> "ur"
            "fas", "per", "fa" -> "fa"
            else -> if (clean.length == 2 || clean.contains("-")) clean else clean.take(2)
        }
    }

    /**
     * Converts BCP-47 or ISO code to friendly English language display name.
     */
    fun bcp47ToLanguageName(code: String): String {
        val bcp47 = iso6392ToBcp47(code)
        return when (bcp47) {
            "en" -> "English"
            "es" -> "Spanish"
            "es-419" -> "Spanish (Latin America)"
            "fr" -> "French"
            "de" -> "German"
            "it" -> "Italian"
            "pt" -> "Portuguese"
            "pt-br" -> "Portuguese (BR)"
            "ru" -> "Russian"
            "ar" -> "Arabic"
            "hi" -> "Hindi"
            "zh" -> "Chinese"
            "zh-tw" -> "Chinese (Traditional)"
            "zh-cn" -> "Chinese (Simplified)"
            "ja" -> "Japanese"
            "ko" -> "Korean"
            "tr" -> "Turkish"
            "id" -> "Indonesian"
            "vi" -> "Vietnamese"
            "pl" -> "Polish"
            "nl" -> "Dutch"
            "sv" -> "Swedish"
            "da" -> "Danish"
            "fi" -> "Finnish"
            "no" -> "Norwegian"
            "el" -> "Greek"
            "he" -> "Hebrew"
            "th" -> "Thai"
            "cs" -> "Czech"
            "hu" -> "Hungarian"
            "ro" -> "Romanian"
            "uk" -> "Ukrainian"
            "ta" -> "Tamil"
            "te" -> "Telugu"
            "kn" -> "Kannada"
            "ml" -> "Malayalam"
            "mr" -> "Marathi"
            "bn" -> "Bengali"
            "ur" -> "Urdu"
            "fa" -> "Persian"
            else -> code.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
    }
}
