// Expert BU round18 (sascio): pure layer derivations for the
// PlayerScreenShell top/bottom/unlock/pinch/resume assembly, verbatim
// from :app PlayerScreen at head 8946019. Every input already lives in
// the landed K2 PlayerUiState; nothing invented:
//  - playerActiveHudToast (app L864-871): episode overlay, hold-for-2x
//    and an active failover notice all yield TopCenter; pinch aspect
//    toast wins over the quality toast; blank counts as absent.
//  - playerHideRightQuickPills (app L887-888): right quick pills hide
//    while a bottom-end right overlay is up. :app docks skip to TopEnd
//    only in compact landscape (window-dimension wiring not landed);
//    the shell always docks skip BottomEnd, so its term is exactly
//    the skip visibility the shell already computes. The up-next term
//    keeps the app form (showUpNextCard && !isLiveStream) even though
//    the shell card also hides on the episode overlay — app verbatim.
//  - playerSubtitlesActive (app L996): active unless the selected
//    subtitle is the "off" entry by id or label (case-insensitive).
// No 720p-cap rule here. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

fun playerActiveHudToast(
    isEpisodeOverlayActive: Boolean,
    isFastForwarding2x: Boolean,
    hasFailoverNotice: Boolean,
    pinchAspectToast: String?,
    qualityIndicatorToast: String?,
): String? = when {
    isEpisodeOverlayActive -> null
    isFastForwarding2x -> null
    hasFailoverNotice -> null
    !pinchAspectToast.isNullOrBlank() -> pinchAspectToast
    !qualityIndicatorToast.isNullOrBlank() -> qualityIndicatorToast
    else -> null
}

fun playerHideRightQuickPills(
    isSkipOverlayVisible: Boolean,
    showUpNextCard: Boolean,
    isLiveStream: Boolean,
): Boolean =
    isSkipOverlayVisible || (showUpNextCard && !isLiveStream)

fun playerSubtitlesActive(
    selectedSubtitleId: String,
    selectedSubtitleLabel: String,
): Boolean =
    selectedSubtitleId != "off" &&
        !selectedSubtitleLabel.equals("Off", ignoreCase = true)
