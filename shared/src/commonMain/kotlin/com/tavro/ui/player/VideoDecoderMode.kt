// Expert H round2 extraction from PR77 kmp/ui-conversion@68c7dd0 VideoDecoderMode.kt (257L).
// Verbatim: VideoDecoderMode, AudioDecoderMode, PlaybackLanguageOptions, VideoDecoderSelectorPolicy.
// HELD: StreamDurationGuard (already landed ui/player/PlayerCommon.kt - would clash) and
// VideoDecoderMediaCodecSelector (androidx.media3, android-only). Zero deps. Unwired. Compile UNVERIFIED.
package com.tavro.ui.player

/**
 * Video decoder engine preference for the Tavro player.
 * - [AUTO]: Hardware acceleration preferred with automatic live fallback to software on codec failure.
 * - [HARDWARE]: Hardware-accelerated MediaCodec prioritized (lower battery and thermals).
 * - [SOFTWARE]: Software MediaCodec (`c2.android.*` / `OMX.google.*`) prioritized for maximum
 *   compatibility with downloaded MKV/MP4/10-bit/high-profile videos on picky hardware HALs.
 */
enum class VideoDecoderMode(
    val prefValue: String,
    val shortLabel: String,
    val label: String
) {
    AUTO("AUTO", "Auto", "Auto"),
    HARDWARE("HARDWARE", "HW", "Hardware (HW)"),
    SOFTWARE("SOFTWARE", "SW", "Software (SW)");

    companion object {
        fun fromPreference(value: String?, hardwareAccelFallback: Boolean = true): VideoDecoderMode {
            return when (value?.trim()?.uppercase()) {
                "SOFTWARE", "SW" -> SOFTWARE
                "HARDWARE", "HW" -> HARDWARE
                "AUTO" -> AUTO
                else -> if (hardwareAccelFallback) AUTO else SOFTWARE
            }
        }
    }
}

/**
 * Audio decoder engine preference decoupled from video acceleration.
 * - [AUTO]: System MediaCodec audio preferred with bundled FFmpeg extension fallback.
 * - [SYSTEM]: System audio decoders only (disables extension renderer fallback).
 * - [FFMPEG]: Bundled FFmpeg software audio decoder preferred (AC3, EAC3, DTS, TrueHD, Opus, FLAC).
 */
enum class AudioDecoderMode(
    val prefValue: String,
    val shortLabel: String,
    val label: String
) {
    AUTO("AUTO", "Auto", "Auto"),
    SYSTEM("SYSTEM", "Sys", "System"),
    FFMPEG("FFMPEG", "FFmpeg", "FFmpeg (SW)");

    companion object {
        fun fromPreference(value: String?): AudioDecoderMode {
            return when (value?.trim()?.uppercase()) {
                "FFMPEG", "SOFTWARE", "SW" -> FFMPEG
                "SYSTEM", "HARDWARE", "HW" -> SYSTEM
                else -> AUTO
            }
        }
    }
}

/**
 * Shared language options and ISO-639 normalization helpers for audio/subtitle defaults.
 */
object PlaybackLanguageOptions {
    val audioLanguages: List<Pair<String, String>> = listOf(
        "en" to "English",
        "auto" to "Stream default",
        "hi" to "Hindi",
        "es" to "Spanish",
        "fr" to "French",
        "de" to "German",
        "ja" to "Japanese",
        "ko" to "Korean",
        "zh" to "Chinese",
        "pt" to "Portuguese",
        "it" to "Italian",
        "ru" to "Russian",
        "ar" to "Arabic",
        "tr" to "Turkish",
        "id" to "Indonesian"
    )

    val subtitleLanguages: List<Pair<String, String>> = listOf(
        "en" to "English",
        "off" to "Off",
        "auto" to "Stream default",
        "hi" to "Hindi",
        "es" to "Spanish",
        "fr" to "French",
        "de" to "German",
        "ja" to "Japanese",
        "ko" to "Korean",
        "zh" to "Chinese",
        "pt" to "Portuguese",
        "it" to "Italian",
        "ru" to "Russian",
        "ar" to "Arabic",
        "tr" to "Turkish",
        "id" to "Indonesian"
    )

