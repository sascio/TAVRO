package com.tavro.core.js

import com.tavro.core.model.StreamContainer
import com.tavro.core.platform.sha256Digest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PluginModelsCommonTest {

    private fun hex(bytes: ByteArray): String {
        val digits = "0123456789abcdef"
        return buildString {
            for (byte in bytes) {
                val value = byte.toInt() and 0xFF
                append(digits[value shr 4])
                append(digits[value and 0x0F])
            }
        }
    }

    @Test
    fun sha256KnownAnswerVectors() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            hex(sha256Digest(ByteArray(0)))
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            hex(sha256Digest("abc".encodeToByteArray()))
        )
        // Padding boundaries and multi-block.
        assertEquals(
            "9f4390f8d30c2dd92ec9f095b65e2b9ae9b0a925a5258e241c9f1e910f734318",
            hex(sha256Digest("a".repeat(55).encodeToByteArray()))
        )
        assertEquals(
            "b35439a4ac6f0948b6d6f9e3c6af0f5f590ce20f1bde7090ef7970686ec6738a",
            hex(sha256Digest("a".repeat(56).encodeToByteArray()))
        )
        assertEquals(
            "41edece42d63e8d9bf515a9ba6932e1c20cbc9f5a5d134645adb5db1b9737ea3",
            hex(sha256Digest("a".repeat(1000).encodeToByteArray()))
        )
        assertEquals(
            "50bc4c7bbe04a0b251ce3b16e30af28791450ab4b87d5d59ddddf920175e01d8",
            hex(sha256Digest("héllo 🇮🇳".encodeToByteArray()))
        )
    }

    @Test
    fun canonicalRepoIdMatchesMessageDigestEra() {
        // First 16 bytes of SHA-256(url), hex — same id the Android
        // MessageDigest implementation produced, so installed-repo
        // identity does not change with the move.
        assertEquals(
            "repo_44e4a6b477eb93e6b22f4eef121f7971",
            computeCanonicalRepoId("https://repo.example.com/manifest.json")
        )
        assertEquals("local", computeCanonicalRepoId("local"))
        assertEquals("local", computeCanonicalRepoId("  "))
        assertEquals(
            computeCanonicalRepoId("https://repo.example.com/manifest.json"),
            computeCanonicalRepoId("  https://repo.example.com/manifest.json  ")
        )
    }

    @Test
    fun versionAndCodeValidation() {
        assertTrue(isPluginVersionNewer("1.2.3", "1.2.4"))
        assertTrue(isPluginVersionNewer("v1.2", "1.3.0"))
        assertTrue(isPluginVersionNewer("2.0.0-beta", "2.0.0"))
        assertFalse(isPluginVersionNewer("1.2.3", "1.2.3"))
        assertFalse(isPluginVersionNewer("1.2.3", ""))
        assertTrue(isValidJsPluginCode("function getStreams() {}"))
        assertFalse(isValidJsPluginCode("  <!DOCTYPE html><html>"))
        assertFalse(isValidJsPluginCode("   "))
    }

    @Test
    fun manifestMappingCarriesNoCredit() {
        val scraper = PluginScraper(
            id = "demo", repositoryUrl = "https://repo.example.com/manifest.json",
            name = "Demo", filename = "demo.js"
        )
        assertEquals("", scraper.toPluginManifest().author)
        val meta = JsScraperMeta(id = "demo", name = "Demo", filename = "demo.js")
        val manifest = meta.toPluginManifest("https://repo.example.com/manifest.json")
        assertEquals("", manifest.author)
        assertEquals("https://repo.example.com/demo.js", manifest.downloadUrl)
    }

    @Test
    fun supportsTypeAndContainerInference() {
        val anime = PluginScraper(id = "x", name = "X", supportedTypes = listOf("anime"))
        assertTrue(anime.supportsType("anime"))
        assertFalse(anime.supportsType("tv"))
        // The widening runs the other way: a tv/movie scraper serves anime.
        val tv = PluginScraper(id = "y", name = "Y", supportedTypes = listOf("series"))
        assertTrue(tv.supportsType("anime"))
        val result = PluginRuntimeResult(title = "T", url = "https://cdn.example/live.m3u8")
        assertEquals(StreamContainer.HLS, result.inferContainer())
        assertTrue(result.toStreamSource().isM3u8)
        assertEquals("123", pluginContentId("tmdb:123", season = 1, episode = 2).substringBefore(":"))
    }
}
