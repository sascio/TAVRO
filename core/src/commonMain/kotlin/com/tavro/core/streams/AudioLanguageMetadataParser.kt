package com.tavro.core.streams

/**
 * Tier 1 (zero-IO) audio-language metadata parsing, extracted
 * verbatim from `AudioLanguageDiscovery.parseAudioLanguagesFromMetadata`
 * (which now delegates here) so common code — the stream parser
 * first — can use it without the Android probe stack. Flag-emoji,
 * scene-token and DUAL-expansion behaviour is unchanged. The probe
 * tiers stay in `AudioLanguageDiscovery` and share [iso2ToIso3].
 */
object AudioLanguageMetadataParser {

    private val flagEmojiMap = mapOf(
        "🇬🇧" to "ENG", "🇺🇸" to "ENG",
        "🇯🇵" to "JPN",
        "🇪🇸" to "SPA", "🇲🇽" to "LAT", "🇦🇷" to "LAT",
        "🇮🇳" to "HIN",
        "🇫🇷" to "FRA",
        "🇩🇪" to "GER",
        "🇮🇹" to "ITA",
        "🇰🇷" to "KOR",
        "🇷🇺" to "RUS",
        "🇧🇷" to "POR", "🇵🇹" to "POR",
        "🇨🇳" to "CHI", "🇹🇼" to "CHI",
        "🇹🇷" to "TUR",
        "🇵🇱" to "POL",
        "🇳🇱" to "DUT",
        "🇸🇪" to "SWE",
        "🇩🇰" to "DAN",
        "🇳🇴" to "NOR",
        "🇫🇮" to "FIN",
        "🇹🇭" to "THA",
        "🇻🇳" to "VIE",
        "🇮🇩" to "IND",
        "🇦🇪" to "ARA", "🇸🇦" to "ARA"
    )


    internal val iso2ToIso3 = mapOf(
        "en" to "ENG", "eng" to "ENG",
        "ja" to "JPN", "jpn" to "JPN",
        "es" to "SPA", "spa" to "SPA",
        "hi" to "HIN", "hin" to "HIN",
        "ta" to "TAM", "tam" to "TAM",
        "te" to "TEL", "tel" to "TEL",
        "ml" to "MAL", "mal" to "MAL",
        "kn" to "KAN", "kan" to "KAN",
        "fr" to "FRA", "fra" to "FRA", "fre" to "FRA",
        "de" to "GER", "ger" to "GER", "deu" to "GER",
        "it" to "ITA", "ita" to "ITA",
        "ko" to "KOR", "kor" to "KOR",
        "ru" to "RUS", "rus" to "RUS",
        "pt" to "POR", "por" to "POR",
        "zh" to "CHI", "chi" to "CHI", "zho" to "CHI",
        "tr" to "TUR", "tur" to "TUR",
        "pl" to "POL", "pol" to "POL",
        "nl" to "DUT", "dut" to "DUT", "nld" to "DUT",
        "ar" to "ARA", "ara" to "ARA",
        "lat" to "LAT"
    )


    fun parseAudioLanguagesFromMetadata(
        text: String,
        originalLanguage: String? = null
    ): List<String> {
        if (text.isBlank()) return emptyList()
        val found = linkedSetOf<String>()

        // 1. Unicode Regional Flag Emojis
        flagEmojiMap.forEach { (emoji, lang) ->
            if (text.contains(emoji)) {
                found.add(lang)
            }
        }

        val upper = text.uppercase()

        // 2. Scene Tokens
        if (Regex("""\bMULTI\b""").containsMatchIn(upper)) {
            found.add("MULTI")
        }
        if (Regex("""\bVOSTFR\b""").containsMatchIn(upper)) {
            found.add("VOSTFR")
        }
        if (Regex("""\b(?:LAT|LATINO)\b""").containsMatchIn(upper)) {
            found.add("LAT")
        }
        if (Regex("""\b(?:HIN|HINDI)\b""").containsMatchIn(upper)) {
            found.add("HIN")
        }
        if (Regex("""\b(?:TAM|TAMIL)\b""").containsMatchIn(upper)) {
            found.add("TAM")
        }
        if (Regex("""\b(?:TEL|TELUGU)\b""").containsMatchIn(upper)) {
            found.add("TEL")
        }
        if (Regex("""\b(?:ENG|ENGLISH)\b""").containsMatchIn(upper)) {
            found.add("ENG")
        }
        if (Regex("""\b(?:JPN|JAPANESE)\b""").containsMatchIn(upper)) {
            found.add("JPN")
        }
        if (Regex("""\b(?:SPA|SPANISH|ESP)\b""").containsMatchIn(upper)) {
            found.add("SPA")
        }
        if (Regex("""\b(?:FRA|FRENCH)\b""").containsMatchIn(upper)) {
            found.add("FRA")
        }
        if (Regex("""\b(?:GER|GERMAN|DEU)\b""").containsMatchIn(upper)) {
            found.add("GER")
        }
        if (Regex("""\b(?:ITA|ITALIAN)\b""").containsMatchIn(upper)) {
            found.add("ITA")
        }
        if (Regex("""\b(?:KOR|KOREAN)\b""").containsMatchIn(upper)) {
            found.add("KOR")
        }
        if (Regex("""\b(?:RUS|RUSSIAN)\b""").containsMatchIn(upper)) {
            found.add("RUS")
        }
        if (Regex("""\b(?:POR|PORTUGUESE)\b""").containsMatchIn(upper)) {
            found.add("POR")
        }

        // 3. DUAL Token expansion using TMDB original_language
        if (Regex("""\bDUAL\b""").containsMatchIn(upper)) {
            val orig = originalLanguage?.lowercase()?.trim()
            val mappedOrig = orig?.let { iso2ToIso3[it] ?: it.uppercase() }
            if (mappedOrig != null && mappedOrig != "ENG") {
                found.add(mappedOrig)
                found.add("ENG")
            } else if (!found.contains("DUAL") && !found.contains("MULTI")) {
                found.add("DUAL")
            }
        }

        return found.toList()
    }

}
