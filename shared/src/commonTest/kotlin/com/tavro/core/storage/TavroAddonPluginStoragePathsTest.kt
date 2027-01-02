// CA round19: verbatim move from :core commonTest @ab0f8ce.
package com.tavro.core.storage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Pins the addon/plugin on-disk layout exactly where the Android
 * owners already put it, relative to the platform files directory.
 * If any string here changes, existing installs lose addons, plugins
 * or repositories on upgrade — that is the failure this test exists
 * to make loud. Decode behaviour and id sanitisation are pinned by
 * their own queues, not here.
 */
class TavroAddonPluginStoragePathsTest {

    @Test
    fun fixedPathsArePinnedAndTreesAreSeparate() {
        assertEquals("addons/addons.json", TavroAddonPluginStoragePaths.ADDONS_RELATIVE_PATH)
        assertEquals("plugins/scrapers.json", TavroAddonPluginStoragePaths.SCRAPERS_RELATIVE_PATH)
        assertEquals(
            "plugins/repositories.json",
            TavroAddonPluginStoragePaths.REPOSITORIES_RELATIVE_PATH,
        )
        assertEquals(
            "js_plugins/scrapers.json",
            TavroAddonPluginStoragePaths.LEGACY_SCRAPERS_RELATIVE_PATH,
        )
        assertEquals(
            "js_plugins/repositories.json",
            TavroAddonPluginStoragePaths.LEGACY_REPOSITORIES_RELATIVE_PATH,
        )
        assertEquals(5, TavroAddonPluginStoragePaths.allFixedRelativePaths.size)
        assertEquals(
            5,
            TavroAddonPluginStoragePaths.allFixedRelativePaths.distinct().size,
        )
        // Separate roots: backup exclusion of the plugin tree must
        // never take the addon tree with it, and neither nests in
        // the other or in the legacy tree.
        assertEquals("addons", TavroAddonPluginStoragePaths.ADDONS_DIR)
        assertEquals("plugins", TavroAddonPluginStoragePaths.PLUGINS_DIR)
        assertEquals("js_plugins", TavroAddonPluginStoragePaths.LEGACY_PLUGINS_DIR)
    }

    @Test
    fun underJoinsBaseExactly() {
        assertEquals(
            "/data/user/0/app/files/addons/addons.json",
            TavroAddonPluginStoragePaths.under(
                "/data/user/0/app/files",
                TavroAddonPluginStoragePaths.ADDONS_RELATIVE_PATH,
            ),
        )
        assertEquals(
            "/data/user/0/app/files/plugins/scrapers.json",
            TavroAddonPluginStoragePaths.under(
                "/data/user/0/app/files/",
                TavroAddonPluginStoragePaths.SCRAPERS_RELATIVE_PATH,
            ),
        )
        assertFailsWith<IllegalArgumentException> {
            TavroAddonPluginStoragePaths.under(
                "",
                TavroAddonPluginStoragePaths.ADDONS_RELATIVE_PATH,
            )
        }
        assertFailsWith<IllegalArgumentException> {
            TavroAddonPluginStoragePaths.under("/data/user/0/app/files", "../addons.json")
        }
    }

    @Test
    fun repoAndScriptPathsArePinned() {
        assertEquals(
            "plugins/repo_0123456789abcdef0123456789abcdef",
            TavroAddonPluginStoragePaths.repoDirRelativePath(
                "repo_0123456789abcdef0123456789abcdef",
            ),
        )
        assertEquals(
            "plugins/local",
            TavroAddonPluginStoragePaths.repoDirRelativePath(
                TavroAddonPluginStoragePaths.LOCAL_REPO_ID,
            ),
        )
        assertEquals(
            "plugins/repo_abc/example-provider.js",
            TavroAddonPluginStoragePaths.scriptRelativePath("repo_abc", "example-provider"),
        )
        // Namespace is stripped at the first colon, nothing else moves.
        assertEquals(
            "plugins/repo_abc/Example.Provider.js",
            TavroAddonPluginStoragePaths.scriptRelativePath("repo_abc", "repo_abc:Example.Provider"),
        )
        assertEquals(
            "js_plugins/example-provider.js",
            TavroAddonPluginStoragePaths.legacyScriptRelativePath("repo_abc:example-provider"),
        )
    }

