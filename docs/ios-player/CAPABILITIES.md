# Capabilities Matrix — iOS v1 (declared up front, honest)

| Capability | iOS v1 | Notes |
|---|---|---|
| Separate audio stream (`audioUrl`) | ✅ true | mpv `audio-file` pairing |
| Picture-in-picture | ❌ false | possible later via AVPictureInPictureController |
| Dialogue boost | ❌ false | mpv audio filters later |
| Night-mode DRC | ❌ false | mpv audio filters later |
| Subtitle styling | ❌ false | libass renders; style mapping unverified |
| Decoder mode selection | ❌ false | until hwdec mapping verified on device |
| DRM Widevine / PlayReady / FairPlay | ❌ false | impossible in mpv; instant failover |
| DRM ClearKey | ❌ false | unsupported, failover (sascio-approved) |

## Known limitations
- HTTP status in errors is best-effort (parsed from mpv log);
  `httpStatusCode` may be null.
- `responseHeaders` / `preferRangeChunkedTransfer` are hints; mpv/FFmpeg
  may not honour them like Android's data-source layer.
- No max-height/quality-cap on `PlaybackRequest` (API gap, sascio decision).
- Simulator decode is software/slow: simulator proves logic, not
  performance. HEVC/VP9/AV1 depend on device + VideoToolbox.
- MPVKit upstream maintenance is infrequent; version pinned (1.1.1),
  bridge kept thin for a future self-built libmpv swap.
- Binary size: MPVKit device slice ~81 MiB; IPA delta to confirm at
  real-app IPA stage.
- Simulator suite green at head 28cec14 (run 52513881571).
- Surface rendering, A/V sync, first-frame time, audio-session
  behaviour: unverified until sascio confirms on device.
