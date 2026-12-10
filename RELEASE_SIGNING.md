# TAVRO — Release Signing

**Rule: release artifacts are signed with a dedicated TAVRO production
keystore, credentials come only from environment variables / GitHub Actions
secrets, and release builds fail loudly when those are missing. Debug builds
keep the standard debug keystore. No keystore, password, alias, or private
key has ever been committed to this repository (verified: `git ls-files` has
no `*.jks`/`*.keystore`/`*.p12`/`*.pem`; `.gitignore` now blocks them).**

---

## 1. Why releases were debug-signed (root cause)

- `app/build.gradle.kts` release buildType contained
  `signingConfig = signingConfigs.getByName("debug")` — **inherited verbatim
  from upstream** (`TheARCreactorGUY/Euthopiar` `app/build.gradle.kts:27`
  has the identical line; upstream shipped the same convenience default).
- `.github/workflows/release.yml` ran `assembleRelease` with **no keystore
  environment at all**, so the only available signer was that debug config.
- Consequence: **the published `v1.0.0` release APK is debug-signed** — with
  the *GitHub runner's* debug keystore. Direct signature evidence is
  collected by the `APK signature audit` step of the
  **TAVRO Infrastructure Verify** workflow (annotations record the DN,
  SHA-1, and SHA-256 of both the v1.0.0 asset and the latest CI debug APK,
  and whether they are the same key).

## 2. Production signing configuration (implemented)

### Gradle (`app/build.gradle.kts`)

```kotlin
// read at configuration time — environment ONLY, never local.properties, never committed
val tavroKeyStorePath     = System.getenv("TAVRO_KEYSTORE_PATH")
val tavroKeyStorePassword = System.getenv("TAVRO_KEYSTORE_PASSWORD")
val tavroKeyAlias         = System.getenv("TAVRO_KEY_ALIAS")
val tavroKeyPassword      = System.getenv("TAVRO_KEY_PASSWORD")
val tavroProductionSigningReady = /* all four non-blank */

signingConfigs { if (ready) create("production") { storeFile/storePassword/keyAlias/keyPassword } }

buildTypes {
    debug   { signingConfig = signingConfigs.getByName("debug") }          // unchanged
    release { signingConfig = if (ready) getByName("production") else null } // never debug
}

// task guard: assembleRelease / packageRelease / bundleRelease abort with a
// clear GradleException when credentials are missing (never a silent fallback,
// never a silently-unsigned artifact)
```

### Release workflow (`.github/workflows/release.yml`)

| Step | Guarantee |
|---|---|
| **Preflight** | fails in seconds (before building anything) if any of the four secrets is missing, naming exactly which |
| **Materialize keystore** | base64 secret → file under `$RUNNER_TEMP` only; job-ephemeral; `Cleanup` step removes it (`if: always()`) |
| **Run Unit Tests** | restored as its own step with `set -o pipefail` (an earlier edit had merged it into the placeholders step, re-opening the masked-exit-code bug — fixed in this change) |
| **Assemble Release APK** | Gradle reads the four env vars; the task guard double-checks |
| **Verify release APK signature** | `.github/scripts/verify_release_signing.py` uses **Android build tools** (`apksigner verify --print-certs`, `keytool -printcert -jarfile` fallback): rejects `*-unsigned.apk`, rejects the debug certificate (`CN=Android Debug` / known debug SHA-1), optionally enforces pin `TAVRO_RELEASE_CERT_SHA1`, and emits the production **SHA-1 + SHA-256** as a workflow notice |
| **Upload / Attach** | runs only after verification; attach step additionally refuses any `*unsigned*` filename |

`applicationId com.tavro.app`, versionCode/versionName, and all data paths
are untouched — only the signer changes.

## 3. Owner provisioning (the only way to get a signed release)

> Nothing below has been executed by the agent — no keystore or certificate
> was generated, because production credentials must be created and held by
> the repository owner.

1. **Generate the keystore on your own machine** (never in CI, never in this repo):
   ```bash
   keytool -genkeypair -v -keystore tavro-release.jks -alias tavro \
     -keyalg RSA -keysize 4096 -validity 10000
   # back it up somewhere safe and offline — it cannot be recreated
   ```
2. **Base64 it** (the secret stores the file, not a path):
   ```bash
   base64 -w0 tavro-release.jks | pbcopy     # Linux; macOS: base64 -i tavro-release.jks
   ```
