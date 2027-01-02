// TAVRO expert AH round8 (sascio): AppLanguage guard test, base 973d080.
package com.tavro.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppLanguageTest {
    @Test fun emptyAndUnknownFallBackToSystem() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("  "))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag("xx-YY"))
    }

    @Test fun exactAndRegionalTagsResolve() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("EN-us"))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.fromTag("pt_BR"))
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.fromTag("pt"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromTag(" hi-IN "))
    }

    @Test fun legacyIndonesianCodeResolves() {
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromTag("in"))
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromTag("id"))
    }

    @Test fun tagsAreUniqueAndOnlyArabicIsRtl() {
        val tags = AppLanguage.entries.map { it.tag }
        assertEquals(tags.size, tags.toSet().size)
        assertEquals(listOf(AppLanguage.ARABIC), AppLanguage.entries.filter { it.isRtl })
        assertTrue(AppLanguage.entries.all { it.nativeName.isNotBlank() && it.englishName.isNotBlank() })
    }
}