    private val isoAliases: Map<String, Set<String>> = mapOf(
        "en" to setOf("en", "eng", "english"),
        "hi" to setOf("hi", "hin", "hindi"),
        "es" to setOf("es", "spa", "spanish", "espanol", "español"),
        "fr" to setOf("fr", "fre", "fra", "french", "francais", "français"),
        "de" to setOf("de", "ger", "deu", "german", "deutsch"),
        "ja" to setOf("ja", "jpn", "japanese"),
        "ko" to setOf("ko", "kor", "korean"),
        "zh" to setOf("zh", "chi", "zho", "chinese", "mandarin", "chs", "cht"),
        "pt" to setOf("pt", "por", "portuguese", "pt-br", "pob"),
        "it" to setOf("it", "ita", "italian"),
        "ru" to setOf("ru", "rus", "russian"),
        "ar" to setOf("ar", "ara", "arabic"),
        "tr" to setOf("tr", "tur", "turkish"),
        "id" to setOf("id", "ind", "indonesian")
    )

    fun labelForAudio(code: String): String {
        val norm = code.trim().lowercase()
        return audioLanguages.firstOrNull { it.first == norm }?.second ?: norm.uppercase()
    }

    fun labelForSubtitle(code: String): String {
        val norm = code.trim().lowercase()
        return subtitleLanguages.firstOrNull { it.first == norm }?.second ?: norm.uppercase()
    }

    fun matchesLanguage(candidate: String?, preferredCode: String?): Boolean {
        val pref = preferredCode?.trim()?.lowercase().orEmpty()
        if (pref.isBlank() || pref == "auto" || pref == "off") return false
        val raw = candidate?.trim()?.lowercase().orEmpty()
        if (raw.isBlank()) return false
        val base = raw.substringBefore('-').substringBefore('_').substringBefore('(').trim()
        val aliases = isoAliases[pref] ?: setOf(pref)
        return raw == pref ||
            base in aliases ||
            aliases.any { alias -> alias.length >= 3 && raw.contains(alias) }
    }
}

/**
 * Pure codec classification and ordering policy used by [VideoDecoderMediaCodecSelector].
 */
object VideoDecoderSelectorPolicy {
    fun isSoftwareCodecName(name: String): Boolean {
        val lower = name.trim().lowercase()
        return lower.startsWith("c2.android.") ||
            lower.startsWith("omx.google.") ||
            lower.startsWith("c2.ffmpeg.") ||
            lower.contains(".sw.") ||
            lower.endsWith(".sw")
    }

    fun isSoftwareCodec(
        name: String,
        softwareOnlyFlag: Boolean,
        hardwareAcceleratedFlag: Boolean
    ): Boolean {
        if (softwareOnlyFlag) return true
        if (isSoftwareCodecName(name)) return true
        return !hardwareAcceleratedFlag
    }

    /**
     * Reorders candidate video decoders according to [mode] while preserving the remaining
     * decoders at the tail so playback never fails if a device exposes only one implementation.
     */
    fun <T> orderVideoCodecs(
        candidates: List<T>,
        mode: VideoDecoderMode,
        isSoftware: (T) -> Boolean
    ): List<T> {
        if (candidates.size <= 1) return candidates
        val (sw, hw) = candidates.partition(isSoftware)
        return when (mode) {
            VideoDecoderMode.SOFTWARE -> sw + hw
            VideoDecoderMode.HARDWARE, VideoDecoderMode.AUTO -> hw + sw
        }
    }

    fun describeActiveDecoder(decoderName: String?): String? {
        val clean = decoderName?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val tag = if (isSoftwareCodecName(clean)) "SW" else "HW"
        return "$tag · $clean"
    }
}
