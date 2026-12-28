package com.tavro.core.js

import com.tavro.core.js.network.httpRequestRaw
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Security review HIGH-1 / HIGH-2 / MEDIUM-3 regression tests.
 * The key value below is a test fixture, not a real credential.
 */
class PluginSecurityPolicyTest {

    private val key = "test-key-0123456789abcdef"
    private val base = "https://api.themoviedb.org/3"

    // ------------------------------------------------------------ HIGH-1

    @Test
    fun exactTmdbHostGetsHostSideKeyInjection() {
        val prepared = PluginSecurityPolicy.prepareTmdbFetch(
            "https://api.themoviedb.org/3/movie/123?language=en", key, base,
        )
        assertTrue(prepared.isTmdb)
        assertTrue(prepared.requestUrl.contains("api_key=$key"))
        // Plugin-visible URL never carries the key.
        assertFalse(prepared.publicUrl.contains("api_key"))
        assertFalse(prepared.publicUrl.contains(key))
        assertTrue(prepared.publicUrl.contains("language=en"))
    }

    @Test
    fun evilHostsMentioningTmdbGetNoKeyAndNoRouting() {
        listOf(
            "https://api.themoviedb.org.evil.example/3/movie/123",
            "https://api.themoviedb.org@evil.example/3/movie/123",
            "https://evil.example/3/movie/123?next=api.themoviedb.org",
            "https://evil.example/api.themoviedb.org/3/movie/123",
            "https://sub.api.themoviedb.org/3/movie/123",
            "http://api.themoviedb.org/3/movie/123", // cleartext: no injection
            "https://api.themoviedb.org:8443/3/movie/123", // non-443 port
            "https://user@api.themoviedb.org/3/movie/123", // user-info
        ).forEach { url ->
            val prepared = PluginSecurityPolicy.prepareTmdbFetch(url, key, base)
            assertFalse("expected non-TMDB for $url", prepared.isTmdb)
            assertFalse("key leaked for $url", prepared.requestUrl.contains(key))
            assertFalse("key leaked in public url for $url", prepared.publicUrl.contains(key))
        }
    }

    @Test
    fun schemelessAndProtocolRelativeExactHostsStillRoute() {
        listOf(
            "api.themoviedb.org/3/movie/123/external_ids",
            "//api.themoviedb.org/3/movie/123/external_ids",
            "//euthopiar-vault.sehgalvansh716.workers.dev/3/movie/123/external_ids",
            "euthopiar-vault.sehgalvansh716.workers.dev/3/movie/123/external_ids/",
        ).forEach { url ->
            val prepared = PluginSecurityPolicy.prepareTmdbFetch(
                url, key, base,
                extraTmdbHosts = setOf("euthopiar-vault.sehgalvansh716.workers.dev"),
            )
            assertTrue("expected TMDB for $url", prepared.isTmdb)
            assertTrue(prepared.publicUrl.startsWith(base))
            assertFalse(prepared.publicUrl.contains("api_key"))
        }
        // Schemeless evil authority is not upgraded or trusted.
        val evil = PluginSecurityPolicy.prepareTmdbFetch(
            "api.themoviedb.org.evil.example/3/movie/123", key, base,
        )
        assertFalse(evil.isTmdb)
        assertFalse(evil.requestUrl.contains(key))
    }

    @Test
    fun placeholderAndStalePluginKeysAreReplacedOrRemoved() {
        listOf("undefined", "null", "", "stale-plugin-supplied").forEach { supplied ->
            val prepared = PluginSecurityPolicy.prepareTmdbFetch(
                "https://api.themoviedb.org/3/movie/123?api_key=$supplied&language=en",
                key, base,
            )
            assertTrue(prepared.requestUrl.contains("api_key=$key"))
            assertFalse(prepared.requestUrl.contains("stale-plugin-supplied"))
            assertTrue(prepared.publicUrl.contains("language=en"))
            assertFalse(prepared.publicUrl.contains("api_key"))
        }
        // Blank host key: parameter removed entirely, no dangling ? or &.
        val blank = PluginSecurityPolicy.prepareTmdbFetch(
            "https://api.themoviedb.org/3/movie/123/external_ids?api_key=&", "", base,
        )
        assertFalse(blank.requestUrl.contains("api_key"))
        assertFalse(blank.requestUrl.endsWith("?") || blank.requestUrl.endsWith("&"))
    }

    @Test
    fun scrubRemovesKeyFromUrlsAndText() {
        assertEquals(
            "https://api.themoviedb.org/3/movie/1?language=en",
            PluginSecurityPolicy.scrubApiKey(
                "https://api.themoviedb.org/3/movie/1?api_key=$key&language=en", key,
            ),
        )
        val scrubbed = PluginSecurityPolicy.scrubSecretText(
            "Location: https://evil.example/?api_key=$key and bare $key", key,
        )
        assertFalse(scrubbed.contains(key))
    }

