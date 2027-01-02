// Expert CO round23 (sascio): screen-caller sheets-slot wiring assembly —
// CastPicker (CK, landed Big21) + Sources seams (CG, landed Big20) ek saath
// ek caller-resolved bundle se, shell slots feed karne ke liye. Base head
// 176cfa2 (PR #40 kmp/shared-integration draft). Compile UNVERIFIED.
//
// App mirror (PlayerScreen.kt @176cfa2), kuch invent nahi:
//  - Layer 14 (L1251-1312) sirf cast/TV sheets hain: cast picker aur TV
//    companion, dono ek hi handoff context share karte hain jo sirf tab
//    banta hai jab dono me se koi open ho (L1252). Isliye [handoffContext]
//    lambda hai — profile/progress/stream reads caller-side rehte hain,
//    assembly use sirf layer-active hone par invoke karta hai.
//  - Sources app me modal sheet NAHI hai: woh side-panel SOURCES tab hai
//    (onOpenSources -> openSidePanel(SOURCES), L970; panel ke andar
//    SourcesListContent, PlayerSidePanel L427-437). Isliye yahan koi
//    showSources sheet invent nahi ki gayi — sources seams bundle se
//    sidePanel slot ko feed hote hain (neeche example), aur
//    [PlayerSourcesListAssembly] wahi content args uiState se bandhta hai
//    jo panel/app caller dete hain, bina extra dismiss jode (select par
//    close panel wrapper L431-434 aur app caller L1087-1090 dono pehle
//    se karte hain; teesra close yahan nahi).
//  - Visibility transitions app ke teen local vars (L127-129) ka verbatim
//    mirror hain: cast open (L845/L984-985, TV/preselected ko chhuta
//    nahi), cast dismiss (L1296), onOpenTvRemote par preselected set +
//    cast band + TV open (L1291-1295), TV dismiss par preselected clear
//    + TV band (L1307-1310), back order TV pehle phir cast (L211-213).
//    Caller ek [PlayerSheetsVisibility] state rakhta hai teen vars ki
//    jagah; assembly stateless hai shell ki tarah.
//  - Cast sheet args app derivations verbatim: streamSource =
//    selectedServer?.streamSource (L1254), mediaTitle = uiState.mediaTitle
//    (L1288). onPlaybackHandedOffToTv app me viewModel.pause() hai
//    (L1290) — caller MUST wire kare, warna TV handoff ke baad local
//    playback chalta rahega. Nullable sirf CastPickerSheet signature ki
//    wajah se hai.
//  - TV companion sheet caller slot hai: uska landed common seam
//    (TvCompanionSheet, CL Big21) presence/callbacks ka bada bundle hai
//    jo is assembly ke scope me nahi; slot ko wahi milta hai jo app deta
//    tha — pendingHandoff (shared context), preselectedTv, onDismiss
//    (L1300-1311). onHandoffSent = pause (L1304) slot ke andar caller
//    bind karega. Slot REQUIRED hai, degraded default nahi (CK precedent):
//    bina slot ke onOpenTvRemote dead button hota.
//  - Sources seams REQUIRED hain bundle me (CG ke null/degraded defaults
//    yahan dobara nahi): matchesStreamCategory bina diye filter pills
//    inert hote hain aur badgeSeams bina diye dynamic/debrid pills gayab
//    — bundle ka pura point hi hai ki caller dono asal me feed kare.
//    Ek hi bundle sheets slot aur sidePanel slot dono ko jata hai, taaki
//    cast state/actions aur sources filter/badge behaviour drift na kare.
//
// Wiring example (screen caller, shell slots):
//   var sheetsVisibility by remember { mutableStateOf(PlayerSheetsVisibility()) }
//   val sheetsBundle = PlayerSheetsBundle(
//       castState = CastPickerState(...),        // CK header example
//       castActions = CastPickerActions(...),    // CK header example
//       sourcesSeams = PlayerSourcesSeams(
//           matchesStreamCategory = { s, f -> matchesCategory(s, f, hasActiveDebrid) },
//           badgeSeams = PlayerSheetsBadgeSeams(...),  // CG header example
//       ),
//   )
//   PlayerScreenShell(
//       ...,
//       onCastClick = { sheetsVisibility = sheetsVisibility.openCastPicker() },
//       onOpenSources = { openSidePanel(PlayerSidePanelType.SOURCES) },
//       sidePanel = { state ->
//           PlayerSidePanel(
//               ...,
//               matchesStreamCategory = sheetsBundle.sourcesSeams.matchesStreamCategory,
//               badgeSeams = sheetsBundle.sourcesSeams.badgeSeams,
//           )
//       },
//       sheets = { state ->
//           PlayerSheetsSlotAssembly(
//               uiState = state,
//               visibility = sheetsVisibility,
//               onVisibilityChange = { sheetsVisibility = it },
//               bundle = sheetsBundle,
//               handoffContext = { buildHandoffContext() },
//               onPlaybackHandedOffToTv = { pause() },
//               tvCompanionSheet = { handoff, preselected, onDismiss -> ... },
//           )
//       },
//   )
// Back: caller handleBack me pehle
//   sheetsVisibility.consumeBack()?.let { sheetsVisibility = it; return }
// phir episode-selector/side-panel/lock/exit (app L211-217 order).
// Focus-restore effect (app L234-238) caller-side rehta hai; uski
// condition visibility.isLayer14Active se padh sakte hain.
//
// No android/LocalContext/getInstance/Media3 imports; sab commonMain.
// 720p: kuch nahi, cap/label semantics caller predicate me hi rehte hain.
// Held: GiftModels/StreamModels/entry/DI S6a/secret/draft_* untouched.
// PR77 combine: ye naya file hai, koi app copy exclude nahi hoti; app
// PlayerScreen Layer 14 block wiring round me is assembly se replace hoga.
package com.tavro.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tavro.data.tv.TvDevice
import com.tavro.data.tv.TvHandoffPayload

