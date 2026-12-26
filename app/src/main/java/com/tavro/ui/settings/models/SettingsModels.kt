package com.tavro.ui.settings.models

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.tavro.R
import com.tavro.data.profile.UserProfile

enum class SettingsCategory(
    @StringRes val titleRes: Int,
    val icon: ImageVector,
    @StringRes val descriptionRes: Int
) {
    Account(
        titleRes = R.string.settings_cat_account_title,
        icon = androidx.compose.material.icons.Icons.Outlined.AccountCircle,
        descriptionRes = R.string.settings_cat_account_desc
    ),
    General(
        titleRes = R.string.settings_cat_general_title,
        icon = androidx.compose.material.icons.Icons.Outlined.Settings,
        descriptionRes = R.string.settings_cat_general_desc
    ),
    Ecosystem(
        titleRes = R.string.settings_cat_ecosystem_title,
        icon = androidx.compose.material.icons.Icons.Outlined.Extension,
        descriptionRes = R.string.settings_cat_ecosystem_desc
    ),
    Advanced(
        titleRes = R.string.settings_cat_advanced_title,
        icon = androidx.compose.material.icons.Icons.Outlined.Storage,
        descriptionRes = R.string.settings_cat_advanced_desc
    ),
    About(
        titleRes = R.string.settings_section_about,
        icon = androidx.compose.material.icons.Icons.Outlined.Info,
        descriptionRes = R.string.settings_cat_about_desc
    )
}

enum class SettingsPage(
    val route: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val category: SettingsCategory,
    val icon: ImageVector
) {
    Account(
        route = "settings/account",
        titleRes = R.string.settings_page_account_title,
        subtitleRes = R.string.settings_page_account_subtitle,
        category = SettingsCategory.Account,
        icon = Icons.Outlined.AccountCircle
    ),
    Playback(
        route = "settings/playback",
        titleRes = R.string.settings_page_playback_title,
        subtitleRes = R.string.settings_page_playback_subtitle,
        category = SettingsCategory.General,
        icon = androidx.compose.material.icons.Icons.Outlined.PlayArrow
    ),
    Appearance(
        route = "settings/appearance",
        titleRes = R.string.settings_appearance_title,
        subtitleRes = R.string.settings_page_appearance_subtitle,
        category = SettingsCategory.General,
        icon = androidx.compose.material.icons.Icons.Outlined.Tune
    ),
    Layout(
        route = "settings/layout",
        titleRes = R.string.settings_layout_title,
        subtitleRes = R.string.settings_page_layout_subtitle,
        category = SettingsCategory.General,
        icon = Icons.Outlined.Widgets
    ),
    LayoutHome(
        route = "settings/layout/home",
        titleRes = R.string.settings_trailer_home_layout,
        subtitleRes = R.string.settings_layout_home_subtitle,
        category = SettingsCategory.General,
        icon = Icons.Outlined.Widgets
    ),
    LayoutCards(
        route = "settings/layout/cards",
        titleRes = R.string.settings_layout_cards_title,
        subtitleRes = R.string.settings_layout_cards_subtitle,
        category = SettingsCategory.General,
        icon = Icons.Outlined.Widgets
    ),
    LayoutDetails(
        route = "settings/layout/details",
        titleRes = R.string.settings_trailer_detail_page,
        subtitleRes = R.string.settings_layout_details_subtitle,
        category = SettingsCategory.General,
        icon = Icons.Outlined.Widgets
    ),
    Integrations(
        route = "settings/integrations",
        titleRes = R.string.settings_page_integrations_title,
        subtitleRes = R.string.settings_page_integrations_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.Cable
    ),
    Plugins(
        route = "settings/plugins",
        titleRes = R.string.settings_page_plugins_title,
        subtitleRes = R.string.settings_page_plugins_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.Extension
    ),
    TvCompanion(
        route = "settings/tv_companion",
        titleRes = R.string.settings_page_tv_title,
        subtitleRes = R.string.settings_page_tv_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.Tv
    ),
    Gifts(
        route = "settings/gifts",
        titleRes = R.string.settings_page_gifts_title,
        subtitleRes = R.string.settings_page_gifts_subtitle,
        category = SettingsCategory.Ecosystem,
        icon = androidx.compose.material.icons.Icons.Outlined.CardGiftcard
    ),
    Storage(
        route = "settings/storage",
        titleRes = R.string.settings_storage_cache_title,
        subtitleRes = R.string.settings_page_storage_subtitle,
        category = SettingsCategory.Advanced,
        icon = androidx.compose.material.icons.Icons.Outlined.Storage
    ),
    HelpFeedback(
        route = "settings/help_feedback",
        titleRes = R.string.settings_page_help_feedback_title,
        subtitleRes = R.string.settings_page_help_feedback_subtitle,
        category = SettingsCategory.About,
        icon = androidx.compose.material.icons.Icons.Outlined.SupportAgent
    ),
    Updates(
        route = "settings/updates",
        titleRes = R.string.settings_page_updates_title,
        subtitleRes = R.string.settings_page_updates_subtitle,
        category = SettingsCategory.About,
        icon = androidx.compose.material.icons.Icons.Outlined.SystemUpdateAlt
    ),
    About(
        route = "settings/about",
        titleRes = R.string.settings_page_about_title,
        subtitleRes = R.string.settings_page_about_subtitle,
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
