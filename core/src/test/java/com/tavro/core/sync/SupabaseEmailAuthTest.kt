package com.tavro.core.sync

import com.tavro.core.network.TavroHttp
import com.tavro.core.network.TavroHttpRequest
import com.tavro.core.network.TavroHttpResponse
import com.tavro.core.sync.supabase.SupabaseAuthClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseEmailAuthTest {
    private val session = """{"access_token":"access","refresh_token":"refresh","expires_in":3600,"user":{"id":"user-id","email":"test@example.invalid"}}"""

    // Wave 3: fake TavroHttp transport instead of an OkHttp interceptor;
    // the assertions below pin the same request shape as before.
    private class Server(private vararg val responses: Pair<Int, String>) {
        val requests = mutableListOf<TavroHttpRequest>()
        fun client() = SupabaseAuthClient(
            supabaseUrl = "https://test.example.invalid",
            anonKey = "publishable-test",
            http = object : TavroHttp {
                override suspend fun execute(request: TavroHttpRequest): TavroHttpResponse {
                    val (status, body) = responses[requests.size]
                    requests += request
                    return TavroHttpResponse(
                        statusCode = status,
                        headers = mapOf("Content-Type" to listOf("application/json")),
                        body = body.encodeToByteArray(),
                        finalUrl = null,
                    )
                }
            }
        )

        fun field(index: Int, name: String): String? =
            Json.parseToJsonElement(requests[index].body!!.decodeToString())
                .jsonObject[name]?.jsonPrimitive?.content
    }

    private fun TavroHttpRequest.queryParameter(name: String): String? =
        url.substringAfter('?', "").split('&')
            .firstOrNull { it.substringBefore('=') == name }
            ?.substringAfter('=', "")

    private fun TavroHttpRequest.path(): String =
        "/" + url.substringAfter("://").substringAfter('/').substringBefore('?')

    @Test fun emailPasswordUsesThePasswordGrantAndPreservesPasswordBytes() = runBlocking {
        val server = Server(200 to session)
        val result = server.client().signInWithPassword(" test@example.invalid ", " a-password ")
        assertEquals("user-id", result.getOrThrow().userId)
        assertEquals("password", server.requests.single().queryParameter("grant_type"))
        assertEquals("publishable-test", server.requests.single().headers["apikey"])
        assertEquals("test@example.invalid", server.field(0, "email"))
        assertEquals(" a-password ", server.field(0, "password"))
    }

    @Test fun signupCannotInstallASessionBeforeTheEmailCodeIsVerified() = runBlocking {
        val unsafe = Server(200 to session)
        assertTrue(unsafe.client().signUpWithPassword("test@example.invalid", "a-password").isFailure)
        val normal = Server(200 to """{"id":"pending-user"}""", 200 to session)
        val client = normal.client()
        assertTrue(client.signUpWithPassword("test@example.invalid", "a-password").isSuccess)
        assertEquals("user-id", client.verifySignupEmail("test@example.invalid", "123456").getOrThrow().userId)
        assertEquals("/auth/v1/signup", normal.requests[0].path())
        assertEquals("/auth/v1/verify", normal.requests[1].path())
        assertEquals("email", normal.field(1, "type"))
    }

    @Test fun recoveryUsesATemporarySessionAndRevokesItAfterPasswordUpdate() = runBlocking {
        val server = Server(200 to "{}", 200 to session, 200 to "{}", 204 to "")
        val client = server.client()
        assertTrue(client.requestPasswordReset("test@example.invalid").isSuccess)
        assertTrue(client.resetPasswordWithCode("test@example.invalid", "123456", "new-password").isSuccess)
        assertEquals(listOf("recover", "verify", "user", "logout"), server.requests.map { it.path().substringAfterLast('/') })
        assertEquals("recovery", server.field(1, "type"))
        assertEquals("PUT", server.requests[2].method)
        assertEquals("Bearer access", server.requests[2].headers["Authorization"])
        assertEquals("new-password", server.field(2, "password"))
        assertEquals("local", server.requests[3].queryParameter("scope"))
    }

    @Test fun errorBodyDoesNotLeakSecretsToTheUser() = runBlocking {
        val response = """{"error_code":"invalid_credentials","msg":"sensitive-debug-data"}"""
        val error = Server(400 to response).client()
            .signInWithPassword("test@example.invalid", "a-password").exceptionOrNull()
        assertNotNull(error)
        assertEquals("Email or password is incorrect.", error?.message)
        assertFalse(error.toString().contains("sensitive-debug-data"))
    }
}
