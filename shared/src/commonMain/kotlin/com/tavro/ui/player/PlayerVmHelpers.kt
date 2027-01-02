// Expert T round5 (sascio): PlayerViewModel slice K3 pure helpers extraction.
// Base head e428e5c (PR #40 kmp/shared-integration, draft). Verbatim bodies from
// :app PlayerViewModel.kt:4383-4406 (labelForHeight/parseSizeToGb),
// 5529-5545 (findNext/PrevEpisode), 6903-6908 (cleanAnimeTitle),
// 7155-7175 (extractFileIndex/normalizePlaybackUrl), 7285-7469
// (parseServerHierarchy/resolveStreamTypeBadge/formatCompactLanguageBadge/
// badge+tag extractors), 7477-7534 (resolution-meta tail).
// Deltas only: class-member indent removed; private -> internal (cross-file
// use in shared; labelForHeight/parseSizeToGb stay public as original,
// heightToBadge stays private, parseResolutionHeightFromMeta/
// resolveAccurateResolutionBadge stay internal as original);
// .uppercase/.lowercase(java.util.Locale.US) -> no-arg common forms
// (java.util absent in commonMain; ASCII tag/badge inputs, invariant case
// mapping); StreamSource/EpisodeItem imported from landed shared models
// (CatalogStreamModels/MediaDetailModels), StreamContainer FQ refs verbatim.
// HELD, do not add here: computeTransportKey + deduplicateAndSortServers +
// createServerSourceOption + scoreServerForInitialAutoPlay (need
// com.tavro.core.p2p.extractP2pStreamRequest / AudioLanguageDiscovery,
// :core-only at e428e5c, plus VM state failedServerIds/sortPrefHeight/
// isUserDebridActive); Media3 stays androidMain-only, none here.
// PR #77 combine: exclude these declarations from the PlayerViewModel copy;
// never overwrite this file whole. Unwired. Compile UNVERIFIED; CI is gate.
package com.tavro.ui.player

import com.tavro.core.model.EpisodeItem
import com.tavro.core.model.StreamSource

fun labelForHeight(h: Int): String {
    return when {
        h >= 2160 -> "4K (2160p)"
        h >= 1440 -> "2K (1440p)"
        h >= 1080 -> "1080p (Full HD)"
        h >= 720 -> "720p (HD)"
        h >= 480 -> "480p (SD)"
        h >= 360 -> "360p (SD)"
        else -> "${h}p"
    }
}

fun parseSizeToGb(sizeStr: String): Double? {
    if (sizeStr.isBlank()) return null
    val match = Regex("""([\d.]+)\s*(gb|mb|tb|g|m|t)""", RegexOption.IGNORE_CASE).find(sizeStr) ?: return null
    val num = match.groupValues[1].toDoubleOrNull() ?: return null
    val unit = match.groupValues[2].lowercase()
    return when {
        unit.startsWith("t") -> num * 1024.0
        unit.startsWith("g") -> num
        unit.startsWith("m") -> num / 1024.0
        else -> num
    }
}

internal fun findNextEpisode(episodes: List<EpisodeItem>, curSeason: Int, curEpisode: Int): EpisodeItem? {
    return episodes
        .filter { it.seasonNumber == curSeason && it.episodeNumber > curEpisode }
        .minByOrNull { it.episodeNumber }
        ?: episodes
            .filter { it.seasonNumber > curSeason }
            .minWithOrNull(compareBy({ it.seasonNumber }, { it.episodeNumber }))
}

internal fun findPrevEpisode(episodes: List<EpisodeItem>, curSeason: Int, curEpisode: Int): EpisodeItem? {
    return episodes
        .filter { it.seasonNumber == curSeason && it.episodeNumber < curEpisode }
        .maxByOrNull { it.episodeNumber }
        ?: episodes
            .filter { it.seasonNumber < curSeason }
            .maxWithOrNull(compareBy({ it.seasonNumber }, { it.episodeNumber }))
}

internal fun cleanAnimeTitle(raw: String): String {
    var s = raw.replace(Regex("(?i)\\(.*?\\)|\\[.*?\\]"), " ")
    s = s.replace(Regex("""(?i)\b(?:4k|2160p|1080p|720p|480p|uhd|fhd|hd|bluray|blu-ray|web-dl|webrip|brrip|dvdrip|hdtv|remux|hevc|x265|x264|avc|10bit|hdr|dovi|sdr|aac|atmos|ddp|truehd|multi|dual\s*audio|hindi|english|season\s*\d+|s\d+e\d+|series)\b"""), " ")
    s = s.replace(Regex("[^a-zA-Z0-9 ]"), " ")
    return s.replace(Regex("\\s+"), " ").trim()
}