3. **Create GitHub Actions secrets** → <https://github.com/sascio/TAVRO/settings/secrets/actions>:

   | Secret | Value |
   |---|---|
   | `TAVRO_KEYSTORE_BASE64` | the base64 blob |
   | `TAVRO_KEYSTORE_PASSWORD` | keystore password |
   | `TAVRO_KEY_ALIAS` | e.g. `tavro` |
   | `TAVRO_KEY_PASSWORD` | key password |
   | `TAVRO_RELEASE_CERT_SHA1` *(optional, after first build)* | pin from the first verification notice |

4. **Trigger** `gh workflow run "TAVRO Release" -R sascio/TAVRO` (or push a `v*` tag).
5. **Record the fingerprints** from the `Production release certificate`
   notice into §5 below and into the Google Cloud OAuth Android credential
   (§6).

**Local release builds** use the same four environment variables:
`TAVRO_KEYSTORE_PATH=/abs/path/tavro-release.jks TAVRO_KEYSTORE_PASSWORD=… TAVRO_KEY_ALIAS=… TAVRO_KEY_PASSWORD=… ./gradlew assembleRelease`.

## 4. Published v1.0.0 — findings & consequences

**Finding:** v1.0.0 was produced by the pre-fix release workflow, i.e. with
`signingConfig = debug` and no keystore env → it is debug-signed with the
runner's debug keystore. *(The audit annotation from the Infrastructure
Verify workflow records the exact DN/SHA-1/SHA-256 and whether that key is
stable across CI runs — see §5/§Evidence.)*

**The release was NOT deleted or replaced.** Consequences, documented:

| Topic | Consequence |
|---|---|
| Trust | v1.0.0 should be treated as a **pre-production seed build**; its signer is a debug key that TAVRO does not govern |
| Upgrades | Android requires identical signers to upgrade-install. A production-signed `v1.0.1+` **cannot** update over v1.0.0 → users must uninstall/reinstall (or restore via the app's local **Settings → Backup/restore** export before removing) |
| Key recovery | If the audit shows the CI debug key differs between runs, v1.0.0's private key is already gone — no re-signing is possible in any case; this is why the seed release stays as-is rather than being mutated |
| Owner options | (a) leave v1.0.0 published with this note (recommended), or (b) mark it pre-release — note the in-app updater uses `/releases/latest`, which **skips pre-releases**, so (b) would change updater behaviour and must be re-tested first |
| Going forward | every release from the first provisioned build onward uses the stable production key; signer continuity is enforced by the optional `TAVRO_RELEASE_CERT_SHA1` pin |

## 5. Fingerprints

| Certificate | SHA-1 | SHA-256 | Recorded |
|---|---|---|---|
| Production release key | _pending first provisioned release build — copied from the workflow notice_ | _pending_ | — |
| Android debug key (local dev builds; owner's `~/.android/debug.keystore`) | _owner runs `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android \| grep SHA1`_ | _owner_ | — |
| Published v1.0.0 signer (debug) | _see Infrastructure Verify annotation “Published v1.0.0 APK signature”_ | _see annotation_ | — |

No fingerprint above has been invented; each is filled only from a tool
output (`apksigner`/`keytool`) recorded in CI.

## 6. Google OAuth fingerprints (after provisioning)

Google Cloud → Credentials → your Android credential for `com.tavro.app`:

1. **Production SHA-1** (from §5 / release workflow notice) — required for the
   production-signed release APK to obtain Google ID tokens.
2. **Your local debug SHA-1** (owner machine) — for day-to-day debug builds.
   Note: CI-built debug APKs are signed with a **per-run** debug keystore
   (not cached by the workflows), so they cannot be bound to a stable Google
   credential — test Google sign-in with a locally built debug APK or the
   production-signed release.

## 7. Verification commands (anyone can re-run)

```bash
# against any APK
apksigner verify --print-certs app-release.apk        # Android build-tools
keytool -printcert -jarfile app-release.apk           # JDK fallback

# CI (on demand)
gh workflow run "TAVRO Infrastructure Verify" -R sascio/TAVRO   # includes APK signature audit
# release pipeline verifies automatically on every release build
```

## 8. Security invariants (enforced in this change)

1. Credentials read **only** from environment / GitHub Actions secrets.
2. `*.jks`, `*.keystore`, `*.p12`, `*.pfx` git-ignored; none tracked.
3. Debug buildType → debug keystore; release buildType → production or **hard
   fail** — never debug, never silent-unsigned.
4. Secrets are never echoed (presence checks only; masked by Actions anyway).
5. The decoded keystore exists only in `$RUNNER_TEMP` for the job duration.
6. Publish path (artifact upload + `gh release upload`) runs only after
   `verify_release_signing.py` passes, and refuses `*unsigned*` files.
