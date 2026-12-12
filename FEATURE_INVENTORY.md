# TAVRO — Original Project Feature Inventory

Complete mapping of every capability discovered in the authorized source project
(**Euthopiar v1.8.0**, upstream commit `40be2d5`) to its TAVRO implementation.

**Systematic mapping rule** (applied to every item below):

| Upstream | TAVRO |
|---|---|
| `com.euthopiar.*` (packages/namespaces) | `com.tavro.*` / `com.tavro.core.*` |
| `app/src/main/java/com/euthopiar/…` | `app/src/main/java/com/tavro/…` |
| `core/src/…/com/euthopiar/…` | `core/src/…/com/tavro/…` |
| resource/file names containing `euthopiar` | `tavro` equivalent (e.g. `tavro_player_view.xml`) |

Counts: **458 Kotlin files** (346 main + 112 test), **65 XML resources**,
**3 Room schema exports**, **4 native QuickJS `.so` ABIs**, **2 prebuilt engine
artifacts** (`lib-nuvio-engine-android-0.1.6.aar`, `quickjs-kt`).

Status codes used here: `IMPLEMENTED` = carried over + rebranded, verified
statically; `VERIFIED` = additionally exercised by automated tests or CI;
`BLOCKED` = functionality depends on external configuration (see BLOCKERS.md).

---

## 1. Application shell, navigation & startup

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Application class, startup plugins/auto-update, notification channel setup | `com/euthopiar/EuthopiarApp.kt` | `com/tavro/TavroApp.kt` | IMPLEMENTED |
| Main activity, deep-link routing (auth/gift/TV-pair), PiP, orientation handling | `com/euthopiar/MainActivity.kt` | `com/tavro/MainActivity.kt` | IMPLEMENTED |
| Nav host + route table, floating navbar, navigation events | `ui/navigation/AppNavHost.kt`, `FloatingNavbar.kt`, `NavigationEvents.kt` | same under `com/tavro/` | IMPLEMENTED |
| Cinematic splash / ignition sequence (wordmark geometry, shaders, motion) | `ui/splash/AppIgnitionSequence.kt`, `CinematicSplashScreen.kt`, `AppLaunchCoordinator.kt` | same, wordmark text `EUTHOPIAR` → `TAVRO` | IMPLEMENTED |
| Onboarding (5-step flow, live preview, poster marquee, jelly indicator) | `ui/onboarding/Onboarding*.kt` (7 files) | same | IMPLEMENTED |
| Spotlight walkthrough overlay + coordinator | `ui/walkthrough/*.kt` | same | IMPLEMENTED |
| Connectivity observer, activity extensions, poster color extraction, user messages | `ui/util/*.kt` | same | IMPLEMENTED |
| App status modal, update banner/dialogs | `ui/components/AppStatusModal.kt`, `HomeUpdateBanner.kt`, `UpdateInfoDialog.kt` | same | IMPLEMENTED |

## 2. Home & discovery

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Home screen: hero carousel, continue-watching, trending/popular/Top-10 rows, anime tab | `ui/home/HomeScreen.kt`, `HomeViewModel.kt` | same | IMPLEMENTED |
| Hero carousel, backdrop cards, media/poster cards, quick-actions sheet | `ui/components/HeroCarousel.kt`, `BackdropCard.kt`, `MediaCard.kt`, `PosterCard.kt`, `MediaQuickActionsSheet.kt` | same | IMPLEMENTED |
| Continue-watching row, Top-10 row (editorial numerals), content rows | `ui/components/ContinueWatchingRow.kt`, `TopTenRow.kt`, `ContentRow.kt` | same | IMPLEMENTED |
| Static home-catalog CDN integration + TMDB quota optimization | `core/util/TmdbBridge.kt`, `core/addons/HomeCatalog*.kt` | same; `STATIC_CATALOG_BASE_URL` default preserved (`Euthopiar-Catalogs`) | VERIFIED (unit tests) |
| Catalog deduplication, loading timing, virtualization | tests `ui/home/*Test.kt` (4 classes) | same | VERIFIED |

## 3. Search

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Unified global search across sources, filters, search components | `ui/search/SearchScreen.kt`, `SearchViewModel.kt`, `SearchComponents.kt` | same | IMPLEMENTED |
| In-plugin search overlay | `ui/search/InPluginSearchOverlay.kt` | same | IMPLEMENTED |
| Global search speed/dedup logic | `core/repository/GlobalSearchSpeedAndDedupTest.kt` | same | VERIFIED |

