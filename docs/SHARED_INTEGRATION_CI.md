# Shared integration branch — continuous CI

`kmp/shared-integration` is the shared branch where all team work is
continuously checked and tested, and errors are reported every cycle.

## Rules

- Integration/check only. Nothing merges from here into `main` without
  the owner's permission.
- Team branches land here first; CI must be green here before any
  merge discussion.
- Every error is reported with: job, commit, real code error vs infra
  (runner / Maven 429 style), and which role owns the fix.

## Base

- Started from `spike/ios-kmp-shared` (`:shared` KMP module + iOS spike
  workflow), with `main` merged in so the latest Android work is present.
- The iOS shell / unsigned IPA work (`kmp/ios-shell-skeleton`) is not on
  this branch yet; the IPA job activates once `iosApp/` lands here.

## What CI runs

Today, through the draft PR from this branch to `main`:

| Workflow | Trigger | Jobs |
| --- | --- | --- |
| `ci.yml` (TAVRO CI) | PR to `main` | Build & Test (Android unit tests) |
| `ios-spike.yml` (TAVRO iOS KMP Spike) | PR to `main` | Shared iOS compile + simulator tests; Shared Android unit tests |

Proposed, in `docs/shared-integration-workflow.yml` (needs a browser
session to move into `.github/workflows/shared-integration.yml`, because
the connected GitHub App cannot write workflow files):

- Push trigger on `kmp/shared-integration` itself, nightly schedule,
  and manual dispatch.
- Android unit tests (app + `:shared`), shared iOS compile + simulator
  tests, and an unsigned IPA build job that skips cleanly until
  `iosApp/` + `scripts/build-ios-ipa.sh` exist on the branch.

## Error reporting

The QA/CI watcher keeps a dated error report per check cycle (job,
commit, code-vs-infra classification, owning role) and updates it every
cycle. A green cycle is recorded too, so silence never means "unchecked".
Device behaviour is never called fixed from CI alone; that needs the
owner's device confirmation.

## Cycle log (summary)

- Cycle 1 (2026-12-29 IST): Android Build & Test, shared Android unit
  tests, Supabase suite and CodeQL passed. The shared iOS simulator job
  was cancelled while still queued on a macOS runner (never started), so
  it was retriggered; that is an infra/queue event, not a code error.
