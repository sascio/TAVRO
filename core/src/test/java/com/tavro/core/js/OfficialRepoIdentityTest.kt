package com.tavro.core.js

import com.tavro.core.registry.PluginRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the shared-community official repository identity (parity doc D2):
 * TAVRO renamed the Euthopiar const but must keep the exact manifest URL,
 * the case-insensitive repo predicate, and an empty default plugin set.
 */
class OfficialRepoIdentityTest {

    @Test
    fun officialRepoUrlIsPinnedByteForByte() {
        assertEquals(
            "https://raw.githubusercontent.com/TheARCreactorGUY/Plugins/main/manifest.json",
            OFFICIAL_TAVRO_REPO_URL,
        )
    }

    @Test
    fun officialRepoPredicateMatchesCaseInsensitivelyAndRejectsOthers() {
        assertTrue(isOfficialTavroRepo(OFFICIAL_TAVRO_REPO_URL))
        assertTrue(
            isOfficialTavroRepo(
                "https://raw.githubusercontent.com/thearcreactorguy/Plugins/main/manifest.json",
            ),
        )
        assertTrue(
            isOfficialTavroRepo(
                "  HTTPS://Raw.githubusercontent.com/TheARCreactorGUY/plugins/main/manifest.json  ",
            ),
        )
        assertFalse(isOfficialTavroRepo("https://evil.example/manifest.json"))
        assertFalse(
            isOfficialTavroRepo(
                "https://github.com/someone/Plugins/main/manifest.json",
            ),
        )
    }

    @Test
    fun defaultPluginSetIsEmpty() {
        assertTrue(PluginRegistry.defaultPlugins().isEmpty())
    }
}