internal fun extractFileIndex(url: String): Int {
    val match = Regex("""(?:index|fileIdx|indices)=(\d+)""", RegexOption.IGNORE_CASE).find(url)
    return match?.groupValues?.get(1)?.toIntOrNull() ?: 0
}

internal fun normalizePlaybackUrl(url: String): String {
    val clean = url.trim()
    val qIdx = clean.indexOf('?')
    if (qIdx == -1) return clean.lowercase().trimEnd('/')
    val base = clean.substring(0, qIdx).lowercase().trimEnd('/')
    val query = clean.substring(qIdx + 1)
    val transientParams = setOf(
        "token", "_t", "expires", "auth", "sign", "signature",
        "key", "timestamp", "session", "sig", "h", "ip"
    )
    val filteredQuery = query.split('&').filterNot { param ->
        val paramKey = param.substringBefore('=').lowercase().trim()
        paramKey in transientParams
    }.sorted().joinToString("&")
    return if (filteredQuery.isEmpty()) base else "$base?$filteredQuery"
}

internal fun parseServerHierarchy(
    serverName: String,
    primaryServer: String?,
    subServer: String?
): Pair<String, String?> {
    val explicitPrimary = primaryServer?.trim()?.takeIf { it.isNotBlank() }
    val explicitSub = subServer?.trim()?.takeIf { it.isNotBlank() }
    if (explicitPrimary != null) {
        val cleanSub = explicitSub?.takeUnless { it.equals(explicitPrimary, ignoreCase = true) }
        return explicitPrimary to cleanSub
    }
    val trimmed = serverName.trim()
    if (trimmed.contains("›")) {
        val parts = trimmed.split("›").map { it.trim() }.filter { it.isNotBlank() }
        if (parts.size >= 2) {
            return parts[0] to parts.drop(1).joinToString(" › ")
        }
    }
    val parenMatch = Regex("""^(.+?)\s*\(([^()]{2,32})\)\s*$""").find(trimmed)
    if (parenMatch != null) {
        val main = parenMatch.groupValues[1].trim()
        val inner = parenMatch.groupValues[2].trim()
        val isTransportOnly = inner.equals("P2P", ignoreCase = true) ||
            inner.equals("Debrid", ignoreCase = true) ||
            inner.equals("Debrid/P2P", ignoreCase = true)
        if (main.isNotBlank() && !isTransportOnly && !inner.equals(main, ignoreCase = true)) {
            return main to inner
        }
    }
    if (trimmed.contains(" • ")) {
        val left = trimmed.substringBefore(" • ").trim()
        val right = trimmed.substringAfter(" • ").trim()
        if (left.isNotBlank() && right.isNotBlank() && !left.equals(right, ignoreCase = true) && right.length <= 42) {
            return left to right
        }
    }
    return trimmed to explicitSub
}

internal fun resolveStreamTypeBadge(source: StreamSource, isTorrent: Boolean = false): String? {
    if (isTorrent || source.container == com.tavro.core.model.StreamContainer.P2P) return "P2P"
    val rawType = source.streamType?.trim()?.lowercase().orEmpty()
    return when {
        source.container == com.tavro.core.model.StreamContainer.HLS || source.isM3u8 || rawType == "hls" || rawType == "m3u8" || rawType.contains("adaptive") -> {
            if (source.isAdaptive == true) "Adaptive HLS" else "HLS"
        }
        source.container == com.tavro.core.model.StreamContainer.DASH || rawType == "dash" || rawType == "mpd" -> "DASH"
        source.container == com.tavro.core.model.StreamContainer.MKV || rawType == "mkv" -> "Direct MKV"
        source.container == com.tavro.core.model.StreamContainer.MP4 || rawType == "mp4" -> "Direct MP4"
        source.container == com.tavro.core.model.StreamContainer.WEBM || rawType == "webm" -> "Direct WebM"
        source.container == com.tavro.core.model.StreamContainer.TS || rawType == "ts" -> "MPEG-TS"
        rawType == "direct" -> "Direct"
        else -> null
    }
}

