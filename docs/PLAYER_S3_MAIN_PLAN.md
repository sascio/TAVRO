# Player S3 — main player behind the common contract

S1 put the details hero behind `TavroPlayer`, S2 the home preview and the
ambient backdrop. S3 is the fullscreen player (`PlaybackMode.MAIN`). This
note records the audit that shaped the slice order, so nobody has to
re-derive why the main player cannot move in one step.

## Audit: what the main player actually is today

- `PlayerViewModel` (~7.5k lines) owns the engine. `initExoPlayer` builds
  it with a custom renderers factory (video decoder modes, FFmpeg audio
  fallback), a track selector, a preference/RAM-sized load control, a media
  source factory with seekable extractors plus overriding data sources,
  audio attributes, wake mode and an audio-DSP session. Decoder/audio mode
  switches release and rebuild the whole engine (`playerInstanceVersion`
  tells the screen to rebind the surface).
- Load (`playStreamSourceInternal` / `buildMediaSource`) is source-shaped,
  not URL-shaped: sequential-stream engine, loopback P2P Matroska,
  disguised HLS, masqueraded MIME, response-header overrides, sanitized
  DASH, header/cookie handling, DRM, external-subtitle merging, offline
  files. A bare `MediaItem.fromUri` load would silently bypass all of it.
- The engine listener carries policy, not just state: timeline/live/
  duration classification, ready-settle and resume guard, bogus-short-clip
  detection, error self-healing (format promotion, software-decoder and
  FFmpeg fallbacks), smart failover, track extraction, cue delivery to the
  external subtitle engine, watchdog inputs.
- Commands split into two kinds. User-facing basic commands are thin:
  play/pause guards, speed (cycle/sheet/hold-for-2x, all 0.5x–2x today),
  aspect mode (UI transform + preference). The rest carry policy: seek
  (300 ms debounce, pending target, resume guard, duration fallback from
  progress/UI state when the engine reports none), tracks/qualities
  (track-selector overrides plus server-switch entries), subtitles
  (embedded override, external engine, delay, style), dialogue boost /
  night DRC (`AudioDspManager` + dynamics processing), decoder mode
  (engine rebuild), PiP (activity-level `PipController`), volume (system
  volume gestures plus the sleep-timer fade writing engine volume
  directly).

## S3a (this slice): surface + basic commands + state

`MainTavroPlayer` wraps the ViewModel-owned engine — one adapter per
engine instance, created and detached alongside it; adapter `release()`
never releases the engine. Wired: surface binding
(`PlayerScreen` → `bindMainSurface` → adapter), play/pause (guards
unchanged), speed (cycle, sheet, hold-for-2x, decoder-switch and session
restores), aspect-mode state mirror (transform stays in the screen), and
the contract state/events snapshot (phase, 500 ms position ticker,
duration, buffered, video size, first frame, typed error; error clears
when the engine buffers/plays again after failover).

Implemented but deliberately not wired in S3a: seek (contract clamp had
no duration fallback yet — routing the ViewModel seek through it could
move the target on sequential/live sources; closed in S3b below) and
mute/volume (volume ownership is system volume + sleep-timer fade today).

Capabilities are all false and DRM is `NONE`: they describe only what this
contract instance implements. PiP, dialogue boost, night DRC, decoder
mode and subtitle styling work in the app through the ViewModel/activity,
but no UI may gate those existing features on these flags until the slice
that moves each feature flips its flag together with the implementation.
`load()` rejects untouched with `UNKNOWN`/`SHOW_MESSAGE` — a programming
boundary, never a failover trigger.

## S3b (seek dispatch wired; load + state ownership still bound)

Seek dispatch moved behind the contract without moving seek policy:

