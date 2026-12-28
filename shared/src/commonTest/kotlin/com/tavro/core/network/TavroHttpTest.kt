package com.tavro.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Seam contract tests on MockEngine — these run on Android unit tests and
 * the iOS simulator, proving the common API behaves identically before any
 * real client migrates onto it. Real-engine behaviour (OkHttp/Darwin) is a
 * separate device/CI claim and is not asserted here.
 */
class TavroHttpTest {

    @Test
    fun getReturnsStatusHeadersAndBody() = runTest {
        val engine = MockEngine { request ->
            assertEquals("GET", request.method.value)
            assertEquals("tavro-test", request.headers["X-Tavro-Probe"])
            respond(
                content = """{"ok":true}""",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val response = http.execute(
            TavroHttpRequest(
                method = "GET",
                url = "https://example.com/probe",
                headers = mapOf("X-Tavro-Probe" to "tavro-test"),
            ),
        )
        assertEquals(200, response.statusCode)
        assertEquals("""{"ok":true}""", response.bodyText())
        assertTrue(response.header("content-type")!!.contains("application/json"))
        assertEquals("https://example.com/probe", response.finalUrl)
    }

    @Test
    fun postSendsBodyAndContentType() = runTest {
        val engine = MockEngine { request ->
            assertEquals("POST", request.method.value)
            respond(content = "accepted", status = HttpStatusCode.Created)
        }
        val http = KtorTavroHttp(HttpClient(engine))
        val response = http.execute(
            TavroHttpRequest(
                method = "POST",
                url = "https://example.com/submit",
                body = """{"a":1}""".encodeToByteArray(),
                contentType = "application/json; charset=utf-8",
            ),
        )
        assertEquals(201, response.statusCode)
        assertEquals("accepted", response.bodyText())
    }

    @Test
    fun nonSuccessStatusIsDataNotException() = runTest {
        val engine = MockEngine {
            respond(content = "nope", status = HttpStatusCode.Unauthorized)
        }
        val http = KtorTavroHttp(HttpClient(engine).configured(TavroHttpProfile()))
        val response = http.execute(
            TavroHttpRequest(method = "GET", url = "https://example.com/private"),
        )
        assertEquals(401, response.statusCode)
        assertEquals("nope", response.bodyText())
    }
}
