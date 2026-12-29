# TAVRO feature update 1.9.8–1.9.11

Base: `67fd9544b244a7fb091cc39eb1453303eb6316d8`. Source range `26614845061449b805bfc4484fa993d5f021a5b5` (v1.9.7) through `a64da0e354e6e22e0e482dedccaf5e8a3e4a2c4f` (v1.9.11), four releases, 284 changed paths.

## Integration
- Playback: source selection ranking, adaptive audio discovery, safe probing/buffers, seek and download/audio integrity, updated sources UI, subtitle studio and language picker. Independent subtitle selection mode remains available.
- Home/catalog/details: provider selector, rail subpage, catalog v2 reader with independent configured base and live discovery fallback, metadata/recommendation additions, source badges, Glass sheets, startup retry and TAVRO crimson mark.
- Settings: grouped Appearance and Playback pages; Layout stays separate, including its home, card, detail and hero trailer controls and stream badge section. Automatic refresh matching, new ambience, glass performance and progressive blur controls. Search indexes new settings.
- Profiles: full-screen studio, free Summer Meadow artwork, existing free animated and static catalog, bundled TAVRO launcher variants. Eight icon color backgrounds use the same red T/play artwork, not other branding, and require no subscription.
- Reliability: DataStore 1.1.7, navigation 2.8.9, corruption recovery, per-profile dirty sync and per-setting diff, local cache and library updates, Trakt watchlist improvements, regression tests.

## Deliberate TAVRO differences
- Preserve package, dynamic version lineage, production signing and CI workflows; owner logo, homepage, terms, notices, licenses, Android account and OAuth state/PKCE, first-party Supabase and credentials. No hosted mutation or publication.
- The secure in-app updater is retained, with optional local update notification. No untrusted APK install fallback or remote version derived path.
- Paid gifts/supporters, donations, private ticket/crash upload, private premium imagery and private vault access are not copied. Existing free Gift Box and public support route remain. Exclusive original assets not available in the source range are not reconstructed.
- Settings navigation and Layout separation, independent account flow and updater installation UI are deliberate differences. New supported controls are connected to their existing preference stores rather than replacing these flows.

## Verification readiness
- 54 local identity/OAuth/release-signing checks pass. Kotlin source and resource static checks were performed; the Android compile requires CI: the local Gradle wrapper distribution could not download (network unreachable). Static parsing does not substitute for compile, unit tests, or device verification.
- Required next checks: exact-commit Android CI (`:core:testDebugUnitTest`, `:app:testDebugUnitTest`, debug assemble/lint, native artwork playback and Supabase tests), production-signed test APK if signing inputs available, then device upgrade verification. Do not merge or publish on static checks alone.
