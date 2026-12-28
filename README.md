<div align="center">

<img src="assets/tavro-readme-banner.svg" width="100%" alt="TAVRO — Movies, Series, Anime" />

<img src="assets/tavro-logo.png" width="136" alt="TAVRO crimson play-mark logo" />

# TAVRO

**A better way to discover, organize and enjoy your favorite stories.**

Free, ad-free media discovery and playback for Android.

[![Public Release](https://img.shields.io/github/v/release/sascio/TAVRO?display_name=tag&label=Public%20release&color=E50914&style=for-the-badge&logo=github&logoColor=white&labelColor=141414)](https://github.com/sascio/TAVRO/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=3DDC84&labelColor=141414)](#install)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=7F52FF&labelColor=141414)](https://kotlinlang.org/)
[![Cloud Sync](https://img.shields.io/badge/Cloud_Sync-Supabase-3ECF8E?style=for-the-badge&logo=supabase&logoColor=3ECF8E&labelColor=141414)](#account-and-sync)

![Stars](https://img.shields.io/github/stars/sascio/TAVRO?style=flat-square&logo=github&color=E50914&labelColor=141414)
![Forks](https://img.shields.io/github/forks/sascio/TAVRO?style=flat-square&color=E50914&labelColor=141414)
![Downloads](https://img.shields.io/github/downloads/sascio/TAVRO/total?style=flat-square&color=E50914&labelColor=141414)
![Issues](https://img.shields.io/github/issues/sascio/TAVRO?style=flat-square&color=E50914&labelColor=141414)

[![Download Public APK](https://img.shields.io/badge/%E2%AC%87%20DOWNLOAD%20APK-Public%20release-E50914?style=for-the-badge&labelColor=141414)](https://github.com/sascio/TAVRO/releases/latest)
[![Browse Releases](https://img.shields.io/badge/ALL%20RELEASES-Browse-24292F?style=for-the-badge&labelColor=141414)](https://github.com/sascio/TAVRO/releases)

[Overview](#overview) · [Screenshots](#screenshots) · [Features](#features) · [Plugins](#plugins-and-sources) · [Install](#install) · [Build](#build-from-source) · [FAQ](#faq)

</div>

---

## Overview

**TAVRO** brings discovery, playback and your personal library together in one cinematic Android experience. Browse regional trends, explore new movies, series and anime, then connect the compatible sources you choose.

<table>
<tr>
  <td align="center" valign="top" width="25%"><h3>🎬</h3><b>Movies</b><br/><sub>Browse blockbusters, classics and hidden gems.</sub></td>
  <td align="center" valign="top" width="25%"><h3>📺</h3><b>Series</b><br/><sub>Explore seasons and keep your progress organized.</sub></td>
  <td align="center" valign="top" width="25%"><h3>🌸</h3><b>Anime</b><br/><sub>Discover seasonal titles and build your watchlist.</sub></td>
  <td align="center" valign="top" width="25%"><h3>🔌</h3><b>Plugins</b><br/><sub>Connect user-configured catalogs and sources.</sub></td>
</tr>
</table>

## Screenshots

<div align="center">

| 🏠 Editorial Home | 🔥 Regional Trends |
|:---:|:---:|
| <a href="screenshots/tavro-home.jpg"><img src="screenshots/tavro-home.jpg" width="170" alt="TAVRO Home hero and movie discovery" /></a> | <a href="screenshots/tavro-trending.jpg"><img src="screenshots/tavro-trending.jpg" width="170" alt="TAVRO regional trending and Top 10" /></a> |
| **🔍 Smart Search** | **✨ Mood Discovery** |
| <a href="screenshots/tavro-search.jpg"><img src="screenshots/tavro-search.jpg" width="170" alt="TAVRO search and trending suggestions" /></a> | <a href="screenshots/tavro-mood.jpg"><img src="screenshots/tavro-mood.jpg" width="170" alt="TAVRO mood discovery with seasonal Sakura styling" /></a> |

**📚 Your Library**

<a href="screenshots/tavro-library.jpg"><img src="screenshots/tavro-library.jpg" width="170" alt="TAVRO saved titles and Library" /></a>

<sub>Tap a screenshot to view it at full size.</sub>

<sub>Actual TAVRO development-build screenshots. Features shown may not yet be in the current public release.</sub>

</div>

## Features

<table>
<tr>
<td width="50%" valign="top">

### 🏠 Cinematic Home

Artwork-led hero carousel, regional **Top 10** and trending rows, curated catalogs and Continue Watching.

### ✨ Mood Discovery

Find something for your mood, with seasonal visual themes and optional AI-powered recommendations using your configured Google AI Studio key.

### 🔍 Search & Metadata

Unified search, cached metadata, title and alternate-title matching, cast and crew, ratings, and related titles.

### 🎞️ Details & Playback

A cinematic details screen, Media3 playback, audio and subtitle selection, gesture controls, external player support and picture-in-picture.

### ▶️ Trailer Previews

Independent Home and Details controls for compatible direct-video trailer previews, with sound and start-delay options. YouTube trailers open manually through their official player.

</td>
<td width="50%" valign="top">

### 📚 Personal Library

Watchlists, playlists, history, playback progress, Continue Watching and offline downloads where supported by your sources.

### ☁️ Account & Cloud Sync

Optional sign-in with Google or email and password. Sync supported account profiles, library data and preferences through TAVRO Cloud Sync.

### 🎨 Make It Yours

AMOLED and glass themes, adjustable subtitle appearance, avatars, profile PINs, free cosmetics and flexible layout preferences.

### 🌍 Eight Languages

English, Hindi, Spanish, Portuguese (Brazil), Arabic with RTL support, French, Indonesian and Turkish.

### 🔗 Connected Experience

Optional Trakt and Simkl tracking, compatible local TV companion pairing and DLNA support.

</td>
</tr>
</table>

## Plugins and sources

TAVRO separates catalog discovery from playback through its modular plugin and add-on system. Configure compatible plugin repositories, Stremio add-ons and optional integrations from the app's settings. Sources and availability vary by provider.

```text
TAVRO
 ├─ Catalogs and metadata
 ├─ User-configured plugins and add-ons
 └─ Playback sources → Media3 player
```

> TAVRO is a media client, not a content-hosting service. It does not provide or guarantee access to copyrighted movies, series or anime. Use content and sources you are authorized to access.

## Account and sync

You can use TAVRO without an account. If you choose to sign in, supported library and preferences can be synchronized through the TAVRO backend.

| | |
|---|---|
| **Sign-in** | Google or email/password |
| **Profiles** | Profile selection, avatars and supported preferences |
| **Library** | Watchlists, playlists and history |
| **Playback** | Watch progress and Continue Watching |
| **Privacy** | See the [privacy policy](PRIVACY.md) for what is stored and how to manage your data. |

Some services require configuration, connectivity or a separate provider account. The screenshots and feature overview describe the active development branch; the published APK may include an earlier feature set.

## Install

<table>
<tr>
  <td align="center" valign="top" width="25%"><h3>1️⃣</h3><b>Download</b><br/><sub>Get the APK from the <a href="https://github.com/sascio/TAVRO/releases/latest">latest public release</a>.</sub></td>
  <td align="center" valign="top" width="25%"><h3>2️⃣</h3><b>Install</b><br/><sub>Open the APK. Android may ask you to allow installation from this source.</sub></td>
  <td align="center" valign="top" width="25%"><h3>3️⃣</h3><b>Personalize</b><br/><sub>Choose your preferences and set up your profile.</sub></td>
  <td align="center" valign="top" width="25%"><h3>4️⃣</h3><b>Connect sources</b><br/><sub>Add compatible sources in Settings before playback.</sub></td>
</tr>
</table>

<div align="center">

[![Get TAVRO](https://img.shields.io/badge/GET%20TAVRO-Public%20APK-E50914?style=for-the-badge&logo=android&logoColor=white&labelColor=141414)](https://github.com/sascio/TAVRO/releases/latest)

</div>

| Platform | Availability |
|---|---|
| **Android phones and tablets** | Android 8.0+ (API 26) |
| **Latest published release** | [TAVRO v1.0.0](https://github.com/sascio/TAVRO/releases/tag/v1.0.0) |
| **Development builds** | [GitHub Actions](https://github.com/sascio/TAVRO/actions); test artifacts are not public releases. |

## Build from source

```bash
git clone https://github.com/sascio/TAVRO.git
cd TAVRO
chmod +x gradlew
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

The debug APK is generated in `app/build/outputs/apk/debug/`.

<details>
<summary><b>Build requirements and configuration</b></summary>

- JDK 17 and Android SDK with API 36 installed.
- Use untracked local configuration or authorized CI settings; never commit credentials.
- Production APKs require TAVRO's signing configuration. See [Release signing](RELEASE_SIGNING.md).

| Setting | Purpose |
|---|---|
| `TMDB_API_KEY` | Metadata and search |
| `TRAKT_CLIENT_ID`, `SIMKL_CLIENT_ID` | Tracking integrations |
| `SUBDL_API_KEY` | Subtitles |
| `SUPABASE_URL`, `SUPABASE_ANON_KEY` | Cloud Sync |
| `GOOGLE_WEB_CLIENT_ID` | Google sign-in |
| `GIFT_RECEIPT_PUBLIC_KEY` | Gift receipt verification |

See [First-party setup](FIRST_PARTY_SETUP.md) and the [Supabase backend guide](supabase/README.md) for details.

</details>

## FAQ

<details>
<summary><b>Is TAVRO free?</b></summary>

TAVRO is free and ad-free. Third-party sources and optional integrations have their own availability and service terms.

</details>

<details>
<summary><b>Do I need an account?</b></summary>

No. You can browse without an account. Sign in to enable supported cloud synchronization.

</details>

<details>
<summary><b>Why is a movie or series not playing?</b></summary>

Playback depends on the sources you configure. Check that your compatible add-ons are enabled and provide a supported stream for the title.

</details>

<details>
<summary><b>Does every trailer autoplay?</b></summary>

No. Automatic artwork previews require a compatible direct-video trailer source and are disabled by default. YouTube trailers can be opened using the manual trailer action.

</details>

<details>
<summary><b>How can I report a bug or suggest a feature?</b></summary>

[Open a GitHub issue](https://github.com/sascio/TAVRO/issues) with a description, app version and steps to reproduce. Never share private account information or credentials in an issue.

</details>

## Documentation

- [Changelog](CHANGELOG.md)
- [Privacy policy](PRIVACY.md)
- [First-party setup](FIRST_PARTY_SETUP.md)
- [Supabase backend](supabase/README.md)
- [Release signing](RELEASE_SIGNING.md)
- [Development verification](docs/PORT_VERIFICATION.md)
- [Third-party notices](NOTICE.md)

## Disclaimer and license

**TAVRO is 100% owned by the project owner — all rights reserved. Strictly no one may copy, distribute, or modify TAVRO, in whole or in part, without the project owner's prior written permission.**

TAVRO is independently maintained. Applicable terms are documented in [NOTICE.md](NOTICE.md) and [LICENSE](LICENSE). TAVRO is not endorsed, sponsored or certified by third-party services.

Media and metadata availability depend on your configured sources. Respect applicable copyright laws and provider terms.

## Support the project

Help improve TAVRO by reporting bugs, suggesting features or starring the repository.

[GitHub Issues](https://github.com/sascio/TAVRO/issues)

<div align="center">

<sub>DISCOVER · WATCH · MAKE IT YOURS</sub>

</div>
