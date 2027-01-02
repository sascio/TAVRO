// TAVRO expert BV round18 (sascio): typography core models, base 8946019.
// Source: PR77 68c7dd0 app font-manager pure model/validator section
// (AppFontPreset/AppTextScale/CustomFontScope/CustomFontRecord/
// TypographyPreferencesState/FontFileValidator/FontImportResult), moved to
// pure commonMain com.tavro.core.model so the Typography settings page can
// land caller-resolved. Transforms only: preset-to-FontFamily mapping stays
// UI-side (page preview extension), platform locale/format/charset helpers replaced
// with pure equivalents (same output). Platform font loading, file import,
// persistence and sync remain caller/platform-side, not bound here.
// Compile UNVERIFIED (lead push + CI gate).
package com.tavro.core.model

enum class AppFontPreset(
    val id: String,
    val label: String,
    val tag: String,
    val description: String,
    val defaultUseOswald: Boolean
) {
    CINEMA_MIX(
        id = "cinema",
        label = "Cinema Mix",
        tag = "v1.9.5",
        description = "JetBrains Sans with Oswald condensed metadata (v1.9.5)",
        defaultUseOswald = true
    ),
    INTER_CLASSIC(
        id = "inter",
        label = "Inter Classic",
        tag = "Pre-v1.9",
        description = "Restores the balanced Inter typeface from earlier versions",
        defaultUseOswald = false
    ),
    JETBRAINS_PURE(
        id = "jetbrains",
        label = "JetBrains Pure",
        tag = "Clean",
        description = "JetBrains Sans everywhere across titles, labels, and body",
        defaultUseOswald = false
    ),
    EDITORIAL_SERIF(
        id = "serif",
        label = "Editorial Serif",
        tag = "Classic",
        description = "Refined system serif pairing for cinema-journal character",
        defaultUseOswald = true
    ),
    DEVICE_SYSTEM(
        id = "system",
        label = "Device System",
        tag = "Default",
        description = "Uses Android's default sans-serif with zero extra font memory",
        defaultUseOswald = false
    );

    companion object {
        fun fromId(id: String?): AppFontPreset =
            entries.firstOrNull { it.id == id } ?: DEVICE_SYSTEM
    }
}

enum class AppTextScale(
    val id: String,
    val label: String,
    val factor: Float
) {
    COMPACT("compact", "Compact", 0.94f),
    STANDARD("standard", "Standard", 1.0f),
    LARGE("large", "Large", 1.08f);

    companion object {
        fun fromId(id: String?): AppTextScale =
            entries.firstOrNull { it.id == id } ?: STANDARD
    }
}

enum class CustomFontScope(
    val id: String,
    val label: String
) {
    WHOLE_APP("all", "Whole app"),
    HEADINGS("headings", "Headings"),
    BODY_ONLY("body", "Body only");

    companion object {
        fun fromId(id: String?): CustomFontScope =
            entries.firstOrNull { it.id == id } ?: WHOLE_APP
    }
}

data class CustomFontRecord(
    val id: String,
    val displayName: String,
    val fileName: String,
    val extension: String,
    val sizeBytes: Long,
    val isSingleWeight: Boolean
) {
    val sizeLabel: String
        get() {
            val kb = (sizeBytes / 1024L).coerceAtLeast(1L)
            return if (kb >= 1024L) {
                // Pure-common equivalent of "%.1f MB" (half-up, US decimal point).
                val tenths = (kb * 10L + 512L) / 1024L
                "${tenths / 10L}.${tenths % 10L} MB"
            } else {
                "$kb KB"
            }
        }

    val summaryLine: String
        get() {
            val weightNote = if (isSingleWeight) "Single weight" else "Variable weights"
            return "${extension.uppercase()} · $sizeLabel · $weightNote"
        }
}

