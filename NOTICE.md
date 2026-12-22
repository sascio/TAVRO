# NOTICE — TAVRO

## Provenance

TAVRO is an independently maintained Android application derived from the
**Euthopiar** project:

- Upstream repository: <https://github.com/TheARCreactorGUY/Euthopiar>
- Original author: **TheARCreactorGUY**
- Source import: Euthopiar `v1.8.0` (upstream commit `40be2d5`, "release: v1.8.0")
- Authorization: the original project owner explicitly granted permission to use
  the project as the source for TAVRO.

TAVRO preserves the original application's complete feature set, screens, and
behavior while establishing its own independent identity (`com.tavro.app`),
branding, repository, and release lineage.

**Original authorship credit belongs to TheARCreactorGUY.** TAVRO does not
claim to have originated the underlying application design, features, or code
base. If you enjoy this software, consider supporting the original author:
<https://buymeacoffee.com/TheARCreactorGUY>

## Preserved historical records

- [CHANGELOG.md](CHANGELOG.md) documents TAVRO releases and links to the preserved original release history in [docs/source-release-history.md](docs/source-release-history.md).
- Upstream asset URLs (screenshots, gift artwork) hosted in the original
  repository are referenced as-is where they remain the canonical location.

## External services

TAVRO's backend independence is documented in `BACKEND_INDEPENDENCE_AUDIT.md`.
Current state of every third-party/original-owner endpoint:

| Endpoint | Purpose | State |
|---|---|---|
| `api.themoviedb.org/3` | TMDB API (official) | **Active default** — TAVRO's `TMDB_API_KEY` (see `BACKEND_MIGRATION_PLAN.md` §K1) |
| `euthopiar-vault.sehgalvansh716.workers.dev` | Original owner's TMDB vault proxy | **No longer a default** (severed in `3c0cd19`); recognized only to rewrite plugin-supplied URLs to the official API |
| `thearcreactorguy.github.io/Euthopiar-Catalogs` | Original static home-catalog CDN | **No longer a default** — static catalog disabled unless a TAVRO-owned mirror is configured |
| `euthopiar-gifts.sehgalvansh716.workers.dev` | Original gift worker | **No longer a default** (field unused at runtime); declared only as a legacy deep-link host so old gift links still open the app |
| `raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json` | Official plugin repository | **Still active** — TAVRO-owned mirror prepared in `BACKEND_MIGRATION_PLAN.md` §P1 (owner action) |
| `raw.githubusercontent.com/TheARCreactorGUY/Euthopiar/...` | Upstream-hosted gift artwork | Referenced only by artwork rows in the deployer's Supabase data; re-hosting plan §S2 |
| `api.alldebrid.com/...?agent=tavro` | AllDebrid application identifier | **Active** — rebranded from `Euthopiar` in `3c0cd19` (free-form public-API parameter) |
| `buymeacoffee.com/TheARCreactorGUY` | Original author's donation page | **Active — required attribution** |

No credential, API key, client ID, or tenant of the original project exists in
this repository (verified — see `OAUTH_CREDENTIAL_INVENTORY.md` §7).

Legacy wire formats (deep-link scheme `euthopiar://`, TV-companion mDNS type
`_euthopiar._tcp.`, UDP discovery magics, QR scheme `euthopiar-tv://`,
upstream configuration-backup marker) are still **accepted** as compatibility
aliases so that existing links, backups, and companion-TV installs keep
working. TAVRO's own primary values are `tavro://`, `_tavro._tcp.`,
`TAVRO_DISCOVER_V1`, and `tavro-tv://`.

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

The definitive license text for each dependency ships with its artifact; consult
the corresponding upstream project for full terms.

## Trademarks

"Trakt", "Simkl", "TMDB", "Real-Debrid", "AllDebrid", "TorBox", "Stremio" and
others are trademarks of their respective owners. TAVRO is not affiliated with,
endorsed by, or certified by these services.
