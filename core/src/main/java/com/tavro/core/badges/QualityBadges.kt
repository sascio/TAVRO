package com.tavro.core.badges

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Dynamic audio/video quality badge system.
 *
 * Badge definitions live in a JSON configuration (see docs/BADGE_CONFIG.md)
 * so new badges can be added without UI code changes. Matching is strictly
 * evidence-based: a badge is only shown when its patterns appear in actual
 * source metadata — the system never invents Dolby Atmos, HDR, resolution,
 * or surround support that the metadata does not claim.
 */

@Serializable
data class BadgeDefinition(
    /** Stable identifier, e.g. "dolby_atmos". Used for deduplication. */
    val id: String,
    /** Display label, e.g. "Dolby Atmos". */
    val label: String,
    /** Category hint: "audio", "video", or "other" (informational only). */
    val category: String = "other",
    /** Higher priority badges are shown first. Ties keep config order. */
    val priority: Int = 100,
    /** Case-insensitive substrings that must appear in source metadata. */
    val patterns: List<String> = emptyList(),
    /** Optional case-insensitive regex patterns (used if [patterns] miss). */
    val regex: List<String> = emptyList(),
    /**
     * Optional vertical-resolution gate: when the source's height is known,
     * the badge is suppressed below this height even if text matches.
     * Unknown height falls back to text evidence only.
     */
    val minResolutionHeight: Int? = null,
)

@Serializable
data class BadgeConfig(
    val version: Int = 1,
    val badges: List<BadgeDefinition> = emptyList(),
)

/**
 * The actual metadata a badge may be derived from. Every field is optional;
 * blank/absent metadata simply cannot match evidence-requiring badges.
 */
data class BadgeSource(
    val serverName: String = "",
    val resolutionLabel: String = "",
    val quality: String = "",
    val hdrType: String? = null,
    val codec: String? = null,
    val audioFormat: String? = null,
    val audioBadge: String? = null,
    val streamTypeBadge: String? = null,
    val sourceType: String? = null,
    val technicalTags: List<String> = emptyList(),
    val description: String? = null,
    val language: String? = null,
    /** Known video height in pixels (from track metadata) when available. */
    val height: Int? = null,
)

object BadgeMatcher {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    /**
     * Parses badge configuration JSON defensively:
     * - unknown fields ignored (forward compatible),
     * - individually malformed entries skipped,
     * - totally unusable input returns an empty config (never throws).
     */
    fun parse(configJson: String): BadgeConfig {
        if (configJson.isBlank()) return BadgeConfig()
        return try {
            val raw = json.decodeFromString(BadgeConfig.serializer(), configJson)
            BadgeConfig(
                version = raw.version,
                badges = raw.badges
                    .filter { it.id.isNotBlank() && it.label.isNotBlank() }
                    .distinctBy { it.id },
            )
        } catch (_: Exception) {
            // Partially malformed: try to salvage the badges array only.
            try {
                val element = json.parseToJsonElement(configJson)
                val arr = (element as? kotlinx.serialization.json.JsonObject)
                    ?.get("badges") as? kotlinx.serialization.json.JsonArray
                    ?: return BadgeConfig()
                val salvaged = arr.mapNotNull { el ->
                    runCatching { json.decodeFromJsonElement(BadgeDefinition.serializer(), el) }
                        .getOrNull()
                        ?.takeIf { it.id.isNotBlank() && it.label.isNotBlank() }
                }
                BadgeConfig(badges = salvaged.distinctBy { it.id })
            } catch (_: Exception) {
                BadgeConfig()
            }
        }
    }

