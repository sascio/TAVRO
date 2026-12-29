package com.tavro.ui.settings.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tavro.R
import com.tavro.ui.icons.LucideIcons
import com.tavro.ui.icons.TavroIconSet
import com.tavro.ui.settings.models.SettingsCategory
import com.tavro.ui.settings.models.SettingsPage
import com.tavro.ui.settings.models.SettingsSearchEntry
import com.tavro.ui.theme.*

fun getAllSettingsSearchEntries(): List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        id = "tavro_account",
        title = "Account",
        description = "Account and sync status",
        category = SettingsCategory.Account,
        page = SettingsPage.Account,
        keywords = listOf("sign in", "login", "signup", "google", "email", "password", "cloud sync", "account"),
        icon = TavroIconSet.Outlined.AccountCircle
    ),
    // Playback
    SettingsSearchEntry(
        id = "stream_quality",
        title = "Default Stream Quality",
        description = "Set preferred resolution (Auto, 1080p, 720p, 480p)",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("resolution", "quality", "1080p", "4k", "auto"),
        icon = TavroIconSet.Outlined.HighQuality
    ),
    SettingsSearchEntry(
        id = "buffer_size",
        title = "Video Buffer Size",
        description = "Adjust pre-loaded memory buffer (clamped to device RAM)",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("buffer", "ram", "memory", "preload", "lag", "stutter"),
        icon = TavroIconSet.Outlined.Storage
    ),
    SettingsSearchEntry(
        id = "seek_interval",
        title = "Seek Interval",
        description = "Double tap forward/backward skip duration (5s, 10s, 15s, 30s)",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("seek", "skip", "fast forward", "rewind", "double tap"),
        icon = LucideIcons.FastForward
    ),
    SettingsSearchEntry(
        id = "auto_play_next",
        title = "Auto-Play Next Episode",
        description = "Automatically queue next chapter when episode concludes",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("autoplay", "next", "binge", "episode"),
        icon = TavroIconSet.Outlined.PlayCircleOutline
    ),
    SettingsSearchEntry(
        id = "auto_skip_intro",
        title = "Auto-Skip Intro",
        description = "Skip title and opening sequence credits automatically",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("skip", "intro", "opening", "credits"),
        icon = TavroIconSet.Outlined.SkipNext
    ),
    SettingsSearchEntry(
        id = "subtitles",
        title = "Subtitles & Captions Styling",
        description = "Customize caption presets, font, color, edge outline, backdrop, animation, and placement",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf(
            "subtitles", "captions", "font", "size", "color", "opensubtitles",
            "animation", "fade", "slide", "wipe", "placement", "position", "top", "bottom",
            "align", "height", "offset", "outline", "shadow", "glass", "preset"
        ),
        icon = TavroIconSet.Outlined.Subtitles
    ),
    SettingsSearchEntry(
        id = "hardware_accel",
        title = "Hardware Video Acceleration",
        description = "GPU decoding acceleration for HEVC and 4K streams (restart required)",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("hardware", "gpu", "decoder", "tunneling", "acceleration", "hevc"),
        icon = TavroIconSet.Outlined.Speed
    ),
    SettingsSearchEntry(
        id = "audio_passthrough",
        title = "Audio Passthrough",
        description = "Direct digital bitstream multichannel pass-through to AV receiver",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("audio", "sound", "passthrough", "surround", "dolby", "atmos", "dts", "receiver", "bitstream"),
        icon = TavroIconSet.Outlined.Cable
    ),
    SettingsSearchEntry(
        id = "preferred_audio_language",
        title = "Preferred Audio Language",
        description = "Auto-select this language for audio tracks whenever the source provides it",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("audio language", "audio track", "dub", "preferred audio", "japanese", "hindi", "tamil", "language"),
        icon = TavroIconSet.Outlined.GraphicEq
    ),
    SettingsSearchEntry(
        id = "preferred_subtitle_language",
        title = "Preferred Subtitle Language",
        description = "Auto-select this language for subtitles whenever the source provides it",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("subtitle language", "subtitles", "captions", "preferred subtitle", "language"),
        icon = TavroIconSet.Outlined.Subtitles
    ),
    SettingsSearchEntry(
        id = "subtitle_mode",
        title = "Subtitle Mode",
        description = "Off, preferred language, original language, or first available",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("subtitle mode", "subtitles off", "first available", "original language", "auto subtitles"),
        icon = TavroIconSet.Outlined.Tune
    ),

    // Appearance & Layout
    SettingsSearchEntry(
        id = "layout_settings",
        title = "Layout",
        description = "Home layout, poster cards, detail and episode screens",
        category = SettingsCategory.General,
        page = SettingsPage.Layout,
        keywords = listOf("layout", "home", "poster", "details", "cards"),
        icon = TavroIconSet.Outlined.Widgets
    ),
    SettingsSearchEntry(
        id = "episode_layout",
        title = "Episode Layout",
        description = "Horizontal or vertical episode cards",
        category = SettingsCategory.General,
        page = SettingsPage.LayoutDetails,
        keywords = listOf("episode", "layout", "horizontal", "vertical"),
        icon = TavroIconSet.Outlined.Widgets
    ),
    SettingsSearchEntry(
        id = "app_language",
        title = "App Language",
        description = "Switch display language across English, Hindi, Spanish, Portuguese, Arabic, French, Indonesian, or Turkish",
        category = SettingsCategory.General,
        page = SettingsPage.Appearance,
        keywords = listOf("language", "locale", "hindi", "spanish", "arabic", "french", "portuguese", "indonesian", "turkish", "english", "rtl", "translation"),
        icon = TavroIconSet.Outlined.Language
    ),
    SettingsSearchEntry(
        id = "catalog_region",
        title = "Catalog Regions",
        description = "Blend up to 4 countries or languages into your Home feed",
        category = SettingsCategory.General,
        page = SettingsPage.LayoutHome,
        keywords = listOf("region", "country", "language", "catalog", "blend", "multi", "india", "korea", "japan", "content", "discovery"),
        icon = TavroIconSet.Outlined.Public
    ),
    SettingsSearchEntry(
        id = "typography_fonts",
        title = "Typography & Fonts",
        description = "Switch between Cinema Mix, Inter Classic, JetBrains, Serif, or import .ttf/.otf files",
        category = SettingsCategory.General,
        page = SettingsPage.Appearance,
        keywords = listOf("font", "typography", "typeface", "inter", "jetbrains", "oswald", "serif", "custom", "ttf", "otf", "text size", "scale", "normalize"),
        icon = TavroIconSet.Outlined.TextFields
    ),
    SettingsSearchEntry(
        id = "section_header_style",
        title = "Section Header Style",
        description = "Switch catalog section ornamentation (Accent bar, Eyebrow, Rule line)",
        category = SettingsCategory.General,
        page = SettingsPage.LayoutHome,
        keywords = listOf("header", "section", "accent bar", "eyebrow", "rule line", "divider", "ornamentation"),
        icon = TavroIconSet.Outlined.Widgets
    ),
    SettingsSearchEntry(
        id = "amoled_black",
        title = "AMOLED True Black",
        description = "Pure pitch-black background with zero atmospheric color haze for OLED displays",
        category = SettingsCategory.General,
        page = SettingsPage.Appearance,
        keywords = listOf("amoled", "black", "oled", "true black", "pitch black", "haze", "contrast"),
        icon = TavroIconSet.Outlined.LightMode
    ),
    SettingsSearchEntry(
        id = "card_scale",
        title = "Card Scale Size",
        description = "Adjust home catalog poster card dimensions (Compact, Balanced, Large)",
        category = SettingsCategory.General,
        page = SettingsPage.LayoutCards,
        keywords = listOf("card", "scale", "poster", "size", "compact", "large"),
        icon = LucideIcons.AspectRatio
    ),

    SettingsSearchEntry(
        id = "top10_style",
        title = "Top 10 Row Style",
        description = "Switch between poster-tinted bleed and frosted acrylic glass tab",
        category = SettingsCategory.General,
        page = SettingsPage.LayoutHome,
        keywords = listOf("top 10", "ranking", "trending", "tab", "tint"),
        icon = TavroIconSet.Outlined.FormatListNumbered
    ),
    SettingsSearchEntry(
        id = "home_trailer_previews",
        title = "Home Hero Trailer Playback",
        description = "Autoplay compatible direct trailers in the Home hero, start with sound and trailer delay",
        category = SettingsCategory.General,
        page = SettingsPage.LayoutHome,
        keywords = listOf("trailer", "autoplay", "preview", "hero", "details", "home"),
        icon = LucideIcons.AspectRatio
    ),
    SettingsSearchEntry(
        id = "details_trailer_previews",
        title = "Detail Page Hero Trailer Playback",
        description = "Autoplay compatible direct trailers in the details hero; configure sound and start delay",
        category = SettingsCategory.General,
        page = SettingsPage.LayoutDetails,
        keywords = listOf("trailer", "autoplay", "preview", "hero", "details", "delay", "sound"),
        icon = LucideIcons.AspectRatio
    ),
    SettingsSearchEntry(
        id = "media_details_layout",
        title = "Media Details Layout",
        description = "Choose Classic, Monograph, Poster Ledger, Screening Room, or Key Art layout",
        category = SettingsCategory.General,
        page = SettingsPage.LayoutDetails,
        keywords = listOf("details", "layout", "classic", "monograph", "poster", "poster ledger", "screening", "screening room", "key art", "key-art", "hero"),
        icon = LucideIcons.AspectRatio
    ),
    SettingsSearchEntry(
        id = "long_press_style",
        title = "Long-Press Sheet Style",
        description = "Select preview style: Hero peek, Glass menu, Tinted resume, Trailer card, Pill actions, Reaction list",
        category = SettingsCategory.General,
        page = SettingsPage.LayoutCards,
        keywords = listOf("long press", "dropdown", "sheet", "hero peek", "trailer", "reaction"),
        icon = TavroIconSet.Outlined.TouchApp
    ),
    SettingsSearchEntry(
        id = "reduce_motion",
        title = "Reduce Motion",
        description = "Disable fluid spring animations and transitions for performance",
        category = SettingsCategory.General,
        page = SettingsPage.Appearance,
        keywords = listOf("motion", "animation", "reduce", "speed", "smooth"),
        icon = TavroIconSet.Outlined.MotionPhotosOff
    ),
    SettingsSearchEntry(
        id = "haptic_feedback",
        title = "Haptic Feedback",
        description = "Enable or disable tactile vibration on taps, toggles, and gestures",
        category = SettingsCategory.General,
        page = SettingsPage.Appearance,
        keywords = listOf("haptic", "vibration", "vibrate", "feedback", "tactile", "buzz"),
        icon = TavroIconSet.Outlined.Vibration
    ),
    SettingsSearchEntry(
        id = "audio_decoder",
        title = "Audio Decoder (Auto / System / FFmpeg)",
        description = "Switch audio decoding engine for unsupported AC3, EAC3, DTS, or TrueHD tracks",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("audio", "codec", "ffmpeg", "dts", "ac3", "eac3", "truehd", "unsupported", "sound", "decoder"),
        icon = TavroIconSet.Outlined.GraphicEq
    ),
    SettingsSearchEntry(
        id = "preferred_audio_language",
        title = "Default Audio Language",
        description = "Set your preferred default audio language (English, Hindi, etc.)",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("audio language", "english", "default language", "track", "dub"),
        icon = TavroIconSet.Outlined.RecordVoiceOver
    ),
    SettingsSearchEntry(
        id = "preferred_subtitle_language",
        title = "Default Subtitle Language",
        description = "Set your preferred default subtitle language or keep subtitles off",
        category = SettingsCategory.General,
        page = SettingsPage.Playback,
        keywords = listOf("subtitle language", "captions", "english", "default subtitles", "off"),
        icon = TavroIconSet.Outlined.Subtitles
    ),

    // Integrations
    SettingsSearchEntry(
        id = "trakt",
        title = "Trakt.tv Scrobbling",
        description = "Sync watching history, progress and ratings with Trakt",
        category = SettingsCategory.Ecosystem,
        page = SettingsPage.Integrations,
        keywords = listOf("trakt", "scrobble", "sync", "history", "account"),
        icon = TavroIconSet.Outlined.CloudSync
    ),
    SettingsSearchEntry(
        id = "simkl",
        title = "Simkl Watchlist Sync",
        description = "Synchronize TV and movie watchlists with Simkl",
        category = SettingsCategory.Ecosystem,
        page = SettingsPage.Integrations,
        keywords = listOf("simkl", "sync", "watchlist", "tracking"),
        icon = TavroIconSet.Outlined.Sync
    ),
    SettingsSearchEntry(
        id = "debrid",
        title = "Debrid Cloud Services",
        description = "Configure Real-Debrid, AllDebrid and TorBox for high-speed streaming",
        category = SettingsCategory.Ecosystem,
        page = SettingsPage.Integrations,
        keywords = listOf("debrid", "real-debrid", "alldebrid", "torbox", "premium", "api key"),
        icon = TavroIconSet.Outlined.Bolt
    ),
    SettingsSearchEntry(
        id = "tv_companion",
        title = "TAVRO TV Companion",
        description = "Pair Android TV over Wi-Fi, control playback, type with phone keyboard and push addons",
        category = SettingsCategory.Ecosystem,
        page = SettingsPage.TvCompanion,
        keywords = listOf("tv", "cast", "remote", "pair", "companion", "handoff", "keyboard", "pin"),
        icon = TavroIconSet.Outlined.Tv
    ),

    // Plugins & Scrapers
    SettingsSearchEntry(
        id = "plugins",
        title = "Plugins & Repositories",
        description = "Manage scraping repositories, community sources, live tester and priority",
        category = SettingsCategory.Ecosystem,
        page = SettingsPage.Plugins,
        keywords = listOf("plugins", "addons", "scrapers", "repositories", "sources", "manifest"),
        icon = TavroIconSet.Outlined.Extension
    ),
    SettingsSearchEntry(
        id = "smart_failover",
        title = "Smart Provider Failover",
        description = "Auto-switch to next healthy provider if a video source stalls or fails",
        category = SettingsCategory.Ecosystem,
        page = SettingsPage.Plugins,
        keywords = listOf("failover", "smart failover", "fallback", "stall", "auto switch", "stream fail"),
        icon = TavroIconSet.Outlined.Sync
    ),
    SettingsSearchEntry(
        id = "p2p_streams",
        title = "Allow / Disable P2P Streams",
        description = "Include or hide BitTorrent and magnet swarm sources across providers & addons",
        category = SettingsCategory.Ecosystem,
        page = SettingsPage.Plugins,
        keywords = listOf("p2p", "torrent", "magnet", "disable p2p", "direct streams", "swarm"),
        icon = TavroIconSet.Outlined.Hub
    ),

    // Storage & Cache
    SettingsSearchEntry(
        id = "storage_cache",
        title = "Clear Cache & Storage",
        description = "Clear image disk cache, HTTP network cache and manage downloaded videos",
        category = SettingsCategory.Advanced,
        page = SettingsPage.Storage,
        keywords = listOf("storage", "cache", "clear", "disk", "clean", "downloads"),
        icon = TavroIconSet.Outlined.DeleteSweep
    ),
    SettingsSearchEntry(
        id = "auto_cache_cleanup",
        title = "Automatic Cache Cleanup & Limit",
        description = "Configure max cache ceiling, retention period, and P2P exit pruning",
        category = SettingsCategory.Advanced,
        page = SettingsPage.Storage,
        keywords = listOf("auto clean", "cache limit", "eviction", "stale cache", "p2p cache", "storage"),
        icon = TavroIconSet.Outlined.AutoDelete
    ),
    SettingsSearchEntry(
        id = "wifi_only_downloads",
        title = "Wi-Fi Only Downloads",
        description = "Prevent media downloading when operating on cellular data",
        category = SettingsCategory.Advanced,
        page = SettingsPage.Storage,
        keywords = listOf("wifi", "cellular", "data", "download", "mobile", "network", "offline"),
        icon = TavroIconSet.Outlined.Wifi
    ),
    SettingsSearchEntry(
        id = "download_directory",
        title = "Download Directory",
        description = "Configure custom storage location on device for offline saved media",
        category = SettingsCategory.Advanced,
        page = SettingsPage.Storage,
        keywords = listOf("directory", "folder", "path", "storage", "downloads", "location", "offline"),
        icon = TavroIconSet.Outlined.Download
    ),
    SettingsSearchEntry(
        id = "config_backup",
        title = "Export & Import Configuration",
        description = "Backup your app settings and plugin repositories safely",
        category = SettingsCategory.Advanced,
        page = SettingsPage.Storage,
        keywords = listOf("backup", "export", "import", "restore", "json"),
        icon = TavroIconSet.Outlined.FileDownload
    ),

    // About
    SettingsSearchEntry(
        id = "app_updates",
        title = "Application Updates",
        description = "Check for new GitHub releases, view changelog and install APK updates",
        category = SettingsCategory.About,
        page = SettingsPage.Updates,
        keywords = listOf("update", "upgrade", "version", "github", "release", "apk", "changelog"),
        icon = TavroIconSet.Outlined.SystemUpdateAlt
    ),
    SettingsSearchEntry(
        id = "about_tavro",
        title = "About TAVRO",
        description = "App version, open-source licenses and GitHub repository",
        category = SettingsCategory.About,
        page = SettingsPage.About,
        keywords = listOf("about", "version", "licenses", "github", "tavro"),
        icon = TavroIconSet.Outlined.Info
    ),
    SettingsSearchEntry(
        id = "licenses",
        title = "Open-Source Licenses",
        description = "Third-party open-source software libraries, legal credits and notices",
        category = SettingsCategory.About,
        page = SettingsPage.About,
        keywords = listOf("license", "licenses", "open source", "credits", "notices", "apache", "mit"),
        icon = TavroIconSet.Outlined.Description
    ),
    SettingsSearchEntry(
        id = "privacy",
        title = "Privacy & Security",
        description = "Zero telemetry architecture, local cryptographic keys and no tracking guarantees",
        category = SettingsCategory.About,
        page = SettingsPage.About,
        keywords = listOf("privacy", "security", "telemetry", "tracking", "data", "local keys", "analytics"),
        icon = TavroIconSet.Outlined.Security
    ),
    SettingsSearchEntry(
        id = "gifts",
        title = "Gift Box",
        description = "Unwrap gifts, redeem gift codes & Premium Cosmetics",
        category = SettingsCategory.Ecosystem,
        page = SettingsPage.Gifts,
        keywords = listOf("gift", "gifts", "code", "redeem", "avatar", "pixel"),
        icon = TavroIconSet.Outlined.CardGiftcard
    )
)

