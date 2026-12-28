# TAVRO release process — Android APK + iOS unsigned IPA

One version, one tag, two artifacts. Android updates itself from GitHub
Releases; iOS sideload tools update from `store.json`. This document is
the single flow that keeps both in step. Nothing here merges, tags, or
publishes on its own — tagging and merging stay with the owner.

## Version rule (already implemented, do not fork it)

- A release is a semantic tag `vMAJOR.MINOR.PATCH` (prereleases:
  `vMAJOR.MINOR.PATCH-beta.N`, marked as a prerelease on GitHub).
- Android: `app/build.gradle.kts` derives `versionName` from the tag and
  `versionCode = major*1000000 + minor*1000 + patch` (minor and patch
  stay below 1000). Untagged builds keep `1.0.0 / 1`.
- iOS: `scripts/build-ios-ipa.sh <version>` stamps the same version as
  `MARKETING_VERSION` and the same formula as `CURRENT_PROJECT_VERSION`
  (build number), then verifies both against the built `Info.plist`.
  `iosApp/Configuration/Version.xcconfig` is only the untagged fallback;
  nobody bumps it by hand before tagging.
- Because both platforms derive from the tag, the APK, the IPA, the
  GitHub Release, and the `store.json` entry all carry the same version
  and build number by construction. If they ever disagree, the release
  is wrong — stop and fix the tag, do not patch numbers by hand.

## The flow

### 1. Prepare (before any tag)

1. `CHANGELOG.md`: move the release's entries out of `Unreleased` under
   the new version heading. The GitHub Release notes are written from
   this; Android shows them in the update dialog and iOS shows the same
   text via `store.json`.
2. Confirm the release commit is on `main` and green: Android CI
   (`ci.yml`) and the iOS IPA gate (`ios-ipa.yml`) on that exact commit.
   A green run on a nearby commit is not evidence for this one.
3. First public IPA only: `store.json` must already exist on `main`
   (its own reviewed change, before the tag), because users add the raw
   `main` URL as their sideload source and the update step below only
   prepends versions to an existing file. A draft `store.json` with a
   placeholder entry (size 0) exists on the iOS shell branch; that
   placeholder entry must be removed in the same change that first
   publishes the file to `main` — the update script deliberately
   refuses a duplicate version, so a leftover draft `1.0.0` entry would
   block the first real `1.0.0` release entry instead of silently
   shipping a size-0 download.

### 2. Tag (the owner's action)

Pushing `v*` starts two workflows for the same commit:

- `release.yml` (Android, ubuntu): builds and verifies the signed APK,
  creates the GitHub Release (`TAVRO vX.Y.Z`), attaches the APK. This
  workflow owns release creation and notes.
- `ios-ipa.yml` (macOS + ubuntu publish job): builds the unsigned IPA
  stamped with the tag version, runs simulator tests, then the publish
  job waits for the GitHub Release to exist (polling, up to 30 minutes)
  and attaches `TAVRO-X.Y.Z-iOS-unsigned.ipa`. It never creates the
  release itself, so there is exactly one release with one set of notes.

If the iOS publish job times out waiting, it fails loudly and the IPA
stays in the run's artifacts (14-day retention) for a manual attach.
The Android release is not blocked by iOS, and vice versa.

### 3. Release notes

One text, two surfaces:

- GitHub Release body: written once at release creation (from the
  CHANGELOG section). Android's in-app updater shows it verbatim.
- `store.json` `localizedDescription`: the same notes, passed to the
  update script below. Do not write a second, divergent summary.

Prereleases: mark the GitHub Release as a prerelease (Android stable
channel ignores it, pre-release channel picks it up). A prerelease IPA
does **not** go into `store.json` — sideload sources have no channel
concept, so every `store.json` entry is offered to every user. Prerelease
IPAs stay as release assets for manual sideload testing only.

### 4. Update store.json (after the IPA asset exists, same day)

`store.json` is updated **after** the GitHub Release asset is live,
never before: an entry pointing at a missing download breaks installs.
It is also updated promptly: until this commit lands on `main`, iOS
users see no update, however long ago the release was published.

```bash
# size/sha come from the ios-ipa.yml job summary of the tag run
python3 scripts/update-store-json.py \
  --store store.json \
  --version X.Y.Z \
  --build-version <major*1000000+minor*1000+patch> \
  --download-url https://github.com/sascio/TAVRO/releases/download/vX.Y.Z/TAVRO-X.Y.Z-iOS-unsigned.ipa \
  --size <ipa bytes> \
  --notes "<same notes as the GitHub Release>"
python3 scripts/test_update_store_json.py -v
```

The script refuses duplicate versions, non-increasing build numbers,
and download URLs that do not match the tag, then prepends the entry
(newest first, older entries kept). Commit the result to `main` through
the normal review path. There is no automation committing to `main`
from a workflow: a bad `store.json` reaches every sideload user
immediately, so a human-reviewed commit is the safety gate.

### 5. Verify the release (evidence, not vibes)

- GitHub Release `vX.Y.Z` carries both assets: signed APK and
  `TAVRO-X.Y.Z-iOS-unsigned.ipa`, sizes matching the job summaries.
- Android: an installed older build offers the update (banner/dialog
  with the release notes). This is device behaviour — it counts as
  verified only when confirmed on a device.
- iOS: the sideload source refreshes and offers `X.Y.Z`; install/refresh
  behaviour likewise counts only when confirmed on a device.
- `store.json` on `main` parses as JSON and its newest entry matches
  the release version, build number, size, and URL.

## Build-time budget (judged from job summaries, every run)

The point of measuring from day one is that a 3-hour build can never
arrive unnoticed. Current evidence: the shell-skeleton IPA built in
6m33s; there is no warm-cache series yet, so these are budgets to
defend, not claims.

| Job | Warm-cache budget | Cold-cache budget | Timeout |
|---|---|---|---|
| Unsigned IPA (macOS) | ≤ 15 min | ≤ 30 min | 90 min |
| Simulator tests (macOS) | ≤ 15 min | ≤ 30 min | 45 min |
| Gate / publish wait (ubuntu) | ≤ 5 min | — | 5 / 45 min |

Rules:

- Every run's summary records cache state (exact hit / prefix restore /
  miss), cache sizes, Xcode version, and per-phase timings. A run
  without those numbers is not evidence about build health.
- Re-baseline the budget at each phase (real UI, player, plugins) from
  the last 5 warm runs; timeout = roughly 3× warm p95, and it only
  moves with measured numbers attached to the change.
- Two consecutive warm runs over budget, or a cache that stops hitting,
  is a defect to fix before the next feature lands on the iOS path —
  not a reason to raise the timeout first.
- Runner queue time is not build time: if jobs wait for a macOS runner,
  the fix is fewer macOS jobs (path filtering, no duplicate workflows),
  not a longer timeout.

## Workflow file changes

The connected GitHub App cannot write under `.github/workflows/`.
Workflow revisions are prepared as reviewed copies in `docs/`
(`docs/ios-ipa-workflow.yml`, `docs/ios-kmp-spike-workflow.yml`) and
moved into place by a browser session; the `docs/` copy is deleted in
the same change so the two cannot drift. A prepared copy is not live
until that move is confirmed.
