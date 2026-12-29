# Device Verification Checklist — for sascio (iPhone)

Behaviour counts as fixed only after sascio confirms on phone.
Needs: real-app IPA with player integrated (not placeholder IPA).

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