internal fun formatCompactLanguageBadge(langs: List<String>, fallbackBadge: String?): String? {
    val normalized = langs.mapNotNull { raw ->
        val clean = raw.trim().lowercase()
        when {
            clean.isBlank() || clean == "und" -> null
            clean == "multi" || clean.contains("multi") -> "MULTI"
            clean == "dual" || clean.contains("dual") -> "MULTI"
            clean.startsWith("en") -> "ENG"
            clean.startsWith("hi") -> "HIN"
            clean.startsWith("ja") || clean.startsWith("jp") -> "JPN"
            clean.startsWith("ko") -> "KOR"
            clean.startsWith("es") -> "SPA"
            clean.startsWith("fr") -> "FRE"
            clean.startsWith("de") -> "GER"
            clean.startsWith("ta") -> "TAM"
            clean.startsWith("te") -> "TEL"
            clean.startsWith("ml") -> "MAL"
            clean.startsWith("kn") -> "KAN"
            clean.length <= 3 -> clean.uppercase()
            else -> clean.take(3).uppercase()
        }
    }.distinct()
    return when {
        "MULTI" in normalized -> "[MULTI]"
        normalized.size >= 3 -> "[MULTI]"
        normalized.size == 2 -> "[${normalized.joinToString("/")}]"
        normalized.size == 1 -> "[${normalized.first()}]"
        !fallbackBadge.isNullOrBlank() -> fallbackBadge
        else -> null
    }
}

internal fun extractSourceType(text: String): String? {
    val upper = text.uppercase()
    return when {
        Regex("""\bREMUX\b""").containsMatchIn(upper) -> "REMUX"
        Regex("""\b(?:BLU-?RAY|BDRIP|BRRIP)\b""").containsMatchIn(upper) -> "BluRay"
        Regex("""\bWEB-?DL\b""").containsMatchIn(upper) -> "WEB-DL"
        Regex("""\bWEB-?RIP\b""").containsMatchIn(upper) -> "WEBRip"
        Regex("""\bHDTV\b""").containsMatchIn(upper) -> "HDTV"
        Regex("""\bDVDRIP\b""").containsMatchIn(upper) -> "DVDRip"
        else -> null
    }
}

internal fun extractExtraTechnicalTags(text: String): List<String> {
    val upper = text.uppercase()
    val out = mutableListOf<String>()
    if (Regex("""\b10-?BIT\b""").containsMatchIn(upper)) out.add("10bit")
    if (Regex("""\bIMAX\b""").containsMatchIn(upper)) out.add("IMAX")
    if (Regex("""\bHYBRID\b""").containsMatchIn(upper)) out.add("Hybrid")
    return out
}

internal fun extractHdrType(text: String): String? {
    val upper = text.uppercase()
    return when {
        upper.contains("DOLBY VISION") || upper.contains("DOVI") || Regex("""\bDV\b""").containsMatchIn(upper) -> "DV"
        upper.contains("HDR10+") || upper.contains("HDR10PLUS") -> "HDR10+"
        upper.contains("HDR10") -> "HDR10"
        Regex("""\bHDR\b""").containsMatchIn(upper) -> "HDR"
        upper.contains("HLG") -> "HLG"
        upper.contains("SDR") -> "SDR"
        else -> null
    }
}

internal fun extractCodec(text: String): String? {
    val upper = text.uppercase()
    return when {
        upper.contains("AV1") -> "AV1"
        upper.contains("HEVC") || upper.contains("H.265") || upper.contains("H265") || upper.contains("X265") -> "HEVC"
        upper.contains("AVC") || upper.contains("H.264") || upper.contains("H264") || upper.contains("X264") -> "AVC"
        upper.contains("VP9") -> "VP9"
        else -> null
    }
}

internal fun extractAudioFormat(text: String): String? {
    val upper = text.uppercase()
    val hasAtmos = upper.contains("ATMOS")
    val has71 = upper.contains("7.1") || upper.contains("7_1") || upper.contains("8CH")
    val has51 = upper.contains("5.1") || upper.contains("5_1") || upper.contains("6CH")
    val hasTrueHd = upper.contains("TRUEHD")
    val hasDdp = upper.contains("DDP") || upper.contains("DD+") || upper.contains("EAC3") || upper.contains("E-AC-3")
    val hasDts = upper.contains("DTS-HD") || upper.contains("DTS")

    return when {
        hasAtmos && has71 -> "Atmos 7.1"
        hasAtmos && has51 -> "Atmos 5.1"
        hasAtmos -> "Atmos"
        hasTrueHd && has71 -> "TrueHD 7.1"
        hasTrueHd -> "TrueHD"
        hasDdp && has51 -> "DDP 5.1"
        hasDdp -> "DDP"
        hasDts -> if (has71) "DTS-HD 7.1" else if (has51) "DTS 5.1" else "DTS"
        has71 -> "7.1"
        has51 -> "5.1"
        upper.contains("AAC") -> "AAC"
        else -> null
    }
}

