package com.tavro.core.sync

import com.tavro.core.sync.supabase.SupabaseAuthClient
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseEmailAuthTest {
    private val session = """{"access_token":"access","refresh_token":"refresh","expires_in":3600,"user":{"id":"user-id","email":"test@example.invalid"}}"""

    private class Server(private vararg val responses: Pair<Int, String>) {
        val requests = mutableListOf<Request>()
        fun client() = SupabaseAuthClient(
            supabaseUrl = "https://test.example.invalid",
            anonKey = "publishable-test",
            httpClient = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                val (status, body) = responses[requests.size]
                requests += request
                Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status)
                    .message("Test").body(body.toResponseBody("application/json".toMediaType())).build()
            }.build()
        )

        fun field(index: Int, name: String): String? {
            val buffer = Buffer()
            requests[index].body?.writeTo(buffer)
            return Json.parseToJsonElement(buffer.readUtf8()).jsonObject[name]?.jsonPrimitive?.content
        }
    }

    @Test fun emailPasswordUsesThePasswordGrantAndPreservesPasswordBytes() = runBlocking {
        val server = Server(200 to session)
        val result = server.client().signInWithPassword(" test@example.invalid ", " a-password ")
        assertEquals("user-id", result.getOrThrow().userId)
        assertEquals("password", server.requests.single().url.queryParameter("grant_type"))
        assertEquals("publishable-test", server.requests.single().header("apikey"))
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
        assertEquals("/auth/v1/signup", normal.requests[0].url.encodedPath)
        assertEquals("/auth/v1/verify", normal.requests[1].url.encodedPath)
        assertEquals("email", normal.field(1, "type"))
    }

    @Test fun recoveryUsesATemporarySessionAndRevokesItAfterPasswordUpdate() = runBlocking {
        val server = Server(200 to "{}", 200 to session, 200 to "{}", 204 to "")
        val client = server.client()
        assertTrue(client.requestPasswordReset("test@example.invalid").isSuccess)
        assertTrue(client.resetPasswordWithCode("test@example.invalid", "123456", "new-password").isSuccess)
        assertEquals(listOf("recover", "verify", "user", "logout"), server.requests.map { it.url.pathSegments.last() })
        assertEquals("recovery", server.field(1, "type"))
        assertEquals("PUT", server.requests[2].method)
        assertEquals("Bearer access", server.requests[2].header("Authorization"))
        assertEquals("new-password", server.field(2, "password"))
        assertEquals("local", server.requests[3].url.queryParameter("scope"))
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