- The adapter takes a `durationFallbackMs` provider (progress duration,
  then UI duration — the ViewModel's historical chain). Effective seek
  duration is engine-first, fallback-second, unknown-last
  (`effectiveMainSeekDurationMs`); the clamp, fallback precedence and
  relative-target accumulation are pure functions pinned by contract
  tests, and the ViewModel's own arithmetic now calls those same
  functions, so the two sides cannot drift.
- Routed through the adapter: immediate `seekTo`, the debounced relative
  seek's final dispatch, restart-from-beginning. Staying in the
  ViewModel, unchanged: 300 ms debounce, pending-target accumulation,
  resume guard, ready-settle, progress save, subtitle/UI updates.
- Engine-identity guard: dispatch uses the adapter only when it wraps
  the exact engine the ViewModel captured, so a decoder-switch rebuild
  inside the debounce window cannot redirect a seek to the new engine.
- One bounded, deliberate difference: the adapter re-clamps with the
  fallback as it stands at dispatch. Immediate seek/restart are
  same-instant, identical target. A debounced seek whose fallback
  duration shrank during the 300 ms (engine duration still unknown)
  clamps to the newer shorter end — earlier only, never past the known
  end. Engine-known durations are unaffected.
- Capabilities unchanged (seek has no flag); `load()` still rejects
  untouched.

Load and state ownership did **not** move in this slice, by audit:

- Load is source-shaped, not request-shaped. `playStreamSource` /
  `playStreamSourceInternal` / `buildMediaSource` decide, per source:
  inline-header extraction and sanitization, live-vs-VOD classification,
  sequential-stream engine, loopback P2P, torrent/P2P deferred seek,
  disguised HLS, masqueraded MIME, response-header overrides, sanitized
  DASH, DRM, external-subtitle merge with language auto-select and
  previous-selection restore, track-selection parameters, and
  `setMediaSource` with/without start position. `PlaybackRequest` today
  carries url/audioUrl/container/headers/responseHeaders/manifest/
  isLive/isLocalFile/drm/externalSubtitles/startPosition/autoPlay/
  startMuted/buffering — it has no shape for sequential/P2P/deferred-seek
  or subtitle-selection policy, and inventing those fields without the
  iOS engine's load semantics would freeze the wrong contract. The safe
  next step is a design decision, not code: injected platform load
  handler (Android handler = today's `buildMediaSource` path verbatim,
  request stays thin) versus extending the request. Recommendation:
  injected handler, because sequential/P2P/subtitle-merge are
  Android-engine machinery the iOS engine replaces, not common policy.
- State ownership: `PlayerUiState`/`_playbackProgress` remain the UI's
  source; the adapter `PlayerState` is a mirror. Replacing UI fields
  needs the screen to collect contract state (position ticker cadence,
  scrub state, error surface) — its own slice with UI parity checks, and
  `getPlayer()` (screen line ~133) drops only then.

## S3c (tracks/qualities dispatch wired; extraction/policy stayed)

Audit split the feature in two. Policy stayed in the ViewModel,
unchanged: track extraction and labels (codec/channel suffixes),
preferred-language auto-select, unsupported-track fallback,
force-select-video and smart-failover on no playable video, the
unified quality list (adaptive renditions vs single-variant
current/server-switch tiers, health/latency merge, selected-quality
carry-over), bandwidth-conflict notice, quality indicator, toasts and
persisted audio preference. What moved behind the contract is the
final track-selector dispatch plus a state mirror:

- The ViewModel mirrors its computed options into the adapter
  (`syncMainTracks`, called at the end of extraction and of the
  unified-quality rebuild, and after selection side effects).
  `PlayerState.audioTracks`/`qualities` carry the same ids/labels the
  sheets show; server-switch quality entries are excluded from state
  per the contract scope note and refused by dispatch. There is no
  tracks/qualities capability flag; honesty is working state and
  selection, and every existing flag stays false, DRM `NONE`.
- Selection plans are pure functions pinned branch-for-branch against
  the historical inline code: audio override (type-checked) →
  preferred-language fallback → auto clear; quality server-switch
  refusal → auto/index-less clear → index override with stale index
  degrading to clear (historically not type-checked, kept) → height
  window (max h, min h-100 floored at 0) → the no-branch shape doing
  nothing. One executor per plan is the single dispatch site; the
  ViewModel routes through the adapter under the same engine-identity
  guard as seek, falling back to executing the same plan directly.
- The language-fallback branch still runs the ViewModel's
  `selectAudioLanguage` so its list remap, toast and persisted
  preference happen exactly as before; only its engine operation
  routes through the adapter.
- Pinned shipped quirk, deliberately not fixed here: the Auto audio
  option's `isoCode` defaults to `"en"`, so selecting Auto has always
  preferred English (list remap and toast included) instead of
  clearing to auto. Changing that is a product decision for the
  owner, not a contract refactor; a test pins the current branch.

## S3d (subtitle dispatch wired; policy, cue engine and styling stayed)

Audit split the feature the same way as S3c. Policy stayed in the
ViewModel, unchanged: embedded extraction and labels, the merge of
detected tracks into the option list (`distinctBy` label, existing
entries first), the subtitle-mode resolver (off / preferred language /
original language / first available) and `shouldAutoSelectSubtitle`,
the user-chosen latch, previous-selection restore on load
(url → language → label → keep the previous option even when absent
from the new list), provider sidecar list building, external search
and auto-fetch, the external cue engine (fetch, gzip, charset
detection, ASS/SRT parsing, cue timing, `onCues` sanitizing), toasts,
subtitle-error recovery policy (state, toast, prepare/play), the
initial text-disabled engine parameters, and every style/preset/
preference setter. What moved behind the contract is the final
text-track dispatch plus a state mirror:

- The ViewModel mirrors its computed options into the adapter
  (`syncMainSubtitles`, at track extraction/rebuild sync points, after
  selection, and when provider/external options are added).
  `PlayerState.subtitleTracks` carries the same ids/labels the sheet
  shows, Off excluded and surfaced as a null `selectedSubtitleId`;
  origin is external for url options, embedded otherwise. A selected
  id absent from the list (restore can produce one) is mirrored as-is.
- Selection plans are pure functions pinned branch-for-branch against
  the historical inline code: off and external sidecar disable the
  internal text type (external cues render through the cue engine);
  a url-less option is embedded, resolved by indices parsed from its
  id (`split("_")` parts 1/2, quirks included), type- and
  bounds-checked, refused with no engine operation when unsupported
  or PGS/VobSub, otherwise overridden; every other embedded shape
  falls back to preferred-language, with a null language leaving any
  previous preference in place. One executor is the single dispatch
  site and keeps the historical failure shape: disable/preferred
  failures swallowed, override failure falling through to the
  preferred-language dispatch. The ViewModel routes through the
  adapter under the same engine-identity guard as seek/tracks, and
  the subtitle-error recovery disable routes the same way.
- Delay is a state mirror only (`setSubtitleDelayMs` from
  adjust/reset and at adapter creation). Cue timing stays in the cue
  engine; embedded native cues never had the offset.
- Not wired, deliberately: `addExternalSubtitle` (external attach is
  the cue engine, not an engine merge — pretending otherwise would
  double-render or drop cues; the load-handler slice decides
  merge-versus-cue, with subtitle merge inside the handler and track
  state outside it) and `setSubtitleStyle`. The app caption style
  (font, bold, edge, background opacity, animation, placement) is
  richer than the contract `SubtitleStyle`, so mapping it across now
  would silently drop fields. `subtitleStyling` therefore stays
  false, with every other flag, DRM `NONE`; there is no subtitle
  dispatch capability flag to flip.
- Pinned shipped quirks, deliberately not fixed here: (1) the delay
  offset is added to the playback position before cue lookup, so a
  positive "+250 ms" sheet offset shows external cues earlier — the
  opposite sign of the contract's "positive delays" reading; the
  mirror is verbatim so state matches the sheet. (2) Selecting an
  unsupported embedded track still marks it selected in UI state and
  clears cues while leaving engine text parameters untouched.
  (3) Selection (including the silent auto-select path) latches the
  user-chosen flag, so the first auto pick wins for the session.
  (4) Clearing cues on selection does not cancel an in-flight cue
  load, which can still publish cues afterwards. (5) Some style
  setters sync only the legacy UI fields, not `captionStyle`
  (outline/background), while size/color sync both. (6) A crafted
  embedded id with a negative index reached an unchecked access and
  the failure toast; the plan models that as `InvalidIndex` data in
  the same branch order instead of throwing through the contract.
  Changing any of
  these is a product decision for the owner, not a contract refactor;
  tests pin the dispatch-visible ones.

## S3b-load (load dispatch wired through injected handler; bare load still rejects)

Handler-vs-request was decided for the injected platform load handler:
the common contract only calls the load, the Android handler runs the
existing preparation path verbatim, the iOS handler will give it the MPV
shape. Conditions held: handler interface in commonMain with zero
platform types in the signature, common result/error, the handler takes
no state ownership (`PlayerUiState` remains the UI source, the adapter
remains a mirror), the engine-identity/generation guard applies to load
too, and subtitle merge + auto-select stay inside the handler while
track selection state stays outside in common `PlayerState`.

What moved: the ViewModel's final load funnel
(`playStreamSourceInternal` — direct loads, async-prep completions and
decoder-switch rebuilds all end there) now dispatches through
`MainTavroPlayer.dispatchMainLoad` with an injected `PlayerLoadHandler`
that runs the funnel verbatim, under the same engine-identity guard as
seek/tracks/subtitles (no adapter or a rebuilt engine falls back to the
direct funnel call). Inside the funnel nothing moved: inline-header
extraction/sanitization, live classification, sequential-stream
sessions, loopback P2P extractors, disguised HLS, masqueraded MIME
(local binary sniffing), response-header overrides, sanitized DASH,
DRM configuration, subtitle merge (`distinctBy` url) + restore/
auto-select + cue load, track-selection parameters, prepare and
unconditional `playWhenReady` all execute in the historical order. The
deferred-seek branch is now a pure plan (`mainLoadNeedsDeferredSeek` +
`mainLoadDispatchPlan`) pinned branch-for-branch; its classification
inputs are still computed exactly as before.

Generation guard: each dispatch begins a generation
(`PlayerLoadGenerationGuard` in commonMain); an outcome superseded
mid-dispatch by a newer load, stop or release is replaced by a stale
rejection (`UNKNOWN`/`SHOW_MESSAGE`, never a failover trigger).
Handler exceptions propagate untouched, as the direct funnel call
propagated them. Generation begins at dispatch, not at
`playStreamSource` entry: source-prep cancellation stays job-based
exactly as shipped, so a prep completion still loads even if a
decoder-switch rebuild dispatched meanwhile — pinned current
behaviour, moving the generation earlier is a queued decision, not a
silent change.

Not wired, deliberately: bare `TavroPlayer.load(request)` on the main
adapter still rejects untouched. No handler is bound to a bare common
request, because `PlaybackRequest` cannot reconstruct the platform
source (info-hash, addon identity, trackers, sequential/deferred-seek
policy, audio-track descriptors). The request the ViewModel passes to
the handler is a descriptive mirror of the same load (container by
name, headers/response headers, manifest, live/local flags, DRM
scheme, merged sidecar subtitles under the ViewModel's own `sub_<i>`
ids, resume position, autoplay always true); the platform source the
handler closes over stays authoritative. Binding a handler at
construction so a common caller can load — and deciding which source
forms that binding may honestly accept versus reject — was the queued
next load slice, done in the load-binding section below. Capability
honesty is unchanged: there is no load
flag to flip, every flag stays false and DRM stays `NONE` on this
instance, even though the ViewModel path plays DRM sources; flipping
anything waits until bare load actually works behind the contract.

Pinned shipped quirks, deliberately not fixed here: (1) the DRM scheme
mapping sends every non-widevine/playready scheme — clearkey, fairplay
and unknown strings alike — to the ClearKey UUID; the request mirror
reports the scheme honestly, the engine mapping is unchanged.
(2) The deferred-seek addon term is a subset of the sequential/torrent
terms and never changes the result. (3) The funnel's sequential check
reads the raw source URL/offline flag while source preparation
re-checks the cleaned URL/downloaded state — the two classifications
can disagree, as they always could. (4) `Accepted` means the dispatch
executed, not that playback succeeded; failure still arrives through
the listener/failover policy. Changing any of these is a product
decision for the owner, not a contract refactor; tests pin the
dispatch-visible ones.

## Load binding (construction-bound bare load; generation stays at dispatch)

The handler is now bound at construction: `MainTavroPlayer` takes a
`loadHandler`, the ViewModel binds one, and bare `load(request)`
reaches it. An unbound instance still rejects every bare load
untouched, exactly as before binding existed.

Accept/reject boundary (`mainBoundLoadPlan`, pinned by tests).
Accepted forms run the ViewModel load entry (`playStreamSource`)
verbatim — prep, classification, failover pre-checks and job-based
prep cancellation included — because the handler reconstructs the
platform source and calls the entry, not the funnel directly:
plain http/https or local-file sources (local loads through the
offline entry shape, as the shipped offline caller does) with
container, request/response headers, live flag, sidecar subtitles
under the ViewModel's own `sub_<index>` ids, and a resume position
(negative resets, live ignores it). Rejected untouched, before any
entry side effect: DRM in every scheme (`DRM_UNSUPPORTED`, instant
failover — this instance declares DRM `NONE`, and the shipped
scheme-mapping quirk, every non-widevine/playready scheme reaching
the engine as ClearKey with `clearKeys` unused, is not widened to
bare callers); separate audio, P2P container and magnet/torrent/other
schemes (`CONTAINER_UNSUPPORTED` — info-hash/trackers/file-index/
addon identity have no common reconstruction); and every shape the
funnel cannot honour (inline manifest it never consumes, paused or
muted start, preview cap, non-standard buffering, range-chunk hint,
display metadata, local-flag mismatch, live local file, sidecar
subtitles it cannot name/type as shipped) as programming-shape
rejections that never suggest failover. `Accepted` means the entry
accepted the load, not that playback succeeded; prep/funnel failure
still arrives through listener/failover policy.

Generation decision, pinned: generation begins at funnel dispatch,
not at `playStreamSource` entry. Entry cancellation stays job-based
exactly as shipped, so an async prep completion still loads after a
decoder-switch rebuild dispatched meanwhile (last dispatch wins on
the current engine; the rebuild's adapter is a new instance with its
own guard). Moving generation to entry would drop that completion —
a behaviour change, not a refactor — so it is not done. The bound
handler receives an entry ticket, but its outcome is entry
acceptance and is never stale-substituted by the funnel dispatch the
same load performs; a rejected form begins no funnel generation.
Capability honesty is unchanged: there is no load flag, every flag
stays false and DRM stays `NONE` — bare load now actually works for
the accepted forms, and precisely because it rejects DRM and
separate-audio forms, those claims stay false. Flipping DRM would
need bare DRM acceptance in the same commit, quirk included.

## State ownership — first step done, audit pinned

Audit (this slice): `getPlayer()` had exactly one caller
(`PlayerScreen`, remembered by `playerInstanceVersion`), used for two
things only — a video-size listener feeding the aspect fill scale, and
the non-null gate mounting the surface (binding already went through
the adapter). `PlayerUiState` has 93 fields; the playback-owned subset
the contract already mirrors is isLoading/isBuffering/isPlaying,
position/duration/buffered, playbackSpeed, aspectRatioMode,
available/selected qualities, audio tracks and subtitles,
subtitleOffsetMs, errorMessage/userError and playerInstanceVersion,
written from ~173 `_uiState.update` sites in the ViewModel and read
across the player screen files. The rest (servers, episodes, sleep,
skip, P2P, toasts, panels, styling, decoder names/modes, dialogue
boost, night DRC) is ViewModel/activity policy with no contract field,
or a capability that is still honestly false.

First step wired: the ViewModel republishes the current adapter's
`PlayerState` as `playerState`, following the adapter instance across
decoder-switch rebuilds (collector rebound per engine, cancelled and
reset on rebuild/exit so a released adapter never publishes over its
replacement); the screen reads video size from `PlayerState` and
mounts the surface on the instance-version gate. `getPlayer()` is
gone; the screen holds no engine. Shipped quirks pinned, not fixed:
keep-last video size across a rebuild (the old listener never cleared
it) and surface stays mounted after release until the screen leaves
(the remembered engine stayed non-null) — `mainVideoSizeUpdate` /
`mainSurfaceGateOpen`, contract tests pin both. No capability flag
changes; exposing state implements no feature.

Conflict shape, decided: Designer doc 23 wins for the remaining
fields — one `PlayerState` snapshot renders the overlay, commands go
through the ViewModel, the surface is an empty slot, no engine type
reaches the common screen, capability-false controls never render.
Moving the remaining `PlayerUiState` playback readers onto
`PlayerState` therefore lands with the Designer conversion of the
player screen (same composables, one rewrite), not before it; doing
it now would rewrite the Android screen twice and risk the
recomposition behaviour the conversion is about to re-pin anyway.
Listener policy (failover, resume guard, bogus clip, watchdogs) stays
above the engine as ViewModel policy reading contract state/events.

## Remaining slices, in dependency order

- **State ownership, remaining fields.** With the Designer player
  conversion: `PlayerState` replaces the playback fields of
  `PlayerUiState` (doc 23 shape above).
- **S3e — DSP done; PiP activity-result seam done (below); decoder
  pinned, not forced.** Each remaining flag flips in the same commit
  as its implementation, never before.

## S3e — DSP dispatch wired; decoder/PiP audit pinned

Audit (this slice, shipped Android behaviour and caller sites):

- **Dialogue boost / night DRC** are one `AudioDspManager` (408 lines:
  DynamicsProcessing on API 28+ with Equalizer+LoudnessEnhancer legacy
  fallback, lazy AudioFX init, session attach). Exactly one screen
  caller each (`onSelectDialogueBoost`, `onToggleNightModeDrc`) into
  one ViewModel setter each; the apply path attaches the engine audio
  session and calls `updateParameters` with the other dimension read
  from UI state. Re-apply runs at two listener sites (ready, playing)
  when either dimension is on; session changes re-attach in the
  engine listener; release happens on player exit. The manager's
  volume-boost input has no shipped caller and stays zero. The UI
  enum (gainMb 0/300/600/900) and the contract enum (gainDb 0/3/6/9)
  are the same shipped levels. No UI anywhere gates a control on
  `capabilities`, so a flag flip cannot hide or reveal a control.
- **Decoder selection is two independent shipped settings**, not the
  contract's single `PlayerDecoderMode`: video AUTO/HARDWARE/SOFTWARE
  (4 screen callers, preference, codec-selector ordering, 2 automatic
  software-fallback switch sites) and audio AUTO/SYSTEM/FFMPEG
  (1 screen caller, a preference-only settings caller, renderer
  factory mode, 1 automatic FFmpeg-fallback switch site). Both switch
  by rebuilding the whole engine (new adapter included), persisting
  the preference, and reloading the saved source at the resume
  position with speed restored; same-mode requests are guarded
  no-ops with toasts owned by the ViewModel.
- **PiP is activity-owned.** `PipController` (47 lines) is a callback
  bridge: supported flag, in-PiP flow, toggle/seek/dismissed callbacks
  registered by the screen, request callback registered by the
  activity. Three screen entry shapes call the activity or the
  controller directly; the activity also auto-enters on user-leave
  while playing, builds remote actions, and swallows entry failure.
  Quirks pinned, not fixed: supported defaults true until the
  activity reports the system feature; screen dispose clears every
  callback including the activity's request callback (the activity
  re-registers on resume, and two entry shapes fall back to it);
  entry success/failure is never reported back — `enterPipMode`
  returns nothing.

