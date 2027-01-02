// TAVRO secrets Slice B (LOCAL staging, sascio, 2026-12-30). Compile UNVERIFIED.
// Package stays com.tavro.core: this is the EXISTING SecretStore from
// core-extraction/impl/common/KeyValueStore.kt, restated with a fail-loud
// contract. Integrator: keep ONE declaration at combine (delete the other),
// do not ship a parallel SecureStore type.
package com.tavro.core

/**
 * Secrets only: API keys, OAuth tokens/verifiers/state. Never non-secret
 * prefs (PlatformServices/KeyValueStore), never PIN hashes (profile store).
 *
 * Contract (both platforms, no exceptions):
 * - No plaintext fallback, ever. If the secure backend fails, throw
 *   [SecretStoreException]; never write to NSUserDefaults/DataStore/plain
 *   SharedPreferences, never silently drop the value.
 * - put(key, null) deletes; deleting an absent key is a no-op success.
 * - get(absent) returns null. get(corrupt/undecryptable) throws — a corrupt
 *   secret must not masquerade as "logged out" without a trace.
 * - Values (and key names) never appear in exceptions or logs.
 * - Keys are the canonical names in [SecretKeys]; ad-hoc keys are a bug.
 */
interface SecretStore {
    suspend fun get(key: String): String?
    suspend fun put(key: String, value: String?)
}

suspend fun SecretStore.delete(key: String) = put(key, null)

/** [detail] is a platform status/class only — never a key or value. */
class SecretStoreException(val detail: String) :
    IllegalStateException("SecretStore failure: $detail")

/**
 * PIN hashing, preserved EXACTLY from Android core (UserProfile.kt:111-115):
 * SHA-256(pin UTF-8), lowercase hex, NO salt. Any change breaks every
 * stored pinHash. (Unsalted fast hash is weak for 4-digit PINs — hardening
 * needs a versioned migration + sascio decision; out of scope here, flagged
 * in REPORT.md. Do not "fix" silently.)
 */
expect fun hashPin(pin: String): String

// Factory: existing expect createSecretStore(paths: CorePaths) in
// KeyValueStore.kt stays the single declaration. Android actual needs a
// Context, which CorePaths does not carry — integrator must either add
// Context to the Android composition root (preferred, DI slice) or widen
// the expect. Staged actuals below are plain classes so either wiring works:
//   iOS:     KeychainSecretStore()
//   Android: KeystoreSecretStore(context, legacy = ...)
