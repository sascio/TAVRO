package com.tavro.ui.tv

import com.tavro.data.tv.TvConnectionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TvCompanionPanelModelsTest {

    @Test
    fun remoteShowsWhenConnectedWithTv() {
        assertEquals(
            TvCompanionView.REMOTE,
            TvCompanionPanelPolicy.view(TvConnectionState.CONNECTED, true, false, false)
        )
    }

    @Test
    fun remoteShowsWhileReconnectingToSavedTv() {
        assertEquals(
            TvCompanionView.REMOTE,
            TvCompanionPanelPolicy.view(TvConnectionState.RECONNECTING, false, true, false)
        )
    }

    @Test
    fun pairingShowsWhenSwitchingOrNoTv() {
        assertEquals(
            TvCompanionView.PAIRING,
            TvCompanionPanelPolicy.view(TvConnectionState.CONNECTED, true, true, true)
        )
        assertEquals(
            TvCompanionView.PAIRING,
            TvCompanionPanelPolicy.view(TvConnectionState.CONNECTED, false, false, false)
        )
        assertEquals(
            TvCompanionView.PAIRING,
            TvCompanionPanelPolicy.view(TvConnectionState.DISCONNECTED, false, true, false)
        )
        assertEquals(
            TvCompanionView.PAIRING,
            TvCompanionPanelPolicy.view(TvConnectionState.RECONNECTING, true, false, false)
        )
    }

    @Test
    fun pinCardAndPairRules() {
        assertTrue(TvCompanionPanelPolicy.showPinCard(true, false))
        assertTrue(TvCompanionPanelPolicy.showPinCard(false, true))
        assertFalse(TvCompanionPanelPolicy.showPinCard(false, false))
        assertTrue(TvCompanionPanelPolicy.canPair(pairReady = true, isConnecting = false))
        assertFalse(TvCompanionPanelPolicy.canPair(pairReady = true, isConnecting = true))
        assertFalse(TvCompanionPanelPolicy.canPair(pairReady = false, isConnecting = false))
    }

    @Test
    fun resumeThresholdAndPresenceDefaults() {
        assertFalse(TvCompanionPanelPolicy.showResume(5_000L))
        assertTrue(TvCompanionPanelPolicy.showResume(5_001L))
        val presence = TvDevicePresence(displayName = "Living Room TV")
        assertEquals("", presence.detailLabel)
        assertFalse(presence.isPaired)
        assertEquals(0L, TvEpisodePresence(1, 2).resumePositionMs)
    }
}
