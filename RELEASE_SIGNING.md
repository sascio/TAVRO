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
  environment at all**, so the only available signer was that debug config —
  on the runner, a freshly generated, run-ephemeral debug keystore.
- Consequence (tool-verified, see §4): **the published `v1.0.0` release APK
  is DEBUG-SIGNED** (`CN=Android Debug`, SHA-1 `88969351…` — not the standard
  AOSP debug certificate; a per-runner-generated key). Direct signature
  evidence is collected by the `APK signature audit` step of the
  **TAVRO Infrastructure Verify** workflow (annotations record the verdict,
  DN, SHA-1, SHA-256, tool availability, and raw apksigner output for both
  the v1.0.0 asset and the latest CI debug APK).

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
| **Verify release APK signature** | `.github/scripts/verify_release_signing.py` uses **Android build tools** (`apksigner verify --print-certs`, `keytool -printcert -jarfile` fallback): rejects `*-unsigned.apk` and the debug certificate (`CN=Android Debug` / known debug SHA-1); then **gates on the SHA-256 pin** — secret `TAVRO_RELEASE_CERT_SHA256` must be present, well-formed (64 hex digits, case/colon-insensitive), and equal to the certificate SHA-256 (**never falls back to SHA-1**); SHA-1 is still extracted and reported for compatibility/diagnostics, and the legacy secret `TAVRO_RELEASE_CERT_SHA1` is **diagnostic-only** (notice/warning, never gates). Distinct errors/exit codes: `2` cert unreadable · `4` pin secret missing · `5` pin malformed · `6` pin mismatch (also `1` structural, `3` debug cert) |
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
   | `TAVRO_RELEASE_CERT_SHA256` **(required — primary pin)** | the production certificate SHA-256 from §5: `025ED88B707C68F674AC2C9232B1BBF3347566082C2093A7C7D4CCDD1C2E47AA` |
   | `TAVRO_RELEASE_CERT_SHA1` *(optional, legacy — diagnostic-only)* | the production certificate SHA-1 from §5: `026787B9883764FDA17A3FFC0D4F4D667C16864A`; never gates builds, reported as a notice/warning only |

4. **Trigger** `gh workflow run "TAVRO Release" -R sascio/TAVRO` (or push a `v*` tag).
5. **Record the fingerprints** from the `Production release certificate`
   notice into §5 below and into the Google Cloud OAuth Android credential
   (§6). — **DONE for the current keystore: see §5** (verified by
   TAVRO Release run `48631949434`).
6. **Set the SHA-256 pin (required):** `TAVRO_RELEASE_CERT_SHA256` =
   `025ED88B707C68F674AC2C9232B1BBF3347566082C2093A7C7D4CCDD1C2E47AA` —
   releases hard-fail without it (preflight + verify), and any keystore
   change then hard-fails the pipeline on mismatch. Optionally keep the
   legacy `TAVRO_RELEASE_CERT_SHA1` =
   `026787B9883764FDA17A3FFC0D4F4D667C16864A` for **diagnostics only** — it
   never gates a build and never substitutes for the SHA-256 pin.

**Local release builds** use the same four environment variables:
`TAVRO_KEYSTORE_PATH=/abs/path/tavro-release.jks TAVRO_KEYSTORE_PASSWORD=… TAVRO_KEY_ALIAS=… TAVRO_KEY_PASSWORD=… ./gradlew assembleRelease`.
Release assembly additionally requires non-blank `TRAKT_CLIENT_ID`,
`SIMKL_CLIENT_ID` and `TMDB_API_KEY` (process env or `local.properties`);
a missing credential fails the build listing only the missing names —
never values.

## 4. Published v1.0.0 — findings & consequences

**Finding (tool-verified):** v1.0.0 was produced by the pre-fix release
workflow (which set `signingConfig = debug` and supplied no keystore). The
shipped `app-release.apk` (32,518,557 bytes) is **DEBUG-SIGNED** — APK
Signature Scheme v2 only (no v1 JAR signer, expected at minSdk 26):

- `apksigner verify --print-certs` (build-tools 37.0.0) raw output:
  `V2 Signer: certificate DN: C=US, O=Android, CN=Android Debug`
  `V2 Signer: certificate SHA-1 digest: 88969351caee0beec699e919879819d84fd93853`
  `V2 Signer: certificate SHA-256 digest: ed790ab9e1870bab498eda681c097b372c7227a59417fb2ca81df1f263759e37`
- `APK Sig Block 42` magic present; no `META-INF/*.RSA` (v1 not emitted);
- evidence: **TAVRO Infrastructure Verify run `48631957432`** annotations
  (*"Published v1.0.0 APK signature"* / *"APK inspection"*; the raw output
  was first captured in run `48628804187`).

**The debug key is per-run ephemeral** — CI debug APKs are debug-signed with
a *different* key on every run (three distinct debug SHA-1s observed:
v1.0.0 `88969351…`, CI artifacts `988b8a82…` and `7d4ed738…`). v1.0.0's
private key existed only on that runner and is gone.

> Tooling honesty note: runs `48549790106`–`48631957432` initially reported
> v1.0.0/CI-debug APKs as *UNSIGNED* — a false negative caused by our
> verifier parsing only the modern `certificate SHA-1:` apksigner format
> while the runner's apksigner emits `certificate SHA-1 digest:` (no
> colons), combined with keytool's inability to read v2-only APKs. Fixed in
> PR #18 (both formats accepted); all verdicts above are from the corrected
> tooling.

