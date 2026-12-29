package com.tavro.core.js

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginScriptPinTest {

    // Well-known SHA-256 test vector for "abc".
    private val abcPin = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"

    @Test
    fun sha256HexMatchesKnownVector() {
        assertEquals(abcPin, PluginScriptPin.sha256Hex("abc".toByteArray(Charsets.UTF_8)))
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            PluginScriptPin.sha256Hex(ByteArray(0)),
        )
    }

    @Test
    fun matchingPinIsAcceptedAnyCasingOrPrefix() {
        val bytes = "abc".toByteArray(Charsets.UTF_8)
        assertEquals(PluginScriptPin.Result.Match, PluginScriptPin.verify(bytes, abcPin))
        assertEquals(PluginScriptPin.Result.Match, PluginScriptPin.verify(bytes, abcPin.uppercase()))
        assertEquals(PluginScriptPin.Result.Match, PluginScriptPin.verify(bytes, "sha256:$abcPin"))
        assertEquals(PluginScriptPin.Result.Match, PluginScriptPin.verify(bytes, "  $abcPin  "))
    }

    @Test
    fun mismatchedPinIsRejected() {
        val result = PluginScriptPin.verify("abd".toByteArray(Charsets.UTF_8), abcPin)
        assertTrue(result is PluginScriptPin.Result.Reject)
        assertFalse(PluginScriptPin.isAccepted("abd".toByteArray(Charsets.UTF_8), abcPin))
    }

    @Test
    fun malformedPinFailsClosed() {
        val bytes = "abc".toByteArray(Charsets.UTF_8)
        listOf("xyz", abcPin.dropLast(2), abcPin + "00", "g".repeat(64)).forEach { pin ->
            assertTrue(pin, PluginScriptPin.verify(bytes, pin) is PluginScriptPin.Result.Reject)
        }
    }

    @Test
    fun absentPinIsLegacyAccepted() {
        val bytes = "abc".toByteArray(Charsets.UTF_8)
        assertEquals(PluginScriptPin.Result.NoPin, PluginScriptPin.verify(bytes, null))
        assertEquals(PluginScriptPin.Result.NoPin, PluginScriptPin.verify(bytes, ""))
        assertEquals(PluginScriptPin.Result.NoPin, PluginScriptPin.verify(bytes, "   "))
        assertTrue(PluginScriptPin.isAccepted(bytes, null))
    }

    @Test
    fun updateDroppingInstalledPinIsRejected() {
        // Pin continuity: a previously pinned install must never be
        // silently replaced by unverified code, whatever the bytes.
        val bytes = "abc".toByteArray(Charsets.UTF_8)
        listOf<String?>(null, "", "   ").forEach { droppedPin ->
            val result = PluginScriptPin.verifyUpdate(bytes, droppedPin, abcPin)
            assertTrue("$droppedPin", result is PluginScriptPin.Result.Reject)
            assertFalse(PluginScriptPin.isAcceptedUpdate(bytes, droppedPin, abcPin))
        }
        // Even bytes matching the old pin do not rescue a dropped pin:
        // the manifest no longer vouches for what it serves.
        assertTrue(
            PluginScriptPin.verifyUpdate(bytes, null, abcPin)
                is PluginScriptPin.Result.Reject
        )
    }

    @Test
    fun updateKeepingPinFollowsPlainVerify() {
        val bytes = "abc".toByteArray(Charsets.UTF_8)
        // New version, new pin, matching bytes: accepted.
        assertEquals(
            PluginScriptPin.Result.Match,
            PluginScriptPin.verifyUpdate(bytes, abcPin, abcPin),
        )
        // Pin present but bytes changed under it: rejected as before.
        assertTrue(
            PluginScriptPin.verifyUpdate("abd".toByteArray(Charsets.UTF_8), abcPin, abcPin)
                is PluginScriptPin.Result.Reject
        )
        // Malformed replacement pin fails closed, continuity or not.
        assertTrue(
            PluginScriptPin.verifyUpdate(bytes, "xyz", abcPin)
                is PluginScriptPin.Result.Reject
        )
    }

    @Test
    fun updateOfNeverPinnedInstallKeepsLegacyRule() {
        // Today's unpinned repositories: no installed pin, no manifest
        // pin, still accepted — continuity changes nothing for them.
        val bytes = "abc".toByteArray(Charsets.UTF_8)
        listOf<String?>(null, "", "   ").forEach { installedPin ->
            assertEquals(
                PluginScriptPin.Result.NoPin,
                PluginScriptPin.verifyUpdate(bytes, null, installedPin),
            )
            assertTrue(PluginScriptPin.isAcceptedUpdate(bytes, null, installedPin))
        }
        // First pin arriving on an update is enforced immediately.
        assertEquals(
            PluginScriptPin.Result.Match,
            PluginScriptPin.verifyUpdate(bytes, abcPin, null),
        )
        assertTrue(
            PluginScriptPin.verifyUpdate("abd".toByteArray(Charsets.UTF_8), abcPin, null)
                is PluginScriptPin.Result.Reject
        )
    }

    @Test
    fun manifestPinFieldDecodesAndDefaultsNull() {
        val json = Json { ignoreUnknownKeys = true }
        val withPin = json.decodeFromString<JsRepoManifest>(
            """{"name":"r","scrapers":[{"id":"a","name":"A","filename":"a.js","sha256":"$abcPin"}]}"""
        )
        assertEquals(abcPin, withPin.scrapers[0].sha256)
        // The pin travels into the install manifest used by single install.
        assertEquals(abcPin, withPin.scrapers[0].toPluginManifest("https://example.com/manifest.json").sha256)

        val withoutPin = json.decodeFromString<JsRepoManifest>(
            """{"name":"r","scrapers":[{"id":"a","name":"A","filename":"a.js"}]}"""
        )
        assertNull(withoutPin.scrapers[0].sha256)
    }
}
