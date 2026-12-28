package com.tavro.core.util

import java.text.Normalizer

/**
 * Android actual for the diacritic-fold seam: byte-for-byte the shipped
 * `FuzzySearchMatcher.foldDiacritics` body before it moved to commonMain
 * (dedup S0-5) — special-case replacements, then NFD decomposition, then
 * combining-mark stripping. Do not "improve" this to match the iOS fold
 * table (or `SearchRanking`'s `ß`->`ss`) without a separate
 * behaviour-change decision; Android search ranking must not shift in a
 * dedup slice.
 */
private val COMBINING_MARKS_REGEX = Regex("\\p{Mn}+")

internal actual fun foldDiacriticsPlatform(input: String): String {
    val replaced = input
        .replace('ı', 'i')
        .replace('İ', 'I')
        .replace('ø', 'o')
        .replace('Ø', 'O')
        .replace('ł', 'l')
        .replace('Ł', 'L')
        .replace('ß', 's')
    val decomposed = Normalizer.normalize(replaced, Normalizer.Form.NFD)
    return COMBINING_MARKS_REGEX.replace(decomposed, "")
}