## 4. Media details & metadata

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Details screen (hero, cast, ratings, seasons, episodes, similar, trailers, share, watchlist) | `ui/details/MediaDetailsScreen.kt` (~4k LOC), `MediaDetailsViewModel.kt` | same | IMPLEMENTED |
| Season sheet, episode picker, action sheets, playback targets (incl. Live TV) | `ui/details/SeasonSheet.kt`, `sheets/MediaDetailsActionSheets.kt`, `PlaybackTarget.kt` | same | IMPLEMENTED |
| Ambient backdrop trailer player, letterbox detection/sampling, YouTube chunked factory | `ui/details/AmbientBackdropPlayer.kt`, `LetterboxDetector.kt`, `LetterboxSampler.kt`, `YoutubeChunkedDataSourceFactory.kt` | same | IMPLEMENTED |
| No-streaming-engine dialog | `ui/details/NoStreamingEngineDialog.kt` | same | IMPLEMENTED |
| TMDB bridge, identity/matching, enrichment, media models | `core/util/TmdbBridge.kt`, `core/model/*`, `core/matcher/MatchScorer.kt` | same | VERIFIED (unit tests) |

## 5. Player & playback

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Player screen, ViewModel, controls, gestures, motion math, tokens | `ui/player/PlayerScreen.kt`, `PlayerViewModel.kt`, `PlayerControls.kt`, `PlayerGestures.kt`, `PlayerMotionMath.kt`, `PlayerTokens.kt` | same | IMPLEMENTED |
| Smart failover, tiered/adaptive quality selection, quality preference | `FailoverPill.kt`, `QualityPreference.kt` + tests (`PlayerSmartFailoverTest`, `TieredStreamSelectionTest`, `AdaptiveStreamQualitySelectionTest`) | same | VERIFIED |
| HLS/DASH hardening: disguised HLS datasource, masqueraded MIME, header-overriding datasource, sanitizing DASH parser | `DisguisedHlsDataSource.kt`, `MasqueradedMimeDataSource.kt`, `ResponseHeaderOverridingDataSource.kt`, `SanitizingDashManifestParser.kt` + tests | same | VERIFIED |
| Sequential Matroska streaming (cluster index, EBML scanner, loopback extractors, session manager) | `ui/player/sequential/*.kt` (9 files) + 4 tests | same | VERIFIED |
| Subtitles: parser, presets, ASS parser, external subtitle engine, colors | `SubtitleParser.kt`, `subtitles/*`, `ExternalSubtitleEngine.kt`, `ui/theme/SubtitleColors.kt` + tests | same | VERIFIED |
| Audio DSP, video decoder policy (Auto/HW/SW), streaming cache manager | `AudioDspManager.kt`, `VideoDecoderMode.kt`, `StreamingPlaybackCacheManager.kt` + tests | same | VERIFIED |
| Skip intro/outro overlays, next-episode countdown, episode selector panel, side panel, sheets | `SkipIntroOverlay.kt`, `NextEpisodeCountdownOverlay.kt`, `EpisodeSelectorPanel.kt`, `PlayerSidePanel.kt`, `PlayerSheets.kt` | same | IMPLEMENTED |
| Picture-in-Picture controller (API 31 auto-enter) | `PipController.kt` | same | IMPLEMENTED |
| Cast: DLNA controller + picker, external playback helper | `CastController.kt`, `CastPickerSheet.kt`, `ExternalPlaybackHelper.kt` | same | IMPLEMENTED |
| Trailer playback: in-app YouTube extractor, resolver, platform abstraction | `core/trailer/*.kt` (4 files) + `TrailerPlayerSurface.kt` | same | IMPLEMENTED |
| AniSkip (skip timestamps) | `core/aniskip/AniSkipClient.kt` + `AniSkipAndSubDlTest` | same | VERIFIED |
| Playback networking (bandwidth estimation, challenge detection, DoH) | `core/network/*` (6 files) + tests | same | VERIFIED |

