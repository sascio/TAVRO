# TAVRO development integration / test gates

Base TAVRO commit: 3099c830e098fe389246dee0859edaf80162aed4.
Authorized source update range: tag 1.9.2 (c6fccd3f749060c50b87a412ded9245f9cc27e9e) to tag 1.9.7 (26614845061449b805bfc4484fa993d5f021a5b5); four source commits, 196 changed paths. Original provenance and license preserved in NOTICE/LICENSE/source release history. TAVRO version/package/config/signing and prior account flows remain independent.

| Area | Integration treatment |
|---|---|
| Localization/RTL/home | 8-language home labels, badges, hero shadows, regional presets and catalog headings ported |
| Typography | System and preset fonts, custom TTF/OTF import, typography tokens/rail scaling; font notices retained |
| Search and metadata | Shared fuzzy matcher, IMDb CDN suggestions, metadata caching/extras; preserve alternate-title matching, grouped results, progressive TMDB fallback and same-provider collision rules |
| Playback/sync/downloads | Resume guards, short and non-seekable source handling, profile-scoped sync, tracker reconciliation, PiP/exit and download refinements |
| Details | Four layouts, sticky header/search orb, cast/episode/trailer/recommendation rails, season metadata; retain red active tab underline and AniList recs |
| Navigation/profile | Navbar/profile changes and extracted Compose sections ported; preserve TAVRO sign-in, signup, reset/OTP and post-auth profile setup/selection |
| Gift and community UI | Hold-to-unwrap and rolling credits visuals against TAVRO's existing free entitlements; TAVRO's carousel and free cosmetics kept |
| Help/feedback | Public TAVRO GitHub issue tracker is available; private tickets and automatic crash uploads explicitly unavailable until a TAVRO-owned backend is available; no forwarding sessions/diagnostics to another service |
| Payment/sponsorship | Source payment badges, checkout verification, supporter upgrade offers and donation reminders deliberately excluded under TAVRO free/ad-free requirement |
| Logo | User-approved crimson T/play logo applied to current app, launcher (all densities, round, adaptive, monochrome) and website/favicon |
| Build/identity | TAVRO version, package, signing, secrets and CI preserved; source release images, website, version bumps and fundraising/docs not blindly imported |

## Backend compatibility

New optional acknowledgement RPC migration preserves the already deployed void RPC for installed clients. It reports accepted playback history keys using the same RLS/ownership and timestamp policy. Existing hosted schema works via compatibility fallback until migration deployment; no production change performed by this source integration.

## Verification status

- Original base commit Android/Supabase/signing CI passed.
- Reconciliation completed without unresolved merge markers; Kotlin parsed; Android resource XML parsed and no unresolved app string references found; 50 existing Python identity/OAuth/signing tests passed.
- All five migrations and four SQL schema/RLS/sync/gift suites passed against disposable embedded PostgreSQL, including the new playback acknowledgement test. No live data touched.
- Local Android compile blocked during Gradle plugin resolution. Requires exact-commit CI compile/unit/lint/Supabase suite and signed no-publish artifact. Static checks are not running Android verification.
- Physical Android tests: sign in, signup, Google/email verification, profile switching, press and hold in gift box, typography import, playback (short/non-seekable/switching), synchronized progress, Trakt/Simkl, search, Arabic layout, new icon.
- No release/tag/PR merge. No hosted mutation.