This is precisely the silent-failure class the new pipeline eliminates:
Gradle refuses to package a release without production credentials, and
`verify_release_signing.py` refuses to publish any APK that is unsigned,
debug-signed, or pin-mismatched.

**The release was NOT deleted or replaced.** Consequences, documented:

| Topic | Consequence |
|---|---|
| Trust | v1.0.0 should be treated as a **pre-production seed build**; its signer is a debug key that TAVRO does not govern |
| Upgrades | Android requires identical signers to upgrade-install. A production-signed `v1.0.1+` **cannot** update over v1.0.0 → users must uninstall/reinstall (or restore via the app's local **Settings → Backup/restore** export before removing) |
| Key recovery | Confirmed: the debug key differs on every CI run, so v1.0.0's private key is gone — no re-signing is possible in any case; this is why the seed release stays as-is rather than being mutated |
| Owner options | (a) leave v1.0.0 published with this note (recommended), or (b) mark it pre-release — note the in-app updater uses `/releases/latest`, which **skips pre-releases**, so (b) would change updater behaviour and must be re-tested first |
| Going forward | every release from the first provisioned build onward uses the stable production key; signer continuity is enforced by the **required SHA-256 pin** `TAVRO_RELEASE_CERT_SHA256` (the legacy SHA-1 secret is diagnostic-only) |

## 5. Fingerprints

| Certificate | SHA-1 | SHA-256 | Recorded |
|---|---|---|---|
| **Production release key** (DN `CN=Saif Ali, OU=Tavro, O=Tavro, L=Araria, ST=Bihar, C=91`) | `026787B9883764FDA17A3FFC0D4F4D667C16864A` | `025ED88B707C68F674AC2C9232B1BBF3347566082C2093A7C7D4CCDD1C2E47AA` | **TAVRO Release run `48631949434`** — `verify_release_signing.py` notice + raw apksigner output (2026-12-10); also run `48628798178` raw output |
| Android debug key (local dev builds; owner's `~/.android/debug.keystore`) | _owner runs `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android \| grep SHA1`_ | _owner_ | — |
| Published v1.0.0 signer (**debug**, `CN=Android Debug`, v2-only) | `88969351CAEE0BEEC699E919879819D84FD93853` | `ED790AB9E1870BAB498EDA681C097B372C7227A59417FB2CA81DF1F263759E37` | Infra Verify run `48631957432` (2026-12-10) |
| CI debug APK signer (**debug, per-run ephemeral — changes every run**) | `7D4ED738E9A708CE83E0859311C2C14C46B0BB51` @ run `48629617539` (earlier runs: `988B8A825312A7F47408C49B63A60AEC D9FFB8D9`) | `605C11F8368B1DD6F36CE568AAE8EAF386B195D0E2308E444EAEACCD06D561D9` @ same run | Infra Verify run `48631957432` (2026-12-10) |

No fingerprint above has been invented; each is filled only from a tool
output (`apksigner`) recorded in CI as workflow annotations.

**Active pin:** the GitHub Actions secret `TAVRO_RELEASE_CERT_SHA256` MUST
equal the production release key's SHA-256 above
(`025ED88B707C68F674AC2C9232B1BBF3347566082C2093A7C7D4CCDD1C2E47AA`) — that
is the primary, gating certificate identity check for every release build.

## 6. Google OAuth fingerprints (after provisioning)

Google Cloud → Credentials → your Android credential for `com.tavro.app`:

1. **Production SHA-1** (from §5 / release workflow notice) — required for the
   production-signed release APK to obtain Google ID tokens.
2. **Your local debug SHA-1** (owner machine) — for day-to-day debug builds.
   Note: CI-built debug APKs are debug-signed with a **per-run ephemeral**
   debug keystore (three distinct debug SHA-1s observed across runs — see
   §5), so no stable SHA-1 can be registered for them and Google sign-in
   cannot work in CI-built debug APKs. Test Google sign-in with a locally
   built debug APK or the production-signed release.

## 7. Verification commands (anyone can re-run)

```bash
# against any APK
apksigner verify --print-certs app-release.apk        # Android build-tools
keytool -printcert -jarfile app-release.apk           # JDK fallback

# the pin gate itself (SHA-256 required; SHA-1 diagnostic-only)
python3 .github/scripts/test_verify_release_signing.py -v   # 21 unit tests
TAVRO_RELEASE_CERT_SHA256=<sha256-from-§5> \
  python3 .github/scripts/verify_release_signing.py app/build/outputs/apk/release

# CI (on demand)
gh workflow run "TAVRO Infrastructure Verify" -R sascio/TAVRO   # includes APK signature audit
# release pipeline runs the pin tests + verifies automatically on every release build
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
7. **SHA-256 is the primary certificate identity check** (secret
   `TAVRO_RELEASE_CERT_SHA256`, required, exact-match after normalization).
   A missing/malformed/mismatched SHA-256 pin always fails the build — it
   never degrades to a SHA-1 check. SHA-1 remains extracted and reported
   (Google OAuth still needs it), and legacy `TAVRO_RELEASE_CERT_SHA1` is
   diagnostic-only.
