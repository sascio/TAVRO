# In-app updates

TAVRO checks GitHub Releases for updates, the same way StreamBridge does:

- **Auto-check** runs once when the home screen first appears, unless
  "Automatic Update Checks" is off in Settings → Application Updates.
  Debuggable (debug) builds skip the auto-check; the manual
  "Check for Updates" button in Settings always works.
- **Stable channel** (default) reads
  `GET /repos/sascio/TAVRO/releases/latest`. **Pre-release channel**
  ("Receive Pre-Release Updates") reads the release list and picks the
  highest eligible version, prereleases included. Drafts never count, and
  selection is by semantic version, not creation order.
- An available update shows a banner on Home (with download progress and a
  direct Update/Install button), a badge on the header, and a one-time
  dialog per session with release notes. A version can be skipped from the
  dialog; it will not prompt again.
- Download picks the APK asset matching the device ABI (universal asset as
  fallback), then verifies the package name and signing certificate against
  the installed app before handing it to the Android installer. Only
  `https://github.com/sascio/TAVRO/releases/download/.../*.apk` URLs are
  trusted.

## What a release must maintain

1. **Tag format `vMAJOR.MINOR.PATCH`** (optionally `-beta.N` etc. for
   prereleases, marked as a prerelease on GitHub). The release workflow
   builds on `v*` tags, and the APK's `versionName`/`versionCode` are
   derived from the tag in `app/build.gradle.kts`, so the installed version
   always matches the release tag the updater compares against. Minor and
   patch must stay below 1000.
2. **Attach the signed release APK** to the GitHub Release (the tagged
   release workflow does this). Name ABI-specific assets with the ABI in the
   file name (for example `tavro-arm64-v8a.apk`) or ship one universal APK.
3. **Same production signing certificate** for every release; the updater
   refuses APKs signed with a different certificate.
4. Release notes in the GitHub Release body are shown in the update dialog.

No `store.json` or other update-feed file is needed; GitHub Releases is the
only update source.