/**
 * Caller-resolved sources seams (CG), dono REQUIRED — degraded defaults
 * bundle me dobara nahi diye gaye, dekho file header.
 */
class PlayerSourcesSeams(
    /** :app matchesCategory adapter, hasActiveDebrid closure me. */
    val matchesStreamCategory: (ServerSourceOption, StreamCategoryFilter) -> Boolean,
    /** Dynamic/resolution/debrid/p2p badge resolvers (CG seams). */
    val badgeSeams: PlayerSheetsBadgeSeams,
)

/**
 * Ek caller-resolved bundle jo shell ke sheets slot (cast) aur sidePanel
 * slot (sources seams) dono ko feed karta hai.
 */
class PlayerSheetsBundle(
    val castState: CastPickerState,
    val castActions: CastPickerActions,
    val sourcesSeams: PlayerSourcesSeams,
)

/**
 * App ke teen Layer-14 local vars ka mirror (PlayerScreen L127-129) aur
 * unke transitions verbatim. Caller state rakhta hai, assembly stateless.
 */
data class PlayerSheetsVisibility(
    val showCastPickerSheet: Boolean = false,
    val showTvCompanionSheet: Boolean = false,
    val preselectedTv: TvDevice? = null,
) {
    /** App L1252 gate: handoff context sirf tab banta hai. */
    val isLayer14Active: Boolean
        get() = showCastPickerSheet || showTvCompanionSheet

    /** App onCastClick/onOpenCast/onOpenExternalPlayer (L845/L984-985). */
    fun openCastPicker(): PlayerSheetsVisibility =
        copy(showCastPickerSheet = true)

    /** App cast onDismiss (L1296); preselected/TV ko chhuta nahi. */
    fun dismissCastPicker(): PlayerSheetsVisibility =
        copy(showCastPickerSheet = false)

    /** App onOpenTvRemote (L1291-1295). */
    fun openTvRemote(tv: TvDevice?): PlayerSheetsVisibility = copy(
        preselectedTv = tv,
        showCastPickerSheet = false,
        showTvCompanionSheet = true,
    )

    /** App TV onDismiss (L1307-1310): preselected clear hota hai. */
    fun dismissTvCompanion(): PlayerSheetsVisibility = copy(
        preselectedTv = null,
        showTvCompanionSheet = false,
    )

    /**
     * App back order ka sheets hissa (L211-213): TV pehle, phir cast.
     * Null = back sheets ne consume nahi kiya, caller aage badhe
     * (episode selector / side panel / lock / exit, L214-217).
     */
    fun consumeBack(): PlayerSheetsVisibility? = when {
        showTvCompanionSheet -> dismissTvCompanion()
        showCastPickerSheet -> dismissCastPicker()
        else -> null
    }
}

/**
 * Shell `sheets` slot (Layer 14) ka content: cast picker + TV companion
 * slot, app order me, shared handoff context ke saath. Dekho file header.
 */
@Composable
fun PlayerSheetsSlotAssembly(
    uiState: PlayerUiState,
    visibility: PlayerSheetsVisibility,
    onVisibilityChange: (PlayerSheetsVisibility) -> Unit,
    bundle: PlayerSheetsBundle,
    handoffContext: () -> TvHandoffPayload?,
    onPlaybackHandedOffToTv: (() -> Unit)? = null,
    tvCompanionSheet: @Composable (
        handoffContext: TvHandoffPayload?,
        preselectedTv: TvDevice?,
        onDismiss: () -> Unit,
    ) -> Unit,
) {
    // App L1252: dono band hain to context bhi nahi banta.
    if (!visibility.isLayer14Active) return
    val currentHandoffContext = handoffContext()

    if (visibility.showCastPickerSheet) {
        CastPickerSheet(
            streamSource = uiState.selectedServer?.streamSource,
            mediaTitle = uiState.mediaTitle,
            onDismiss = { onVisibilityChange(visibility.dismissCastPicker()) },
            state = bundle.castState,
            actions = bundle.castActions,
            handoffContext = currentHandoffContext,
            onPlaybackHandedOffToTv = onPlaybackHandedOffToTv,
            onOpenTvRemote = { tv -> onVisibilityChange(visibility.openTvRemote(tv)) },
        )
    }

    if (visibility.showTvCompanionSheet) {
        tvCompanionSheet(
            currentHandoffContext,
            visibility.preselectedTv,
        ) {
            onVisibilityChange(visibility.dismissTvCompanion())
        }
    }
}

/**
 * Sources content uiState + bundle seams se bandha hua — wahi args jo
 * PlayerSidePanel SOURCES tab (L427-437) aur app caller (L1084-1090)
 * dete hain. Select par close yahan NAHI joda gaya: panel wrapper aur
 * app caller dono pehle se close karte hain, dekho file header.
 * contentTitle panel ki tarah omit hai (default, child me unused).
 */
@Composable
fun PlayerSourcesListAssembly(
    uiState: PlayerUiState,
    onSelectServer: (ServerSourceOption) -> Unit,
    seams: PlayerSourcesSeams,
    modifier: Modifier = Modifier,
) {
    SourcesListContent(
        servers = uiState.availableServers,
        selectedServer = uiState.selectedServer,
        isSearching = uiState.isSearchingStreams,
        onSelectServer = onSelectServer,
        modifier = modifier,
        matchesStreamCategory = seams.matchesStreamCategory,
        badgeSeams = seams.badgeSeams,
    )
}
