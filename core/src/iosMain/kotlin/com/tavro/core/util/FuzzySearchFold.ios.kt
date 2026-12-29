package com.tavro.core.util

/**
 * iOS actual for the diacritic-fold seam (dedup S0-5): the explicit Latin
 * fold table from the `:shared` spike copy, verbatim. It covers Latin-1 /
 * Latin Extended-A and the same special cases as the Android NFD actual
 * (`ı İ ø Ø ł Ł ß`->`s`), plus combining-mark dropping, but it is not full
 * Unicode NFD and it folds a few ligatures NFD leaves alone (`æ`->`ae`,
 * `œ`->`oe`, `þ`->`th`). Those iOS-only cases are pinned in iosTest;
 * shared behaviour is pinned in commonTest. Replacing this table with a
 * platform decomposition for exact Android parity is a later decision,
 * not part of this dedup slice.
 */
internal actual fun foldDiacriticsPlatform(input: String): String {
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