data class TypographyPreferencesState(
    val selectedFontId: String = AppFontPreset.DEVICE_SYSTEM.id,
    val useCondensedMetadata: Boolean = false,
    val textScale: AppTextScale = AppTextScale.STANDARD,
    val customFontScope: CustomFontScope = CustomFontScope.WHOLE_APP,
    val customFonts: List<CustomFontRecord> = emptyList(),
    val displayNormalizeEnabled: Boolean = true
) {
    val activeCustomFont: CustomFontRecord?
        get() = if (selectedFontId.startsWith(CUSTOM_ID_PREFIX)) {
            customFonts.firstOrNull { it.id == selectedFontId }
        } else {
            null
        }

    val activePreset: AppFontPreset
        get() = if (activeCustomFont != null) {
            AppFontPreset.CINEMA_MIX
        } else {
            AppFontPreset.fromId(selectedFontId)
        }

    fun activeSummaryLabel(): String {
        val base = activeCustomFont?.displayName ?: activePreset.label
        return if (useCondensedMetadata) "$base + Oswald" else base
    }

    companion object {
        const val CUSTOM_ID_PREFIX = "custom:"
    }
}

/**
 * Pure JVM-testable binary validator for user-imported `.ttf` / `.otf` font files.
 */
object FontFileValidator {
    const val MAX_FONT_BYTES: Long = 8L * 1024L * 1024L
    private val ALLOWED_EXTENSIONS = setOf("ttf", "otf")

    sealed class ValidationResult {
        data class Valid(val extension: String, val isSingleWeight: Boolean) : ValidationResult()
        data class Invalid(val reason: String) : ValidationResult()
    }

    fun extractExtension(fileName: String?): String =
        fileName.orEmpty().substringAfterLast('.', "").trim().lowercase()

    fun validateBytes(fileName: String?, bytes: ByteArray): ValidationResult {
        val ext = extractExtension(fileName)
        if (ext !in ALLOWED_EXTENSIONS) {
            return ValidationResult.Invalid("Only .ttf and .otf font files are supported.")
        }
        if (bytes.size < 12) {
            return ValidationResult.Invalid("This font file appears empty or truncated.")
        }
        if (bytes.size.toLong() > MAX_FONT_BYTES) {
            return ValidationResult.Invalid("Font files must be 8 MB or smaller.")
        }
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        val sig = (b0 shl 24) or (b1 shl 16) or (b2 shl 8) or b3
        val isTrueType = sig == 0x00010000 || sig == 0x74727565 // 'true'
        val isOpenTypeCff = sig == 0x4F54544F // 'OTTO'
        val isType1Sfnt = sig == 0x74797031 // 'typ1'
        val isCollection = sig == 0x74746366 // 'ttcf'
        if (!isTrueType && !isOpenTypeCff && !isType1Sfnt && !isCollection) {
            return ValidationResult.Invalid("Header check failed. Select a valid .ttf or .otf font file.")
        }
        val hasFvar = hasSfntTable(bytes, "fvar") && !isCollection
        return ValidationResult.Valid(extension = ext, isSingleWeight = !hasFvar)
    }

    private fun hasSfntTable(bytes: ByteArray, targetTag: String): Boolean {
        if (bytes.size < 12) return false
        val numTables = ((bytes[4].toInt() and 0xFF) shl 8) or (bytes[5].toInt() and 0xFF)
        val tableCount = numTables.coerceIn(0, 128)
        for (i in 0 until tableCount) {
            val offset = 12 + i * 16
            if (offset + 4 > bytes.size) break
            val tag = buildString(4) { for (j in 0 until 4) append((bytes[offset + j].toInt() and 0xFF).toChar()) }
            if (tag == targetTag) return true
        }
        return false
    }

    fun cleanDisplayName(fileName: String?): String {
        val raw = fileName.orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBeforeLast('.')
            .replace(Regex("[-_]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return raw.ifBlank { "Custom Font" }.take(32)
    }
}

sealed class FontImportResult {
    data class Success(val record: CustomFontRecord) : FontImportResult()
    data class Failure(val message: String) : FontImportResult()
}

