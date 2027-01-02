// TAVRO expert BV round18 (sascio): typography model/validator guard tests,
// base 8946019. Pure commonTest, kotlin-test only. Compile UNVERIFIED.
package com.tavro.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TypographyModelsTest {

    @Test fun presetScaleAndScopeIdsResolveWithSafeDefaults() {
        assertEquals(AppFontPreset.CINEMA_MIX, AppFontPreset.fromId("cinema"))
        assertEquals(AppFontPreset.DEVICE_SYSTEM, AppFontPreset.fromId(null))
        assertEquals(AppFontPreset.DEVICE_SYSTEM, AppFontPreset.fromId("unknown"))
        assertEquals(AppTextScale.LARGE, AppTextScale.fromId("large"))
        assertEquals(AppTextScale.STANDARD, AppTextScale.fromId(null))
        assertEquals(CustomFontScope.HEADINGS, CustomFontScope.fromId("headings"))
        assertEquals(CustomFontScope.WHOLE_APP, CustomFontScope.fromId("unknown"))
        assertEquals(
            AppFontPreset.entries.size,
            AppFontPreset.entries.map { it.id }.toSet().size
        )
    }

    @Test fun defaultStateMatchesShippedDefaults() {
        val state = TypographyPreferencesState()
        assertEquals(AppFontPreset.DEVICE_SYSTEM.id, state.selectedFontId)
        assertEquals(false, state.useCondensedMetadata)
        assertEquals(AppTextScale.STANDARD, state.textScale)
        assertEquals(CustomFontScope.WHOLE_APP, state.customFontScope)
        assertEquals(emptyList(), state.customFonts)
        assertEquals(true, state.displayNormalizeEnabled)
        assertEquals(null, state.activeCustomFont)
        assertEquals(AppFontPreset.DEVICE_SYSTEM, state.activePreset)
        assertEquals("Device System", state.activeSummaryLabel())
    }

    @Test fun activeCustomFontWinsOverPresetAndSummaryNotesOswald() {
        val record = CustomFontRecord(
            id = "custom:abc",
            displayName = "My Font",
            fileName = "my-font.ttf",
            extension = "ttf",
            sizeBytes = 2048L,
            isSingleWeight = true
        )
        val state = TypographyPreferencesState(
            selectedFontId = record.id,
            useCondensedMetadata = true,
            customFonts = listOf(record)
        )
        assertEquals(record, state.activeCustomFont)
        assertEquals(AppFontPreset.CINEMA_MIX, state.activePreset)
        assertEquals("My Font + Oswald", state.activeSummaryLabel())
        assertEquals("TTF · 2 KB · Single weight", record.summaryLine)
    }

    @Test fun sizeLabelFormatsKbAndMb() {
        fun record(bytes: Long) = CustomFontRecord(
            id = "custom:x", displayName = "X", fileName = "x.otf",
            extension = "otf", sizeBytes = bytes, isSingleWeight = false
        )
        assertEquals("1 KB", record(1L).sizeLabel)
        assertEquals("512 KB", record(512L * 1024L).sizeLabel)
        assertEquals("1.0 MB", record(1024L * 1024L).sizeLabel)
        assertEquals("1.5 MB", record(1536L * 1024L).sizeLabel)
        assertEquals("OTF · 1.5 MB · Variable weights", record(1536L * 1024L).summaryLine)
    }

    @Test fun validatorAcceptsTrueTypeAndFlagsVariableFont() {
        val header = ByteArray(64)
        header[1] = 1 // 0x00010000 TrueType signature
        header[5] = 1 // one sfnt table
        // Table tag at offset 12: "fvar" marks a variable font.
        "fvar".forEachIndexed { i, c -> header[12 + i] = c.code.toByte() }
        val variable = FontFileValidator.validateBytes("font.ttf", header)
        assertTrue(variable is FontFileValidator.ValidationResult.Valid)
        assertEquals("ttf", variable.extension)
        assertEquals(false, variable.isSingleWeight)

        val staticHeader = header.copyOf()
        "glyf".forEachIndexed { i, c -> staticHeader[12 + i] = c.code.toByte() }
        val staticFont = FontFileValidator.validateBytes("FONT.OTF", staticHeader)
        assertTrue(staticFont is FontFileValidator.ValidationResult.Valid)
        assertEquals("otf", staticFont.extension)
        assertEquals(true, staticFont.isSingleWeight)
    }

    @Test fun validatorRejectsBadExtensionTruncationOversizeAndHeader() {
        fun invalid(name: String?, bytes: ByteArray): String {
            val result = FontFileValidator.validateBytes(name, bytes)
            assertTrue(result is FontFileValidator.ValidationResult.Invalid)
            return result.reason
        }
        assertTrue(invalid("font.woff", ByteArray(64)).contains(".ttf and .otf"))
        assertTrue(invalid("font.ttf", ByteArray(4)).contains("empty or truncated"))
        assertTrue(
            invalid("font.ttf", ByteArray((FontFileValidator.MAX_FONT_BYTES + 1).toInt()))
                .contains("8 MB")
        )
        assertTrue(invalid("font.ttf", ByteArray(64)).contains("Header check failed"))
        assertEquals("", FontFileValidator.extractExtension(null))
        assertEquals("ttf", FontFileValidator.extractExtension("a/b.Font.TTF"))
    }

    @Test fun cleanDisplayNameNormalizesFileNames() {
        // Shipped cleanDisplayName (AppFontManager verbatim) strips the
        // extension and separators but does no title-casing.
        assertEquals("my cool font", FontFileValidator.cleanDisplayName("my-cool_font.ttf"))
        assertEquals("Custom Font", FontFileValidator.cleanDisplayName(null))
        assertEquals("Custom Font", FontFileValidator.cleanDisplayName(".ttf"))
        assertEquals(32, FontFileValidator.cleanDisplayName("a".repeat(40) + ".ttf").length)
    }
}
