package com.tavro.core.util

import java.util.Locale

/**
 * Language code matching for audio/subtitle preference resolution.
 *
 * Handles BCP-47 style codes and regional variants:
 * - exact match: `en-gb` ≈ `en-GB` (case-insensitive, `_` normalized to `-`)
 * - primary-subtag match: preferred `pt-BR` matches candidate `pt`,
 *   preferred `en` matches candidate `en-US`
 * - `und`/blank/null never match anything
 *
 * Deterministic ranking: exact (2) beats primary-subtag (1) beats no match (0).
 */
object LanguageMatching {

    /**
     * Common ISO 639-2/3 three-letter codes → 639-1 two-letter codes, so
     * track metadata like "jpn"/"eng" matches a "ja"/"en" preference.
     */
    private val THREE_TO_TWO = mapOf(
        "eng" to "en", "jpn" to "ja", "kor" to "ko", "spa" to "es",
        "fre" to "fr", "fra" to "fr", "ger" to "de", "deu" to "de",
        "por" to "pt", "ita" to "it", "rus" to "ru", "ara" to "ar",
        "zho" to "zh", "chi" to "zh", "tam" to "ta", "tel" to "te",
        "ben" to "bn", "mar" to "mr", "urd" to "ur", "nld" to "nl",
        "mal" to "ml", "kan" to "kn", "asm" to "as", "ori" to "or",
        "dut" to "nl", "tur" to "tr", "hin" to "hi", "urd" to "ur",
        "swe" to "sv", "dan" to "da", "fin" to "fi", "nor" to "no",
        "pol" to "pl", "ces" to "cs", "tha" to "th", "vie" to "vi",
        "ind" to "id", "heb" to "he", "gre" to "el", "ell" to "el",
    )

    /** Lowercases, trims, normalizes `_` to `-`, canonicalizes 3-letter codes. Null for blank/und. */
    fun normalize(code: String?): String? {
        var trimmed = code?.trim()?.lowercase(Locale.US)?.replace('_', '-') ?: return null
        if (trimmed.isBlank() || trimmed == "und" || trimmed == "unknown") return null
        if (!trimmed.contains('-')) {
            if (trimmed.length == 3) {
                trimmed = THREE_TO_TWO[trimmed] ?: trimmed
            }
        } else {
            // Regional variants of 3-letter codes: "mal-IN" → "ml-IN", so a
            // two-letter preference ("ml") matches ISO 639-2/T tracks with a
            // region suffix (and vice versa).
            val primary = trimmed.substringBefore('-')
            if (primary.length == 3) {
                val mapped = THREE_TO_TWO[primary]
                if (mapped != null) trimmed = mapped + trimmed.substring(primary.length)
            }
        }
        return trimmed
    }

    /** Primary language subtag, e.g. `pt-BR` → `pt`. */
    fun primary(code: String?): String? = normalize(code)?.substringBefore('-')

    /**
     * Match rank of [candidate] against [preferred]:
     * 2 = exact (normalized) match, 1 = primary-subtag match, 0 = no match.
     */
    fun matchRank(preferred: String?, candidate: String?): Int {
        val pref = normalize(preferred) ?: return 0
        val cand = normalize(candidate) ?: return 0
        if (pref == cand) return 2
        val prefPrimary = pref.substringBefore('-')
        val candPrimary = cand.substringBefore('-')
        return if (prefPrimary == candPrimary && prefPrimary.length >= 2) 1 else 0
    }

    /** True when [candidate] matches [preferred] at any rank > 0. */
    fun isMatch(preferred: String?, candidate: String?): Boolean =
        matchRank(preferred, candidate) > 0

    /**
     * Index of the best candidate for [preferred] (exact beats primary;
     * ties keep the earliest occurrence). Returns -1 when nothing matches.
     */
    fun bestIndex(preferred: String?, candidates: List<String?>): Int {
        var bestIdx = -1
        var bestRank = 0
        candidates.forEachIndexed { idx, cand ->
            val rank = matchRank(preferred, cand)
            if (rank > bestRank) {
                bestRank = rank
                bestIdx = idx
            }
        }
        return bestIdx
    }
}
