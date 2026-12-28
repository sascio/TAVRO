package com.tavro.core.util

/**
 * Shared typo-tolerant, space-insensitive, diacritic-folding search matcher used by both
 * local 0ms catalog matching and online search result ranking.
 */
object FuzzySearchMatcher {


    /**
     * Folds accents/diacritics (e.g. "Eşref" -> "esref", "Amélie" -> "amelie"),
     * replaces punctuation with spaces, and collapses whitespace.
     */
    fun normalize(input: String): String {
        if (input.isBlank()) return ""
        val folded = foldDiacritics(input).lowercase()
        return folded
            .map { if (it.isLetterOrDigit() || it.isWhitespace()) it else ' ' }
            .joinToString("")
            .split(' ', '\t', '\n', '\r')
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    /**
     * Strips all whitespace and punctuation after diacritic folding
     * (e.g. "Breaking Bad" -> "breakingbad", "Spider-Man" -> "spiderman", "K.G.F" -> "kgf").
     */
    fun compact(input: String): String {
        if (input.isBlank()) return ""
        return foldDiacritics(input)
            .lowercase()
            .filter { it.isLetterOrDigit() }
    }

    fun foldDiacritics(input: String): String {
        // KMP spike: java.text.Normalizer (NFD decomposition) does not exist
        // in common Kotlin, so folding uses an explicit Latin fold table plus
        // combining-mark stripping. This covers Latin-1 and the common
        // Latin Extended-A letters titles actually carry; it is not a full
        // Unicode NFD. The conversion phase should replace this with an
        // expect/actual platform decomposition to restore exact parity.
        val out = StringBuilder(input.length)
        for (ch in input) {
            when {
                ch.code in 0x0300..0x036F -> Unit // combining mark: drop
                else -> out.append(DIACRITIC_FOLD[ch] ?: ch.toString())
            }
        }
        return out.toString()
    }

    private val DIACRITIC_FOLD: Map<Char, String> = buildMap {
        fun fold(chars: String, replacement: String) {
            for (c in chars) put(c, replacement)
        }
        fold("àáâãäåāăąǎȁȃạảấầẩẫậắằẳẵặ", "a")
        fold("ÀÁÂÃÄÅĀĂĄǍȀȂẠẢẤẦẨẪẬẮẰẲẴẶ", "A")
        fold("æǽ", "ae"); fold("ÆǼ", "AE")
        fold("çćĉċč", "c"); fold("ÇĆĈĊČ", "C")
        fold("ďđð", "d"); fold("ĎĐÐ", "D")
        fold("èéêëēĕėęěȅȇẹẻẽếềểễệ", "e")
        fold("ÈÉÊËĒĔĖĘĚȄȆẸẺẼẾỀỂỄỆ", "E")
        fold("ĝğġģ", "g"); fold("ĜĞĠĢ", "G")
        fold("ĥħ", "h"); fold("ĤĦ", "H")
        fold("ìíîïĩīĭįıǐȉȋịỉ", "i")
        fold("ÌÍÎÏĨĪĬĮİǏȈȊỊỈ", "I")
        fold("ĵ", "j"); fold("Ĵ", "J")
        fold("ķ", "k"); fold("Ķ", "K")
        fold("ĺļľŀł", "l"); fold("ĹĻĽĿŁ", "L")
        fold("ñńņňŉ", "n"); fold("ÑŃŅŇ", "N")
        fold("òóôõöøōŏőǒȍȏọỏốồổỗộớờởỡợơ", "o")
        fold("ÒÓÔÕÖØŌŎŐǑȌȎỌỎỐỒỔỖỘỚỜỞỠỢƠ", "O")
        fold("œ", "oe"); fold("Œ", "OE")
        fold("ŕŗř", "r"); fold("ŔŖŘ", "R")
        fold("śŝşšș", "s"); fold("ŚŜŞŠȘ", "S")
        fold("ß", "s")
        fold("ţťŧț", "t"); fold("ŢŤŦȚ", "T")
        fold("ùúûüũūŭůűųǔȕȗụủứừửữựư", "u")
        fold("ÙÚÛÜŨŪŬŮŰŲǓȔȖỤỦỨỪỬỮỰƯ", "U")
        fold("ýÿŷ", "y"); fold("ÝŶŸ", "Y")
        fold("źżž", "z"); fold("ŹŻŽ", "Z")
        fold("þ", "th"); fold("Þ", "TH")
    }

    /**
     * Optimal String Alignment (Damerau-Levenshtein) distance with early-exit bound [maxDistance].
     * Counts adjacent transpositions (e.g. "avngers", "knigt", "teh") as a single edit.
     * Returns [maxDistance + 1] immediately if the true distance exceeds [maxDistance].
     */
    fun damerauLevenshteinBounded(a: String, b: String, maxDistance: Int): Int {
        if (a == b) return 0
        val m = a.length
        val n = b.length
        if (kotlin.math.abs(m - n) > maxDistance) return maxDistance + 1
        if (m == 0) return n
        if (n == 0) return m

        var prevPrev = IntArray(n + 1)
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)

        for (i in 1..m) {
            curr[0] = i
            var rowMin = curr[0]
            val ai = a[i - 1]
            for (j in 1..n) {
                val bj = b[j - 1]
                val cost = if (ai == bj) 0 else 1
                var best = minOf(
                    prev[j] + 1,      // deletion
                    curr[j - 1] + 1,  // insertion
                    prev[j - 1] + cost // substitution
                )
                if (i > 1 && j > 1 && ai == b[j - 2] && a[i - 2] == bj) {
                    val trans = prevPrev[j - 2] + 1
                    if (trans < best) best = trans
                }
                curr[j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > maxDistance) return maxDistance + 1
            val tmp = prevPrev
            prevPrev = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }

    fun maxEditsForLength(length: Int): Int = when {
        length <= 3 -> 0
        length <= 6 -> 1
        length <= 10 -> 2
        else -> 3
    }

    /**
     * Computes a relevance tier for [title] against [query]:
     * - 6: Exact normalized or space-collapsed match
     * - 5: Word-boundary prefix match ("dune: part two" for "dune")
     * - 4: Prefix match (normalized or compact)
     * - 3: Substring or all-tokens exact containment
     * - 2: Compact substring match ("spiderman" inside "amazing spider-man")
     * - 1: Typo-tolerant fuzzy match (Damerau-Levenshtein on tokens or compact title)
     * - 0: No match
     */
    fun matchTier(title: String, query: String): Int {
        val normQuery = normalize(query)
        val compactQuery = compact(query)
        if (normQuery.isEmpty() && compactQuery.isEmpty()) return 0

        val normTitle = normalize(title)
        val compactTitle = compact(title)
        if (normTitle.isEmpty() && compactTitle.isEmpty()) return 0

        if (normQuery.isNotEmpty() && normTitle == normQuery) return 6
        if (compactQuery.length >= 2 && compactTitle == compactQuery) return 6

        if (normQuery.isNotEmpty() && normTitle.startsWith("$normQuery ")) return 5
        if (normQuery.isNotEmpty() && normTitle.startsWith(normQuery)) return 4
        if (compactQuery.length >= 3 && compactTitle.startsWith(compactQuery)) return 4

        val queryTokens = normQuery.split(' ').filter { it.isNotBlank() }
        if (normQuery.isNotEmpty() && normTitle.contains(normQuery)) return 3
        if (queryTokens.isNotEmpty() && queryTokens.all { normTitle.contains(it) }) return 3

        if (compactQuery.length >= 4 && compactTitle.contains(compactQuery)) return 2

        // Fuzzy compact title or prefix match (handles "breakingbad", "brakingbad", "strangerthings", "interstelar")
        if (compactQuery.length >= 4) {
            val budget = maxEditsForLength(compactQuery.length)
            if (budget > 0) {
                if (damerauLevenshteinBounded(compactQuery, compactTitle, budget) <= budget) {
                    return 1
                }
                // Check against leading prefix of compact title (e.g. "bahubali" vs "baahubalithebeginning")
                if (compactTitle.length > compactQuery.length) {
                    val endMax = (compactQuery.length + budget).coerceAtMost(compactTitle.length)
                    val endMin = (compactQuery.length - budget).coerceAtLeast(3)
                    for (len in endMin..endMax) {
                        if (damerauLevenshteinBounded(compactQuery, compactTitle.substring(0, len), budget) <= budget) {
                            return 1
                        }
                    }
                }
            }
        }

        // Token-level fuzzy match (handles "braking bad", "the dark knigt", "jujutsu kisen")
        if (queryTokens.isNotEmpty()) {
            val titleTokens = normTitle.split(' ').filter { it.isNotBlank() }
            if (titleTokens.isNotEmpty()) {
                val allTokensFuzzyMatch = queryTokens.all { qTok ->
                    if (normTitle.contains(qTok)) {
                        true
                    } else {
                        val budget = maxEditsForLength(qTok.length)
                        if (budget <= 0) {
                            false
                        } else {
                            titleTokens.any { tTok ->
                                damerauLevenshteinBounded(qTok, tTok, budget) <= budget ||
                                    (tTok.length > qTok.length + 1 &&
                                        damerauLevenshteinBounded(qTok, tTok.substring(0, (qTok.length + 1).coerceAtMost(tTok.length)), budget) <= budget)
                            }
                        }
                    }
                }
                if (allTokensFuzzyMatch) return 1
            }
        }

        return 0
    }

    fun matches(title: String, query: String): Boolean {
        val compactQuery = compact(query)
        if (compactQuery.length < 2) return false
        return matchTier(title, query) > 0
    }
}
