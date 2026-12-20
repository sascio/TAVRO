<div align="center">

<img src="./assets/tavro-logo.png" width="150" alt="TAVRO logo" style="border-radius:32px"/>

# TAVRO

**Movies · Series · Anime — one beautiful app**

An independently maintained, open-source Android cinema & tracking client.

[![Release](https://img.shields.io/badge/Release-v1.0.0-7C5CFF?style=for-the-badge&logo=github&logoColor=white)](https://github.com/sascio/TAVRO/releases/latest)
[![Platform](https://img.shields.io/badge/Android-Available-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://github.com/sascio/TAVRO/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![CI](https://img.shields.io/badge/CI-GitHub%20Actions-blue?style=for-the-badge&logo=githubactions&logoColor=white)](https://github.com/sascio/TAVRO/actions)

[Features](#-features) · [Install](#-install) · [Build](#-build-from-source) · [Setup](#-configuration) · [Attribution](#-attribution) · [Docs](#-documentation)

</div>

---

## What is TAVRO?

**TAVRO** is a modern, Netflix-style Android app for discovering and watching **movies, TV series and anime**. It is a fully independent application — its own identity, repository, build, and release lineage — while preserving the complete feature set, screens, and behavior of its authorized source project, [Euthopiar](https://github.com/TheARCreactorGUY/Euthopiar) (v1.9.2).

Dark cinematic design. Huge posters. Buttery navigation. Plugin-powered sources. Find something to watch in **seconds**, not minutes.

## ✨ Features

- **Home** — hero spotlight carousel, continue watching, trending/popular rows, daily Top 10, anime tab, catalog regions.
- **Movies, Series & Anime** — full metadata details: cast, ratings (IMDb/TMDB), seasons & episodes, similar titles, trailers.
- **Powerful player** — Media3 ExoPlayer with HLS/DASH, sequential Matroska streaming, smart source failover, quality tiers, HW/SW decoder selection, audio DSP, subtitles (incl. ASS & external), skip intro/outro, next-episode countdown, PiP, gestures, and picture-perfect letterboxing.
- **Plugins & providers** — universal QuickJS plugin runtime (Nuvio-compatible), Stremio addon compatibility, official + community repositories, in-plugin search overlay.
- **Debrid** — Real-Debrid, AllDebrid and TorBox integration for premium link resolution.
- **Downloads & offline** — foreground download service, batch/multi-episode downloads, quality selection, offline badges, storage meter, download ledger.
- **Sync & tracking** — two-way Trakt and Simkl sync with OAuth 2.0 + PKCE, scrobbling, watchlists, playback progress sync (Supabase-backed where configured).
- **Search** — unified global search across all active sources with filters, locale-aware catalog routing and provider-aware duplicate collapsing.
- **Discover (optional)** — AI-powered recommendations using *your own* Google AI Studio key (stored locally, encrypted); no third-party recommender servers.
- **Caption Style Studio** — caption presets, fonts, colors, edges, backdrops, cue animations and placement zones, with live in-player preview.
- **Player brightness** — strict system-brightness default with OEM-scale reads, a two-hour manual-adjust window and clean restore (Android 10–16).
- **Languages** — 8 in-app languages (English, हिन्दी, Español, Português, العربية RTL, Français, Bahasa Indonesia, Türkçe) with per-app locale selection.
- **Library** — saved wall, playlists (create/add/detail), continue watching, downloads.
- **Profiles** — multiple profiles with PIN lock, custom & animated pixel avatars, profile studio.
- **TV companion** — pair your phone with a companion TV app for playback handoff and remote control (mDNS + UDP discovery, QR/IP+PIN pairing).
- **Cast & external playback** — DLNA/local proxy cast, open-in external players (VLC, MX, mpv, …).
- **Gifts & supporter cosmetics** — gift code redemption, pixel-art banners/avatars, all-free Full Vault (9 pixel scenes + 18 collector avatars unlocked for every profile), and the redesigned Aurora Supporters Wall with tier-tinted cards, circular avatars and supporter quotes (cosmetic only; no gameplay advantage).
- **Onboarding, walkthroughs, splash ignition** — cinematic onboarding flow with live appearance preview.
- **Settings** — appearance (glass/AMOLED/blur/reduce-motion), playback, subtitles, catalog regions, storage, privacy (Secure DNS), integrations, plugins manager, updates, TV companion, About.
- **Configuration backup/restore** — export & import full app configuration (accepts upstream-format backups too).
- **In-app updater** — checks this repository's GitHub releases, downloads and installs APK updates.
- **Android 8.0+ (API 26)** — phone & tablet; Android TV is a planned next delivery target (see [BLOCKERS.md](BLOCKERS.md)).

## 📦 Install

Grab the latest **debug or release APK** from [Releases](https://github.com/sascio/TAVRO/releases/latest), or download the `tavro-debug-apk` / `tavro-release-apk` artifacts from [GitHub Actions](https://github.com/sascio/TAVRO/actions).

> Note: no signing key is shipped with this repository. **Release builds require a production keystore supplied via environment variables and fail fast without it** — they never fall back to the debug key (see [RELEASE_SIGNING.md](RELEASE_SIGNING.md)). Debug builds use the standard debug keystore as usual.

## 🛠 Build from source

**Requirements:** JDK 17, Android SDK (compileSdk 36), network access to Google Maven / Maven Central / JitPack.

```bash
git clone https://github.com/sascio/TAVRO.git
cd TAVRO
chmod +x gradlew

./gradlew testDebugUnitTest     # unit tests (see test/ sources for the full suite)
./gradlew assembleDebug         # debug APK   -> app/build/outputs/apk/debug/

# release APK requires production signing credentials (RELEASE_SIGNING.md):
TAVRO_KEYSTORE_PATH=/abs/path/tavro-release.jks \
TAVRO_KEYSTORE_PASSWORD=… TAVRO_KEY_ALIAS=… TAVRO_KEY_PASSWORD=… \
./gradlew assembleRelease       # -> app/build/outputs/apk/release/
```

CI runs the same steps on every push/PR to `main` ([.github/workflows/ci.yml](.github/workflows/ci.yml)); tagging `v*` builds and attaches a release APK ([.github/workflows/release.yml](.github/workflows/release.yml)).

## ⚙️ Configuration

All secrets/keys live in untracked `local.properties` (never committed). The app builds and runs with empty defaults; integrations activate when keys are present:

| Key | Purpose |
|---|---|
| `TMDB_API_KEY` | TMDB metadata & search (no vault proxy — without a key, search reports an unavailable-source error with retry) |
| `TRAKT_CLIENT_ID` / `TRAKT_CLIENT_SECRET` | Trakt OAuth app credentials |
| `SIMKL_CLIENT_ID` | Simkl OAuth app credential |
| `SUBDL_API_KEY` | SubDL external subtitles |
| `SUPABASE_URL` / `SUPABASE_ANON_KEY` | Account sync, playback sync, gift entitlements |
| `GOOGLE_WEB_CLIENT_ID` | Google Sign-In |
| `GIFT_RECEIPT_PUBLIC_KEY` / `GIFT_WORKER_BASE_URL` | Gift receipt verification |
| `STATIC_CATALOG_BASE_URL` | Static home-catalog CDN base |
| `FREEKZ_KEY_TOKEN` | Optional provider token |
| `IS_SIDELOAD_BUILD` | `true` (default) = sideload distribution mode |

**OAuth redirect URIs** (register these with your own Trakt/Simkl app registrations):

- Trakt: `https://sascio.github.io/TAVRO/auth/trakt/` (page source: [auth/trakt/index.html](auth/trakt/index.html) — enable GitHub Pages from the repo root)
- Simkl: `Tavro://auth/simkl`

Deep-link schemes: `tavro://auth/{trakt,simkl}`, `tavro://gift`, `tavro-tv://pair` (legacy upstream schemes remain accepted as compatibility aliases — see [PARITY_CHECKLIST.md](PARITY_CHECKLIST.md)).

## 📚 Documentation

| Document | Contents |
|---|---|
| [FEATURE_INVENTORY.md](FEATURE_INVENTORY.md) | Exhaustive original-project feature → TAVRO implementation map |
| [PARITY_CHECKLIST.md](PARITY_CHECKLIST.md) | Feature-by-feature status (AUDITED / IMPLEMENTED / VERIFIED / BLOCKED) |
| [BLOCKERS.md](BLOCKERS.md) | Unresolved blockers & required external configuration |
| [CHANGELOG.md](CHANGELOG.md) | Release history (upstream heritage + TAVRO releases) |
| [PRIVACY.md](PRIVACY.md) | Privacy policy |
| [NOTICE.md](NOTICE.md) | Attribution, provenance & third-party notices |

## 📸 Screenshots

<p align="center">
  <img src="screenshots/home.jpg" width="180" alt="Home" />
  <img src="screenshots/trending.jpg" width="180" alt="Trending & Top 10" />
  <img src="screenshots/details.jpg" width="180" alt="Media details" />
  <img src="screenshots/library.jpg" width="180" alt="Library" />
</p>

<sub>Screenshots show the shared UI of the authorized source project; TAVRO preserves this interface and behavior by design.</sub>

## 🙏 Attribution

TAVRO is an independently maintained derivative of **[Euthopiar](https://github.com/TheARCreactorGUY/Euthopiar)** by **TheARCreactorGUY**, developed under explicit permission from the original project owner. The original author retains credit for the original work — see [NOTICE.md](NOTICE.md). If you find TAVRO useful, consider [supporting the original author](https://buymeacoffee.com/TheARCreactorGUY).

TAVRO uses Trakt and Simkl but is not endorsed or certified by either service.

## License

See [LICENSE](LICENSE) — this repository preserves the provenance and terms of the authorized source it derives from, together with [NOTICE.md](NOTICE.md).
