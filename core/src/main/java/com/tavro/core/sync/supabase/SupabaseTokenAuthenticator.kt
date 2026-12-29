package com.tavro.core.sync.supabase

import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.TavroHttpResponse
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Supabase session token keeper + manual 401-refresh wrapper (Wave 3).
 *
 * Before Wave 3 this class was an OkHttp `Authenticator`: OkHttp called
 * it on a dispatcher thread after a 401, it refreshed the session inside
 * `runBlocking`, and OkHttp retried the request once with the new token.
 * The TavroHttp seam has no authenticator hook (and Ktor's Auth plugin
 * would change the refresh semantics), so the same contract is now an
 * explicit suspend wrapper, [executeWithTokenRefresh], with the exact
 * single-flight behaviour pinned by tests:
 *
 * - The request goes out with `Authorization: Bearer <valid token>`
 *   (proactively refreshed first if expired/near expiry), or with no
 *   Authorization header when there is no usable token.
 * - Only a 401 triggers anything; every other status is returned as-is.
 * - If the stored session's token already differs from the one the
 *   request used, someone else refreshed it: retry once with the stored
 *   token, no refresh call.
 * - Otherwise refresh single-flight under [refreshMutex]: concurrent
 *   401s share one refresh, the rotated session is persisted via
 *   [onSessionRefreshed] before any retry goes out, and waiters reuse
 *   the refreshed token instead of refreshing again.
 * - A permanent refresh rejection (HTTP 400/401/403, invalid_grant,
 *   refresh_token_not_found) calls [onSessionExpired]; a transient
 *   failure does not. Either way the original 401 response is returned
 *   when no new token is available — the caller sees the same failure
 *   the OkHttp authenticator produced by returning null.
 * - At most one retry: a second 401 is returned, never looped. (The old
 *   `responseCount >= 2` guard.)
 *
 * No `runBlocking` anywhere: refresh is a plain suspend call now, which
 * also means caller cancellation propagates instead of being trapped
 * inside a blocking authenticator callback.
 */
class SupabaseTokenAuthenticator(
    private val authClient: SupabaseAuthClient,
    private val sessionProvider: () -> SupabaseSession?,
    private val onSessionRefreshed: suspend (SupabaseSession) -> Unit,
    private val onSessionExpired: suspend () -> Unit,
    private val suspendSessionProvider: (suspend () -> SupabaseSession?)? = null
) {

    private val refreshMutex = Mutex()

    /**
     * Executes [request] (which must not carry its own Authorization
     * header; apikey and other headers are preserved) with the current
     * session token, applying the 401-refresh contract above.
     */
    suspend fun executeWithTokenRefresh(
        http: TavroHttp,
        request: TavroHttpRequest,
    ): TavroHttpResponse {
        val token = getValidAccessToken()
        val first = http.execute(request.withBearerToken(token))
        if (first.statusCode != 401) return first

        val bearerToken = token ?: ""
        val currentSession = sessionProvider()
            ?: suspendSessionProvider?.invoke()
            ?: return first

        // If the token used in the request is already different from
        // currentSession, someone already refreshed it.
        if (bearerToken.isNotEmpty() && bearerToken != currentSession.accessToken) {
            return http.execute(request.withBearerToken(currentSession.accessToken))
        }

        // Single-flight refresh protected by Mutex; persists the rotated
        // refresh token before any retry is sent.
        val newSession = refreshMutex.withLock {
            val latestSession = sessionProvider() ?: suspendSessionProvider?.invoke()
            if (latestSession != null && latestSession.accessToken != bearerToken &&
                !isTokenExpiredOrNear(latestSession)
            ) {
                return@withLock latestSession
            }
            performRefreshLocked(latestSession ?: currentSession)
        } ?: return first

        return http.execute(request.withBearerToken(newSession.accessToken))
    }

    private fun TavroHttpRequest.withBearerToken(token: String?): TavroHttpRequest =
        TavroHttpRequest(
            method = method,
            url = url,
            headers = if (token.isNullOrBlank()) {
                headers - "Authorization"
            } else {
                headers + ("Authorization" to "Bearer $token")
            },
            body = body,
            contentType = contentType,
        )

    suspend fun getValidAccessToken(): String? {
        val session = sessionProvider() ?: suspendSessionProvider?.invoke() ?: return null
        if (!isTokenExpiredOrNear(session)) {
            return session.accessToken
        }

        return refreshMutex.withLock {
            val freshSession = sessionProvider() ?: suspendSessionProvider?.invoke() ?: return@withLock null
            if (!isTokenExpiredOrNear(freshSession)) {
                return@withLock freshSession.accessToken
            }
            performRefreshLocked(freshSession)?.accessToken
        }
    }

    private suspend fun performRefreshLocked(targetSession: SupabaseSession): SupabaseSession? {
        val res = authClient.refreshSession(targetSession.refreshToken)
        return if (res.isSuccess) {
            val updated = res.getOrThrow()
            onSessionRefreshed(updated)
            updated
        } else {
            val errMsg = res.exceptionOrNull()?.message ?: ""
            if (isPermanentAuthRejection(errMsg)) {
                onSessionExpired()
            }
            null
        }
    }

    private fun isPermanentAuthRejection(errorMessage: String): Boolean {
        return errorMessage.contains("HTTP 400") ||
            errorMessage.contains("HTTP 401") ||
            errorMessage.contains("HTTP 403") ||
            errorMessage.contains("invalid_grant", ignoreCase = true) ||
            errorMessage.contains("refresh_token_not_found", ignoreCase = true)
    }

    private fun isTokenExpiredOrNear(session: SupabaseSession, marginSeconds: Long = 120): Boolean {
        val now = System.currentTimeMillis() + authClient.serverClockSkewMs
        val marginMs = marginSeconds * 1000L
        return now >= (session.expiresAtMs - marginMs)
    }
}