@Composable
fun SettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val isAmoled = LocalAmoledMode.current
    var isFocused by remember { mutableStateOf(false) }
    val borderColor by androidx.compose.animation.animateColorAsState(
        targetValue = if (isFocused) TavroColors.HairlineBorderActive else TavroColors.HairlineBorder,
        animationSpec = if (reduceMotion) {
            androidx.compose.animation.core.snap()
        } else {
            androidx.compose.animation.core.tween(durationMillis = Motion.DurationPopoverExit, easing = Motion.EaseOutQuint)
        },
        label = "searchFieldBorder"
    )
    val fillColor = if (isAmoled) TavroColors.SurfaceSubtle else Color.White.copy(alpha = 0.07f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(Dimens.spacing48)
            .clip(ShapeM)
            .background(fillColor)
            .border(Dimens.HairlineWidth, borderColor, ShapeM)
            .padding(start = Dimens.spacing16, end = Dimens.spacing4),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = TavroIconSet.Outlined.Search,
                contentDescription = null,
                tint = TavroColors.TextWhite54,
                modifier = Modifier.size(Dimens.iconM)
            )

            Spacer(modifier = Modifier.width(Dimens.spacing12))

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_search_placeholder),
                        style = AppTypography.bodyMedium.copy(color = TavroColors.TextWhite54),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = AppTypography.bodyMedium.copy(color = TavroColors.TextWhite96),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                )
            }

            if (query.isNotEmpty()) {
                val clearSearchDesc = stringResource(R.string.settings_search_clear_desc)
                Box(
                    modifier = Modifier
                        .size(Dimens.minTouchTarget)
                        .pressable(
                            scaleDown = TavroMotionTokens.PressScaleCompact,
                            onClickLabel = clearSearchDesc,
                            onClick = { onQueryChange("") }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TavroIconSet.Outlined.Close,
                        contentDescription = clearSearchDesc,
                        tint = TavroColors.TextWhite72,
                        modifier = Modifier.size(Dimens.iconS)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(Dimens.spacing12))
            }
        }
    }
}
