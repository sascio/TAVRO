package com.tavro.core.network

import com.tavro.core.BuildConfig
import com.tavro.core.config.TavroConfig
import com.tavro.core.gifts.GiftApiException
import com.tavro.core.gifts.SupabaseGiftClient
import com.tavro.core.sync.supabase.CloudUserAccount
import com.tavro.core.sync.supabase.SupabaseAuthClient
import com.tavro.core.sync.supabase.SupabaseRestClient
import com.tavro.core.sync.supabase.SupabaseSession
import com.tavro.core.sync.supabase.SupabaseTokenAuthenticator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Wave 3 clients on a fake [TavroHttp]: SupabaseAuth/Rest/Gift request
 * shape, and — the point of the wave — the manual 401-refresh wrapper's
 * single-flight contract, pinned to the exact semantics the old OkHttp
 * Authenticator had. Real transport (Ktor over the preconfigured
 * DohDns/plain OkHttpClients) is a separate CI/device claim.
 */
class Wave3ClientsTest {

    private class FakeHttp(
        private val handler: suspend (TavroHttpRequest) -> TavroHttpResponse,
    ) : TavroHttp {
        val requests: MutableList<TavroHttpRequest> =
            Collections.synchronizedList(mutableListOf())
        override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
            requests += request
            return handler(request)
        }
        fun dataRequests() = requests.filter { !it.url.contains("grant_type=refresh_token") }
        fun refreshRequests() = requests.filter { it.url.contains("grant_type=refresh_token") }
    }

    private fun jsonResponse(status: Int, body: String) = TavroHttpResponse(
        statusCode = status,
        headers = mapOf("Content-Type" to listOf("application/json")),
        body = body.encodeToByteArray(),
        finalUrl = null,
    )

    private fun session(token: String, refresh: String = "refresh-$token") = SupabaseSession(
        accessToken = token,
        refreshToken = refresh,
        expiresIn = 3600,
        expiresAtMs = System.currentTimeMillis() + 3600_000L,
        userId = "u1",
        email = "user@example.com",
        displayName = null,
        avatarUrl = null,
    )

    private val rotatedSessionJson = """
        {"access_token":"rotated_access","refresh_token":"rotated_refresh",
         "expires_in":3600,"user":{"id":"u1","email":"user@example.com"}}
    """.trimIndent()

    private class Harness(
        val http: FakeHttp,
        val stored: AtomicReference<SupabaseSession?>,
        val expiredCallbacks: AtomicInteger,
        val events: MutableList<String>,
    ) {
        val authClient = SupabaseAuthClient("https://example.supabase.co", "anon", http)
        val authenticator = SupabaseTokenAuthenticator(
            authClient = authClient,
            sessionProvider = { stored.get() },
            onSessionRefreshed = { updated ->
                events += "persisted"
                stored.set(updated)
            },
            onSessionExpired = { expiredCallbacks.incrementAndGet() },
        )
        val restClient = SupabaseRestClient(
            supabaseUrl = "https://example.supabase.co",
            anonKey = "anon",
            tokenAuthenticator = authenticator,
            http = http,
        )
        val giftClient = SupabaseGiftClient(
            supabaseUrl = "https://example.supabase.co",
            anonKey = "anon",
            tokenAuthenticator = authenticator,
            http = http,
        )
    }

    private fun harness(
        initial: SupabaseSession?,
        handler: suspend (TavroHttpRequest) -> TavroHttpResponse,
    ): Harness = Harness(
        http = FakeHttp(handler),
        stored = AtomicReference(initial),
        expiredCallbacks = AtomicInteger(0),
        events = Collections.synchronizedList(mutableListOf()),
    )

    // -- 401-refresh wrapper: single-flight contract --

    @Test
    fun concurrent401sShareOneRefreshAndPersistBeforeRetry() = runBlocking {
        lateinit var h: Harness
        h = harness(session("old_access")) { request ->
            when {
                request.url.contains("grant_type=refresh_token") -> {
                    delay(80) // force the second 401 to wait on the mutex
                    jsonResponse(200, rotatedSessionJson)
                }
                request.headers["Authorization"] == "Bearer rotated_access" -> {
                    h.events += "retry"
                    jsonResponse(200, "[]")
                }
                else -> jsonResponse(401, """{"message":"expired"}""")
            }
        }
        val results = listOf(
            async { h.restClient.pullProfiles("u1") },
            async { h.restClient.pullProfiles("u1") },
        ).awaitAll()
        assertTrue(results.all { it.isSuccess })
        // Exactly one refresh for both 401s; the waiter reused the
        // rotated token instead of refreshing again.
        assertEquals(1, h.http.refreshRequests().size)
        assertEquals("rotated_refresh", h.stored.get()?.refreshToken)
        assertEquals(0, h.expiredCallbacks.get())
        // Persisted before any retry went out.
        assertEquals("persisted", h.events.first())
        assertTrue(h.events.drop(1).all { it == "retry" })
        // 2 initial (old token) + 2 retries (rotated token).
        assertEquals(4, h.http.dataRequests().size)
        assertEquals(
            2,
            h.http.dataRequests().count { it.headers["Authorization"] == "Bearer old_access" },
        )
        assertEquals(
            2,
            h.http.dataRequests().count { it.headers["Authorization"] == "Bearer rotated_access" },
        )
    }

    @Test
    fun alreadyRefreshedTokenRetriesWithoutRefreshCall() = runBlocking {
        lateinit var h: Harness
        h = harness(session("old_access")) { request ->
            when (request.headers["Authorization"]) {
                "Bearer old_access" -> {
                    // Someone else refreshed while this request flew.
                    h.stored.set(session("newer_access"))
                    jsonResponse(401, "{}")
                }
                "Bearer newer_access" -> jsonResponse(200, "[]")
                else -> jsonResponse(500, "{}")
            }
        }
        assertTrue(h.restClient.pullProfiles("u1").isSuccess)
        assertEquals(0, h.http.refreshRequests().size)
        assertEquals(2, h.http.dataRequests().size)
    }

    @Test
    fun permanentRefreshRejectionExpiresSessionAndReturnsOriginal401() = runBlocking {
        val h = harness(session("old_access")) { request ->
            if (request.url.contains("grant_type=refresh_token")) {
                jsonResponse(400, """{"error":"invalid_grant"}""")
            } else {
                jsonResponse(401, """{"message":"expired"}""")
            }
        }
        val result = h.restClient.pullProfiles("u1")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("[401]") == true)
        assertEquals(1, h.expiredCallbacks.get())
        assertEquals(1, h.http.dataRequests().size) // no retry without a token
        assertEquals(1, h.http.refreshRequests().size)
    }

    @Test
    fun transientRefreshFailureKeepsSessionAndReturnsOriginal401() = runBlocking {
        val h = harness(session("old_access")) { request ->
            if (request.url.contains("grant_type=refresh_token")) {
                jsonResponse(503, """{"error":"overloaded"}""")
            } else {
                jsonResponse(401, """{"message":"expired"}""")
            }
        }
        val result = h.restClient.pullProfiles("u1")
        assertTrue(result.isFailure)
        assertEquals(0, h.expiredCallbacks.get())
        assertEquals(1, h.http.dataRequests().size)
    }

    @Test
    fun second401IsReturnedWithoutLooping() = runBlocking {
        val h = harness(session("old_access")) { request ->
            if (request.url.contains("grant_type=refresh_token")) {
                jsonResponse(200, rotatedSessionJson)
            } else {
                jsonResponse(401, """{"message":"still expired"}""")
            }
        }
        val result = h.restClient.pullProfiles("u1")
        assertTrue(result.isFailure)
        // Initial + exactly one retry, even though the retry also 401s.
        assertEquals(2, h.http.dataRequests().size)
        assertEquals(1, h.http.refreshRequests().size)
    }

    @Test
    fun noSessionSendsNoAuthorizationAnd401IsReturned() = runBlocking {
        val h = harness(null) { jsonResponse(401, """{"message":"nope"}""") }
        val result = h.restClient.pullProfiles("u1")
        assertTrue(result.isFailure)
        val request = h.http.dataRequests().single()
        assertNull(request.headers["Authorization"])
        assertEquals("anon", request.headers["apikey"])
        assertEquals(0, h.http.refreshRequests().size)
    }

    @Test
    fun non401StatusPassesThroughWithoutRefresh() = runBlocking {
        val h = harness(session("old_access")) { jsonResponse(500, """{"message":"boom"}""") }
        val result = h.restClient.pullProfiles("u1")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("[500]") == true)
        assertEquals(1, h.http.dataRequests().size)
        assertEquals(0, h.http.refreshRequests().size)
    }

    // -- Rest/Auth request shape --

    @Test
    fun restGetAndPostShapesAreUnchanged() = runBlocking {
        val h = harness(session("valid_access")) { jsonResponse(200, "[]") }
        assertTrue(h.restClient.pullProfiles("user 1").isSuccess)
        val get = h.http.dataRequests().single()
        assertEquals("GET", get.method)
        assertEquals(
            "https://example.supabase.co/rest/v1/profiles?user_id=eq.user+1&order=client_updated_at_ms.asc",
            get.url,
        )
        assertEquals("anon", get.headers["apikey"])
        assertEquals("Bearer valid_access", get.headers["Authorization"])
        assertNull(get.body)
        assertNull(get.contentType)

        assertTrue(
            h.restClient.upsertAccount(CloudUserAccount(userId = "u1")).isSuccess
        )
        val post = h.http.dataRequests().last()
        assertEquals("POST", post.method)
        assertEquals(
            "https://example.supabase.co/rest/v1/user_accounts?on_conflict=user_id",
            post.url,
        )
        assertEquals("resolution=merge-duplicates", post.headers["Prefer"])
        assertEquals("application/json; charset=utf-8", post.contentType)
        assertTrue(post.body!!.decodeToString().contains("\"user_id\":\"u1\""))
    }

    @Test
    fun authRefreshShapeAndFailureMessageAreUnchanged() = runBlocking {
        val ok = harness(session("old_access")) { jsonResponse(200, rotatedSessionJson) }
        val refreshed = ok.authClient.refreshSession("old_refresh")
        assertEquals("rotated_access", refreshed.getOrThrow().accessToken)
        val request = ok.http.requests.single()
        assertEquals("POST", request.method)
        assertEquals(
            "https://example.supabase.co/auth/v1/token?grant_type=refresh_token",
            request.url,
        )
        assertEquals("anon", request.headers["apikey"])
        assertEquals("application/json; charset=utf-8", request.contentType)
        assertTrue(request.body!!.decodeToString().contains("\"refresh_token\":\"old_refresh\""))

        val bad = harness(session("old_access")) {
            jsonResponse(400, """{"error":"invalid_grant"}""")
        }
        val failure = bad.authClient.refreshSession("old_refresh")
        assertTrue(failure.isFailure)
        assertTrue(
            failure.exceptionOrNull()?.message
                ?.startsWith("Session refresh failed [HTTP 400]:") == true
        )
    }

    @Test
    fun emailTransportFailureKeepsCouldNotReachMessage() = runBlocking {
        val http = FakeHttp { throw TavroHttpException("HTTP POST to example.supabase.co failed: ConnectException") }
        val auth = SupabaseAuthClient("https://example.supabase.co", "anon", http)
        val result = auth.signInWithPassword("user@example.com", "a-password")
        assertTrue(result.isFailure)
        assertEquals(
            "Could not reach TAVRO Cloud. Try again.",
            result.exceptionOrNull()?.message,
        )
    }

    @Test
    fun cancellationPropagatesInsteadOfBecomingFailure() {
        val h = harness(session("valid_access")) { throw CancellationException("gone") }
        try {
            runBlocking { h.restClient.pullProfiles("u1") }
            fail("expected CancellationException")
        } catch (_: CancellationException) {
            // expected: seam cancellation is never a Result.failure
        }
    }

    // -- Gift: same shape, and still no 401 retry (it never had one) --

    @Test
    fun giftRpcShapeIsUnchanged() = runBlocking {
        val h = harness(session("valid_access")) {
            jsonResponse(200, """{"entitlement_version":3,"server_now_ms":123,"grants":[]}""")
        }
        val result = h.giftClient.syncMyGifts()
        assertEquals(3, result.getOrThrow().entitlementVersion)
        val request = h.http.dataRequests().single()
        assertEquals("POST", request.method)
        assertEquals(
            "https://example.supabase.co/rest/v1/rpc/rpc_sync_my_gifts",
            request.url,
        )
        assertEquals("anon", request.headers["apikey"])
        assertEquals("Bearer valid_access", request.headers["Authorization"])
        assertEquals("application/json; charset=utf-8", request.contentType)
        assertEquals("{}", request.body!!.decodeToString())
    }

    @Test
    fun gift401SurfacesWithoutRetry() = runBlocking {
        val h = harness(session("valid_access")) {
            jsonResponse(401, """{"message":"JWT expired"}""")
        }
        val result = h.giftClient.syncMyGifts()
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull() as GiftApiException
        assertEquals("GOOGLE_SIGNIN_REQUIRED", error.code)
        assertEquals(401, error.httpStatus)
        // Pin: the gift client never had the authenticator attached, so
        // Wave 3 must not silently gain a refresh retry here.
        assertEquals(1, h.http.dataRequests().size)
        assertEquals(0, h.http.refreshRequests().size)
    }

    @Test
    fun giftWithoutTokenFailsBeforeAnyRequest() = runBlocking {
        val h = harness(null) { jsonResponse(200, "{}") }
        val result = h.giftClient.syncMyGifts()
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull() as GiftApiException
        assertEquals("GOOGLE_SIGNIN_REQUIRED", error.code)
        assertEquals(0, h.http.requests.size)
    }

    // -- TavroConfig delegation for the Wave 3 reads --

    @Test
    fun tavroConfigDelegatesSupabaseAndGiftFieldsOnAndroid() {
        assertEquals(BuildConfig.SUPABASE_URL, TavroConfig.supabaseUrl)
        assertEquals(BuildConfig.SUPABASE_ANON_KEY, TavroConfig.supabaseAnonKey)
        assertEquals(BuildConfig.GOOGLE_WEB_CLIENT_ID, TavroConfig.googleWebClientId)
        assertEquals(BuildConfig.GIFT_RECEIPT_PUBLIC_KEY, TavroConfig.giftReceiptPublicKey)
    }
}
