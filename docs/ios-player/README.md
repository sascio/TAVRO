# TAVRO iOS Player Engine — Handover (Phase 6)

Branch `kmp/ios-player-engine`, draft PR #53 (base `kmp/player-api-design`).
Nothing merges without sascio's explicit permission.

Status (2026-12-29): Phase 0–4 CI-green (head 28cec14, run 52513881571,
all tests pass; adaptive pair via audio-add on FILE_LOADED, lifecycle
crash fixed). Phase 5 hardening applied (subtitle app-id mapping, stop
guards, INT64 video size, quality AUTO, error-mapping/fade/pending
settings fixes + expanded tests). Device verification by sascio pending;
behaviour counts as fixed only after sascio confirms on phone.

Files in this handover set:
- `INTEGRATION.md` — UI team integration guide
- `CAPABILITIES.md` — capabilities matrix + known limitations
- `LICENCE-NOTICES.md` — MPVKit LGPL notice draft + relinkability note
- `DEVICE-CHECKLIST.md` — device verification checklist for sascio

Engine: libmpv via MPVKit 1.1.1 LGPL product only (28 XCFrameworks,
pinned URLs + SHA-256 in `shared/mpvkit-lgpl.properties`, fetched at
build time, never committed; device slice ~81 MiB). Route A: Kotlin/Native
cinterop against libmpv C API (`shared/src/nativeInterop/cinterop/libmpv.def`).
GPL product excluded entirely.
