// TAVRO Slice C staging (sascio, 2026-12-30) LOCAL, compile UNVERIFIED.
// Patched copy of core-extraction/impl/common/PreferencesImpl.kt bound to
// canonical agentA API (PreferencesApi/PreferencesState, 52/52, defaults
// unchanged 54/54). Duplicate enum/state/interface decls DELETED here —
// canonical copies live in agentA PreferencesApi.kt (GlassStyle FROSTED/
// LIQUID id-based only). Slice C fixes: caption+typography persist (19
// keys), typography boolean type, legacy-recents enumeration (no invented
// key), named-store ctor type. Secrets via SecretStore (Slice B), keys
// unchanged. 56/139 keys not in state: see PARITY.md — not invented here.
package com.tavro.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PreferencesImpl(
    private val store: EnumerableKeyValueStore, // tavro_settings (named store)
    private val secrets: SecretStore,
) : PreferencesApi {
    private val _state = MutableStateFlow(PreferencesState())
    override val state: StateFlow<PreferencesState> = _state.asStateFlow()
    private val mutex = Mutex()

    override suspend fun load() = mutex.withLock {
        val migrated = store.getBoolean(K.V170_MIGRATED, false)
        _state.value = PreferencesState(
            // Core resolve*: before v1.7.0 migration glass=LIQUID, blur=true
            // regardless of stored values; setters also set the migrated flag.
            glassStyle = if (!migrated) GlassStyle.LIQUID
                else GlassStyle.fromId(store.getString(K.GLASS)),
            uiBlurEnabled = if (!migrated) true else store.getBoolean(K.BLUR, true),
            liquidGlassV170Migrated = migrated,
            amoledMode = store.getBoolean(K.AMOLED, true),
            reduceMotion = store.getBoolean(K.REDUCE_MOTION, false),
            hapticFeedbackEnabled = store.getBoolean(K.HAPTIC, true),
            appLanguageTag = store.getString(K.LANG) ?: "",
            navbarStyle = NavbarStyle.fromId(store.getString(K.NAVBAR)),
            cardScaleMode = CardScaleMode.fromId(store.getString(K.CARD_SCALE)),
            longPressStyleId = store.getString(K.LONG_PRESS),
            sectionLabelStyle = SectionLabelStyle.fromId(store.getString(K.SECTION_LABEL)),
            top10Style = Top10Style.fromId(store.getString(K.TOP10)),
            defaultQuality = store.getString(K.QUALITY) ?: "Auto",
            preferredAudioLanguage = store.getString(K.AUDIO_LANG) ?: "",
            preferredSubtitleLanguage = store.getString(K.SUB_LANG) ?: "",
            externalSubtitlesEnabled = store.getBoolean(K.EXT_SUBS, true),
            seekIntervalSeconds = store.getInt(K.SEEK, 10),
            countdownNextEpisodeSeconds = store.getInt(K.COUNTDOWN, 10),
            autoPlayNextEpisode = store.getBoolean(K.AUTOPLAY, true),
            autoSkipIntro = store.getBoolean(K.SKIP_INTRO, false),
            playerAspectRatio = store.getString(K.ASPECT) ?: "FIT",
            audioDecoderMode = store.getString(K.AUDIO_DECODER) ?: "",
            playerDecoderMode = store.getString(K.PLAYER_DECODER) ?: "",
            audioPassthroughEnabled = store.getBoolean(K.AUDIO_PASSTHROUGH, false),
            hardwareAccelerationEnabled = store.getBoolean(K.HW_ACCEL, true),
            playbackBufferSizeMb = store.getInt(K.BUFFER_MB, 50),
            debridEnabled = store.getBoolean(K.DEBRID_ON, false),
            activeDebridProvider = store.getString(K.DEBRID_PROVIDER) ?: "NONE",
            activeProvider = store.getString(K.ACTIVE_PROVIDER) ?: "",
            repositoryUrls = store.getStringSet(K.REPO_URLS),
            pendingDeletedAddonUrls = store.getStringSet(K.PENDING_DELETED_ADDONS),
            favoriteMediaIds = store.getString(K.FAVORITES)
                ?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet(),
            hiddenDefaultAvatarIds = store.getStringSet(K.HIDDEN_AVATARS),
            libraryLastTab = store.getInt(K.LIBRARY_TAB, 1),
            libraryOfflineOnly = store.getBoolean(K.LIBRARY_OFFLINE, false),
            firstRunCompleted = store.getBoolean(K.FIRST_RUN, false),
            firstDownloadAlertDismissed = store.getBoolean(K.FIRST_DL_ALERT, false),
            autoCheckUpdates = store.getBoolean(K.AUTO_UPDATE, true),
            includePrereleases = store.getBoolean(K.PRERELEASE, false),
            skippedUpdateVersion = store.getString(K.SKIPPED_VERSION) ?: "",
            lastAppVersion = store.getString(K.LAST_VERSION) ?: "",
            lastAppVersionCode = store.getInt(K.LAST_VERSION_CODE, 0),
            lastUpdateCheckTimestamp = store.getLong(K.LAST_UPDATE_CHECK, 0L),
            walkthroughCompletedVersion = store.getString(K.WALKTHROUGH) ?: "",
            traktScrobbleEnabled = store.getBoolean(K.TRAKT_SCROBBLE, true),
            simklScrobbleEnabled = store.getBoolean(K.SIMKL_SCROBBLE, true),
            customDownloadDir = store.getString(K.DOWNLOAD_DIR),
            homeTrailerPreview = TrailerPreviewSettings(
                store.getBoolean(K.HOME_TRAILER_ON, false),
                store.getBoolean(K.HOME_TRAILER_SOUND, false),
                store.getInt(K.HOME_TRAILER_DELAY, 0)),
            detailsTrailerPreview = TrailerPreviewSettings(
                store.getBoolean(K.DETAILS_TRAILER_ON, true),
                store.getBoolean(K.DETAILS_TRAILER_SOUND, false),
                store.getInt(K.DETAILS_TRAILER_DELAY, 0)),
            caption = CaptionState(
                fontSizeSp = store.getInt(K.SUB_SIZE, 18),
                color = store.getString(K.SUB_COLOR) ?: "WHITE",
                fontStyleId = store.getString(K.SUB_FONT),
                isBold = store.getBoolean(K.SUB_BOLD, true),
                edgeStyleId = store.getString(K.SUB_EDGE),
                backgroundStyleId = store.getString(K.SUB_BG_STYLE),
                backgroundOpacityPercent = store.getInt(K.SUB_BG_OPACITY, 60),
                animationStyleId = store.getString(K.SUB_ANIM),
                verticalPositionId = store.getString(K.SUB_VPOS),
                horizontalAlignId = store.getString(K.SUB_HALIGN),
                verticalOffsetPercent = store.getInt(K.SUB_VOFFSET, 6),
                legacyBackgroundEnabled = store.getBoolean(K.SUB_BG_ON, false),
                legacyOutline = store.getBoolean(K.SUB_OUTLINE, true)),
            typography = TypographyState(
                selectedFontId = store.getString(K.APP_FONT),
                useCondensedMetadata = if (store.hasKey(K.CONDENSED)) store.getBoolean(K.CONDENSED, false) else null,
                textScaleId = store.getString(K.TEXT_SCALE),
                customFontScopeId = store.getString(K.FONT_SCOPE),
                customFontsJson = store.getString(K.CUSTOM_FONTS),
                displayNormalizeEnabled = if (store.hasKey(K.DISPLAY_NORM)) store.getBoolean(K.DISPLAY_NORM, false) else null),
            mediaReactions = parseReactions(store.getString(K.MEDIA_REACTIONS)),
            contentRegionPresetsCsv = store.getString(K.REGION_PRESETS),
            contentRegionPresetId = store.getString(K.REGION_PRESET),
        )
    }

    private fun parseReactions(raw: String?): Map<String, String> =
        if (raw.isNullOrBlank()) emptyMap() else raw.split(";").mapNotNull {
            val p = it.split("="); if (p.size == 2 && p[0].isNotBlank()) p[0] to p[1] else null
        }.toMap()

    override suspend fun update(transform: (PreferencesState) -> PreferencesState) =
        mutex.withLock { val next = transform(_state.value); persist(next); _state.value = next }

    // Typography booleans are boolean keys in core (Slice C: load/persist
    // use get/putBoolean + hasKey for null; no getString dance).
    private suspend fun persist(s: PreferencesState) {
        store.putString(K.GLASS, s.glassStyle.id); store.putBoolean(K.AMOLED, s.amoledMode)
        store.putBoolean(K.BLUR, s.uiBlurEnabled); store.putBoolean(K.V170_MIGRATED, s.liquidGlassV170Migrated)
        store.putBoolean(K.REDUCE_MOTION, s.reduceMotion); store.putBoolean(K.HAPTIC, s.hapticFeedbackEnabled)
        store.putString(K.LANG, s.appLanguageTag); store.putString(K.NAVBAR, s.navbarStyle.id)
        store.putString(K.CARD_SCALE, s.cardScaleMode.id); store.putString(K.LONG_PRESS, s.longPressStyleId)
        store.putString(K.SECTION_LABEL, s.sectionLabelStyle.id); store.putString(K.TOP10, s.top10Style.id)
        store.putString(K.QUALITY, s.defaultQuality); store.putString(K.AUDIO_LANG, s.preferredAudioLanguage)
        store.putString(K.SUB_LANG, s.preferredSubtitleLanguage); store.putBoolean(K.EXT_SUBS, s.externalSubtitlesEnabled)
        store.putInt(K.SEEK, s.seekIntervalSeconds); store.putInt(K.COUNTDOWN, s.countdownNextEpisodeSeconds)
        store.putBoolean(K.AUTOPLAY, s.autoPlayNextEpisode); store.putBoolean(K.SKIP_INTRO, s.autoSkipIntro)
        store.putString(K.ASPECT, s.playerAspectRatio); store.putString(K.AUDIO_DECODER, s.audioDecoderMode)
        store.putString(K.PLAYER_DECODER, s.playerDecoderMode)
        store.putBoolean(K.AUDIO_PASSTHROUGH, s.audioPassthroughEnabled)
        store.putBoolean(K.HW_ACCEL, s.hardwareAccelerationEnabled); store.putInt(K.BUFFER_MB, s.playbackBufferSizeMb)
        store.putBoolean(K.DEBRID_ON, s.debridEnabled); store.putString(K.DEBRID_PROVIDER, s.activeDebridProvider)
        store.putString(K.ACTIVE_PROVIDER, s.activeProvider)
        store.putStringSet(K.REPO_URLS, s.repositoryUrls)
        store.putStringSet(K.PENDING_DELETED_ADDONS, s.pendingDeletedAddonUrls)
        store.putString(K.FAVORITES, s.favoriteMediaIds.joinToString(","))
        store.putStringSet(K.HIDDEN_AVATARS, s.hiddenDefaultAvatarIds)
        store.putInt(K.LIBRARY_TAB, s.libraryLastTab); store.putBoolean(K.LIBRARY_OFFLINE, s.libraryOfflineOnly)
        store.putBoolean(K.FIRST_RUN, s.firstRunCompleted); store.putBoolean(K.FIRST_DL_ALERT, s.firstDownloadAlertDismissed)
        store.putBoolean(K.AUTO_UPDATE, s.autoCheckUpdates); store.putBoolean(K.PRERELEASE, s.includePrereleases)
        store.putString(K.SKIPPED_VERSION, s.skippedUpdateVersion); store.putString(K.LAST_VERSION, s.lastAppVersion)
        store.putInt(K.LAST_VERSION_CODE, s.lastAppVersionCode)
        store.putLong(K.LAST_UPDATE_CHECK, s.lastUpdateCheckTimestamp)
        store.putString(K.WALKTHROUGH, s.walkthroughCompletedVersion)
        store.putBoolean(K.TRAKT_SCROBBLE, s.traktScrobbleEnabled); store.putBoolean(K.SIMKL_SCROBBLE, s.simklScrobbleEnabled)
        store.putString(K.DOWNLOAD_DIR, s.customDownloadDir)
        store.putBoolean(K.HOME_TRAILER_ON, s.homeTrailerPreview.enabled)
        store.putBoolean(K.HOME_TRAILER_SOUND, s.homeTrailerPreview.startWithSound)
        store.putInt(K.HOME_TRAILER_DELAY, s.homeTrailerPreview.delaySeconds)
        store.putBoolean(K.DETAILS_TRAILER_ON, s.detailsTrailerPreview.enabled)
        store.putBoolean(K.DETAILS_TRAILER_SOUND, s.detailsTrailerPreview.startWithSound)
        store.putInt(K.DETAILS_TRAILER_DELAY, s.detailsTrailerPreview.delaySeconds)
        store.putString(K.MEDIA_REACTIONS, s.mediaReactions.entries.joinToString(";") { "${it.key}=${it.value}" })
        store.putString(K.REGION_PRESETS, s.contentRegionPresetsCsv)
        store.putString(K.REGION_PRESET, s.contentRegionPresetId)
        // Slice C fix: caption 13 + typography 6 keys were load-only (update{}
        // silently dropped them). Written verbatim from state (round-trip
        // exact); core setter-level legacy sync (edge<->outline,
        // bg<->background_enabled) belongs to caption setters, which are not
        // in the 52-member API — not invented here. Null typography boolean
        // removes the key, preserving core absence (no default invented).
        store.putInt(K.SUB_SIZE, s.caption.fontSizeSp)
        store.putString(K.SUB_COLOR, s.caption.color)
        store.putString(K.SUB_FONT, s.caption.fontStyleId)
        store.putBoolean(K.SUB_BOLD, s.caption.isBold)
        store.putString(K.SUB_EDGE, s.caption.edgeStyleId)
        store.putString(K.SUB_BG_STYLE, s.caption.backgroundStyleId)
        store.putInt(K.SUB_BG_OPACITY, s.caption.backgroundOpacityPercent)
        store.putString(K.SUB_ANIM, s.caption.animationStyleId)
        store.putString(K.SUB_VPOS, s.caption.verticalPositionId)
        store.putString(K.SUB_HALIGN, s.caption.horizontalAlignId)
        store.putInt(K.SUB_VOFFSET, s.caption.verticalOffsetPercent)
        store.putBoolean(K.SUB_BG_ON, s.caption.legacyBackgroundEnabled)
        store.putBoolean(K.SUB_OUTLINE, s.caption.legacyOutline)
        store.putString(K.APP_FONT, s.typography.selectedFontId)
        if (s.typography.useCondensedMetadata == null) store.remove(K.CONDENSED)
        else store.putBoolean(K.CONDENSED, s.typography.useCondensedMetadata)
        store.putString(K.TEXT_SCALE, s.typography.textScaleId)
        store.putString(K.FONT_SCOPE, s.typography.customFontScopeId)
        store.putString(K.CUSTOM_FONTS, s.typography.customFontsJson)
        if (s.typography.displayNormalizeEnabled == null) store.remove(K.DISPLAY_NORM)
        else store.putBoolean(K.DISPLAY_NORM, s.typography.displayNormalizeEnabled)
    }

    override suspend fun setGlassStyle(v: GlassStyle) =
        update { it.copy(glassStyle = v, liquidGlassV170Migrated = true) }
    override suspend fun setAmoledMode(v: Boolean) = update { it.copy(amoledMode = v) }
    override suspend fun setUiBlurEnabled(v: Boolean) =
        update { it.copy(uiBlurEnabled = v, liquidGlassV170Migrated = true) }
    override suspend fun setDefaultQuality(v: String) = update { it.copy(defaultQuality = v) }
    override suspend fun setPlayerAspectRatio(v: String) = update { it.copy(playerAspectRatio = v) }
    override suspend fun setAudioDecoderMode(v: String) = update { it.copy(audioDecoderMode = v) }
    override suspend fun setAutoPlayNextEpisode(v: Boolean) = update { it.copy(autoPlayNextEpisode = v) }
    override suspend fun setFirstRunCompleted(v: Boolean) = update { it.copy(firstRunCompleted = v) }
    override suspend fun setWalkthroughCompletedVersion(v: String) =
        update { it.copy(walkthroughCompletedVersion = v) }
    override suspend fun setActiveProvider(v: String) = update { it.copy(activeProvider = v) }
    override suspend fun setActiveDebridProvider(v: String) = update { it.copy(activeDebridProvider = v) }
    override suspend fun setAppLanguageTag(v: String) = update { it.copy(appLanguageTag = v) }
    override suspend fun setCardScaleMode(v: CardScaleMode) = update { it.copy(cardScaleMode = v) }
    override suspend fun setContentRegionPresetsEncoded(v: String?) =
        update { it.copy(contentRegionPresetsCsv = v) }
    override suspend fun setFavorite(mediaId: String, isFavorite: Boolean) = update {
        it.copy(favoriteMediaIds = if (isFavorite) it.favoriteMediaIds + mediaId
            else it.favoriteMediaIds - mediaId) }
    override suspend fun setFavoritesBatch(mediaIds: Collection<String>, isFavorite: Boolean) = update {
        if (mediaIds.isEmpty()) it else it.copy(favoriteMediaIds =
            if (isFavorite) it.favoriteMediaIds + mediaIds else it.favoriteMediaIds - mediaIds.toSet()) }
    override suspend fun setDefaultAvatarHidden(id: String, hidden: Boolean) = update {
        it.copy(hiddenDefaultAvatarIds = if (hidden) it.hiddenDefaultAvatarIds + id
            else it.hiddenDefaultAvatarIds - id) }
    override suspend fun resetHiddenDefaultAvatars() = update { it.copy(hiddenDefaultAvatarIds = emptySet()) }
    override suspend fun addRepositoryUrl(url: String) = update {
        it.copy(repositoryUrls = it.repositoryUrls + url) }
    override suspend fun addPendingDeletedAddonUrl(url: String, addonType: String?) = update {
        val trimmed = url.trim(); if (trimmed.isBlank()) it else {
            val entry = if (!addonType.isNullOrBlank()) "$addonType|$trimmed" else trimmed
            // Core also dedupes by AddonRepository.normalizeAddonUrl (unfetched).
            it.copy(pendingDeletedAddonUrls = it.pendingDeletedAddonUrls
                .filterNot { e -> e.substringAfter('|', e).trim() == trimmed }.toSet() + entry)
        } }
    override suspend fun removePendingDeletedAddonUrl(url: String) = update {
        val trimmed = url.trim()
        it.copy(pendingDeletedAddonUrls = it.pendingDeletedAddonUrls
            .filterNot { e -> e.substringAfter('|', e).trim() == trimmed }.toSet()) }
    override suspend fun setTraktScrobbleEnabled(v: Boolean) = update { it.copy(traktScrobbleEnabled = v) }
    override suspend fun setSimklScrobbleEnabled(v: Boolean) = update { it.copy(simklScrobbleEnabled = v) }
    override suspend fun setCustomDownloadDir(path: String?) =
        update { it.copy(customDownloadDir = path?.takeIf { p -> p.isNotBlank() }) }
    override suspend fun setAutoCheckUpdates(v: Boolean) = update { it.copy(autoCheckUpdates = v) }
    override suspend fun setIncludePrereleases(v: Boolean) = update { it.copy(includePrereleases = v) }
    override suspend fun setLastAppVersion(v: String) = update { it.copy(lastAppVersion = v) }
    override suspend fun setFirstDownloadAlertDismissed(v: Boolean) =
        update { it.copy(firstDownloadAlertDismissed = v) }
    override suspend fun setMediaReaction(mediaId: String, reaction: String?) = update {
        it.copy(mediaReactions = if (reaction != null && reaction != "none")
            it.mediaReactions + (mediaId to reaction) else it.mediaReactions - mediaId) }

    private suspend fun legacyRecents(): String {
        // Slice C fix: invented "recent_searches_csv_claimed" marker DELETED
        // (not a core key). Legacy key seeds only until any per-profile key
        // exists — checked by enumeration (EnumerableKeyValueStore), which
        // is exactly the core rule. NOTE: remove/clear writes "" (key stays
        // present), so a cleared profile still blocks legacy re-seeding.
        val anyProfileKey = store.keysWithPrefix("recent_searches_csv_")
            .any { it != K.RECENT_LEGACY }
        return if (anyProfileKey) "" else store.getString(K.RECENT_LEGACY) ?: ""
    }
    override suspend fun recentSearchesForProfile(profileId: String): List<String> {
        val raw = store.getString("recent_searches_csv_$profileId") ?: legacyRecents()
        return if (raw.isBlank()) emptyList() else raw.split("\u001F").filter { it.isNotBlank() }
    }
    override suspend fun addRecentSearchForProfile(profileId: String, query: String) {
        val trimmed = query.trim(); if (trimmed.isBlank()) return
        val current = recentSearchesForProfile(profileId)
            .filter { !it.equals(trimmed, ignoreCase = true) }
        store.putString("recent_searches_csv_$profileId",
            (listOf(trimmed) + current.take(9)).joinToString("\u001F"))
    }
    override suspend fun removeRecentSearchForProfile(profileId: String, query: String) =
        store.putString("recent_searches_csv_$profileId",
            recentSearchesForProfile(profileId)
                .filter { !it.equals(query.trim(), ignoreCase = true) }.joinToString("\u001F"))
    override suspend fun clearRecentSearchesForProfile(profileId: String) =
        store.putString("recent_searches_csv_$profileId", "")
    override suspend fun restoreRecentSearchesForProfile(profileId: String, queries: List<String>) =
        store.putString("recent_searches_csv_$profileId", queries.joinToString("\u001F"))

    override suspend fun savedPlayerBrightness(): Pair<Float, Long> =
        store.getFloat(K.BRIGHTNESS, -1f) to store.getLong(K.BRIGHTNESS_AT, 0L)
    override suspend fun setSavedPlayerBrightness(brightness: Float, updatedAtMs: Long) {
        store.putFloat(K.BRIGHTNESS, brightness.coerceIn(0.01f, 1.0f))
        store.putLong(K.BRIGHTNESS_AT, updatedAtMs)
    }
    override suspend fun clearSavedPlayerBrightness() {
        store.remove(K.BRIGHTNESS); store.remove(K.BRIGHTNESS_AT)
    }

    override suspend fun realDebridApiKey() = secrets.get(K.REAL_DEBRID) ?: ""
    override suspend fun allDebridApiKey() = secrets.get(K.ALL_DEBRID) ?: ""
    override suspend fun torBoxApiKey() = secrets.get(K.TORBOX) ?: ""
    override suspend fun setRealDebridApiKey(key: String) = secrets.put(K.REAL_DEBRID, key)
    override suspend fun setAllDebridApiKey(key: String) = secrets.put(K.ALL_DEBRID, key)
    override suspend fun setTorBoxApiKey(key: String) = secrets.put(K.TORBOX, key)
    override suspend fun traktCodeVerifier() = secrets.get(K.TRAKT_VERIFIER) ?: ""
    override suspend fun setTraktCodeVerifier(v: String) = secrets.put(K.TRAKT_VERIFIER, v)
    override suspend fun clearTraktCodeVerifier() = secrets.put(K.TRAKT_VERIFIER, null)
    override suspend fun simklCodeVerifier() = secrets.get(K.SIMKL_VERIFIER) ?: ""
    override suspend fun setSimklCodeVerifier(v: String) = secrets.put(K.SIMKL_VERIFIER, v)
    override suspend fun clearSimklCodeVerifier() = secrets.put(K.SIMKL_VERIFIER, null)

    /** Core-exact key names + DataStore types (s=string,b=boolean,i=int,l=long,
     *  f=float,set=stringSet). Full 139-key list: RECONCILED.md. */
    private object K {
        const val GLASS = "glass_style" // s, id
        const val AMOLED = "amoled_mode" // b=true
        const val BLUR = "ui_blur_enabled" // b
        const val V170_MIGRATED = "liquid_glass_default_v170_migrated" // b
        const val REDUCE_MOTION = "reduce_motion"; const val HAPTIC = "haptic_feedback_enabled"
        const val LANG = "app_language_tag"; const val NAVBAR = "navbar_style"
        const val CARD_SCALE = "card_scale_mode"; const val LONG_PRESS = "long_press_style"
        const val SECTION_LABEL = "section_label_style"; const val TOP10 = "top_10_style"
        const val QUALITY = "default_quality"; const val AUDIO_LANG = "preferred_audio_language"
        const val SUB_LANG = "preferred_subtitle_language"; const val EXT_SUBS = "external_subtitles_enabled"
        const val SEEK = "seek_interval_seconds"; const val COUNTDOWN = "countdown_next_episode_seconds"
        const val AUTOPLAY = "auto_play_next_episode"; const val SKIP_INTRO = "auto_skip_intro"
        const val ASPECT = "player_aspect_ratio"; const val AUDIO_DECODER = "audio_decoder_mode"
        const val PLAYER_DECODER = "player_decoder_mode"; const val AUDIO_PASSTHROUGH = "audio_passthrough_enabled"
        const val HW_ACCEL = "hardware_acceleration_enabled"; const val BUFFER_MB = "playback_buffer_size_mb"
        const val DEBRID_ON = "debrid_enabled"; const val DEBRID_PROVIDER = "active_debrid_provider"
        const val ACTIVE_PROVIDER = "active_provider"; const val REPO_URLS = "repository_urls" // set
        const val PENDING_DELETED_ADDONS = "supabase_pending_deleted_addon_urls" // set
        const val FAVORITES = "favorite_media_ids" // s, comma-joined (NOT set)
        const val HIDDEN_AVATARS = "hidden_default_avatar_ids" // set
        const val LIBRARY_TAB = "library_last_tab"; const val LIBRARY_OFFLINE = "library_offline_only"
        const val FIRST_RUN = "first_run_completed"; const val FIRST_DL_ALERT = "first_download_alert_dismissed"
        const val AUTO_UPDATE = "auto_check_updates"; const val PRERELEASE = "include_prereleases"
        const val SKIPPED_VERSION = "skipped_update_version"; const val LAST_VERSION = "last_app_version"
        const val LAST_VERSION_CODE = "last_app_version_code"; const val LAST_UPDATE_CHECK = "last_update_check_timestamp"
        const val WALKTHROUGH = "walkthrough_completed_version" // s
        const val TRAKT_SCROBBLE = "trakt_scrobble_enabled"; const val SIMKL_SCROBBLE = "simkl_scrobble_enabled"
        const val DOWNLOAD_DIR = "custom_download_dir"
        const val HOME_TRAILER_ON = "home_trailer_enabled"; const val HOME_TRAILER_SOUND = "home_trailer_sound"
        const val HOME_TRAILER_DELAY = "home_trailer_delay"
        const val DETAILS_TRAILER_ON = "details_trailer_enabled"; const val DETAILS_TRAILER_SOUND = "details_trailer_sound"
        const val DETAILS_TRAILER_DELAY = "details_trailer_delay"
        const val MEDIA_REACTIONS = "media_reactions"; const val REGION_PRESETS = "content_region_presets"
        const val REGION_PRESET = "content_region_preset"; const val RECENT_LEGACY = "recent_searches_csv"
        const val BRIGHTNESS = "player_brightness_override"; const val BRIGHTNESS_AT = "player_brightness_updated_at_ms"
        const val SUB_SIZE = "subtitle_size_sp"; const val SUB_COLOR = "subtitle_color"
        const val SUB_FONT = "subtitle_font_style"; const val SUB_BOLD = "subtitle_bold"
        const val SUB_EDGE = "subtitle_edge_style"; const val SUB_BG_STYLE = "subtitle_bg_style"
        const val SUB_BG_OPACITY = "subtitle_bg_opacity"; const val SUB_ANIM = "subtitle_animation_style"
        const val SUB_VPOS = "subtitle_vertical_position"; const val SUB_HALIGN = "subtitle_horizontal_align"
        const val SUB_VOFFSET = "subtitle_vertical_offset_pct"; const val SUB_BG_ON = "subtitle_background_enabled"
        const val SUB_OUTLINE = "subtitle_outline"
        const val APP_FONT = "app_font_id"; const val CONDENSED = "use_condensed_metadata" // b in core
        const val TEXT_SCALE = "app_text_scale"; const val FONT_SCOPE = "custom_font_scope"
        const val CUSTOM_FONTS = "custom_fonts_json"; const val DISPLAY_NORM = "display_normalize_enabled" // b in core
        const val REAL_DEBRID = "real_debrid_api_key"; const val ALL_DEBRID = "all_debrid_api_key"
        const val TORBOX = "torbox_api_key"; const val TRAKT_VERIFIER = "trakt_code_verifier"
        const val SIMKL_VERIFIER = "simkl_code_verifier"
    }
}