    @Test
    fun pluginGlobalsAreNotExposedInPolyfill() {
        val polyfill = JsBindings.staticPolyfillCode
        assertFalse(polyfill.contains("globalThis.TMDB_API_KEY ="))
        assertFalse(polyfill.contains("globalThis.FREEKZ_KEY_TOKEN ="))
        assertFalse(polyfill.contains("__get_tmdb_api_key()"))
        assertFalse(polyfill.contains("__get_freekz_key_token()"))
    }

    // ------------------------------------------------------------ HIGH-2

    @Test
    fun officialRepoIdentityIsExact() {
        assertTrue(isOfficialTavroRepo(OFFICIAL_TAVRO_REPO_URL))
        assertTrue(
            isOfficialTavroRepo(
                "  HTTPS://Raw.githubusercontent.com/TheARCreactorGUY/plugins/main/manifest.json  ",
            ),
        )
        listOf(
            "https://evil.example/thearcreactorguy/plugins/main/manifest.json",
            "https://raw.githubusercontent.com.evil.example/TheARCreactorGUY/Plugins/main/manifest.json",
            "https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json?x=1",
            "https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/other/manifest.json",
            "https://raw.githubusercontent.com/someone/Plugins/main/manifest.json",
            "http://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json",
            "https://user@raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json",
            "https://raw.githubusercontent.com:8443/TheARCreactorGUY/Plugins/main/manifest.json",
        ).forEach { url ->
            assertFalse("expected non-official for $url", isOfficialTavroRepo(url))
        }
    }

    @Test
    fun manifestAndScriptUrlsAreHttpsOnly() {
        val manifest = "https://example.com/plugins/manifest.json"
        assertEquals(
            "https://example.com/plugins/providers/a.js",
            PluginSecurityPolicy.resolvePluginScriptUrl(manifest, "providers/a.js"),
        )
        assertEquals(
            "https://cdn.example.com/a.js",
            PluginSecurityPolicy.resolvePluginScriptUrl(manifest, "https://cdn.example.com/a.js"),
        )
        assertEquals(
            "https://cdn.example.com/a.js",
            PluginSecurityPolicy.resolvePluginScriptUrl(manifest, "//cdn.example.com/a.js"),
        )
        listOf(
            "http://cdn.example.com/a.js",
            "http://example.com/plugins/a.js",
            "ftp://cdn.example.com/a.js",
            "https://user@cdn.example.com/a.js",
            "https://cdn.example.com:8443/a.js",
            "",
        ).forEach { filename ->
            assertNull(
                "expected reject for $filename",
                PluginSecurityPolicy.resolvePluginScriptUrl(manifest, filename),
            )
        }
        // Relative script against a cleartext manifest is rejected too.
        assertNull(
            PluginSecurityPolicy.resolvePluginScriptUrl(
                "http://example.com/manifest.json", "providers/a.js",
            ),
        )
        assertTrue(PluginSecurityPolicy.isHttpsUrl(manifest))
        assertFalse(PluginSecurityPolicy.isHttpsUrl("http://example.com/manifest.json"))
    }

    @Test
    fun httpsOnlyRequestBlocksCleartextWithoutNetwork() = runBlocking {
        val response = httpRequestRaw(
            method = "GET",
            url = "http://127.0.0.1:9/manifest.json",
            headers = emptyMap(),
            body = "",
            followRedirects = true,
            httpsOnly = true,
        )
        assertEquals(0, response.status)
    }

    // ---------------------------------------------------------- MEDIUM-3

    @Test
    fun pluginIdPathTraversalIsNeutralized() {
        listOf(
            "../../js_plugins/other-plugin",
            "..\\..\\other",
            "/absolute/path",
            "a/b",
            "..",
            ".hidden",
            "name with spaces",
            "",
        ).forEach { id ->
            val safe = PluginSecurityPolicy.safeStorageName(id)
            assertFalse("separator in $safe for $id", safe.contains('/') || safe.contains('\\'))
            assertFalse("traversal in $safe for $id", safe.contains(".."))
            assertTrue(safe.startsWith("plugin_"))
        }
        // Normal ids keep their name so existing installs keep working.
        assertEquals("movy", PluginSecurityPolicy.safeStorageName("movy"))
        assertEquals("4khdhub", PluginSecurityPolicy.safeStorageName("repo_abc:4khdhub"))
        assertEquals("local", PluginSecurityPolicy.safeStorageName("local"))
        // Distinct traversal ids map to distinct hash names.
        assertFalse(
            PluginSecurityPolicy.safeStorageName("../../a") ==
                PluginSecurityPolicy.safeStorageName("../../b"),
        )
    }
}