    /**
     * Built-in starter configuration. This is NOT the owner's badge JSON —
     * drop the real file at the override path documented in
     * docs/BADGE_CONFIG.md to replace it. Every badge here still requires
     * textual evidence in the source metadata before it can appear.
     */
    fun defaultConfig(): BadgeConfig = BadgeConfig(
        version = 1,
        badges = listOf(
            // --- video: resolution (highest first) ---
            badge("4k", "4K", "video", 95, listOf("4k", "2160", "uhd"), minH = 2000),
            badge("1440p", "1440p", "video", 90, listOf("1440", "2k"), minH = 1300),
            badge("1080p", "1080p", "video", 85, listOf("1080", "fhd"), minH = 1000),
            badge("720p", "720p", "video", 80, listOf("720"), minH = 700),
            // --- video: HDR ---
            badge("hdr10_plus", "HDR10+", "video", 75, listOf("hdr10+", "hdr10 plus")),
            badge("hdr10", "HDR10", "video", 74, listOf("hdr10")),
            badge("dolby_vision", "Dolby Vision", "video", 73, listOf("dolby vision", "dv", "dovi")),
            badge("hdr", "HDR", "video", 70, listOf(" hdr", "hdr ")),
            // --- audio ---
            badge("dolby_atmos", "Dolby Atmos", "audio", 65, listOf("dolby atmos", "atmos", "truehd atmos")),
            badge("dts_hd_ma", "DTS-HD MA", "audio", 62, listOf("dts-hd ma", "dts hd ma", "dtshd")),
            badge("truehd", "TrueHD", "audio", 61, listOf("truehd", "true-hd")),
            badge("surround_71", "7.1", "audio", 58, listOf("7.1")),
            badge("surround_51", "5.1", "audio", 57, listOf("5.1", "dolby digital plus", "eac3", "ac3", "ddp")),
            badge("dtsx", "DTS:X", "audio", 56, listOf("dts:x", "dts x")),
        ),
    )

    private fun badge(
        id: String,
        label: String,
        category: String,
        priority: Int,
        patterns: List<String>,
        minH: Int? = null,
    ) = BadgeDefinition(
        id = id,
        label = label,
        category = category,
        priority = priority,
        patterns = patterns,
        minResolutionHeight = minH,
    )

    /**
     * Returns the badges supported by [source] evidence, ordered by
     * priority (then config order), deduplicated by id. Never returns a
     * badge whose patterns are absent from the metadata.
     */
    fun match(config: BadgeConfig, source: BadgeSource): List<BadgeDefinition> {
        val haystacks = buildHaystack(source)
        if (haystacks.isEmpty()) return emptyList()

        val matched = ArrayList<Pair<Int, BadgeDefinition>>()
        config.badges.forEachIndexed { index, def ->
            if (!evidenceExists(def, haystacks, source.height)) return@forEachIndexed
            matched.add(index to def)
        }
        return matched
            .sortedWith(compareByDescending<Pair<Int, BadgeDefinition>> { it.second.priority }
                .thenBy { it.first })
            .map { it.second }
    }

    /** Evidence gate: at least one pattern/regex must hit real metadata. */
    private fun evidenceExists(def: BadgeDefinition, haystacks: List<String>, height: Int?): Boolean {
        val gate = def.minResolutionHeight
        if (gate != null && height != null && height < gate) return false
        for (text in haystacks) {
            for (p in def.patterns) {
                if (p.isNotBlank() && text.contains(p.lowercase(java.util.Locale.US))) return true
            }
            for (r in def.regex) {
                if (r.isBlank()) continue
                val hit = runCatching { Regex(r, RegexOption.IGNORE_CASE).containsMatchIn(text) }
                    .getOrDefault(false)
                if (hit) return true
            }
        }
        return false
    }

    private fun buildHaystack(source: BadgeSource): List<String> {
        val parts = listOfNotNull(
            source.serverName,
            source.resolutionLabel,
            source.quality,
            source.hdrType,
            source.codec,
            source.audioFormat,
            source.audioBadge,
            source.streamTypeBadge,
            source.sourceType,
            source.description,
            source.language,
        ).filter { it.isNotBlank() } + source.technicalTags.filter { it.isNotBlank() }
        return parts.map { " ${it.lowercase(java.util.Locale.US)} " }
    }
}
