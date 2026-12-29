package com.tavro.ui.settings.models

import tavro.generated.resources.Res
import tavro.generated.resources.settings_appearance_title
import tavro.generated.resources.settings_cat_about_desc
import tavro.generated.resources.settings_cat_account_desc
import tavro.generated.resources.settings_cat_account_title
import tavro.generated.resources.settings_cat_advanced_desc
import tavro.generated.resources.settings_cat_advanced_title
import tavro.generated.resources.settings_cat_ecosystem_desc
import tavro.generated.resources.settings_cat_ecosystem_title
import tavro.generated.resources.settings_cat_general_desc
import tavro.generated.resources.settings_cat_general_title
import tavro.generated.resources.settings_layout_cards_subtitle
import tavro.generated.resources.settings_layout_cards_title
import tavro.generated.resources.settings_layout_details_subtitle
import tavro.generated.resources.settings_layout_home_subtitle
import tavro.generated.resources.settings_layout_title
import tavro.generated.resources.settings_page_about_subtitle
import tavro.generated.resources.settings_page_about_title
import tavro.generated.resources.settings_page_account_subtitle
import tavro.generated.resources.settings_page_account_title
import tavro.generated.resources.settings_page_appearance_subtitle
import tavro.generated.resources.settings_page_gifts_subtitle
import tavro.generated.resources.settings_page_gifts_title
import tavro.generated.resources.settings_page_help_feedback_subtitle
import tavro.generated.resources.settings_page_help_feedback_title
import tavro.generated.resources.settings_page_integrations_subtitle
import tavro.generated.resources.settings_page_integrations_title
import tavro.generated.resources.settings_page_layout_subtitle
import tavro.generated.resources.settings_page_playback_subtitle
import tavro.generated.resources.settings_page_playback_title
import tavro.generated.resources.settings_page_plugins_subtitle
import tavro.generated.resources.settings_page_plugins_title
import tavro.generated.resources.settings_page_storage_subtitle
import tavro.generated.resources.settings_page_tv_subtitle
import tavro.generated.resources.settings_page_tv_title
import tavro.generated.resources.settings_page_updates_subtitle
import tavro.generated.resources.settings_page_updates_title
import tavro.generated.resources.settings_section_about
import tavro.generated.resources.settings_storage_cache_title
import tavro.generated.resources.settings_trailer_detail_page
import tavro.generated.resources.settings_trailer_home_layout

import org.jetbrains.compose.resources.StringResource

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.tavro.data.profile.UserProfile

enum class SettingsCategory(
    val titleRes: StringResource,
    val icon: ImageVector,
    val descriptionRes: StringResource
) {
    Account(
        titleRes = Res.string.settings_cat_account_title,
        icon = androidx.compose.material.icons.Icons.Outlined.AccountCircle,
        descriptionRes = Res.string.settings_cat_account_desc
    ),
    General(
        titleRes = Res.string.settings_cat_general_title,
        icon = androidx.compose.material.icons.Icons.Outlined.Settings,
        descriptionRes = Res.string.settings_cat_general_desc
    ),
    Ecosystem(
        titleRes = Res.string.settings_cat_ecosystem_title,
        icon = androidx.compose.material.icons.Icons.Outlined.Extension,
        descriptionRes = Res.string.settings_cat_ecosystem_desc
    ),
    Advanced(
        titleRes = Res.string.settings_cat_advanced_title,
        icon = androidx.compose.material.icons.Icons.Outlined.Storage,
        descriptionRes = Res.string.settings_cat_advanced_desc
    ),
    About(
        titleRes = Res.string.settings_section_about,
        icon = androidx.compose.material.icons.Icons.Outlined.Info,
        descriptionRes = Res.string.settings_cat_about_desc
    )
}