## 6. Sources, plugins & addons (incl. Stremio compatibility)

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| QuickJS JS runtime, bindings, host modules, fetch/DOM/crypto/WASM bridges | `core/js/*.kt` (JsRuntime, JsBindings, JsPluginStorage, JsUniversalPlugin, PluginRuntime, host/, network/, dom/, crypto/, wasm/) | same | VERIFIED (unit tests) |
| Universal plugin model, registry, scraper DSL | `core/plugin/UniversalPlugin.kt`, `core/registry/PluginRegistry.kt`, `core/dsl/ScraperDsl.kt` | same | VERIFIED |
| Stremio addon system: manifest/meta parsers, repository, transport URLs | `core/addons/*.kt` (6 files) + 4 tests (incl. CncVerse regression) | same | VERIFIED |
| Stream pipeline: fetch support, parser, sorting, emission flow, refreshable sources, audio-language discovery | `core/streams/*.kt` (6 files) + tests | same | VERIFIED |
| Extractors (Filemoon, StreamTape) + registry | `core/extractor/*.kt` + test | same | VERIFIED |
| Plugin repository service (official + secondary repos, auto-update on launch) | `app/plugin/PluginRepositoryService.kt`, `DefaultHostApi.kt` | same; official repo URL (TheARCreactorGUY/Plugins) preserved | IMPLEMENTED |
| Plugin manager UI, repo plugins screen, provider detail sheet, crash detection | `ui/settings/PluginManagerScreen.kt`, `PluginManagerViewModel.kt`, `pages/PluginsSettingsPage.kt`, `pages/RepoPluginsScreen.kt`, `plugins/*` + tests | same | IMPLEMENTED |
| In-app search overlay for plugins | `ui/search/InPluginSearchOverlay.kt` | same | IMPLEMENTED |
| Browser resolvers (headless WebView cookie jar, challenge detection) | `core/browser/*.kt` + test | same | VERIFIED |

## 7. Debrid (premium link services)

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Real-Debrid client, AllDebrid + TorBox clients, manager, models | `core/debrid/*.kt` (4 files) + `TraktAndDebridTest` | same; AllDebrid `agent=Euthopiar` wire param preserved | VERIFIED |

## 8. Downloads & offline

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Download engine, manager helper, repository, item model | `download/DownloadEngine.kt`, `DownloadManagerHelper.kt`, `DownloadRepository.kt`, `DownloadItem.kt` | same | IMPLEMENTED |
| Foreground download service + job service + Media3 downloader factory | `download/TavroDownloadService.kt`, `TavroDownloadJobService.kt`, `TavroDownloaderFactory.kt` (renamed from `Euthopiar*`) | same | IMPLEMENTED |
| Download sources sheet, quality sheet, batch/multi-episode planner & coordinator, tokens, stream resolver, tabs, skeletons, hero card | `ui/details/downloads/*.kt` (9 files) + `ui/details/DownloadQualitySheet.kt` + 6 tests (integrity, resilience, storage preflight, regression v1.1.1) | same | VERIFIED |
| Library downloads ledger, storage meter, download progress ring, offline badge | `ui/library/tabs/DownloadsLedgerTab.kt`, `components/StorageMeter.kt`, `DownloadProgressRing.kt`, `OfflineBadge.kt` | same | IMPLEMENTED |
| Offline banner, connectivity observer | `ui/components/OfflineBanner.kt`, `ui/util/ConnectivityObserver.kt` | same | IMPLEMENTED |

## 9. Library, playlists & watchlists

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Library screen + tabs (saved wall, playlists, playlist detail, downloads ledger) | `ui/library/LibraryScreen.kt`, `LibraryViewModel.kt`, `LibraryTokens.kt`, `tabs/*` (4 files) | same | IMPLEMENTED |
| Playlist repository (create/add/integrity), add-to-playlist sheet, create dialog, mosaic | `data/repository/PlaylistRepository.kt`, `ui/library/components/*` + `PlaylistRepositoryIntegrityTest` | same | VERIFIED |
| Room watchlist/playback-history/top-ten/download-auth DAOs & entities | `data/local/*.kt` (10 files), schemas `AppDatabase` v6–8 | same (schema dir renamed to `com.tavro.data.local.AppDatabase`) | IMPLEMENTED |
| Continue-watching deduplication | `ContinueWatchingDeduplicationTest.kt` | same | VERIFIED |