    @Test
    fun storageKeyShapeIsPinnedVerbatim() {
        assertEquals(
            "repo_abc:example-provider",
            TavroAddonPluginStoragePaths.storageKey("repo_abc", "example-provider"),
        )
        assertEquals(
            "local:example-provider",
            TavroAddonPluginStoragePaths.storageKey("", "example-provider"),
        )
        assertEquals(
            "repo_abc:example-provider",
            TavroAddonPluginStoragePaths.storageKey("repo_abc", "other:example-provider"),
        )
        // No trimming or case folding today; pin it, do not improve it here.
        assertEquals("Example", TavroAddonPluginStoragePaths.cleanPluginId("repo:Example"))
        assertEquals("plain", TavroAddonPluginStoragePaths.cleanPluginId("plain"))
    }

    @Test
    fun scriptResolutionPrecedenceIsPinned() {
        val namespaced = "plugins/repo_abc/example.js"
        val legacy = "js_plugins/example.js"
        assertEquals(
            namespaced,
            TavroAddonPluginStoragePaths.resolveScriptRelativePath(
                "repo_abc", "example", namespacedExists = true, legacyExists = true,
            ),
        )
        assertEquals(
            namespaced,
            TavroAddonPluginStoragePaths.resolveScriptRelativePath(
                "repo_abc", "example", namespacedExists = true, legacyExists = false,
            ),
        )
        // Only legacy exists: resolution returns the legacy file, so
        // a write through it stays legacy. Deliberate pin, see the
        // contract doc — flipping it is its own change.
        assertEquals(
            legacy,
            TavroAddonPluginStoragePaths.resolveScriptRelativePath(
                "repo_abc", "example", namespacedExists = false, legacyExists = true,
            ),
        )
        assertEquals(
            namespaced,
            TavroAddonPluginStoragePaths.resolveScriptRelativePath(
                "repo_abc", "example", namespacedExists = false, legacyExists = false,
            ),
        )
    }

    @Test
    fun legacyMetadataMigrationRuleIsPinned() {
        assertTrue(
            TavroAddonPluginStoragePaths.shouldMigrateLegacyMetadata(
                currentExists = false, legacyExists = true,
            ),
        )
        assertFalse(
            TavroAddonPluginStoragePaths.shouldMigrateLegacyMetadata(
                currentExists = true, legacyExists = true,
            ),
        )
        assertFalse(
            TavroAddonPluginStoragePaths.shouldMigrateLegacyMetadata(
                currentExists = false, legacyExists = false,
            ),
        )
        assertFalse(
            TavroAddonPluginStoragePaths.shouldMigrateLegacyMetadata(
                currentExists = true, legacyExists = false,
            ),
        )
    }

    @Test
    fun unsafeSegmentsAreRefused() {
        val unsafeRepoIds = listOf("", " ", ".", "..", "../evil", "a/b", "a\\b", "a:b", " repo")
        unsafeRepoIds.forEach { repoId ->
            assertFailsWith<IllegalArgumentException> {
                TavroAddonPluginStoragePaths.repoDirRelativePath(repoId)
            }
        }
        val unsafePluginIds = listOf("", "repo:", "../evil", "repo:../evil", "a/b", "a:b:c")
        unsafePluginIds.forEach { pluginId ->
            assertFailsWith<IllegalArgumentException> {
                TavroAddonPluginStoragePaths.scriptRelativePath("repo_abc", pluginId)
            }
        }
    }

    @Test
    fun tempSiblingAndWriteAsymmetryArePinned() {
        assertEquals(
            "plugins/scrapers.json.tmp",
            TavroAddonPluginStoragePaths.tempSiblingRelativePath(
                TavroAddonPluginStoragePaths.SCRAPERS_RELATIVE_PATH,
            ),
        )
        assertEquals(
            "plugins/repo_abc/example.js.tmp",
            TavroAddonPluginStoragePaths.tempSiblingRelativePath(
                TavroAddonPluginStoragePaths.scriptRelativePath("repo_abc", "example"),
            ),
        )
        assertTrue(TavroAddonPluginStoragePaths.PLUGIN_WRITE_IS_ATOMIC)
        assertFalse(TavroAddonPluginStoragePaths.ADDON_WRITE_IS_ATOMIC)
    }
}