enum class SettingsPage(
    val route: String,
    val titleRes: StringResource,
    val subtitleRes: StringResource,
    val category: SettingsCategory,
    val icon: ImageVector
) {
    Account(
        route = "settings/account",
        titleRes = Res.string.settings_page_account_title,
        subtitleRes = Res.string.settings_page_account_subtitle,
        category = SettingsCategory.Account,
        icon = Icons.Outlined.AccountCircle
    ),
    Playback(
        route = "settings/playback",
        titleRes = Res.string.settings_page_playback_title,
        subtitleRes = Res.string.settings_page_playback_subtitle,
        category = SettingsCategory.General,
        icon = androidx.compose.material.icons.Icons.Outlined.PlayArrow
    ),
    Appearance(
        route = "settings/appearance",
        titleRes = Res.string.settings_appearance_title,
        subtitleRes = Res.string.settings_page_appearance_subtitle,
        category = SettingsCategory.General,
        icon = androidx.compose.material.icons.Icons.Outlined.Tune
    ),
    Layout(
        route = "settings/layout",
        titleRes = Res.string.settings_layout_title,
        subtitleRes = Res.string.settings_page_layout_subtitle,
        category = SettingsCategory.General,
        icon = Icons.Outlined.Widgets
    ),
    LayoutHome(
        route = "settings/layout/home",
        titleRes = Res.string.settings_trailer_home_layout,
        subtitleRes = Res.string.settings_layout_home_subtitle,
        category = SettingsCategory.General,
        icon = Icons.Outlined.Widgets
    ),
    LayoutCards(
        route = "settings/layout/cards",
        titleRes = Res.string.settings_layout_cards_title,
        subtitleRes = Res.string.settings_layout_cards_subtitle,
        category = SettingsCategory.General,
        icon = Icons.Outlined.Widgets
    ),
    LayoutDetails(
        route = "settings/layout/details",
        titleRes = Res.string.settings_trailer_detail_page,
        subtitleRes = Res.string.settings_layout_details_subtitle,
        category = SettingsCategory.General,
        icon = Icons.Outlined.Widgets
    ),
    Integrations(
        route = "settings/integrations",
        titleRes = Res.string.settings_page_integrations_title,
        subtitleRes = Res.string.settings_page_integrations_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.Cable
    ),
    Plugins(
        route = "settings/plugins",
        titleRes = Res.string.settings_page_plugins_title,
        subtitleRes = Res.string.settings_page_plugins_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.Extension
    ),
    TvCompanion(
        route = "settings/tv_companion",
        titleRes = Res.string.settings_page_tv_title,
        subtitleRes = Res.string.settings_page_tv_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.Tv
    ),
    Gifts(
        route = "settings/gifts",
        titleRes = Res.string.settings_page_gifts_title,
        subtitleRes = Res.string.settings_page_gifts_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.CardGiftcard
    ),
    Storage(
        route = "settings/storage",
        titleRes = Res.string.settings_storage_cache_title,
        subtitleRes = Res.string.settings_page_storage_subtitle,
        category = SettingsCategory.Advanced,
        icon = androidx.compose.material.icons.Icons.Outlined.Storage
    ),
    HelpFeedback(
        route = "settings/help_feedback",
        titleRes = Res.string.settings_page_help_feedback_title,
        subtitleRes = Res.string.settings_page_help_feedback_subtitle,
        category = SettingsCategory.About,
        icon = androidx.compose.material.icons.Icons.Outlined.SupportAgent
    ),
    Updates(
        route = "settings/updates",
        titleRes = Res.string.settings_page_updates_title,
        subtitleRes = Res.string.settings_page_updates_subtitle,
        category = SettingsCategory.About,
        icon = androidx.compose.material.icons.Icons.Outlined.SystemUpdateAlt
    ),
    About(
        route = "settings/about",
        titleRes = Res.string.settings_page_about_title,
        subtitleRes = Res.string.settings_page_about_subtitle,
        category = SettingsCategory.About,
        icon = androidx.compose.material.icons.Icons.Outlined.Info
    );

    companion object {
        fun fromRoute(route: String?): SettingsPage? = entries.firstOrNull { it.route == route }
    }
}

fun SettingsPage.isVisibleFor(profile: UserProfile): Boolean {
    if (profile.isKids) {
        return this != SettingsPage.Integrations &&
               this != SettingsPage.Plugins &&
               this != SettingsPage.TvCompanion
    }
    return true
}

data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val description: String,
    val category: SettingsCategory,
    val page: SettingsPage,
    val keywords: List<String>,
    val icon: ImageVector
) {
    val searchableText: String = (listOf(title, description, category.name, page.name) + keywords)
        .joinToString(" ")
        .lowercase()
}