Wired (smallest safe step): dialogue boost and night DRC dispatch
through the adapter via a construction-bound `MainDspHandler` that
syncs UI state and runs the shipped apply path verbatim. The
ViewModel setters dispatch through the adapter when one exists and
keep the direct apply as the pre-engine fallback, so parameters are
stored exactly as before. `dialogueBoost`/`nightModeDrc` flip true
only on a handler-bound instance (`mainCapabilities`); the unbound
capabilities value stays all-false, released/unbound dispatch is an
honest no-op, and every other flag stays false with DRM `NONE`.
Re-apply, session attach and release stay ViewModel policy, as
shipped. No `PlayerState` field was added: rendered DSP state stays
in `PlayerUiState` until the Designer conversion moves its readers,
so this slice moves dispatch, not state ownership.

Not wired, deliberately — design bound, not forced:

- **Decoder:** flipping `decoderModeSelection` for video alone would
  claim a selection surface the contract cannot express for audio.
  The bound design is a contract decision first (split video/audio
  decoder modes and capabilities, or explicitly scope the existing
  mode to video and add the audio axis), taken with the Designer
  player conversion and the iOS engine's decoder semantics, then a
  handler-bound rebuild dispatch per axis with the same-mode guard,
  persistence, resume reload and automatic fallbacks staying
  ViewModel policy. Until then the flag stays false and both shipped
  selectors keep working through the ViewModel.
