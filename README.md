<div align="center">

<img src="assets/tavro-logo.png" width="150" alt="TAVRO logo" />

# TAVRO

**Movies · Series · Anime**

Free, ad-free Android media discovery and playback.

[![Android](https://img.shields.io/badge/Android-8%2B-3DDC84?style=for-the-badge&logo=android)](https://github.com/sascio/TAVRO/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-Android-7F52FF?style=for-the-badge&logo=kotlin)](https://kotlinlang.org/)
[![Builds](https://img.shields.io/badge/Builds-GitHub_Actions-2088FF?style=for-the-badge&logo=githubactions)](https://github.com/sascio/TAVRO/actions)

[Features](#features) · [Download](#download) · [Build](#build-from-source) · [Docs](#documentation)

</div>

---

TAVRO is an Android app for discovering movies, TV series and anime, organizing your library and keeping track of what you watch. Use your own compatible sources and integrations with a cinematic, customizable interface.

## Features

- **Discover & search:** Trending titles, catalogs, anime, metadata, cast, trailers, recommendations and unified search.
- **Playback:** Media3 player, audio and subtitle controls, gestures, next-episode countdown, picture-in-picture and source selection.
- **Library:** Watchlist, playlists, watch history, continue watching, profiles and offline downloads.
- **Cloud Sync:** Optional Google or email/password account to sync supported profiles, library and preferences.
- **Tracking:** Trakt and Simkl integration.
- **Plugins & add-ons:** Compatible plugin repositories, Stremio add-ons and optional debrid integrations.
- **Personalization:** AMOLED and glass themes, subtitle styles, language preferences, avatars and free profile cosmetics.
- **TV & casting:** Companion pairing, DLNA and external player support.

Android 8.0+ (API 26). Some features require configured providers or accounts.

## Download

Download the current published APK from [GitHub Releases](https://github.com/sascio/TAVRO/releases/latest). Development builds are available in [GitHub Actions](https://github.com/sascio/TAVRO/actions). Signed release-test artifacts are for testing before publication.

## Build from source

Requirements: JDK 17 and Android SDK (compileSdk 36).

```bash
git clone https://github.com/sascio/TAVRO.git
cd TAVRO
chmod +x gradlew
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

Production builds require the owner's signing credentials and configuration; see [Release signing](RELEASE_SIGNING.md). The release-test workflow assembles a signed APK without creating a tag or publishing a release.

## Configuration

Use untracked local configuration or authorized CI settings. Never commit private credentials.

| Setting | Purpose |
|---|---|
| `TMDB_API_KEY` | Metadata and search |
| `TRAKT_CLIENT_ID`, `SIMKL_CLIENT_ID` | Tracking |
| `SUBDL_API_KEY` | Subtitles |
| `SUPABASE_URL`, `SUPABASE_ANON_KEY` | Cloud Sync |
| `GOOGLE_WEB_CLIENT_ID` | Google sign-in |
| `GIFT_RECEIPT_PUBLIC_KEY` | Gift receipt verification |

For setup details, see [First-party setup](FIRST_PARTY_SETUP.md) and [Supabase documentation](supabase/README.md).

## Documentation

- [Changelog](CHANGELOG.md)
- [Privacy policy](PRIVACY.md)
- [Release signing](RELEASE_SIGNING.md)
- [Development verification](docs/PORT_VERIFICATION.md)
- [Attribution and third-party notices](NOTICE.md)

## Support

[GitHub Issues](https://github.com/sascio/TAVRO/issues) · [tavroapp.support@gmail.com](mailto:tavroapp.support@gmail.com)

Please do not share personal account information or credentials in public issues.

## License and credits

TAVRO is an independently maintained, authorized derivative. Original authorship is credited to **TheARCreactorGUY**. See [NOTICE.md](NOTICE.md) and [LICENSE](LICENSE) for the source attribution, applicable terms and third-party credits. [Support the original author](https://buymeacoffee.com/TheARCreactorGUY).

TAVRO is not endorsed or certified by third-party services.
