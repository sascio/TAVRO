// Expert BQ round17 (sascio): screen-layer HUD derivations for
// PlayerScreenShell, verbatim from :app PlayerScreen at head 9b1184c.
// BM kept these caller-resolved because the assembly file was not the
// screen layer; the shell is, and every input already lives in the
// landed K2 PlayerUiState (mediaType / seasonNumber /
// availableEpisodes / isEpisodeSelectorOpen / isScreenLocked /
// controlsVisible), with MediaType landed in com.tavro.core.model
// (MOVIE / TV_SERIES / ANIME / LIVE_TV). Nothing invented:
//  - isMultiEpisode (app L530-531): TV series always; anime only
//    when a season is set or episodes are loaded.
//  - isEpisodeOverlayActive (app L532): multi-episode selector open
//    while not screen-locked.
//  - showHud (app L818): controls visible, not locked, no episode
//    overlay. (BM's cluster rule re-checks !isScreenLocked, app
//    L891 — that redundancy stays as in :app.)
// No 720p-cap rule here. Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

import com.tavro.core.model.MediaType

fun playerIsMultiEpisode(
    mediaType: MediaType,
    seasonNumber: Int?,
    hasAvailableEpisodes: Boolean,
): Boolean =
    mediaType == MediaType.TV_SERIES ||
        (mediaType == MediaType.ANIME &&
            (seasonNumber != null || hasAvailableEpisodes))

fun playerIsEpisodeOverlayActive(
    isMultiEpisode: Boolean,
    isEpisodeSelectorOpen: Boolean,
    isScreenLocked: Boolean,
): Boolean =
    isMultiEpisode && isEpisodeSelectorOpen && !isScreenLocked

fun playerShowHud(
    controlsVisible: Boolean,
    isScreenLocked: Boolean,
    isEpisodeOverlayActive: Boolean,
): Boolean =
    controlsVisible && !isScreenLocked && !isEpisodeOverlayActive