## 10. Profiles

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Profile screen, subpages, management sheet, selector, studio, quick switcher | `ui/profile/ProfileScreen.kt`, `ProfileSubpageScreen.kt`, `ProfileManagementSheet.kt`, `ProfileSelectorSheet.kt`, `ProfileStudioSheet.kt`, `QuickProfileSwitcherDialog.kt` | same | IMPLEMENTED |
| PIN lock (dialogs, components, session) | `DetroitPinDialog.kt`, `PinComponents.kt`, `ProfileLockSessionTest.kt` | same | VERIFIED |
| Custom avatar upload/crop (Detroit dialogs, circle crop, image utils), avatar image/glass components | `DetroitAvatarUploadDialog.kt`, `DetroitCircleCropDialog.kt`, `ImageCropUtils.kt`, `ProfileAvatarImage.kt`, `ProfileGlassComponents.kt` | same | IMPLEMENTED |
| Profile model + custom avatar repository | `data/profile/UserProfile.kt`, `CustomAvatarRepository.kt` | same | IMPLEMENTED |
| Bundled avatars (8 defaults, 18 gifts, 4 animated pixel) | `app/src/main/assets/profiles/**` | preserved byte-for-byte | IMPLEMENTED |

## 11. Settings

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Settings root + overhaul components + models + search | `ui/settings/SettingsRootScreen.kt`, `components/SettingsOverhaulComponents.kt`, `models/SettingsModels.kt`, `search/SettingsSearch.kt` + tests | same (search ids `about_tavro`, `support_tavro`) | IMPLEMENTED |
| Appearance page (glass/AMOLED/blur/card scale/navbar style/reduce motion) | `pages/AppearanceSettingsPage.kt` + VM + tests | same | VERIFIED (tests) |
| Playback page (quality, autoplay, seek interval, decoder prefs) | `pages/PlaybackSettingsPage.kt` + VM + tests | same | VERIFIED |
| Subtitles/audio prefs, storage page (cache calc, clear, storage meter) | `pages/StorageSettingsPage.kt` + VM + `StorageSettingsCacheCalculationTest` | same | VERIFIED |
| Catalog regions page + TMDB quota settings | `pages/CatalogRegionsSettingsPage.kt` + `MultiRegionCatalogTest` | same | VERIFIED |
| Integrations page (Trakt/Simkl/Google/Supabase connect dialogs, Google Cloud account card) | `pages/IntegrationsSettingsPage.kt` + VM, `components/IntegrationConnectDialogs.kt`, `GoogleCloudAccountCard.kt` + tests | same | IMPLEMENTED |
| Plugins settings page + repo screen + provider detail + glass components | `pages/PluginsSettingsPage.kt`, `RepoPluginsScreen.kt`, `plugins/*` + crash/redesign tests | same | VERIFIED |
| Update settings page (check/download/install APK, changelog parsing) | `pages/UpdateSettingsPage.kt`, `ui/components/ReleaseChangelogParserTest.kt` | same | VERIFIED |
| TV companion settings page + pair sheet + remote pad components | `pages/TvCompanionSettingsPage.kt`, `ui/tv/*` + `TvRemotePadMathTest` | same | VERIFIED |
| Support sheet (donation link, copy, tiers) | `pages/SupportTavroSheet.kt` (renamed) | BMC link to original author preserved | IMPLEMENTED (reminder popup removed P4) |
| About page (version chip, GitHub/license/privacy links, supporters wall entry) | `pages/AboutSettingsPage.kt` | links → `sascio/TAVRO`; `LICENSE` file now exists | IMPLEMENTED |
| Preferences repository + key mapping + atomic JSON store | `data/preferences/PreferencesRepository.kt`, `data/local/AtomicJsonStore.kt` + tests | same | VERIFIED |

## 12. Sync, tracking & accounts

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Trakt OAuth (PKCE), scrobble, watchlist, models | `core/sync/trakt/*.kt` + `TraktAndDebridTest` | redirect → `https://sascio.github.io/TAVRO/auth/trakt/` (config required) | BLOCKED (OAuth registration) |
| Simkl OAuth (PKCE), anime/TV sync, models | `core/sync/simkl/*.kt` | redirect `Tavro://auth/simkl` (config required) | BLOCKED (OAuth registration) |
| Supabase auth/rest/token authenticator, playback sync coordinator | `core/sync/supabase/*.kt`, `data/sync/supabase/*.kt` + serialization/optimization tests | same (keys via `local.properties`) | BLOCKED (credentials) |
| Media sync manager, sync coordinator, tracker reconciliation policy | `data/sync/*.kt` + `TrackerSyncOverlapTest` | same | VERIFIED |
| Media3 progress + Room playback history (continue watching) | `data/local/PlaybackHistory*` | same | VERIFIED |
| External subtitles via SubDL | `core/subtitle/external/SubDlClient.kt` | same (API key config) | BLOCKED (credential) |
| Google Sign-In (Credential Manager + legacy fallbacks) | `androidx.credentials` deps + onboarding/settings flows | same (web client id config) | BLOCKED (credential) |

