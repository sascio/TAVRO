package com.tavro.ui.settings

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tavro.ui.settings.components.SettingsTokens
import com.tavro.ui.settings.models.SettingsCategory
import com.tavro.ui.settings.models.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPagesOverhaulTest {
    @Test
    fun newControlsStayInTheRightSettingsSections() {
        val entries = com.tavro.ui.settings.search.getAllSettingsSearchEntries().associateBy { it.id }
        assertEquals(SettingsPage.Layout, entries["stream_badges"]?.page)
        assertEquals(SettingsPage.Appearance, entries["app_icon"]?.page)
        assertEquals(SettingsPage.Appearance, entries["glass_performance"]?.page)
        assertEquals(SettingsPage.Appearance, entries["settings_ambience"]?.page)
        assertEquals(SettingsPage.Playback, entries["subtitle_studio"]?.page)
    }


    @Test
    fun testSettingsTokensMonochromeIntegrity() {
        // LCD and AMOLED backgrounds
        assertEquals(Color(0xFF09090D), SettingsTokens.LcdBackground)
        assertEquals(Color(0xFF000000), SettingsTokens.AmoledBackground)

        // TextDark for white pills must be #0B0B0F
        assertEquals(Color(0xFF0B0B0F), SettingsTokens.TextDark)

        // Hairline divider and border widths must be 0.5dp
        assertEquals(0.5.dp, SettingsTokens.HairlineWidth)

        // Glass radii tokens
        assertEquals(8.dp, SettingsTokens.RadiusChip)
        assertEquals(12.dp, SettingsTokens.RadiusControl)
        assertEquals(13.dp, SettingsTokens.RadiusTile)
        assertEquals(15.dp, SettingsTokens.RadiusTileEmblem)
        assertEquals(18.dp, SettingsTokens.RadiusPopover)
        assertEquals(20.dp, SettingsTokens.RadiusPreviewCard)
        assertEquals(28.dp, SettingsTokens.RadiusDialog)
        assertEquals(999.dp, SettingsTokens.RadiusPill)
    }

    @Test
    fun testSettingsPageTitlesReflectConciseRedesign() {
        // v1.9.2 localized the settings pages: titles are string resources now.
        assertEquals(com.tavro.R.string.settings_page_playback_title, SettingsPage.Playback.titleRes)
        assertEquals(com.tavro.R.string.settings_appearance_title, SettingsPage.Appearance.titleRes)
        assertEquals(com.tavro.R.string.settings_page_integrations_title, SettingsPage.Integrations.titleRes)
        assertEquals(com.tavro.R.string.settings_storage_cache_title, SettingsPage.Storage.titleRes)
        assertEquals(com.tavro.R.string.settings_page_about_title, SettingsPage.About.titleRes)
    }

    @Test
    fun layoutRoutesAndSearchPointToDedicatedPages() {
        val pages = listOf(SettingsPage.Layout, SettingsPage.LayoutHome, SettingsPage.LayoutCards, SettingsPage.LayoutDetails)
        assertEquals(4, pages.map { it.route }.distinct().size)
        pages.forEach { page ->
            assertEquals(page, SettingsPage.fromRoute(page.route))
            assertEquals(SettingsCategory.General, page.category)
        }
        val search = com.tavro.ui.settings.search.getAllSettingsSearchEntries().associateBy { it.id }
        val expected = mapOf(
            "layout_settings" to SettingsPage.Layout,
            "catalog_region" to SettingsPage.LayoutHome,
            "section_header_style" to SettingsPage.LayoutHome,
            "top10_style" to SettingsPage.LayoutHome,
            "home_trailer_previews" to SettingsPage.LayoutHome,
            "card_scale" to SettingsPage.LayoutCards,
            "long_press_style" to SettingsPage.LayoutCards,
            "details_trailer_previews" to SettingsPage.LayoutDetails,
            "media_details_layout" to SettingsPage.LayoutDetails,
            "episode_layout" to SettingsPage.LayoutDetails,
            "app_language" to SettingsPage.Appearance,
            "typography_fonts" to SettingsPage.Appearance,
            "amoled_black" to SettingsPage.Appearance,
            "reduce_motion" to SettingsPage.Appearance,
            "haptic_feedback" to SettingsPage.Appearance
        )
        expected.forEach { (id, page) -> assertEquals(page, search.getValue(id).page) }
    }

    @Test
    fun testSettingsPageCategories() {
        assertEquals(SettingsCategory.General, SettingsPage.Playback.category)
        assertEquals(SettingsCategory.General, SettingsPage.Appearance.category)
        assertEquals(SettingsCategory.Ecosystem, SettingsPage.Integrations.category)
        assertEquals(SettingsCategory.Advanced, SettingsPage.Storage.category)
        assertEquals(SettingsCategory.About, SettingsPage.About.category)
    }

    @Test
    fun testSettingsTokensColorTransparencies() {
        // High-contrast white opacities
        assertEquals(0.96f, SettingsTokens.TextWhite96.alpha, 0.01f)
        assertEquals(0.88f, SettingsTokens.TextWhite88.alpha, 0.01f)
        assertEquals(0.82f, SettingsTokens.TextWhite82.alpha, 0.01f)
        assertEquals(0.72f, SettingsTokens.TextWhite72.alpha, 0.01f)
        assertEquals(0.54f, SettingsTokens.TextWhite54.alpha, 0.01f)
        assertEquals(0.45f, SettingsTokens.TextWhite45.alpha, 0.01f)
        assertEquals(0.42f, SettingsTokens.TextWhite42.alpha, 0.01f)
        assertEquals(0.40f, SettingsTokens.TextWhite40.alpha, 0.01f)
        assertEquals(0.30f, SettingsTokens.TextWhite30.alpha, 0.01f)

        // Borders & hairlines
        assertEquals(0.16f, SettingsTokens.HairlineBorder.alpha, 0.01f)
        assertEquals(0.32f, SettingsTokens.HairlineBorderBright.alpha, 0.01f)
        assertEquals(0.14f, SettingsTokens.HairlineDivider.alpha, 0.01f)
    }

    @Test
    fun testTraktAndSimklClientEndpoints() {
        assertEquals("https://api.trakt.tv", com.tavro.core.sync.trakt.TraktClient.BASE_URL)
        assertEquals("https://api.simkl.com", com.tavro.core.sync.simkl.SimklClient.BASE_URL)
    }

    @Test
    fun testIntegrationDialogTokensAndGeometry() {
        assertEquals(28.dp, com.tavro.ui.theme.TavroGlassTokens.RadiusDialog)
        assertEquals(24.dp, com.tavro.ui.theme.TavroGlassTokens.BlurRadius)
        assertEquals(0.5.dp, com.tavro.ui.theme.TavroGlassTokens.HairlineWidth)
        assertEquals(0.65f, com.tavro.ui.theme.TavroGlassTokens.ScrimAlpha, 0.001f)
        assertEquals(Color(0xFF0F1219), com.tavro.ui.theme.TavroGlassTokens.BaseDark)
        assertEquals(Color(0xFF0B0B0F), com.tavro.ui.theme.TavroGlassTokens.TextDark)
    }
}
