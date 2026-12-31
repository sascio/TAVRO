// Expert CS round24 (sascio): caller-assembly pure logic pins — back
// order (app PlayerScreen L210-217), focus-restore condition
// (L234-238) aur panel-open targets (top vs bottom audio/subtitles
// quirk samet). Compile UNVERIFIED; CI gate lead ke paas.
package com.tavro.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerScreenCallerAssemblyTest {

    @Test
    fun backDismissesTvSheetFirst() {
        val action = playerBackAction(
            visibility = PlayerSheetsVisibility(
                showCastPickerSheet = true,
                showTvCompanionSheet = true,
            ),
            isEpisodeSelectorOpen = true,
            activeSidePanel = PlayerSidePanelType.SOURCES,
            isScreenLocked = true,
        )
        assertEquals(PlayerBackAction.DISMISS_TV_SHEET, action)
    }

    @Test
    fun backDismissesCastSheetBeforeEpisodeSelector() {
        val action = playerBackAction(
            visibility = PlayerSheetsVisibility(showCastPickerSheet = true),
            isEpisodeSelectorOpen = true,
            activeSidePanel = PlayerSidePanelType.SOURCES,
            isScreenLocked = false,
        )
        assertEquals(PlayerBackAction.DISMISS_CAST_SHEET, action)
    }

    @Test
    fun backClosesEpisodeSelectorBeforeSidePanel() {
        val action = playerBackAction(
            visibility = PlayerSheetsVisibility(),
            isEpisodeSelectorOpen = true,
            activeSidePanel = PlayerSidePanelType.AUDIO,
            isScreenLocked = false,
        )
        assertEquals(PlayerBackAction.CLOSE_EPISODE_SELECTOR, action)
    }

    @Test
    fun backClosesSidePanelBeforeUnlock() {
        val action = playerBackAction(
            visibility = PlayerSheetsVisibility(),
            isEpisodeSelectorOpen = false,
            activeSidePanel = PlayerSidePanelType.SETTINGS,
            isScreenLocked = true,
        )
        assertEquals(PlayerBackAction.CLOSE_SIDE_PANEL, action)
    }

    @Test
    fun backShowsUnlockButtonWhenLocked() {
        val action = playerBackAction(
            visibility = PlayerSheetsVisibility(),
            isEpisodeSelectorOpen = false,
            activeSidePanel = PlayerSidePanelType.NONE,
            isScreenLocked = true,
        )
        assertEquals(PlayerBackAction.SHOW_UNLOCK_BUTTON, action)
    }

    @Test
    fun backExitsWhenNothingOpen() {
        val action = playerBackAction(
            visibility = PlayerSheetsVisibility(),
            isEpisodeSelectorOpen = false,
            activeSidePanel = PlayerSidePanelType.NONE,
            isScreenLocked = false,
        )
        assertEquals(PlayerBackAction.EXIT, action)
    }

    @Test
    fun focusRestoresOnlyWhenNoOverlayOpen() {
        assertTrue(
            playerShouldRestorePlayerFocus(
                visibility = PlayerSheetsVisibility(),
                uiState = PlayerUiState(),
            ),
        )
        assertFalse(
            playerShouldRestorePlayerFocus(
                visibility = PlayerSheetsVisibility(showCastPickerSheet = true),
                uiState = PlayerUiState(),
            ),
        )
        assertFalse(
            playerShouldRestorePlayerFocus(
                visibility = PlayerSheetsVisibility(),
                uiState = PlayerUiState(
                    activeSidePanel = PlayerSidePanelType.SPEED,
                ),
            ),
        )
        assertFalse(
            playerShouldRestorePlayerFocus(
                visibility = PlayerSheetsVisibility(),
                uiState = PlayerUiState(isEpisodeSelectorOpen = true),
            ),
        )
    }

    @Test
    fun panelOpenTargetsMirrorAppQuirk() {
        // Top audio/subtitles AUDIO_SUBTITLES hai, bottom wala AUDIO —
        // app quirk, dono alag pin (PlayerScreen L844 vs L973).
        assertEquals(
            PlayerSidePanelType.AUDIO_SUBTITLES,
            PlayerPanelOpenTargets.topAudioSubtitles,
        )
        assertEquals(
            PlayerSidePanelType.AUDIO,
            PlayerPanelOpenTargets.bottomAudioSubtitles,
        )
        assertEquals(PlayerSidePanelType.SOURCES, PlayerPanelOpenTargets.sources)
        assertEquals(
            PlayerSidePanelType.SOURCES,
            PlayerPanelOpenTargets.tryAnotherSource,
        )
        assertEquals(
            PlayerSidePanelType.VIDEO_QUALITY,
            PlayerPanelOpenTargets.quality,
        )
        assertEquals(
            PlayerSidePanelType.SLEEP_TIMER,
            PlayerPanelOpenTargets.sleepTimer,
        )
    }
}
