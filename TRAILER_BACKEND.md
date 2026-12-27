# Trailer backend

TAVRO plays trailers in-app through its own trailer backend. Every
trailer surface uses the same path: hero artwork autoplay (details and
home), the trailers rail, and the fullscreen overlay.

## How it works

- **Candidates:** `MediaDetail.trailers` carries the full trailer list
  for a title. `TmdbBridge` collects all TMDB trailer candidates
  (true-trailer-first, then by rank, deduplicated) and
  `ProviderRepository` feeds the list into both detail assembly paths;
  addon metadata parsing contributes its own list.
- **Selection:** `selectHeroTrailer` (`HeroTrailerSelector`) orders the
  candidates — a true YouTube "Trailer" first, then teasers and the
  rest. The hero walks the ordered list and tries the next candidate
  when one fails to extract or play, so a private, age-gated or
  region-blocked pick does not leave the title without a trailer.
  Explicit direct-media URLs from catalog metadata are fallback only:
  they play when no YouTube trailer exists or every YouTube candidate
  fails, never ahead of the extraction backend (a dead or hotlink-blocked
  catalog CDN link must not shadow a playable YouTube trailer).
- **Resolution:** `TrailerPlaybackResolver` resolves a candidate
  through `InAppYouTubeExtractor`, which reads YouTube stream URLs
  in-app using token-free InnerTube clients (visionos, android_vr,
  android, ios) with adaptive probes and dubbed-audio handling.
  `TrailerExtractionPlatform` provides probe tiers / host candidates
  and IPv4-first DNS, and exposes the shared OkHttp client.
- **Playback:** adaptive video and audio streams are merged in the
  player. `YoutubeChunkedDataSourceFactory` reads googlevideo streams
  in chunks over OkHttp; its client has no call timeout, since long
  chunk calls must not be killed mid-stream.
- **Hero surface:** `AmbientBackdropPlayer` autoplays the trailer over
  the artwork — muted start, short fade once frames render (120ms in
  Instant mode), letterbox detection/zoom, extraction in parallel with
  the configured start delay (0 = Instant), and playback ends back to
  the artwork instead of looping. In Instant mode the home carousel
  also prefetches the next slide's metadata and extraction, and the
  player starts on 250ms buffered instead of 500ms. `HeroTrailerAudioState` drives the mute toggle on the
  details and home heroes. Details hero autoplay defaults on (the
  settings toggle controls it); home hero is opt-in.

## Extraction behaviour

The extraction layer mirrors the StreamBridge trailer system, with
latency work on top: the watch-page Innertube API key + visitor data
are cached for 30 minutes (refreshed once if a cached pair yields no
formats), the four InnerTube clients race in parallel and the first
token-free client (visionos, android_vr) returning a usable adaptive
video+audio pair wins without waiting for the slowest client (the
rest are awaited only if that pair fails its probes), video and audio
probes run concurrently, host-candidate probes return on the first
reachable host, and resolved sources are cached for 30 minutes in
`TrailerPlaybackResolver` (invalidated on player error). If every
probe rejects, the best unprobed candidate still goes to the player,
since playback uses the chunked `&range=` parameter that googlevideo
honours even when the Range-header probe is rejected. Per-request
timeout is 20s, overall extraction timeout 30s, hero height cap 720p
(1080p elsewhere), and trailer players use a fast-start load control.

## Notes

- No new dependencies: everything uses libraries already in TAVRO
  (Media3 ExoPlayer incl. OkHttp datasource, OkHttp, coroutines,
  Coil 3, Compose Material3).
- Unit tests live under `core/src/test/java/com/tavro/core/trailer/`.
- A debug build without a `TMDB_API_KEY` (CI secret) has no trailer
  candidates for titles whose trailer data comes only from TMDB;
  addon-sourced titles are unaffected.
