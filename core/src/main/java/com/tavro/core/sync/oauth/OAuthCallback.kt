package com.tavro.core.sync.oauth

/**
 * Pure, Android-free OAuth callback handling shared by the Trakt and Simkl
 * deep-link flows. Kept string-based so it is fully unit-testable on the JVM.
 *
 * Responsibilities:
 *  - parse `code` / `state` / `error` / `error_description` from a callback URI
 *  - validate the returned `state` against the persisted one (CSRF / stale-tab
 *    protection: an older browser tab's callback must not be accepted after a
 *    newer authorization request replaced the pending state)
 *  - classify expiration and cancellation errors so the UI can offer a clear
 *    retry instead of failing silently
 */
sealed interface OAuthCallbackResult {
    /** Authorization granted — [code] is already URL-decoded. */
    data class Success(val code: String, val state: String?) : OAuthCallbackResult

    /** The provider returned an error (expired, denied, invalid_client, …). */
    data class Failure(
        val error: String,
        val description: String?,
        val state: String?,
    ) : OAuthCallbackResult

    /** Neither a code nor an error is present — not an OAuth callback. */
    data object Invalid : OAuthCallbackResult
}

object OAuthCallback {

    /** Parses a full callback URI (scheme://host/path?query). */
    fun parse(uri: String): OAuthCallbackResult {
        val query = uri.substringAfter('?', "")
        if (query.isEmpty()) return OAuthCallbackResult.Invalid
        val params = query.split('&')
            .mapNotNull { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0) null
                else decode(pair.substring(0, idx)) to decode(pair.substring(idx + 1))
            }
            .toMap()

        val error = params["error"]
        val code = params["code"]
        return when {
            !error.isNullOrBlank() -> OAuthCallbackResult.Failure(
                error = error,
                description = params["error_description"],
                state = params["state"],
            )
            !code.isNullOrBlank() -> OAuthCallbackResult.Success(
                code = code,
                state = params["state"],
            )
            else -> OAuthCallbackResult.Invalid
        }
    }

    /**
     * State check used before exchanging a code.
     *
     * - [expected] blank  -> nothing was persisted (e.g. process recreated the
     *   pending request elsewhere); accept gracefully — PKCE still protects the
     *   exchange itself.
     * - otherwise         -> strict equality; a missing or different returned
     *   state is a stale/mismatched tab and must be rejected.
     */
    fun stateMatches(expected: String?, received: String?): Boolean =
        if (expected.isNullOrBlank()) true else received == expected

    /** True when the provider reports the authorization request as expired. */
    fun isExpiredError(error: String?, description: String? = null): Boolean {
        val blob = listOfNotNull(error, description).joinToString(" ").lowercase()
        return blob.contains("expired") || blob.contains("expire")
    }

    /** True when the user explicitly declined/cancelled authorization. */
    fun isAccessDenied(error: String?, description: String? = null): Boolean {
        val blob = listOfNotNull(error, description).joinToString(" ").lowercase()
        return blob.contains("access_denied") || blob.contains("denied") ||
            blob.contains("cancelled") || blob.contains("canceled")
    }

    /**
     * Human-readable, credential-free retry message for a failed callback.
     * [service] is "Trakt" or "Simkl".
     */
    fun userMessage(service: String, error: String, description: String?): String =
        when {
            isExpiredError(error, description) ->
                "$service authorization request expired — tap Connect to retry."
            isAccessDenied(error, description) ->
                "$service authorization was cancelled — tap Connect to try again."
            error.equals("invalid_client", ignoreCase = true) ->
                "$service rejected the app credentials — update TAVRO or contact support."
            else ->
                "$service authorization failed ($error) — tap Connect to retry."
        }

    private fun decode(value: String): String = try {
        java.net.URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }
}
