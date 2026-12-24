# Trailer playback port — StreamBridge → TAVRO

Date: 2026-12-24
Source: StreamBridge (`sascio/MyBridge`, package `com.nuvio.app`, GPL-3.0)
Target: TAVRO (package `com.tavro`, Android-only)
Base branch: `arena/262be263-tavro` (this v2 redo; the first attempt was
based on old `main` and its debug APK crashed on launch — see below)

## Background

TAVRO already contained an older, diverged copy of the trailer system
(ambient backdrop hero trailer, fullscreen overlay, letterbox handling,
chunked datasource, InnerTube extractor under `core/.../trailer/`).
This change therefore **syncs the extraction core to the latest
StreamBridge version and adds the missing pieces**, rather than adding a
second parallel implementation.

The arena base branch already had newer trailer plumbing than `main`:
`MediaDetail.trailers: List<MediaTrailer>`, a localized `TrailersRail`
in the details screen, full addon trailer-list parsing in
`AddonMetaParser`, `TrailerPreviewPolicy`, and native trailer
localization. Those were kept as-is (not regressed); the port was
adapted onto them instead of adding the parallel `TrailerItem` model /
`DetailTrailersSection` UI used in the first attempt.

## Copied / synced from StreamBridge (adapted to `com.tavro`)

- `core/.../trailer/InAppYouTubeExtractor.kt` — synced to latest
  StreamBridge (token-free `visionos` + `android_vr` clients, adaptive
  probes, dubbed-audio handling). Adaptations: Kermit logging replaced
  with `android.util.Log`; TAVRO's existing 25-minute extraction cache,
  `clearCache`/`invalidateCache`, and public `extractVideoId` preserved.
- `core/.../trailer/TrailerExtractionPlatform.kt` — latest StreamBridge
  version (probe tiers / host candidates, IPv4-first DNS). Exposes the
  shared OkHttp client for the chunked datasource.
- `app/.../ui/details/YoutubeChunkedDataSourceFactory.kt` — OkHttp-based
  chunked datasource using `TrailerExtractionPlatform.httpClient`.
- `core/.../trailer/HeroTrailerSelector.kt` — hero trailer selection
  logic ported from StreamBridge `details/HeroTrailerSelector.kt`,
  adapted to arena's `MediaTrailer` model. Wired into
  `AddonMetaParser` for hero `trailerUrl` choice.
- `core/.../trailer/HeroTrailerAudioState.kt` — per-surface hero mute
  state ported from StreamBridge. **Not yet wired into the details mute
  UI.**
- Unit tests under `core/src/test/java/com/tavro/core/trailer/`
  (`HeroTrailerSelectorTest`, `InAppYouTubeExtractorSingleUrlTest`),
  adapted from StreamBridge tests (JUnit4; `runTest` → `runBlocking`).

## Data-model / plumbing changes (TAVRO-side)

- Arena's existing `MediaDetail.trailers: List<MediaTrailer>` kept
  (existing single `trailerUrl` kept for the hero/ambient player).
- `TmdbBridge` now collects **all** TMDB trailer candidates into
  `EnrichedMetadata.trailers` (sorted true-trailer-first, then by rank,
  deduplicated) instead of only the single best one.
- `ProviderRepository` feeds that full list into both detail assembly
  paths (`buildEnrichedMediaDetail` and `mergeAddonWithEnriched`),
  falling back to arena's `TmdbMediaExtrasClient.resolveTrailers`.
- `AddonMetaParser` already parsed the full trailers list on arena;
  only the hero choice now goes through `selectHeroTrailer`.

## Not ported as separate files (TAVRO equivalents already exist)

StreamBridge's `TrailerPlayer`, `TrailerPlayerControls`,
`TrailerPlaybackState`, `TrailerPlayerPopup`, and
`HeroTrailerPlayerSurface` were **not** copied as separate files:
TAVRO's `TrailerPlayerSurface.kt`, `AmbientBackdropPlayer.kt`, and the
fullscreen overlay already cover playback surface, controls, and hero
integration. Likewise `TrailerItem`/`DetailTrailersSection` from the
first attempt were dropped in favour of arena's `MediaTrailer` /
localized `TrailersRail`. This is therefore not a 1:1 file copy.

