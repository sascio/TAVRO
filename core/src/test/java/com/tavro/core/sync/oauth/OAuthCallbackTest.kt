package com.tavro.core.sync.oauth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for OAuth callback parsing, state validation and
 * expiration handling — the exact failure modes observed with the Trakt
 * authorize flow (stale/expired requests, rejected state, silent errors).
 */
class OAuthCallbackTest {

    @Test
    fun `parses successful callback with code and state`() {
        val result = OAuthCallback.parse(
            "Tavro://auth/trakt?code=abc123&state=st-9f8e7d",
        )
        assertTrue(result is OAuthCallbackResult.Success)
        result as OAuthCallbackResult.Success
        assertEquals("abc123", result.code)
        assertEquals("st-9f8e7d", result.state)
    }

    @Test
    fun `parses url-encoded code`() {
        val result = OAuthCallback.parse(
            "Tavro://auth/simkl?code=we%2Brd%3Dcode&state=s1",
        )
        assertTrue(result is OAuthCallbackResult.Success)
        assertEquals("we+rd=code", (result as OAuthCallbackResult.Success).code)
    }

    @Test
    fun `parses provider error with description`() {
        val result = OAuthCallback.parse(
            "Tavro://auth/trakt?error=invalid_client&error_description=client_id+is+required&state=st-1",
        )
        assertTrue(result is OAuthCallbackResult.Failure)
        result as OAuthCallbackResult.Failure
        assertEquals("invalid_client", result.error)
        assertEquals("client_id is required", result.description)
        assertEquals("st-1", result.state)
    }

    @Test
    fun `parses access denied`() {
        val result = OAuthCallback.parse(
            "Tavro://auth/trakt?error=access_denied&error_description=User+denied+access",
        )
        assertTrue(result is OAuthCallbackResult.Failure)
        assertEquals("access_denied", (result as OAuthCallbackResult.Failure).error)
    }

    @Test
    fun `callback without code or error is invalid`() {
        assertEquals(
            OAuthCallbackResult.Invalid,
            OAuthCallback.parse("Tavro://auth/trakt"),
        )
        assertEquals(
            OAuthCallbackResult.Invalid,
            OAuthCallback.parse("Tavro://auth/trakt?foo=bar"),
        )
    }

    @Test
    fun `state matches when expected and received are equal`() {
        assertTrue(OAuthCallback.stateMatches("st-1", "st-1"))
    }

    @Test
    fun `state mismatch rejects a stale or foreign callback`() {
        assertFalse(OAuthCallback.stateMatches("st-1", "st-2"))
        assertFalse(OAuthCallback.stateMatches("st-1", null))
        assertFalse(OAuthCallback.stateMatches("st-1", ""))
    }

    @Test
    fun `callback without an active browser request is rejected`() {
        assertFalse(OAuthCallback.stateMatches(null, "st-1"))
        assertFalse(OAuthCallback.stateMatches("", "st-1"))
        assertFalse(OAuthCallback.stateMatches(null, null))
    }

    @Test
    fun `duplicate and contradictory callback credentials fail closed`() {
        for (query in listOf("code=a&code=b&state=s", "code=a&state=s&state=t",
            "code=a&error=access_denied&state=s", "code=a&%73tate=s&state=t", "code=%zz&state=s")) {
            assertEquals(OAuthCallbackResult.Invalid, OAuthCallback.parse("Tavro://auth/trakt?$query"))
        }
    }

    @Test
    fun `fragment never becomes part of authorization state`() {
        val result = OAuthCallback.parse("Tavro://auth/trakt?code=a&state=s#state=wrong")
        assertEquals(OAuthCallbackResult.Success("a", "s"), result)
        assertEquals(OAuthCallbackResult.Invalid, OAuthCallback.parse("Tavro://auth/trakt#?code=a&state=s"))
    }

    @Test
    fun `detects expired authorization requests`() {
        assertTrue(OAuthCallback.isExpiredError("invalid_request", "This request expired"))
        assertTrue(OAuthCallback.isExpiredError("expired_token"))
        assertTrue(OAuthCallback.isExpiredError(null, "request has expired"))
        assertFalse(OAuthCallback.isExpiredError("invalid_client", "client_id is required"))
    }

    @Test
    fun `detects user cancellation`() {
        assertTrue(OAuthCallback.isAccessDenied("access_denied"))
        assertTrue(OAuthCallback.isAccessDenied(null, "User cancelled authorization"))
        assertFalse(OAuthCallback.isAccessDenied("invalid_client"))
    }

    @Test
    fun `expired error maps to a retry message without credentials`() {
        val message = OAuthCallback.userMessage(
            "Trakt",
            "invalid_request",
            "This request expired",
        )
        assertTrue(message.contains("expired"))
        assertTrue(message.contains("Connect to retry"))
        assertTrue(message.startsWith("Trakt"))
    }

    @Test
    fun `unknown error maps to a generic retry message`() {
        val message = OAuthCallback.userMessage("Simkl", "server_error", null)
        assertTrue(message.contains("Simkl"))
        assertTrue(message.contains("server_error"))
        assertTrue(message.contains("Connect to retry"))
    }

    @Test
    fun `localhost redirect callback parses like a deep link`() {
        // Trakt's registered redirect also allows the http://localhost form.
        val result = OAuthCallback.parse(
            "http://localhost:3000?code=lb-code&state=st-77",
        )
        assertTrue(result is OAuthCallbackResult.Success)
        assertEquals("lb-code", (result as OAuthCallbackResult.Success).code)
        assertEquals("st-77", result.state)
    }
}
