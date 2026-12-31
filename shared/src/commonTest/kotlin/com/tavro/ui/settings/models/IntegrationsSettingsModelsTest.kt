// Expert DF round27 (sascio): presence-only integrations seam pins.
// Compile UNVERIFIED.
package com.tavro.ui.settings.models

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IntegrationsSettingsModelsTest {

    @Test
    fun defaultsMirrorViewModelInitialState() {
        val state = IntegrationsPageState()
        assertFalse(state.debridEnabled)
        assertEquals(DebridProvider.REAL_DEBRID, state.activeDebridProvider)
        assertFalse(state.hasActiveDebridKey)
        assertFalse(state.simklConnected)
        assertFalse(state.traktConnected)
        assertFalse(state.hasGeminiKey)
        assertTrue(state.traktSyncWatchlist)
        assertTrue(state.simklSyncHistory)
        assertFalse(state.traktScrobbleEnabled)
    }

    @Test
    fun providerFromIdFallsBackToRealDebrid() {
        assertEquals(DebridProvider.ALL_DEBRID, DebridProvider.fromId("alldebrid"))
        assertEquals(DebridProvider.TOR_BOX, DebridProvider.fromId("torbox"))
        assertEquals(DebridProvider.REAL_DEBRID, DebridProvider.fromId("realdebrid"))
        assertEquals(DebridProvider.REAL_DEBRID, DebridProvider.fromId(""))
        assertEquals(DebridProvider.REAL_DEBRID, DebridProvider.fromId(null))
        assertEquals(DebridProvider.REAL_DEBRID, DebridProvider.fromId("unknown"))
    }

    @Test
    fun keyPresenceIsPerProvider() {
        val state = IntegrationsPageState(
            activeDebridProvider = DebridProvider.TOR_BOX,
            hasRealDebridKey = true,
        )
        assertTrue(state.hasKeyFor(DebridProvider.REAL_DEBRID))
        assertFalse(state.hasKeyFor(DebridProvider.ALL_DEBRID))
        assertFalse(state.hasActiveDebridKey)
        assertTrue(state.copy(hasTorBoxKey = true).hasActiveDebridKey)
    }

    @Test
    fun subtitlesNeverShowKeyMaterial() {
        assertEquals("Configured", integrationsKeyRowSubtitle(true))
        assertEquals("Not configured", integrationsKeyRowSubtitle(false))
        assertEquals(
            "Bring your free Google AI Studio key (stored on-device only)",
            geminiKeyRowSubtitle(IntegrationsPageState()),
        )
        assertEquals(
            "Configured",
            geminiKeyRowSubtitle(IntegrationsPageState(hasGeminiKey = true)),
        )
        assertEquals(
            "Configured \u00b7 Gemini Flash",
            geminiKeyRowSubtitle(
                IntegrationsPageState(hasGeminiKey = true, geminiModelLabel = "Gemini Flash"),
            ),
        )
    }

    @Test
    fun relativeSyncTimeUsesInjectedClock() {
        val now = 10_000_000L
        assertEquals("just now", formatRelativeSyncTime(now, now))
        assertEquals("1 min ago", formatRelativeSyncTime(now - 60_000L, now))
        assertEquals("5 mins ago", formatRelativeSyncTime(now - 5 * 60_000L, now))
        assertEquals("1 hr ago", formatRelativeSyncTime(now - 60 * 60_000L, now))
        assertEquals("3 hrs ago", formatRelativeSyncTime(now - 3 * 60 * 60_000L, now))
        // Future timestamps clamp like PR77 coerceAtLeast(0).
        assertEquals("just now", formatRelativeSyncTime(now + 60_000L, now))
    }

    @Test
    fun telemetryBranchesMatchPr77() {
        val now = 10_000_000L
        assertTrue(simklSyncTelemetry(IntegrationsPageState(), now).startsWith("Automatic"))
        assertTrue(traktSyncTelemetry(IntegrationsPageState(), now).startsWith("Automatic"))
        val syncing = IntegrationsPageState(
            simklConnected = true, isSimklSyncing = true, simklStatusMessage = "Working",
            traktConnected = true, isTraktSyncing = true,
        )
        assertEquals("Working", simklSyncTelemetry(syncing, now))
        assertTrue(traktSyncTelemetry(syncing, now).startsWith("Syncing"))
        val synced = IntegrationsPageState(
            simklConnected = true, simklLastSyncTimestamp = now - 120_000L,
            traktConnected = true, traktLastSyncTimestamp = now - 120_000L,
        )
        assertTrue(simklSyncTelemetry(synced, now).contains("Last synced 2 mins ago"))
        assertTrue(traktSyncTelemetry(synced, now).contains("Last synced 2 mins ago"))
        val linked = IntegrationsPageState(simklConnected = true, traktConnected = true)
        assertTrue(simklSyncTelemetry(linked, now).startsWith("Account linked"))
        assertTrue(traktSyncTelemetry(linked, now).startsWith("Ready to sync"))
    }

    @Test
    fun defaultActionsAreNoOps() {
        val actions = IntegrationsPageActions()
        actions.setDebridEnabled(true)
        actions.setActiveDebridProvider(DebridProvider.TOR_BOX)
        actions.requestEditDebridKey(DebridProvider.REAL_DEBRID)
        actions.requestConnectTrakt()
        actions.requestConnectSimkl()
        actions.disconnectTrakt()
        actions.disconnectSimkl()
        actions.requestManageGeminiKey()
    }
}
