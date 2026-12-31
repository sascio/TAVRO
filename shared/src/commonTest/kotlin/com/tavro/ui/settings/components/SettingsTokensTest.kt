// Expert Z round6 settings/profile UI (sascio). Compile UNVERIFIED; CI at pushed head is gate.
// Guards SettingsTokens delegation contract: overhaul tokens must stay aliases of the
// canonical theme tokens (not forked literals), plus the few literal values the
// settings pages' tested API depends on.
package com.tavro.ui.settings.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tavro.ui.theme.Dimens
import com.tavro.ui.theme.TavroColors
import com.tavro.ui.theme.TavroRadii
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsTokensTest {

    @Test
    fun backgroundsDelegateToTheme() {
        assertEquals(TavroColors.LcdBackground, SettingsTokens.LcdBackground)
        assertEquals(TavroColors.AmoledBackground, SettingsTokens.AmoledBackground)
    }

    @Test
    fun glassFillsDelegateToTheme() {
        assertEquals(Color.White.copy(alpha = 0.07f), SettingsTokens.GlassFillLcd)
        assertEquals(TavroColors.SurfaceSubtle, SettingsTokens.GlassFillAmoled)
        assertEquals(TavroColors.SurfaceElevated, SettingsTokens.GlassFillPressed)
        assertEquals(TavroColors.SurfaceDisabled, SettingsTokens.GlassFillDisabled)
    }

    @Test
    fun hairlinesDelegateToTheme() {
        assertEquals(TavroColors.HairlineBorder, SettingsTokens.HairlineBorder)
        assertEquals(Dimens.HairlineWidth, SettingsTokens.HairlineWidth)
        assertEquals(Color.White.copy(alpha = 0.14f), SettingsTokens.HairlineDivider)
    }

    @Test
    fun textWhitesDelegateToTheme() {
        assertEquals(TavroColors.TextWhite96, SettingsTokens.TextWhite96)
        assertEquals(TavroColors.TextWhite72, SettingsTokens.TextWhite72)
        assertEquals(TavroColors.TextWhite54, SettingsTokens.TextWhite54)
        assertEquals(TavroColors.TextDark, SettingsTokens.TextDark)
        assertEquals(Color.White.copy(alpha = 0.40f), SettingsTokens.TextWhite40)
        assertEquals(Color.White.copy(alpha = 0.30f), SettingsTokens.TextWhite30)
    }

    @Test
    fun radiiKeepTestedValues() {
        assertEquals(TavroRadii.s, SettingsTokens.RadiusChip)
        assertEquals(TavroRadii.m, SettingsTokens.RadiusControl)
        assertEquals(13.dp, SettingsTokens.RadiusTile)
        assertEquals(15.dp, SettingsTokens.RadiusTileEmblem)
        assertEquals(18.dp, SettingsTokens.RadiusPopover)
        assertEquals(TavroRadii.l, SettingsTokens.RadiusPreviewCard)
        assertEquals(TavroRadii.dialog, SettingsTokens.RadiusDialog)
        assertEquals(999.dp, SettingsTokens.RadiusPill)
    }

    @Test
    fun popoverAndHazeDelegateToTheme() {
        assertEquals(TavroColors.GlassFallbackDark, SettingsTokens.PopoverFallback)
        assertEquals(TavroColors.GlassBaseDark.copy(alpha = 0.72f), SettingsTokens.PopoverFillLcd)
        assertEquals(TavroColors.GlassAmoledBase.copy(alpha = 0.78f), SettingsTokens.PopoverFillAmoled)
        assertEquals(TavroColors.AmbientIndigo, SettingsTokens.HazeIndigoBlob)
        assertEquals(TavroColors.AmbientViolet, SettingsTokens.HazeVioletBlob)
        assertEquals(TavroColors.AmbientTeal, SettingsTokens.HazeTealBlob)
    }
}
