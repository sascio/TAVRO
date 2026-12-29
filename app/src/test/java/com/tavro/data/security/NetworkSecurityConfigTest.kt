package com.tavro.data.security

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Cleartext policy contract: the base stays open (HTTP-only plugin
 * streams/subtitles/artwork are a product decision for the owner), while
 * hosts the app itself always contacts over HTTPS — own backends and
 * credential-bearing APIs — refuse cleartext at the platform level.
 * Parses the real manifest + network-security-config from the source tree.
 */
class NetworkSecurityConfigTest {

    private fun sourceFile(relative: String): File {
        val candidates = listOf(
            File("src/main/$relative"),       // working dir = app module
            File("app/src/main/$relative"),   // working dir = repo root
            File("../app/src/main/$relative"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: throw AssertionError("cannot locate src/main/$relative (tried ${candidates.map { it.path }})")
    }

    private fun parse(file: File): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement

    /** domain text -> (cleartextTrafficPermitted, includeSubdomains) */
    private fun domainPolicies(root: Element): Map<String, Pair<String, String>> {
        val out = mutableMapOf<String, Pair<String, String>>()
        val configs = root.getElementsByTagName("domain-config")
        for (i in 0 until configs.length) {
            val config = configs.item(i) as Element
            val permitted = config.getAttribute("cleartextTrafficPermitted")
            val domains = config.getElementsByTagName("domain")
            for (j in 0 until domains.length) {
                val domain = domains.item(j) as Element
                out[domain.textContent.trim()] =
                    permitted to domain.getAttribute("includeSubdomains")
            }
        }
        return out
    }

    private val cleartextForbiddenHosts = setOf(
        "api.themoviedb.org",
        "image.tmdb.org",
        "euthopiar-vault.sehgalvansh716.workers.dev",
        "euthopiar-gifts.sehgalvansh716.workers.dev",
        "api.github.com",
        "github.com",
        "raw.githubusercontent.com",
        "sascio.github.io",
        "api.trakt.tv",
        "trakt.tv",
        "api.simkl.com",
        "simkl.com",
        "graphql.anilist.co",
        "anilist.co",
        "api.real-debrid.com",
        "api.alldebrid.com",
        "api.torbox.app",
        "generativelanguage.googleapis.com",
        "api.subdl.com",
        "rest.opensubtitles.org",
    )

    @Test
    fun baseCleartextStaysOpen_pendingOwnerDecision() {
        val root = parse(sourceFile("res/xml/network_security_config.xml"))
        val base = root.getElementsByTagName("base-config").item(0) as Element
        assertEquals("true", base.getAttribute("cleartextTrafficPermitted"))
    }

    @Test
    fun ownAndCredentialHosts_refuseCleartext() {
        val root = parse(sourceFile("res/xml/network_security_config.xml"))
        val policies = domainPolicies(root)
        for (host in cleartextForbiddenHosts) {
            assertEquals(
                "$host must refuse cleartext without subdomain spillover",
                "false" to "false",
                policies[host],
            )
        }
        // Project host is build-configured; the whole supabase.co tree is
        // HTTPS-only by construction (client rejects a non-HTTPS base).
        assertEquals("false" to "true", policies["supabase.co"])
    }

    @Test
    fun loopbackNames_keepCleartextException() {
        val root = parse(sourceFile("res/xml/network_security_config.xml"))
        val policies = domainPolicies(root)
        assertEquals("true" to "false", policies["127.0.0.1"])
        assertEquals("true" to "false", policies["localhost"])
    }

    @Test
    fun noBroadWildcardDomains() {
        val root = parse(sourceFile("res/xml/network_security_config.xml"))
        val policies = domainPolicies(root)
        // Only supabase.co may cover subdomains; a broad entry such as
        // workers.dev or github.io would silently close plugin territory.
        val subdomainEntries = policies.filterValues { it.second == "true" }.keys
        assertEquals(setOf("supabase.co"), subdomainEntries)
    }

    @Test
    fun manifest_wiresConfigAndKeepsCleartextAttribute() {
        val manifest = sourceFile("AndroidManifest.xml").readText()
        assertTrue(manifest.contains("android:networkSecurityConfig=\"@xml/network_security_config\""))
        assertTrue(manifest.contains("android:usesCleartextTraffic=\"true\""))
    }
}
