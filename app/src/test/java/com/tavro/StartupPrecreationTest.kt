package com.tavro

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the startup pre-creation contract from docs/STARTUP_PERF.md #9:
 * JsPluginStorage and AddonRepository must not be constructed synchronously
 * on the main thread in TavroApp.onCreate (their initialize() launches on IO
 * create them via getInstance first), while HeadlessWebResolver must stay
 * pre-created because the JS plugin host function __host_browser_resolve
 * has no Context and reaches it only via getInstanceOrNull().
 */
class StartupPrecreationTest {

    private fun tavroAppSource(): String {
        val candidates = listOf(
            File("src/main/java/com/tavro/TavroApp.kt"),      // working dir = app module
            File("app/src/main/java/com/tavro/TavroApp.kt"),  // working dir = repo root
            File("../app/src/main/java/com/tavro/TavroApp.kt"),
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: throw AssertionError("cannot locate TavroApp.kt (tried ${candidates.map { it.path }})")
        return file.readText()
    }

    @Test
    fun pluginStorageAndAddonRepositoryAreNotPreCreatedOnMainThread() {
        val source = tavroAppSource()
        assertFalse(
            "JsPluginStorage must not be pre-created synchronously in onCreate",
            source.contains("JsPluginStorage.getInstance(this)\n"),
        )
        assertFalse(
            "AddonRepository must not be pre-created synchronously in onCreate",
            source.contains("AddonRepository.getInstance(this)\n"),
        )
    }

    @Test
    fun initializeLaunchesStillCreateInstancesOffMainThread() {
        val source = tavroAppSource()
        assertTrue(source.contains("JsPluginStorage.getInstance(this@TavroApp).initialize()"))
        assertTrue(source.contains("AddonRepository.getInstance(this@TavroApp).initialize()"))
    }

    @Test
    fun officialVaultBootstrapStaysSynchronousInOnCreate() {
        // Deferring registration past first frame was audited and rejected
        // (docs/STARTUP_PERF.md #3): home header / navbar collect
        // SupporterVaultRegistry.bridge.vaultRevision and resolve cached
        // vault files at first composition, so a late registration would
        // leave them bound to the FOSS bridge's flow and bundled fallback.
        val source = tavroAppSource()
        assertTrue(
            "OfficialVaultBootstrap registration is load-bearing before first frame",
            source.contains("OfficialVaultBootstrap.registerIfPresent(this)"),
        )
    }

    @Test
    fun aniListSharedClientIsNotBuiltOnMainThread() {
        // Reading DohDns.metadataClient in onCreate builds the shared
        // OkHttp client synchronously on the main thread; the provider
        // form defers construction to the first AniList call on IO
        // (docs/STARTUP_PERF.md #5).
        val source = tavroAppSource()
        assertFalse(
            "AniList shared client must not be built synchronously in onCreate",
            source.contains("setSharedClient(DohDns.metadataClient)"),
        )
        assertTrue(source.contains("setSharedClientProvider { DohDns.metadataClient }"))
    }

    @Test
    fun fontRestoreStaysSynchronousInOnCreate() {
        // Deferring font restore was audited and rejected
        // (docs/STARTUP_PERF.md #2): TavroTheme re-reads/re-applies the
        // sync typography state at first composition, so deferring only
        // onCreate saves nothing, and deferring both flashes the default
        // font/text scale before swapping to the user's. The duplicate
        // work is deduped inside AppFontManager instead.
        val source = tavroAppSource()
        assertTrue(
            "AppFontManager.restoreSync is load-bearing before first frame",
            source.contains("AppFontManager.restoreSync(this)"),
        )
        assertTrue(source.contains("STARTUP_FONT_RESTORE"))
    }

    @Test
    fun headlessWebResolverStaysPreCreatedForPluginHostFunction() {
        val source = tavroAppSource()
        assertTrue(
            "HeadlessWebResolver pre-creation is load-bearing for __host_browser_resolve",
            source.contains("HeadlessWebResolver.getInstance(this)"),
        )
    }
}
