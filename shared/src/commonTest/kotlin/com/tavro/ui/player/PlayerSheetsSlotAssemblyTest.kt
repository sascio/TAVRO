// Expert CO round23 (sascio): pins app PlayerScreen Layer-14 visibility
// transitions (L127-129/L211-213/L845/L1291-1310) as staged in
// PlayerSheetsVisibility. kotlin-test only.
package com.tavro.ui.player

import com.tavro.data.tv.TvDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerSheetsSlotAssemblyTest {

    private val tv = TvDevice(id = "tv-1", name = "Living Room", host = "192.168.1.10")

    @Test
    fun closedByDefaultAndLayerInactive() {
        val visibility = PlayerSheetsVisibility()
        assertFalse(visibility.showCastPickerSheet)
        assertFalse(visibility.showTvCompanionSheet)
        assertNull(visibility.preselectedTv)
        assertFalse(visibility.isLayer14Active)
        assertNull(visibility.consumeBack())
    }

    @Test
    fun openCastPickerOnlySetsCastFlag() {
        // App onCastClick (L845) TV/preselected ko chhuta nahi.
        val visibility = PlayerSheetsVisibility(
            showTvCompanionSheet = true,
            preselectedTv = tv,
        ).openCastPicker()
        assertTrue(visibility.showCastPickerSheet)
        assertTrue(visibility.showTvCompanionSheet)
        assertEquals(tv, visibility.preselectedTv)
        assertTrue(visibility.isLayer14Active)
    }

    @Test
    fun dismissCastPickerKeepsTvState() {
        val visibility = PlayerSheetsVisibility(
            showCastPickerSheet = true,
            showTvCompanionSheet = true,
            preselectedTv = tv,
        ).dismissCastPicker()
        assertFalse(visibility.showCastPickerSheet)
        assertTrue(visibility.showTvCompanionSheet)
        assertEquals(tv, visibility.preselectedTv)
    }

    @Test
    fun openTvRemoteSwitchesFromCastAndPreselects() {
        // App onOpenTvRemote (L1291-1295).
        val visibility = PlayerSheetsVisibility(showCastPickerSheet = true)
            .openTvRemote(tv)
        assertFalse(visibility.showCastPickerSheet)
        assertTrue(visibility.showTvCompanionSheet)
        assertEquals(tv, visibility.preselectedTv)
        assertTrue(visibility.isLayer14Active)
    }

    @Test
    fun openTvRemoteAcceptsNullPreselection() {
        val visibility = PlayerSheetsVisibility(showCastPickerSheet = true)
            .openTvRemote(null)
        assertTrue(visibility.showTvCompanionSheet)
        assertNull(visibility.preselectedTv)
    }

    @Test
    fun dismissTvCompanionClearsPreselection() {
        // App TV onDismiss (L1307-1310).
        val visibility = PlayerSheetsVisibility(
            showTvCompanionSheet = true,
            preselectedTv = tv,
        ).dismissTvCompanion()
        assertFalse(visibility.showTvCompanionSheet)
        assertNull(visibility.preselectedTv)
        assertFalse(visibility.isLayer14Active)
    }

    @Test
    fun backConsumesTvBeforeCast() {
        // App handleBackNavigation order (L211-213).
        val both = PlayerSheetsVisibility(
            showCastPickerSheet = true,
            showTvCompanionSheet = true,
            preselectedTv = tv,
        )
        val afterFirstBack = both.consumeBack()
        assertEquals(
            PlayerSheetsVisibility(showCastPickerSheet = true),
            afterFirstBack,
        )
        assertEquals(
            PlayerSheetsVisibility(),
            afterFirstBack?.consumeBack(),
        )
    }

    @Test
    fun backConsumesCastWhenTvClosed() {
        assertEquals(
            PlayerSheetsVisibility(),
            PlayerSheetsVisibility(showCastPickerSheet = true).consumeBack(),
        )
    }
}
