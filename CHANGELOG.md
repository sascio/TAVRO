## Unreleased

- Optional muted automatic trailer previews in the Home hero and media details, with independent Home Layout and Detail Page toggles, sound and start delay (off by default).

- Updated localization/RTL, typography, metadata and fuzzy search.
- Refined playback, cross-device profile sync, download and details layouts.
- Updated gift unwrap and rolling community credits; kept all cosmetics free.
- Adopted the new crimson TAVRO play-mark logo across app and website.
- Consolidated obsolete development reports into maintained setup and verification documentation.
- Private feedback and crash upload remain disabled until first-party service setup; see [development verification](docs/PORT_VERIFICATION.md).

**Authorized source integration — v1.9.2 (source `c6fccd3`, tag `v1.9.2`, released 2026-12-16; authorized port onto the TAVRO v1.8.1 baseline `e5dbeeb`)**

- **Aurora Supporters Wall:** tier-tinted Aurora Glass stat pills (Members /
  Supporters), circular profile avatars with gradient monogram fallbacks,
  left-accented supporter quotes, and the redesigned supporter-card layout —
  adapted into TAVRO's existing wall with TAVRO copy; no donation sheet or
  support-provider chooser (TAVRO has none).
- **Player brightness fix:** new `PlayerBrightnessHelper` defaults the player
  to Android system brightness, reads Android 11+ float / OEM brightness
  scales correctly, prevents unexpected dimming on player open and at the
  start of a left-side swipe, preserves manual adjustments for a sliding
  two-hour window, and restores system brightness afterwards; wired through
  `PlayerGestures` / `PlayerScreen` / `PlayerViewModel` with
  `PlayerBrightnessHelperTest` coverage.
- **Caption style studio:** `StyledCaptionView` + `CaptionStyleConfig`
  (presets, fonts, colors, edges, backdrops, cue animations, placement
  zones), in-player Style & Place tab and Settings → Playback preview,
  persisted through `PreferencesRepository.captionStyleConfig`.
- **Discover (AI recommender):** optional recommender tab backed by the
  user's own Google AI Studio key (local encrypted `GeminiKeyVault`, public
  `generativelanguage.googleapis.com` endpoint only), organic motion
  backgrounds and seed picker — no upstream servers or credentials.
- **Localization:** 8 in-app languages (en, hi, es, pt-BR, ar RTL, fr, id,
  tr) with `AppLocaleManager`, `AppLanguagePickerDialog`, `locales_config.xml`
  and per-locale `strings.xml`; share strings localized.
- **Search & metadata routing:** `CatalogMetadataMediator` primary-addon-first
  search with locale-aware std/deep caches, explicit `searchGlobalDeep` /
  `searchPrimaryAddonOnly`, and field-merging duplicate collapse — while
  preserving TAVRO's provider-aware title+year dedup (Leo/Beast fix),
  `tmdbFailed` failure signaling and simplified-query fallback.
- **Player & playback:** v1.9.0/v1.9.1 landscape & immersive fixes,
  offline seek indexing (local seekable extractors), episode-selector and
  side-panel updates; Home hero/Top-10/Continue-Watching refinements;
  5-step onboarding; unified navbar; theme/motion token updates.
- **Cosmetic asset integrity (TAVRO adaptation):** all 9 pixel scenes and 18
  collector avatars remain bundled, free and unlocked (`Full Vault` across
  profiles); upstream's private server-gated delivery is intentionally NOT
  adopted (no private endpoints/credentials); `OfficialVaultBootstrap` +
  `SupporterVaultBridge` keep the local free-vault path.
- **Not adopted (documented):** upstream's donation surfaces (Buy Me a
  Coffee / Razorpay support sheet, receipt claim dialog), upstream's
  lossy same-provider title+year dedup, upstream version numbering (TAVRO
  keeps its own `1.0.0`/versionCode lineage), and upstream test/component
  deletions that TAVRO still covers.

**Advanced metadata, AniList & discovery**

