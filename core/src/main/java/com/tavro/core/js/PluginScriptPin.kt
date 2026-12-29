package com.tavro.core.js

import java.security.MessageDigest

/**
 * SHA-256 pin for downloaded plugin scripts (security review HIGH-2,
 * remaining slice).
 *
 * A repository manifest may pin each scraper script with a `sha256`
 * field (hex digest of the exact script bytes as served). When a pin
 * is present it is enforced on every download path — repository add,
 * auto-update, and single install — and a mismatch or a malformed pin
 * rejects the script, keeping any previously installed version.
 *
 * When no pin is present the script is still accepted for now:
 * existing repositories (including the official one) do not publish
 * pins yet, and requiring them today would break every install.
 * Making pins mandatory for the official repository is the follow-up
 * once its manifest carries them; see docs/PLUGIN_SCRIPT_PIN.md.
 *
 * Pin continuity ([verifyUpdate]): once an installed plugin carries a
 * pin, a later manifest that drops the pin is rejected on every
 * download path, silent auto-update included. Without this, whoever
 * controls (or compromises) a repository could strip the pin in the
 * same manifest that bumps the version, and the update would install
 * unverified code over a previously verified install — the pin would
 * only ever protect the first install. A user who deliberately wants
 * an unpinned build can uninstall first; a fresh install has no
 * installed pin and follows the legacy rule above.
 */
object PluginScriptPin {

    sealed interface Result {
        /** Manifest carried no pin; accepted under the legacy rule. */
        data object NoPin : Result

        /** Pin present and the downloaded bytes match it. */
        data object Match : Result

        /** Pin present but unusable or not matching: reject. */
        data class Reject(val reason: String) : Result
    }

    /** Lowercase hex SHA-256 of [bytes]. */
    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    /**
     * Verifies downloaded script [bytes] (the exact response bytes,
     * not a re-encoded string) against the manifest [pin]. The pin
     * may carry an optional `sha256:` prefix and any hex casing.
     */
    fun verify(bytes: ByteArray, pin: String?): Result {
        val normalized = pin?.trim()?.lowercase()?.removePrefix("sha256:")?.trim()
        if (normalized.isNullOrEmpty()) return Result.NoPin
        if (normalized.length != 64 || normalized.any { it !in '0'..'9' && it !in 'a'..'f' }) {
            return Result.Reject("malformed sha256 pin in plugin manifest")
        }
        val actual = sha256Hex(bytes)
        val matches = MessageDigest.isEqual(
            actual.toByteArray(Charsets.US_ASCII),
            normalized.toByteArray(Charsets.US_ASCII),
        )
        return if (matches) {
            Result.Match
        } else {
            Result.Reject("plugin script sha256 mismatch (expected $normalized, got $actual)")
        }
    }

    /** True when [verify] allows installing these bytes. */
    fun isAccepted(bytes: ByteArray, pin: String?): Boolean =
        verify(bytes, pin) !is Result.Reject

    /**
     * [verify] plus pin continuity for replacing an installed plugin:
     * if the installed record carries a pin ([installedPin] non-blank)
     * and the new manifest carries none, the update is rejected and
     * the installed version stays untouched. A present-but-malformed
     * manifest pin already fails closed in [verify]. When the
     * installed plugin was never pinned, this is exactly [verify], so
     * today's unpinned repositories are unaffected.
     */
    fun verifyUpdate(bytes: ByteArray, manifestPin: String?, installedPin: String?): Result {
        if (!installedPin.isNullOrBlank() && manifestPin.isNullOrBlank()) {
            return Result.Reject(
                "plugin manifest dropped the sha256 pin the installed version carries"
            )
        }
        return verify(bytes, manifestPin)
    }

    /** True when [verifyUpdate] allows replacing the installed plugin. */
    fun isAcceptedUpdate(bytes: ByteArray, manifestPin: String?, installedPin: String?): Boolean =
        verifyUpdate(bytes, manifestPin, installedPin) !is Result.Reject
}
