// TAVRO canonical core API surface (sascio). V2 is canonical; V1 deleted, no aliases.
package com.tavro.core

import kotlinx.coroutines.flow.StateFlow

/**
 * Canonical preferences API = former PreferencesApiV2/PreferencesStateV2
 * (piece2 PreferencesImpl.kt:23-189, reconciled vs main 67fd954, 139 keys),
 * renamed dropping the V2 suffix. V1 PreferencesApi/PreferencesState/
 * GlassStyle{OFF,FROSTED,LIQUID} DELETED, no typealias (incompatible:
 * walkthrough Int->String, nullable langs/provider, 38 fields added,
 * subtitleMode dropped, secret methods split per-provider).
 * Impl must delete its copies of every decl below and rename
 * PreferencesImpl : PreferencesApiV2 -> PreferencesApi (agentC patch).
 * GlassStyle here is the ONLY declaration (id-based, no OFF).
 */
enum class GlassStyle(val id: String) {
    FROSTED("frosted"), LIQUID("liquid");
    companion object { fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: LIQUID }
}
enum class CardScaleMode(val id: String, val verticalFactor: Float, val horizontalFactor: Float) {
    FLAGSHIP("flagship", 1.74f, 1.38f), BALANCED("balanced", 1.5f, 1.25f),
    COMPACT("compact", 1.0f, 1.0f);
    companion object { fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: FLAGSHIP }
}
enum class NavbarStyle(val id: String) {
    FLOATING("floating"),
    @Deprecated("Removed in core; fromId always FLOATING") DOCKED("docked");
    companion object { fun fromId(id: String?): NavbarStyle = FLOATING }
}
enum class SectionLabelStyle(val id: String) {
    AccentBar("accent_bar"), Eyebrow("eyebrow"), RuleLine("rule_line");
    companion object { fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: AccentBar }
}
enum class Top10Style(val id: String) {
    PosterTinted("poster_tinted"), CinemaOutline("cinema_outline");
    companion object {
        fun fromId(id: String?) = when (id) {
            CinemaOutline.id, "glass_tab" -> CinemaOutline; else -> PosterTinted
        }
    }
}

/** Core: com.tavro.core.trailer.TrailerPreviewSettings (home enabled=false,
 *  details enabled=true; both sound=false, delaySeconds=0). */
data class TrailerPreviewSettings(
    val enabled: Boolean = false, val startWithSound: Boolean = false,
    val delaySeconds: Int = 0,
)

/** Caption fields are individual subtitle_* keys, NOT one encoded blob.
 *  Enum types live in com.tavro.ui.player.subtitles (CaptionFontStyle/
 *  EdgeStyle/BackgroundStyle/AnimationStyle/VerticalPosition/HorizontalAlign)
 *  — entries NOT yet fetched, so ids stay String here. Defaults core-exact:
 *  size 18, color "WHITE", bold true, bgOpacity 60, verticalOffset 6;
 *  edge/bg fall back from legacy subtitle_outline/subtitle_background_enabled. */
data class CaptionState(
    val fontSizeSp: Int = 18, val color: String = "WHITE",
    val fontStyleId: String? = null, val isBold: Boolean = true,
    val edgeStyleId: String? = null, val backgroundStyleId: String? = null,
    val backgroundOpacityPercent: Int = 60, val animationStyleId: String? = null,
    val verticalPositionId: String? = null, val horizontalAlignId: String? = null,
    val verticalOffsetPercent: Int = 6,
    val legacyBackgroundEnabled: Boolean = false, val legacyOutline: Boolean = true,
)

/** Typography = 6 keys (app_font_id, use_condensed_metadata, app_text_scale,
 *  custom_font_scope, custom_fonts_json, display_normalize_enabled) merged
 *  with AppFontManager sync state; AppTextScale/CustomFontScope entries and
 *  sync defaults NOT yet fetched — ids/nullable here, do not invent defaults. */
