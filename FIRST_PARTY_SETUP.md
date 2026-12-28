# TAVRO setup and verification
Single operational guide; no credentials belong in Git. Configuration resolves environment variables (CI) first, then untracked `local.properties`, then defaults in `core/build.gradle.kts`.

## Services
- **Supabase:** apply the checked-in migrations and deploy `mint-gift-receipt` to the TAVRO-owned project, never to another tenant. See [backend guide](supabase/README.md) for schema, environments and receipt key setup. Google OAuth and email/password sign-in are both supported. Email signup and resets use verification codes via configured first-party SMTP. The base migrations and gift function were deployed; the newly added playback acknowledgement migration still needs deployment only after CI passes. Keep RLS enabled, never embed service-role keys.
- **Google:** use the Android app `com.tavro.app` and register the production signing certificate; configure the TAVRO Google web OAuth client in Supabase. Use the branded support contact and test in the signed APK, not an ephemeral CI debug signature.
- **Trakt:** register an OAuth application with PKCE and `https://sascio.github.io/TAVRO/auth/trakt/` redirect. The GitHub Pages callback forwards to `tavro://auth/trakt`. Keep secrets out of client builds.
- **Simkl:** register a public OAuth client and `tavro://auth/simkl` redirect.
- **Metadata:** use an owned TMDB v3 API key against the official API; static catalog mirror is opt-in via a TAVRO-owned base URL. Public catalog/IMDb suggestions and AniList may be accessed by title queries. Legacy plugin-supplied vault URLs are rewritten to the official API, never used as a default API.
- **Plugins:** compatible repositories remain user-configurable. See source for the official TAVRO repository URL; verify manifest reachability before release.
- **Private support and automatic crash upload:** disabled until a first-party endpoint is provisioned; GitHub Issues remains available. No third-party private worker receives sessions or crash logs.

## Configuration keys
| Key | Purpose |
|---|---|
| `SUPABASE_URL`, `SUPABASE_ANON_KEY` | User auth, RLS-protected cloud sync |
| `GOOGLE_WEB_CLIENT_ID` | Google OAuth |
| `TRAKT_CLIENT_ID`, `SIMKL_CLIENT_ID` | Official tracking |
| `TMDB_API_KEY`, optional `TMDB_API_BASE_URL` | Metadata |
| `GIFT_RECEIPT_PUBLIC_KEY` | Receipt validation (public SPKI base64 key) |
| `SUBDL_API_KEY`, `FREEKZ_KEY_TOKEN` | Optional providers |
| `STATIC_CATALOG_BASE_URL` | Optional owned mirror |

`GIFT_WORKER_BASE_URL` is legacy compatibility only. Private SMTP, Supabase service-role, signing and receipt-signing private keys must never be committed or put in APKs.

## Release gates
1. Run Android unit tests, lint and assemble; run Supabase migrations/RLS/RPC and edge-function tests. Use [release signing](RELEASE_SIGNING.md) to make a signed no-publish test artifact.
2. On a physical Android phone, install over the existing TAVRO (no uninstall). Verify Google and email sign-in, signup verification/reset, account/profile selection and sync across profiles. Test empty/local guest account and sign-out.
3. Test playback/resume (including source switches, short clips and non-seekable sources), watchlist, Continue Watching/Undo, downloads, subtitles/audio language, Trakt and Simkl, addon search results and details.
4. Confirm the TAVRO backend owns the configured API endpoints, no tokens or private data go to unrelated services, and verify privacy disclosures. Do not merge or publish solely from a passing build.

Historical audit snapshots and temporary implementation reports are retained in Git history. Current source, tests, migrations and this guide are authoritative.