## Excluded

- iOS variants (TAVRO is Android-only).
- Play Store (no-extraction) variants.
- No new dependencies were added; everything uses libraries already in
  TAVRO (Media3 ExoPlayer incl. OkHttp datasource, OkHttp, coroutines,
  Coil 3, Compose Material3).

## Licensing

StreamBridge (`sascio/MyBridge`) is licensed **GPL-3.0**. TAVRO's
`LICENSE` is currently "Other". Code copied from a GPL-3.0 project
means the combined work likely falls under GPL-3.0 terms for
distribution. This needs the project owner's decision before release.

## v3 — StreamBridge trailer backend wired as TAVRO's trailer backend

Device test of v2 showed the hero artwork did not autoplay trailers like
StreamBridge. Root cause: the arena base deliberately treated YouTube
trailers as manual/external only (`TrailerPreviewPolicy` direct-media-only
autoplay, a "watch" button opening the YouTube app, and rail taps opening
the external app), so the ported extraction backend was never reachable
from hero autoplay. The StreamBridge backend is now the backend every
trailer surface uses:

- Hero selection: `selectHeroTrailer` (StreamBridge selector) over
  `MediaDetail.trailers`; direct-media trailers remain only as fallback.
- Resolution: `TrailerPlaybackResolver` -> `InAppYouTubeExtractor`
  (visionos/android_vr token-free clients) -> `TrailerPlaybackSource`
  (adaptive video+audio pair, merged in the player).
- Hero surface: `AmbientBackdropPlayer` (StreamBridge
  `HeroTrailerPlayerSurface` equivalent: chunked datasource, merging
  source, letterbox detection/zoom, 300ms fade over artwork, muted start,
  extraction in parallel with the start delay, ends back to artwork
  instead of looping). Wired into details hero (phone + tablet) and home
  hero carousel. `HeroTrailerAudioState` now drives mute on both surfaces.
- Trailers rail tap and fullscreen overlay resolve in-app through the
  same backend (`TrailerPlayerSurface`); the external-YouTube manual path
  was removed.
- Details hero autoplay defaults on (settings toggle still controls it);
  home hero remains opt-in, as in StreamBridge.
- Fixed a port regression: the chunked datasource client inherited the
  extraction client's 20s `callTimeout`, killing long googlevideo chunk
  calls; it is now disabled, matching StreamBridge's base client.

## v4 — instant hero start + candidate fallback

Device test of v3: hero trailer played, but late, and some titles never
played. The Instant setting already existed (delay slider 0 = Instant,
default 0, extraction in parallel with the delay); the latency was in the
backend timeline, inherited from StreamBridge's sequential design:

- The four Innertube clients (visionos, android_vr, android, ios) ran one
  after another. They now run in parallel (live check from sandbox:
  ~2.39s sequential vs ~0.86s parallel for the same four requests).
- The watch page was downloaded in full (~1.44 MB) just to read the
  Innertube API key + visitor data, which sit in the first ~67 KB. The
  fetch now stops once both markers are seen, and the pair is cached for
  30 minutes (one fresh-watch retry if a cached pair stops working), so
  later titles skip the watch page entirely.
- Host probing waited for every candidate host (`awaitAll`); the slowest
  or dead host set the start time. Probes now race, first reachable wins.
  Adaptive video+audio probes also run together instead of sequentially.
- Hero extraction caps at 720p (fullscreen stays 1080p) and trailer
  surfaces use a fast-start load control (0.5s buffered to first play
  instead of ExoPlayer's ~2.5s default).
- Per-request timeout 20s -> 12s so a dead client cannot stall the start.

Some titles never played because only one candidate was ever tried: a
private / age-gated / region-blocked pick, or a malformed youtubeKey that
won selection and resolved to nothing, ended hero playback for the title.
The hero now walks the ordered candidate list (selector priority, valid
YouTube ids only, embed/shorts URLs included) and tries the next trailer
on extraction or player failure, on both details and home heroes.

Known separate caveat: the debug APK still has a blank `TMDB_API_KEY`
(CI secret), so titles whose trailer data comes only from TMDB have no
candidates at all; addon/Cinemeta titles are unaffected.
