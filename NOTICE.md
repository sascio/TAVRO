# NOTICE — TAVRO

## Ownership — All Rights Reserved

TAVRO is 100% owned by the project owner. All rights in TAVRO — including
its name, branding, source code, design, and releases — are reserved by the
project owner.

Strictly no one may copy, reproduce, distribute, redistribute, modify,
create derivative works from, rebrand, or present TAVRO, in whole or in
part, as their own work, and no one may use TAVRO for any purpose, without
the project owner's prior written permission. Viewing, downloading, or
forking this repository grants no licence or permission of any kind.

Third-party libraries and services listed below remain the property of their
respective owners and are used under their own licenses; this notice does
not claim ownership of them.

## Provenance

TAVRO is an independently maintained Android application.



TAVRO preserves the original application's complete feature set, screens, and
behavior while establishing its own independent identity (`com.tavro.app`),
branding, repository, and release lineage.



## External services

TAVRO's backend independence is documented in `BACKEND_INDEPENDENCE_AUDIT.md`.
Current state of every third-party endpoint:

| Endpoint | Purpose | State |
|---|---|---|
| `api.themoviedb.org/3` | TMDB API (official) | **Active default** — TAVRO's `TMDB_API_KEY` (see `BACKEND_MIGRATION_PLAN.md` §K1) |

## Third-party dependencies (summary)

TAVRO bundles and depends on third-party libraries under their upstream
licenses, including (non-exhaustive):

- AndroidX (Core KTX, Lifecycle, Navigation, Room, DataStore, Credentials,
  Palette, Media3) — Apache License 2.0
- Jetpack Compose — Apache License 2.0
- Kotlin standard library & kotlinx-serialization / coroutines — Apache License 2.0
- OkHttp / Okio — Apache License 2.0
- Coil 3 — Apache License 2.0
- Jsoup — MIT License
- Haze (dev.chrisbanes.haze) — Apache License 2.0
- Android YouTube Player (Pierfrancesco Soffritti) — MIT License
- QuickJS / quickjs-kt — MIT License
- Nuvio engine (`lib-nuvio-engine-android`) — as declared by its upstream artifact
- Chicory (com.dylibso.chicory) — Apache License 2.0
- Jackson (jackson-module-kotlin) — Apache License 2.0
- Google Identity / Play Services Auth — as declared by Google
- JUnit 4 — Eclipse Public License 1.0
- Robolectric — Apache License 2.0



## Trademarks

"Trakt", "Simkl", "TMDB", "Real-Debrid", "AllDebrid", "TorBox", "Stremio" and
others are trademarks of their respective owners. TAVRO is not affiliated with,
endorsed by, or certified by these services.