internal fun extractIsCached(text: String): Boolean {
    val upper = text.uppercase()
    return upper.contains("[RD+]") || upper.contains("RD+") ||
            upper.contains("[TB+]") || upper.contains("TB+") ||
            upper.contains("[AD+]") || upper.contains("AD+") ||
            upper.contains("[PM+]") || upper.contains("PM+") ||
            upper.contains("REAL-DEBRID") || upper.contains("REALDEBRID") ||
            upper.contains("TORBOX") || upper.contains("ALLDEBRID") ||
            upper.contains("PREMIUMIZE") ||
            upper.contains("⚡")
}

internal fun extractSizeFromText(text: String): String? {
    val match = Regex("""([0-9]+(?:\.[0-9]+)?)\s*(GB|MB|GiB|MiB)""", RegexOption.IGNORE_CASE).find(text)
    return match?.let {
        val num = it.groupValues[1]
        val unit = it.groupValues[2].uppercase().replace("GIB", "GB").replace("MIB", "MB")
        "$num $unit"
    }
}

internal fun extractAddonName(text: String): String? {
    val firstPart = text.substringBefore("•").substringBefore("·").substringBefore("|").trim()
    val knownAddons = listOf("Torrentio", "Comet", "MediaFusion", "KnightCrawler", "Annatar", "Jackett", "Torbox", "StremThru")
    return knownAddons.firstOrNull { firstPart.contains(it, ignoreCase = true) }
}

private val RESOLUTION_BRAND_NOISE_REGEX =
    Regex("""(?i)\b(?:4khdhub|ds4k|4k\s*remaster(?:ed)?|hdr10\+?|hdr|hdrip|hdts|hdtv|hdtc|hdcam)\b""")

private fun heightToBadge(height: Int): String? = when {
    height >= 2160 -> "4K"
    height >= 1440 -> "1440p"
    height >= 1080 -> "1080p"
    height >= 720 -> "720p"
    height in 1..719 -> "${height}p"
    else -> null
}

internal fun parseResolutionHeightFromMeta(label: String): Int {
    if (label.isBlank()) return 0
    val cleaned = label
        .replace('_', ' ')
        .replace(RESOLUTION_BRAND_NOISE_REGEX, " ")
        .lowercase()
    return when {
        Regex("""\b2160p?\b(?!\s*(?:mb|gb|kb|kbps|mbps|hz|fps))""").containsMatchIn(cleaned) ||
            Regex("""\b(?:4k|uhd)\b""").containsMatchIn(cleaned) -> 2160
        Regex("""\b1440p?\b(?!\s*(?:mb|gb|kb|kbps|mbps|hz|fps))""").containsMatchIn(cleaned) ||
            Regex("""\b(?:2k|qhd)\b""").containsMatchIn(cleaned) -> 1440
        Regex("""\b1080p?\b(?!\s*(?:mb|gb|kb|kbps|mbps|hz|fps))""").containsMatchIn(cleaned) ||
            Regex("""\bfhd\b""").containsMatchIn(cleaned) -> 1080
        Regex("""\b720p?\b(?!\s*(?:mb|gb|kb|kbps|mbps|hz|fps))""").containsMatchIn(cleaned) ||
            Regex("""\bhd\b""").containsMatchIn(cleaned) -> 720
        Regex("""\b480p?\b(?!\s*(?:mb|gb|kb|kbps|mbps|hz|fps))""").containsMatchIn(cleaned) ||
            Regex("""\bsd\b""").containsMatchIn(cleaned) -> 480
        Regex("""\b360p?\b(?!\s*(?:mb|gb|kb|kbps|mbps|hz|fps))""").containsMatchIn(cleaned) -> 360
        else -> Regex("""\b(\d{3,4})p\b""").find(cleaned)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }
}

internal fun resolveAccurateResolutionBadge(
    decodedWidth: Int,
    decodedHeight: Int,
    selectedQualityHeight: Int = 0,
    fallbackMeta: String = ""
): String? {
    // 1. Actual decoded frame dimensions (CinemaScope-aware width thresholds)
    if (decodedHeight > 0 || decodedWidth > 0) {
        return when {
            decodedHeight >= 2100 || decodedWidth >= 3800 -> "4K"
            decodedHeight >= 1400 || decodedWidth >= 2500 -> "1440p"
            decodedHeight >= 1000 || decodedWidth >= 1900 -> "1080p"
            decodedHeight >= 680 || decodedWidth >= 1200 -> "720p"
            decodedHeight in 1..679 -> "${decodedHeight}p"
            else -> null
        }
    }
    // 2. Explicitly selected quality height
    if (selectedQualityHeight > 0) {
        return heightToBadge(selectedQualityHeight)
    }
    // 3. Brand-stripped word-boundary fallback (ignores "4KHDHub", "1440MB", "2kbps", etc.)
    return heightToBadge(parseResolutionHeightFromMeta(fallbackMeta))
}