- **PiP:** bound design recorded here, then wired in the PiP slice
  below — activity result seam, state mirror, feature-gated
  capability. Auto-enter/user-leave policy stayed shipped activity
  policy; no return value was invented.

## PiP — activity result seam wired; decoder still pinned

Audit (this slice, shipped Android behaviour and caller sites):

- `PipController` (47 lines) is the callback bridge: supported flag
  and in-PiP flow, toggle/seek/dismissed callbacks registered by the
  screen, request callback registered by the activity in `onCreate`
  and `onResume`, cleared on destroy. Three screen entry shapes
  called the activity or the controller directly (one gated on
  supported with a try/catch, one activity-first, one
  controller-first with activity fallback); the activity also
  auto-enters on user-leave while playing, builds the three remote
  actions, updates them on mode change, and handles dismissed when
  PiP exits below STARTED. Supported-ness is the system feature,
  reported by the activity in `onCreate` before any player
  ViewModel exists; the controller default stays true until then.
- The platform already answers the contract's question:
  `enterPictureInPictureMode(params)` returns whether the request
  was accepted. The shipped `enterPipMode` discarded that result
  and returned nothing, so no caller could tell accepted from
  refused. Returning it is the seam — nothing is invented.
- One quirk could not survive wiring: screen dispose cleared every
  callback including the activity's request callback, and the
  screen effect re-runs on every play/pause toggle, so a
  controller-only request path would break after the first toggle
  until the next resume (the direct-activity fallbacks masked it).
  Dispose now clears player callbacks only; the activity clears
  its own callback on destroy. Auto-enter stays safe after dispose
  because the playing probe still resets to false.

