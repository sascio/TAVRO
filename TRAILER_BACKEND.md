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
  the artwork — muted start, 300ms fade once frames render, letterbox
  detection/zoom, extraction in parallel with the configured start
  delay (0 = Instant), and playback ends back to the artwork instead
  of looping. `HeroTrailerAudioState` drives the mute toggle on the
  details and home heroes. Details hero autoplay defaults on (the
  settings toggle controls it); home hero is opt-in.

## Instant start

The delay slider's 0 setting is Instant (and the default). Latency
work in the backend timeline:

- The four InnerTube clients run in parallel instead of one after
  another.
- The watch page fetch stops as soon as the InnerTube API key and
  visitor data markers are seen (they sit near the start of the page),
  and the pair is cached for 30 minutes, so later titles skip the
  watch page entirely. A cached pair that stops working triggers one
  fresh fetch.
- Host probing races the candidate hosts; the first reachable host
  wins instead of waiting for the slowest. Adaptive video and audio
  probes run together.
- Hero extraction caps at 720p (fullscreen stays 1080p) and trailer
  surfaces use a fast-start load control (0.5s buffered to first play
  instead of the player default).
- Per-request timeout is 12s so a dead client cannot stall the start.

## Notes

- No new dependencies: everything uses libraries already in TAVRO
  (Media3 ExoPlayer incl. OkHttp datasource, OkHttp, coroutines,
  Coil 3, Compose Material3).
- Unit tests live under `core/src/test/java/com/tavro/core/trailer/`.
- A debug build without a `TMDB_API_KEY` (CI secret) has no trailer
  candidates for titles whose trailer data comes only from TMDB;
  addon-sourced titles are unaffected.