## 13. Gifts, donations & cosmetics

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Gift box screen, home gift banner, creator dialogs, tier picker, supporter wall/tease, pixel banner backdrop | `ui/gifts/*.kt` (7 files) | same | IMPLEMENTED |
| Gift manager, pixel-art catalog | `data/gifts/GiftManager.kt`, `PixelArtCatalog.kt` | same | IMPLEMENTED |
| Core gift engine: entitlement resolver, receipt verifier (ES256), clock guard, sanitizer, models, Supabase client | `core/gifts/*.kt` (6 files) + `GiftCoreEngineTest`, feature-gate/exclusivity tests | same; art-URL host allowlist + upstream artwork URLs preserved | VERIFIED |
| Donation config + reminder dialog | `data/common/DonationConfig.kt` (URL only) | BMC URL preserved (original author) | REMOVED in P4 — popup, cooldown, prefs key and dialog deleted; gift/support surfaces keep the link |
| Gift deep link redemption (custom scheme + verified app link) | `MainActivity` + manifest | `tavro://gift` + legacy `euthopiar://gift` + workers.dev app link | IMPLEMENTED |

## 14. TV companion

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Protocol (mDNS type, UDP magics, QR scheme, models, pair URI parser, sanitizer, endpoint parser) | `data/tv/TvCompanionProtocol.kt` | renamed to TAVRO values **+ legacy wire values accepted** | IMPLEMENTED |
| Companion manager (discovery, pairing, handoff, remote commands, config push, persistence) | `data/tv/TvCompanionManager.kt` (~1.2k LOC) | dual mDNS browse (`_tavro._tcp.` + `_euthopiar._tcp.`), dual UDP probe/accept | IMPLEMENTED |
| Pair sheet, remote pad components | `ui/tv/TvCompanionSheet.kt`, `TvRemotePadComponents.kt` + protocol/persistence/math tests | same | VERIFIED |

## 15. Data, backup, updates & background work

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Configuration backup/restore (JSON export/import, validation) | `data/backup/ConfigurationBackupManager.kt` | marker `TAVRO`; accepts legacy `Euthopiar` marker | IMPLEMENTED |
| App cache manager | `data/cache/AppCacheManager.kt` + test | same | VERIFIED |
| In-app updater (GitHub releases check, APK download, install intent) | `data/update/AppUpdateManager.kt` + `Android10CompatibilityTest` | repo → `sascio/TAVRO` | IMPLEMENTED (needs releases) |
| Room DB (watchlist, playback history, top ten, download auth) + atomic JSON store | `data/local/*.kt` + tests | same | VERIFIED |
| WorkManager/user-initiated jobs (download job service), foreground services | manifest permissions + services | renamed services registered | IMPLEMENTED |

## 16. Networking & platform utilities

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| DoH DNS (DNS-over-HTTPS resolver, metadata cache, pinned hosts incl. vault) | `core/network/DohDns.kt` + `DohDnsTest` | vault host preserved | VERIFIED |
| Unified user agent (WebView/OkHttp/Media3 consistency for cf_clearance) | `core/network/AppUserAgent.kt` | unchanged (Chrome UA) | IMPLEMENTED |
| Bandwidth estimator, challenge detector, WebView cookie jar, playback networking | `core/network/*.kt` + tests | same | VERIFIED |
| P2P streaming engine, settings repo, magnet handling, hardened downloader | `core/p2p/*.kt` + 4 tests | same | VERIFIED |
| Charset normalizer, JS unpacker, parallel engine | `core/util/*.kt` + tests | same | VERIFIED |
| App session manager | `core/util/AppSessionManager.kt` | same | IMPLEMENTED |

## 17. UI design system (shared components)

