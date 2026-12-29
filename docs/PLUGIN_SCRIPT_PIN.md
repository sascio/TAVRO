# Plugin script SHA-256 pin

Repository manifests can pin each scraper script to its exact bytes.
When a pin is present, the app verifies it on every download path
(repository add, auto-update, single install) and rejects the script
on mismatch, keeping any previously installed version.

## Manifest field

Add `sha256` (lowercase hex digest of the script file exactly as
served) to a scraper entry:

```json
{
  "name": "Example repository",
  "scrapers": [
    {
      "id": "example",
      "name": "Example",
      "version": "1.0.0",
      "filename": "example.js",
      "sha256": "<64 hex chars>"
    }
  ]
}
```

Generate it from the published file, byte for byte:

```sh
sha256sum example.js
# or
shasum -a 256 example.js
```

Notes:

- The digest covers the exact response bytes. Line-ending changes,
  a BOM, or a trailing newline produce a different digest — pin the
  file as the server serves it, and update the pin in the same
  commit as any script change.
- An optional `sha256:` prefix and uppercase hex are accepted.
- A malformed pin (wrong length, non-hex) rejects the script. A
  missing pin is still accepted for now (see rollout).
- **Pin continuity:** once an installed plugin carries a pin, a
  later manifest that drops the pin is rejected on every download
  path (repository add, silent auto-update, single install) and the
  installed version stays. Otherwise a repository could strip the
  pin in the same manifest that bumps the version and install
  unverified code over a verified install. Deliberately moving to
  an unpinned build means uninstalling first; a fresh install has
  no installed pin.
- Honest limit: the pin travels in the same manifest as the script
  reference, so it does not protect against a fully compromised
  repository publishing a matching pin for malicious code. It
  protects against script-host/CDN divergence, partial compromise,
  and silent pin-stripping downgrades.

## Rollout

1. **Now (this change):** pin enforced when present; absent pin
   accepted, so existing repositories keep working unchanged.
2. **Next:** the official repository manifest publishes pins for
   every scraper; the app then requires a pin for the official
   repository specifically (exact-host identity check already
   exists), while third-party repositories stay enforce-when-present.
3. **Later, owner decision:** require pins everywhere, or
   trust-on-first-use change warnings for unpinned scripts. Either
   can break existing third-party repositories, so it is not done
   silently.

The verified pin is stored with the installed plugin record, so a
later step can detect on-disk script changes against it.
