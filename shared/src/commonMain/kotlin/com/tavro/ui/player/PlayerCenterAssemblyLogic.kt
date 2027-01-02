// Expert BM round16 (sascio): pure visibility/offset rules for
// PlayerCenterAssemblyCommon, verbatim from :app PlayerScreen
// Layer 7 / 7.5 at head 4e80bf2 (L890-935). No semantics invented:
//  - center cluster visible = showHud && !isScreenLocked (app L891;
//    showHud itself is caller-resolved, app L818:
//    controlsVisible && !isScreenLocked && !isEpisodeOverlayActive —
//    the redundant !isScreenLocked check is kept as in :app).
//  - standalone buffering spinner shows only when the HUD is hidden,
//    no episode overlay is active, playback is buffering or loading,
//    and the screen is not locked (app L920).
//  - landscape optical-center lift is -14dp, portrait 0 (app L914).
// The P2P badge condition (isP2pStream) and its 16dp / spacing12
// gaps stay in the assembly's [below] slots, mirroring app
// PlayerControls L797-807 / L979-988. No 720p-cap rule here.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

fun playerCenterClusterVisible(
    showHud: Boolean,
    isScreenLocked: Boolean,
): Boolean = showHud && !isScreenLocked

fun playerStandaloneBufferingVisible(
    showHud: Boolean,
    isEpisodeOverlayActive: Boolean,
    isBuffering: Boolean,
    isLoading: Boolean,
    isScreenLocked: Boolean,
): Boolean =
    !showHud && !isEpisodeOverlayActive &&
        (isBuffering || isLoading) && !isScreenLocked

/** Optical-center lift for the center cluster, in dp (app L914). */
fun playerCenterTranslationYDp(isLandscape: Boolean): Int =
    if (isLandscape) -14 else 0