data class TypographyState(
    val selectedFontId: String? = null, val useCondensedMetadata: Boolean? = null,
    val textScaleId: String? = null, val customFontScopeId: String? = null,
    val customFontsJson: String? = null, val displayNormalizeEnabled: Boolean? = null,
)

data class PreferencesState(
    val glassStyle: GlassStyle = GlassStyle.LIQUID,
    val amoledMode: Boolean = true,                 // core default TRUE (V1 draft had false)
    val uiBlurEnabled: Boolean = true,
    val liquidGlassV170Migrated: Boolean = false,   // gates glass/blur resolution
    val reduceMotion: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val appLanguageTag: String = "",                // core: AppLanguage.fromTag(raw).tag; raw default via AppLocaleManager (unfetched)
    val navbarStyle: NavbarStyle = NavbarStyle.FLOATING,
    val cardScaleMode: CardScaleMode = CardScaleMode.FLAGSHIP,
    val longPressStyleId: String? = null,           // LongPressSheetStyle entries unfetched
    val sectionLabelStyle: SectionLabelStyle = SectionLabelStyle.AccentBar,
    val top10Style: Top10Style = Top10Style.PosterTinted,
    val defaultQuality: String = "Auto",            // draft "auto" WRONG
    val preferredAudioLanguage: String = "",        // core Flow<String>, not nullable
    val preferredSubtitleLanguage: String = "",
    val externalSubtitlesEnabled: Boolean = true,
    val seekIntervalSeconds: Int = 10,
    val countdownNextEpisodeSeconds: Int = 10,
    val autoPlayNextEpisode: Boolean = true,
    val autoSkipIntro: Boolean = false,
    val playerAspectRatio: String = "FIT",          // draft "fit" WRONG
    val audioDecoderMode: String = "",              // core normalizes via AudioDecoderMode.fromPreference().prefValue (unfetched)
    val playerDecoderMode: String = "",             // VideoDecoderMode.fromPreference(explicit, hwEnabled).prefValue (unfetched)
    val audioPassthroughEnabled: Boolean = false,
    val hardwareAccelerationEnabled: Boolean = true,
    val playbackBufferSizeMb: Int = 50,             // draft 0 WRONG
    val debridEnabled: Boolean = false,
    val activeDebridProvider: String = "NONE",      // draft null WRONG
    val activeProvider: String = "",                // plugin provider, separate key active_provider
    val repositoryUrls: Set<String> = emptySet(),   // stringSet key; core Flow<Set<String>>
    val pendingDeletedAddonUrls: Set<String> = emptySet(), // entries may be "addonType|url"
    val favoriteMediaIds: Set<String> = emptySet(), // stored as comma-joined STRING, not stringSet
    val hiddenDefaultAvatarIds: Set<String> = emptySet(), // stringSet key
    val libraryLastTab: Int = 1,                    // core Int (draft String? WRONG)
    val libraryOfflineOnly: Boolean = false,
    val firstRunCompleted: Boolean = false,
    val firstDownloadAlertDismissed: Boolean = false,
    val autoCheckUpdates: Boolean = true,
    val includePrereleases: Boolean = false,
    val skippedUpdateVersion: String = "",          // core Flow<String>
    val lastAppVersion: String = "",
    val lastAppVersionCode: Int = 0,
    val lastUpdateCheckTimestamp: Long = 0L,
    val walkthroughCompletedVersion: String = "",   // core String (draft Int WRONG)
    val traktScrobbleEnabled: Boolean = true,       // core default TRUE (draft false WRONG)
    val simklScrobbleEnabled: Boolean = true,
    val customDownloadDir: String? = null,
    val homeTrailerPreview: TrailerPreviewSettings = TrailerPreviewSettings(enabled = false),
    val detailsTrailerPreview: TrailerPreviewSettings = TrailerPreviewSettings(enabled = true),
    val caption: CaptionState = CaptionState(),
    val typography: TypographyState = TypographyState(),
    val mediaReactions: Map<String, String> = emptyMap(), // "mediaId=reaction;..." string
    val contentRegionPresetsCsv: String? = null,    // ContentRegionPreset.encodeList; entries unfetched (GLOBAL known)
    val contentRegionPresetId: String? = null,      // legacy single, first of list
)

