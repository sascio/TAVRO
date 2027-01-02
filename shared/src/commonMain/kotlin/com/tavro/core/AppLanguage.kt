// TAVRO expert AH round8 (sascio): AppLanguage pure-enum extraction, base 973d080.
// Verbatim from app AppLocaleManager.kt enum (entries/tag/native/english/isRtl +
// fromTag incl. legacy in->INDONESIAN); deltas: @Immutable dropped (models
// precedent), lowercase(Locale.ROOT) -> common lowercase(). AppLocaleManager
// (Context/LocaleManager) stays android; future move must merge, not overwrite.
// PR77 exclusion: AppLanguage decl. Compile UNVERIFIED; lead push + CI gate.
package com.tavro.core

enum class AppLanguage(
    val tag: String,
    val nativeName: String,
    val englishName: String,
    val isRtl: Boolean = false,
) {
    SYSTEM("", "System default", "System default", false),
    ENGLISH("en", "English", "English", false),
    HINDI("hi", "हिन्दी", "Hindi", false),
    SPANISH("es", "Español", "Spanish", false),
    PORTUGUESE("pt-BR", "Português (Brasil)", "Portuguese (Brazil)", false),
    ARABIC("ar", "العربية", "Arabic", true),
    FRENCH("fr", "Français", "French", false),
    INDONESIAN("id", "Bahasa Indonesia", "Indonesian", false),
    TURKISH("tr", "Türkçe", "Turkish", false);

    companion object {
        fun fromTag(raw: String?): AppLanguage {
            val cleaned = raw?.trim()?.replace('_', '-').orEmpty()
            if (cleaned.isEmpty()) return SYSTEM
            val lower = cleaned.lowercase()
            entries.firstOrNull { it.tag.isNotEmpty() && it.tag.equals(lower, ignoreCase = true) }
                ?.let { return it }

            return when (lower.substringBefore('-')) {
                "en" -> ENGLISH
                "hi" -> HINDI
                "es" -> SPANISH
                "pt" -> PORTUGUESE
                "ar" -> ARABIC
                "fr" -> FRENCH
                "id", "in" -> INDONESIAN
                "tr" -> TURKISH
                else -> SYSTEM
            }
        }
    }
}