| Feature | Upstream location | TAVRO location | Status |
|---|---|---|---|
| Glass design system: liquid glass, tokens, effects, defaults, scrims, shapes, motion | `ui/theme/*.kt` (17 files: LiquidGlass, TavroGlassTokens, TavroHeaderTokens, GlassDefaults, Motion, Shape, …) | renamed (`Euthopiar*` → `Tavro*`) | IMPLEMENTED |
| 30+ shared components (buttons, sheets, dialogs, chips, text fields, tabs, top bars, glows, metadata, skeleton, wheel selector, TV focus, …) | `ui/components/*.kt` (44 files) | same | IMPLEMENTED |
| Long-press glass menu system (host, styles, sheet actions, trailer card sheet) | `ui/longpress/*.kt` (6 files) | same | IMPLEMENTED |
| Shared-element transition helper, velvet alert dialog, glass overlay host | `SharedTransitionHelper.kt`, `VelvetAlertDialog.kt`, `GlassOverlayHost.kt` + layering test | same | VERIFIED |
| Adaptive layout/motion/typography/colors, reduce-motion, low-end hardware detection | `ui/theme/Adaptive.kt`, `Motion.kt`, `Type.kt`, `Color.kt` + 7 tests | same | VERIFIED |
| Lucide + app icon sets (vector drawables) | `ui/icons/*`, `res/drawable/ic_*` (60+ vectors) | preserved | IMPLEMENTED |

## 18. Branding & resources (TAVRO identity)

| Item | Upstream | TAVRO | Status |
|---|---|---|---|
| Display name | `Euthopiar` | `TAVRO` (`strings.xml app_name`) | VERIFIED (static) |
| Application id | `com.euthopiar` | `com.tavro.app` | VERIFIED (static) |
| Launcher/adaptive/monochrome/round icons (all densities), playstore graphic, `app_logo` | upstream logo PNGs | new violet/cyan play-triangle "T" artwork (`assets/`, `res/mipmap-*`) | IMPLEMENTED |
| Splash wordmark | `EUTHOPIAR` | `TAVRO` (`AppIgnitionSequence.kt`) | IMPLEMENTED |
| Header wordmark | `EUTHOPIAR` | `TAVRO` (`TopHeaderBar.kt`) | IMPLEMENTED |
| Theme resource | `Theme.Euthopiar` | `Theme.Tavro` (values, values-v31, manifest) | VERIFIED (static) |
| Deep-link schemes | `euthopiar://`, `euthopiar-tv://` | `tavro://`, `tavro-tv://` (+ legacy aliases accepted) | IMPLEMENTED |
| Notification channel | `euthopiar_downloads` | `tavro_downloads` | IMPLEMENTED |
| Player layout | `euthopiar_player_view.xml` | `tavro_player_view.xml` | VERIFIED (static) |
| R8/proguard keep rules | `com.euthopiar.**` | `com.tavro.**` | VERIFIED (release build) |
| Baseline profile | `com/euthopiar/…` | `com/tavro/…` | IMPLEMENTED |
| Build config | namespace/appId/version | `com.tavro` / `com.tavro.app` / 1.0.0 (1) | VERIFIED (static) |
| Root project name | `Euthopiar` | `TAVRO` | VERIFIED (static) |

## 19. Tests (112 classes, upstream suite carried over 1:1)

| Suite | Count | Location | Status |
|---|---|---|---|
| App unit/robolectric tests | 76 | `app/src/test/java/com/tavro/**` | VERIFIED (CI run) |
| Core unit tests | 36 | `core/src/test/java/com/tavro/**` | VERIFIED (CI run) |

All test assertions referencing identity strings were migrated consistently by the
same token passes (e.g. `support_tavro` search id, `TAVRO TV` defaults).

## 20. Repository, CI & documentation

| Item | Upstream | TAVRO | Status |
|---|---|---|---|
| CI workflow | `Euthopiar Staging CI` (develop) | `TAVRO CI` (main + PRs) | VERIFIED (CI run) |
| Release workflow | manual verify only | manual + `v*` tag → release APK asset | IMPLEMENTED |
| README | upstream README | rewritten for TAVRO (features/build/setup/attribution) | IMPLEMENTED |
| Privacy policy | `PRIVACY.md` + `privacy/index.html` | rebranded, links → `sascio/TAVRO` | IMPLEMENTED |
| Website | `index.html` (Euthopiar) | rebranded TAVRO site | IMPLEMENTED |
| Trakt OAuth helper page | `auth/trakt/index.html` | rebranded; emits `Tavro://auth/trakt` | IMPLEMENTED |
| Changelog | upstream history | upstream history retained + TAVRO 1.0.0 section | IMPLEMENTED |
| License/notice | none upstream | `LICENSE` + `NOTICE.md` added | IMPLEMENTED |