- **Real AniList integration:** new official GraphQL client
  (`https://graphql.anilist.co`) with title search across romaji/English/
  native/synonym titles, AniList- and MAL-ID lookups, full metadata retrieval
  (format, status, season, year, episode count, genres, description, average
  score, cover/banner artwork, recommendations, relations), single-flight
  request deduplication, ~650ms request spacing for AniList's rate budget,
  Retry-After-aware 429 retries, disk persistence, and stale-cache-on-failure
  offline behavior. `TmdbBridge` now routes all AniList traffic through this
  single layer, and title-based lookups are confidence-gated so an unrelated
  first hit is never silently adopted; AniZip-provided identifiers are never
  overwritten (fill-nulls only), with provenance recorded
  (`anilistIdSource`: `anizip` / `anilist-gated`).
- **Cross-source matching & search:** search results now carry alternate
  titles (`original_title`/`original_name`) used by ranking and token
  matching (canonical matches still win deterministically); TV-shaped anime
  (animation genre + Japanese origin) is typed `ANIME` in search so filters,
  details navigation, and matching agree with the Home anime catalogs —
  anime movies keep movie-endpoint resolution and Western animation is never
  retyped.
- **Offline resilience:** details, seasons, and search disk caches now serve
  their last snapshot when the network or API fails (stale-on-failure);
  fresh-TTL behavior is unchanged.
- **Search history:** verified and regression-tested — per-profile local
  persistence, case-insensitive dedupe, cap of 10, rerun/remove/clear-all
  with undo, across restarts.

**Authorized source synchronization — v1.8.1** (authorized import baseline:
source v1.8.0; ported from upstream `release: v1.8.1`,19 files)

- **Playback polish:** fixed quiet/non-dialogue scenes fading to near-silence
  on earphones when audio enhancements were off; balanced surround-to-stereo
  downmixing; refined Hold-for-2x so slight thumb movement no longer cancels
  2x speed or opens brightness/volume sliders, with a centered `2x` indicator
  pill; smoothed Episode Selector opening animation and drag responsiveness
  (open-progress-driven fade, GPU-driven glide, initial season scroll position).
- **Faster loading & smarter search:** instant on-device catalog matches while
  typing, Enter-to-search for full catalog lookup, and smarter ranking that
  surfaces the closest match and newest releases first; persistent on-device
  caching for show/movie details, logos, ratings, TV seasons, and searches,
  with duplicate metadata fetches eliminated across Player, Details, and Home.
- **Cache policy tuning:** longer DNS metadata TTLs for season (`259200s`) and
  search (`43200s`) responses.
- **Identity preserved:** application id, package, credentials, backend, and
  release lineage unchanged; the upstream private vault endpoint remains
  neutralized (official TMDB API default); the static catalog CDN stays
  disabled by default (empty `STATIC_CATALOG_BASE_URL` — enables only when a
  TAVRO-owned mirror is hosted). Upstream's version bump (1.8.1/vc20) was
  intentionally not adopted.

## TAVRO 1.0.0 (2026-12-09)

TAVRO is independently branded and maintained; its authorized source is credited in [NOTICE.md](NOTICE.md).
This first TAVRO release establishes the independent identity while preserving
100% of the original application's features, screens, and behavior:

- **Independent identity:** application id `com.tavro.app`, display name
  **TAVRO**, new launcher/adaptive icons, TAVRO splash wordmark, branded theme
  and About/Support screens, own repository, CI, and release lineage.
- **Full feature parity:** every upstream feature (player, plugins/addons,
  debrid, downloads, sync, profiles, gifts, TV companion, settings, backups,
  updater) is carried over unmodified except for identity strings.
- **Compatibility aliases kept:** upstream deep-link schemes, TV-companion
  discovery wire formats, configuration-backup marker, and external service
  endpoints remain accepted so existing links, backups, and companion apps
  keep working.
- **Fresh version lineage:** `versionCode 1` / `versionName 1.0.0` under the
  new application id (no installed-data migration path is required).

## Source release history

The original release notes are preserved in [Source release history](docs/source-release-history.md), with authorship and permission documented in [NOTICE.md](NOTICE.md).