Wired (smallest safe step): `enterPipMode` returns the platform
result verbatim (false for no feature, pre-O, refusal or throw,
with the shipped log kept); the controller request seam carries
that Boolean (false when no activity is registered). The adapter
takes a construction-bound `MainPipHandler` that the ViewModel
binds only where the system feature exists — binding flips
`pictureInPicture` on that instance only, the unbound value stays
false, and released/unbound requests return false without
dispatching. All three screen entry shapes now dispatch through
the ViewModel into the adapter (controller path kept as the
pre-engine fallback, the supported gate and try/catch kept where
they shipped). Actual entry/exit mirrors into
`PlayerState.isInPictureInPicture` with
`PictureInPictureChanged`, published only on a real mode change
from the activity's `onPictureInPictureModeChanged` via the
controller flow; a successful request alone never sets the state,
a decoder-switch rebuild re-mirrors the current mode, and `stop()`
preserves the mirror because stopping a source does not exit PiP.
Auto-enter, remote actions, dismissed policy and the screen's own
in-PiP rendering stay exactly as shipped; no UI gates on the
capability flag, so the flip cannot hide or reveal a control.

Not wired, deliberately: decoder mode, for the contract-decision
reason above — video and audio are two shipped axes and the
contract expresses one. Its flag stays false and both shipped
selectors keep working through the ViewModel. The decision
(split axes, or scope the existing mode to video and add audio)
belongs with the owner/Designer conversion and iOS decoder
semantics, not forced here.

Hero adapter capabilities are untouched: hero surfaces implement
none of DSP/decoder/PiP and keep declaring so.

Every slice keeps UI/UX/features exactly as they are; the contract is a
seam, not a redesign. Device behaviour is confirmed on a phone by the
owner — CI or local tests never claim it.