interface PreferencesApi {
    val state: StateFlow<PreferencesState>
    suspend fun load()
    suspend fun update(transform: (PreferencesState) -> PreferencesState)
    suspend fun setGlassStyle(v: GlassStyle); suspend fun setAmoledMode(v: Boolean)
    suspend fun setUiBlurEnabled(v: Boolean); suspend fun setDefaultQuality(v: String)
    suspend fun setPlayerAspectRatio(v: String); suspend fun setAudioDecoderMode(v: String)
    suspend fun setAutoPlayNextEpisode(v: Boolean); suspend fun setFirstRunCompleted(v: Boolean)
    suspend fun setWalkthroughCompletedVersion(v: String)
    suspend fun setActiveProvider(v: String)               // active_provider
    suspend fun setActiveDebridProvider(v: String)         // active_debrid_provider
    suspend fun setAppLanguageTag(v: String); suspend fun setCardScaleMode(v: CardScaleMode)
    suspend fun setContentRegionPresetsEncoded(v: String?)
    suspend fun setFavorite(mediaId: String, isFavorite: Boolean)
    suspend fun setFavoritesBatch(mediaIds: Collection<String>, isFavorite: Boolean)
    suspend fun setDefaultAvatarHidden(id: String, hidden: Boolean)
    suspend fun resetHiddenDefaultAvatars()
    suspend fun addRepositoryUrl(url: String)
    suspend fun addPendingDeletedAddonUrl(url: String, addonType: String? = null)
    suspend fun removePendingDeletedAddonUrl(url: String)
    suspend fun setTraktScrobbleEnabled(v: Boolean); suspend fun setSimklScrobbleEnabled(v: Boolean)
    suspend fun setCustomDownloadDir(path: String?)
    suspend fun setAutoCheckUpdates(v: Boolean); suspend fun setIncludePrereleases(v: Boolean)
    suspend fun setLastAppVersion(v: String)
    suspend fun setFirstDownloadAlertDismissed(v: Boolean)
    suspend fun setMediaReaction(mediaId: String, reaction: String?)
    // Recent searches: key "recent_searches_csv_<profileId>", U+001F-joined,
    // newest first, cap 10, case-insensitive dedupe, trimmed. Legacy
    // "recent_searches_csv" seeds ONLY first profile to touch search.
    suspend fun recentSearchesForProfile(profileId: String): List<String>
    suspend fun addRecentSearchForProfile(profileId: String, query: String)
    suspend fun removeRecentSearchForProfile(profileId: String, query: String)
    suspend fun clearRecentSearchesForProfile(profileId: String)
    suspend fun restoreRecentSearchesForProfile(profileId: String, queries: List<String>)
    // Brightness is GLOBAL (not per-media): player_brightness_override (Float,
    // clamp 0.01..1.0, absent=-1f) + player_brightness_updated_at_ms.
    suspend fun savedPlayerBrightness(): Pair<Float, Long>
    suspend fun setSavedPlayerBrightness(brightness: Float, updatedAtMs: Long)
    suspend fun clearSavedPlayerBrightness()
    // Secrets: core stores these PLAIN in DataStore ("" default); only Supabase
    // tokens are Keystore-encrypted. Android SecretStore must read plain keys.
    suspend fun realDebridApiKey(): String; suspend fun allDebridApiKey(): String
    suspend fun torBoxApiKey(): String
    suspend fun setRealDebridApiKey(key: String); suspend fun setAllDebridApiKey(key: String)
    suspend fun setTorBoxApiKey(key: String)
    suspend fun traktCodeVerifier(): String; suspend fun setTraktCodeVerifier(v: String)
    suspend fun clearTraktCodeVerifier()
    suspend fun simklCodeVerifier(): String; suspend fun setSimklCodeVerifier(v: String)
    suspend fun clearSimklCodeVerifier()
}
