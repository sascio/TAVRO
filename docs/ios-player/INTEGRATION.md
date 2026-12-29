# Integration Guide — UI Team

## Factory usage
```kotlin
val factory: TavroPlayerFactory = IosTavroPlayerFactory()
// One instance per surface — never share across surfaces.
val mainPlayer = factory.create(PlaybackMode.MAIN)
val homeHero   = factory.create(PlaybackMode.HERO_HOME)
val detailsHero = factory.create(PlaybackMode.HERO_DETAILS)
val ambient    = factory.create(PlaybackMode.AMBIENT)
```
Each instance owns its own libmpv handle. Release each when its surface
goes away (`player.release()`, idempotent; load after release returns
`Rejected`).

## Surface attach (iosMain-only, not in common contract)
Host creates a `UIView` backed by `CAMetalLayer` (SwiftUI now, Compose
`UIKitView` later) and hands the layer over:
```kotlin
(player as IosTavroPlayer).attachSurface(metalLayer)
// hero scrolls off / view disappears:
(player as IosTavroPlayer).detachSurface()
```
Detach does not stop playback state; re-attach resumes rendering.
Attach before or after `load()` both work. Size the layer to the view;
update its frame on layout.

## Hero trailer request shape
```kotlin
val outcome = homeHero.load(
    PlaybackRequest.heroTrailer(
        url = videoUrl,
        audioUrl = separateAudioUrl, // adaptive pairing; null if muxed
        headers = headers,
        previewCapMs = capMs,
    )
)
when (outcome) {
    is PlayerLoadOutcome.Accepted -> Unit
    is PlayerLoadOutcome.Rejected -> failoverToNextSource(outcome.error)
}
```
Defaults: muted autoplay, FAST_START buffering, chunked-transfer hint.
Tap-to-mute: UI tap → `player.toggleMuted()` (or `setMuted(false)` +
`setVolume(1f, fadeMs = 300)` for fade-in). Observe `player.state`
(StateFlow) for phase/muted/firstFrameRendered; `player.events` for
FirstFrameRendered / PreviewCapReached / ErrorOccurred / TracksChanged.

## DRM / failover
Widevine/PlayReady/FairPlay/ClearKey are unsupported on iOS v1.
`load()` rejects synchronously before any network traffic;
`error.suggestedAction == TRY_NEXT_SOURCE` → try next source immediately.

## Rules
- Check `player.capabilities` before showing PiP / dialogue boost /
  night mode / subtitle styling UI (all false on iOS v1).
- No quality/height cap field exists on `PlaybackRequest` yet — hero
  720p cap stays selection-side until sascio decides on an API change.
- Main player only: pass `metadata` for now-playing; hero/ambient null.
