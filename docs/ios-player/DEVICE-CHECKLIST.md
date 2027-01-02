# Device Verification Checklist — for sascio (iPhone)

Behaviour counts as fixed only after sascio confirms on phone.
Needs: real-app IPA with player integrated (not placeholder IPA).
Gate context: `REAL-APP-IPA-GATE.md`. No distribution claim follows
from a checklist pass alone (licence strict gates still apply).

## Build identity (record before testing)

- [ ] IPA file name + sha256, git head SHA, CI run number recorded
- [ ] Settings/About version + build match the IPA name and
      `Version.xcconfig` (marketing version / build number)
- [ ] Home-screen icon is the real TAVRO mark (not blank/placeholder),
      app name reads TAVRO, launch has no white/colour flash

## Install / sideload

- [ ] Fresh install via AltStore/SideStore succeeds; first launch
      reaches the CMP entry without crash or blank screen
- [ ] Reinstall/upgrade over the previous build keeps the app
      launchable (note any data loss)
- [ ] Permission prompts (local network, photo library) appear only
      when the feature is used, with the expected wording

## CMP entry / placeholder state

- [ ] App opens into the real CMP composition (nav + home), not the
      entry-proof tab shell and not the hero-proof placeholder
- [ ] No "Hero proof / CMP entry" toggle anywhere in the real-app
      build (toggle present = placeholder build, stop and report)
- [ ] Tab switching / back navigation keeps state; rotate
      portrait/landscape without crash or layout breakage
- [ ] Background → foreground and lock → unlock return to the same
      screen/state
- [ ] Open-source licences reachable inside the app and show the
      MPVKit LGPL notice + component licences (not only the short
      About list)

## Hero trailers

- [ ] Home hero trailer autoplays muted, no audio interruption of other apps
- [ ] First frame fast (note approx seconds; compare FAST_START feel)
- [ ] Tap hero → unmutes with fade; tap again → mutes
- [ ] Separate-audio trailer: audio in sync with video (lip-sync check)
- [ ] Scroll hero off/on: no crash, playback resumes, no double audio
- [ ] Home + details hero both alive: no freeze/crash, only one audible
- [ ] Preview cap: trailer stops/loops as expected at cap

## Main player

- [ ] Clear HLS + MKV + MP4 play; seek, speed, aspect modes look right
- [ ] Audio/subtitle track switching; external subtitle shows
- [ ] Quality switching on adaptive stream
- [ ] Widevine/PlayReady source: clear error + instant next-source failover
- [ ] Background/foreground, lock screen, call interruption: sane resume
- [ ] Repeated open/close player (10x): no crash, no memory blow-up

## Report back

- Device model + iOS version, IPA build/run number, pass/fail per item,
  first-frame time impression, any crash (steps to reproduce).
- Also: git head SHA + IPA sha256 from "Build identity", and whether
  the hero-proof toggle was present (placeholder) or absent (real-app).
